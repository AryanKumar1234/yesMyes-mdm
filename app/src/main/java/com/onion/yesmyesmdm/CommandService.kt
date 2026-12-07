package com.onion.yesmyesmdm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Polls Telegram and ntfy while the process is alive, so /start, /stop, /view,
 * and /update run without waiting for an SMS or WhatsApp notification.
 */
class CommandService : Service() {
    private val started = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var running = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var telegramThread: Thread? = null
    private var ntfyThread: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        if (started.compareAndSet(false, true)) {
            running = true
            holdWakeLock()
            telegramThread = Thread { telegramLoop() }.also { it.name = "findhub-telegram"; it.start() }
            ntfyThread = Thread { ntfyLoop() }.also { it.name = "findhub-ntfy"; it.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        telegramThread?.interrupt()
        ntfyThread?.interrupt()
        try {
            wakeLock?.release()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun telegramLoop() {
        while (running) {
            val startedAt = System.currentTimeMillis()
            try {
                val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
                val token = prefs.getString("bot_token", "")?.trim().orEmpty()
                val chatId = prefs.getString("chat_id", "")?.trim().orEmpty()
                if (prefs.getBoolean("use_telegram", false) && token.isNotEmpty() && chatId.isNotEmpty()) {
                    TelegramSender.checkAndUpdateMasterSwitch(this, token, chatId, 20)
                }
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
            }
            if (!pauseUntil(startedAt, 3_000)) break
        }
    }

    private fun ntfyLoop() {
        while (running) {
            val startedAt = System.currentTimeMillis()
            try {
                val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
                val topic = prefs.getString("ntfy_topic", "")?.trim().orEmpty()
                if (prefs.getBoolean("use_ntfy", false) && topic.isNotEmpty()) {
                    NtfySender.checkAndUpdateMasterSwitch(this, topic)
                }
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
            }
            if (!pauseUntil(startedAt, 8_000)) break
        }
    }

    private fun pauseUntil(startedAt: Long, minMs: Long): Boolean {
        val wait = minMs - (System.currentTimeMillis() - startedAt)
        if (wait <= 0) return running
        return try {
            Thread.sleep(wait)
            running
        } catch (_: InterruptedException) {
            false
        }
    }

    private fun holdWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "findhub:commands")
        lock.setReferenceCounted(false)
        lock.acquire()
        wakeLock = lock
    }

    private fun buildNotification(): android.app.Notification {
        val channelId = "findhub_commands"
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId,
                "Find Hub",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Find Hub")
            .setContentText("Listening for commands")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val NOTIF_ID = 41

        fun start(context: Context) {
            val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
            val token = prefs.getString("bot_token", "")?.trim().orEmpty()
            val chatId = prefs.getString("chat_id", "")?.trim().orEmpty()
            val topic = prefs.getString("ntfy_topic", "")?.trim().orEmpty()
            val telegram = prefs.getBoolean("use_telegram", false) && token.isNotEmpty() && chatId.isNotEmpty()
            val ntfy = prefs.getBoolean("use_ntfy", false) && topic.isNotEmpty()
            val intent = Intent(context, CommandService::class.java)
            if (!telegram && !ntfy) {
                context.stopService(intent)
                return
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
