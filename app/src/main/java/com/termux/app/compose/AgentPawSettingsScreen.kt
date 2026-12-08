package com.termux.app.compose

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.paw.agent.device.DevicePermissionManager
import com.paw.agent.device.PhoneControlMode
import com.paw.agent.device.shizuku.ShizukuStatus
import com.termux.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 自动保存防抖窗口：输入停止这么久后才写盘，避免每敲一个字符就落盘一次。 */
private const val AUTOSAVE_DELAY_MS = 400L

/**
 * AgentPaw 设置页（独立 Activity）。
 *
 * 结构改为「首页 + 三个子页」，分类对齐 AgentPaw 本体 APP：
 *  - 首页保留「自动切换到 AgentPaw」与「流式输出」两个总开关，并给出「生成参数」「手机控制与权限」「高级设置」三个入口；
 *  - 生成参数子页：采样参数（Temperature / Top-P / MaxTokens）+ 请求超时 + 系统提示词；
 *  - 手机控制与权限子页：执行策略（步数上限 / 放宽开关）+ 视觉策略（截屏分辨率模式）+ 系统权限（无障碍 / Shizuku / ROOT / 悬浮窗）+ 小米澎湃OS 排障；
 *  - 高级设置子页：传输安全（明文 HTTP / 公网明文 HTTP）+ 技能高危开关（ROOT 命令 / 敏感页面）。
 * LLM 连接类选项（Provider / Base URL / API Key / 模型 / 测试连接）不在此展示——按集成约定直接沿用 Termux Agent 已配置的 LLM。
 *
 * 全部设置项即时生效：开关与单选项点击即落盘，数值/文本字段走「草稿 + 防抖自动保存」，
 * 页面不再提供取消/保存按钮。草稿用 [rememberSaveable] 承载，旋转等配置变更后不丢用户输入；
 * 页面暂停或销毁时会同步补写一次，确保最后的改动不丢。
 */
@Composable
fun AgentPawSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()

    var page by remember { mutableStateOf(AgentPawPage.HOME) }

    var autoSwitch by remember { mutableStateOf(AgentPawPrefs.isAutoSwitchEnabled(context)) }
    var stream by remember { mutableStateOf(AgentPawPrefs.isStreamEnabled(context)) }
    var visionMode by remember { mutableStateOf(AgentPawPrefs.getVisionMode(context)) }
    var relaxedToolRounds by remember { mutableStateOf(AgentPawPrefs.isToolRoundsRelaxed(context)) }
    var controlMode by remember { mutableStateOf(AgentPawPrefs.getControlMode(context)) }
    var adaptivePacingEnabled by remember { mutableStateOf(AgentPawPrefs.isAdaptivePacingEnabled(context)) }
    var allowHttp by remember { mutableStateOf(AgentPawPrefs.isHttpTransportAllowed(context)) }
    var allowPublicHttp by remember { mutableStateOf(AgentPawPrefs.isPublicHttpAllowed(context)) }
    var allowShellSkills by remember { mutableStateOf(AgentPawPrefs.isShellSkillsAllowed(context)) }
    var allowSensitiveScreen by remember { mutableStateOf(AgentPawPrefs.isSensitiveScreenAllowed(context)) }

    // 数值/文本草稿：rememberSaveable 保证旋转重建后仍是用户刚输入的值，而不是磁盘旧值
    var temperature by rememberSaveable { mutableStateOf(AgentPawPrefs.getTemperature(context).toString()) }
    var topP by rememberSaveable { mutableStateOf(AgentPawPrefs.getTopP(context).toString()) }
    var maxTokens by rememberSaveable { mutableStateOf(AgentPawPrefs.getMaxTokens(context).toString()) }
    var maxToolRounds by rememberSaveable { mutableStateOf(AgentPawPrefs.getMaxToolRounds(context).toString()) }
    var timeoutSeconds by rememberSaveable { mutableStateOf(AgentPawPrefs.getTimeoutSeconds(context).toString()) }
    var systemPrompt by rememberSaveable { mutableStateOf(AgentPawPrefs.getSystemPrompt(context)) }

    val draft = AgentPawDraft(temperature, topP, maxTokens, maxToolRounds, timeoutSeconds, systemPrompt)
    // 进入页面时的磁盘值：草稿与它相等说明没有真正改动，不必把同一份数据反复写回
    val initialDraft = remember { draft }
    // 始终指向最新草稿，供暂停/退出时的兜底落盘读取，避免闭包捕获到旧值
    val latestDraft by rememberUpdatedState(draft)

    /**
     * 同步补写一次未落盘的改动（返回键/手势/熄屏/切后台前调用），不等防抖窗口。
     */
    val flushPendingSave: () -> Unit = {
        val pending = latestDraft
        if (pending != initialDraft) {
            val written = writeDraft(context, pending, sync = true)
            when {
                !written -> Toast.makeText(
                    context, context.getString(R.string.agentpaw_save_failed), Toast.LENGTH_SHORT
                ).show()
                !pending.valid -> Toast.makeText(
                    context, context.getString(R.string.agentpaw_field_not_saved), Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // 防抖自动保存：写盘切到 IO 线程，输入、滚动等 UI 动作不受影响
    LaunchedEffect(draft) {
        if (draft == initialDraft) return@LaunchedEffect
        delay(AUTOSAVE_DELAY_MS)
        val written = withContext(Dispatchers.IO) { writeDraft(context, draft, sync = false) }
        if (!written) {
            Toast.makeText(context, context.getString(R.string.agentpaw_save_failed), Toast.LENGTH_SHORT).show()
        }
    }

    // 权限类状态不走草稿：它们由系统设置页决定，用户可能刚从系统设置返回，故每次 ON_RESUME 重查
    var accessibilityEnabled by remember { mutableStateOf(DevicePermissionManager.isAccessibilityServiceEnabled(context)) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var rootAvailable by remember { mutableStateOf(DevicePermissionManager.isRootAvailable()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    accessibilityEnabled = DevicePermissionManager.isAccessibilityServiceEnabled(context)
                    overlayGranted = Settings.canDrawOverlays(context)
                    rootAvailable = DevicePermissionManager.isRootAvailable()
                }
                // 跳到系统设置页授权时同样会暂停，先把未落盘的改动写完再离开
                Lifecycle.Event.ON_PAUSE -> flushPendingSave()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(lifecycleOwner) {
        onDispose { flushPendingSave() }
    }
    // Shizuku 状态走 0.1.1 的 StateFlow：binder 到达/授权结果实时刷新（如授权弹窗返回后立即更新）
    val shizukuStatus by remember { DevicePermissionManager.observeShizukuState() }.collectAsState()
    // v0.3.1：小米/澎湃OS 有额外的后台与受限设置门槛，只在对应设备上给出排障入口
    val isXiaomiDevice by remember { mutableStateOf(DevicePermissionManager.isXiaomiOrHyperOs()) }

    val visionOptions = listOf(
        "AUTO" to (R.string.agentpaw_vision_mode_auto to R.string.agentpaw_vision_mode_auto_desc),
        "FAST" to (R.string.agentpaw_vision_mode_fast to R.string.agentpaw_vision_mode_fast_desc),
        "HIGH" to (R.string.agentpaw_vision_mode_high to R.string.agentpaw_vision_mode_high_desc),
    )

    val titleRes = when (page) {
        AgentPawPage.HOME -> R.string.agentpaw_settings_title
        AgentPawPage.GENERATION -> R.string.agentpaw_generation_page_title
        AgentPawPage.CONTROL -> R.string.agentpaw_control_page_title
        AgentPawPage.ADVANCED -> R.string.agentpaw_advanced_page_title
    }

    // 系统返回键：在子页时先回首页，只有首页才交回 Activity 栈（否则会直接退出设置页）
    BackHandler(enabled = page != AgentPawPage.HOME) {
        flushPendingSave()
        page = AgentPawPage.HOME
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
                title = stringResource(titleRes),
                backdrop = glassPage.backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = {
                        // 子页优先返回首页；首页才结束 Activity
                        if (page == AgentPawPage.HOME) {
                            flushPendingSave()
                            onBack()
                        } else {
                            page = AgentPawPage.HOME
                        }
                    }) {
                        Icon(
                            imageVector = MiuixIcons.Glass.ChevronBackward,
                            contentDescription = stringResource(R.string.back),
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(glassPage.contentModifier)
                // 取景层内必须有不透明 Miuix 底色：Scaffold 的 containerColor 在捕获节点之外，
                // 带区模糊采到「透明=黑」会出墨团（同 MainScreen 页面自绘背景的口径）。
                .background(MiuixTheme.colorScheme.surface)
                .padding(pagePaddingWithoutTop(padding))
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = standaloneContentPadding(padding, bottom = KiContentBottomGap)
            ) {
                when (page) {
                    AgentPawPage.HOME -> homeContent(
                        autoSwitch = autoSwitch,
                        onAutoSwitchChange = {
                            autoSwitch = it
                            AgentPawPrefs.setAutoSwitch(context, it)
                        },
                        stream = stream,
                        onStreamChange = {
                            stream = it
                            AgentPawPrefs.setStreamEnabled(context, it)
                        },
                        onOpenPage = { target ->
                            flushPendingSave()
                            page = target
                        }
                    )

                    AgentPawPage.GENERATION -> generationContent(
                        temperature = temperature,
                        onTemperatureChange = { temperature = it },
                        topP = topP,
                        onTopPChange = { topP = it },
                        maxTokens = maxTokens,
                        onMaxTokensChange = { maxTokens = it },
                        timeoutSeconds = timeoutSeconds,
                        onTimeoutSecondsChange = { timeoutSeconds = it },
                        systemPrompt = systemPrompt,
                        onSystemPromptChange = { systemPrompt = it }
                    )

                    AgentPawPage.CONTROL -> controlContent(
                        context = context,
                        relaxedToolRounds = relaxedToolRounds,
                        onRelaxedToolRoundsChange = {
                            relaxedToolRounds = it
                            AgentPawPrefs.setToolRoundsRelaxed(context, it)
                        },
                        maxToolRounds = maxToolRounds,
                        onMaxToolRoundsChange = { maxToolRounds = it },
                        visionMode = visionMode,
                        onVisionModeChange = { mode ->
                            visionMode = mode
                            AgentPawPrefs.setVisionMode(context, mode)
                        },
                        visionOptions = visionOptions,
                        controlMode = controlMode,
                        onControlModeChange = { mode ->
                            controlMode = mode
                            AgentPawPrefs.setControlMode(context, mode)
                        },
                        adaptivePacingEnabled = adaptivePacingEnabled,
                        onAdaptivePacingChange = {
                            adaptivePacingEnabled = it
                            AgentPawPrefs.setAdaptivePacingEnabled(context, it)
                        },
                        accessibilityEnabled = accessibilityEnabled,
                        overlayGranted = overlayGranted,
                        rootAvailable = rootAvailable,
                        onRefreshRoot = { rootAvailable = DevicePermissionManager.isRootAvailable() },
                        shizukuStatus = shizukuStatus,
                        isXiaomiDevice = isXiaomiDevice
                    )

                    AgentPawPage.ADVANCED -> advancedContent(
                        allowHttp = allowHttp,
                        onAllowHttpChange = {
                            allowHttp = it
                            AgentPawPrefs.setHttpTransportAllowed(context, it)
                            // 关闭总开关时公网明文一并失效，避免留下一个悄悄生效的高危开关
                            if (!it && allowPublicHttp) {
                                allowPublicHttp = false
                                AgentPawPrefs.setPublicHttpAllowed(context, false)
                            }
                        },
                        allowPublicHttp = allowPublicHttp,
                        onAllowPublicHttpChange = {
                            allowPublicHttp = it
                            AgentPawPrefs.setPublicHttpAllowed(context, it)
                        },
                        allowShellSkills = allowShellSkills,
                        onAllowShellSkillsChange = {
                            allowShellSkills = it
                            AgentPawPrefs.setShellSkillsAllowed(context, it)
                        },
                        allowSensitiveScreen = allowSensitiveScreen,
                        onAllowSensitiveScreenChange = {
                            allowSensitiveScreen = it
                            AgentPawPrefs.setSensitiveScreenAllowed(context, it)
                        }
                    )
                }
            }
        }
    }
}

/** 首页：两个总开关 + 三个子页入口。 */
private fun LazyListScope.homeContent(
    autoSwitch: Boolean,
    onAutoSwitchChange: (Boolean) -> Unit,
    stream: Boolean,
    onStreamChange: (Boolean) -> Unit,
    onOpenPage: (AgentPawPage) -> Unit
) {
    item(key = "card_auto_switch") {
        SettingCard {
            SwitchPreference(
                title = stringResource(R.string.agentpaw_auto_switch_title),
                summary = stringResource(R.string.agentpaw_auto_switch_desc),
                checked = autoSwitch,
                onCheckedChange = onAutoSwitchChange
            )
        }
    }

    item(key = "card_stream") {
        SettingCard {
            SwitchPreference(
                title = stringResource(R.string.agentpaw_stream_title),
                summary = stringResource(R.string.agentpaw_stream_desc),
                checked = stream,
                onCheckedChange = onStreamChange
            )
        }
    }

    item(key = "nav_generation") {
        SettingCard {
            ArrowPreference(
                title = stringResource(R.string.agentpaw_generation_page_title),
                summary = stringResource(R.string.agentpaw_generation_nav_summary),
                onClick = { onOpenPage(AgentPawPage.GENERATION) },
                startAction = { SettingIcon(R.drawable.ic_settings) }
            )
        }
    }

    item(key = "nav_control") {
        SettingCard {
            ArrowPreference(
                title = stringResource(R.string.agentpaw_control_page_title),
                summary = stringResource(R.string.agentpaw_control_nav_summary),
                onClick = { onOpenPage(AgentPawPage.CONTROL) },
                startAction = { SettingIcon(R.drawable.ic_ai_agent) }
            )
        }
    }

    item(key = "nav_advanced") {
        SettingCard {
            ArrowPreference(
                title = stringResource(R.string.agentpaw_advanced_page_title),
                summary = stringResource(R.string.agentpaw_advanced_nav_summary),
                onClick = { onOpenPage(AgentPawPage.ADVANCED) },
                startAction = { SettingIcon(R.drawable.ic_warning) }
            )
        }
    }

    item(key = "home_spacer") { Spacer(Modifier.height(KiSpace.xl)) }
}
/** 生成参数子页：采样参数 + 请求超时 + 系统提示词。 */
private fun LazyListScope.generationContent(
    temperature: String,
    onTemperatureChange: (String) -> Unit,
    topP: String,
    onTopPChange: (String) -> Unit,
    maxTokens: String,
    onMaxTokensChange: (String) -> Unit,
    timeoutSeconds: String,
    onTimeoutSecondsChange: (String) -> Unit,
    systemPrompt: String,
    onSystemPromptChange: (String) -> Unit
) {
    item(key = "section_sampling") {
        SmallTitle(text = stringResource(R.string.agentpaw_sampling_category))
    }
    item(key = "card_sampling") {
        SettingCard {
            Column(modifier = Modifier.padding(horizontal = KiSpace.xl, vertical = KiSpace.lg)) {
                Row(horizontalArrangement = Arrangement.spacedBy(KiSpace.gutter)) {
                    Column(modifier = Modifier.weight(1f)) {
                        TextField(
                            value = temperature,
                            onValueChange = onTemperatureChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(R.string.agentpaw_temperature_label),
                            useLabelAsPlaceholder = true
                        )
                        FieldHint(
                            text = stringResource(R.string.agentpaw_temperature_desc),
                            isError = parseTemperature(temperature) == null
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        TextField(
                            value = topP,
                            onValueChange = onTopPChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(R.string.agentpaw_top_p_label),
                            useLabelAsPlaceholder = true
                        )
                        FieldHint(
                            text = stringResource(R.string.agentpaw_top_p_desc),
                            isError = parseTopP(topP) == null
                        )
                    }
                }
                Spacer(Modifier.height(KiSpace.lg))
                TextField(
                    value = maxTokens,
                    onValueChange = onMaxTokensChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.agentpaw_max_tokens_label),
                    useLabelAsPlaceholder = true
                )
                FieldHint(
                    text = stringResource(R.string.agentpaw_max_tokens_desc),
                    isError = parseMaxTokens(maxTokens) == null
                )
                Spacer(Modifier.height(KiSpace.lg))
                // v0.3.1：LlmConfig 新增请求超时，客户端按它设置连接/读/写超时
                TextField(
                    value = timeoutSeconds,
                    onValueChange = onTimeoutSecondsChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.agentpaw_timeout_label),
                    useLabelAsPlaceholder = true
                )
                FieldHint(
                    text = stringResource(R.string.agentpaw_timeout_desc),
                    isError = parseTimeoutSeconds(timeoutSeconds) == null
                )
            }
        }
    }

    item(key = "section_prompt") {
        SmallTitle(text = stringResource(R.string.agentpaw_system_prompt_category))
    }
    item(key = "card_prompt") {
        SettingCard {
            Column(modifier = Modifier.padding(horizontal = KiSpace.xl, vertical = KiSpace.lg)) {
                TextField(
                    value = systemPrompt,
                    onValueChange = onSystemPromptChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp),
                    label = stringResource(R.string.agentpaw_system_prompt_label),
                    useLabelAsPlaceholder = true
                )
                FieldHint(text = stringResource(R.string.agentpaw_system_prompt_desc))
            }
        }
    }

    item(key = "generation_spacer") { Spacer(Modifier.height(KiSpace.xl)) }
}

/**
 * 手机控制与权限子页：执行策略 + 视觉策略 + 执行通道优先级 + 步间节奏 + 系统权限。
 *
 * 权限类状态由调用方在 ON_RESUME 时重查后传入；跳系统设置授权的 Toast 行为沿用原实现。
 */
private fun LazyListScope.controlContent(
    context: Context,
    relaxedToolRounds: Boolean,
    onRelaxedToolRoundsChange: (Boolean) -> Unit,
    maxToolRounds: String,
    onMaxToolRoundsChange: (String) -> Unit,
    visionMode: String,
    onVisionModeChange: (String) -> Unit,
    visionOptions: List<Pair<String, Pair<Int, Int>>>,
    controlMode: PhoneControlMode,
    onControlModeChange: (PhoneControlMode) -> Unit,
    adaptivePacingEnabled: Boolean,
    onAdaptivePacingChange: (Boolean) -> Unit,
    accessibilityEnabled: Boolean,
    overlayGranted: Boolean,
    rootAvailable: Boolean,
    onRefreshRoot: () -> Unit,
    shizukuStatus: ShizukuStatus,
    isXiaomiDevice: Boolean
) {
    item(key = "section_exec") {
        SmallTitle(text = stringResource(R.string.agentpaw_exec_category))
    }
    item(key = "card_tool_rounds") {
        SettingCard {
            Column(modifier = Modifier.padding(horizontal = KiSpace.xl, vertical = KiSpace.lg)) {
                SwitchPreference(
                    title = stringResource(R.string.agentpaw_relaxed_tool_rounds_title),
                    summary = stringResource(R.string.agentpaw_relaxed_tool_rounds_desc),
                    checked = relaxedToolRounds,
                    onCheckedChange = onRelaxedToolRoundsChange
                )
                // 开启时步数顶到库的安全上限，隐藏执行步数输入框；关闭时恢复输入框并沿用自定义上限。
                if (!relaxedToolRounds) {
                    Spacer(Modifier.height(KiSpace.lg))
                    TextField(
                        value = maxToolRounds,
                        onValueChange = onMaxToolRoundsChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.agentpaw_max_tool_rounds_label),
                        useLabelAsPlaceholder = true
                    )
                    FieldHint(
                        text = stringResource(R.string.agentpaw_max_tool_rounds_desc),
                        isError = parseMaxToolRounds(maxToolRounds) == null
                    )
                }
            }
        }
    }

    // v0.2.0 执行通道优先级：AUTO / ROOT / SHIZUKU / ACCESSIBILITY
    item(key = "section_control_mode") {
        SmallTitle(text = stringResource(R.string.agentpaw_control_mode_category))
    }
    item(key = "card_control_mode") {
        SettingCard {
            Column {
                Column(modifier = Modifier.padding(horizontal = KiSpace.xl, vertical = KiSpace.lg)) {
                    Text(
                        text = stringResource(R.string.agentpaw_control_mode_title),
                        fontSize = KiType.body,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    FieldHint(text = stringResource(R.string.agentpaw_control_mode_desc))
                }
                PhoneControlMode.entries.forEachIndexed { index, mode ->
                    if (index > 0) PreferenceDivider()
                    RadioButtonPreference(
                        title = stringResource(controlModeTitle(mode)),
                        summary = stringResource(controlModeDesc(mode)),
                        selected = controlMode == mode,
                        onClick = { onControlModeChange(mode) }
                    )
                }
            }
        }
    }

    // v0.2.0 AI 智能步间节奏
    item(key = "card_adaptive_pacing") {
        SettingCard {
            Column(modifier = Modifier.padding(horizontal = KiSpace.xl, vertical = KiSpace.lg)) {
                SwitchPreference(
                    title = stringResource(R.string.agentpaw_adaptive_pacing_title),
                    summary = stringResource(R.string.agentpaw_adaptive_pacing_desc),
                    checked = adaptivePacingEnabled,
                    onCheckedChange = onAdaptivePacingChange
                )
            }
        }
    }

    item(key = "section_vision") {
        SmallTitle(text = stringResource(R.string.agentpaw_vision_category))
    }
    item(key = "card_vision_mode") {
        SettingCard {
            Column {
                Column(modifier = Modifier.padding(horizontal = KiSpace.xl, vertical = KiSpace.lg)) {
                    Text(
                        text = stringResource(R.string.agentpaw_vision_mode_title),
                        fontSize = KiType.body,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    FieldHint(text = stringResource(R.string.agentpaw_vision_mode_desc))
                }
                visionOptions.forEachIndexed { index, (mode, labels) ->
                    if (index > 0) PreferenceDivider()
                    RadioButtonPreference(
                        title = stringResource(labels.first),
                        summary = stringResource(labels.second),
                        selected = visionMode == mode,
                        onClick = { onVisionModeChange(mode) }
                    )
                }
            }
        }
    }

    item(key = "section_perm") {
        SmallTitle(text = stringResource(R.string.agentpaw_perm_category))
    }
    item(key = "card_perm") {
        SettingCard {
            Column {
                StatusPreference(
                    title = stringResource(R.string.agentpaw_accessibility_title),
                    summary = stringResource(R.string.agentpaw_accessibility_desc),
                    statusText = stringResource(
                        if (accessibilityEnabled) R.string.agentpaw_accessibility_on
                        else R.string.agentpaw_accessibility_off
                    ),
                    ok = accessibilityEnabled,
                    actionText = if (accessibilityEnabled) null
                    else stringResource(R.string.agentpaw_go_enable),
                    onAction = { DevicePermissionManager.openAccessibilitySettings(context) }
                )
                ShizukuPreference(
                    status = shizukuStatus,
                    onAuthorize = {
                        if (!DevicePermissionManager.requestShizukuPermission()) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.agentpaw_shizuku_not_ready),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onOpenShizuku = {
                        if (!DevicePermissionManager.openShizukuApp(context)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.agentpaw_shizuku_not_installed),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
                // v0.2.0 ROOT 权限状态行（放在 Shizuku 之后、悬浮窗之前，与上游 ExpertSettingsPage 分组对齐）
                StatusPreference(
                    title = stringResource(R.string.agentpaw_root_title),
                    summary = stringResource(R.string.agentpaw_root_desc),
                    statusText = stringResource(
                        if (rootAvailable) R.string.agentpaw_root_granted
                        else R.string.agentpaw_root_not_granted
                    ),
                    ok = rootAvailable,
                    actionText = stringResource(R.string.agentpaw_root_retest),
                    onAction = { onRefreshRoot() }
                )
                StatusPreference(
                    title = stringResource(R.string.agentpaw_overlay_title),
                    summary = stringResource(R.string.agentpaw_overlay_desc),
                    statusText = stringResource(
                        if (overlayGranted) R.string.agentpaw_overlay_granted
                        else R.string.agentpaw_overlay_denied
                    ),
                    ok = overlayGranted,
                    actionText = if (overlayGranted) null
                    else stringResource(R.string.agentpaw_go_grant),
                    onAction = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
        }
    }

    // v0.3.1：小米澎湃OS / MIUI 专属排障入口（受限设置、后台弹出界面、USB 调试安全设置）
    if (isXiaomiDevice) {
        item(key = "section_xiaomi") {
            SmallTitle(text = stringResource(R.string.agentpaw_xiaomi_category))
        }
        item(key = "card_xiaomi") {
            SettingCard {
                Column {
                    ActionPreference(
                        title = stringResource(R.string.agentpaw_xiaomi_app_details_title),
                        summary = stringResource(R.string.agentpaw_xiaomi_app_details_desc),
                        actionText = stringResource(R.string.agentpaw_go_open),
                        onAction = { DevicePermissionManager.openAppDetailsSettings(context) }
                    )
                    ActionPreference(
                        title = stringResource(R.string.agentpaw_xiaomi_perm_title),
                        summary = stringResource(R.string.agentpaw_xiaomi_perm_desc),
                        actionText = stringResource(R.string.agentpaw_go_open),
                        onAction = { DevicePermissionManager.openXiaomiPermissionsSettings(context) }
                    )
                    ActionPreference(
                        title = stringResource(R.string.agentpaw_developer_options_title),
                        summary = stringResource(R.string.agentpaw_developer_options_desc),
                        actionText = stringResource(R.string.agentpaw_go_open),
                        onAction = { DevicePermissionManager.openDeveloperOptions(context) }
                    )
                }
            }
        }
    }

    item(key = "control_spacer") { Spacer(Modifier.height(KiSpace.xl)) }
}

/**
 * 高级（高危）子页：传输安全 + 技能执行期高危开关。
 *
 * 这几项都会削弱默认安全边界，因此单独收在一页里，避免与普通设置混在一起被随手打开。
 */
private fun LazyListScope.advancedContent(
    allowHttp: Boolean,
    onAllowHttpChange: (Boolean) -> Unit,
    allowPublicHttp: Boolean,
    onAllowPublicHttpChange: (Boolean) -> Unit,
    allowShellSkills: Boolean,
    onAllowShellSkillsChange: (Boolean) -> Unit,
    allowSensitiveScreen: Boolean,
    onAllowSensitiveScreenChange: (Boolean) -> Unit,
) {
    item(key = "section_transport") {
        SmallTitle(text = stringResource(R.string.agentpaw_transport_category))
    }
    item(key = "card_transport") {
        SettingCard {
            Column {
                SwitchPreference(
                    title = stringResource(R.string.agentpaw_allow_http_title),
                    summary = stringResource(R.string.agentpaw_allow_http_desc),
                    checked = allowHttp,
                    onCheckedChange = onAllowHttpChange
                )
                SwitchPreference(
                    title = stringResource(R.string.agentpaw_allow_public_http_title),
                    summary = stringResource(R.string.agentpaw_allow_public_http_desc),
                    checked = allowPublicHttp,
                    enabled = allowHttp,
                    onCheckedChange = onAllowPublicHttpChange
                )
            }
        }
    }

    item(key = "section_skill_risk") {
        SmallTitle(text = stringResource(R.string.agentpaw_skill_risk_category))
    }
    item(key = "card_skill_risk") {
        SettingCard {
            Column {
                SwitchPreference(
                    title = stringResource(R.string.agentpaw_allow_shell_skills_title),
                    summary = stringResource(R.string.agentpaw_allow_shell_skills_desc),
                    checked = allowShellSkills,
                    onCheckedChange = onAllowShellSkillsChange
                )
                SwitchPreference(
                    title = stringResource(R.string.agentpaw_allow_sensitive_screen_title),
                    summary = stringResource(R.string.agentpaw_allow_sensitive_screen_desc),
                    checked = allowSensitiveScreen,
                    onCheckedChange = onAllowSensitiveScreenChange
                )
            }
        }
    }

    item(key = "advanced_spacer") { Spacer(Modifier.height(KiSpace.xl)) }
}

/** PhoneControlMode 各自的标题与描述，集中在这里方便 strings.xml 管理。 */
private fun controlModeTitle(mode: PhoneControlMode): Int = when (mode) {
    PhoneControlMode.AUTO -> R.string.agentpaw_control_mode_auto
    PhoneControlMode.ROOT -> R.string.agentpaw_control_mode_root
    PhoneControlMode.SHIZUKU -> R.string.agentpaw_control_mode_shizuku
    PhoneControlMode.ACCESSIBILITY -> R.string.agentpaw_control_mode_accessibility
}

private fun controlModeDesc(mode: PhoneControlMode): Int = when (mode) {
    PhoneControlMode.AUTO -> R.string.agentpaw_control_mode_auto_desc
    PhoneControlMode.ROOT -> R.string.agentpaw_control_mode_root_desc
    PhoneControlMode.SHIZUKU -> R.string.agentpaw_control_mode_shizuku_desc
    PhoneControlMode.ACCESSIBILITY -> R.string.agentpaw_control_mode_accessibility_desc
}

/** 页面的导航状态。 */
private enum class AgentPawPage {
    HOME, GENERATION, CONTROL, ADVANCED
}

/**
 * 打开 AgentPaw 设置页。返回键由 Activity 栈自然回到来源页，无需手动回传结果。
 */
fun openAgentPawSettings(context: Context) {
    context.startActivity(Intent(context, com.termux.app.activities.AgentPawSettingsActivity::class.java))
}

/** 数值/文本字段的草稿快照：自动保存与退出前补写都以它为单位。 */
private data class AgentPawDraft(
    val temperature: String,
    val topP: String,
    val maxTokens: String,
    val maxToolRounds: String,
    val timeoutSeconds: String,
    val systemPrompt: String,
) {
    /** 五项数值是否都可解析；越界会被裁剪进范围，不算无效。 */
    val valid: Boolean
        get() = parseTemperature(temperature) != null &&
            parseTopP(topP) != null &&
            parseMaxTokens(maxTokens) != null &&
            parseMaxToolRounds(maxToolRounds) != null &&
            parseTimeoutSeconds(timeoutSeconds) != null
}

private fun parseTemperature(raw: String): Float? = raw.trim().toFloatOrNull()?.coerceIn(0f, 2f)
private fun parseTopP(raw: String): Float? = raw.trim().toFloatOrNull()?.coerceIn(0f, 1f)
private fun parseMaxTokens(raw: String): Int? = raw.trim().toIntOrNull()?.coerceIn(256, 32768)
// v0.3.1 起步数上限放宽到库的安全上限 100（原 50）
private fun parseMaxToolRounds(raw: String): Int? =
    raw.trim().toIntOrNull()?.coerceIn(1, AgentPawPrefs.MAX_TOOL_ROUNDS_LIMIT)

private fun parseTimeoutSeconds(raw: String): Int? =
    raw.trim().toIntOrNull()
        ?.coerceIn(AgentPawPrefs.TIMEOUT_SECONDS_MIN, AgentPawPrefs.TIMEOUT_SECONDS_MAX)

/**
 * 落盘数值/文本字段，返回是否写入成功（无效字段被跳过，不计入失败）。
 *
 * 沿用原「保存」按钮的校验语义：可解析但越界的值裁剪进范围，无法解析的字段跳过写入，
 * 其余字段照常保存，避免一处输错就丢掉全部修改。
 *
 * [sync] = true 时用 commit() 同步等待写盘完成，仅用于离开页面前的补写——apply() 的异步
 * 写入有可能来不及在页面被回收前落盘。
 */
private fun writeDraft(context: Context, draft: AgentPawDraft, sync: Boolean): Boolean {
    return runCatching {
        AgentPawPrefs.saveFields(
            context = context,
            temperature = parseTemperature(draft.temperature),
            topP = parseTopP(draft.topP),
            maxTokens = parseMaxTokens(draft.maxTokens),
            maxToolRounds = parseMaxToolRounds(draft.maxToolRounds),
            timeoutSeconds = parseTimeoutSeconds(draft.timeoutSeconds),
            systemPrompt = draft.systemPrompt.trim(),
            sync = sync
        )
    }.isSuccess
}

/** 配置项说明：作用、取值范围与对行为的影响；[isError] 时改为错误色，提示当前输入未生效。 */
@Composable
private fun FieldHint(text: String, isError: Boolean = false) {
    Text(
        text = if (isError) stringResource(R.string.agentpaw_field_not_saved) else text,
        modifier = Modifier.padding(horizontal = KiSpace.xxs, vertical = KiSpace.xs),
        fontSize = KiType.label,
        color = if (isError) MiuixTheme.colorScheme.error
        else MiuixTheme.colorScheme.onSurfaceVariantSummary
    )
}

/** 状态行：右侧显示当前状态，未就绪时给出动作按钮。 */
@Composable
private fun StatusPreference(
    title: String,
    summary: String,
    statusText: String,
    ok: Boolean,
    actionText: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = KiSpace.xl, vertical = KiSpace.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurface)
            Text(
                summary,
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        Text(
            text = statusText,
            fontSize = KiType.label,
            color = if (ok) kiStatusColor(KiStatus.Success)
            else MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        if (actionText != null) {
            TextButton(text = actionText, onClick = onAction)
        }
    }
}

/** 动作行：右侧给一个跳转系统设置页的按钮（小米澎湃OS 排障入口）。 */
@Composable
private fun ActionPreference(
    title: String,
    summary: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = KiSpace.xl, vertical = KiSpace.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = KiType.body, color = MiuixTheme.colorScheme.onSurface)
            Text(
                summary,
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        TextButton(text = actionText, onClick = onAction)
    }
}

/**
 * Shizuku 状态行（0.1.1 ShizukuStatus 三态）：
 * GRANTED → 已授权；RUNNING_NO_PERMISSION → 显示「授权」按钮拉起授权对话框；
 * NOT_RUNNING → 服务未运行或未安装，显示「打开 Shizuku」引导。
 */
@Composable
private fun ShizukuPreference(
    status: ShizukuStatus,
    onAuthorize: () -> Unit,
    onOpenShizuku: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = KiSpace.xl, vertical = KiSpace.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.agentpaw_shizuku_title),
                fontSize = KiType.body,
                color = MiuixTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.agentpaw_shizuku_desc),
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        when (status) {
            ShizukuStatus.GRANTED -> Text(
                text = stringResource(R.string.agentpaw_shizuku_granted),
                fontSize = KiType.label,
                color = kiStatusColor(KiStatus.Success)
            )
            ShizukuStatus.RUNNING_NO_PERMISSION ->
                TextButton(text = stringResource(R.string.agentpaw_shizuku_authorize), onClick = onAuthorize)
            ShizukuStatus.NOT_RUNNING ->
                TextButton(text = stringResource(R.string.agentpaw_shizuku_open), onClick = onOpenShizuku)
        }
    }
}
