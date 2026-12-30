package com.termux.app.compose

import android.content.Context
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.glass.Close
import top.yukonga.miuix.kmp.icon.glass.Refresh
import top.yukonga.miuix.kmp.icon.glass.Tasks
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.termux.app.compose.pagePaddingWithoutTop
import com.termux.app.compose.standaloneContentPadding

/** 扩展 ProcessInfo，补充 ProcessListScreen 需要的 user / path 信息。 */
private data class DetailedProcess(
    val base: ProcessInfo,
    val user: String,
    val path: String
)

/** 判断进程是否为 Termux 应用本体（com.termux），不允许用户在进程页面关闭它。 */
private fun isTermuxAppSelf(base: ProcessInfo, context: Context): Boolean {
    // 1. 检查进程名是否就是 com.termux
    if (base.name.equals("com.termux", ignoreCase = true)) return true
    // 2. 用当前应用的 pid 对比
    if (base.pid == Process.myPid()) return true
    // 3. 通过 cmdline 检查（兜底）
    return try {
        val cmdlineFile = java.io.File("/proc/${base.pid}/cmdline")
        if (cmdlineFile.exists() && cmdlineFile.canRead()) {
            val cmd = cmdlineFile.readText().substringBefore('\u0000').trim()
            cmd.contains("com.termux", ignoreCase = true)
        } else false
    } catch (_: Exception) { false }
}

private fun killProcessPid(context: Context, pid: Int) {
    try {
        // 用 Termux 的 kill 命令执行，比 android.os.Process.killProcess 更可靠
        Runtime.getRuntime().exec(arrayOf("sh", "-c", "kill -9 $pid || true"))
        Toast.makeText(context, R.string.process_killed, Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        try {
            Process.killProcess(pid)
            Toast.makeText(context, R.string.process_killed, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                context,
                context.getString(R.string.process_not_running),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

private fun buildDetailedProcessList(processes: List<ProcessInfo>): List<DetailedProcess> {
    return processes.mapNotNull { base ->
        try {
            val dir = java.io.File("/proc/${base.pid}")
            if (!dir.exists()) return@mapNotNull null

            // user
            val statusFile = java.io.File(dir, "status")
            val uid = if (statusFile.exists() && statusFile.canRead()) {
                statusFile.readText().lines()
                    .find { it.startsWith("Uid:") }
                    ?.trim()?.split("\\s+".toRegex())?.getOrNull(1)?.toIntOrNull() ?: 0
            } else 0
            val user = resolveUserName(uid)

            // path
            val exeFile = java.io.File(dir, "exe")
            val path = if (exeFile.exists()) {
                try { exeFile.canonicalPath } catch (_: Exception) { dir.absolutePath }
            } else {
                val cmdLineFile = java.io.File(dir, "cmdline")
                if (cmdLineFile.exists()) {
                    cmdLineFile.readText().replace("\u0000", " ").trim()
                } else {
                    dir.absolutePath
                }
            }

            DetailedProcess(base = base, user = user, path = path)
        } catch (_: Exception) { null }
    }
}

/**
 * UID -> 用户名 查询结果缓存。
 *
 * 进程列表每 2 秒刷新一次，而 Android 上常见进程数是几百个；原先对每个进程都
 * 执行一次 `Runtime.exec("id -un <uid>")` + `waitFor()`，等于每 2 秒派生
 * 几百个子进程，会造成明显卡顿与耗电。实际 UID 种类通常只有个位数，
 * 这里做记忆化后，稳定状态下几乎不再派生子进程。
 */
private val uidNameCache = java.util.concurrent.ConcurrentHashMap<Int, String>()

private fun resolveUserName(uid: Int): String {
    uidNameCache[uid]?.let { return it }
    val name = try {
        val process = Runtime.getRuntime().exec(arrayOf("id", "-un", "$uid"))
        // 必须同时排空 stderr，否则子进程 stderr 缓冲区写满会阻塞其退出
        process.errorStream.close()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor()
        process.destroy()
        if (output.isNotEmpty()) output else "uid:$uid"
    } catch (_: Exception) {
        "uid:$uid"
    }
    uidNameCache[uid] = name
    return name
}

@Composable
fun ProcessListScreen(
    navBarBottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onBackPressed: () -> Unit = {}
) {
    val context = LocalContext.current
    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val isDark = isSystemInDarkTheme()

    var cpuUsage by remember { mutableStateOf(0f) }
    var gpuUsage by remember { mutableStateOf(0f) }
    var detailedList by remember { mutableStateOf<List<DetailedProcess>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // 用与组合绑定的作用域：离开页面时自动取消，避免原先每次刷新都新建一个
    // 永不取消的 CoroutineScope（每 2 秒泄漏一个）。
    val refreshScope = rememberCoroutineScope()

    fun doRefresh() {
        refreshScope.launch(Dispatchers.IO) {
            val cpu = try { readCpuUsage() } catch (_: Exception) { 0f }
            val gpu = try { readGpuUsage() } catch (_: Exception) { 0f }
            val rawList = try { readProcessList() } catch (_: Exception) { emptyList() }
            val detailed = buildDetailedProcessList(rawList)
            // 状态回到主线程再写，避免跨线程快照写入
            withContext(Dispatchers.Main.immediate) {
                cpuUsage = cpu
                gpuUsage = gpu
                detailedList = detailed
                isLoading = false
            }
        }
    }

    DisposableEffect(Unit) {
        doRefresh()
        val job: Job = refreshScope.launch(Dispatchers.Default) {
            while (true) {
                delay(2000)
                doRefresh()
            }
        }
        onDispose { job.cancel() }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
                title = stringResource(R.string.process_list_title),
                backdrop = glassPage.backdrop,
                navigationIcon = {
                    GlassIconButton(onClick = { onBackPressed() }) {
                        Icon(
                            imageVector = MiuixIcons.Glass.ChevronBackward,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = MiuixTheme.colorScheme.onSurface
                        )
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen, vertical = KiSpace.md),
                        horizontalArrangement = Arrangement.spacedBy(KiSpace.lg)
                    ) {
                        ProcessStatCard(
                            title = stringResource(R.string.process_cpu_usage),
                            value = "${cpuUsage.toInt()}%",
                            subtitle = stringResource(R.string.process_cpu_desc),
                            modifier = Modifier.weight(1f),
                            isDark = isDark,
                            accentColor = MiuixTheme.colorScheme.primary
                        )
                        ProcessStatCard(
                            title = stringResource(R.string.process_gpu_usage),
                            value = "${gpuUsage.toInt()}%",
                            subtitle = stringResource(R.string.process_gpu_desc),
                            modifier = Modifier.weight(1f),
                            isDark = isDark,
                            accentColor = Color(0xFF7C4DFF)
                        )
                    }
                }

                item {
                    KiSectionTitle(text = stringResource(R.string.process_list_all))
                }

                if (isLoading) {
                    item {
                        KiEmptyState(
                            title = stringResource(R.string.process_loading),
                            icon = MiuixIcons.Glass.Refresh,
                        )
                    }
                } else if (detailedList.isEmpty()) {
                    item {
                        KiEmptyState(
                            title = stringResource(R.string.process_no_processes),
                            icon = MiuixIcons.Glass.Tasks,
                        )
                    }
                } else {
                    itemsIndexed(
                        items = detailedList,
                        key = { _, item -> item.base.pid }
                    ) { index, dp ->
                        ProcessDetailItem(
                            modifier = Modifier.appListItemEntrance(index = index),
                            dp = dp,
                            isDark = isDark,
                            onKillClick = {
                                killProcessPid(context, dp.base.pid)
                                doRefresh()
                            },
                            canKill = !isTermuxAppSelf(dp.base, context)
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun ProcessStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    isDark: Boolean,
    accentColor: Color
) {
    MiuixCard(
        modifier = modifier
            .appReveal(delayMillis = 0, initialOffsetY = 8.dp)
            .clip(RoundedCornerShape(KiRadius.card))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surfaceVariant)
                .padding(KiSpace.xl)
        ) {
            Text(
                text = title,
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(modifier = Modifier.height(KiSpace.xs))
            KiMetric(text = value, color = accentColor)
            Spacer(modifier = Modifier.height(KiSpace.xs))
            Text(
                text = subtitle,
                fontSize = KiType.eyebrow,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun ProcessDetailItem(
    dp: DetailedProcess,
    modifier: Modifier = Modifier,
    isDark: Boolean,
    onKillClick: () -> Unit,
    canKill: Boolean
) {
    val base = dp.base

    MiuixCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = KiSpace.screen, vertical = KiSpace.xs)
            .clip(RoundedCornerShape(KiRadius.group))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surfaceVariant)
                .padding(KiSpace.xl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = base.name,
                            fontSize = KiType.title,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (base.isTermuxRelated) {
                            TermuxRelatedBadge()
                        }
                        ProcessStatusBadge(base = base)
                    }
                    Spacer(modifier = Modifier.height(KiSpace.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KiSpace.xl)
                    ) {
                        ProcessInfoChip(
                            label = stringResource(R.string.process_pid_label),
                            value = "${base.pid}"
                        )
                        ProcessInfoChip(
                            label = stringResource(R.string.process_user_label),
                            value = dp.user
                        )
                    }
                    Spacer(modifier = Modifier.height(KiSpace.sm))
                    Text(
                        text = dp.path,
                        fontSize = KiType.eyebrow,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Kill 按钮：Termux 本体进程不显示
                if (canKill) {
                    Spacer(modifier = Modifier.size(KiSpace.md))
                    KiTintBox(
                        color = kiStatusColor(KiStatus.Danger),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(36.dp)
                            .appClickable(pressedScale = 0.86f, onClick = onKillClick),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Glass.Close,
                            contentDescription = stringResource(R.string.kill_process_pid, base.pid),
                            modifier = Modifier.size(18.dp),
                            tint = kiStatusColor(KiStatus.Danger)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TermuxRelatedBadge() {
    // Termux 相关是「身份」而不是状态，用主题主色，避免与 Success 混淆
    val color = MiuixTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(KiRadius.xs))
            .background(color.copy(alpha = KiTintAlpha))
            .padding(horizontal = KiSpace.xs, vertical = KiSpace.xxs)
    ) {
        Text(
            text = "Termux",
            fontSize = KiType.micro,
            fontWeight = FontWeight.Medium,
            color = color
        )
    }
    Spacer(modifier = Modifier.size(KiSpace.xs))
}

/**
 * 与 OverviewScreen 卡片使用完全相同的状态判断逻辑（ProcessInfo.stateLabel +
 * 相同的颜色映射），保证进程页面与总览页进程卡片的状态展示一致。
 */
@Composable
private fun ProcessStatusBadge(base: ProcessInfo) {
    val color = when {
        base.isFrozen -> kiStatusColor(KiStatus.Danger)
        base.isRunning -> kiStatusColor(KiStatus.Success)
        base.isBackgroundRunning -> kiStatusColor(KiStatus.Warning)
        base.isSleeping -> kiStatusColor(KiStatus.Neutral)
        base.state == "D" -> kiStatusColor(KiStatus.Warning)
        base.state == "Z" -> kiStatusColor(KiStatus.Neutral)
        else -> kiStatusColor(KiStatus.Neutral)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(KiRadius.xs))
            .background(color.copy(alpha = KiTintAlpha))
            .padding(horizontal = KiSpace.sm, vertical = KiSpace.xxs)
    ) {
        Text(
            text = base.stateLabel,
            fontSize = KiType.micro,
            fontWeight = FontWeight.Medium,
            color = color
        )
    }
}

@Composable
private fun ProcessInfoChip(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label: ",
            fontSize = KiType.label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Text(
            text = value,
            fontSize = KiType.label,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}
