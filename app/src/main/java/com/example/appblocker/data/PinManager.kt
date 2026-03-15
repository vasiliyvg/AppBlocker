package com.example.appblocker.data

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest

/**
 * Manages PIN storage and verification.
 * The PIN is stored as a SHA-256 hash — never in plaintext.
 */
class PinManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns true if a PIN has already been configured. */
    val isPinSet: Boolean
        get() = prefs.contains(KEY_PIN_HASH)

    /**
     * Saves a new PIN (stores only its SHA-256 hash).
     * @throws IllegalArgumentException if the PIN is shorter than [MIN_LENGTH].
     */
    fun setPin(pin: String) {
        require(pin.length >= MIN_LENGTH) { "PIN must be at least $MIN_LENGTH digits" }
        prefs.edit { putString(KEY_PIN_HASH, hash(pin)) }
    }

    /**
     * Verifies a candidate PIN against the stored hash.
     * Returns false when no PIN has been set yet.
     */
    fun verifyPin(candidate: String): Boolean {
        val stored = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return hash(candidate) == stored
    }

    /** Removes the stored PIN hash (used by the change-PIN flow). */
    fun clearPin() {
        prefs.edit { remove(KEY_PIN_HASH) }
    }

    // ── Internal ─────────────────────────────────────────────────────────────

    private fun hash(input: String): String {
        val bytes = MessageDigest
            .getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME  = "pin_prefs"
        private const val KEY_PIN_HASH = "pin_hash"
        const val MIN_LENGTH = 4
    }
}
