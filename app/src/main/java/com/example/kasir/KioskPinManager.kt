package com.example.kasir

import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

class KioskPinManager(private val prefs: SharedPreferences) {

    fun hasPin(): Boolean {
        val hash = prefs.getString(KasirConfig.KEY_KIOSK_PIN_HASH, null)
        val salt = prefs.getString(KasirConfig.KEY_KIOSK_PIN_SALT, null)
        return !hash.isNullOrEmpty() && !salt.isNullOrEmpty()
    }

    fun setPin(pin: String) {
        val saltBytes = ByteArray(SALT_LENGTH_BYTES)
        SecureRandom().nextBytes(saltBytes)
        val hashBytes = hashPin(pin, saltBytes)
        prefs.edit()
            .putString(KasirConfig.KEY_KIOSK_PIN_SALT, Base64.encodeToString(saltBytes, Base64.NO_WRAP))
            .putString(KasirConfig.KEY_KIOSK_PIN_HASH, Base64.encodeToString(hashBytes, Base64.NO_WRAP))
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltEncoded = prefs.getString(KasirConfig.KEY_KIOSK_PIN_SALT, null) ?: return false
        val expectedHashEncoded = prefs.getString(KasirConfig.KEY_KIOSK_PIN_HASH, null) ?: return false
        return try {
            val saltBytes = Base64.decode(saltEncoded, Base64.NO_WRAP)
            val expectedBytes = Base64.decode(expectedHashEncoded, Base64.NO_WRAP)
            val actualBytes = hashPin(pin, saltBytes)
            MessageDigest.isEqual(expectedBytes, actualBytes)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun clearPin() {
        prefs.edit()
            .remove(KasirConfig.KEY_KIOSK_PIN_SALT)
            .remove(KasirConfig.KEY_KIOSK_PIN_HASH)
            .putBoolean(KasirConfig.KEY_KIOSK_LOCKED, false)
            .apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    private companion object {
        const val SALT_LENGTH_BYTES = 16
    }
}
