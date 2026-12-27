package com.termux.app.activities

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.view.WindowCompat
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.termux.app.compose.KiTerminalTheme
import com.termux.app.compose.LocalGlassProgressiveBlur
import com.termux.app.compose.LocalHyperGlassBackdrop
import com.termux.app.compose.NavigationHelper
import com.termux.app.compose.SoftwareSourceScreen

/**
 * 软件源管理页宿主（独立 Activity）。
 *
 * 承载 apt 软件源的查看、编辑、新增、删除功能。
 */
class SoftwareSourceActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = Color.TRANSPARENT
        window.statusBarColor = Color.TRANSPARENT
        setContent {
            val navDispatcher = NavigationHelper.createDispatcher()
            val navDispatcherOwner = NavigationHelper.createOwner(navDispatcher)
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides navDispatcherOwner
            ) {
                KiTerminalTheme {
                    // 与 PackageTaskActivity / AiTermuxActivity 同源修复：柔光玻璃+ 下
                    // HyperOS libhwui.so 的 MiBackgroundBlurBlend::preUpdateInfo 会在深层
                    // RenderNode 树上递归 prepareTreeImpl，RenderThread 栈溢出（SIGSEGV）。
                    // 软件源页的卡片列表内嵌多枚 GlassIconButton，且顶栏默认走渐进模糊带，
                    // 进入页面即命中该路径。这里只对取景层模糊做局部豁免：
                    // - 关 LocalGlassProgressiveBlur：顶栏跳过 SoftBandGlassTopBar 的
                    //   progressiveBackdrop 与 progressiveTextureBlur，回落官方稳定
                    //   GlassTopAppBar + bandBrush；
                    // - 关 LocalHyperGlassBackdrop：列表卡片内的玻璃按钮不采样包含自身的
                    //   取景层，改走 fill + 边缘描边 + 玻璃高光遮罩的静态底板。
                    // 视觉仍是柔光玻璃，软件源编辑 / Ping / 删除逻辑不变。
                    CompositionLocalProvider(
                        LocalGlassProgressiveBlur provides false,
                        LocalHyperGlassBackdrop provides null,
                    ) {
                        SoftwareSourceScreen(onBack = { finish() })
                    }
                }
            }
        }
    }
}
