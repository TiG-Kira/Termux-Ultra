package com.termux.app.compose

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.utils.SnackbarHelper
import com.google.android.material.snackbar.Snackbar
import com.termux.app.compose.pagePaddingWithoutTop
import com.termux.app.compose.standaloneContentPadding

data class ResourceItem(
    val title: String,
    val description: String,
    val url: String,
    val scriptUrl: String,
    val iconRes: Int,
    val isTmux: Boolean = false,
    val hasHelp: Boolean = false,
    val type: String = "default",
    val needsLinuxContainer: Boolean = false,
    val needsContainerCheck: Boolean = false,
    val copyToClipboard: Boolean = false,
    val fallbackScriptUrl: String = "",
    /** 该条目所需的最低 API 功能；为 null 表示无版本限制。不可用时按钮变灰+提示。 */
    val requiredFeature: ApiCompat.Feature? = null
)

data class TerminalSession(val id: String, val name: String)

@Composable
fun ResourcesScreen(
    navBarBottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    showBackButton: Boolean = false
) {
    val context = LocalContext.current
    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
                title = stringResource(R.string.resources_center),
                backdrop = glassPage.backdrop,
                navigationIcon = {
                    if (showBackButton) {
                        GlassIconButton(onClick = { (context as? ComponentActivity)?.finish() }) {
                            Icon(
                                imageVector = MiuixIcons.Glass.ChevronBackward,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MiuixTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        content = { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    // 挂载取景层 + 铺不透明 Miuix 底色：顶栏带区模糊才有内容可采（防墨团）
                    .then(glassPage.contentModifier)
                    .background(MiuixTheme.colorScheme.surface)
                    .padding(pagePaddingWithoutTop(padding))
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = standaloneContentPadding(padding, bottom = navBarBottomPadding + KiContentBottomGap)
            ) {
                item {
                    HeroWelcomeCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen, vertical = KiSpace.md)
                    )
                }

                item {
                    SmallTitle(
                        text = stringResource(R.string.resource_quick_entry),
                        modifier = Modifier.padding(top = KiSpace.md)
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen, vertical = KiSpace.md),
                        horizontalArrangement = Arrangement.spacedBy(KiSpace.gutter)
                    ) {
                        EntryCard(
                            title = stringResource(R.string.utility_center),
                            subtitle = stringResource(R.string.official_maintained_short),
                            iconRes = R.drawable.ic_server,
                            iconBackground = MiuixTheme.colorScheme.primary.copy(alpha = 0.15f),
                            iconTint = MiuixTheme.colorScheme.primary,
                            accentColor = MiuixTheme.colorScheme.primary,
                            onClick = {
                                val intent = Intent(context, com.termux.app.activities.UtilityCenterActivity::class.java)
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        EntryCard(
                            title = stringResource(R.string.third_party_center),
                            subtitle = stringResource(R.string.third_party_maintained_short),
                            iconRes = R.drawable.ic_code,
                            iconBackground = Color(0xFF7C4DFF).copy(alpha = 0.15f),
                            iconTint = Color(0xFF7C4DFF),
                            accentColor = Color(0xFF7C4DFF),
                            onClick = {
                                val intent = Intent(context, com.termux.app.activities.ThirdPartyCenterActivity::class.java)
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    EntryCard(
                        title = stringResource(R.string.plugin_center),
                        subtitle = stringResource(R.string.plugin_center_desc),
                        iconRes = R.drawable.ic_extension,
                        iconBackground = Color(0xFF00BCD4).copy(alpha = 0.15f),
                        iconTint = Color(0xFF00BCD4),
                        accentColor = Color(0xFF00BCD4),
                        onClick = {
                            val intent = Intent(context, com.termux.app.plugin.PluginCenterActivity::class.java)
                            context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen, vertical = KiSpace.md)
                    )
                }

                item {
                    SmallTitle(text = stringResource(R.string.resource_tips))
                }

                item {
                    WarningNoteCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen, vertical = KiSpace.md)
                    )
                }
            }
        }
    )
}

@Composable
fun ResourceCard(
    item: ResourceItem,
    isExpanded: Boolean,
    hasRunningSessions: Boolean,
    sessions: List<TerminalSession>,
    onToggleExpand: () -> Unit,
    onExecuteInNewSession: (String) -> Unit,
    onExecuteInTmux: (String) -> Unit,
    onExecuteInRunningSession: (String, String) -> Unit,
    onShowTmuxHelp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val canUseTmux = isTmuxInstalled()
    val onSurfaceColor = MiuixTheme.colorScheme.onSurface
    val surfaceVariantColor = MiuixTheme.colorScheme.surfaceVariant
    val dividerColor = onSurfaceColor.copy(alpha = 0.15f)
    val cardBackgroundColor = MiuixTheme.colorScheme.surfaceVariant

    // 检查该条目是否因 Android 版本过低而被屏蔽（综合静态判断与用户强制启用持久化）
    var forceEnabled by remember {
        mutableStateOf(
            item.requiredFeature != null && ApiCompat.isFeatureForceEnabled(context, item.requiredFeature)
        )
    }
    val isFeatureDisabled = item.requiredFeature != null &&
        !ApiCompat.isAvailable(item.requiredFeature) && !forceEnabled
    val disabledButtonColor = MiuixTheme.colorScheme.surfaceVariant
    val disabledTextColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

    // 强制启用确认弹窗状态
    var showForceEnableDialog by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun showDisabledDialog(action: () -> Unit) {
        if (item.requiredFeature != null) {
            pendingAction = action
            showForceEnableDialog = true
        }
    }

    MiuixCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KiRadius.md))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(KiRadius.sm))
                        .background(MiuixTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(item.iconRes),
                        contentDescription = item.title,
                        modifier = Modifier.size(24.dp),
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = item.title,
                        style = TextStyle(
                            fontSize = KiType.title,
                            fontWeight = FontWeight.Bold,
                            color = onSurfaceColor
                        ),
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    Text(
                        text = item.description,
                        style = TextStyle(
                            fontSize = KiType.label,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    )
                }
            }

            if (item.url.isNotEmpty() || item.scriptUrl.isNotEmpty() || item.type == "qemu_on_vnc" || item.type == "msdos_emulator" || item.hasHelp) {
                HorizontalDivider(color = dividerColor)
                
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.url.isNotEmpty()) {
                        Button(
                            onClick = {
                                if (item.url == "tmux_help") {
                                    onShowTmuxHelp()
                                } else {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(item.url)
                                    )
                                    context.startActivity(intent)
                                }
                            },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(KiRadius.xs)),
                            colors = ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Text(text = stringResource(R.string.view_reference), fontSize = KiType.label, fontWeight = FontWeight.Bold, color = onSurfaceColor)
                        }
                    }

                    if (item.copyToClipboard) {
                        Button(
                            onClick = {
                                if (isFeatureDisabled) { showDisabledDialog {}; return@Button }
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                val clip = android.content.ClipData.newPlainText(context.getString(R.string.execute_resource), item.scriptUrl)
                                clipboard.setPrimaryClip(clip)
                                SnackbarHelper.show(context, context.getString(R.string.copy_to_clipboard_toast), Snackbar.LENGTH_SHORT)
                            },
                            modifier = Modifier.clip(RoundedCornerShape(KiRadius.xs)),
                            colors = ButtonDefaults.buttonColors(
                                color = if (isFeatureDisabled) disabledButtonColor else MiuixTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = stringResource(R.string.copy_resource),
                                modifier = Modifier.size(16.dp),
                                tint = if (isFeatureDisabled) disabledTextColor else Color.White
                            )
                            Text(text = stringResource(R.string.copy_resource), fontSize = KiType.label, fontWeight = FontWeight.Bold, color = if (isFeatureDisabled) disabledTextColor else Color.White)
                        }
                    } else {
                        val isConfigType = item.type == "qemu_on_vnc"
                        val isMsdosType = item.type == "msdos_emulator"
                        val buttonText = if (isExpanded) stringResource(R.string.collapse) else if (isConfigType) stringResource(R.string.action_configure) else if (isMsdosType) stringResource(R.string.enter) else stringResource(R.string.execute_resource)
                        Button(
                            onClick = {
                                if (isFeatureDisabled) { showDisabledDialog { onToggleExpand() }; return@Button }
                                onToggleExpand()
                            },
                            modifier = Modifier.clip(RoundedCornerShape(KiRadius.xs)),
                            colors = ButtonDefaults.buttonColors(
                                color = if (isFeatureDisabled) disabledButtonColor else MiuixTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                painter = painterResource(if (isExpanded) R.drawable.ic_collapse else R.drawable.ic_play),
                                contentDescription = buttonText,
                                modifier = Modifier.size(16.dp),
                                tint = if (isFeatureDisabled) disabledTextColor else Color.White
                            )
                            Text(text = buttonText, fontSize = KiType.label, fontWeight = FontWeight.Bold, color = if (isFeatureDisabled) disabledTextColor else Color.White)
                        }
                    }
                }
            }

            if (isExpanded && !item.copyToClipboard && item.type != "msdos_emulator") {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .background(cardBackgroundColor)
                        .clip(RoundedCornerShape(KiRadius.sm))
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.select_execution_method),
                        style = TextStyle(
                            fontSize = KiType.body,
                            fontWeight = FontWeight.Bold,
                            color = onSurfaceColor
                        ),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    val baseCommand = resolveCommand(item, context)

                    fun checkContainerAndExecute(execute: () -> Unit) {
                        if (item.needsContainerCheck) {
                            val containerDir = "/data/data/com.termux/files/home/debian-container"
                            val runScript = java.io.File("$containerDir/run.sh")
                            val rootfsBash = java.io.File("$containerDir/rootfs/bin/bash")
                            if (!runScript.exists() || !rootfsBash.exists()) {
                                SnackbarHelper.show(
                                    context,
                                    context.getString(R.string.container_install_required),
                                    Snackbar.LENGTH_LONG
                                )
                                return
                            }
                        }
                        execute()
                    }

                    Button(
                        onClick = { checkContainerAndExecute { onExecuteInNewSession(baseCommand) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(KiRadius.sm)),
                        colors = ButtonDefaults.buttonColors(
                            color = MiuixTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_terminal),
                            contentDescription = stringResource(R.string.action_new_session),
                            modifier = Modifier.size(18.dp),
                            tint = Color.White
                        )
                        Text(text = stringResource(R.string.execute_in_new_session), fontSize = KiType.label, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    if (canUseTmux) {
                        Button(
                            onClick = { checkContainerAndExecute { onExecuteInTmux(baseCommand) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(KiRadius.sm)),
                            colors = ButtonDefaults.buttonColors(
                                color = surfaceVariantColor
                            )
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_terminal),
                                contentDescription = "tmux",
                                modifier = Modifier.size(18.dp),
                                tint = onSurfaceColor
                            )
                            Text(text = stringResource(R.string.execute_in_tmux_session), fontSize = KiType.label, fontWeight = FontWeight.Bold, color = onSurfaceColor)
                        }
                    }

                    if (hasRunningSessions) {
                        Text(
                            text = stringResource(R.string.execute_in_running_session),
                            style = TextStyle(
                                fontSize = KiType.label,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            ),
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            sessions.forEach { session ->
                                Button(
                                    onClick = { checkContainerAndExecute { onExecuteInRunningSession(session.id, baseCommand) } },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(KiRadius.sm)),
                                    colors = ButtonDefaults.buttonColors(
                                        color = surfaceVariantColor
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_terminal),
                                        contentDescription = session.name,
                                        modifier = Modifier.size(18.dp),
                                        tint = onSurfaceColor
                                    )
                                    Text(text = stringResource(R.string.copy_to_session, session.name), fontSize = KiType.label, fontWeight = FontWeight.Bold, color = onSurfaceColor)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 低版本 Android 强制启用确认弹窗
    if (showForceEnableDialog && item.requiredFeature != null) {
        ForceEnableFeatureDialog(
            feature = item.requiredFeature,
            onConfirmed = {
                forceEnabled = true
                showForceEnableDialog = false
                pendingAction?.invoke()
                pendingAction = null
            },
            onDismiss = {
                showForceEnableDialog = false
                pendingAction = null
            }
        )
    }
}

fun resolveCommand(item: ResourceItem, context: android.content.Context): String {
    return when {
        item.isTmux -> item.scriptUrl
        item.type == "python_pkg" -> item.scriptUrl
        item.type == "install_debian_container" -> {
            val scriptPath = "/data/data/com.termux/files/home/install_linux_container.sh"
            try {
                val inputStream = context.assets.open("install_linux_container.sh")
                val outputStream = java.io.FileOutputStream(scriptPath)
                inputStream.copyTo(outputStream)
                inputStream.close()
                outputStream.close()
                java.io.File(scriptPath).setExecutable(true)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            "bash $scriptPath"
        }
        item.type == "install_qemu_in_container" -> {
            val containerDir = "/data/data/com.termux/files/home/debian-container"
            val runScript = "$containerDir/run.sh"
            val installScriptPath = "/data/data/com.termux/files/home/install_qemu.sh"
            val runInContainerPath = "/data/data/com.termux/files/home/run_in_container.sh"
            try {
                val inputStream = context.assets.open("install_qemu.sh")
                val outputStream = java.io.FileOutputStream(installScriptPath)
                inputStream.copyTo(outputStream)
                inputStream.close()
                outputStream.close()
                java.io.File(installScriptPath).setExecutable(true)
            } catch (e: Exception) {
                e.printStackTrace()
            }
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
            "bash $runInContainerPath $installScriptPath"
        }
        item.type == "qemu_termux" -> {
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
            "bash $setupScriptPath"
        }
        item.needsLinuxContainer && !item.copyToClipboard -> {
            val runInContainerPath = "/data/data/com.termux/files/home/run_in_container.sh"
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
                val runShPath = "/data/data/com.termux/files/home/container_run.sh"
                val inputStream = context.assets.open("container_run.sh")
                val outputStream = java.io.FileOutputStream(runShPath)
                inputStream.copyTo(outputStream)
                inputStream.close()
                outputStream.close()
                java.io.File(runShPath).setExecutable(true)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            try {
                val resolvPath = "/data/data/com.termux/files/home/resolv.conf"
                val inputStream = context.assets.open("resolv.conf")
                val outputStream = java.io.FileOutputStream(resolvPath)
                inputStream.copyTo(outputStream)
                inputStream.close()
                outputStream.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            if (item.scriptUrl == "install_qemu") {
                val installScriptPath = "/data/data/com.termux/files/home/install_qemu.sh"
                try {
                    val inputStream = context.assets.open("install_qemu.sh")
                    val outputStream = java.io.FileOutputStream(installScriptPath)
                    inputStream.copyTo(outputStream)
                    inputStream.close()
                    outputStream.close()
                    java.io.File(installScriptPath).setExecutable(true)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                "bash $runInContainerPath $installScriptPath"
            } else if (item.scriptUrl == "install_lightpanel") {
                val installScriptPath = "/data/data/com.termux/files/home/install_lightpanel.sh"
                try {
                    val inputStream = context.assets.open("install_lightpanel.sh")
                    val outputStream = java.io.FileOutputStream(installScriptPath)
                    inputStream.copyTo(outputStream)
                    inputStream.close()
                    outputStream.close()
                    java.io.File(installScriptPath).setExecutable(true)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                "bash $runInContainerPath $installScriptPath"
            } else {
                val tmpScriptPath = "/data/data/com.termux/files/home/tmp_script.sh"
                val downloadCmd = if (item.fallbackScriptUrl.isNotEmpty()) {
                    "(curl -fsSL -o $tmpScriptPath ${item.scriptUrl} || curl -fsSL -o $tmpScriptPath ${item.fallbackScriptUrl})"
                } else {
                    "curl -sSL -o $tmpScriptPath ${item.scriptUrl}"
                }
                "$downloadCmd && bash $runInContainerPath $tmpScriptPath"
            }
        }
        else -> {
            if (item.scriptUrl.endsWith(".awk")) {
                "curl -sSL -o /data/data/com.termux/files/home/tmp_script ${item.scriptUrl} && awk -f /data/data/com.termux/files/home/tmp_script"
            } else if (item.scriptUrl.endsWith(".py")) {
                "curl -sSL -o /data/data/com.termux/files/home/tmp_script.py ${item.scriptUrl} && python /data/data/com.termux/files/home/tmp_script.py"
            } else {
                "curl -sSL -o /data/data/com.termux/files/home/tmp_script.sh ${item.scriptUrl} && bash /data/data/com.termux/files/home/tmp_script.sh"
            }
        }
    }
}

fun isTmuxInstalled(): Boolean {
    val tmuxPath = "/data/data/com.termux/files/usr/bin/tmux"
    return java.io.File(tmuxPath).exists()
}

fun getRunningSessions(context: Context, termuxService: TermuxService?): List<TerminalSession> {
    return if (termuxService != null) {
        try {
            val sessions = termuxService.getTermuxSessions()
            sessions.map {
                TerminalSession(it.getTerminalSession().mHandle, it.getTerminalSession().mSessionName ?: "Terminal")
            }
        } catch (e: Exception) {
            emptyList()
        }
    } else {
        emptyList()
    }
}

@Composable
fun HeroWelcomeCard(modifier: Modifier = Modifier) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF2563EB),
            Color(0xFF4F46E5),
            Color(0xFF7C3AED)
        )
    )
    Box(
        modifier = modifier
            .appReveal(delayMillis = 0, initialOffsetY = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(KiRadius.card))
            .background(gradient)
            .padding(20.dp)
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .offset(30.dp, (-40).dp)
                .align(Alignment.TopEnd)
                .alpha(0.12f)
                .background(Color.White, RoundedCornerShape(60.dp))
        )
        Column {
            Text(
                text = "Termux Ultra",
                style = TextStyle(
                    fontSize = KiType.label,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.8f)
                )
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.resource_header_title),
                style = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.resource_center_welcome_desc),
                style = TextStyle(
                    fontSize = KiType.body,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.85f),
                    lineHeight = 22.sp
                )
            )
        }
    }
}

@Composable
fun EntryCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    iconBackground: Color,
    iconTint: Color,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MiuixCard(
        modifier = modifier
            .appReveal(delayMillis = 50, initialOffsetY = 8.dp)
            .fillMaxWidth(),
        onClick = onClick,
        showIndication = true
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(KiRadius.sm))
                    .background(iconBackground),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    modifier = Modifier.size(24.dp),
                    tint = iconTint
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = TextStyle(
                    fontSize = KiType.title,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface
                ),
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = TextStyle(
                    fontSize = KiType.label,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                ),
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.enter),
                    style = TextStyle(
                        fontSize = KiType.label,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = accentColor
                )
            }
        }
    }
}

@Composable
fun WarningNoteCard(modifier: Modifier = Modifier) {
    val iconColor = kiStatusColor(KiStatus.Warning)
    MiuixCard(
        modifier = modifier
            .appReveal(delayMillis = 80, initialOffsetY = 8.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(KiSpace.gutter)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(KiRadius.md))
                    .background(iconColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconColor
                )
            }
            Text(
                text = stringResource(R.string.resource_center_warning),
                style = TextStyle(
                    fontSize = KiType.label,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                ),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Termux Agent 入口卡片。
 *
 * 设计口径：使用主题主色做轻量着色 + 单枚实心图标锚点，不再使用三色渐变、
 * 装饰气泡与嵌套「进入」按钮；横向与纵向共用同一内容排版，只在外层尺寸上
 * 适配提示区的横版卡片（340×140）与竖版通栏。
 */
@Composable
fun AiTermuxEntryCard(modifier: Modifier = Modifier, horizontalMode: Boolean = false) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(KiRadius.md)
    val containerColor = colors.primary.copy(alpha = if (dark) 0.16f else 0.08f)
    val borderColor = colors.primary.copy(alpha = if (dark) 0.28f else 0.16f)
    val arrowContainerColor = colors.primary.copy(alpha = if (dark) 0.22f else 0.12f)

    MiuixCard(
        modifier = (if (horizontalMode) {
            modifier
                .width(340.dp)
                .height(140.dp)
        } else {
            modifier.fillMaxWidth()
        }).appReveal(delayMillis = 40, initialOffsetY = 8.dp),
        cornerRadius = KiRadius.md,
        onClick = {
            context.startActivity(
                Intent(context, com.termux.app.activities.AiTermuxActivity::class.java)
            )
        },
        showIndication = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (horizontalMode) Modifier.fillMaxHeight() else Modifier)
                .clip(shape)
                .background(containerColor)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = KiSpace.xl, vertical = KiSpace.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KiSpace.lg)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(KiRadius.sm))
                    .background(colors.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ai_agent),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = colors.onPrimary
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KiSpace.xxs)
            ) {
                Text(
                    text = "Termux Agent",
                    fontSize = KiType.title,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.overview_ai_termux_desc),
                    fontSize = KiType.label,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurfaceVariantSummary,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(arrowContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colors.primary
                )
            }
        }
    }
}
