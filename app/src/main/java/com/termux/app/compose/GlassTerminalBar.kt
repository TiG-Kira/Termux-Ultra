package com.termux.app.compose

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassShadow
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.material.drawGlassEdge
import top.yukonga.miuix.kmp.material.drawGlassMask
import top.yukonga.miuix.kmp.material.drawGlassRim
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 玻璃栏的亮暗取色口径。
 *
 * - [Light] / [Dark]：强制亮色 / 暗色玻璃（按钮底板、描边、默认文字色整套切换）。
 * - [System]：跟随系统亮暗主题（等价 GlassTopAppBarDefaults 的 isDarkTheme()）。
 */
enum class GlassTerminalBarColorStyle {
    Light,
    Dark,
    System,
}

/**
 * 终端栏玻璃面板（[GlassTerminalBarActionsPanel]）的取色上下文。
 *
 * 官方 miuix-glass 的顶栏上下文（LocalGlassHeaderContext）是 internal API，不再对外下发；
 * 面板对齐栏的材质/描边/底板改走本应用侧 composition local，由 [GlassTerminalBar]
 * 按传给悬浮卡片玻璃的同一组参数下发。
 */
internal class GlassTerminalBarContext(
    val style: GlassStyle,
    val backdrop: Backdrop?,
    val material: GlassMaterial,
    val fill: Color,
    val stroke: EdgeStroke?,
    val shadow: GlassShadow?,
    val alpha: Float,
)

internal val LocalGlassTerminalBarContext = staticCompositionLocalOf<GlassTerminalBarContext?> { null }

/** [GlassTerminalBar] 的默认 token。布局委托卡片式几何，这里只留终端专属项。 */
object GlassTerminalBarDefaults {

    /**
     * 终端内容顶部净空：悬浮卡片方案下终端内容铺满全屏、从卡片背后穿过，
     * 因此不再需要为通栏渐隐尾段让出 12dp；仅保留极小净空避免首行紧贴状态栏。
     */
    val ContentTopInset: Dp = 4.dp

    /** 形态过渡时长（对齐 AppMotion.NORMAL）。 */
    val CollapseDuration: Int = 220

    /** 卡片左右内缩边距。 */
    val CardHorizontalMargin: Dp = 12.dp

    /** 展开态大标题块左对齐内边距（对齐 miuix TopAppBarDefaults.TitlePadding 的相对位置口径）。 */
    val TitlePadding: Dp = 20.dp

    /** 卡片顶部（状态栏下沿之外）的间距。 */
    val CardTopGap: Dp = 8.dp

    /** 展开态 / 终止态大卡片圆角（miuix 连续曲率分组卡片口径）。 */
    val CardRadiusExpanded: Dp = 28.dp

    /** 收缩态紧凑胶囊圆角。 */
    val CardRadiusCollapsed: Dp = 26.dp

    /** 进一步折叠极窄胶囊圆角。 */
    val CardRadiusNarrow: Dp = 18.dp

    /** 动作区玻璃面板的高度（与栏内按钮 pill 同高）。 */
    val PanelHeight: Dp = 44.dp

    /** 面板内单个按钮的方形命中区边长。 */
    val PanelButtonSize: Dp = 40.dp

    /** 面板左右内边距。 */
    val PanelInnerPadding: Dp = 4.dp

    /** 卡片下沿到终端首行之间的净空，避免终端文字贴着卡片圆角。 */
    val CardContentGap: Dp = 6.dp

    /** 面板圆角：44dp 高配 22dp 圆角即标准胶囊形。 */
    val PanelShape: GlassShape = GlassShape(22.dp)

    /** 面板内按钮按压时的内容淡出档位。 */
    val PressedContentAlpha: Float = 0.7f

    /** 颜色类参数切换时的过渡时长。 */
    val ColorDuration: Int = 220

    /**
     * 解析 [GlassTerminalBarColorStyle] 到实际亮暗。
     * System 口径与 GlassTopAppBarDefaults.isDarkTheme() 相同：取 MiuixTheme 背景亮度。
     */
    @Composable
    fun isDark(colorStyle: GlassTerminalBarColorStyle): Boolean = when (colorStyle) {
        GlassTerminalBarColorStyle.Light -> false
        GlassTerminalBarColorStyle.Dark -> true
        GlassTerminalBarColorStyle.System -> MiuixTheme.colorScheme.background.luminance() < 0.5f
    }

    /** 运行时着色器不可用时的传统 pill 填充（同 GlassTopAppBarDefaults.buttonFill，但按终端口径传亮暗）。 */
    fun buttonFill(isDark: Boolean): Color = if (isDark) Color(0xFF2C2C2C) else Color.White

    /** 配套的小号 bloom 描边（同 GlassTopAppBarDefaults.buttonStroke 的 small 档）。 */
    fun buttonStroke(isDark: Boolean): EdgeStroke = GlassEdgeStrokes.forTheme(
        isDark = isDark,
        light = GlassEdgeStrokes.SmallLight,
        dark = GlassEdgeStrokes.SmallDark,
    )

    /** 卡片大号 bloom 描边（分组卡片口径）。 */
    fun cardStroke(isDark: Boolean): EdgeStroke = GlassEdgeStrokes.forTheme(
        isDark = isDark,
        light = GlassEdgeStrokes.BigLight,
        dark = GlassEdgeStrokes.BigDark,
    )

    /**
     * 由终端背景色派生的栏底色：浅底压暗、深底提亮一点。
     *
     * 用 sRGB 叠加而不是 [lerp]：Compose 的 lerp 走 Oklab，近黑端几乎提不动，
     * 纯黑主题下仍然看不出层次。方向只由原底色的明暗决定，加档不会反转。
     */
    fun bandTint(background: Color, steps: Int = 1): Color {
        val dark = background.luminance() < 0.5f
        val overlay = (if (dark) Color.White else Color.Black)
            .copy(alpha = (if (dark) 0.10f else 0.07f) * steps)
        return overlay.compositeOver(background)
    }

    /**
     * 悬浮玻璃卡片的半透明采色底板：保留展开态 opaque / 收缩态终端色的采色口径，
     * 同时留出透明度让穿过卡片背后的终端内容参与玻璃模糊、透出可读轮廓。
     *
     * 展开态（含会话已退出的常驻展开态）[bandColor] 为系统 / Monet opaque 色，
     * 收缩态为终端色微调版；两者都以半透明叠加在真实模糊的 backdrop 之上，
     * 兼顾采色一致与玻璃穿透感。
     */
    fun cardFill(bandColor: Color, collapsed: Boolean): Color =
        bandColor.copy(alpha = if (collapsed) 0.62f else 0.72f)

    /** 玻璃卡片底板笔刷：顶部略实、底部略透，让终端内容从卡片下缘自然透出。 */
    fun cardBrush(fill: Color): Brush = Brush.verticalGradient(
        0.00f to fill.copy(alpha = (fill.alpha + 0.08f).coerceAtMost(1f)),
        1.00f to fill.copy(alpha = (fill.alpha - 0.06f).coerceAtLeast(0f)),
    )
}

/**
 * 终端控制台专属的**卡片式悬浮玻璃顶栏**——「GlassTerminalBar」。
 *
 * 与旧版通栏 TopAppBar 的区别：顶栏不再占据 Scaffold.topBar 高度、不再绘制通栏实色板与
 * 渐隐带，而是收进一张悬浮于终端内容之上的圆角柔光玻璃卡片（miuix-glass 的 [glassPanel]）：
 *
 * 1. **终端内容穿过卡片**：捕获层只含终端内容，卡片位于捕获层之外、采样同一 backdrop，
 *    因此终端文字从卡片背后穿过并参与实时模糊，营造玻璃穿透质感；卡片自身不进捕获层，
 *    避免自采样与 runtime shader abort。
 * 2. **顶栏元素全部悬浮在卡片之上**：返回键、大/小标题、副标题、动作区面板、折叠把手统一
 *    排布在卡片内部；卡片高度随内容自适应（wrapContent），终止态红色退出码紧贴标题下方，
 *    彻底消除旧版固定大标题区在副标题下方留下的大块空白。
 * 3. **三态 + 进一步折叠**：展开态 / 收缩态 / 终止态（会话已退出时视觉沿用展开态采色口径）
 *    以及 [narrow] 极窄胶囊，形态切换由 [AnimatedContent] 交叉淡入淡出 + 尺寸插值驱动；
 *    展开 / 收缩 / 计时 / 死会话强展的命令仍全部由调用方下发，栏自身不改变状态。
 *
 * 采色口径沿用三轨，均可随时切换：
 * - [colorStyle]：亮色 / 暗色 / 跟随系统，驱动玻璃 chrome 与默认文字色；
 * - [bandColor]：卡片半透明采色底板（展开态 opaque / 收缩态终端色微调）；
 * - [contentColor] / [subtitleColor]：标题与副标题文字色。
 *
 * @param collapsed 收缩/展开命令。false = 展开（大标题 + 副标题 + 动作区），true = 收缩
 *   （单行紧凑胶囊）。这是栏状态的唯一来源，不会被栏自身改变。
 * @param title 收缩态紧凑标题（极简模式时显示）；展开态不显示小标题。
 * @param largeTitle 展开态大标题（左对齐 miuix 大标题口径）。
 * @param bandColor 卡片采色底板颜色。随时可改，经 [GlassTerminalBarDefaults.cardFill] 半透明化。
 * @param modifier 应用到卡片根节点的 modifier（含定位、状态栏避让与横屏 cutout 避让）。
 * @param narrow 极窄栏模式：进一步折叠为仅居中显示终端标题的极窄悬浮胶囊。
 * @param backdrop 栏身后供玻璃卡片实时模糊采样的层（终端内容层）。`null` 时回落静态底板。
 * @param subtitle 副标题文案。空串 = 不显示；随时可改。
 * @param subtitleColor 副标题颜色，任意色，随时可改。`Color.Unspecified` 时按次要文字色推导。
 * @param contentColor 标题文字主色。`Color.Unspecified` 时按 [colorStyle] / 系统口径推导。
 * @param colorStyle 亮/暗/跟随系统的取色口径，同时决定玻璃 chrome 与默认文字色。
 * @param actionsCollapsed 动作区是否因极简模式收起；用于展开态在动作区与副标题皆空时不留空行。
 * @param navigationIcon 栏首（返回）控件。包一层 [top.yukonga.miuix.kmp.glass.GlassIconButton]
 *   即自动获得本栏的玻璃表面与按压反馈。
 * @param actions 栏尾动作区。整组应放进一个 [GlassTerminalBarActionsPanel]。
 * @param trailingIcon 最尾部的把手控件（终端控制台的「极简模式」开关）。
 * @param onBlankTap 卡片空白处被点击时的回调；子控件先命中，所以按钮手势不受影响。
 * @param onCardHeightChanged 卡片实测高度（dp）回调；调用方据此把终端首行避让到卡片下沿之外，
 *   避免会话初始时终端内容落在悬浮卡片内部。展开/收缩/极窄三态高度自适应，均由本回调实时上报。
 */
@Composable
fun GlassTerminalBar(
    collapsed: Boolean,
    title: String,
    bandColor: Color,
    modifier: Modifier = Modifier,
    narrow: Boolean = false,
    backdrop: Backdrop? = null,
    largeTitle: String = title,
    subtitle: String = "",
    subtitleColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    colorStyle: GlassTerminalBarColorStyle = GlassTerminalBarColorStyle.System,
    actionsCollapsed: Boolean = false,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    trailingIcon: @Composable () -> Unit = {},
    onBlankTap: (() -> Unit)? = null,
    onCardHeightChanged: ((Dp) -> Unit)? = null,
) {
    val density = LocalDensity.current
    AnimatedContent(
        targetState = narrow,
        transitionSpec = {
            val duration = GlassTerminalBarDefaults.CollapseDuration
            (fadeIn(tween(durationMillis = duration, easing = AppMotion.Standard)) togetherWith
                fadeOut(tween(durationMillis = duration, easing = AppMotion.Standard)))
                .using(
                    SizeTransform(clip = false) { _, _ ->
                        tween(durationMillis = duration, easing = AppMotion.Standard)
                    },
                )
        },
        modifier = modifier.onSizeChanged { size ->
            onCardHeightChanged?.invoke(with(density) { size.height.toDp() })
        },
        label = "glassTerminalBarMode",
    ) { isNarrow ->
        if (isNarrow) {
            GlassTerminalBarNarrow(
                title = title,
                bandColor = bandColor,
                colorStyle = colorStyle,
                contentColor = contentColor,
                backdrop = backdrop,
                onClick = onBlankTap,
            )
        } else {
            GlassTerminalBarCard(
                collapsed = collapsed,
                title = title,
                largeTitle = largeTitle,
                subtitle = subtitle,
                subtitleColor = subtitleColor,
                contentColor = contentColor,
                colorStyle = colorStyle,
                bandColor = bandColor,
                backdrop = backdrop,
                actionsCollapsed = actionsCollapsed,
                navigationIcon = navigationIcon,
                actions = actions,
                trailingIcon = trailingIcon,
                onBlankTap = onBlankTap,
            )
        }
    }
}

/**
 * 卡片式悬浮顶栏的完整形态（narrow=false）：展开态两行大卡片 ↔ 收缩态单行紧凑胶囊。
 * 玻璃底板只采终端内容层（[backdrop]），动作区面板与圆形 pill 走静态底板，避免多层玻璃
 * 嵌套模糊触发 HyperOS libhwui.so 的递归栈溢出。
 */
@Composable
private fun GlassTerminalBarCard(
    collapsed: Boolean,
    title: String,
    largeTitle: String,
    subtitle: String,
    subtitleColor: Color,
    contentColor: Color,
    colorStyle: GlassTerminalBarColorStyle,
    bandColor: Color,
    backdrop: Backdrop?,
    actionsCollapsed: Boolean,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    trailingIcon: @Composable () -> Unit,
    onBlankTap: (() -> Unit)?,
) {
    val isDark = GlassTerminalBarDefaults.isDark(colorStyle)
    val defaultContent = if (collapsed) {
        if (isDark) Color.White else Color.Black
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    val defaultContentSecondary = if (collapsed) {
        defaultContent.copy(alpha = 0.7f)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val resolvedContentColor = if (contentColor == Color.Unspecified) defaultContent else contentColor
    val resolvedContentSecondary =
        if (contentColor == Color.Unspecified) defaultContentSecondary else contentColor.copy(alpha = 0.7f)
    val resolvedSubtitleColor = if (subtitleColor == Color.Unspecified) resolvedContentSecondary else subtitleColor

    val animatedBandColor by animateColorAsState(
        targetValue = bandColor,
        animationSpec = tween(
            durationMillis = GlassTerminalBarDefaults.ColorDuration,
            easing = AppMotion.Standard,
        ),
        label = "glassTerminalBarBandColor",
    )
    val cardFill = GlassTerminalBarDefaults.cardFill(animatedBandColor, collapsed)
    val cardBrush = remember(cardFill) { GlassTerminalBarDefaults.cardBrush(cardFill) }
    val cardStroke = GlassTerminalBarDefaults.cardStroke(isDark)
    // 收缩态高度贴近 2×圆角：GlassShape 的连续曲率 SDF 会在圆角处鼓出圆形轮廓，
    // 被 glassPanel 图层的圆形圆角裁切切断 rim / edge 高光。收缩态改用圆形圆角，
    // 让遮罩与裁切轮廓重合；展开态继续保留连续曲率。
    val cardRadius = if (collapsed) GlassTerminalBarDefaults.CardRadiusCollapsed else GlassTerminalBarDefaults.CardRadiusExpanded
    val cardSmoothing = if (collapsed) 0f else GlassDefaults.Smoothing
    val cardShape = GlassShape(cardRadius, cardSmoothing)
    val buttonFill = GlassTerminalBarDefaults.buttonFill(isDark)
    val buttonStroke = GlassTerminalBarDefaults.buttonStroke(isDark)

    // 控制台 / 终端是外观样式的豁免页：卡片与弹层一律回落 Default，避免液态 band 覆盖。
    AppearanceStyleExempt {
        MiuixTheme(
            colors = MiuixTheme.colorScheme.copy(
                onSurface = resolvedContentColor,
                onSurfaceVariantSummary = resolvedSubtitleColor,
            ),
        ) {
            // 内层 pill / 动作区面板不采样 backdrop（静态底板 + 描边 + rim + mask），
            // 只由外层悬浮卡片统一采样终端内容；下发同一组取色让按钮与卡片材质对齐。
            CompositionLocalProvider(
                LocalHyperGlassBackdrop provides null,
                LocalGlassTopBarFill provides buttonFill,
                LocalGlassTopBarStroke provides buttonStroke,
                LocalGlassTerminalBarContext provides GlassTerminalBarContext(
                    style = GlassDefaults.Style,
                    backdrop = null,
                    material = GlassTopAppBarDefaults.buttonMaterial(),
                    fill = buttonFill,
                    stroke = buttonStroke,
                    shadow = GlassShadows.Regular,
                    alpha = 1f,
                ),
            ) {
                // 卡片空白处点击：子控件在 Main pass 消费事件，不会误触发 onBlankTap。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(onBlankTap) {
                            if (onBlankTap == null) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(pass = PointerEventPass.Main)
                                down.consume()
                                val up = waitForUpOrCancellation(pass = PointerEventPass.Main)
                                if (up != null) onBlankTap()
                            }
                        }
                        .glassPanel(
                            backdrop = backdrop,
                            shape = cardShape,
                            style = GlassDefaults.Style,
                            alpha = 1f,
                            material = null,
                            stroke = null,
                            shadow = GlassShadows.Regular,
                            shading = false,
                        )
                        .then(
                            if (isRuntimeShaderSupported()) {
                                Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            } else {
                                Modifier.clip(cardShape)
                            },
                        )
                        .background(cardBrush)
                        .drawWithContent {
                            drawContent()
                            drawGlassEdge(cardShape, cardStroke, GlassDefaults.Style, cardFill, 1f)
                            drawGlassRim(cardShape, GlassDefaults.Style, cardFill, 1f)
                            drawGlassMask(cardShape)
                        },
                ) {
                    AnimatedContent(
                        targetState = collapsed,
                        transitionSpec = {
                            val duration = GlassTerminalBarDefaults.CollapseDuration
                            (fadeIn(tween(durationMillis = duration, easing = AppMotion.Standard)) togetherWith
                                fadeOut(tween(durationMillis = duration, easing = AppMotion.Standard)))
                                .using(
                                    SizeTransform(clip = false) { _, _ ->
                                        tween(durationMillis = duration, easing = AppMotion.Standard)
                                    },
                                )
                        },
                        label = "glassTerminalBarCardLayout",
                    ) { isCollapsed ->
                        if (isCollapsed) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // 右侧把手 GlassIconButton 自身带 6dp 水平外边距（与动作区留距），
                                    // 行尾不再重复加 6dp，左右最外侧圆钮到卡片边缘才对称。
                                    .padding(start = 6.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                navigationIcon()
                                if (title.isNotEmpty()) {
                                    Text(
                                        text = title,
                                        fontSize = MiuixTheme.textStyles.title3.fontSize,
                                        fontWeight = FontWeight.Medium,
                                        color = resolvedContentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp),
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                                actions()
                                trailingIcon()
                            }
                        } else {
                            // 展开态 / 终止态：忠实保留 miuix TopAppBar 的标题/副标题结构与相对位置——
                            // 主行放导航键 + 动作区 + 把手；大标题（title1 / Normal）与副标题（body2）
                            // 组成同一个 Column 标题块，左对齐同一起始位置、上下紧贴，副标题紧跟大标题
                            // 正下方（原 GlassTopAppBar 的 largeTitle 区口径），仅承载形态改为悬浮卡片。
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        // 同上：end 交给把手按钮自身 6dp 外边距，保证右侧圆钮与左侧返回键对称。
                                        .padding(start = 6.dp, top = 6.dp, end = 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    navigationIcon()
                                    Spacer(Modifier.weight(1f))
                                    if (!actionsCollapsed) actions()
                                    trailingIcon()
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = GlassTerminalBarDefaults.TitlePadding,
                                            end = GlassTerminalBarDefaults.TitlePadding,
                                            top = 2.dp,
                                            bottom = 12.dp,
                                        ),
                                ) {
                                    Text(
                                        text = largeTitle,
                                        color = resolvedContentColor,
                                        fontSize = MiuixTheme.textStyles.title1.fontSize,
                                        fontWeight = FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (subtitle.isNotEmpty()) {
                                        Text(
                                            text = subtitle,
                                            color = resolvedSubtitleColor,
                                            style = MiuixTheme.textStyles.body2,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 进一步折叠的极窄悬浮胶囊：仅居中显示一行终端标题，点击整条 = 展开命令。
 * 终端内容几乎全屏可见，胶囊以半透明终端色玻璃浮于其上。
 */
@Composable
private fun GlassTerminalBarNarrow(
    title: String,
    bandColor: Color,
    colorStyle: GlassTerminalBarColorStyle,
    contentColor: Color,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val isDark = GlassTerminalBarDefaults.isDark(colorStyle)
    val resolvedContent = if (contentColor == Color.Unspecified) {
        if (isDark) Color.White else Color.Black
    } else {
        contentColor
    }
    val fill = GlassTerminalBarDefaults.cardFill(bandColor, collapsed = true)
    // 极窄胶囊的高度不足 2×圆角，关闭连续曲率，避免 SDF 描边被圆形圆角裁切。
    val shape = GlassShape(GlassTerminalBarDefaults.CardRadiusNarrow, 0f)
    val stroke = GlassTerminalBarDefaults.cardStroke(isDark)

    AppearanceStyleExempt {
        Box(
            modifier = modifier
                .clickable(onClick = onClick ?: {})
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.Style,
                    alpha = 1f,
                    material = null,
                    stroke = null,
                    shadow = GlassShadows.Regular,
                    shading = false,
                )
                .then(
                    if (isRuntimeShaderSupported()) {
                        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    } else {
                        Modifier.clip(shape)
                    },
                )
                .background(fill)
                .drawWithContent {
                    drawContent()
                    drawGlassEdge(shape, stroke, GlassDefaults.Style, fill, 1f)
                    drawGlassRim(shape, GlassDefaults.Style, fill, 1f)
                    drawGlassMask(shape)
                }
                .padding(horizontal = 14.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                fontSize = KiType.label,
                color = resolvedContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 动作区的玻璃面板组：一整块玻璃面板，里面排若干裸图标按钮——各按钮不再自带底板、
 * 描边与阴影，统一由这块面板承载。
 *
 * 面板的玻璃表面（材质/描边/底板/圆角）取自所在卡片的 [LocalGlassTerminalBarContext]，
 * 放进 [GlassTerminalBar] 的 actions 槽即可自动对齐栏的取色口径。
 * 面板不做 backdrop 采样（由外层悬浮卡片统一采样终端内容），避免多层玻璃递归模糊。
 *
 * @param modifier 应用到面板根节点的 modifier。
 * @param content 面板内的按钮行。用 [GlassTerminalBarPanelButton] 排布单个按钮（含长按）。
 */
@Composable
fun GlassTerminalBarActionsPanel(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val barContext = LocalGlassTerminalBarContext.current
    val style = barContext?.style ?: GlassDefaults.Style
    val backdrop = null // 外层悬浮卡片统一采样终端内容，内层面板不重复采样
    val material = barContext?.material ?: GlassTopAppBarDefaults.buttonMaterial()
    val fill = barContext?.fill ?: GlassTerminalBarDefaults.buttonFill(false)
    val stroke = barContext?.stroke
    val shadow = barContext?.shadow
    val shape = GlassTerminalBarDefaults.PanelShape
    val panelAlpha = (barContext?.alpha ?: 1f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(GlassTerminalBarDefaults.PanelHeight)
            .graphicsLayer { alpha = panelAlpha }
            .glassPanel(
                backdrop = backdrop,
                shape = shape,
                style = style,
                alpha = 1f,
                material = material,
                stroke = null,
                shadow = shadow,
                shading = false,
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (isRuntimeShaderSupported()) {
                        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    } else {
                        Modifier.clip(shape)
                    },
                )
                .background(fill)
                .drawWithContent {
                    drawContent()
                    stroke?.let { drawGlassEdge(shape, it, style, fill, 1f) }
                    drawGlassRim(shape, style, fill, 1f)
                    drawGlassMask(shape)
                },
        )
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = GlassTerminalBarDefaults.PanelInnerPadding),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * 玻璃面板组内的单个按钮：裸图标（无底板、无阴影），只保留点击/长按手势与按压淡出反馈。
 *
 * @param onClick 点击回调。
 * @param onLongClick 长按回调，null 表示不响应长按。
 * @param enabled 是否响应手势。
 * @param modifier 应用到按钮的 modifier。
 * @param content 图标内容。
 */
@Composable
fun GlassTerminalBarPanelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val contentAlpha by animateFloatAsState(
        targetValue = if (pressed) GlassTerminalBarDefaults.PressedContentAlpha else 1f,
        animationSpec = tween(durationMillis = AppMotion.FAST, easing = AppMotion.SoftOut),
        label = "glassTerminalBarPanelButtonPress",
    )
    Box(
        modifier = modifier
            .size(GlassTerminalBarDefaults.PanelButtonSize)
            .graphicsLayer { alpha = contentAlpha }
            .appPressScale(interactionSource = interactionSource, pressedScale = 0.9f, enabled = enabled)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
                enabled = enabled,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
