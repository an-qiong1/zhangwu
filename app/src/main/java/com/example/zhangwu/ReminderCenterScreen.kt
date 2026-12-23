package com.example.zhangwu

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.ConsumableKind
import com.example.zhangwu.model.ConsumableStatus
import com.example.zhangwu.model.Subscription
import com.example.zhangwu.ui.theme.LocalExtendedColors
import com.example.zhangwu.viewmodel.ConsumableViewModel
import com.example.zhangwu.viewmodel.LoanViewModel
import com.example.zhangwu.viewmodel.SubscriptionViewModel

/** 新增（P4）：提醒中心 —— 耗材到期 / 订阅扣费 / 借出逾期，统一按剩余天数升序 */
@Composable
fun ReminderCenterScreen(
    allAssets: List<Asset>,
    onBackClick: () -> Unit,
    onEditSubscription: (Subscription?) -> Unit,
    onEditConsumable: (Consumable?) -> Unit,
    onOpenAsset: (Asset) -> Unit
) {
    val context = LocalContext.current
    val subscriptionViewModel: SubscriptionViewModel = viewModel()
    val consumableViewModel: ConsumableViewModel = viewModel()
    val loanViewModel: LoanViewModel = viewModel()
    val subscriptions by subscriptionViewModel.subscriptions.collectAsState()
    val consumables by consumableViewModel.consumables.collectAsState()
    val loans by loanViewModel.loans.collectAsState()

    // Android 13+ 通知权限：进入提醒中心时请求一次，拒绝也不影响页面内红点/列表
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val assetNames = remember(allAssets) { allAssets.associate { it.id.toLong() to it.name } }
    val reminders = remember(subscriptions, consumables, loans, assetNames) {
        ReminderRules.buildReminders(subscriptions, consumables, loans, assetNames)
    }
    var filter by remember { mutableStateOf<ReminderKind?>(null) }
    val shown = remember(reminders, filter) {
        if (filter == null) reminders else reminders.filter { it.kind == filter }
    }
    val activeSubs = subscriptions.filter { it.isActive }
    val monthly = activeSubs.sumOf { it.monthlyEquivalent }

    fun afterAction() {
        // 数据变了立刻跑一次检查，让通知状态跟上（已消除的提醒不会再弹）
        ReminderScheduler.checkNow(context)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            // 修复：真机实测标题栏与状态栏重叠，顶部补状态栏安全区
            Column(modifier = Modifier.statusBarsPadding()) {
                CommonPageTitle(
                    title = "提醒中心",
                    showBackButton = true,
                    onBackClick = onBackClick
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)
        ) {
            // 订阅小结 + 添加入口
            item {
                CommonCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "活跃订阅 ${activeSubs.size} 项 · 月均 ¥${"%.2f".format(monthly)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "到期前会在手机上本地提醒；订阅月均单独统计，不混入资产支出",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onEditSubscription(null) },
                                modifier = Modifier.weight(1f)
                            ) { Text("添加订阅") }
                            OutlinedButton(
                                onClick = { onEditConsumable(null) },
                                modifier = Modifier.weight(1f)
                            ) { Text("添加耗材") }
                        }
                    }
                }
            }

            // 筛选 chips
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("全部") })
                    ReminderKind.entries.forEach { kind ->
                        FilterChip(
                            selected = filter == kind,
                            onClick = { filter = kind },
                            label = { Text(kind.displayName) }
                        )
                    }
                }
            }

            if (shown.isEmpty()) {
                item {
                    CommonEmptyState(
                        icon = Icons.Default.Notifications,
                        text = if (reminders.isEmpty()) "目前没有快到期的提醒" else "这个类型下暂时没有提醒"
                    )
                }
            } else {
                items(shown, key = { it.key }) { item ->
                    val ext = LocalExtendedColors.current
                    val badgeStatus = when {
                        item.daysLeft < 0 -> ext.statusSold
                        item.daysLeft <= 1 -> ext.statusRetired
                        else -> ext.statusActive
                    }
                    CommonCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(
                                    label = item.kind.displayName,
                                    status = ext.statusGifted,
                                    showDot = false
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusBadge(
                                    label = ReminderRules.daysLeftLabel(item.daysLeft),
                                    status = badgeStatus,
                                    showDot = false
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (item.kind) {
                                    ReminderKind.SUBSCRIPTION -> {
                                        val sub = subscriptions.firstOrNull { it.id == item.refId }
                                        if (sub != null) {
                                            TextButton(onClick = {
                                                subscriptionViewModel.renew(sub)
                                                afterAction()
                                            }) { Text("已续费") }
                                            TextButton(onClick = {
                                                subscriptionViewModel.renew(sub)
                                                afterAction()
                                            }) { Text("跳过本期") }
                                            TextButton(onClick = { onEditSubscription(sub) }) { Text("编辑") }
                                            TextButton(onClick = {
                                                subscriptionViewModel.toggleActive(sub)
                                                afterAction()
                                            }) { Text("停用") }
                                        }
                                    }
                                    ReminderKind.CONSUMABLE -> {
                                        val con = consumables.firstOrNull { it.id == item.refId }
                                        if (con != null) {
                                            TextButton(onClick = {
                                                consumableViewModel.markReplaced(con)
                                                afterAction()
                                            }) { Text(if (con.kind == ConsumableKind.CYCLE) "已更换" else "已用完") }
                                            TextButton(onClick = {
                                                consumableViewModel.markFinished(con, discarded = true)
                                                afterAction()
                                            }) { Text("已丢弃") }
                                            TextButton(onClick = { onEditConsumable(con) }) { Text("编辑") }
                                        }
                                    }
                                    ReminderKind.LOAN -> {
                                        val loan = loans.firstOrNull { it.id == item.refId }
                                        if (loan != null) {
                                            TextButton(onClick = {
                                                loanViewModel.markReturned(loan)
                                                afterAction()
                                            }) { Text("已归还") }
                                        }
                                        val asset = allAssets.firstOrNull { it.id.toLong() == (item.assetId ?: -1L) }
                                        if (asset != null) {
                                            TextButton(onClick = { onOpenAsset(asset) }) { Text("查看资产") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 全部订阅管理
            if (subscriptions.isNotEmpty()) {
                item {
                    Text(
                        "全部订阅 ${subscriptions.size} 项（点一条可编辑）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                    )
                }
                items(subscriptions, key = { "sub-${it.id}" }) { sub ->
                    CommonCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditSubscription(sub) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    sub.name + if (!sub.isActive) "（已停用）" else "",
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${sub.cycle.displayName} ¥${ReminderRules.formatAmount(sub.amount)} · 下次 ${DateHelper.formatDate(sub.nextDueDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "月均 ¥${"%.2f".format(sub.monthlyEquivalent)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 全部耗材管理
            if (consumables.isNotEmpty()) {
                item {
                    Text(
                        "全部耗材 ${consumables.size} 项（点一条可编辑）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                    )
                }
                items(consumables, key = { "con-${it.id}" }) { con ->
                    CommonCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditConsumable(con) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    con.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${con.kind.displayName} · ${con.status.displayName}" +
                                        (con.nextDueDate?.let { " · ${DateHelper.formatDate(it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (con.status == ConsumableStatus.ACTIVE) {
                                TextButton(onClick = {
                                    consumableViewModel.markReplaced(con)
                                    afterAction()
                                }) { Text(if (con.kind == ConsumableKind.CYCLE) "已更换" else "已用完") }
                            } else {
                                TextButton(onClick = {
                                    consumableViewModel.reactivate(con)
                                    afterAction()
                                }) { Text("恢复启用") }
                            }
                        }
                    }
                }
            }
        }
    }
}