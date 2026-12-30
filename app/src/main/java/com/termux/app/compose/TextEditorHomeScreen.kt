package com.termux.app.compose

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import com.termux.R
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.icon.glass.Edit
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.termux.app.compose.pagePaddingWithoutTop

/**
 * 文本编辑器主页：显示最近编辑文件 + 快捷入口（新建 / 打开）。
 *
 * @param onClose 返回上一页
 * @param onNewFile 点击「新建文本」
 * @param onPickFile 点击「打开文件」
 * @param onOpenRecent 点击最近文件条目，参数是文件路径
 * @param onImportSystemFile 顶栏「从系统存储导入」，为 null 时不显示该入口
 * @param overlayContent 弹窗槽。miuix 弹窗必须挂在 Scaffold 内才会被 MiuixPopupHost 渲染
 */
@Composable
fun TextEditorHomeScreen(
    onClose: () -> Unit,
    onNewFile: () -> Unit,
    onPickFile: () -> Unit,
    onOpenRecent: (String) -> Unit,
    onImportSystemFile: (() -> Unit)? = null,
    overlayContent: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    // 本页在 MainScreen 取景层之外，自建一层供玻璃顶栏折射页面内容
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()

    var recentFiles by remember {
        mutableStateOf(RecentFilesManager.getRecentList(context))
    }

    // 每次进入屏幕刷新一次
    LaunchedEffect(Unit) {
        recentFiles = RecentFilesManager.getRecentList(context)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            GlassTopAppBar(
                progressiveBlur = LocalGlassProgressiveBlur.current,
                title = stringResource(R.string.text_editor_home_title),
                backdrop = glassPage.backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = { onClose() }) {
                        Icon(
                            imageVector = MiuixIcons.Glass.ChevronBackward,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                actions = {
                    if (onImportSystemFile != null) {
                        GlassIconButton(onClick = onImportSystemFile) {
                            Icon(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.ic_folder),
                                contentDescription = "从系统存储导入",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                // 挂载取景层 + 铺不透明 Miuix 底色：顶栏带区模糊才有内容可采（防墨团）
                .then(glassPage.contentModifier)
                .background(MiuixTheme.colorScheme.surface)
                .padding(pagePaddingWithoutTop(innerPadding))
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = KiSpace.screen, end = KiSpace.screen,
                top = innerPadding.calculateTopPadding() + KiSpace.md, bottom = KiContentBottomGap
            ),
            verticalArrangement = Arrangement.spacedBy(KiSpace.gutter)
        ) {
            // ===== 顶部两个大按钮：新建 / 打开 =====
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(KiSpace.gutter)
                ) {
                    ActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Add,
                        title = stringResource(R.string.text_editor_new_file),
                        subtitle = "新建空白文件",
                        onClick = onNewFile
                    )
                    ActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.text_editor_open_file),
                        subtitle = "选择 Termux 中的文件",
                        onClick = onPickFile
                    )
                }
            }

            // ===== 最近编辑标题 =====
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = KiSpace.md, bottom = KiSpace.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.text_editor_recent_files),
                        fontSize = KiType.title,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (recentFiles.isNotEmpty()) {
                        Text(
                            text = "${recentFiles.size}",
                            fontSize = KiType.label,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            if (recentFiles.isEmpty()) {
                // ===== 空状态 =====
                item {
                    KiEmptyState(
                        title = stringResource(R.string.text_editor_empty_recent),
                        icon = MiuixIcons.Glass.Edit,
                        topPadding = KiSpace.xxl,
                    )
                }
            } else {
                // ===== 最近文件列表 =====
                itemsIndexed(recentFiles, key = { _, it -> it.path }) { index, fileRecord ->
                    RecentFileItem(
                        modifier = Modifier.appListItemEntrance(index = index),
                        record = fileRecord,
                        onClick = { onOpenRecent(fileRecord.path) },
                        onRemove = {
                            RecentFilesManager.removeRecent(context, fileRecord.path)
                            recentFiles = RecentFilesManager.getRecentList(context)
                        }
                    )
                }
            }
        }
        // 弹窗必须留在 Scaffold 内部，否则注册不到 MiuixPopupHost 上、点击无反应
        overlayContent()
    }
}

@Composable
private fun ActionCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.appClickable(pressedScale = 0.97f) { onClick() },
        cornerRadius = KiRadius.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(KiSpace.xl),
            verticalArrangement = Arrangement.spacedBy(KiSpace.lg)
        ) {
            KiTintBox(
                color = MiuixTheme.colorScheme.primary,
                shape = RoundedCornerShape(KiRadius.inner),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                fontSize = KiType.title,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun RecentFileItem(
    record: RecentFilesManager.RecentFile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val file = File(record.path)
    val dateFormatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(KiRadius.md))
            .appClickable(pressedScale = 0.985f) { onClick() },
        cornerRadius = KiRadius.md,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Color(0xFF0EA5E9).copy(alpha = 0.12f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = Color(0xFF0EA5E9),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeStr = runCatching {
                    Formatter.formatShortFileSize(context, record.fileSize)
                }.getOrDefault("—")
                val dateStr = runCatching {
                    dateFormatter.format(Date(record.lastModified))
                }.getOrDefault("")
                Text(
                    text = "$sizeStr · $dateStr",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f)
                )
                Text(
                    text = record.path,
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.text_editor_delete),
                    modifier = Modifier.size(18.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}
