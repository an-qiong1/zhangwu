package com.example.zhangwu

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.zhangwu.ui.theme.LocalExtendedColors
import com.example.zhangwu.ui.theme.Motion
import com.example.zhangwu.ui.theme.ZhangwuTheme
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import android.widget.Toast
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import com.example.zhangwu.viewmodel.ThemeViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun SettingScreen(
    assetsList: List<Asset> = emptyList(),
    wishlistItems: List<WishItem> = emptyList(),
    categoriesList: List<String> = listOf("全部", "通勤代步", "文娱数码", "穿戴配饰"),
    onOpenCategoryManager: () -> Unit = {},
    onOpenBackupRestore: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onOpenReward: () -> Unit = {},
    // 改造（v4）：恢复回调改为整包 BackupData（含订阅/耗材/借出）
    onRestoreSuccess: (BackupData) -> Unit = {}
) {
    val context = LocalContext.current
    val extended = LocalExtendedColors.current
    val themeViewModel: ThemeViewModel = viewModel()
    // 修复：选中态直接订阅 ViewModel，不再经 LocalThemeState 中转，避免切换时双路径状态不同步
    val viewModelThemeMode by themeViewModel.themeMode.collectAsState()

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        // 改造：底部留白 112dp，和资产页/心愿页统一（72dp 悬浮胶囊 + 呼吸空间）
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 统一：与资产页、心愿单一样用标准顶部标题栏，保持三个一级页标题位置一致
        item {
            CommonPageTitle(title = "设置", horizontalPadding = 0.dp)
        }

        // ===== 外观：主题模式 =====
        item {
            CommonSectionTitle("外观")
            CommonCard(
                Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "主题模式",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 修复：选中态与点击统一走 ViewModel 订阅值（viewModelThemeMode），不再手动改 localThemeMode，避免双路径撕裂
                        ThemeOption("跟随系统", Icons.Default.Smartphone, viewModelThemeMode == ThemeViewModel.ThemeMode.FOLLOW_SYSTEM, Modifier.weight(1f)) {
                            themeViewModel.setThemeMode(ThemeViewModel.ThemeMode.FOLLOW_SYSTEM)
                        }
                        ThemeOption("浅色", Icons.Default.LightMode, viewModelThemeMode == ThemeViewModel.ThemeMode.LIGHT, Modifier.weight(1f)) {
                            themeViewModel.setThemeMode(ThemeViewModel.ThemeMode.LIGHT)
                        }
                        ThemeOption("深色", Icons.Default.DarkMode, viewModelThemeMode == ThemeViewModel.ThemeMode.DARK, Modifier.weight(1f)) {
                            themeViewModel.setThemeMode(ThemeViewModel.ThemeMode.DARK)
                        }
                    }
                }
            }
        }

        // ===== 数据管理 =====
        item {
            CommonSectionTitle("数据管理")
            CommonCard(
                Modifier.fillMaxWidth()
            ) {
                Column {
                    CommonSettingRow("分类管理", "整理资产分类", Icons.Default.Category, MaterialTheme.colorScheme.primary, onOpenCategoryManager)
                    SettingDivider()
                    CommonSettingRow("备份与恢复", "导出到本地或坚果云", Icons.Default.Backup, MaterialTheme.colorScheme.primary, onOpenBackupRestore)
                }
            }
        }

        // ===== 其他 =====
        item {
            CommonSectionTitle("其他")
            CommonCard(
                Modifier.fillMaxWidth()
            ) {
                Column {
                    CommonSettingRow("问题反馈", "提建议或报告问题", Icons.Default.Feedback, MaterialTheme.colorScheme.primary, onOpenFeedback)
                    SettingDivider()
                    CommonSettingRow("打赏一下", "支持开发者", Icons.Default.MonetizationOn, MaterialTheme.colorScheme.primary, onOpenReward)
                    SettingDivider()
                    // 修复：必须用 onClick = {} 显式传点击，写成尾随 lambda 会被绑到 CommonSettingRow 的 trailing 插槽上，
                    // 变成每次刷新界面都直接执行一次（导致点 tab、切深浅色都跳浏览器）
                    CommonSettingRow(
                        title = "开源地址",
                        subtitle = "github.com/an-qiong1/zhangwu",
                        icon = Icons.Default.Code,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/an-qiong1/zhangwu"))
                            runCatching {
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, "未检测到浏览器，请安装后重试", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        // ===== 版本 =====
        // 修复：设置页内容较短不会滚动，两行版本块会压在悬浮胶囊上被切掉，改成单行小字
        // 改造：版本号不再写死，直接读安装包的 versionName，避免以后改版本漏改这里
        item {
            Text(
                "掌物 ${BuildConfig.VERSION_NAME} · 本地存储，数据只在你的设备上",
                style = MaterialTheme.typography.bodySmall,
                color = extended.onSurfaceTertiary,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

/** 主题选项卡片（图标 + 文字 + 选中态） */
@Composable
private fun ThemeOption(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // 统一按压口径（与首页分类胶囊/底栏一致）：选中态按下换 primaryPressed，颜色过渡走 Fast 档 120ms
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val extended = LocalExtendedColors.current
    val targetContainer = when {
        selected && pressed -> extended.primaryPressed
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val container by animateColorAsState(targetValue = targetContainer, animationSpec = Motion.tweenFast(), label = "themeOptionBg")
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, color = content, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

/** 分隔线 */
@Composable
private fun SettingDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Preview
@Composable
fun SettingPreview() {
    ZhangwuTheme { SettingScreen() }
}
