package com.termux.app.compose

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.termux.app.compose.liquid.LocalLiquidBackdrop
import com.termux.app.compose.liquid.LocalLiquidTopBarEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils
import top.yukonga.miuix.kmp.utils.getRoundedCorner
/**
 * 全局 UI 外观样式偏好（设置-外观组）。
 *
 * 与 navigation_bar_style 相互独立：不同 key、不同设置项，互不覆盖。
 * 写盘同时推 StateFlow，页面下一次重组即应用新样式。
 */
object UiStylePrefs {

    private const val PREFS_NAME = "app_settings"
    private const val KEY_UI_STYLE = "ui_appearance_style"

    // 旧 "default" 是老默认样式的落盘值；新默认改为柔光后它随缺省一并迁到柔光，
    // 显式选「经典」用新 key 落盘，避免旧数据被误读。
    const val VALUE_DEFAULT = "default"
    const val VALUE_SOFT = "soft"
    const val VALUE_CLASSIC = "classic"
    // 历史值 "liquid" 已被 styleOf 迁到柔光，新样式必须换一个 key 值，否则旧数据会被误读。
    const val VALUE_LIQUID = "liquid_appearance"

    private val _uiStyle = MutableStateFlow<HyperGlassStyle>(HyperGlassStyle.Default)
    val uiStyle: StateFlow<HyperGlassStyle> = _uiStyle.asStateFlow()

    @Volatile
    private var loaded = false

    /** 从磁盘加载；幂等。必须在首次读取 StateFlow 前调用。 */
    @Synchronized
    fun init(context: android.content.Context) {
        if (loaded) return
        _uiStyle.value = gateByApi(
            styleOf(
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    .getString(KEY_UI_STYLE, VALUE_DEFAULT)
            )
        )
        loaded = true
    }

    @Synchronized
    fun setUiStyle(context: android.content.Context, style: HyperGlassStyle) {
        val resolved = gateByApi(style)
        _uiStyle.value = resolved
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(
                KEY_UI_STYLE,
                when (resolved) {
                    is HyperGlassStyle.Soft -> VALUE_SOFT
                    HyperGlassStyle.Liquid -> VALUE_LIQUID
                    HyperGlassStyle.Default -> VALUE_CLASSIC
                }
            )
            .apply()
    }

    /**
     * 新默认 = 柔光玻璃+：缺省（从未设置）与旧 "default" 落盘值一并落柔光；
     * 显式选「经典」的新值（[VALUE_CLASSIC]）才落经典。历史值 "liquid" 同迁柔光。
     */
    fun styleOf(raw: String?): HyperGlassStyle = when (raw) {
        VALUE_CLASSIC -> HyperGlassStyle.Default
        VALUE_LIQUID -> HyperGlassStyle.Liquid
        else -> HyperGlassStyle.Soft()
    }

    /**
     * 玻璃样式的 API 门限（保底）：AGSL `RuntimeShader` 是 API 33+ 才有的类，
     * Android 12 及以下一触到就 `NoSuchMethodError`（实测 OnePlus 8T /
     * ColorOS 12 闪退：`com.kyant.backdrop.RuntimeShaderKt` → 页面重组崩溃）。
     *
     * 玻璃样式在低版本上没有降级渲染，设置入口的「强制启用」豁免
     * （`isFeatureUsable` 含用户确认）也救不回来，所以门限必须无条件下沉到
     * prefs 层：任何来源（落盘残留 / 强制启用 / 直调）的柔光、液态一律回落
     * Default（非玻璃渲染）。静态上限取 [ApiCompat.Feature.HYPER_GLASS.minApi]。
     */
    private fun gateByApi(style: HyperGlassStyle): HyperGlassStyle =
        if (style !is HyperGlassStyle.Default &&
            Build.VERSION.SDK_INT < ApiCompat.Feature.HYPER_GLASS.minApi
        ) {
            HyperGlassStyle.Default
        } else {
            style
        }
}

/**
 * UI 外观样式：默认 (柔光玻璃+) / 液态玻璃 / 经典（旧默认 UI）。
 *
 * @param cornerRadius 分组卡片圆角：柔光样式用连续曲率的大圆角
 */
sealed interface HyperGlassStyle {

    /** 经典：完全沿用旧默认 UI（新命名，样式本体不变）。 */
    data object Default : HyperGlassStyle

    /** 柔光玻璃+：分组卡大圆角 + miuix 玻璃弹层。 */
    data class Soft(
        val cornerRadius: Dp = 26.dp
    ) : HyperGlassStyle

    /** 液态玻璃：kyant 玻璃顶栏皮肤 + 液态圆钮 + 液态弹层。 */
    data object Liquid : HyperGlassStyle
}

/** 内容根的取景层：玻璃弹层靠它拿到身背后的页面内容。 */
val LocalHyperGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 当前外观样式，由 [KiTerminalTheme] 统一 provide，共享组件无需各自 collect StateFlow。 */
val LocalUiStyle = staticCompositionLocalOf<HyperGlassStyle> { HyperGlassStyle.Default }

/**
 * 顶栏渐进模糊带开关：官方 GlassTopAppBar 的 progressiveBlur 是逐调用点参数，
 * 柔光玻璃+ 下为 true（vendored 时代靠全局 BandBlurRadius var 的 20dp 档），
 * 默认 / 液态玻璃为 false（液态 band 由 LiquidTopBarSkin 接管，不叠渐进模糊）。
 * 由 [KiTerminalTheme] 统一 provide；豁免页（终端栏、关于页等自绘顶栏）不引用本值。
 */
val LocalGlassProgressiveBlur = staticCompositionLocalOf { false }

/**
 * 主题级取景层：由 [KiTerminalTheme] 创建，交给各页面的 `rememberGlassPageBackdrop()`
 * 追加到内容 Box 的 `contentModifier`。
 *
 * 只能挂内容、**不能挂顶栏所在的那层 Box**：顶栏采样到含自身的纹理会让 runtime shader
 * 在折叠重录时直接 abort（见 `GlassPageHost.kt` 的说明）。把 Modifier 预先构造好再下发，
 * 页面无需改调用点，就能让独立 Activity 的弹层与液态顶栏皮肤拿到有效取景层。
 */
class PageBackdropLayers(
    val soft: Modifier,
    val liquid: Modifier,
)

val LocalPageBackdropLayers = staticCompositionLocalOf<PageBackdropLayers?> { null }

/**
 * 页面级豁免：把外观样式强制回落 Default，并关掉所有玻璃取景层与液态顶栏。
 * 用于「控制台 / 终端」与「关于页」两类豁免页面，包在页面内容最外层即可。
 */
@Composable
fun AppearanceStyleExempt(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalUiStyle provides HyperGlassStyle.Default,
        LocalPageBackdropLayers provides null,
        LocalHyperGlassBackdrop provides null,
        LocalGlassTopAppBarBackdrop provides null,
        LocalGlassProgressiveBlur provides false,
        LocalLiquidBackdrop provides null,
        LocalLiquidTopBarEnabled provides false,
        content = content,
    )
}

/**
 * 把当前 UI 样式同步到只能在组合期读取的静态 token。
 *
 * 必须在界面建立之前调用（Application.onCreate）；样式切换后由重启流程重新走一遍。
 */
fun applyUiStyleTokens(context: android.content.Context) {
    UiStylePrefs.init(context)
}

/**
 * 弹层圆角：照抄 miuix 的对话框圆角逻辑，不再写死 32dp。
 *
 * miuix `DialogContentLayout` 贴底呈现时与设备**屏幕圆角同心**：
 * `getRoundedCorner() - outsideMargin.width`，再夹到 32dp..48dp
 * （屏幕圆角 ≤ 44dp 时落在 32dp，≥ 60dp 才顶到 48dp）。玻璃弹层容器的
 * `enableAutoLargeScreen = false`，永远是贴底那档，所以只取这一档。
 *
 * 之前两套玻璃主题都写死 32dp：屏幕圆角大的机器上，弹层比 miuix 自己的
 * `OverlayDialog` 明显更方——开关一次材质就能看出是两套圆角。
 */
@Composable
fun miuixDialogCornerRadius(): Dp =
    (getRoundedCorner() - DialogDefaults.outsideMargin.width)
        .coerceIn(DialogDefaults.CornerRadius, 48.dp)

/**
 * 玻璃菜单的外点 / 返回关闭层（[GlassMenu] 的底层实现）。
 *
 * 官方 `GlassTransformPopup` 内部其实自带一层全屏透明关闭层
 * （`GlassPopupSurface` 的无条件 `Box(fillMaxSize().pointerInput)`），但两层若同时
 * 参与命中，谁先消费抬起事件决定了另一个的 `changedToUp()` 是否成立，容易出现
 * 「偶现点空白不收起」。因此这里不与其抢命中，而是由 [GlassMenu] 通过 zIndex 让
 * 本关闭层压在官方关闭层之上、面板之下，独占外点关闭：
 * - 关闭层只消费自己的手势，抬起或系统取消都收起菜单（不依赖 `changedToUp` 的未消费判定）；
 * - 面板保持高于本层，菜单项点击不受影响；
 * - 同时挂 BackHandler，菜单展开时返回手势收敛菜单而非退出页面。
 */
@Composable
fun GlassMenuDismissal(
    show: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = show) { onDismissRequest() }
    if (!show) return
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            // 抬起或系统取消都收起菜单，避免手势中断后菜单滞留。
                            currentOnDismiss()
                            break
                        }
                    }
                }
            },
    )
}

/**
 * 玻璃弹出菜单统一容器：外点关闭层 + [GlassTransformPopup]。
 *
 * zIndex 分工（同一父 Box 内）：
 * - 官方关闭层默认 z = 0；
 * - 本关闭层 z = 1（全屏、透明），独占空白区域点击；
 * - 面板在 `show == true` 时 z = 2，高于关闭层，菜单项仍优先命中。
 * 退场阶段 `show == false` 关闭层已卸载，面板回到 z = 0，保留官方锚点回归动效的
 * 原始绘制层级（锚点副本在面板之后绘制）。
 *
 * 同时统一处理 BackHandler / 拦截系统返回键，调用方无需再单独拼装两层。
 */
@Composable
fun BoxScope.GlassMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassPopupAnchor,
    backdrop: Backdrop?,
    anchorContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassMenuDismissal(
        show = show,
        onDismissRequest = onDismissRequest,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1f),
    )
    GlassTransformPopup(
        show = show,
        onDismissRequest = onDismissRequest,
        anchor = anchor,
        backdrop = backdrop,
        anchorContent = anchorContent,
        modifier = modifier.zIndex(if (show) 2f else 0f),
        simplified = true,
        content = content,
    )
}

/**
 * 弹层统一入口（主页转发层 OverlayDialog 调用）。
 *
 * 默认样式或拿不到取景层时原样回落 miuix 弹窗，行为与改动前完全一致；
 * 柔光样式下渲染为玻璃弹层：真实背景模糊 + 边缘高光 + Scrim + 自下而上滑入。
 *
 * 关键约束：玻璃弹层必须渲染在取景层记录的子树**之外**，否则背景捕获会成环。
 * 这里借 [MiuixPopupUtils.DialogLayout] 把它送进根 Scaffold 的 overlay 容器，
 * 与取景层所在的内容 Box 互不包含。
 */
@Composable
fun HyperGlassDialog(
    show: Boolean,
    style: HyperGlassStyle,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    title: String? = null,
    titleColor: Color = DialogDefaults.titleColor(),
    summary: String? = null,
    summaryColor: Color = DialogDefaults.summaryColor(),
    backgroundColor: Color = DialogDefaults.backgroundColor(),
    enableWindowDim: Boolean = true,
    onDismissRequest: (() -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    maxWidth: Dp = DialogDefaults.MaxWidth,
    cornerRadius: Dp? = null,
    content: @Composable () -> Unit,
) {
    if (style == HyperGlassStyle.Default || backdrop == null) {
        top.yukonga.miuix.kmp.overlay.OverlayDialog(
            show = show,
            modifier = modifier,
            title = title,
            titleColor = titleColor,
            summary = summary,
            summaryColor = summaryColor,
            backgroundColor = backgroundColor,
            enableWindowDim = enableWindowDim,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
            maxWidth = maxWidth,
            cornerRadius = cornerRadius,
            content = content,
        )
        return
    }

    BackHandler(enabled = show) { onDismissRequest?.invoke() }

    // 宿主可见性独立于 show：show=false 先让玻璃弹层播完退场动画
    // （onDismissFinished）再卸载 DialogLayout 容器，否则退场被直接掉。
    var hostVisible by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            hostVisible = true
        } else if (hostVisible) {
            // 兜底：show 若在 GlassDialog 内部可见态建立前就翻回 false，
            // onDismissFinished 可能不会回调导致 DialogLayout 永不卸载。
            delay(400)
            hostVisible = false
        }
    }
    if (!show && !hostVisible) return

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    // 与 miuix 对话框同源：显式指定优先，否则按屏幕圆角推导（贴底呈现那一档）。
    val dialogCornerRadius = cornerRadius ?: miuixDialogCornerRadius()

    MiuixPopupUtils.DialogLayout(
        visible = remember { mutableStateOf(false) }.also { it.value = hostVisible },
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableWindowDim = false,
        enableAutoLargeScreen = false,
        renderInRootScaffold = true,
    ) {
        GlassDialog(
            show = show,
            onDismissRequest = { onDismissRequest?.invoke() },
            backdrop = backdrop,
            maxWidth = maxWidth,
            dimColor = Color.Black.copy(
                alpha = if (isDark) GlassOverlayAlpha.ScrimAlphaDark else GlassOverlayAlpha.ScrimAlphaLight
            ),
            cornerRadius = dialogCornerRadius,
            stroke = if (isDark) EdgeStrokes.BigDark else EdgeStrokes.BigLight,
            onDismissFinished = {
                onDismissFinished?.invoke()
                hostVisible = false
            },
        ) {
            Column(modifier = Modifier.widthIn(max = maxWidth)) {
                if (title != null) {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        text = title,
                        fontSize = MiuixTheme.textStyles.title4.fontSize,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        color = titleColor,
                    )
                }
                if (summary != null) {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        text = summary,
                        style = MiuixTheme.textStyles.body1,
                        textAlign = TextAlign.Center,
                        color = summaryColor,
                    )
                }
                content()
            }
        }
    }
}

/**
 * 底部弹层的玻璃版本（柔光样式）。
 *
 * 与 miuix [OverlayBottomSheet] 同职责：底部贴边、可下滑关闭、带标题与操作位。
 * 这里只做视觉替换，交互（点遮罩 / 返回键）保持不变；拖拽把手保留但仅视觉。
 */
@Composable
fun HyperGlassBottomSheet(
    show: Boolean,
    style: HyperGlassStyle,
    backdrop: Backdrop?,
    title: String? = null,
    cornerRadius: Dp = miuixDialogCornerRadius(),
    dragHandleColor: Color = MiuixTheme.colorScheme.onSurfaceVariantActions,
    onDismissRequest: (() -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (style == HyperGlassStyle.Default || backdrop == null) {
        top.yukonga.miuix.kmp.overlay.OverlayBottomSheet(
            show = show,
            title = title,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
            content = content,
        )
        return
    }

    BackHandler(enabled = show) { onDismissRequest?.invoke() }

    // 宿主可见性独立于 show：show=false 先让玻璃弹层播完退场动画
    // （onDismissFinished）再卸载 DialogLayout 容器，否则退场被直接掉。
    var hostVisible by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) hostVisible = true
    }
    if (!show && !hostVisible) return

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    MiuixPopupUtils.DialogLayout(
        visible = remember { mutableStateOf(false) }.also { it.value = hostVisible },
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableWindowDim = false,
        enableAutoLargeScreen = false,
        renderInRootScaffold = true,
    ) {
        GlassDialog(
            show = show,
            onDismissRequest = { onDismissRequest?.invoke() },
            backdrop = backdrop,
            // 弹层要通栏，宽度上限放到屏幕之外
            maxWidth = 2000.dp,
            dimColor = Color.Black.copy(
                alpha = if (isDark) GlassOverlayAlpha.ScrimAlphaDark else GlassOverlayAlpha.ScrimAlphaLight
            ),
            cornerRadius = cornerRadius,
            stroke = if (isDark) EdgeStrokes.BigDark else EdgeStrokes.BigLight,
            onDismissFinished = {
                onDismissFinished?.invoke()
                hostVisible = false
            },
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(dragHandleColor, RoundedCornerShape(2.dp))
            )
            if (title != null) {
                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 8.dp),
                    text = title,
                    fontSize = MiuixTheme.textStyles.title4.fontSize,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
            content()
        }
    }
}

/**
 * 设置页的分组卡片。
 *
 * 柔光样式下换成参考实现的分组几何：更大圆角（连续曲率），外边距由调用点 padding 控制；
 * 默认样式原样交给 miuix Card，现有一切行为不变。
 *
 * 注意：分组卡本身**不做玻璃**——同屏卡片数量多，逐卡重玻璃会撞上渲染线程上限。
 */
@Composable
fun HyperGlassCard(
    style: HyperGlassStyle,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val cornerRadius = when (style) {
        is HyperGlassStyle.Soft -> style.cornerRadius
        HyperGlassStyle.Liquid -> DefaultCardCornerRadius
        HyperGlassStyle.Default -> DefaultCardCornerRadius
    }
    Card(
        modifier = modifier.appReveal(
            delayMillis = 0,
            initialOffsetY = 10.dp,
            initialScale = 0.992f,
            durationMillis = AppMotion.NORMAL + 80,
        ),
        cornerRadius = cornerRadius,
    ) { content() }
}

/** 与 miuix Card 默认圆角一致的兜底值。 */
private val DefaultCardCornerRadius: Dp = KiRadius.group

/**
 * 下拉设置行的统一样式路由（签名对齐 miuix 同名组件，调用点只需删掉 miuix import）。
 *
 * 默认样式原样回落 miuix 下拉，行为不变；柔光玻璃+ 走 miuix 玻璃管线
 * （真实背景模糊，取景层仅柔光下挂载）；液态玻璃同样换玻璃控件，但 miuix
 * 取景层在液态下不挂载（挂两条管线会双倍录制），backdrop 传 null 由
 * GlassDropdownPreference 用容器色不透明兜底——玻璃描边与投影仍在，只是不模糊。
 */
@Composable
fun OverlayDropdownPreference(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    titleColor: top.yukonga.miuix.kmp.basic.BasicComponentColors =
        top.yukonga.miuix.kmp.basic.BasicComponentDefaults.titleColor(),
    summaryColor: top.yukonga.miuix.kmp.basic.BasicComponentColors =
        top.yukonga.miuix.kmp.basic.BasicComponentDefaults.summaryColor(),
) {
    val uiStyle = LocalUiStyle.current
    val softBackdrop = if (uiStyle is HyperGlassStyle.Soft) {
        LocalHyperGlassBackdrop.current ?: LocalGlassTopAppBarBackdrop.current
    } else {
        null
    }
    if (uiStyle == HyperGlassStyle.Default || (uiStyle is HyperGlassStyle.Soft && softBackdrop == null)) {
        top.yukonga.miuix.kmp.preference.OverlayDropdownPreference(
            title = title,
            items = items,
            selectedIndex = selectedIndex,
            onSelectedIndexChange = onSelectedIndexChange,
            modifier = modifier,
            titleColor = titleColor,
            summary = summary,
            summaryColor = summaryColor,
            enabled = enabled,
            startAction = startAction,
        )
        return
    }
    top.yukonga.miuix.kmp.glass.GlassDropdownPreference(
        onSelectedIndexChange = onSelectedIndexChange,
        items = items,
        selectedIndex = selectedIndex,
        title = title,
        // 液态玻璃下恒为 null：容器色不透明兜底（描边/投影保留），避免采到空取景层
        backdrop = softBackdrop,
        modifier = modifier,
        enabled = enabled,
        titleColor = titleColor,
        summary = summary,
        summaryColor = summaryColor,
        startAction = startAction,
    )
}
