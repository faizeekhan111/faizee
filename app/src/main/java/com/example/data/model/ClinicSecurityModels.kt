package com.example.data.model

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

enum class AutoLockTimeout(val key: String, val millis: Long) {
    IMMEDIATE("IMMEDIATE", 0L),
    ONE_MINUTE("ONE_MINUTE", 60_000L),
    FIVE_MINUTES("FIVE_MINUTES", 300_000L);

    companion object {
        fun fromKey(raw: String?): AutoLockTimeout {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: IMMEDIATE
        }
    }
}

data class SecuritySettings(
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometricEnabled: Boolean = true,
    val lockAccountsOnly: Boolean = false,
    val blockScreenshots: Boolean = false,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.IMMEDIATE,
) {
    val isConfigured: Boolean
        get() = pinEnabled && pinHash.isNotBlank() && pinSalt.isNotBlank()
}

object PinSecurityUtil {
    const val PIN_LENGTH = 4
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 30_000L

    private val secureRandom = SecureRandom()

    fun isValidPin(pin: String): Boolean {
        return pin.length == PIN_LENGTH && pin.all { it.isDigit() }
    }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        val hashed = digest.digest(input)
        return Base64.encodeToString(hashed, Base64.NO_WRAP)
    }

    fun verifyPin(inputPin: String, storedSalt: String, storedHash: String): Boolean {
        if (!isValidPin(inputPin) || storedSalt.isBlank() || storedHash.isBlank()) return false
        val computed = hashPin(inputPin, storedSalt).toByteArray(Charsets.UTF_8)
        val expected = storedHash.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(computed, expected)
    }
}
