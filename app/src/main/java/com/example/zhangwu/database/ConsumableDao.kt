package com.example.zhangwu.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 新增：耗材 DAO（DB v9） */
@Dao
interface ConsumableDao {
    @Query("SELECT * FROM consumables ORDER BY createdAt ASC, id ASC")
    fun getAll(): Flow<List<ConsumableEntity>>

    /** 新增：一次性读取（提醒 Worker 用） */
    @Query("SELECT * FROM consumables ORDER BY createdAt ASC, id ASC")
    suspend fun getAllOnce(): List<ConsumableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ConsumableEntity): Long

    @Update
    suspend fun update(item: ConsumableEntity)

    @Delete
    suspend fun delete(item: ConsumableEntity)

    @Query("DELETE FROM consumables")
    suspend fun deleteAll()

    /** 事务化批量替换：恢复备份用，失败整体回滚 */
    @Transaction
    suspend fun replaceAll(items: List<ConsumableEntity>) {
        deleteAll()
        items.forEach { insert(it) }
    }
}