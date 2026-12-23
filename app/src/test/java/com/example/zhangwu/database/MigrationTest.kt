package com.example.zhangwu.database

import android.database.Cursor
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.google.gson.JsonParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Room 迁移升级路径单测（新增）。
 *
 * 目的：迁移（2→3 … 8→9）在旧库上升级后，资产/心愿/分类不丢、字段齐全，
 * 且最终表结构与 `app/schemas/.../9.json`（当前导出 schema）一致。
 *
 * 实现：Robolectric 提供 JVM 上的真实 SQLite，不依赖真机；旧版本库因为历史上
 * `exportSchema=false` 没有 schema JSON，按迁移 SQL 反推历史结构建样板库。
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var db: SupportSQLiteDatabase

    /** 全部迁移，按 from 版本排序 */
    private val allMigrations: List<Migration> = listOf(
        AppDatabase.MIGRATION_2_3,
        AppDatabase.MIGRATION_3_4,
        AppDatabase.MIGRATION_4_5,
        AppDatabase.MIGRATION_5_6,
        AppDatabase.MIGRATION_6_7,
        AppDatabase.MIGRATION_7_8,
        AppDatabase.MIGRATION_8_9
    )

    @Before
    fun setUp() {
        helper = openInMemory(null)
        db = helper.writableDatabase
    }

    @After
    fun tearDown() {
        helper.close()
    }

    // ---------------- 主链路：v2 一路升到 v9 ----------------

    @Test
    fun v2_to_v9_keepsDataAndMatchesExportedSchema() {
        createV2Schema()
        insertV2Asset("机械键盘", 399.0, "数码", "服役中", "机械轴,办公")
        insertV2Asset("电动螺丝刀", 129.0, "工具", "已退役", "")
        insertV2Asset("旧手机", 2999.0, "数码", "已售出", "备用")
        insertV2Asset("无分类记录", 9.9, "", "服役中", "")
        insertV2Asset("脏数据默认分类", 19.9, "全部", "服役中", "")

        migrateTo(3)
        // 2→3 后心愿表已建，且默认值全是 ASCII（防 GBK 写坏 emoji）
        assertTrue(tableExists("wishes"))
        db.execSQL(
            "INSERT INTO wishes (name, price, targetDate) VALUES ('相机', 4999.0, '2027-06-01')"
        )

        migrateTo(9)

        // 资产不丢、字段值原样
        assertEquals(5, count("assets"))
        assertEquals("机械键盘", stringOf("SELECT name FROM assets WHERE id = 1"))
        assertEquals(399.0, doubleOf("SELECT purchasePrice FROM assets WHERE id = 1"), 0.001)
        assertEquals("机械轴,办公", stringOf("SELECT tags FROM assets WHERE id = 1"))
        // 7→8 新列默认 1（老数据默认计入总览）
        assertEquals(1, longOf("SELECT includeInSummary FROM assets WHERE id = 1"))
        // 8→9 新列：位置为空、来源默认自购（纯 ASCII）
        assertEquals("", stringOf("SELECT location FROM assets WHERE id = 1"))
        assertEquals("purchased", stringOf("SELECT acquisitionType FROM assets WHERE id = 1"))
        // 8→9 三张新表已建且为空
        assertTrue(tableExists("subscriptions"))
        assertTrue(tableExists("consumables"))
        assertTrue(tableExists("loans"))
        assertEquals(0, count("subscriptions"))
        assertEquals(0, count("consumables"))
        assertEquals(0, count("loans"))

        // 心愿不丢
        assertEquals(1, count("wishes"))
        assertEquals("相机", stringOf("SELECT name FROM wishes"))
        assertEquals(4999.0, doubleOf("SELECT price FROM wishes"), 0.001)
        // icon 的 SQL 默认值是纯 ASCII 空串（不再用 emoji 字面量，免得 GBK 环境写坏成问号）
        assertEquals("", stringOf("SELECT icon FROM wishes"))

        // 分类回填：去重、排除空与"全部"
        val names = stringColumn("SELECT name FROM categories ORDER BY sortOrder")
        assertEquals(listOf("工具", "数码"), names)

        assertSchemaMatchesExportedJson()
    }

    // ---------------- 3→4 夹生库改名 ----------------

    @Test
    fun v3_wishlistTable_renamedToWishes_withData() {
        createV3SchemaWithWishlist()
        db.execSQL("CREATE TABLE wishlist (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, price REAL NOT NULL, targetDate TEXT NOT NULL)")
        db.execSQL("INSERT INTO wishlist (name, price, targetDate) VALUES ('手冲壶', 269.0, '2027-01-01')")

        migrateTo(4)

        assertTrue(tableExists("wishes"))
        assertFalse(tableExists("wishlist"))
        assertEquals("手冲壶", stringOf("SELECT name FROM wishes"))

        // 幂等：当 wishes 已存在时再跑一次不报错、不覆盖
        AppDatabase.MIGRATION_3_4.migrate(db)
        assertEquals(1, count("wishes"))
    }

    // ---------------- 4→5 / 5→6 / 6→7 分类清洗 ----------------

    @Test
    fun v4_to_v7_cleansCategoryDirt() {
        createV4Schema()
        insertV4Asset("键盘", "数码")
        insertV4Asset("鼠标", "数码")
        insertV4Asset("扳手", "工具")
        insertV4Asset("默认", "全部")
        insertV4Asset("空分类", "")

        migrateTo(5)
        // 回填去重；sortOrder 按分类名字节序算（工具 0、数码 1）
        assertEquals(listOf("工具", "数码"), stringColumn("SELECT name FROM categories ORDER BY sortOrder"))

        // 手工塞入 5→6/6→7 要清理的脏数据：默认分类 + 重名分类
        db.execSQL("INSERT INTO categories (name, sortOrder) VALUES ('全部', 9)")
        db.execSQL("INSERT INTO categories (name, sortOrder) VALUES ('数码', 7)")

        migrateTo(7)

        // 重名保留 id 最小的一条（同 MIGRATION_6_7 口径），"全部"被删，剩两条
        assertEquals(2, count("categories"))
        assertEquals(listOf("数码", "工具"), stringColumn("SELECT name FROM categories ORDER BY id"))
        assertEquals(listOf("工具", "数码"), stringColumn("SELECT name FROM categories ORDER BY sortOrder"))
    }

    // ---------------- 7→8 加列 + 幂等 ----------------

    @Test
    fun v7_to_v8_addsColumnAndIsIdempotent() {
        createV4Schema()
        insertV4Asset("键盘", "数码")
        migrateTo(5)
        migrateTo(7)

        assertFalse(hasColumn("assets", "includeInSummary"))

        migrateTo(8)
        assertTrue(hasColumn("assets", "includeInSummary"))
        assertEquals(1, longOf("SELECT includeInSummary FROM assets"))

        // 夹生库：列已存在时重复执行不崩（历史上真踩过）
        AppDatabase.MIGRATION_7_8.migrate(db)
        assertEquals(1, count("assets"))
    }

    // ---------------- 8→9 加列 + 建表 + 幂等 ----------------

    @Test
    fun v8_to_v9_addsColumnsAndTables_andIsIdempotent() {
        createV2Schema()
        insertV2Asset("降噪耳机", 1999.0, "数码", "服役中", "")
        migrateTo(8)

        assertFalse(hasColumn("assets", "location"))
        assertFalse(hasColumn("assets", "acquisitionType"))
        assertFalse(tableExists("subscriptions"))
        assertFalse(tableExists("consumables"))
        assertFalse(tableExists("loans"))

        migrateTo(9)

        assertTrue(hasColumn("assets", "location"))
        assertTrue(hasColumn("assets", "acquisitionType"))
        assertEquals("", stringOf("SELECT location FROM assets"))
        assertEquals("purchased", stringOf("SELECT acquisitionType FROM assets"))
        assertTrue(tableExists("subscriptions"))
        assertTrue(tableExists("consumables"))
        assertTrue(tableExists("loans"))

        // 新表能写能读（列齐全）
        db.execSQL(
            "INSERT INTO subscriptions (name, amount, cycle, nextDueDate, autoRenew, remindDaysBefore, category, note, isActive, createdAt) " +
                "VALUES ('音乐会员', 15.0, 'MONTHLY', 1800000000000, 1, 3, '影音', '', 1, 1700000000000)"
        )
        db.execSQL(
            "INSERT INTO consumables (name, kind, expireDate, cycleDays, lastActionDate, remindDaysBefore, note, status, createdAt) " +
                "VALUES ('滤芯', 'CYCLE', NULL, 90, 1700000000000, 3, '', 'ACTIVE', 1700000000000)"
        )
        db.execSQL(
            "INSERT INTO loans (assetId, borrower, lendDate, expectedReturnDate, returnedDate, note, createdAt) " +
                "VALUES (1, '张三', 1700000000000, NULL, NULL, '', 1700000000000)"
        )
        assertEquals(1, count("subscriptions"))
        assertEquals(1, count("consumables"))
        assertEquals(1, count("loans"))

        // 夹生库：列和表都已存在时重复执行不崩、不丢数据
        AppDatabase.MIGRATION_8_9.migrate(db)
        assertEquals(1, count("assets"))
        assertEquals(1, count("subscriptions"))
        assertEquals(1, count("consumables"))
        assertEquals(1, count("loans"))
    }

    // ---------------- 工具方法 ----------------

    private fun openInMemory(onCreate: ((SupportSQLiteDatabase) -> Unit)?): SupportSQLiteOpenHelper {
        val config = SupportSQLiteOpenHelper.Configuration.builder(RuntimeEnvironment.getApplication())
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    onCreate?.invoke(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }

    /** 依次执行 from+1 … to 之间的迁移 */
    private fun migrateTo(to: Int) {
        var version = db.version
        allMigrations
            .filter { it.startVersion >= version && it.endVersion <= to }
            .sortedBy { it.startVersion }
            .forEach {
                it.migrate(db)
                db.version = it.endVersion
                version = it.endVersion
            }
    }

    /** 历史 v2 结构：assets 没有 includeInSummary，也没有 categories / wishes */
    private fun createV2Schema() {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS assets (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                purchasePrice REAL NOT NULL,
                purchaseDate INTEGER NOT NULL,
                expectedYears INTEGER NOT NULL,
                category TEXT NOT NULL,
                status TEXT NOT NULL,
                sellDate INTEGER,
                sellPrice REAL,
                remark TEXT NOT NULL,
                imageUri TEXT,
                tags TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.version = 2
    }

    private fun createV3SchemaWithWishlist() {
        createV2Schema()
        db.version = 3
    }

    private fun createV4Schema() {
        createV2Schema()
        db.version = 4
    }

    private fun insertV2Asset(name: String, price: Double, category: String, status: String, tags: String) {
        db.execSQL(
            "INSERT INTO assets (name, purchasePrice, purchaseDate, expectedYears, category, status, remark, tags) " +
                "VALUES (?, ?, 1700000000000, 3, ?, ?, '', ?)",
            arrayOf(name, price, category, status, tags)
        )
    }

    private fun insertV4Asset(name: String, category: String) = insertV2Asset(name, 1.0, category, "服役中", "")

    private fun tableExists(name: String): Boolean =
        db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name)).use { it.moveToFirst() }

    private fun hasColumn(table: String, column: String): Boolean =
        db.query("PRAGMA table_info($table)").use { c ->
            var found = false
            while (c.moveToNext()) {
                if (c.getString(1) == column) { found = true; break }
            }
            found
        }

    private fun count(table: String): Int = longOf("SELECT COUNT(*) FROM $table").toInt()

    private fun longOf(sql: String): Long = db.query(sql).use { c -> c.moveToFirst(); c.getLong(0) }

    private fun doubleOf(sql: String): Double = db.query(sql).use { c -> c.moveToFirst(); c.getDouble(0) }

    private fun stringOf(sql: String): String = db.query(sql).use { c -> c.moveToFirst(); c.getString(0) }

    private fun stringColumn(sql: String): List<String> = db.query(sql).use { c ->
        val out = mutableListOf<String>()
        while (c.moveToNext()) out.add(c.getString(0))
        out
    }

    /**
     * 迁移结果与当前导出 schema（app/schemas/…/8.json）对齐：
     * 表名集合一致、列名/类型亲和性/非空约束一致。
     */
    private fun assertSchemaMatchesExportedJson() {
        val json = JsonParser.parseString(loadSchemaJson().readText()).asJsonObject
        val entities = json.getAsJsonObject("database").getAsJsonArray("entities")
        assertEquals(6, entities.size())

        entities.forEach { element ->
            val entity = element.asJsonObject
            val tableName = entity.get("tableName").asString
            assertTrue("缺少表 $tableName", tableExists(tableName))

            val expected = linkedMapOf<String, Triple<String, Boolean, Int>>()
            val pkColumns = entity.getAsJsonObject("primaryKey")
                .getAsJsonArray("columnNames")
                .map { it.asString }
            entity.getAsJsonArray("fields").forEach { f ->
                val field = f.asJsonObject
                val column = field.get("columnName").asString
                // 可空列在 schema JSON 里省略 notNull；主键位置由 entity.primaryKey.columnNames 给出
                val notNull = field.get("notNull")?.asBoolean ?: false
                val pk = pkColumns.indexOf(column).let { if (it >= 0) it + 1 else 0 }
                expected[column] = Triple(field.get("affinity").asString, notNull, pk)
            }

            val actual = linkedMapOf<String, Triple<String, Boolean, Int>>()
            db.query("PRAGMA table_info($tableName)").use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1)
                    val affinity = normalizeAffinity(c.getString(2))
                    val notNull = c.getInt(3) != 0
                    val pk = c.getInt(5)
                    actual[name] = Triple(affinity, notNull, pk)
                }
            }

            assertEquals("表 $tableName 列名不一致", expected.keys, actual.keys)
            expected.forEach { (column, exp) ->
                val act = actual.getValue(column)
                assertEquals("$tableName.$column 类型不一致", exp.first, act.first)
                assertEquals("$tableName.$column 非空约束不一致", exp.second, act.second)
                assertEquals("$tableName.$column 主键位置不一致", exp.third, act.third)
            }
        }
    }

    private fun normalizeAffinity(declaredType: String?): String {
        val t = declaredType ?: return "BLOB"
        return when {
            t.contains("INT", ignoreCase = true) -> "INTEGER"
            t.contains("CHAR", ignoreCase = true) ||
                t.contains("CLOB", ignoreCase = true) ||
                t.contains("TEXT", ignoreCase = true) -> "TEXT"
            t.isBlank() || t.contains("BLOB", ignoreCase = true) -> "BLOB"
            t.contains("REAL", ignoreCase = true) ||
                t.contains("FLOA", ignoreCase = true) ||
                t.contains("DOUB", ignoreCase = true) -> "REAL"
            else -> "NUMERIC"
        }
    }

    /** 单测工作目录可能是模块根，也可能是仓库根，逐级向上找 schemas 目录 */
    private fun loadSchemaJson(): File {
        val rel = "schemas/com.example.zhangwu.database.AppDatabase/9.json"
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, rel)
            if (candidate.exists()) return candidate
            val nested = File(dir, "app/$rel")
            if (nested.exists()) return nested
            dir = dir.parentFile
        }
        error("找不到 schema JSON：$rel（exportSchema=true 后应生成在 app/schemas/）")
    }
}
