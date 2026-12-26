package com.termux.app.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiHostTheme
import ui.feice.mochi.theme.defaultShapes
import ui.feice.mochi.theme.defaultTextStyles

/**
 * Miuix ↔ Mochi 双主题桥接。
 *
 * 本项目采用「miuix 顶栏 + miuix 质感为骨、mochi 内容层为肉」的混合策略，
 * 而不是弃用 miuix 全量替换：
 * - 顶栏体系（GlassTopBarHost / GlassTerminalBar / TerminalTopBar）、系统栏与取景层
 *   继续由 MiuixTheme 与现有玻璃链路驱动，miuix 感完整保留；
 * - 页面内容层（分组列表、按钮、空态、对话框、输入、连续圆角 G2、科学留白）
 *   用 [MochiHostTheme] 注入 mochi 主题后，可直接使用 mochi 组件。
 *
 * 关键：把 MiuixTheme.colorScheme 精确映射为 MochiColorScheme，使两套组件在同一
 * 色板下渲染——动态取色 / Monet / 深浅色切换时，miuix 顶栏与 mochi 内容不会出现
 * 割裂色差。整合原则：用 miuix 的地方还是 miuix，用 mochi 的地方才是 mochi——
 * [KiMochiTheme] 只由使用 mochi 组件的页面自行包裹（公告板 / 软件源），
 * 不再全局挂载，OOBE 等 miuix 页面不经过 mochi 主题层。
 */
fun miuixColorsToMochi(c: Colors): MochiColorScheme {
    // 与 MiuixTheme 内部明暗判定保持完全一致的口径（background.luminance() < 0.5f），
    // 动态取色 / Monet 下两套主题不会出现一边深一边浅的割裂。
    val isDark = c.background.luminance() < 0.5f
    return MochiColorScheme(
        isDark = isDark,
        primary = c.primary,
        onPrimary = c.onPrimary,
        primaryContainer = c.primaryContainer,
        onPrimaryContainer = c.onPrimaryContainer,
        inversePrimary = c.onPrimaryVariant,
        secondary = c.secondary,
        onSecondary = c.onSecondary,
        secondaryContainer = c.secondaryContainer,
        onSecondaryContainer = c.onSecondaryContainer,
        tertiary = c.primaryVariant,
        onTertiary = c.onPrimaryVariant,
        tertiaryContainer = c.tertiaryContainer,
        onTertiaryContainer = c.onTertiaryContainer,
        background = c.background,
        onBackground = c.onBackground,
        surface = c.surface,
        onSurface = c.onSurface,
        surfaceVariant = c.surfaceVariant,
        onSurfaceVariant = c.onSurfaceVariantSummary,
        surfaceTint = c.primary,
        inverseSurface = c.onSurface,
        inverseOnSurface = c.surface,
        error = c.error,
        onError = c.onError,
        errorContainer = c.errorContainer,
        onErrorContainer = c.onErrorContainer,
        outline = c.outline,
        outlineVariant = c.dividerLine,
        scrim = c.windowDimming,
        shadow = c.dividerLine,
        surfaceBright = c.surfaceVariant,
        surfaceDim = c.surfaceContainerHigh,
        surfaceContainerLowest = c.background,
        surfaceContainerLow = c.surfaceVariant,
        surfaceContainer = c.surfaceContainer,
        surfaceContainerHigh = c.surfaceContainerHigh,
        surfaceContainerHighest = c.surfaceContainerHighest,
    )
}

/** 在 MiuixTheme 作用域内注入同步色板的 Mochi 主题；由使用 mochi 组件的页面自行包裹。 */
@Composable
fun KiMochiTheme(content: @Composable () -> Unit) {
    MochiHostTheme(
        colors = miuixColorsToMochi(MiuixTheme.colorScheme),
        textStyles = defaultTextStyles(),
        shapes = defaultShapes(),
        content = content,
    )
}

/** 供内容层读取的 mochi 语义色便捷入口（与 miuix 色板同步）。 */
object KiMochiTokens {
    val PageHorizontalPadding = ui.feice.mochi.theme.MochiDefaults.PageHorizontalPadding
    val SectionSpacing = ui.feice.mochi.theme.MochiDefaults.SectionSpacing
    val StageSpacing = ui.feice.mochi.theme.MochiDefaults.StageSpacing

    /** 单卡连续圆角（G2 曲率），对齐 mochi 的 26dp 分组卡片观感。 */
    val CardCorner = 26.dp

    /** 内容安全灰：兼容 miuix 的摘要文字色。 */
    @Composable
    @androidx.compose.runtime.ReadOnlyComposable
    fun muted(): Color = ui.feice.mochi.theme.MochiTheme.colorScheme.onSurfaceVariant
}
