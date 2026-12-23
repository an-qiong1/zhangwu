package com.example.zhangwu.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val purchasePrice: Double,
    val purchaseDate: Long, // timestamp in milliseconds
    val expectedYears: Int,
    val category: String,
    val status: String = "服役中",
    val sellDate: Long? = null,
    val sellPrice: Double? = null,
    val remark: String = "",
    val imageUri: String? = null,
    val tags: String = "[]", // JSON string of tags
    val includeInSummary: Boolean = true, // 是否计入资产总览的金额统计（单个卡片日均成本不受影响）
    // 新增（DB v9）：收纳位置，空串表示未填
    val location: String = "",
    // 新增（DB v9）：来源 purchased 自购 / gifted 获赠 / other 其他（纯 ASCII，避 GBK 迁移坑）
    val acquisitionType: String = "purchased"
) {
    // Helper to compute used days based on purchase date
    fun getUsedDays(): Int {
        val purchase = Date(purchaseDate)
        val now = Date()
        val diff = now.time - purchase.time
        return (diff / (1000 * 60 * 60 * 24)).toInt()
    }

    // Total days expected (0 if not set)
    fun getTotalDays(): Int = if (expectedYears <= 0) 0 else expectedYears * 365

    // Remaining days
    fun getRemainingDays(): Int = maxOf(0, getTotalDays() - getUsedDays())

    // Progress (0..1)
    fun getProgress(): Float {
        val total = getTotalDays()
        if (total == 0) return 0f
        return getUsedDays().toFloat() / total
    }

    // Daily cost string: 基于实际使用天数
    fun getDailyCostString(): String {
        val days = getUsedDays()
        if (days <= 0) return "¥0"
        val daily = purchasePrice / days
        return "¥%.2f".format(daily)
    }

    // Price string formatted
    fun getPriceString(): String = "¥%.2f".format(purchasePrice)
}