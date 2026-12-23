package com.joking.jstudio_app.builder.build

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

data class DebugKeystore(
    val file: File,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

data class SigningConfig(
    val file: File,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
    val isDebug: Boolean,
)

fun DebugKeystore.toSigningConfig(): SigningConfig = SigningConfig(
    file = file,
    storePassword = storePassword,
    keyAlias = keyAlias,
    keyPassword = keyPassword,
    isDebug = true,
)

object KeystoreManager {

    const val DEFAULT_STORE_PASSWORD = "android"
    const val DEFAULT_KEY_ALIAS = "androiddebugkey"
    const val DEFAULT_KEY_PASSWORD = "android"

    private const val DIR_NAME = "builder"
    private const val FILE_NAME = "debug.keystore"
    private const val KEY_ALGORITHM = "RSA"
    private const val KEY_SIZE = 2048
    private const val SIGNATURE_ALGORITHM = "SHA256withRSA"
    private const val SUBJECT_DN = "CN=Android Debug,O=Android,C=US"
    private const val TYPE_PKCS12 = "PKCS12"

    private const val VALIDITY_MS = 30L * 365L * 24L * 60L * 60L * 1000L

    @Volatile private var cached: DebugKeystore? = null
    private val lock = Any()

    fun ensure(context: Context): DebugKeystore {
        cached?.let { return it }
        synchronized(lock) {
            cached?.let { return it }
            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val file = File(dir, FILE_NAME)
            if (!file.exists() || file.length() == 0L) {
                generate(file)
            }
            return DebugKeystore(file, DEFAULT_STORE_PASSWORD, DEFAULT_KEY_ALIAS, DEFAULT_KEY_PASSWORD)
                .also { cached = it }
        }
    }

    private fun generate(target: File) {
        val provider = BouncyCastleProvider()
        val keyPair = KeyPairGenerator.getInstance(KEY_ALGORITHM)
            .apply { initialize(KEY_SIZE) }
            .generateKeyPair()

        val now = System.currentTimeMillis()
        val subject = X500Name(SUBJECT_DN)
        val certificateBuilder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 60_000L),
            Date(now + VALIDITY_MS),
            subject,
            keyPair.public,
        )
        certificateBuilder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        certificateBuilder.addExtension(
            Extension.keyUsage,
            true,
            KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment),
        )
        val signer = JcaContentSignerBuilder(SIGNATURE_ALGORITHM)
            .setProvider(provider)
            .build(keyPair.private)
        val certificate: X509Certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(certificateBuilder.build(signer))

        val keyStore = KeyStore.getInstance(TYPE_PKCS12)
        keyStore.load(null, null)
        keyStore.setKeyEntry(
            DEFAULT_KEY_ALIAS,
            keyPair.private,
            DEFAULT_KEY_PASSWORD.toCharArray(),
            arrayOf(certificate),
        )
        FileOutputStream(target).use { out ->
            keyStore.store(out, DEFAULT_STORE_PASSWORD.toCharArray())
        }
    }
}
