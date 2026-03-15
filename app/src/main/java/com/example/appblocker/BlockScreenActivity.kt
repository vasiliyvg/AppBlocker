package com.example.appblocker

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.example.appblocker.data.PinManager
import com.example.appblocker.databinding.ActivityBlockScreenBinding

/**
 * Full-screen overlay shown on top of a blocked app.
 *
 * The user must enter the correct PIN to dismiss it.
 * Back-press sends the user home instead of back to the blocked app.
 */
class BlockScreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBlockScreenBinding
    private lateinit var pinManager: PinManager

    private val enteredPin = StringBuilder()
    private var failedAttempts = 0

    // ── Lifecycle ────────────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBlockScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        pinManager = PinManager(this)

        // Show which app is blocked
        val blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE).orEmpty()
        if (blockedPackage.isNotEmpty()) {
            val appName = runCatching {
                packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(blockedPackage, 0)
                ).toString()
            }.getOrDefault(blockedPackage)
            binding.tvBlockedApp.text = getString(R.string.blocked_app_label, appName)
        }

        setupNumpad()
        updateDots()
    }

    // ── Back / home handling ─────────────────────────────────────────────────

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() = navigateHome()

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            navigateHome()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun navigateHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        )
    }

    // ── Numpad ───────────────────────────────────────────────────────────────

    private fun setupNumpad() = with(binding.numpad) {
        listOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9)
            .forEachIndexed { i, btn -> btn.setOnClickListener { appendDigit(i.toString()) } }
        btnDelete.setOnClickListener { deleteLastDigit() }
        btnDelete.setOnLongClickListener { clearPin(); true }
    }

    private fun appendDigit(digit: String) {
        if (enteredPin.length >= PIN_LENGTH) return
        enteredPin.append(digit)
        updateDots()
        if (enteredPin.length == PIN_LENGTH) verifyPin()
    }

    private fun deleteLastDigit() {
        if (enteredPin.isNotEmpty()) {
            enteredPin.deleteCharAt(enteredPin.length - 1)
            updateDots()
        }
    }

    private fun clearPin() {
        enteredPin.clear()
        updateDots()
    }

    // ── PIN verification ─────────────────────────────────────────────────────

    private fun verifyPin() {
        if (pinManager.verifyPin(enteredPin.toString())) onCorrectPin() else onWrongPin()
    }

    private fun onCorrectPin() {
        // Notify the service with the package name so it can start the grace
        // period for this specific package. Without the package name the service
        // would only reset activelyBlocking but still re-block on the very next
        // poll cycle because UsageStatsManager still reports the app as foreground.
        val blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE).orEmpty()
        startService(Intent(this, AppBlockerService::class.java).apply {
            action = AppBlockerService.ACTION_APP_UNBLOCKED
            putExtra(AppBlockerService.EXTRA_UNLOCKED_PACKAGE, blockedPackage)
        })
        finish()
    }

    private fun onWrongPin() {
        failedAttempts++
        clearPin()
        binding.tvError.visibility = View.VISIBLE
        binding.tvError.text = getString(R.string.wrong_pin_message, failedAttempts)
        shakeContainer()
    }

    // ── UI helpers ───────────────────────────────────────────────────────────

    private fun updateDots() {
        val filled = enteredPin.length
        listOf(binding.dot1, binding.dot2, binding.dot3, binding.dot4)
            .forEachIndexed { i, dot -> dot.isSelected = i < filled }
        binding.tvError.visibility = View.INVISIBLE
    }

    private fun shakeContainer() {
        binding.pinDotsContainer.animate()
            .translationX(16f).setDuration(50).withEndAction {
                binding.pinDotsContainer.animate()
                    .translationX(-16f).setDuration(50).withEndAction {
                        binding.pinDotsContainer.animate()
                            .translationX(0f).setDuration(50).start()
                    }.start()
            }.start()
    }

    // ── Constants ────────────────────────────────────────────────────────────

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "blocked_package"
        private const val PIN_LENGTH = 4
    }
}
