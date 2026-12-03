package com.onion.yesmyesmdm

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/** Holds the ADB key this app uses to pair with on-device wireless debugging. */
class YesAdb private constructor(context: Context) : AbsAdbConnectionManager() {
    private val privateKey: PrivateKey
    private val certificate: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val loaded = loadOrCreate(context.applicationContext)
        privateKey = loaded.first
        certificate = loaded.second
    }

    override fun getPrivateKey(): PrivateKey = privateKey

    override fun getCertificate(): Certificate = certificate

    override fun getDeviceName(): String = "yesMyes"

    companion object {
        @Volatile private var instance: YesAdb? = null

        @Throws(Exception::class)
        fun get(context: Context): YesAdb {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: YesAdb(context.applicationContext).also { instance = it }
            }
        }

        private fun loadOrCreate(context: Context): Pair<PrivateKey, Certificate> {
            val keyFile = File(context.filesDir, "adb_private.key")
            val certFile = File(context.filesDir, "adb_cert.crt")
            if (keyFile.exists() && certFile.exists()) {
                try {
                    val key = KeyFactory.getInstance("RSA").generatePrivate(
                        PKCS8EncodedKeySpec(keyFile.readBytes())
                    )
                    val cert = FileInputStream(certFile).use {
                        CertificateFactory.getInstance("X.509").generateCertificate(it)
                    }
                    return key to cert
                } catch (_: Exception) {
                    keyFile.delete()
                    certFile.delete()
                }
            }
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048, SecureRandom())
            val kp = kpg.generateKeyPair()
            val now = Date()
            val later = Date(now.time + 10L * 365 * 24 * 60 * 60 * 1000)
            val name = X500Name("CN=yesMyes MDM")
            val holder = JcaX509v3CertificateBuilder(
                name,
                BigInteger.valueOf(System.currentTimeMillis()),
                now,
                later,
                name,
                kp.public
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
            val cert = JcaX509CertificateConverter().getCertificate(holder)
            keyFile.writeBytes(kp.private.encoded)
            certFile.writeBytes(cert.encoded)
            return kp.private to cert
        }
    }
}
