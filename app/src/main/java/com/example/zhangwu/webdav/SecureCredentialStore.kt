package com.example.zhangwu.webdav

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.zhangwu.AppLog
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 新增：WebDAV 凭证加密（AES-256-GCM，密钥落在 Android Keystore）。
 *
 * 选型说明（选型由实现方拍板）：不引 `security-crypto` 依赖（体积 + Tink 传递依赖都不划算），
 * 直接让 Keystore 生成不可导出的 AES 主密钥，DataStore 里只存密文。
 *
 * 存储格式：`v1:<Base64(IV)>:<Base64(密文)>`；不带 `v1:` 前缀的一律视为历史明文，
 * 读取时由仓库层自动升级成密文（见 [WebDavConfigRepository]）。
 *
 * 降级策略：
 * - 加密失败（极少数机型 Keystore 异常）→ 返回原明文，功能优先，不让配置页崩；
 * - 解密失败（恢复数据后 Keystore 密钥已丢）→ 返回空串，让用户重填密码，不抛异常。
 *
 * [cipherFactory] 可注入，纯 JVM 单测用普通 JCE 密钥验证格式与容错。
 */
class SecureCredentialStore(
    private val cipherFactory: AesGcmCipherFactory = AesGcmCipherFactory(::androidKeystoreCipher)
) {

    /** 明文 → 密文；空串原样返回，失败返回原明文（降级不阻断） */
    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = cipherFactory.create(Cipher.ENCRYPT_MODE, null)
            val payload = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val body = Base64.encodeToString(payload, Base64.NO_WRAP)
            "$PREFIX$iv:$body"
        } catch (e: Exception) {
            AppLog.w(TAG, "encrypt failed: ${e.javaClass.simpleName}")
            plainText
        }
    }

    /** 密文 → 明文；历史明文原样返回，解不开返回空串（提示重填） */
    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!isEncrypted(stored)) return stored // 历史明文，交由上层决定是否升级
        return try {
            val parts = stored.removePrefix(PREFIX).split(":")
            check(parts.size == 2) { "malformed payload" }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val body = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = cipherFactory.create(Cipher.DECRYPT_MODE, iv)
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (e: Exception) {
            AppLog.w(TAG, "decrypt failed: ${e.javaClass.simpleName}")
            ""
        }
    }

    companion object {
        private const val TAG = "SecureCredential"
        private const val PREFIX = "v1:"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "zhangwu_webdav_pwd_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128

        fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)
    }
}

/** AES-GCM Cipher 工厂：mode 为 [Cipher.ENCRYPT_MODE] / [Cipher.DECRYPT_MODE] */
fun interface AesGcmCipherFactory {
    fun create(mode: Int, iv: ByteArray?): Cipher
}

/** 生产实现：Keystore 主密钥（首次使用时生成，之后直接取），IV 由系统随机生成 */
private fun androidKeystoreCipher(mode: Int, iv: ByteArray?): Cipher {
    val key: SecretKey = loadOrCreateKeystoreKey()
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        if (mode == Cipher.DECRYPT_MODE && iv != null) {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        } else {
            init(Cipher.ENCRYPT_MODE, key)
        }
    }
}

private fun loadOrCreateKeystoreKey(): SecretKey {
    val keyStore = KeyStore.getInstance(SecureCredentialStore.KEYSTORE).apply { load(null) }
    (keyStore.getEntry(SecureCredentialStore.KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
        ?.let { return it.secretKey }

    val generator = KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_AES,
        SecureCredentialStore.KEYSTORE
    )
    generator.init(
        KeyGenParameterSpec.Builder(
            SecureCredentialStore.KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
    )
    return generator.generateKey()
}
