package com.example.security

import android.content.Context
import com.example.BuildConfig
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class VaultState(
    val isTotpConfigured: Boolean = false,
    val isHashConfigured: Boolean = false,
    val isUnlocked: Boolean = false,
    val isPermanentlyLocked: Boolean = false,
    val failedAttempts: Int = 0,
    val maxAttempts: Int = MAX_ATTEMPTS
) {
    val isConfigured: Boolean get() = isTotpConfigured || isHashConfigured
    val remainingAttempts: Int get() = (maxAttempts - failedAttempts).coerceAtLeast(0)

    companion object {
        const val MAX_ATTEMPTS = 2
        const val REQUIRED_CODE_LENGTH = 64
        const val REQUIRED_TOTP_LENGTH = 6
    }
}

sealed class UnlockResult {
    data object Success : UnlockResult()
    data class WrongLength(val actual: Int, val expectedHint: String) : UnlockResult()
    data class WrongCode(val remainingAttempts: Int) : UnlockResult()
    data object PermanentlyLocked : UnlockResult()
    data object NotConfigured : UnlockResult()
}

/**
 * Owner-only access gate:
 * - No self-setup inside the app.
 * - Supports Google Authenticator TOTP 6-digit codes via BuildConfig.VAULT_TOTP_SECRET
 *   AND/OR a 64-char owner secret code verified against BuildConfig.VAULT_CODE_HASH (SHA-256).
 * - Both values are injected at build time from AI Studio / GitHub Secrets.
 * - After 2 wrong attempts, access is permanently locked on this device.
 */
class SecretVaultManager(
    context: Context,
    private val expectedHashHexOverride: String? = null,
    private val totpSecretOverride: String? = null
) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val random = SecureRandom()

    private fun configuredHashHex(): String {
        val raw = (expectedHashHexOverride ?: BuildConfig.VAULT_CODE_HASH).trim().lowercase()
        return if (raw.length == 64 && raw.all { it in '0'..'9' || it in 'a'..'f' }) raw else ""
    }

    private fun configuredTotpSecret(): String {
        val raw = (totpSecretOverride ?: BuildConfig.VAULT_TOTP_SECRET)
            .trim()
            .uppercase()
            .replace(" ", "")
            .replace("-", "")
        if (raw.isEmpty() || raw == "UNCONFIGURED") return ""
        return if (raw.length >= 16 && raw.all { it in "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567=" }) raw else ""
    }

    fun readState(currentlyUnlocked: Boolean): VaultState {
        val totpOk = configuredTotpSecret().isNotEmpty()
        val hashOk = configuredHashHex().isNotEmpty()
        val lockedForever = prefs.getBoolean(KEY_LOCKED_FOREVER, false)
        return VaultState(
            isTotpConfigured = totpOk,
            isHashConfigured = hashOk,
            isUnlocked = (totpOk || hashOk) && currentlyUnlocked && !lockedForever,
            isPermanentlyLocked = lockedForever,
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        )
    }

    fun generateSecretCode64(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyAndUnlock(
        input: String,
        epochSeconds: Long = System.currentTimeMillis() / 1000L
    ): UnlockResult {
        if (prefs.getBoolean(KEY_LOCKED_FOREVER, false)) {
            return UnlockResult.PermanentlyLocked
        }
        val totpSecret = configuredTotpSecret()
        val expectedHash = configuredHashHex()
        if (totpSecret.isEmpty() && expectedHash.isEmpty()) {
            return UnlockResult.NotConfigured
        }

        val normalized = input.trim().replace(" ", "")

        // 1. Check 6-digit Google Authenticator TOTP code (±1 step for clock skew)
        if (totpSecret.isNotEmpty() && normalized.length == VaultState.REQUIRED_TOTP_LENGTH && normalized.all { it.isDigit() }) {
            val matched = (-1L..1L).any { offset ->
                val expected = TotpGenerator.generateCode(
                    base32Secret = totpSecret,
                    epochSeconds = epochSeconds + (offset * 30L)
                )
                MessageDigest.isEqual(
                    expected.toByteArray(Charsets.US_ASCII),
                    normalized.toByteArray(Charsets.US_ASCII)
                )
            }
            return if (matched) {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).apply()
                UnlockResult.Success
            } else {
                recordFailure()
            }
        }

        // 2. Check 64-character owner secret code via SHA-256
        if (expectedHash.isNotEmpty() && normalized.length == VaultState.REQUIRED_CODE_LENGTH) {
            val candidate = sha256Hex(normalized)
            return if (MessageDigest.isEqual(
                    expectedHash.toByteArray(Charsets.US_ASCII),
                    candidate.toByteArray(Charsets.US_ASCII)
                )
            ) {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0).apply()
                UnlockResult.Success
            } else {
                recordFailure()
            }
        }

        val expectedHint = when {
            totpSecret.isNotEmpty() && expectedHash.isNotEmpty() -> "6 цифр (Google Authenticator) или 64 символа"
            totpSecret.isNotEmpty() -> "6 цифр из Google Authenticator"
            else -> "64 символа"
        }
        return UnlockResult.WrongLength(normalized.length, expectedHint)
    }

    private fun recordFailure(): UnlockResult {
        val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        return if (attempts >= VaultState.MAX_ATTEMPTS) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, attempts)
                .putBoolean(KEY_LOCKED_FOREVER, true)
                .apply()
            UnlockResult.PermanentlyLocked
        } else {
            prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply()
            UnlockResult.WrongCode(VaultState.MAX_ATTEMPTS - attempts)
        }
    }

    companion object {
        private const val PREFS_NAME = "clashflow_owner_vault_prefs"
        private const val KEY_FAILED_ATTEMPTS = "vault_failed_attempts"
        private const val KEY_LOCKED_FOREVER = "vault_locked_forever"
    }
}

/**
 * RFC 6238 TOTP generator fully compatible with Google Authenticator (HMAC-SHA1, 6 digits, 30s).
 */
object TotpGenerator {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private val random = SecureRandom()

    fun generateBase32Secret(byteLength: Int = 20): String {
        val bytes = ByteArray(byteLength)
        random.nextBytes(bytes)
        return encodeBase32(bytes)
    }

    fun generateCode(
        base32Secret: String,
        epochSeconds: Long = System.currentTimeMillis() / 1000L,
        periodSeconds: Long = 30L,
        digits: Int = 6
    ): String {
        val key = decodeBase32(base32Secret)
        if (key.isEmpty()) return "000000"
        val counter = epochSeconds / periodSeconds
        val data = ByteBuffer.allocate(8).putLong(counter).array()

        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(data)

        val offset = hash[hash.lastIndex].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        val modulus = Math.pow(10.0, digits.toDouble()).toInt()
        return (binary % modulus).toString().padStart(digits, '0')
    }

    fun secondsRemaining(epochSeconds: Long = System.currentTimeMillis() / 1000L, period: Long = 30L): Int {
        return (period - (epochSeconds % period)).toInt()
    }

    fun buildOtpAuthUri(label: String, secret: String, issuer: String = "ClashFlow"): String {
        val safeIssuer = java.net.URLEncoder.encode(issuer, "UTF-8").replace("+", "%20")
        val safeLabel = java.net.URLEncoder.encode(label.ifBlank { "Access" }, "UTF-8").replace("+", "%20")
        val cleanSecret = secret.replace(" ", "").uppercase()
        return "otpauth://totp/$safeIssuer:$safeLabel?secret=$cleanSecret&issuer=$safeIssuer&algorithm=SHA1&digits=6&period=30"
    }

    fun encodeBase32(data: ByteArray): String {
        val out = StringBuilder()
        var buffer = 0
        var bitsLeft = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                out.append(BASE32_ALPHABET[(buffer shr bitsLeft) and 0x1F])
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32_ALPHABET[(buffer shl (5 - bitsLeft)) and 0x1F])
        }
        return out.toString()
    }

    fun decodeBase32(input: String): ByteArray {
        val cleaned = input.uppercase().replace("=", "").replace(" ", "").replace("-", "")
        if (cleaned.isEmpty()) return ByteArray(0)
        val out = mutableListOf<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (ch in cleaned) {
            val value = BASE32_ALPHABET.indexOf(ch)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
