package com.example.zhangwu.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 新增：WebDAV 凭证加解密单测。
 *
 * 用普通 JCE 密钥替换 Android Keystore（Keystore 只有真机/模拟器有），
 * 覆盖格式、往返、历史明文兼容、密钥不匹配、密文被改坏这几种情况。
 */
@RunWith(RobolectricTestRunner::class)
class SecureCredentialStoreTest {

    private fun storeWithKey(keyByte: Byte = 7): SecureCredentialStore {
        val key = SecretKeySpec(ByteArray(32) { keyByte }, "AES")
        return SecureCredentialStore { mode, iv ->
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                if (iv != null) {
                    init(mode, key, javax.crypto.spec.GCMParameterSpec(128, iv))
                } else {
                    init(mode, key)
                }
            }
        }
    }

    @Test
    fun encryptThenDecrypt_roundTrips() {
        val store = storeWithKey()
        val plain = "jianguoyun-app-password-9F2k"

        val cipherText = store.encrypt(plain)

        assertTrue(SecureCredentialStore.isEncrypted(cipherText))
        assertTrue(cipherText.startsWith("v1:"))
        assertFalse("密文里不能出现明文", cipherText.contains(plain))
        assertEquals(plain, store.decrypt(cipherText))
    }

    @Test
    fun emptyString_staysEmpty() {
        val store = storeWithKey()
        assertEquals("", store.encrypt(""))
        assertEquals("", store.decrypt(""))
    }

    @Test
    fun legacyPlaintext_isRecognisedAndPassedThrough() {
        val store = storeWithKey()
        val legacy = "abcdefghijklmnop" // 历史上明文存的专用密码

        assertFalse(SecureCredentialStore.isEncrypted(legacy))
        assertEquals(legacy, store.decrypt(legacy))
    }

    @Test
    fun decryptWithWrongKey_returnsEmptyInsteadOfThrowing() {
        val encrypted = storeWithKey(keyByte = 1).encrypt("secret-password")
        val otherStore = storeWithKey(keyByte = 2)

        assertEquals("", otherStore.decrypt(encrypted))
    }

    @Test
    fun tamperedCipherText_returnsEmpty() {
        val store = storeWithKey()
        val encrypted = store.encrypt("secret-password")
        // 改掉密文最后一个字符，GCM 校验必须失败而不是吐出乱码
        val tampered = encrypted.dropLast(1) + if (encrypted.last() == 'A') 'B' else 'A'

        assertEquals("", store.decrypt(tampered))
        assertEquals("", store.decrypt("v1:not-base64:not-base64"))
    }

    @Test
    fun eachEncryption_usesFreshIv() {
        val store = storeWithKey()
        val a = store.encrypt("same-password")
        val b = store.encrypt("same-password")

        assertNotEquals("相同明文两次加密结果必须不同（随机 IV）", a, b)
        assertEquals("same-password", store.decrypt(a))
        assertEquals("same-password", store.decrypt(b))
    }
}
