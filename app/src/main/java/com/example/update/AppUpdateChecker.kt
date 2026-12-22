package com.example.update

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AppUpdateInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String,
    val remoteRunNumber: Int?,
    val remoteCommit: String?
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val info: AppUpdateInfo, val checkedAtLabel: String) : UpdateCheckState
    data class UpdateAvailable(
        val info: AppUpdateInfo,
        val reasonRu: String,
        val isLocalBuildInfo: Boolean = false
    ) : UpdateCheckState
    data class Error(val messageRu: String) : UpdateCheckState
}

object AppUpdateChecker {

    private const val MAX_RESPONSE_BYTES = 512 * 1024 // 512 KB
    private val runNumberRegex = Regex("""run\s*#(\d+)""", RegexOption.IGNORE_CASE)
    private val commitRegex = Regex("""commit\s+([0-9a-f]{7,40})""", RegexOption.IGNORE_CASE)
    private val semverRegex = Regex("""^v?(\d+(?:\.\d+)*)(?:[-+].*)?$""", RegexOption.IGNORE_CASE)

    val defaultReleasesUrl: String
        get() = "https://github.com/${BuildConfig.GITHUB_REPO}/releases"

    private val allowedDownloadHosts = setOf(
        "github.com",
        "www.github.com",
        "objects.githubusercontent.com"
    )

    fun currentVersionLabel(
        versionName: String = BuildConfig.VERSION_NAME,
        buildRunNumber: Int = BuildConfig.BUILD_RUN_NUMBER,
        gitCommit: String = BuildConfig.GIT_COMMIT
    ): String {
        val parts = mutableListOf("v$versionName")
        if (buildRunNumber > 0) parts += "build #$buildRunNumber"
        if (gitCommit.isNotBlank()) parts += gitCommit.take(7)
        return parts.joinToString(" • ")
    }

    suspend fun checkForUpdates(
        repo: String = BuildConfig.GITHUB_REPO,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentRunNumber: Int = BuildConfig.BUILD_RUN_NUMBER,
        currentCommit: String = BuildConfig.GIT_COMMIT
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "ClashFlow/${currentVersionName}")
            }

            when (val code = conn.responseCode) {
                200 -> {
                    val body = conn.inputStream.use { stream ->
                        val buffer = ByteArray(4096)
                        val out = ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = stream.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > MAX_RESPONSE_BYTES) {
                                throw IllegalStateException("Ответ GitHub API слишком большой")
                            }
                            out.write(buffer, 0, read)
                        }
                        String(out.toByteArray(), StandardCharsets.UTF_8)
                    }
                    val info = parseReleaseJson(body, fallbackRepo = repo)
                        ?: return@withContext UpdateCheckState.Error("Не удалось разобрать данные релиза")
                    evaluateRelease(
                        info = info,
                        currentVersionName = currentVersionName,
                        currentRunNumber = currentRunNumber,
                        currentCommit = currentCommit,
                        checkedAtLabel = formatCurrentTime()
                    )
                }
                404 -> UpdateCheckState.Error("Релизы на GitHub пока не опубликованы")
                403, 429 -> UpdateCheckState.Error("Лимит запросов GitHub API исчерпан, попробуйте позже")
                else -> UpdateCheckState.Error("GitHub вернул ошибку HTTP $code")
            }
        } catch (_: java.net.UnknownHostException) {
            UpdateCheckState.Error("Нет подключения к интернету или недоступен GitHub")
        } catch (_: java.net.SocketTimeoutException) {
            UpdateCheckState.Error("Превышено время ожидания ответа от GitHub")
        } catch (e: Exception) {
            UpdateCheckState.Error(e.message ?: "Ошибка проверки обновлений")
        } finally {
            conn?.disconnect()
        }
    }

    fun parseReleaseJson(rawJson: String, fallbackRepo: String = BuildConfig.GITHUB_REPO): AppUpdateInfo? {
        return try {
            val json = JSONObject(rawJson)
            val tagName = json.optString("tag_name").trim()
            if (tagName.isEmpty()) return null

            val title = json.optString("name").trim().ifBlank { "ClashFlow $tagName" }
            val notes = json.optString("body").trim()
            val htmlUrlRaw = json.optString("html_url").trim()
            val releaseUrl = if (isSafeGitHubHttpsUrl(htmlUrlRaw)) {
                htmlUrlRaw
            } else {
                "https://github.com/$fallbackRepo/releases"
            }

            var apkUrl: String? = null
            var apkName: String? = null
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    val downloadRaw = asset.optString("browser_download_url").trim()
                    if (name.endsWith(".apk", ignoreCase = true) && isSafeGitHubHttpsUrl(downloadRaw)) {
                        apkUrl = downloadRaw
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            val publishedRaw = json.optString("published_at").ifBlank { json.optString("created_at") }
            val publishedAt = formatIsoDateRu(publishedRaw)
            val runNum = runNumberRegex.find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val commit = commitRegex.find(notes)?.groupValues?.getOrNull(1)?.lowercase()

            AppUpdateInfo(
                tagName = tagName,
                title = title,
                notes = notes,
                releaseUrl = releaseUrl,
                apkDownloadUrl = apkUrl,
                apkName = apkName,
                apkSizeBytes = apkSize,
                publishedAt = publishedAt,
                remoteRunNumber = runNum,
                remoteCommit = commit
            )
        } catch (_: Exception) {
            null
        }
    }

    fun evaluateRelease(
        info: AppUpdateInfo,
        currentVersionName: String,
        currentRunNumber: Int,
        currentCommit: String,
        checkedAtLabel: String = ""
    ): UpdateCheckState {
        // 1. Semver tag comparison (e.g., v1.2.0 > 1.0)
        val tagParts = parseVersionParts(info.tagName)
        val currentParts = parseVersionParts(currentVersionName)
        if (tagParts != null && currentParts != null) {
            val cmp = compareVersionParts(tagParts, currentParts)
            return if (cmp > 0) {
                UpdateCheckState.UpdateAvailable(
                    info = info,
                    reasonRu = "Новая версия ${info.tagName} (сейчас v$currentVersionName)"
                )
            } else {
                UpdateCheckState.UpToDate(info = info, checkedAtLabel = checkedAtLabel)
            }
        }

        // 2. Rolling "latest" release comparison via GitHub Actions run number & commit SHA
        val remoteRun = info.remoteRunNumber
        val remoteCommit = info.remoteCommit?.lowercase().orEmpty()
        val localCommit = currentCommit.trim().lowercase()

        if (currentRunNumber > 0 && remoteRun != null) {
            return when {
                remoteRun > currentRunNumber -> UpdateCheckState.UpdateAvailable(
                    info = info,
                    reasonRu = "Доступна сборка #$remoteRun (сейчас #$currentRunNumber)"
                )
                localCommit.isNotEmpty() && remoteCommit.isNotEmpty() &&
                    !remoteCommit.startsWith(localCommit) && !localCommit.startsWith(remoteCommit) &&
                    remoteRun == currentRunNumber -> UpdateCheckState.UpdateAvailable(
                    info = info,
                    reasonRu = "Новый коммит ${remoteCommit.take(7)} (сейчас ${localCommit.take(7)})"
                )
                else -> UpdateCheckState.UpToDate(info = info, checkedAtLabel = checkedAtLabel)
            }
        }

        if (localCommit.isNotEmpty() && remoteCommit.isNotEmpty()) {
            return if (remoteCommit.startsWith(localCommit) || localCommit.startsWith(remoteCommit)) {
                UpdateCheckState.UpToDate(info = info, checkedAtLabel = checkedAtLabel)
            } else {
                UpdateCheckState.UpdateAvailable(
                    info = info,
                    reasonRu = "Новый коммит ${remoteCommit.take(7)} (сейчас ${localCommit.take(7)})"
                )
            }
        }

        // 3. Installed from local/AI Studio build where run # / commit aren't embedded
        val detail = buildString {
            append("На GitHub доступна сборка")
            if (remoteRun != null) append(" #$remoteRun")
            if (remoteCommit.isNotEmpty()) append(" (${remoteCommit.take(7)})")
        }
        return UpdateCheckState.UpdateAvailable(
            info = info,
            reasonRu = detail,
            isLocalBuildInfo = true
        )
    }

    fun isSafeGitHubHttpsUrl(raw: String): Boolean {
        if (raw.isBlank()) return false
        return try {
            val uri = URI(raw)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            scheme == "https" && host != null && host in allowedDownloadHosts
        } catch (_: Exception) {
            false
        }
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f МБ", mb)
    }

    private fun parseVersionParts(raw: String): List<Int>? {
        val match = semverRegex.find(raw.trim()) ?: return null
        return match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }.takeIf { it.isNotEmpty() }
    }

    private fun compareVersionParts(a: List<Int>, b: List<Int>): Int {
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    private fun formatIsoDateRu(iso: String): String {
        if (iso.isBlank()) return ""
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(iso) ?: return iso.take(10)
            SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("ru-RU")).format(date)
        } catch (_: Exception) {
            iso.take(10)
        }
    }

    private fun formatCurrentTime(): String {
        return SimpleDateFormat("HH:mm", Locale.forLanguageTag("ru-RU")).format(Date())
    }
}
