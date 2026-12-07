package com.onion.yesmyesmdm

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

object TelegramSender {
    private val pool = Executors.newCachedThreadPool()

    fun effectiveDeviceName(context: Context): String {
        val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val stored = prefs.getString("device_name", "")?.trim().orEmpty()
        return stored.ifEmpty { android.os.Build.MODEL }
    }

    fun announce(token: String, chatId: String, deviceName: String, enabled: Boolean) {
        if (token.isEmpty() || chatId.isEmpty()) return
        val status = if (enabled) "ON" else "OFF"
        val text = "📱 $deviceName is online\nForwarding: $status\nListening for incoming messages"
        pool.execute { sendMessage(token, chatId, text) }
    }

    fun send(token: String, chatId: String, text: String, onDone: ((Boolean, String) -> Unit)? = null) {
        pool.execute {
            val (ok, msg) = sendMessage(token, chatId, text)
            onDone?.invoke(ok, msg)
        }
    }

    fun checkAndUpdateMasterSwitch(
        context: Context,
        token: String,
        chatId: String,
        longPollSeconds: Int = 0
    ) {
        val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val offset = prefs.getLong("update_offset", 0)
        try {
            val url = URL(
                "https://api.telegram.org/bot$token/getUpdates?offset=$offset&timeout=$longPollSeconds"
            )
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = (longPollSeconds + 15) * 1000
            val code = conn.responseCode
            if (code !in 200..299) { conn.disconnect(); return }
            val resp = conn.inputStream.bufferedReader().readText()
            conn.disconnect()
            applyCommands(context, token, chatId, resp, offset)
        } catch (e: Exception) { }
    }

    private fun applyCommands(context: Context, token: String, chatId: String, resp: String, offset: Long) {
        val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val deviceName = effectiveDeviceName(context)
        val deviceNameLower = deviceName.lowercase()
        val results = JSONObject(resp).optJSONArray("result") ?: return
        var maxUpdateId = offset - 1
        var newState: Boolean? = null
        var shouldReplyView = false
        var shouldUpdate = false

        for (i in 0 until results.length()) {
            val update = results.getJSONObject(i)
            val updateId = update.getLong("update_id")
            if (updateId > maxUpdateId) maxUpdateId = updateId
            val message = update.optJSONObject("message") ?: continue
            val msgChatId = message.optJSONObject("chat")?.optLong("id")?.toString()
            if (msgChatId != chatId) continue
            val raw = message.optString("text", "").trim()
            if (raw.isEmpty()) continue
            val parts = raw.split(Regex("\\s+"), limit = 2)
            val cmd = parts[0].lowercase()
            val arg = if (parts.size > 1) parts[1].trim().lowercase() else ""
            val appliesToThisDevice = arg.isEmpty() || arg == "all" || arg == deviceNameLower
            if (appliesToThisDevice) {
                when (cmd) {
                    "/start" -> newState = true
                    "/stop" -> newState = false
                    "/view" -> shouldReplyView = true
                    "/update" -> shouldUpdate = true
                }
            }
        }

        val editor = prefs.edit()
        editor.putLong("update_offset", maxUpdateId + 1)
        if (newState != null) editor.putBoolean("enabled", newState)
        editor.apply()

        if (shouldReplyView) {
            val enabled = prefs.getBoolean("enabled", false)
            val status = if (enabled) "ON" else "OFF"
            val text = "📱 $deviceName is online\nForwarding: $status\nListening for incoming messages"
            pool.execute { sendMessage(token, chatId, text) }
        }
        if (shouldUpdate) {
            pool.execute {
                val status = UpdateInstaller.checkAndInstall(context)
                sendMessage(token, chatId, "🔄 Update: $status")
            }
        }
    }

    private fun sendMessage(token: String, chatId: String, text: String): Pair<Boolean, String> {
        return try {
            val url = URL("https://api.telegram.org/bot$token/sendMessage")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val params = "chat_id=" + URLEncoder.encode(chatId, "UTF-8") +
                    "&text=" + URLEncoder.encode(text, "UTF-8")
            conn.outputStream.use { it.write(params.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader()?.readText() ?: ""
            conn.disconnect()
            Pair(code in 200..299, if (code in 200..299) "OK" else "HTTP $code: $resp")
        } catch (e: Exception) {
            Pair(false, e.message ?: "error")
        }
    }
}
