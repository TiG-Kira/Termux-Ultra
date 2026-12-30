package com.termux.app.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.glass.Refresh
import top.yukonga.miuix.kmp.icon.glass.Tasks
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 公告板页面：完整渲染仓库 NOTICE.md（GitHub Markdown，与系统更新 release 说明同款渲染）。
 *
 * 顶栏只承载公告板页面标题；正文按主标题（一级 / 二级标题）拆分为独立分组，
 * 每个主标题及其下方子内容包裹在一张 miuix 卡片中，滚动时各区块边界清晰。
 */
@Composable
fun NoticeBoardScreen(onBack: () -> Unit) {
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val density = LocalDensity.current
    val systemNavBarsHeight = with(density) {
        WindowInsets.navigationBars.getBottom(density).toDp()
    }
    val state by NoticeBoardRepository.state.collectAsState()
    val sections = remember(state) {
        (state as? NoticeBoardState.Ready)
            ?.content
            ?.takeIf { it.isNotBlank() }
            ?.let(::splitNoticeBoardSections)
            .orEmpty()
    }

    // 公告讲究时效，进页面强制拉一次最新内容（仓库内部仍有 10 分钟缓存兜底）
    LaunchedEffect(Unit) { NoticeBoardRepository.refresh() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
                title = stringResource(R.string.notice_board_title),
                backdrop = glassPage.backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(glassPage.contentModifier)
                // 取景层内铺不透明 Miuix 底色，带区模糊采不到透明（防墨团）
                .background(MiuixTheme.colorScheme.surface)
                .padding(pagePaddingWithoutTop(padding))
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = standaloneContentPadding(
                padding,
                start = KiSpace.screen, end = KiSpace.screen, bottom = systemNavBarsHeight + KiContentBottomGap
            )
        ) {
            when (val s = state) {
                is NoticeBoardState.Ready -> {
                    if (s.content.isBlank()) {
                        item(key = "notice_empty") {
                            KiEmptyState(
                                title = stringResource(R.string.notice_board_empty),
                                icon = MiuixIcons.Glass.Tasks,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = sections,
                            key = { index, _ -> "notice_section_$index" }
                        ) { index, section ->
                            Card(
                                modifier = Modifier
                                    .appListItemEntrance(index = index)
                                    .fillMaxWidth()
                                    .padding(top = if (index == 0) KiSpace.md else KiSpace.lg),
                                cornerRadius = KiRadius.card,
                                insideMargin = PaddingValues(KiSpace.xl),
                                colors = CardDefaults.defaultColors(
                                    color = MiuixTheme.colorScheme.surfaceVariant,
                                    contentColor = MiuixTheme.colorScheme.onSurface,
                                ),
                            ) {
                                MarkdownContent(
                                    text = section,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                NoticeBoardState.Loading -> {
                    item(key = "notice_loading") {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = KiSpace.huge * 1.5f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                NoticeBoardState.Failed -> {
                    item(key = "notice_failed") {
                        KiEmptyState(
                            title = stringResource(R.string.notice_board_failed),
                            icon = MiuixIcons.Glass.Refresh,
                            actionLabel = stringResource(R.string.github_retry),
                            onAction = { NoticeBoardRepository.refresh() },
                        )
                    }
                }
            }
        }
    }
}

private val NoticeMainHeadingRegex = Regex("^#{1,2}\\s+")
private val NoticeFenceRegex = Regex("^(`{3,}|~{3,})\\s*([A-Za-z0-9+#_.-]*)\\s*$")

/**
 * 按一级 / 二级主标题拆分公告正文；围栏代码块内的 # 行不参与拆分。
 * 首个主标题之前的导语（若有）单独成组。
 */
private fun splitNoticeBoardSections(markdown: String): List<String> {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val sections = mutableListOf<String>()
    val current = StringBuilder()
    var openFence: String? = null

    fun flush() {
        val text = current.toString().trim()
        if (text.isNotEmpty()) sections.add(text)
        current.setLength(0)
    }

    for (line in lines) {
        val trimmed = line.trim()
        val fence = openFence
        if (fence != null) {
            current.append(line).append('\n')
            if (line.trimStart().startsWith(fence)) openFence = null
            continue
        }
        val fenceMatch = NoticeFenceRegex.matchEntire(trimmed)
        if (fenceMatch != null) {
            openFence = fenceMatch.groupValues[1]
            current.append(line).append('\n')
            continue
        }
        if (NoticeMainHeadingRegex.containsMatchIn(trimmed)) flush()
        current.append(line).append('\n')
    }
    flush()
    return sections
}
