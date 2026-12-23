package com.example.zhangwu

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.example.zhangwu.model.BillingCycle
import com.example.zhangwu.model.Subscription
import com.example.zhangwu.ui.theme.ButtonLabel

/** 新增（P4）：订阅新增/编辑页 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditScreen(
    subscription: Subscription?,
    onBackClick: () -> Unit,
    onSave: (Subscription) -> Unit,
    onDelete: ((Subscription) -> Unit)? = null,
    onBackAfterSave: () -> Unit = onBackClick
) {
    val context = LocalContext.current
    val isEdit = subscription != null
    var name by remember { mutableStateOf(subscription?.name ?: "") }
    var amount by remember { mutableStateOf(subscription?.amount?.let { CsvExporter.num(it) } ?: "") }
    var cycle by remember { mutableStateOf(subscription?.cycle ?: BillingCycle.MONTHLY) }
    var nextDueDate by remember {
        mutableStateOf(DateHelper.formatDate(subscription?.nextDueDate ?: DateHelper.todayStart()))
    }
    var autoRenew by remember { mutableStateOf(subscription?.autoRenew ?: true) }
    var remindDaysBefore by remember { mutableStateOf((subscription?.remindDaysBefore ?: 3).toString()) }
    var category by remember { mutableStateOf(subscription?.category ?: "") }
    var note by remember { mutableStateOf(subscription?.note ?: "") }
    var isActive by remember { mutableStateOf(subscription?.isActive ?: true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            // 修复：真机实测标题栏与状态栏重叠，顶部补状态栏安全区
            Column(modifier = Modifier.statusBarsPadding()) {
                CommonPageTitle(title = if (isEdit) "编辑订阅" else "添加订阅", showBackButton = true, onBackClick = onBackClick)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        if (name.isBlank() || amount.isBlank()) {
                            Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val due = DateHelper.parseDate(nextDueDate)
                        if (due == null) {
                            Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val base = subscription ?: Subscription(name = name, amount = 0.0, nextDueDate = due)
                        onSave(
                            base.copy(
                                name = name.trim(),
                                amount = amount.toDoubleOrNull() ?: 0.0,
                                cycle = cycle,
                                nextDueDate = due,
                                autoRenew = autoRenew,
                                remindDaysBefore = (remindDaysBefore.toIntOrNull() ?: 3).coerceAtLeast(0),
                                category = category.trim(),
                                note = note.trim(),
                                isActive = isActive
                            )
                        )
                        onBackAfterSave()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("保存", style = ButtonLabel)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("订阅名称") },
                placeholder = { Text("如：视频会员") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("每期金额") },
                leadingIcon = { Text("¥", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("扣费周期", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BillingCycle.entries.forEach { c ->
                        FilterChip(
                            selected = cycle == c,
                            onClick = { cycle = c },
                            label = { Text(c.displayName) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            OutlinedTextField(
                value = nextDueDate,
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                label = { Text("下次扣费日") },
                readOnly = true,
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.CalendarMonth, "选择日期", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("自动续费", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = autoRenew, onCheckedChange = { autoRenew = it })
            }
            OutlinedTextField(
                value = remindDaysBefore,
                onValueChange = { remindDaysBefore = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("提前几天提醒") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("分类（选填）") },
                placeholder = { Text("如：影音、工具") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注（选填）") },
                minLines = 2,
                shape = RoundedCornerShape(12.dp)
            )
            if (isEdit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用（停用后不再提醒）", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text("  删除这条订阅", color = MaterialTheme.colorScheme.error)
                    }
                }
                Text(
                    "月均约 ¥${"%.2f".format((amount.toDoubleOrNull() ?: 0.0) / cycle.months)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateHelper.parseDate(nextDueDate) ?: DateHelper.todayStart()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { nextDueDate = DateHelper.formatDate(it) }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && subscription != null && onDelete != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除订阅") },
            text = { Text("删除「${subscription.name}」后不可恢复，确定删除吗？") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete(subscription)
                    onBackClick()
                }) { Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}