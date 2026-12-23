package com.example.zhangwu.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// 新增：Material3 ColorScheme 装不下的扩展语义色。
// 口径见 DESIGN.md 2.3（状态色分文字/填充两套）、第 4 节（文字层级）。
// 业务代码只引用这里的角色，不直接写 hex。

/** 单个状态的颜色：[text] 胶囊内文字/图标，[fill] 胶囊底，[bar] 进度条/纯色块专用（非文字，浅色白底上需可见）。 */
@Immutable
data class StatusPair(
    val text: Color,
    val fill: Color,
    val bar: Color
)

@Immutable
data class ExtendedColors(
    // 服役中 / 已购入（完成态）
    val statusActive: StatusPair,
    // 已退役
    val statusRetired: StatusPair,
    // 已售出
    val statusSold: StatusPair,
    // 新增：已送出 / 获赠（中性灰蓝档，区别于服役/退役/售出三色）
    val statusGifted: StatusPair,

    // 第三级弱化文字：占位提示、不可用说明（次于 onSurfaceVariant）
    val onSurfaceTertiary: Color,

    // 禁用态成套：文字 / 底色 / 描边
    val disabledText: Color,
    val disabledContainer: Color,
    val disabledBorder: Color,

    // 主色按压档 / 禁用档 / 主色浅底按压档（底栏选中项等 primaryContainer 底色按下用）
    val primaryPressed: Color,
    val primaryDisabled: Color,
    val primaryContainerPressed: Color
)

// ============ 浅色 ============
// 胶囊：浅色浅底 + 柔和文字（用户要求浅绿/浅黄观感，不要深色块）；
// 文字取可读边界内最淡的一档，压在浅 fill 底上；bar 进度条用中等深度保证白底可见。
val LightExtendedColors = ExtendedColors(
    statusActive = StatusPair(text = Color(0xFF16A34A), fill = Color(0xFFE9F7EE), bar = Color(0xFF15803D)),
    statusRetired = StatusPair(text = Color(0xFFD97706), fill = Color(0xFFFBF4E3), bar = Color(0xFF854D0E)),
    statusSold = StatusPair(text = Color(0xFFDC2626), fill = Color(0xFFFCEAEA), bar = Color(0xFFB91C1C)),
    statusGifted = StatusPair(text = Color(0xFF475569), fill = Color(0xFFEEF2F6), bar = Color(0xFF64748B)),

    onSurfaceTertiary = Color(0xFF6B7280),

    disabledText = Color(0xFF9CA3AF),
    disabledContainer = Color(0xFFF1F3F4),
    disabledBorder = Color(0xFFE5E6EB),

    primaryPressed = Color(0xFF0E4CD9),
    primaryDisabled = Color(0xFFB5D0FF),
    primaryContainerPressed = Color(0xFFCFE0FF)
)

// ============ 深色 ============
val DarkExtendedColors = ExtendedColors(
    statusActive = StatusPair(text = Color(0xFF4ADE80), fill = Color(0xFF1E3327), bar = Color(0xFF4ADE80)),
    statusRetired = StatusPair(text = Color(0xFFFDE68A), fill = Color(0xFF332B18), bar = Color(0xFFFDE68A)),
    statusSold = StatusPair(text = Color(0xFFFCA5A5), fill = Color(0xFF33201F), bar = Color(0xFFFCA5A5)),
    statusGifted = StatusPair(text = Color(0xFFCBD5E1), fill = Color(0xFF2A2F36), bar = Color(0xFF94A3B8)),

    onSurfaceTertiary = Color(0xFF9CA3AF),

    disabledText = Color(0xFF6B7280),
    disabledContainer = Color(0xFF272727),
    disabledBorder = Color(0xFF34383E),

    primaryPressed = Color(0xFF8FB8FF),
    primaryDisabled = Color(0xFF3A5A86),
    primaryContainerPressed = Color(0xFF163C94)
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
