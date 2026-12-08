package com.termux.app.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 渐进模糊半径（px）：与 Kiba 底栏同值，够糊但不会把文字拖成一团。 */
private const val EdgeFadeBlurPx = 80f

/**
 * 底栏下缘的「渐隐 + 渐进模糊」蒙版，口径对齐 Kiba 的 `BottomBarEdgeMask`。
 *
 * 滚到浮动底栏下的内容向屏幕下缘渐隐进主题底色；真·高级材质（柔光玻璃+ / 液态玻璃）
 * 再叠一层真实高斯模糊，越靠近底缘越糊。蒙版画在 `bottomBar` 槽内——即取景层子树
 * 之外，采样页面内容不会成环，也不参与 Scaffold 测量。
 *
 * 渐隐 stops（0.00 透明 / 0.35→0.30 / 0.70→0.62 / 1.00→0.92）同时是顶栏上缘渐隐
 * 蒙版的镜像源（见 [com.termux.app.compose.liquid.LiquidTopBarSkin]）：上缘沉入强度
 * 与底缘一致，改一处就得同步另一处。
 *
 * @param backdrop 页面内容的 miuix 取景层；null 时只画渐隐、不叠模糊
 * @param progressive 是否叠渐进模糊（真·高级材质且着色器可用时生效）
 */
@Composable
fun BottomBarEdgeMask(
    backdrop: Backdrop?,
    progressive: Boolean,
    modifier: Modifier = Modifier,
) {
    val fadeColor = MiuixTheme.colorScheme.surface
    val blurActive = progressive && backdrop != null && isRuntimeShaderSupported()
    Box(
        modifier = modifier
            .then(
                if (blurActive) {
                    // 固定模糊半径 + 竖向遮罩：遮罩把 blur 从顶部的 0 拉到下缘满强度，
                    // 视觉等价于「越靠近底缘越糊」的渐进模糊，且不依赖 0.9.5-rc01
                    // 尚未提供的 progressiveTextureBlur 扩展。
                    Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { RectangleShape },
                            effects = { blur(EdgeFadeBlurPx) },
                        )
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = edgeFadeBrush(Color.White), blendMode = BlendMode.DstIn)
                        }
                } else {
                    Modifier
                },
            )
            .drawBehind {
                drawRect(brush = edgeFadeBrush(fadeColor))
            },
    )
}

/**
 * 下缘渐隐的 alpha 分布：顶边完全透明，向下逐级加深，底缘 0.92。
 *
 * 与顶栏上缘蒙版的 stops（0.92 / 0.62 / 0.30 / 透明）互为镜像——只取 alpha 通道，
 * 同一函数既当模糊遮罩（传白）又当叠色层（传页面底色）。
 */
private fun edgeFadeBrush(color: Color): Brush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.00f to color.copy(alpha = 0f),
        0.35f to color.copy(alpha = 0.30f),
        0.70f to color.copy(alpha = 0.62f),
        1.00f to color.copy(alpha = 0.92f),
    ),
)
