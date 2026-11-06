package io.github.devoteeofelysia.companion

import io.github.devoteeofelysia.companion.data.backup.BackupCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun encryptDecryptRoundTrip() {
        val plain = "爱莉希雅♪ hello".toByteArray(Charsets.UTF_8)
        val password = "test-password".toCharArray()
        val encrypted = BackupCrypto.encrypt(plain, password)

        assertFalse(encrypted.contentEquals(plain))
        assertArrayEquals(plain, BackupCrypto.decrypt(encrypted, password))
    }

    @Test
    fun wrongPasswordIsRejected() {
        val encrypted = BackupCrypto.encrypt("x".toByteArray(), "aaaaaa".toCharArray())
        var thrown = false
        try {
            BackupCrypto.decrypt(encrypted, "bbbbbb".toCharArray())
        } catch (_: BackupCrypto.WrongPasswordException) {
            thrown = true
        }
        assertTrue(thrown)
    }
}
