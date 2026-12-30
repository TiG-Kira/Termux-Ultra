package com.termux.app.remote

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.termux.R
import com.termux.app.compose.AppMotion
import com.termux.app.compose.LocalGlassProgressiveBlur
import com.termux.app.vnc.VncConnection
import com.termux.app.vnc.VncConnectionManager
import com.termux.app.vnc.connectToVnc
import com.termux.app.ssh.SshConnection
import com.termux.app.ssh.SshConnectionManager
import com.termux.app.ssh.connectToSsh
import com.termux.app.compose.GlassIconButton
import com.termux.app.compose.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.glass.Add
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.Refresh
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Icon
import com.termux.app.compose.LocalGlassTopAppBarBackdrop
import com.termux.app.compose.LocalTopBarClearance
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val SWIPE_THRESHOLD = 100f

@Composable
fun RemoteScreen(
    showVnc: Boolean,
    showX11: Boolean = false,
    showRustDesk: Boolean = false,
    initialTab: Int = 0,
    onTabChange: (Int) -> Unit = {},
    onGoToFiles: () -> Unit = {},
    onGoToSettings: () -> Unit = {},
    navBarBottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onTopBarContent: (@Composable () -> Unit) -> Unit,
    active: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTabIndex by remember { mutableIntStateOf(initialTab) }
    val topBarDragOffset = remember { mutableFloatStateOf(0f) }
    var contentAlphaState by remember { mutableFloatStateOf(1f) }
    var isTopBarSwiiping by remember { mutableStateOf(false) }
    val isScanning = remember { mutableStateOf(false) }
    val vncAddRequested = remember { mutableStateOf(false) }
    val vncScanRequested = remember { mutableStateOf(false) }
    val rustDeskAddRequested = remember { mutableStateOf(false) }
    val sshAddRequested = remember { mutableStateOf(false) }
    val xserverAddRequested = remember { mutableStateOf(false) }
    val xserverRefreshRequested = remember { mutableStateOf(false) }
    val xserverRefreshing = remember { mutableStateOf(false) }
    val darkTheme = isSystemInDarkTheme()
    val topBarIconColor = if (darkTheme) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black

    val vncConnections = remember { mutableStateListOf<VncConnection>() }
    val sshConnections = remember { mutableStateListOf<SshConnection>() }
    val rustDeskConnections = remember { mutableStateListOf<com.termux.app.rustdesk.RustDeskConnection>() }
    val xserverConnections = remember { mutableStateListOf<com.termux.app.x11.XServerConnection>() }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    // XServer 连接动作要建终端会话，绑一份 TermuxService（与 MainActivity 同进程绑定）
    var termuxService by remember { mutableStateOf<com.termux.app.TermuxService?>(null) }
    DisposableEffect(Unit) {
        val conn = object : ServiceConnection {
            override fun onServiceConnected(className: ComponentName, binder: IBinder) {
                termuxService = (binder as com.termux.app.TermuxService.LocalBinder).service
            }

            override fun onServiceDisconnected(className: ComponentName) {
                termuxService = null
            }
        }
        runCatching {
            context.bindService(
                Intent(context, com.termux.app.TermuxService::class.java),
                conn,
                Context.BIND_AUTO_CREATE
            )
        }
        onDispose {
            termuxService = null
            runCatching { context.unbindService(conn) }
        }
    }

    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) {
            val vncManager = VncConnectionManager(context)
            vncConnections.addAll(vncManager.getConnections())

            val sshManager = SshConnectionManager(context)
            sshConnections.addAll(sshManager.getConnections())

            val rustDeskManager = com.termux.app.rustdesk.RustDeskConnectionManager(context)
            rustDeskConnections.addAll(rustDeskManager.getConnections())

            val xserverManager = com.termux.app.x11.XServerConnectionManager(context)
            xserverConnections.addAll(xserverManager.getConnections())
        }
    }

    LaunchedEffect(initialTab) {
        selectedTabIndex = initialTab
    }

    // Tab 列表按开关动态生成：VNC / RustDesk（仅开关打开时）/ XServer（仅 x11 集成开关打开时）/ SSH 恒在最后。
    // VNC 与 RustDesk 相邻，两者都是远程桌面，主页左右滑子页时正好在它们之间切换。
    val remoteTabs = remember(showVnc, showX11, showRustDesk) {
        buildList {
            if (showVnc) add("VNC")
            if (showRustDesk) add("RustDesk")
            if (showX11) add("XServer")
            add("SSH")
        }
    }
    // 下标从最终列表反查，避免开关组合多起来后手算错位
    val tabVncIndex = remoteTabs.indexOf("VNC")
    val tabRustDeskIndex = remoteTabs.indexOf("RustDesk")
    val tabX11Index = remoteTabs.indexOf("XServer")
    val tabSshIndex = remoteTabs.indexOf("SSH")
    // 保存过的子 Tab 下标可能因开关变化越界，钳回有效范围
    LaunchedEffect(remoteTabs) {
        if (selectedTabIndex > remoteTabs.lastIndex) selectedTabIndex = remoteTabs.lastIndex
    }

    val topAppBarTitle = if (showVnc || showRustDesk || showX11) {
        context.getString(R.string.remote)
    } else {
        context.getString(R.string.ssh)
    }

    val activeConnections: List<Any> = when (selectedTabIndex) {
        tabVncIndex -> vncConnections
        tabRustDeskIndex -> rustDeskConnections
        tabX11Index -> xserverConnections
        else -> sshConnections
    }
    val activeLabel = when (selectedTabIndex) {
        tabVncIndex -> "VNC"
        tabRustDeskIndex -> "RustDesk"
        tabX11Index -> "XServer"
        else -> "SSH"
    }

    val topBarSwipeThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }
    val screenWidthPx = with(LocalDensity.current) {
        val config = androidx.compose.ui.platform.LocalConfiguration.current
        config.screenWidthDp.dp.toPx()
    }

    // 与「统一顶栏之前」一致：本页自持吸顶状态
    val scrollBehavior = MiuixScrollBehavior()
    // 统一全局顶栏：远程/SSH 页特殊 —— TopAppBar 外层保留左右滑动手势（滑向设置/文件页），
    // 整体（手势包装 + TopAppBar）写入全局顶栏槽，手势在全局顶栏上依然生效
    SideEffect {
        if (active) {
            onTopBarContent {
            Box(
                modifier = Modifier
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                topBarDragOffset.floatValue = 0f
                                isTopBarSwiiping = true
                                contentAlphaState = 1f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                topBarDragOffset.floatValue += dragAmount.x
                                val progress = if (screenWidthPx > 0f) {
                                    kotlin.math.abs(topBarDragOffset.floatValue) / screenWidthPx
                                } else {
                                    0f
                                }
                                contentAlphaState = (1f - progress).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                val exceeded = kotlin.math.abs(topBarDragOffset.floatValue) >= topBarSwipeThresholdPx
                                val startOffset = topBarDragOffset.floatValue

                                scope.launch {
                                    animate(
                                        initialValue = 0f,
                                        targetValue = 1f,
                                        animationSpec = if (exceeded) {
                                            tween(AppMotion.SLOW, easing = AppMotion.Push)
                                        } else {
                                            AppMotion.gentleSpring<Float>()
                                        }
                                    ) { fraction, _ ->
                                        if (exceeded) {
                                            contentAlphaState = (1f - fraction).coerceIn(0f, 1f)
                                        } else {
                                            val remaining = startOffset * (1f - fraction)
                                            topBarDragOffset.floatValue = remaining
                                            val progress = if (screenWidthPx > 0f) {
                                                kotlin.math.abs(remaining) / screenWidthPx
                                            } else {
                                                0f
                                            }
                                            contentAlphaState = (1f - progress).coerceIn(0f, 1f)
                                        }
                                    }
                                    topBarDragOffset.floatValue = 0f

                                    if (exceeded) {
                                        contentAlphaState = 1f
                                        if (startOffset < 0) {
                                            onGoToSettings()
                                        } else {
                                            onGoToFiles()
                                        }
                                    } else {
                                        contentAlphaState = 1f
                                    }
                                    isTopBarSwiiping = false
                                }
                            },
                            onDragCancel = {
                                val startOffset = topBarDragOffset.floatValue
                                scope.launch {
                                    animate(
                                        initialValue = 0f,
                                        targetValue = 1f,
                                        animationSpec = AppMotion.gentleSpring<Float>()
                                    ) { fraction, _ ->
                                        topBarDragOffset.floatValue = startOffset * (1f - fraction)
                                        val progress = if (screenWidthPx > 0f) {
                                            kotlin.math.abs(topBarDragOffset.floatValue) / screenWidthPx
                                        } else {
                                            0f
                                        }
                                        contentAlphaState = (1f - progress).coerceIn(0f, 1f)
                                    }
                                    topBarDragOffset.floatValue = 0f
                                    contentAlphaState = 1f
                                    isTopBarSwiiping = false
                                }
                            }
                        )
                    }
            ) {
                GlassTopAppBar(
                    progressiveBlur = LocalGlassProgressiveBlur.current,
                    title = topAppBarTitle,
                    backdrop = LocalGlassTopAppBarBackdrop.current,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        Row {
                            if (selectedTabIndex == tabVncIndex) {
                                GlassIconButton(
                                    onClick = {
                                        vncAddRequested.value = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Glass.Add,
                                        contentDescription = "添加",
                                        tint = topBarIconColor
                                    )
                                }
                                GlassIconButton(
                                    onClick = {
                                        if (!isScanning.value) {
                                            vncScanRequested.value = true
                                        }
                                    },
                                ) {
                                    if (isScanning.value) {
                                        CircularProgressIndicator(size = 24.dp, strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = MiuixIcons.Glass.Refresh,
                                            contentDescription = "扫描",
                                            tint = topBarIconColor
                                        )
                                    }
                                }
                            } else if (selectedTabIndex == tabRustDeskIndex) {
                                // RustDesk 没有可扫描的本地会话：ID 由对端提供，只能手工添加
                                GlassIconButton(
                                    onClick = {
                                        rustDeskAddRequested.value = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Glass.Add,
                                        contentDescription = "添加",
                                        tint = topBarIconColor
                                    )
                                }
                            } else if (selectedTabIndex == tabX11Index) {
                                GlassIconButton(
                                    onClick = {
                                        xserverAddRequested.value = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Glass.Add,
                                        contentDescription = "添加",
                                        tint = topBarIconColor
                                    )
                                }
                                GlassIconButton(
                                    onClick = {
                                        if (!xserverRefreshing.value) {
                                            xserverRefreshRequested.value = true
                                        }
                                    },
                                ) {
                                    if (xserverRefreshing.value) {
                                        CircularProgressIndicator(size = 24.dp, strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = MiuixIcons.Glass.Refresh,
                                            contentDescription = "刷新显示器",
                                            tint = topBarIconColor
                                        )
                                    }
                                }
                            } else {
                                GlassIconButton(
                                    onClick = {
                                        sshAddRequested.value = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Glass.Add,
                                        contentDescription = "添加",
                                        tint = topBarIconColor
                                    )
                                }
                            }
                        }
                    }
                )
            }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .graphicsLayer {
                    alpha = contentAlphaState
                }
        ) {
            if (showVnc || showX11 || showRustDesk) {
                Column(
                    Modifier
                        .fillMaxSize()
                        // 子标签栏与搜索栏是页面顶部的固定条，必须停在玻璃顶栏下方。
                        .padding(top = LocalTopBarClearance.current, bottom = navBarBottomPadding)
                ) {
                    TabRowWithContour(
                        tabs = remoteTabs,
                        selectedTabIndex = selectedTabIndex,
                        onTabSelected = {
                            selectedTabIndex = it
                            onTabChange(it)
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )

                    val filtered = activeConnections.filter { conn ->
                        when (conn) {
                            is VncConnection -> conn.name.contains(searchQuery, ignoreCase = true) ||
                                conn.host.contains(searchQuery, ignoreCase = true)
                            is com.termux.app.x11.XServerConnection -> conn.name.contains(searchQuery, ignoreCase = true) ||
                                conn.host.contains(searchQuery, ignoreCase = true)
                            is SshConnection -> conn.name.contains(searchQuery, ignoreCase = true) ||
                                conn.host.contains(searchQuery, ignoreCase = true) ||
                                conn.username.contains(searchQuery, ignoreCase = true) ||
                                conn.dongleId.contains(searchQuery, ignoreCase = true)
                            is com.termux.app.rustdesk.RustDeskConnection ->
                                conn.name.contains(searchQuery, ignoreCase = true) ||
                                    conn.remoteId.contains(searchQuery, ignoreCase = true) ||
                                    conn.server.contains(searchQuery, ignoreCase = true)
                            else -> false
                        } || searchQuery.isEmpty()
                    }

                    SearchBar(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = if (searchExpanded) 8.dp else 0.dp),
                        inputField = {
                            InputField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                onSearch = { },
                                expanded = searchExpanded,
                                onExpandedChange = {
                                    searchExpanded = it
                                    if (!it) searchQuery = ""
                                },
                                label = context.getString(R.string.search) + " ($activeLabel)"
                            )
                        },
                        expanded = searchExpanded,
                        onExpandedChange = {
                            searchExpanded = it
                            if (!it) searchQuery = ""
                        },
                        outsideEndAction = {
                            if (searchExpanded) {
                                TextButton(
                                    text = context.getString(R.string.cancel),
                                    onClick = {
                                        searchExpanded = false
                                        searchQuery = ""
                                    }
                                )
                            }
                        }
                    ) {
                        if (searchExpanded) {
                            when {
                                searchQuery.isEmpty() -> {
                                    Spacer(Modifier.size(24.dp))
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = context.getString(R.string.search_hint_input),
                                            color = androidx.compose.ui.graphics.Color.Gray,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                filtered.isEmpty() -> {
                                    Spacer(Modifier.size(24.dp))
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = context.getString(R.string.search_no_result),
                                            color = androidx.compose.ui.graphics.Color.Gray,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                else -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        filtered.forEach { conn ->
                                            val (cName, cDetail) = when (conn) {
                                                is VncConnection -> conn.name to "${conn.host}:${conn.port}"
                                                is com.termux.app.x11.XServerConnection ->
                                                    conn.name to "DISPLAY ${conn.displayValue}"
                                                is com.termux.app.rustdesk.RustDeskConnection ->
                                                    conn.name to conn.summary
                                                is SshConnection -> {
                                                    val tag = when (conn.connectionType) {
                                                        "openpilot" -> "[OpenPilot] "
                                                        "comma" -> "[Comma] "
                                                        "local" -> "[本地] "
                                                        else -> ""
                                                    }
                                                    val detail = when (conn.connectionType) {
                                                        "local" -> "${conn.username}@localhost:${conn.port}"
                                                        "comma" -> {
                                                            if (conn.deviceType == "external") "${conn.username}@${conn.dongleId} (${context.getString(R.string.ssh_method_dongle_id)})"
                                                            else "${conn.username}@${conn.host}:${conn.port}"
                                                        }
                                                        else -> "${conn.username}@${conn.host}:${conn.port}"
                                                    }
                                                    conn.name to "$tag$detail"
                                                }
                                                else -> "" to ""
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        when (conn) {
                                                            is VncConnection -> connectToVnc(context, conn)
                                                            is com.termux.app.x11.XServerConnection ->
                                                                com.termux.app.x11.connectToXServer(context, termuxService, conn)
                                                            is com.termux.app.rustdesk.RustDeskConnection -> {
                                                                // 密码弹窗在 RustDesk 子页里，先切过去再由用户点卡片
                                                                selectedTabIndex = tabRustDeskIndex
                                                                onTabChange(tabRustDeskIndex)
                                                            }
                                                            is SshConnection -> connectToSsh(context, conn)
                                                            else -> {}
                                                        }
                                                        searchExpanded = false
                                                        searchQuery = ""
                                                    }
                                                    .padding(vertical = 12.dp, horizontal = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_terminal),
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = cName,
                                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                                        color = MiuixTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = cDetail,
                                                        fontSize = 12.sp,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (searchExpanded) Modifier.graphicsLayer {
                                    translationY = 1_000_000f
                                } else Modifier
                            )
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { dragOffset = 0f },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset += dragAmount.x
                                    },
                                    onDragEnd = {
                                        if (kotlin.math.abs(dragOffset) >= SWIPE_THRESHOLD) {
                                            if (dragOffset < 0) {
                                                if (selectedTabIndex < remoteTabs.lastIndex) {
                                                    selectedTabIndex += 1
                                                    onTabChange(selectedTabIndex)
                                                }
                                            } else {
                                                if (selectedTabIndex > 0) {
                                                    selectedTabIndex -= 1
                                                    onTabChange(selectedTabIndex)
                                                }
                                            }
                                        }
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        dragOffset = 0f
                                    }
                                )
                            }
                    ) {
                        AnimatedContent(
                            targetState = selectedTabIndex,
                            label = "RemoteTabTransition",
                            transitionSpec = {
                                if (dragOffset != 0f) {
                                    androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                } else {
                                    val direction = if (targetState > initialState) 1 else -1
                                    slideIntoContainer(
                                        if (direction > 0) AnimatedContentTransitionScope.SlideDirection.Left else AnimatedContentTransitionScope.SlideDirection.Right,
                                        animationSpec = tween(AppMotion.SLOW, easing = AppMotion.Push)
                                    ) togetherWith slideOutOfContainer(
                                        if (direction > 0) AnimatedContentTransitionScope.SlideDirection.Left else AnimatedContentTransitionScope.SlideDirection.Right,
                                        animationSpec = tween(AppMotion.NORMAL + 40, easing = AppMotion.SoftIn)
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = dragOffset
                                }
                        ) { tabIndex ->
                            when (tabIndex) {
                                tabVncIndex -> com.termux.app.vnc.VncScreen(
                                    connections = vncConnections,
                                    addRequested = vncAddRequested.value,
                                    onAddRequestedConsumed = { vncAddRequested.value = false },
                                    scanRequested = vncScanRequested.value,
                                    onScanRequestedConsumed = { vncScanRequested.value = false },
                                    onScanStart = { isScanning.value = true },
                                    onScanEnd = { isScanning.value = false },
                                    nestedScrollConnection = scrollBehavior.nestedScrollConnection,
                                    navBarBottomPadding = navBarBottomPadding
                                )
                                tabRustDeskIndex -> com.termux.app.rustdesk.RustDeskScreen(
                                    connections = rustDeskConnections,
                                    addRequested = rustDeskAddRequested.value,
                                    onAddRequestedConsumed = { rustDeskAddRequested.value = false },
                                    nestedScrollConnection = scrollBehavior.nestedScrollConnection,
                                    navBarBottomPadding = navBarBottomPadding
                                )
                                tabX11Index -> com.termux.app.x11.XServerScreen(
                                    connections = xserverConnections,
                                    termuxService = termuxService,
                                    addRequested = xserverAddRequested.value,
                                    onAddRequestedConsumed = { xserverAddRequested.value = false },
                                    nestedScrollConnection = scrollBehavior.nestedScrollConnection,
                                    navBarBottomPadding = navBarBottomPadding,
                                    refreshRequested = xserverRefreshRequested.value,
                                    onRefreshRequestedConsumed = { xserverRefreshRequested.value = false },
                                    isRefreshing = xserverRefreshing
                                )
                                tabSshIndex -> com.termux.app.ssh.SshScreen(
                                    connections = sshConnections,
                                    addRequested = sshAddRequested.value,
                                    onAddRequestedConsumed = { sshAddRequested.value = false },
                                    nestedScrollConnection = scrollBehavior.nestedScrollConnection,
                                    navBarBottomPadding = navBarBottomPadding
                                )
                                else -> Box(Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        // 子标签栏与搜索栏是页面顶部的固定条，必须停在玻璃顶栏下方。
                        .padding(top = LocalTopBarClearance.current, bottom = navBarBottomPadding)
                ) {
                    val filtered = sshConnections.filter { conn ->
                        conn.name.contains(searchQuery, ignoreCase = true) ||
                            conn.host.contains(searchQuery, ignoreCase = true) ||
                            conn.username.contains(searchQuery, ignoreCase = true) ||
                            conn.dongleId.contains(searchQuery, ignoreCase = true) ||
                            searchQuery.isEmpty()
                    }

                    SearchBar(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = if (searchExpanded) 8.dp else 0.dp),
                        inputField = {
                            InputField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                onSearch = { },
                                expanded = searchExpanded,
                                onExpandedChange = {
                                    searchExpanded = it
                                    if (!it) searchQuery = ""
                                },
                                label = context.getString(R.string.search) + " (SSH)"
                            )
                        },
                        expanded = searchExpanded,
                        onExpandedChange = {
                            searchExpanded = it
                            if (!it) searchQuery = ""
                        },
                        outsideEndAction = {
                            if (searchExpanded) {
                                TextButton(
                                    text = context.getString(R.string.cancel),
                                    onClick = {
                                        searchExpanded = false
                                        searchQuery = ""
                                    }
                                )
                            }
                        }
                    ) {
                        if (searchExpanded) {
                            when {
                                searchQuery.isEmpty() -> {
                                    Spacer(Modifier.size(24.dp))
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = context.getString(R.string.search_hint_input),
                                            color = androidx.compose.ui.graphics.Color.Gray,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                filtered.isEmpty() -> {
                                    Spacer(Modifier.size(24.dp))
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = context.getString(R.string.search_no_result),
                                            color = androidx.compose.ui.graphics.Color.Gray,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                else -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        filtered.forEach { conn ->
                                            val tag = when (conn.connectionType) {
                                                "openpilot" -> "[OpenPilot] "
                                                "comma" -> "[Comma] "
                                                "local" -> "[本地] "
                                                else -> ""
                                            }
                                            val detail = when (conn.connectionType) {
                                                "local" -> "${conn.username}@localhost:${conn.port}"
                                                "comma" -> {
                                                    if (conn.deviceType == "external") "${conn.username}@${conn.dongleId} (${context.getString(R.string.ssh_method_dongle_id)})"
                                                    else "${conn.username}@${conn.host}:${conn.port}"
                                                }
                                                else -> "${conn.username}@${conn.host}:${conn.port}"
                                            }
                                            val cName = conn.name
                                            val cDetail = "$tag$detail"
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        connectToSsh(context, conn)
                                                        searchExpanded = false
                                                        searchQuery = ""
                                                    }
                                                    .padding(vertical = 12.dp, horizontal = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_terminal),
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = cName,
                                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                                        color = MiuixTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = cDetail,
                                                        fontSize = 12.sp,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (searchExpanded) Modifier.graphicsLayer {
                                    translationY = 1_000_000f
                                } else Modifier
                            )
                    ) {
                        com.termux.app.ssh.SshScreen(
                            connections = sshConnections,
                            addRequested = sshAddRequested.value,
                            onAddRequestedConsumed = { sshAddRequested.value = false },
                            nestedScrollConnection = scrollBehavior.nestedScrollConnection
                        )
                    }
                }
            }
        }
    }
}
