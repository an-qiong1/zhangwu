package com.example.zhangwu

import com.google.gson.Gson

// 新增：全局共享的 Gson 单例（线程安全、无状态），避免每次转换/进入页面都重复 new
object GsonProvider {
    val gson: Gson = Gson()
}