package com.termux.app.compose

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * 全局动效 token。
 *
 * 主页切页、底栏指示器、列表入场、卡片按压与弹层进出统一从这几档取值，替代散落各处的
 * 裸时长与线性缓动；欢迎页编排、呼吸渐变等长序列动画仍保持独立时长。
 *
 * 所有常规位移/形变都走非线性曲线或弹簧：进入用快起慢收的 [Push] / [SoftOut]，
 * 退出用先慢后快的 [SoftIn]，按压反馈松手用阻尼弹簧回落，避免生硬的匀速位移。
 */
object AppMotion {
    /** 短反馈：按压态、指示器淡入淡出等 120~180ms 交互。 */
    const val FAST = 150

    /** 常规过渡：折叠、展开、次级页面淡入等 200~260ms 过渡。 */
    const val NORMAL = 220

    /** 强调过渡：整页切页、底部弹层进出等约 300ms 过渡。 */
    const val SLOW = 300

    /** 大块内容入场：列表首屏、页面落位等 420ms 级强调动效。 */
    const val EMPHASIS = 420

    /**
     * 整页推屏缓动：快起慢收的三次贝塞尔（与 Kiba 主页 Tab 切换同一条曲线）。
     *
     * 起步就有速度、尾段慢慢咬合，比 material 标准 easing 更利落；
     * 主页 Tab 互切、子页面路由与列表入场共用，保证整 app 的"推屏"手感一致。
     */
    val Push: Easing = CubicBezierEasing(0.22f, 0.85f, 0.16f, 1f)

    /** 淡入淡出缓动：前段就铺开、尾段收得很轻，避免"啪一下出来"。 */
    val SoftOut: Easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1f)

    /** 离场缓动：先稳住再轻快抽离，用于收起、退出与退场淡出。 */
    val SoftIn: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    /** 标准强调曲线：两端收敛、中段推进，适合颜色/透明度等连续属性。 */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 轻柔弹簧：内容尺寸、颜色容器等大块属性，回弹克制。 */
    fun <T> gentleSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 260f,
    )

    /** 紧绷弹簧：按钮/卡片按压松手与局部指示器，响应利落但不硬切。 */
    fun <T> snappySpring(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 520f,
    )

    /** 带一点余韵的弹簧：图标落位、空状态图标入场，过冲很小。 */
    fun <T> bouncySpring(): SpringSpec<T> = spring(
        dampingRatio = 0.64f,
        stiffness = 360f,
    )
}
