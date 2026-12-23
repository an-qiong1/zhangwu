package com.example.zhangwu.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

// 动效档位对齐 DESIGN.md 第 6 节 / 动效方案 v1。
// 全 App 的时长、曲线只从这里取，不在业务页写死数值。
object Motion {
    // 时长三档（ms）
    const val FastMs = 120   // 按压反馈
    const val BaseMs = 220   // 弹窗、淡入淡出
    const val SlowMs = 320   // 页面转场

    // 透明度缓动
    val FadeEasing: Easing = FastOutSlowInEasing

    // 位移弹簧参数（位移物理动画用）
    const val SpringDampingRatio = 0.85f
    const val SpringStiffness = 380f

    // 常用 tween 规格（泛型复用，按场景选档）
    fun <T> tweenBase() = tween<T>(BaseMs, easing = FadeEasing)
    fun <T> tweenSlow() = tween<T>(SlowMs, easing = FadeEasing)

    // 位移弹簧（列表项合拢 / 共享元素飞行的 placement 规格）
    fun <T> springMotion() = spring<T>(dampingRatio = SpringDampingRatio, stiffness = SpringStiffness)
}
