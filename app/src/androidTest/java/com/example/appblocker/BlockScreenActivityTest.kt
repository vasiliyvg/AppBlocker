package com.example.appblocker

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import androidx.test.filters.MediumTest
import com.example.appblocker.data.PinManager
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented UI tests for [BlockScreenActivity].
 *
 * These run on a real device or emulator. They verify:
 *   - The blocked app label is shown correctly
 *   - Correct PIN dismisses the screen
 *   - Wrong PIN shows an error and keeps the screen open
 *   - Dot indicators fill as digits are entered
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class BlockScreenActivityTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var pinManager: PinManager

    companion object {
        private const val TEST_PIN            = "1234"
        private const val WRONG_PIN           = "0000"
        private const val BLOCKED_PKG         = "com.google.android.calculator"
    }

    @Before
    fun setUp() {
        pinManager = PinManager(context)
        pinManager.setPin(TEST_PIN)
    }

    @After
    fun tearDown() {
        pinManager.clearPin()
    }

    private fun launchBlockScreen(): ActivityScenario<BlockScreenActivity> {
        val intent = Intent(context, BlockScreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, BLOCKED_PKG)
        }
        return ActivityScenario.launch(intent)
    }

    // ── Layout visibility ─────────────────────────────────────────────────────

    @Test
    fun blockScreenTitle_isDisplayed() {
        launchBlockScreen().use {
            onView(withText(R.string.block_screen_title))
                .check(matches(isDisplayed()))
        }
    }

    @Test
    fun blockedAppLabel_isDisplayed() {
        launchBlockScreen().use {
            // The label reads "Blocked: Calculator" (or package name as fallback)
            onView(withId(R.id.tv_blocked_app))
                .check(matches(isDisplayed()))
        }
    }

    @Test
    fun allNumpadButtons_areDisplayed() {
        launchBlockScreen().use {
            listOf(
                R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3,
                R.id.btn4, R.id.btn5, R.id.btn6, R.id.btn7,
                R.id.btn8, R.id.btn9, R.id.btn_delete
            ).forEach { id ->
                onView(withId(id)).check(matches(isDisplayed()))
            }
        }
    }

    @Test
    fun errorLabel_isNotVisibleInitially() {
        launchBlockScreen().use {
            onView(withId(R.id.tv_error))
                .check(matches(withEffectiveVisibility(Visibility.INVISIBLE)))
        }
    }

    // ── Entering digits ───────────────────────────────────────────────────────

    @Test
    fun enteringDigits_fillsDotsProgressively() {
        launchBlockScreen().use {
            // After pressing 1 → dot1 should be selected (filled)
            onView(withId(R.id.btn1)).perform(click())
            onView(withId(R.id.dot1)).check(matches(isSelected()))
            onView(withId(R.id.dot2)).check(matches(isNotSelected()))
        }
    }

    @Test
    fun deleteButton_removesLastDigit() {
        launchBlockScreen().use {
            onView(withId(R.id.btn1)).perform(click())
            onView(withId(R.id.btn2)).perform(click())
            onView(withId(R.id.btn_delete)).perform(click())
            // After delete, only dot1 should be filled
            onView(withId(R.id.dot1)).check(matches(isSelected()))
            onView(withId(R.id.dot2)).check(matches(isNotSelected()))
        }
    }

    // ── Wrong PIN ─────────────────────────────────────────────────────────────

    @Test
    fun wrongPin_showsErrorMessage() {
        launchBlockScreen().use {
            enterPin(WRONG_PIN)
            onView(withId(R.id.tv_error))
                .check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
        }
    }

    @Test
    fun wrongPin_keepsBlockScreenOpen() {
        launchBlockScreen().use { scenario ->
            enterPin(WRONG_PIN)
            // Activity must still be in the RESUMED state
            assertEquals(
                androidx.lifecycle.Lifecycle.State.RESUMED,
                scenario.state
            )
        }
    }

    @Test
    fun wrongPin_clearsPinDotsForRetry() {
        launchBlockScreen().use {
            enterPin(WRONG_PIN)
            // All dots should be empty after a wrong PIN
            onView(withId(R.id.dot1)).check(matches(isNotSelected()))
            onView(withId(R.id.dot2)).check(matches(isNotSelected()))
            onView(withId(R.id.dot3)).check(matches(isNotSelected()))
            onView(withId(R.id.dot4)).check(matches(isNotSelected()))
        }
    }

    // ── Correct PIN ───────────────────────────────────────────────────────────

    @Test
    fun correctPin_dismissesBlockScreen() {
        launchBlockScreen().use { scenario ->
            enterPin(TEST_PIN)
            // Activity should be DESTROYED (finished) after correct PIN
            assertEquals(
                androidx.lifecycle.Lifecycle.State.DESTROYED,
                scenario.state
            )
        }
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    /**
     * Taps the numpad buttons for each digit in [pin].
     * The buttons are btn0..btn9 where btnN displays digit N.
     */
    private fun enterPin(pin: String) {
        val buttonIds = mapOf(
            '0' to R.id.btn0, '1' to R.id.btn1, '2' to R.id.btn2,
            '3' to R.id.btn3, '4' to R.id.btn4, '5' to R.id.btn5,
            '6' to R.id.btn6, '7' to R.id.btn7, '8' to R.id.btn8,
            '9' to R.id.btn9
        )
        pin.forEach { digit ->
            buttonIds[digit]?.let { onView(withId(it)).perform(click()) }
        }
    }
}
