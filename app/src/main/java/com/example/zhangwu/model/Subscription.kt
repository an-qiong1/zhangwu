package com.example.zhangwu.model

import androidx.compose.runtime.Immutable
import com.example.zhangwu.database.SubscriptionEntity

/** 新增：订阅扣费周期（DB 存 code，UI 显示中文） */
enum class BillingCycle(val code: String, val displayName: String, val months: Int) {
    MONTHLY("MONTHLY", "每月", 1),
    QUARTERLY("QUARTERLY", "每季", 3),
    YEARLY("YEARLY", "每年", 12);

    companion object {
        fun fromCode(code: String?): BillingCycle =
            entries.firstOrNull { it.code == code } ?: MONTHLY

        /** 兼容快照里的中文展示值 */
        fun fromDisplay(text: String?): BillingCycle =
            entries.firstOrNull { it.displayName == text } ?: fromCode(text)
    }
}

/** 新增：付费订阅 UI 模型 */
@Immutable
data class Subscription(
    val id: Long = 0,
    val name: String,
    val amount: Double,
    val cycle: BillingCycle = BillingCycle.MONTHLY,
    /** 下次扣费日（当天零点毫秒时间戳） */
    val nextDueDate: Long,
    val autoRenew: Boolean = true,
    val remindDaysBefore: Int = 3,
    val category: String = "",
    val note: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** 折合月均：月 = amount，季 = amount/3，年 = amount/12 */
    val monthlyEquivalent: Double
        get() = amount / cycle.months

    /** 折合年均 */
    val yearlyEquivalent: Double
        get() = monthlyEquivalent * 12
}

fun SubscriptionEntity.toSubscription(): Subscription = Subscription(
    id = id,
    name = name,
    amount = amount,
    cycle = BillingCycle.fromCode(cycle),
    nextDueDate = nextDueDate,
    autoRenew = autoRenew,
    remindDaysBefore = remindDaysBefore,
    category = category,
    note = note,
    isActive = isActive,
    createdAt = createdAt
)

fun Subscription.toSubscriptionEntity(): SubscriptionEntity = SubscriptionEntity(
    id = id,
    name = name,
    amount = amount,
    cycle = cycle.code,
    nextDueDate = nextDueDate,
    autoRenew = autoRenew,
    remindDaysBefore = remindDaysBefore,
    category = category,
    note = note,
    isActive = isActive,
    createdAt = createdAt
)