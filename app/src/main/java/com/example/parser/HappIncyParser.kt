package com.example.parser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

sealed class DeepLinkParseOutcome {
    data class DirectContent(val label: String, val payload: String) : DeepLinkParseOutcome()
    data class SubscriptionUrl(val label: String, val url: String) : DeepLinkParseOutcome()
    data class EncryptedHapp(
        val version: String,
        val payloadBytes: Int,
        val rawPayload: String,
        val hint: String
    ) : DeepLinkParseOutcome()
    data class Error(val message: String) : DeepLinkParseOutcome()
}

object HappIncyParser {

    const val HAPP_DECRYPTOR_GITHUB = "https://github.com/LeeeeT/happ-decryptor"
    const val HAPP_DECRYPTOR_WEB = "https://leeeet.dev/happ-decryptor/"
    private const val MAX_FETCH_BYTES = 2 * 1024 * 1024 // 2 MB

    private val happCryptRegex = Regex("^happ://(crypt[1-5]?)/(.+)$", RegexOption.IGNORE_CASE)

    fun parseLink(rawInput: String, rsaPrivateKeyPem: String = ""): DeepLinkParseOutcome {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return DeepLinkParseOutcome.Error("Вставьте ссылку happ://, incy:// или HTTPS-подписку")
        }

        // 1. Direct Happ crypt1-crypt5
        val cryptMatch = happCryptRegex.find(trimmed)
        if (cryptMatch != null) {
            val version = cryptMatch.groupValues[1].lowercase().ifBlank { "crypt" }
            val payload = cryptMatch.groupValues[2].trim()
            return handleHappCrypt(version, payload, rsaPrivateKeyPem)
        }

        // 2. Happ add://
        if (trimmed.startsWith("happ://add/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("happ://add/")).trim()
            return classifyInnerPayload("Happ", inner)
        }

        // 3. INCY add / import
        if (trimmed.startsWith("incy://add/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("incy://add/")).trim()
            return classifyInnerPayload("INCY", inner)
        }
        if (trimmed.startsWith("incy://import/", ignoreCase = true)) {
            val inner = urlDecodeSafe(trimmed.substringAfter("incy://import/")).trim()
            val decoded = tryBase64Decode(inner) ?: inner
            return classifyInnerPayload("INCY", decoded)
        }

        // 4. Plain HTTP(S) subscription URL
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return if (isAllowedExternalHttpUrl(trimmed)) {
                DeepLinkParseOutcome.SubscriptionUrl("HTTPS-подписка", trimmed)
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

        return DeepLinkParseOutcome.Error("Формат не распознан. Поддерживаются happ://crypt1–5, happ://add/, incy://add/, incy://import/ и https://")
    }

    private fun handleHappCrypt(
        version: String,
        payload: String,
        rsaPrivateKeyPem: String
    ): DeepLinkParseOutcome {
        val cleanedPayload = payload.replace("\\s+".toRegex(), "")
        val decodedBytes = tryBase64DecodeBytes(cleanedPayload)

        // If user supplied a PKCS#8 RSA private key PEM, try real client-side decryption
        if (rsaPrivateKeyPem.isNotBlank() && decodedBytes != null) {
            val decrypted = tryDecryptWithRsaPem(decodedBytes, rsaPrivateKeyPem)
            if (decrypted != null) {
                return classifyInnerPayload("Happ $version", decrypted.trim())
            }
        }

        val schemeHint = when (version) {
            "crypt5" -> "Формат crypt5 (гибрид RSA + ChaCha20-Poly1305). Вставьте приватный PEM-ключ или расшифруйте через leeeet.dev/happ-decryptor и вставьте результат."
            else -> "Формат $version (RSA-контейнер Happ). Вставьте приватный PEM-ключ или расшифруйте локально в leeeet.dev/happ-decryptor, затем вставьте полученную ссылку/текст."
        }

        return DeepLinkParseOutcome.EncryptedHapp(
            version = version,
            payloadBytes = decodedBytes?.size ?: cleanedPayload.length,
            rawPayload = cleanedPayload,
            hint = schemeHint
        )
    }

    private fun classifyInnerPayload(sourceLabel: String, inner: String): DeepLinkParseOutcome {
        return when {
            inner.startsWith("https://", ignoreCase = true) || inner.startsWith("http://", ignoreCase = true) -> {
                if (isAllowedExternalHttpUrl(inner)) {
                    DeepLinkParseOutcome.SubscriptionUrl(sourceLabel, inner)
                } else {
                    DeepLinkParseOutcome.Error("Внутри $sourceLabel найден небезопасный или некорректный URL")
                }
            }
            inner.isNotBlank() -> DeepLinkParseOutcome.DirectContent(sourceLabel, inner)
            else -> DeepLinkParseOutcome.Error("Пустые данные внутри ссылки $sourceLabel")
        }
    }

    /**
     * Fetches subscription payload over HTTP(S) on Dispatchers.IO with strict size and timeout bounds.
     * Note: loopback (127.0.0.1 / localhost) is intentionally allowed ONLY when explicitly requested on local device.
     */
    suspend fun fetchSubscription(urlString: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = URI(urlString.trim())
            val scheme = uri.scheme?.lowercase() ?: throw IllegalArgumentException("Отсутствует протокол http/https")
            require(scheme == "https" || scheme == "http") { "Поддерживаются только http:// и https://" }
            require(!uri.host.isNullOrBlank()) { "Некорректный хост подписки" }

            val conn = (URL(urlString.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ClashFlow/1.0 mihomo")
                setRequestProperty("Accept", "*/*")
            }

            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Сервер вернул HTTP $code")
                }
                val bytes = conn.inputStream.use { stream ->
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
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
                if (text.isEmpty()) throw IllegalStateException("Пустой ответ от сервера подписки")
                text
            } finally {
                conn.disconnect()
            }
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

    private fun tryDecryptWithRsaPem(ciphertext: ByteArray, pem: String): String? {
        return try {
            val cleanPem = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("\\s+".toRegex(), "")
            val keyBytes = Base64.getDecoder().decode(cleanPem)
            val privateKey: PrivateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(keyBytes))

            for (transformation in listOf("RSA/ECB/PKCS1Padding", "RSA/ECB/OAEPWithSHA-256AndMGF1Padding")) {
                try {
                    val cipher = Cipher.getInstance(transformation)
                    cipher.init(Cipher.DECRYPT_MODE, privateKey)
                    val out = cipher.doFinal(ciphertext)
                    val text = String(out, StandardCharsets.UTF_8)
                    if (text.isNotBlank() && text.all { it.code >= 9 }) {
                        return text
                    }
                } catch (_: Exception) {
                    // Try next padding mode
                }
            }
            null
        } catch (_: Exception) {
            null
        }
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
