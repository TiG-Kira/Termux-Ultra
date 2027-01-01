package com.termux.app.compose

import android.content.Context

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailDefaults
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import com.termux.app.compose.liquid.LiquidNavHeight
import com.termux.app.compose.liquid.LiquidNavigationBar
import com.termux.app.compose.liquid.LocalLiquidBackdrop
import com.termux.app.compose.liquid.LocalLiquidTopBarEnabled
import com.termux.R
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
/** 顶栏玻璃材质共享 MainScreen 的取景层，各页无需各自持有 Backdrop。 */
val LocalGlassTopAppBarBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 松手时的切页判定：拖过视口宽度的这一比例即可落页。 */
private const val SWIPE_COMMIT_FRACTION = 0.22f

/** 快速轻扫（fling）时允许在更小位移下切页，避免短促快滑被硬弹回。 */
private const val SWIPE_FLING_MIN_FRACTION = 0.04f

/** 触发 fling 的最小速度（dp/s）。 */
private const val SWIPE_FLING_VELOCITY_DP = 420f

/** 到头方向没有目标页时的橡皮筋阻尼，避免整页被拉空。 */
private fun applyEdgeResistance(offset: Float, viewportWidth: Float): Float {
    if (offset == 0f || viewportWidth <= 0f) return offset
    val magnitude = kotlin.math.abs(offset)
    val resisted = magnitude * 0.35f / (1f + magnitude / viewportWidth * 0.85f)
    return if (offset < 0f) -resisted else resisted
}

@Composable
fun MainScreen(
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    sessions: List<TermuxSession>,
    onSessionClick: (TermuxSession) -> Unit,
    onNewTerminal: () -> Unit,
    onNewTerminalAndOpenConsole: () -> Unit,
    onStopTerminal: (TermuxSession) -> Unit,
    onRenameTerminal: (TermuxSession, String) -> Unit,
    onExecuteScript: (String, String) -> Unit,
    onAboutClick: () -> Unit,
    showVnc: Boolean,
    isWakeLockEnabled: Boolean,
    onToggleWakeLock: () -> Unit,
    onRefreshSessions: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    // 单一、全局的 TopAppBar：TopAppBarState 按选中页重建（吸顶状态存在 state 里），保证切页后吸顶状态复位。
    // 注意：MiuixScrollBehavior 内部按 (state, canScroll, snapSpec, flingSpec) remember，
    // 默认参数 canScroll={true} 和 snapAnimationSpec=spring(...) 每次重组都会新建实例，
    // 导致 ScrollBehavior 每次重组都被重建 → nestedScroll 连接与吸顶 snap 动画被反复打断，
    // 表现为"吸顶后小标题间歇性消失"。这里显式 remember 稳定这三个参数。
    val topAppBarState = remember(selectedTab) { TopAppBarState(0f, 0f, 0f) }
    val canScrollAlways: () -> Boolean = remember { val f: () -> Boolean = { true }; f }
    val snapSpec = remember { spring<Float>(stiffness = 2500f) }
    val flingSpec: DecayAnimationSpec<Float> = rememberSplineBasedDecay()
    val scrollBehavior = MiuixScrollBehavior(
        state = topAppBarState,
        canScroll = canScrollAlways,
        snapAnimationSpec = snapSpec,
        flingAnimationSpec = flingSpec,
    )
    // 各页面把各自的 TopAppBar 内容写入此槽，由 MainScreen 的 Scaffold.topBar 统一渲染
    // 浮动玻璃底栏的取景层（miuix-blur）：底栏透过它折射页面内容
    val glassNavBackdrop = rememberMiuixLayerBackdrop()
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentShowVnc by rememberUpdatedState(showVnc)
    val topBarContent = remember {
        mutableStateOf<@Composable () -> Unit>({ MainTopBar(currentSelectedTab, currentShowVnc, scrollBehavior, glassNavBackdrop) })
    }
    // 页面弹层槽：需要盖过全局顶栏的玻璃弹层（终端页「更多」菜单）经此槽提升到根层级。
    // 顶栏在 Scaffold 的 topBar 槽中、绘制于页面内容之上，挂在页面里的弹层会被顶栏压住。
    val pagePopupContent = remember {
        mutableStateOf<@Composable BoxScope.() -> Unit>({})
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var remoteSubTab by remember { mutableStateOf(0) }
    var previousTab by remember { mutableStateOf(selectedTab) }
    var rawDragOffset by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    // 隐藏手势提示线（小白条）后 navigationBars inset 上报为 0，底栏会贴死屏幕底边；
    // 保底 12dp 仅在 inset 不足时生效，小白条可见（inset 更大）时保持原行为
    val systemNavBarsHeight = with(density) {
        maxOf(WindowInsets.navigationBars.getBottom(density), 12.dp.roundToPx()).toDp()
    }
    var isSwipingInProgress by remember { mutableStateOf(false) }
    var isOverviewEditMode by remember { mutableStateOf(false) }
    var swipeTargetTab by remember { mutableStateOf<Int?>(null) }
    val configuration = LocalConfiguration.current
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    // 页面内容区实际宽度（宽屏有侧边 rail 时小于屏幕宽），横滑位移按它换算
    var contentWidthPx by remember { mutableFloatStateOf(0f) }
    var skipNextTransition by remember { mutableStateOf(false) }
    // 横滑落页首帧跳过目标页列表入场；多保持一帧，确保新页面已按抑制态完成首次组合
    var suppressPageEntrance by remember { mutableStateOf(false) }
    val swipeFlingVelocityPx = with(density) { SWIPE_FLING_VELOCITY_DP.dp.toPx() }

    val context = LocalContext.current
    val navPrefs = remember { context.getSharedPreferences("app_settings", Context.MODE_PRIVATE) }
    // UI 外观样式（柔光玻璃+）：与导航栏样式相互独立；非默认时内容根挂取景层，供玻璃弹层取景。
    UiStylePrefs.init(context)
    val uiStyle by UiStylePrefs.uiStyle.collectAsState()
    val hyperGlassActive = uiStyle is HyperGlassStyle.Soft
    // 液态玻璃外观：与底栏样式相互独立，单独驱动顶栏皮肤 / 按钮 / 弹层。
    val liquidUiActive = uiStyle is HyperGlassStyle.Liquid
    // 导航栏样式：glass=浮动玻璃（新版默认）、classic=经典（旧默认）、liquid_glass=玻璃。
    // 历史值迁移：旧 "default" / "floating" / "soft_light"（柔光，已移除）统一迁到新的浮动玻璃底栏。
    val navBarStyle = remember {
        when (val stored = navPrefs.getString("navigation_bar_style", null)) {
            "classic", "liquid_glass" -> stored
            else -> "glass"
        }
    }
    val useGlassNav = navBarStyle == "glass" && android.os.Build.VERSION.SDK_INT >= 33
    val useLiquidGlassNav = navBarStyle == "liquid_glass"
    var glassNavFailed by remember { mutableStateOf(false) }

    // Crash recovery: if the previous glass nav rendering attempt crashed (SIGSEGV etc.),
    // the "crash pending" flag will still be set. Detect this and auto-fallback.
    LaunchedEffect(useLiquidGlassNav) {
        if (useLiquidGlassNav && navPrefs.getBoolean("glass_nav_crash_pending", false)) {
            glassNavFailed = true
            navPrefs.edit().remove("glass_nav_crash_pending").apply()
        }
    }

    val navStyle = when {
        useLiquidGlassNav && !glassNavFailed -> 2
        useGlassNav -> 0
        else -> 1
    }

    // 页面可用性过滤：根据设备 API 支持程度隐藏无可用功能的页面入口。
    // tab 索引 0-4 分别对应 总览/终端/文件/远程/设置 页面。
    fun pageForTab(tab: Int): ApiCompat.Page = when (tab) {
        0 -> ApiCompat.Page.OVERVIEW
        1 -> ApiCompat.Page.TERMINAL
        2 -> ApiCompat.Page.FILES
        3 -> ApiCompat.Page.REMOTE
        else -> ApiCompat.Page.SETTINGS
    }
    val availableTabs = remember {
        listOf(0, 1, 2, 3, 4).filter { ApiCompat.isPageAvailable(pageForTab(it)) }
    }

    // 经典底栏（miuix NavigationBar）自身高度
    val classicNavHeight = 56.dp
    // 浮动玻璃底栏：GlassNavigationBarDefaults.Height(54dp)，底部留白不再硬编码，
    // 由 Modifier.padding(bottom = systemNavBarsHeight) 动态贴系统导航栏上边缘
    val glassNavTotalHeight = 54.dp
    val totalNavHeight = when (navStyle) {
        // 浮动玻璃：动态贴系统导航栏上边缘
        0 -> glassNavTotalHeight + systemNavBarsHeight
        // 经典：贴合系统导航栏
        1 -> classicNavHeight + systemNavBarsHeight
        // 液态玻璃（Kiba 移植版）：LiquidNavHeight 同为 54dp，与浮动玻璃零跳动
        else -> glassNavTotalHeight + systemNavBarsHeight
    }
    val snackbarBottomPadding = when (navStyle) {
        0 -> glassNavTotalHeight + systemNavBarsHeight + 8.dp
        1 -> classicNavHeight + systemNavBarsHeight + 12.dp
        else -> glassNavTotalHeight + systemNavBarsHeight + 8.dp
    }

    // 宽屏（横屏或平板）：底部导航栏锁定切换为侧边 miuix NavigationRail，
    // 只有手机竖屏才使用现有底栏主题。侧边 rail 以 Row sibling 布局存在，
    // 内容区宽度由 Row 约束天然让位，无需各页面自己避让。
    val isMainWide = isWideScreenLayout()
    val pageNavBarBottomPadding = if (isMainWide) systemNavBarsHeight + 16.dp else totalNavHeight
    val pageSnackbarBottomPadding = if (isMainWide) systemNavBarsHeight + 16.dp else snackbarBottomPadding

    // 输入法或弹层抬起时底栏下沉出屏，两者都落下后才上浮回位。行程取自身的总高加一点余量，
    // 保证收到底的主体也完全越过屏幕下边缘。
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val navBarVisible = !imeVisible && !MainNavBarVisibility.hidden
    val navBarTravel = totalNavHeight + 16.dp

    LaunchedEffect(navStyle) {
        if (navStyle == 2) {
            // Mark that glass nav rendering is in progress
            navPrefs.edit().putBoolean("glass_nav_crash_pending", true).apply()
        } else {
            navPrefs.edit().remove("glass_nav_crash_pending").apply()
        }
    }

    // After first successful glass nav frame, clear the crash-pending flag.
    // Delay 2s to ensure the first frame is fully rendered — if a native crash
    // (SIGSEGV etc.) occurs during rendering, this block won't execute and the
    // flag persists, enabling automatic crash recovery on next launch.
    if (navStyle == 2) {
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(2000)
            navPrefs.edit().remove("glass_nav_crash_pending").apply()
        }
    }

    LaunchedEffect(glassNavFailed) {
        if (glassNavFailed) {
            navPrefs.edit().remove("glass_nav_crash_pending").apply()
            snackbarHostState.showSnackbar(
                message = context.getString(R.string.glass_nav_bar_fallback_toast),
                duration = SnackbarDuration.Long
            )
        }
    }

    val liquidGlassBackdrop = rememberLayerBackdrop()


    // 若当前选中页被屏蔽，回退到第一个可用页
    LaunchedEffect(availableTabs) {
        if (selectedTab !in availableTabs) {
            previousTab = selectedTab
            onTabChange(availableTabs.firstOrNull() ?: 0)
        }
    }

    fun handleSwipe(dragAmount: Float) {
        if (dragAmount == 0f) return

        // 从 availableTabs 中查找下一个/上一个可用页（跳过被屏蔽的页面）
        fun nextAvailable(from: Int): Int? = availableTabs.filter { it > from }.minOrNull()
        fun prevAvailable(from: Int): Int? = availableTabs.filter { it < from }.maxOrNull()

        if (dragAmount < 0) {
            // Swipe left -> next
            if (selectedTab == 3 && showVnc) {
                if (remoteSubTab == 0) {
                    remoteSubTab = 1
                } else {
                    nextAvailable(3)?.let {
                        previousTab = selectedTab
                        onTabChange(it)
                    }
                }
            } else {
                nextAvailable(selectedTab)?.let {
                    previousTab = selectedTab
                    onTabChange(it)
                }
            }
        } else {
            // Swipe right -> previous
            if (selectedTab == 3 && showVnc && remoteSubTab == 1) {
                remoteSubTab = 0
            } else {
                prevAvailable(selectedTab)?.let {
                    previousTab = selectedTab
                    onTabChange(it)
                }
            }
        }
    }

    // 根 Box：除 Scaffold 外还要挂「页面弹层」宿主。宿主必须与 Scaffold 同级且声明在
    // 其后（同层后声明者在上），弹层才能绘制在 topBar 槽的全局顶栏之上。
    // 取景层只在柔光玻璃+ 下暴露给弹层，默认样式不提供 → 所有弹层原样回落 miuix。
    // 液态玻璃外观另走一条 kyant 取景链，顶栏皮肤 / 圆钮 / 弹层共用它；
    // 两个 Local 都只在样式命中时非空，其余样式下所有新分支自动关闭。
    CompositionLocalProvider(
        LocalHyperGlassBackdrop provides if (hyperGlassActive) glassNavBackdrop else null,
        LocalLiquidBackdrop provides if (liquidUiActive) liquidGlassBackdrop else null,
        LocalLiquidTopBarEnabled provides liquidUiActive
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 液态玻璃外观：骨架的 backdrop 置 null，关掉它自己的玻璃与按钮材质，
            // band 位置由 LiquidTopBarSkin 接管；其余样式一行不变。
            CompositionLocalProvider(
                LocalGlassTopAppBarBackdrop provides if (liquidUiActive) null else glassNavBackdrop
            ) {
                // 宽屏：顶栏为左侧 NavigationRail 让位。rail 总占宽 = MinWidth +
                // 其自身避让的 Start 侧 insets（cutout/导航栏），顶栏镜像同一组合，
                // 才能与内容区左缘对齐；End 侧按刘海/挖孔 cutout 让位
                // （竖屏不进入该分支，布局与改动前完全一致）。
                Box(
                    modifier = Modifier
                        .then(
                            if (isMainWide) Modifier
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Start))
                                .padding(start = NavigationRailDefaults.MinWidth)
                            else Modifier
                        )
                        .then(
                            if (isMainWide) Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                            else Modifier
                        )
                ) {
                    topBarContent.value()
                }
            }
        },
        bottomBar = {
            if (isMainWide) {
                // 宽屏：底部不渲染导航栏，由内容区 Row 起始端的 NavigationRail 接管
            } else Box(Modifier.fillMaxWidth()) {
                // 浮动底栏（玻璃 / 液态玻璃）统一下缘渐隐 + 渐进模糊，口径对齐 Kiba：
                // 内容向屏幕下缘渐隐进主题底色，材质档再叠一层越靠底缘越糊的高斯模糊。
                // 经典底栏贴着屏幕底边、没有内容从它下面穿过，不加这层。
                if (navStyle == 0 || navStyle == 2) {
                    BottomBarEdgeMask(
                        backdrop = glassNavBackdrop,
                        progressive = true,
                        modifier = Modifier
                            .matchParentSize()
                            .mainNavBarSlide(navBarVisible, navBarTravel, fade = navStyle == 0),
                    )
                }
                when (navStyle) {
                    2 -> {
                        // Kiba 液态玻璃移植版：items 由 availableTabs 直接映射，
                        // 左右 24dp 内缩成浮动胶囊（与浮动玻璃档一致的占位）。
                        val liquidTabIcons = mapOf(
                            0 to Icons.Rounded.Dashboard,
                            1 to ImageVector.vectorResource(R.drawable.ic_nav_terminal),
                            2 to Icons.Rounded.Folder,
                            3 to Icons.Rounded.DesktopWindows,
                            4 to Icons.Rounded.Settings
                        )
                        val liquidTabLabels = mapOf(
                            0 to stringResource(R.string.overview),
                            1 to stringResource(R.string.terminal),
                            2 to stringResource(R.string.files),
                            3 to stringResource(R.string.remote),
                            4 to stringResource(R.string.settings)
                        )
                        LiquidNavigationBar(
                            items = availableTabs.map { tab ->
                                GlassNavigationItem(
                                    icon = liquidTabIcons.getValue(tab),
                                    label = liquidTabLabels.getValue(tab)
                                )
                            },
                            selectedIndex = availableTabs.indexOf(selectedTab).coerceAtLeast(0),
                            onSelect = { index ->
                                // 用 rememberUpdatedState 的当前值，而不是按值捕获的 selectedTab：
                                // 若回调被底栏内部长生命周期协程持有，旧值会让「点回启动页」
                                // 被误判成已在目标页而不切页，previousTab 也会写入旧值。
                                val actualTab = availableTabs.getOrElse(index) { currentSelectedTab }
                                if (actualTab != currentSelectedTab) {
                                    previousTab = currentSelectedTab
                                    onTabChange(actualTab)
                                }
                            },
                            backdrop = liquidGlassBackdrop,
                            modifier = Modifier
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    bottom = systemNavBarsHeight
                                )
                                .mainNavBarSlide(navBarVisible, navBarTravel),
                            height = LiquidNavHeight,
                        )
                    }
                    0 -> {
                        val tabIcons = mapOf(
                            0 to Icons.Rounded.Dashboard,
                            1 to ImageVector.vectorResource(R.drawable.ic_nav_terminal),
                            2 to Icons.Rounded.Folder,
                            3 to Icons.Rounded.DesktopWindows,
                            4 to Icons.Rounded.Settings
                        )
                        val tabLabels = mapOf(
                            0 to stringResource(R.string.overview),
                            1 to stringResource(R.string.terminal),
                            2 to stringResource(R.string.files),
                            3 to stringResource(R.string.remote),
                            4 to stringResource(R.string.settings)
                        )
                        GlassNavigationBar(
                            // 官方默认会把 navigationBars/captionBar 高度整段垫进 bar 底边距，
                            // 而 app 侧已在 modifier 上自垫 systemNavBarsHeight——关掉默认
                            // insets，保持 vendored 时代的几何（底栏不整体抬高）。
                            defaultWindowInsetsPadding = false,
                            items = availableTabs.map { tab ->
                                GlassNavigationItem(
                                    icon = tabIcons.getValue(tab),
                                    label = tabLabels.getValue(tab)
                                )
                            },
                            selectedIndex = availableTabs.indexOf(selectedTab).coerceAtLeast(0),
                            visible = navBarVisible,
                            onSelect = { index ->
                                val actualTab = availableTabs.getOrElse(index) { selectedTab }
                                if (actualTab != selectedTab) {
                                    previousTab = selectedTab
                                    onTabChange(actualTab)
                                }
                            },
                            backdrop = glassNavBackdrop,
                            modifier = Modifier
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    bottom = systemNavBarsHeight
                                )
                                .mainNavBarSlide(navBarVisible, navBarTravel, fade = false)
                        )
                    }
                    // 经典底栏：miuix 原生 NavigationBar（原默认样式，现更名为经典）
                    1 -> {
                        NavigationBar(
                            modifier = Modifier.mainNavBarSlide(navBarVisible, navBarTravel)
                        ) {
                            if (0 in availableTabs) {
                                NavigationBarItem(
                                    icon = Icons.Rounded.Dashboard,
                                    label = stringResource(R.string.overview),
                                    selected = selectedTab == 0,
                                    onClick = { previousTab = selectedTab; onTabChange(0) }
                                )
                            }
                            if (1 in availableTabs) {
                                NavigationBarItem(
                                    icon = ImageVector.vectorResource(R.drawable.ic_nav_terminal),
                                    label = stringResource(R.string.terminal),
                                    selected = selectedTab == 1,
                                    onClick = { previousTab = selectedTab; onTabChange(1) }
                                )
                            }
                            if (2 in availableTabs) {
                                NavigationBarItem(
                                    icon = Icons.Rounded.Folder,
                                    label = stringResource(R.string.files),
                                    selected = selectedTab == 2,
                                    onClick = { previousTab = selectedTab; onTabChange(2) }
                                )
                            }
                            if (3 in availableTabs) {
                                NavigationBarItem(
                                    icon = Icons.Rounded.DesktopWindows,
                                    label = stringResource(R.string.remote),
                                    selected = selectedTab == 3,
                                    onClick = { previousTab = selectedTab; onTabChange(3) }
                                )
                            }
                            if (4 in availableTabs) {
                                NavigationBarItem(
                                    icon = Icons.Rounded.Settings,
                                    label = stringResource(R.string.settings),
                                    selected = selectedTab == 4,
                                    onClick = { previousTab = selectedTab; onTabChange(4) }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        // The tab host's bar occludes with its own gradient band, so the pages are not pushed below
        // it: they run full height and pass under the bar, each holding its first item clear by
        // [LocalTopBarClearance] worth of scrollable content padding.
        val topBarClearance = padding.calculateTopPadding()
        // 宽屏：页面内容与侧边 NavigationRail 并排（rail 占独立列宽，
        // 页面自动获得剩余宽度）；手机竖屏仍是单 Box 全屏。
        Row(modifier = Modifier.fillMaxSize()) {
        // 宽屏侧边导航栏：miuix NavigationRail（固定收起布局，锁定不切换），
        // 组件自带 Start 侧 cutout / 状态栏 / 系统导航栏 insets 处理与分隔线，
        // 背景延伸进 insets 区域，横屏下刘海侧整屏覆盖无黑条。
        if (isMainWide) {
            NavigationRail {
                availableTabs.forEach { tab ->
                    val icon: ImageVector = when (tab) {
                        0 -> Icons.Rounded.Dashboard
                        1 -> ImageVector.vectorResource(R.drawable.ic_nav_terminal)
                        2 -> Icons.Rounded.Folder
                        3 -> Icons.Rounded.DesktopWindows
                        else -> Icons.Rounded.Settings
                    }
                    val label = when (tab) {
                        0 -> stringResource(R.string.overview)
                        1 -> stringResource(R.string.terminal)
                        2 -> stringResource(R.string.files)
                        3 -> stringResource(R.string.remote)
                        else -> stringResource(R.string.settings)
                    }
                    NavigationRailItem(
                        selected = selectedTab == tab,
                        onClick = {
                            previousTab = selectedTab
                            onTabChange(tab)
                        },
                        icon = icon,
                        label = label
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(
                    // 弹层取景层（miuix-blur）与导航栏取景层（kyant）是两套，
                    // 各自只在需要时挂；同时开启时两个都挂（两次捕获，代价可接受）。
                    // 液态玻璃底栏（navStyle 2）也要挂这条：下缘蒙版的渐进模糊走 miuix
                    // 取景链，与底栏本体（kyant）无关。
                    if (hyperGlassActive || useGlassNav || navStyle == 2) {
                        Modifier.miuixLayerBackdrop(glassNavBackdrop)
                    } else {
                        Modifier
                    }
                )
                .then(
                    // 底栏选「玻璃」或 UI 外观选「液态玻璃」都要挂这条 kyant 取景链：
                    // 后者即使底栏是默认/经典，顶栏皮肤与弹层也需要取到页面内容。
                    if (useLiquidGlassNav || liquidUiActive) Modifier.layerBackdrop(liquidGlassBackdrop) else Modifier
                )
                // No bottom inset either: the glass bottom bar floats over the content, and a gap
                // here is what made it look like a bar of its own. Pages add their own clearance.
                .padding()
                .clipToBounds()
                .onSizeChanged { contentWidthPx = it.width.toFloat() }
                .pointerInput(selectedTab, showVnc, isOverviewEditMode, availableTabs) {
                    if (isOverviewEditMode) return@pointerInput
                    val velocityTracker = VelocityTracker()
                    var gestureAccepted = false
                    var lastMoveUptime = 0L

                    fun viewportWidth(): Float =
                        contentWidthPx.takeIf { it > 0f } ?: screenWidthPx

                    fun resolveTarget(offset: Float): Int? {
                        if (offset == 0f) return null
                        // 远程页 VNC/RustDesk/SSH 子标签仍由页面自带的横滑手势处理，
                        // 外层只在子标签边界处接管主页面切页，避免两个手势打架。
                        val blockedByRemoteSubTab = selectedTab == 3 && showVnc && (
                            (remoteSubTab == 0 && offset < 0f) ||
                            (remoteSubTab == 1 && offset > 0f)
                        )
                        if (blockedByRemoteSubTab) return null
                        return if (offset < 0f) {
                            availableTabs.filter { it > selectedTab }.minOrNull()
                        } else {
                            availableTabs.filter { it < selectedTab }.maxOrNull()
                        }
                    }

                    fun startSettle(
                        startOffset: Float,
                        targetTab: Int?,
                        commit: Boolean,
                        velocity: Float,
                    ) {
                        val width = viewportWidth()
                        val direction = if (startOffset < 0f) -1f else 1f
                        val endOffset = if (commit && targetTab != null) direction * width else 0f
                        // 落页保持松手时的方向速度，回弹保留速度，避免松手瞬间速度归零的顿挫
                        val initialVelocity = if (commit) {
                            if (velocity * direction > 0f) velocity else 0f
                        } else {
                            velocity
                        }
                        val spec = if (commit) {
                            spring<Float>(
                                dampingRatio = 1f,
                                stiffness = 420f,
                                visibilityThreshold = 0.5f,
                            )
                        } else {
                            spring<Float>(
                                dampingRatio = 0.9f,
                                stiffness = 380f,
                                visibilityThreshold = 0.5f,
                            )
                        }
                        scope.launch {
                            animate(
                                initialValue = startOffset,
                                targetValue = endOffset,
                                initialVelocity = initialVelocity,
                                animationSpec = spec,
                            ) { value, _ ->
                                // 回弹理论上可能轻微过冲到反方向，钳回 0 防止露出空白
                                rawDragOffset = if (!commit && value * direction < 0f) 0f else value
                            }
                            rawDragOffset = endOffset
                            if (commit && targetTab != null) {
                                // 画面已经跟手推到目标页：跳过 AnimatedContent 推屏，
                                // 并压掉新页首帧的列表错峰入场，避免二次动画叠加
                                skipNextTransition = true
                                suppressPageEntrance = true
                                handleSwipe(startOffset)
                            }
                            isSwipingInProgress = false
                            swipeTargetTab = null
                            rawDragOffset = 0f
                        }
                    }

                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (!isSwipingInProgress) {
                                gestureAccepted = true
                                isSwipingInProgress = true
                                rawDragOffset = 0f
                                swipeTargetTab = null
                                velocityTracker.resetTracking()
                                lastMoveUptime = android.os.SystemClock.uptimeMillis()
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (gestureAccepted) {
                                change.consume()
                                val width = viewportWidth()
                                val next = rawDragOffset + dragAmount
                                val target = resolveTarget(next)
                                swipeTargetTab = target
                                rawDragOffset = if (target != null) {
                                    next.coerceIn(-width, width)
                                } else {
                                    // 到头方向保留少量阻尼位移（显示时再经边缘阻尼压缩）
                                    next.coerceIn(-width * 2f, width * 2f)
                                }
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                lastMoveUptime = change.uptimeMillis
                            }
                        },
                        onDragEnd = {
                            if (gestureAccepted) {
                                gestureAccepted = false
                                val startOffset = rawDragOffset
                                val width = viewportWidth()
                                val direction = when {
                                    startOffset < 0f -> -1f
                                    startOffset > 0f -> 1f
                                    else -> 0f
                                }
                                val targetTab = swipeTargetTab
                                // 停顿后再松手不继承很早以前的速度，避免“停住也飞走”
                                val velocity = if (
                                    lastMoveUptime > 0L &&
                                    android.os.SystemClock.uptimeMillis() - lastMoveUptime <= 80L
                                ) {
                                    velocityTracker.calculateVelocity().x
                                } else {
                                    0f
                                }
                                val progress = if (width > 0f) {
                                    kotlin.math.abs(startOffset) / width
                                } else {
                                    0f
                                }
                                val flingAlong = direction != 0f &&
                                    velocity * direction >= swipeFlingVelocityPx
                                val flingAgainst = direction != 0f &&
                                    velocity * direction <= -swipeFlingVelocityPx
                                val commit = targetTab != null && direction != 0f && (
                                    (progress >= SWIPE_COMMIT_FRACTION && !flingAgainst) ||
                                    (flingAlong && progress >= SWIPE_FLING_MIN_FRACTION)
                                )
                                startSettle(startOffset, targetTab, commit, velocity)
                                velocityTracker.resetTracking()
                            }
                        },
                        onDragCancel = {
                            if (gestureAccepted) {
                                gestureAccepted = false
                                startSettle(rawDragOffset, swipeTargetTab, commit = false, velocity = 0f)
                                velocityTracker.resetTracking()
                            }
                        }
                    )
                }
        ) {
            // skipNextTransition 只能被"消费一次"：AnimatedContent 在 targetState 变化的那次组合
            // 里读它，随后由这里复位。原先用固定 delay(50) 复位，首帧一旦被拖慢（GC / 建树 /
            // 玻璃首帧）就会提前失效，手势已经把页面推到位的同一帧再叠一层推屏 —— 画面二次跳动。
            LaunchedEffect(selectedTab) {
                if (skipNextTransition) skipNextTransition = false
                if (suppressPageEntrance) {
                    // 多保持一帧抑制态，确保新页的列表项以 1f 完成首次组合
                    withFrameNanos { }
                    suppressPageEntrance = false
                }
            }
            // 底层：swipe 过程中的目标页面（独立渲染，不影响 AnimatedContent 中当前页面的状态）
            if (isSwipingInProgress && swipeTargetTab != null) {
                val targetTab = swipeTargetTab!!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // 目标页在上层盖着旧页滑入，旧页退到后景做视差/缩放/压暗
                        .zIndex(1f)
                        .graphicsLayer {
                            // 目标页 1:1 跟手，偏移在 layer 内读取，拖动帧不触发页面重组
                            val width = contentWidthPx.takeIf { it > 0f } ?: screenWidthPx
                            val raw = rawDragOffset
                            val current = raw.coerceIn(-width, width)
                            translationX = when {
                                raw < 0f -> current + width
                                raw > 0f -> current - width
                                else -> 0f
                            }
                        }
                        .drawBehind {
                            // 上层页面在滑入边缘投下柔和阴影，把两层页面分出前后景
                            val width = size.width
                            val raw = rawDragOffset
                            if (width <= 0f || raw == 0f) return@drawBehind
                            val pageWidth = contentWidthPx.takeIf { it > 0f } ?: screenWidthPx
                            if (pageWidth <= 0f) return@drawBehind
                            val progress = (kotlin.math.abs(raw) / pageWidth).coerceIn(0f, 1f)
                            val shadowAlpha = 0.28f * progress
                            if (shadowAlpha <= 0f) return@drawBehind
                            val shadowWidth = 26.dp.toPx()
                            if (raw < 0f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = shadowAlpha),
                                        ),
                                        startX = -shadowWidth,
                                        endX = 0f,
                                    ),
                                    topLeft = Offset(-shadowWidth, 0f),
                                    size = Size(shadowWidth, size.height),
                                )
                            } else {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = shadowAlpha),
                                            Color.Transparent,
                                        ),
                                        startX = width,
                                        endX = width + shadowWidth,
                                    ),
                                    topLeft = Offset(width, 0f),
                                    size = Size(shadowWidth, size.height),
                                )
                            }
                        }
                ) {
                    CompositionLocalProvider(LocalPageEntranceSuppressed provides true) {
                        PageContentForTab(
                            context = context,
                            tab = targetTab,
                            sessions = sessions,
                            onSessionClick = onSessionClick,
                            onNewTerminal = onNewTerminal,
                            onNewTerminalAndOpenConsole = onNewTerminalAndOpenConsole,
                            onStopTerminal = onStopTerminal,
                            onRenameTerminal = onRenameTerminal,
                            onExecuteScript = onExecuteScript,
                            onAboutClick = onAboutClick,
                            showVnc = showVnc,
                            isWakeLockEnabled = isWakeLockEnabled,
                            onToggleWakeLock = onToggleWakeLock,
                            onRefreshSessions = onRefreshSessions,
                            onOverviewEditModeChanged = { isOverviewEditMode = it },
                            onRemoteSubTabChange = { remoteSubTab = it },
                            onGoToFiles = {
                                previousTab = targetTab
                                onTabChange(2)
                            },
                            onGoToSettings = {
                                previousTab = targetTab
                                onTabChange(4)
                            },
                            navBarBottomPadding = pageNavBarBottomPadding,
                            topBarClearance = topBarClearance,
                            onTopBarContent = { topBarContent.value = it },
                            onPopupContent = { pagePopupContent.value = it },
                            active = false
                        )
                    }
                }
            }

            // 顶层：当前页面的 AnimatedContent，targetState 始终为 selectedTab
            // swipe 时通过 graphicsLayer 跟随手指平移，不改变 targetState，页面状态不会被销毁重建
            AnimatedContent(
                targetState = selectedTab,
                label = "MainScreenTransition",
                modifier = if (isSwipingInProgress) {
                    Modifier
                        .graphicsLayer {
                            // 有目标页时旧页留作后景：只跟手一小段位移并轻微缩退；
                            // 到头/子标签内部方向施加橡皮筋阻尼，不整页拉空。
                            // 状态都在 layer/draw 内读取，跟手过程不触发页面重组。
                            val width = contentWidthPx.takeIf { it > 0f } ?: screenWidthPx
                            val raw = rawDragOffset
                            if (swipeTargetTab != null) {
                                val clamped = raw.coerceIn(-width, width)
                                val progress = if (width > 0f) {
                                    kotlin.math.abs(clamped) / width
                                } else {
                                    0f
                                }
                                translationX = clamped * 0.26f
                                val scale = 1f - 0.055f * progress
                                scaleX = scale
                                scaleY = scale
                            } else {
                                translationX = applyEdgeResistance(raw, width)
                                scaleX = 1f
                                scaleY = 1f
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            // 旧页随新页覆盖逐渐压暗，拉开前后景层次
                            val width = contentWidthPx.takeIf { it > 0f } ?: screenWidthPx
                            if (swipeTargetTab != null && width > 0f) {
                                val progress = (kotlin.math.abs(rawDragOffset) / width).coerceIn(0f, 1f)
                                if (progress > 0f) {
                                    drawRect(Color.Black.copy(alpha = 0.20f * progress))
                                }
                            }
                        }
                } else {
                    Modifier
                },
                transitionSpec = {
                    if (skipNextTransition) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        // 对齐 Kiba 主页 Tab 切换：按 tab 序号判定推屏方向，
                        // 旧页整屏滑出 + 淡出，新页从对侧屏幕外飞入 + 淡入。
                        // 手势滑动那条路径已经自己把页面推到位（skipNextTransition），不走这里。
                        val direction = if (targetState > initialState) 1 else -1
                        (
                            slideInHorizontally(
                                animationSpec = tween(AppMotion.EMPHASIS, easing = AppMotion.Push),
                                initialOffsetX = { full -> full * direction },
                            ) + fadeIn(
                                tween(
                                    durationMillis = AppMotion.NORMAL,
                                    delayMillis = 40,
                                    easing = AppMotion.SoftOut,
                                ),
                            )
                        ) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(AppMotion.SLOW + 60, easing = AppMotion.Push),
                                targetOffsetX = { full -> -full * direction },
                            ) + fadeOut(
                                tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftIn),
                            )
                        )
                    }
                }
            ) { tab ->
                CompositionLocalProvider(
                    LocalPageEntranceSuppressed provides (skipNextTransition || suppressPageEntrance)
                ) {
                    PageContentForTab(
                        context = context,
                        tab = tab,
                        sessions = sessions,
                        onSessionClick = onSessionClick,
                        onNewTerminal = onNewTerminal,
                        onNewTerminalAndOpenConsole = onNewTerminalAndOpenConsole,
                        onStopTerminal = onStopTerminal,
                        onRenameTerminal = onRenameTerminal,
                        onExecuteScript = onExecuteScript,
                        onAboutClick = onAboutClick,
                        showVnc = showVnc,
                        isWakeLockEnabled = isWakeLockEnabled,
                        onToggleWakeLock = onToggleWakeLock,
                        onRefreshSessions = onRefreshSessions,
                        onOverviewEditModeChanged = { isOverviewEditMode = it },
                        onRemoteSubTabChange = { remoteSubTab = it },
                        onGoToFiles = {
                            previousTab = tab
                            onTabChange(2)
                        },
                        onGoToSettings = {
                            previousTab = tab
                            onTabChange(4)
                        },
                        navBarBottomPadding = pageNavBarBottomPadding,
                        topBarClearance = topBarClearance,
                        onTopBarContent = { topBarContent.value = it },
                        onPopupContent = { pagePopupContent.value = it },
                        active = tab == selectedTab
                    )
                }
            }
        }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = pageSnackbarBottomPadding),
            contentAlignment = Alignment.BottomCenter
        ) {
            SnackbarHost(state = snackbarHostState)
        }

        val riskDialogState by RiskConfirmManager.dialogState.collectAsState()
        val showAuthorizationMask = riskDialogState != null
        val disableWarningState by RiskConfirmManager.disableWarningState.collectAsState()
        val showDisableWarningMask = disableWarningState.show

        if (showAuthorizationMask) {
            AuthorizationMask()
        }

        if (showDisableWarningMask) {
            DisableWarningMask()
        }

        // 风险命令确认弹窗（主页不显示风险 Snackbar，由终端页独占）。
        // 这里是主页唯一的弹窗宿主：宿主内部持有 miuix WindowDialog，同一棵 Compose 树
        // 装两份会同时挂两个 DialogWindow，切换时 z-order 冲突会让确认弹窗渲染不出来。
        RiskConfirmDialogHost(snackbarHostState, collectSnackbar = false)

    }

    // 页面弹层宿主：渲染经 pagePopupContent 槽提升上来的玻璃弹层（如终端页「更多」菜单）
    Box(modifier = Modifier.fillMaxSize()) {
        pagePopupContent.value(this)
    }
    }
    }
}

@Composable
private fun PageContentForTab(
    context: android.content.Context,
    tab: Int,
    sessions: List<TermuxSession>,
    onSessionClick: (TermuxSession) -> Unit,
    onNewTerminal: () -> Unit,
    onNewTerminalAndOpenConsole: () -> Unit,
    onStopTerminal: (TermuxSession) -> Unit,
    onRenameTerminal: (TermuxSession, String) -> Unit,
    onExecuteScript: (String, String) -> Unit,
    onAboutClick: () -> Unit,
    showVnc: Boolean,
    isWakeLockEnabled: Boolean,
    onToggleWakeLock: () -> Unit,
    onRefreshSessions: () -> Unit,
    onOverviewEditModeChanged: (Boolean) -> Unit,
    onRemoteSubTabChange: (Int) -> Unit,
    onGoToFiles: () -> Unit,
    onGoToSettings: () -> Unit,
    navBarBottomPadding: Dp,
    topBarClearance: Dp,
    onTopBarContent: (@Composable () -> Unit) -> Unit,
    onPopupContent: (@Composable BoxScope.() -> Unit) -> Unit,
    active: Boolean = true
) {
    CompositionLocalProvider(LocalTopBarClearance provides topBarClearance) {
    when (tab) {
        0 -> OverviewScreen(
            sessions = sessions,
            onSessionClick = onSessionClick,
            onNewTerminal = onNewTerminal,
            onNewTerminalAndOpenConsole = onNewTerminalAndOpenConsole,
            onStopAllSessions = {
                sessions.filter { it.getTerminalSession().isRunning }.forEach { session ->
                    onStopTerminal(session)
                }
            },
            isWakeLockEnabled = isWakeLockEnabled,
            onToggleWakeLock = onToggleWakeLock,
            onExecuteScript = onExecuteScript,
            onRefresh = onRefreshSessions,
            onEditModeChanged = onOverviewEditModeChanged,
            navBarBottomPadding = navBarBottomPadding,
            onTopBarContent = onTopBarContent,
            active = active
        )
        // 终端会话列表页只保留 Compose 版：经典引擎及其 Java 版列表页（TerminalListScreen）已
        // 移除，TerminalRuntimeCore.getCurrent() 恒为 KOTLIN_COMPOSE，此处不再做核心分支。
        1 -> ComposeTerminalListScreen(
            context = context,
            onNewTerminal = onNewTerminal,
            isWakeLockEnabled = isWakeLockEnabled,
            onToggleWakeLock = onToggleWakeLock,
            navBarBottomPadding = navBarBottomPadding,
            onTopBarContent = onTopBarContent,
            onPopupContent = onPopupContent,
            active = active
        )
        2 -> FileManagerScreen(
            onOpenFile = onExecuteScript,
            navBarBottomPadding = navBarBottomPadding,
            onTopBarContent = onTopBarContent,
            onPopupContent = onPopupContent,
            active = active
        )
        3 -> com.termux.app.remote.RemoteScreen(
            showVnc = showVnc,
            // XServer 标签只在「集成工具 - Termux:X11」开关打开时出现；开关写 SharedPreferences，
            // 切回本页时随重组重新读取，无需额外状态流
            showX11 = IntegratedTools.isEnabled(context, IntegratedTools.Tool.TERMUX_X11),
            // RustDesk 同理：开关只写 SharedPreferences，进本页时读一次即可，不必重启应用
            showRustDesk = com.termux.app.rustdesk.RustDeskSettings.isEnabled(context),
            initialTab = 0,
            onTabChange = onRemoteSubTabChange,
            onGoToFiles = onGoToFiles,
            onGoToSettings = onGoToSettings,
            navBarBottomPadding = navBarBottomPadding,
            onTopBarContent = onTopBarContent,
            active = active
        )
        4 -> SettingsScreen(
            onAboutClick = onAboutClick,
            navBarBottomPadding = navBarBottomPadding,
            onTopBarContent = onTopBarContent,
            onPopupContent = onPopupContent,
            active = active
        )
    }
}
    }

/**
 * 默认（首帧回退）的全局顶栏：仅展示当前页标题，保证切页动画期间顶栏不为空。
 * 各页面在组合阶段通过 [topBarContent] 槽覆盖为带导航图标与操作按钮的完整顶栏。
 */
@Composable
private fun MainTopBar(tab: Int, showVnc: Boolean, scrollBehavior: ScrollBehavior, backdrop: Backdrop?) {
    val title = when (tab) {
        0 -> stringResource(R.string.overview)
        1 -> stringResource(R.string.terminal)
        2 -> stringResource(R.string.files)
        3 -> if (showVnc || com.termux.app.rustdesk.RustDeskSettings.isEnabled(LocalContext.current)) {
            stringResource(R.string.remote)
        } else {
            stringResource(R.string.ssh)
        }
        else -> stringResource(R.string.settings)
    }
    GlassTopAppBar(
        progressiveBlur = LocalGlassProgressiveBlur.current,
        title = title,
        scrollBehavior = scrollBehavior,
        backdrop = backdrop,
    )
}
