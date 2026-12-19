package com.example.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A direct call can only be started after a visible confirmation tap.
 * CALL_PHONE is requested on demand; permission grant alone never places the call.
 */
class DirectCallConfirmationActivity : Activity() {
    companion object {
        const val EXTRA_TARGET = "com.example.assistant.extra.DIRECT_CALL_TARGET"
        private const val REQUEST_CALL_PHONE = 4107
    }

    private lateinit var numberInput: EditText
    private lateinit var statusText: TextView
    private lateinit var placeCallButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialTarget = intent.getStringExtra(EXTRA_TARGET).orEmpty()
        val initialNumber = initialTarget.takeIf { it.any(Char::isDigit) }.orEmpty()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(28))
            setBackgroundColor(Color.rgb(12, 15, 24))
        }

        val title = TextView(this).apply {
            text = "Confirm phone call"
            textSize = 25f
            setTextColor(Color.WHITE)
        }
        val description = TextView(this).apply {
            text = "Check the number before AURORA places the call. Nothing happens until you confirm."
            textSize = 15f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(10), 0, dp(18))
        }
        numberInput = EditText(this).apply {
            hint = "Enter phone number"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(initialNumber)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        statusText = TextView(this).apply {
            text = if (initialNumber.isBlank()) {
                "For a saved contact name, enter the phone number here. AURORA does not read your contacts for this feature."
            } else {
                "Review the number, then continue."
            }
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(14), 0, dp(14))
        }
        placeCallButton = Button(this).apply {
            text = "Continue"
            setOnClickListener { onPrimaryAction() }
        }
        val dialerButton = Button(this).apply {
            text = "Open dialer instead"
            setOnClickListener { openDialer() }
        }

        root.addView(title, matchWrap())
        root.addView(description, matchWrap())
        root.addView(numberInput, matchWrap())
        root.addView(statusText, matchWrap())
        root.addView(placeCallButton, matchWrap())
        root.addView(dialerButton, matchWrap())
        setContentView(root)
    }

    private fun onPrimaryAction() {
        val number = normalizePhoneNumber(numberInput.text?.toString().orEmpty())
        if (number == null) {
            statusText.text = "Enter a valid phone number with 7 to 15 digits."
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
        ) {
            statusText.text = "AURORA needs permission to place this call. Allow it only if you want to continue."
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQUEST_CALL_PHONE)
            return
        }

        placeCall(number)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CALL_PHONE) return

        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            statusText.text = "Permission granted. Review the number and tap Place call to make the call."
            placeCallButton.text = "Place call"
        } else {
            statusText.text = "Call permission was not granted. You can still use the system dialer."
            placeCallButton.text = "Request permission again"
        }
    }

    private fun placeCall(number: String) {
        val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
        runCatching { startActivity(intent) }
            .onSuccess { finish() }
            .onFailure {
                statusText.text = "Android couldn't start the call. Try the system dialer instead."
                placeCallButton.text = "Try again"
            }
    }

    private fun openDialer() {
        val number = normalizePhoneNumber(numberInput.text?.toString().orEmpty()).orEmpty()
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
        runCatching { startActivity(intent) }
            .onSuccess { finish() }
            .onFailure { statusText.text = "No phone dialer is available on this device." }
    }

    private fun normalizePhoneNumber(raw: String): String? {
        val value = raw.trim().filter { it.isDigit() || it == '+' }
        val digits = value.count(Char::isDigit)
        if (digits !in 7..15) return null
        if (value.count { it == '+' } > 1) return null
        if (value.contains('+') && !value.startsWith('+')) return null
        return value
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        bottomMargin = dp(10)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
