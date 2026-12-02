package com.paneplay.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 检查页第二轮真机报障的两处**接线门**（源码扫描，编译器管不到的部分）。
 *
 * 两处都是「参数/分支有没有接上」，判据在源码里能唯一判定：
 * 1. 覆盖层必须补 `statusBars`（只补导航栏时顶栏顶到屏幕最上沿，返回键与标题被系统状态栏盖住）；
 * 2. 活视频表面在冻结帧就绪后必须**不画**（两者画幅不同，冻结帧没盖到的地方会露出活画面，
 *    看着像「目标路重复出现在另一格里」）。
 *
 * 行为本身由真机确认（VPS 无 adb），这里只防回归：把这两行改回去，门必须红。
 */
class InspectionOverlayWiringTest {

    private val compareScreen = File("src/main/java/com/paneplay/feature/compare/CompareScreen.kt").readText()

    private val inspectionPage =
        File("src/main/java/com/paneplay/feature/compare/InspectionPage.kt").readText()

    /** 检查页覆盖层的内边距那一段（取覆盖层注释之后的一段源码）。 */
    private val overlayBlock: String =
        compareScreen.substringAfter("检查页＝盖在工作区之上的整页覆盖层").take(2000)

    @Test
    fun inspectionOverlayPadsStatusBars() {
        assertTrue(
            "检查页覆盖层必须补状态栏内边距（WindowInsets.systemBars / statusBarsPadding），" +
                "否则顶栏被系统状态栏盖住：真机报障 2026-10-02「顶栏也看不到的」",
            overlayBlock.hasSnippet("WindowInsets.systemBars") || overlayBlock.hasSnippet("statusBarsPadding"),
        )
    }

    /**
     * 覆盖层**不得**吃键盘高度（`safeDrawing` 含 ime）。
     *
     * 症状：一弹键盘整页被从外面按键盘高度压掉，页面下方留出一大片空白（用户 2026-10-02 报
     * 「备注会抬出一大片空白」）；键盘避让必须下沉到检查页自己的滚动内容里。
     */
    @Test
    fun inspectionOverlayDoesNotSwallowKeyboardHeight() {
        assertTrue(
            "检查页覆盖层不得使用 WindowInsets.safeDrawing（= systemBars ∪ cutout ∪ **ime**）：" +
                "它会把键盘高度算进整页内边距，键盘一弹整页被顶掉、下方留一大片空白",
            !overlayBlock.hasSnippet("WindowInsets.safeDrawing"),
        )
        assertTrue(
            "键盘避让必须落在检查页的滚动内容里（InspectionPage 根 Column 的 imePadding）," +
                "否则备注输入框会被键盘挡住",
            inspectionPage.hasSnippet("imePadding()"),
        )
    }

    @Test
    fun liveVideoSurfaceIsHiddenOnceFrozenPairIsReady() {
        assertTrue(
            "冻结帧就绪（inspectionPair != null）时必须不再画活视频表面：" +
                "两者画幅不同，冻结帧没盖到的地方会露出活画面（左侧那格里看到目标路画面）",
            compareScreen.hasSnippet("!(isInspectionTarget && inspectionPair != null)"),
        )
    }
}
