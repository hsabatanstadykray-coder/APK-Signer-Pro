package com.apksignerpro.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.apksignerpro.signing.CertificateDetails

data class KeystoreEntry(val id: String, val name: String, val aliases: List<String>, val type: String)
data class Profile(val name: String, val keystoreId: String, val alias: String, val v1: Boolean, val v2: Boolean, val v3: Boolean, val v4: Boolean = false)
data class HistoryEntry(val id: String, val input: String, val output: String, val timestamp: Long, val identity: String, val success: Boolean, val detail: String)

object LocalRepository {
    private const val PREFS = "local_records"
    private const val KEY_ALIAS = "apk_signer_keystore_file_key"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun keystores(context: Context): List<KeystoreEntry> = runCatching {
        val array = JSONArray(prefs(context).getString("keystores", "[]"))
        (0 until array.length()).map { i -> array.getJSONObject(i).let { obj ->
            KeystoreEntry(obj.getString("id"), obj.getString("name"),
                obj.getJSONArray("aliases").let { a -> (0 until a.length()).map(a::getString) }, obj.getString("type"))
        } }
    }.getOrDefault(emptyList())

    fun importKeystore(context: Context, name: String, data: ByteArray, password: CharArray, typeHint: String): KeystoreEntry {
        val typeAndStore = loadKeyStore(data, password, typeHint)
        val aliases = typeAndStore.second.aliases().toList().filter { typeAndStore.second.isKeyEntry(it) }
        require(aliases.isNotEmpty()) { "لا يحتوي الملف على مفتاح خاص قابل للاستخدام" }
        val validAliases = aliases.filter { candidate -> runCatching {
            typeAndStore.second.getKey(candidate, password) is java.security.PrivateKey && typeAndStore.second.getCertificate(candidate) is java.security.cert.X509Certificate
        }.getOrDefault(false) }
        require(validAliases.isNotEmpty()) { "كلمة المرور غير صحيحة أو لا يوجد مفتاح خاص مع شهادة صالحة لهذا الملف" }
        val entry = KeystoreEntry(UUID.randomUUID().toString(), name, validAliases, typeAndStore.first)
        val encrypted = encrypt(context, data)
        File(context.filesDir, "${entry.id}.vault").writeBytes(encrypted)
        val all = keystores(context) + entry
        prefs(context).edit().putString("keystores", JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()).apply()
        return entry
    }

    fun saveGeneratedKeystore(context: Context, name: String, data: ByteArray, password: CharArray): KeystoreEntry =
        importKeystore(context, name, data, password, "PKCS12")

    fun signingMaterial(context: Context, id: String, alias: String, password: CharArray): Pair<java.security.PrivateKey, java.security.cert.X509Certificate> {
        val entry = keystores(context).firstOrNull { it.id == id } ?: error("ملف keystore غير موجود")
        val data = decrypt(context, File(context.filesDir, "${entry.id}.vault").readBytes())
        val loaded = loadKeyStore(data, password, entry.type).second
        require(loaded.isKeyEntry(alias)) { "الاسم المستعار لا يحتوي مفتاحاً خاصاً" }
        val key = loaded.getKey(alias, password) as? java.security.PrivateKey ?: error("تعذر تحميل المفتاح الخاص")
        val cert = loaded.getCertificate(alias) as? java.security.cert.X509Certificate ?: error("لا توجد شهادة X.509 لهذا الاسم المستعار")
        return key to cert
    }

    fun certificateDetails(context: Context, id: String, alias: String, password: CharArray): CertificateDetails {
        val entry = keystores(context).firstOrNull { it.id == id } ?: error("Keystore غير موجود")
        val data = decrypt(context, File(context.filesDir, "${entry.id}.vault").readBytes())
        val store = loadKeyStore(data, password, entry.type).second
        val certificate = store.getCertificate(alias) as? java.security.cert.X509Certificate ?: error("لا توجد شهادة X.509 لهذا الاسم المستعار")
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString(":") { "%02X".format(it) }
        return CertificateDetails(certificate.subjectX500Principal.name, certificate.issuerX500Principal.name,
            certificate.notBefore.time, certificate.notAfter.time, certificate.publicKey.algorithm, sha)
    }

    fun deleteKeystore(context: Context, id: String) {
        File(context.filesDir, "$id.vault").delete()
        val all = keystores(context).filterNot { it.id == id }
        prefs(context).edit().putString("keystores", JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()).apply()
    }

    fun renameKeystore(context: Context, id: String, newName: String) {
        val all = keystores(context).map { if (it.id == id) it.copy(name = newName) else it }
        prefs(context).edit().putString("keystores", JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()).apply()
    }

    fun exportKeystore(context: Context, id: String, password: CharArray): ByteArray {
        val entry = keystores(context).firstOrNull { it.id == id } ?: error("Keystore غير موجود")
        val bytes = decrypt(context, File(context.filesDir, "${entry.id}.vault").readBytes())
        loadKeyStore(bytes, password, entry.type)
        return bytes
    }

    fun profiles(context: Context): List<Profile> = runCatching {
        val array = JSONArray(prefs(context).getString("profiles", "[]"))
        (0 until array.length()).map { i -> array.getJSONObject(i).let {
            Profile(it.getString("name"), it.getString("keystoreId"), it.getString("alias"), it.optBoolean("v1", true), it.optBoolean("v2", true), it.optBoolean("v3", true), it.optBoolean("v4", false))
        } }
    }.getOrDefault(emptyList())

    fun saveProfile(context: Context, profile: Profile) {
        val all = profiles(context).filterNot { it.name == profile.name } + profile
        prefs(context).edit().putString("profiles", JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()).apply()
    }

    fun history(context: Context): List<HistoryEntry> = runCatching {
        val array = JSONArray(prefs(context).getString("history", "[]"))
        (0 until array.length()).map { i -> array.getJSONObject(i).let {
            HistoryEntry(it.getString("id"), it.getString("input"), it.getString("output"), it.getLong("timestamp"), it.getString("identity"), it.getBoolean("success"), it.optString("detail"))
        } }
    }.getOrDefault(emptyList())

    fun addHistory(context: Context, item: HistoryEntry) {
        val all = (listOf(item) + history(context)).take(500)
        prefs(context).edit().putString("history", JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()).apply()
    }

    fun clearHistory(context: Context) { prefs(context).edit().remove("history").apply() }
    fun renameHistoryOutput(context: Context, oldName: String, newName: String) {
        val all = history(context).map { if (it.output == oldName) it.copy(output = newName) else it }
        prefs(context).edit().putString("history", JSONArray().apply { all.forEach { put(it.toJson()) } }.toString()).apply()
    }
    fun setting(context: Context, key: String, default: Boolean = false) = prefs(context).getBoolean(key, default)
    fun setSetting(context: Context, key: String, value: Boolean) { prefs(context).edit().putBoolean(key, value).apply() }

    private fun loadKeyStore(data: ByteArray, password: CharArray, preferred: String): Pair<String, KeyStore> {
        val attempts = (listOf(preferred, "PKCS12", "JKS").distinct())
        var last: Exception? = null
        for (type in attempts) try {
            return type to KeyStore.getInstance(type).apply { data.inputStream().use { load(it, password) } }
        } catch (e: Exception) { last = e }
        throw IllegalArgumentException("تعذر فتح keystore. تحقق من كلمة المرور ونوع الملف.", last)
    }

    private fun KeystoreEntry.toJson() = JSONObject().put("id", id).put("name", name).put("aliases", JSONArray(aliases)).put("type", type)
    private fun Profile.toJson() = JSONObject().put("name", name).put("keystoreId", keystoreId).put("alias", alias).put("v1", v1).put("v2", v2).put("v3", v3).put("v4", v4)
    private fun HistoryEntry.toJson() = JSONObject().put("id", id).put("input", input).put("output", output).put("timestamp", timestamp).put("identity", identity).put("success", success).put("detail", detail)

    private fun secretKey(context: Context): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }
    private fun encrypt(context: Context, bytes: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secretKey(context)) }
        return c.iv + c.doFinal(bytes)
    }
    private fun decrypt(context: Context, bytes: ByteArray): ByteArray {
        require(bytes.size > 12) { "ملف keystore المشفر تالف" }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secretKey(context), GCMParameterSpec(128, bytes.copyOfRange(0, 12))) }
        return c.doFinal(bytes.copyOfRange(12, bytes.size))
    }
}
