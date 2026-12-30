package com.termux.app.activities

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.core.view.WindowCompat
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.compose.rememberGlassPageBackdrop
import com.termux.app.compose.LocalGlassProgressiveBlur
import com.termux.app.compose.pagePaddingWithoutTop
import com.termux.app.compose.standaloneContentPadding
import com.termux.app.compose.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.termux.app.compose.GlassIconButton
import com.termux.app.compose.GlassTopAppBar
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import com.termux.app.compose.OverlayDialog
import androidx.compose.foundation.background
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Utility Center: Show officially maintained tools (QEMU with VNC, Debian QEMU, Ubuntu container, tmux, QEMU installation).
 */
class UtilityCenterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val navDispatcher = com.termux.app.compose.NavigationHelper.createDispatcher()
            val navDispatcherOwner = com.termux.app.compose.NavigationHelper.createOwner(navDispatcher)
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner provides navDispatcherOwner
            ) {
                com.termux.app.compose.KiTerminalTheme {
                val context = this@UtilityCenterActivity
                // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
                val glassPage = rememberGlassPageBackdrop()
                val scrollBehavior = MiuixScrollBehavior()
                val density = LocalDensity.current
                val systemNavBarsHeight = with(density) {
                    WindowInsets.navigationBars.getBottom(density).toDp()
                }

                val utilityItems = remember {
                    listOf(
                        ResourceItem(
                            title = getString(R.string.msdos_title),
                            description = getString(R.string.msdos_entry_desc),
                            url = "",
                            scriptUrl = "",
                            iconRes = R.drawable.ic_terminal,
                            type = "msdos_emulator"
                        ),
                        ResourceItem(
                            title = getString(R.string.qemu_vnc_title),
                            description = getString(R.string.qemu_vnc_desc),
                            url = "",
                            scriptUrl = "",
                            iconRes = R.drawable.ic_server,
                            type = "qemu_on_vnc",
                            requiredFeature = ApiCompat.Feature.QEMU_VM_MANAGER
                        ),
                        ResourceItem(
                            title = getString(R.string.debian_qemu_title),
                            description = getString(R.string.debian_qemu_desc),
                            url = "",
                            scriptUrl = "debian_qemu",
                            iconRes = R.drawable.ic_server,
                            type = "qemu_termux",
                            needsContainerCheck = true,
                            requiredFeature = ApiCompat.Feature.DEBIAN_QEMU
                        ),
                        ResourceItem(
                            title = getString(R.string.ubuntu_container_title),
                            description = getString(R.string.ubuntu_container_desc),
                            url = "",
                            scriptUrl = "install_debian_container",
                            iconRes = R.drawable.ic_ubuntu,
                            type = "install_debian_container"
                        ),
                        ResourceItem(
                            title = "tmux",
                            description = getString(R.string.tmux_resource_description),
                            url = "tmux_help",
                            scriptUrl = "pkg install tmux -y",
                            iconRes = R.drawable.ic_terminal,
                            isTmux = true,
                            hasHelp = true
                        ),
                        ResourceItem(
                            title = getString(R.string.qemu_install_title),
                            description = getString(R.string.qemu_install_desc),
                            url = "",
                            scriptUrl = "install_qemu",
                            iconRes = R.drawable.ic_server,
                            type = "install_qemu_in_container",
                            needsContainerCheck = true,
                            requiredFeature = ApiCompat.Feature.QEMU_VM_MANAGER
                        )
                    )
                }

                var expandedCard by remember { mutableStateOf<String?>(null) }
                var showTmuxHelpDialog by remember { mutableStateOf(false) }
                var showQemuSheet by remember { mutableStateOf(false) }
                var sessions by remember { mutableStateOf<List<TerminalSession>>(emptyList()) }
                var termuxService by remember { mutableStateOf<TermuxService?>(null) }

                fun refreshSessions() {
                    sessions = getRunningSessions(context, termuxService)
                }

                val serviceConnection = remember {
                    object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                            val binder = service as TermuxService.LocalBinder
                            termuxService = binder.service
                            refreshSessions()
                        }
                        override fun onServiceDisconnected(name: ComponentName?) {
                            termuxService = null
                        }
                    }
                }

                DisposableEffect(Unit) {
                    val intent = Intent(context, TermuxService::class.java)
                    context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
                    refreshSessions()
                    onDispose { context.unbindService(serviceConnection) }
                }

                LaunchedEffect(termuxService) {
                    while (true) {
                        kotlinx.coroutines.delay(3000)
                        refreshSessions()
                    }
                }

                val onExecuteScript: (String, String) -> Unit = { scriptName, command ->
                    val sessionName = scriptName
                    val newSession = termuxService?.createTermuxSession(
                        null,
                        arrayOf("-c", command),
                        null,
                        null,
                        false,
                        sessionName
                    )
                    refreshSessions()
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                        kotlinx.coroutines.delay(500)
                        refreshSessions()
                    }
                    if (newSession != null) {
                        val intent = Intent(context, com.termux.app.TermuxActivity::class.java)
                        intent.putExtra("sessionHandle", newSession.getTerminalSession().mHandle)
                        startActivity(intent)
                    }
                }

                fun onExecuteInRunningSession(sessionId: String, command: String) {
                    try {
                        val allSessions = termuxService?.getTermuxSessions() ?: return
                        val targetSession = allSessions.find {
                            val ts = it.getTerminalSession()
                            ts.mHandle.toString() == sessionId || ts.mSessionName == sessionId
                        }
                        targetSession?.let { tsItem ->
                            val terminalSession = tsItem.getTerminalSession()
                            if (!terminalSession.isRunning) {
                                val intent = Intent(context, com.termux.app.TermuxActivity::class.java)
                                intent.putExtra("sessionHandle", terminalSession.mHandle)
                                startActivity(intent)
                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                    if (terminalSession.isRunning) {
                                        terminalSession.write(command + "\n")
                                    }
                                }, 2000)
                            } else {
                                terminalSession.write(command + "\n")
                                val intent = Intent(context, com.termux.app.TermuxActivity::class.java)
                                intent.putExtra("sessionHandle", terminalSession.mHandle)
                                startActivity(intent)
                            }
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        GlassTopAppBar(
                            progressiveBlur = LocalGlassProgressiveBlur.current,
                            title = getString(R.string.utility_center),
                            backdrop = glassPage.backdrop,
                            scrollBehavior = scrollBehavior,
                            navigationIcon = {
                                GlassIconButton(onClick = { finish() }) {
                                    Icon(
                                        imageVector = MiuixIcons.Glass.ChevronBackward,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        tint = MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        )
                    }
                ) { padding ->
                    LazyColumn(
                        modifier = Modifier
                            .then(glassPage.contentModifier)
                            // 取景层内铺不透明 Miuix 底色，带区模糊采不到透明（防墨团）
                            .background(MiuixTheme.colorScheme.surface)
                            .fillMaxSize()
                            .padding(pagePaddingWithoutTop(padding))
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = standaloneContentPadding(
                            padding,
                            start = 16.dp,
                            end = 16.dp,
                            bottom = systemNavBarsHeight + 26.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            MiuixCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = getString(R.string.official_maintained),
                                        style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                    )
                                    Text(
                                        text = getString(R.string.official_maintained_desc),
                                        style = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary),
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }

                        itemsIndexed(utilityItems, key = { _, item -> item.title }) { index, item ->
                            ResourceCard(
                                modifier = Modifier.appListItemEntrance(index = index),
                                item = item,
                                isExpanded = expandedCard == item.title,
                                hasRunningSessions = sessions.isNotEmpty(),
                                sessions = sessions,
                                onToggleExpand = {
                                    if (item.type == "qemu_on_vnc") {
                                        // 跳转到虚拟机列表管理页面（QemuVmActivity）
                                        val intent = Intent(context, QemuVmActivity::class.java)
                                        context.startActivity(intent)
                                    } else if (item.type == "msdos_emulator") {
                                        val intent = Intent(context, MsDosActivity::class.java)
                                        context.startActivity(intent)
                                    } else {
                                        expandedCard = if (expandedCard == item.title) null else item.title
                                    }
                                },
                                onExecuteInNewSession = { command: String ->
                                    onExecuteScript(item.title, command)
                                    expandedCard = null
                                    refreshSessions()
                                },
                                onExecuteInTmux = { command: String ->
                                    val tmuxName = item.title.replace(".", "_").replace(" ", "_")
                                    val tmuxCommand = "tmux new -s $tmuxName -d && tmux send-keys -t $tmuxName '$command' C-m && tmux attach -t $tmuxName"
                                    onExecuteScript(item.title, tmuxCommand)
                                    expandedCard = null
                                    refreshSessions()
                                },
                                onExecuteInRunningSession = { sessionId: String, command: String ->
                                    onExecuteInRunningSession(sessionId, command)
                                    expandedCard = null
                                    refreshSessions()
                                },
                                onShowTmuxHelp = { showTmuxHelpDialog = true }
                            )
                        }
                    }

                    // tmux help dialog — MUST be inside Scaffold so MiuixPopupHost renders it
                    OverlayDialog(
                        show = showTmuxHelpDialog,
                        onDismissRequest = { showTmuxHelpDialog = false },
                        title = getString(R.string.tmux_help_title),
                        content = {
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = getString(R.string.tmux_help_new),
                                style = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Text(
                                text = getString(R.string.tmux_help_detach),
                                style = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Text(
                                text = getString(R.string.tmux_help_attach),
                                style = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    text = getString(R.string.ok),
                                    onClick = { showTmuxHelpDialog = false }
                                )
                            }
                        }
                        }
                    )

                    QemuOnVncSheet(
                        show = showQemuSheet,
                        onDismiss = { showQemuSheet = false },
                        onExecuteScript = onExecuteScript
                    )
                }
            }
            }
        }
    }
}
