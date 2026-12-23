package com.example.zhangwu.model

import androidx.compose.runtime.Immutable
import com.example.zhangwu.database.LoanEntity

/** 新增：借出登记 UI 模型；returnedDate 为 null 表示借出中 */
@Immutable
data class Loan(
    val id: Long = 0,
    val assetId: Long,
    val borrower: String,
    val lendDate: Long,
    val expectedReturnDate: Long? = null,
    val returnedDate: Long? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val isReturned: Boolean
        get() = returnedDate != null

    val isOverdue: Boolean
        get() = !isReturned && expectedReturnDate != null && expectedReturnDate < System.currentTimeMillis()
}

fun LoanEntity.toLoan(): Loan = Loan(
    id = id,
    assetId = assetId,
    borrower = borrower,
    lendDate = lendDate,
    expectedReturnDate = expectedReturnDate,
    returnedDate = returnedDate,
    note = note,
    createdAt = createdAt
)

fun Loan.toLoanEntity(): LoanEntity = LoanEntity(
    id = id,
    assetId = assetId,
    borrower = borrower,
    lendDate = lendDate,
    expectedReturnDate = expectedReturnDate,
    returnedDate = returnedDate,
    note = note,
    createdAt = createdAt
)