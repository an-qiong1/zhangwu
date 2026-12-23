package com.example.zhangwu.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 新增：借出登记 DAO（DB v9） */
@Dao
interface LoanDao {
    @Query("SELECT * FROM loans ORDER BY lendDate DESC, id DESC")
    fun getAll(): Flow<List<LoanEntity>>

    /** 新增：一次性读取（提醒 Worker 用） */
    @Query("SELECT * FROM loans ORDER BY lendDate DESC, id DESC")
    suspend fun getAllOnce(): List<LoanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LoanEntity): Long

    @Update
    suspend fun update(item: LoanEntity)

    @Delete
    suspend fun delete(item: LoanEntity)

    @Query("DELETE FROM loans")
    suspend fun deleteAll()

    /** 事务化批量替换：恢复备份用，失败整体回滚 */
    @Transaction
    suspend fun replaceAll(items: List<LoanEntity>) {
        deleteAll()
        items.forEach { insert(it) }
    }
}