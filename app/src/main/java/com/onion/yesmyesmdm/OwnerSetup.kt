package com.onion.yesmyesmdm

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.util.Base64
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.muntashirakon.adb.AdbStream
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object OwnerSetup {
    const val DOWNLOAD_URL =
        "https://github.com/AryanKumar1234/yesMyes-mdm/releases/latest/download/yesmyes-mdm.apk"

    fun isOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isDeviceOwnerApp(context.packageName)
    }

    fun component(context: Context): String =
        ComponentName(context, YesMyesDeviceAdminReceiver::class.java).flattenToShortString()

    fun tryRoot(context: Context): String {
        val cmd = "dpm set-device-owner ${component(context)}"
        val attempts = listOf(
            arrayOf("su", "-c", cmd),
            arrayOf("su", "0", "sh", "-c", cmd),
        )
        val log = StringBuilder()
        for (args in attempts) {
            try {
                val p = ProcessBuilder(args.toList()).redirectErrorStream(true).start()
                val out = StringBuilder()
                val reader = Thread {
                    try {
                        out.append(p.inputStream.bufferedReader().readText())
                    } catch (_: Exception) {
                    }
                }
                reader.isDaemon = true
                reader.start()
                val waiter = Thread {
                    try {
                        p.waitFor()
                    } catch (_: Exception) {
                    }
                }
                waiter.isDaemon = true
                waiter.start()
                waiter.join(20_000)
                if (waiter.isAlive) {
                    p.destroy()
                    log.append("${args.joinToString(" ")} timed out. Approve the root prompt and try again.\n")
                }
                reader.join(2_000)
                log.append("${args.joinToString(" ")}\n${out.toString().trim()}\n")
                if (isOwner(context)) {
                    grantRuntimePermissions(context)
                    return "This app is now Device Owner (via root)."
                }
            } catch (e: Exception) {
                log.append("${args.first()} failed: ${e.message}\n")
            }
        }
        return "Root did not work. Use wireless debugging below, or this phone is not rooted.\n\n$log"
    }

    fun tryWireless(context: Context, code: String, pairPort: Int, debugPort: Int): String {
        if (Build.VERSION.SDK_INT < 30) {
            return "Wireless debugging needs Android 11 or newer. Use root, or a computer."
        }
        val codeTrim = code.trim()
        if (codeTrim.length != 6 || codeTrim.any { !it.isDigit() }) {
            return "Enter the 6-digit pairing code from the Wireless debugging popup."
        }
        if (pairPort !in 1..65535 || debugPort !in 1..65535) {
            return "Enter the pairing port and the debug port (both between 1 and 65535)."
        }
        val adb = YesAdb.get(context)
        adb.setApi(Build.VERSION.SDK_INT)
        adb.setTimeout(12, TimeUnit.SECONDS)
        val hosts = localHosts()
        val log = StringBuilder()
        var paired = false
        for (host in hosts) {
            try {
                val ok = adb.pair(host, pairPort, codeTrim)
                log.append("pair $host:$pairPort → $ok\n")
                if (ok) {
                    paired = true
                    break
                }
            } catch (e: Exception) {
                log.append("pair $host:$pairPort failed: ${e.message}\n")
            }
        }
        if (!paired) {
            return "Pairing failed. Keep the pairing popup open (split screen) and try again.\n\n$log"
        }
        var connected = false
        for (host in hosts) {
            try {
                if (adb.isConnected) adb.disconnect()
                val ok = adb.connect(host, debugPort)
                log.append("connect $host:$debugPort → $ok\n")
                if (ok && adb.isConnected) {
                    connected = true
                    break
                }
            } catch (e: Exception) {
                log.append("connect $host:$debugPort failed: ${e.message}\n")
            }
        }
        if (!connected) {
            try {
                if (adb.isConnected) adb.disconnect()
                val ok = adb.connectTls(context, 8_000)
                log.append("connectTls → $ok\n")
                connected = ok && adb.isConnected
            } catch (e: Exception) {
                log.append("connectTls failed: ${e.message}\n")
            }
        }
        if (!connected) {
            return "Paired, but could not open the debug port. Use the port on the Wireless debugging page, not only the popup.\n\n$log"
        }
        val component = component(context)
        val out1 = runShell(adb, "dpm set-device-owner $component")
        log.append("\n$ $component claim\n$out1\n")
        if (!isOwner(context)) {
            val out2 = runShell(adb, "dpm set-device-owner --user 0 $component")
            log.append("\n$ retry --user 0\n$out2\n")
        }
        return if (isOwner(context)) {
            grantRuntimePermissions(context)
            "This app is now Device Owner. /update will install silently."
        } else {
            "The command ran, but this app is not Device Owner yet.\n\n$log\nIf the log mentions accounts, remove every account in Settings and try again."
        }
    }

    @Suppress("DEPRECATION")
    fun release(context: Context): String {
        if (!isOwner(context)) return "This app is not Device Owner."
        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.clearDeviceOwnerApp(context.packageName)
            if (isOwner(context)) {
                "Android refused to clear Device Owner. A factory reset is required."
            } else {
                "Device Owner released."
            }
        } catch (e: Exception) {
            "Could not release Device Owner (${e.message}). A factory reset is usually required."
        }
    }

    fun grantRuntimePermissions(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        val admin = ComponentName(context, YesMyesDeviceAdminReceiver::class.java)
        val perms = mutableListOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
        )
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        for (perm in perms) {
            try {
                dpm.setPermissionGrantState(
                    admin,
                    context.packageName,
                    perm,
                    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
                )
            } catch (_: Exception) {
            }
        }
    }

    fun provisioningPayload(context: Context): String {
        return JSONObject()
            .put(
                "android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME",
                "com.onion.yesmyesmdm/com.onion.yesmyesmdm.YesMyesDeviceAdminReceiver"
            )
            .put("android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION", DOWNLOAD_URL)
            .put("android.app.extra.PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM", signatureChecksum(context))
            .put("android.app.extra.PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED", true)
            .put("android.app.extra.PROVISIONING_SKIP_ENCRYPTION", false)
            .toString()
    }

    fun qrBitmap(text: String, size: Int = 640): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    private fun signatureChecksum(context: Context): String {
        val pm = context.packageManager
        val cert = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info.signingInfo ?: error("No signing info")
            val sigs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            sigs.first().toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures!!.first().toByteArray()
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(cert)
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun runShell(adb: YesAdb, cmd: String): String {
        val stream = adb.openStream("shell:$cmd")
        return try {
            readFully(stream, 20_000)
        } finally {
            try {
                stream.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun readFully(stream: AdbStream, timeoutMs: Long): String {
        val buf = ByteArrayOutputStream()
        val worker = Thread {
            val tmp = ByteArray(4096)
            try {
                while (true) {
                    val n = stream.read(tmp, 0, tmp.size)
                    if (n < 0) break
                    buf.write(tmp, 0, n)
                }
            } catch (_: Exception) {
            }
        }
        worker.isDaemon = true
        worker.start()
        worker.join(timeoutMs)
        return buf.toString(Charsets.UTF_8).trim()
    }

    private fun localHosts(): List<String> {
        val hosts = linkedSetOf("127.0.0.1", "::1")
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return hosts.toList()
            for (nif in ifaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        addr.hostAddress?.let { hosts.add(it) }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return hosts.toList()
    }
}

object OwnerSetupUi {
    fun show(activity: AppCompatActivity, onBack: () -> Unit) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun label(text: String) = TextView(activity).apply {
            this.text = text
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, pad, 0, pad / 4)
        }
        val version = try {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        } catch (_: Exception) {
            ""
        }
        val title = TextView(activity).apply {
            text = "Device Owner setup"
            textSize = 22f
        }
        val status = TextView(activity).apply {
            textSize = 14f
            setPadding(0, pad / 2, 0, pad)
            text = if (OwnerSetup.isOwner(activity)) {
                setTextColor(0xFF2E7D32.toInt())
                "Device Owner is active${if (version.isNullOrBlank()) "" else " ($version)"}."
            } else {
                setTextColor(0xFFE0A030.toInt())
                "Not Device Owner yet${if (version.isNullOrBlank()) "" else " ($version)"}."
            }
        }
        val help = TextView(activity).apply {
            text = "Android will not let an app grant itself Device Owner in the background. " +
                "This screen runs the official dpm command on this phone.\n\n" +
                "Remove every account first (Settings → Accounts), including Google. " +
                "If any account is signed in, Android rejects Device Owner.\n\n" +
                "No computer: on Android 11+, turn on Developer options → Wireless debugging. " +
                "Open this screen and that page in split screen — the 6-digit code disappears if you leave the popup. " +
                "Type the code, the pairing port from the popup, and the debug port from the Wireless debugging page."
            textSize = 13f
            setPadding(0, 0, 0, pad)
        }
        val rootBtn = Button(activity).apply { text = "Use root" }
        val devBtn = Button(activity).apply { text = "Open developer options" }
        val codeField = EditText(activity).apply {
            hint = "6-digit pairing code"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val pairPortField = EditText(activity).apply {
            hint = "Pairing port (from the popup)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val debugPortField = EditText(activity).apply {
            hint = "Debug port (Wireless debugging page)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val claimBtn = Button(activity).apply { text = "Pair and become Device Owner" }
        val releaseBtn = Button(activity).apply { text = "Release Device Owner" }
        val qrBtn = Button(activity).apply { text = "Show factory-reset QR" }
        val qr = ImageView(activity).apply {
            adjustViewBounds = true
            visibility = View.GONE
        }
        val qrHelp = TextView(activity).apply {
            textSize = 12f
            visibility = View.GONE
        }
        val back = Button(activity).apply { text = "Back" }

        fun paintOwner() {
            if (OwnerSetup.isOwner(activity)) {
                status.setTextColor(0xFF2E7D32.toInt())
            }
        }

        fun runWork(button: Button, busy: String, work: () -> String) {
            button.isEnabled = false
            status.setTextColor(0xFF444444.toInt())
            status.text = busy
            Thread {
                val msg = try {
                    work()
                } catch (e: Exception) {
                    e.message ?: e.toString()
                }
                activity.runOnUiThread {
                    button.isEnabled = true
                    status.text = msg
                    paintOwner()
                }
            }.start()
        }

        rootBtn.setOnClickListener {
            runWork(rootBtn, "Asking root…") { OwnerSetup.tryRoot(activity) }
        }
        devBtn.setOnClickListener {
            try {
                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            } catch (_: Exception) {
                activity.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        claimBtn.setOnClickListener {
            val pairPort = pairPortField.text.toString().trim().toIntOrNull() ?: -1
            val debugPort = debugPortField.text.toString().trim().toIntOrNull() ?: -1
            runWork(claimBtn, "Pairing with wireless debugging…") {
                OwnerSetup.tryWireless(activity, codeField.text.toString(), pairPort, debugPort)
            }
        }
        releaseBtn.setOnClickListener {
            runWork(releaseBtn, "Releasing…") { OwnerSetup.release(activity) }
        }
        qrBtn.setOnClickListener {
            try {
                val payload = OwnerSetup.provisioningPayload(activity)
                qr.setImageBitmap(OwnerSetup.qrBitmap(payload))
                qr.visibility = View.VISIBLE
                qrHelp.visibility = View.VISIBLE
                qrHelp.text = "On a wiped phone, tap the welcome screen 6 times, then scan. " +
                    "Android downloads this build and sets it as Device Owner.\n\n" +
                    OwnerSetup.DOWNLOAD_URL +
                    "\n\nThe QR matches the APK installed on this phone. Scan it only if that file is the latest release."
            } catch (e: Exception) {
                status.text = "Could not build QR: ${e.message}"
            }
        }
        back.setOnClickListener {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onBack()
        }

        listOf(
            title, status, help,
            label("Option 1 — rooted phone"), rootBtn,
            label("Option 2 — no root, Android 11+"), devBtn, codeField, pairPortField, debugPortField, claimBtn,
            label("Option 3 — wiped phone"), qrBtn, qr, qrHelp,
            releaseBtn, back
        ).forEach { root.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }

        activity.setContentView(ScrollView(activity).apply { addView(root) })
    }
}
