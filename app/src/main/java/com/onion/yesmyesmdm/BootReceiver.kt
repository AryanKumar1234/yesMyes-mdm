package com.onion.yesmyesmdm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        CommandService.start(context)

        if (action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val useTelegram = prefs.getBoolean("use_telegram", false)
        val token = prefs.getString("bot_token", "")?.trim().orEmpty()
        val chatId = prefs.getString("chat_id", "")?.trim().orEmpty()
        val useNtfy = prefs.getBoolean("use_ntfy", false)
        val ntfyTopic = prefs.getString("ntfy_topic", "")?.trim().orEmpty()

        if ((!useTelegram || token.isEmpty() || chatId.isEmpty()) &&
            (!useNtfy || ntfyTopic.isEmpty())
        ) return

        val pendingResult = goAsync()
        Thread {
            try {
                val deviceName = TelegramSender.effectiveDeviceName(context)
                val enabled = prefs.getBoolean("enabled", false)
                if (useTelegram && token.isNotEmpty() && chatId.isNotEmpty()) {
                    TelegramSender.announce(token, chatId, "$deviceName (rebooted)", enabled)
                }
                if (useNtfy && ntfyTopic.isNotEmpty()) {
                    NtfySender.announce(ntfyTopic, "$deviceName (rebooted)", enabled)
                }
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}
