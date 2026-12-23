package com.example.zhangwu

import com.example.zhangwu.model.AcquisitionType
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.AssetStatus
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.ConsumableKind
import com.example.zhangwu.model.Loan
import com.example.zhangwu.model.Subscription
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 新增（P5）：CSV 导出（纯 JVM，便于单测）。
 * - 每个 CSV 带 UTF-8 BOM，Excel 直接双击打开不乱码
 * - 逗号/引号/换行按 RFC 4180 转义
 * - 以 = + - @ 开头的文本前置单引号，防 Excel 公式注入
 * - 输出一个 zip，含 4 份 CSV
 */
object CsvExporter {
    private const val BOM = "\uFEFF"

    /** 数值展示：整数不带小数，其余保留两位 */
    fun num(value: Double?): String {
        if (value == null) return ""
        return if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(value)
    }

    /** 单元格转义：先防公式注入，再按 CSV 规则加引号 */
    fun escapeCell(raw: String): String {
        var value = raw
        val trimmedStart = value.trimStart()
        if (trimmedStart.startsWith("=") || trimmedStart.startsWith("+") ||
            trimmedStart.startsWith("-") || trimmedStart.startsWith("@")) {
            value = "'" + value
        }
        val needQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    fun buildCsv(headers: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder(BOM)
        sb.append(headers.joinToString(",") { escapeCell(it) }).append("\r\n")
        rows.forEach { row ->
            sb.append(row.joinToString(",") { escapeCell(it) }).append("\r\n")
        }
        return sb.toString()
    }

    fun assetsCsv(assets: List<Asset>, nowMs: Long = System.currentTimeMillis()): String {
        val headers = listOf(
            "ID", "名称", "分类", "标签", "状态", "来源", "价格或估值", "购入日期", "预期使用年限",
            "已用天数", "日均成本", "处置日期", "售出价格", "收纳位置", "参与总览", "备注"
        )
        val today = DateHelper.todayStart(nowMs)
        val rows = assets.map { a ->
            val usedDays = DateHelper.daysBetween(a.purchaseDate, today).coerceAtLeast(0)
            val dailyCost = if (usedDays > 0) a.purchasePrice / usedDays else null
            listOf(
                a.id.toString(),
                a.name,
                a.category,
                a.tags.joinToString("|"),
                a.status,
                a.acquisitionType.displayName,
                num(a.purchasePrice),
                DateHelper.formatDate(a.purchaseDate),
                if (a.expectedYears > 0) a.expectedYears.toString() else "",
                usedDays.toString(),
                if (dailyCost != null) "%.2f".format(dailyCost) else "",
                DateHelper.formatDate(a.sellDate),
                num(a.sellPrice),
                a.location,
                if (a.includeInSummary) "是" else "否",
                a.remark
            )
        }
        return buildCsv(headers, rows)
    }

    fun subscriptionsCsv(subs: List<Subscription>): String {
        val headers = listOf("ID", "名称", "金额", "周期", "下次扣费日", "折合月均", "自动续费", "提前提醒天数", "分类", "启用", "备注")
        val rows = subs.map { s ->
            listOf(
                s.id.toString(),
                s.name,
                num(s.amount),
                s.cycle.displayName,
                DateHelper.formatDate(s.nextDueDate),
                "%.2f".format(s.monthlyEquivalent),
                if (s.autoRenew) "是" else "否",
                s.remindDaysBefore.toString(),
                s.category,
                if (s.isActive) "是" else "否",
                s.note
            )
        }
        return buildCsv(headers, rows)
    }

    fun consumablesCsv(items: List<Consumable>): String {
        val headers = listOf("ID", "名称", "类型", "到期日或下次更换日", "周期天数", "上次更换或开封日", "提前提醒天数", "状态", "备注")
        val rows = items.map { c ->
            listOf(
                c.id.toString(),
                c.name,
                c.kind.displayName,
                DateHelper.formatDate(c.nextDueDate),
                c.cycleDays?.toString() ?: "",
                DateHelper.formatDate(c.lastActionDate),
                c.remindDaysBefore.toString(),
                c.status.displayName,
                c.note
            )
        }
        return buildCsv(headers, rows)
    }

    fun loansCsv(loans: List<Loan>, assets: List<Asset>): String {
        val headers = listOf("ID", "资产ID", "资产名称", "借出人", "借出日期", "预计归还日期", "实际归还日期", "状态", "备注")
        val nameMap = assets.associate { it.id.toLong() to it.name }
        val rows = loans.map { l ->
            listOf(
                l.id.toString(),
                l.assetId.toString(),
                nameMap[l.assetId] ?: "",
                l.borrower,
                DateHelper.formatDate(l.lendDate),
                DateHelper.formatDate(l.expectedReturnDate),
                DateHelper.formatDate(l.returnedDate),
                if (l.isReturned) "已归还" else "借出中",
                l.note
            )
        }
        return buildCsv(headers, rows)
    }

    /** 打包 4 份 CSV 成一个 zip 字节流 */
    fun exportZipBytes(
        assets: List<Asset>,
        subscriptions: List<Subscription>,
        consumables: List<Consumable>,
        loans: List<Loan>,
        nowMs: Long = System.currentTimeMillis()
    ): ByteArray {
        val files = listOf(
            "资产清单.csv" to assetsCsv(assets, nowMs),
            "订阅清单.csv" to subscriptionsCsv(subscriptions),
            "耗材清单.csv" to consumablesCsv(consumables),
            "借出记录.csv" to loansCsv(loans, assets)
        )
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos, StandardCharsets.UTF_8).use { zos ->
            files.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }
}