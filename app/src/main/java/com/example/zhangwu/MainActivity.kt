package com.example.zhangwu

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.zhangwu.ui.theme.ZhangwuTheme
import com.example.zhangwu.viewmodel.ThemeViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.OnBackPressedDispatcher
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.ViewModelProvider
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import androidx.lifecycle.lifecycleScope
import com.example.zhangwu.webdav.AutoSyncHelper
import com.example.zhangwu.viewmodel.AssetViewModel
import com.example.zhangwu.viewmodel.WishViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // 修复：添加返回键时间戳，用于双击退出
    private var lastBackPressedTime = 0L

    // WebDAV 自动同步助手
    private lateinit var autoSyncHelper: AutoSyncHelper

    // 改造（T14）：进前台后延迟探测云端备份的任务句柄。
    // 快速切后台时取消它，避免"切一下跳一次网络请求 + 弹一次提示"。
    private var pendingFirstSyncJob: Job? = null

    // ProcessLifecycleObserver：监听 APP 前后台切换
    private val appLifecycleObserver = object : LifecycleObserver {
        @OnLifecycleEvent(Lifecycle.Event.ON_STOP)
        fun onAppBackgrounded() {
            // 改造（T14）：还没跑到的探测直接取消，退出时只关心上传
            pendingFirstSyncJob?.cancel()
            pendingFirstSyncJob = null
            // 退出 APP 时自动上传到坚果云（内部有锁 + 指纹比对，重复触发不会重复传）
            lifecycleScope.launch {
                autoSyncHelper.autoUpload()
            }
        }

        @OnLifecycleEvent(Lifecycle.Event.ON_START)
        fun onAppForegrounded() {
            // 修复：进入 APP 时检查首次同步，延迟 3 秒再跑，别跟首屏抢资源（冷启动提速）
            // 改造（T14）：已有待执行任务就不重复排队
            if (pendingFirstSyncJob?.isActive == true) return
            pendingFirstSyncJob = lifecycleScope.launch {
                delay(3000)
                val needRestore = autoSyncHelper.checkFirstSync()
                if (needRestore) {
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "云端有备份，可前往「备份与恢复」页面恢复",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 启用 Android 15/16 默认的沉浸式边缘到边缘显示 (Edge-to-Edge)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 初始化自动同步助手
        autoSyncHelper = AutoSyncHelper(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(appLifecycleObserver)
        // 修复：启动时尝试把历史 content:// 临时地址的图片落盘迁移，读不到原图的保持原样
        lifecycleScope.launch {
            ViewModelProvider(this@MainActivity)[AssetViewModel::class.java].repairLegacyImages()
            ViewModelProvider(this@MainActivity)[WishViewModel::class.java].repairLegacyImages()
            // 新增（P4）：打开 App 时把已过期订阅的扣费日按周期滚动到未来
            ViewModelProvider(this@MainActivity)[com.example.zhangwu.viewmodel.SubscriptionViewModel::class.java].rollForwardExpired()
        }
        // 新增（P4）：每日到期提醒检查（WorkManager 本地任务，不联网）
        ReminderScheduler.schedule(this)
        setContent {
            // 修复：使用ViewModelProvider创建ThemeViewModel实例
            val themeViewModel: ThemeViewModel = viewModel()
            val themeMode by themeViewModel.themeMode.collectAsState()
            // 修复：darkTheme 直接依赖 collectAsState 订阅的 themeMode，确保切换主题时必然触发重组，
            // 让全树 colorScheme 消费者同步换色（原 isDarkTheme() 读 ViewModel 私有属性，Compose 追踪不到，
            // 部分卡片要等下次重组才换色 = 用户看到的"部分卡片变色延迟"）
            val darkTheme = when (themeMode) {
                ThemeViewModel.ThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
                ThemeViewModel.ThemeMode.LIGHT -> false
                ThemeViewModel.ThemeMode.DARK -> true
            }

            // 修复：删除 localThemeMode + LaunchedEffect 中转（死代码，无人读取），
            // 主题状态统一走 themeViewModel.themeMode 单一数据源，消除多路径同步带来的换色延迟

            // 修复：添加子页面状态管理，用于处理系统返回键
            val isSubScreenVisible = rememberSaveable { mutableStateOf(false) }
            val backPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
            val backPressedDispatcher = backPressedDispatcherOwner?.onBackPressedDispatcher

            CompositionLocalProvider(LocalSubScreenState provides isSubScreenVisible) {
                ZhangwuTheme(darkTheme = darkTheme) {
                    // 根据主题适配状态栏和导航栏文字颜色
                    val view = LocalView.current
                    val colorScheme = MaterialTheme.colorScheme
                    // 修复：系统栏图标明暗适配（上次判断写反了：isAppearanceLightStatusBars=true 的含义是
                    // "背景是浅色、请用深色图标"，原代码在深色背景上设了 true，导致深色主题出现深色图标看不清、
                    // 浅色主题反而是白图标。现在按页面真实底色判断：
                    //   底色偏亮（浅色主题）→ 深色图标；底色偏暗（深色主题）→ 浅色图标。
                    // 取 background 而不是 surface：状态栏区域露出来的是页面底色，不是卡片色。
                    DisposableEffect(darkTheme, colorScheme) {
                        val window = (view.context as ComponentActivity).window
                        val windowInsetsController = WindowCompat.getInsetsController(window, view)
                        val darkIcons = colorScheme.background.luminance() > 0.5f
                        windowInsetsController.isAppearanceLightStatusBars = darkIcons
                        windowInsetsController.isAppearanceLightNavigationBars = darkIcons
                        // 兜底：部分机型切主题后会重新下发系统默认外观，强制刷新一次当前窗口
                        window.decorView.requestApplyInsets()

                        onDispose {}
                    }

                    // 修复：处理系统返回键
                    BackHandler {
                        if (isSubScreenVisible.value) {
                            // 如果有子页面，返回上一页
                            // 子页面的BackHandler会处理返回逻辑
                        } else {
                            // 如果在首页，提示再按一次退出
                            if (System.currentTimeMillis() - lastBackPressedTime < 2000) {
                                finish()
                            } else {
                                Toast.makeText(this@MainActivity, "再按一次退出应用", Toast.LENGTH_SHORT).show()
                                lastBackPressedTime = System.currentTimeMillis()
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        ZhangwuAppScreen()
                    }
                }
            }
        }
    }
}

// 修复：添加子页面状态的CompositionLocal
val LocalSubScreenState = compositionLocalOf<MutableState<Boolean>> {
    error("SubScreenState未初始化")
}

