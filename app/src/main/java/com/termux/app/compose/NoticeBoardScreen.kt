package com.termux.app.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.glass.Refresh
import top.yukonga.miuix.kmp.icon.glass.Tasks
import top.yukonga.miuix.kmp.icon.MiuixIcons
import androidx.compose.foundation.background
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * 公告板页面：完整渲染仓库 NOTICE.md（GitHub Markdown，与系统更新 release 说明同款渲染）。
 */
@Composable
fun NoticeBoardScreen(onBack: () -> Unit) {
    // 本页内容卡片使用 mochi 组件（KiMochiCard / MochiProgressRing），
    // mochi 主题由页面局部挂载（KiTerminalTheme 不再全局提供）。
    KiMochiTheme {
        NoticeBoardContent(onBack)
    }
}

@Composable
private fun NoticeBoardContent(onBack: () -> Unit) {
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val density = LocalDensity.current
    val systemNavBarsHeight = with(density) {
        WindowInsets.navigationBars.getBottom(density).toDp()
    }
    val state by NoticeBoardRepository.state.collectAsState()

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
                        item {
                            KiEmptyState(
                                title = stringResource(R.string.notice_board_empty),
                                icon = MiuixIcons.Glass.Tasks,
                            )
                        }
                    } else {
                        item(key = "notice_content") {
                            // mochi 内容层：G2 连续圆角分组卡片 + 科学留白承载公告正文，
                            // 与 miuix 顶栏共享同步色板，miuix 质感保留。
                            KiMochiCard(
                                modifier = Modifier.fillMaxWidth().padding(top = KiSpace.md),
                            ) {
                                MarkdownContent(
                                    text = s.content,
                                    modifier = Modifier.fillMaxWidth().padding(KiSpace.xl),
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
                            ui.feice.mochi.basic.MochiProgressRing(progress = null)
                        }
                    }
                }
                NoticeBoardState.Failed -> {
                    item(key = "notice_failed") {
                        KiEmptyState(
                            title = stringResource(R.string.notice_board_empty),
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
