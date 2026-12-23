package com.example.zhangwu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.zhangwu.ui.theme.LocalDarkTheme
import com.example.zhangwu.ui.theme.StatusPair
import com.example.zhangwu.ui.theme.ZhangwuTheme

// 统一页面标题栏（支持返回按钮和搜索图标，标题样式与资产主页面完全一致）
@Composable
fun CommonPageTitle(
    title: String,
    showSearchIcon: Boolean = false,
    showBackButton: Boolean = false,
    horizontalPadding: Dp = 16.dp,
    onSearchClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
    // 新增（P4）：右侧铃铛入口，reminderCount > 0 时显示数量红点
    showReminderIcon: Boolean = false,
    reminderCount: Int = 0,
    onReminderClick: () -> Unit = {}
) {
    // 修复（P1-7）：有返回键时拆成「图标行 + 标题行」两行——
    // 返回键和右侧图标在上方一行，标题单独一行从 horizontalPadding（默认 16dp）起排，
    // 二级页标题左边缘因此与一级页标题对齐，不再被 48dp 返回键往右挤。
    // 无返回键的一级页保持原单行布局不变。
    if (showBackButton) {
        // 修复：返回键 48dp 点击热区里图标居中（左右各留 12dp），图标视觉左缘原本比标题多缩进 12dp。
        // 外层不再统一加 horizontalPadding，改为第一行整体左移 12dp、标题行照旧按 horizontalPadding 排，
        // 让返回箭头图标与标题文字落在同一条左基线上（热区仍保持 48dp 便于点按）。
        val backIconInset = (horizontalPadding - 12.dp).coerceAtLeast(0.dp)
        Column(modifier = Modifier.fillMaxWidth()) {
            // 第一行：返回键 + 右侧功能图标
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = backIconInset, end = backIconInset, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(48.dp) // 统一图标按钮大小
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                PageTitleTrailingActions(
                    showReminderIcon = showReminderIcon,
                    reminderCount = reminderCount,
                    onReminderClick = onReminderClick,
                    showSearchIcon = showSearchIcon,
                    onSearchClick = onSearchClick
                )
            }
            // 第二行：标题（左边缘与一级页标题同一条 16dp 基线）
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = horizontalPadding).padding(bottom = 8.dp)
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 修复：移除左侧占位符，让标题左对齐到16dp位置，与卡片左侧边框对齐
            // 标题（和资产页掌物字样完全一致）
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // 右侧：铃铛 > 搜索图标或占位符
            Spacer(modifier = Modifier.weight(1f)) // 占位符，将标题推到左侧
            PageTitleTrailingActions(
                showReminderIcon = showReminderIcon,
                reminderCount = reminderCount,
                onReminderClick = onReminderClick,
                showSearchIcon = showSearchIcon,
                onSearchClick = onSearchClick
            )
            if (!showReminderIcon && !showSearchIcon) {
                Spacer(modifier = Modifier.width(48.dp)) // 占位符保持布局平衡
            }
        }
    }
}

// 标题栏右侧功能图标（铃铛 + 搜索），单行/两行两种标题布局共用，保证样式一致
@Composable
private fun PageTitleTrailingActions(
    showReminderIcon: Boolean,
    reminderCount: Int,
    onReminderClick: () -> Unit,
    showSearchIcon: Boolean,
    onSearchClick: () -> Unit
) {
    if (showReminderIcon) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            IconButton(
                onClick = onReminderClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = "到期提醒",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp)
                )
            }
            if (reminderCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 2.dp)
                        .height(16.dp)
                        .width(if (reminderCount > 9) 22.dp else 16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (reminderCount > 99) "99+" else reminderCount.toString(),
                        color = MaterialTheme.colorScheme.onError,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
    if (showSearchIcon) {
        IconButton(
            onClick = onSearchClick,
            modifier = Modifier.size(48.dp) // 统一图标按钮大小
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = "搜索",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// 统一添加按钮
@Composable
fun CommonAddFAB(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.padding(end = 16.dp, bottom = 72.dp)
    ) {
        Icon(Icons.Filled.Add, "添加")
    }
}

// 统一空状态组件：图标 + 说明文字 + 行动按钮
@Composable
fun CommonEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    buttonText: String? = null,
    onButtonClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (buttonText != null && onButtonClick != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onButtonClick,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(buttonText, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// 统一分组小标题（设置页/备份页等分区列表共用）
@Composable
fun CommonSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
    )
}

// 统一图标块：44dp / 12dp 圆角 / 半透明语义底色
@Composable
fun CommonIconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

// 统一卡片：浅色 1dp 描边 + 1dp 轻阴影；深色只描边、无阴影（黑底黑影无效，只省 overdraw）。
// 规格见 DESIGN.md 2.1 / 103。浮层（批量操作栏、大弹窗）不要用此组件，自行保留较高阴影。
@Composable
fun CommonCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    elevation: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = LocalDarkTheme.current
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        elevation = CardDefaults.cardElevation(defaultElevation = elevation ?: if (dark) 0.dp else 1.dp),
        content = content
    )
}

// 统一状态胶囊：淡填充底 + 状态文字 + 前缀小圆点。
// 规格见 DESIGN.md 2.3 / 109：高 24dp、圆角 12dp、左右内边距 8dp、无描边；
// 浅色用浅底+深色文字，深色用深底+亮色文字。进度条/纯色块不在此列。
@Composable
fun StatusBadge(
    label: String,
    status: StatusPair,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    Row(
        modifier = modifier
            // 修复：固定 height(24.dp) 时文字换行会被裁掉，改为最小高度 24dp、内容多时可长高
            .heightIn(min = 24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(status.fill)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(status.text)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = status.text
        )
    }
}

// 统一分组列表行：图标块 + 主标题 + 副标题 + 箭头/自定义尾部
// 注意：onClick 之后的 trailing 是可组合的尾部插槽。调用方写尾随 lambda 会绑定到 trailing 上，
// 导致那段代码在每次重组时执行（历史 bug：点 tab/切深浅色自动跳浏览器、自动弹文件选择器）。
// 所以点击逻辑一律写成 onClick = { ... }，尾随 lambda 只留给真正的尾部 UI。
@Composable
fun CommonSettingRow(
    title: String,
    subtitle: String = "",
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit = {},
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CommonIconBadge(icon = icon, tint = tint)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// 统一只读日期框（改造：点文本框任意位置或右侧日历图标都弹出日期选择器，不再只能点小图标）
@Composable
fun CommonDateField(
    value: String,
    label: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            label = label?.let { { Text(it) } },
            trailingIcon = {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = "选择日期",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            singleLine = true,
            shape = shape
        )
        // 透明点击层铺满整块输入框（含右侧图标），按下水波纹也限制在输入框圆角内
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .clickable(onClick = onClick)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun CommonPageTitlePreview() {
    ZhangwuTheme {
        CommonPageTitle(
            title = "页面标题",
            showBackButton = true,
            showSearchIcon = true
        )
    }
}

@Preview
@Composable
fun CommonAddFABPreview() {
    ZhangwuTheme {
        CommonAddFAB(onClick = {})
    }
}
