package com.example.zhangwu.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zhangwu.DateHelper
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.model.Subscription
import com.example.zhangwu.model.toSubscription
import com.example.zhangwu.model.toSubscriptionEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 新增：付费订阅管理（P4 提醒中心） */
class SubscriptionViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).subscriptionDao()

    val subscriptions: StateFlow<List<Subscription>> = dao.getAll()
        .map { list -> list.map { it.toSubscription() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(subscription: Subscription) = viewModelScope.launch {
        if (subscription.id == 0L) dao.insert(subscription.toSubscriptionEntity())
        else dao.update(subscription.toSubscriptionEntity())
    }

    fun delete(subscription: Subscription) = viewModelScope.launch {
        dao.delete(subscription.toSubscriptionEntity())
    }

    fun restoreAll(list: List<Subscription>) = viewModelScope.launch {
        dao.replaceAll(list.map { it.toSubscriptionEntity() })
    }

    /** 已续费 / 跳过本期：扣费日前进一个周期（过期多期会自动追到未来） */
    fun renew(subscription: Subscription) = viewModelScope.launch {
        // 修复：扣费日是今天/未来时 advanceCycle 会原样返回导致「已续费」点了没反应，改用至少前进一期的算法
        val next = DateHelper.nextAfterRenewal(
            dueMs = subscription.nextDueDate,
            cycle = subscription.cycle,
            todayMs = DateHelper.todayStart()
        )
        dao.update(subscription.copy(nextDueDate = next).toSubscriptionEntity())
    }

    /** 启用/停用 */
    fun toggleActive(subscription: Subscription) = viewModelScope.launch {
        dao.update(subscription.copy(isActive = !subscription.isActive).toSubscriptionEntity())
    }

    /** 打开 App 时调用：把已过期的到期日按周期滚动到未来（月底日期安全） */
    fun rollForwardExpired() = viewModelScope.launch {
        val today = DateHelper.todayStart()
        dao.getAllOnce().forEach { entity ->
            val item = entity.toSubscription()
            if (item.isActive && item.nextDueDate < today) {
                val next = DateHelper.rollForward(item.nextDueDate, item.cycle, today)
                dao.update(entity.copy(nextDueDate = next))
            }
        }
    }
}