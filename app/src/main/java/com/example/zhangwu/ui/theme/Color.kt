package com.example.zhangwu.ui.theme

import androidx.compose.ui.graphics.Color

// 全局统一色值规范 - 浅色模式
val LightPrimary = Color(0xFF165DFF) // 主色（品牌色）
val LightOnPrimary = Color.White
val LightPrimaryContainer = Color(0xFFE6F0FF)
val LightOnPrimaryContainer = Color(0xFF001A4D)
val LightSecondary = Color(0xFF535F7A)
val LightOnSecondary = Color.White
val LightSecondaryContainer = Color(0xFFE7EBF5)
val LightOnSecondaryContainer = Color(0xFF111C33)
val LightTertiary = Color(0xFF72577D)
val LightOnTertiary = Color.White
val LightTertiaryContainer = Color(0xFFF3E7F8)
val LightOnTertiaryContainer = Color(0xFF2A1233)
val LightError = Color(0xFFB3261E)
val LightOnError = Color.White
val LightErrorContainer = Color(0xFFF9DEDC)
val LightOnErrorContainer = Color(0xFF410E0B)
val LightBackground = Color(0xFFF8F9FA) // 页面背景色
val LightOnBackground = Color(0xFF121212) // 一级文字色
val LightSurface = Color(0xFFFFFFFF) // 卡片/模块背景色
val LightOnSurface = Color(0xFF121212) // 一级文字色
val LightSurfaceVariant = Color(0xFFF1F3F4)
val LightOnSurfaceVariant = Color(0xFF4B5563)
val LightOutline = Color(0xFFE5E6EB) // 边框/分割线色
val LightOutlineVariant = Color(0xFFD1D5DB)

// 全局统一色值规范 - 深色模式
val DarkPrimary = Color(0xFF3B82F6) // 主色（品牌色）
val DarkOnPrimary = Color.Black
val DarkPrimaryContainer = Color(0xFF002F66)
val DarkOnPrimaryContainer = Color(0xFFE6F0FF)
val DarkSecondary = Color(0xFFC8D0E0)
val DarkOnSecondary = Color(0xFF111C33)
val DarkSecondaryContainer = Color(0xFF36415A)
val DarkOnSecondaryContainer = Color(0xFFE7EBF5)
val DarkTertiary = Color(0xFFE7C8F0)
val DarkOnTertiary = Color(0xFF2A1233)
val DarkTertiaryContainer = Color(0xFF4A3757)
val DarkOnTertiaryContainer = Color(0xFFF3E7F8)
val DarkError = Color(0xFFF2B8B5)
val DarkOnError = Color(0xFF601410)
val DarkErrorContainer = Color(0xFF8C1D18)
val DarkOnErrorContainer = Color(0xFFF9DEDC)
val DarkBackground = Color(0xFF121212) // 页面背景色
val DarkOnBackground = Color(0xFFFFFFFF) // 一级文字色
val DarkSurface = Color(0xFF2A2A2A) // 卡片/模块背景色
val DarkOnSurface = Color(0xFFFFFFFF) // 一级文字色
// 修复：以下深色常量原为 6 位十六进制，alpha=00 全透明；统一补 0xFF 前缀。
val DarkSurfaceVariant = Color(0xFF3A3A3A) // 未选中态按钮背景
val DarkOnSurfaceVariant = Color(0xFFE0E0E0) // 未选中态文字
val DarkOutline = Color(0xFF3A3A3A) // 边框/分割线色
val DarkOutlineVariant = Color(0xFF4D4D4D)

// 状态色
val StatusActiveLight = Color(0xFF165DFF) // 服役中/进行中 - 浅色
val StatusActiveDark = Color(0xFF3B82F6) // 服役中/进行中 - 深色
val StatusSoldLight = Color(0xFF00B42A) // 已售出 - 浅色
val StatusSoldDark = Color(0xFF34D399) // 已售出 - 深色
val StatusRetiredLight = Color(0xFFFF7D00) // 已退役 - 浅色
val StatusRetiredDark = Color(0xFFFB923C) // 已退役 - 深色
