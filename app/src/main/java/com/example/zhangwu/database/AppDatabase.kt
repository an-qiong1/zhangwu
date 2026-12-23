package com.example.zhangwu.database

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context

@Database(
    entities = [
        AssetEntity::class,
        WishEntity::class,
        CategoryEntity::class,
        SubscriptionEntity::class,
        ConsumableEntity::class,
        LoanEntity::class
    ],
    version = 9,
    // 新增：导出 schema JSON 到 app/schemas/，作为改表与迁移校验的对照基线
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    abstract fun wishDao(): WishDao
    abstract fun categoryDao(): CategoryDao
    // 新增（DB v9）：订阅 / 耗材 / 借出
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun consumableDao(): ConsumableDao
    abstract fun loanDao(): LoanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * 版本 2 → 3 迁移：新增 wishes 表用于持久化心愿单
         * 修复：icon 默认值由 emoji 字面量改为纯 ASCII 空串。
         * 原 `DEFAULT '❤️'` 是非 ASCII 字面量，在 GBK 环境下曾写坏成问号（AGENTS 9 节反面案例）；
         * Room 插入时总是显式列出 icon 列，实际默认图标由 WishEntity/WishItem 的 Kotlin 默认值填充。
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wishes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        price REAL NOT NULL,
                        targetDate TEXT NOT NULL,
                        isPurchased INTEGER NOT NULL DEFAULT 0,
                        icon TEXT NOT NULL DEFAULT '',
                        remark TEXT NOT NULL DEFAULT '',
                        imageUri TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * 版本 3 → 4 迁移：兼容历史"夹生库"（user_version=3 但心愿表名为 wishlist）
         * 新版 WishEntity 表名为 wishes，升级时把旧表改名保留数据，避免心愿丢失
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 修复：wishlist → wishes 改名，仅当旧表存在且新表不存在时执行（幂等）
                val c1 = db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name='wishlist'")
                val hasWishlist = try { c1.moveToFirst() } finally { c1.close() }
                val c2 = db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name='wishes'")
                val hasWishes = try { c2.moveToFirst() } finally { c2.close() }
                if (hasWishlist && !hasWishes) {
                    db.execSQL("ALTER TABLE wishlist RENAME TO wishes")
                }
            }
        }

        /**
         * 版本 4 → 5 迁移：新增 categories 表，并从 assets 表回填历史分类
         * 兼容性：使用 COUNT 子查询替代 ROW_NUMBER() 窗口函数（SQLite < 3.25 不支持窗口函数）
         * 并排除"全部"这类默认分类防止重复
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                // 从 assets 表提取已有分类，回填到 categories 表
                // 使用 COUNT 子查询生成排序号，兼容旧版本 SQLite；并排除默认分类"全部"
                db.execSQL(
                    """
                    INSERT INTO categories (name, sortOrder)
                    SELECT DISTINCT a1.category,
                           (SELECT COUNT(DISTINCT a2.category)
                            FROM assets a2
                            WHERE a2.category < a1.category
                              AND a2.category != '' AND a2.category IS NOT NULL
                              AND a2.category != '全部')
                    FROM assets a1
                    WHERE a1.category != '' AND a1.category IS NOT NULL
                      AND a1.category != '全部'
                    """.trimIndent()
                )
            }
        }

        /**
         * 版本 5 → 6 迁移：清理 categories 表中的默认分类脏数据（如"全部"）
         * 防止 ViewModel 拼接时出现重复 key 导致闪退
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM categories WHERE name = '全部'")
            }
        }

        /**
         * 版本 6 → 7 迁移：对 categories 表进行全面去重清洗
         * 旧版 MIGRATION_4_5 使用 ROW_NUMBER() 导致 SELECT DISTINCT 失效，产生大量重复记录（工具/数码等）
         * 按 name 分组保留 id 最小的一条，删除所有重复行，彻底解决 key 重复闪退问题
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    DELETE FROM categories
                    WHERE id NOT IN (
                        SELECT MIN(id) FROM categories GROUP BY name
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * 版本 7 → 8 迁移：给 assets 表新增 includeInSummary 列
         * 用于控制单个资产是否计入资产总览的金额统计（数量统计和单卡片日均成本不受影响）
         * 默认值 1 = 参与总览（保持老数据历史语义）
         * 修复：兼容历史"夹生库"（列已存在时跳过 ADD COLUMN，否则升级直接崩）
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val cursor = db.query("PRAGMA table_info(assets)")
                var hasColumn = false
                try {
                    while (cursor.moveToNext()) {
                        if (cursor.getString(1) == "includeInSummary") { hasColumn = true; break }
                    }
                } finally { cursor.close() }
                if (!hasColumn) {
                    db.execSQL(
                        "ALTER TABLE assets ADD COLUMN includeInSummary INTEGER NOT NULL DEFAULT 1"
                    )
                }
            }
        }

        /**
         * 版本 8 → 9 迁移：功能扩展（来源/位置 + 订阅/耗材/借出三张表）。
         * - assets 加列 location（收纳位置）、acquisitionType（来源，纯 ASCII 默认 purchased）；
         * - 新建 subscriptions / consumables / loans 三张表；
         * - 兼容"夹生库"：列已存在时跳过 ADD COLUMN（沿用 7→8 的幂等写法）。
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "assets", "location", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "assets", "acquisitionType", "TEXT NOT NULL DEFAULT 'purchased'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS subscriptions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        amount REAL NOT NULL,
                        cycle TEXT NOT NULL,
                        nextDueDate INTEGER NOT NULL,
                        autoRenew INTEGER NOT NULL,
                        remindDaysBefore INTEGER NOT NULL,
                        category TEXT NOT NULL,
                        note TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS consumables (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        expireDate INTEGER,
                        cycleDays INTEGER,
                        lastActionDate INTEGER,
                        remindDaysBefore INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        status TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS loans (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        assetId INTEGER NOT NULL,
                        borrower TEXT NOT NULL,
                        lendDate INTEGER NOT NULL,
                        expectedReturnDate INTEGER,
                        returnedDate INTEGER,
                        note TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        /** 幂等加列：列已存在就跳过，避免历史"夹生库"升级直接崩 */
        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            definition: String
        ) {
            var exists = false
            val cursor = db.query("PRAGMA table_info($table)")
            try {
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == column) { exists = true; break }
                }
            } finally {
                cursor.close()
            }
            if (!exists) {
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "zhangwu_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
