package com.example.zhangwu.webdav

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.zhangwu.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * WebDAV 配置（坚果云）
 */
data class WebDavConfig(
    val serverUrl: String = "https://dav.jianguoyun.com/dav/",
    val username: String = "",
    val password: String = "",  // 坚果云应用专用密码
    val remotePath: String = "/zhangwu_backup/",  // 远程备份目录
    /**
     * 新增：密文读不出来（如恢复数据后 Keystore 主密钥已丢）时为 true。
     * 只用于界面提示"请重填密码"，不落盘、不进备份。
     */
    val passwordNeedsReentry: Boolean = false
) {
    /** 配置是否完整可用 */
    val isConfigured: Boolean get() = username.isNotBlank() && password.isNotBlank()
}

private val Context.webDavDataStore: DataStore<Preferences> by preferencesDataStore(name = "webdav_prefs")

/**
 * WebDAV 配置仓库：基于 DataStore 持久化
 *
 * 改造（凭证加固）：密码不再明文落盘，统一走 [SecureCredentialStore] 加密后存同一个
 * `password` 键；历史明文在首次读取时就地升级为密文，升级失败保持原样（功能优先）。
 */
class WebDavConfigRepository(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val USERNAME = stringPreferencesKey("username")
        val PASSWORD = stringPreferencesKey("password")
        val REMOTE_PATH = stringPreferencesKey("remote_path")
        val LAST_SYNC_TIME = stringPreferencesKey("last_sync_time")
        // 新增（T14）：上次提示"云端有备份"的时间，用于节流，避免每次冷启动都下一遍 zip
        val CLOUD_PROMPTED_AT = stringPreferencesKey("cloud_prompted_at")
    }

    private val secureStore = SecureCredentialStore()

    /**
     * 读取配置（密码已解密）。
     * 历史明文密码在本次读取时自动加密回写，只升级一次；Keystore 不可用时保留明文不阻断。
     */
    suspend fun loadConfig(): WebDavConfig = withContext(Dispatchers.IO) {
        val prefs = context.webDavDataStore.data.first()
        val stored = prefs[Keys.PASSWORD].orEmpty()

        if (stored.isNotEmpty() && !SecureCredentialStore.isEncrypted(stored)) {
            val upgraded = secureStore.encrypt(stored)
            if (SecureCredentialStore.isEncrypted(upgraded)) {
                context.webDavDataStore.edit { it[Keys.PASSWORD] = upgraded }
                AppLog.d(TAG, "legacy plaintext password upgraded to ciphertext")
            }
        }

        val plainPassword = secureStore.decrypt(stored)

        WebDavConfig(
            serverUrl = prefs[Keys.SERVER_URL] ?: "https://dav.jianguoyun.com/dav/",
            username = prefs[Keys.USERNAME] ?: "",
            password = plainPassword,
            remotePath = prefs[Keys.REMOTE_PATH] ?: "/zhangwu_backup/",
            // 有密文但解不开 → 提示重填（Keystore 密钥随重装/恢复失效的兜底）
            passwordNeedsReentry = stored.isNotEmpty() &&
                SecureCredentialStore.isEncrypted(stored) &&
                plainPassword.isEmpty()
        )
    }

    val lastSyncTimeFlow: Flow<String> = context.webDavDataStore.data.map { prefs ->
        prefs[Keys.LAST_SYNC_TIME] ?: ""
    }

    suspend fun saveConfig(config: WebDavConfig) = withContext(Dispatchers.IO) {
        val encryptedPassword = secureStore.encrypt(config.password)
        context.webDavDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = config.serverUrl
            prefs[Keys.USERNAME] = config.username
            prefs[Keys.PASSWORD] = encryptedPassword
            prefs[Keys.REMOTE_PATH] = config.remotePath
        }
    }

    suspend fun updateLastSyncTime(timeStr: String) {
        context.webDavDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_TIME] = timeStr
        }
    }

    /** 新增（T14）：上次云端备份探测时间（毫秒时间戳），没探测过返回 0 */
    suspend fun getCloudPromptedAt(): Long {
        val raw = context.webDavDataStore.data.first()[Keys.CLOUD_PROMPTED_AT]
        return raw?.toLongOrNull() ?: 0L
    }

    /** 新增（T14）：记录本次云端备份探测时间 */
    suspend fun markCloudPrompted(now: Long) {
        context.webDavDataStore.edit { prefs ->
            prefs[Keys.CLOUD_PROMPTED_AT] = now.toString()
        }
    }

    private companion object {
        const val TAG = "WebDavConfig"
    }
}
