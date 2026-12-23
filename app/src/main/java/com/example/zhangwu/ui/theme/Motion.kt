package com.example.zhangwu.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

// 动效档位对齐 DESIGN.md 第 6 节。
// 全 App 的时长、曲线只从这里取，不在业务页写死数值。
object Motion {
    // 时长三档（ms）
    const val FastMs = 120   // 按压反馈、快速淡入淡出
    const val BaseMs = 220   // 弹窗、单次淡入淡出
    const val SlowMs = 320   // 页面级整屏位移

    // 透明度 + 页面级整屏位移曲线（Material 标准缓动）
    val StandardEasing: Easing = FastOutSlowInEasing

    // 元素级位移弹簧参数（列表合拢等）
    const val SpringDampingRatio = 0.85f
    const val SpringStiffness = 380f

    // 常用 tween 规格（泛型复用，按场景选档）
    fun <T> tweenFast() = tween<T>(FastMs, easing = StandardEasing)
    fun <T> tweenBase() = tween<T>(BaseMs, easing = StandardEasing)
    fun <T> tweenSlow() = tween<T>(SlowMs, easing = StandardEasing)

    // 元素级位移弹簧（列表项合拢等）
    fun <T> springMotion() = spring<T>(dampingRatio = SpringDampingRatio, stiffness = SpringStiffness)

    // 页面级整屏横移：走 Slow 档 tween；整屏位移不用弹簧，避免过冲
    fun pageSlide() = tween<IntOffset>(SlowMs, easing = StandardEasing)
}