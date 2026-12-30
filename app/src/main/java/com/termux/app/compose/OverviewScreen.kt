package com.termux.app.compose

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.termux.R
import com.termux.app.TermuxService
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.glass.Add
import top.yukonga.miuix.kmp.icon.glass.Edit
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.Ok
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.termux.app.terminal.shell.pid

// ============================================================
// Data Models
// ============================================================

enum class OverviewCardType {
    TIPS_AGENT,
    SESSIONS,
    CPU_MONITOR,
    GPU_MONITOR,
    MEMORY_MONITOR,
    PROCESS_LIST,
    STOP_ALL,
    RESOURCE_ACTION,
    NOTICE_BOARD
}

enum class CardSize {
    SMALL,
    WIDE
}

data class OverviewCardConfig(
    val id: String,
    val type: OverviewCardType,
    var isVisible: Boolean = true,
    var size: CardSize = CardSize.SMALL,
    var position: Int = 0,
    var resourceActionId: String? = null  // For RESOURCE_ACTION cards
)

// Resource action types
enum class ResourceActionCategory {
    UTILITY_CENTER,  // 实用功能中心
    THIRD_PARTY_CENTER,  // 第三方资源中心
    SYSTEM_FUNCTION  // 系统功能
}

data class ResourceAction(
    val id: String,
    val name: String,
    val description: String = "",
    val category: ResourceActionCategory,
    val script: String? = null,  // Shell script to execute
    val url: String? = null,  // URL for reference
    val iconRes: Int = R.drawable.ic_terminal,
    val type: String = "default",
    val needsContainerCheck: Boolean = false,
    val copyToClipboard: Boolean = false
)

// Available resource actions list
object ResourceActions {
    fun getUtilityCenterActions(context: Context): List<ResourceAction> = listOf(
        ResourceAction(
            id = "msdos_emulator",
            name = context.getString(R.string.msdos_title),
            description = context.getString(R.string.msdos_entry_desc),
            category = ResourceActionCategory.UTILITY_CENTER,
            iconRes = R.drawable.ic_terminal,
            type = "msdos_emulator"
        ),
        ResourceAction(
            id = "qemu_vnc",
            name = context.getString(R.string.qemu_vnc_title),
            description = context.getString(R.string.qemu_vnc_desc),
            category = ResourceActionCategory.UTILITY_CENTER,
            iconRes = R.drawable.ic_server,
            type = "qemu_on_vnc"
        ),
        ResourceAction(
            id = "debian_qemu",
            name = context.getString(R.string.debian_qemu_title),
            description = context.getString(R.string.debian_qemu_desc),
            category = ResourceActionCategory.UTILITY_CENTER,
            script = "debian_qemu",
            iconRes = R.drawable.ic_server,
            type = "qemu_termux"
        ),
        ResourceAction(
            id = "ubuntu_container",
            name = context.getString(R.string.ubuntu_container_title),
            description = context.getString(R.string.ubuntu_container_desc),
            category = ResourceActionCategory.UTILITY_CENTER,
            script = "install_debian_container",
            iconRes = R.drawable.ic_ubuntu,
            type = "install_debian_container"
        ),
        ResourceAction(
            id = "tmux",
            name = "tmux",
            description = context.getString(R.string.tmux_resource_description),
            category = ResourceActionCategory.UTILITY_CENTER,
            script = "pkg install tmux -y",
            iconRes = R.drawable.ic_terminal
        ),
        ResourceAction(
            id = "qemu_install",
            name = context.getString(R.string.qemu_install_title),
            description = context.getString(R.string.qemu_install_desc),
            category = ResourceActionCategory.UTILITY_CENTER,
            script = "install_qemu",
            iconRes = R.drawable.ic_server,
            type = "install_qemu_in_container"
        )
    )
    
    fun getThirdPartyActions(context: Context): List<ResourceAction> {
        val prefs = context.getSharedPreferences("third_party_resources", Context.MODE_PRIVATE)
        val json = prefs.getString("resources_list", null)
        if (json != null) {
            try {
                val type = object : com.google.gson.reflect.TypeToken<List<com.termux.app.activities.ThirdPartyResource>>() {}.type
                val resources = com.google.gson.Gson().fromJson<List<com.termux.app.activities.ThirdPartyResource>>(json, type) ?: emptyList()
                return resources.map { r ->
                    ResourceAction(
                        id = "tp_${r.id}",
                        name = r.name,
                        description = r.description,
                        category = ResourceActionCategory.THIRD_PARTY_CENTER,
                        script = r.script,
                        url = r.url,
                        iconRes = R.drawable.ic_code,
                        type = r.type,
                        needsContainerCheck = r.needsContainerCheck,
                        copyToClipboard = r.copyToClipboard
                    )
                }
            } catch (_: Exception) {}
        }
        return emptyList()
    }
    
    fun getAllActions(context: Context): List<ResourceAction> {
        return getUtilityCenterActions(context) + getThirdPartyActions(context)
    }
    
    fun getActionById(context: Context, id: String): ResourceAction? {
        return getAllActions(context).find { it.id == id }
    }
}

data class ProcessInfo(
    val pid: Int,
    val name: String,
    val cpuPercent: Float,
    val memPercent: Float,
    val memRssKb: Long = 0L,
    val state: String = "S",
    val isFrozen: Boolean = false,
    val isTermuxRelated: Boolean = false,
    val threadCount: Int = 0,
    val hasRecentCpu: Boolean = false
) {
    val isRunning: Boolean get() = state == "R"
    val isSleeping: Boolean get() = state == "S" || state == "D"
    val isFrozenState: Boolean get() = state == "T" || state == "t"
    val isBackgroundRunning: Boolean get() {
        if (state == "R") return true
        if (state == "D") return true
        if (state == "S" && (threadCount > 1 || hasRecentCpu)) return true
        return false
    }
    val stateLabel: String
        get() = when {
            isFrozen -> "冻结"
            isRunning -> "运行"
            isBackgroundRunning -> "后台运行"
            state == "S" -> "休眠"
            state == "D" -> "磁盘等待"
            state == "Z" -> "僵尸"
            else -> "未知"
        }
}

// ============================================================
// Card Configuration Manager
// ============================================================

class OverviewCardManager(context: Context) {
    private val prefs = context.getSharedPreferences("overview_cards", Context.MODE_PRIVATE)
    
    companion object {
        @Volatile
        private var instance: OverviewCardManager? = null

        fun getInstance(context: Context): OverviewCardManager {
            return instance ?: synchronized(this) {
                instance ?: OverviewCardManager(context.applicationContext).also { instance = it }
            }
        }
    }
    
    fun getCards(): List<OverviewCardConfig> {
        val cardOrder = prefs.getString("card_order", null)
        if (cardOrder != null) {
            val validTypes = OverviewCardType.values().map { it.name }.toSet()
            val cards = cardOrder.split(",").mapIndexedNotNull { index, id ->
                val typeName = prefs.getString("${id}_type", OverviewCardType.TIPS_AGENT.name) ?: OverviewCardType.TIPS_AGENT.name
                if (typeName !in validTypes) return@mapIndexedNotNull null
                val type = OverviewCardType.valueOf(typeName)
                OverviewCardConfig(
                    id = id,
                    type = type,
                    isVisible = prefs.getBoolean("${id}_visible", true),
                    size = CardSize.valueOf(
                        prefs.getString("${id}_size",
                            if (type == OverviewCardType.PROCESS_LIST || type == OverviewCardType.TIPS_AGENT ||
                                type == OverviewCardType.SESSIONS)
                            CardSize.WIDE.name else CardSize.SMALL.name
                        ) ?: CardSize.SMALL.name
                    ),
                    position = index,
                    resourceActionId = prefs.getString("${id}_resource_action_id", null)
                )
            }.mapIndexed { index, card -> card.copy(position = index) }.toMutableList()
            // 老用户迁移：公告板组件默认补进总览页（只补一次，之后撤下/删除不再自动回来）；
            // 先落卡片再落标志，中途被杀最坏也只是下次重复补卡（有 none 守卫兼底），不会丢卡
            if (!prefs.getBoolean("notice_board_migrated", false) &&
                cards.none { it.type == OverviewCardType.NOTICE_BOARD }
            ) {
                cards.add(
                    OverviewCardConfig(
                        "notice_board", OverviewCardType.NOTICE_BOARD,
                        isVisible = true, size = CardSize.WIDE, position = cards.size
                    )
                )
                saveCards(cards)
                prefs.edit().putBoolean("notice_board_migrated", true).apply()
            } else {
                saveCards(cards)
            }
            return migrateCardSizes(cards)
        }
        return getDefaultCards()
    }
    
    private fun migrateCardSizes(cards: List<OverviewCardConfig>): List<OverviewCardConfig> {
        return cards
    }

    fun getDefaultCards(): List<OverviewCardConfig> {
        return listOf(
            OverviewCardConfig("tips_agent", OverviewCardType.TIPS_AGENT, isVisible = true, size = CardSize.WIDE, position = 0),
            OverviewCardConfig("notice_board", OverviewCardType.NOTICE_BOARD, isVisible = true, size = CardSize.WIDE, position = 1),
            OverviewCardConfig("sessions", OverviewCardType.SESSIONS, isVisible = true, size = CardSize.WIDE, position = 2),
            OverviewCardConfig("cpu", OverviewCardType.CPU_MONITOR, isVisible = true, size = CardSize.SMALL, position = 3),
            OverviewCardConfig("gpu", OverviewCardType.GPU_MONITOR, isVisible = true, size = CardSize.SMALL, position = 4),
            OverviewCardConfig("memory", OverviewCardType.MEMORY_MONITOR, isVisible = true, size = CardSize.SMALL, position = 5),
            OverviewCardConfig("processes", OverviewCardType.PROCESS_LIST, isVisible = true, size = CardSize.WIDE, position = 6),
            OverviewCardConfig("stop_all", OverviewCardType.STOP_ALL, isVisible = true, size = CardSize.SMALL, position = 7),
        )
    }
    
    fun saveCards(cards: List<OverviewCardConfig>) {
        val editor = prefs.edit()
        val order = cards.joinToString(",") { it.id }
        editor.putString("card_order", order)
        cards.forEach { card ->
            editor.putString("${card.id}_type", card.type.name)
            editor.putBoolean("${card.id}_visible", card.isVisible)
            editor.putString("${card.id}_size", card.size.name)
            if (card.resourceActionId != null) {
                editor.putString("${card.id}_resource_action_id", card.resourceActionId)
            } else {
                editor.remove("${card.id}_resource_action_id")
            }
        }
        editor.apply()
    }
    
    fun updateCard(card: OverviewCardConfig) {
        val cards = getCards().toMutableList()
        val index = cards.indexOfFirst { it.id == card.id }
        if (index >= 0) {
            cards[index] = card
            saveCards(cards)
        }
    }
    
    fun moveCard(fromIndex: Int, toIndex: Int) {
        val cards = getCards().toMutableList()
        if (fromIndex in cards.indices && toIndex in cards.indices) {
            val card = cards.removeAt(fromIndex)
            cards.add(toIndex, card)
            saveCards(cards)
        }
    }
}

// ============================================================
// Overview Screen
// ============================================================

@Composable
fun OverviewScreen(
    sessions: List<TermuxSession>,
    onSessionClick: (TermuxSession) -> Unit,
    onNewTerminal: () -> Unit,
    onNewTerminalAndOpenConsole: () -> Unit = {},
    onStopAllSessions: () -> Unit,
    isWakeLockEnabled: Boolean,
    onToggleWakeLock: () -> Unit,
    onExecuteScript: (String, String) -> Unit = { _, _ -> },
    onRefresh: () -> Unit = {},
    onEditModeChanged: (Boolean) -> Unit = {},
    navBarBottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onTopBarContent: (@Composable () -> Unit) -> Unit,
    active: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val cardManager = remember { OverviewCardManager.getInstance(context) }
    var isEditMode by remember { mutableStateOf(false) }
    var cards by remember { mutableStateOf(cardManager.getCards()) }
    var showCardSettings by remember { mutableStateOf(false) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var selectedCardId by remember { mutableStateOf<String?>(null) }
    
    // Notify edit mode changes
    LaunchedEffect(isEditMode) {
        onEditModeChanged(isEditMode)
    }
    
    // CPU/GPU monitoring
    var cpuUsage by remember { mutableFloatStateOf(0f) }
    var cpuTemperature by remember { mutableFloatStateOf(0f) }
    var gpuUsage by remember { mutableFloatStateOf(0f) }
    var memUsage by remember { mutableFloatStateOf(0f) }
    var memTotalKb by remember { mutableLongStateOf(0L) }
    var cpuHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var gpuHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    var memHistory by remember { mutableStateOf<List<Float>>(emptyList()) }
    
    // Process list
    var processList by remember { mutableStateOf<List<ProcessInfo>>(emptyList()) }
    
    // Session counts
    val runningSessions = sessions.filter { it.getTerminalSession().isRunning }
    val stoppedSessions = sessions.filter { !it.getTerminalSession().isRunning }

    // 终端会话状态（当前实现恒真）
    val isComposeRuntime = TerminalRuntimeCore.isComposeMode(context)
    val composeSessionInfos by if (isComposeRuntime) {
        val mgr = remember(context) {
            com.termux.app.terminal.shell.ComposeSessionManager.getInstance(context)
        }
        mgr.sessions.collectAsState()
    } else {
        mutableStateOf(emptyList<com.termux.app.terminal.shell.ComposeSessionManager.SessionInfo>())
    }
    val unifiedRunningCount = if (isComposeRuntime) {
        composeSessionInfos.count { it.session.isRunning.value }
    } else {
        runningSessions.size
    }
    val unifiedStoppedCount = if (isComposeRuntime) {
        composeSessionInfos.count { !it.session.isRunning.value }
    } else {
        stoppedSessions.size
    }
    val unifiedSessionPids: Set<Int> = if (isComposeRuntime) {
        composeSessionInfos.mapNotNull { it.session.pid.takeIf { it > 0 } }.toSet()
    } else {
        sessions.mapNotNull { it.getTerminalSession()?.shellPid?.takeIf { pid -> pid > 0 } }.toSet()
    }
    
    // Load cards
    LaunchedEffect(Unit) {
        cards = cardManager.getCards()
    }
    
    // Save cards on change
    LaunchedEffect(cards) {
        cardManager.saveCards(cards)
    }
    
    // CPU/GPU monitoring loop
    LaunchedEffect(sessions, composeSessionInfos, isComposeRuntime) {
        // 采样涉及 /proc 遍历、dumpsys Binder 调用等重 IO，必须在 IO 线程跑：
        // LaunchedEffect 默认在主线程，readGpuUsage() 里的 exec + waitFor 会直接 ANR
        withContext(Dispatchers.IO) {
        // First call to initialize baseline
        val sessionPids = if (isComposeRuntime) {
            composeSessionInfos.mapNotNull { it.session.pid.takeIf { it > 0 } }.toSet()
        } else {
            sessions.mapNotNull { it.getTerminalSession()?.shellPid?.takeIf { pid -> pid > 0 } }.toSet()
        }
        readCpuUsage(sessionPids)
        delay(500)
        while (true) {
            val currentSessionPids = if (isComposeRuntime) {
                composeSessionInfos.mapNotNull { it.session.pid.takeIf { it > 0 } }.toSet()
            } else {
                sessions.mapNotNull { it.getTerminalSession()?.shellPid?.takeIf { pid -> pid > 0 } }.toSet()
            }
            cpuUsage = readCpuUsage(currentSessionPids)
            cpuTemperature = readCpuTemperature()
            
            // Try GraphicsStatsManager first (most reliable for Android N+)
            var newGpuUsage = readGpuUsageFromStats(context)
            
            // Fallback to sysfs paths if GraphicsStatsManager fails
            if (newGpuUsage < 0f) {
                newGpuUsage = readGpuUsage()
            }
            
            // Update GPU usage only if available, keep last known value otherwise
            gpuUsage = newGpuUsage
            
            // Update memory usage
            val (memPct, memKb) = readMemoryUsage(currentSessionPids)
            memUsage = memPct
            memTotalKb = memKb
            
            // Update history for charts
            MonitorHistory.addCpu(cpuUsage)
            MonitorHistory.addGpu(gpuUsage)
            MonitorHistory.addMem(memUsage)
            cpuHistory = MonitorHistory.getCpuHistory()
            gpuHistory = MonitorHistory.getGpuHistory()
            memHistory = MonitorHistory.getMemHistory()
            
            delay(1000)
        }
        }
    }
    
    // Process list monitoring
    LaunchedEffect(sessions, composeSessionInfos, isComposeRuntime) {
        // 遍历 /proc + 执行 ps，同样是重 IO，不能占主线程
        withContext(Dispatchers.IO) {
        while (true) {
            val sessionPids = if (isComposeRuntime) {
                composeSessionInfos.mapNotNull { it.session.pid.takeIf { it > 0 } }.toSet()
            } else {
                sessions.mapNotNull { it.getTerminalSession()?.shellPid?.takeIf { pid -> pid > 0 } }.toSet()
            }
            processList = readProcessList(sessionPids)
            delay(2000)
        }
        }
    }
    
    val lazyGridState = rememberLazyGridState()
    
    
    val filteredCards = cards.filter { it.isVisible }.sortedBy { it.position }
    
    // Card settings dialog
    if (showCardSettings && selectedCardId != null) {
        val card = cards.find { it.id == selectedCardId!! }
        if (card != null) {
            val sortedCards = cards.sortedBy { it.position }
            
            // Calculate row structure for the grid layout
            // WIDE cards occupy full row (span=2), SMALL cards pair up per row
            val rows = mutableListOf<List<OverviewCardConfig>>()
            var i = 0
            while (i < sortedCards.size) {
                if (sortedCards[i].size == CardSize.WIDE) {
                    rows.add(listOf(sortedCards[i]))
                    i++
                } else {
                    val row = mutableListOf<OverviewCardConfig>()
                    row.add(sortedCards[i])
                    i++
                    if (i < sortedCards.size && sortedCards[i].size == CardSize.SMALL) {
                        row.add(sortedCards[i])
                        i++
                    }
                    rows.add(row)
                }
            }
            
            // Find which row contains the current card
            val currentRowIndex = rows.indexOfFirst { row -> row.any { it.id == card.id } }
            val canMoveUp = currentRowIndex > 0
            val canMoveDown = currentRowIndex >= 0 && currentRowIndex < rows.size - 1
            
            // Helper to rebuild cards list from rows
            fun rebuildCardsFromRows(rowList: List<List<OverviewCardConfig>>): List<OverviewCardConfig> {
                val flatList = rowList.flatten()
                return flatList.mapIndexed { index, c -> c.copy(position = index) }
            }
            
            OverlayDialog(
                show = showCardSettings,
                onDismissRequest = { showCardSettings = false },
                title = stringResource(R.string.overview_card_settings),
                content = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        // Card name
                        Text(
                            text = getCardTypeName(card.type),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        
                        // Toggle visibility
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.overview_card_enabled),
                                fontSize = KiType.title,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = card.isVisible,
                                onCheckedChange = { enabled ->
                                    cards = cards.map { 
                                        if (it.id == card.id) it.copy(isVisible = enabled) else it 
                                    }
                                }
                            )
                        }
                        
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        
                        // Position adjustment
                        Text(
                            text = stringResource(R.string.overview_card_position),
                            fontSize = KiType.title,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = "↑ ${stringResource(R.string.overview_move_up)}",
                                onClick = {
                                    if (canMoveUp) {
                                        val updatedRows = rows.toMutableList()
                                        val temp = updatedRows[currentRowIndex]
                                        updatedRows[currentRowIndex] = updatedRows[currentRowIndex - 1]
                                        updatedRows[currentRowIndex - 1] = temp
                                        cards = rebuildCardsFromRows(updatedRows)
                                    }
                                },
                                enabled = canMoveUp
                            )
                            TextButton(
                                text = "↓ ${stringResource(R.string.overview_move_down)}",
                                onClick = {
                                    if (canMoveDown) {
                                        val updatedRows = rows.toMutableList()
                                        val temp = updatedRows[currentRowIndex]
                                        updatedRows[currentRowIndex] = updatedRows[currentRowIndex + 1]
                                        updatedRows[currentRowIndex + 1] = temp
                                        cards = rebuildCardsFromRows(updatedRows)
                                    }
                                },
                                enabled = canMoveDown
                            )
                        }
                        
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        
                        // Size selection (not for STOP_ALL)
                        if (card.type != OverviewCardType.STOP_ALL) {
                            val cardLayoutMode = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                                .getInt("KEY_CARD_LAYOUT_MODE", 0)
                            val isVerticalMode = cardLayoutMode == 0
                            val disableSmallForTipsAgent = card.type == OverviewCardType.TIPS_AGENT && isVerticalMode
                            
                            Text(
                                text = stringResource(R.string.overview_card_size),
                                fontSize = KiType.title,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                            
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    text = stringResource(R.string.overview_card_size_small),
                                    onClick = {
                                        cards = cards.map {
                                            if (it.id == card.id) it.copy(size = CardSize.SMALL) else it
                                        }
                                    },
                                    enabled = !disableSmallForTipsAgent,
                                    colors = if (card.size == CardSize.SMALL) {
                                        top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary()
                                    } else {
                                        top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColors()
                                    }
                                )
                                TextButton(
                                    text = stringResource(R.string.overview_card_size_wide),
                                    onClick = {
                                        cards = cards.map {
                                            if (it.id == card.id) it.copy(size = CardSize.WIDE) else it
                                        }
                                    },
                                    colors = if (card.size == CardSize.WIDE) {
                                        top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary()
                                    } else {
                                        top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColors()
                                    }
                                )
                            }
                            
                            if (disableSmallForTipsAgent) {
                                Text(
                                    text = stringResource(R.string.overview_tips_agent_vertical_hint),
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                        
                        // Delete card (except TIPS_AGENT which can't be deleted)
                        if (card.type != OverviewCardType.TIPS_AGENT) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            TextButton(
                                text = stringResource(R.string.overview_delete_card),
                                onClick = {
                                    cards = cards.filter { it.id != card.id }
                                    showCardSettings = false
                                },
                                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColors()
                            )
                        }
                    }
                }
            )
        }
    }
    
    // Add card dialog
    if (showAddCardDialog) {
        val availableTypes = OverviewCardType.values().filter { type ->
            type != OverviewCardType.STOP_ALL // STOP_ALL can't be added manually
        }
        // RESOURCE_ACTION can be added multiple times
        val existingTypes = cards.filter { it.type != OverviewCardType.RESOURCE_ACTION }
            .map { it.type }.toSet()
        
        OverlayDialog(
            show = showAddCardDialog,
            onDismissRequest = { showAddCardDialog = false },
            title = stringResource(R.string.overview_add_card),
            content = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    availableTypes.forEach { type ->
                        // RESOURCE_ACTION type can always be added
                        val isAlreadyAdded = type != OverviewCardType.RESOURCE_ACTION && existingTypes.contains(type)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isAlreadyAdded) {
                                    if (!isAlreadyAdded) {
                                        val newId = "${type.name.lowercase()}_${System.currentTimeMillis()}"
                                        val maxPosition = cards.maxOfOrNull { it.position } ?: 0
                                        val newCard = OverviewCardConfig(
                                            id = newId,
                                            type = type,
                                            isVisible = true,
                                            size = if (type == OverviewCardType.SESSIONS ||
                                                     type == OverviewCardType.PROCESS_LIST ||
                                                     type == OverviewCardType.TIPS_AGENT ||
                                                     type == OverviewCardType.NOTICE_BOARD) CardSize.WIDE
                                                   else CardSize.SMALL,
                                            position = maxPosition + 1
                                        )
                                        cards = cards + newCard
                                        showAddCardDialog = false
                                    }
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = getCardIcon(type),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (isAlreadyAdded) 
                                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f) 
                                    else 
                                        MiuixTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = getCardTypeName(type),
                                    fontSize = 16.sp,
                                    color = if (isAlreadyAdded) 
                                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f) 
                                    else 
                                        MiuixTheme.colorScheme.onSurface
                                )
                            }
                            if (isAlreadyAdded) {
                                Text(
                                    text = stringResource(R.string.overview_already_added),
                                    fontSize = KiType.label,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            } else if (type == OverviewCardType.RESOURCE_ACTION) {
                                Text(
                                    text = stringResource(R.string.overview_can_add_multiple),
                                    fontSize = KiType.label,
                                    color = MiuixTheme.colorScheme.primary
                                )
                            }
                        }
                        if (type != availableTypes.last()) {
                            HorizontalDivider()
                        }
                    }
                }
            }
        )
    }
    
    
    // 与「统一顶栏之前」一致：本页自持吸顶状态
    val scrollBehavior = MiuixScrollBehavior()
    // 统一全局顶栏：仅当前激活页把本页的 TopAppBar 内容写入 onTopBarContent 槽
    SideEffect {
        if (active) {
            onTopBarContent {
                GlassTopAppBar(
                    progressiveBlur = LocalGlassProgressiveBlur.current,
                    backdrop = LocalGlassTopAppBarBackdrop.current,
                    title = stringResource(R.string.overview_title),
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        GitHubLoginStatusIcon(
                            onNavigateToAccount = {
                                context.startActivity(
                                    Intent(context, com.termux.app.activities.GitHubAccountActivity::class.java)
                                )
                            }
                        )
                    },

                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassIconButton(onClick = {
                                showAddCardDialog = true
                            }) {
                                Icon(
                                    imageVector = MiuixIcons.Glass.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MiuixTheme.colorScheme.onSurface
                                )
                            }
                            GlassIconButton(onClick = {
                                isEditMode = !isEditMode
                            }) {
                                Crossfade(
                                    targetState = if (isEditMode) MiuixIcons.Glass.Ok else MiuixIcons.Glass.Edit,
                                    animationSpec = GlassMotion.navContentFloat(),
                                    label = "overviewEditToggle"
                                ) { icon ->
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        tint = MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { padding ->
        val orderedCards = remember(filteredCards) {
            calculateWaterfallOrder(filteredCards)
        }
        
        LazyVerticalGrid(
            state = lazyGridState,
            // 横屏/平板：加宽的屏幕改用 4 列瀑布，卡片密度与竖屏 2 列视觉相当
            columns = if (isWideScreenLayout()) GridCells.Fixed(4) else GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            horizontalArrangement = Arrangement.spacedBy(KiSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(KiSpace.gutter),
            contentPadding = PaddingValues(
                top = LocalTopBarClearance.current + KiSpace.md,
                bottom = navBarBottomPadding + KiContentBottomGap,
                start = KiSpace.screen,
                end = KiSpace.screen,
            )
        ) {
            // 摘要条：一瞥看全四项总线指标，详细拆解仍由下方仪表卡承担。
            // 编辑模式下隐藏——此时用户关心的是卡片顺序，多一行只添乱。
            if (!isEditMode && orderedCards.isNotEmpty()) {
                item(key = "overview_status_strip", span = { GridItemSpan(maxLineSpan) }) {
                    OverviewStatusStrip(
                        runningSessions = unifiedRunningCount,
                        cpuUsage = cpuUsage,
                        memUsage = memUsage,
                        cpuTemperature = cpuTemperature,
                    )
                }
            }

            itemsIndexed(
                items = orderedCards,
                key = { _, card -> card.id },
                // WIDE 卡片整行铺满（竖屏 2 列=跨 2 列，横屏 4 列=跨 4 列，语义一致）
                span = { _, card ->
                    if (card.size == CardSize.WIDE) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                }
            ) { index, card ->
                CardItem(
                    modifier = Modifier.appListItemEntrance(index = index + 1),
                    card = card,
                    context = context,
                    isEditMode = isEditMode,
                    cpuUsage = cpuUsage,
                    cpuTemperature = cpuTemperature,
                    gpuUsage = gpuUsage,
                    memUsage = memUsage,
                    memTotalKb = memTotalKb,
                    cpuHistory = cpuHistory,
                    gpuHistory = gpuHistory,
                    memHistory = memHistory,
                    processList = processList,
                    runningSessions = runningSessions,
                    stoppedSessions = stoppedSessions,
                    sessions = sessions,
                    unifiedRunningCount = unifiedRunningCount,
                    unifiedStoppedCount = unifiedStoppedCount,
                    isComposeRuntime = isComposeRuntime,
                    isWakeLockEnabled = isWakeLockEnabled,
                    onSessionClick = onSessionClick,
                    onStopAllSessions = onStopAllSessions,
                    onNewTerminal = onNewTerminal,
                    onNewTerminalAndOpenConsole = onNewTerminalAndOpenConsole,
                    onExecuteScript = onExecuteScript,
                    selectedCardId = selectedCardId,
                    onCardSelected = { selectedCardId = it },
                    onShowCardSettings = { showCardSettings = true },
                    onUpdateCard = { updatedCard ->
                        cards = cards.map { if (it.id == updatedCard.id) updatedCard else it }
                    }
                )
            }
        }
    }
}

// ============================================================
// Tips & Agent Card (Migrated from Terminal List)
// ============================================================

/**
 * 卡片的展开 / 收起：高度走与玻璃底栏同一条弹簧，透明度走同一条 fade 曲线。
 * 收起比展开略早在新高度稳定下来，符合"内容抽走"而不是"先变淡再塌下去"的观感。
 */
private val tipCardExpand: EnterTransition = expandVertically(
    expandFrom = Alignment.Top,
    animationSpec = GlassMotion.navShowHide<IntSize>()
) + fadeIn(animationSpec = GlassMotion.fadeIn())

private val tipCardCollapse: ExitTransition = shrinkVertically(
    shrinkTowards = Alignment.Top,
    animationSpec = GlassMotion.navShowHide<IntSize>()
) + fadeOut(animationSpec = GlassMotion.fadeOut())

@Composable
private fun TipsAgentCard(
    card: OverviewCardConfig,
    isEditMode: Boolean,
    isWakeLockEnabled: Boolean,
    runningSessionsCount: Int,
    onExecuteScript: (String, String) -> Unit,
    onEditClick: () -> Unit,
    onNewTerminalAndOpenConsole: () -> Unit = {}
) {
    val context = LocalContext.current
    val aiTermuxEnabled = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        .getBoolean("ai_termux_enabled", true)
    val cardLayoutMode = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        .getInt("KEY_CARD_LAYOUT_MODE", 0)
    val useHorizontalLayout = cardLayoutMode == 1
    val prefs = context.getSharedPreferences("termux_prefs", Context.MODE_PRIVATE)
    var showWelcomeCard by remember { mutableStateOf(false) }
    var showKeepAliveWarning by remember { mutableStateOf(false) }
    var showLowCard by remember { mutableStateOf(false) }
    var isCollapsed by remember { mutableStateOf(
        prefs.getBoolean("tips_agent_collapsed", false)
    ) }

    val serviceStatus = remember(isWakeLockEnabled, runningSessionsCount) {
        determineServiceStatus(context, isWakeLockEnabled, runningSessionsCount)
    }

    var uptimeSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            val startTime = com.termux.app.TermuxService.serviceStartTimeMs
            uptimeSeconds = if (startTime > 0) {
                (android.os.SystemClock.elapsedRealtime() - startTime) / 1000L
            } else 0L
            delay(1000)
        }
    }

    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("terminal_welcome_shown", false)) {
            showWelcomeCard = true
        }
        if (ApiCompat.isAvailable(ApiCompat.Feature.KEEP_ALIVE_WARNING)) {
            if (!prefs.getBoolean("keep_alive_warning_dismissed", false)) {
                showKeepAliveWarning = true
            }
        }
        // 低版本设备一律显示提示卡（卡内部再区分"已强制启用"红色态与"老旧设备"橙色态），
        // 与 hasAnyRuntimeDisabled 同为"需要提醒用户"的入口条件。
        showLowCard = ApiCompat.hasAnyRuntimeDisabled() || ApiCompat.isLowAndroid
    }

    fun toggleCollapse() {
        isCollapsed = !isCollapsed
        prefs.edit().putBoolean("tips_agent_collapsed", isCollapsed).apply()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KiRadius.card)),
        cornerRadius = KiRadius.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surfaceContainer)
        ) {
            // ===== Top row: pill + uptime =====
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 药丸样式：展开时灰色+上箭头+"收起"；收缩时按状态着色
                val (pillColor, pillIcon, pillText) = if (!isCollapsed) {
                    Triple(
                        MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        Icons.Rounded.KeyboardArrowUp,
                        "收起"
                    )
                } else when {
                    serviceStatus == ServiceStatus.WAKE_LOCK_ACTIVE -> Triple(
                        kiStatusColor(KiStatus.Success), Icons.Rounded.Lock, "唤醒锁已开启"
                    )
                    serviceStatus == ServiceStatus.SERVICE_STOPPED -> Triple(
                        kiStatusColor(KiStatus.Danger), Icons.Rounded.ErrorOutline, "未运行"
                    )
                    serviceStatus == ServiceStatus.NORMAL || runningSessionsCount > 0 -> Triple(
                        kiStatusColor(KiStatus.Success), Icons.Rounded.CheckCircleOutline, stringResource(R.string.overview_running)
                    )
                    else -> Triple(
                        kiStatusColor(KiStatus.Warning), Icons.Rounded.Warning, "尚未启动"
                    )
                }

                // 药丸底色与内容色走玻璃导航那一套内容渐变曲线，和收起/展开同步过渡
                val pillBackground by animateColorAsState(
                    targetValue = pillColor.copy(alpha = 0.14f),
                    animationSpec = GlassMotion.navContent(),
                    label = "tipsAgentPillBackground"
                )
                val pillContentColor by animateColorAsState(
                    targetValue = pillColor,
                    animationSpec = GlassMotion.navContent(),
                    label = "tipsAgentPillContent"
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillBackground)
                        .appClickable(pressedScale = 0.99f) { toggleCollapse() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Crossfade(
                        targetState = pillIcon to pillText,
                        animationSpec = GlassMotion.navContentFloat(),
                        label = "tipsAgentPill"
                    ) { (icon, text) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = pillContentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pillContentColor
                            )
                        }
                    }
                }

                val uptimeText = formatUptime(uptimeSeconds)
                Text(
                    text = uptimeText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End
                )
            }

            // ===== Tips & Agent 主体（可整体收缩，但快捷入口始终保留）=====
            AnimatedVisibility(
                visible = !isCollapsed,
                enter = tipCardExpand,
                exit = tipCardCollapse
            ) {
                    // 标题栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.overview_card_tips),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (isEditMode) {
                            IconButton(onClick = onEditClick) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }

                    // 提示卡片区域（恢复横/竖版布局切换）
                    if (useHorizontalLayout) {
                        HorizontalTipsContent(
                            aiTermuxEnabled = aiTermuxEnabled,
                            showWelcomeCard = showWelcomeCard,
                            showKeepAliveWarning = showKeepAliveWarning,
                            showLowCard = showLowCard,
                            serviceStatus = serviceStatus,
                            onWelcomeClose = {
                                showWelcomeCard = false
                                prefs.edit().putBoolean("terminal_welcome_shown", true).apply()
                            },
                            onKeepAliveClose = {
                                showKeepAliveWarning = false
                                prefs.edit().putBoolean("keep_alive_warning_dismissed", true).apply()
                            }
                        )
                    } else {
                        VerticalTipsContent(
                            aiTermuxEnabled = aiTermuxEnabled,
                            showWelcomeCard = showWelcomeCard,
                            showKeepAliveWarning = showKeepAliveWarning,
                            showLowCard = showLowCard,
                            serviceStatus = serviceStatus,
                            onWelcomeClose = {
                                showWelcomeCard = false
                                prefs.edit().putBoolean("terminal_welcome_shown", true).apply()
                            },
                            onKeepAliveClose = {
                                showKeepAliveWarning = false
                                prefs.edit().putBoolean("keep_alive_warning_dismissed", true).apply()
                            }
                        )
                    }
            }

            // ===== 快捷入口（始终显示，不受收缩影响）=====
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.quick_entry),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))

            // ===== 快捷入口：一行 3 个，数据驱动自动换行，并优化卡片样式 =====
            // 统一使用主题主色调，随 Material You / 明暗模式自动变化
            val quickEntryAccent = MiuixTheme.colorScheme.primary
            val quickEntries = listOf(
                QuickEntryData(
                    icon = Icons.Rounded.Add,
                    iconColor = quickEntryAccent,
                    iconBgColor = quickEntryAccent.copy(alpha = 0.12f),
                    label = stringResource(R.string.action_new_session),
                    onClick = onNewTerminalAndOpenConsole
                ),
                QuickEntryData(
                    icon = Icons.Rounded.Monitor,
                    iconColor = quickEntryAccent,
                    iconBgColor = quickEntryAccent.copy(alpha = 0.12f),
                    label = stringResource(R.string.quick_entry_qemu),
                    onClick = {
                        val intent = Intent(context, com.termux.app.activities.QemuVmActivity::class.java)
                        context.startActivity(intent)
                    }
                ),
                QuickEntryData(
                    icon = Icons.Rounded.Archive,
                    iconColor = quickEntryAccent,
                    iconBgColor = quickEntryAccent.copy(alpha = 0.12f),
                    label = stringResource(R.string.quick_entry_pkg_manager),
                    onClick = {
                        val intent = Intent(context, com.termux.app.activities.PackageManagerActivity::class.java)
                        context.startActivity(intent)
                    }
                ),
                QuickEntryData(
                    icon = Icons.Rounded.Palette,
                    iconColor = quickEntryAccent,
                    iconBgColor = quickEntryAccent.copy(alpha = 0.12f),
                    label = stringResource(R.string.quick_entry_appearance),
                    onClick = {
                        if (IntegratedTools.requireEnabled(context, IntegratedTools.Tool.TERMUX_STYLING)) {
                            val intent = Intent(context, com.termux.app.activities.TermuxStylingActivity::class.java)
                            context.startActivity(intent)
                        }
                    }
                ),
                QuickEntryData(
                    icon = Icons.Rounded.Edit,
                    iconColor = quickEntryAccent,
                    iconBgColor = quickEntryAccent.copy(alpha = 0.12f),
                    label = stringResource(R.string.quick_entry_text_editor),
                    onClick = { val intent = Intent(context, com.termux.app.activities.TextEditorHomeActivity::class.java); context.startActivity(intent) }
                ),
                QuickEntryData(
                    icon = Icons.Rounded.AutoAwesome,
                    iconColor = quickEntryAccent,
                    iconBgColor = quickEntryAccent.copy(alpha = 0.12f),
                    label = stringResource(R.string.resources_center),
                    onClick = {
                        val intent = Intent(context, com.termux.app.activities.FeatureCenterActivity::class.java)
                        context.startActivity(intent)
                    }
                )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                quickEntries.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { entry ->
                            QuickEntryButton(
                                modifier = Modifier.weight(1f),
                                icon = entry.icon,
                                iconColor = entry.iconColor,
                                iconBgColor = entry.iconBgColor,
                                label = entry.label,
                                onClick = entry.onClick
                            )
                        }
                        // 末行不足 3 个时用空白占位，保证对齐
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private data class QuickEntryData(
    val icon: ImageVector,
    val iconColor: Color,
    val iconBgColor: Color,
    val label: String,
    val onClick: () -> Unit
)

@Composable
private fun QuickEntryButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconColor: Color,
    iconBgColor: Color,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(KiRadius.lg))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .appClickable(pressedScale = 0.965f, onClick = onClick)
            .height(88.dp)
            .padding(vertical = KiSpace.lg, horizontal = KiSpace.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(KiSpace.md, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(KiRadius.sm))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            fontSize = KiType.label,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatUptime(seconds: Long): String {
    if (seconds <= 0) return "已运行 0 分钟"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "已运行 ${h} 小时 ${m} 分钟" else "已运行 ${m} 分钟"
}

@Composable
fun HorizontalTipsContent(
    aiTermuxEnabled: Boolean,
    showWelcomeCard: Boolean,
    showKeepAliveWarning: Boolean,
    showLowCard: Boolean,
    serviceStatus: ServiceStatus,
    onWelcomeClose: () -> Unit,
    onKeepAliveClose: () -> Unit
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()

    LazyRow(
        state = rememberLazyListState(),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (aiTermuxEnabled) {
            item {
                AiTermuxEntryCard(horizontalMode = true)
            }
        }
        if (showWelcomeCard) {
            item {
                val welcomeGradient = if (isDark)
                    Brush.linearGradient(listOf(Color(0xFF1E40AF), Color(0xFF5B21B6)))
                else
                    Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED)))
                AnimatedVisibility(
                    visible = showWelcomeCard,
                    enter = tipCardExpand,
                    exit = tipCardCollapse
                ) {
                    OverviewHorizontalTipCard(
                        gradient = welcomeGradient,
                        icon = Icons.Rounded.Info,
                        iconTint = Color.White,
                        iconBackgroundColor = Color.Transparent,
                        iconStyle = HeroIconStyle.FROSTED_GLASS,
                        title = stringResource(R.string.terminal_welcome_title),
                        description = stringResource(R.string.terminal_welcome_message),
                        titleColor = Color.White,
                        descriptionColor = Color.White.copy(alpha = 0.72f),
                        onClose = onWelcomeClose
                    )
                }
            }
        }
        if (showKeepAliveWarning) {
            item {
                AnimatedVisibility(
                    visible = showKeepAliveWarning,
                    enter = tipCardExpand,
                    exit = tipCardCollapse
                ) {
                    OverviewHorizontalTipCard(
                        backgroundColor = if (isDark) Color(0xFF3D3514) else Color(0xFFFFF9C4),
                        icon = Icons.Rounded.Warning,
                        iconTint = Color.White,
                        iconBackgroundColor = Color.Transparent,
                        iconStyle = HeroIconStyle.GRADIENT,
                        iconGradientColors = listOf(Color(0xFFF59E0B), Color(0xFFFDD835)),
                        title = stringResource(R.string.keep_alive_warning_title),
                        description = stringResource(R.string.keep_alive_warning_message),
                        titleColor = if (isDark) Color.White else Color.Black,
                        descriptionColor = if (isDark) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.8f),
                        statusBadgeText = "需注意",
                        statusBadgeColor = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                        statusBadgeBackgroundColor = if (isDark) Color(0xFFFCD34D).copy(alpha = 0.14f) else Color(0xFFF59E0B).copy(alpha = 0.14f),
                        onClose = onKeepAliveClose,
                        closeButtonColor = if (isDark) Color(0xFFFCD34D).copy(alpha = 0.15f) else Color(0xFFB45309).copy(alpha = 0.15f),
                        closeButtonIconColor = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
                    )
                }
            }
        }
        if (showLowCard) {
            item {
                LowAndroidOverviewTipCard(context = context)
            }
        } else {
            item {
                ServiceStatusOverviewTipCard(status = serviceStatus)
            }
        }
    }
}

@Composable
private fun VerticalTipsContent(
    aiTermuxEnabled: Boolean,
    showWelcomeCard: Boolean,
    showKeepAliveWarning: Boolean,
    showLowCard: Boolean,
    serviceStatus: ServiceStatus,
    onWelcomeClose: () -> Unit,
    onKeepAliveClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (aiTermuxEnabled) {
            AiTermuxEntryCard(horizontalMode = false)
        }
        AnimatedVisibility(
            visible = showWelcomeCard,
            enter = tipCardExpand,
            exit = tipCardCollapse
        ) {
            WelcomeCard(
                text = stringResource(R.string.terminal_welcome_message),
                onClose = onWelcomeClose,
                horizontalMode = false
            )
        }
        AnimatedVisibility(
            visible = showKeepAliveWarning,
            enter = tipCardExpand,
            exit = tipCardCollapse
        ) {
            KeepAliveWarningCard(
                onClose = onKeepAliveClose,
                horizontalMode = false
            )
        }
        if (showLowCard) {
            LowAndroidWarningCard(horizontalMode = false)
        } else {
            ServiceStatusCard(
                status = serviceStatus,
                killedSessionName = null,
                horizontalMode = false
            )
        }
    }
}

@Composable
private fun ServiceStatusOverviewTipCard(status: ServiceStatus) {
    val isDark = isSystemInDarkTheme()

    val title = when (status) {
        ServiceStatus.NORMAL -> stringResource(R.string.service_status_normal)
        ServiceStatus.WAKE_LOCK_ACTIVE -> stringResource(R.string.service_status_wake_lock)
        ServiceStatus.SERVICE_STOPPED -> stringResource(R.string.service_status_stopped)
        ServiceStatus.MEMORY_WARNING -> stringResource(R.string.memory_warning_title)
        ServiceStatus.MEMORY_KILL -> stringResource(R.string.memory_kill_title)
        ServiceStatus.SESSION_KILLED -> stringResource(R.string.service_status_killed)
    }

    val description = when (status) {
        ServiceStatus.NORMAL -> stringResource(R.string.service_status_normal_desc)
        ServiceStatus.WAKE_LOCK_ACTIVE -> stringResource(R.string.service_status_wake_lock_desc)
        ServiceStatus.SERVICE_STOPPED -> stringResource(R.string.service_status_stopped_desc)
        ServiceStatus.MEMORY_WARNING -> stringResource(R.string.memory_warning_message)
        ServiceStatus.MEMORY_KILL -> stringResource(R.string.memory_kill_message)
        ServiceStatus.SESSION_KILLED -> stringResource(R.string.service_status_killed_desc, "unknown")
    }

    val (cardColor, iconColor, icon) = when (status) {
        ServiceStatus.NORMAL -> Triple(if (isDark) Color(0xFF1A3825) else Color(0xFFDFFAE4), Color(0xFF36D167), Icons.Rounded.CheckCircleOutline)
        ServiceStatus.WAKE_LOCK_ACTIVE -> Triple(if (isDark) Color(0xFF1A3825) else Color(0xFFDFFAE4), Color(0xFF36D167), Icons.Rounded.CheckCircleOutline)
        ServiceStatus.SERVICE_STOPPED -> Triple(if (isDark) Color(0xFF3B1414) else Color(0xFFFFEBEE), Color(0xFFFF5252), Icons.Rounded.ErrorOutline)
        ServiceStatus.MEMORY_WARNING -> Triple(if (isDark) Color(0xFF3D3514) else Color(0xFFFFF9C4), Color(0xFFFDD835), Icons.Rounded.Warning)
        ServiceStatus.MEMORY_KILL -> Triple(if (isDark) Color(0xFF3B1414) else Color(0xFFFFEBEE), Color(0xFFFF5252), Icons.Rounded.Warning)
        ServiceStatus.SESSION_KILLED -> Triple(if (isDark) Color(0xFF3B1414) else Color(0xFFFFEBEE), Color(0xFFFF5252), Icons.Rounded.Warning)
    }
    val iconGradColors = when (status) {
        ServiceStatus.NORMAL, ServiceStatus.WAKE_LOCK_ACTIVE -> listOf(Color(0xFF36D167), Color(0xFF22C55E))
        ServiceStatus.SERVICE_STOPPED, ServiceStatus.MEMORY_KILL, ServiceStatus.SESSION_KILLED -> listOf(Color(0xFFEF4444), Color(0xFFFF5252))
        ServiceStatus.MEMORY_WARNING -> listOf(Color(0xFFF59E0B), Color(0xFFFDD835))
    }
    val (badgeText, badgeColor) = when (status) {
        ServiceStatus.NORMAL, ServiceStatus.WAKE_LOCK_ACTIVE -> stringResource(R.string.overview_running) to Color(0xFF36D167)
        ServiceStatus.SERVICE_STOPPED -> "已停止" to Color(0xFFFF5252)
        ServiceStatus.MEMORY_WARNING -> "需注意" to Color(0xFFF59E0B)
        ServiceStatus.MEMORY_KILL -> "内存不足" to Color(0xFFFF5252)
        ServiceStatus.SESSION_KILLED -> "已终止" to Color(0xFFFF5252)
    }

    OverviewHorizontalTipCard(
        backgroundColor = cardColor,
        icon = icon,
        iconTint = Color.White,
        iconBackgroundColor = Color.Transparent,
        iconStyle = HeroIconStyle.GRADIENT,
        iconGradientColors = iconGradColors,
        title = title,
        description = description,
        titleColor = if (isDark) Color.White else Color.Black,
        descriptionColor = if (isDark) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.8f),
        statusBadgeText = badgeText,
        statusBadgeColor = badgeColor,
        statusBadgeBackgroundColor = badgeColor.copy(alpha = 0.14f)
    )
}
@Composable
private fun LowAndroidOverviewTipCard(context: Context) {
    val isDark = isSystemInDarkTheme()
    var forceEnabled by remember { mutableStateOf(ApiCompat.forceEnabledFeatures(context)) }
    val hasForce = forceEnabled.isNotEmpty()
    var showDisableDialog by remember { mutableStateOf(false) }

    val title = if (hasForce) {
        stringResource(R.string.low_android_force_enabled_title)
    } else {
        stringResource(R.string.low_android_warning_title)
    }
    val versionInfo = stringResource(
        R.string.low_android_version_info,
        ApiCompat.androidReleaseName,
        ApiCompat.sdkInt
    )
    val message = if (hasForce) {
        val list = forceEnabled.joinToString("、") { it.label }
        stringResource(R.string.low_android_force_enabled_desc,
            ApiCompat.androidReleaseName, ApiCompat.sdkInt, list)
    } else {
        stringResource(R.string.low_android_warning_message)
    }
    val briefDescription = "$versionInfo · $message"

    if (hasForce) {
        OverviewHorizontalTipCard(
            backgroundColor = if (isDark) Color(0xFF3B1414) else Color(0xFFFFEBEE),
            icon = Icons.Rounded.Warning,
            iconTint = Color.White,
            iconBackgroundColor = Color.Transparent,
            iconStyle = HeroIconStyle.GRADIENT,
            iconGradientColors = listOf(Color(0xFFEF4444), Color(0xFFFF5252)),
            title = title,
            description = briefDescription,
            titleColor = if (isDark) Color.White else Color.Black,
            descriptionColor = if (isDark) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.8f),
            statusBadgeText = stringResource(R.string.force_enable),
            statusBadgeColor = Color(0xFFFF5252),
            statusBadgeBackgroundColor = Color(0xFFFF5252).copy(alpha = 0.14f),
            actionButton = {
                Button(
                    onClick = { showDisableDialog = true },
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(50)),
                    colors = ButtonDefaults.buttonColors(
                        color = Color(0xFFFF5252)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.low_android_force_disable_button),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        )
    } else {
        val androidGradient = if (isDark)
            Brush.linearGradient(listOf(Color(0xFF9A3412), Color(0xFFB45309)))
        else
            Brush.linearGradient(listOf(Color(0xFFEA580C), Color(0xFFF59E0B)))
        OverviewHorizontalTipCard(
            gradient = androidGradient,
            icon = Icons.Rounded.Warning,
            iconTint = Color.White,
            iconBackgroundColor = Color.Transparent,
            iconStyle = HeroIconStyle.FROSTED_GLASS,
            title = title,
            description = briefDescription,
            titleColor = Color.White,
            descriptionColor = Color.White.copy(alpha = 0.72f)
        )
    }

    if (showDisableDialog) {
        OverlayDialog(
            show = true,
            onDismissRequest = { showDisableDialog = false },
            title = stringResource(R.string.low_android_force_disable_dialog_title),
            content = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.low_android_force_disable_dialog_message),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 21.sp,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            text = stringResource(R.string.low_android_force_disable_cancel),
                            onClick = { showDisableDialog = false },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(20.dp))
                        TextButton(
                            text = stringResource(R.string.low_android_force_disable_confirm),
                            onClick = {
                                ApiCompat.clearAllForceEnabled(context)
                                forceEnabled = ApiCompat.forceEnabledFeatures(context)
                                showDisableDialog = false
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary()
                        )
                    }
                }
            }
        )
    }
}
@Composable
fun OverviewHorizontalTipCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.Transparent,
    gradient: Brush? = null,
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    iconTint: Color = Color.White,
    iconBackgroundColor: Color,
    iconStyle: HeroIconStyle = HeroIconStyle.SOLID,
    iconGradientColors: List<Color>? = null,
    title: String,
    description: String,
    titleColor: Color = Color.White,
    descriptionColor: Color = Color.White.copy(alpha = 0.85f),
    statusBadgeText: String? = null,
    statusBadgeColor: Color = Color.White,
    statusBadgeBackgroundColor: Color = Color.White.copy(alpha = 0.2f),
    onClose: (() -> Unit)? = null,
    closeButtonColor: Color = Color.White.copy(alpha = 0.15f),
    closeButtonIconColor: Color = Color.White.copy(alpha = 0.85f),
    actionButton: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val cardModifier = if (onClick != null) {
        Modifier.clickable { onClick() }
    } else {
        Modifier
    }

    Card(
        modifier = modifier
            .width(340.dp)
            .height(140.dp)
            .then(cardModifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(KiRadius.card))
                .background(brush = gradient ?: Brush.verticalGradient(listOf(backgroundColor, backgroundColor)))
        ) {
            if (onClose != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(closeButtonColor)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = closeButtonIconColor
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .then(
                            when (iconStyle) {
                                HeroIconStyle.SOLID -> Modifier.background(iconBackgroundColor)
                                HeroIconStyle.FROSTED_GLASS -> Modifier.background(Color.White.copy(alpha = 0.2f))
                                HeroIconStyle.GRADIENT -> Modifier.background(
                                    Brush.linearGradient(
                                        iconGradientColors ?: listOf(iconBackgroundColor, iconBackgroundColor)
                                    )
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        icon != null -> Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(26.dp)
                        )
                        iconPainter != null -> Icon(
                            painter = iconPainter,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                            )
                        if (statusBadgeText != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(statusBadgeBackgroundColor)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(statusBadgeColor)
                                )
                                Text(
                                    text = statusBadgeText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = statusBadgeColor
                                )
                            }
                        }
                    }
                    Text(
                        text = description,
                        fontSize = KiType.label,
                        fontWeight = FontWeight.Medium,
                        color = descriptionColor,
                        lineHeight = 19.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                        )
                    if (actionButton != null) {
                        actionButton()
                    }
                }
            }
        }
    }
}
// ============================================================
// Service Status Helper
// ============================================================

private fun determineServiceStatus(
    context: Context,
    isWakeLockEnabled: Boolean,
    runningSessionsCount: Int
): ServiceStatus {
    val prefs = context.getSharedPreferences("termux_prefs", Context.MODE_PRIVATE)
    
    val memoryWarningActive = prefs.getBoolean("memory_warning_active", false)
    val memoryKillActive = prefs.getBoolean("memory_kill_active", false)
    
    return when {
        memoryKillActive -> ServiceStatus.MEMORY_KILL
        memoryWarningActive -> ServiceStatus.MEMORY_WARNING
        isWakeLockEnabled -> ServiceStatus.WAKE_LOCK_ACTIVE
        runningSessionsCount > 0 -> ServiceStatus.NORMAL
        else -> ServiceStatus.SERVICE_STOPPED
    }
}

// ============================================================
// Unified Card Container (Wide / Square)
// ============================================================

/**
 * 主页摘要条：把「一眼要看」的四项总线指标并成一行。
 *
 * 详细拆解仍由下方仪表卡承担——这里只回答「现在整体什么状况」，
 * 不重复卡片的进度条与趋势。数值固定宽度排版，每秒刷新时行宽不跳。
 */
@Composable
private fun OverviewStatusStrip(
    runningSessions: Int,
    cpuUsage: Float,
    memUsage: Float,
    cpuTemperature: Float,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KiRadius.md))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .padding(horizontal = KiSpace.lg, vertical = KiSpace.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StripCell(
            label = stringResource(R.string.overview_card_sessions),
            value = runningSessions.toString(),
            unit = "",
            color = kiStatusColor(KiStatus.Success),
            modifier = Modifier.weight(1f),
        )
        StripCell(
            label = stringResource(R.string.overview_cpu_label),
            value = cpuUsage.toInt().toString(),
            unit = "%",
            color = getUsageColor(cpuUsage, getCpuMaxCapacity()),
            modifier = Modifier.weight(1f),
        )
        StripCell(
            label = stringResource(R.string.overview_card_memory),
            value = memUsage.toInt().toString(),
            unit = "%",
            color = getUsageColor(memUsage),
            modifier = Modifier.weight(1f),
        )
        StripCell(
            label = stringResource(R.string.overview_strip_temperature),
            value = if (cpuTemperature > 0f) cpuTemperature.toInt().toString() else "--",
            unit = if (cpuTemperature > 0f) "°C" else "",
            color = when {
                cpuTemperature <= 0f -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                cpuTemperature < 45f -> kiStatusColor(KiStatus.Success)
                cpuTemperature < 60f -> kiStatusColor(KiStatus.Warning)
                else -> kiStatusColor(KiStatus.Danger)
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StripCell(
    label: String,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(start = KiSpace.xs)) {
        Text(
            text = label,
            fontSize = KiType.micro,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(KiSpace.xxs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontSize = KiType.title,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    fontSize = KiType.micro,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 1.dp, bottom = 2.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun OverviewCardContainer(
    card: OverviewCardConfig,
    onEditClick: () -> Unit,
    isEditMode: Boolean = false,
    backgroundColor: Color? = null,
    onClick: (() -> Unit)? = null,
    clickEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val isWide = card.size == CardSize.WIDE
    val surfaceColor = backgroundColor ?: MiuixTheme.colorScheme.surfaceContainer
    val clickModifier = if (onClick != null && clickEnabled && !isEditMode) {
        Modifier.appClickable(onClick = onClick)
    } else {
        Modifier
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isWide) Modifier.height(KiWideCardHeight) else Modifier.aspectRatio(1f))
            .clip(RoundedCornerShape(KiRadius.card))
            .then(clickModifier),
        cornerRadius = KiRadius.card,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(surfaceColor)
                    .padding(KiSpace.screen),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                content()
            }
            OverviewEditHandle(
                visible = isEditMode,
                onClick = onEditClick,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            )
        }
    }
}

/**
 * 卡片右上角的编辑把手。
 *
 * 单独成一个 composable：miuix Card 的内容是 ColumnScope，在这里面直接调 AnimatedVisibility
 * 会解析到 Row/Column 那版重载、拿不到Box 的对齐，分层开了就没有那个隐式接收者。
 */
@Composable
private fun OverviewEditHandle(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = GlassMotion.fadeIn()) +
            scaleIn(animationSpec = GlassMotion.scaleIn<Float>()),
        exit = fadeOut(animationSpec = GlassMotion.fadeOut()) +
            scaleOut(animationSpec = GlassMotion.scaleOut<Float>())
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun CardIconBox(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 22.dp
) {
    KiTintBox(
        color = tint,
        modifier = modifier,
        shape = RoundedCornerShape(KiRadius.inner),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = tint
        )
    }
}

@Composable
private fun CardStatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = KiTintAlpha))
            .padding(horizontal = KiSpace.md, vertical = KiSpace.xs)
    ) {
        Text(
            text = text,
            fontSize = KiType.micro,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            color = color
        )
    }
}

@Composable
private fun CardProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.11f))
            .height(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

// Sessions Card
// ============================================================
@Composable
private fun SessionsCard(
    card: OverviewCardConfig,
    runningCount: Int,
    stoppedCount: Int,
    sessions: List<TermuxSession>,
    isComposeRuntime: Boolean,
    onSessionClick: (TermuxSession) -> Unit,
    isEditMode: Boolean,
    onEditClick: () -> Unit
) {
    val runningColor = kiStatusColor(KiStatus.Success)
    val stoppedColor = kiStatusColor(KiStatus.Danger)
    OverviewCardContainer(
        card = card,
        onEditClick = onEditClick,
        isEditMode = isEditMode
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    KiEyebrow(text = stringResource(R.string.overview_card_sessions))
                    Spacer(modifier = Modifier.height(KiSpace.xs))
                    Row(verticalAlignment = Alignment.Bottom) {
                        KiMetric(text = runningCount.toString())
                        Text(
                            text = stringResource(R.string.overview_running),
                            fontSize = KiType.label,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = KiSpace.xs, bottom = 5.dp)
                        )
                    }
                }
                CardIconBox(
                    icon = Icons.Rounded.Memory,
                    tint = runningColor,
                    modifier = Modifier.size(40.dp),
                    iconSize = 22.dp
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(KiRadius.inner))
                        .background(runningColor.copy(alpha = 0.08f))
                        .clickable(enabled = !isEditMode && !isComposeRuntime && sessions.isNotEmpty()) {
                            val running = sessions.filter { it.getTerminalSession().isRunning }
                            if (running.isNotEmpty()) onSessionClick(running.first())
                        }
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        KiMetric(
                            text = runningCount.toString(),
                            size = KiType.readout,
                            color = runningColor
                        )
                        Text(
                            text = stringResource(R.string.overview_running),
                            fontSize = KiType.eyebrow,
                            fontWeight = FontWeight.Medium,
                            color = runningColor.copy(alpha = 0.85f)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(KiRadius.inner))
                        .background(stoppedColor.copy(alpha = 0.08f))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        KiMetric(
                            text = stoppedCount.toString(),
                            size = KiType.readout,
                            color = stoppedColor
                        )
                        Text(
                            text = stringResource(R.string.overview_stopped),
                            fontSize = KiType.eyebrow,
                            fontWeight = FontWeight.Medium,
                            color = stoppedColor.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}


// ============================================================
// CPU Monitor Card
// ============================================================
@Composable
private fun CpuMonitorCard(
    card: OverviewCardConfig,
    usage: Float,
    temperature: Float,
    history: List<Float>,
    isEditMode: Boolean,
    onEditClick: () -> Unit
) {
    val cpuMaxCapacity = remember { getCpuMaxCapacity() }
    val ratio = if (cpuMaxCapacity > 0f) usage / cpuMaxCapacity else usage / 100f
    val color = getUsageColor(usage, cpuMaxCapacity)
    val loadLabel = when {
        ratio < 0.3f -> stringResource(R.string.overview_load_low)
        ratio < 0.7f -> stringResource(R.string.overview_load_medium)
        else -> stringResource(R.string.overview_load_high)
    }

    OverviewCardContainer(
            card = card,
            onEditClick = onEditClick,
            isEditMode = isEditMode
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    KiEyebrow(text = stringResource(R.string.overview_cpu_label))
                    Spacer(modifier = Modifier.height(KiSpace.xs))
                    KiMetric(text = "${usage.toInt()}%")
                }
                CardIconBox(
                    icon = Icons.Rounded.Monitor,
                    tint = color,
                    modifier = Modifier.size(40.dp),
                    iconSize = 22.dp
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.overview_load),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Text(
                        text = loadLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                CardProgressBar(
                    progress = ratio,
                    color = color,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}


// ============================================================
// GPU Monitor Card
// ============================================================
@Composable
private fun GpuMonitorCard(
    card: OverviewCardConfig,
    usage: Float,
    history: List<Float>,
    isEditMode: Boolean,
    onEditClick: () -> Unit
) {
    val isGpuAvailable = usage >= 0f
    val hasHistoricalData = MonitorHistory.hasGpuHistory()
    val peakUsage = MonitorHistory.getGpuPeak()
    val color = if (isGpuAvailable) getUsageColor(usage)
                  else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
    val gpuColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val displayColor = if (isGpuAvailable) color else gpuColor
    val ratio = if (isGpuAvailable) usage / 100f else 0f
    val loadLabel = if (isGpuAvailable) {
        when {
            ratio < 0.3f -> stringResource(R.string.overview_load_low)
            ratio < 0.7f -> stringResource(R.string.overview_load_medium)
            else -> stringResource(R.string.overview_load_high)
        }
    } else null

    OverviewCardContainer(
            card = card,
            onEditClick = onEditClick,
            isEditMode = isEditMode
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    KiEyebrow(text = stringResource(R.string.overview_gpu_label))
                    Spacer(modifier = Modifier.height(KiSpace.xs))
                    KiMetric(
                        text = if (isGpuAvailable) "${usage.toInt()}%"
                               else if (hasHistoricalData) "${peakUsage.toInt()}%"
                               else "N/A",
                        color = if (isGpuAvailable || hasHistoricalData)
                                    MiuixTheme.colorScheme.onSurface
                                else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f)
                    )
                }
                CardIconBox(
                    icon = Icons.Rounded.Speed,
                    tint = displayColor,
                    modifier = Modifier.size(40.dp),
                    iconSize = 22.dp
                )
            }

            Column {
                if (isGpuAvailable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.overview_load),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Text(
                            text = loadLabel ?: "",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    CardProgressBar(
                        progress = ratio,
                        color = displayColor,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (hasHistoricalData) {
                    Text(
                        text = stringResource(R.string.overview_gpu_peak_hint),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CardProgressBar(
                        progress = peakUsage / 100f,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = stringResource(R.string.overview_no_gpu_data),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}


// ============================================================
// Memory Monitor Card
// ============================================================
@Composable
fun MemoryMonitorCard(
    card: OverviewCardConfig,
    usage: Float,
    totalKb: Long,
    history: List<Float>,
    isEditMode: Boolean,
    onEditClick: () -> Unit
) {
    val color = getUsageColor(usage)
    val ratio = usage / 100f
    val totalGb = totalKb / (1024.0 * 1024.0)
    val usedGb = totalGb * (usage / 100.0)
    val memText = String.format("%.1f GB", usedGb)

    OverviewCardContainer(
            card = card,
            onEditClick = onEditClick,
            isEditMode = isEditMode
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    KiEyebrow(text = stringResource(R.string.overview_card_memory))
                    Spacer(modifier = Modifier.height(KiSpace.xs))
                    KiMetric(text = memText)
                }
                CardIconBox(
                    icon = Icons.Rounded.Memory,
                    tint = color,
                    modifier = Modifier.size(40.dp),
                    iconSize = 22.dp
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.overview_memory_used, "${usage.toInt()}%"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                CardProgressBar(
                    progress = ratio,
                    color = color,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}


// ============================================================
// Usage Chart Component
// ============================================================

@Composable
private fun UsageChart(
    data: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    maxValue: Float = 0f
) {
    Canvas(
        modifier = Modifier.fillMaxWidth().height(40.dp).then(modifier)
    ) {
        if (data.isEmpty()) {
            drawRect(
                color = color.copy(alpha = 0.1f),
                size = size
            )
            return@Canvas
        }
        
        val stepX = size.width / (MAX_CHART_POINTS - 1).coerceAtLeast(1)
        val maxY = when {
            maxValue > 0f -> maxValue
            else -> maxOf(100f, data.maxOrNull() ?: 100f)
        }
        val barWidth = size.height / maxY
        
        // Draw gradient background fill
        val path = Path()
        val fillPath = Path()
        
        val dataToDraw = if (data.size < MAX_CHART_POINTS) {
            List(MAX_CHART_POINTS - data.size) { 0f } + data
        } else {
            data.takeLast(MAX_CHART_POINTS)
        }
        
        for ((index, value) in dataToDraw.withIndex()) {
            val x = index * stepX
            val y = size.height - (value.coerceIn(0f, maxY) * barWidth)
            
            if (index == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        
        // Draw gradient fill
        if (dataToDraw.isNotEmpty()) {
            val lastX = (dataToDraw.size - 1) * stepX
            fillPath.lineTo(lastX, size.height)
            fillPath.close()
            
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = 0.3f),
                        color.copy(alpha = 0.05f)
                    )
                )
            )
        }
        
        // Draw line
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2f),
            alpha = 0.9f
        )
        
        // Draw last point highlight
        if (dataToDraw.isNotEmpty()) {
            val lastIndex = dataToDraw.size - 1
            val lastValue = dataToDraw[lastIndex]
            val lastX = lastIndex * stepX
            val lastY = size.height - (lastValue.coerceIn(0f, maxY) * barWidth)
            
            drawCircle(
                color = color,
                radius = 3f,
                center = Offset(lastX, lastY)
            )
        }
    }
}

private const val MAX_CHART_POINTS = 30

// ============================================================
// Process List Card
// ============================================================
@Composable
fun ProcessListCard(
    card: OverviewCardConfig,
    processes: List<ProcessInfo>,
    isEditMode: Boolean,
    onEditClick: () -> Unit
) {
    val context = LocalContext.current
    val frozenCount = processes.count { it.isFrozen }
    val runningCount = processes.count { it.isRunning }
    val backgroundCount = processes.count { it.isBackgroundRunning && !it.isFrozen }
    val sleepingCount = processes.count { it.isSleeping && !it.isBackgroundRunning && !it.isFrozen }
    val activeProcesses = processes.filter { !it.isFrozen }
    val frozenProcesses = processes.filter { it.isFrozen }
    val processColor = MiuixTheme.colorScheme.primary

    OverviewCardContainer(
            card = card,
            onEditClick = onEditClick,
            isEditMode = isEditMode,
            onClick = {
                val intent = android.content.Intent(context, com.termux.app.activities.ProcessListActivity::class.java)
                context.startActivity(intent)
            }
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.overview_card_processes).uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${processes.size} ${stringResource(R.string.overview_processes)}",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                }
                CardIconBox(
                    icon = Icons.AutoMirrored.Rounded.List,
                    tint = processColor,
                    modifier = Modifier.size(40.dp),
                    iconSize = 22.dp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (runningCount > 0) CardStatusBadge(text = "${stringResource(R.string.overview_running)} $runningCount", color = MiuixTheme.colorScheme.primary)
                if (backgroundCount > 0) CardStatusBadge(text = "${stringResource(R.string.overview_background)} $backgroundCount", color = MiuixTheme.colorScheme.secondary)
                if (sleepingCount > 0) CardStatusBadge(text = "${stringResource(R.string.overview_sleeping)} $sleepingCount", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                if (frozenCount > 0) CardStatusBadge(text = stringResource(R.string.overview_frozen_count, frozenCount), color = MiuixTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(8.dp))

            ProcessListContent(
                modifier = Modifier.weight(1f),
                activeProcesses = activeProcesses,
                frozenProcesses = frozenProcesses
            )
        }
    }
}

@Composable
private fun ProcessListContent(
    modifier: Modifier = Modifier,
    activeProcesses: List<ProcessInfo>,
    frozenProcesses: List<ProcessInfo>,
    compact: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        if (activeProcesses.isEmpty() && frozenProcesses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.overview_no_processes),
                    fontSize = KiType.label,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                if (!compact) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.overview_process_name),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f)
                        )

                        Text(
                            text = stringResource(R.string.overview_process_cpu),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.width(36.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Right
                        )
                        Text(
                            text = stringResource(R.string.overview_process_mem),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.width(48.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Right
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.12f)
                    )
                }

                activeProcesses.forEach { process ->
                    ProcessItemRow(process = process, compact = compact)
                }

                if (!compact && frozenProcesses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MiuixTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.overview_frozen_processes),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MiuixTheme.colorScheme.error.copy(alpha = 0.25f)
                    )
                    frozenProcesses.forEach { process ->
                        ProcessItemRow(process = process, compact = compact)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProcessItemRow(process: ProcessInfo, compact: Boolean = false) {
    val stateColor = when {
        process.isFrozen -> MiuixTheme.colorScheme.error
        process.isRunning -> MiuixTheme.colorScheme.primary
        process.isBackgroundRunning -> MiuixTheme.colorScheme.secondary
        process.isSleeping -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val memFormatted = when {
        process.memRssKb >= 1024 * 1024 -> String.format("%.1fG", process.memRssKb / (1024.0 * 1024.0))
        process.memRssKb >= 1024 -> String.format("%.0fM", process.memRssKb / 1024.0)
        else -> "${process.memRssKb}K"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = process.name,
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                color = when {
                    process.isFrozen -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                    process.isTermuxRelated -> MiuixTheme.colorScheme.primary
                    else -> MiuixTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(stateColor.copy(alpha = 0.14f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = process.stateLabel,
                    fontSize = if (compact) 8.sp else 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = stateColor
                )
            }
        }
        if (compact) {
            Text(
                text = if (process.isFrozen) "—" else "${process.cpuPercent.toInt()}%",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (process.isFrozen)
                    MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f)
                else
                    getUsageColor(process.cpuPercent.coerceIn(0f, 100f))
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (process.isFrozen) "—" else "${process.cpuPercent.toInt()}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (process.isFrozen)
                        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f)
                    else
                        getUsageColor(process.cpuPercent.coerceIn(0f, 100f)),
                    modifier = Modifier.width(36.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Right
                )
                Text(
                    text = if (process.isFrozen) "—" else memFormatted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (process.isFrozen)
                        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f)
                    else
                        getUsageColor(process.memPercent.coerceIn(0f, 100f)),
                    modifier = Modifier.width(48.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Right
                )
            }
        }
    }
}



@Composable
private fun ProcessItemRow(process: ProcessInfo) {
    val stateColor = when {
        process.isFrozen -> MiuixTheme.colorScheme.error
        process.isRunning -> MiuixTheme.colorScheme.primary
        process.isBackgroundRunning -> MiuixTheme.colorScheme.secondary
        process.isSleeping -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val memFormatted = when {
        process.memRssKb >= 1024 * 1024 -> String.format("%.1fG", process.memRssKb / (1024.0 * 1024.0))
        process.memRssKb >= 1024 -> String.format("%.0fM", process.memRssKb / 1024.0)
        else -> "${process.memRssKb}K"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = process.name,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = when {
                process.isFrozen -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                process.isTermuxRelated -> MiuixTheme.colorScheme.primary
                else -> MiuixTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = process.stateLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = stateColor,
            modifier = Modifier
                .width(48.dp)
                .clip(RoundedCornerShape(50))
                .background(stateColor.copy(alpha = 0.12f))
                .padding(vertical = 2.dp),
            textAlign = TextAlign.Center
        )
        Text(
            text = if (process.isFrozen) "—" else "${process.cpuPercent.toInt()}%",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (process.isFrozen) MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f)
                    else getUsageColor(process.cpuPercent.coerceIn(0f, 100f)),
            modifier = Modifier.width(36.dp),
            textAlign = TextAlign.End
        )
        Text(
            text = if (process.isFrozen) "—" else memFormatted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(48.dp),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ProcessItemRowCompact(process: ProcessInfo) {
    val stateColor = when {
        process.isFrozen -> MiuixTheme.colorScheme.error
        process.isRunning -> MiuixTheme.colorScheme.primary
        process.isBackgroundRunning -> MiuixTheme.colorScheme.secondary
        process.isSleeping -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = process.name,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = process.stateLabel,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = stateColor,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(stateColor.copy(alpha = 0.12f))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        )
        Text(
            text = if (process.isFrozen) "—" else "${process.cpuPercent.toInt()}%",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (process.isFrozen) MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f)
                    else getUsageColor(process.cpuPercent.coerceIn(0f, 100f)),
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}


// ============================================================
// Stop All Card
// ============================================================
@Composable
fun StopAllCard(
    card: OverviewCardConfig,
    sessionCount: Int,
    isEditMode: Boolean,
    onStopAll: () -> Unit,
    onEditClick: () -> Unit
) {
    var showConfirmDialog by remember { mutableStateOf(false) }
    val accentColor = if (sessionCount > 0) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary
    val isWide = card.size == CardSize.WIDE

    OverviewCardContainer(
        card = card,
        onEditClick = onEditClick,
        isEditMode = isEditMode,
        onClick = { if (sessionCount > 0) showConfirmDialog = true }
    ) {
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CardIconBox(
                    icon = Icons.Rounded.Stop,
                    tint = accentColor,
                    modifier = Modifier.size(48.dp),
                    iconSize = 26.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overview_card_stop_all),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.overview_stop_all_subtitle, sessionCount),
                        fontSize = KiType.label,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CardStatusBadge(
                        text = if (sessionCount > 0) "$sessionCount ${stringResource(R.string.overview_active)}" else stringResource(R.string.overview_no_sessions),
                        color = accentColor
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CardIconBox(
                    icon = Icons.Rounded.Stop,
                    tint = accentColor,
                    modifier = Modifier.size(52.dp),
                    iconSize = 28.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.overview_card_stop_all),
                    fontSize = KiType.title,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                CardStatusBadge(
                    text = if (sessionCount > 0) stringResource(R.string.overview_active) else stringResource(R.string.overview_no_sessions),
                    color = accentColor
                )
                if (sessionCount > 0) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "×$sessionCount",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentColor.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }

    if (showConfirmDialog) {
        OverlayDialog(
            show = showConfirmDialog,
            onDismissRequest = { showConfirmDialog = false },
            title = stringResource(R.string.overview_card_stop_all),
            content = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.overview_stop_all_confirm),
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(
                            text = stringResource(R.string.cancel),
                            onClick = { showConfirmDialog = false },
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            text = stringResource(R.string.ok),
                            onClick = {
                                showConfirmDialog = false
                                onStopAll()
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        )
    }
}




// ============================================================
// Helper Functions
// ============================================================

@Composable
fun getUsageColor(usage: Float, maxValue: Float = 100f): Color {
    val ratio = if (maxValue > 0f) usage / maxValue else usage / 100f
    return when {
        ratio < 0.5f -> MiuixTheme.colorScheme.primary
        ratio < 0.8f -> MiuixTheme.colorScheme.secondary
        else -> MiuixTheme.colorScheme.error
    }
}

fun getCpuMaxCapacity(): Float {
    return Runtime.getRuntime().availableProcessors() * 100f
}

/**
 * 公告板卡片：显示仓库 NOTICE.md 的简略内容，点击进入公告页。
 */
@Composable
private fun NoticeBoardCard(
    card: OverviewCardConfig,
    isEditMode: Boolean,
    onEditClick: () -> Unit
) {
    val context = LocalContext.current
    val noticeState by NoticeBoardRepository.state.collectAsState()
    LaunchedEffect(Unit) { NoticeBoardRepository.refreshIfNeeded() }
    val accentColor = MiuixTheme.colorScheme.primary
    val isWide = card.size == CardSize.WIDE

    OverviewCardContainer(
        card = card,
        onEditClick = onEditClick,
        isEditMode = isEditMode,
        onClick = {
            context.startActivity(
                Intent(context, com.termux.app.activities.NoticeBoardActivity::class.java)
            )
        }
    ) {
        val cachedBrief = remember(noticeState) {
            (noticeState as? NoticeBoardState.Ready)?.let { NoticeBoardRepository.brief(it.content, 60) }
        }
        val briefText = cachedBrief ?: when (noticeState) {
            NoticeBoardState.Loading -> stringResource(R.string.notice_board_loading)
            NoticeBoardState.Failed -> stringResource(R.string.notice_board_failed)
            else -> stringResource(R.string.notice_board_empty)
        }
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CardIconBox(
                    icon = Icons.Rounded.Campaign,
                    tint = accentColor,
                    modifier = Modifier.size(48.dp),
                    iconSize = 26.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.notice_board_title),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = briefText,
                        fontSize = KiType.label,
                        lineHeight = 17.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CardStatusBadge(
                        text = stringResource(R.string.notice_board_hint),
                        color = accentColor
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CardIconBox(
                    icon = Icons.Rounded.Campaign,
                    tint = accentColor,
                    modifier = Modifier.size(52.dp),
                    iconSize = 28.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.notice_board_title),
                    fontSize = KiType.title,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = briefText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                CardStatusBadge(
                    text = stringResource(R.string.notice_board_hint),
                    color = accentColor
                )
            }
        }
    }
}

fun getCardTypeName(type: OverviewCardType): String {
    return when (type) {
        OverviewCardType.TIPS_AGENT -> "Tips & Agent"
        OverviewCardType.SESSIONS -> "Sessions"
        OverviewCardType.CPU_MONITOR -> "CPU Monitor"
        OverviewCardType.GPU_MONITOR -> "GPU Monitor"
        OverviewCardType.MEMORY_MONITOR -> "Memory Monitor"
        OverviewCardType.PROCESS_LIST -> "Process List"
        OverviewCardType.STOP_ALL -> "Stop All"
        OverviewCardType.RESOURCE_ACTION -> "Resource Action"
        OverviewCardType.NOTICE_BOARD -> "Notice Board"
    }
}

fun getCardIcon(type: OverviewCardType): ImageVector {
    return when (type) {
        OverviewCardType.TIPS_AGENT -> Icons.Rounded.Info
        OverviewCardType.SESSIONS -> Icons.Rounded.Memory
        OverviewCardType.CPU_MONITOR -> Icons.Rounded.Monitor
        OverviewCardType.GPU_MONITOR -> Icons.Rounded.Speed
        OverviewCardType.MEMORY_MONITOR -> Icons.Rounded.Memory
        OverviewCardType.PROCESS_LIST -> Icons.AutoMirrored.Rounded.List
        OverviewCardType.STOP_ALL -> Icons.Rounded.Stop
        OverviewCardType.RESOURCE_ACTION -> Icons.Rounded.PlayArrow
        OverviewCardType.NOTICE_BOARD -> Icons.Rounded.Campaign
    }
}

// ============================================================
// System Stats Readers
// ============================================================

private data class CpuStats(
    val idle: Long,
    val total: Long
)

private object CpuMonitor {
    private var lastStats: CpuStats? = null
    private var initialized = false
    
    @Synchronized
    fun getCpuUsage(): Float {
        val current = readProcStat() ?: return 0f
        
        if (!initialized) {
            lastStats = current
            initialized = true
            return 0f // First reading, need second sample
        }
        
        val last = lastStats ?: return 0f
        
        // Check if stats changed
        if (current.total == last.total) {
            return 0f // No change
        }
        
        val totalDelta = current.total - last.total
        val idleDelta = current.idle - last.idle
        
        lastStats = current
        
        return if (totalDelta > 0) {
            val usage = ((totalDelta - idleDelta).toFloat() / totalDelta) * 100
            usage.coerceIn(0f, 100f)
        } else {
            0f
        }
    }
    
    @Synchronized
    fun reset() {
        lastStats = null
        initialized = false
    }
}

private fun readProcStat(): CpuStats? {
    return try {
        val statFile = java.io.File("/proc/stat")
        if (statFile.canRead()) {
            var result: CpuStats? = null
            statFile.forEachLine { line ->
                if (result == null && line.startsWith("cpu ")) {
                    val parts = line.trim().split("\\s+".toRegex())
                    if (parts.size >= 5) {
                        val idle = parts[4].toLongOrNull() ?: 0L
                        val total = parts.drop(1).sumOf { it.toLongOrNull() ?: 0L }
                        result = CpuStats(idle, total)
                    }
                }
            }
            result
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }
}

fun readCpuUsage(sessionPids: Set<Int> = emptySet()): Float {
    return try {
        val numCores = Runtime.getRuntime().availableProcessors()
        val process = Runtime.getRuntime().exec(arrayOf("ps", "-A", "-o", "PID,NAME,%CPU"))
        val reader = process.inputStream.bufferedReader()
        val lines = reader.readLines()
        reader.close()
        process.waitFor()
        
        var totalCpu = 0f
        for (line in lines.drop(1)) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split("\\s+".toRegex())
            if (parts.size >= 3) {
                val pid = parts[0].toIntOrNull() ?: continue
                val name = parts[1]
                val cpuStr = parts[2]
                val cpu = cpuStr.toFloatOrNull() ?: 0f
                if (isTermuxProcess(name, pid, sessionPids)) {
                    totalCpu += cpu
                }
            }
        }
        totalCpu.coerceIn(0f, numCores * 100f)
    } catch (e: Exception) {
        0f
    }
}

private fun isTermuxProcess(name: String, pid: Int, sessionPids: Set<Int>): Boolean {
    if (sessionPids.contains(pid)) return true
    return name.contains("termux", ignoreCase = true) ||
        name.contains("com.termux", ignoreCase = true) ||
        name.contains("bash", ignoreCase = true) ||
        name.contains("mosh", ignoreCase = true) ||
        name.contains("qemu", ignoreCase = true) ||
        name.contains("proot", ignoreCase = true) ||
        name.contains("ssh", ignoreCase = true) ||
        name.contains("vnc", ignoreCase = true) ||
        name.contains("tmux", ignoreCase = true) ||
        name.contains("ps", ignoreCase = true)
}

// GPU detection using GraphicsStatsManager (API 24+) via reflection
fun readGpuUsageFromStats(context: Context): Float {
    return try {
        val gpuStats = getGpuStatsFromManager(context)
        if (gpuStats != null) {
            return gpuStats
        }
        -1f
    } catch (e: Exception) {
        -1f
    }
}

private fun getGpuStatsFromManager(context: Context): Float? {
    return try {
        // Use reflection to access GraphicsStatsManager
        val service = context.getSystemService("graphicsstats")
        if (service == null) return null
        
        val myPid = Process.myPid()
        
        // Try to get frame stats using reflection
        try {
            val getFrameStatsMethod = service.javaClass.getMethod("getFrameStats", Int::class.java, Class.forName("android.graphics.FrameInfo"))
            val frameStats = getFrameStatsMethod.invoke(service, myPid, null) as? List<*>
            
            if (frameStats != null && frameStats.isNotEmpty()) {
                val recentStats = frameStats.lastOrNull()
                if (recentStats != null) {
                    val totalFramesField = recentStats.javaClass.getDeclaredField("totalFrameCount")
                    val jankyFramesField = recentStats.javaClass.getDeclaredField("jankyFrameCount")
                    
                    totalFramesField.isAccessible = true
                    jankyFramesField.isAccessible = true
                    
                    val totalFrames = totalFramesField.getLong(recentStats)
                    val jankyFrames = jankyFramesField.getLong(recentStats)
                    
                    if (totalFrames > 0) {
                        val jankRatio = jankyFrames.toFloat() / totalFrames
                        return (jankRatio * 200f).coerceIn(0f, 100f)
                    }
                }
            }
        } catch (_: Exception) {
        }
        
        // Try alternate: get drop frames
        try {
            val getDropFramesMethod = service.javaClass.getMethod("getDropFrames", Int::class.java)
            val droppedFrames = getDropFramesMethod.invoke(service, myPid) as? Int
            if (droppedFrames != null && droppedFrames > 0) {
                return (droppedFrames.toFloat() * 10f).coerceIn(0f, 100f)
            }
        } catch (_: Exception) {
        }
        
        // If we can access the service, GPU is available
        return 5f
    } catch (e: Exception) {
        null
    }
}

fun readGpuUsage(): Float {
    return try {
        // Try multiple GPU detection methods
        val gpuPaths = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",  // Qualcomm Adreno
            "/sys/class/kgsl/kgsl-3d0/gpu_busy",
            "/sys/class/kgsl/kgsl-3d0/devfreq/gpu_load",
            "/sys/devices/platform/kgsl-3d0.0/gpu/gpu_busy_percentage",
            "/sys/class/mali/utilization",                     // ARM Mali
            "/sys/devices/platform/soc/soc:gpu/utilization",
            "/sys/class/devfreq/gpufreq/cur_load",              // MediaTek
            "/sys/class/devfreq/mtk-dvfsrc-devfreq/gpufreq/cur_load",
            "/sys/kernel/gpu/gpu_busy",                          // Generic
            "/sys/class/gpu/gpu0/load",
            "/sys/kernel/debug/mali0/utilization",
            "/proc/mali/utilization",
            "/sys/devices/soc/gpu/gpu_busy"
        )
        
        for (path in gpuPaths) {
            val file = java.io.File(path)
            if (file.exists() && file.canRead()) {
                val content = file.readText().trim()
                val value = content.toFloatOrNull()
                if (value != null) {
                    return value.coerceIn(0f, 100f)
                }
            }
        }
        
        // Alternative: try to compute from various paths
        val alternativePaths = listOf(
            "/sys/class/mali/mali0/utilization",
            "/sys/devices/mali0/utilization",
            "/sys/kernel/debug/mali0/utilization",
            "/sys/devices/platform/soc/fd000000.gpu/utilization"
        )
        
        for (path in alternativePaths) {
            val file = java.io.File(path)
            if (file.exists() && file.canRead()) {
                val content = file.readText().trim()
                val value = content.toFloatOrNull()
                if (value != null) {
                    return value.coerceIn(0f, 100f)
                }
            }
        }
        
        // Try checking if GPU device exists (even if we can't read usage)
        val gpuDevicePaths = listOf(
            "/dev/kgsl-3d0",
            "/dev/mali0",
            "/dev/mali",
            "/dev/gpu"
        )
        
        for (path in gpuDevicePaths) {
            val file = java.io.File(path)
            if (file.exists()) {
                // GPU device exists, return 0% as baseline
                return 0f
            }
        }
        
        // Fallback: compute from frame rendering using dumpsys
        try {
            val process = Runtime.getRuntime().exec(arrayOf("dumpsys", "gfxinfo", "termux"))
            val reader = process.inputStream.bufferedReader()
            val lines = reader.readLines()
            reader.close()
            process.waitFor()
            
            var jankyFrames = 0
            var totalFrames = 0
            for (line in lines) {
                if (line.contains("jankyFrames")) {
                    jankyFrames += line.split(":")[1].trim().toIntOrNull() ?: 0
                }
                if (line.contains("frameTimeline")) {
                    totalFrames++
                }
            }
            
            if (totalFrames > 0) {
                return (jankyFrames.toFloat() / totalFrames * 100f).coerceIn(0f, 100f)
            }
        } catch (_: Exception) {
        }
        
        // Try dumpsys SurfaceFlinger
        try {
            val process = Runtime.getRuntime().exec(arrayOf("dumpsys", "SurfaceFlinger", "--list"))
            val reader = process.inputStream.bufferedReader()
            val output = reader.readText()
            reader.close()
            process.waitFor()
            
            if (output.contains("Termux") || output.contains("termux")) {
                return 0f  // GPU is being used by Termux
            }
        } catch (_: Exception) {
        }
        
        // GPU truly unavailable
        -1f
    } catch (e: Exception) {
        -1f
    }
}

// Monitor history tracker for charts
object MonitorHistory {
    private const val MAX_HISTORY = 30
    private val cpuHistory = mutableListOf<Float>()
    private val gpuHistory = mutableListOf<Float>()
    private val memHistory = mutableListOf<Float>()
    private var gpuPeak = 0f
    
    @Synchronized
    fun addCpu(value: Float) {
        cpuHistory.add(value)
        if (cpuHistory.size > MAX_HISTORY) cpuHistory.removeAt(0)
    }
    
    @Synchronized
    fun addGpu(value: Float) {
        if (value >= 0f) {
            if (value > gpuPeak) gpuPeak = value
        }
        gpuHistory.add(value)
        if (gpuHistory.size > MAX_HISTORY) gpuHistory.removeAt(0)
    }
    
    @Synchronized
    fun addMem(value: Float) {
        memHistory.add(value)
        if (memHistory.size > MAX_HISTORY) memHistory.removeAt(0)
    }
    
    @Synchronized
    fun getCpuHistory(): List<Float> = cpuHistory.toList()
    
    @Synchronized
    fun getGpuHistory(): List<Float> = gpuHistory.toList()
    
    @Synchronized
    fun getMemHistory(): List<Float> = memHistory.toList()
    
    @Synchronized
    fun getGpuPeak(): Float = gpuPeak
    
    @Synchronized
    fun hasGpuHistory(): Boolean = gpuHistory.any { it >= 0f }
    
    @Synchronized
    fun getValidGpuHistory(): List<Float> = gpuHistory.map { if (it >= 0f) it else 0f }
    
    @Synchronized
    fun reset() {
        cpuHistory.clear()
        gpuHistory.clear()
        memHistory.clear()
        gpuPeak = 0f
    }
}

fun readCpuTemperature(): Float {
    return try {
        val tempPaths = listOf(
            "/sys/class/thermal/thermal_zone0/temp",
            "/sys/class/thermal/thermal_zone1/temp",
            "/sys/class/hwmon/hwmon0/temp1_input"
        )
        
        for (path in tempPaths) {
            val file = java.io.File(path)
            if (file.exists()) {
                val tempStr = file.readText().trim()
                val temp = tempStr.toFloatOrNull()
                if (temp != null) {
                    return if (temp > 100) temp / 1000f else temp
                }
            }
        }
        0f
    } catch (_: Exception) {
        0f
    }
}

fun readProcessList(sessionPids: Set<Int> = emptySet()): List<ProcessInfo> {
    val processes = mutableListOf<ProcessInfo>()
    val frozenProcesses = mutableListOf<ProcessInfo>()

    try {
        val procDir = java.io.File("/proc")
        val pidDirs = procDir.listFiles { file -> file.isDirectory && file.name.all { it.isDigit() } }
            ?: return emptyList()

        val cpuMap = readProcessCpuFromPs()

        for (pidDir in pidDirs) {
            val pid = pidDir.name.toIntOrNull() ?: continue

            try {
                val statusFile = java.io.File(pidDir, "status")
                if (!statusFile.exists() || !statusFile.canRead()) continue

                val statusContent = statusFile.readText()
                val nameLine = statusContent.lines().find { it.startsWith("Name:") }
                val stateLine = statusContent.lines().find { it.startsWith("State:") }

                if (nameLine == null || stateLine == null) continue

                val name = nameLine.substringAfter("Name:").trim()
                val stateParts = stateLine.trim().split("\\s+".toRegex())
                val state = stateParts.getOrNull(1) ?: "S"

                val isFrozen = state == "T" || state == "t"
                val freezerFrozen = checkFreezerState(pid)
                val effectivelyFrozen = isFrozen || freezerFrozen

                val threadCount = readThreadCount(pid)

                val vmRSSLine = statusContent.lines().find { it.startsWith("VmRSS:") }
                val memRssKb = vmRSSLine?.filter { it.isDigit() }?.toLongOrNull() ?: 0L
                val totalMemBytes = try {
                    val memInfoFile = java.io.File("/proc/meminfo")
                    if (memInfoFile.exists() && memInfoFile.canRead()) {
                        val memTotalLine = memInfoFile.readText().lines().find { it.startsWith("MemTotal:") }
                        memTotalLine?.filter { it.isDigit() }?.toLongOrNull()?.times(1024) ?: 0L
                    } else 0L
                } catch (_: Exception) { 0L }
                val memPercent = if (totalMemBytes > 0) (memRssKb * 1024).toFloat() / totalMemBytes * 100f else 0f

                var cpuPercent = 0f
                var hasRecentCpu = false

                if (!effectivelyFrozen) {
                    val psCpu = cpuMap[pid]
                    if (psCpu != null) {
                        cpuPercent = psCpu.coerceIn(0f, 500f)
                        hasRecentCpu = cpuPercent > 0.5f
                    }
                }

                val isTermuxRelated = sessionPids.contains(pid) ||
                    name.contains("termux", ignoreCase = true) ||
                    name.contains("com.termux", ignoreCase = true) ||
                    name.contains("qemu", ignoreCase = true) ||
                    name.contains("proot", ignoreCase = true) ||
                    name.contains("ssh", ignoreCase = true) ||
                    name.contains("vnc", ignoreCase = true) ||
                    name.contains("tmux", ignoreCase = true)

                val processInfo = ProcessInfo(
                    pid = pid,
                    name = name,
                    cpuPercent = cpuPercent,
                    memPercent = memPercent,
                    memRssKb = memRssKb,
                    state = state,
                    isFrozen = effectivelyFrozen,
                    isTermuxRelated = isTermuxRelated,
                    threadCount = threadCount,
                    hasRecentCpu = hasRecentCpu
                )

                if (effectivelyFrozen) {
                    frozenProcesses.add(processInfo)
                } else {
                    processes.add(processInfo)
                }
            } catch (_: Exception) {
            }
        }

        val activeProcesses = processes.sortedWith(
            compareByDescending<ProcessInfo> { it.isTermuxRelated }
                .thenByDescending { it.isBackgroundRunning }
                .thenByDescending { it.cpuPercent }
                .thenBy { it.name }
        )
        val sortedFrozen = frozenProcesses.sortedBy { it.name }

        return activeProcesses + sortedFrozen
    } catch (_: Exception) {
        return emptyList()
    }
}

private fun readThreadCount(pid: Int): Int {
    return try {
        val taskDir = java.io.File("/proc/$pid/task")
        if (!taskDir.exists()) return 0
        taskDir.listFiles()?.size ?: 0
    } catch (_: Exception) {
        0
    }
}


private fun readProcessCpuFromPs(): Map<Int, Float> {
    val cpuMap = mutableMapOf<Int, Float>()
    fun parseLines(lines: List<String>) {
        for (line in lines.drop(1)) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split("\\s+".toRegex())
            if (parts.size >= 2) {
                val pid = parts[0].toIntOrNull() ?: continue
                val cpuStr = parts[1].filter { it.isDigit() || it == '.' || it == '-' }
                val cpu = cpuStr.toFloatOrNull() ?: 0f
                cpuMap[pid] = cpu.coerceIn(0f, 500f)
            }
        }
    }
    try {
        val process = Runtime.getRuntime().exec(arrayOf("ps", "-A", "-o", "PID,%CPU"))
        val reader = process.inputStream.bufferedReader()
        val lines = reader.readLines()
        reader.close()
        process.waitFor()
        parseLines(lines)
    } catch (_: Exception) {
    }
    if (cpuMap.isEmpty()) {
        try {
            val process = Runtime.getRuntime().exec(arrayOf("ps", "-A"))
            val reader = process.inputStream.bufferedReader()
            val lines = reader.readLines()
            reader.close()
            process.waitFor()
            for (line in lines.drop(1)) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val parts = trimmed.split("\\s+".toRegex())
                if (parts.size >= 2) {
                    val pid = parts[1].toIntOrNull() ?: continue
                    cpuMap[pid] = 0f
                }
            }
        } catch (_: Exception) {
        }
    }
    return cpuMap
}


private fun checkFreezerState(pid: Int): Boolean {
    return try {
        val freezerFile = java.io.File("/proc/$pid/freezer_state")
        if (freezerFile.exists() && freezerFile.canRead()) {
            val state = freezerFile.readText().trim()
            if (state == "FROZEN" || state == "ON") {
                return true
            }
        }

        val cgroupFile = java.io.File("/proc/$pid/cgroup")
        if (cgroupFile.exists() && cgroupFile.canRead()) {
            val content = cgroupFile.readText()
            if (content.contains("freezer") || content.contains("frozen")) {
                val pathParts = content.trim().split(":")
                if (pathParts.size >= 3) {
                    val freezerPath = "/sys/fs/cgroup/freezer/${pathParts[2].trim()}"
                    val freezerStateFile = java.io.File("$freezerPath/freezer.state")
                    if (freezerStateFile.exists() && freezerStateFile.canRead()) {
                        val state = freezerStateFile.readText().trim()
                        if (state == "FROZEN") {
                            return true
                        }
                    }
                }
            }
        }

        val statusFile = java.io.File("/proc/$pid/status")
        if (statusFile.exists() && statusFile.canRead()) {
            val status = statusFile.readText()
            val stateLine = status.lines().find { it.startsWith("State:") }
            if (stateLine != null) {
                val stateChar = stateLine.trim().split("\\s+".toRegex()).getOrNull(1)
                if (stateChar == "T" || stateChar == "t") {
                    return true
                }
            }
        }

        false
    } catch (_: Exception) {
        false
    }
}

private fun readMemoryUsage(sessionPids: Set<Int> = emptySet()): Pair<Float, Long> {
    var totalRssKb = 0L
    var processCount = 0
    
    try {
        val procDir = java.io.File("/proc")
        val pidDirs = procDir.listFiles { file -> file.isDirectory && file.name.all { it.isDigit() } }
            ?: return Pair(0f, 0L)
        
        for (pidDir in pidDirs) {
            val pid = pidDir.name.toIntOrNull() ?: continue
            
            try {
                val statusFile = java.io.File(pidDir, "status")
                if (!statusFile.exists() || !statusFile.canRead()) continue
                
                val statusContent = statusFile.readText()
                val nameLine = statusContent.lines().find { it.startsWith("Name:") }
                if (nameLine == null) continue
                
                val name = nameLine.substringAfter("Name:").trim()
                
                val isTermuxRelated = sessionPids.contains(pid) ||
                    name.contains("termux", ignoreCase = true) ||
                    name.contains("com.termux", ignoreCase = true) ||
                    name.contains("qemu", ignoreCase = true) ||
                    name.contains("proot", ignoreCase = true) ||
                    name.contains("ssh", ignoreCase = true) ||
                    name.contains("vnc", ignoreCase = true) ||
                    name.contains("tmux", ignoreCase = true)
                
                if (!isTermuxRelated) continue
                
                val stateLine = statusContent.lines().find { it.startsWith("State:") }
                val state = stateLine?.trim()?.split("\\s+".toRegex())?.getOrNull(1) ?: "S"
                val isFrozen = state == "T" || state == "t"
                if (isFrozen) continue
                
                val vmRSSLine = statusContent.lines().find { it.startsWith("VmRSS:") }
                if (vmRSSLine != null) {
                    val kb = vmRSSLine.filter { it.isDigit() }.toLongOrNull() ?: 0L
                    totalRssKb += kb
                    processCount++
                }
            } catch (_: Exception) {
            }
        }
        
        val runtime = java.lang.Runtime.getRuntime()
        val totalMem = runtime.totalMemory() + runtime.freeMemory()
        val sysTotalMem = try {
            val memInfo = java.io.File("/proc/meminfo").readText()
            val memTotalLine = memInfo.lines().find { it.startsWith("MemTotal:") }
            if (memTotalLine != null) {
                memTotalLine.filter { it.isDigit() }.toLongOrNull()?.times(1024) ?: totalMem
            } else totalMem
        } catch (_: Exception) {
            totalMem
        }
        
        val rssBytes = totalRssKb * 1024
        val percent = if (sysTotalMem > 0) (rssBytes.toFloat() / sysTotalMem) * 100f else 0f
        
        return Pair(percent, totalRssKb)
    } catch (_: Exception) {
        return Pair(0f, 0L)
    }
}

// ============================================================// ============================================================
// Resource Action Card
// ============================================================
@Composable
fun ResourceActionCard(
    card: OverviewCardConfig,
    context: Context,
    isEditMode: Boolean,
    onActionSelected: (String) -> Unit,
    onLaunchAction: (ResourceAction) -> Unit,
    onEditClick: () -> Unit
) {
    val action = card.resourceActionId?.let { ResourceActions.getActionById(context, it) }
    var showSelectDialog by remember { mutableStateOf(false) }
    val accentColor = MiuixTheme.colorScheme.primary
    val isWide = card.size == CardSize.WIDE

    OverviewCardContainer(
        card = card,
        onEditClick = onEditClick,
        isEditMode = isEditMode,
        onClick = {
            if (action != null) {
                onLaunchAction(action)
            } else {
                showSelectDialog = true
            }
        }
    ) {
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CardIconBox(
                    icon = if (action != null) Icons.Rounded.PlayArrow else Icons.Rounded.Add,
                    tint = accentColor,
                    modifier = Modifier.size(48.dp),
                    iconSize = 26.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (action != null) action.name else stringResource(R.string.overview_resource_action),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (action != null && action.description.isNotEmpty()) action.description
                               else stringResource(R.string.overview_resource_action_desc, stringResource(R.string.overview_select_action)),
                        fontSize = KiType.label,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (action != null) {
                        val categoryText = when (action.category) {
                            ResourceActionCategory.UTILITY_CENTER -> stringResource(R.string.overview_utility_center)
                            ResourceActionCategory.THIRD_PARTY_CENTER -> stringResource(R.string.overview_third_party_center)
                            ResourceActionCategory.SYSTEM_FUNCTION -> stringResource(R.string.overview_system_function)
                        }
                        CardStatusBadge(text = categoryText, color = accentColor)
                    } else {
                        CardStatusBadge(text = stringResource(R.string.overview_tap_to_select), color = accentColor)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CardIconBox(
                    icon = if (action != null) Icons.Rounded.PlayArrow else Icons.Rounded.Add,
                    tint = accentColor,
                    modifier = Modifier.size(52.dp),
                    iconSize = 28.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (action != null) action.name else stringResource(R.string.overview_resource_action),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (action != null) {
                    val categoryText = when (action.category) {
                        ResourceActionCategory.UTILITY_CENTER -> stringResource(R.string.overview_utility_center)
                        ResourceActionCategory.THIRD_PARTY_CENTER -> stringResource(R.string.overview_third_party_center)
                        ResourceActionCategory.SYSTEM_FUNCTION -> stringResource(R.string.overview_system_function)
                    }
                    CardStatusBadge(text = categoryText, color = accentColor)
                } else {
                    CardStatusBadge(text = stringResource(R.string.overview_tap_to_select), color = accentColor)
                }
            }
        }
    }

    ResourceActionSelectionDialog(
        context = context,
        show = showSelectDialog,
        currentActionId = card.resourceActionId,
        onActionSelected = { actionId ->
            onActionSelected(actionId)
            showSelectDialog = false
        },
        onDismiss = { showSelectDialog = false }
    )
}



// ============================================================
// Resource Action Selection Dialog
// ============================================================

@Composable
private fun ResourceActionSelectionDialog(
    context: Context,
    show: Boolean,
    currentActionId: String?,
    onActionSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val utilityActions = remember(context) { ResourceActions.getUtilityCenterActions(context) }
    val thirdPartyActions = remember { ResourceActions.getThirdPartyActions(context) }
    var selectedTab by remember { mutableStateOf(0) }
    
    OverlayDialog(
        show = show,
        title = stringResource(R.string.overview_select_action_title),
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        stringResource(R.string.overview_utility_center),
                        stringResource(R.string.overview_third_party_center)
                    ).forEachIndexed { index, title ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTab = index }
                                .background(
                                    color = if (selectedTab == index) 
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.15f) 
                                    else 
                                        MiuixTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                fontSize = KiType.label,
                                color = if (selectedTab == index) 
                                    MiuixTheme.colorScheme.primary 
                                else 
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                val actions = if (selectedTab == 0) utilityActions else thirdPartyActions
                
                if (actions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.overview_no_actions),
                            fontSize = KiType.label,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(actions) { action ->
                            val isSelected = action.id == currentActionId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onActionSelected(action.id) }
                                    .background(
                                        color = if (isSelected) 
                                            MiuixTheme.colorScheme.primary.copy(alpha = 0.1f) 
                                        else 
                                            MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(id = action.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MiuixTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = action.name,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    if (action.description.isNotEmpty()) {
                                        Text(
                                            text = action.description,
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                            )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MiuixTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                TextButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}

// ============================================================
// Resource Action Launcher
// ============================================================

fun launchResourceAction(
    context: Context,
    action: ResourceAction,
    onExecuteScript: (String, String) -> Unit
) {
    when {
        action.copyToClipboard -> {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText(action.name, action.script ?: action.url ?: "")
            clipboard.setPrimaryClip(clip)
        }
        
        action.type == "qemu_on_vnc" -> {
            val intent = Intent(context, com.termux.app.activities.QemuVmActivity::class.java)
            context.startActivity(intent)
        }

        action.type == "msdos_emulator" -> {
            val intent = Intent(context, com.termux.app.activities.MsDosActivity::class.java)
            context.startActivity(intent)
        }
        
        action.type == "install_lightpanel" -> {
            val command = resolveAssetScript(context, "install_lightpanel")
            onExecuteScript(action.name, command)
        }
        
        action.type == "install_debian_container" -> {
            val command = resolveAssetScript(context, "install_linux_container.sh")
            onExecuteScript(action.name, "bash $command")
        }
        
        action.type == "install_qemu_in_container" -> {
            val command = resolveContainerScript(context, "install_qemu.sh")
            onExecuteScript(action.name, command)
        }
        
        action.type == "qemu_termux" -> {
            val command = resolveQemuTermuxScript(context)
            onExecuteScript(action.name, command)
        }
        
        action.type == "python_pkg" -> {
            onExecuteScript(action.name, action.script ?: "pkg install python -y")
        }
        
        action.needsContainerCheck -> {
            val command = action.script?.let { 
                resolveRunInContainerScript(context, it) 
            } ?: action.script ?: action.url ?: ""
            onExecuteScript(action.name, command)
        }
        
        action.script?.startsWith("http") == true -> {
            val command = resolveUrlScript(action.script)
            onExecuteScript(action.name, command)
        }
        
        action.script != null -> {
            onExecuteScript(action.name, action.script)
        }
        
        action.url != null -> {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(action.url))
                browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
            } catch (_: Exception) {}
        }
    }
}

private fun resolveAssetScript(context: Context, assetName: String): String {
    val scriptPath = "/data/data/com.termux/files/home/$assetName"
    return try {
        val inputStream = context.assets.open(assetName)
        val outputStream = java.io.FileOutputStream(scriptPath)
        inputStream.copyTo(outputStream)
        inputStream.close()
        outputStream.close()
        java.io.File(scriptPath).setExecutable(true)
        scriptPath
    } catch (e: Exception) {
        e.printStackTrace()
        scriptPath
    }
}

private fun resolveContainerScript(context: Context, scriptName: String): String {
    val containerDir = "/data/data/com.termux/files/home/debian-container"
    val installScriptPath = "/data/data/com.termux/files/home/$scriptName"
    val runInContainerPath = "/data/data/com.termux/files/home/run_in_container.sh"
    
    try {
        val installInputStream = context.assets.open(scriptName)
        val installOutputStream = java.io.FileOutputStream(installScriptPath)
        installInputStream.copyTo(installOutputStream)
        installInputStream.close()
        installOutputStream.close()
        java.io.File(installScriptPath).setExecutable(true)
    } catch (e: Exception) {
        e.printStackTrace()
    }
    
    try {
        val runInputStream = context.assets.open("run_in_container.sh")
        val runOutputStream = java.io.FileOutputStream(runInContainerPath)
        runInputStream.copyTo(runOutputStream)
        runInputStream.close()
        runOutputStream.close()
        java.io.File(runInContainerPath).setExecutable(true)
    } catch (e: Exception) {
        e.printStackTrace()
    }
    
    return "bash $runInContainerPath $installScriptPath"
}

private fun resolveQemuTermuxScript(context: Context): String {
    val setupScriptPath = "/data/data/com.termux/files/home/qemu_termux_setup.sh"
    val genSeedIsoPath = "/data/data/com.termux/files/home/gen_seed_iso.sh"
    
    try {
        val inputStream = context.assets.open("qemu_termux_setup.sh")
        val outputStream = java.io.FileOutputStream(setupScriptPath)
        inputStream.copyTo(outputStream)
        inputStream.close()
        outputStream.close()
        java.io.File(setupScriptPath).setExecutable(true)
    } catch (e: Exception) {
        e.printStackTrace()
    }
    
    try {
        val inputStream = context.assets.open("gen_seed_iso.sh")
        val outputStream = java.io.FileOutputStream(genSeedIsoPath)
        inputStream.copyTo(outputStream)
        inputStream.close()
        outputStream.close()
        java.io.File(genSeedIsoPath).setExecutable(true)
    } catch (e: Exception) {
        e.printStackTrace()
    }
    
    return "bash $setupScriptPath"
}

private fun resolveRunInContainerScript(context: Context, script: String): String {
    val runInContainerPath = "/data/data/com.termux/files/home/run_in_container.sh"
    val containerRunPath = "/data/data/com.termux/files/home/container_run.sh"
    
    try {
        val inputStream = context.assets.open("run_in_container.sh")
        val outputStream = java.io.FileOutputStream(runInContainerPath)
        inputStream.copyTo(outputStream)
        inputStream.close()
        outputStream.close()
        java.io.File(runInContainerPath).setExecutable(true)
    } catch (e: Exception) {
        e.printStackTrace()
    }
    
    try {
        val inputStream = context.assets.open("container_run.sh")
        val outputStream = java.io.FileOutputStream(containerRunPath)
        inputStream.copyTo(outputStream)
        inputStream.close()
        outputStream.close()
        java.io.File(containerRunPath).setExecutable(true)
    } catch (e: Exception) {
        e.printStackTrace()
    }
    
    return "bash $runInContainerPath $script"
}

private fun resolveUrlScript(url: String): String {
    return when {
        url.endsWith(".awk") -> """awk '$url'"""
        url.endsWith(".py") -> {
            val fileName = url.substringAfterLast("/")
            """curl -sL $url -o /data/data/com.termux/files/home/$fileName && python /data/data/com.termux/files/home/$fileName"""
        }
        url.endsWith(".sh") -> {
            val fileName = url.substringAfterLast("/")
            """curl -sL $url -o /data/data/com.termux/files/home/$fileName && bash /data/data/com.termux/files/home/$fileName"""
        }
        else -> """curl -sL $url | bash"""
    }
}

// ============================================================
// Card Item - Unified card renderer
// ============================================================

@Composable
private fun CardItem(
    card: OverviewCardConfig,
    context: Context,
    modifier: Modifier = Modifier,
    isEditMode: Boolean,
    cpuUsage: Float,
    cpuTemperature: Float,
    gpuUsage: Float,
    memUsage: Float,
    memTotalKb: Long,
    cpuHistory: List<Float>,
    gpuHistory: List<Float>,
    memHistory: List<Float>,
    processList: List<ProcessInfo>,
    runningSessions: List<TermuxSession>,
    stoppedSessions: List<TermuxSession>,
    sessions: List<TermuxSession>,
    unifiedRunningCount: Int,
    unifiedStoppedCount: Int,
    isComposeRuntime: Boolean,
    isWakeLockEnabled: Boolean,
    onSessionClick: (TermuxSession) -> Unit,
    onStopAllSessions: () -> Unit,
    onNewTerminal: () -> Unit,
    onNewTerminalAndOpenConsole: () -> Unit = {},
    onExecuteScript: (String, String) -> Unit,
    selectedCardId: String?,
    onCardSelected: (String) -> Unit,
    onShowCardSettings: () -> Unit,
    onUpdateCard: (OverviewCardConfig) -> Unit = {}
) {
    Box(modifier = modifier) {
    when (card.type) {
        OverviewCardType.TIPS_AGENT -> {
            TipsAgentCard(
                card = card,
                isEditMode = isEditMode,
                isWakeLockEnabled = isWakeLockEnabled,
                runningSessionsCount = unifiedRunningCount,
                onExecuteScript = onExecuteScript,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                },
                onNewTerminalAndOpenConsole = onNewTerminalAndOpenConsole
            )
        }
        OverviewCardType.SESSIONS -> {
            SessionsCard(
                card = card,
                runningCount = unifiedRunningCount,
                stoppedCount = unifiedStoppedCount,
                sessions = sessions,
                isComposeRuntime = isComposeRuntime,
                onSessionClick = onSessionClick,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                },
                isEditMode = isEditMode
            )
        }
        OverviewCardType.CPU_MONITOR -> {
            CpuMonitorCard(
                card = card,
                usage = cpuUsage,
                temperature = cpuTemperature,
                history = cpuHistory,
                isEditMode = isEditMode,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
        OverviewCardType.GPU_MONITOR -> {
            GpuMonitorCard(
                card = card,
                usage = gpuUsage,
                history = gpuHistory,
                isEditMode = isEditMode,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
        OverviewCardType.MEMORY_MONITOR -> {
            MemoryMonitorCard(
                card = card,
                usage = memUsage,
                totalKb = memTotalKb,
                history = memHistory,
                isEditMode = isEditMode,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
        OverviewCardType.PROCESS_LIST -> {
            ProcessListCard(
                card = card,
                processes = processList,
                isEditMode = isEditMode,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
        OverviewCardType.STOP_ALL -> {
            StopAllCard(
                card = card,
                sessionCount = sessions.size,
                isEditMode = isEditMode,
                onStopAll = onStopAllSessions,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
        OverviewCardType.RESOURCE_ACTION -> {
            ResourceActionCard(
                card = card,
                context = context,
                isEditMode = isEditMode,
                onActionSelected = { actionId: String ->
                    val cardManager = OverviewCardManager.getInstance(context)
                    val updatedCard = card.copy(resourceActionId = actionId)
                    cardManager.updateCard(updatedCard)
                    onUpdateCard(updatedCard)
                },
                onLaunchAction = { action: ResourceAction ->
                    launchResourceAction(context, action, onExecuteScript)
                },
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
        OverviewCardType.NOTICE_BOARD -> {
            NoticeBoardCard(
                card = card,
                isEditMode = isEditMode,
                onEditClick = {
                    onCardSelected(card.id)
                    onShowCardSettings()
                }
            )
        }
    }
    }
}

// ============================================================
// Waterfall Layout Calculator
// ============================================================

/**
 * Calculate the optimal order for cards in a waterfall layout.
 * Small cards are placed in columns trying to keep heights balanced.
 * Wide cards are inserted at positions where both columns have similar heights.
 */
private fun calculateWaterfallOrder(cards: List<OverviewCardConfig>): List<OverviewCardConfig> {
    if (cards.isEmpty()) return cards
    return cards.sortedBy { it.position }
}
