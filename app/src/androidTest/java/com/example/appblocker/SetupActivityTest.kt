package com.example.appblocker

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
 * Instrumented UI tests for [SetupActivity].
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class SetupActivityTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var pinManager: PinManager

    @Before
    fun setUp() {
        pinManager = PinManager(context)
        pinManager.clearPin()  // ensure no PIN is set so SetupActivity launches clean
    }

    @After
    fun tearDown() {
        pinManager.clearPin()
    }

    // ── Initial state ─────────────────────────────────────────────────────────

    @Test
    fun setupScreen_showsEnterPinTitle() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            onView(withId(R.id.tv_title))
                .check(matches(withText(R.string.setup_enter_pin)))
        }
    }

    @Test
    fun setupScreen_dotsAreEmptyInitially() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            onView(withId(R.id.dot1)).check(matches(isNotSelected()))
            onView(withId(R.id.dot2)).check(matches(isNotSelected()))
            onView(withId(R.id.dot3)).check(matches(isNotSelected()))
            onView(withId(R.id.dot4)).check(matches(isNotSelected()))
        }
    }

    // ── PIN entry step ────────────────────────────────────────────────────────

    @Test
    fun enteringFourDigits_advancesToConfirmStep() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            enterPin("1234")
            onView(withId(R.id.tv_title))
                .check(matches(withText(R.string.setup_confirm_pin)))
        }
    }

    @Test
    fun confirmStep_dotsAreEmptyAfterAdvancing() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            enterPin("1234")
            // Now on confirm step — dots should be reset
            onView(withId(R.id.dot1)).check(matches(isNotSelected()))
        }
    }

    // ── Mismatch ──────────────────────────────────────────────────────────────

    @Test
    fun mismatchedConfirmPin_showsErrorAndResetsToEnterStep() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            enterPin("1234")           // enter step
            enterPin("5678")           // confirm step — different PIN
            onView(withId(R.id.tv_status))
                .check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
            // Should go back to the enter step
            onView(withId(R.id.tv_title))
                .check(matches(withText(R.string.setup_enter_pin)))
        }
    }

    // ── Matching PINs → saved ─────────────────────────────────────────────────

    @Test
    fun matchingPins_savesPinSuccessfully() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            enterPin("1234")
            enterPin("1234")
            // After a successful setup the PIN should be stored
            assertTrue(pinManager.isPinSet)
            assertTrue(pinManager.verifyPin("1234"))
        }
    }

    // ── Delete button ─────────────────────────────────────────────────────────

    @Test
    fun deleteButton_removesLastEnteredDigit() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            onView(withId(R.id.btn1)).perform(click())
            onView(withId(R.id.btn2)).perform(click())
            onView(withId(R.id.btn_delete)).perform(click())
            onView(withId(R.id.dot1)).check(matches(isSelected()))
            onView(withId(R.id.dot2)).check(matches(isNotSelected()))
        }
    }

    @Test
    fun deleteOnEmptyInput_doesNotCrash() {
        ActivityScenario.launch(SetupActivity::class.java).use {
            try {
                onView(withId(R.id.btn_delete)).perform(click())
            } catch (e: Exception) {
                org.junit.Assert.fail("Delete on empty PIN should not crash: ${e.message}")
            }
        }
    }

    // ── Helper ────────────────────────────────────────────────────────────────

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
