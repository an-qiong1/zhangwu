package com.example.zhangwu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.model.toConsumable
import com.example.zhangwu.model.toLoan
import com.example.zhangwu.model.toSubscription
import java.util.concurrent.TimeUnit

/**
 * 新增（P4）：本地到期提醒通知。
 * - 只走本地通知，不联网、不上传
 * - 同一个提醒（同一条记录 + 同一个到期日）只通知一次，到期日变了或提醒消失后再出现才会重新通知
 * - 用户没给通知权限时静默跳过，页面内红点兜底
 */
object ReminderNotifier {
    private const val CHANNEL_ID = "zhangwu_reminders"
    private const val PREFS = "reminder_notify_state"
    private const val KEY_SET = "notified_keys"
    private const val NOTIFY_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "到期提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "耗材到期、订阅扣费、借出逾期提醒"
            }
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * 传入当前全部提醒；只对没通知过的 key 发一条汇总通知。
     * @return 本次新通知条数（0 = 没新提醒或没权限）
     */
    fun notifyNew(context: Context, items: List<ReminderItem>, nowMs: Long = System.currentTimeMillis()): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notified = (prefs.getStringSet(KEY_SET, emptySet()) ?: emptySet()).toMutableSet()
        val currentKeys = items.map { it.key }.toSet()
        // 已经消失的提醒清掉标记：以后同样日期重新出现可以再提醒
        notified.retainAll(currentKeys)
        val fresh = items.filter { it.key !in notified }
        if (fresh.isEmpty()) {
            prefs.edit().putStringSet(KEY_SET, notified).apply()
            return 0
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            prefs.edit().putStringSet(KEY_SET, notified).apply()
            return 0
        }
        ensureChannel(context)
        val title = if (fresh.size == 1) {
            val one = fresh.first()
            "${one.title} · ${ReminderRules.daysLeftLabel(one.daysLeft)}"
        } else {
            "你有 ${fresh.size} 条到期提醒"
        }
        val bigText = fresh.joinToString("\n") { "${it.title}：${it.subtitle}" }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(title)
            .setContentText(fresh.first().subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFY_ID, notification) }
        notified.addAll(fresh.map { it.key })
        prefs.edit().putStringSet(KEY_SET, notified).apply()
        return fresh.size
    }
}

/** 新增（P4）：WorkManager 每日检查一次提醒，发本地通知 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val db = AppDatabase.getDatabase(applicationContext)
            val today = DateHelper.todayStart()
            val subs = db.subscriptionDao().getAllOnce().map { it.toSubscription() }
            val cons = db.consumableDao().getAllOnce().map { it.toConsumable() }
            val loans = db.loanDao().getAllOnce().map { it.toLoan() }
            val assetNames = db.assetDao().getAllOnce().associate { it.id to it.name }
            val items = ReminderRules.buildReminders(subs, cons, loans, assetNames, today)
            ReminderNotifier.notifyNew(applicationContext, items)
            Result.success()
        } catch (e: Exception) {
            // 出错不抛崩溃，交给 WorkManager 下次重试
            Result.retry()
        }
    }
}

/** 新增（P4）：提醒任务调度 */
object ReminderScheduler {
    private const val PERIODIC_NAME = "zhangwu_daily_reminder_check"
    private const val NOW_NAME = "zhangwu_reminder_check_now"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    /** 手动立刻检查一次（保存/续费后调用，通知不用等第二天） */
    fun checkNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            NOW_NAME,
            androidx.work.ExistingWorkPolicy.REPLACE,
            request
        )
    }
}