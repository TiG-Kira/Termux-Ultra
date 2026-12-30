package com.termux.app.compose

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassTopAppBar as MiuixGlassTopAppBar
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.glass.glassShadow
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadow
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.drawGlassMask
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.material.withUnderlayBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixIndication
import com.termux.app.compose.liquid.LiquidIconButton
import com.termux.app.compose.liquid.LiquidTopBarSkin
import com.termux.app.compose.liquid.LocalLiquidBackdrop
import com.termux.app.compose.liquid.LocalLiquidTopBarEnabled
import kotlin.math.roundToInt

/**
 * 顶栏骨架的「内容已滚到栏下」状态，由 [GlassTopAppBar] 包装层统一下发。
 *
 * 官方 header context 是 internal 的，按钮拿不到折叠时机；液态圆钮分流
 * （[GlassIconButton] → LiquidIconButton）与皮肤淡入都依赖它。
 */
val LocalGlassTopBarFloating = staticCompositionLocalOf { false }

/**
 * 按钮是否处于顶栏骨架之内，由 [GlassTopAppBar] 包装层统一下发。
 *
 * vendored `GlassIconButton` 的分时机语义：骨架内展开态裸图标、折叠态 pill；
 * 骨架外（弹层、页面内）`floating = surfaceAlpha > 0.01f` 常显 pill。骨架外
 * [LocalGlassTopBarFloating] 无意义（默认 false），必须配合本信号区分两种场景。
 */
val LocalGlassTopBarHosted = staticCompositionLocalOf { false }

/**
 * 骨架内按钮底板/描边颜色：由 [GlassTopAppBar] 包装层把调用点传入的 fill/stroke
 * 统一下发，供 [GlassIconButton] → [SoftGlassPillButton] 回读。
 *
 * 按钮在 navigationIcon/actions 槽里是调用方提供的 composable，自绘底板拿不到骨架
 * 收到的 fill/stroke（官方 0.9.5 经 internal header context 下发，公开 API 无通道）；
 * 终端控制台（GlassTerminalBar）折叠态底板须追终端亮暗而非系统主题，靠本通道对齐。
 * 骨架外取值为 null，按钮回落官方默认（系统主题口径）。
 */
val LocalGlassTopBarFill = staticCompositionLocalOf<Color?> { null }
val LocalGlassTopBarStroke = staticCompositionLocalOf<EdgeStroke?> { null }

/**
 * 顶栏骨架内按钮的玻璃取样源：柔光玻璃+ 下是「band 渲染后的场景」取景层
 * （Kiba `buttonBackdropOverride` 同语义——按钮玻璃折射的是渐进模糊 + scrim +
 * 渐隐叠加之后的画面，而非原始页面），无 band 时回落调用点传入的页面 backdrop。
 * 骨架外取值为 null，按钮回落 [LocalHyperGlassBackdrop]（页面取景层）。
 */
val LocalGlassTopBarButtonBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 玻璃按钮的水平外边距（vendored miuix `GlassTopAppBarDefaults.ButtonPadding` 同款 6dp）。
 *
 * 官方 0.9.5-rc01 删除了该 token 且按钮改为紧贴，PR #405 迁移后顶栏按钮间隔随之丢失；
 * 应用侧包装层按 vendored 口径还原：相邻按钮间隔 = 2 × [GlassTopBarButtonPadding] = 12dp，
 * 导航槽额外再包一层（见 [GlassTopAppBar] 的 navigationIcon 包装）。
 */
val GlassTopBarButtonPadding: Dp = 6.dp

/**
 * vendored 时代的 band 口径：顶部**实色**、过 bar 高度一半才往下淡出，1.0 处归零。
 * 官方 `TopAppBarBandBrush` 顶段 MAX_ALPHA 0.90 且顶部即开始 smoothstep 淡出，
 * 内容滚到顶栏上方时几乎透到底；恢复 vendored 渐变曲线统一观感。
 */
private fun topBarBandBrush(color: Color): Brush = Brush.verticalGradient(
    0.00f to color,
    0.45f to color,
    0.58f to color.copy(alpha = 0.82f),
    0.72f to color.copy(alpha = 0.58f),
    0.86f to color.copy(alpha = 0.34f),
    1.00f to color.copy(alpha = 0f),
)

/**
 * miuix `GlassTopAppBar` 的应用侧包装：官方签名原样转发，仅液态玻璃外观接管 band。
 *
 * 液态外观下（vendored 骨架同款）：官方 band 关掉（backgroundAlpha 置 0，几何不变），
 * [LiquidTopBarSkin] 垫在骨架之下随折叠淡入；同时下发 [LocalGlassTopBarFloating]
 * 供按钮槽内的 [GlassIconButton] 分流液态圆钮。其余样式一行不改，直接转发官方。
 */
@Composable
fun GlassTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    expandable: Boolean = true,
    progressiveBlur: Boolean = false,
    backdrop: Backdrop? = null,
    largeTitle: String = title,
    subtitle: String = "",
    scrollBehavior: ScrollBehavior? = null,
    bandBrush: Brush = MiuixTheme.colorScheme.surface.let { surface ->
        remember(surface) { topBarBandBrush(surface) }
    },
    bandOverhang: Dp = GlassTopAppBarDefaults.BandOverhang,
    titleBlurRadius: Dp = GlassTopAppBarDefaults.TitleBlurRadius,
    style: GlassStyle = GlassDefaults.Style,
    material: GlassMaterial = GlassTopAppBarDefaults.buttonMaterial(),
    alpha: Float = 1f,
    buttonSize: Dp = GlassTopAppBarDefaults.ButtonSize,
    buttonShape: GlassShape = remember(buttonSize) { GlassShape(buttonSize / 2) },
    fill: Color = GlassTopAppBarDefaults.buttonFill(),
    stroke: EdgeStroke? = GlassTopAppBarDefaults.buttonStroke(),
    buttonShadow: GlassShadow? = GlassShadows.Regular,
    defaultWindowInsetsPadding: Boolean = true,
    titleAlpha: () -> Float = { 1f },
    backgroundAlpha: () -> Float = { 1f },
    centerObstructionStart: Dp = Dp.Unspecified,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    if (!LocalLiquidTopBarEnabled.current) {
        // 折叠判定与官方第一重载同口径（含弹性过 scroll；无 scrollBehavior 视为常折叠），
        // 骨架内按钮据此分流 pill / 裸图标（官方 header context 是 internal，自建下发）。
        val hostedFloating by remember(scrollBehavior) {
            derivedStateOf {
                scrollBehavior?.state?.let { it.contentOffset < -1f || it.overscrollOffset < -1f } ?: true
            }
        }
        if (progressiveBlur && backdrop != null && isRuntimeShaderSupported()) {
            SoftBandGlassTopBar(
                title = title,
                isContentScrolled = hostedFloating,
                modifier = modifier,
                contentModifier = contentModifier,
                expandable = expandable,
                backdrop = backdrop,
                largeTitle = largeTitle,
                subtitle = subtitle,
                scrollBehavior = scrollBehavior,
                bandOverhang = bandOverhang,
                titleBlurRadius = titleBlurRadius,
                style = style,
                material = material,
                alpha = alpha,
                buttonSize = buttonSize,
                buttonShape = buttonShape,
                fill = fill,
                stroke = stroke,
                buttonShadow = buttonShadow,
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                titleAlpha = titleAlpha,
                centerObstructionStart = centerObstructionStart,
                navigationIcon = navigationIcon,
                actions = actions,
                bottomContent = bottomContent,
            )
            return
        }
        CompositionLocalProvider(
            LocalGlassTopBarHosted provides true,
            LocalGlassTopBarFloating provides hostedFloating,
            LocalGlassTopBarFill provides fill,
            LocalGlassTopBarStroke provides stroke,
        ) {
            MiuixGlassTopAppBar(
                title = title,
                modifier = modifier,
                contentModifier = contentModifier,
                expandable = expandable,
                progressiveBlur = progressiveBlur,
                backdrop = backdrop,
                largeTitle = largeTitle,
                subtitle = subtitle,
                scrollBehavior = scrollBehavior,
                bandBrush = bandBrush,
                bandOverhang = bandOverhang,
                titleBlurRadius = titleBlurRadius,
                style = style,
                material = material,
                alpha = alpha,
                buttonSize = buttonSize,
                buttonShape = buttonShape,
                fill = fill,
                stroke = stroke,
                buttonShadow = buttonShadow,
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                titleAlpha = titleAlpha,
                backgroundAlpha = backgroundAlpha,
                centerObstructionStart = centerObstructionStart,
                // vendored 骨架同款：导航槽外包一层按钮边距（官方 0.9.5 删除了 slot wrap），
                // 还原「栏内边距 12dp + 槽位 6dp +（玻璃按钮自带边距）」的原始留白口径。
                navigationIcon = {
                    Box(Modifier.padding(horizontal = GlassTopBarButtonPadding)) { navigationIcon() }
                },
                actions = actions,
                bottomContent = bottomContent,
            )
        }
        return
    }
    // 与官方 scrollBehavior 重载同口径的折叠判定（含弹性过 scroll）。
    val contentScrolled by remember(scrollBehavior) {
        derivedStateOf {
            scrollBehavior?.state?.let { it.contentOffset < -1f || it.overscrollOffset < -1f } ?: true
        }
    }
    LiquidGlassTopBar(
        title = title,
        contentScrolled = contentScrolled,
        modifier = modifier,
        contentModifier = contentModifier,
        expandable = expandable,
        backdrop = backdrop,
        largeTitle = largeTitle,
        subtitle = subtitle,
        scrollBehavior = scrollBehavior,
        bandOverhang = bandOverhang,
        titleBlurRadius = titleBlurRadius,
        style = style,
        material = material,
        alpha = alpha,
        buttonSize = buttonSize,
        buttonShape = buttonShape,
        fill = fill,
        stroke = stroke,
        buttonShadow = buttonShadow,
        defaultWindowInsetsPadding = defaultWindowInsetsPadding,
        titleAlpha = titleAlpha,
        centerObstructionStart = centerObstructionStart,
        navigationIcon = navigationIcon,
        actions = actions,
        bottomContent = bottomContent,
    )
}

/**
 * 显式折叠态重载，转发口径同上。
 */
@Composable
fun GlassTopAppBar(
    title: String,
    isContentScrolled: Boolean,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    expandable: Boolean = true,
    progressiveBlur: Boolean = false,
    backdrop: Backdrop? = null,
    largeTitle: String = title,
    subtitle: String = "",
    // 固定收窄态（expandable=false）下把副标题改成单行跑马灯：官方 GlassTopAppBar
    // 的小副标题 Text 没有 maxLines（0.9.5-rc02 仍如此），长文案会把顶栏撑成多行。
    // 传 true 时顶栏标题/副标题由应用侧覆盖层按官方折叠态几何绘制，超宽自动横向滚动。
    subtitleMarquee: Boolean = false,
    scrollBehavior: ScrollBehavior? = null,
    bandBrush: Brush = MiuixTheme.colorScheme.surface.let { surface ->
        remember(surface) { topBarBandBrush(surface) }
    },
    bandOverhang: Dp = GlassTopAppBarDefaults.BandOverhang,
    titleBlurRadius: Dp = GlassTopAppBarDefaults.TitleBlurRadius,
    style: GlassStyle = GlassDefaults.Style,
    material: GlassMaterial = GlassTopAppBarDefaults.buttonMaterial(),
    alpha: Float = 1f,
    buttonSize: Dp = GlassTopAppBarDefaults.ButtonSize,
    buttonShape: GlassShape = remember(buttonSize) { GlassShape(buttonSize / 2) },
    fill: Color = GlassTopAppBarDefaults.buttonFill(),
    stroke: EdgeStroke? = GlassTopAppBarDefaults.buttonStroke(),
    buttonShadow: GlassShadow? = GlassShadows.Regular,
    defaultWindowInsetsPadding: Boolean = true,
    titleAlpha: () -> Float = { 1f },
    backgroundAlpha: () -> Float = { 1f },
    centerObstructionStart: Dp = Dp.Unspecified,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    val useMarquee = subtitleMarquee && subtitle.isNotEmpty() && !expandable
    // 跑马灯覆盖层需要知道两侧控件实测宽度来还原官方标题槽（先等 onSizeChanged 上报）。
    var navContentWidthPx by remember { mutableStateOf(-1) }
    var actionsWidthPx by remember { mutableStateOf(-1) }
    val resolvedNavigationIcon: @Composable () -> Unit = if (useMarquee) {
        {
            Box(Modifier.onSizeChanged { navContentWidthPx = it.width }) { navigationIcon() }
        }
    } else {
        navigationIcon
    }
    val resolvedActions: @Composable RowScope.() -> Unit = if (useMarquee) {
        {
            Box(Modifier.onSizeChanged { actionsWidthPx = it.width }) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) { actions() }
            }
        }
    } else {
        actions
    }
    // 官方副标题槽保留一个空格占位（一行高度，不显示内容），实际标题与副标题由覆盖层绘制。
    val resolvedTitle = if (useMarquee) "" else title
    val resolvedLargeTitle = if (useMarquee) "" else largeTitle
    val resolvedSubtitle = if (useMarquee) " " else subtitle

    // 官方第二重载同款合并：显式折叠态 ∪ 弹性过 scroll。
    val contentScrolled by remember(isContentScrolled, scrollBehavior) {
        derivedStateOf {
            isContentScrolled || (scrollBehavior?.state?.overscrollOffset ?: 0f) < -1f
        }
    }

    val bar: @Composable () -> Unit = {
        if (!LocalLiquidTopBarEnabled.current) {
            if (progressiveBlur && backdrop != null && isRuntimeShaderSupported()) {
                SoftBandGlassTopBar(
                    title = resolvedTitle,
                    isContentScrolled = isContentScrolled,
                    modifier = modifier,
                    contentModifier = contentModifier,
                    expandable = expandable,
                    backdrop = backdrop,
                    largeTitle = resolvedLargeTitle,
                    subtitle = resolvedSubtitle,
                    scrollBehavior = scrollBehavior,
                    bandOverhang = bandOverhang,
                    titleBlurRadius = titleBlurRadius,
                    style = style,
                    material = material,
                    alpha = alpha,
                    buttonSize = buttonSize,
                    buttonShape = buttonShape,
                    fill = fill,
                    stroke = stroke,
                    buttonShadow = buttonShadow,
                    defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                    titleAlpha = titleAlpha,
                    centerObstructionStart = centerObstructionStart,
                    navigationIcon = resolvedNavigationIcon,
                    actions = resolvedActions,
                    bottomContent = bottomContent,
                )
            } else {
                CompositionLocalProvider(
                    LocalGlassTopBarHosted provides true,
                    // 官方第二重载同口径：显式折叠态即为骨架内按钮的 floating 信号。
                    LocalGlassTopBarFloating provides isContentScrolled,
                    LocalGlassTopBarFill provides fill,
                    LocalGlassTopBarStroke provides stroke,
                ) {
                    MiuixGlassTopAppBar(
                        title = resolvedTitle,
                        isContentScrolled = isContentScrolled,
                        modifier = modifier,
                        contentModifier = contentModifier,
                        expandable = expandable,
                        progressiveBlur = progressiveBlur,
                        backdrop = backdrop,
                        largeTitle = resolvedLargeTitle,
                        subtitle = resolvedSubtitle,
                        scrollBehavior = scrollBehavior,
                        bandBrush = bandBrush,
                        bandOverhang = bandOverhang,
                        titleBlurRadius = titleBlurRadius,
                        style = style,
                        material = material,
                        alpha = alpha,
                        buttonSize = buttonSize,
                        buttonShape = buttonShape,
                        fill = fill,
                        stroke = stroke,
                        buttonShadow = buttonShadow,
                        defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                        titleAlpha = titleAlpha,
                        backgroundAlpha = backgroundAlpha,
                        centerObstructionStart = centerObstructionStart,
                        // vendored 骨架同款：导航槽外包一层按钮边距（官方 0.9.5 删除了 slot wrap），
                        // 还原「栏内边距 12dp + 槽位 6dp +（玻璃按钮自带边距）」的原始留白口径。
                        navigationIcon = {
                            Box(Modifier.padding(horizontal = GlassTopBarButtonPadding)) { resolvedNavigationIcon() }
                        },
                        actions = resolvedActions,
                        bottomContent = bottomContent,
                    )
                }
            }
        } else {
            LiquidGlassTopBar(
                title = resolvedTitle,
                contentScrolled = contentScrolled,
                modifier = modifier,
                contentModifier = contentModifier,
                expandable = expandable,
                backdrop = backdrop,
                largeTitle = resolvedLargeTitle,
                subtitle = resolvedSubtitle,
                scrollBehavior = scrollBehavior,
                bandOverhang = bandOverhang,
                titleBlurRadius = titleBlurRadius,
                style = style,
                material = material,
                alpha = alpha,
                buttonSize = buttonSize,
                buttonShape = buttonShape,
                fill = fill,
                stroke = stroke,
                buttonShadow = buttonShadow,
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                titleAlpha = titleAlpha,
                centerObstructionStart = centerObstructionStart,
                navigationIcon = resolvedNavigationIcon,
                actions = resolvedActions,
                bottomContent = bottomContent,
            )
        }
    }

    if (!useMarquee) {
        bar()
        return
    }
    Box(Modifier.fillMaxWidth()) {
        bar()
        MarqueeSubtitleOverlay(
            title = title,
            subtitle = subtitle,
            navigationIconWidthPx = navContentWidthPx,
            actionsWidthPx = actionsWidthPx,
            titleAlpha = titleAlpha,
            defaultWindowInsetsPadding = defaultWindowInsetsPadding,
        )
    }
}

/**
 * 固定收窄态顶栏的标题 + 单行跑马灯副标题覆盖层。
 *
 * 官方 [GlassTopAppBar] 折叠态标题组几何（见 miuix TopAppBarLayout）：
 * 标题槽起点 = 导航槽实宽 + 控制间距；可用宽度 = 内容宽 − 导航槽 − 动作槽 − 两侧间距；
 * 标题与副标题作为一组在 CollapsedHeight 内垂直居中。这里用与官方相同的字体样式
 * 测量标题/副标题高度，再在精确位置绘制：标题单行省略，副标题单行且超宽由 [basicMarquee]
 * 自动横向滚动，不再撑高顶栏。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.MarqueeSubtitleOverlay(
    title: String,
    subtitle: String,
    navigationIconWidthPx: Int,
    actionsWidthPx: Int,
    titleAlpha: () -> Float,
    defaultWindowInsetsPadding: Boolean,
) {
    if (navigationIconWidthPx < 0 || actionsWidthPx < 0) return
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val titleStyle = MiuixTheme.textStyles.title3
    val resolvedTitleStyle = MiuixTheme.textStyles.main.copy(
        fontSize = titleStyle.fontSize,
        fontWeight = FontWeight.Medium,
    )
    val subtitleStyle = MiuixTheme.textStyles.body2
    val titleColor = MiuixTheme.colorScheme.onSurface
    val subtitleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val controlSpacing = minOf(TopAppBarDefaults.TitlePadding, TopAppBarDefaults.TitleControlSpacing)
    // 应用侧导航槽额外包了 GlassTopBarButtonPadding（左右各一），官方导航槽自带
    // GlassTopAppBarDefaults.HorizontalPadding；动作槽只有官方尾部内边距。
    val navChrome = GlassTopAppBarDefaults.HorizontalPadding + GlassTopBarButtonPadding * 2
    val actionChrome = GlassTopAppBarDefaults.HorizontalPadding
    Box(
        modifier = Modifier
            .matchParentSize()
            .then(
                if (defaultWindowInsetsPadding) {
                    Modifier
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                } else {
                    Modifier
                },
            ),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val navPlaceablePx = navigationIconWidthPx + with(density) { navChrome.toPx() }
            val actionPlaceablePx = actionsWidthPx + with(density) { actionChrome.toPx() }
            val insetPx = with(density) { controlSpacing.toPx() }
            val titleWidthPx = constraints.maxWidth - navPlaceablePx - actionPlaceablePx - insetPx * 2
            if (titleWidthPx <= 0f) return@BoxWithConstraints
            val leadingPx = if (LocalLayoutDirection.current == LayoutDirection.Ltr) {
                navPlaceablePx + insetPx
            } else {
                actionPlaceablePx + insetPx
            }
            val titleLayout = measurer.measure(
                text = title,
                style = resolvedTitleStyle,
                maxLines = 1,
                softWrap = false,
                constraints = Constraints(maxWidth = titleWidthPx.toInt().coerceAtLeast(0)),
            )
            val subtitleLayout = measurer.measure(
                text = " ",
                style = subtitleStyle,
                maxLines = 1,
                softWrap = false,
                constraints = Constraints(maxWidth = titleWidthPx.toInt().coerceAtLeast(0)),
            )
            val collapsedHeightPx = with(density) { TopAppBarDefaults.CollapsedHeight.toPx() }
            val titleHeightPx = titleLayout.size.height
            val subtitleHeightPx = subtitleLayout.size.height
            val topPx = collapsedHeightPx / 2f - (titleHeightPx + subtitleHeightPx) / 2f
            Column(
                modifier = Modifier
                    .offset { IntOffset(leadingPx.roundToInt(), topPx.roundToInt()) }
                    .width(with(density) { titleWidthPx.toDp() })
                    .graphicsLayer { alpha = titleAlpha() },
            ) {
                Text(
                    text = title,
                    color = titleColor,
                    style = resolvedTitleStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { subtitleHeightPx.toDp() })
                        .clipToBounds(),
                ) {
                    Text(
                        text = subtitle,
                        color = subtitleColor,
                        style = subtitleStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.basicMarquee(),
                    )
                }
            }
        }
    }
}

/**
 * 柔光玻璃+ 的顶栏骨架：band 由包装层自绘（Kiba 柔光玻璃+ 完全对齐口径），官方骨架
 * 只负责布局与按钮槽（band 关闭防双绘）。
 *
 * 与官方 0.9.5 内置渐进 band 的差异（即 Kiba 调过的三处）：
 * - 渐进模糊曲线 `curve = 0.3f`（与底栏 BottomBarEdgeMask 同值），半径 80dp（官方 32dp）；
 * - band 之上多一层「屏幕上缘渐隐蒙版」，stops 为底栏渐隐的完全镜像（官方没有此层）；
 * - band 各层与按钮底板同一时机（`GlassMotion.topBarButtonFloat` 过渡），不同 mask tween。
 */
@Composable
private fun SoftBandGlassTopBar(
    title: String,
    isContentScrolled: Boolean,
    modifier: Modifier,
    contentModifier: Modifier,
    expandable: Boolean,
    backdrop: Backdrop,
    largeTitle: String,
    subtitle: String,
    scrollBehavior: ScrollBehavior?,
    bandOverhang: Dp,
    titleBlurRadius: Dp,
    style: GlassStyle,
    material: GlassMaterial,
    alpha: Float,
    buttonSize: Dp,
    buttonShape: GlassShape,
    fill: Color,
    stroke: EdgeStroke?,
    buttonShadow: GlassShadow?,
    defaultWindowInsetsPadding: Boolean,
    titleAlpha: () -> Float,
    centerObstructionStart: Dp,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    bottomContent: @Composable () -> Unit,
) {
    var bandCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // band 渲染场景的取景层：按钮玻璃从「band 已叠加渐进模糊 / scrim / 渐隐之后的
    // 画面」取样（Kiba buttonBackdropOverride 同语义），而非原始页面。
    val progressiveBackdrop = rememberLayerBackdrop {
        val coordinates = bandCoordinates?.takeIf { it.isAttached }
        with(backdrop) { drawBackdrop(this@rememberLayerBackdrop, coordinates) }
        drawContent()
    }
    Box {
        SoftTopBarBand(
            backdrop = backdrop,
            contentScrolled = isContentScrolled,
            progressiveBackdrop = progressiveBackdrop,
            onBandPositioned = { bandCoordinates = it },
            modifier = Modifier.matchParentSize(),
        )
        CompositionLocalProvider(
            LocalGlassTopBarHosted provides true,
            LocalGlassTopBarFloating provides isContentScrolled,
            LocalGlassTopBarFill provides fill,
            LocalGlassTopBarStroke provides stroke,
            LocalGlassTopBarButtonBackdrop provides progressiveBackdrop,
        ) {
            MiuixGlassTopAppBar(
                title = title,
                isContentScrolled = isContentScrolled,
                modifier = modifier,
                contentModifier = contentModifier,
                expandable = expandable,
                // band 由包装层自绘，官方 band 整体关掉（液态骨架同款口子）。
                progressiveBlur = false,
                backdrop = backdrop,
                largeTitle = largeTitle,
                subtitle = subtitle,
                scrollBehavior = scrollBehavior,
                bandOverhang = bandOverhang,
                titleBlurRadius = titleBlurRadius,
                style = style,
                material = material,
                alpha = alpha,
                buttonSize = buttonSize,
                buttonShape = buttonShape,
                fill = fill,
                stroke = stroke,
                buttonShadow = buttonShadow,
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                titleAlpha = titleAlpha,
                backgroundAlpha = { 0f },
                centerObstructionStart = centerObstructionStart,
                // vendored 骨架同款：导航槽外包一层按钮边距（见上方 GlassTopAppBar 重载）。
                navigationIcon = {
                    Box(Modifier.padding(horizontal = GlassTopBarButtonPadding)) { navigationIcon() }
                },
                actions = actions,
                bottomContent = bottomContent,
            )
        }
    }
}

/**
 * 柔光玻璃+ 的 band 三层堆叠（自下而上：渐进纹理模糊 + scrim 渐变、上缘渐隐蒙版），
 * 全部与按钮底板同一时机淡入。
 *
 * @param progressiveBackdrop band Box 自身注册进取景层，供按钮玻璃采样渲染后场景。
 */
@Composable
private fun SoftTopBarBand(
    backdrop: Backdrop,
    contentScrolled: Boolean,
    progressiveBackdrop: LayerBackdrop,
    onBandPositioned: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Kiba v3.9.1 口径：band 各层与按钮底板同一时钟（GlassMotion.topBarButtonFloat）。
    val transition = updateTransition(contentScrolled, label = "softTopBarBand")
    val materialProgress by transition.animateFloat(
        transitionSpec = { GlassMotion.topBarButtonFloat() },
        label = "softTopBarBandProgress",
    ) { if (it) 1f else 0f }
    val surfaceColor = MiuixTheme.colorScheme.surface
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(surfaceColor.copy(alpha = 0.2f))),
    )
    // Kiba 对齐：渐进模糊曲线与底栏 BottomBarEdgeMask 同值（curve = 0.3），半径 80dp。
    val gradient = remember { ProgressiveBlur.Top.copy(curve = 0.3f) }
    val scrimBrush = remember(surfaceColor) {
        Brush.verticalGradient(
            0.00f to surfaceColor.copy(alpha = 0.50f),
            0.25f to surfaceColor.copy(alpha = 0.44f),
            0.50f to surfaceColor.copy(alpha = 0.32f),
            0.75f to surfaceColor.copy(alpha = 0.16f),
            0.90f to surfaceColor.copy(alpha = 0.05f),
            1.00f to Color.Transparent,
        )
    }
    // Kiba 对齐：屏幕上缘渐隐蒙版 = 底栏 BottomBarEdgeMask 渐隐 stops 的完全镜像。
    val fadeBrush = remember(surfaceColor) {
        Brush.verticalGradient(
            0.00f to surfaceColor.copy(alpha = 0.92f),
            0.30f to surfaceColor.copy(alpha = 0.62f),
            0.65f to surfaceColor.copy(alpha = 0.30f),
            1.00f to Color.Transparent,
        )
    }
    Box(modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { onBandPositioned(it) }
                .layerBackdrop(progressiveBackdrop)
                .graphicsLayer { alpha = materialProgress.coerceIn(0f, 1f) }
                .progressiveTextureBlur(
                    backdrop = backdrop,
                    shape = RectangleShape,
                    gradient = gradient,
                    blurRadius = 80f,
                    colors = blurColors,
                )
                .drawWithContent {
                    drawContent()
                    drawRect(brush = scrimBrush)
                },
        )
        // 渐隐蒙版独立成层（Kiba advancedGlass 同款），同 materialProgress 时机。
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = materialProgress.coerceIn(0f, 1f) }
                .drawBehind { drawRect(brush = fadeBrush) },
        )
    }
}

/** 液态外观的顶栏骨架：LiquidTopBarSkin 垫底 + 官方骨架（band 关闭）。 */
@Composable
private fun LiquidGlassTopBar(
    title: String,
    contentScrolled: Boolean,
    modifier: Modifier,
    contentModifier: Modifier,
    expandable: Boolean,
    backdrop: Backdrop?,
    largeTitle: String,
    subtitle: String,
    scrollBehavior: ScrollBehavior?,
    bandOverhang: Dp,
    titleBlurRadius: Dp,
    style: GlassStyle,
    material: GlassMaterial,
    alpha: Float,
    buttonSize: Dp,
    buttonShape: GlassShape,
    fill: Color,
    stroke: EdgeStroke?,
    buttonShadow: GlassShadow?,
    defaultWindowInsetsPadding: Boolean,
    titleAlpha: () -> Float,
    centerObstructionStart: Dp,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    bottomContent: @Composable () -> Unit,
) {
    // 皮肤淡入跟随折叠时机：用全局 SoftOut 收尾，替代原来 100ms 线性突进。
    val maskState = animateFloatAsState(
        targetValue = if (contentScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = AppMotion.NORMAL, easing = AppMotion.SoftOut),
        label = "liquidTopBarMask",
    )
    // State 对象身份恒定，lambda 不随进度逐帧重建（取景重录旧坑）。
    val collapseProgress = remember { { maskState.value } }
    Box {
        LiquidTopBarSkin(
            backdrop = LocalLiquidBackdrop.current,
            scrollBehavior = null,
            collapseProgress = collapseProgress,
            modifier = Modifier.matchParentSize(),
        )
        CompositionLocalProvider(
            LocalGlassTopBarHosted provides true,
            LocalGlassTopBarFloating provides contentScrolled,
        ) {
            MiuixGlassTopAppBar(
                title = title,
                isContentScrolled = contentScrolled,
                modifier = modifier,
                contentModifier = contentModifier,
                expandable = expandable,
                progressiveBlur = false,
                backdrop = backdrop,
                largeTitle = largeTitle,
                subtitle = subtitle,
                scrollBehavior = scrollBehavior,
                bandOverhang = bandOverhang,
                titleBlurRadius = titleBlurRadius,
                style = style,
                material = material,
                alpha = alpha,
                buttonSize = buttonSize,
                buttonShape = buttonShape,
                fill = fill,
                stroke = stroke,
                buttonShadow = buttonShadow,
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                titleAlpha = titleAlpha,
                // band 交给 LiquidTopBarSkin（vendored 骨架同款：官方背板整体关掉）。
                backgroundAlpha = { 0f },
                centerObstructionStart = centerObstructionStart,
                // vendored 骨架同款：导航槽外包一层按钮边距（见上方 GlassTopAppBar 重载）。
                navigationIcon = {
                    Box(Modifier.padding(horizontal = GlassTopBarButtonPadding)) { navigationIcon() }
                },
                actions = actions,
                bottomContent = bottomContent,
            )
        }
    }
}

/**
 * miuix `GlassIconButton` 的应用侧包装：复刻 vendored 分时机语义——
 *
 * - 顶栏骨架内（[LocalGlassTopBarHosted]）+ 已折叠（[LocalGlassTopBarFloating]）：
 *   液态外观分流 [LiquidIconButton]（vendored 同款），其余外观走常显柔光 pill；
 * - 骨架内 + 展开态：裸图标（vendored 同款，保留按压反馈）；
 * - 骨架外（弹层、页面内）：vendored `floating = surfaceAlpha > 0.01f` 同款常显 pill。
 *
 * 为什么不再转发官方：官方 0.9.5 的 floating 只认 internal header context，且其
 * 折叠判定与按压反馈均有缺口（见 [SoftGlassPillButton] KDoc），公开 API 无法
 * 还原 vendored 语义。底板材质统一官方 token（`buttonFill`/`buttonStroke`）。
 *
 * [padding] 还原 vendored 的按钮水平外边距（官方 0.9.5 删除了 `ButtonPadding` 与
 * 对应参数，相邻玻璃 pill 会紧贴成一整条）。默认 6dp = vendored `ButtonPadding`；
 * 终端返回键等显式贴边场景传 0。液态分支不生效——[LiquidIconButton] 自带同款
 * 6dp 外边距（`LiquidActionButtonPadding`），与 vendored 分时机行为一致。
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = GlassTopAppBarDefaults.ButtonSize,
    shape: GlassShape = remember(size) { GlassShape(size / 2) },
    padding: Dp = GlassTopBarButtonPadding,
    content: @Composable () -> Unit,
) {
    val hosted = LocalGlassTopBarHosted.current
    val floating = LocalGlassTopBarFloating.current
    if (hosted && LocalLiquidTopBarEnabled.current && floating) {
        LiquidIconButton(onClick = onClick, modifier = modifier, content = content)
        return
    }
    val padded = modifier.padding(horizontal = padding)
    if (hosted && !floating) {
        NakedGlassIconButton(
            onClick = onClick,
            modifier = padded,
            size = size,
            shape = shape,
            content = content,
        )
        return
    }
    SoftGlassPillButton(
        onClick = onClick,
        modifier = padded,
        size = size,
        shape = shape,
        content = content,
    )
}

/**
 * 裸图标态：骨架内展开态（vendored 同款「bar 在页顶时按钮裸图标」）。无底板、
 * 无阴影，仅保留按压叠层反馈。结构与 [SoftGlassPillButton] 对齐。
 */
@Composable
private fun NakedGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp,
    shape: GlassShape,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressedOverlay = GlassTopAppBarDefaults.buttonPressedOverlay()
    val indication = remember(pressedOverlay) {
        MiuixIndication(
            color = pressedOverlay.copy(alpha = 1f),
            pressAlpha = pressedOverlay.alpha,
            hoverAlpha = 0f,
        )
    }
    Box(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .indication(interactionSource, indication),
        )
        content()
    }
}

/** band 场景内按钮材质的嵌套模糊半径（Kiba 同值：父 band 模糊 + 自身 20dp 叠加的等效值）。 */
private val NestedMaterialBlurLight: Dp = 44.72.dp
private val NestedMaterialBlurDark: Dp = 63.25.dp

/**
 * 柔光玻璃+ pill 按钮：底板常显 + 按压反馈。服务两种场景——顶栏骨架内折叠态
 * （vendored 收缩 pill 同款）与骨架外（vendored `floating = surfaceAlpha > 0.01f`
 * 回落语义，弹层锚定按钮、页面内按钮）。
 *
 * 底板走 miuix-glass 管线：能拿到取景层时渲染单层 `Modifier.glass`（官方 rc02
 * 绘制结构，fill 不再叠加不透明底板）——骨架内从 band 渲染场景取样（Kiba
 * `buttonBackdropOverride` 同语义，材质烘入 actionBar underlay），骨架外从页面
 * 取景层取样。拿不到取景层（经典样式 / 豁免页 / 低版本）回落 fill 底板 + 边缘
 * 描边 + 玻璃高光遮罩（官方 null-backdrop 分支同款），按压叠层用官方同款 token
 * （`buttonPressedOverlay` + `MiuixIndication`）。点击区域含 6dp 水平边距
 * （vendored `combinedClickable` 同口径，挂在 padding 之前的整个方块上）。
 */
@Composable
private fun SoftGlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp,
    shape: GlassShape,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    // 底板取样源：骨架内 = band 渲染场景（渐进模糊 + scrim + 渐隐之后）；骨架外 = 页面取景层。
    val barBackdrop = LocalGlassTopBarButtonBackdrop.current
    val backdrop = barBackdrop
        ?: LocalHyperGlassBackdrop.current?.takeIf { isRuntimeShaderSupported() }
    // band 场景 = 顶栏骨架内：按钮材质烘入 actionBar underlay（官方/Kiba 同款嵌套模糊）。
    val darkTheme = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val material = if (barBackdrop != null) {
        GlassTopAppBarDefaults.buttonMaterial().copy(
            blurRadius = if (darkTheme) NestedMaterialBlurDark else NestedMaterialBlurLight,
        )
    } else {
        GlassTopAppBarDefaults.buttonMaterial()
    }
    val underlayMaterial = if (barBackdrop != null) GlassMaterials.actionBarMask(darkTheme) else null
    // 骨架内：消费调用点下发的 fill/stroke（终端栏折叠态追终端亮暗）；骨架外回落官方默认。
    val fill = LocalGlassTopBarFill.current ?: GlassTopAppBarDefaults.buttonFill()
    val stroke = LocalGlassTopBarStroke.current ?: GlassTopAppBarDefaults.buttonStroke()
    val pressedOverlay = GlassTopAppBarDefaults.buttonPressedOverlay()
    val indication = remember(pressedOverlay) {
        MiuixIndication(
            color = pressedOverlay.copy(alpha = 1f),
            pressAlpha = pressedOverlay.alpha,
            hoverAlpha = 0f,
        )
    }
    Box(
        modifier = modifier
            .size(size)
            .glassShadow(shape, GlassShadows.Regular)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (backdrop != null) {
            // miuix-glass 管线：单层玻璃，材质遮罩 + 边缘描边（官方 rc02 绘制结构）。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .glass(
                        backdrop = backdrop,
                        shape = shape,
                        material = material.withUnderlayBlur(underlayMaterial),
                        stroke = stroke,
                        shading = false,
                    ),
            )
        } else {
            // 底板：fill + 边缘描边 + 玻璃高光遮罩（官方 null-backdrop 分支同款，常显）。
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
                        drawEdgeStroke(shape, stroke, 1f)
                        drawGlassMask(shape)
                    },
            )
        }
        // 按压叠层：clip 到 pill 轮廓，不受任何进度门控（官方漏传 interactionSource 的补齐）。
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .indication(interactionSource, indication),
        )
        content()
    }
}
