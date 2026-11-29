package com.onion.yesmyesmdm

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object UpdateInstaller {
    private const val TAG = "YesMyesUpdate"
    private val pool = Executors.newSingleThreadExecutor()
    private const val DEFAULT_REPO = "AryanKumar1234/yesMyes-mdm"

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isDeviceOwnerApp(context.packageName)
    }

    fun checkAndInstall(context: Context): String {
        val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val repo = prefs.getString("update_repo", DEFAULT_REPO)?.trim().orEmpty().ifEmpty { DEFAULT_REPO }
        val currentCode = try {
            context.packageManager.getPackageInfo(context.packageName, 0).let {
                if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
            }
        } catch (e: Exception) { 0L }

        return try {
            val api = URL("https://api.github.com/repos/$repo/releases/latest")
            val conn = api.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            if (conn.responseCode !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: ""
                conn.disconnect()
                return "Release check failed: HTTP ${conn.responseCode} $err"
            }
            val body = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            val json = JSONObject(body)
            val tag = json.optString("tag_name", "")
            val assets = json.optJSONArray("assets") ?: return "No assets in latest release"
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url", null)
                    break
                }
            }
            if (apkUrl.isNullOrBlank()) return "No APK asset in $tag"

            val remoteHint = Regex("versionCode[=:]?\\s*(\\d+)").find(json.optString("body", ""))?.groupValues?.get(1)?.toLongOrNull()
            if (remoteHint != null && remoteHint <= currentCode) {
                return "Already up to date (local=$currentCode, remote=$remoteHint, tag=$tag)"
            }

            Log.i(TAG, "Downloading $apkUrl (local versionCode=$currentCode, tag=$tag)")
            val apkConn = URL(apkUrl).openConnection() as HttpURLConnection
            apkConn.connectTimeout = 30000
            apkConn.readTimeout = 120000
            apkConn.instanceFollowRedirects = true
            if (apkConn.responseCode !in 200..299) {
                return "APK download failed: HTTP ${apkConn.responseCode}"
            }
            val bytes = apkConn.inputStream.use { it.readBytes() }
            apkConn.disconnect()
            if (bytes.size < 1000) return "APK too small (${bytes.size} bytes)"

            if (isDeviceOwner(context)) {
                silentInstall(context, bytes)
                "Silent install started (Device Owner) — $tag (${bytes.size} bytes)"
            } else {
                promptInstall(context, bytes)
                "Prompted install (not Device Owner) — $tag (${bytes.size} bytes). Confirm on device."
            }
        } catch (e: Exception) {
            Log.e(TAG, "Update failed", e)
            "Update error: ${e.message}"
        }
    }

    fun checkAndInstallAsync(context: Context, onDone: ((String) -> Unit)? = null) {
        val appCtx = context.applicationContext
        pool.execute {
            val msg = checkAndInstall(appCtx)
            onDone?.invoke(msg)
        }
    }

    private fun silentInstall(context: Context, apkBytes: ByteArray) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        session.openWrite("yesmyes-mdm.apk", 0, apkBytes.size.toLong()).use { out ->
            out.write(apkBytes)
            session.fsync(out)
        }
        val callback = PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(context, InstallResultReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        session.commit(callback.intentSender)
        session.close()
    }

    private fun promptInstall(context: Context, apkBytes: ByteArray) {
        val file = java.io.File(context.cacheDir, "yesmyes-mdm-update.apk")
        file.writeBytes(apkBytes)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
