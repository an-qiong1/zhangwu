package com.example.zhangwu.webdav

import android.content.Context
import com.example.zhangwu.BackupArchive
import com.example.zhangwu.BackupData
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * WebDAV 同步管理器：负责把备份数据上传到坚果云 / 从坚果云下载恢复
 * 改造：改用自包含 zip（backup.json + images/），远程文件名 zhangwu_backup.zip
 */
class WebDavSyncManager(private val context: Context) {
    private val configRepo = WebDavConfigRepository(context)
    // 改造：改用全局 Gson 单例，避免每个同步管理器实例各建一份
    private val gson = com.example.zhangwu.GsonProvider.gson
    private val remoteFileName = "zhangwu_backup.zip"
    // 兼容旧云端纯 JSON 备份
    private val legacyRemoteFileName = "zhangwu_backup.json"

    /** 获取当前配置（一次性读取，密码已在仓库层解密） */
    suspend fun getConfig(): WebDavConfig = configRepo.loadConfig()

    /** 保存配置 */
    suspend fun saveConfig(config: WebDavConfig) = configRepo.saveConfig(config)

    /** 获取上次同步时间 */
    suspend fun getLastSyncTime(): String = configRepo.lastSyncTimeFlow.first()

    /** 新增（T14）：上次提示"云端有备份"的时间戳，0 表示没提示过 */
    suspend fun getCloudPromptedAt(): Long = configRepo.getCloudPromptedAt()

    /** 新增（T14）：记录一次云端备份探测，用于节流 */
    suspend fun markCloudPrompted(now: Long) = configRepo.markCloudPrompted(now)

    /** 测试连接 */
    suspend fun testConnection(): WebDavResult<Unit> = withContext(Dispatchers.IO) {
        val config = getConfig()
        if (!config.isConfigured) {
            return@withContext WebDavResult.Error("请先填写账号和密码")
        }
        WebDavClient(config).testConnection()
    }

    /**
     * 上传备份到坚果云
     * @param assets 资产列表
     * @param wishes 心愿列表
     * @param categories 分类列表
     */
    suspend fun upload(
        assets: List<Asset>,
        wishes: List<WishItem>,
        categories: List<String>,
        // 新增（v4）：云端备份同步带上订阅 / 耗材 / 借出，避免恢复时丢新表
        subscriptions: List<com.example.zhangwu.model.Subscription> = emptyList(),
        consumables: List<com.example.zhangwu.model.Consumable> = emptyList(),
        loans: List<com.example.zhangwu.model.Loan> = emptyList()
    ): WebDavResult<Unit> = withContext(Dispatchers.IO) {
        val config = getConfig()
        if (!config.isConfigured) {
            return@withContext WebDavResult.Error("请先填写账号和密码")
        }
        val backupData = BackupData(
            assets = assets,
            wishlist = wishes,
            categories = categories,
            backupTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date()),
            subscriptions = subscriptions,
            consumables = consumables,
            loans = loans
        )
        // 改造：打包成自包含 zip（含 images/ 图片）
        val imagesDir = File(context.filesDir, "images")
        val zipBytes = BackupArchive.pack(backupData, imagesDir, gson)
        val result = WebDavClient(config).upload(remoteFileName, zipBytes)
        if (result is WebDavResult.Success) {
            configRepo.updateLastSyncTime(backupData.backupTime)
        }
        result
    }

    /**
     * 从坚果云下载备份
     * @return 解析后的 BackupData，或错误信息
     */
    suspend fun download(): WebDavResult<BackupData> = withContext(Dispatchers.IO) {
        val config = getConfig()
        if (!config.isConfigured) {
            return@withContext WebDavResult.Error("请先填写账号和密码")
        }
        val client = WebDavClient(config)
        // 改造：优先下载自包含 zip 并解包图片；404 则回退旧纯 JSON 备份
        when (val r = client.download(remoteFileName)) {
            is WebDavResult.Success -> return@withContext try {
                val imagesDir = File(context.filesDir, "images")
                WebDavResult.Success(BackupArchive.unpack(r.data, imagesDir, gson))
            } catch (e: Exception) {
                WebDavResult.Error("解析备份失败: ${e.message}")
            }
            is WebDavResult.Error -> { /* 继续回退旧格式 */ }
        }
        when (val r = client.download(legacyRemoteFileName)) {
            is WebDavResult.Error -> r
            is WebDavResult.Success -> try {
                val imagesDir = File(context.filesDir, "images")
                WebDavResult.Success(BackupArchive.unpack(r.data, imagesDir, gson))
            } catch (e: Exception) {
                WebDavResult.Error("解析备份失败: ${e.message}")
            }
        }
    }
}
