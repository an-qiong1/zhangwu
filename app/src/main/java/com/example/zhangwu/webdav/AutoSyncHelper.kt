package com.example.zhangwu.webdav

import android.content.Context
import com.example.zhangwu.AppLog
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.database.toWishItem
import com.example.zhangwu.model.toAsset
import com.example.zhangwu.model.toConsumable
import com.example.zhangwu.model.toLoan
import com.example.zhangwu.model.toSubscription
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex

/**
 * 自动同步助手：进入 APP 时静默探测云端备份、退出 APP 时自动上传
 * 由 ProcessLifecycleOwner 观察者调用。
 *
 * 改造（T14 同步健壮性）：
 *  - 上传加锁：前后台快速来回切（下拉通知栏、切输入法都会触发 ON_STOP/ON_START）时
 *    不会并发上传同一份数据，只跑一份。
 *  - 内容指纹：本次要传的数据和上次成功传的完全一样就跳过，避免每次切后台都白传一遍 zip。
 *  - 失败重试：网络抖动失败自动重试一次（间隔 1.5 秒），仍失败只记日志不打扰用户。
 *  - 首次探测节流：云端备份提示 6 小时内最多一次，且同一进程内只提示一次，避免反复弹提示。
 */
class AutoSyncHelper(private val context: Context) {
    private val syncManager = WebDavSyncManager(context)
    private val db by lazy { AppDatabase.getDatabase(context) }

    /** 上传互斥：同一时刻只允许一次上传 */
    private val uploadMutex = Mutex()

    /** 上次成功上传的数据指纹，用于跳过无变化的上传 */
    private var lastUploadedFingerprint: String? = null

    /** 进程内只提示一次云端备份 */
    private var restoreHintShown = false

    /**
     * 退出 APP 时自动上传：从数据库读取资产+心愿+分类，上传到坚果云。
     * 进行中的上传没结束就直接返回（那一份已经是最新数据，不需要排队再传一次）。
     */
    suspend fun autoUpload() {
        if (!uploadMutex.tryLock()) {
            AppLog.d("AutoSync", "上传进行中，跳过本次触发")
            return
        }
        try {
            val config = syncManager.getConfig()
            if (!config.isConfigured) return  // 未配置则跳过
            // 密文解不开（重装/恢复导致）时不发起请求，避免拿空密码去撞 401
            if (config.passwordNeedsReentry) {
                AppLog.w("AutoSync", "密码需重填，跳过自动上传")
                return
            }

            val assets = db.assetDao().getAllAssets().first().map { it.toAsset() }
            val wishes = db.wishDao().getAllWishes().first().map { it.toWishItem() }
            val categories = db.categoryDao().getAllCategoryNames()
            // 新增（v4）：新表也随自动上传进备份
            val subscriptions = db.subscriptionDao().getAllOnce().map { it.toSubscription() }
            val consumables = db.consumableDao().getAllOnce().map { it.toConsumable() }
            val loans = db.loanDao().getAllOnce().map { it.toLoan() }

            val fingerprint = SyncFingerprint.of(assets, wishes, categories, subscriptions, consumables, loans)
            if (fingerprint == lastUploadedFingerprint) {
                AppLog.d("AutoSync", "数据无变化，跳过上传")
                return
            }

            // 失败重试一次：后台切换时网络常有一两秒断档，重试能救回大部分偶发失败
            var lastError = ""
            repeat(MAX_UPLOAD_ATTEMPTS) { attempt ->
                when (val r = syncManager.upload(assets, wishes, categories, subscriptions, consumables, loans)) {
                    is WebDavResult.Success -> {
                        lastUploadedFingerprint = fingerprint
                        AppLog.d("AutoSync", "自动上传成功")
                        return
                    }
                    is WebDavResult.Error -> {
                        lastError = r.message
                        if (attempt < MAX_UPLOAD_ATTEMPTS - 1) delay(RETRY_DELAY_MS)
                    }
                }
            }
            AppLog.w("AutoSync", "自动上传失败: $lastError")
        } catch (e: Exception) {
            AppLog.w("AutoSync", "自动上传异常: ${e.message}")
        } finally {
            uploadMutex.unlock()
        }
    }

    /**
     * 进入 APP 时：如果已配置但从未同步过，静默探测一次云端备份。
     * 不自动覆盖本地（避免数据丢失），只告诉用户"云端有备份，可去恢复"。
     *
     * @return true 表示本次应向用户提示"云端有备份"
     */
    suspend fun checkFirstSync(): Boolean {
        return try {
            if (restoreHintShown) return false
            val config = syncManager.getConfig()
            if (!config.isConfigured) return false
            if (config.passwordNeedsReentry) return false

            // 边界：只要本机有过一次成功同步记录，就说明本地是"已接管"的状态，不再提示恢复
            val lastSync = syncManager.getLastSyncTime()
            if (lastSync.isNotBlank()) return false

            // 节流：同一个提示 6 小时内最多查一次，避免每次冷启动都下一遍 zip
            val now = System.currentTimeMillis()
            val lastPromptedAt = syncManager.getCloudPromptedAt()
            if (now - lastPromptedAt < PROMPT_INTERVAL_MS) return false

            when (val r = syncManager.download()) {
                is WebDavResult.Success -> {
                    syncManager.markCloudPrompted(now)
                    restoreHintShown = true
                    AppLog.d("AutoSync", "云端有备份，提示用户手动恢复")
                    true
                }
                is WebDavResult.Error -> {
                    // 云端确实没有备份也记一笔，避免没网/没备份时每次启动都白跑
                    syncManager.markCloudPrompted(now)
                    AppLog.d("AutoSync", "云端无备份: ${r.message}")
                    false
                }
            }
        } catch (e: Exception) {
            AppLog.w("AutoSync", "首次同步检查异常: ${e.message}")
            false
        }
    }

    private companion object {
        const val MAX_UPLOAD_ATTEMPTS = 2
        const val RETRY_DELAY_MS = 1500L
        const val PROMPT_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}
