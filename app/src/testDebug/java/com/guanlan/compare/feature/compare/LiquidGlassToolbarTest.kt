package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.guanlan.compare.ui.theme.scrollFadeMask
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.guanlan.compare.ui.glass.ToolbarGlassMode

/**
 * 液态玻璃工具栏的离线门。**必须能区分「玻璃生效」与「回落成不透明外壳」两态**。
 *
 * ## 为什么跑在 `sdk = 30`（重要，不要改成 34）
 * Robolectric 的 AGSL 编译器**编译不了本库的折射着色器**，实测报
 * `IllegalArgumentException: error: 50: cannot swizzle value of type 'shader'`
 * （`ShadowNativeRuntimeShader.nativeCreateBuilder`）。所以离线环境**无法**验证真折射。
 *
 * 而 `sdk = 30` 恰好落在库的降级分支上（`isRuntimeShaderSupported() = SDK_INT >= 33` 为 false、
 * `isRenderEffectSupported() = SDK_INT >= 31` 也为 false → `lens()`/`blur()`/`vibrancy()` 全部
 * 直接 return）。这条路径正是本项目 `minSdk 29` 真机上的最低版本行为，值得被门守住：
 * **降级不崩 + 玻璃依然透出下层**。
 *
 * 真折射（API 33+）只能真机验证，见 `docs/rules-ui.md` 的液态玻璃条目。
 *
 * ## 判据
 * 同一块绿色「视频」内容、**左右并排**两个胶囊（同一次组合内——`setContent` 每个测试只能调一次）：
 * 1. 两态像素必须不同；
 * 2. 玻璃态必须更「绿」：表面色带 alpha（[GlassSurfaceAlpha] < 1），下层绿色透上来；
 *    不透明态是灰紫实色。这条挡住「玻璃分支画成另一个实心色」的假通过。
 *
 * 取像素必须**进程内**对 decorView `draw()`，不能落盘再读（Recording 关掉时是空操作，
 *    门会拿旧 png 断言、永远不红——本项目踩过，见 `PaletteDotRowTest`）。
 *
 * 反向实验：把 `ToolbarCapsule` 的玻璃分支改成直接 `Surface`（忽略 `glassBackdrop`），本门变红。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w390dp-h844dp-xhdpi")
class LiquidGlassToolbarTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** 组合期捕获的 backdrop（绕开库的 `internal` 构造函数）。 */
    private var capturedBackdrop: LayerBackdrop? = null

    /** 胶囊在场景里的纵向外壳范围（与 [glassScene] 的布局一致）。 */
    private val capsuleTopDp = 420
    private val capsuleHeightDp = 48

    /** 渐隐场景的几何（dp）。 */
    private val fadeTopDp = 200
    private val fadeHeightDp = 60
    private val fadeLeftDp = 40
    private val fadeRightDp = 340

    /** 右缘渐隐带宽度（dp）。 */
    private val fadeBandDp = 60

    /**
     * 场景：绿色「视频」铺满，下方并排两个胶囊——左不透明（现状）、右玻璃。
     * 两者内容一致，差异只来自 `glassBackdrop` 的有无。
     */
    @Composable
    private fun glassScene() {
        val backdrop = rememberLayerBackdrop()
        // SideEffect：只在成功应用组合后写入，不产生「组合期写外部状态」的回环
        SideEffect { capturedBackdrop = backdrop }
        Box(Modifier.fillMaxSize()) {
            // 采样源：把这块绿色内容录进 layer，玻璃才有东西可采样
            Box(
                Modifier
                    .fillMaxSize()
                    .toolbarGlassLayer(true, false, false, backdrop)
                    .background(Color(0xFF2E7D32)),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = capsuleTopDp.dp)
                    .height(capsuleHeightDp.dp),
            ) {
                // 两侧内容必须**逐字相同**（这里都留空）：一旦两侧文字不同，
                // 「像素不同」这条判据仅凭文字差异就能成立，玻璃失效也照样绿（弱断言，实测踩过）。
                // 胶囊必须 `fillMaxSize` 占满各自半屏：不填满时胶囊按内容自适应宽度，
                // 测量区间会大部分落在**胶囊外的背景**上，量到的是背景而非表面色（实测踩过：
                // 不透明态被量成背景绿 123 而非表面色 -15，判据整体失效）。
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    ToolbarCapsule(modifier = Modifier.fillMaxSize(), glassMode = ToolbarGlassMode.DEFAULT, glassBackdrop = null) {}
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    ToolbarCapsule(modifier = Modifier.fillMaxSize(), glassMode = ToolbarGlassMode.LIQUID, glassBackdrop = backdrop) {}
                }
            }
        }
    }

    /** 最小组合：只取一个 backdrop 实例，不画玻璃（避开渲染路径）。 */
    @Composable
    private fun backdropOnlyScene() {
        val backdrop = rememberLayerBackdrop()
        SideEffect { capturedBackdrop = backdrop }
        Box(Modifier.fillMaxSize().background(Color(0xFF2E7D32))) { Text("minimal") }
    }

    /**
     * 渐隐场景：绿色下层 + 白色内容 + 右缘渐隐掩码。
     *
     * 下层必须与内容**异色**。最初的装置是「白色内容 + 叠白色掩码」，注入缺陷后门照样绿
     * （两者不可区分，纯弱装置，实测踩过）。绿色下层才能分辨「擦除露出下层」与「叠一层底色」。
     */
    @Composable
    private fun fadeScene() {
        Box(Modifier.fillMaxSize().background(Color(0xFF2E7D32))) {
            Box(
                Modifier
                    .padding(top = fadeTopDp.dp, start = fadeLeftDp.dp)
                    .width((fadeRightDp - fadeLeftDp).dp)
                    .height(fadeHeightDp.dp)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                // 内容（图标替身）：纯白，与下层绿异色
                Box(Modifier.fillMaxSize().background(Color.White))
                // 右缘渐隐：从「不擦」渐变到「全擦」
                Box(
                    Modifier.fillMaxHeight().width(fadeBandDp.dp).align(Alignment.CenterEnd)
                        .scrollFadeMask(
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Black)),
                        ),
                )
            }
        }
    }

    private fun renderRoot(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** 绿色程度：G 相对 R/B 的超出量。下层绿色透上来会把它抬高。 */
    private fun greenness(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return g * 2 - r - b
    }

    /** 区间内平均绿色程度（取胶囊中段，避开文字与圆角边缘）。 */
    private fun meanGreenness(image: Bitmap, xFrom: Int, xTo: Int, yCenter: Int): Double {
        var sum = 0L
        var n = 0
        for (dy in -12..12) {
            val y = yCenter + dy
            if (y < 0 || y >= image.height) continue
            for (x in xFrom until xTo) {
                if (x < 0 || x >= image.width) continue
                sum += greenness(image.getPixel(x, y))
                n++
            }
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }

    /**
     * 核心门：玻璃态必须与不透明态不同，且更透（下层绿色成分更高）。
     *
     * 同时覆盖已批准的「API < 33 自动降级不崩」：本测试跑在 sdk=30，
     * 走的就是 `lens()`/`blur()` 全部直接 return 的降级路径——若降级分支抛异常，
     * 这里会以 `IllegalArgumentException`/`UnsupportedOperationException` 失败。
     */
    @Test
    fun glassIsTranslucentAndDiffersFromOpaque() {
        composeRule.setContent { VideoCompareTheme { glassScene() } }
        val image = renderRoot()

        val density = composeRule.density.density
        val yCenter = ((capsuleTopDp + capsuleHeightDp / 2f) * density).toInt()
        val halfWidth = image.width / 2
        val opaqueFrom = (halfWidth * 0.30f).toInt()
        val opaqueTo = (halfWidth * 0.70f).toInt()
        val glassFrom = halfWidth + (halfWidth * 0.30f).toInt()
        val glassTo = halfWidth + (halfWidth * 0.70f).toInt()

        var diff = 0
        for (y in 0 until image.height) {
            for (x in 0 until halfWidth) {
                if (image.getPixel(x, y) != image.getPixel(x + halfWidth, y)) diff++
            }
        }
        assertTrue(
            "左右两态像素完全相同：玻璃分支没有生效（glassBackdrop 被忽略？）",
            diff > 0,
        )

        val opaqueGreen = meanGreenness(image, opaqueFrom, opaqueTo, yCenter)
        val glassGreen = meanGreenness(image, glassFrom, glassTo, yCenter)
        // 参照：胶囊**上方**的纯背景绿色（胶囊在 420dp，这里取 100dp，远离胶囊）
        val bgY = (100 * density).toInt()
        val bgGreen = meanGreenness(image, opaqueFrom, glassTo, bgY)

        assertTrue(
            "玻璃态不比不透明态更透（glass=$glassGreen opaque=$opaqueGreen）：" +
                "表面色不透明或采样层没接上，下层画面没透上来",
            glassGreen > opaqueGreen + 20,
        )
        // 第三态判据：玻璃必须「半透明」而不是「全透明」。
        // 少了这条，把玻璃分支改成什么都不画（全透）也能过——那同样不是玻璃。
        assertTrue(
            "玻璃态与纯背景一样绿（glass=$glassGreen bg=$bgGreen）：玻璃没画表面色（退化成全透明）",
            glassGreen < bgGreen - 20,
        )
    }

    /**
     * 「关掉开关 = 回到现状」的实现判据：关闭时**完全不挂**录制节点（原样返回 Modifier）。
     *
     * 这条是真实开销门：`layerBackdrop` 一挂上就每帧 `recordLayer { drawContent() }`，
     * 录的是整个视频区。关闭态若还挂着，等于白付一份离屏录制。
     */
    @Test
    fun disabledLayerAttachesNothing() {
        composeRule.setContent { VideoCompareTheme { backdropOnlyScene() } }
        composeRule.waitForIdle()
        val backdrop = capturedBackdrop
        assertTrue("组合期应捕获到 backdrop 实例", backdrop != null)

        val base = Modifier.width(10.dp)
        val off = base.toolbarGlassLayer(false, false, false, backdrop!!)
        assertTrue("三路都默认时必须原样返回同一个 Modifier 实例（不挂录制节点）", off === base)

        val on = base.toolbarGlassLayer(true, false, false, backdrop)
        assertNotEquals("工具栏开玻璃时必须返回挂了录制节点的 Modifier", base, on)
        assertEquals("同态幂等：同一 backdrop 连续两次结果等价", on, base.toolbarGlassLayer(true, false, false, backdrop))

        // 反向实验（逐路）：任一路单开玻璃时**都必须挂**。
        // 写成只看工具栏档位时这几条变红——而真机症状是「那一处半透明但什么都采不到」，很难归因。
        val panelOnly = base.toolbarGlassLayer(false, true, false, backdrop)
        assertNotEquals("面板单开玻璃时必须挂录制层", base, panelOnly)

        val sliderOnly = base.toolbarGlassLayer(false, false, true, backdrop)
        assertNotEquals("滑块条单开玻璃时必须挂录制层", base, sliderOnly)

    }

    /**
     * **几何门（本次真机缺陷的直接防线）**：折射作用带必须严格小于胶囊半高。
     *
     * 库的着色器是 `if (-sd >= refractionHeight) return 原样;`——`refractionHeight` 是
     * **「距边缘多少像素内做折射」的作用带宽度**，不是透镜厚度。一旦它 ≥ 半高，
     * 整个元素都落在折射带内、边缘采样被推到元素之外 → 观感是「整片被拉糊」= 毛玻璃，
     * 而不是「边缘一圈透镜」。
     *
     * 真机现场：胶囊 48dp、band 曾取 24dp（抄 64dp 高的 `LiquidBottomTabs` 却搬到矮胶囊上），
     * 恰好 = 半高 → 用户报「这不是毛玻璃吗，哪里有液态玻璃效果」。
     *
     * 这条门不能靠「看代码里写了多少」来判——必须**由常量与高度算出**，改坏任一边都变红。
     */
    @Test
    fun refractionBandStaysInsideCapsule() {
        val halfHeight = ToolbarCapsuleHeight / 2
        // 不折射的档必须给出 0（库在 <=0 时直接 return，正好表达「这一档不折射」）
        listOf(ToolbarGlassMode.DEFAULT, ToolbarGlassMode.FROSTED).forEach { mode ->
            assertEquals(
                "$mode 不应折射（band 必须为 0，否则会误加透镜）",
                0.dp,
                mode.refractionBand,
            )
        }
        // 折射档必须留出「中心不做折射」的区域：band < 半高
        assertTrue(
            "折射带 ${ToolbarGlassMode.LIQUID.refractionBand} 已覆盖整个胶囊" +
                "（半高 $halfHeight）：整个元素都会落在折射带内、观感退化成毛玻璃。" +
                "真机缺陷成因就是把 64dp 组件的 24dp 折射带搬到了 48dp 胶囊上",
            ToolbarGlassMode.LIQUID.refractionBand < halfHeight,
        )
        // 留出足够余量才算「边缘透镜」：band 应 ≤ 半高的 3/4
        assertTrue(
            "折射带 ${ToolbarGlassMode.LIQUID.refractionBand} 相对半高 $halfHeight 过大，透镜区不明显",
            ToolbarGlassMode.LIQUID.refractionBand <= halfHeight * 0.75f,
        )
        // 参考库所有组件都遵循 amount = 2 × band
        ToolbarGlassMode.entries.forEach { mode ->
            assertEquals("$mode 的采样位移应等于折射带的 2 倍（参考库惯例）", mode.refractionBand * 2, mode.refractionAmount)
        }
        // 液态档必须有模糊与折射以外的区分：它才是「液态」，模糊档不给折射
        assertTrue("液态档必须有折射带（>0）", ToolbarGlassMode.LIQUID.refractionBand > 0.dp)
        assertTrue("毛玻璃档不应有折射带", ToolbarGlassMode.FROSTED.refractionBand == 0.dp)
        assertTrue("毛玻璃档的模糊应强于液态档（液态档模糊过硬会糊掉透镜）",
            ToolbarGlassMode.FROSTED.blurRadius > ToolbarGlassMode.LIQUID.blurRadius)
    }

    /** 存档读回：未知/缺失回落默认档；三档自身可往返。 */
    @Test
    fun glassModeStoredValueRoundTrips() {
        assertEquals(ToolbarGlassMode.DEFAULT, ToolbarGlassMode.fromStoredValue(null))
        assertEquals(ToolbarGlassMode.DEFAULT, ToolbarGlassMode.fromStoredValue("不存在的档"))
        ToolbarGlassMode.entries.forEach { mode ->
            assertEquals(mode, ToolbarGlassMode.fromStoredValue(mode.name))
        }
    }

    /**
     * 表面色不透明度必须「够低才像玻璃」。
     *
     * 这是一次**真机缺陷**的门：0.72 时用户报「像盖上去一层白色的遮罩」——实测胶囊内
     * (238,228,205) 与胶囊外视频圆点 (246,195,142) 几乎无差别，圆形图案被洗平。
     * 判据用「透出率」而不是某个固定色：玻璃区与纯背景的绿度比值必须落在半透明区间
     * （太低 = 不透明遮罩，太高 = 根本没画表面色）。
     */
    @Test
    fun surfaceAlphaStaysTranslucent() {
        composeRule.setContent { VideoCompareTheme { glassScene() } }
        val image = renderRoot()
        val density = composeRule.density.density
        val yCenter = ((capsuleTopDp + capsuleHeightDp / 2f) * density).toInt()

        // 纯背景（胶囊下方 480dp 起，远离胶囊）
        val bgY = ((capsuleTopDp + capsuleHeightDp + 60) * density).toInt()
        val bg = meanGreenness(image, image.width / 4, image.width * 3 / 4, bgY)
        // 玻璃区（右半屏中段）
        val half = image.width / 2
        val glass = meanGreenness(
            image,
            half + (half * 0.30f).toInt(),
            half + (half * 0.70f).toInt(),
            yCenter,
        )

        assertTrue("参照背景应显著偏绿（bg=$bg），否则场景装置坏了", bg > 60)
        // 透出率：玻璃保留了背景多少绿度。α=0.40 ⇒ 约 0.6；α=0.72 ⇒ 约 0.28
        val retained = glass / bg
        assertTrue(
            "玻璃表面色过重，下层画面被洗白（retained=$retained，glass=$glass bg=$bg）：" +
                "调低 GlassSurfaceAlpha（真机缺陷：0.72 时观感是白遮罩）",
            retained > 0.45,
        )
        assertTrue(
            "玻璃几乎没画表面色（retained=$retained）：覆盖层失效，与不透明态无区别",
            retained < 0.9,
        )
    }

    /**
     * 滚动边缘渐隐必须是**真擦除**（DstOut），不能靠叠底色。
     *
     * 真机缺陷：渐隐层用 `background(渐变到胶囊底色)` 时，玻璃态等于叠第二层表面色
     * （0.40+0.40→0.64），末端满 alpha 处出现**硬台阶**，用户报「图标不是渐渐淡出、是被截断的」。
     *
     * 判据是「擦除的直接后果」：**渐隐末端必须与下层同色**（内容真被擦掉、露出绿色下层）。
     * 叠底色实现做不到这点——它只会让末端变成背景色 + 叠色，绿度显著偏低。
     *
     * 不要用「相邻像素无突跳」当判据：`Transparent→Black` 与 `Transparent→White` 在 DstOut 下
     * 都是真擦除、都无突跳，分不出对错（弱判据，实测踩过）。
     */
    @Test
    fun scrollFadeErasesToUnderlay() {
        composeRule.setContent { VideoCompareTheme { fadeScene() } }
        val image = renderRoot()
        val density = composeRule.density.density
        val y = ((fadeTopDp + fadeHeightDp / 2f) * density).toInt()

        // 渐隐带内某点（带靠末端 3/4 处，此时内容应已被擦掉大半）
        val bandStartPx = ((fadeRightDp - fadeBandDp) * density).toInt()
        val bandEndPx = (fadeRightDp * density).toInt()
        val probeX = bandStartPx + (bandEndPx - bandStartPx) * 3 / 4

        // 参照 1：渐隐带**左侧**的内容本色（纯白）
        val solidX = bandStartPx - (10 * density).toInt()
        val solid = greenness(image.getPixel(solidX, y))
        // 参照 2：场景外的纯下层绿
        val underlayX = (10 * density).toInt()
        val underlay = greenness(image.getPixel(underlayX, y))
        val probe = greenness(image.getPixel(probeX, y))

        assertTrue(
            "装置坏了：内容本色应接近白（绿度低），下层应显著绿（solid=$solid underlay=$underlay）",
            underlay > solid + 60,
        )
        // 真擦除 ⇒ 末端已露出下层，绿度应明显向 underlay 靠拢（超过两者中点）
        val midpoint = (solid + underlay) / 2
        assertTrue(
            "渐隐末端没露出下层（probe=$probe solid=$solid underlay=$underlay）：" +
                "渐隐层不是 DstOut 擦除，而是叠了一层底色（真机缺陷：图标看起来被硬截断）",
            probe > midpoint,
        )
    }
}
