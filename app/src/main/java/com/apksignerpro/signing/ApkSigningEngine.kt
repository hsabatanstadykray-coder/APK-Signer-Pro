package com.apksignerpro.signing

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ApkSigningEngine(private val context: Context) {
    private val identityFile = File(context.filesDir, "identity.enc")
    private val storeAlias = "apk_signer_pro_identity_key"

    fun sign(input: File, output: File, identityOverride: Pair<java.security.PrivateKey, java.security.cert.X509Certificate>? = null,
             v1: Boolean = true, v2: Boolean = true, v3: Boolean = true, v4: Boolean = false): SignResult {
        require(input.isFile && input.length() > 0) { "الملف غير موجود أو فارغ" }
        if (Build.VERSION.SDK_INT >= 26) {
            val splitName = runCatching { context.packageManager.getPackageArchiveInfo(input.absolutePath, 0)?.applicationInfo?.splitName }.getOrNull()
            require(splitName.isNullOrBlank()) { "هذا ملف split APK منفرد. اختر مجموعة split كاملة أو ملف universal APK؛ لن يتم إنشاء ناتج ناقص." }
        }
        require(v1 || v2 || v3) { "فعّل مخطط توقيع واحداً على الأقل" }
        require(!v4 || v2 || v3) { "يتطلب V4 تفعيل V2 أو V3" }
        val identity = identityOverride ?: loadOrCreateIdentity()
        val signer = ApkSigner.SignerConfig.Builder("APKSignerPro", identity.first, listOf(identity.second)).build()
        val idsig = File(output.absolutePath + ".idsig")
        val signerBuilder = ApkSigner.Builder(listOf(signer))
            .setInputApk(input).setOutputApk(output)
            .setV1SigningEnabled(v1).setV2SigningEnabled(v2).setV3SigningEnabled(v3)
            .setV4SigningEnabled(v4)
        if (v4) signerBuilder.setV4SignatureOutputFile(idsig)
        try {
            signerBuilder.build().sign()
        } catch (failure: Exception) {
            output.delete()
            idsig.delete()
            throw failure
        }
        val verifier = ApkVerifier.Builder(output)
        if (v4) verifier.setV4SignatureFile(idsig)
        val verification = verifier.build().verify()
        if (!verification.isVerified) {
            output.delete()
            idsig.delete()
            throw IllegalStateException("فشل التحقق من التوقيع الناتج")
        }
        return SignResult(output, verification.isVerified, verification.isVerifiedUsingV1Scheme,
            verification.isVerifiedUsingV2Scheme, verification.isVerifiedUsingV3Scheme, verification.isVerifiedUsingV4Scheme,
            idsig.takeIf { v4 }, verification.signerCertificates.map(::certificateDetails))
    }

    fun createPkcs12(name: String, commonName: String, organization: String, country: String, password: CharArray): Pair<ByteArray, String> {
        require(password.size >= 6) { "استخدم كلمة مرور من 6 أحرف على الأقل" }
        val alias = name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "signing_key" }
        val pairGenerator = KeyPairGenerator.getInstance("RSA")
        pairGenerator.initialize(3072, SecureRandom())
        val pair = pairGenerator.generateKeyPair()
        val now = System.currentTimeMillis()
        val safeCountry = country.uppercase().filter { it in 'A'..'Z' }.take(2).ifBlank { "US" }
        val safeCn = commonName.ifBlank { "APK Signer" }.replace(",", " ")
        val safeOrg = organization.ifBlank { "Personal" }.replace(",", " ")
        val subject = X500Name("CN=$safeCn, O=$safeOrg, C=$safeCountry")
        val builder = JcaX509v3CertificateBuilder(subject, BigInteger(160, SecureRandom()), Date(now - 60_000),
            Date(now + 3650L * 86_400_000), subject, pair.public)
        val certificateHolder = builder.build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
        val cert = JcaX509CertificateConverter().getCertificate(certificateHolder)
        cert.verify(pair.public)
        val store = KeyStore.getInstance("PKCS12").apply { load(null, password); setKeyEntry(alias, pair.private, password, arrayOf(cert)) }
        val bytes = java.io.ByteArrayOutputStream().use { store.store(it, password); it.toByteArray() }
        return bytes to alias
    }

    fun resetAutomaticIdentity() {
        identityFile.delete()
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(storeAlias)) store.deleteEntry(storeAlias)
    }

    fun verify(file: File): VerifyResult {
        val idsig = File(file.absolutePath + ".idsig")
        val verifier = ApkVerifier.Builder(file)
        if (idsig.isFile) verifier.setV4SignatureFile(idsig)
        val result = verifier.build().verify()
        return VerifyResult(result.isVerified, result.isVerifiedUsingV1Scheme,
            result.isVerifiedUsingV2Scheme, result.isVerifiedUsingV3Scheme, result.isVerifiedUsingV4Scheme,
            result.errors.map { it.toString() }, result.signerCertificates.map(::certificateDetails))
    }

    private fun certificateDetails(cert: java.security.cert.X509Certificate): CertificateDetails {
        val fingerprint = java.security.MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }
        return CertificateDetails(cert.subjectX500Principal.name, cert.issuerX500Principal.name, cert.notBefore.time, cert.notAfter.time, cert.publicKey.algorithm, fingerprint)
    }

    private fun loadOrCreateIdentity(): Pair<java.security.PrivateKey, java.security.cert.X509Certificate> {
        val password = "LocalAutoIdentityOnly".toCharArray()
        val keyStore = KeyStore.getInstance("PKCS12")
        if (identityFile.exists()) {
            val bytes = decrypt(identityFile.readBytes())
            keyStore.load(bytes.inputStream(), password)
        } else {
            keyStore.load(null, password)
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(3072, SecureRandom())
            val pair = generator.generateKeyPair()
            val now = System.currentTimeMillis()
            val subject = X500Name("CN=APK Signer Pro Automatic, O=APK Signer Pro, C=US")
            val builder = JcaX509v3CertificateBuilder(subject, BigInteger(160, SecureRandom()),
                Date(now - 86_400_000), Date(now + 3650L * 86_400_000), subject, pair.public)
            val signer = JcaContentSignerBuilder("SHA256withRSA").build(pair.private)
            val certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))
            certificate.verify(pair.public)
            keyStore.setKeyEntry("automatic", pair.private, password, arrayOf(certificate))
            identityFile.writeBytes(encrypt(keyStore.toByteArray(password)))
        }
        val privateKey = keyStore.getKey("automatic", password) as java.security.PrivateKey
        val certificate = keyStore.getCertificate("automatic") as java.security.cert.X509Certificate
        return privateKey to certificate
    }

    private fun KeyStore.toByteArray(password: CharArray): ByteArray = java.io.ByteArrayOutputStream().use {
        store(it, password); it.toByteArray()
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(storeAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(storeAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun encrypt(bytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        return cipher.iv + cipher.doFinal(bytes)
    }
    private fun decrypt(bytes: ByteArray): ByteArray {
        val iv = bytes.copyOfRange(0, 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        }
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size))
    }
}

data class CertificateDetails(val subject: String, val issuer: String, val validFrom: Long, val validUntil: Long, val keyAlgorithm: String, val sha256: String)
data class SignResult(val file: File, val verified: Boolean, val v1: Boolean, val v2: Boolean, val v3: Boolean, val v4: Boolean, val idsigFile: File?, val certificates: List<CertificateDetails>)
data class VerifyResult(val verified: Boolean, val v1: Boolean, val v2: Boolean, val v3: Boolean, val v4: Boolean, val errors: List<String>, val certificates: List<CertificateDetails>)
