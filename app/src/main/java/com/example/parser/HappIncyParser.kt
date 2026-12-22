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
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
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

data class CryptChunkLayout(
    val symmetricPayload: ByteArray?,
    val rsaBlock: ByteArray?,
    val combinedBytes: ByteArray?,
    val markerSuffix: String,
    val totalBytes: Int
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
        val rsaBytes: Int,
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
    const val HAPP_KEYS_URL = "https://github.com/LeeeeT/happ-decryptor/tree/main/public/data"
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
            return classifyInnerPayload("Happ", inner, ua, keyMaterialInput)
        }

        // 3. INCY add / import
        if (trimmed.startsWith("incy://add/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("incy://add/")).trim()
            val ua = if (preferredUa == SubscriptionUserAgent.AUTO) SubscriptionUserAgent.INCY else preferredUa
            return classifyInnerPayload("INCY", inner, ua, keyMaterialInput)
        }
        if (trimmed.startsWith("incy://import/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("incy://import/")).trim()
            val decoded = tryBase64Decode(inner) ?: inner
            val ua = if (preferredUa == SubscriptionUserAgent.AUTO) SubscriptionUserAgent.INCY else preferredUa
            return classifyInnerPayload("INCY", decoded, ua, keyMaterialInput)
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
                "INCY/2.5.1/ios CFNetwork/1568.200.51 Darwin/24.1.0",
                "INCY/2.5.1",
                "incy/2.5.1",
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

    /**
     * Parses both single-blob crypt1–4 links and two-part crypt5 links:
     *   happ://crypt5/<b64(aead_payload)>=<b64(rsa_key_block)>=<2-hex-marker>
     */
    fun parseCryptChunkLayout(rawPayload: String): CryptChunkLayout {
        val compact = rawPayload.replace("\\s+".toRegex(), "")
        val markerMatch = trailingHexMarkerRegex.find(compact)
        val marker = markerMatch?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
        val body = if (markerMatch != null) compact.dropLast(marker.length + 1) else compact

        // Split on '=' separating distinct Base64 chunks (happ://crypt5/<sym>=<rsa>=ff)
        val chunks = body.split("=").filter { it.isNotEmpty() }
        if (chunks.size >= 2) {
            val decodedChunks = chunks.mapNotNull { tryBase64DecodeBytes(it) }
            if (decodedChunks.size >= 2) {
                val sym = decodedChunks[0]
                val rsa = decodedChunks[1]
                return CryptChunkLayout(
                    symmetricPayload = sym,
                    rsaBlock = rsa,
                    combinedBytes = rsa + sym,
                    markerSuffix = marker,
                    totalBytes = decodedChunks.sumOf { it.size }
                )
            }
        }

        // Single Base64 payload (legacy crypt1-4 or single-blob crypt5)
        val singleBody = if (markerMatch != null) compact.dropLast(marker.length) else compact
        val singleBytes = tryBase64DecodeBytes(singleBody)
        return CryptChunkLayout(
            symmetricPayload = null,
            rsaBlock = singleBytes,
            combinedBytes = singleBytes,
            markerSuffix = marker,
            totalBytes = singleBytes?.size ?: compact.length
        )
    }

    fun countPrivateKeys(raw: String): Int {
        if (raw.isBlank()) return 0
        return runCatching { extractPrivateKeys(raw).size }.getOrDefault(0)
    }

    private fun handleEncryptedLink(
        source: String,
        version: String,
        payload: String,
        originalLink: String,
        keyMaterialInput: String,
        preferredUa: SubscriptionUserAgent
    ): DeepLinkParseOutcome {
        val layout = parseCryptChunkLayout(payload)
        val sourceTitle = if (source == "incy") "INCY" else "Happ"
        val suggestedUa = if (preferredUa == SubscriptionUserAgent.AUTO) {
            if (source == "incy") SubscriptionUserAgent.INCY else SubscriptionUserAgent.HAPP
        } else preferredUa

        val rsaLen = layout.rsaBlock?.size ?: 0
        val symLen = layout.symmetricPayload?.size ?: 0

        val privateKeys = if (keyMaterialInput.isNotBlank()) extractPrivateKeys(keyMaterialInput) else emptyList()
        if (privateKeys.isNotEmpty()) {
            for (pk in privateKeys) {
                val decrypted = tryDecryptLayoutWithKey(layout, pk, version)
                if (decrypted != null) {
                    return classifyInnerPayload("$sourceTitle $version", decrypted.trim(), suggestedUa, keyMaterialInput)
                }
            }
        }

        val layoutDetail = if (symLen > 0 && rsaLen > 0) {
            "AEAD $symLen Б + RSA $rsaLen Б"
        } else {
            "${layout.totalBytes} Б"
        }
        val markerText = if (layout.markerSuffix.isNotEmpty()) ", =${layout.markerSuffix}" else ""

        val hint = when {
            keyMaterialInput.isNotBlank() && privateKeys.isEmpty() ->
                "Ключ не распознан. Загрузите файл crypt5-keys.json или PKCS#8 PEM из LeeeeT/happ-decryptor (public/data)."
            privateKeys.isNotEmpty() ->
                "Проверено ключей: ${privateKeys.size}, но ни один не подошёл к $sourceTitle $version ($layoutDetail$markerText). Проверьте свежесть crypt5-keys.json или нажмите «Открыть сайт»."
            version == "crypt5" ->
                "Структура $sourceTitle crypt5 распознана ($layoutDetail$markerText). Для расшифровки внутри приложения загрузите файл crypt5-keys.json (из GitHub LeeeeT/happ-decryptor → public/data) кнопкой «Файл ключа», либо нажмите «Открыть сайт»."
            else ->
                "Структура $sourceTitle $version распознана ($layoutDetail$markerText). Загрузите PKCS#8 PEM / JSON-ключ кнопкой «Файл ключа» или нажмите «Открыть сайт»."
        }

        return DeepLinkParseOutcome.EncryptedHapp(
            source = sourceTitle,
            version = version,
            payloadBytes = if (symLen > 0) symLen else layout.totalBytes,
            rsaBytes = rsaLen,
            markerSuffix = layout.markerSuffix,
            originalLink = originalLink,
            rawPayload = payload,
            hint = hint
        )
    }

    private fun classifyInnerPayload(
        sourceLabel: String,
        inner: String,
        suggestedUa: SubscriptionUserAgent,
        keyMaterialInput: String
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
                parseLink(inner, keyMaterialInput, suggestedUa)
            }
            inner.isNotBlank() -> DeepLinkParseOutcome.DirectContent(sourceLabel, inner)
            else -> DeepLinkParseOutcome.Error("Пустые данные внутри ссылки $sourceLabel")
        }
    }

    /**
     * Fetches subscription payload over HTTP(S) with INCY / Happ User-Agent matching,
     * optional device headers (with headerless fallback on 403), and error body diagnostics.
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

            // Attempt each UA; for Happ/INCY UAs first send full device headers, then fallback to UA-only if 403
            val attempts = mutableListOf<Pair<String, Boolean>>()
            for (ua in uaCandidates) {
                val isAppUa = ua.startsWith("Happ/", ignoreCase = true) || ua.startsWith("INCY/", ignoreCase = true) || ua.startsWith("incy/", ignoreCase = true)
                attempts += ua to isAppUa
                if (isAppUa && deviceHwid.isNotBlank()) {
                    attempts += ua to false
                }
            }

            for ((index, pair) in attempts.withIndex()) {
                val (ua, includeDeviceHeaders) = pair
                val conn = (URL(trimmedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8")
                    if (includeDeviceHeaders) {
                        setRequestProperty("X-Device-OS", "Android")
                        setRequestProperty("X-Ver-OS", "15")
                        setRequestProperty("X-Device-Model", "Pixel")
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

                    val errSnippet = runCatching {
                        conn.errorStream?.bufferedReader()?.use { it.readText() }
                            ?.replace(Regex("<[^>]+>"), " ")
                            ?.replace(Regex("\\s+"), " ")
                            ?.trim()
                            ?.take(120)
                    }.getOrNull().orEmpty()
                    val detail = if (errSnippet.isNotBlank()) " — $errSnippet" else ""
                    lastError = IllegalStateException("HTTP $code (UA: $ua)$detail")

                    val shouldRetry = code in setOf(400, 401, 403, 406) && index < attempts.lastIndex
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
     * Extracts one or more PKCS#8 RSA private keys from raw PEM text, bare Base64 DER,
     * or a JSON bundle (such as crypt5-keys.json where values are raw Base64 PKCS#8 DER strings).
     */
    internal fun extractPrivateKeys(raw: String): List<PrivateKey> {
        val candidates = mutableListOf<String>()
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            runCatching {
                val root = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
                collectKeyCandidatesFromJson(root, candidates)
            }
        }
        val pemBlockRegex = Regex("-----BEGIN PRIVATE KEY-----[\\s\\S]*?-----END PRIVATE KEY-----")
        pemBlockRegex.findAll(trimmed).forEach { candidates.add(it.value) }
        if (candidates.isEmpty() && trimmed.length >= 400 && !trimmed.contains("{")) {
            candidates.add(trimmed)
        }

        val kf = KeyFactory.getInstance("RSA")
        return candidates.distinct().mapNotNull { candidate ->
            runCatching {
                val normalized = candidate.replace("\\n", "\n")
                val clean = normalized
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replace("\\s+".toRegex(), "")
                if (clean.length < 400) return@mapNotNull null
                val keyBytes = tryBase64DecodeBytes(clean) ?: return@mapNotNull null
                kf.generatePrivate(PKCS8EncodedKeySpec(keyBytes))
            }.getOrNull()
        }
    }

    private fun collectKeyCandidatesFromJson(node: Any, out: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val value = node.opt(keys.next()) ?: continue
                    collectKeyCandidatesFromJson(value, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val value = node.opt(i) ?: continue
                    collectKeyCandidatesFromJson(value, out)
                }
            }
            is String -> {
                val compact = node.replace("\\s+".toRegex(), "")
                if (node.contains("BEGIN PRIVATE KEY") ||
                    (compact.length >= 400 && compact.startsWith("MII"))
                ) {
                    out.add(node)
                }
            }
        }
    }

    private fun tryDecryptLayoutWithKey(
        layout: CryptChunkLayout,
        privateKey: PrivateKey,
        version: String
    ): String? {
        // 1. Two-part crypt5 layout: symPayload (part 0) + rsaBlock (part 1, e.g., 512 bytes RSA-4096)
        val sym = layout.symmetricPayload
        val rsa = layout.rsaBlock
        if (sym != null && rsa != null) {
            val decrypted = tryDecryptHybridPair(sym, rsa, privateKey)
            if (decrypted != null) return decrypted
        }

        // 2. Direct RSA block decryption (crypt1-crypt4)
        val single = rsa ?: layout.combinedBytes ?: return null
        val directDecrypt = tryDirectRsaDecrypt(single, privateKey)
        if (directDecrypt != null) return directDecrypt

        // 3. Single-blob hybrid crypt5 fallback (RSA block concatenated before AEAD payload)
        if (version == "crypt5" && layout.combinedBytes != null) {
            val combined = layout.combinedBytes
            for (blockSize in listOf(512, 256, 384)) {
                if (combined.size <= blockSize + 28) continue
                val rsaPart = combined.copyOfRange(0, blockSize)
                val symPart = combined.copyOfRange(blockSize, combined.size)
                val decrypted = tryDecryptHybridPair(symPart, rsaPart, privateKey)
                if (decrypted != null) return decrypted
            }
        }
        return null
    }

    private val oaepSpecs: List<OAEPParameterSpec> = listOf(
        OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT),
        OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT),
        OAEPParameterSpec("SHA-1", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    )

    private fun tryDirectRsaDecrypt(block: ByteArray, privateKey: PrivateKey): String? {
        runCatching {
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.DECRYPT_MODE, privateKey)
            val out = cipher.doFinal(block)
            val text = String(out, StandardCharsets.UTF_8)
            if (looksLikeDecryptedText(text)) return text
        }
        for (spec in oaepSpecs) {
            runCatching {
                val cipher = Cipher.getInstance("RSA/ECB/OAEPPadding")
                cipher.init(Cipher.DECRYPT_MODE, privateKey, spec)
                val out = cipher.doFinal(block)
                val text = String(out, StandardCharsets.UTF_8)
                if (looksLikeDecryptedText(text)) return text
            }
        }
        return null
    }

    private fun tryDecryptHybridPair(
        symPayload: ByteArray,
        rsaBlock: ByteArray,
        privateKey: PrivateKey
    ): String? {
        if (Build.VERSION.SDK_INT != 0 && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null

        val unwrappedSecrets = mutableListOf<ByteArray>()
        for (spec in oaepSpecs) {
            runCatching {
                val cipher = Cipher.getInstance("RSA/ECB/OAEPPadding")
                cipher.init(Cipher.DECRYPT_MODE, privateKey, spec)
                cipher.doFinal(rsaBlock)
            }.getOrNull()?.let { unwrappedSecrets += it }
        }
        runCatching {
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.DECRYPT_MODE, privateKey)
            cipher.doFinal(rsaBlock)
        }.getOrNull()?.let { unwrappedSecrets += it }

        for (secretMaterial in unwrappedSecrets) {
            val candidates = mutableListOf<Pair<ByteArray, ByteArray>>()
            if (secretMaterial.size == 44) {
                // key(32) + nonce(12) OR nonce(12) + key(32)
                candidates += secretMaterial.copyOfRange(0, 32) to secretMaterial.copyOfRange(32, 44)
                candidates += secretMaterial.copyOfRange(12, 44) to secretMaterial.copyOfRange(0, 12)
            } else if (secretMaterial.size == 32 && symPayload.size > 28) {
                // nonce(12) in symPayload prefix OR suffix
                val nonceHead = symPayload.copyOfRange(0, 12)
                val bodyHead = symPayload.copyOfRange(12, symPayload.size)
                tryChaCha20Poly1305(secretMaterial, nonceHead, bodyHead)?.let { return it }

                val nonceTail = symPayload.copyOfRange(symPayload.size - 12, symPayload.size)
                val bodyTail = symPayload.copyOfRange(0, symPayload.size - 12)
                tryChaCha20Poly1305(secretMaterial, nonceTail, bodyTail)?.let { return it }
            }

            for ((key, nonce) in candidates) {
                tryChaCha20Poly1305(key, nonce, symPayload)?.let { return it }
            }
        }
        return null
    }

    private fun tryChaCha20Poly1305(key: ByteArray, nonce: ByteArray, ciphertextAndTag: ByteArray): String? {
        if (ciphertextAndTag.size <= 16) return null
        return runCatching {
            val aead = Cipher.getInstance("ChaCha20-Poly1305")
            aead.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "ChaCha20"), IvParameterSpec(nonce))
            val plain = aead.doFinal(ciphertextAndTag)
            val text = String(plain, StandardCharsets.UTF_8)
            if (looksLikeDecryptedText(text)) text else null
        }.getOrNull()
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
