package com.example.zhangwu

import android.util.Log

/**
 * 新增：统一日志开关。
 *
 * - 调试日志（[d] / [i]）在 release 包里整段不执行，正式包不再带调试输出；
 * - 告警（[w]）与错误（[e]）始终保留，只允许写状态和异常类型；
 * - 日志里禁止出现资产名称、备注、图片路径/URI、WebDAV 账号密码等数据内容（AGENTS 10 节）。
 *
 * R8 会连带去掉只在调试分支里用到的字符串，包体与日志面一起收窄。
 */
object AppLog {
    private val debugEnabled = BuildConfig.DEBUG

    fun d(tag: String, message: String) {
        if (debugEnabled) Log.d(tag, message)
    }

    fun i(tag: String, message: String) {
        if (debugEnabled) Log.i(tag, message)
    }

    fun w(tag: String, message: String) {
        Log.w(tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
    }
}
