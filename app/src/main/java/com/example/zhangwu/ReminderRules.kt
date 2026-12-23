package com.example.zhangwu

import com.example.zhangwu.model.BillingCycle
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.ConsumableKind
import com.example.zhangwu.model.ConsumableStatus
import com.example.zhangwu.model.Loan
import com.example.zhangwu.model.Subscription
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 新增：提醒与日期相关的纯逻辑（不依赖 Android，方便 JVM 单测）。
 * 统一按本地时区「当天零点」算日期，天数差按自然日，避免跨时区/夏令时误差。
 */
object DateHelper {
    const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun toLocalDate(ms: Long): LocalDate =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    fun toMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** 当天零点毫秒 */
    fun todayStart(now: Long = System.currentTimeMillis()): Long =
        toMillis(toLocalDate(now))

    /** yyyy-MM-dd 文本，空值返回空串 */
    fun formatDate(ms: Long?): String = if (ms == null) "" else toLocalDate(ms).toString()

    /** 解析 yyyy-MM-dd，非法/空返回 null，不抛异常 */
    fun parseDate(text: String?): Long? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return null
        return runCatching { toMillis(LocalDate.parse(t)) }.getOrNull()
    }

    /** from 到 to 相差的自然日（to 在后为正） */
    fun daysBetween(fromMs: Long, toMs: Long): Long =
        toLocalDate(toMs).toEpochDay() - toLocalDate(fromMs).toEpochDay()

    fun plusDays(ms: Long, days: Int): Long =
        toMillis(toLocalDate(ms).plusDays(days.toLong()))

    /**
     * 新增：订阅扣费日前进一个周期；如果算完仍在今天之前（漏了好几期），继续推进到 >= 今天。
     * 用 java.time plusMonths，1月31日 + 1月自动落到 2 月末，不会溢出。
     */
    fun advanceCycle(fromMs: Long, cycle: BillingCycle, todayMs: Long): Long {
        if (fromMs >= todayMs) return fromMs
        var d = toLocalDate(fromMs)
        val today = toLocalDate(todayMs)
        var guard = 0
        do {
            d = d.plusMonths(cycle.months.toLong())
            guard++
        } while (toMillis(d) < todayMs && guard < 600)
        return toMillis(d)
    }

    /** 新增：把已过期的到期日按周期滚动到未来（打开 App 时调用） */
    fun rollForward(dueDate: Long, cycle: BillingCycle, todayMs: Long): Long =
        advanceCycle(dueDate, cycle, todayMs)

    /**
     * 修复：点「已续费 / 跳过本期」后的下次扣费日。
     * 必须至少前进一个周期——不能用 advanceCycle（扣费日 = 今天或未来时会原样返回，点按钮没反应）。
     * 从 max(原扣费日, 今天) 起加一个周期，月底日期安全（plusMonths 自动落到月末）。
     */
    fun nextAfterRenewal(dueMs: Long, cycle: BillingCycle, todayMs: Long): Long {
        val base = maxOf(toLocalDate(dueMs), toLocalDate(todayMs))
        return toMillis(base.plusMonths(cycle.months.toLong()))
    }
}

/** 新增：提醒类型 */
enum class ReminderKind(val displayName: String) {
    CONSUMABLE("耗材"),
    SUBSCRIPTION("订阅"),
    LOAN("借出")
}

/** 新增：提醒中心里的一条提醒 */
data class ReminderItem(
    val key: String,
    val kind: ReminderKind,
    val title: String,
    val subtitle: String,
    /** 到期日（借出逾期用预计归还日） */
    val dueDate: Long,
    /** 距到期自然日，负数 = 已过期/已逾期 */
    val daysLeft: Long,
    /** 订阅/耗材/借出记录 id */
    val refId: Long,
    /** 借出逾期关联的资产 id */
    val assetId: Long? = null
)

/** 新增：提醒生成规则（纯 JVM） */
object ReminderRules {

    /**
     * 生成当前需要展示的提醒，按剩余天数升序（越紧急越靠前）。
     * - 订阅：启用中，且 距扣费日 <= 提前提醒天数（含已过期未续费）
     * - 耗材：使用中，有下次到期日，且 距到期日 <= 提前提醒天数
     * - 借出：未归还，有预计归还日，且已逾期（剩余天数 <= 0）
     */
    fun buildReminders(
        subscriptions: List<Subscription>,
        consumables: List<Consumable>,
        loans: List<Loan>,
        assetNames: Map<Long, String> = emptyMap(),
        todayMs: Long = DateHelper.todayStart()
    ): List<ReminderItem> {
        val out = mutableListOf<ReminderItem>()

        subscriptions.filter { it.isActive }.forEach { sub ->
            val daysLeft = DateHelper.daysBetween(todayMs, sub.nextDueDate)
            if (daysLeft <= sub.remindDaysBefore) {
                val overdue = daysLeft < 0
                out += ReminderItem(
                    key = "SUB-${sub.id}-${sub.nextDueDate}",
                    kind = ReminderKind.SUBSCRIPTION,
                    title = sub.name,
                    subtitle = if (overdue) "已过期 ${-daysLeft} 天未续费 · ${sub.cycle.displayName} ¥${formatAmount(sub.amount)}"
                    else "将在 ${DateHelper.formatDate(sub.nextDueDate)} 扣费 · ${sub.cycle.displayName} ¥${formatAmount(sub.amount)}",
                    dueDate = sub.nextDueDate,
                    daysLeft = daysLeft,
                    refId = sub.id
                )
            }
        }

        consumables.filter { it.status == ConsumableStatus.ACTIVE }.forEach { c ->
            val due = c.nextDueDate ?: return@forEach
            val daysLeft = DateHelper.daysBetween(todayMs, due)
            if (daysLeft <= c.remindDaysBefore) {
                val overdue = daysLeft < 0
                val actionText = when (c.kind) {
                    ConsumableKind.EXPIRY -> if (overdue) "已过期 ${-daysLeft} 天" else "将在 ${DateHelper.formatDate(due)} 到期"
                    ConsumableKind.CYCLE -> if (overdue) "已超期 ${-daysLeft} 天该换了" else "将在 ${DateHelper.formatDate(due)} 该更换"
                }
                out += ReminderItem(
                    key = "CON-${c.id}-$due",
                    kind = ReminderKind.CONSUMABLE,
                    title = c.name,
                    subtitle = "${c.kind.displayName} · $actionText",
                    dueDate = due,
                    daysLeft = daysLeft,
                    refId = c.id
                )
            }
        }

        loans.filter { !it.isReturned && it.expectedReturnDate != null }.forEach { loan ->
            val due = loan.expectedReturnDate ?: return@forEach
            val daysLeft = DateHelper.daysBetween(todayMs, due)
            if (daysLeft <= 0) {
                val assetName = assetNames[loan.assetId] ?: "资产#${loan.assetId}"
                out += ReminderItem(
                    key = "LOAN-${loan.id}-$due",
                    kind = ReminderKind.LOAN,
                    title = "$assetName · 借给 ${loan.borrower}",
                    subtitle = if (daysLeft < 0) "已逾期 ${-daysLeft} 天未归还（预计 ${DateHelper.formatDate(due)}）"
                    else "今天到期应归还（预计 ${DateHelper.formatDate(due)}）",
                    dueDate = due,
                    daysLeft = daysLeft,
                    refId = loan.id,
                    assetId = loan.assetId
                )
            }
        }

        return out.sortedWith(compareBy<ReminderItem> { it.daysLeft }.thenBy { it.title })
    }

    /** 金额展示：整数不显示小数，否则保留两位 */
    fun formatAmount(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(value)

    /** 剩余天数的中文短描述，用于列表右侧 */
    fun daysLeftLabel(daysLeft: Long): String = when {
        daysLeft < 0 -> "已逾期 ${-daysLeft} 天"
        daysLeft == 0L -> "今天"
        else -> "$daysLeft 天后"
    }
}