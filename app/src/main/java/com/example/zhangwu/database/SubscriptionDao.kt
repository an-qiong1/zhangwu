package com.example.zhangwu.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 新增：付费订阅 DAO（DB v9） */
@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY createdAt ASC, id ASC")
    fun getAll(): Flow<List<SubscriptionEntity>>

    /** 新增：一次性读取（提醒 Worker / 到期日滚动用） */
    @Query("SELECT * FROM subscriptions ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SubscriptionEntity): Long

    @Update
    suspend fun update(item: SubscriptionEntity)

    @Delete
    suspend fun delete(item: SubscriptionEntity)

    @Query("DELETE FROM subscriptions")
    suspend fun deleteAll()

    /** 事务化批量替换：恢复备份用，失败整体回滚 */
    @Transaction
    suspend fun replaceAll(items: List<SubscriptionEntity>) {
        deleteAll()
        items.forEach { insert(it) }
    }
}