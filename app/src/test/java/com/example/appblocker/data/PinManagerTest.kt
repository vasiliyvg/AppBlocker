package com.example.appblocker.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for [PinManager].
 *
 * Robolectric provides a simulated Android environment so SharedPreferences
 * works without a real device or emulator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class PinManagerTest {

    private lateinit var context: Context
    private lateinit var pinManager: PinManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        pinManager = PinManager(context)
        // Start each test with a clean state
        pinManager.clearPin()
    }

    // ── isPinSet ─────────────────────────────────────────────────────────────

    @Test
    fun `isPinSet returns false when no PIN has been set`() {
        assertFalse(pinManager.isPinSet)
    }

    @Test
    fun `isPinSet returns true after a PIN is set`() {
        pinManager.setPin("1234")
        assertTrue(pinManager.isPinSet)
    }

    @Test
    fun `isPinSet returns false after PIN is cleared`() {
        pinManager.setPin("1234")
        pinManager.clearPin()
        assertFalse(pinManager.isPinSet)
    }

    // ── setPin ───────────────────────────────────────────────────────────────

    @Test
    fun `setPin accepts a PIN of exactly MIN_LENGTH digits`() {
        assertDoesNotThrow { pinManager.setPin("1234") }
    }

    @Test
    fun `setPin accepts a PIN longer than MIN_LENGTH`() {
        assertDoesNotThrow { pinManager.setPin("123456") }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `setPin throws when PIN is shorter than MIN_LENGTH`() {
        pinManager.setPin("123")   // only 3 digits, minimum is 4
    }

    @Test(expected = IllegalArgumentException::class)
    fun `setPin throws when PIN is empty`() {
        pinManager.setPin("")
    }

    // ── verifyPin ────────────────────────────────────────────────────────────

    @Test
    fun `verifyPin returns true for the correct PIN`() {
        pinManager.setPin("1234")
        assertTrue(pinManager.verifyPin("1234"))
    }

    @Test
    fun `verifyPin returns false for a wrong PIN`() {
        pinManager.setPin("1234")
        assertFalse(pinManager.verifyPin("0000"))
    }

    @Test
    fun `verifyPin returns false when no PIN is set`() {
        assertFalse(pinManager.verifyPin("1234"))
    }

    @Test
    fun `verifyPin is case-sensitive for alphanumeric PINs`() {
        pinManager.setPin("abcd")
        assertFalse(pinManager.verifyPin("ABCD"))
    }

    @Test
    fun `verifyPin returns false for a PIN that differs by one digit`() {
        pinManager.setPin("1234")
        assertFalse(pinManager.verifyPin("1235"))
    }

    // ── Security: PIN is never stored in plaintext ────────────────────────────

    @Test
    fun `stored value is not the raw PIN`() {
        val pin = "1234"
        pinManager.setPin(pin)
        // Read raw SharedPreferences value
        val prefs = context.getSharedPreferences("pin_prefs", Context.MODE_PRIVATE)
        val stored = prefs.getString("pin_hash", null)
        assertNotNull(stored)
        assertNotEquals(pin, stored)
    }

    @Test
    fun `stored value is a 64-char hex SHA-256 hash`() {
        pinManager.setPin("1234")
        val prefs = context.getSharedPreferences("pin_prefs", Context.MODE_PRIVATE)
        val stored = prefs.getString("pin_hash", null)!!
        // SHA-256 produces 32 bytes → 64 hex characters
        assertEquals(64, stored.length)
        assertTrue(stored.all { it.isDigit() || it in 'a'..'f' })
    }

    @Test
    fun `two different PINs produce different hashes`() {
        pinManager.setPin("1234")
        val prefs = context.getSharedPreferences("pin_prefs", Context.MODE_PRIVATE)
        val hash1 = prefs.getString("pin_hash", null)!!

        pinManager.setPin("5678")
        val hash2 = prefs.getString("pin_hash", null)!!

        assertNotEquals(hash1, hash2)
    }

    @Test
    fun `same PIN always produces the same hash (deterministic)`() {
        pinManager.setPin("1234")
        val prefs = context.getSharedPreferences("pin_prefs", Context.MODE_PRIVATE)
        val hash1 = prefs.getString("pin_hash", null)!!

        pinManager.setPin("1234")
        val hash2 = prefs.getString("pin_hash", null)!!

        assertEquals(hash1, hash2)
    }

    // ── clearPin ─────────────────────────────────────────────────────────────

    @Test
    fun `clearPin makes verifyPin return false`() {
        pinManager.setPin("1234")
        pinManager.clearPin()
        assertFalse(pinManager.verifyPin("1234"))
    }

    @Test
    fun `clearPin on an already-clear manager does not throw`() {
        assertDoesNotThrow { pinManager.clearPin() }
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private fun assertDoesNotThrow(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            fail("Expected no exception but got: ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
