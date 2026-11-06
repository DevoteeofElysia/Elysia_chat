package io.github.devoteeofelysia.companion.data.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 备份文件格式：magic(8) + salt(16) + iv(12) + ciphertext
 * 密钥用 PBKDF2-HMAC-SHA256（20 万次）从用户口令派生，AES-256-GCM 加密。
 */
object BackupCrypto {

    private val MAGIC = "ELYSIA01".toByteArray(Charsets.US_ASCII)
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12
    private const val ITERATIONS = 200_000
    private const val KEY_BITS = 256

    class WrongPasswordException : Exception("密码不对，或者文件损坏")

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(SALT_SIZE).also { SecureRandom().nextBytes(it) }
        val key = derive(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain)

        val out = ByteArray(MAGIC.size + SALT_SIZE + IV_SIZE + cipherText.size)
        var offset = 0
        System.arraycopy(MAGIC, 0, out, offset, MAGIC.size); offset += MAGIC.size
        System.arraycopy(salt, 0, out, offset, SALT_SIZE); offset += SALT_SIZE
        System.arraycopy(iv, 0, out, offset, IV_SIZE); offset += IV_SIZE
        System.arraycopy(cipherText, 0, out, offset, cipherText.size)
        return out
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (data.size < MAGIC.size + SALT_SIZE + IV_SIZE + 16) throw WrongPasswordException()
        for (i in MAGIC.indices) {
            if (data[i] != MAGIC[i]) throw WrongPasswordException()
        }
        var offset = MAGIC.size
        val salt = data.copyOfRange(offset, offset + SALT_SIZE); offset += SALT_SIZE
        val iv = data.copyOfRange(offset, offset + IV_SIZE); offset += IV_SIZE
        val cipherText = data.copyOfRange(offset, data.size)

        return try {
            val key = derive(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.doFinal(cipherText)
        } catch (t: Throwable) {
            throw WrongPasswordException()
        }
    }

    private fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}
