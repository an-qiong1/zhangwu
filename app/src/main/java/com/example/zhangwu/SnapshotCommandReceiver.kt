package com.example.zhangwu

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.database.SnapshotApplier
import com.example.zhangwu.database.toWishItem
import com.example.zhangwu.model.toAsset
import com.example.zhangwu.model.toConsumable
import com.example.zhangwu.model.toLoan
import com.example.zhangwu.model.toSubscription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 新增（2026-12-23）：电脑 Agent 的无界面数据接口（页面不再保留导出/导入按钮）。
 *
 * 电脑端 tools/zhangwu.py 通过 adb 发广播触发：
 *  - [ACTION_EXPORT]：把当前全部数据导出成 zhangwu-snapshot.json，写到 App 外部文件目录；
 *  - [ACTION_APPLY]：读取外部文件目录里的 zhangwu-snapshot-in.json，按合并计划写库
 *    （只更新/新增，不删任何记录、不动图片），读完删掉来件文件。
 *
 * 安全边界：只读写 App 自己的外部文件目录（/sdcard/Android/data/com.example.zhangwu/files/），
 * 不碰公共下载目录；接收器声明了 DUMP 权限，只有 adb shell / 系统能触发，普通 App 调不动。
 */
class SnapshotCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_EXPORT && action != ACTION_APPLY) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val dir = context.getExternalFilesDir(null)
                if (dir == null) {
                    AppLog.w(TAG, "外部文件目录不可用，跳过 action=$action")
                    return@launch
                }
                if (action == ACTION_EXPORT) exportSnapshot(context, dir) else applySnapshot(context, dir)
            } catch (e: Exception) {
                // 只记状态与异常类型，不打数据内容
                AppLog.w(TAG, "命令执行失败 action=$action err=${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun exportSnapshot(context: Context, dir: File) {
        val db = AppDatabase.getDatabase(context)
        val assets = db.assetDao().getAllOnce().map { it.toAsset() }
        val wishes = db.wishDao().getAllOnce().map { it.toWishItem() }
        val categories = db.categoryDao().getAllCategoryNames()
        val subscriptions = db.subscriptionDao().getAllOnce().map { it.toSubscription() }
        val consumables = db.consumableDao().getAllOnce().map { it.toConsumable() }
        val loans = db.loanDao().getAllOnce().map { it.toLoan() }
        val json = DataSnapshot.exportJson(
            assets = assets,
            categories = categories,
            wishes = wishes,
            subscriptions = subscriptions,
            consumables = consumables,
            loans = loans,
            appVersion = BuildConfig.VERSION_NAME
        )
        File(dir, DataSnapshot.FILE_NAME).writeText(json, Charsets.UTF_8)
        AppLog.d(TAG, "快照已导出 assets=${assets.size} wishes=${wishes.size}")
    }

    private suspend fun applySnapshot(context: Context, dir: File) {
        val incoming = File(dir, INCOMING_FILE_NAME)
        if (!incoming.exists()) {
            AppLog.w(TAG, "未找到快照来件文件，跳过合并")
            return
        }
        val db = AppDatabase.getDatabase(context)
        val snapshot = DataSnapshot.parseJson(incoming.readText(Charsets.UTF_8))
        val plan = DataSnapshot.buildMergePlan(
            snapshot = snapshot,
            existingAssets = db.assetDao().getAllOnce().map { it.toAsset() },
            existingWishes = db.wishDao().getAllOnce().map { it.toWishItem() },
            existingCategories = db.categoryDao().getAllCategoryNames(),
            existingSubscriptions = db.subscriptionDao().getAllOnce().map { it.toSubscription() },
            existingConsumables = db.consumableDao().getAllOnce().map { it.toConsumable() },
            existingLoans = db.loanDao().getAllOnce().map { it.toLoan() }
        )
        SnapshotApplier(db).apply(plan)
        incoming.delete()
        AppLog.d(TAG, "快照已合并 ${plan.summary}")
    }

    companion object {
        private const val TAG = "SnapshotBridge"
        const val ACTION_EXPORT = "com.example.zhangwu.ACTION_EXPORT_SNAPSHOT"
        const val ACTION_APPLY = "com.example.zhangwu.ACTION_APPLY_SNAPSHOT"
        const val INCOMING_FILE_NAME = "zhangwu-snapshot-in.json"
    }
}