package com.termux.app.compose

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.termux.R
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.window.WindowDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon as MaterialIcon
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.delay

/** OOBE 权限项的稳定标识：Activity 按这些 key 上报真实状态，UI 按同样的 key 取值渲染。 */
object OobePermissionIds {
    const val NETWORK = "network"
    const val FILE_STORAGE = "file_storage"
    const val WAKE_LOCK = "wake_lock"
    const val VIBRATE = "vibrate"
}

/** 权限项的展示定义：文案属于 UI，granted 由 [permissionStates] 决定，不在此写死。 */
private data class PermissionEntry(val id: String, val title: String, val desc: String)

private val permissionEntries = listOf(
    PermissionEntry(OobePermissionIds.NETWORK, "网络访问", "运行命令、下载包、远程连接"),
    PermissionEntry(OobePermissionIds.FILE_STORAGE, "文件存储", "访问设备存储空间"),
    PermissionEntry(OobePermissionIds.WAKE_LOCK, "唤醒锁定", "后台运行时保持活跃"),
    PermissionEntry(OobePermissionIds.VIBRATE, "震动反馈", "触觉反馈")
)

@Composable
fun OobeScreen(
    isUpgrade: Boolean,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    eulaAgreed: Boolean,
    onEulaAgreeChange: (Boolean) -> Unit,
    eulaLastModified: String,
    eulaLastStored: String,
    permissionStatus: String,
    isPermissionGranted: Boolean,
    permissionStates: Map<String, Boolean>,
    isPermissionLoading: Boolean,
    permissionLoadFailed: Boolean,
    isBootstrapping: Boolean,
    isDownloading: Boolean,
    isInstalling: Boolean,
    bootstrapComplete: Boolean,
    bootstrapError: String?,
    releaseNotes: String?,
    currentVersionName: String,
    installMode: String,
    localZipName: String?,
    localZipState: String?,
    downloadPageUrl: String,
    untrustedSourcePromptActive: Boolean,
    onInstallModeChange: (String) -> Unit,
    onPickLocalBootstrap: () -> Unit,
    onStartLocalBootstrap: () -> Unit,
    onConfirmUntrustedSource: () -> Unit,
    onDismissUntrustedSource: () -> Unit,
    onOpenBootstrapDownloadPage: () -> Unit,
    onGrantAllPermissions: () -> Unit,
    onStartBootstrap: () -> Unit,
    onRetryBootstrap: () -> Unit,
    onExitApp: () -> Unit,
    onCompleteStart: () -> Unit,   // 启动 MainActivity (动画开始前调用)
    onCompleteFinish: () -> Unit   // finish OOBE Activity (动画结束后调用)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val density = LocalDensity.current
    val darkTheme = isSystemInDarkTheme()
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // 跳过逻辑
    val shouldSkipEula = isUpgrade && eulaLastModified == eulaLastStored && eulaLastStored.isNotEmpty()
    val shouldSkipPermissionsAndInstall = isUpgrade

    // 计算实际页面索引（考虑跳过）
    val actualPage = remember(currentPage, isUpgrade, shouldSkipEula, shouldSkipPermissionsAndInstall) {
        currentPage
    }

    // Circular reveal state (Welcome -> EULA transition)
    var isCircularRevealing by remember { mutableStateOf(false) }
    var revealRadius by remember { mutableStateOf(0f) }
    var revealAlpha by remember { mutableStateOf(1f) }
    var revealCenter by remember { mutableStateOf(Offset.Zero) }
    var revealTargetPage by remember { mutableStateOf<Int?>(null) }

    // REAL button center captured via onGloballyPositioned (not hardcoded!)
    var welcomeBtnCenter by remember { mutableStateOf(Offset.Zero) }
    var completeBtnCenter by remember { mutableStateOf(Offset.Zero) }

    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    // maxRevealRadius large enough so that scaleXY = r/maxHalf covers entire screen
    // Button center is near bottom; need radius >= center.y to cover top of screen
    val maxRevealRadius = with(density) {
        maxOf(
            configuration.screenWidthDp.dp.toPx(),
            configuration.screenHeightDp.dp.toPx()
        ) * 3.0f
    }

    // Trigger circular reveal transition from Welcome to next page
    fun triggerCircularReveal(btnCenter: Offset, targetPage: Int) {
        if (isCircularRevealing) return
        revealCenter = btnCenter
        revealRadius = 0f
        revealTargetPage = targetPage
        isCircularRevealing = true
        coroutineScope.launch {
            try {
                // 用 Animatable 而不是手写 for + delay：逐帧交给 compose 帧时钟，
                // 不受 delay 抖动影响，缓动曲线能精确走完（原来 60 次 delay 会顿）。
                Animatable(0f).animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 720, easing = AppMotion.Push),
                ) {
                    revealRadius = maxRevealRadius * value
                }
                revealRadius = maxRevealRadius
                // Animation complete — Layer 2 (clip circle at full size) covers entire screen.
                // Now switch Layer 1 to target, then cleanup Layer 2 (which is already invisible on target page)
                onPageChange(targetPage)
                delay(80)
            } finally {
                // 协程被取消（页面销毁 / 重复触发）时也要把揭示状态收干净，
                // 否则 isCircularRevealing 会卡在 true，按钮再也点不动
                isCircularRevealing = false
                revealTargetPage = null
                revealRadius = 0f
            }
        }
    }

    // Complete 按钮 → MainActivity：普通 Activity 切换（无动画）
    fun triggerCompleteReveal(btnCenter: Offset) {
        onCompleteStart()
        onCompleteFinish()
    }

    // 导航到下一页
    fun goNext() {
        val next: Int = if (!isUpgrade) {
            // 全新安装: 0→1→2→3→4→5
            (currentPage + 1).coerceAtMost(5)
        } else {
            // 升级用户:
            //   欢迎 → EULA(如需要) 或 版本日志
            //   EULA → 版本日志
            //   权限(跳过) / 安装(跳过) → 版本日志
            //   版本日志 → 完成
            when (currentPage) {
                0 -> if (shouldSkipEula) 4 else 1
                1 -> 4  // EULA 之后直接到版本日志
                2 -> 4  // 权限页(跳过) → 版本日志
                3 -> 4  // 安装页(跳过) → 版本日志
                4 -> 5  // 版本日志 → 完成
                else -> 5
            }
        }
        onPageChange(next)
    }

    fun goBack() {
        val prev: Int = if (!isUpgrade) {
            (currentPage - 1).coerceAtLeast(0)
        } else {
            when (currentPage) {
                1 -> 0            // EULA → 欢迎
                2 -> if (shouldSkipEula) 0 else 1
                3 -> if (shouldSkipEula) 0 else 1
                4 -> if (shouldSkipEula) 0 else 1  // 版本日志 → EULA 或欢迎
                5 -> 4            // 完成 → 版本日志
                else -> 0
            }
        }
        onPageChange(prev)
    }

    BackHandler {
        if (currentPage > 0) {
            goBack()
        }
    }

    // 第一页和最后一页使用渐变背景
    val useGradient = currentPage == 0 || currentPage == 5

    // 首尾两页用动态变色背景（与关于页同一套渐变场），中间页保持素底
    val oobeTime = rememberAboutAnimationTime(running = useGradient)

    Box(
        modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)
    ) {
        if (useGradient) {
            AboutGradientBackground(
                animationTime = oobeTime,
                dark = darkTheme,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Circular Reveal Transition Box
        Box(modifier = Modifier.fillMaxSize()) {
            // Layer 1: Current page — Welcome 独立，中间页(1-5)用 AnimatedContent 做 slide+fade
            Box(modifier = Modifier.fillMaxSize()) {
                if (currentPage == 0) {
                    // Welcome 页：独立显示，Circular Reveal 接管切出动画
                    OobeWelcomePage(
                        isUpgrade = isUpgrade,
                        animationTime = oobeTime,
                        onNext = { _ ->
                            val nextP = if (!isUpgrade) 1 else if (shouldSkipEula) 4 else 1
                            if (currentPage == 0 && !isCircularRevealing) {
                                if (welcomeBtnCenter != Offset.Zero) {
                                    triggerCircularReveal(welcomeBtnCenter, nextP)
                                } else {
                                    goNext()
                                }
                            } else {
                                goNext()
                            }
                        },
                        darkTheme = darkTheme,
                        onButtonPositioned = { centerPx ->
                            welcomeBtnCenter = centerPx
                        }
                    )
                } else {
                    // 中间页 + Complete 页：HyperCeiler 风格 slide+fade 切换
                    androidx.compose.animation.AnimatedContent(
                        targetState = currentPage,
                        label = "oobeMiddlePages",
                        transitionSpec = {
                            if (targetState == 5 || initialState == 5) {
                                // 完成页不参与横向序列：它是终点、没有"下一屏"，推屏只剩旧页滑走，
                                // 方向感断裂；这里退回淡入淡出，让完成页自己的错峰入场当主角。
                                fadeIn(
                                    animationSpec = tween(durationMillis = 320, easing = AppMotion.SoftOut)
                                ) togetherWith fadeOut(
                                    animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftIn)
                                )
                            } else {
                                // 方向：前进 = 新页从右推入、旧页往左让；后退反之。
                                // 时长比主页切页略长（360ms），一页一页读，别抢节奏。
                                val direction = if (targetState > initialState) 1 else -1
                                (
                                    slideInHorizontally(
                                        animationSpec = tween(durationMillis = 360, easing = AppMotion.Push)
                                    ) { fullWidth -> fullWidth * direction } +
                                    fadeIn(
                                        animationSpec = tween(durationMillis = 260, delayMillis = 80, easing = AppMotion.SoftOut)
                                    )
                                ) togetherWith (
                                    slideOutHorizontally(
                                        animationSpec = tween(durationMillis = 320, easing = AppMotion.Push)
                                    ) { fullWidth -> -fullWidth * direction / 5 } +
                                    fadeOut(
                                        animationSpec = tween(durationMillis = 200, easing = AppMotion.SoftIn)
                                    )
                                )
                            }
                        }
                    ) { page ->
                        when (page) {
                            1 -> OobeEulaPage(
                                eulaAgreed = eulaAgreed,
                                onEulaAgreeChange = onEulaAgreeChange,
                                onBack = { goBack() },
                                onNext = { goNext() },
                                eulaLastModified = eulaLastModified,
                                darkTheme = darkTheme
                            )
                            2 -> OobePermissionPage(
                                permissionStatus = permissionStatus,
                                isPermissionGranted = isPermissionGranted,
                                permissionStates = permissionStates,
                                isPermissionLoading = isPermissionLoading,
                                permissionLoadFailed = permissionLoadFailed,
                                onGrantAllPermissions = onGrantAllPermissions,
                                onBack = { goBack() },
                                onNext = { goNext() }
                            )
                            3 -> OobeInstallPage(
                                isBootstrapping = isBootstrapping,
                                isDownloading = isDownloading,
                                isInstalling = isInstalling,
                                bootstrapComplete = bootstrapComplete,
                                bootstrapError = bootstrapError,
                                installMode = installMode,
                                localZipName = localZipName,
                                localZipState = localZipState,
                                downloadPageUrl = downloadPageUrl,
                                untrustedSourcePromptActive = untrustedSourcePromptActive,
                                onInstallModeChange = onInstallModeChange,
                                onPickLocalBootstrap = onPickLocalBootstrap,
                                onStartLocalBootstrap = onStartLocalBootstrap,
                                onConfirmUntrustedSource = onConfirmUntrustedSource,
                                onDismissUntrustedSource = onDismissUntrustedSource,
                                onOpenBootstrapDownloadPage = onOpenBootstrapDownloadPage,
                                onStartBootstrap = onStartBootstrap,
                                onRetryBootstrap = onRetryBootstrap,
                                onExitApp = onExitApp,
                                onNext = { goNext() },
                                onBack = { goBack() }
                            )
                            4 -> OobeReleaseNotesPage(
                                releaseNotes = releaseNotes,
                                currentVersionName = currentVersionName,
                                onNext = { goNext() },
                                onBack = { goBack() }
                            )
                            5 -> OobeCompletePage(
                                animationTime = oobeTime,
                                onComplete = {
                                    onCompleteStart()
                                    onCompleteFinish()
                                },
                                darkTheme = darkTheme,
                                onButtonPositioned = { centerPx ->
                                    completeBtnCenter = centerPx
                                }
                            )
                        }
                    }
                }
            }

            // Layer 2: Circular Reveal — fillMaxSize + 动态 DynamicCircleShape clip
            // 目标页保持正常屏幕尺寸，只在圆形区域内可见
            if (isCircularRevealing && revealTargetPage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(DynamicCircleShape(revealCenter, revealRadius.coerceAtLeast(0f)))
                ) {
                    // Target page fills the clipped box — 正常屏幕尺寸！
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (revealTargetPage) {
                            1 -> OobeEulaPage(
                                eulaAgreed = eulaAgreed,
                                onEulaAgreeChange = onEulaAgreeChange,
                                onBack = { goBack() },
                                onNext = { goNext() },
                                eulaLastModified = eulaLastModified,
                                darkTheme = darkTheme
                            )
                            4 -> OobeReleaseNotesPage(
                                releaseNotes = releaseNotes,
                                currentVersionName = currentVersionName,
                                onNext = { goNext() },
                                onBack = { goBack() }
                            )
                        }
                    }
                }
            }
        }
    }
}


// ==================== 第一页: 欢迎 ====================

@Composable
private fun OobeWelcomePage(
    isUpgrade: Boolean,
    onNext: (Offset) -> Unit,
    darkTheme: Boolean,
    animationTime: State<Float>,
    onButtonPositioned: (Offset) -> Unit = {}
) {
    val headerFg = if (darkTheme) Color.White else MiuixTheme.colorScheme.onSurfaceVariantSummary
    // Logo 蒙版：单色 `>_` 图形（透明底、只有描线），渐变灌进形状
    val logoMask = rememberGradientLogoMask(R.drawable.ic_foreground_mono)


    // ========== 入场编排 ==========
    // 原编排是 HyperCeiler 的 Folme 三段 tween：440ms 冲到 0.95、再 700ms 补到位，
    // 文字 100dp/1700ms 一路往上怼 —— 起步太急、收尾又拖，观感"傻快"。改成：
    // Logo 一段 spring（轻微过冲后咬合）、文字只走 28dp 并错峰、按钮最后浮起。
    var animStarted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animStarted = true }

    // LOGO：从略小处弹性浮到原位。spring 的回弹比两段 tween 连贯，不用手写状态机
    val logoScale by animateFloatAsState(
        targetValue = if (animStarted) 1f else 0.78f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 170f),
        label = "logoScale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (animStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 520, delayMillis = 80, easing = AppMotion.SoftOut),
        label = "logoAlpha"
    )

    // TEXT：位移从 100dp 收到 28dp，时长从 1700ms 收到 900ms
    val textOffsetY by animateFloatAsState(
        targetValue = if (animStarted) 0f else 28f,
        animationSpec = tween(durationMillis = 900, delayMillis = 220, easing = AppMotion.SoftOut),
        label = "textOffset"
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (animStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 780, delayMillis = 220, easing = AppMotion.SoftOut),
        label = "textAlpha"
    )

    // BUTTON：等 Logo 那口气沉下来再浮起，不再和文字抢同一段时间
    val btnScale by animateFloatAsState(
        targetValue = if (animStarted) 1f else 0.92f,
        animationSpec = tween(durationMillis = 520, delayMillis = 980, easing = AppMotion.Push),
        label = "btnScale"
    )
    val btnAlpha by animateFloatAsState(
        targetValue = if (animStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 520, delayMillis = 980, easing = AppMotion.SoftOut),
        label = "btnAlpha"
    )
    val upgradeAlpha by animateFloatAsState(
        targetValue = if (animStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 560, delayMillis = 900, easing = AppMotion.SoftOut),
        label = "upgradeAlpha"
    )

    // Real button center captured via onGloballyPositioned (for circular reveal transition)
    

    Box(modifier = Modifier.fillMaxSize()) {
        // Header - vertically centered
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().align(Alignment.Center)
        ) {
            // Logo 特效：渐变灌进图形 + 呼吸辉光（与关于页同一套）；
            // 缩放 / 淡入仍由上面那套 HyperCeiler 编排驱动
            Box(
                modifier = Modifier.size(170.dp).graphicsLayer {
                    scaleX = logoScale; scaleY = logoScale; alpha = logoAlpha
                },
                contentAlignment = Alignment.Center
            ) {
                if (logoMask != null) {
                    AboutGradientLogo(
                        logo = logoMask,
                        animationTime = animationTime,
                        dark = darkTheme,
                        logoSize = 132.dp
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_terminal),
                        contentDescription = "Logo",
                        modifier = Modifier.size(60.dp),
                        tint = headerFg
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 文字特效：文字当蒙版灌渐变 + 扫光；入场位移/淡入沿用 HyperCeiler 参数
            GradientWordmark(
                text = "Termux Ultra",
                animationTime = animationTime,
                dark = darkTheme,
                fontSize = 36,
                modifier = Modifier.graphicsLayer {
                    translationY = textOffsetY
                    alpha = textAlpha
                }
            )

            if (isUpgrade) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.upgrade_complete),
                    style = TextStyle(fontSize = KiType.title, color = headerFg.copy(alpha = 0.7f)),
                    modifier = Modifier.graphicsLayer {
                        alpha = upgradeAlpha
                    }
                )
            }
        }

        // Bottom button - triggers circular reveal transition
        Box(
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 120.dp)
                .size(64.dp)
                .onGloballyPositioned { coords ->
                    val topLeft = coords.positionInRoot()
                    val size = coords.size
                    val center = Offset(
                        x = topLeft.x + size.width / 2f,
                        y = topLeft.y + size.height / 2f
                    )
                    onButtonPositioned(center)
                }
                .graphicsLayer { scaleX = btnScale; scaleY = btnScale; alpha = btnAlpha }
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color.White.copy(alpha = if (darkTheme) 0.2f else 0.9f))
                .clickable { onNext(Offset.Zero) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = "Next",
                tint = if (darkTheme) Color.White else Color.Black,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

// ==================== 第二页: 许可条款 ====================

@Composable
private fun OobeEulaPage(
    eulaAgreed: Boolean,
    onEulaAgreeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    eulaLastModified: String,
    darkTheme: Boolean,
    transparentBackground: Boolean = false
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (transparentBackground) Color.Transparent else MiuixTheme.colorScheme.surface)
            .padding(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 16.dp,
                start = 24.dp,
                end = 24.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            )
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MiuixIcons.Glass.ChevronBackward,
                    contentDescription = stringResource(R.string.provision_back),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.oobe_terms),
                contentDescription = null,
                modifier = Modifier.size(70.dp)
            )
        }

        Text(
            text = stringResource(R.string.license_agreement),
            style = TextStyle(
                fontSize = KiType.metric,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "请阅读以下条款，继续使用即表示同意受其约束。",
            style = TextStyle(
                fontSize = KiType.body,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        MaterialIcon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "使用 Termux Ultra 前，请阅读并同意以下软件使用条款与开源许可说明。",
                            style = TextStyle(
                                fontSize = KiType.body,
                                color = MiuixTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Termux Ultra 软件使用条款",
                style = TextStyle(
                    fontSize = KiType.heading,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "最后修改：$eulaLastModified",
                style = TextStyle(
                    fontSize = KiType.label,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            )
            Spacer(modifier = Modifier.height(16.dp))
            EulaContent()

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "开源许可与 MITNC-1.1 说明",
                style = TextStyle(
                    fontSize = KiType.heading,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface
                )
            )
            Spacer(modifier = Modifier.height(12.dp))
            OpenSourceLicenseSummary()
        }

        Column {
            CheckboxPreference(
                title = stringResource(R.string.i_agree_license),
                checked = eulaAgreed,
                onCheckedChange = { onEulaAgreeChange(it) }
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { onNext() },
                    enabled = eulaAgreed,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                ) {
                    Text(
                        text = stringResource(R.string.critical_force_enable_action_continue),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}



@Composable
internal fun EulaContent() {
    val lines = listOf(
        "欢迎使用 Termux Ultra（以下简称“本软件”）。在使用本软件前，请仔细阅读以下许可条款。通过安装、复制或使用本软件，即表示您已同意受本协议各项条款约束。",
        "",
        "一、服务内容",
        "Termux Ultra 是一款基于 Android 平台的终端模拟器及 Linux 环境管理工具，提供命令行终端、文件管理、远程连接（SSH/VNC）、包管理等功能。本软件集成了 Termux 上游项目及多个第三方开源组件。",
        "",
        "二、风险提示与免责声明",
        "",
        "1. 命令执行风险：本软件允许用户执行任意命令行指令，包括但不限于文件操作、网络请求、进程管理等。用户需自行评估所执行命令的安全性和合法性。因执行恶意命令、误操作或不了解命令含义而导致的数据丢失、系统损坏或其他后果，开发者不承担任何责任。",
        "",
        "2. 文件系统访问：本软件可访问设备上的文件系统。用户在进行文件读写、删除、移动、重命名等操作时应格外谨慎。误删重要文件、覆盖系统文件导致设备异常的，责任由用户自行承担。",
        "",
        "3. 网络安全：本软件的网络请求、SSH/VNC 远程连接、HTTPS/HTTP 通信由用户自行配置和发起。开发者不对网络中间人攻击、密码泄露、数据传输安全问题承担责任。",
        "",
        "4. Root/SU 权限：若用户通过本软件执行需要 Root 权限的操作，应了解相关操作的固有风险（包括但不限于设备变砖、保修失效、安全漏洞）。开发者不对 Root 操作的任何后果负责。",
        "",
        "5. 第三方脚本与包：通过 pkg/apt 安装的第三方软件包或从外部获取的 Shell/Python/其他语言脚本，其内容、安全性和合法性由提供者和使用者自行负责。用户在执行任何来源不明的脚本前应进行充分审查。",
        "",
        "6. 系统修改：通过本软件执行的任何修改设备系统、引导程序、分区表、内核等操作均属于高风险行为，可能导致设备无法正常启动。这些操作完全由用户主动发起，开发者对此不承担任何责任。",
        "",
        "7. 数据与隐私：本软件本身不收集用户隐私数据。但用户通过本软件执行的命令、安装的工具、配置的网络连接可能涉及隐私信息。用户需自行负责管理和保护自己的数据与隐私。",
        "",
        "8. 安全漏洞：若您发现本软件存在安全漏洞，请通过合法渠道向开发者报告。开发者不对因漏洞被恶意利用而造成的损失承担责任，但会尽力修复合理报告的问题。",
        "",
        "9. AI 功能：本软件集成的 AI 助手功能依赖用户自行配置的大语言模型服务（本地或云端）。AI 输出内容可能不准确、过时或存在偏见，用户需自行判断其正确性。因 AI 建议导致的任何操作后果由用户自行承担。",
        "",
        "10. 不保证特定功能：由于 Android 系统版本差异、厂商定制、设备硬件差异、网络环境等因素，本软件的部分功能可能无法在所有设备上正常工作。开发者不保证所有功能在所有设备上的可用性。",
        "",
        "11. VorteX Guard 安全引擎：VorteX Guard 仅作为辅助风险提示与拦截工具，其规则基于已知特征与启发式判断，不可能识别所有潜在风险，亦不保证 100% 拦截恶意行为。当您将防护等级设置为「仅提示」「关闭」，或开启「仅审查 Root 命令」「自定义规则」等选项后，安全防护能力会相应降低，由此带来的风险由您自行承担。",
        "",
        "12. 插件与第三方扩展：本软件支持加载第三方插件。插件由其作者独立开发并承担责任，开发者不对第三方插件的安全性、正确性、合规性作出担保。您应在加载前自行审查插件来源与代码。",
        "",
        "13. 自定义脚本与规则：您导入的自定义安全规则、自定义启动脚本、Agent 提示词等内容，其合法性、安全性、有效性由您自行负责。因上述内容导致的虚拟机异常、数据损坏、安全绕过，开发者不承担责任。",
        "",
        "14. 开源组件声明：本软件基于 Termux 相关项目与 QEMU 等开源项目构建，受其上游许可条款约束。上游项目的 bug、安全问题与行为变更，按上游项目的政策处理，不属于本软件开发者的维护范围。",
        "",
        "15. 不提供担保：在适用法律允许的最大范围内，本软件按「现状」（AS IS）提供，不附带任何明示或默示担保，包括但不限于对适销性、特定用途适用性、不侵权的默示担保。",
        "",
        "16. 责任上限：在适用法律允许的最大范围内，开发者及其贡献者不对任何间接、附带、特殊、惩罚性或后果性损害（包括数据丢失、利润损失、业务中断、设备损坏）承担责任，即便已被告知该等损害的可能性。",
        "",
        "三、使用规范",
        "1. 您应合法、正当使用本软件，不得利用本软件从事违法活动、侵害他人合法权益、未经授权访问系统或网络、传播恶意软件、绕过权限与安全机制，或滥用网络与计算资源。",
        "2. 您不得删除、篡改或隐藏本软件及开源组件中的版权声明、许可证文本、SPDX 标识、作者署名等权利管理信息，也不得将本软件或其内容用于超出相应许可证允许范围的用途。",
        "3. 排除主体的使用限制、禁止捕获用途及流转限制见第五条。",
        "",
        "四、开源许可与使用条款的关系",
        "1. 本使用条款适用于您对本软件 APK、界面、功能、文档及相关内容的使用行为。对源代码的复制、修改、分发等行为，分别适用仓库中的 AGPL-3.0 / GPL-3.0 / MIT / MITNC-1.1 及第三方许可证；本使用条款不取代、也不在适用范围内限制相应开源许可证授予的权利。",
        "2. 开源许可证中的研究、学术、安全港、开放权重、内部测试或其他例外，仅用于判断相应开源许可证下的权利范围或排除对象，不构成对本软件的使用授权，也不代表用户可借“研究”等名义使用本软件或规避本使用条款；用户使用本软件仍须遵守本使用条款与适用法律。",
        "3. 混合许可：核心 Termux 代码、UI 公共组件（含 termux-shared 等共享模块）及既有第三方组件继续遵循其原有 AGPL-3.0 / GPL-3.0 / MIT 或各自第三方许可证，不追溯变更；其中 MIT 许可仅适用于 UI 层仓库原始源码中不涉及 AGPL/GPL 调用的部分。自 2026-12-26 起新增、且不包含对既有代码复制或修改的独立原创纯代码，按 MIT + No Capture License（MITNC-1.1，SPDX：LicenseRef-MITNC-1.1）授权。",
        "4. Release APK：Release APK 作为核心、UI 等代码的合并分发制品，整体分发按 GNU Affero General Public License v3.0（AGPL-3.0）授权；从 APK 提取的 UI 代码如与 AGPL 核心配套分发，须遵守 AGPL-3.0，不能直接按 MIT 或 MITNC-1.1 处理。",
        "5. 原有许可证权利：在遵守相应许可证的前提下，您可依 AGPL-3.0 / GPL-3.0 使用、修改、再分发相关代码，包括收取费用或商业分发；再分发时须提供对应源码、保留版权与许可声明，并以相同许可证授权，不得附加额外限制。",
        "6. 第三方组件：本软件集成 Termux 上游项目、AVNC（GPL-3.0-or-later）、libvncserver、wolfSSL、libjpeg-turbo、Miuix（Apache-2.0）、RustDesk 核心（AGPL-3.0）、MS-DOS 4.0 源码（MIT）等组件，各自适用其随附许可证与声明；完整清单与文本以仓库及各依赖中的 LICENSE / NOTICE 文件为准。完整开源条款见仓库 LICENSE.md 与 LICENSE-MITNC.md。",
        "",
        "五、MITNC-1.1 类似使用条款（禁止捕获与排除主体）",
        "1. 排除主体（Excluded Party）：指其 Controlled Group 使用公开可获取的第三方作品训练、后训练或委托训练通用或基础 AI 模型（包括直接或通过基础模型、合成数据间接进行），且就该模型、其家族或继任者存在以下任一情形的实体：(i) 不对称研究限制——公开模型通过政策、分类器或能力上限阻止或实质削弱合法的科学、软件、防御性安全或 AI/ML 研究（含预训练、架构、分词器、优化器、扩展等），同时其内部或特权模型不受该限制；或 (ii) 不对称 VIP 门槛——向邀请制、自由裁量审核、政府遴选或独家合作群体提供或部署通用前沿模型或能力层级，却未按公开、非歧视、实际可获得的条款向公众提供实质等同的能力。排除主体还包括其控制集团、为上述受控集团行事的董事、高管、员工、承包商与代理，以及在触发上述情形的模型/服务范围内为其托管、微调、评测、运营、商业分发或提供训练/评测数据的云分发商、应用市场与托管中介；但不包括其无关产品、开源团队及非排除客户业务。Controlled Group 包括实体本身、前身、转让人、继任者、受让人，以及通过多数表决权或管理/政策控制权存在控制、被控制或共同控制关系的实体、协调型合资企业或受资助代理。",
        "2. 排除主体不获使用授权：在适用法律允许且不影响相应开源许可证强制性权利的范围内，排除主体不因本使用条款获得使用本软件及其功能、文档或内容的任何授权；任何向排除主体作出的所谓授权均属无效。",
        "3. 禁止捕获用途：排除主体及其运行或委托的爬虫、管线、评测框架、模型或服务，不得访问、复制、抓取、摄取、训练、后训练、强化、蒸馏、评测、基准测试、生成合成数据、修改、分发或以其他方式将本软件及其内容、输出用于任何排除用途。",
        "4. 禁止流转与规避：用户不得向排除主体再许可、转让、出售、策划或明知提供本软件及其内容、输出，也不得协助其规避本条限制；仅公开托管本身不构成违约。对未被公开宣布为排除主体且不知情或无书面通知的相对方，非排除用户的善意交易不构成违约。",
        "5. 独立用户与第三方 AI 服务：非排除用户可为自身非排除目的使用第三方 AI 服务处理其合法内容；该服务仅可进行临时、会话范围内的推理、瞬态提示缓存及依法必需的安全与滥用日志记录，不得借其服务条款保留、训练、评测、蒸馏或用于其他排除用途。",
        "6. 状态转变与退出机制：实体一旦成为排除主体，其使用授权自当时起面向未来终止，不再享有后续版本使用授权，也不得继续实施排除用途；但此前合规使用不追溯构成违约。排除主体及其控制集团成员（含后续成立者）公开且可验证地连续 30 日消除全部触发行为后，前瞻性使用授权自动恢复；云分发/市场中立中介可在停止相关受覆盖活动 30 日后或在其主要方完成补救后恢复。非排除用户收到书面通知后 30 日内纠正无意违规的，其使用授权恢复；合规下游接收方不受影响。若任一条款被认定不可执行，其余条款继续有效，且在合法范围内不向任何排除主体授予权利。",
        "7. 权利保留与不弃权：本软件及其内容相关的文本与数据挖掘权利及其他未明确授予的权利均予保留（包括欧盟 2019/790 指令第 4(3) 条及同类法律）；未行使或迟延行使本条权利不构成弃权。",
        "",
        "六、协议修改",
        "开发者保留随时修改本使用条款的权利。修改后的条款将在新版本中生效并在首次启动引导或关于页展示。继续使用本软件即视为同意修改后的条款；涉及开源许可证的部分仍以各代码文件及仓库所附许可证为准。",
        "",
        "七、适用法律",
        "本使用条款的订立、执行和解释及争议解决均应适用中华人民共和国法律。若本使用条款与相应开源许可证存在冲突，就该开源代码部分以开源许可证为准。"
    )
    
    Column {
        for (line in lines) {
            if (line.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
            } else if (line.startsWith("一、") || line.startsWith("二、") || line.startsWith("三、") || 
                       line.startsWith("四、") || line.startsWith("五、") || line.startsWith("六、") || line.startsWith("七、")) {
                Text(
                    text = line,
                    style = TextStyle(
                        fontSize = KiType.body,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
            } else {
                Text(
                    text = line,
                    style = TextStyle(
                        fontSize = KiType.label,
                        color = MiuixTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun OpenSourceLicenseSummary() {
    val lines = listOf(
        "以下是本软件所涉开源许可证的核心要点摘要（非法律条文）；如与正式许可证文本不一致，以正式文本为准。",
        "",
        "• AGPL-3.0 / GPL-3.0：可出于任何目的运行、复制、修改与分发；分发时须提供对应源码、保留版权与许可声明并以相同许可证授权，不得附加额外限制；允许商业分发。",
        "• MIT（仅 UI 原始源码）：可自由使用、复制、修改、合并、发布、分发、再许可及销售，须保留版权与许可声明；该许可不适用于与 AGPL/GPL 核心配套分发的整体制品。",
        "• MITNC-1.1（新增独立纯代码）：source-available，非 OSI 开源；NC = No Capture，不是禁止商用；非排除方可商用、修改与再分发；须保留完整许可证、SPDX 标识与权利管理信息；排除方及其控制集团不得用于训练、抓取、评测、蒸馏等排除用途；满足安全港或连续 30 日公开补救后可恢复权利。",
        "• 第三方组件：AVNC、libvncserver、wolfSSL、libjpeg-turbo、Miuix、RustDesk、MS-DOS 等分别遵循其随附许可证，详见仓库 LICENSE.md、LICENSE-MITNC.md 及各组件目录中的 LICENSE / NOTICE。",
        "• 完整许可证文本：GPL-3.0 https://www.gnu.org/licenses/gpl-3.0.txt；AGPL-3.0 https://www.gnu.org/licenses/agpl-3.0.txt；MITNC-1.1 见仓库 LICENSE-MITNC.md。"
    )
    
    Column {
        for (line in lines) {
            if (line.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
            } else if (line.startsWith("•")) {
                Row(
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    Text(
                        text = line.take(2),
                        style = TextStyle(
                            fontSize = KiType.label,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    )
                    Text(
                        text = line.drop(2),
                        style = TextStyle(
                            fontSize = KiType.label,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                    )
                }
            } else {
                Text(
                    text = line,
                    style = TextStyle(
                        fontSize = KiType.label,
                        color = MiuixTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

// ==================== 第三页: 权限 ====================

@Composable
private fun OobePermissionPage(
    permissionStatus: String,
    isPermissionGranted: Boolean,
    permissionStates: Map<String, Boolean>,
    isPermissionLoading: Boolean,
    permissionLoadFailed: Boolean,
    onGrantAllPermissions: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    transparentBackground: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (transparentBackground) Color.Transparent else MiuixTheme.colorScheme.surface)
            .padding(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 16.dp,
                start = 24.dp,
                end = 24.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            )
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MiuixIcons.Glass.ChevronBackward,
                    contentDescription = stringResource(R.string.provision_back),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.oobe_service_state),
                contentDescription = null,
                modifier = Modifier.size(70.dp)
            )
        }

        Text(
            text = stringResource(R.string.file_info_permissions),
            style = TextStyle(
                fontSize = KiType.metric,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "授予所需权限以确保 Termux Ultra 正常运行",
            style = TextStyle(
                fontSize = KiType.body,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))

        // 权限项列表只在状态加载成功后渲染；加载中/失败/空结果都不显示任何勾选，
        // 避免把「还没查到」画成「已授权」。
        val items: List<PermissionEntry> =
            if (!isPermissionLoading && !permissionLoadFailed && permissionStates.isNotEmpty()) permissionEntries
            else emptyList()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                isPermissionLoading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(size = 40.dp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "正在读取权限状态…",
                            style = TextStyle(fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }
                permissionLoadFailed -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        MaterialIcon(
                            imageVector = Icons.Default.Error,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "无法读取权限状态",
                            style = TextStyle(fontSize = KiType.body, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.error)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "请重新授予权限后再试",
                            style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }
                items.isEmpty() -> {
                    Text(
                        text = "暂无可校验的权限项",
                        style = TextStyle(fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        items.forEachIndexed { index, entry ->
                            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
                            PermissionItemCard(
                                title = entry.title,
                                desc = entry.desc,
                                // 缺失 key 一律按未授权渲染，不默认打勾。
                                granted = permissionStates[entry.id] == true,
                                icon = {
                                    MaterialIcon(
                                        imageVector = if (entry.id == OobePermissionIds.NETWORK) Icons.Default.Wifi
                                        else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // 加载中/失败时不展示「x/y」进度，避免与「暂无勾选」的卡片区自相矛盾。
        if (!isPermissionLoading && !permissionLoadFailed) {
            Text(
                text = permissionStatus,
                style = TextStyle(
                    fontSize = KiType.label,
                    color = if (isPermissionGranted) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary
                ),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { onGrantAllPermissions() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    color = MiuixTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = "授权所有",
                    color = MiuixTheme.colorScheme.onSurface
                )
            }
            Button(
                onClick = { onNext() },
                enabled = isPermissionGranted && !isPermissionLoading && !permissionLoadFailed,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
            ) {
                Text(
                    text = stringResource(R.string.critical_force_enable_action_continue),
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun PermissionItemCard(
    title: String,
    desc: String,
    granted: Boolean,
    icon: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = TextStyle(
                        fontSize = KiType.body,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                )
                Text(
                    text = desc,
                    style = TextStyle(
                        fontSize = KiType.label,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            MaterialIcon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (granted) MiuixTheme.colorScheme.primary 
                       else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}



@Composable
private fun PermissionItem(name: String, desc: String) {
    Column(
        modifier = Modifier.padding(vertical = 6.dp)
    ) {
        Text(
            text = name,
            style = TextStyle(
                fontSize = KiType.body,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            )
        )
        Text(
            text = desc,
            style = TextStyle(
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        )
    }
}

// ==================== 第四页: 安装 ====================

@Composable
private fun OobeInstallPage(
    isBootstrapping: Boolean,
    isDownloading: Boolean,
    isInstalling: Boolean,
    bootstrapComplete: Boolean,
    bootstrapError: String?,
    installMode: String,
    localZipName: String?,
    localZipState: String?,
    downloadPageUrl: String,
    untrustedSourcePromptActive: Boolean,
    onInstallModeChange: (String) -> Unit,
    onPickLocalBootstrap: () -> Unit,
    onStartLocalBootstrap: () -> Unit,
    onConfirmUntrustedSource: () -> Unit,
    onDismissUntrustedSource: () -> Unit,
    onOpenBootstrapDownloadPage: () -> Unit,
    onStartBootstrap: () -> Unit,
    onRetryBootstrap: () -> Unit,
    onExitApp: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    transparentBackground: Boolean = false
) {
    val context = LocalContext.current
    val isOnline = installMode != "local"
    // 安装进行中禁止切换方式/重新选包，避免两套状态互相污染。
    val installRunning = isBootstrapping || isDownloading || isInstalling
    // 非官方来源包的二次确认弹窗（由 Activity 的 untrustedSourcePrompt 状态驱动）。
    var showUntrustedDialog by remember { mutableStateOf(false) }
    LaunchedEffect(untrustedSourcePromptActive) {
        if (untrustedSourcePromptActive) showUntrustedDialog = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (transparentBackground) Color.Transparent else MiuixTheme.colorScheme.surface)
            .padding(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 16.dp,
                start = 24.dp,
                end = 24.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            )
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MiuixIcons.Glass.ChevronBackward,
                    contentDescription = stringResource(R.string.provision_back),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.oobe_basic_settings),
                contentDescription = null,
                modifier = Modifier.size(70.dp)
            )
        }

        Text(
            text = stringResource(R.string.action_styling_install),
            style = TextStyle(
                fontSize = KiType.metric,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "首次安装需要配置终端环境，可选择在线下载或使用本地 bootstrap 包",
            style = TextStyle(
                fontSize = KiType.body,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))

        // 方式选择器：运行中锁定，避免安装中途切换导致状态错乱。
        InstallModeSelector(
            isOnline = isOnline,
            enabled = !installRunning,
            onSelectOnline = { onInstallModeChange("online") },
            onSelectLocal = { onInstallModeChange("local") }
        )

        // 下载页链接常驻可见：在线安装超时的用户可据此手动取包，再走「从本地安装」。
        Spacer(modifier = Modifier.height(12.dp))
        DownloadPageHint(
            url = downloadPageUrl,
            onOpen = onOpenBootstrapDownloadPage
        )

        // 主体可滚动：方式选择器、下载页提示、本地包选择器在小屏或大字体下会超出
        // 剩余高度，此前这里没有任何滚动能力，「从本地安装」的入口会被裁掉且无从访问。
        // 滚动挂在 Box 上而非内层：Box 会以无限高度约束测量，contentAlignment 的居中
        // 因此不会产生偏移，短内容观感与原先完全一致，超长时本容器接管滚动。
        // 底部主按钮留在滚动区外，始终常驻可见。
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            when {
                // 失败态排在最前：bootstrapError 是唯一可信的终态信号，
                // 任何残留的进行中/完成标记都不该盖掉失败原因与重试入口。
                bootstrapError != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MiuixTheme.colorScheme.error),
                            contentAlignment = Alignment.Center
                        ) {
                            MaterialIcon(imageVector = Icons.Default.Error, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(text = stringResource(R.string.install_failed), style = TextStyle(fontSize = KiType.readout, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.error))
                        Spacer(modifier = Modifier.height(16.dp))
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                // bootstrapError 是完整堆栈 markdown，截断以免撑爆页面；关键信息在前几行。
                                Text(text = bootstrapError, style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurface),
                                    maxLines = 6, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(text = "可能原因：网络连接不稳定 / 存储空间不足 / 设备不支持", style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary))
                                // 在线安装失败（尤其超时）的引导：给出下载页，改用本地安装绕过网络。
                                if (isOnline) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(verticalAlignment = Alignment.Top) {
                                        MaterialIcon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "若在线安装超时，可在浏览器打开下方下载页，下载对应架构的 bootstrap 后选择「从本地安装」。",
                                            style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                isDownloading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(size = 56.dp)
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "正在下载终端运行环境…",
                            style = TextStyle(fontSize = KiType.heading, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "首次启动需下载基础运行环境（约 30MB），请保持网络畅通",
                            style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }
                isInstalling -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(size = 56.dp)
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "正在安装终端运行环境…",
                            style = TextStyle(fontSize = KiType.heading, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "正在解压并配置文件，请稍候",
                            style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }
                isBootstrapping -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(size = 56.dp)
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "正在配置终端环境…",
                            style = TextStyle(fontSize = KiType.heading, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "请稍候，首次安装需要下载基础环境",
                            style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }
                bootstrapComplete -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MiuixTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            MaterialIcon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(text = "配置完成", style = TextStyle(fontSize = KiType.readout, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "终端环境已成功初始化", style = TextStyle(fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurfaceVariantSummary))
                    }
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MiuixTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(size = 36.dp)
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = if (isOnline) "准备安装" else "选择本地 Bootstrap",
                            style = TextStyle(fontSize = KiType.readout, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isOnline) "点击下方按钮开始下载并配置终端环境"
                                   else "选择设备上已下载的 bootstrap zip 文件进行安装",
                            style = TextStyle(fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurfaceVariantSummary),
                            textAlign = TextAlign.Center
                        )
                        if (!isOnline) {
                            Spacer(modifier = Modifier.height(20.dp))
                            LocalBootstrapPicker(
                                fileName = localZipName,
                                stateText = localZipState,
                                enabled = !installRunning,
                                onPick = onPickLocalBootstrap
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        when {
            // 失败态优先，保证任何情况下都提供「重试 / 退出」出口。
            bootstrapError != null -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onExitApp() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.error)) {
                        Text(text = "退出", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Button(onClick = { onRetryBootstrap() }, modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.bootstrap_error_try_again), fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
            bootstrapComplete -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onNext() }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)) {
                        Text(text = stringResource(R.string.critical_force_enable_action_continue), fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
            isBootstrapping -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)) {
                        Text(text = "正在配置…", fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f))
                    }
                }
            }
            else -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 本地方式：文件未就绪时禁用，避免用户点了没有字节可装的空路径。
                    val canStart = if (isOnline) true else (localZipName != null && localZipState?.startsWith("读取失败") != true)
                    Button(
                        onClick = { if (isOnline) onStartBootstrap() else onStartLocalBootstrap() },
                        enabled = canStart,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                    ) {
                        Text(
                            text = if (isOnline) "开始在线安装" else "开始本地安装",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    // 非官方来源 bootstrap 的二次确认：只有用户明确认可来源可信，才继续安装。
    WindowDialog(
        show = showUntrustedDialog,
        onDismissRequest = {
            showUntrustedDialog = false
            onDismissUntrustedSource()
        },
        title = "确认 Bootstrap 来源",
        summary = "所选 bootstrap 与官方发布包的 SHA-256 校验值不一致。若为自行修改或第三方提供的包，请确认来源可信；安装来源不明的运行环境存在安全风险。是否继续安装？",
        content = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = {
                        showUntrustedDialog = false
                        onDismissUntrustedSource()
                    },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "继续安装",
                    onClick = {
                        showUntrustedDialog = false
                        onConfirmUntrustedSource()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary()
                )
            }
        }
    )
}

/** 安装方式选择器：在线安装 / 从本地安装。 */
@Composable
private fun InstallModeSelector(
    isOnline: Boolean,
    enabled: Boolean,
    onSelectOnline: () -> Unit,
    onSelectLocal: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InstallModeOption(
            title = "在线安装",
            desc = "自动下载并配置",
            selected = isOnline,
            enabled = enabled,
            onClick = onSelectOnline,
            modifier = Modifier.weight(1f)
        )
        InstallModeOption(
            title = "从本地安装",
            desc = "选择本地 bootstrap",
            selected = !isOnline,
            enabled = enabled,
            onClick = onSelectLocal,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * 单个方式卡片。Miuix 的 Card 不支持描边参数，选中态改用「左侧图标 + 主色文字 +
 * 底部状态点」三重标记，配合浅色底强调，保证浅色主题下仍可清晰区分。
 */
@Composable
private fun InstallModeOption(
    title: String,
    desc: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MiuixTheme.colorScheme.primary
    Card(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled) { onClick() },
        colors = CardDefaults.defaultColors(
            color = if (selected) accent.copy(alpha = 0.10f)
                    else MiuixTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MaterialIcon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) accent else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = TextStyle(
                    fontSize = KiType.body,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) accent else MiuixTheme.colorScheme.onSurface
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = desc,
                style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary),
                textAlign = TextAlign.Center
            )
        }
    }
}

/** bootstrap 下载页常驻提示：展示完整 URL 并提供「打开下载页」按钮。 */
@Composable
private fun DownloadPageHint(url: String, onOpen: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialIcon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Bootstrap 下载页",
                    style = TextStyle(fontSize = KiType.label, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "若在线安装超时，可在此手动下载对应架构的 bootstrap 后选择「从本地安装」。",
                style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = url,
                style = TextStyle(fontSize = KiType.eyebrow, color = MiuixTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { onOpen() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.surfaceVariant)
            ) {
                Text(text = "打开下载页", color = MiuixTheme.colorScheme.onSurface)
            }
        }
    }
}

/** 本地 bootstrap 选择器：展示已选文件名与校验/读取状态，并提供选择按钮。 */
@Composable
private fun LocalBootstrapPicker(
    fileName: String?,
    stateText: String?,
    enabled: Boolean,
    onPick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MaterialIcon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName ?: "未选择文件",
                        style = TextStyle(
                            fontSize = KiType.body,
                            fontWeight = FontWeight.Medium,
                            color = if (fileName != null) MiuixTheme.colorScheme.onSurface
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!stateText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stateText,
                            style = TextStyle(fontSize = KiType.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = { onPick() },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.surfaceVariant)
        ) {
            Text(text = if (fileName == null) "选择本地文件" else "重新选择", color = MiuixTheme.colorScheme.onSurface)
        }
    }
}



// ==================== 第五页: 版本更新日志 ====================

@Composable
private fun OobeReleaseNotesPage(
    releaseNotes: String?,
    currentVersionName: String,
    onNext: () -> Unit,
    onBack: () -> Unit,
    transparentBackground: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (transparentBackground) Color.Transparent else MiuixTheme.colorScheme.surface)
            .padding(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 16.dp,
                start = 24.dp,
                end = 24.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            )
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MiuixIcons.Glass.ChevronBackward,
                    contentDescription = stringResource(R.string.provision_back),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.oobe_terms),
                contentDescription = null,
                modifier = Modifier.size(70.dp)
            )
        }

        Text(
            text = "版本更新日志",
            style = TextStyle(
                fontSize = KiType.metric,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Termux Ultra $currentVersionName",
            style = TextStyle(
                fontSize = KiType.body,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            if (releaseNotes != null && releaseNotes.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        MarkdownContent(text = releaseNotes)
                    }
                }
            } else {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        MaterialIcon(imageVector = Icons.Default.Info, contentDescription = null, tint = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = "暂无更新日志", style = TextStyle(fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurfaceVariantSummary))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = { onNext() }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)) {
                Text(text = stringResource(R.string.critical_force_enable_action_continue), fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}




// ==================== 第六页: 完成 ====================

@Composable
private fun OobeCompletePage(
    onComplete: () -> Unit,
    darkTheme: Boolean,
    animationTime: State<Float>,
    onButtonPositioned: (Offset) -> Unit = {}
) {
    val headerFg = if (darkTheme) Color.White else MiuixTheme.colorScheme.onSurfaceVariantSummary
    // 与欢迎页同一套 Logo 蒙版（渐变灌进 `>_` 图形）
    val logoMask = rememberGradientLogoMask(R.drawable.ic_foreground_mono)

    // 入场编排：Logo 弹性浮起 → 字标 → 说明 → 按钮，四级错峰，
    // 原来这一页是直接"啪"地出现，切过来太生硬
    val enterLogo = rememberHeroEnter(0)
    val enterTitle = rememberHeroEnter(110)
    val enterCaption = rememberHeroEnter(220)
    val enterButton = rememberHeroEnter(320)

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // Header — 真正垂直居中
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().align(Alignment.Center)
        ) {
            if (logoMask != null) {
                AboutGradientLogo(
                    logo = logoMask,
                    animationTime = animationTime,
                    dark = darkTheme,
                    logoSize = 132.dp,
                    modifier = Modifier.graphicsLayer {
                        val p = enterLogo.value
                        scaleX = 0.86f + 0.14f * p
                        scaleY = 0.86f + 0.14f * p
                        alpha = p
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            GradientWordmark(
                text = "Termux Ultra",
                animationTime = animationTime,
                dark = darkTheme,
                fontSize = 36,
                modifier = Modifier.heroEnter(enterTitle)
            )

            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = "配置完成",
                style = TextStyle(
                    fontSize = KiType.heading,
                    fontWeight = FontWeight.Medium,
                    color = headerFg.copy(alpha = 0.85f)
                ),
                modifier = Modifier.heroEnter(enterCaption)
            )
        }

        // 完成按钮 — 底部居中
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp)
                .fillMaxWidth()
                .padding(horizontal = 40.dp)
                .height(56.dp)
                .graphicsLayer {
                    val p = enterButton.value
                    alpha = p
                    translationY = (1f - p) * 12.dp.toPx()
                }
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = if (darkTheme) 0.15f else 0.9f))
                .clickable { onComplete() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.overview_done),
                style = TextStyle(
                    fontSize = KiType.title,
                    fontWeight = FontWeight.Bold,
                    color = if (darkTheme) Color.White else Color.Black
                )
            )
        }
    }
}

// ==================== 动态圆形揭示 Shape ====================
// 用于 Circular Reveal 动画，圆心和半径都可以动态改变
private class DynamicCircleShape(
    private val center: Offset,  // px - 相对于 Box 左上角
    private val radius: Float    // px
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val r = radius.coerceAtLeast(0f)
        val path = androidx.compose.ui.graphics.Path()
        val rect = androidx.compose.ui.geometry.Rect(
            left = center.x - r,
            top = center.y - r,
            right = center.x + r,
            bottom = center.y + r
        )
        path.addOval(rect)
        return Outline.Generic(path)
    }
}



