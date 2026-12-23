package com.example.zhangwu.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 新增：耗材 Room 实体（DB v9）。
 * kind=EXPIRY 用 expireDate；kind=CYCLE 用 cycleDays + lastActionDate。
 * 对应 UI 模型 [com.example.zhangwu.model.Consumable]
 */
@Entity(tableName = "consumables")
data class ConsumableEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    // EXPIRY（到期日） / CYCLE（周期更换）
    val kind: String = "EXPIRY",
    val expireDate: Long? = null,
    val cycleDays: Int? = null,
    val lastActionDate: Long? = null,
    val remindDaysBefore: Int = 3,
    val note: String = "",
    // ACTIVE / FINISHED / DISCARDED
    val status: String = "ACTIVE",
    val createdAt: Long = System.currentTimeMillis()
)