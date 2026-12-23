package com.example.zhangwu.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zhangwu.DateHelper
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.ConsumableKind
import com.example.zhangwu.model.ConsumableStatus
import com.example.zhangwu.model.toConsumable
import com.example.zhangwu.model.toConsumableEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 新增：耗材管理（保质期到期 / 周期更换，P4 提醒中心） */
class ConsumableViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).consumableDao()

    val consumables: StateFlow<List<Consumable>> = dao.getAll()
        .map { list -> list.map { it.toConsumable() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(consumable: Consumable) = viewModelScope.launch {
        if (consumable.id == 0L) dao.insert(consumable.toConsumableEntity())
        else dao.update(consumable.toConsumableEntity())
    }

    fun delete(consumable: Consumable) = viewModelScope.launch {
        dao.delete(consumable.toConsumableEntity())
    }

    fun restoreAll(list: List<Consumable>) = viewModelScope.launch {
        dao.replaceAll(list.map { it.toConsumableEntity() })
    }

    /** 已更换：周期耗材把上次更换日改为今天，下次到期日自动顺延 */
    fun markReplaced(consumable: Consumable) = viewModelScope.launch {
        val today = DateHelper.todayStart()
        val updated = when (consumable.kind) {
            ConsumableKind.CYCLE -> consumable.copy(lastActionDate = today)
            ConsumableKind.EXPIRY -> consumable.copy(expireDate = null)
        }
        dao.update(updated.toConsumableEntity())
    }

    /** 已用完 / 已丢弃：停用，不再提醒 */
    fun markFinished(consumable: Consumable, discarded: Boolean = false) = viewModelScope.launch {
        dao.update(
            consumable.copy(
                status = if (discarded) ConsumableStatus.DISCARDED else ConsumableStatus.FINISHED
            ).toConsumableEntity()
        )
    }

    /** 重新启用 */
    fun reactivate(consumable: Consumable) = viewModelScope.launch {
        dao.update(consumable.copy(status = ConsumableStatus.ACTIVE).toConsumableEntity())
    }
}