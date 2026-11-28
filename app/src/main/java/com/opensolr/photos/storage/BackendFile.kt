package com.opensolr.photos.storage

import android.util.Base64
import com.opensolr.photos.data.StorageConfig
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** The backend settings as a file locked with a password the owner chooses: PBKDF2-SHA256 key, AES-256-GCM. */
object BackendFile {

    const val FORMAT = "opensolr-photos-backend"
    const val MIN_PASSWORD = 8
    const val FILE_NAME = "opensolr-photos-backend.json"
    const val MIME = "application/json"

    private const val VERSION = 1
    private const val ITERATIONS = 310_000
    private const val MAX_ITERATIONS = 5_000_000
    private const val MAX_BYTES = 64 * 1024

    class WrongPassword : Exception()
    class NotABackendFile : Exception()

    fun encrypt(config: StorageConfig, password: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val plain = config.copy(updated = 0L).toJson().toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, ITERATIONS), GCMParameterSpec(128, iv))
        cipher.updateAAD(FORMAT.toByteArray(Charsets.UTF_8))
        val sealed = cipher.doFinal(plain)
        return JSONObject()
            .put("format", FORMAT)
            .put("v", VERSION)
            .put("kdf", "pbkdf2-sha256")
            .put("iterations", ITERATIONS)
            .put("salt", b64(salt))
            .put("iv", b64(iv))
            .put("data", b64(sealed))
            .toString(2)
            .toByteArray(Charsets.UTF_8)
    }

    fun decrypt(bytes: ByteArray, password: CharArray): StorageConfig {
        if (bytes.size > MAX_BYTES) throw NotABackendFile()
        val json = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull() ?: throw NotABackendFile()
        if (json.optString("format") != FORMAT || json.optInt("v") != VERSION || json.optString("kdf") != "pbkdf2-sha256") throw NotABackendFile()
        val iterations = json.optInt("iterations")
        if (iterations < 100_000 || iterations > MAX_ITERATIONS) throw NotABackendFile()
        val salt = unb64(json.optString("salt"))
        val iv = unb64(json.optString("iv"))
        val sealed = unb64(json.optString("data"))
        if (salt.size != 16 || iv.size != 12 || sealed.size <= 16) throw NotABackendFile()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(FORMAT.toByteArray(Charsets.UTF_8))
        val plain = try { cipher.doFinal(sealed) } catch (e: AEADBadTagException) { throw WrongPassword() }
        val inner = runCatching { JSONObject(String(plain, Charsets.UTF_8)) }.getOrNull() ?: throw NotABackendFile()
        return StorageConfig.fromJson(inner)?.copy(updated = 0L) ?: throw NotABackendFile()
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private fun unb64(s: String): ByteArray = try { Base64.decode(s, Base64.NO_WRAP) } catch (e: IllegalArgumentException) { throw NotABackendFile() }
}
