package com.paneplay.ui.theme

import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 顶栏玻璃（第五处位置）与「编辑工具栏」的接线门。
 *
 * 这两条都挡着「编译过、跑起来没效果」那一态：
 * - 顶栏玻璃要三件事同时成立才有画面 —— 内容挂录制层、页面读 `LocalTopBarInset` 让位、
 *   柱体真的画 `glassSurface`。少任一条都是「选了口径但顶栏照旧不透明」。
 * - 「编辑工具栏」在 2026-10-08 那次改目的地时被删成「只置 flag、不渲染」，
 *   编译器管不到（`if (flag)` 不写也合法），只能靠源码门钉住。
 */
class TopBarGlassWiringTest {
    private val src = File("src/main/java/com/paneplay")

    private val home = File(src, "feature/home/HomeScreen.kt").readText()
    private val library = File(src, "feature/home/VideoLibraryTab.kt").readText()
    private val player = File(src, "feature/player/PlayerScreen.kt").readText()
    private val host = File(src, "MainActivity.kt").readText()
    private val settings = File(src, "ui/theme/SettingsDialog.kt").readText()
    private val tuning = File(src, "ui/glass/TopBarGlassTuning.kt").readText()
    private val shared = File(src, "ui/glass/PageTopBarBand.kt").readText()

    /**
     * 顶栏模糊必须强到能把滚到带子下的文字糊掉。
     *
     * 挡的是「模糊半径太小、文字仍清晰可读」那一态。下限取 6dp：2026-12-11 用户真机实测
     * 8dp 已能把滚过带子的文字糊掉，故不再按更保守的 12dp 设卡。
     * 顶栏 64dp，库建议 blur < 30dp（再大滚动拖影明显），故上限定 30dp。
     */
    @Test
    fun theTopBarBlurIsStrongEnoughToFrostText() {
        val match = Regex("val blurDp: Float = ([0-9.]+)f").find(tuning)
        assertNotNull("找不到 `blurDp` 默认值（顶栏玻璃模糊半径）", match)
        val blur = match!!.groupValues[1].toFloat()
        assertTrue(
            "顶栏模糊半径 = $blur dp，太小；须 ≥ 6dp 才能把滚到带子下的文字明显糊掉。",
            blur >= 6f,
        )
        assertTrue("顶栏 blur 不得超过 30dp（库约定：再大滚动时边缘拖出残影），实为 $blur dp", blur <= 30f)
    }

    /**
     * 通栏带子与视频库那条同构：玻璃铺满、**不叠任何遮盖层、不做上探**。
     *
     * 历次补丁的副作用都已真机确认：Decal 采样与上探会透字，实色遮盖会出「缝」，
     * 渐变遮盖在 `surfaceAlpha=0`（全部会话静止在顶部）时仍会画出一条白边 → 泛白。
     */
    @Test
    fun thePageTopBarBandKeepsNoExtraCoverLayer() {
        val code = stripComments(shared)
        // 玻璃自身的底边软边渐变（TopBarGlassLayer 里）是正当用法，这里禁的是**额外叠的遮盖层**：
        // 历次补丁分别用 5dp / 8dp 渐变条盖在最上面，surfaceAlpha=0 时仍会画出白边 → 泛白。
        assertTrue(
            "通栏带子不得再叠一条渐变遮盖（surfaceAlpha=0 时会画出白边）",
            !code.hasSnippet("copy(alpha = 0.72f)") && !code.hasSnippet("height(5.dp)"),
        )
        assertTrue(
            "通栏带子不得向上多画（采样坐标会整体偏移 → 透字）",
            !code.hasSnippet("TopBarTopBleed"),
        )
        assertTrue(
            "不要改回 TileMode.Decal（边缘淡出会透字）",
            !code.hasSnippet("TileMode.Decal"),
        )
    }

    @Test
    fun theHomeTopBarSamplesTheContentUnderIt() {
        val code = stripComments(home)
        assertTrue(
            "内容要挂录制层，否则玻璃条没有可采样的来源",
            code.hasSnippet("topBarGlassRecorder(barGlassMode, topBarBackdrop)"),
        )
        assertTrue(
            "顶栏柱体要真的画玻璃（默认档保持不透明外壳）",
            // 2026-11-16 起 spec 不再来自档位常量（`topBarGlassMode.topBarSpec`），
            // 而是来自运行时四参数（真机可调，见 `TopBarGlassTuning`）。
            code.hasSnippet("TopBarGlassLayer(") &&
                shared.hasSnippet("Modifier.glassSurface(") &&
                shared.hasSnippet("spec = tuning.spec,"),
        )
        assertTrue(
            "页面顶部要让出页头高度，否则内容永远在玻璃条下面、看不出模糊",
            // 2026-11-15 起页头是**无条件**的一条带子（三种形态共用它），故不再按 `showTabTopBar` 分叉；
            // 设置也不再是「盖在首页之上的另一页」，走的是自己的整窗目的地，不需要这条条件。
            // 2026-11-23 起列表让位冻结为 TopBarGlassHeight（用户选 A）：从全屏播放返回时状态栏 inset
            // 会动画重算（104dp→64dp），跟着走会让列表先下移再回弹，故固定 64dp。
            code.hasSnippet("LocalTopBarInset provides (TopBarGlassHeight + statusBarInset)"),
        )
        assertTrue(
            "让位走 contentPadding.top（不是容器外层 padding：那会把滚动区在半空截断）",
            stripComments(library).hasSnippet("top = 8.dp + topInset"),
        )
    }

    /**
     * 「乙 滚动感知 + 无分隔线」（用户 2026-11-12 拍板）：静止在顶部时页头没有带子，
     * 内容滚到它下面才淡入，且**不画分隔线**（B 方案）。
     *
     * 挡的是「页头永远带着一条带子」那一态：顶栏背后如果始终是纯底色，那条带子就只是
     * 一条多余的横条（用户原话「顶栏的 ui 问题很大」）。
     */

    /**
     * 页头自己不许刷不透明底色。
     *
     * 挡的是 2026-11-13 那一版：玻璃底板、录制层、滚动淡入全都接好了，但 `HomeTabTopBar`
     * 走的 M3 `TopAppBar` 默认刷 `surface`，把整层玻璃盖住 —— 真机录屏里顶栏带 112 帧
     * 恒为纯背景色 `(246,247,253)`，用户看到的结论就是「顶栏没有模糊」。
     */
    @Test
    fun theOverlaidTopBarPaintsNoOpaqueSurfaceOfItsOwn() {
        val home = this.home
        assertTrue(
            "叠在内容上的页头必须传透明容器色",
            home.hasSnippet("containerColor = Color.Transparent,"),
        )
        assertTrue(
            "`HomeTopBar` 得留出容器色形参（否则没法透出下面的玻璃）",
            home.hasSnippet("containerColor: Color = TopAppBarDefaults.topAppBarColors().containerColor,"),
        )
    }

    /**
     * 页头玻璃**不画投影**，模态条**不刷底色**。
     *
     * 挡的是 2026-11-13 真机那两句：「怎么不是无页头分隔线」——投影在通栏页头下沿形成一条硬边；
     * 「视频库选中态切换会闪一下」——选择态的模态条是一层不透明 Box + 不透明 `TopAppBar`，
     * 进出选择态等于把页头材质从玻璃切成实色再切回来。
     */
    @Test
    fun theTopBarGlassHasNoEdgeAndNoOpaqueModalSheet() {
        val home = this.home
        assertTrue(
            "通栏页头必须传 `drawShadow = false`（否则下沿那道硬边就是分隔线）",
            shared.hasSnippet("drawShadow = false,"),
        )
        assertTrue(
            "模态顶栏那层不许再刷 `.background(MaterialTheme.colorScheme.background)`",
            !home.hasSnippet(
                """                .fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.background),"""
            ),
        )
        assertTrue(
            "模态期间的玻璃带必须常显（带子显隐 = 滚离顶部 或 模态）",
            home.hasSnippet("bandScrolled || topBarMode != HomeTopBarMode.NORMAL"),
        )
    }

    @Test
    fun theTopBarFadesInOnScrollWithoutADivider() {
        val code = stripComments(home)
        assertTrue("滚动信号要在外壳一处收（不给四个 tab 各加一次上报）", code.hasSnippet(".nestedScroll(topBarScrollConnection)"))
        assertTrue(
            "视频库用实测 canScrollBackward（滚离顶部）驱动带子、其它 tab 仍按像素累计；静止透明、滚离才淡入；" +
                "关闭模糊（默认档）时带子常显不透明，历史播放(RECENT)用默认档不采样玻璃",
            code.hasSnippet("if (!barGlassMode.isGlass)") &&
                code.hasSnippet("} else if (bandScrolled || topBarMode != HomeTopBarMode.NORMAL) {") &&
                code.hasSnippet("val bandScrolled = if (tab == HomeTab.VIDEOS)") &&
                code.hasSnippet("tabScrolledFromTop[tab] ?: false") &&
                code.hasSnippet("topBarScrollPx > 8f"),
        )
        assertTrue(
            "透明度挂在页头外壳上（2026-11-16 起与离屏层同一个 graphicsLayer 块）",
            code.hasSnippet("surfaceAlpha = topBarSurfaceAlpha") && shared.hasSnippet("alpha = surfaceAlpha"),
        )
        // 只查页头这一支：其它地方的列表分隔线与此无关（不切片会误伤整页）
        val barBody = code.substringAfter("private fun HomeTopBar(").substringBefore("private fun ")
        assertFalse("B 方案不加分隔线：页头里不许出现 Divider / HorizontalDivider", barBody.hasSnippet("Divider"))
    }

    /**
     * 设置页自带标题栏，页头不能再叠一层（用户 2026-11-12「顶栏的ui问题很大」的直接成因）。
     *
     * 2026-11-15 起判据更强：设置是一个**整窗目的地**（`HomeDestination.SETTINGS`），它的分支里
     * 不许出现页头带子与让位；全文件只允许**一条** `HomeTopBar` 外壳、且只画在 tab 分支里。
     */
    @Test
    fun theSettingsPageDoesNotGetASecondTopBar() {
        val code = stripComments(home)
        val settingsBranch = code.substringAfter("HomeDestination.SETTINGS -> Surface(")
            .substringBefore("else -> {")
        assertTrue(
            "设置整窗页的顶栏由设置页自己画，首页页头**不许**再叠进来",
            settingsBranch.isNotEmpty() &&
                !settingsBranch.hasSnippet("TopBarGlassHeight") &&
                !settingsBranch.hasSnippet("HomeTopBar("),
        )
        assertTrue(
            "页头外壳全文件只有一处声明 + 两处调用（tab 分支一条、全部会话页带子槽一条）：" +
                "再多就是又叠了一层",
            Regex("HomeTopBar\\(").findAll(code).count() == 3,
        )
    }

    /**
     * 底栏被整窗页盖住时**不再预留高度**：占位槽与两处 bottomInset 必须一起收。
     *
     * 只收一处会让内容在推进/退出时跳一行；一处都不收就是用户报的「设置子页底部还有空白」。
     */
    @Test
    fun theDockStopsReservingItsHeightWhenHidden() {
        val code = stripComments(home)
        assertTrue("占位槽跟着 dockBlocked 收", code.hasSnippet("if (!floatingBar && !dockBlocked) {"))
        assertTrue(
            "两处 bottomInset 也跟同一次判定",
            code.hasSnippet("val contentBottomInset = if (dockBlocked) 0.dp") &&
                code.hasSnippet("val pageBottomInset = if (dockBlocked) 0.dp"),
        )
    }

    /**
     * 顶部固定块（授权横幅 / 隐藏目录读数）是**覆盖层**：列表占满整页、从它和玻璃顶栏底下穿过。
     *
     * 2026-11-16 改版前是「横幅把列表顶下去」—— 列表首行永远滚不到玻璃带下方，
     * 顶栏采样到一片底色，看起来就是「模糊没生效」（用户原话）。
     * 改版后首行的让位走 `contentPadding.top`，横幅高度取实测值并入同一次让位，
     * 任何一档漏传 `topInset = contentTopInset` 就是双重让位 / 又把列表顶下去。
     */
    @Test
    fun aFixedHeaderReservesTheInsetOnlyOnce() {
        val lib = stripComments(library)
        assertTrue(
            "横幅高度并入同一次让位：contentTopInset = 顶栏 inset + 横幅实测高（不在场就 0）",
            lib.hasSnippet("val contentTopInset = LocalTopBarInset.current +") &&
                lib.hasSnippet("if (hasTopBanner) bannerHeightPx.toDp() else 0.dp"),
        )
        assertEquals(
            "列表、文件夹总览、树形三档必须吃同一份 contentTopInset（少一处就是双重让位）",
            3,
            Regex("topInset = contentTopInset,").findAll(lib).count(),
        )
        assertTrue(
            // 2026-11-17：「查到 N 个隐藏视频」那条读数已删（用户要求），提示条只剩「部分授权」一条。
            "横幅只在有内容时组合（没内容就不占高）",
            lib.hasSnippet("if (state.partialAccess) {"),
        )
        assertFalse(
            "隐藏项读数行已删：再出现它就是把用户要求去掉的提示条又加回来",
            lib.hasSnippet("HiddenIndexStatusLine") || lib.hasSnippet("个隐藏视频"),
        )
        assertTrue(
            "历史页的让位由会话横条自己负责，列表传 0.dp",
            stripComments(home).hasSnippet("libraryContentPadding(bottomInset, topInset = 0.dp)"),
        )
    }

    @Test
    fun thePlayerTopBarDoesNotSampleAtAll() {
        val code = stripComments(player)
        // 2026-11-17 用户定：播放界面不要顶栏模糊效果。控件直接压在画面上（靠整屏遮罩保可读），
        // 故播放页**不得**再建采样层、也不得再画玻璃。
        assertFalse(
            "播放页顶栏不得再采样画面（用户已定：播放界面不用顶栏模糊）",
            code.hasSnippet("rememberTopBarBackdrop(") || code.hasSnippet("topBarGlassRecorder("),
        )
        assertFalse(
            "播放页顶栏不得再画玻璃",
            code.hasSnippet("glassSurface("),
        )
        assertFalse(
            "播放页也不该再接收顶栏玻璃档位形参（留着就是给回退留门）",
            code.hasSnippet("topBarGlassMode"),
        )
    }

    /**
     * 顶栏是**独立开关**（用户 2026-11-12 拍板）：不在「按位置覆盖」的四处里，
     * 开关关掉时不玻璃、打开时跟随总档或单独指定。
     */
    @Test
    fun theTopBarHasItsOwnSwitch() {
        val code = stripComments(settings)
        assertTrue("外观里有「顶栏模糊」开关", code.hasSnippet("title = \"顶栏模糊\""))
        assertFalse(
            "顶栏不再有档位下拉（2026-11-15 收敛成一个布尔开关）",
            code.hasSnippet("title = \"顶栏档位\""),
        )
        assertFalse(
            "顶栏不再有边界下拉（软边跟着开关一起开）",
            code.hasSnippet("title = \"顶栏边界\""),
        )
        val h = stripComments(host)
        assertTrue(
            "只有一个落盘键，且默认关",
            h.hasSnippet("TOP_BAR_BLUR_KEY") && h.hasSnippet("private var topBarBlur by mutableStateOf(false)"),
        )
        assertTrue(
            "开 = 毛玻璃档（8dp 模糊 + 软边），关 = 默认档（不模糊、不透明的底板）",
            h.hasSnippet("if (topBarBlur) ToolbarGlassMode.FROSTED else ToolbarGlassMode.DEFAULT"),
        )
        assertTrue(
            "老存档一次性迁移：旧档位不是默认档就算开过",
            h.hasSnippet("migrateTopBarBlur("),
        )
        assertFalse("改总档不再顺手改顶栏（顶栏已退出总档）", h.hasSnippet("topBarGlassMode = level.toToolbarGlassMode()"))
    }

    @Test
    fun theToolbarEditorIsActuallyRendered() {
        val code = stripComments(host)
        assertTrue(
            "「编辑工具栏」被点开时必须有渲染点（2026-10-08 的回归：只置 flag、不渲染）",
            code.hasSnippet("if (toolbarEditorOpen) {") &&
                code.hasSnippet("com.paneplay.feature.compare.ToolbarEditorDialog("),
        )
        assertFalse(
            "不许把它改回「只置 flag」：`toolbarEditorOpen = true` 必须有配对的 `if (toolbarEditorOpen)`",
            code.hasSnippet("onOpenToolbarEditor = { toolbarEditorOpen = true }") &&
                !code.hasSnippet("if (toolbarEditorOpen) {"),
        )
    }

    /**
     * 顶栏软边必须真的画出来。
     *
     * 挡的是「模糊开了、但底板下沿硬切一条线」那一态：`glassSurface` 自己不会渐隐，
     * 全靠这一层 `DstIn` 竖向渐变把下沿吃掉。三档（软边/白纱/无边界）2026-11-15 已随
     * 「顶栏模糊」单开关一并撤除，只剩这一条无条件挂着的软边。
     */
    @Test
    fun theTopBarSoftEdgeIsAlwaysOn() {
        val code = stripComments(shared)
        assertTrue(
            "软边要用 DstIn 竖向渐变把底板下沿吃掉",
            // 渐隐比例 2026-11-16 起是四参数之一（真机可调），不再是常量。
            code.hasSnippet("BlendMode.DstIn") && code.hasSnippet("tuning.fadeFraction"),
        )
        assertTrue(
            "渐变要离屏合成（`graphicsLayer` 里设 Offscreen），否则 DstIn 会吃到底下的页面",
            code.hasSnippet("compositingStrategy = CompositingStrategy.Offscreen"),
        )
        assertTrue(
            "底板用主题底色（关掉模糊时它就是那条不透明的带子）",
            code.hasSnippet("surfaceColor = MaterialTheme.colorScheme.background"),
        )
        assertFalse("边界三档已撤，别再分叉", code.hasSnippet("TopBarEdgeStyle"))
    }

    /**
     * 顶栏玻璃的九个数必须真的来自运行时状态，且能一路走到画笔上。
     *
     * 挡的是三类：①面板能拖、但绘制还读旧常量（等于拖了没用）；②只有一部分键落盘（重启后
     * 其余维度回默认，等于每次从零开始对）；③面板没接到宿主（`onChange` 丢了，拖动无反应）。
     * 2026-11-16 的来由：观感差距只能真机拖出来，改代码重装对不出来；
     * 四维不够看（主流实现的参数集在 8~9 维），故补齐亮度/对比/折射带宽/折射强度/内高光/内暗边。
     */
    @Test
    fun theTopBarGlassNumbersComeFromTheTuningState() {
        val code = stripComments(home)
        val glass = stripComments(shared)
        assertTrue(
            "底板参数必须来自运行时四参数",
            glass.hasSnippet("spec = tuning.spec,"),
        )
        assertTrue(
            "饱和度也要跟着走（否则一直是 vibrancy 的提饱和）",
            glass.hasSnippet("saturation = tuning.saturation,"),
        )
        assertFalse(
            "别再读档位常量里的 spec：面板拖了不会生效",
            glass.hasSnippet("topBarGlassMode.topBarSpec"),
        )
        assertTrue(
            "亮度/对比也要跟着走：三个一起走库的 colorControls，缺一个就退回 vibrancy 的提饱和",
            glass.hasSnippet("brightness = tuning.brightness,") &&
                glass.hasSnippet("contrast = tuning.contrast,"),
        )
        assertTrue(
            "折射强度单独传（GlassSpec.amount 是 band×2 的库约定，顶栏要能只调强度）",
            glass.hasSnippet("lensAmount = tuning.lensAmountDp.dp,"),
        )
        assertTrue(
            "内高光与内暗边走 drawBackdrop 的具名参数：直边顶栏只有这两条线能读成玻璃",
            glass.hasSnippet("rimAlpha = tuning.rimAlpha,") &&
                glass.hasSnippet("innerShadowAlpha = tuning.innerShadowAlpha,"),
        )
        val sheet = File(src, "feature/home/TopBarGlassTuningSheet.kt").readText()
        for (label in listOf(
            "模糊半径",
            "白纱",
            "底边渐隐",
            "模糊后亮度",
            "模糊后对比",
            "模糊后饱和度",
            "折射带宽",
            "折射强度",
            "内高光",
            "内暗边",
        )) {
            assertTrue("面板里要有「$label」这一行", sheet.hasSnippet("label = \"$label\""))
        }
        assertTrue(
            "临时入口：长按页头标题呼出面板（不占设置页、定稿后删）",
            code.hasSnippet("onLongPress = { tuningSheetOpen = true }"),
        )
        val h = stripComments(host)
        for (key in listOf(
            "TOP_BAR_TUNING_BLUR_KEY",
            "TOP_BAR_TUNING_VEIL_KEY",
            "TOP_BAR_TUNING_BRIGHTNESS_KEY",
            "TOP_BAR_TUNING_CONTRAST_KEY",
            "TOP_BAR_TUNING_SATURATION_KEY",
            "TOP_BAR_TUNING_LENS_BAND_KEY",
            "TOP_BAR_TUNING_LENS_AMOUNT_KEY",
            "TOP_BAR_TUNING_RIM_KEY",
            "TOP_BAR_TUNING_INNER_SHADOW_KEY",
            "TOP_BAR_TUNING_FADE_KEY",
        )) {
            assertTrue("九个参数各自落盘，缺 $key 重启就回默认", h.hasSnippet("const val $key"))
        }
        assertTrue(
            "拖动 → 状态 + 持久化走同一个函数",
            h.hasSnippet("internal fun persistTopBarTuning("),
        )
        assertTrue(
            "面板要接到宿主（丢了 onChange，拖动就没反应）",
            h.hasSnippet("onTopBarTuningChange = ::persistTopBarTuning,"),
        )
    }

    /**
     * 玻璃要一直铺到屏幕顶：状态栏上下不许再有一条「玻璃 / 底色」的交界。
     *
     * 挡的是 2026-11-15 那一版：带子画在 `padding(insets)` 之内、又被 `clipToBounds()` 裁住，
     * 于是模糊只存在于状态栏以下，状态栏那一带是不透明底色 —— 用户看到的「顶栏上面那条分割线」
     * （截图实测 Δ−16.8 / y≈152）。参数调不掉它（模糊、白纱、渐隐都只作用在带子内部），
     * 只有整页画到窗口顶才行；同一处改动还把设置栈从「内容盒」放回整窗。
     */
    @Test
    fun theGlassBandReachesTheTopOfTheScreen() {
        val code = stripComments(home)
        assertTrue(
            "外层只让底边，状态栏那一截留给页头",
            code.hasSnippet(".padding(bottom = insets.calculateBottomPadding())"),
        )
        assertFalse(
            "别再让整份 insets：玻璃会被裁在状态栏以下、留下那条上线",
            code.hasSnippet(".padding(insets)"),
        )
        assertTrue(
            "带子高度 = 状态栏 + 64dp（玻璃铺满整条）",
            code.hasSnippet(".height(TopBarGlassHeight + statusBarInset)"),
        )
        assertTrue(
            "TopAppBar 用 padding 让出状态栏那一截（否则标题压到状态栏上）",
            code.hasSnippet("modifier = Modifier.padding(top = statusBarInset),"),
        )
        // 2026-11-17 起设置页也走同一条带子（用户报「设置子页顶栏模糊效果没有」），
        // 于是它的 TopAppBar 也**必须**归零窗口 inset —— 状态栏那一截由带子的
        // `padding(top = statusBarInset)` 让，两处都让就是双份留白。
        assertTrue(
            "设置页的 TopAppBar 也要归零窗口 inset（inset 由带子给）",
            stripComments(settings).hasSnippet("windowInsets = WindowInsets(0, 0, 0, 0),"),
        )
        assertTrue(
            "设置页要自己读状态栏高（它在 pager 的 page content 里，拿不到首页那一份）",
            stripComments(settings)
                .hasSnippet("val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()"),
        )
    }

    /**
     * 软边必须乘在**玻璃自己**的像素上。
     *
     * 挡的是 2026-11-15 那一版：`glassSurface(...).then(graphicsLayer{Offscreen}.drawWithContent{ drawContent(); drawRect(渐变, DstIn) })`
     * —— 修饰符链里外层先画，离屏缓冲里只有 `drawWithContent` 自己那个矩形，`drawContent()` 里没有玻璃，
     * 于是 `DstIn` 乘的是一张空图：渐变从未生效（用户「下分割线怎么调都在」），滑块拖了也没反应。
     * 现在玻璃是外层 Box 的**子节点**，离屏层里先画出玻璃再相乘。
     */
    @Test
    fun theSoftEdgeMasksTheGlassItself() {
        val code = stripComments(shared)
        assertEquals(
            "离屏层只该有一处，且必须与软边遮罩同一个修饰符链",
            1,
            Regex("compositingStrategy = CompositingStrategy\\.Offscreen").findAll(code).count(),
        )
        assertTrue(
            "离屏层与 alpha 挂在**外层** Box 上",
            Regex(
                "graphicsLayer \\{\\s*alpha = surfaceAlpha\\s*" +
                    "compositingStrategy = CompositingStrategy\\.Offscreen",
            ).containsMatchIn(code),
        )
        val maskAt = code.indexOf("BlendMode.DstIn")
        val glassAt = code.indexOf("Modifier.glassSurface(")
        assertTrue("软边与玻璃都得在（否则这条门自己失效了）", maskAt > 0 && glassAt > 0)
        assertTrue(
            "玻璃必须在遮罩**之后**才出现（= 挂在外层 Box 里当子节点），否则 DstIn 又乘空图",
            glassAt > maskAt,
        )
        assertFalse(
            "别再把遮罩链回玻璃自己身上（`).then(` 后面紧跟 Offscreen 就是这个错）",
            Regex("drawShadow = false,\\s*\\)\\.then\\(\\s*Modifier\\s*\\.graphicsLayer").containsMatchIn(code),
        )
    }

    /**
     * 页头四处内容同一台钟 + 标题换内容时横移要看得出来。
     *
     * 挡的是 2026-11-16 那一版：退出键 0ms 瞬时插入（48dp 一出现就把标题推右一截）、
     * 标题 180ms + 1/16 屏宽（≈24dp，读不出方向）、动作组 180ms 只淡、底板 120ms ——
     * 同一条带子上四套时间轴，用户读成「不丝滑」。
     */
    @Test
    fun theTopBarContentSharesOneClock() {
        val code = stripComments(home)
        assertTrue(
            "页头共用时长必须是一个常量（多处各写一个数就会重新分叉）",
            code.hasSnippet("private const val TopBarContentFadeMs = 180"),
        )
        assertTrue(
            "底板淡入也用同一个数",
            code.hasSnippet("animationSpec = tween(TopBarContentFadeMs),"),
        )
        assertTrue(
            "退出键自己展开/收起，且用同一个数",
            code.hasSnippet("expandHorizontally(tween(TopBarContentFadeMs))") &&
                code.hasSnippet("shrinkHorizontally(tween(TopBarContentFadeMs))") &&
                code.hasSnippet("SelectionExitButton("),
        )
        assertTrue(
            "标题横移 1/6 屏宽（1/16 只有 ~24dp，看不出方向）",
            code.hasSnippet("slideInHorizontally(slide) { it / 6 }") &&
                code.hasSnippet("slideOutHorizontally(slide) { -it / 6 }"),
        )
    }

    /**
     * 面板：预设可切换 + 不许有暗压。
     *
     * 2026-11-16 用户要求「去网上找几套主流毛玻璃参数做成可切换方案」并「不要有暗压」——
     * 暗压会让对比的是假的：面板存在的意义就是看清背后顶栏的真实观感。
     */

    /**
     * 整窗页（「全部会话」）也必须是一条真玻璃带子。
     *
     * 用户 2026-11-16：「全部会话页和设置二级页顶栏没有模糊」。根因是那两页各自用一条 M3
     * `TopAppBar` 并且不在采样层之上 —— 没有东西被糊住，看起来就是「没有模糊」。
     * 用户 2026-11-23 确认：全部会话独立页顶栏需要模糊（它前一层的历史播放页不需要）。
     * 这里锁两件事：页面内容挂了采样层（`topBarGlassRecorder`）、页头换成了共用带子。
     */
    @Test
    fun theFullWindowPagesPaintTheirBandOnRealGlass() {
        val home = stripComments(File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText())
        assertTrue(
            "「全部会话」页内容必须挂采样层、带子接真玻璃 backdrop（否则采样到空白＝看起来没模糊）",
            Regex("SessionListSheet[\\s\\S]*?rememberTopBarBackdrop\\(").containsMatchIn(home) &&
                Regex("SessionListSheet[\\s\\S]*?topBarGlassRecorder\\(").containsMatchIn(home) &&
                Regex("SessionListSheet[\\s\\S]*?backdrop = bandBackdrop").containsMatchIn(home),
        )
        assertTrue(
            "页头必须走共用带子，而不是再自己拼一条 TopAppBar",
            home.hasSnippet("PageTopBarBand(") && home.hasSnippet("modifier = barModifier,"),
        )
        val settingsCode = stripComments(settings)
        assertTrue(
            "设置首页与设置二级页也要走同一条带子（用户报「设置子页顶栏模糊效果没有」）",
            settingsCode.hasSnippet("PageTopBarBand(") && settingsCode.hasSnippet("modifier = barModifier,"),
        )
        assertTrue(
            "设置页的采样层要挂在内容上，否则带子采样到空白",
            settingsCode.hasSnippet(".topBarGlassRecorder(topBarGlassMode, bandBackdrop),"),
        )
        assertTrue(
            "两层的 SettingsLayer 都要把宿主下发的档位与九维传下去（漏一层就有一页不糊）",
            Regex("topBarGlassMode = topBarGlassMode,\\s*\\n\\s*topBarTuning = topBarTuning,")
                .findAll(settingsCode).count() == 2,
        )
        assertTrue(
            "带子要用宿主读到的状态栏高，页头内容才不会掉到状态栏下面",
            home.hasSnippet("val hostStatusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()"),
        )
        val band = stripComments(File("src/main/java/com/paneplay/ui/glass/PageTopBarBand.kt").readText())
        assertTrue(
            "遮罩与玻璃必须分层（离屏层里没有玻璃时 DstIn 乘的是空图）",
            band.hasSnippet("compositingStrategy = CompositingStrategy.Offscreen") &&
                band.indexOf("blendMode") < band.indexOf("Modifier.glassSurface("),
        )
        assertTrue(
            "模糊关闭时必须回落不透明底色，不许半透明",
            band.hasSnippet("Modifier.background(MaterialTheme.colorScheme.background)"),
        )
    }

    @Test
    fun theTuningPanelOffersPresetsAndNoDim() {
        val presets = stripComments(tuning)
        for (label in listOf("iOS 常规", "iOS 通透", "Acrylic", "macOS", "CSS 常用")) {
            assertTrue("预设里要有「$label」", presets.hasSnippet("\"$label\""))
        }
        assertTrue(
            "预设必须能被一键套用（否则只是注释里的清单）",
            presets.hasSnippet("val Presets: List<TopBarGlassPreset>"),
        )
        val sheet = stripComments(File("src/main/java/com/paneplay/feature/home/TopBarGlassTuningSheet.kt").readText())
        assertTrue(
            "面板要列出预设并接上 onChange",
            sheet.hasSnippet("TopBarGlassTuning.Presets.forEach") &&
                sheet.hasSnippet("onChange(preset.tuning)") &&
                sheet.hasSnippet("FilterChip("),
        )
        assertTrue(
            "调参面板必须走 BottomPanel 的「贴底 + 不压暗」档（居中会盖住被调的顶栏）",
            sheet.hasSnippet("BottomPanel(") &&
                sheet.hasSnippet("dim = 0f") &&
                sheet.hasSnippet("bottomAligned = true"),
        )
        assertTrue(
            "面板上沿必须停在顶栏带之下，不许只按屏高比例算",
            sheet.hasSnippet("screenHeight - TopBarGlassHeight - statusBarInset - 16.dp"),
        )
        val panel = stripComments(File("src/main/java/com/paneplay/ui/glass/BottomPanel.kt").readText())
        assertTrue(
            "「不压暗」的实现留在 BottomPanel（clearFlags + setDimAmount(0f)），别在面板里各抄一份",
            panel.hasSnippet("clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)") &&
                panel.hasSnippet("setDimAmount(0f)"),
        )
    }
}
