package com.example.zhangwu.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// 当前是否深色主题（公共组件据此决定阴影/描边策略）；默认 false，由 ZhangwuTheme 注入
val LocalDarkTheme = compositionLocalOf<Boolean> { false }

// 对齐 DESIGN.md 2.1 / 2.2：表面三级 + 文字/主色角色
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF165DFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3EDFF),
    onPrimaryContainer = Color(0xFF0B2E7A),
    secondary = Color(0xFFF8D5E3), // 点缀粉，不承担状态语义
    onSecondary = Color(0xFF4A2135),
    secondaryContainer = Color(0xFFF8D5E3),
    onSecondaryContainer = Color(0xFF4A2135),
    tertiary = Color(0xFFD8C4E6), // 点缀紫，不承担状态语义
    onTertiary = Color(0xFF3E2A50),
    tertiaryContainer = Color(0xFFD8C4E6),
    onTertiaryContainer = Color(0xFF3E2A50),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF4F6F9), // L0 页面底
    onBackground = Color(0xFF121212),
    surface = Color(0xFFFFFFFF), // L1 卡片
    onSurface = Color(0xFF121212),
    surfaceVariant = Color(0xFFEDF0F4), // L2 内嵌块
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFE2E6EC), // L1 卡片描边
    outlineVariant = Color(0xFFE8EBF0) // 卡内分隔线
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF63A3FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B2E7A),
    onPrimaryContainer = Color(0xFFE6F0FF),
    secondary = Color(0xFFC28DA0),
    onSecondary = Color(0xFFF8D5E3),
    secondaryContainer = Color(0xFF4A2135),
    onSecondaryContainer = Color(0xFFF8D5E3),
    tertiary = Color(0xFFA58BBE),
    onTertiary = Color(0xFFD8C4E6),
    tertiaryContainer = Color(0xFF3E2A50),
    onTertiaryContainer = Color(0xFFD8C4E6),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF141414), // L0 页面底
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1F1F1F), // L1 卡片
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF272727), // L2 内嵌块
    onSurfaceVariant = Color(0xFFC9CDD4),
    outline = Color(0xFF34383E), // L1 卡片描边
    outlineVariant = Color(0xFF2F2F2F) // 卡内分隔线
)

// 形状档位：4 / 8 / 16 / 20 / 24dp
private val Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ZhangwuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // 关闭 Material You 动态取色：用项目自带静态色板，深浅切换即时生效
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        CompositionLocalProvider(LocalExtendedColors provides extendedColors) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = Typography,
                shapes = Shapes,
                content = content
            )
        }
    }
}
