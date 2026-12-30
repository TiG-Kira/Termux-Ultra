package com.termux.app.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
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
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 界面设计令牌（v3 · 组件回归 miuix）。
 *
 * 组件实现统一使用 miuix（Text / Icon / Button / MiuixTheme 色板），
 * 不引入额外的第三方主题依赖。
 *
 * v3 保留的是「科学留白 + 大圆角」的数值口径：
 * 页面左右 16dp、分区间距 28dp、分组卡片 26dp、面板 32dp。
 * 所有公开符号与签名保持不变，引用页无需改动。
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

    /** 页面左右安全边距：正文对齐基线（16dp）。 */
    val screen: Dp = 16.dp

    /** 卡片之间与网格之间的间距。 */
    val gutter: Dp = 12.dp

    /** 分组（section）之间的间距，与组内行距保持 3:1 以上。 */
    val section: Dp = 28.dp
}

object KiRadius {
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp

    /** 卡片内部的大块：快捷入口、提示卡这类「卡中卡」。 */
    val lg: Dp = 18.dp

    /** 卡片主圆角：分组卡片 26dp 的口径。 */
    val card: Dp = 26.dp

    /** 设置分组卡：与主卡同口径，一屏多卡时保持节奏一致。 */
    val group: Dp = 26.dp

    /** 弹层 / 底部面板：面板 32dp 圆角。 */
    val sheet: Dp = 32.dp

    /** 图片、图标底块等内部元素。 */
    val inner: Dp = 14.dp
}

/**
 * 字阶。每一档承担固定职责，页面不再出现 13/14/15 这种彼此差 1sp 的堆叠：
 * 相邻档位比都 ≥1.3，主要层级比 ≥1.5。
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

    /** 16sp：卡片标题、列表主行。 */
    val title: TextUnit = 16.sp

    /** 19sp：页面内区块标题。 */
    val heading: TextUnit = 19.sp

    /** 22sp：次级数值（一张卡里并列的两个计数）。 */
    val readout: TextUnit = 22.sp

    /** 28sp：仪表卡主数值。 */
    val metric: TextUnit = 28.sp

    /** 34sp：Hero 级数值。 */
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
    color: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = KiType.eyebrow,
        fontWeight = FontWeight.Medium,
        letterSpacing = KiType.eyebrowTracking,
        color = color,
        maxLines = 1,
    )
}

/** 仪表卡主数值：大、紧、成块。 */
@Composable
fun KiMetric(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.onSurface,
    size: TextUnit = KiType.metric,
) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = size,
        fontWeight = FontWeight.Bold,
        letterSpacing = KiType.metricTracking,
        color = color,
        maxLines = 1,
    )
}

/**
 * 分组标题：设置页与长列表的分区抬头。
 *
 * 与 miuix SmallTitle 的区别是要带右侧说明与统一的上下留白；分组之间用
 * [KiSpace.section] 拉开，组内首项紧贴标题，符合「相关项靠近」。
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
            .padding(start = KiSpace.xxl, end = KiSpace.xxl, top = KiSpace.lg, bottom = KiSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text,
            fontSize = KiType.label,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
        if (hint != null) {
            Text(
                text = hint,
                fontSize = KiType.micro,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                maxLines = 1,
            )
        }
    }
}

/** 状态色块底：图标底板、徽章、计数器共用同一种浓度与圆角。 */
@Composable
fun KiTintBox(
    color: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(KiRadius.inner),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftOut),
        label = "kiTintBoxColor",
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(animatedColor.copy(alpha = KiTintAlpha)),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** 状态点：比整块底色更安静的状态标识，用于列表行与摘要条。 */
@Composable
fun KiStatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 7.dp) {
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftOut),
        label = "kiStatusDotColor",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(animatedColor),
    )
}

/** 行间隔线的统一缩进，与卡片内容左缘对齐。 */
@Composable
fun KiRowDivider(modifier: Modifier = Modifier, inset: Dp = KiSpace.xl) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = inset)
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

/**
 * 通用空状态 / 失败状态（miuix 实现）。
 *
 * 空状态不只是一句灰字：先给图标定调，再给一句现状，需要时补一句解释，
 * 最后给出可执行的下一步。列表页、文件页、软件源页、公告页都用同一套结构，
 * 避免每个页面对「没有内容」各写一种排版。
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
    /** 蓝底主色按钮文字色；留空则沿用 miuix Button 默认内容色。 */
    actionTextColor: Color? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .appReveal(delayMillis = 40, initialOffsetY = 8.dp, initialScale = 0.99f)
            .padding(top = topPadding, bottom = KiSpace.huge),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null || iconPainter != null) {
            KiTintBox(
                color = MiuixTheme.colorScheme.primary,
                shape = RoundedCornerShape(KiRadius.card),
                modifier = Modifier.size(72.dp),
            ) {
                when {
                    icon != null -> Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                    )
                    iconPainter != null -> Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(KiSpace.xxl))
        }
        Text(
            text = title,
            fontSize = KiType.title,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!description.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(KiSpace.md))
            Text(
                text = description,
                fontSize = KiType.label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = KiSpace.xxl),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(KiSpace.xxl))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary),
            ) {
                if (actionTextColor != null) {
                    Text(text = actionLabel, fontSize = KiType.body, color = actionTextColor)
                } else {
                    Text(text = actionLabel, fontSize = KiType.body)
                }
            }
        }
    }
}

/** 页面顶部与悬浮底栏之间的最小留白，各页 contentPadding 统一取它。 */
val KiContentBottomGap: Dp = KiSpace.xxl

/** 仪表卡统一高度：宽卡。 */
val KiWideCardHeight: Dp = 188.dp

/** 摘要条高度。 */
val KiStatusStripHeight: Dp = 62.dp
