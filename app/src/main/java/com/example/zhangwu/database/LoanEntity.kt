package com.example.zhangwu.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 新增：借出登记 Room 实体（DB v9）。
 * returnedDate 为 null 表示借出中。
 * 对应 UI 模型 [com.example.zhangwu.model.Loan]
 */
@Entity(tableName = "loans")
data class LoanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val assetId: Long,
    val borrower: String,
    val lendDate: Long,
    val expectedReturnDate: Long? = null,
    val returnedDate: Long? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)