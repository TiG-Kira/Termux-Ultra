package com.termux.app.compose

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.DropdownColors
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.CheckboxColors
import top.yukonga.miuix.kmp.basic.CheckboxDefaults
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.basic.RadioButtonColors
import top.yukonga.miuix.kmp.basic.RadioButtonDefaults
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SliderColors
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.SwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TextFieldColors
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTextFieldDefaults
import top.yukonga.miuix.kmp.preference.CheckboxPreference as MiuixCheckboxPreference
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.RadioButtonLocation
import top.yukonga.miuix.kmp.preference.RadioButtonPreference as MiuixRadioButtonPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreferenceColors
import top.yukonga.miuix.kmp.preference.RadioButtonPreferenceDefaults
import top.yukonga.miuix.kmp.preference.OverlaySpinnerPreference as MiuixOverlaySpinnerPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference as MiuixSwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 子页面控件主题路由层（与 [OverlayDropdownPreference] 同一套约定）。
 *
 * - 经典样式（含 [AppearanceStyleExempt] 豁免页，豁免会把 `LocalUiStyle` 钉回 Default）：
 *   原样回落 miuix 默认控件，零行为回归。
 * - 柔光玻璃+ / 液态玻璃：miuix-glass 0.9.5-rc02 提供独立组件的控件直接走玻璃实现
 *   （下拉见 OverlayDropdownPreference，输入框走 GlassTextField）；开关 / 复选 / 单选 /
 *   滑块官方尚无独立 Glass 组件，按 miuix-glass 的材质口径（与 GlassDialogButton /
 *   GlassCard 同源的 tonal fill）重算配色，保留 miuix 原有手势、动效与无障碍语义。
 *
 * 调用方只需去掉对应的 `top.yukonga.miuix.kmp.*` import，同包声明会自动接管；
 * 其他包通过 `import com.termux.app.compose.SwitchPreference` 等引入。
 */

@Composable
private fun isGlassUiStyle(): Boolean = LocalUiStyle.current != HyperGlassStyle.Default

/**
 * 小尺寸玻璃控件的半透明底板：沿用 miuix-glass 的 onSurface tonal 口径，
 * 但提高一点不透明度，避免 26dp 的复选框 / 复选框轨道在浅色卡片上几乎不可见。
 */
@Composable
@ReadOnlyComposable
internal fun kiGlassTonalFill(): Color {
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    return scheme.onSurface.copy(alpha = if (dark) 0.24f else 0.14f)
}

@Composable
private fun kiGlassSwitchColors(): SwitchColors {
    val scheme = MiuixTheme.colorScheme
    return SwitchDefaults.switchColors(
        checkedThumbColor = scheme.onPrimary,
        uncheckedThumbColor = scheme.onSurface.copy(alpha = 0.82f),
        disabledCheckedThumbColor = scheme.disabledOnPrimary,
        disabledUncheckedThumbColor = scheme.disabledOnSecondary,
        checkedTrackColor = scheme.primary,
        uncheckedTrackColor = kiGlassTonalFill(),
        disabledCheckedTrackColor = scheme.disabledPrimary,
        disabledUncheckedTrackColor = scheme.disabledSecondary,
    )
}

@Composable
private fun kiGlassCheckboxColors(): CheckboxColors {
    val scheme = MiuixTheme.colorScheme
    return CheckboxDefaults.checkboxColors(
        checkedForegroundColor = scheme.onPrimary,
        uncheckedForegroundColor = scheme.onSurface.copy(alpha = 0.82f),
        disabledCheckedForegroundColor = scheme.disabledOnPrimary,
        disabledUncheckedForegroundColor = scheme.disabledOnPrimary,
        checkedBackgroundColor = scheme.primary,
        uncheckedBackgroundColor = kiGlassTonalFill(),
        disabledCheckedBackgroundColor = scheme.disabledPrimary,
        disabledUncheckedBackgroundColor = scheme.disabledSecondary,
    )
}

@Composable
private fun kiGlassRadioColors(): RadioButtonColors {
    val scheme = MiuixTheme.colorScheme
    return RadioButtonDefaults.radioButtonColors(
        selectedColor = scheme.primary,
        disabledSelectedColor = scheme.disabledPrimary,
    )
}

/** miuix Slider 的玻璃配色：未填充轨道走玻璃 tonal fill，进度与圆钮保持主题主色口径。 */
@Composable
private fun kiGlassSliderColors(): SliderColors {
    val scheme = MiuixTheme.colorScheme
    return SliderDefaults.sliderColors(
        foregroundColor = scheme.primary,
        backgroundColor = kiGlassTonalFill(),
        thumbColor = scheme.onPrimary,
    )
}

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    colors: SwitchColors? = null,
    enabled: Boolean = true,
) {
    val resolvedColors = colors ?: if (isGlassUiStyle()) kiGlassSwitchColors() else SwitchDefaults.switchColors()
    MiuixSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = resolvedColors,
        enabled = enabled,
    )
}

@Composable
fun SwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(),
    summary: String? = null,
    summaryColor: BasicComponentColors = BasicComponentDefaults.summaryColor(),
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    switchColors: SwitchColors? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
) {
    val resolvedColors = switchColors ?: if (isGlassUiStyle()) kiGlassSwitchColors() else SwitchDefaults.switchColors()
    if (endActions == null) {
        MiuixSwitchPreference(
            checked = checked,
            onCheckedChange = onCheckedChange,
            title = title,
            modifier = modifier,
            titleColor = titleColor,
            summary = summary,
            summaryColor = summaryColor,
            startAction = startAction,
            bottomAction = bottomAction,
            switchColors = resolvedColors,
            insideMargin = insideMargin,
            holdDownState = holdDownState,
            enabled = enabled,
        )
    } else {
        MiuixSwitchPreference(
            checked = checked,
            onCheckedChange = onCheckedChange,
            title = title,
            modifier = modifier,
            titleColor = titleColor,
            summary = summary,
            summaryColor = summaryColor,
            startAction = startAction,
            endActions = endActions,
            bottomAction = bottomAction,
            switchColors = resolvedColors,
            insideMargin = insideMargin,
            holdDownState = holdDownState,
            enabled = enabled,
        )
    }
}

@Composable
fun Checkbox(
    state: ToggleableState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    colors: CheckboxColors? = null,
    enabled: Boolean = true,
) {
    val resolvedColors = colors ?: if (isGlassUiStyle()) kiGlassCheckboxColors() else CheckboxDefaults.checkboxColors()
    MiuixCheckbox(
        state = state,
        onClick = onClick,
        modifier = modifier,
        colors = resolvedColors,
        enabled = enabled,
    )
}

@Composable
fun CheckboxPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(),
    summary: String? = null,
    summaryColor: BasicComponentColors = BasicComponentDefaults.summaryColor(),
    checkboxColors: CheckboxColors? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    checkboxLocation: CheckboxLocation = CheckboxLocation.Start,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
) {
    val resolvedColors =
        checkboxColors ?: if (isGlassUiStyle()) kiGlassCheckboxColors() else CheckboxDefaults.checkboxColors()
    MiuixCheckboxPreference(
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        titleColor = titleColor,
        summary = summary,
        summaryColor = summaryColor,
        checkboxColors = resolvedColors,
        startAction = startAction,
        endActions = endActions,
        checkboxLocation = checkboxLocation,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        holdDownState = holdDownState,
        enabled = enabled,
    )
}

@Composable
fun RadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    colors: RadioButtonColors? = null,
    enabled: Boolean = true,
) {
    val resolvedColors = colors ?: if (isGlassUiStyle()) kiGlassRadioColors() else RadioButtonDefaults.radioButtonColors()
    MiuixRadioButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        colors = resolvedColors,
        enabled = enabled,
    )
}

@Composable
fun RadioButtonPreference(
    title: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    summary: String? = null,
    colors: RadioButtonPreferenceColors = RadioButtonPreferenceDefaults.radioButtonPreferenceColors(),
    radioButtonColors: RadioButtonColors? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    radioButtonLocation: RadioButtonLocation = RadioButtonLocation.Start,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
) {
    val resolvedColors =
        radioButtonColors ?: if (isGlassUiStyle()) kiGlassRadioColors() else RadioButtonDefaults.radioButtonColors()
    MiuixRadioButtonPreference(
        title = title,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        summary = summary,
        colors = colors,
        radioButtonColors = resolvedColors,
        startAction = startAction,
        endActions = endActions,
        radioButtonLocation = radioButtonLocation,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        holdDownState = holdDownState,
        enabled = enabled,
    )
}

@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    reverseDirection: Boolean = false,
    height: Dp = SliderDefaults.MinHeight,
    colors: SliderColors? = null,
    hapticEffect: SliderDefaults.SliderHapticEffect = SliderDefaults.DefaultHapticEffect,
    showKeyPoints: Boolean = false,
    keyPoints: List<Float>? = null,
    magnetThreshold: Float = 0.02f,
) {
    val resolvedColors = colors ?: if (isGlassUiStyle()) kiGlassSliderColors() else SliderDefaults.sliderColors()
    MiuixSlider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        reverseDirection = reverseDirection,
        height = height,
        colors = resolvedColors,
        hapticEffect = hapticEffect,
        showKeyPoints = showKeyPoints,
        keyPoints = keyPoints,
        magnetThreshold = magnetThreshold,
    )
}

/**
 * Spinner / 列表选择行：条款项都是简单纯文本选项时，玻璃样式改走官方 GlassDropdownPreference；
 * 含摘要、禁用项或子菜单的复杂选项（如防护等级）没有等价 Glass 组件，保持原 miuix 交互。
 */
@Composable
fun OverlaySpinnerPreference(
    items: List<DropdownItem>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(),
    summary: String? = null,
    summaryColor: BasicComponentColors = BasicComponentDefaults.summaryColor(),
    spinnerColors: DropdownColors = DropdownDefaults.dropdownColors(),
    startAction: @Composable (() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    maxHeight: Dp? = null,
    enabled: Boolean = true,
    showValue: Boolean = true,
    renderInRootScaffold: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    onSelectedIndexChange: ((Int) -> Unit)? = null,
) {
    val simple = items.isNotEmpty() && items.all {
        it.summary == null && it.enabled && it.onClick == null && it.children == null && it.icon == null
    }
    if (isGlassUiStyle() && simple && onSelectedIndexChange != null) {
        val uiStyle = LocalUiStyle.current
        val backdrop = if (uiStyle is HyperGlassStyle.Soft) {
            LocalHyperGlassBackdrop.current ?: LocalGlassTopAppBarBackdrop.current
        } else {
            null
        }
        if (uiStyle is HyperGlassStyle.Soft && backdrop == null) {
            // 柔光但没有取景层时不强行开玻璃弹层，保持可读的实底回退。
        } else {
            GlassDropdownPreference(
                onSelectedIndexChange = { onSelectedIndexChange(it) },
                items = items.map { it.text },
                selectedIndex = selectedIndex,
                title = title,
                backdrop = backdrop,
                modifier = modifier,
                enabled = enabled,
                showValue = showValue,
                renderInRootScaffold = renderInRootScaffold,
                titleColor = titleColor,
                summary = summary,
                summaryColor = summaryColor,
                startAction = startAction,
                bottomAction = bottomAction,
                insideMargin = insideMargin,
                onExpandedChange = onExpandedChange,
            )
            return
        }
    }
    MiuixOverlaySpinnerPreference(
        items = items,
        selectedIndex = selectedIndex,
        title = title,
        modifier = modifier,
        titleColor = titleColor,
        summary = summary,
        summaryColor = summaryColor,
        spinnerColors = spinnerColors,
        startAction = startAction,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        maxHeight = maxHeight,
        enabled = enabled,
        showValue = showValue,
        renderInRootScaffold = renderInRootScaffold,
        onExpandedChange = onExpandedChange,
        onSelectedIndexChange = onSelectedIndexChange,
    )
}

/* ---------------------------------------------------------------------------------------------
 * 输入框：经典样式原样走 miuix TextField；玻璃样式走官方 miuix-glass GlassTextField
 * （半透明 tonal 底板 + 高对比标签色，适配玻璃卡片 / 玻璃弹层）。
 * 三个重载与 miuix 同名组件参数保持一致，调用点只需去掉 miuix import。
 * ------------------------------------------------------------------------------------------- */

@Composable
private fun kiTextFieldColors(colors: TextFieldColors?): TextFieldColors =
    colors ?: if (isGlassUiStyle()) GlassTextFieldDefaults.textFieldColors() else TextFieldDefaults.textFieldColors()

@Suppress("DEPRECATION")
@Composable
fun TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    insideMargin: DpSize = TextFieldDefaults.InsideMargin,
    colors: TextFieldColors? = null,
    cornerRadius: Dp = TextFieldDefaults.CornerRadius,
    label: String = "",
    useLabelAsPlaceholder: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = MiuixTheme.textStyles.main,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    interactionSource: MutableInteractionSource? = null,
    cursorBrush: Brush? = null,
) {
    val resolvedColors = kiTextFieldColors(colors)
    val resolvedCursor = cursorBrush ?: SolidColor(resolvedColors.borderColor)
    if (isGlassUiStyle()) {
        GlassTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            insideMargin = insideMargin,
            colors = resolvedColors,
            cornerRadius = cornerRadius,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = resolvedCursor,
        )
    } else {
        MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            insideMargin = insideMargin,
            colors = resolvedColors,
            cornerRadius = cornerRadius,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            visualTransformation = visualTransformation,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = resolvedCursor,
        )
    }
}

@Suppress("DEPRECATION")
@Composable
fun TextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    insideMargin: DpSize = TextFieldDefaults.InsideMargin,
    colors: TextFieldColors? = null,
    cornerRadius: Dp = TextFieldDefaults.CornerRadius,
    label: String = "",
    useLabelAsPlaceholder: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = MiuixTheme.textStyles.main,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    interactionSource: MutableInteractionSource? = null,
    cursorBrush: Brush? = null,
) {
    val resolvedColors = kiTextFieldColors(colors)
    val resolvedCursor = cursorBrush ?: SolidColor(resolvedColors.borderColor)
    if (isGlassUiStyle()) {
        GlassTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            insideMargin = insideMargin,
            colors = resolvedColors,
            cornerRadius = cornerRadius,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = resolvedCursor,
        )
    } else {
        MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            insideMargin = insideMargin,
            colors = resolvedColors,
            cornerRadius = cornerRadius,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            visualTransformation = visualTransformation,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = resolvedCursor,
        )
    }
}

@Composable
fun TextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    insideMargin: DpSize = TextFieldDefaults.InsideMargin,
    colors: TextFieldColors? = null,
    cornerRadius: Dp = TextFieldDefaults.CornerRadius,
    label: String = "",
    useLabelAsPlaceholder: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    inputTransformation: InputTransformation? = null,
    textStyle: TextStyle = MiuixTheme.textStyles.main,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    onTextLayout: (Density.(getResult: () -> TextLayoutResult?) -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    cursorBrush: Brush? = null,
    outputTransformation: OutputTransformation? = null,
    scrollState: ScrollState = rememberScrollState(),
) {
    val resolvedColors = kiTextFieldColors(colors)
    val resolvedCursor = cursorBrush ?: SolidColor(resolvedColors.borderColor)
    if (isGlassUiStyle()) {
        GlassTextField(
            state = state,
            modifier = modifier,
            insideMargin = insideMargin,
            colors = resolvedColors,
            cornerRadius = cornerRadius,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = resolvedCursor,
            outputTransformation = outputTransformation,
            scrollState = scrollState,
        )
    } else {
        MiuixTextField(
            state = state,
            modifier = modifier,
            insideMargin = insideMargin,
            colors = resolvedColors,
            cornerRadius = cornerRadius,
            label = label,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            onTextLayout = onTextLayout,
            interactionSource = interactionSource,
            cursorBrush = resolvedCursor,
            outputTransformation = outputTransformation,
            scrollState = scrollState,
        )
    }
}
