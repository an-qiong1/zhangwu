package com.example.zhangwu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.Subscription
import java.time.LocalDate

/**
 * 新增（P2）：花销统计页。
 * 口径：支出仅自购按购入日归期；回血仅已售出按售出日归期；获赠/送出只计数；订阅单列月均。
 */
@Composable
fun StatsScreen(
    assets: List<Asset>,
    subscriptions: List<Subscription>,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    var year by remember { mutableIntStateOf(today.year) }
    var month by remember { mutableIntStateOf(today.monthValue) }
    var yearly by remember { mutableStateOf(false) }
    var showRuleDialog by remember { mutableStateOf(false) }

    val snapshot = remember(assets, subscriptions, year, month, yearly) {
        StatsCalculator.compute(
            assets = assets,
            subscriptions = subscriptions,
            year = year,
            month = month,
            yearly = yearly
        )
    }

    fun shiftPeriod(step: Int) {
        if (yearly) {
            year += step
        } else {
            var m = month + step
            var y = year
            if (m < 1) { m = 12; y-- }
            if (m > 12) { m = 1; y++ }
            month = m
            year = y
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp)
    ) {
        // 标题 + 时段切换
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "统计",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showRuleDialog = true }) {
                    Text("口径说明", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { shiftPeriod(-1) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "上一期")
                    }
                    Text(
                        text = if (yearly) "${year}年" else "${year}年${month}月",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { shiftPeriod(1) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "下一期")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeriodChip("按月", selected = !yearly) { yearly = false }
                    PeriodChip("按年", selected = yearly) { yearly = true }
                }
            }
        }

        if (!snapshot.hasAnyData) {
            item {
                CommonEmptyState(
                    icon = Icons.Default.BarChart,
                    text = "还没有可统计的数据，先去添加资产或订阅吧"
                )
            }
        } else {
            // 收支总览
            item {
                CommonCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "收支总览",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MoneyColumn("支出", "¥${"%.2f".format(snapshot.expense)}", MaterialTheme.colorScheme.onSurface)
                            MoneyColumn("回血", "¥${"%.2f".format(snapshot.income)}", MaterialTheme.colorScheme.primary)
                            MoneyColumn("净支出", "¥${"%.2f".format(snapshot.netExpense)}", MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "获赠 ${snapshot.giftedIn} 件 · 送出 ${snapshot.giftedOut} 件（不计收支）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            // 订阅小结
            item {
                CommonCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "订阅小结",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "活跃订阅 ${snapshot.subscriptionActiveCount} 项 · 月均 ¥${"%.2f".format(snapshot.subscriptionMonthly)}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "订阅单独统计，不混入上面的资产支出",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            // 近 12 个月支出柱状图（Canvas 自绘，不引图表库）
            item {
                val barColor = MaterialTheme.colorScheme.primary
                CommonCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val maxAmount = snapshot.monthlyBars.maxOfOrNull { it.amount } ?: 0.0
                        Text(
                            "近 12 个月支出",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (maxAmount > 0) "峰值 ¥${"%.2f".format(maxAmount)}" else "这 12 个月还没有自购支出",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                        ) {
                            val bars = snapshot.monthlyBars
                            if (bars.isEmpty()) return@Canvas
                            val gap = size.width * 0.02f
                            val barWidth = (size.width - gap * (bars.size - 1)) / bars.size
                            bars.forEachIndexed { index, bar ->
                                val ratio = if (maxAmount > 0) (bar.amount / maxAmount).toFloat() else 0f
                                val barHeight = (size.height * ratio).coerceAtLeast(if (bar.amount > 0) 3.dp.toPx() else 1.dp.toPx())
                                val x = index * (barWidth + gap)
                                drawRoundRect(
                                    color = if (bar.amount > 0) barColor else barColor.copy(alpha = 0.15f),
                                    topLeft = Offset(x, size.height - barHeight),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            snapshot.monthlyBars.forEach { bar ->
                                Text(
                                    text = "${bar.month}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
            // 分类占比 Top5 + 其他
            if (snapshot.categoryShares.isNotEmpty()) {
                item {
                    val barColor = MaterialTheme.colorScheme.primary
                    CommonCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "分类占比",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            snapshot.categoryShares.forEach { share ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        share.category,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.width(72.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(share.ratio.toFloat().coerceIn(0f, 1f))
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(barColor)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "¥${"%.0f".format(share.amount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(56.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 最贵购入 Top5
            if (snapshot.topExpensive.isNotEmpty()) {
                item {
                    RankCard(title = "最贵购入 Top5", items = snapshot.topExpensive, valuePrefix = "¥")
                }
            }
            // 服役中日均成本 Top5
            if (snapshot.topDailyCost.isNotEmpty()) {
                item {
                    RankCard(title = "服役中日均成本 Top5", items = snapshot.topDailyCost, valuePrefix = "¥", valueSuffix = "/天")
                }
            }
        }
    }

    if (showRuleDialog) {
        AlertDialog(
            onDismissRequest = { showRuleDialog = false },
            title = { Text("统计口径") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("· 支出：只算「自购」资产，按购入日期归到当月/当年", style = MaterialTheme.typography.bodyMedium)
                    Text("· 回血：只算「已售出」且填了售价的资产，按售出日期归期", style = MaterialTheme.typography.bodyMedium)
                    Text("· 净支出 = 支出 − 回血", style = MaterialTheme.typography.bodyMedium)
                    Text("· 获赠、送出不算收入也不算支出，只统计件数；获赠资产的估值只计入资产总览", style = MaterialTheme.typography.bodyMedium)
                    Text("· 订阅按月均单独统计（月=金额，季=金额÷3，年=金额÷12），不混入资产支出", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showRuleDialog = false }) { Text("知道了") }
            }
        )
    }
}

@Composable
private fun PeriodChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MoneyColumn(label: String, value: String, valueColor: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun RankCard(title: String, items: List<RankItem>, valuePrefix: String = "", valueSuffix: String = "") {
    CommonCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "$valuePrefix${"%.2f".format(item.value)}$valueSuffix",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}