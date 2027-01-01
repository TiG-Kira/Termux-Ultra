package com.termux.app.compose

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * 页面由跟手横滑直接带入时置为 true：目标页在拖动预览和落位首帧都跳过列表/内容入场，
 * 避免页面横向平移和逐项错峰淡入叠在一起造成二次跳动。
 */
val LocalPageEntranceSuppressed = compositionLocalOf { false }

/**
 * 全局交互细节动效。
 *
 * 这里只放「可复用、可叠加、遵循 [AppMotion] 曲线」的小粒度动效，页面无需自己维护
 * Animatable 生命周期：
 *
 * - [appPressScale] / [appClickable] / [appCombinedClickable]：按压时轻缩，松手用紧绷弹簧回落；
 * - [appListItemEntrance]：列表首屏逐项错峰淡入、上浮落位；
 * - [appReveal]：单块内容（空状态、卡片、标题）的轻量入场；
 * - [AppTransitions]：展开/收起与弹层进退的统一过渡，避免各处写默认线性/裸 tween。
 */
@Composable
fun Modifier.appPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.975f,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) pressedScale else 1f,
        animationSpec = if (pressed) {
            tween(durationMillis = AppMotion.FAST, easing = AppMotion.SoftOut)
        } else {
            AppMotion.snappySpring()
        },
        label = "appPressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 带回弹按压缩放的标准点击。按压缩到 [pressedScale]，松手弹簧回位；
 * 未按压时保持 1f，不影响原有布局与点击热区。
 */
@Composable
fun Modifier.appClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.975f,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .appPressScale(interactionSource = interactionSource, pressedScale = pressedScale, enabled = enabled)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick,
        )
}

/** 与 [appClickable] 同套按压反馈的单击/长按入口。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.appCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.975f,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    role: Role? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .appPressScale(interactionSource = interactionSource, pressedScale = pressedScale, enabled = enabled)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}

/**
 * 列表项入场：按 [index] 错峰（单步 [staggerMillis]，最多叠 [maxStagger] 项），
 * 轻上浮 + 微缩放 + 淡入，曲线用 [AppMotion.Push]，首帧不会同时"弹"出来。
 *
 * 用 graphicsLayer 只做绘制变换，不改变测量尺寸，在 Lazy 列表里不会抖动布局。
 */
@Composable
fun Modifier.appListItemEntrance(
    index: Int,
    initialOffsetY: Dp = 16.dp,
    initialScale: Float = 0.985f,
    durationMillis: Int = AppMotion.EMPHASIS,
    staggerMillis: Int = 28,
    maxStagger: Int = 8,
): Modifier {
    val suppressed = LocalPageEntranceSuppressed.current
    val progress = remember { Animatable(if (suppressed) 1f else 0f) }
    val delayMillis = index.coerceIn(0, maxStagger) * staggerMillis
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMillis,
                    delayMillis = delayMillis,
                    easing = AppMotion.Push,
                ),
            )
        }
    }
    val offsetPx = with(LocalDensity.current) { initialOffsetY.toPx() }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * offsetPx
        val scale = initialScale + (1f - initialScale) * p
        scaleX = scale
        scaleY = scale
    }
}

/** 单块内容轻量入场，支持延迟与缩放，用于空状态、分区首卡等非列表元素。 */
@Composable
fun Modifier.appReveal(
    delayMillis: Int = 0,
    initialOffsetY: Dp = 12.dp,
    initialScale: Float = 0.985f,
    durationMillis: Int = AppMotion.EMPHASIS,
): Modifier {
    val suppressed = LocalPageEntranceSuppressed.current
    val progress = remember { Animatable(if (suppressed) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMillis,
                    delayMillis = delayMillis,
                    easing = AppMotion.SoftOut,
                ),
            )
        }
    }
    val offsetPx = with(LocalDensity.current) { initialOffsetY.toPx() }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * offsetPx
        val scale = initialScale + (1f - initialScale) * p
        scaleX = scale
        scaleY = scale
    }
}

/** 统一展开/收起与弹层进退过渡，替代各页各写一套默认/线性动画。 */
object AppTransitions {
    val ExpandEnter: EnterTransition =
        expandVertically(
            animationSpec = AppMotion.gentleSpring<IntSize>(),
            expandFrom = Alignment.Top,
        ) + fadeIn(
            animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftOut),
        )

    val ExpandExit: ExitTransition =
        shrinkVertically(
            animationSpec = AppMotion.gentleSpring<IntSize>(),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(
            animationSpec = tween(durationMillis = AppMotion.FAST, easing = AppMotion.SoftIn),
        )

    val DialogEnter: EnterTransition =
        fadeIn(
            animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftOut),
        ) + scaleIn(
            animationSpec = tween(durationMillis = AppMotion.SLOW, easing = AppMotion.Push),
            initialScale = 0.94f,
        )

    val DialogExit: ExitTransition =
        fadeOut(
            animationSpec = tween(durationMillis = AppMotion.FAST, easing = AppMotion.SoftIn),
        ) + scaleOut(
            animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftIn),
            targetScale = 0.96f,
        )
}
