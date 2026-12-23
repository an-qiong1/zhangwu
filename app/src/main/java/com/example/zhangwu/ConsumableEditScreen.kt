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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.ConsumableKind
import com.example.zhangwu.model.ConsumableStatus
import com.example.zhangwu.ui.theme.ButtonLabel

/** 新增（P4）：耗材新增/编辑页（保质期到期 / 周期更换） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsumableEditScreen(
    consumable: Consumable?,
    onBackClick: () -> Unit,
    onSave: (Consumable) -> Unit,
    onDelete: ((Consumable) -> Unit)? = null,
    onBackAfterSave: () -> Unit = onBackClick
) {
    val context = LocalContext.current
    val isEdit = consumable != null
    var name by remember { mutableStateOf(consumable?.name ?: "") }
    var kind by remember { mutableStateOf(consumable?.kind ?: ConsumableKind.EXPIRY) }
    var expireDate by remember {
        mutableStateOf(DateHelper.formatDate(consumable?.expireDate ?: DateHelper.plusDays(DateHelper.todayStart(), 30)))
    }
    var cycleDays by remember { mutableStateOf(consumable?.cycleDays?.toString() ?: "90") }
    var lastActionDate by remember {
        mutableStateOf(DateHelper.formatDate(consumable?.lastActionDate ?: DateHelper.todayStart()))
    }
    var remindDaysBefore by remember { mutableStateOf((consumable?.remindDaysBefore ?: 3).toString()) }
    var note by remember { mutableStateOf(consumable?.note ?: "") }
    var status by remember { mutableStateOf(consumable?.status ?: ConsumableStatus.ACTIVE) }
    var showExpirePicker by remember { mutableStateOf(false) }
    var showLastPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            // 修复：真机实测标题栏与状态栏重叠，顶部补状态栏安全区
            Column(modifier = Modifier.statusBarsPadding()) {
                CommonPageTitle(title = if (isEdit) "编辑耗材" else "添加耗材", showBackButton = true, onBackClick = onBackClick)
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
                        if (name.isBlank()) {
                            Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val expire = DateHelper.parseDate(expireDate)
                        val last = DateHelper.parseDate(lastActionDate)
                        val days = cycleDays.toIntOrNull()
                        if (kind == ConsumableKind.EXPIRY && expire == null) {
                            Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (kind == ConsumableKind.CYCLE && (days == null || days <= 0 || last == null)) {
                            Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val base = consumable ?: Consumable(name = name)
                        onSave(
                            base.copy(
                                name = name.trim(),
                                kind = kind,
                                expireDate = if (kind == ConsumableKind.EXPIRY) expire else base.expireDate,
                                cycleDays = if (kind == ConsumableKind.CYCLE) days else base.cycleDays,
                                lastActionDate = if (kind == ConsumableKind.CYCLE) last else base.lastActionDate,
                                remindDaysBefore = (remindDaysBefore.toIntOrNull() ?: 3).coerceAtLeast(0),
                                note = note.trim(),
                                status = status
                            )
                        )
                        onBackAfterSave()
                    },
                    // 修复（P1-9）：保存按钮高 52dp → 56dp，与资产/心愿表单一致（DESIGN.md 5 节）
                    modifier = Modifier.fillMaxWidth().height(56.dp),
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
                label = { Text("耗材名称") },
                placeholder = { Text("如：洗面奶、净水器滤芯") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("类型", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConsumableKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            label = { Text(k.displayName) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (kind == ConsumableKind.EXPIRY) {
                OutlinedTextField(
                    value = expireDate,
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("到期日") },
                    readOnly = true,
                    trailingIcon = {
                        IconButton(onClick = { showExpirePicker = true }) {
                            Icon(Icons.Default.CalendarMonth, "选择日期", tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            } else {
                OutlinedTextField(
                    value = cycleDays,
                    onValueChange = { cycleDays = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("每多少天换一次") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = lastActionDate,
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("上次更换/开封日期") },
                    readOnly = true,
                    trailingIcon = {
                        IconButton(onClick = { showLastPicker = true }) {
                            Icon(Icons.Default.CalendarMonth, "选择日期", tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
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
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注（选填）") },
                minLines = 2,
                shape = RoundedCornerShape(12.dp)
            )
            if (isEdit) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("状态", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ConsumableStatus.entries.forEach { s ->
                            FilterChip(
                                selected = status == s,
                                onClick = { status = s },
                                label = { Text(s.displayName) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text("  删除这条耗材", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showExpirePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateHelper.parseDate(expireDate) ?: DateHelper.todayStart()
        )
        DatePickerDialog(
            onDismissRequest = { showExpirePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { expireDate = DateHelper.formatDate(it) }
                    showExpirePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showExpirePicker = false }) { Text("取消") } }
        ) { DatePicker(state = state) }
    }
    if (showLastPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateHelper.parseDate(lastActionDate) ?: DateHelper.todayStart()
        )
        DatePickerDialog(
            onDismissRequest = { showLastPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { lastActionDate = DateHelper.formatDate(it) }
                    showLastPicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showLastPicker = false }) { Text("取消") } }
        ) { DatePicker(state = state) }
    }
    if (showDeleteConfirm && consumable != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除耗材") },
            text = { Text("删除「${consumable.name}」后不可恢复，确定删除吗？") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete(consumable)
                    onBackClick()
                }) { Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}