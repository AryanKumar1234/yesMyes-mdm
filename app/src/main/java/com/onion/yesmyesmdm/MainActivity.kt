package com.onion.yesmyesmdm

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private var helpTapCount = 0
    private var helpWindowStart = 0L
    private val helpTapTarget = 6
    private val helpWindowMs = 2500L
    private var waStatus: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        showLauncher()
        ensureCommandListener()
    }

    override fun onResume() {
        super.onResume()
        updateWaStatus()
    }

    private fun ensureCommandListener() {
        CommandService.start(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } catch (_: Exception) {
            }
        }
    }

    private fun updateWaStatus() {
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val granted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        waStatus?.text = when {
            !prefs.getBoolean("use_whatsapp", false) -> ""
            granted -> "Notification access granted — WhatsApp forwarding active."
            else -> "Notification access NOT granted. Tap the button below."
        }
    }

    private fun showLauncher() {
        helpTapCount = 0
        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val isOwner = dpm.isDeviceOwnerApp(packageName)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(48, 48, 48, 48)
        }
        val title = TextView(this).apply {
            text = "Find Hub"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(0, 0, 0, 32)
        }
        val ownerLine = TextView(this).apply {
            text = if (isOwner) "Device Owner: active" else "Device Owner: not set"
            setTextColor(if (isOwner) 0xFF8FE38F.toInt() else 0xFFE0A030.toInt())
            textSize = 14f
            setPadding(0, 0, 0, 24)
        }
        val hint = TextView(this).apply {
            text = "Tap Help 6 times quickly to open settings"
            setTextColor(0xFFAAAAAA.toInt())
            textSize = 14f
            setPadding(0, 0, 0, 24)
        }
        val ownerBtn = Button(this).apply {
            text = "Device Owner setup"
            setOnClickListener { OwnerSetupUi.show(this@MainActivity) { showLauncher() } }
        }
        val help = Button(this).apply {
            text = "Help"
            setOnClickListener {
                val now = System.currentTimeMillis()
                if (now - helpWindowStart > helpWindowMs) {
                    helpTapCount = 0
                    helpWindowStart = now
                }
                helpTapCount++
                if (helpTapCount >= helpTapTarget) {
                    helpTapCount = 0
                    showSettings()
                }
            }
        }
        root.addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(ownerLine, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(hint, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(ownerBtn, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(help, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(root)
    }

    private fun showSettings() {
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        fun label(t: String) = TextView(this).apply {
            text = t
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, pad, 0, pad / 4)
        }

        val deviceNameField = EditText(this).apply {
            hint = "Device name"
            setText(prefs.getString("device_name", ""))
        }

        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val isOwner = dpm.isDeviceOwnerApp(packageName)
        val doStatus = TextView(this).apply {
            text = if (isOwner)
                "✅ Device Owner active — /update installs silently"
            else
                "⚠️ Not Device Owner — /update needs one confirm on device"
            setTextColor(if (isOwner) 0xFF2E7D32.toInt() else 0xFFE0A030.toInt())
            textSize = 13f
            setPadding(0, 0, 0, pad / 2)
        }
        val claim = Button(this).apply {
            text = "Device Owner setup"
            setOnClickListener { OwnerSetupUi.show(this@MainActivity) { showSettings() } }
        }

        val useNtfyBox = CheckBox(this).apply {
            text = "Forward via ntfy.sh"
            isChecked = prefs.getBoolean("use_ntfy", false)
        }
        val ntfyTopicField = EditText(this).apply {
            hint = "ntfy topic"
            setText(prefs.getString("ntfy_topic", ""))
        }

        val useTelegramBox = CheckBox(this).apply {
            text = "Forward via Telegram"
            isChecked = prefs.getBoolean("use_telegram", false)
        }
        val tokenField = EditText(this).apply {
            hint = "Bot token"
            setText(prefs.getString("bot_token", ""))
        }
        val chatIdField = EditText(this).apply {
            hint = "Chat ID"
            setText(prefs.getString("chat_id", ""))
        }

        val useSmsBox = CheckBox(this).apply {
            text = "Forward via SMS"
            isChecked = prefs.getBoolean("use_sms", false)
        }
        val smsTargetField = EditText(this).apply {
            hint = "SMS target number"
            setText(prefs.getString("sms_target", ""))
        }

        val useWhatsAppBox = CheckBox(this).apply {
            text = "Forward WhatsApp notifications"
            isChecked = prefs.getBoolean("use_whatsapp", false)
        }
        val waGrant = Button(this).apply {
            text = "Grant notification access"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        waStatus = TextView(this).apply { textSize = 13f }

        val toggle = CheckBox(this).apply {
            text = "Forwarding enabled"
            isChecked = prefs.getBoolean("enabled", false)
        }

        val status = TextView(this).apply { textSize = 13f }

        val save = Button(this).apply { text = "Save" }
        save.setOnClickListener {
            prefs.edit()
                .putString("device_name", deviceNameField.text.toString().trim())
                .putBoolean("use_ntfy", useNtfyBox.isChecked)
                .putString("ntfy_topic", ntfyTopicField.text.toString().trim())
                .putBoolean("use_telegram", useTelegramBox.isChecked)
                .putString("bot_token", tokenField.text.toString().trim())
                .putString("chat_id", chatIdField.text.toString().trim())
                .putBoolean("use_sms", useSmsBox.isChecked)
                .putString("sms_target", smsTargetField.text.toString().trim())
                .putBoolean("use_whatsapp", useWhatsAppBox.isChecked)
                .putBoolean("enabled", toggle.isChecked)
                .apply()
            val name = TelegramSender.effectiveDeviceName(this)
            if (useTelegramBox.isChecked) {
                TelegramSender.announce(
                    tokenField.text.toString().trim(),
                    chatIdField.text.toString().trim(),
                    name,
                    toggle.isChecked
                )
            }
            if (useNtfyBox.isChecked) {
                val topic = ntfyTopicField.text.toString().trim()
                if (topic.isNotEmpty()) NtfySender.announce(topic, name, toggle.isChecked)
            }
            ensureCommandListener()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        }

        val test = Button(this).apply { text = "Send test" }
        test.setOnClickListener {
            val name = TelegramSender.effectiveDeviceName(this)
            if (useTelegramBox.isChecked) {
                TelegramSender.send(
                    tokenField.text.toString().trim(),
                    chatIdField.text.toString().trim(),
                    "✅ Test ($name)"
                ) { ok, msg -> runOnUiThread { status.text = "Telegram: ${if (ok) "OK" else msg}" } }
            }
            if (useNtfyBox.isChecked) {
                val topic = ntfyTopicField.text.toString().trim()
                if (topic.isNotEmpty()) {
                    NtfySender.send(topic, "✅ Test ($name)", title = name) { ok, msg ->
                        runOnUiThread {
                            status.text = (status.text.toString() + "\nntfy: ${if (ok) "OK" else msg}").trim()
                        }
                    }
                }
            }
        }

        val updateBtn = Button(this).apply { text = "Check / install update now" }
        updateBtn.setOnClickListener {
            status.text = "Checking for update…"
            UpdateInstaller.checkAndInstallAsync(this) { msg ->
                runOnUiThread { status.text = msg }
            }
        }

        val hide = Button(this).apply {
            text = "Hide settings"
            setOnClickListener { showLauncher() }
        }

        listOf(
            label("Device"), deviceNameField, doStatus, claim,
            label("ntfy.sh"), useNtfyBox, ntfyTopicField,
            label("Telegram"), useTelegramBox, tokenField, chatIdField,
            label("SMS"), useSmsBox, smsTargetField,
            label("WhatsApp"), useWhatsAppBox, waGrant, waStatus!!,
            toggle, save, test, updateBtn, hide, status
        ).forEach { root.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }

        setContentView(ScrollView(this).apply { addView(root) })

        val perms = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            ActivityCompat.requestPermissions(this, perms, 1)
        }
        updateWaStatus()

        val name = TelegramSender.effectiveDeviceName(this)
        val enabled = prefs.getBoolean("enabled", false)
        if (prefs.getBoolean("use_telegram", false)) {
            val t = prefs.getString("bot_token", "")?.trim().orEmpty()
            val c = prefs.getString("chat_id", "")?.trim().orEmpty()
            if (t.isNotEmpty() && c.isNotEmpty()) TelegramSender.announce(t, c, name, enabled)
        }
        if (prefs.getBoolean("use_ntfy", false)) {
            val topic = prefs.getString("ntfy_topic", "")?.trim().orEmpty()
            if (topic.isNotEmpty()) NtfySender.announce(topic, name, enabled)
        }
    }
}
