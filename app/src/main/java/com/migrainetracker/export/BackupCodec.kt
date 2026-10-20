package com.migrainetracker.export

import com.migrainetracker.data.Episode
import com.migrainetracker.data.progressionError
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = 2,
    val exportedAt: Long,
    val episodes: List<Episode>,
) {
    companion object { const val FORMAT = "headache-tracker-backup" }
}

class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Backup file layout (all integers big-endian):
 * `"HTBK"` | version:u8 | pbkdf2Iterations:i32 | salt[16] | iv[12] | AES-256-GCM(ciphertext + tag)
 * The header is authenticated as GCM associated data.
 */
object BackupCodec {
    private val MAGIC = "HTBK".toByteArray(Charsets.US_ASCII)
    private const val FILE_VERSION: Byte = 1
    private const val ITERATIONS = 210_000
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val HEADER_LEN = 4 + 1 + 4 + SALT_LEN + IV_LEN
    const val MIN_PASSWORD_LENGTH = 6

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(episodes: List<Episode>, password: CharArray, now: Long = System.currentTimeMillis()): ByteArray {
        val plain = json.encodeToString(BackupFile.serializer(), BackupFile(exportedAt = now, episodes = episodes))
            .toByteArray(Charsets.UTF_8)
        return encrypt(plain, password)
    }

    fun decode(data: ByteArray, password: CharArray): BackupFile {
        val plain = decrypt(data, password)
        val file = try {
            json.decodeFromString(BackupFile.serializer(), plain.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupException("The backup file is damaged or not a Headache Tracker backup.", e)
        }
        if (file.format != BackupFile.FORMAT) throw BackupException("This is not a Headache Tracker backup file.")
        if (file.version !in 1..2) throw BackupException("Unsupported backup data version. Please update the app.")
        file.episodes.forEach { episode ->
            episode.progressionError()?.let { throw BackupException("Invalid episode in backup: $it") }
        }
        return file
    }

    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(SALT_LEN).also(rnd::nextBytes)
        val iv = ByteArray(IV_LEN).also(rnd::nextBytes)
        val header = ByteBuffer.allocate(HEADER_LEN)
            .put(MAGIC).put(FILE_VERSION).putInt(iterations).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (data.size < HEADER_LEN + 16 || !data.copyOfRange(0, 4).contentEquals(MAGIC)) {
            throw BackupException("This is not a Headache Tracker backup file.")
        }
        val buf = ByteBuffer.wrap(data)
        buf.position(4)
        val version = buf.get()
        if (version != FILE_VERSION) throw BackupException("Unsupported backup version ($version). Please update the app.")
        val iterations = buf.int
        if (iterations !in 10_000..10_000_000) throw BackupException("The backup file is damaged.")
        val salt = ByteArray(SALT_LEN).also { buf.get(it) }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(data, 0, HEADER_LEN)
        return try {
            cipher.doFinal(data, HEADER_LEN, data.size - HEADER_LEN)
        } catch (e: AEADBadTagException) {
            throw BackupException("Wrong password, or the backup file is damaged.", e)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
