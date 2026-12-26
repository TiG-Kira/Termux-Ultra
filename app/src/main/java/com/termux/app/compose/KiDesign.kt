package com.termux.app.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiHorizontalDivider
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 界面设计令牌（v3 · miuix × mochi 混合版）。
 *
 * 与 v2 的分工：
 * - 顶栏体系与色板真源仍是 miuix，miuix 质感完整保留；
 * - 间距与圆角刻度对齐 mochi 的「科学留白」与 G2 连续圆角：
 *   页面左右对齐基线 16dp（MochiDefaults.PageHorizontalPadding）、
 *   分区间距 28dp（MochiDefaults.SectionSpacing）、
 *   舞台呼吸间距 36dp（MochiDefaults.StageSpacing）、
 *   分组卡片 26dp 连续圆角（与 mochi MochiListCard 同口径）。
 * - 所有公开符号与签名保持不变，20+ 引用页无需改动即可获得新视觉语言。
 */
object KiSpace {
    /** 组内微距：图标与文字、行与行之间。 */
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 6.dp
    val md: Dp = 8.dp
    val lg: Dp = 12.dp
    val xl: Dp = 16.dp
    val xxl: Dp = 20.dp
    val huge: Dp = 28.dp

    /** 页面左右安全边距：与 mochi 正文对齐基线共线。 */
    val screen: Dp = MochiDefaults.PageHorizontalPadding

    /** 卡片之间与网格之间的间距。 */
    val gutter: Dp = 12.dp

    /** 分组（section）之间的间距，与组内行距保持 3:1 以上。 */
    val section: Dp = MochiDefaults.SectionSpacing
}

object KiRadius {
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp

    /** 卡片内部的大块：快捷入口、提示卡这类「卡中卡」。 */
    val lg: Dp = 18.dp

    /** 卡片主圆角：对齐 mochi 分组卡片 26dp 连续圆角。 */
    val card: Dp = 26.dp

    /** 设置分组卡：与主卡同口径，一屏多卡时保持节奏一致。 */
    val group: Dp = 26.dp

    /** 弹层 / 底部面板：对齐 mochi 的 32dp 面板圆角。 */
    val sheet: Dp = 32.dp

    /** 图片、图标底块等内部元素。 */
    val inner: Dp = 14.dp
}

/**
 * 字阶。对齐 mochi 的 iOS 风格字号梯度，同时保持相邻档位比 ≥1.3：
 * 承担固定职责，页面不再出现 13/14/15 这种彼此差 1sp 的堆叠。
 */
object KiType {
    /** 10sp：角标、单位、极小的辅助计数。 */
    val micro: TextUnit = 10.sp

    /** 11sp：卡片眉标、图表轴标签。 */
    val eyebrow: TextUnit = 11.sp

    /** 12sp：行内说明、状态行。 */
    val label: TextUnit = 12.sp

    /** 14sp：正文。 */
    val body: TextUnit = 14.sp

    /** 16sp：卡片标题、列表主行（对应 mochi list body 的紧凑中文档）。 */
    val title: TextUnit = 16.sp

    /** 19sp：页面内区块标题。 */
    val heading: TextUnit = 19.sp

    /** 22sp：次级数值（一张卡里并列的两个计数）。 */
    val readout: TextUnit = 22.sp

    /** 28sp：仪表卡主数值。 */
    val metric: TextUnit = 28.sp

    /** 34sp：Hero 级数值（对应 mochi largeTitle 34sp）。 */
    val display: TextUnit = 34.sp

    /** 眉标字距：中文不需要西文那种大字距，收敛到 0.4。 */
    val eyebrowTracking: TextUnit = 0.4.sp

    /** 数值字距：大字号收紧一点，数字成块更稳。 */
    val metricTracking: TextUnit = (-0.6).sp
}

/**
 * 状态语义色。
 *
 * 只在前端派生，不改 Miuix 主题色板：绿/橙/红是「状态」而非「品牌色」，
 * 必须独立于动态取色，否则开了动态壁纸后成功色会跟着壁纸漂走。
 * 暗色下换高位色号，避免亮色值在深底上发灰。
 */
enum class KiStatus { Success, Warning, Danger, Neutral }

@Composable
@ReadOnlyComposable
fun kiStatusColor(status: KiStatus): Color {
    val dark = isSystemInDarkTheme()
    return when (status) {
        KiStatus.Success -> if (dark) Color(0xFF30D158) else Color(0xFF34C759)
        KiStatus.Warning -> if (dark) Color(0xFFFF9F0A) else Color(0xFFF08C00)
        KiStatus.Danger -> if (dark) Color(0xFFFF453A) else Color(0xFFE0342A)
        KiStatus.Neutral -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
}

/** 状态色在浅底上的填充浓度。 */
const val KiTintAlpha = 0.10f

/** 卡片眉标：小写、宽字距、弱色，承担「这张卡在说什么」而不与数值抢注意力。 */
@Composable
fun KiEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MochiTheme.colorScheme.onSurfaceVariant,
) {
    MochiText(
        text = text,
        modifier = modifier,
        style = MochiTheme.textStyles.footnote,
        color = color,
        maxLines = 1,
    )
}

/** 仪表卡主数值：大、紧、成块，取 mochi 字阶的行高与居中基线。 */
@Composable
fun KiMetric(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MochiTheme.colorScheme.onSurface,
    size: TextUnit = KiType.metric,
) {
    MochiText(
        text = text,
        modifier = modifier,
        style = MochiTheme.textStyles.titleLarge.copy(
            fontSize = size,
            fontWeight = FontWeight.Bold,
            letterSpacing = KiType.metricTracking,
        ),
        color = color,
        maxLines = 1,
    )
}

/**
 * 分组标题：设置页与长列表的分区抬头。
 *
 * 对齐 mochi MochiListSectionHeader 的口径：正文级字重、次要色、16dp 左缘与
 * 列表行文字共线；分组之间用 [KiSpace.section] 拉开，相关项靠近标题。
 */
@Composable
fun KiSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = KiSpace.xl, end = KiSpace.xl, top = KiSpace.lg, bottom = KiSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        MochiText(
            text = text,
            style = MochiTheme.textStyles.navTitle,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (hint != null) {
            MochiText(
                text = hint,
                style = MochiTheme.textStyles.footnote,
                color = MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
            )
        }
    }
}

/** 状态色块底：图标底板、徽章、计数器共用同一种浓度与 G2 连续圆角。 */
@Composable
fun KiTintBox(
    color: Color,
    modifier: Modifier = Modifier,
    shape: Shape = MochiRoundedRectangle(KiRadius.inner),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = KiTintAlpha)),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** 状态点：比整块底色更安静的状态标识，用于列表行与摘要条。 */
@Composable
fun KiStatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 7.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}

/** 行间隔线的统一缩进与 G2 主题描边，与卡片内容左缘对齐。 */
@Composable
fun KiRowDivider(modifier: Modifier = Modifier, inset: Dp = KiSpace.xl) {
    MochiHorizontalDivider(
        modifier = modifier.padding(horizontal = inset),
        color = MochiTheme.colorScheme.outlineVariant,
    )
}

/**
 * 通用空状态 / 失败状态（mochi 版）。
 *
 * 底层改用 MochiEmptyState：居中标题 + 说明 + 主按钮的标准层级与呼吸留白，
 * 图标底块与状态色仍沿用 miuix 色板，保持整体 miuix 感。
 * 所有既有参数签名不变，列表页、文件页、软件源页、公告页与终端空态继续复用。
 */
@Composable
fun KiEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    topPadding: Dp = KiSpace.huge * 2.5f,
    /** 蓝底主色按钮文字色；留空则沿用 mochi Filled 按钮默认内容色。 */
    actionTextColor: Color? = null,
) {
    MochiEmptyState(
        title = title,
        modifier = modifier.padding(top = topPadding),
        message = description,
        icon = if (icon != null || iconPainter != null) {
            {
                KiTintBox(
                    color = MiuixTheme.colorScheme.primary,
                    shape = MochiRoundedRectangle(KiRadius.card),
                    modifier = Modifier.size(72.dp),
                ) {
                    when {
                        icon != null -> MiuixIcon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                        iconPainter != null -> MiuixIcon(
                            painter = iconPainter,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        } else null,
        action = if (actionLabel != null && onAction != null) {
            {
                MochiButton(
                    onClick = onAction,
                    style = MochiButtonStyle.Filled,
                ) {
                    MochiText(
                        text = actionLabel,
                        color = actionTextColor ?: Color.Unspecified,
                    )
                }
            }
        } else null,
    )
}

/** 页面顶部与悬浮底栏之间的最小留白，各页 contentPadding 统一取它。 */
val KiContentBottomGap: Dp = KiSpace.xxl

/** 仪表卡统一高度：宽卡。 */
val KiWideCardHeight: Dp = 188.dp

/** 摘要条高度。 */
val KiStatusStripHeight: Dp = 62.dp
