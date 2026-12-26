package com.termux.app.compose

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * Mochi 内容层工具箱（miuix × mochi 混合）。
 *
 * 顶栏继续由 miuix 玻璃链路提供，本文件只封装**页面内容区**的 mochi 组件：
 * G2 连续圆角卡片、iOS 风格分组列表、按钮与确认对话框。所有配色来自
 * [KiMochiTheme] 注入的、与 MiuixTheme 同步的 MochiColorScheme，因此
 * 与 miuix 顶栏不会出现色差，整体 miuix 质感保留。
 *
 * 设计口径（遵循 mochi 的组合与留白规范）：
 * - 一屏一个视觉焦点，卡片不套卡片；
 * - 页面左右统一 [MochiDefaults.PageHorizontalPadding]（16dp）；
 * - 分区之间 [MochiDefaults.SectionSpacing]（28dp），不把每个块都塞进卡片。
 */

/** G2 连续圆角的分组卡片容器：用于总览仪表、状态面板等内容块。 */
@Composable
fun KiMochiCard(
    modifier: Modifier = Modifier,
    shape: Shape = MochiRoundedRectangle(KiRadius.card),
    color: Color = MochiTheme.colorScheme.surfaceContainerLow,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    MochiSurface(
        modifier = modifier,
        shape = shape,
        color = color,
        onClick = onClick,
        enabled = enabled,
        content = content,
    )
}

/** 分组列表卡片（带小标题与脚注），对应 mochi 的 MochiListSection。 */
@Composable
fun KiMochiListSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable () -> Unit,
) {
    MochiListSection(
        modifier = modifier,
        header = header,
        footer = footer,
        content = content,
    )
}

/** 单行设置项 / 列表行，对应 mochi 的 MochiListRow（单色前导图标、无多余描边）。 */
@Composable
fun KiMochiListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    MochiListRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        value = value,
        onClick = onClick,
        chevron = chevron,
        enabled = enabled,
        destructive = destructive,
        leading = leading,
        trailing = trailing,
    )
}

/** 内容区主按钮：纯文字、自适应内容宽度，避免把所有按钮拉伸成等权胶囊。 */
@Composable
fun KiMochiActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: MochiButtonStyle = MochiButtonStyle.Filled,
    content: (@Composable RowScope.() -> Unit)? = null,
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = style,
    ) {
        if (content != null) content() else ui.feice.mochi.basic.Text(label)
    }
}

/** 确认对话框：mochi 的标准按钮角色（取消 / 主操作 / 危险操作）。 */
@Composable
fun KiMochiConfirmDialog(
    visible: Boolean,
    title: String,
    message: String? = null,
    confirmLabel: String,
    cancelLabel: String = "取消",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actions: ImmutableList<MochiDialogAction> = persistentListOf(
        MochiDialogAction(cancelLabel, MochiDialogActionRole.Cancel),
        MochiDialogAction(
            confirmLabel,
            if (destructive) MochiDialogActionRole.Destructive else MochiDialogActionRole.Primary,
            onClick = onConfirm,
        ),
    )
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        actions = actions,
    )
}
