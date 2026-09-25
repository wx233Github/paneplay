package com.guanlan.compare.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.hypot

/**
 * 主题揭示动画时长（毫秒）。
 *
 * 与颜色过渡 [ColorTransitionDurationMs] 分开成两个常量：一个是**空间**上的圆扩散，
 * 一个是**颜色**上的渐变，观感诉求不同、将来可能要分别调，🚫 不要合并成一个。
 */
internal const val ThemeRevealDurationMs = 420

/**
 * 一次「从点击处向外扩散」的主题揭示请求。
 *
 * @param origin 圆心，取**插入该修饰符的节点自身局部坐标**（即点击位置）；null 退化为中心。
 */
internal data class ThemeRevealRequest(val origin: Offset?)

/**
 * 「触发一次主题揭示」的入口，由宿主（`MainActivity`）提供，设置页的深浅色胶囊调用它。
 *
 * 为什么用 CompositionLocal 而不是给 `onThemeModeChange` 加参数：参数从 `SettingsScreen`
 * 到胶囊要穿过 4 层（`SettingsSubPage` → `AppearanceSection` → `ThemeModeChoiceRow` →
 * `AdaptiveChoiceRow`），为一个纯展示需求改动整条签名链不划算；而且揭示是**宿主的能力**，
 * 不是设置页的状态，用 CompositionLocal 表达更准确。
 *
 * 💡 回调参数 = 点击位置在**组合根**坐标系里的坐标（宿主据此换算成自己的局部坐标）。
 */
internal val LocalThemeRevealTrigger =
    androidx.compose.runtime.staticCompositionLocalOf<((Offset) -> Unit)?> { null }

/**
 * 从 [origin] 到**最远一角**的距离——揭示圆的最终半径。
 *
 * ⚠ 必须取「最远的那一角」而不是 `max(width, height)`：圆心由点击位置决定，可能贴着
 * 任一边角；用宽或高会在靠近角落点击时盖不满屏幕，露出旧主题的残角。
 *
 * 四角距离最大者必然由「两个方向各自取最大」同时达到，故等价于 `hypot(maxDx, maxDy)`。
 */
internal fun revealRadiusToFarthestCorner(origin: Offset, size: Size): Float {
    val dx = maxOf(origin.x, size.width - origin.x)
    val dy = maxOf(origin.y, size.height - origin.y)
    return hypot(dx, dy)
}

/**
 * 主题揭示修饰符：把内容的当前画面**冻结一帧**，再用一个从 [reveal] 位置向外扩散的圆
 * 露出底下「新主题的实况内容」。
 *
 * ## 为什么需要它
 * 跨明暗档时逐通道渐变会让正文与背景在半路**交叉**成同色（实测最低 1.10:1 —— 见
 * `crossesLightnessTier` 的注释），所以跨档只能瞬间切换。圆扩散给出第三种选择：
 * 颜色**瞬间**到位，过场交给「旧画面被圆擦掉」的空间动效承担。
 *
 * ## 实现要点（三条都踩过，🚫 不要改）
 * 1. **只组合一份内容**。经典方案是旧主题与新主题各画一层，本项目**不可用**：
 *    设置页之外就是视频表面，组合两份会让 `PlayerView`/`SurfaceView` 表面重绑（黑帧），
 *    而 `AGENTS.md` §3 明令「不上 NavHost、表面全程不搬迁」。这里改为**抓帧**：
 *    空闲时逐帧录制进 [androidx.compose.ui.graphics.layer.GraphicsLayer]，揭示期间停止录制，
 *    图层里恰好留着**旧主题的那一帧**。
 * 2. **旧帧用「反向圆」盖上去**（`ClipOp.Difference`）：圆内不画旧帧 → 露出底下新主题的
 *    实况内容；圆外仍画旧帧 → 看起来还是旧样子。半径 0 → 最远角即完成揭示。
 *    🚫 不要反过来「在新内容上挖圆」——那需要组合两份内容，违反第 1 条。
 * 3. `progress` 由 `remember(reveal)` 重建，且在**组合期**就取 0。若把归零写成
 *    `LaunchedEffect` 里的 `snapTo(0f)`，`reveal` 变非空后的**第一帧**进度仍是旧值 1
 *    （圆已满屏）→ 会先闪一下新主题再从头扩散。
 * 4. 冻结帧必须用 `layer.toImageBitmap()` **物化成不可变位图**，🚫 不能留着
 *    `GraphicsLayer` 引用直接 `drawLayer`。`GraphicsLayer` 存的是**绘制指令**、不是像素：
 *    主题一变，图层重绘时内容也跟着变，「圆外」露出的就是新主题——**真机症状正是
 *    「没有揭示动画」**（旧帧和新帧同色，看上去只是瞬间切换）。此坑已实测复现：
 *    在「真 SettingsScreen + AnimatedVisibility + graphicsLayer(clip) + Surface」装置下，
 *    切换后圆外采样全是新主题色（浅色档 `#FDF7FF` → 全屏 `#141218`），
 *    而简化装置（无 SettingsScreen）反而正常——故宿主级端到端门必须逐字复刻宿主结构。
 *
 * ## 录制开销
 * 空闲时每帧多一次离屏录制。调用方**只把它挂在设置页**（包在 `AnimatedVisibility` 内），
 * 而设置页打开时全部播放器已暂停、无帧预算争用，故可接受。🚫 不要挂到常驻的播放页上。
 *
 * @param reveal 非 null 表示正在揭示；动画结束回调 [onFinished]（状态归调用方所有）。
 */
@Composable
internal fun Modifier.themeRevealEffect(
    reveal: ThemeRevealRequest?,
    onFinished: () -> Unit,
): Modifier {
    val layer = rememberGraphicsLayer()
    // 组合期即定到 0（见注释③）：`reveal` 一变就重建，不会闪出满屏的新主题。
    val progress = remember(reveal) { Animatable(if (reveal == null) 1f else 0f) }

    // 旧主题那一帧的**不可变像素快照**（见注释④）。null = 还没抓到。
    // ⚠ 必须 `remember(reveal)`：换一次揭示就拿一个**全新**的 null 状态。
    //   若沿用上一次的旧快照，第二次切换（深→浅）的首帧会把上次的浅色快照当「旧帧」
    //   盖上去 → 全屏浅色 = 同样闪一下（真机报「反之亦然」的根因之一）。
    val frozen = remember(reveal) { androidx.compose.runtime.mutableStateOf<ImageBitmap?>(null) }

    // 调用方给的是**组合根**坐标（点击位置来自 pointerInput，天然是根坐标的一种近似），
    // 而 `drawWithContent` 里的坐标是**本节点局部**坐标，必须减去本节点在根中的位置。
    // 🚫 不要假设「宿主铺满全屏所以原点重合」：设置页入场时有 translationX，
    // 且未来若把宿主挂到别的容器上，这个假设会静默把圆心画偏。
    val selfOrigin = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }

    LaunchedEffect(reveal) {
        if (reveal != null) {
            // ④ 抓帧必须**物化成位图**，🚫 不能直接留着 `GraphicsLayer` 当冻结帧。
            //    `GraphicsLayer` 记录的是**绘制指令**、不是像素：主题一变，图层重绘时
            //    内容跟着变，「圆外」露出的就成了新主题 —— 真机表现正是「没有揭示动画」。
            //    权威实现 ThemeAnimator 的 `ThemeAnimationNode.runAnimationSuspend()` 同样用
            //    `graphicsLayer.toImageBitmap()` 物化，而不是 `drawLayer(graphicsLayer)`。
            //    时机也对：揭示期间走 else 分支、不再 `record`，图层停在第 N 帧（旧主题）。
            // ⚠ 尺寸为 0 时不要抓（会抛 `width and height must be > 0`）：图层尚未 record
            // 过（首帧就切主题）或离屏录制不可用时属于此列，此时退化为不揭示（直接透传），
            // 宁可少一次过场动画也不要崩。真实设备上揭示几乎总在若干帧之后，不会命中。
            frozen.value = runCatching {
                if (layer.size.width > 0 && layer.size.height > 0) layer.toImageBitmap() else null
            }.getOrNull()
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(ThemeRevealDurationMs, easing = FastOutSlowInEasing),
            )
            onFinished()
        }
    }

    return this
        .onGloballyPositioned { selfOrigin.value = it.positionInRoot() }
        .drawWithContent {
            val snapshot = frozen.value
            when {
                reveal == null -> {
                    // 空闲：录制当前画面并直接画出（等价于透传），供下一次揭示冻结旧帧。
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                // ⑤ 抓帧尚未完成（`toImageBitmap` 是 suspend，要等一拍）：图层里仍是
                //    **上一次录制的旧主题**内容，直接画它即可。
                //    🚫 这里**绝对不能**再 `record` —— 此刻 `themeMode` 已经变成新档，
                //    录进去的就是新主题，全屏铺开 = 真机症状「先闪一下新底色再出动画」。
                //    这条正是 ThemeAnimator 要用 `RecordStatus.RecordRequested → Recorded`
                //    **两阶段协议**（先捞初始帧、再允许改主题）的原因；本项目用
                //    「揭示期间停止录制、图层自然保留旧帧」达到同一效果，无需两阶段状态机。
                snapshot == null -> {
                    if (layer.size.width > 0 && layer.size.height > 0) {
                        drawLayer(layer)
                    } else {
                        // 退化保护：`layer` 一次都没录过（设置页刚显示就点主题）时
                        // `drawLayer` 会画出空白 → 黑闪。此时无旧帧可冻结，直接画当前内容。
                        this@drawWithContent.drawContent()
                    }
                }
                else -> {
                    // 揭示中：先画新主题的实况内容……
                    this@drawWithContent.drawContent()
                    // ……再把冻结的旧帧用反向圆盖上去（圆内留空 → 露出新主题）。
                    // 圆心用 `DrawScope.center` 兜底，🚫 不要写 `size.center`（`Size` 无 center 属性）。
                    val pivot = reveal.origin?.minus(selfOrigin.value) ?: center
                    val radius = revealRadiusToFarthestCorner(pivot, size) * progress.value
                    val circle = Path().apply { addOval(Rect(center = pivot, radius = radius)) }
                    clipPath(circle, clipOp = ClipOp.Difference) {
                        drawImage(snapshot)
                    }
                }
            }
        }
}
