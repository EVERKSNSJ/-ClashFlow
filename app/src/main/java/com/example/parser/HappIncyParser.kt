package com.example.parser

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class SubscriptionUserAgent(val labelRu: String, val primaryHeader: String) {
    AUTO("Авто", "auto"),
    INCY("INCY", "INCY/2.5.1/android"),
    HAPP("Happ", "Happ/4.2.1/android"),
    MIHOMO("Mihomo", "ClashFlow/1.0 mihomo")
}

data class SubscriptionFetchResult(
    val body: String,
    val usedUserAgent: String,
    val statusCode: Int
)

sealed class DeepLinkParseOutcome {
    data class DirectContent(val label: String, val payload: String) : DeepLinkParseOutcome()
    data class SubscriptionUrl(
        val label: String,
        val url: String,
        val suggestedUserAgent: SubscriptionUserAgent = SubscriptionUserAgent.AUTO
    ) : DeepLinkParseOutcome()
    data class EncryptedHapp(
        val source: String,
        val version: String,
        val payloadBytes: Int,
        val markerSuffix: String,
        val originalLink: String,
        val rawPayload: String,
        val hint: String
    ) : DeepLinkParseOutcome()
    data class Error(val message: String) : DeepLinkParseOutcome()
}

object HappIncyParser {

    const val HAPP_DECRYPTOR_GITHUB = "https://github.com/LeeeeT/happ-decryptor"
    const val HAPP_DECRYPTOR_WEB = "https://leeeet.dev/happ-decryptor/"
    private const val MAX_FETCH_BYTES = 2 * 1024 * 1024 // 2 MB

    private val encryptedSchemeRegex = Regex("^(happ|incy)://(crypt[1-5]?)/(.+)$", RegexOption.IGNORE_CASE)
    private val trailingHexMarkerRegex = Regex("=([0-9a-f]{2})$", RegexOption.IGNORE_CASE)

    fun parseLink(
        rawInput: String,
        keyMaterialInput: String = "",
        preferredUa: SubscriptionUserAgent = SubscriptionUserAgent.AUTO
    ): DeepLinkParseOutcome {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return DeepLinkParseOutcome.Error("Вставьте ссылку happ://, incy:// или HTTPS-подписку")
        }

        // 1. Direct Happ / INCY crypt1-crypt5
        val cryptMatch = encryptedSchemeRegex.find(trimmed)
        if (cryptMatch != null) {
            val source = cryptMatch.groupValues[1].lowercase()
            val version = cryptMatch.groupValues[2].lowercase().ifBlank { "crypt" }
            val payload = cryptMatch.groupValues[3].trim()
            return handleEncryptedLink(source, version, payload, trimmed, keyMaterialInput, preferredUa)
        }

        // 2. Happ add://
        if (trimmed.startsWith("happ://add/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("happ://add/")).trim()
            val ua = if (preferredUa == SubscriptionUserAgent.AUTO) SubscriptionUserAgent.HAPP else preferredUa
            return classifyInnerPayload("Happ", inner, ua)
        }

        // 3. INCY add / import
        if (trimmed.startsWith("incy://add/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("incy://add/")).trim()
            val ua = if (preferredUa == SubscriptionUserAgent.AUTO) SubscriptionUserAgent.INCY else preferredUa
            return classifyInnerPayload("INCY", inner, ua)
        }
        if (trimmed.startsWith("incy://import/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("incy://import/")).trim()
            val decoded = tryBase64Decode(inner) ?: inner
            val ua = if (preferredUa == SubscriptionUserAgent.AUTO) SubscriptionUserAgent.INCY else preferredUa
            return classifyInnerPayload("INCY", decoded, ua)
        }

        // 4. Plain HTTP(S) subscription URL
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return if (isAllowedExternalHttpUrl(trimmed)) {
                val detected = detectUserAgentForUrl(trimmed, preferredUa)
                val label = when (detected) {
                    SubscriptionUserAgent.INCY -> "INCY"
                    SubscriptionUserAgent.HAPP -> "Happ"
                    else -> "HTTPS-подписка"
                }
                DeepLinkParseOutcome.SubscriptionUrl(label, trimmed, detected)
            } else {
                DeepLinkParseOutcome.Error("Некорректный URL подписки")
            }
        }

        // 5. Already-decrypted text / URIs / JSON / Base64
        if (
            trimmed.contains("vless://", ignoreCase = true) ||
            trimmed.contains("hy2://", ignoreCase = true) ||
            trimmed.contains("hysteria2://", ignoreCase = true) ||
            trimmed.contains("trojan://", ignoreCase = true) ||
            trimmed.startsWith("{") || trimmed.startsWith("[")
        ) {
            return DeepLinkParseOutcome.DirectContent("Расшифрованный конфиг", trimmed)
        }

        val b64 = tryBase64Decode(trimmed)
        if (b64 != null && (b64.contains("://") || b64.startsWith("{"))) {
            return DeepLinkParseOutcome.DirectContent("Base64-подписка", b64)
        }

        return DeepLinkParseOutcome.Error("Формат не распознан. Поддерживаются happ://crypt1–5, incy://crypt1–5, happ://add/, incy://add/, incy://import/ и https://")
    }

    fun detectUserAgentForUrl(
        url: String,
        preferred: SubscriptionUserAgent = SubscriptionUserAgent.AUTO
    ): SubscriptionUserAgent {
        if (preferred != SubscriptionUserAgent.AUTO) return preferred
        val lower = url.lowercase()
        return when {
            lower.contains("incy") -> SubscriptionUserAgent.INCY
            lower.contains("happ") -> SubscriptionUserAgent.HAPP
            else -> SubscriptionUserAgent.AUTO
        }
    }

    fun candidateUserAgents(
        url: String,
        preferred: SubscriptionUserAgent = SubscriptionUserAgent.AUTO
    ): List<String> {
        val effective = detectUserAgentForUrl(url, preferred)
        return when (effective) {
            SubscriptionUserAgent.INCY -> listOf(
                "INCY/2.5.1/android",
                "INCY/2.5.1/ios",
                "INCY/2.5.1",
                "Happ/4.2.1/android",
                "ClashFlow/1.0 mihomo"
            )
            SubscriptionUserAgent.HAPP -> listOf(
                "Happ/4.2.1/android",
                "Happ/4.2.1",
                "Happ/3.9.0/android",
                "INCY/2.5.1/android",
                "ClashFlow/1.0 mihomo"
            )
            SubscriptionUserAgent.MIHOMO -> listOf(
                "ClashFlow/1.0 mihomo",
                "clash-verge/v2.2.3",
                "Happ/4.2.1/android",
                "INCY/2.5.1/android"
            )
            SubscriptionUserAgent.AUTO -> listOf(
                "ClashFlow/1.0 mihomo",
                "Happ/4.2.1/android",
                "INCY/2.5.1/android",
                "v2rayNG/1.9.32"
            )
        }.distinct()
    }

    fun stripTrailingCryptMarker(payload: String): Pair<String, String> {
        val compact = payload.replace("\\s+".toRegex(), "")
        val match = trailingHexMarkerRegex.find(compact)
        return if (match != null) {
            val marker = match.groupValues[1].lowercase()
            // Preserve the trailing '=' padding belonging to Base64
            compact.dropLast(marker.length) to marker
        } else {
            compact to ""
        }
    }

    private fun handleEncryptedLink(
        source: String,
        version: String,
        payload: String,
        originalLink: String,
        keyMaterialInput: String,
        preferredUa: SubscriptionUserAgent
    ): DeepLinkParseOutcome {
        val (cleanedPayload, markerSuffix) = stripTrailingCryptMarker(payload)
        val decodedBytes = tryBase64DecodeBytes(cleanedPayload)
        val sourceTitle = if (source == "incy") "INCY" else "Happ"
        val suggestedUa = if (preferredUa == SubscriptionUserAgent.AUTO) {
            if (source == "incy") SubscriptionUserAgent.INCY else SubscriptionUserAgent.HAPP
        } else preferredUa

        // Try local decryption when user supplies PKCS#8 PEM key(s) or crypt5-keys.json
        if (keyMaterialInput.isNotBlank() && decodedBytes != null) {
            val privateKeys = extractPrivateKeys(keyMaterialInput)
            for (pk in privateKeys) {
                val decrypted = tryDecryptWithPrivateKey(decodedBytes, pk, version)
                if (decrypted != null) {
                    return classifyInnerPayload("$sourceTitle $version", decrypted.trim(), suggestedUa)
                }
            }
        }

        val markerText = if (markerSuffix.isNotEmpty()) ", маркер =$markerSuffix" else ""
        val hint = if (keyMaterialInput.isNotBlank()) {
            "Введённый ключ не подошёл к $sourceTitle $version$markerText. Проверьте PKCS#8 PEM / crypt5-keys.json или скопируйте ссылку и откройте leeeet.dev/happ-decryptor."
        } else when (version) {
            "crypt5" -> "Формат $sourceTitle crypt5 (гибрид RSA + ChaCha20-Poly1305$markerText). Встроенного закрытого ключа в приложении нет — вставьте свой PKCS#8 PEM / crypt5-keys.json или нажмите «Открыть сайт», чтобы расшифровать в leeeet.dev/happ-decryptor."
            else -> "Формат $sourceTitle $version (RSA-контейнер$markerText). Вставьте приватный PKCS#8 PEM-ключ или нажмите «Открыть сайт» для локальной расшифровки в leeeet.dev/happ-decryptor."
        }

        return DeepLinkParseOutcome.EncryptedHapp(
            source = sourceTitle,
            version = version,
            payloadBytes = decodedBytes?.size ?: cleanedPayload.length,
            markerSuffix = markerSuffix,
            originalLink = originalLink,
            rawPayload = cleanedPayload,
            hint = hint
        )
    }

    private fun classifyInnerPayload(
        sourceLabel: String,
        inner: String,
        suggestedUa: SubscriptionUserAgent
    ): DeepLinkParseOutcome {
        return when {
            inner.startsWith("https://", ignoreCase = true) || inner.startsWith("http://", ignoreCase = true) -> {
                if (isAllowedExternalHttpUrl(inner)) {
                    DeepLinkParseOutcome.SubscriptionUrl(sourceLabel, inner, detectUserAgentForUrl(inner, suggestedUa))
                } else {
                    DeepLinkParseOutcome.Error("Внутри $sourceLabel найден небезопасный или некорректный URL")
                }
            }
            inner.startsWith("happ://", ignoreCase = true) || inner.startsWith("incy://", ignoreCase = true) -> {
                parseLink(inner, preferredUa = suggestedUa)
            }
            inner.isNotBlank() -> DeepLinkParseOutcome.DirectContent(sourceLabel, inner)
            else -> DeepLinkParseOutcome.Error("Пустые данные внутри ссылки $sourceLabel")
        }
    }

    /**
     * Fetches subscription payload over HTTP(S) with INCY / Happ User-Agent matching
     * and automatic retry across fallback User-Agents on HTTP 400/401/403/406.
     */
    suspend fun fetchSubscription(
        urlString: String,
        preferredUserAgent: SubscriptionUserAgent = SubscriptionUserAgent.AUTO,
        deviceHwid: String = ""
    ): Result<SubscriptionFetchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedUrl = urlString.trim()
            val uri = URI(trimmedUrl)
            val scheme = uri.scheme?.lowercase() ?: throw IllegalArgumentException("Отсутствует протокол http/https")
            require(scheme == "https" || scheme == "http") { "Поддерживаются только http:// и https://" }
            require(!uri.host.isNullOrBlank()) { "Некорректный хост подписки" }

            val uaCandidates = candidateUserAgents(trimmedUrl, preferredUserAgent)
            var lastError: Exception? = null

            for ((index, ua) in uaCandidates.withIndex()) {
                val conn = (URL(trimmedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8")
                    if (ua.startsWith("Happ/", ignoreCase = true) || ua.startsWith("INCY/", ignoreCase = true)) {
                        setRequestProperty("X-Device-OS", "Android")
                        setRequestProperty("X-Ver-OS", "15")
                        setRequestProperty("X-Device-Model", "Android")
                        if (deviceHwid.isNotBlank()) {
                            setRequestProperty("X-HWID", deviceHwid)
                        }
                    }
                }

                try {
                    val code = conn.responseCode
                    if (code in 200..299) {
                        val bytes = conn.inputStream.use { stream ->
                            val buffer = ByteArray(8192)
                            val out = ByteArrayOutputStream()
                            var total = 0
                            while (true) {
                                val read = stream.read(buffer)
                                if (read == -1) break
                                total += read
                                if (total > MAX_FETCH_BYTES) {
                                    throw IllegalStateException("Ответ подписки превышает 2 МБ")
                                }
                                out.write(buffer, 0, read)
                            }
                            out.toByteArray()
                        }
                        val text = String(bytes, StandardCharsets.UTF_8).trim()
                        if (text.isEmpty()) {
                            throw IllegalStateException("Пустой ответ от сервера подписки")
                        }
                        return@runCatching SubscriptionFetchResult(
                            body = text,
                            usedUserAgent = ua,
                            statusCode = code
                        )
                    }

                    lastError = IllegalStateException("HTTP $code (User-Agent: $ua)")
                    val shouldRetry = code in setOf(400, 401, 403, 406) && index < uaCandidates.lastIndex
                    if (!shouldRetry) {
                        throw lastError
                    }
                } finally {
                    conn.disconnect()
                }
            }

            throw lastError ?: IllegalStateException("Не удалось загрузить подписку")
        }
    }

    private fun isAllowedExternalHttpUrl(raw: String): Boolean {
        return try {
            val uri = URI(raw)
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Extracts one or more PKCS#8 RSA private keys from raw PEM text or a JSON bundle (e.g. crypt5-keys.json).
     */
    internal fun extractPrivateKeys(raw: String): List<PrivateKey> {
        val pemStrings = mutableListOf<String>()
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            runCatching {
                collectPemStringsFromJson(if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed), pemStrings)
            }
        }
        val pemBlockRegex = Regex("-----BEGIN PRIVATE KEY-----[\\s\\S]*?-----END PRIVATE KEY-----")
        pemBlockRegex.findAll(trimmed).forEach { pemStrings.add(it.value) }
        if (pemStrings.isEmpty() && trimmed.length > 100 && !trimmed.contains("{")) {
            pemStrings.add(trimmed)
        }

        val kf = KeyFactory.getInstance("RSA")
        return pemStrings.distinct().mapNotNull { pem ->
            runCatching {
                val clean = pem
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replace("\\s+".toRegex(), "")
                val keyBytes = Base64.getDecoder().decode(clean)
                kf.generatePrivate(PKCS8EncodedKeySpec(keyBytes))
            }.getOrNull()
        }
    }

    private fun collectPemStringsFromJson(node: Any, out: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val value = node.opt(keys.next()) ?: continue
                    collectPemStringsFromJson(value, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val value = node.opt(i) ?: continue
                    collectPemStringsFromJson(value, out)
                }
            }
            is String -> {
                if (node.contains("BEGIN PRIVATE KEY")) {
                    out.add(node)
                }
            }
        }
    }

    private fun tryDecryptWithPrivateKey(ciphertext: ByteArray, privateKey: PrivateKey, version: String): String? {
        // 1. Direct RSA block decryption (crypt1-crypt4)
        for (transformation in listOf("RSA/ECB/PKCS1Padding", "RSA/ECB/OAEPWithSHA-256AndMGF1Padding")) {
            runCatching {
                val cipher = Cipher.getInstance(transformation)
                cipher.init(Cipher.DECRYPT_MODE, privateKey)
                val out = cipher.doFinal(ciphertext)
                val text = String(out, StandardCharsets.UTF_8)
                if (looksLikeDecryptedText(text)) return text
            }
        }

        // 2. Hybrid crypt5 attempt: RSA-wrapped 32-byte key (256/512 bytes) + ChaCha20-Poly1305 (12-byte nonce + ct + tag)
        if (version == "crypt5" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val rsaBlockSizes = listOf(512, 256, 384)
            for (blockSize in rsaBlockSizes) {
                if (ciphertext.size <= blockSize + 28) continue
                val rsaPart = ciphertext.copyOfRange(0, blockSize)
                val symPart = ciphertext.copyOfRange(blockSize, ciphertext.size)
                val symKey = tryUnwrapSessionKey(rsaPart, privateKey) ?: continue
                if (symKey.size == 32) {
                    val nonce = symPart.copyOfRange(0, 12)
                    val aeadBody = symPart.copyOfRange(12, symPart.size)
                    runCatching {
                        val aead = Cipher.getInstance("ChaCha20-Poly1305")
                        aead.init(Cipher.DECRYPT_MODE, SecretKeySpec(symKey, "ChaCha20"), IvParameterSpec(nonce))
                        val plain = aead.doFinal(aeadBody)
                        val text = String(plain, StandardCharsets.UTF_8)
                        if (looksLikeDecryptedText(text)) return text
                    }
                }
            }
        }
        return null
    }

    private fun tryUnwrapSessionKey(rsaBlock: ByteArray, privateKey: PrivateKey): ByteArray? {
        for (transformation in listOf("RSA/ECB/OAEPWithSHA-256AndMGF1Padding", "RSA/ECB/PKCS1Padding")) {
            val res = runCatching {
                val cipher = Cipher.getInstance(transformation)
                cipher.init(Cipher.DECRYPT_MODE, privateKey)
                cipher.doFinal(rsaBlock)
            }.getOrNull()
            if (res != null && res.size == 32) return res
        }
        return null
    }

    private fun looksLikeDecryptedText(text: String): Boolean {
        if (text.isBlank()) return false
        return (text.contains("://") || text.startsWith("{") || text.startsWith("[")) &&
            text.all { it.code >= 9 }
    }

    private fun tryBase64DecodeBytes(input: String): ByteArray? {
        return try {
            val clean = input.replace("\\s+".toRegex(), "")
            val padded = when (clean.length % 4) {
                2 -> "$clean=="
                3 -> "$clean="
                else -> clean
            }
            val normalized = padded.replace('-', '+').replace('_', '/')
            Base64.getDecoder().decode(normalized)
        } catch (_: Exception) {
            null
        }
    }

    private fun tryBase64Decode(input: String): String? {
        val bytes = tryBase64DecodeBytes(input) ?: return null
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun urlDecodeSafe(value: String): String {
        return try {
            URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            value
        }
    }
}
