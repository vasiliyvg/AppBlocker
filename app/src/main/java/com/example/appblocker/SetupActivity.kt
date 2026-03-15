package com.example.appblocker

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.example.appblocker.data.PinManager
import com.example.appblocker.databinding.ActivitySetupBinding

/**
 * First-run PIN creation screen.
 *
 * Flow:
 *  1. ENTER  — user enters a 4-digit PIN
 *  2. CONFIRM — user re-enters; if they match the PIN is saved and
 *               MainActivity opens; if not, restart from step 1
 */
class SetupActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySetupBinding
    private lateinit var pinManager: PinManager

    private enum class Step { ENTER, CONFIRM }

    private var step = Step.ENTER
    private val enteredPin = StringBuilder()
    private var firstPin = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySetupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        pinManager = PinManager(this)
        setupNumpad()
        updateUi()
    }

    // ── Numpad ───────────────────────────────────────────────────────────────

    private fun setupNumpad() = with(binding.numpad) {
        listOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9)
            .forEachIndexed { i, btn -> btn.setOnClickListener { appendDigit(i.toString()) } }
        btnDelete.setOnClickListener { deleteLastDigit() }
        btnDelete.setOnLongClickListener { clearCurrent(); true }
    }

    private fun appendDigit(digit: String) {
        if (enteredPin.length >= PIN_LENGTH) return
        enteredPin.append(digit)
        updateDots()
        if (enteredPin.length == PIN_LENGTH) onPinComplete()
    }

    private fun deleteLastDigit() {
        if (enteredPin.isNotEmpty()) {
            enteredPin.deleteCharAt(enteredPin.length - 1)
            updateDots()
        }
    }

    private fun clearCurrent() {
        enteredPin.clear()
        updateDots()
    }

    // ── Step logic ───────────────────────────────────────────────────────────

    private fun onPinComplete() {
        when (step) {
            Step.ENTER -> {
                firstPin = enteredPin.toString()
                enteredPin.clear()
                step = Step.CONFIRM
                updateUi()
            }
            Step.CONFIRM -> {
                if (enteredPin.toString() == firstPin) {
                    pinManager.setPin(firstPin)
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                } else {
                    binding.tvStatus.text = getString(R.string.pins_do_not_match)
                    binding.tvStatus.visibility = View.VISIBLE
                    enteredPin.clear()
                    firstPin = ""
                    step = Step.ENTER
                    updateUi()
                }
            }
        }
    }

    // ── UI helpers ───────────────────────────────────────────────────────────

    private fun updateUi() {
        binding.tvTitle.text = when (step) {
            Step.ENTER   -> getString(R.string.setup_enter_pin)
            Step.CONFIRM -> getString(R.string.setup_confirm_pin)
        }
        if (step == Step.ENTER) binding.tvStatus.visibility = View.INVISIBLE
        updateDots()
    }

    private fun updateDots() {
        val filled = enteredPin.length
        listOf(binding.dot1, binding.dot2, binding.dot3, binding.dot4)
            .forEachIndexed { i, dot -> dot.isSelected = i < filled }
    }

    companion object {
        private const val PIN_LENGTH = 4
    }
}
