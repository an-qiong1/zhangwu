package com.example.zhangwu.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zhangwu.DateHelper
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.model.Loan
import com.example.zhangwu.model.toLoan
import com.example.zhangwu.model.toLoanEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 新增：借出登记管理（P3） */
class LoanViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).loanDao()

    val loans: StateFlow<List<Loan>> = dao.getAll()
        .map { list -> list.map { it.toLoan() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 登记借出（新记录，借出日默认今天） */
    fun lend(assetId: Long, borrower: String, lendDate: Long, expectedReturnDate: Long?, note: String) =
        viewModelScope.launch {
            dao.insert(
                Loan(
                    assetId = assetId,
                    borrower = borrower.trim(),
                    lendDate = lendDate,
                    expectedReturnDate = expectedReturnDate,
                    note = note.trim()
                ).toLoanEntity()
            )
        }

    fun update(loan: Loan) = viewModelScope.launch {
        dao.update(loan.toLoanEntity())
    }

    /** 已归还：写归还日期（默认今天零点） */
    fun markReturned(loan: Loan, returnedDate: Long = DateHelper.todayStart()) = viewModelScope.launch {
        dao.update(loan.copy(returnedDate = returnedDate).toLoanEntity())
    }

    fun delete(loan: Loan) = viewModelScope.launch {
        dao.delete(loan.toLoanEntity())
    }

    fun restoreAll(list: List<Loan>) = viewModelScope.launch {
        dao.replaceAll(list.map { it.toLoanEntity() })
    }
}