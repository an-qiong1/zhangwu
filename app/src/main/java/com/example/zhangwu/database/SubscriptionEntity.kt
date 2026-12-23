package com.example.zhangwu.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 新增：付费订阅 Room 实体（DB v9）。
 * 对应 UI 模型 [com.example.zhangwu.model.Subscription]
 */
@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val amount: Double,
    // MONTHLY / QUARTERLY / YEARLY
    val cycle: String = "MONTHLY",
    val nextDueDate: Long,
    val autoRenew: Boolean = true,
    val remindDaysBefore: Int = 3,
    val category: String = "",
    val note: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)