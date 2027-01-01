package com.example.kasir.cloud

import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Manages the dedicated Judes Kasir local account (Outlet ID + salted PBKDF2 password hash).
 * No password is ever hardcoded in source code; the owner claims/sets the password on first run.
 */
class KasirAuthManager(
    private val prefs: SharedPreferences,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    fun isAccountConfigured(): Boolean {
        val id = prefs.getString(KEY_KASIR_ID, null)
        val salt = prefs.getString(KEY_PASSWORD_SALT, null)
        val hash = prefs.getString(KEY_PASSWORD_HASH, null)
        return !id.isNullOrBlank() && !salt.isNullOrBlank() && !hash.isNullOrBlank()
    }

    fun getConfiguredKasirId(): String =
        prefs.getString(KEY_KASIR_ID, null)?.trim().orEmpty().ifEmpty { DEFAULT_SUGGESTED_ID }

    fun isLoggedIn(): Boolean =
        isAccountConfigured() && prefs.getBoolean(KEY_LOGGED_IN, false)

    fun remainingLockoutSeconds(): Long {
        val lockedUntil = prefs.getLong(KEY_LOCKED_UNTIL_MS, 0L)
        val remainingMs = lockedUntil - clockMs()
        return if (remainingMs > 0L) (remainingMs + 999L) / 1000L else 0L
    }

    fun setupAccount(rawId: String, rawPassword: String): Result<String> {
        val cleanId = rawId.trim().replace(Regex("\\s+"), " ").take(48)
        if (cleanId.length < 3) {
            return Result.failure(IllegalArgumentException("ID Kasir minimal 3 karakter."))
        }
        if (rawPassword.length < MIN_PASSWORD_LENGTH) {
            return Result.failure(IllegalArgumentException("Password minimal $MIN_PASSWORD_LENGTH karakter."))
        }
        saveCredentials(cleanId, rawPassword)
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, true)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .remove(KEY_LOCKED_UNTIL_MS)
            .apply()
        return Result.success(cleanId)
    }

    fun verifyAndLogin(rawId: String, rawPassword: String): Result<String> {
        if (!isAccountConfigured()) {
            return Result.failure(IllegalStateException("Akun kasir belum diaktifkan."))
        }
        val waitSec = remainingLockoutSeconds()
        if (waitSec > 0L) {
            return Result.failure(IllegalStateException("Terlalu banyak percobaan salah. Coba lagi dalam $waitSec detik."))
        }

        val expectedId = prefs.getString(KEY_KASIR_ID, "").orEmpty().trim()
        val cleanInputId = rawId.trim().replace(Regex("\\s+"), " ")
        val idMatches = expectedId.equals(cleanInputId, ignoreCase = true)
        val passwordMatches = verifyPasswordInternal(rawPassword)

        if (!idMatches || !passwordMatches) {
            val fails = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            val editor = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, fails)
            if (fails >= MAX_FAILED_ATTEMPTS) {
                editor.putLong(KEY_LOCKED_UNTIL_MS, clockMs() + LOCKOUT_DURATION_MS)
                editor.putInt(KEY_FAILED_ATTEMPTS, 0)
                editor.apply()
                return Result.failure(IllegalStateException("Terlalu banyak percobaan salah. Tunggu 30 detik lalu coba lagi."))
            }
            editor.apply()
            return Result.failure(IllegalArgumentException("ID Kasir atau Password salah."))
        }

        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, true)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .remove(KEY_LOCKED_UNTIL_MS)
            .apply()
        return Result.success(expectedId)
    }

    fun changeCredentials(currentPassword: String, newRawId: String, newPassword: String): Result<String> {
        if (!isAccountConfigured()) {
            return setupAccount(newRawId, newPassword)
        }
        if (!verifyPasswordInternal(currentPassword)) {
            return Result.failure(IllegalArgumentException("Password saat ini tidak cocok."))
        }
        val cleanId = newRawId.trim().replace(Regex("\\s+"), " ").take(48)
        if (cleanId.length < 3) {
            return Result.failure(IllegalArgumentException("ID Kasir minimal 3 karakter."))
        }
        if (newPassword.length < MIN_PASSWORD_LENGTH) {
            return Result.failure(IllegalArgumentException("Password baru minimal $MIN_PASSWORD_LENGTH karakter."))
        }
        saveCredentials(cleanId, newPassword)
        return Result.success(cleanId)
    }

    fun logout() {
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, false)
            .apply()
    }

    private fun saveCredentials(cleanId: String, password: String) {
        val salt = ByteArray(SALT_LENGTH_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = hashPassword(password, salt)
        prefs.edit()
            .putString(KEY_KASIR_ID, cleanId)
            .putString(KEY_PASSWORD_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PASSWORD_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    private fun verifyPasswordInternal(password: String): Boolean {
        if (password.isEmpty()) return false
        val saltEncoded = prefs.getString(KEY_PASSWORD_SALT, null) ?: return false
        val hashEncoded = prefs.getString(KEY_PASSWORD_HASH, null) ?: return false
        return try {
            val salt = Base64.decode(saltEncoded, Base64.NO_WRAP)
            val expectedHash = Base64.decode(hashEncoded, Base64.NO_WRAP)
            val actualHash = hashPassword(password, salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        return try {
            val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } catch (_: Exception) {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.update(password.toByteArray(Charsets.UTF_8))
            digest.digest()
        }
    }

    companion object {
        const val PREFS_NAME = "judes_kasir_auth"
        const val DEFAULT_SUGGESTED_ID = "BAKMIE JUDES CHB"
        const val MIN_PASSWORD_LENGTH = 4

        private const val KEY_KASIR_ID = "kasir_id"
        private const val KEY_PASSWORD_SALT = "kasir_password_salt"
        private const val KEY_PASSWORD_HASH = "kasir_password_hash"
        private const val KEY_LOGGED_IN = "kasir_logged_in"
        private const val KEY_FAILED_ATTEMPTS = "kasir_failed_attempts"
        private const val KEY_LOCKED_UNTIL_MS = "kasir_locked_until_ms"

        private const val SALT_LENGTH_BYTES = 16
        private const val PBKDF2_ITERATIONS = 100_000
        private const val KEY_LENGTH_BITS = 256
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 30_000L
    }
}
