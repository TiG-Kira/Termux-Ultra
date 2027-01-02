package com.termux.app.activities

import com.termux.app.compose.Slider
import com.termux.app.compose.Switch
import com.termux.app.compose.TextField
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.provider.OpenableColumns
import com.google.gson.JsonObject
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.widthIn
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.compose.*
import com.termux.app.compose.LocalGlassProgressiveBlur
import com.termux.app.compose.LocalHyperGlassBackdrop
import com.termux.app.compose.pagePaddingWithoutTop
import com.termux.app.compose.standaloneContentPadding
import com.termux.app.utils.SnackbarHelper
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import com.termux.app.compose.GlassIconButton
import com.termux.app.compose.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.Add
import top.yukonga.miuix.kmp.icon.glass.Back
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.glass.ExpandMore
import top.yukonga.miuix.kmp.icon.glass.More
import top.yukonga.miuix.kmp.icon.glass.Tasks
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.termux.app.compose.OverlayDialog
import com.paw.agent.core.agent.AgentEvent
import com.paw.agent.core.llm.OpenAiCompatibleClient
import com.paw.agent.core.model.Message as PawMessage
import com.paw.agent.core.model.MessageRole as PawMessageRole
import com.paw.agent.device.accessibility.AgentAccessibilityService
import com.paw.agent.device.floating.AgentStopFloatingButton
import java.io.File

class AiTermuxActivity : FragmentActivity() {

    /** 停止 Agent 的广播接收器（onCreate 注册，onDestroy 反注册，避免泄漏）。 */
    private var stopReceiver: android.content.BroadcastReceiver? = null

    /** 用户是否主动离开对话页（区别于被系统/其他页面遮挡）——离开后才决定要不要弹悬浮窗 */
    private var leavingChatPage = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 进程级前台状态追踪（决定悬浮窗显示与否），进程内只注册一次
        AgentChatBubblePolicy.register(this)

        val vm: AiTermuxViewModel by viewModels()

        // 注册停止 Agent 的 broadcast receiver（通知按钮触发）
        val filter = android.content.IntentFilter()
        filter.addAction(com.termux.app.TermuxService.ACTION_STOP_AGENT)
        stopReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                if (intent.action == com.termux.app.TermuxService.ACTION_STOP_AGENT) {
                    vm.cancelGeneration()
                }
            }
        }
        registerReceiver(stopReceiver, filter)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        handlePendingAgentResult(vm)
        // 如果是从设置页面"重新配置 AI"启动的，强制进入配置页面
        if (intent?.getBooleanExtra("force_setup", false) == true) {
            vm.forceShowSetup()
            intent.removeExtra("force_setup")
        }
        setContent {
            val navDispatcher = NavigationHelper.createDispatcher()
            val navDispatcherOwner = NavigationHelper.createOwner(navDispatcher)
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides navDispatcherOwner
            ) {
                // [彻底修复] 不再用「整页钉死液态玻璃」临时替代柔光样式。
                // 根因：柔光玻璃+ 下顶栏走项目自绘的 SoftBandGlassTopBar，其
                // progressiveTextureBlur 自绘 runtime shader（progressiveBackdrop
                // 嵌套采样）会在顶栏折叠/重捕获时于 RenderThread abort 进程
                // （见 GlassPageHost.kt / HyperGlass.kt 的权威说明）。Agent 页是
                // 独立 Activity + 对话列表自滚动 + 进入即强制折叠顶栏，稳定命中
                // 该路径；默认/液态走官方 GlassTopAppBar（progressiveBlur=false），
                // 故实测不崩。
                // 修复：本页跟随用户选择的柔光样式（材质/圆角/按钮/弹窗全部保留），
                // 仅把顶栏 band 回落到官方已验证的稳定路径——关闭自绘渐进模糊带，
                // 从根上避开触发 abort 的 runtime shader，而非整体切换样式。
                com.termux.app.compose.KiTerminalTheme {
                    // 柔光取景层豁免（与 PackageTaskActivity 同源修复）：
                    // 系统 bugreport(tombstone_28/29) 证实 HyperOS libhwui.so 的
                    // MiBackgroundBlurBlend::preUpdateInfo 在深层 RenderNode 树上递归
                    // prepareTreeImpl 导致 RenderThread 栈溢出(SIGSEGV, 512 frames)。
                    // Agent 页消息列表/弹层 RenderNode 树深，取景层模糊会命中该路径：
                    // - 关 LocalGlassProgressiveBlur：顶栏跳过 SoftBandGlassTopBar 的
                    //   progressiveBackdrop 自绘层与 progressiveTextureBlur runtime shader，
                    //   回落官方稳定 GlassTopAppBar + bandBrush；
                    // - 关 LocalHyperGlassBackdrop：页内骨架外玻璃按钮/弹层不采样包含
                    //   自身的取景层，改走 fill + 边缘描边 + 玻璃高光遮罩静态底板。
                    // 视觉仍是柔光玻璃，仅避开系统模糊递归；Agent 功能逻辑不变。
                    CompositionLocalProvider(
                        LocalGlassProgressiveBlur provides false,
                        LocalHyperGlassBackdrop provides null,
                    ) {
                        AiTermuxRoot(vm) {
                            // 唯一的"用户主动离开对话页"入口：先决定要不要悬浮窗，再真正 finish
                            leavingChatPage = true
                            val ctx = applicationContext
                            AgentChatBubblePolicy.onLeftChatPage(ctx) {
                                AgentChatBubblePolicy.launchChatPage(ctx)
                            }
                            finish()
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val vm: AiTermuxViewModel by viewModels()
        handlePendingAgentResult(vm)
        // 回到对话页：悬浮气泡（含"回答完成"提示）让位给真实页面
        if (leavingChatPage) {
            leavingChatPage = false
            AgentChatBubblePolicy.onReturnedToChatPage()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val vm: AiTermuxViewModel by viewModels()
        handlePendingAgentResult(vm)
    }

    override fun onPause() {
        super.onPause()
        val vm: AiTermuxViewModel by viewModels()
        vm.persistConversations(this)
    }

    override fun onDestroy() {
        // 反注册 stopReceiver，避免 BroadcastReceiver 泄漏（持有 Activity 引用）
        // 以及重建时叠加多个实例。判空以防重复反注册抛 "Receiver not registered"。
        stopReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        stopReceiver = null
        super.onDestroy()
    }

    /** 检查并处理从主页返回的 Agent 二次确认结果 */
    private fun handlePendingAgentResult(vm: AiTermuxViewModel) {
        val result = RiskConfirmManager.consumeAgentPendingResult(this)
        if (result != null) {
            val params = runCatching {
                com.google.gson.JsonParser.parseString(result.params).asJsonObject
            }.getOrNull()
            if (params == null) {
                // 参数解析失败，取消操作
                vm.cancelRejectedSkill(result.messageId)
                return
            }
            when (result.result) {
                RiskConfirmManager.RESULT_CONFIRMED -> {
                    vm.executeConfirmedSkill(result.messageId, result.action, params)
                }
                RiskConfirmManager.RESULT_DENIED -> {
                    vm.cancelRejectedSkill(result.messageId)
                }
            }
        }
    }
}

class AiTermuxViewModel(app: android.app.Application) : AndroidViewModel(app) {

    var config by mutableStateOf(AiTermuxPrefs.getConfig(app))
        private set

    /** 强制显示配置页面（用户从设置页"重新配置 AI"进入时调用） */
    fun forceShowSetup() {
        config = config.copy(isConfigured = false)
    }

    var messages = mutableStateListOf<ChatMessage>()
        private set

    /** 当前 Agent 下的全部对话（多会话管理）。 */
    val conversations = mutableStateListOf<AiConversation>()

    /** 当前正在展示/编辑的对话 ID。 */
    var activeConversationId by mutableStateOf(DEFAULT_CONVERSATION_ID)
        private set

    /** 当前对话的标题（含默认「Termux Agent」），供顶栏展示。 */
    var activeConversationTitle by mutableStateOf(DEFAULT_CONVERSATION_TITLE)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var isStreaming by mutableStateOf(false)
        private set

    /** 当provider为local时，允许用户切换使用本地还是在线模型 */
    var useLocalModel by mutableStateOf(true)
        private set

    fun toggleLocalModel() {
        useLocalModel = !useLocalModel
    }

    fun updateLocalModelSelection(useLocal: Boolean) {
        useLocalModel = useLocal
    }

    /** 是否显示模型切换开关（仅当provider为local且配置了备用在线模型时） */
    fun shouldShowModelSwitch(): Boolean {
        val ctx = getApplication<android.app.Application>()
        return config.providerConfig.provider == "local" 
            && AiTermuxPrefs.isFallbackOnlineEnabled(ctx)
            && AiTermuxPrefs.isFallbackOnlineConfigReady(ctx)
    }

    // 该标志既被主线程写、也被 AgentPaw 引擎的工作协程读，需要可见性保证 ——
    // @Volatile 施加在 AgentChatSession.cancelled 字段本身（属性改为委托后不能再标注）
    // 实际存放于进程级 AgentChatSession —— 页面销毁后新页面读到的是同一个标志，
    // 否则重建的 Activity 会以为「没在跑」而漏掉 isCancelled 判定。
    private var cancelled: Boolean
        get() = AgentChatSession.cancelled
        set(value) { AgentChatSession.cancelled = value }

    fun cancelGeneration() {
        cancelled = true
        isStreaming = false
        isLoading = false
        LiveUpdateState.agentStop()
        // 取消协程本身：否则正在执行的技能跑完后本轮循环会继续调用模型
        // 同时清掉会话宿主上的执行标记，避免悬浮窗误以为还在跑
        AgentChatSession.cancel()
        generationJob = null
        // 停止时丢弃待确认的危险操作，避免回到页面后又被自动执行
        pendingDanger.clear()
    }

    var termuxService by mutableStateOf<TermuxService?>(null)
        private set

    private var bound = false
    private val serviceConn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as TermuxService.LocalBinder
            termuxService = binder.service
            bound = true
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            termuxService = null
            bound = false
        }
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("AiTermux", "协程异常", throwable)
        isLoading = false
        val ctx = getApplication<android.app.Application>()
        synchronized(messages) {
            val lastMsg = messages.lastOrNull()
            if (lastMsg?.role == "assistant") {
                val idx = messages.indexOf(lastMsg)
                if (idx >= 0) {
                    messages[idx] = lastMsg.copy(
                        content = lastMsg.content.ifBlank { "⚠️ 执行出错" },
                        errorMessage = "内部错误: ${throwable.message ?: "未知"}"
                    )
                }
            } else {
                messages.add(ChatMessage(
                    role = "assistant",
                    content = "⚠️ 执行出错",
                    errorMessage = "内部错误: ${throwable.message ?: "未知"}"
                ))
            }
        }
        persistConversations(ctx)
    }

    init {
        val ctx = getApplication<android.app.Application>()
        AgentPawPrefs.init(ctx)
        // 加载全部对话（含旧版本单对话迁移到默认「Termux Agent」），并恢复当前对话
        val loaded = AiTermuxPrefs.getConversations(ctx)
        conversations.addAll(loaded)
        val savedActive = AiTermuxPrefs.getActiveConversationId(ctx)
        val active = loaded.firstOrNull { it.id == savedActive }
            ?: loaded.firstOrNull { it.id == DEFAULT_CONVERSATION_ID }
            ?: loaded.firstOrNull()
        activeConversationId = active?.id ?: DEFAULT_CONVERSATION_ID
        activeConversationTitle = active?.title ?: DEFAULT_CONVERSATION_TITLE
        messages.addAll(active?.messages ?: emptyList())
        // 根据实际配置初始化 useLocalModel：只有 provider 为 local 时才可能使用本地模型
        useLocalModel = config.providerConfig.provider == "local"
        val intent = Intent(ctx, TermuxService::class.java)
        ctx.bindService(intent, serviceConn, Context.BIND_AUTO_CREATE)

        viewModelScope.launch(Dispatchers.IO) {
            loadMemoryMd(ctx)
        }
    }

    /** 将当前对话的实时消息落盘（写入对应对话快照 + 持久化整个对话列表与激活 ID）。 */
    fun persistConversations(ctx: Context) {
        val now = System.currentTimeMillis()
        val snapshot = synchronized(messages) { messages.toList() }
        val idx = conversations.indexOfFirst { it.id == activeConversationId }
        if (idx >= 0) {
            conversations[idx] = conversations[idx].copy(messages = snapshot, updatedAt = now)
        } else {
            val created = AiConversation(activeConversationId, activeConversationTitle, snapshot, now, now)
            conversations.add(created)
        }
        AiTermuxPrefs.saveConversations(ctx, conversations.toList())
        AiTermuxPrefs.setActiveConversationId(ctx, activeConversationId)
    }

    /** 新建一个空白对话并切换为当前对话。 */
    fun newConversation(ctx: Context) {
        persistConversations(ctx)
        val now = System.currentTimeMillis()
        val id = "conv_$now"
        val title = "$DEFAULT_CONVERSATION_TITLE · ${conversations.size}"
        activeConversationId = id
        activeConversationTitle = title
        conversations.add(AiConversation(id, title, emptyList(), now, now))
        synchronized(messages) { messages.clear() }
        AiTermuxPrefs.setActiveConversationId(ctx, id)
    }

    /** 切换到指定对话（先落盘当前对话）。 */
    fun selectConversation(ctx: Context, id: String) {
        persistConversations(ctx)
        val target = conversations.firstOrNull { it.id == id } ?: return
        activeConversationId = id
        activeConversationTitle = target.title
        synchronized(messages) { messages.clear(); messages.addAll(target.messages) }
    }

    /** 重命名指定对话（标题同步到当前对话展示）。 */
    fun renameConversation(id: String, title: String) {
        val idx = conversations.indexOfFirst { it.id == id }
        if (idx < 0) return
        val trimmed = title.ifBlank { DEFAULT_CONVERSATION_TITLE }
        conversations[idx] = conversations[idx].copy(title = trimmed)
        if (id == activeConversationId) activeConversationTitle = trimmed
        val now = getApplication<android.app.Application>()
        AiTermuxPrefs.saveConversations(now, conversations.toList())
    }

    /** 删除指定对话；若删除的是当前对话则回退到默认「Termux Agent」，并确保至少保留一个对话。 */
    fun deleteConversation(ctx: Context, id: String) {
        val idx = conversations.indexOfFirst { it.id == id }
        if (idx < 0) return
        conversations.removeAt(idx)
        if (activeConversationId == id) {
            val fallback = conversations.firstOrNull { it.id == DEFAULT_CONVERSATION_ID }
                ?: conversations.firstOrNull()
            if (fallback == null) {
                val now = System.currentTimeMillis()
                val def = AiConversation(DEFAULT_CONVERSATION_ID, DEFAULT_CONVERSATION_TITLE, emptyList(), now, now)
                conversations.add(def)
                activeConversationId = DEFAULT_CONVERSATION_ID
                activeConversationTitle = DEFAULT_CONVERSATION_TITLE
                synchronized(messages) { messages.clear() }
            } else {
                // 不能走 selectConversation：它开头的 persistConversations 会发现
                // activeConversationId（刚删掉的这个）已不在列表中，转而把当前消息
                // 快照作为一个新对话重新 add 回列表并写盘——删除被"复活"，
                // 表现为要删两次才生效。这里先内联切状态，删完只落盘一次。
                activeConversationId = fallback.id
                activeConversationTitle = fallback.title
                synchronized(messages) { messages.clear(); messages.addAll(fallback.messages) }
            }
        }
        persistConversations(ctx)
    }


    private suspend fun loadMemoryMd(context: Context) {
        try {
            val memoryFile = File("/data/data/com.termux/files/home/.ai_memory/MEMORY.md")
            if (memoryFile.exists()) {
                val content = memoryFile.readText()
                AiTermuxPrefs.setMemory(context, content)
            }
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        super.onCleared()
        // 注意：这里**不能**取消 AgentChatSession —— 离开对话页时 ViewModel 必然被清，
        // 而对话要在后台继续跑到完成。对话协程由进程级 AgentChatSession.scope 持有。
        if (bound) {
            runCatching { getApplication<android.app.Application>().unbindService(serviceConn) }
        }
    }

    fun updateConfig(newConfig: AiTermuxConfig) {
        val configured = if (newConfig.providerConfig.provider == "local") {
            AiLocalModel.isLocalModelReady()
        } else {
            newConfig.providerConfig.apiKey.isNotBlank()
        }
        config = newConfig.copy(isConfigured = configured)
        AiTermuxPrefs.saveConfig(getApplication(), config)
    }

    /** 当前进行中的生成任务。「停止」时真正取消协程，而不只是置标志位 */
    private var generationJob: kotlinx.coroutines.Job?
        get() = AgentChatSession.generationJob
        set(value) { AgentChatSession.generationJob = value }

    /**
     * 在**进程级** scope 中执行一个对话回合。
     *
     * 这里刻意不用 `viewModelScope`：它绑定 Activity 的 ViewModelStore，
     * 用户离开对话页（finish）时 ViewModel 被 onCleared，viewModelScope 随即取消，
     * 正在跑的对话会被强杀。改用 [AgentChatSession.scope] 后，页面销毁不再中断执行；
     * 同一进程内重新进入对话页会拿到同一份状态，继续观察流式输出。
     */
    private fun runInScope(block: suspend () -> Unit): kotlinx.coroutines.Job {
        return AgentChatSession.scope.launch(exceptionHandler) {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 用户主动停止，不属于错误
                throw e
            } catch (e: Exception) {
                android.util.Log.e("AiTermux", "未捕获异常", e)
                isLoading = false
                val ctx = getApplication<android.app.Application>()
                synchronized(messages) {
                    messages.add(ChatMessage(
                        role = "assistant",
                        content = "⚠️ 执行出错",
                        errorMessage = "操作失败: ${e.message ?: "未知错误"}"
                    ))
                }
                persistConversations(ctx)
            }
        }
    }

    fun sendUserMessage(text: String) {
        val ctx = getApplication<android.app.Application>()
        if (text.isBlank()) return

        // ===== 自动会话压缩 =====
        runInScope {
            checkAndCompressMessages(ctx)
        }

        val userMsg = ChatMessage(role = "user", content = text)
        synchronized(messages) { messages.add(userMsg) }
        persistConversations(ctx)

        generationJob = runInScope {
            isLoading = true
            LiveUpdateState.agentStart()
            try {
                processUserMessage(ctx, text)
            } finally {
                isLoading = false
                LiveUpdateState.agentStop()
                persistConversations(ctx)
            }
        }
    }

    /** 检查并压缩会话历史（如果消息太多） */
    private suspend fun checkAndCompressMessages(ctx: Context) {
        val threshold = AiTermuxPrefs.getCompressThreshold(ctx)
        synchronized(messages) {
            if (messages.size <= threshold) return
        }
        try {
            val result = compressMessages(ctx)
            if (result != null) {
                android.util.Log.i("AiTermux", "会话压缩完成: ${result.keptRecent} 条保留，摘要长度 ${result.summary.length}")
                // 压缩后重新保存
                persistConversations(ctx)
            }
        } catch (e: Exception) {
            android.util.Log.e("AiTermux", "会话压缩失败（忽略，继续正常流程）", e)
        }
    }

    /** 压缩会话历史：调用在线模型生成摘要，用摘要替换旧消息 */
    private suspend fun compressMessages(ctx: Context): CompressResult? {
        val threshold = AiTermuxPrefs.getCompressThreshold(ctx)
        val keepRecent = AiTermuxPrefs.getCompressKeepRecent(ctx)
        val msgSnapshot = synchronized(messages) { messages.toList() }
        if (msgSnapshot.size <= threshold) return null

        // 将旧消息（排除最近的 keepRecent 条）转为对话格式
        val keepFrom = msgSnapshot.size - keepRecent
        if (keepFrom <= 0) return null
        val oldMsgs = msgSnapshot.subList(0, keepFrom)

        // 构建在线模型请求
        val cfg = AiTermuxPrefs.getFallbackOnlineConfig(ctx)
        if (cfg.apiKey.isBlank() || cfg.baseUrl.isBlank()) {
            // 没有在线配置，直接截断（保留最近的消息）
            synchronized(messages) {
                val toRemove = messages.size - keepRecent
                if (toRemove > 0) {
                    repeat(toRemove) { messages.removeAt(0) }
                    messages.add(0, ChatMessage(
                        role = "assistant",
                        content = "📎 历史会话已自动压缩（无在线模型可用，直接截断到最近 $keepRecent 条）"
                    ))
                }
            }
            return CompressResult(summary = "（无在线模型，直接截断）", keptRecent = keepRecent)
        }

        val providerCfg = AiProviderConfig(
            provider = "custom",
            apiKey = cfg.apiKey,
            apiBaseUrl = cfg.baseUrl,
            model = cfg.model,
            temperature = cfg.temperature
        )

        val systemPrompt = """你是一个 AI 对话历史压缩助手。请将以下 AI 与用户的对话历史压缩成一段简洁的摘要。

要求：
1. 保留所有关键任务、决定、重要信息和技能执行结果
2. 去除对话过程中的寒暄、重复、无关内容
3. 保持时间顺序
4. 用中文输出
5. 摘要控制在 500-1000 字以内"""

        val historyText = oldMsgs.mapIndexed { i, m ->
            val roleLabel = when (m.role) { "user" -> "用户"; "assistant" -> "AI"; else -> m.role }
            "[$i] **$roleLabel**: ${m.content.take(500)}"
        }.joinToString("\n\n")

        val compressMsgs = listOf(
            OpenAiMessage("system", systemPrompt),
            OpenAiMessage("user", "请压缩以下对话历史：\n\n$historyText")
        )

        val resp = runCatching { AiApiClient.chat(ctx, providerCfg, compressMsgs) }.getOrNull()
        val summary = resp?.choices?.firstOrNull()?.message?.content?.trim().orEmpty()

        if (summary.isBlank()) return null

        // 执行压缩：移除旧消息，在开头插入摘要
        synchronized(messages) {
            val toRemove = messages.size - keepRecent
            if (toRemove > 0) {
                repeat(toRemove) { messages.removeAt(0) }
                messages.add(0, ChatMessage(
                    role = "assistant",
                    content = "📎 历史会话自动压缩摘要：\\n\\n$summary\\n\\n（以上是之前的对话摘要，以下是最近的对话）"
                ))
            }
        }

        return CompressResult(summary = summary, keptRecent = keepRecent)
    }

    /** 压缩结果数据类 */
    data class CompressResult(val summary: String, val keptRecent: Int)

    /** 提交对 ASK_USER 卡片的回答 */
    fun submitAnswer(messageId: String, answer: String) {
        val ctx = getApplication<android.app.Application>()
        val idx = messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val old = messages[idx]
        val card = old.skillCard ?: return
        if (card.skillType != SkillType.ASK_USER) return
        synchronized(messages) {
            messages[idx] = old.copy(
                skillCard = card.copy(status = SkillStatus.COMPLETED, askAnswer = answer)
            )
        }
        val userMsg = ChatMessage(role = "user", content = "[用户回答] ${card.askQuestion}\n回答：$answer")
        synchronized(messages) { messages.add(userMsg) }
        persistConversations(ctx)

        generationJob = runInScope {
            isLoading = true
            LiveUpdateState.agentStart()
            try {
                processAiTurn(ctx, "[用户回答] ${card.askQuestion}\n回答：$answer")
            } finally {
                isLoading = false
                LiveUpdateState.agentStop()
                persistConversations(ctx)
            }
        }
    }

    /** 确认危险操作，进入二次确认流程 */
    fun confirmDangerous(messageId: String) {
        val ctx = getApplication<android.app.Application>()
        val idx = messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val old = messages[idx]
        val card = old.skillCard ?: return
        if (card.skillType != SkillType.CONFIRM_DANGEROUS) return
        val pending = pendingDanger[messageId] ?: return

        // 保存 Agent 待确认状态到 SharedPreferences
        RiskConfirmManager.saveAgentPendingState(ctx, pending.first, pending.second.toString(), messageId)

        // 解析命令并设置弹窗状态，确保在主页能显示二次确认对话框
        val params = runCatching {
            com.google.gson.JsonParser.parseString(pending.second.toString()).asJsonObject
        }.getOrNull()
        // 命令类技能要提取出真正的命令文本，否则风险检测会把「执行命令：xxx」整体当命令而漏判
        val command = params?.let {
            listOf("command", "commands").firstOrNull { key -> it.has(key) }
                ?.let { key -> it.get(key).asString }
        }?.takeIf { it.isNotBlank() } ?: (card.dangerousAction ?: "")

        val detection = RiskCommandDetector.detect(command)
        if (detection.isDangerous) {
            RiskConfirmManager._dialogState.value = RiskConfirmManager.DialogState(
                command = command,
                riskDescription = detection.description,
                riskType = detection.riskType?.displayName ?: "高危操作",
                environmentType = RiskConfirmManager.EnvironmentType.NATIVE,
                isWindowsDiskCommand = detection.isWindowsDiskCommand
            )
            RiskConfirmManager.startCountdown()
        }

        // 60 秒超时自动拒绝（走取消逻辑，恢复 Agent 会话）
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val prefs = ctx.getSharedPreferences(RiskConfirmManager.PREFS_NAME, Context.MODE_PRIVATE)
            val action = prefs.getString(RiskConfirmManager.KEY_AGENT_PENDING_ACTION, null)
            val result = prefs.getString(RiskConfirmManager.KEY_AGENT_PENDING_RESULT, null)
            if (action != null && result == null) {
                // 超时未处理，自动拒绝
                prefs.edit().putString(RiskConfirmManager.KEY_AGENT_PENDING_RESULT, RiskConfirmManager.RESULT_DENIED).apply()
                RiskConfirmManager._dialogState.value = null
                RiskConfirmManager.stopCountdown()
                // 导航回 AiTermuxActivity 处理拒绝结果
                val intent = Intent(ctx, AiTermuxActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
            }
        }, 60000L)

        synchronized(messages) {
            messages[idx] = old.copy(
                skillCard = card.copy(status = SkillStatus.RUNNING, title = "等待二次确认…")
            )
        }
        persistConversations(ctx)

        // 跳转到主页进行二次确认
        val intent = Intent(ctx, com.termux.app.MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    /** 执行已确认的危险操作（从主页返回后调用） */
    fun executeConfirmedSkill(
        messageId: String,
        skillType: String,
        params: com.google.gson.JsonObject
    ) {
        val ctx = getApplication<android.app.Application>()
        // 清理 pendingDanger
        pendingDanger.remove(messageId)
        val idx = messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val old = messages[idx]
        val card = old.skillCard ?: return

        synchronized(messages) {
            messages[idx] = old.copy(
                skillCard = card.copy(status = SkillStatus.RUNNING, title = "正在执行…")
            )
        }
        persistConversations(ctx)

        generationJob = runInScope {
            isLoading = true
            LiveUpdateState.agentStart()
            try {
                // 跳过风险确认：用户已在对话框中确认过
                RiskConfirmManager.setSkipRiskCheck(true)
                val svc = termuxService
                val result = SkillExecutor.executeSkill(
                    ctx, svc, skillType, params
                )
                val resultCard = result.skillCard ?: SkillCardData(
                    skillType = try { SkillType.valueOf(skillType) } catch (_: Exception) { SkillType.RUN_COMMAND },
                    title = if (result.success) "执行成功" else "执行失败",
                    description = result.message,
                    status = if (result.success) SkillStatus.COMPLETED else SkillStatus.FAILED
                )
                synchronized(messages) {
                    val idx2 = messages.indexOfFirst { it.id == messageId }
                    if (idx2 >= 0) {
                        messages[idx2] = messages[idx2].copy(
                            skillCard = resultCard,
                            content = if (result.success) "" else "⚠️ 执行出错"
                        )
                    }
                }
                persistConversations(ctx)
                continueAfterSkill(ctx, resultCard, result.message)
            } finally {
                // 恢复风险确认标志
                RiskConfirmManager.setSkipRiskCheck(false)
                isLoading = false
                LiveUpdateState.agentStop()
                persistConversations(ctx)
            }
        }
    }

    /** 取消已拒绝的危险操作（从主页返回后调用） */
    fun cancelRejectedSkill(messageId: String) {
        val ctx = getApplication<android.app.Application>()
        // 清理 pendingDanger
        pendingDanger.remove(messageId)
        val idx = messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val old = messages[idx]
        val card = old.skillCard ?: return

        synchronized(messages) {
            messages[idx] = old.copy(
                skillCard = card.copy(
                    status = SkillStatus.FAILED,
                    title = "已取消",
                    description = "二次确认未通过，用户取消了该危险操作"
                )
            )
        }
        persistConversations(ctx)

        generationJob = runInScope {
            isLoading = true
            LiveUpdateState.agentStart()
            try {
                processAiTurn(ctx, "[用户在二次确认中拒绝了危险操作] ${card.dangerousAction ?: card.title}，用户选择不执行。")
            } finally {
                isLoading = false
                LiveUpdateState.agentStop()
                persistConversations(ctx)
            }
        }
    }

    /** 取消危险操作 */
    fun cancelDangerous(messageId: String) {
        val ctx = getApplication<android.app.Application>()
        val idx = messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val old = messages[idx]
        val card = old.skillCard ?: return
        if (card.skillType != SkillType.CONFIRM_DANGEROUS) return
        pendingDanger.remove(messageId)
        synchronized(messages) {
            messages[idx] = old.copy(
                skillCard = card.copy(
                    status = SkillStatus.FAILED,
                    title = "已取消",
                    description = "用户取消了该危险操作"
                )
            )
        }
        persistConversations(ctx)

        generationJob = runInScope {
            isLoading = true
            LiveUpdateState.agentStart()
            try {
                processAiTurn(ctx, "[用户取消了危险操作] ${card.dangerousAction ?: card.title}，用户选择不执行。")
            } finally {
                isLoading = false
                LiveUpdateState.agentStop()
                persistConversations(ctx)
            }
        }
    }

    // 待执行的危险操作：messageId -> (skillType, params)
    private val pendingDanger = mutableMapOf<String, Pair<String, JsonObject>>()

    // 重复操作确认：messageId -> 用户选择（true=继续 / false=取消）。执行循环在遇到已执行过的
    // 重复技能时挂起等待用户决定，按钮回调通过 complete() 唤醒。
    private val pendingDupConfirm = mutableMapOf<String, CompletableDeferred<Boolean>>()

    /** 获取待执行的危险操作（用于从主页返回后恢复执行） */
    fun getPendingDanger(messageId: String): Pair<String, JsonObject>? = pendingDanger[messageId]

    /** 用户在重复操作确认卡片中选择「继续」：唤醒挂起的执行循环，照常执行该技能 */
    fun confirmDuplicate(messageId: String) {
        pendingDupConfirm[messageId]?.complete(true)
    }

    /** 用户在重复操作确认卡片中选择「取消」：唤醒挂起的执行循环，跳过该技能（走原跳过逻辑） */
    fun cancelDuplicate(messageId: String) {
        pendingDupConfirm[messageId]?.complete(false)
    }


    private suspend fun processUserMessage(ctx: Context, userText: String) {
        val manualPaw = AgentPawPrefs.manualMode.value
        val autoDelegate = !manualPaw &&
            AgentPawPrefs.isAutoSwitchEnabled(ctx) &&
            AgentPawEngine.canUseAgentPaw(ctx) &&
            AgentPawEngine.shouldAutoDelegate(ctx, userText)
        if (manualPaw || autoDelegate) {
            processAgentPawTurn(ctx, userText, autoDelegated = autoDelegate)
        } else {
            processAiTurn(ctx, userText)
        }
    }

    /** AgentPaw 引擎装配较重（PhoneController/技能表），VM 级缓存复用 */
    private val pawEngineParts by lazy {
        val appCtx = getApplication<android.app.Application>()
        AgentPawEngine.Parts(
            // 0.3.1 起客户端默认拒绝明文 HTTP，必须按用户设置下发传输策略
            llmClient = AgentPawEngine.buildLlmClient(appCtx),
            toolRegistry = AgentPawEngine.buildToolRegistry(appCtx),
        )
    }

    /**
     * AgentPaw 回合：由 agentpaw-core 的 Agent 循环接管（手机操控/沙盒脚本/Web 搜索），
     * LLM 连接沿用 Termux Agent 配置。自动切换场景在任务完成后下一条消息即回到
     * Termux Agent 模式（本函数无状态，模式由调用方逐条判定）。
     */
    private suspend fun processAgentPawTurn(ctx: Context, userText: String, autoDelegated: Boolean) {
        val llmConfig = AgentPawEngine.buildLlmConfig(ctx)
        if (llmConfig?.isUsable != true) {
            // 本地模型 / 连接信息缺失时无法桥接 AgentPaw（只支持 OpenAI 兼容端点）
            android.widget.Toast.makeText(
                ctx, "AgentPaw 需要在线模型（当前为本地模型或配置不完整），已回退 Termux Agent",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            processAiTurn(ctx, userText)
            return
        }

        cancelled = false
        val history: List<PawMessage> = synchronized(messages) {
            messages.dropLast(1)
                .filter { (it.role == "user" || it.role == "assistant") && it.errorMessage == null && it.content.isNotBlank() }
                .map { msg ->
                    PawMessage(
                        id = msg.id,
                        role = if (msg.role == "user") PawMessageRole.USER else PawMessageRole.ASSISTANT,
                        content = msg.content,
                    )
                } + PawMessage(
                id = "paw_user_${System.currentTimeMillis()}",
                role = PawMessageRole.USER,
                content = userText,
            )
        }

        val streamMsgId = "paw_stream_${System.currentTimeMillis()}"
        synchronized(messages) {
            messages.add(ChatMessage(id = streamMsgId, role = "assistant", content = ""))
        }
        isStreaming = true

        // 工具执行轨迹逐行追加进消息正文，让用户看到 AgentPaw 的操作过程
        val toolLog = mutableListOf<String>()
        if (autoDelegated) toolLog.add("🐾 检测到手机操控任务，已切换到 AgentPaw 模式")

        // AssistantDelta 是当轮累计内容，工具轮之间会被清零；工具事件时保留最后正文避免闪断
        var lastBody = ""

        fun renderBody(body: String): String =
            ((if (toolLog.isEmpty()) "" else toolLog.joinToString("\n") + "\n\n") + body).trim()

        fun updateStream(body: String, error: String? = null) {
            synchronized(messages) {
                val idx = messages.indexOfFirst { it.id == streamMsgId }
                if (idx >= 0) {
                    messages[idx] = messages[idx].copy(content = renderBody(body), errorMessage = error)
                }
            }
        }

        try {
            // 新一轮开始：清掉上一轮的用户停止标志，并显示可拖拽的停止悬浮按钮；
            // 无悬浮窗权限时库内静默返回 false（返回值仅主线程调用时可信，此处运行于主线程协程）
            AgentAccessibilityService.instance?.clearUserStop()
            AgentStopFloatingButton.show(getApplication()) { cancelGeneration() }

            // 传输安全开关可能在两次对话之间被改动，每回合开始前刷新一次
            AgentPawEngine.syncNetworkPolicy(pawEngineParts.llmClient, ctx)
            val agent = AgentPawEngine.buildAgent(pawEngineParts.llmClient, pawEngineParts.toolRegistry)
            agent.run(
                config = llmConfig,
                history = history,
                isCancelled = { cancelled },
                enableAdaptivePacing = AgentPawEngine.isAdaptivePacingEnabled(ctx),
            ).collect { event ->
                when (event) {
                    is AgentEvent.AssistantDelta -> {
                        lastBody = event.message.content
                        updateStream(lastBody)
                    }
                    is AgentEvent.ToolStarted -> {
                        toolLog.add("⚙ ${event.call.name} ${event.call.arguments.take(80)}")
                        updateStream(lastBody)
                    }
                    is AgentEvent.ToolFinished -> {
                        val brief = event.result.content.take(120)
                        toolLog.add(if (event.result.isError) "✗ ${event.result.name} 失败：$brief" else "✓ ${event.result.name}")
                        updateStream(lastBody)
                    }
                    is AgentEvent.Completed -> updateStream(event.message.content)
                    is AgentEvent.Failed -> updateStream(
                        event.message.content.ifBlank { "AgentPaw 执行出错" },
                        error = event.message.error ?: "AgentPaw 执行出错"
                    )
                    is AgentEvent.Cancelled -> updateStream(event.message.content)
                    // v0.2.0 新增事件：AssistantTurn（assistant 回合结束、即将进入工具调用）
                    // 和 AdaptivePaced（AI 智能步间延时）。我们暂不展示，直接忽略。
                    else -> Unit
                }
            }
        } finally {
            AgentStopFloatingButton.hide()
            isStreaming = false
        }
    }

    /**
     * 一次 AI 回合：发消息给 AI → 流式显示回复 → 执行技能 → 结果回传 AI → 循环
     */
    private suspend fun processAiTurn(ctx: Context, userText: String) {
        cancelled = false
        // 被幻觉拦截的技能卡片（skillType -> params key），用于重输出时去重
        var hallucinatedSkillKeys: Set<String> = emptySet()
        var hallucinatedTotalCount = 0
        var hallucinationRetryCount = 0
        val maxHallucinationRetries = 1
        // 技能执行历史：记录已执行的 skillType:params key，用于检测重复
        val executedHistory = mutableListOf<String>()
        val maxHistorySize = 10
        // 连续相同技能计数，用于检测 AI 陷入技能循环
        var lastSkillKey: String? = null
        var consecutiveSameSkill = 0
        val maxConsecutiveSameSkill = 3
        // AI 文本回复历史：检测纯文本重复（AI 反复回答同样的问题）
        val recentAiReplies = mutableListOf<String>()
        val maxReplyHistory = 5
        var consecutiveSimilarReplies = 0
        val maxConsecutiveSimilarReplies = 3

        // 每轮对话最多迭代次数：防止技能→结果→技能无限循环，上限由「对话参数」设置页控制
        val maxRounds = AiTermuxPrefs.getMaxRounds(ctx)
        // 上下文条数与 maxTokens 由设置页控制
        val contextMessages = AiTermuxPrefs.getContextMessages(ctx)
        val maxTokens = AiTermuxPrefs.getMaxTokens(ctx)

        // 原生 tool calling 的本轮协议消息：user → assistant(tool_calls) → tool 结果 → ...
        // 只在本次 processAiTurn 内维护；历史轮次仍从 UI messages 里的纯文本重建。
        val historyBeforeTurn: List<OpenAiMessage> = synchronized(messages) {
            messages.dropLast(1)
                .filter { (it.role == "user" || it.role == "assistant") && it.content.isNotBlank() }
                .takeLast(contextMessages)
                .map {
                    OpenAiMessage(
                        role = it.role,
                        content = it.content,
                        reasoning_content = if (it.role == "assistant") it.reasoningContent?.takeIf { rc -> rc.isNotBlank() } else null
                    )
                }
        }
        val turnApiMessages = mutableListOf<OpenAiMessage>()
        turnApiMessages.add(OpenAiMessage("user", userText))

        // 构建一次 System Prompt，后续迭代复用
        val baseSystemPrompt = AiTermuxPrefs.buildFullSystemPrompt(ctx)
        // 备用在线模式专用：不含训练教训记忆块
        val baseSystemPromptNoLearned = AiTermuxPrefs.buildFullSystemPrompt(ctx, includeLearnedMemory = false, maxChars = 0)
        // 重试时在完整 Prompt 之上追加纠正要求（保留技能清单，否则模型会凭空造技能名）
        val correctionBlock = """
## 纠正要求（本轮生效）
你刚才的回复存在不规范之处。请不要全部推翻重写，而是：
1. 仔细阅读 [检测到不规范输出] 消息中的问题描述
2. 只纠正有问题的部分，保持之前正确的回复和技能卡片
3. 在纠正位置继续输出剩余内容，不要从头开始
4. 仅使用原生 skill 工具调用 + 一句自然语言说明
5. 不要编造执行结果、不要声称操作已完成、不要添加伪造的结果段落
6. 如果之前被拦截过相同的技能调用，不要重复发起
""".trimIndent()

        for (round in 1..maxRounds) {
            if (cancelled) break

            // 根据用户选择决定使用本地还是在线模型（提前判断，用于选择是否包含教训）
            val forceLocal = config.providerConfig.provider == "local" && useLocalModel
            val forceOnline = config.providerConfig.provider == "local" && !useLocalModel

            // 决定使用的 System Prompt：重试时追加纠正要求；在线模式排除训练教训
            val baseForThisRound = if (forceOnline) baseSystemPromptNoLearned else baseSystemPrompt
            val systemPrompt = if (hallucinationRetryCount > 0) {
                "$baseForThisRound\n\n$correctionBlock"
            } else {
                baseForThisRound
            }
            val apiMsgs = mutableListOf<OpenAiMessage>()
            apiMsgs.add(OpenAiMessage("system", systemPrompt))
            apiMsgs.addAll(historyBeforeTurn)
            apiMsgs.addAll(turnApiMessages)

            // 先放一个空的 assistant 消息用于流式填充
            val streamMsgId = "stream_${System.currentTimeMillis()}_${Math.random()}"
            synchronized(messages) {
                messages.add(
                    ChatMessage(
                        id = streamMsgId,
                        role = "assistant",
                        content = ""
                    )
                )
            }

            isStreaming = true
            var replyText = ""
            var reasoningText = ""
            var rawResponseText = ""
            var streamError: String? = null
            var wasCancelled = false
            var streamFinishReason: String? = null
            var replyToolCalls: List<OpenAiToolCall> = emptyList()

            val providerConfig: AiProviderConfig = if (config.providerConfig.provider == "local" && !useLocalModel) {
                val fb = AiTermuxPrefs.getFallbackOnlineConfig(ctx)
                AiProviderConfig(
                    provider = "custom",
                    apiKey = fb.apiKey,
                    apiBaseUrl = fb.baseUrl,
                    model = fb.model,
                    temperature = fb.temperature,
                    maxTokens = maxTokens
                )
            } else {
                config.providerConfig.copy(maxTokens = maxTokens)
            }

            AiApiClient.chatStream(ctx, providerConfig, apiMsgs, { cancelled }, 
                forceLocal = forceLocal, forceOnline = forceOnline,
                tools = AiTermuxSkillTool.definitions()).collect { chunk ->
                when (chunk) {
                    is StreamChunk.Reasoning -> {
                        reasoningText += chunk.delta
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                messages[idx] = messages[idx].copy(
                                    reasoningContent = reasoningText,
                                    reasoningDone = false,
                                    preparingStatus = null
                                )
                            }
                        }
                    }
                    StreamChunk.ReasoningDone -> {
                        android.util.Log.d("AiTermux", "ReasoningDone received, reasoningLen=${reasoningText.length}")
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                messages[idx] = messages[idx].copy(
                                    reasoningContent = reasoningText,
                                    reasoningDone = true,
                                    preparingStatus = null
                                )
                            }
                        }
                    }
                    is StreamChunk.Prepare -> {
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                val cur = messages[idx]
                                val newDetails = if (!chunk.detailLine.isNullOrBlank()) {
                                    cur.preparingDetails + chunk.detailLine.split("\\n").filter { it.isNotBlank() }
                                } else cur.preparingDetails
                                messages[idx] = cur.copy(
                                    preparingStatus = chunk.status,
                                    preparingDetails = newDetails
                                )
                            }
                        }
                    }
                    is StreamChunk.Content -> {
                        replyText += chunk.delta
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                // 原生 tool calling 下正文就是给用户看的纯文本，不再剥离任何旧式标记
                                val displayText = replyText.trimEnd()
                                messages[idx] = messages[idx].copy(
                                    content = displayText,
                                    preparingStatus = null
                                )
                            }
                        }
                    }
                    is StreamChunk.Done -> {
                        replyText = chunk.fullText
                        // 个别 OpenAI 兼容端点会省略 tool_call id：补齐稳定 id 才能回传 role=tool 结果
                        replyToolCalls = chunk.toolCalls.mapIndexed { index, call ->
                            if (call.id.isNullOrBlank()) {
                                call.copy(id = "call_${round}_${index}_${System.currentTimeMillis()}")
                            } else call
                        }
                        rawResponseText = chunk.rawResponse
                        val finishReason = chunk.finishReason
                        streamFinishReason = finishReason
                        android.util.Log.d("AiTermux", "Done received, contentLen=${chunk.fullText.length}, reasoningLen=${chunk.fullReasoning.length}, rawLen=${chunk.rawResponse.length}, finishReason=$finishReason")
                        if (finishReason == "length") {
                            android.util.Log.w("AiTermux", "AI output truncated due to max_tokens (finish_reason=length)")
                        }
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                messages[idx] = messages[idx].copy(preparingStatus = null, rawResponse = chunk.rawResponse)
                            }
                        }
                    }
                    is StreamChunk.Error -> {
                        streamError = chunk.message
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                messages[idx] = messages[idx].copy(preparingStatus = null)
                            }
                        }
                    }
                    is StreamChunk.Cancelled -> {
                        wasCancelled = true
                    }
                }
            }
            isStreaming = false

// 流结束后，处理消息
            if (wasCancelled) {
                persistConversations(ctx)
                return
            }

            if (streamError != null) {
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = "调用 AI 时出错了",
                            errorMessage = "API 错误：$streamError"
                        )
                    }
                }
                persistConversations(ctx)
                return
            }

            // 如果 finish_reason=length 且只有思考内容被截断，自动续生让 AI 跳过思考直接输出
            if (streamFinishReason == "length" && replyText.isBlank() && reasoningText.isNotBlank()) {
                android.util.Log.w("AiTermux", "AI 思考被截断（finish_reason=length），自动要求跳过思考直接输出")
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            reasoningContent = reasoningText,
                            reasoningDone = true,
                            rawResponse = rawResponseText
                        )
                    }
                }
                persistConversations(ctx)
                // 自动续生：告诉 AI 跳过思考直接输出
                turnApiMessages.add(OpenAiMessage("user", "[你的深度思考因 token 限制被截断了。请跳过思考过程，直接输出最终回复（包括需要的 skill 工具调用）。]"))
                streamFinishReason = null
                continue
            }

            // 如果只有思考内容没有回复文本（非截断原因），中断并保存原始响应用于调试
            if (replyText.isBlank() && replyToolCalls.isEmpty() && reasoningText.isNotBlank()) {
                android.util.Log.e("AiTermux", "AI 思考完成但未输出文本，保存原始响应用于调试")
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = "⚠️ AI 只进行了深度思考，未输出实际回复。点击查看原始 API 响应以供排查。",
                            reasoningContent = reasoningText,
                            reasoningDone = true,
                            rawResponse = rawResponseText
                        )
                    }
                }
                persistConversations(ctx)
                return
            }

            // 如果 finish_reason=length 且有部分内容但被截断，也自动续生
            if (streamFinishReason == "length" && replyText.isNotBlank()) {
                android.util.Log.w("AiTermux", "AI 输出被截断（finish_reason=length, contentLen=${replyText.length}），自动续生")
                // 保存当前已生成的内容到消息
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = replyText.trimEnd(),
                            reasoningContent = reasoningText,
                            reasoningDone = reasoningText.isNotBlank(),
                            rawResponse = rawResponseText
                        )
                    }
                }
                persistConversations(ctx)
                turnApiMessages.add(OpenAiMessage("user", "[你的回复因 token 限制被截断了。请从截断处继续完成剩余内容。]"))
                streamFinishReason = null
                continue
            }

            // 如果流式返回的是空内容（无思考也无回复），显示诊断信息而非静默删除
            if (replyText.isBlank() && replyToolCalls.isEmpty()) {
                android.util.Log.e("AiTermux", "AI returned empty output with no content and no reasoning")
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = "⚠️ AI 未输出任何内容（可能是本地模型推理异常）",
                            errorMessage = "本地模型返回为空，可能原因：模型输出格式不匹配、进程启动失败、或模型文件异常"
                        )
                    }
                }
                persistConversations(ctx)
                return
            }

            // === 解析 API 原生 tool_calls（系统只识别原生调用，旧文本调用格式已全部删除）===
            val parsedCalls = SkillExecutor.parseToolCalls(replyToolCalls)
            val toolCallCount = parsedCalls.size

            // === 假输出检测（通过原生 tool_calls 数量确认本轮是否真的发起了技能调用）===
            val fakeCheck = SkillExecutor.detectFakeOutput(replyText, toolCallCount, ctx)
            val finalViolations = fakeCheck.violations

            if (finalViolations.isNotEmpty()) {
                android.util.Log.e("AiTermux", "检测到 AI 假输出（第${hallucinationRetryCount + 1}次）: $finalViolations")

                // 超过最大重试次数，接受输出
                if (hallucinationRetryCount >= maxHallucinationRetries) {
                    android.util.Log.w("AiTermux", "幻觉重试次数已达上限，接受当前输出")
                    synchronized(messages) {
                        val idx = messages.indexOfFirst { it.id == streamMsgId }
                        if (idx >= 0) {
                            messages[idx] = messages[idx].copy(
                                content = "⚠️ 检测到 AI 输出不规范，但已达重试上限，已接受输出。",
                                isWarning = true
                            )
                        }
                    }
                    persistConversations(ctx)
                    // 继续执行下面的技能解析和执行逻辑，跳过幻觉检测
                    // 不设置 continue，让代码走到下面的正常流程
                } else {
                    // 保存被拦截的技能调用 key，用于重输出时去重
                    hallucinatedSkillKeys = parsedCalls.map { it.dedupeKey }.toSet()
                    hallucinatedTotalCount = parsedCalls.size
                    hallucinationRetryCount++

                    // 替换流式消息为警告
                    synchronized(messages) {
                        val idx = messages.indexOfFirst { it.id == streamMsgId }
                        if (idx >= 0) {
                            messages[idx] = messages[idx].copy(
                                content = "⚠️ 检测到 AI 幻觉输出（${finalViolations.firstOrNull() ?: "违反禁令"}），正在要求重新生成…",
                                isWarning = true
                            )
                        }
                    }
                    persistConversations(ctx)

                    val shortReason = finalViolations.firstOrNull() ?: "违反输出规范"
                    val originalReplyPreview = replyText.take(300) + if (replyText.length > 300) "..." else ""
                    turnApiMessages.add(OpenAiMessage("user", buildString {
                        appendLine("[检测到不规范输出] $shortReason")
                        appendLine()
                        appendLine("以下是你刚才的回复片段：")
                        appendLine("```")
                        appendLine(originalReplyPreview)
                        appendLine("```")
                        appendLine()
                        appendLine("请针对以上问题进行纠正：")
                        appendLine("1. 仔细阅读禁令内容，理解哪里违反了规范")
                        appendLine("2. 只纠正有问题的部分，不要推翻全部内容")
                        appendLine("3. 保持之前正确的回复和技能调用")
                        appendLine("4. 在纠正位置继续输出剩余内容")
                        if (hallucinatedSkillKeys.isNotEmpty()) {
                            appendLine()
                            appendLine("注意：之前检测到 ${hallucinatedTotalCount} 个有问题的技能调用，不要重复发起它们。")
                        }
                    }))
                    continue
                }
            }

            // 更新最终消息（可能包含技能卡片）
            // 注意：以下所有处理仅基于 replyText（实际回复内容），
            // reasoningContent（深度思考）不参与任何检测/解析/执行逻辑
            // 智能完成检测：没有任何原生 tool_calls 即视为回复完毕
            val plainText = replyText.trimEnd()
            val skills = parsedCalls

            // === 去重检查 1：与之前被幻觉拦截的技能调用比较 ===
            val newSkills = mutableListOf<SkillToolCall>()
            val skippedSkills = mutableListOf<SkillToolCall>()

            for (skill in skills) {
                if (skill.dedupeKey in hallucinatedSkillKeys) {
                    skippedSkills.add(skill)
                } else {
                    newSkills.add(skill)
                }
            }

            // === 去重检查 2：与已执行的历史比较，检测 AI 重复执行同一操作 ===
            // 不再自动跳过：改为在执行前询问用户是否继续（见下方执行循环）。
            val trulyNewSkills = mutableListOf<SkillToolCall>()
            val pendingDupKeys = mutableSetOf<String>()
            for (skill in newSkills) {
                val key = skill.dedupeKey
                if (key in executedHistory) {
                    // 已执行过的相同操作：保留到执行列表，但先询问用户是否继续
                    pendingDupKeys.add(key)
                    android.util.Log.w("AiTermux", "AI 试图重复执行已执行的技能: $key（将询问用户）")
                }
                trulyNewSkills.add(skill)
            }

            // 检查连续相同技能，检测 AI 陷入循环
            if (trulyNewSkills.size == 1 && lastSkillKey != null) {
                if (trulyNewSkills[0].dedupeKey == lastSkillKey) {
                    consecutiveSameSkill++
                } else {
                    consecutiveSameSkill = 1
                }
            } else if (trulyNewSkills.isNotEmpty()) {
                consecutiveSameSkill = 1
            }

            if (consecutiveSameSkill >= maxConsecutiveSameSkill) {
                android.util.Log.e("AiTermux", "AI 陷入循环：连续 $consecutiveSameSkill 次输出相同技能 $lastSkillKey")
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = "⚠️ 检测到 AI 陷入循环（连续 $consecutiveSameSkill 次执行相同操作），已自动停止。",
                            isWarning = true
                        )
                    }
                }
                persistConversations(ctx)
                // 用简短消息告诉 AI 不要再重复
                turnApiMessages.add(OpenAiMessage("user", "[系统] 你连续多次发起了相同的技能调用，请直接回答用户的问题，不要重复执行已完成的操作。"))
                // 重置连续计数，防止立即再次触发
                consecutiveSameSkill = 0
                lastSkillKey = null
                continue
            }

            // 用 trulyNewSkills 替换 newSkills 用于后续执行
            val skillsToExecute = trulyNewSkills
            val toolResultMessages = mutableListOf<OpenAiMessage>()

            // 如果有被跳过的卡片，显示提示
            if (skippedSkills.isNotEmpty()) {
                val skipMsg = buildString {
                    append("⚠️ 以下 ${skippedSkills.size} 个操作已被跳过（重复执行）")
                    if (skillsToExecute.isNotEmpty()) append("，将执行其余 ${skillsToExecute.size} 个操作")
                    append("。")
                }
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = skipMsg
                        )
                    }
                }
                // 为每个被跳过的卡片显示"已跳过"卡片，并给对应的 tool_call 回传结果
                for (skippedCall in skippedSkills) {
                    val sk = runCatching { SkillType.valueOf(skippedCall.skillType) }.getOrNull()
                    val skipCard = SkillCardData(
                        skillType = sk ?: SkillType.RUN_COMMAND,
                        title = "已跳过（重复执行）",
                        description = "此操作已在之前的回复中生成，无需重复执行",
                        status = SkillStatus.COMPLETED
                    )
                    val skipId = "skip_${System.currentTimeMillis()}_${Math.random()}"
                    synchronized(messages) {
                        messages.add(
                            ChatMessage(
                                id = skipId,
                                role = "assistant",
                                content = "",
                                skillCard = skipCard
                            )
                        )
                    }
                    toolResultMessages.add(
                        OpenAiMessage(
                            role = "tool",
                            content = "[技能结果] ${skippedCall.skillType} 已跳过：该调用与之前被拦截的技能调用重复，未执行。",
                            tool_call_id = skippedCall.toolCallId
                        )
                    )
                }
                persistConversations(ctx)
            }

            // 更新消息文本
            if (skippedSkills.isEmpty()) {
                synchronized(messages) {
                    val idx = messages.indexOfFirst { it.id == streamMsgId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = plainText.ifBlank { replyText }
                        )
                    }
                }
            }
            persistConversations(ctx)

            // 清理被拦截的技能集合
            hallucinatedSkillKeys = emptySet()
            hallucinatedTotalCount = 0

            // === 文本重复检测：检测 AI 是否在反复输出相同/相似的回答 ===
            // 本轮执行过技能说明任务仍在推进，只有纯文本回复才计入重复检测：多步任务里
            // 每轮的过渡语（"好的，接下来…"）彼此相近，若一并计入会被误判成循环而提前终止
            if (skillsToExecute.isEmpty()) {
                val normalizedReply = plainText.trim().lowercase().replace(Regex("\\s+"), " ")
                if (normalizedReply.length > 20) {
                    // 与历史回复比较相似度
                    val isSimilarToRecent = recentAiReplies.any { prev ->
                        calcTextSimilarity(normalizedReply, prev) > 0.85
                    }
                    if (isSimilarToRecent) {
                        consecutiveSimilarReplies++
                        android.util.Log.w("AiTermux", "AI 文本重复: 连续相似回复 $consecutiveSimilarReplies 次")
                    } else {
                        consecutiveSimilarReplies = 1
                    }
                    recentAiReplies.add(normalizedReply)
                    if (recentAiReplies.size > maxReplyHistory) {
                        recentAiReplies.removeAt(0)
                    }

                    if (consecutiveSimilarReplies >= maxConsecutiveSimilarReplies) {
                        android.util.Log.e("AiTermux", "AI 陷入文本循环：连续 $consecutiveSimilarReplies 次相似回复")
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == streamMsgId }
                            if (idx >= 0) {
                                messages[idx] = messages[idx].copy(
                                    content = plainText.ifBlank { "（AI 重复回答已停止）" } +
                                        "\n\n⚠️ 检测到 AI 陷入重复回答循环（$consecutiveSimilarReplies 次相似回复），已自动停止。",
                                    isWarning = true
                                )
                            }
                        }
                        persistConversations(ctx)
                        return
                    }
                }
            }

            // === 智能终止逻辑 ===
            if (skillsToExecute.isEmpty()) {
                // 无新技能要执行 → 视为回复完成
                // 注：已执行过的重复操作不再自动跳过，改为执行前询问用户（见上面执行循环），
                // 因此这里不再对重复执行做自动告警/终止。
                android.util.Log.d("AiTermux", "AI 回复完成（无技能），终止循环")
                return
            }
            var needsUserInput = false

            for (skill in skillsToExecute) {
                // 停止信号在技能之间也要生效：技能执行可能耗时几十秒，不能等它跑完才判定
                if (cancelled) break

                val skillTypeStr = skill.skillType
                val params = skill.params
                val callId = skill.toolCallId

                // 非法调用（未知工具 / 非法 JSON / 未知技能名）也要回传对应的 tool 结果，避免协议缺项
                if (!skill.isValid) {
                    val invalidMsg = skill.error ?: "技能调用参数不合法"
                    android.util.Log.w("AiTermux", "无效的 skill 工具调用：$invalidMsg")
                    synchronized(messages) {
                        messages.add(
                            ChatMessage(
                                role = "assistant",
                                content = "⚠️ 技能调用无效：$invalidMsg"
                            )
                        )
                    }
                    toolResultMessages.add(
                        OpenAiMessage(
                            role = "tool",
                            content = "[技能结果] 失败：$invalidMsg",
                            tool_call_id = callId
                        )
                    )
                    persistConversations(ctx)
                    continue
                }

                val key = skill.dedupeKey
                // === 重复操作确认：已执行过的相同操作，执行前先询问用户 ===
                var confirmId: String? = null
                var reuseCard = false
                if (key in pendingDupKeys) {
                    val deferred = CompletableDeferred<Boolean>()
                    val cId = "dup_${System.currentTimeMillis()}_${Math.random()}"
                    pendingDupConfirm[cId] = deferred
                    synchronized(messages) {
                        messages.add(
                            ChatMessage(
                                id = cId,
                                role = "assistant",
                                content = "",
                                skillCard = SkillCardData(
                                    skillType = SkillType.CONFIRM_DUPLICATE,
                                    title = "重复操作确认",
                                    description = "该操作与之前执行过的相同，是否继续执行？",
                                    status = SkillStatus.RUNNING
                                )
                            )
                        )
                    }
                    persistConversations(ctx)
                    val approved = try {
                        deferred.await()
                    } finally {
                        pendingDupConfirm.remove(cId)
                    }
                    if (!approved) {
                        // 用户选择取消：走原跳过逻辑，不执行该操作
                        synchronized(messages) {
                            val idx = messages.indexOfFirst { it.id == cId }
                            if (idx >= 0) {
                                messages[idx] = messages[idx].copy(
                                    skillCard = messages[idx].skillCard?.copy(
                                        status = SkillStatus.FAILED,
                                        title = "已跳过（重复执行）",
                                        description = "用户选择不执行该重复操作"
                                    )
                                )
                            }
                        }
                        toolResultMessages.add(
                            OpenAiMessage(
                                role = "tool",
                                content = "[技能结果] ${skillTypeStr} 已跳过：用户选择不执行该重复操作。",
                                tool_call_id = callId
                            )
                        )
                        persistConversations(ctx)
                        continue
                    }
                    // 用户选择继续：复用该卡片作为执行卡片
                    confirmId = cId
                    reuseCard = true
                    synchronized(messages) {
                        val idx = messages.indexOfFirst { it.id == cId }
                        if (idx >= 0) {
                            messages[idx] = messages[idx].copy(
                                skillCard = messages[idx].skillCard?.copy(
                                    status = SkillStatus.RUNNING,
                                    title = "执行技能中…",
                                    description = skillTypeStr
                                )
                            )
                        }
                    }
                }

                val st = runCatching { SkillType.valueOf(skillTypeStr) }.getOrNull()
                val dangerReason = if (st != null) SkillExecutor.checkDangerous(ctx, st, params) else null
                if (dangerReason != null && st != null) {
                    val dangerCard = SkillCardData(
                        skillType = SkillType.CONFIRM_DANGEROUS,
                        title = "危险操作，需要确认",
                        description = dangerReason,
                        status = SkillStatus.RUNNING,
                        dangerousReason = dangerReason,
                        dangerousAction = buildDangerousActionDesc(st, params)
                    )
                    val tempId = "danger_${System.currentTimeMillis()}_${Math.random()}"
                    pendingDanger[tempId] = skillTypeStr to params
                    synchronized(messages) {
                        messages.add(
                            ChatMessage(
                                id = tempId,
                                role = "assistant",
                                content = "",
                                skillCard = dangerCard
                            )
                        )
                    }
                    persistConversations(ctx)
                    needsUserInput = true
                    break
                }

                val runningCard = SkillCardData(
                    skillType = st ?: SkillType.RUN_COMMAND,
                    title = "执行技能中…",
                    description = skillTypeStr,
                    status = SkillStatus.RUNNING
                )
                val tempId = if (reuseCard) confirmId!! else "skill_${System.currentTimeMillis()}_${Math.random()}"
                if (!reuseCard) {
                    synchronized(messages) {
                        messages.add(
                            ChatMessage(
                                id = tempId,
                                role = "assistant",
                                content = "",
                                skillCard = runningCard
                            )
                        )
                    }
                }

                val svc = termuxService
                val result = runCatching {
                    SkillExecutor.executeSkill(ctx, svc, skillTypeStr, params)
                }.getOrElse { e ->
                    SkillExecutionResult(false, "执行异常: ${e.message}")
                }

                val actualSkillType = result.skillCard?.skillType ?: st ?: SkillType.RUN_COMMAND

                // 记录执行的技能 key 到历史，用于检测重复
                val execKey = skill.dedupeKey
                executedHistory.add(execKey)
                if (executedHistory.size > maxHistorySize) {
                    executedHistory.removeAt(0)
                }
                lastSkillKey = execKey

                val resultCard = result.skillCard ?: SkillCardData(
                    skillType = actualSkillType,
                    title = if (result.success) "执行成功" else "执行失败",
                    description = result.message,
                    status = if (result.success) SkillStatus.COMPLETED else SkillStatus.FAILED
                )
                synchronized(messages) {
                    val idx = messages.indexOfLast { it.id == tempId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            content = if (result.success) "" else "⚠️ 执行出错",
                            skillCard = resultCard
                        )
                    }
                }
                if (resultCard.skillType == SkillType.ASK_USER) {
                    needsUserInput = true
                    persistConversations(ctx)
                    break
                }
                toolResultMessages.add(
                    OpenAiMessage(
                        role = "tool",
                        content = buildSkillResultText(resultCard, result.message),
                        tool_call_id = callId
                    )
                )
                persistConversations(ctx)
                withContext(Dispatchers.IO) { kotlinx.coroutines.delay(150) }
            }

            if (needsUserInput || cancelled) {
                return
            }

            // 原生 tool calling 协议：assistant(tool_calls) → 每个 tool_call 对应的 role=tool 结果。
            // 下一次请求把这一组消息原样带上，模型基于真实结果继续推理。
            turnApiMessages.add(
                OpenAiMessage(
                    role = "assistant",
                    content = plainText,
                    tool_calls = replyToolCalls.map { it.copy(index = null) },
                    reasoning_content = reasoningText.takeIf { it.isNotBlank() }
                )
            )
            // tool 结果消息与 assistant.tool_calls 保持同序（部分 OpenAI 兼容端点要求顺序一致）
            val remainingToolResults = toolResultMessages.toMutableList()
            val orderedToolResults = replyToolCalls.mapNotNull { call ->
                val idx = remainingToolResults.indexOfFirst { it.tool_call_id == call.id }
                if (idx >= 0) remainingToolResults.removeAt(idx) else null
            }
            turnApiMessages.addAll(
                if (orderedToolResults.size == replyToolCalls.size) orderedToolResults else toolResultMessages
            )
        }
    }

    /**
     * 计算两个字符串的相似度（基于最长公共子序列比率）
     * 用于检测 AI 是否在反复输出相同/相似的回答
     */
    private fun calcTextSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        // 使用简单的基于词的 Jaccard 相似度 + 子序列比率
        val wordsA = a.split("\\s+".toRegex()).toSet()
        val wordsB = b.split("\\s+".toRegex()).toSet()
        if (wordsA.isEmpty() || wordsB.isEmpty()) return 0.0
        val intersection = wordsA intersect wordsB
        val union = wordsA union wordsB
        val jaccard = intersection.size.toDouble() / union.size.toDouble()
        // 额外检查：较短文本是否是较长文本的子串
        val shorter = if (a.length < b.length) a else b
        val longer = if (a.length < b.length) b else a
        val substringBonus = if (longer.contains(shorter)) 0.3 else 0.0
        return (jaccard + substringBonus).coerceAtMost(1.0)
    }

    private fun buildSkillResultText(card: SkillCardData, defaultMsg: String): String {
        val status = if (card.status == SkillStatus.COMPLETED) "成功" else "失败"
        val output = if (!card.output.isNullOrBlank()) "\n${card.output}" else ""
        val desc = card.description.ifBlank { defaultMsg }
        return "[技能结果] ${card.skillType.name} $status：$desc$output"
    }

    private fun buildDangerousActionDesc(type: SkillType, params: JsonObject): String {
        val command = listOf("command", "commands")
            .firstOrNull { params.has(it) }
            ?.let { params.get(it).asString }
            .orEmpty()
        return when (type) {
            SkillType.RUN_COMMAND -> "执行命令：$command"
            SkillType.CUSTOM_COMMAND -> "执行自定义命令：$command"
            SkillType.RUN_COMMAND_SANDBOX -> "沙箱预演：$command"
            SkillType.COMPILE_CODE -> "执行编译命令：$command"
            SkillType.SUB_AGENT -> "子 Agent 执行：$command"
            SkillType.FILE_DELETE -> "删除：${if (params.has("path")) params.get("path").asString else ""}"
            SkillType.CLOSE_ALL_SESSIONS -> "关闭全部会话"
            SkillType.EXIT_TERMUX -> "退出 Termux"
            else -> type.name
        }
    }

    private suspend fun continueAfterSkill(ctx: Context, card: SkillCardData, defaultMsg: String) {
        val resultText = buildSkillResultText(card, defaultMsg)
        processAiTurn(ctx, resultText)
    }

    /** 清空所有对话历史：删除除默认对话外的全部对话，再清空默认对话内部内容。 */
    fun clearHistory() {
        val ctx = getApplication<android.app.Application>()
        val now = System.currentTimeMillis()
        // 保留默认对话实例（仅清内容），删除所有其他对话
        conversations.removeAll { it.id != DEFAULT_CONVERSATION_ID }
        // 清空默认对话的 messages
        synchronized(messages) { messages.clear() }
        val defaultIdx = conversations.indexOfFirst { it.id == DEFAULT_CONVERSATION_ID }
        if (defaultIdx >= 0) {
            conversations[defaultIdx] = conversations[defaultIdx].copy(
                messages = emptyList(),
                updatedAt = now
            )
        }
        // 确保当前激活对话是默认对话
        activeConversationId = DEFAULT_CONVERSATION_ID
        activeConversationTitle = DEFAULT_CONVERSATION_TITLE
        SkillExecutor.clearTasks()
        persistConversations(ctx)
    }

    /** 重新生成最后一条回复：回退到最后一条用户消息并重发 */
    fun regenerateLast() {
        val lastUserText = synchronized(messages) {
            while (messages.isNotEmpty() && messages.last().role == "assistant") {
                messages.removeAt(messages.lastIndex)
            }
            val idx = messages.indexOfLast { it.role == "user" }
            if (idx < 0) null else messages.removeAt(idx).content
        } ?: return
        val ctx = getApplication<android.app.Application>()
        persistConversations(ctx)
        sendUserMessage(lastUserText)
    }

    fun deleteMessage(messageId: String) {
        val ctx = getApplication<android.app.Application>()
        synchronized(messages) { messages.removeAll { it.id == messageId } }
        persistConversations(ctx)
    }

    /** 导出整段对话为纯文本并调用系统分享 */
    fun exportConversation(context: Context) {
        val snapshot = synchronized(messages) { messages.toList() }
        if (snapshot.isEmpty()) {
            SnackbarHelper.show(context, "当前没有可导出的对话", Snackbar.LENGTH_SHORT)
            return
        }
        val text = buildString {
            appendLine("# Termux Agent 对话记录")
            appendLine()
            for (msg in snapshot) {
                val label = when (msg.role) { "user" -> "用户"; "assistant" -> "AI"; else -> msg.role }
                val body = msg.content.ifBlank { msg.skillCard?.title.orEmpty() }
                if (body.isBlank()) continue
                appendLine("**$label**: $body")
                appendLine()
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_TITLE, "Termux Agent 对话记录")
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "导出对话").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            SnackbarHelper.show(context, "导出失败: ${it.message}", Snackbar.LENGTH_LONG)
        }
    }
}

/** ================================================================ */

@Composable
private fun AiTermuxRoot(vm: AiTermuxViewModel, onBack: () -> Unit) {
    var showSetup by remember { mutableStateOf(false) }
    // null = 对话管理页；非 null = 指定对话 ID 的对话页
    var openConversationId by remember { mutableStateOf<String?>(null) }
    if (!vm.config.isConfigured || showSetup) {
        AiSetupScreen(vm = vm, onBack = {
            if (showSetup) showSetup = false else onBack()
        })
    } else if (openConversationId == null) {
        // 已配置 Agent：从入口进入默认展示对话管理页
        AiConversationManagementScreen(
            vm = vm,
            onBack = onBack,
            onOpenConversation = { id -> openConversationId = id },
            onOpenSetup = { showSetup = true }
        )
    } else {
        AiChatScreen(
            vm = vm,
            conversationId = openConversationId!!,
            onBack = { openConversationId = null },
            onOpenSetup = { showSetup = true }
        )
    }
}

/** -------------------- 配置引导页 -------------------- */

@Composable
private fun AiSetupScreen(vm: AiTermuxViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val isDark = isSystemInDarkTheme()

    var provider by remember { mutableStateOf(vm.config.providerConfig.provider) }
    var apiKey by remember { mutableStateOf(vm.config.providerConfig.apiKey) }
    var baseUrl by remember { mutableStateOf(vm.config.providerConfig.apiBaseUrl) }
    var model by remember { mutableStateOf(vm.config.providerConfig.model) }
    var temperature by remember { mutableStateOf(vm.config.providerConfig.temperature) }
    var customPrompt by remember { mutableStateOf(vm.config.customSystemPrompt) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var availableModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    var modelExpanded by remember { mutableStateOf(false) }

    var llmProfiles by remember { mutableStateOf<List<com.termux.app.compose.LlmProfile>>(emptyList()) }
    var activeProfileId by remember { mutableStateOf<String?>(null) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<com.termux.app.compose.LlmProfile?>(null) }
    var pendingDeleteProfile by remember { mutableStateOf<com.termux.app.compose.LlmProfile?>(null) }

    val modelScope = rememberCoroutineScope()

    // ---- 本地大模型状态 ----
    var downloadingModelId by remember { mutableStateOf<String?>(null) }
    var localProgress by remember { mutableStateOf(0f) }
    var localProgressMsg by remember { mutableStateOf("") }
    var localRefresh by remember { mutableStateOf(0) }
    var localLlamaReady by remember { mutableStateOf(AiLocalModel.isLlamaCppInstalled()) }
    
    // ---- 本地引擎状态 ----
    val settingsScope = rememberCoroutineScope()
    val localEngineType: MutableState<String> = remember { mutableStateOf(AiTermuxPrefs.getLocalEngineType(ctx)) }
    
    // ---- Ollama 状态 ----
    val ollamaInstalled = remember { mutableStateOf(AiOllamaManager.isOllamaInstalled()) }
    val ollamaRunning = remember { mutableStateOf(AiOllamaManager.isOllamaRunning()) }
    val ollamaInstalling = remember { mutableStateOf(false) }
    val ollamaProgress = remember { mutableStateOf(0f) }
    val ollamaProgressMsg = remember { mutableStateOf("") }
    val ollamaModelsList: MutableState<List<String>> = remember { mutableStateOf<List<String>>(AiTermuxPrefs.getInstalledOllamaModels(ctx)) }
    val selectedOllamaModel: MutableState<String> = remember { mutableStateOf(AiTermuxPrefs.getSelectedOllamaModel(ctx)) }
    val ollamaPulling = remember { mutableStateOf(false) }
    val ollamaPullProgress = remember { mutableStateOf(0f) }
    val ollamaPullMsg = remember { mutableStateOf("") }

    LaunchedEffect(Unit) { AiLocalModel.init(ctx) }
    LaunchedEffect(localRefresh) { localLlamaReady = AiLocalModel.isLlamaCppInstalled() }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
            title = "Termux Agent 设置",
            backdrop = glassPage.backdrop,
            scrollBehavior = scrollBehavior,
            navigationIcon = {
                GlassIconButton(onClick = { onBack() }) {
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
                    LaunchedEffect(apiKey, baseUrl, provider) {
                if (provider != "local" && apiKey.isNotBlank() && baseUrl.isNotBlank()) {
                    loadingModels = true
                    modelsError = null
                    val (models, err) = AiApiClient.fetchOnlineModels(baseUrl, apiKey)
                    availableModels = models
                    modelsError = err
                    loadingModels = false
                } else {
                    availableModels = emptyList()
                }
            }

            LaunchedEffect(Unit) {
                llmProfiles = com.termux.app.compose.AiTermuxPrefs.getLlmProfiles(ctx)
                activeProfileId = com.termux.app.compose.AiTermuxPrefs.getActiveLlmProfileId(ctx)
            }

            LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(glassPage.contentModifier)
                // 取景层内铺不透明 Miuix 底色，带区模糊采不到透明（防墨团）
                .background(MiuixTheme.colorScheme.surface)
                .padding(pagePaddingWithoutTop(padding))
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = standaloneContentPadding(padding, top = 16.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            item {
                // Hero 卡
                val gradient = Brush.linearGradient(
                    colors = listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFEC4899))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(gradient)
                        .padding(20.dp)
                ) {
                    Column {
                        Text(
                            text = "🤖 Termux Agent",
                            color = Color.White,
                            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "你的专属 Termux 智能助手",
                            color = Color.White,
                            style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "支持管理终端会话、运行虚拟机、VNC/SSH 连接、文件操作等。只需用自然语言描述你的需求。",
                            color = Color.White.copy(alpha = 0.9f),
                            style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp)
                        )
                    }
                }
            }

            item { SectionTitle("AI 能力说明") }
            item {
                InfoBullet("会话管理", "新建 / 关闭终端会话、退出 Termux")
                InfoBullet("虚拟机", "运行 QEMU with VNC，支持新建配置")
                InfoBullet("远程连接", "VNC 连接、SSH 连接远程机器")
                InfoBullet("文件操作", "列出目录、读取 / 写入 / 删除文件（限 Termux 容器内）")
                InfoBullet("命令执行", "在会话中执行任意命令、通过 pkg 安装软件包")
            }

            item { SectionTitle("1. 选择提供商") }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProviderChip("在线模型", "online", provider, isDark) { provider = it }
                    ProviderChip("本地大模型", "local", provider, isDark) { provider = it }
                }
            }


            if (provider == "local") {
                item { SectionTitle("本地大模型（离线 · 设备端运行）") }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_warning),
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFFFFB300) else Color(0xFFF57C00),
                                    modifier = Modifier.size(20.dp).align(Alignment.CenterVertically)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "资源占用较高",
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFFFFB300) else Color(0xFFF57C00)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "本地大模型在设备端运行，会占用较多内存与电量，推理速度有限。建议在具备充足存储、内存（≥ 2GB 空闲）与散热的设备上使用，下载需数百 MB 至数十 GB 不等。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                                // Llama.cpp 模型列表（仅当选择 llama 引擎时显示）
                if (localEngineType.value == "llama") {
                LOCAL_MODELS.forEach { entry ->
                    item {
                        val scope = rememberCoroutineScope()
                        val installed = remember(localRefresh) { AiLocalModel.isModelInstalled(entry) }
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(entry.displayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                Text(entry.description, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                entry.warning?.let { warn ->
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier.fillMaxWidth()
                                            .background(MiuixTheme.colorScheme.error.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "⚠ " + warn,
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.error,
                                            lineHeight = 14.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                if (downloadingModelId == entry.id) {
                                    if (localProgress in 0f..1f) {
                                        LinearProgressIndicator(progress = localProgress, modifier = Modifier.fillMaxWidth())
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(localProgressMsg, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                } else if (installed) {
                                    Text(
                                        text = "已安装 · 已配置",
                                        fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                } else {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                downloadingModelId = entry.id
                                                localProgress = 0f
                                                localProgressMsg = "正在准备下载…"
                                                val ok = AiLocalModel.downloadModel(entry) { p, msg ->
                                                    localProgress = p
                                                    localProgressMsg = msg
                                                }
                                                if (ok) {
                                                    localProgress = 1f
                                                    localProgressMsg = "模型下载完成，已自动配置"
                                                    // 关键：持久化选中的模型 ID，否则 getSelectedModel() 返回 null → isLocalModelReady()=false → 入口跳回设置页
                                                    AiLocalModel.setSelectedModelId(entry.id)
                                                    val cfg = AiTermuxConfig(
                                                        providerConfig = AiProviderConfig(
                                                            provider = "local", apiKey = "", apiBaseUrl = "",
                                                            model = entry.displayName, temperature = temperature,
                                                            localModelId = entry.id
                                                        ),
                                                        customSystemPrompt = customPrompt
                                                    )
                                                    vm.updateConfig(cfg)
                                                } else {
                                                    SnackbarHelper.show(ctx, "下载失败：" + localProgressMsg, Snackbar.LENGTH_LONG, null)
                                                }
                                                downloadingModelId = null
                                                localRefresh++
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                                    ) {
                                        Text(
                                            text = run {
                                                val sizeB = entry.sizeBytes
                                                val sizeStr = when {
                                                    sizeB >= 1024L * 1024L * 1024L -> "%.1f GB".format(sizeB.toFloat() / (1024L * 1024L * 1024L))
                                                    sizeB >= 1024L * 1024L -> "%.1f MB".format(sizeB.toFloat() / (1024L * 1024L))
                                                    else -> "${sizeB / 1024} KB"
                                                }
                                                "下载并配置（约 $sizeStr）"
                                            },
                                            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }

                // 本地推理引擎选择
                item { SectionTitle("本地推理引擎") }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("选择本地推理引擎", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    text = "Llama.cpp",
                                    selected = localEngineType.value == "llama",
                                    onClick = {
                                        localEngineType.value = "llama"
                                        AiTermuxPrefs.setLocalEngineType(ctx, "llama")
                                    }
                                )
                                FilterChip(
                                    text = "Ollama",
                                    selected = localEngineType.value == "ollama",
                                    onClick = {
                                        localEngineType.value = "ollama"
                                        AiTermuxPrefs.setLocalEngineType(ctx, "ollama")
                                        // 切换到 Ollama 时，自动选择已安装的第一个模型
                                        // 如果没有已选择的模型，尝试从已安装列表中选择
                                        if (selectedOllamaModel.value.isBlank()) {
                                            val installedModels = AiTermuxPrefs.getInstalledOllamaModels(ctx)
                                            if (installedModels.isNotEmpty()) {
                                                selectedOllamaModel.value = installedModels.first()
                                                AiTermuxPrefs.setSelectedOllamaModel(ctx, installedModels.first())
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Ollama 配置区域
                if (localEngineType.value == "ollama") {
                    item { SectionTitle("Ollama 模型") }
                    
                    // Ollama 安装状态
                    item {
                        // 使用顶层定义的 ollama 状态变量
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Ollama 状态", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                    Spacer(Modifier.width(8.dp))
                                    if (ollamaInstalled.value) {
                                        Text(
                                            text = if (ollamaRunning.value) "● 运行中" else "○ 已安装（未启动）",
                                            fontSize = 12.sp,
                                            color = if (ollamaRunning.value) Color(0xFF16A34A) else MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        )
                                    } else {
                                        Text(
                                            text = "○ 未安装",
                                            fontSize = 12.sp,
                                            color = Color(0xFFDC2626)
                                        )
                                    }
                                }
                                
                                if (ollamaInstalling.value) {
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(progress = ollamaProgress.value, modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(6.dp))
                                    Text(ollamaProgressMsg.value, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                } else if (!ollamaInstalled.value) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Ollama 是一个轻量级本地大模型运行器，支持多种开源模型。点击下方按钮自动安装。",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            settingsScope.launch {
                                                ollamaInstalling.value = true
                                                ollamaProgress.value = 0f
                                                ollamaProgressMsg.value = "正在准备 Ollama 安装…"
                                                val ok = AiOllamaManager.installOllama { p, msg ->
                                                    ollamaProgress.value = p
                                                    ollamaProgressMsg.value = msg
                                                }
                                                ollamaInstalling.value = false
                                                ollamaInstalled.value = AiOllamaManager.isOllamaInstalled()
                                                if (ok) {
                                                    SnackbarHelper.show(ctx, "Ollama 安装成功", Snackbar.LENGTH_SHORT, null)
                                                } else {
                                                    SnackbarHelper.show(ctx, "Ollama 安装失败", Snackbar.LENGTH_LONG, null)
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                                    ) {
                                        Text("安装 Ollama", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                settingsScope.launch {
                                                    if (ollamaRunning.value) {
                                                        AiOllamaManager.stopOllamaService()
                                                        ollamaRunning.value = false
                                                    } else {
                                                        val ok = AiOllamaManager.startOllamaService()
                                                        ollamaRunning.value = ok
                                                        if (ok) {
                                                            SnackbarHelper.show(ctx, "Ollama 服务已启动", Snackbar.LENGTH_SHORT, null)
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (ollamaRunning.value) "停止服务" else "启动服务")
                                        }
                                        Button(
                                            onClick = {
                                                settingsScope.launch {
                                                        val installedModels = AiOllamaManager.getInstalledModels()
                                                        AiTermuxPrefs.saveInstalledOllamaModels(ctx, installedModels)
    SnackbarHelper.show(ctx, "已刷新模型列表", Snackbar.LENGTH_SHORT, null)
                                                    }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("刷新列表")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    
                    // Ollama 模型列表
                    if (!ollamaInstalled.value) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Ollama 尚未安装", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Ollama 是一个轻量级本地大模型运行器。请先安装 Ollama，然后下载所需模型。",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            settingsScope.launch {
                                                ollamaInstalling.value = true
                                                ollamaProgress.value = 0f
                                                ollamaProgressMsg.value = "正在准备 Ollama 安装…"
                                                val ok = AiOllamaManager.installOllama { p, msg ->
                                                    ollamaProgress.value = p
                                                    ollamaProgressMsg.value = msg
                                                }
                                                ollamaInstalling.value = false
                                                ollamaInstalled.value = AiOllamaManager.isOllamaInstalled()
                                                if (ok) {
                                                    SnackbarHelper.show(ctx, "Ollama 安装成功", Snackbar.LENGTH_SHORT, null)
                                                } else {
                                                    SnackbarHelper.show(ctx, "Ollama 安装失败", Snackbar.LENGTH_LONG, null)
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("安装 Ollama")
                                    }
                                }
                            }
                        }
                    }
                    
                    // Always show models list so users can browse available models
                    OLLAMA_MODELS.forEach { ollamaEntry ->
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(ollamaEntry.displayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                                Text(ollamaEntry.description, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = ollamaEntry.sizeDescription,
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selectedOllamaModel.value == ollamaEntry.ollamaModelName) 
                                                            MiuixTheme.colorScheme.primary 
                                                        else MiuixTheme.colorScheme.surfaceVariant
                                                    )
                                                    .clickable {
                                                        selectedOllamaModel.value = ollamaEntry.ollamaModelName
                                                        AiTermuxPrefs.setSelectedOllamaModel(ctx, ollamaEntry.ollamaModelName)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selectedOllamaModel.value == ollamaEntry.ollamaModelName) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(12.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.White)
                                                    )
                                                }
                                            }
                                        }
                                        
                                        val installedList = ollamaModelsList.value
                                        val isInstalled = installedList.contains(ollamaEntry.ollamaModelName)
                                        
                                        if (ollamaPulling.value && selectedOllamaModel.value == ollamaEntry.ollamaModelName) {
                                            Spacer(Modifier.height(10.dp))
                                            LinearProgressIndicator(progress = ollamaPullProgress.value, modifier = Modifier.fillMaxWidth())
                                            Spacer(Modifier.height(6.dp))
                                            Text(ollamaPullMsg.value, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        } else if (!isInstalled) {
                                            Spacer(Modifier.height(10.dp))
                                            Button(
                                                onClick = {
                                                    settingsScope.launch {
                                                        ollamaPulling.value = true
                                                        ollamaPullProgress.value = 0f
                                                        ollamaPullMsg.value = "正在下载 ${ollamaEntry.displayName}…"
                                                        val ok = AiOllamaManager.pullModel(ollamaEntry.ollamaModelName) { p, msg ->
                                                            ollamaPullProgress.value = p
                                                            ollamaPullMsg.value = msg
                                                        }
                                                        ollamaPulling.value = false
                                                        if (ok) {
                                                            SnackbarHelper.show(ctx, "${ollamaEntry.displayName} 下载完成", Snackbar.LENGTH_SHORT, null)
                                                            // Update installed models list
                                                            val updatedList = AiOllamaManager.getInstalledModels()
                                                            AiTermuxPrefs.saveInstalledOllamaModels(ctx, updatedList)
                                                        } else {
                                                            SnackbarHelper.show(ctx, "模型下载失败", Snackbar.LENGTH_LONG, null)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("下载模型")
                                            }
                                        } else {
                                            Spacer(Modifier.height(10.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "✓ 已下载",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF16A34A),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Button(
                                                    onClick = {
                                                        settingsScope.launch {
                                                            val ok = AiOllamaManager.deleteModel(ollamaEntry.ollamaModelName)
                                                            if (ok) {
                                                                SnackbarHelper.show(ctx, "模型已删除", Snackbar.LENGTH_SHORT, null)
                                                                val updatedList = AiOllamaManager.getInstalledModels()
                                                                AiTermuxPrefs.saveInstalledOllamaModels(ctx, updatedList)
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Text("删除")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                item { Spacer(Modifier.height(8.dp)) }
            }

            if (provider != "local") {
                item { SectionTitle("2. LLM Profile（可选 · 快速切换多模型）") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (llmProfiles.isEmpty()) {
                            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("还没有 LLM Profile", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold))
                                    Spacer(Modifier.height(4.dp))
                                    Text("可以把当前配置保存为 Profile，方便后续快速切换不同模型。",
                                        style = TextStyle(fontSize = 13.sp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                    Spacer(Modifier.height(10.dp))
                                    Button(onClick = { editingProfile = null; showProfileEditor = true },
                                        modifier = Modifier.height(48.dp)) { Text("新建 Profile", fontWeight = FontWeight.Bold) }
                                }
                            }
                        } else {
                            llmProfiles.forEachIndexed { _, prof ->
                                val isActive = activeProfileId == prof.id
                                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(prof.name,
                                                    style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                                    color = if (isActive) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
                                                Spacer(Modifier.height(2.dp))
                                                val providerLabel = if (prof.provider == "openai") "OpenAI" else "OpenAI兼容"
                                                Text("$providerLabel · ${prof.model}",
                                                    style = TextStyle(fontSize = 13.sp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                                if (prof.apiBaseUrl.isNotBlank()) {
                                                    Text(prof.apiBaseUrl,
                                                        style = TextStyle(fontSize = 13.sp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                                }
                                            }
                                            Row {
                                                TextButton(text = "编辑", onClick = { editingProfile = prof; showProfileEditor = true })
                                                TextButton(text = "删除", onClick = { pendingDeleteProfile = prof })
                                            }
                                        }
                                        Text(
                                            text = if (isActive) "当前激活 ✓ · 点击其他 Profile 可切换" else "👆 点击卡片快速切换",
                                            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                            color = if (isActive) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        )
                                    }
                                }
                            }
                            Button(onClick = { editingProfile = null; showProfileEditor = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("＋ 新建 Profile", fontWeight = FontWeight.Bold) }
                        }
                    }
                }

            }

            if (provider == "local") {
            item { SectionTitle("3. 温度 (%.1f)".format(temperature)) }
            item {
                Slider(
                    value = temperature,
                    onValueChange = { temperature = (it * 10).toInt() / 10f },
                    valueRange = 0f..1.6f,
                    steps = 15,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            }

            item { SectionTitle("4. 自定义 System Prompt（可选）") }
            item {
                TextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = "你可以添加自己的要求，例如：'用繁体字回答'、'尽量用一行命令解决' 等",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp),
                    useLabelAsPlaceholder = true,
                    singleLine = false,
                    maxLines = Int.MAX_VALUE
                )
            }

            testResult?.let { msg ->
                item {
                    Text(
                        text = msg,
                        color = if (msg.startsWith("✅")) Color(0xFF16A34A) else Color(0xFFDC2626),
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            item { Spacer(Modifier.height(8.dp)) }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            testing = true
                            testResult = null
                            val cfg = AiProviderConfig(provider, apiKey, baseUrl, model, temperature)
                            vm.viewModelScope.launch {
                                val resp = AiApiClient.chat(
                                    ctx,
                                    cfg,
                                    listOf(
                                        OpenAiMessage("system", "你是测试机器人，只回复 'ok' 一个字，不要加其他任何文字。"),
                                        OpenAiMessage("user", "ping")
                                    )
                                )
                                testResult = if (resp.error != null) {
                                    "❌ 连接失败：${resp.error.message}"
                                } else {
                                    val reply = resp.choices.firstOrNull()?.message?.content ?: ""
                                    if (reply.isNotBlank()) "✅ 连接成功！模型回复：$reply"
                                    else "❌ 返回为空，请检查配置"
                                }
                                testing = false
                            }
                        },
                        enabled = provider != "local" && apiKey.isNotBlank() && !testing,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        colors = ButtonDefaults.buttonColors(
                            color = if (isDark) Color(0xFF424242) else Color(0xFFE0E0E0)
                        )
                    ) {
                        if (testing) top.yukonga.miuix.kmp.basic.CircularProgressIndicator(size = 18.dp, strokeWidth = 2.dp)
                        else Text("测试连接", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (provider == "local") {
                                if (!AiLocalModel.isLocalModelReady()) {
                                    AiLocalModel.resetLocalModelConfigIfConfigured()
                                    testResult = "❌ 请先完成本地大模型的下载与配置"
                                    return@Button
                                }
                                val localCfg = AiTermuxConfig(
                                    providerConfig = AiProviderConfig(
                                        provider = "local", apiKey = "", apiBaseUrl = "",
                                        model = AiLocalModel.getSelectedModel()?.displayName ?: "本地模型",
                                        temperature = temperature,
                                        localModelId = AiLocalModel.getSelectedModelId()
                                    ),
                                    customSystemPrompt = customPrompt,
                                    isConfigured = true
                                )
                                vm.updateConfig(localCfg)
                                SnackbarHelper.show(ctx, "本地大模型已配置，进入对话界面", Snackbar.LENGTH_SHORT, null)
                                return@Button
                            }
                            if (apiKey.isBlank()) {
                                testResult = "❌ 请先填写 API Key"
                                return@Button
                            }
                            val newCfg = AiTermuxConfig(
                                providerConfig = AiProviderConfig(provider, apiKey, baseUrl, model, temperature),
                                customSystemPrompt = customPrompt,
                                isConfigured = true
                            )
                            vm.updateConfig(newCfg)
                            SnackbarHelper.show(ctx, "配置已保存，进入对话界面", Snackbar.LENGTH_SHORT, null)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                    ) {
                        Text("保存并开始使用", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }

        // ---- LLM Profile Editor Dialog ----
        if (showProfileEditor) {
            val ep = editingProfile
            var editName by remember(ep?.id) { mutableStateOf(ep?.name ?: "") }
            var editProvider by remember(ep?.id) { mutableStateOf(ep?.provider ?: "custom") }
            var editKey by remember(ep?.id) { mutableStateOf(ep?.apiKey ?: "") }
            var editUrl by remember(ep?.id) { mutableStateOf(ep?.apiBaseUrl ?: "") }
            var editModel by remember(ep?.id) { mutableStateOf(ep?.model ?: "") }
            var editTemp by remember(ep?.id) { mutableStateOf(ep?.temperature ?: 0.7f) }
            OverlayDialog(
                title = if (ep != null) "编辑 Profile" else "新建 Profile",
                summary = "填写以下信息保存 LLM Profile",
                show = true,
                onDismissRequest = { showProfileEditor = false },
                content = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextField(value = editName, onValueChange = { editName = it },
                            label = "Profile 名称", modifier = Modifier.fillMaxWidth(),
                            useLabelAsPlaceholder = true, singleLine = true)
                        TextField(value = editKey, onValueChange = { editKey = it },
                            label = "API Key", modifier = Modifier.fillMaxWidth(),
                            useLabelAsPlaceholder = true, singleLine = true)
                        TextField(value = editUrl, onValueChange = { editUrl = it },
                            label = "Base URL", modifier = Modifier.fillMaxWidth(),
                            useLabelAsPlaceholder = true, singleLine = true)
                        TextField(value = editModel, onValueChange = { editModel = it },
                            label = "Model", modifier = Modifier.fillMaxWidth(),
                            useLabelAsPlaceholder = true, singleLine = true)
                        Text("温度 %.1f".format(editTemp), style = TextStyle(fontSize = 13.sp))
                        Slider(value = editTemp,
                            onValueChange = { editTemp = (it * 10).toInt() / 10f },
                            valueRange = 0f..1.6f, steps = 15, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(text = "取消", onClick = { showProfileEditor = false },
                                modifier = Modifier.weight(1f))
                            Button(onClick = {
                                if (editName.isBlank()) editName = editModel.ifBlank { editProvider }
                                val profile = (ep?.copy(name = editName, provider = editProvider,
                                    apiKey = editKey, apiBaseUrl = editUrl, model = editModel, temperature = editTemp)
                                    ?: com.termux.app.compose.LlmProfile(name = editName, provider = editProvider,
                                        apiKey = editKey, apiBaseUrl = editUrl, model = editModel, temperature = editTemp))
                                com.termux.app.compose.AiTermuxPrefs.upsertLlmProfile(ctx, profile)
                                llmProfiles = com.termux.app.compose.AiTermuxPrefs.getLlmProfiles(ctx)
                                activeProfileId = profile.id
                                com.termux.app.compose.AiTermuxPrefs.applyLlmProfile(ctx, profile)
                                provider = editProvider; apiKey = editKey
                                baseUrl = editUrl; model = editModel; temperature = editTemp
                                showProfileEditor = false
                                SnackbarHelper.show(ctx, "Profile「${editName}」已保存", Snackbar.LENGTH_SHORT, null)
                            }, modifier = Modifier.weight(1f).height(44.dp),
                                colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)) {
                                Text("保存", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            )
        }

        // ---- 删除确认 Dialog ----
        pendingDeleteProfile?.let { prof ->
            OverlayDialog(
                title = "删除 Profile",
                summary = "确定要删除 Profile「${prof.name}」吗？此操作不可恢复。",
                show = true,
                onDismissRequest = { pendingDeleteProfile = null },
                content = {
                    Row(modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(text = "取消", onClick = { pendingDeleteProfile = null },
                            modifier = Modifier.weight(1f))
                        Button(onClick = {
                            com.termux.app.compose.AiTermuxPrefs.deleteLlmProfile(ctx, prof.id)
                            llmProfiles = com.termux.app.compose.AiTermuxPrefs.getLlmProfiles(ctx)
                            activeProfileId = com.termux.app.compose.AiTermuxPrefs.getActiveLlmProfileId(ctx)
                            val newActive = activeProfileId?.let { id ->
                                llmProfiles.firstOrNull { it.id == id }
                            } ?: llmProfiles.firstOrNull()
                            if (newActive != null) {
                                com.termux.app.compose.AiTermuxPrefs.applyLlmProfile(ctx, newActive)
                                activeProfileId = newActive.id
                                provider = newActive.provider; apiKey = newActive.apiKey
                                baseUrl = newActive.apiBaseUrl; model = newActive.model
                                temperature = newActive.temperature
                            } else {
                                provider = "local"; apiKey = ""; baseUrl = ""
                                model = ""; temperature = 0.7f
                            }
                            pendingDeleteProfile = null
                            SnackbarHelper.show(ctx, "Profile「${prof.name}」已删除", Snackbar.LENGTH_SHORT, null)
                        }, modifier = Modifier.weight(1f).height(44.dp),
                            colors = ButtonDefaults.buttonColors(color = Color(0xFFDC2626))) {
                            Text("删除", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }
    }
}


@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface),
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun InfoBullet(title: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
            Text(desc, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun ProviderChip(label: String, value: String, selected: String, isDark: Boolean, onClick: (String) -> Unit) {
    val sel = selected == value
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (sel) MiuixTheme.colorScheme.primary else if (isDark) Color(0xFF2A2A2A) else Color(0xFFF0F0F0))
            .clickable { onClick(value) }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.White else MiuixTheme.colorScheme.onSurface)
        }
    }
}

/** -------------------- 多会话管理页 -------------------- */

/**
 * 顶栏副标题：与对话页一致的「在线/离线模型 · 模型名」文案。
 */
private fun modelStatusSubtitle(ctx: Context, vm: AiTermuxViewModel): String {
    val isLocal = vm.useLocalModel
    val cfg = vm.config.providerConfig
    val modelName = if (isLocal) {
        cfg.localModelId.ifBlank { "本地模型" }
    } else if (cfg.provider == "local") {
        AiTermuxPrefs.getFallbackOnlineConfig(ctx).model.ifBlank { "在线模型" }
    } else {
        cfg.model.ifBlank { "在线模型" }
    }
    val providerLabel = if (isLocal) "本地模型" else "在线模型"
    return "$providerLabel · $modelName"
}

/**
 * 顶栏副标题单行省略：官方 GlassTopAppBar 的 subtitle Text 没有 maxLines，
 * 超宽会把折叠态顶栏撑高（库侧到 0.9.5-rc05 仍如此）。在传入前按一行宽度
 * 截断并补 …。宽度预算 = 屏宽 − 标题两侧 padding − 导航/动作槽，取值偏保守
 * （宁可早截也不让文本溢出占位），二分查找最大可容纳前缀。
 */
@Composable
private fun oneLineEllipsized(text: String): String {
    if (text.isEmpty()) return text
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val style = MiuixTheme.textStyles.body2
    val measurer = rememberTextMeasurer()
    // 标题 padding 2×16dp + 导航槽 56dp + 动作槽 2×48dp + 安全余量 12dp
    val budgetDp = (screenWidthDp - 196).dp
    if (budgetDp <= 0.dp) return text
    return remember(text, budgetDp, style) {
        with(density) {
            val constraints = Constraints(maxWidth = budgetDp.roundToPx())
            fun fits(candidate: String): Boolean {
                val result: TextLayoutResult = measurer.measure(
                    AnnotatedString(candidate),
                    style = style,
                    softWrap = false,
                    maxLines = 1,
                    constraints = constraints,
                )
                return !result.didOverflowWidth
            }
            if (fits(text)) {
                text
            } else {
                var lo = 0
                var hi = text.length
                while (lo < hi) {
                    val mid = (lo + hi) / 2
                    if (fits(text.take(mid) + "…")) hi = mid else lo = mid + 1
                }
                text.take(lo) + "…"
            }
        }
    }
}

/** 相对时间（刚刚 / N 分钟前 / N 小时前 / N 天前 / 日期）。 */
private fun formatRelativeTime(ts: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - ts
    val min = 60_000L
    val hour = 60 * min
    val day = 24 * hour
    return when {
        diff < min -> "刚刚"
        diff < hour -> "${diff / min} 分钟前"
        diff < day -> "${diff / hour} 小时前"
        diff < 30 * day -> "${diff / day} 天前"
        else -> java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(ts))
    }
}

@Composable
private fun AiConversationManagementScreen(
    vm: AiTermuxViewModel,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenSetup: () -> Unit
) {
    val ctx = LocalContext.current
    // 与设置页等独立页一致：自建取景层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val isDark = isSystemInDarkTheme()

    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    // 默认「Termux Agent」置顶，其余按更新时间倒序
    val ordered = vm.conversations.sortedWith(compareByDescending<AiConversation> { it.id == DEFAULT_CONVERSATION_ID }
        .thenByDescending { it.updatedAt })

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
            title = DEFAULT_CONVERSATION_TITLE,
            backdrop = glassPage.backdrop,
            subtitle = oneLineEllipsized(modelStatusSubtitle(ctx, vm)),
            scrollBehavior = scrollBehavior,
            navigationIcon = {
                GlassIconButton(onClick = { onBack() }) {
                    Icon(
                        imageVector = MiuixIcons.Glass.ChevronBackward,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = MiuixTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    GlassIconButton(onClick = { vm.newConversation(ctx) }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "新建对话",
                            modifier = Modifier.size(24.dp),
                            tint = MiuixTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .then(glassPage.contentModifier)
                    // 取景层内铺不透明 Miuix 底色，带区模糊采不到透明（防墨团）
                    .background(MiuixTheme.colorScheme.surface)
                    .padding(pagePaddingWithoutTop(padding))
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = standaloneContentPadding(padding, top = 16.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    // 新建对话入口卡
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDark) Color(0xFF1C1C1E) else Color.White)
                            .then(Modifier.border(0.5.dp, if (isDark) Color(0xFF2C2C2E) else Color(0xFFE8E8E8), RoundedCornerShape(16.dp)))
                            .clickable { vm.newConversation(ctx) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MiuixTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "新建对话",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
    
                items(ordered, key = { it.id }) { conv ->
                    val preview = conv.messages.lastOrNull()?.content?.lineSequence()?.firstOrNull().orEmpty().ifBlank { "暂无消息" }
                    val isDefault = conv.id == DEFAULT_CONVERSATION_ID
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDark) Color(0xFF1C1C1E) else Color.White)
                            .then(Modifier.border(0.5.dp, if (isDark) Color(0xFF2C2C2E) else Color(0xFFE8E8E8), RoundedCornerShape(16.dp)))
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenConversation(conv.id) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = conv.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    if (isDefault) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "默认",
                                                fontSize = 11.sp,
                                                color = MiuixTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = preview,
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${conv.messages.size} 条消息 · ${formatRelativeTime(conv.updatedAt)}",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            GlassIconButton(
                                onClick = { pendingDeleteId = conv.id },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = "删除对话",
                                    modifier = Modifier.size(20.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
            }
        OverlayDialog(
            show = pendingDeleteId != null,
            onDismissRequest = { pendingDeleteId = null },
            title = "删除对话",
            summary = "将删除该对话的全部内容，此操作不可撤销。",
            content = {
                Row(horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(text = "取消", onClick = { pendingDeleteId = null }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(16.dp))
                    TextButton(
                        text = "删除",
                        onClick = {
                            pendingDeleteId?.let { vm.deleteConversation(ctx, it) }
                            pendingDeleteId = null
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColors(color = Color(0xFFF44336))
                    )
                }
            }
        )
        }
    }
}

/** -------------------- 聊天界面 -------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiChatScreen(vm: AiTermuxViewModel, conversationId: String, onBack: () -> Unit, onOpenSetup: () -> Unit) {
    val ctx = LocalContext.current
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    var inputText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<Triple<String, String, Long>?>(null) }

    // 「更多」玻璃下拉菜单：锚点与开关上提到本屏，弹层挂在根 Box（避免被顶栏裁剪 / 坐标错位）
    val moreAnchor = top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor()
    var showMoreMenu by remember { mutableStateOf(false) }
    var showFullHistoryDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val pawManual by AgentPawPrefs.manualMode.collectAsState()
    // 对话页默认滚到底（最新消息在底），内容 offset=0 但有历史可向上滚；
    // 把 TopAppBarState 的 heightOffset 直接预置到极限负值，首帧即收缩态（小标题 + 玻璃按钮）。
    // 切换对话时重建 state，避免上一个对话的收缩状态"粘"过来。
    val topAppBarState = remember(conversationId) { TopAppBarState(0f, 0f, 0f) }
    val scrollBehavior = MiuixScrollBehavior(state = topAppBarState)

    // 进入后强制把顶栏打到完全收缩态（heightOffsetLimit 在 layout 阶段才被赋值，因此延迟几帧）。
    LaunchedEffect(conversationId) {
        var attempts = 0
        while (attempts < 10 && topAppBarState.heightOffsetLimit == 0f) {
            yield()
            attempts++
        }
        if (topAppBarState.heightOffsetLimit != 0f) {
            topAppBarState.heightOffset = topAppBarState.heightOffsetLimit
        }
    }

    // 进入对话页时，若当前激活对话不是目标对话，则切换（从管理页点进来 / 新建后进入）
    LaunchedEffect(conversationId) {
        if (vm.activeConversationId != conversationId) {
            vm.selectConversation(ctx, conversationId)
        }
    }


    // 文件/图片选择器
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAttachment = resolveAttachment(ctx, uri)
        }
    }

    // -------- 首次进入对话页：提示训练本地模型 --------
    var showFirstTrainHint by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val cfg = AiTermuxPrefs.getConfig(ctx)
        if (cfg.providerConfig.provider == "local" && !AiTermuxPrefs.isTrainHintShown(ctx)) {
            showFirstTrainHint = true
        }
    }

    LaunchedEffect(vm.messages.size, vm.isLoading) {
        if (vm.messages.isNotEmpty()) listState.animateScrollToItem(vm.messages.size - 1)
    }

    // 启动本地推理服务（Ollama 或 Llama）
    LaunchedEffect(vm.config.providerConfig.provider) {
        if (vm.config.providerConfig.provider == "local") {
            val engineType = AiTermuxPrefs.getLocalEngineType(ctx)
            if (engineType == "ollama") {
                // 启动 Ollama 服务
                if (AiOllamaManager.isOllamaInstalled() && !AiOllamaManager.isOllamaRunning()) {
                    android.util.Log.i("AiChatScreen", "Starting Ollama service...")
                    AiOllamaManager.startOllamaService()
                }
            }
            // llama 引擎由 AiLocalModel 自动管理
        }
    }

    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()

    Box {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                AiChatGlassTopBar(
                    vm = vm,
                    scrollBehavior = scrollBehavior,
                    isContentScrolled = listState.canScrollBackward,
                    backdrop = glassPage.backdrop,
                    onBack = onBack,
                    onOpenSetup = onOpenSetup,
                    onNewConversation = { vm.newConversation(ctx) },
                    pawManual = pawManual,
                    moreAnchor = moreAnchor,
                    onMoreOpen = { showMoreMenu = true }
                )
            },
            bottomBar = {
                Column {
                    // 输入区上沿的渐隐过渡，消息从输入器下方滚出时不再是硬切线
                    if (vm.messages.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, MiuixTheme.colorScheme.surface)
                                    )
                                )
                        )
                    }
                    // 模型切换开关（仅当本地模式且配置了备用在线模型时显示）
                    if (vm.shouldShowModelSwitch()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 8.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_terminal),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (vm.useLocalModel) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            Text(
                                text = if (vm.useLocalModel) "本地模型" else "在线模型",
                                style = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = !vm.useLocalModel,
                                onCheckedChange = { vm.updateLocalModelSelection(!it) }
                            )
                        }
                    }
                    // 选中的附件标签
                    pendingAttachment?.let { (fileName, filePath, sizeB) ->
                        val sizeStr = when {
                            sizeB >= 1024 * 1024 -> "%.1f MB".format(sizeB.toFloat() / (1024 * 1024))
                            sizeB >= 1024 -> "%.1f KB".format(sizeB.toFloat() / 1024)
                            else -> "$sizeB B"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_upload),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MiuixTheme.colorScheme.primary
                            )
                            Text(
                                text = fileName,
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sizeStr,
                                style = TextStyle(fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { pendingAttachment = null },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "移除附件",
                                    modifier = Modifier.size(13.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                    // 一体化输入容器：文本区在上、操作行在下，聚焦/输入/执行只变状态不搬入口
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            TextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                label = "需要 Agent 做什么…",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                                useLabelAsPlaceholder = true,
                                singleLine = false,
                                maxLines = 4,
                                colors = TextFieldDefaults.textFieldColors(backgroundColor = Color.Transparent)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 上传按钮
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable { filePickerLauncher.launch(arrayOf("*/*")) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_upload),
                                        contentDescription = "上传文件/图片",
                                        modifier = Modifier.size(19.dp),
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                // 发送 / 停止按钮：三态色随状态过渡
                                val canSend = (inputText.isNotBlank() || pendingAttachment != null) && !vm.isLoading
                                val sendBg by animateColorAsState(
                                    targetValue = when {
                                        vm.isStreaming -> MiuixTheme.colorScheme.onSurface
                                        canSend -> MiuixTheme.colorScheme.primary
                                        else -> MiuixTheme.colorScheme.surfaceContainerHigh
                                    },
                                    animationSpec = tween(
                                        durationMillis = AppMotion.NORMAL,
                                        easing = AppMotion.SoftOut,
                                    ),
                                    label = "send_button_color"
                                )
                                val sendIconTint = when {
                                    vm.isStreaming -> MiuixTheme.colorScheme.surface
                                    canSend -> MiuixTheme.colorScheme.onPrimary
                                    else -> MiuixTheme.colorScheme.onSurfaceVariantActions
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(sendBg)
                                        .appClickable(
                                            enabled = canSend || vm.isStreaming,
                                            pressedScale = 0.88f,
                                        ) {
                                            if (vm.isStreaming) {
                                                vm.cancelGeneration()
                                            } else {
                                                val text = inputText.trim()
                                                if ((text.isNotBlank() || pendingAttachment != null)) {
                                                    val finalMsg = buildString {
                                                        pendingAttachment?.let { (fname, fpath, sz) ->
                                                            val sizeStr = when {
                                                                sz >= 1024 * 1024 -> "%.1fMB".format(sz.toFloat() / (1024 * 1024))
                                                                sz >= 1024 -> "%.1fKB".format(sz.toFloat() / 1024)
                                                                else -> "${sz}B"
                                                            }
                                                            append("📎 附件：$fname（$sizeStr，路径：$fpath）\n")
                                                        }
                                                        if (text.isNotBlank()) append(text)
                                                    }
                                                    vm.sendUserMessage(finalMsg)
                                                    inputText = ""
                                                    pendingAttachment = null
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (vm.isLoading && !vm.isStreaming) {
                                        // miuix 版转圈的绘制几何取 size 参数（默认 30dp），Modifier.size 只管
                                        // Canvas 大小；不传 size 参数，圆弧按 30dp 画会溢出按钮圆罩
                                        top.yukonga.miuix.kmp.basic.CircularProgressIndicator(
                                            size = 16.dp,
                                            strokeWidth = 2.dp
                                        )
                                    } else if (vm.isStreaming) {
                                        Icon(
                                            imageVector = Icons.Rounded.Stop,
                                            contentDescription = "停止生成",
                                            modifier = Modifier.size(14.dp),
                                            tint = sendIconTint
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = "发送",
                                            tint = sendIconTint,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().then(glassPage.contentModifier).background(MiuixTheme.colorScheme.surface)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .padding(pagePaddingWithoutTop(padding)),
                    contentPadding = standaloneContentPadding(padding, top = 12.dp, bottom = 12.dp, start = 16.dp, end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (vm.messages.isEmpty()) {
                        // 空状态：欢迎语 + 建议卡 + 免责声明（Eta 式居中布局）
                        item {
                            Column(modifier = Modifier.fillParentMaxSize()) {
                                Spacer(Modifier.weight(1f))
                                AiChatEmptyState(vm = vm, setInput = { inputText = it })
                                Spacer(Modifier.weight(1f))
                                AiDisclaimerCard()
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    } else {
                        items(vm.messages, key = { it.id }) { msg ->
                            ChatBubble(
                                msg = msg,
                                vm = vm,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(
                                        durationMillis = AppMotion.NORMAL,
                                        easing = AppMotion.SoftOut,
                                    ),
                                    placementSpec = null,
                                    fadeOutSpec = tween(
                                        durationMillis = AppMotion.FAST,
                                        easing = AppMotion.SoftIn,
                                    )
                                )
                            )
                        }

                        if (vm.isLoading && vm.messages.lastOrNull()?.role != "assistant") {
                            item { TypingIndicator() }
                        }
                    }

                    item { Spacer(Modifier.height(10.dp)) }
                }

                // 任务进度浮层：贴在玻璃顶栏下方
                val tasks by SkillExecutor.tasksFlow.collectAsState()
                var showTaskBar by remember { mutableStateOf(true) }
                LaunchedEffect(tasks) {
                    val hasPending = tasks.any { it.status != "done" && it.status != "cancelled" }
                    if (hasPending) showTaskBar = true
                }
                AnimatedVisibility(
                    visible = showTaskBar && tasks.isNotEmpty(),
                    enter = AppTransitions.DialogEnter,
                    exit = AppTransitions.DialogExit,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                ) {
                    TaskBar(tasks, showTaskBar, onClose = { showTaskBar = false }, onClear = { SkillExecutor.clearTasks() })
                }
                // 两个弹窗必须在 Scaffold 内部：OverlayDialog 的 DialogState 只有注册进
                // Scaffold 提供的 LocalDialogStates，才会被内置 MiuixPopupHost 渲染；
                // 挂在根 Box（Scaffold 外）时点击只改状态、弹窗不显示。
                OverlayDialog(
                    show = showClearConfirm,
                    onDismissRequest = { showClearConfirm = false },
                    title = "清空对话历史",
                    summary = "将删除当前所有对话内容，此操作不可撤销。",
                    content = {
                        Row(horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(text = "取消", onClick = { showClearConfirm = false }, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(16.dp))
                            TextButton(
                                text = "清空",
                                onClick = {
                                    vm.clearHistory()
                                    showClearConfirm = false
                                    SnackbarHelper.show(ctx, "对话历史已清空", Snackbar.LENGTH_SHORT)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColors(color = StatusError)
                            )
                        }
                    }
                )
                AgentFullHistoryDialog(
                    show = showFullHistoryDialog,
                    onDismiss = { showFullHistoryDialog = false },
                    context = ctx,
                    initialConversationId = conversationId
                )

                // 首次进入对话页：提示训练本地模型
                // 必须挂在 Scaffold 内才会被 MiuixPopupHost 渲染，挂外层只改状态不显示
                OverlayDialog(
                    title = "让本地模型越用越懂 Termux 操作",
                    summary = "检测到您现在使用的是本地模型。可前往设置页 → Termux Agent → 「训练本地模型」进行 System Prompt 蒸馏训练：\n\n• 如果配置了备用在线大模型，将由在线老师全自动出题、批改、评分，并自动把每轮的教训追加到 System Prompt 末尾。\n• 如果没有备用在线大模型，您可以手动打分并给出改进建议，系统还会提供启发式参考评分。",
                    show = showFirstTrainHint,
                    onDismissRequest = { showFirstTrainHint = false; AiTermuxPrefs.markTrainHintShown(ctx) },
                    content = {
                        Column {
                            TextButton(
                                text = "现在去训练（推荐）",
                                onClick = {
                                    showFirstTrainHint = false
                                    AiTermuxPrefs.markTrainHintShown(ctx)
                                    val it = android.content.Intent(ctx, com.termux.app.activities.AiLocalTrainerActivity::class.java)
                                    ctx.startActivity(it)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                text = "稍后再说",
                                onClick = { showFirstTrainHint = false; AiTermuxPrefs.markTrainHintShown(ctx) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                )
            }
        }

        // 玻璃「更多」菜单：挂在根 Box，避免被顶栏裁剪 / 坐标错位；
        // GlassMenu 统一协调关闭层与面板层级（外点 / 返回手势都能稳定收起）
        GlassMenu(
            show = showMoreMenu,
            onDismissRequest = { showMoreMenu = false },
            anchor = moreAnchor,
            backdrop = glassPage.backdrop,
            anchorContent = {
                Icon(MiuixIcons.Glass.More, null, Modifier.size(22.dp), tint = MiuixTheme.colorScheme.onSurface)
            },
        ) {
            GlassPopupItem(text = "Agent 设置", onClick = { showMoreMenu = false; onOpenSetup() })
            GlassPopupItem(
                text = if (pawManual) "退出 AgentPaw 模式" else "进入 AgentPaw 模式",
                onClick = { showMoreMenu = false; AgentPawPrefs.setManualMode(ctx, !pawManual) }
            )
            GlassPopupItem(text = "完整对话记录", onClick = { showMoreMenu = false; showFullHistoryDialog = true })
            GlassPopupItem(text = "导出对话（分享）", onClick = { showMoreMenu = false; vm.exportConversation(ctx) })
            GlassPopupItem(text = "清空对话历史", onClick = { showMoreMenu = false; showClearConfirm = true })
        }
    }

    // 风险命令确认弹窗
    com.termux.app.compose.RiskConfirmDialogHost()
}

/**
 * 对话页玻璃顶栏：GlassTopAppBar + miuix-glass 玻璃按钮。
 * 右上角「更多」为 GlassIconButton 触发器；下拉面板由根 Box 中的 GlassTransformPopup 承载，
 * 通过 glassPopupAnchor 与按钮共享玻璃质感（避免被顶栏裁剪 / 坐标错位）。
 */
@Composable
private fun AiChatGlassTopBar(
    vm: AiTermuxViewModel,
    scrollBehavior: ScrollBehavior? = null,
    isContentScrolled: Boolean = true,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    onBack: () -> Unit,
    onOpenSetup: () -> Unit,
    onNewConversation: () -> Unit,
    pawManual: Boolean,
    moreAnchor: GlassPopupAnchor,
    onMoreOpen: () -> Unit
) {
    val context = LocalContext.current
    val tasks by SkillExecutor.tasksFlow.collectAsState()
    var showTaskList by remember { mutableStateOf(false) }
    val pendingCount = tasks.count { it.status != "done" && it.status != "cancelled" }
    val subtitle = if (pawManual) {
        "AgentPaw 模式 · ${modelStatusSubtitle(context, vm)}"
    } else {
        modelStatusSubtitle(context, vm)
    }

    GlassTopAppBar(
        progressiveBlur = LocalGlassProgressiveBlur.current,
        title = vm.activeConversationTitle,
        isContentScrolled = isContentScrolled,
        // 对话页固定收窄态：标题与副标题不再随列表滚动展开，副标题单行超宽自动滚动。
        expandable = false,
        subtitle = subtitle,
        subtitleMarquee = true,
        scrollBehavior = scrollBehavior,
        backdrop = backdrop,
        // 对话用 animateScrollToItem 跟随最新消息，属自滚动：contentOffset 不会被喂到，
        // 默认的 collapseRamp 停在 0 会让「更多 / 返回」等按钮拿不到阴影，
        // 故改由 isContentScrolled 驱动阴影 ramp，与 band / 按钮材质同步
        navigationIcon = {
            GlassIconButton(onClick = onBack) {
                Icon(
                    imageVector = MiuixIcons.Glass.ChevronBackward,
                    contentDescription = "返回",
                    modifier = Modifier.size(24.dp),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
        },
        actions = {
            GlassIconButton(onClick = onNewConversation) {
                Icon(
                    imageVector = MiuixIcons.Glass.Add,
                    contentDescription = "新建对话",
                    modifier = Modifier.size(22.dp),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
            GlassIconButton(onClick = { showTaskList = true }) {
                Box(Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = MiuixIcons.Glass.Tasks,
                        contentDescription = "任务列表",
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp),
                        tint = MiuixTheme.colorScheme.onSurface
                    )
                    if (pendingCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary)
                        )
                    }
                }
            }
            // 更多选项：玻璃图标按钮（与 Add / Tasks 同填充、同尺寸、同间隔），
            // 下拉面板由根 Box 中的 GlassTransformPopup 承载（避免被顶栏裁剪 / 坐标错位）。
            GlassIconButton(
                onClick = onMoreOpen,
                modifier = Modifier.glassPopupAnchor(moreAnchor, cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2),
            ) {
                Icon(
                    imageVector = MiuixIcons.Glass.More,
                    contentDescription = "更多操作",
                    modifier = Modifier.size(22.dp),
                    tint = MiuixTheme.colorScheme.onSurface
                )
            }
        }
    )

    OverlayDialog(
        show = showTaskList,
        onDismissRequest = { showTaskList = false },
        title = "任务进度",
        summary = if (tasks.isEmpty()) "当前没有任务" else "共 ${tasks.size} 个任务，其中 $pendingCount 个进行中",
        content = {
            if (tasks.isEmpty()) return@OverlayDialog
            Box(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tasks.forEach { task ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = statusLabel(task.status),
                                fontSize = 11.sp,
                                color = taskStatusColor(task.status)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = task.title,
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(text = "清空任务", onClick = { SkillExecutor.clearTasks(); showTaskList = false }, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(16.dp))
                TextButton(text = "关闭", onClick = { showTaskList = false }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    )

}

/** 消息长按操作：复制 / 重新生成 / 删除 */
@Composable
private fun MessageActionDialog(
    canRegenerate: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit
) {
    OverlayDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = "消息操作",
        content = {
            Column {
                TopActionRow("复制") { onCopy(); onDismiss() }
                if (canRegenerate) {
                    TopActionRow("重新生成") { onRegenerate(); onDismiss() }
                }
                TopActionRow("删除", danger = true) { onDelete(); onDismiss() }
            }
        }
    )
}

@Composable
private fun TopActionRow(text: String, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(
        text = text,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = if (danger) {
            ButtonDefaults.textButtonColors(color = StatusError)
        } else {
            ButtonDefaults.textButtonColors()
        }
    )
}

// ---------- Eta 语义状态色 ----------
// 参考 Eta ui/components/StatusColors.kt：成功/警告为固定色，错误/进行中/空闲取主题。
private val StatusSuccess = Color(0xFF00BD13)
private val StatusWarning = Color(0xFFFFB200)
private val StatusError: Color @Composable get() = MiuixTheme.colorScheme.error

/** TaskItem.status（字符串）→ 状态色 */
@Composable
private fun taskStatusColor(status: String): Color = when (status) {
    "done" -> StatusSuccess
    "in_progress" -> MiuixTheme.colorScheme.primary
    "cancelled" -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    else -> StatusWarning
}

private fun statusLabel(status: String): String = when (status) {
    "done" -> "已完成"
    "in_progress" -> "进行中"
    "cancelled" -> "已取消"
    else -> "待办"
}

@Composable
fun TaskBar(
    tasks: List<TaskItem>,
    visible: Boolean,
    onClose: () -> Unit,
    onClear: () -> Unit = {}
) {
    if (!visible) return
    if (tasks.isEmpty()) return
    val activeTasks = tasks.filter { it.status != "done" && it.status != "cancelled" }
    val allDone = activeTasks.isEmpty()

    val doneCount = tasks.count { it.status == "done" }
    val totalCount = tasks.size
    val progress = if (totalCount > 0) doneCount.toFloat() / totalCount else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(enabled = false) {}
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_service_notification),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MiuixTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "任务进度 $doneCount/$totalCount",
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
            )
            Spacer(Modifier.weight(1f))
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "隐藏任务栏",
                modifier = Modifier
                    .size(18.dp)
                    .clickable {
                        if (allDone) onClear()
                        onClose()
                    },
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = progress,
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.height(10.dp))
        if (allDone) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "所有任务已完成",
                    style = TextStyle(fontSize = 13.sp, color = StatusSuccess, fontWeight = FontWeight.Medium)
                )
            }
        } else {
        activeTasks.take(3).forEach { t ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(taskStatusColor(t.status))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = t.title,
                    style = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = statusLabel(t.status),
                    style = TextStyle(fontSize = 10.sp, color = taskStatusColor(t.status))
                )
            }
        }
        if (activeTasks.size > 3) {
            Text(
                text = "+${activeTasks.size - 3} 更多...",
                style = TextStyle(fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        }
    }
}

@Composable
private fun AiDisclaimerCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_info),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Text(
            text = "内容由 AI 生成",
            style = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        )
    }
}

/** 空状态：欢迎语 + 两列建议卡（Eta 式，键盘弹出不隐藏由输入区遮挡自然处理） */
@Composable
private fun AiChatEmptyState(vm: AiTermuxViewModel, setInput: (String) -> Unit) {
    data class Suggestion(val title: String, val prompt: String, val iconRes: Int)

    val suggestions = listOf(
        Suggestion("执行命令", "查看当前目录", R.drawable.ic_terminal),
        Suggestion("安装软件包", "安装 Python 包", R.drawable.ic_download),
        Suggestion("远程连接", "新建 SSH 会话", R.drawable.ic_ssh),
        Suggestion("QEMU 虚拟机", "启动 QEMU 虚拟机", R.drawable.ic_computer)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_auto_awesome),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = MiuixTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "你好，我是 Termux Agent",
            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "用自然语言管理你的终端 —— 执行命令、管理文件、连接 VNC/SSH、启动 QEMU 虚拟机。",
            style = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(24.dp))
        // 两列建议卡（Eta SuggestionCard 风格）
        suggestions.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable {
                                if (!vm.isLoading) vm.sendUserMessage(item.prompt)
                            }
                            .padding(horizontal = 13.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            painter = painterResource(item.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = MiuixTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = item.title,
                            style = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                // 奇数行补位
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** 等待首个回复片段：三点呼吸（Eta AITypingIndicator 风格，仅透明度动画） */
@Composable
private fun TypingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "ai_typing_dots")
    Row(
        modifier = Modifier.padding(start = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val dotAlpha by infiniteTransition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = index * 150, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_alpha_$index"
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .background(MiuixTheme.colorScheme.onSurfaceVariantSummary, CircleShape)
            )
        }
    }
}

/** -------------------- 消息气泡 -------------------- */

private fun parseMarkdown(text: String, isDark: Boolean = true): AnnotatedString = buildAnnotatedString {
    val codeBg = if (isDark) Color(0xFF3A3A3A) else Color(0xFFE8E8E8)
    val codeFg = if (isDark) Color(0xFFFFD54F) else Color(0xFFB71C1C)

    val lines = text.split("\n")
    var firstLine = true

    for (line in lines) {
        if (!firstLine) append("\n")
        firstLine = false

        when {
            line.startsWith("### ") -> {
                val content = line.removePrefix("### ").trim()
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp)) {
                    append(content)
                }
            }
            line.startsWith("## ") -> {
                val content = line.removePrefix("## ").trim()
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp)) {
                    append(content)
                }
            }
            line.startsWith("# ") -> {
                val content = line.removePrefix("# ").trim()
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp)) {
                    append(content)
                }
            }
            line.matches(Regex("\\d+\\.\\s.*")) -> {
                val content = line.replaceFirst(Regex("^(\\d+\\.\\s)"), "")
                val prefix = line.substringBefore(" ")
                append("$prefix ")
                appendInlineFormatted(content, codeBg, codeFg)
            }
            line.startsWith("- ") || line.startsWith("* ") -> {
                val content = line.substring(2)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("• ") }
                appendInlineFormatted(content, codeBg, codeFg)
            }
            line.trimStart().startsWith("|") -> {
                val cells = line.trim().removeSurrounding("|").split("|").map { it.trim() }
                val isSeparator = cells.all { it.matches(Regex("^:?-{3,}:?$")) }
                if (isSeparator) {
                    append("│ ")
                    append(cells.joinToString(" │ ") { "─".repeat(it.length.coerceAtLeast(3)) })
                    append(" │")
                } else {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append("│ ")
                        append(cells.joinToString(" │ "))
                        append(" │")
                    }
                }
            }
            else -> appendInlineFormatted(line, codeBg, codeFg)
        }
    }
}

private fun AnnotatedString.Builder.appendInlineFormatted(
    text: String, codeBg: Color, codeFg: Color
) {
    val segments = mutableListOf<Triple<String, Boolean, Boolean>>()
    var current = ""
    var inBold = false
    var inCode = false
    var i = 0
    while (i < text.length) {
        when {
            i + 1 < text.length && text[i] == '*' && text[i + 1] == '*' && !inCode -> {
                if (current.isNotBlank()) segments.add(Triple(current, inBold, inCode))
                current = ""
                inBold = !inBold
                i += 2
            }
            text[i] == '`' && !inBold -> {
                if (current.isNotBlank()) segments.add(Triple(current, inBold, inCode))
                current = ""
                inCode = !inCode
                i++
            }
            else -> {
                current += text[i]
                i++
            }
        }
    }
    if (current.isNotBlank()) segments.add(Triple(current, inBold, inCode))

    for ((seg, bold, code) in segments) {
        when {
            code -> {
                withStyle(SpanStyle(background = codeBg, color = codeFg)) {
                    append(seg)
                }
            }
            bold -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(seg)
                }
            }
            else -> append(seg)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(msg: ChatMessage, vm: AiTermuxViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val isUser = msg.role == "user"
    val isWarning = msg.isWarning
    var showRawResponse by remember { mutableStateOf(false) }
    var showMessageMenu by remember { mutableStateOf(false) }
    var copied by remember(msg.id) { mutableStateOf(false) }

    fun copyToClipboard() {
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("消息", msg.content))
        copied = true
    }

    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1400)
            copied = false
        }
    }

    // 空内容且只有卡片，不画文本气泡
    if (msg.content.isBlank() && msg.skillCard != null) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
        ) {
            SkillCard(msgId = msg.id, card = msg.skillCard, errorMsg = msg.errorMessage, vm = vm)
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        // 本地模型准备中卡片（样式类似深度思考；一旦有思考或回复就自动隐藏）
        val preparingStatus = msg.preparingStatus
        if (!isUser && preparingStatus != null) {
            PreparingBlock(status = preparingStatus, details = msg.preparingDetails)
            Spacer(Modifier.height(6.dp))
        }
        // 深度思考内容（可折叠）
        if (!isUser && !msg.reasoningContent.isNullOrBlank()) {
            ReasoningBlock(reasoning = msg.reasoningContent, isDone = msg.reasoningDone)
            Spacer(Modifier.height(6.dp))
        }

        if (msg.content.isNotBlank()) {
            if (isUser) {
                // 用户消息：轻盈气泡（Eta UserMessageBubble）
                Box(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .combinedClickable(
                            onLongClick = { showMessageMenu = true },
                            onClick = {}
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = parseMarkdown(msg.content, isDark = isSystemInDarkTheme()),
                        style = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = MiuixTheme.colorScheme.onSurface)
                    )
                }
            } else {
                // 助手消息：平铺正文，不加卡片外壳，让回答保持视觉主角（Eta AgentMessageBlock）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onLongClick = { showMessageMenu = true },
                            onClick = {}
                        )
                ) {
                    MarkdownContent(
                        text = msg.content,
                        bodyFontSize = 14.5.sp,
                        bodyLineHeight = 22.sp,
                        textColor = if (isWarning) StatusWarning else MiuixTheme.colorScheme.onSurface,
                    )
                }
                // 操作行：复制 / 重新生成 / 删除（Eta 30dp 图标行）
                if (!vm.isStreaming) {
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MessageActionIconButton(
                            icon = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            description = "复制",
                            tint = if (copied) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.75f),
                            onClick = { copyToClipboard() }
                        )
                        MessageActionIconButton(
                            icon = Icons.Rounded.Refresh,
                            description = "重新生成",
                            onClick = { vm.regenerateLast() }
                        )
                        MessageActionIconButton(
                            icon = Icons.Rounded.Delete,
                            description = "删除",
                            onClick = { vm.deleteMessage(msg.id) }
                        )
                    }
                }
            }

            if (showMessageMenu) {
                MessageActionDialog(
                    canRegenerate = !isUser,
                    onDismiss = { showMessageMenu = false },
                    onCopy = {
                        copyToClipboard()
                        SnackbarHelper.show(ctx, "已复制", Snackbar.LENGTH_SHORT, null)
                    },
                    onRegenerate = { vm.regenerateLast() },
                    onDelete = { vm.deleteMessage(msg.id) }
                )
            }
        }

        msg.skillCard?.let { card ->
            Spacer(Modifier.height(6.dp))
            SkillCard(msgId = msg.id, card = card, errorMsg = msg.errorMessage, vm = vm)
        }

        msg.errorMessage?.takeIf { msg.skillCard == null }?.let { err ->
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_error),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = StatusError
                )
                Text(
                    text = err,
                    style = TextStyle(fontSize = 12.5.sp, color = StatusError)
                )
            }
        }

        // 原始 API 响应查看入口
        msg.rawResponse?.takeIf { it.isNotBlank() }?.let { rawResp ->
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { showRawResponse = true }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "原始 API 响应",
                    style = TextStyle(fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                )
                Icon(
                    imageVector = MiuixIcons.Glass.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
    }

    // 原始 API 响应对话框
    if (showRawResponse && msg.rawResponse?.isNotBlank() == true) {
        WindowDialog(
            show = showRawResponse,
            onDismissRequest = { showRawResponse = false },
            title = "原始 API 响应",
            content = {
                val rawResponse = msg.rawResponse
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "这是从 API 收到的原始 SSE 数据，用于排查问题。",
                        style = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .height(300.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E1E1E))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = rawResponse,
                            style = TextStyle(
                                fontSize = 11.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                color = Color(0xFFD4D4D4)
                            )
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            text = "关闭",
                            onClick = { showRawResponse = false }
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            text = "复制",
                            onClick = {
                                val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                val clip = android.content.ClipData.newPlainText("原始 API 响应", rawResponse)
                                clipboard.setPrimaryClip(clip)
                                SnackbarHelper.show(ctx, "已复制到剪贴板", Snackbar.LENGTH_SHORT, null)
                            }
                        )
                    }
                }
            }
        )
    }
}

/** 消息操作行的小图标按钮（Eta 30dp IconButton 风格） */
@Composable
private fun MessageActionIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(15.dp),
            tint = if (tint == Color.Unspecified) {
                MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.75f)
            } else tint
        )
    }
}

/** -------------------- 本地模型准备中卡片 -------------------- */

@Composable
private fun PreparingBlock(status: String, details: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    val textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    // Eta 呼吸点：alpha 0.3↔1 无限循环
    val pulseAlpha by rememberInfiniteTransition(label = "preparing_pulse").animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "preparing_alpha"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(horizontal = 13.dp, vertical = 10.dp)
    ) {
        // ---------- 折叠态头部 ----------
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = pulseAlpha }
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary)
            )
            Text(
                text = "正在准备本地调用",
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface
                )
            )
            Spacer(Modifier.weight(1f))
            if (expanded && details.isNotEmpty()) {
                Text(
                    text = "${details.size} 条日志",
                    style = TextStyle(fontSize = 11.sp, color = textColor.copy(alpha = 0.75f))
                )
            } else if (!expanded) {
                Text(
                    text = "点击展开",
                    style = TextStyle(fontSize = 11.sp, color = textColor.copy(alpha = 0.6f))
                )
            }
            RotatingExpandChevron(expanded = expanded, tint = textColor)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = status,
            style = TextStyle(
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = textColor
            )
        )

        // ---------- 展开态：详细运行日志（点击整卡切换） ----------
        if (details.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 2.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (expanded) "收起运行日志" else "展开运行日志",
                    style = TextStyle(fontSize = 11.sp, color = MiuixTheme.colorScheme.primary)
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            if (details.isEmpty()) {
                Text(
                    text = "运行信息收集中…通常 3 秒内会出现命令行和加载进度日志",
                    style = TextStyle(
                        fontSize = 11.sp,
                        color = textColor.copy(alpha = 0.6f),
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                    )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E1E1E))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        details.forEach { ln ->
                            Text(
                                text = ln,
                                style = TextStyle(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    lineHeight = 15.sp,
                                    color = Color(0xFFD4D4D4)
                                ),
                                softWrap = true
                            )
                        }
                    }
                }
                if (details.size > 8) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "↑ 可上下滑动查看更多日志",
                        style = TextStyle(
                            fontSize = 10.sp,
                            color = textColor.copy(alpha = 0.6f)
                        )
                    )
                }
            }
        }
    }
}

/** 可旋转的展开箭头（Eta ExpandChevron：spring 旋转 180°） */
@Composable
private fun RotatingExpandChevron(expanded: Boolean, tint: Color) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
        label = "expand_chevron"
    )
    Icon(
        imageVector = MiuixIcons.Glass.ExpandMore,
        contentDescription = null,
        modifier = Modifier
            .size(15.dp)
            .graphicsLayer { rotationZ = rotation },
        tint = tint
    )
}

/** Eta 呼吸动画：进行中元素 alpha 0.58↔1（820ms 循环） */
@Composable
private fun rememberActivePulse(active: Boolean): Float {
    if (!active) return 1f
    val transition = rememberInfiniteTransition(label = "active_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.58f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "active_pulse_alpha"
    )
    return alpha
}

/** -------------------- 深度思考内容（可折叠，Eta ThinkingRow 风格）-------------------- */

@Composable
private fun ReasoningBlock(reasoning: String, isDone: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val pulseAlpha = rememberActivePulse(active = !isDone)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = null,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { alpha = pulseAlpha },
                tint = if (!isDone) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Text(
                text = if (isDone) "深度思考 · 已完成" else "深度思考中…",
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (!isDone) MiuixTheme.colorScheme.onSurface
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary
                ),
                modifier = Modifier.weight(1f)
            )
            RotatingExpandChevron(
                expanded = expanded,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        if (expanded) {
            // 头部与内容之间的细分隔线
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp)
                    .height(0.5.dp)
                    .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.45f))
            )
            Text(
                text = reasoning.trim(),
                style = TextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                ),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
            )
        }
    }
}

/** -------------------- 技能卡片 -------------------- */

@Composable
private fun SkillCard(msgId: String, card: SkillCardData, errorMsg: String?, vm: AiTermuxViewModel) {
    // Sub Agent / Search Agent 使用可折叠大卡片
    if (card.skillType == SkillType.SUB_AGENT || card.skillType == SkillType.SEARCH_AGENT) {
        AgentSkillCard(msgId = msgId, card = card, errorMsg = errorMsg, vm = vm)
        return
    }

    val ctx = LocalContext.current
    var showExecDetail by remember { mutableStateOf(false) }
    val isRunCommandCard = card.skillType == SkillType.RUN_COMMAND ||
            (card.skillType == SkillType.VM_LIST && !card.command.isNullOrBlank())
    // ASK_USER / CONFIRM_DANGEROUS 需要可交互，状态为 RUNNING 时显示交互组件
    val isInteractive = (card.skillType == SkillType.ASK_USER || card.skillType == SkillType.CONFIRM_DANGEROUS
            || card.skillType == SkillType.CONFIRM_DUPLICATE)
            && card.status == SkillStatus.RUNNING

    // Eta 语义状态色：进行中=primary、完成=StatusSuccess、失败/待确认=error、询问=warning
    val (statusColor, statusText) = when {
        card.skillType == SkillType.CONFIRM_DANGEROUS && card.status == SkillStatus.RUNNING ->
            Pair(StatusError, "待确认")
        card.skillType == SkillType.CONFIRM_DUPLICATE && card.status == SkillStatus.RUNNING ->
            Pair(StatusWarning, "待确认")
        card.skillType == SkillType.ASK_USER && card.status == SkillStatus.RUNNING ->
            Pair(StatusWarning, "待回答")
        card.status == SkillStatus.RUNNING -> Pair(MiuixTheme.colorScheme.primary, "执行中")
        card.status == SkillStatus.COMPLETED -> Pair(StatusSuccess, "已完成")
        card.status == SkillStatus.FAILED -> Pair(StatusError, "失败")
        else -> Pair(MiuixTheme.colorScheme.onSurfaceVariantSummary, "未知")
    }
    val statusBg = statusColor.copy(alpha = 0.12f)
    val iconRes = when (card.skillType) {
        SkillType.NEW_SESSION, SkillType.CLOSE_SESSION,
        SkillType.CLOSE_ALL_SESSIONS, SkillType.EXIT_TERMUX,
        SkillType.GET_SESSION_INFO, SkillType.GET_CURRENT_SESSION,
        SkillType.RUN_COMMAND, SkillType.CAPTURE_OUTPUT,
        SkillType.CUSTOM_COMMAND, SkillType.COMPILE_CODE -> R.drawable.ic_terminal
        SkillType.RUN_COMMAND_SANDBOX -> R.drawable.ic_sandbox
        SkillType.RUN_VM_QEMU, SkillType.CREATE_VM_QEMU,
        SkillType.VM_LIST -> R.drawable.ic_computer
        SkillType.CONNECT_VNC -> R.drawable.ic_vnc
        SkillType.CONNECT_SSH -> R.drawable.ic_ssh
        SkillType.LIST_REMOTE_CONNECTIONS, SkillType.CONNECT_REMOTE_CONNECTION -> R.drawable.ic_link
        SkillType.FILE_LIST, SkillType.FILE_READ,
        SkillType.FILE_WRITE, SkillType.FILE_DELETE,
        SkillType.FILE_GENERATE, SkillType.FILE_MODIFY -> R.drawable.ic_files
        SkillType.PACKAGE_INSTALL, SkillType.PACKAGE_UNINSTALL, SkillType.APP_INSTALL -> R.drawable.ic_download
        SkillType.APP_UNINSTALL -> R.drawable.ic_delete
        SkillType.ASK_USER -> R.drawable.ic_help
        SkillType.CONFIRM_DANGEROUS -> R.drawable.ic_warning
        SkillType.CONFIRM_DUPLICATE -> R.drawable.ic_warning
        SkillType.SCHEDULE_TASK -> R.drawable.ic_service_notification
        SkillType.GET_DEVICE_STATUS -> R.drawable.ic_info
        SkillType.CLIPBOARD_READ, SkillType.CLIPBOARD_WRITE -> R.drawable.ic_copy
        SkillType.SUB_AGENT -> R.drawable.ic_code
        SkillType.SEARCH_AGENT -> R.drawable.ic_search
        SkillType.WEB_SEARCH -> R.drawable.ic_web
        SkillType.TASK_ADD, SkillType.TASK_UPDATE, SkillType.TASK_DELETE, SkillType.TASK_LIST -> R.drawable.ic_service_notification
    }

    val borderColor = MiuixTheme.colorScheme.outline.copy(alpha = 0.5f)

    val clickable = card.skillType in setOf(
        SkillType.NEW_SESSION, SkillType.CLOSE_SESSION, SkillType.RUN_COMMAND,
        SkillType.CONNECT_SSH, SkillType.CONNECT_VNC,
        SkillType.CONNECT_REMOTE_CONNECTION,
        SkillType.RUN_VM_QEMU, SkillType.CREATE_VM_QEMU,
        SkillType.VM_LIST, SkillType.CUSTOM_COMMAND, SkillType.EXIT_TERMUX,
        SkillType.APP_INSTALL, SkillType.APP_UNINSTALL,
        SkillType.PACKAGE_UNINSTALL, SkillType.WEB_SEARCH
    )

    Column(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.5.dp, borderColor, RoundedCornerShape(14.dp))
            .then(
                if (clickable) Modifier.clickable {
                    if (isRunCommandCard) showExecDetail = true
                    else SkillExecutor.onSkillCardClick(ctx, card)
                }
                else Modifier
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 左侧状态徽章（Eta 时间线节点配色）
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(statusBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            tint = statusColor
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = card.title,
                                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(statusBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(statusText, fontSize = 10.sp, color = statusColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = card.description,
                            style = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }

                // 会话 / 连接信息行
                val sessionText = if (!card.sessionName.isNullOrBlank()) {
                    "会话：${card.sessionName}"
                } else null
                val connText = card.connectionAddress?.let { "地址：$it" }
                val vmText = card.vmName?.let { "虚拟机：$it" }
                val fileText = card.filePath?.let { "路径：$it" }
                val cmdText = card.command?.let { "命令：$it" }
                val meta = listOfNotNull(sessionText, connText, vmText, fileText, cmdText)
                if (meta.isNotEmpty()) {
                    HorizontalDivider(color = borderColor)
                    Column(modifier = Modifier.padding(12.dp)) {
                        meta.forEach { line ->
                            Text(
                                text = line,
                                style = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary),
                                modifier = Modifier.padding(vertical = 1.dp)
                            )
                        }
                    }
                }

                // 输出（如文件内容、目录列表）
                card.output?.let { output ->
                    if (output.isNotBlank()) {
                        HorizontalDivider(color = borderColor)
                        val isLong = output.length > 400
                        val truncHint = if (isRunCommandCard) "…… (输出过长，已截断，点击卡片查看完整执行详情)"
                        else "…… (输出过长，已截断，请在终端中查看完整结果)"
                        val display = if (isLong) output.take(400) + "\n" + truncHint else output
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E1E1E))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = display,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    color = Color(0xFFD4D4D4),
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    lineHeight = 18.sp
                                )
                            )
                        }
                    }
                }

                // 错误信息
                if (!errorMsg.isNullOrBlank() || card.status == SkillStatus.FAILED) {
                    val errText = errorMsg ?: card.description
                    if (errText.isNotBlank()) {
                        HorizontalDivider(color = borderColor)
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StatusError.copy(alpha = 0.1f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_error),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = StatusError
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("执行出错", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusError)
                                Spacer(Modifier.height(2.dp))
                                Text(errText, fontSize = 12.sp, color = StatusError.copy(alpha = 0.8f))
                            }
                        }
                    }
                }

                // 点击提示
                if (clickable) {
                    HorizontalDivider(color = borderColor)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isRunCommandCard) "点击卡片查看完整终端执行详情"
                            else "点击卡片打开对应页面 / 会话",
                            style = TextStyle(fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        )
                    }
                }

                // 交互组件（ASK_USER / CONFIRM_DANGEROUS）
                if (isInteractive) {
                    HorizontalDivider(color = borderColor)
                    when (card.skillType) {
                        SkillType.ASK_USER -> {
                            var textInput by remember { mutableStateOf("") }
                            var singleSelection by remember { mutableStateOf<String?>(null) }
                            val multiSelection = remember { mutableStateListOf<String>() }

                            Column(modifier = Modifier.padding(12.dp)) {
                                card.askQuestion?.let { q ->
                                    Text(
                                        text = q,
                                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface),
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }

                                val type = card.askType ?: "text"
                                when (type) {
                                    "text" -> {
                                        TextField(
                                            value = textInput,
                                            onValueChange = { textInput = it },
                                            label = card.askPlaceholder ?: "请输入...",
                                            modifier = Modifier.fillMaxWidth(),
                                            useLabelAsPlaceholder = true,
                                            singleLine = true
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = { vm.submitAnswer(msgId, textInput) },
                                            enabled = textInput.isNotBlank(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                                        ) {
                                            Text("提交回答", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    "single" -> {
                                        card.askOptions?.forEach { option ->
                                            val selected = singleSelection == option
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (selected) statusBg else Color.Transparent)
                                                    .clickable { singleSelection = option }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (selected) MiuixTheme.colorScheme.primary
                                                            else MiuixTheme.colorScheme.surfaceContainerHigh
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(MiuixTheme.colorScheme.onPrimary)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = option,
                                                    style = TextStyle(fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = { singleSelection?.let { vm.submitAnswer(msgId, it) } },
                                            enabled = singleSelection != null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                                        ) {
                                            Text("提交回答", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    "multi" -> {
                                        card.askOptions?.forEach { option ->
                                            val checked = multiSelection.contains(option)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (checked) statusBg else Color.Transparent)
                                                    .clickable {
                                                        if (checked) multiSelection.remove(option)
                                                        else multiSelection.add(option)
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            if (checked) MiuixTheme.colorScheme.primary
                                                            else MiuixTheme.colorScheme.surfaceContainerHigh
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (checked) {
                                                        Text(
                                                            text = "✓",
                                                            color = MiuixTheme.colorScheme.onPrimary,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = option,
                                                    style = TextStyle(fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                vm.submitAnswer(msgId, multiSelection.joinToString(", "))
                                            },
                                            enabled = multiSelection.isNotEmpty(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                                        ) {
                                            Text("提交回答", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        SkillType.CONFIRM_DANGEROUS -> {
                            Column(modifier = Modifier.padding(12.dp)) {
                                card.dangerousAction?.let { action ->
                                    Text(
                                        text = "即将执行：$action",
                                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface),
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { vm.cancelDangerous(msgId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        colors = ButtonDefaults.buttonColors(
                                            color = MiuixTheme.colorScheme.surfaceContainerHigh
                                        )
                                    ) {
                                        Text("取消", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = { vm.confirmDangerous(msgId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        colors = ButtonDefaults.buttonColors(color = StatusError)
                                    ) {
                                        Text("确认执行", color = MiuixTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        SkillType.CONFIRM_DUPLICATE -> {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (card.description.isNotBlank()) {
                                    Text(
                                        text = card.description,
                                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface),
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { vm.cancelDuplicate(msgId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        colors = ButtonDefaults.buttonColors(
                                            color = MiuixTheme.colorScheme.surfaceContainerHigh
                                        )
                                    ) {
                                        Text("取消", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = { vm.confirmDuplicate(msgId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary)
                                    ) {
                                        Text("继续", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
        }
    }

    if (showExecDetail) {
        RunCommandDetailDialog(card = card, onDismiss = { showExecDetail = false })
    }
}

/** 点击 RUN_COMMAND / VM_LIST 卡片时展开的终端风格执行详情 */
@Composable
private fun RunCommandDetailDialog(card: SkillCardData, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val statusText = when {
        card.timedOut -> "已超时"
        card.status == SkillStatus.COMPLETED -> "已完成"
        card.status == SkillStatus.FAILED -> "失败"
        card.status == SkillStatus.RUNNING -> "执行中"
        else -> "未知"
    }
    val statusColor = when {
        card.timedOut || card.status == SkillStatus.FAILED -> StatusError
        card.status == SkillStatus.COMPLETED -> StatusSuccess
        else -> MiuixTheme.colorScheme.primary
    }
    val durationText = card.durationMs?.let { ms ->
        if (ms >= 1000) "%.2fs".format(ms / 1000.0) else "${ms}ms"
    } ?: "—"
    val exitCodeText = card.exitCode?.toString() ?: "—"
    val timeoutText = card.timeoutSeconds?.let { "${it}s" } ?: "—"
    val shellText = card.shellPath?.takeIf { it.isNotBlank() } ?: "—"
    val commandText = card.command?.takeIf { it.isNotBlank() } ?: "(未知命令)"
    val outputText = card.output?.takeIf { it.isNotBlank() } ?: "(无输出)"
    val terminalBg = Color(0xFF1E1E1E)
    val terminalText = Color(0xFFD4D4D4)

    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = "终端执行详情",
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = card.title.ifBlank { "执行命令" },
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 11.sp,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                val metaLines = listOf(
                    "退出码" to exitCodeText,
                    "耗时" to durationText,
                    "超时限制" to timeoutText,
                    "Shell" to shellText
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    metaLines.forEach { (label, value) ->
                        Text(
                            text = "$label：$value",
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                Text(
                    text = "命令",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 130.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(terminalBg)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "$ " + commandText,
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = terminalText,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            lineHeight = 18.sp
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))

                Text(
                    text = "输出",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(terminalBg)
                        .padding(10.dp)
                ) {
                    Text(
                        text = outputText,
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = terminalText,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            lineHeight = 18.sp
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!card.sessionId.isNullOrBlank()) {
                        TextButton(
                            text = "打开会话",
                            onClick = {
                                onDismiss()
                                SkillExecutor.onSkillCardClick(ctx, card)
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    TextButton(
                        text = "复制输出",
                        onClick = {
                            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("命令输出", outputText))
                            SnackbarHelper.show(ctx, "已复制输出", Snackbar.LENGTH_SHORT, null)
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "关闭",
                        onClick = onDismiss
                    )
                }
            }
        }
    )
}

/** -------------------- Agent 技能卡片（可折叠大卡片）-------------------- */

@Composable
private fun AgentSkillCard(msgId: String, card: SkillCardData, errorMsg: String?, vm: AiTermuxViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val isSubAgent = card.skillType == SkillType.SUB_AGENT
    val agentLabel = if (isSubAgent) "Sub Agent" else "Search Agent"
    val agentIcon = if (isSubAgent) R.drawable.ic_code else R.drawable.ic_search

    // Eta 语义状态色
    val (statusColor, statusText) = when {
        card.status == SkillStatus.RUNNING -> Pair(MiuixTheme.colorScheme.primary, "执行中")
        card.status == SkillStatus.COMPLETED -> Pair(StatusSuccess, "已完成")
        card.status == SkillStatus.FAILED -> Pair(StatusError, "失败")
        else -> Pair(MiuixTheme.colorScheme.onSurfaceVariantSummary, "未知")
    }
    val statusBg = statusColor.copy(alpha = 0.12f)
    val borderColor = MiuixTheme.colorScheme.outline.copy(alpha = 0.5f)
    val isRunning = card.status == SkillStatus.RUNNING
    val pulseAlpha = rememberActivePulse(active = isRunning)

    val outputLines = card.output?.lines() ?: emptyList()
    val lastTwoLines = if (outputLines.size >= 2) {
        outputLines.takeLast(2).joinToString("\n")
    } else {
        outputLines.joinToString("\n")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.5.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        // Header row
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(statusBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(agentIcon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = statusColor
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = card.title,
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 10.sp,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$agentLabel · ${card.description}",
                    style = TextStyle(
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { expanded = !expanded }
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                RotatingExpandChevron(
                    expanded = expanded,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }

        // Content section
        if (expanded) {
            HorizontalDivider(color = borderColor)
            Column(modifier = Modifier.padding(14.dp)) {
                if (!card.output.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "执行过程",
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E1E1E))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = card.output.orEmpty(),
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = Color(0xFFD4D4D4),
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                lineHeight = 18.sp
                            )
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank() || card.status == SkillStatus.FAILED) {
                    val errText = errorMsg ?: card.description
                    if (errText.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StatusError.copy(alpha = 0.1f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_error),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = StatusError
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("执行出错", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusError)
                                Spacer(Modifier.height(2.dp))
                                Text(errText, fontSize = 12.sp, color = StatusError.copy(alpha = 0.8f))
                            }
                        }
                    }
                }
            }
        } else {
            // Collapsed: show status and last 2 lines
            HorizontalDivider(color = borderColor)
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer { alpha = pulseAlpha }
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = when {
                            isRunning -> "$agentLabel 正在执行…"
                            card.status == SkillStatus.COMPLETED -> "$agentLabel 执行完成"
                            else -> "$agentLabel 执行失败"
                        },
                        style = TextStyle(fontSize = 12.sp, color = statusColor)
                    )
                }
                if (lastTwoLines.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = lastTwoLines,
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            lineHeight = 18.sp
                        ),
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 将用户选择的 content Uri 解析成 <文件名, 绝对路径, 大小字节>。
 * 如果是相册/外部文件且拿不到真实路径，就复制到 Termux filesDir 下。
 */
private fun resolveAttachment(ctx: Context, uri: Uri): Triple<String, String, Long> {
    // 1. 查询显示名和大小
    var fileName: String? = null
    var sizeBytes: Long = 0
    try {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            cursor.moveToFirst()
            if (nameIdx >= 0) fileName = cursor.getString(nameIdx)
            if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
        }
    } catch (_: Throwable) {
    }

    // 兜底文件名
    val finalName = fileName
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "attachment_${System.currentTimeMillis()}"

    // 2. 尝试拿本地真实文件路径（file:// 或 MediaStore _data）
    var realPath: String? = try {
        if ("file".equals(uri.scheme, ignoreCase = true)) {
            uri.path
        } else {
            null
        }
    } catch (_: Throwable) { null }

    // 尝试从 MediaStore 查询 _data 列
    if (realPath == null && "content".equals(uri.scheme, ignoreCase = true)) {
        try {
            ctx.contentResolver.query(
                uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA)
                    if (idx >= 0) realPath = cursor.getString(idx)?.takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Throwable) {
        }
    }

    if (realPath != null) {
        val f = java.io.File(realPath)
        if (f.exists() && f.canRead()) {
            return Triple(finalName, f.absolutePath, if (sizeBytes > 0) sizeBytes else f.length())
        }
    }

    // 3. 取不到真实路径（例如相册 content:// 或第三方应用）→ 复制到 Termux filesDir/ai_uploads/
    val uploadDir = java.io.File(ctx.filesDir, "ai_uploads").apply { mkdirs() }
    val outFile = java.io.File(uploadDir, finalName).let { base ->
        var candidate = base
        var i = 1
        while (candidate.exists()) {
            val ext = base.extension.let { if (it.isBlank()) "" else ".$it" }
            candidate = java.io.File(uploadDir, "${base.nameWithoutExtension}_$i$ext")
            i++
        }
        candidate
    }
    ctx.contentResolver.openInputStream(uri)?.use { input ->
        java.io.FileOutputStream(outFile).use { output ->
            input.copyTo(output)
        }
    }
    return Triple(finalName, outFile.absolutePath, if (sizeBytes > 0) sizeBytes else outFile.length())
}
