package com.paneplay.feature.home


import com.paneplay.functionBody
import com.paneplay.stripComments
import com.paneplay.ui.theme.destinationSwitchDurationMs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet


/**
 * 底栏、胶囊、悬浮档与提示条：档位驱动、预留、抬升、换场、胶囊拖动。
 *
 * 判据与原 `HomeShellWiringTest` 完全一致（拆分说明见 `docs/plans/2026-12-01-test-gate-inventory.md`）。
 */
class HomeShellWiringBarTest : HomeShellWiringSupport() {
    @Test
    fun bottomBarGlassIsStyleDrivenAndOnlyInTheGlassTiers() {
        assertTrue(
            "外壳必须把**档位**翻译给录制层（写死 true 会让默认档也每帧录整个内容区）：" +
                "实测缺 `barGlassRecorder(bottomBarStyle, barBackdrop)`",
            home.hasSnippet("barGlassRecorder(bottomBarStyle, barBackdrop)"),
        )
        assertTrue(
            "采样源必须按档位建（默认档返回 null = 不录）：实测缺 `rememberBarBackdrop(bottomBarStyle)`",
            home.hasSnippet("rememberBarBackdrop(bottomBarStyle)"),
        )
        assertTrue(
            "两档底栏不得同时组合（默认档把胶囊也画出来就是两条底栏叠在一起）",
            // 停靠档底栏只有**根层一处**（`!floatingBar` 分支），与胶囊档互斥
            home.hasSnippet("if (!floatingBar) {") &&
                home.hasSnippet("Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())") &&
                home.hasSnippet("if (floatingBar && barBackdrop != null)"),
        )
    }

    @Test
    fun floatingTierReservesSpaceForTheOverlayBar() {
        assertTrue(
            "悬浮底栏不占布局位，内容必须补出它遮住的那一段（缺了最后一行永远点不到）：" +
                "实测 `FloatingBarReserve` 出现 " +
                Regex("FloatingBarReserve").findAll(home).count() + " 处",
            home.hasSnippet("val contentBottomInset = if (dockBlocked) 0.dp else if (floatingBar) FloatingBarReserve else 0.dp"),
        )
        assertTrue(
            "留白高度必须由**胶囊高度**算出（写死数字会在胶囊改高后错位）；" +
                "定义已移到共用件 ui/glass/GlassBar.kt（设置页也要用同一份）",
            File("src/main/java/com/paneplay/ui/glass/GlassBar.kt").readText()
                .hasSnippet("internal val FloatingBarReserve: Dp = CapsuleBarHeight + 32.dp"),
        )
        assertTrue(
            "两个 tab 都要拿到预留（漏一个，那个 tab 的最后一项就被底栏盖住点不到）",
            home.hasSnippet("bottomInset = contentBottomInset"),
        )
        assertFalse(
            "预留**不得**加在容器外层 padding 上：那样滚动区在半空被截断，底栏底下只剩页面背景，" +
                "玻璃看着就是不透明浅色板（真机报障「胶囊底栏/选择栏透不出下层内容」）。本条防的就是这个回退。",
            stripComments(home).hasSnippet("padding(bottom = FloatingBarReserve)"),
        )
        assertTrue(
            "视频库的两类滚动容器都要把预留加进 contentPadding（不是容器外层）：" +
                "实测缺 `libraryContentPadding(bottomInset)`",
            library.hasSnippet("libraryContentPadding(bottomInset)"),
        )
        assertTrue(
            "历史页的播放记录列表也要拿到预留（它同样从底栏底下穿过去，且左右间距与收藏页同源）；" +
                "会话列表现在住在弹层里（弹层盖住底栏，不需要预留）",
            home.hasSnippet("val pagePadding = libraryContentPadding(bottomInset, topInset = 0.dp)") &&
                home.hasSnippet("contentPadding = pagePadding,"),
        )
    }

    /**
     * 选择栏：**取代**底栏、且与底栏**共用同一档位**。
     *
     * 两条都是编译管不住的：把选择栏改成叠在底栏上面（两套底栏同框）、或给它单独读一个档位，
     * 代码都编译得过、行为门也只看得见「选择栏出现了」。
     */
    @Test
    fun selectionDockReplacesTheBottomBarAndSharesItsStyle() {
        // 两个档位两种做法（2026-11-15）：
        // - MD3 停靠档：`NavigationBar` 与胶囊 `Surface` 是两种外壳，按 `if (selecting)` 直接换；
        // - 胶囊档：外壳 `GlassCapsuleBar` 常驻，里面那行用 `AnimatedContent` 换（`SelectionDockContent`），
        //   外壳不再销毁重建 → 投影与材质不参与动画。
        assertEquals(
            "MD3 停靠档靠 if (selecting) 换外壳，选择栏只应出现这一处",
            1,
            Regex("SelectionDock\\(").findAll(home).count(),
        )
        assertEquals(
            "胶囊档的选择态内容必须画在同一个 `GlassCapsuleBar` 里（不是第二个外壳）",
            1,
            Regex("SelectionDockContent\\(").findAll(home).count(),
        )
        assertEquals(
            "胶囊档换内容走 `targetState = selecting`",
            1,
            Regex("targetState = selecting,").findAll(home).count(),
        )
        assertEquals(
            "MD3 档仍按 `if (selecting)` 直接换（不许交叉淡化：交叠两个外壳会让投影从 0 涨上来）",
            1,
            Regex("if \\(selecting\\) \\{").findAll(home).count(),
        )
        assertTrue(
            "选择栏与底栏必须共用同一个档位（两处档位不同，切进/切出会看到两种材质闪一下）",
            home.split("style = bottomBarStyle,").size - 1 >= 2,
        )
    }

    /**
     * 底栏「换内容」（tab 行 ↔ 选择行）必须**串行**：旧内容退完，新内容才进。
     *
     * 挡的是 2026-11-16 用户报的「选择态底栏出现的视频标题会闪一下」：进出同时跑时，
     * 四个 tab 标签与视频 chip 挤在同一个 64dp 里同时在场、还各自反向移 4dp —— 画面就是叠字抖一下。
     * 串行之后任何时刻只有一行字，代价只是总时长从 180ms 变成 160ms。
     */
    @Test
    fun theBottomBarSwapsItsContentOneAfterTheOther() {
        val code = stripComments(home)
        val motionCode = stripComments(File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText())
        assertTrue(
            "两段各 80ms，且只在 Motion.kt 里定（运动唯一真源）",
            motionCode.hasSnippet("internal const val BarContentSwapMs = 80"),
        )
        assertEquals(
            "进场淡入与出场淡出必须**同时起跑**（纯交叉淡入淡出，任何 delay 都不许有）：\n" +
                "任一 delay 都会让交接帧的**总不透明度**掉一截（旧行淡到一半、新行还没起），人眼即读成闪一下\n" +
                "（用户 2026-11-18 第 5 次报）。交叠本身不会重演停靠档的投影闪（外壳/采样恒定）",
            0,
            Regex("delayMillis").findAll(motionCode).count(),
        )
        assertTrue(
            "规格都从同一处取，不许在 HomeScreen 里另写 tween",
            code.hasSnippet("val barSwap = rememberBarContentSwap()") &&
                !code.hasSnippet("tween(BarContentSwapMs"),
        )
        assertTrue(
            "换内容只做淡入淡出（同一 64dp 内凭空出现的新标题不做任何位移）",
            code.hasSnippet("fadeIn(barSwap.inFade).togetherWith(fadeOut(barSwap.outFade))"),
        )
        assertFalse(
            "换内容不要纵向位移：slideIn/OutVertically 会把刚出现的标题逐帧上移 3~4dp，读成抖一下",
            code.hasSnippet("slideInVertically(barSwap.inSlide)") ||
                code.hasSnippet("slideOutVertically(barSwap.outSlide)"),
        )
        assertFalse(
            "别再用那枚「同时进同时出」的 180ms 共用规格：它就是叠字的来源",
            code.hasSnippet("barContentFade") || code.hasSnippet("barContentSlide"),
        )
    }

    /** #3：只要底栏在场（含悬浮档）提示就要抬高，不能只看选择态。 */
    @Test
    fun theTipLiftsForTheFloatingBarToo() {
        assertTrue(
            "悬浮档底栏浮在内容之上、不占布局位：只看 selecting 会让普通浏览时的提示重新压住底栏" +
                "（现由共用判据 bottomTipOffset(style, selecting) 承担，两页共用）",
            stripComments(home).hasSnippet("ui.glass.bottomTipOffset()"),
        )
    }

    /**
     * ⑪ 底栏标签必须 **≤2 字**。
     *
     * 依据是一次真实出图：320dp × 200% 字阶下，四项底栏里 4 个字的「历史播放」被**截断**
     * （`home-list-320-font200.png` 实测只显示到「历史播」）。页标题空间够，仍用完整 label ——
     * 所以底栏读的是 `bottomBarLabel`，两者必须分开。
     */
    @Test
    fun bottomBarLabelsStayWithinTwoCharactersSoTheyFitAtTheLargestFontScale() {
        HomeTab.entries.forEach { tab ->
            assertTrue(
                "底栏标签必须 ≤2 字（320dp×200% 下更长的会被截断，出图实测）：" +
                    "${tab.name} → 「${tab.bottomBarLabel}」",
                tab.bottomBarLabel.length <= 2,
            )
        }
        assertTrue(
            "页标题仍要用完整 label（「历史播放」不该被短标签顶掉）",
            HomeTab.RECENT.label == "历史播放" && HomeTab.RECENT.bottomBarLabel == "历史",
        )
    }

    /**
     * 悬浮底栏的对齐必须挂在 **Crossfade 本身**上（真机回归：底栏整体上移、压到顶栏上）。
     *
     * `Modifier.align` 是按**最近的 BoxScope** 解析的。⑩ 把底栏包进 `Crossfade` 之后，
     * 再把 `dockModifier`（含 `.align(Alignment.BottomCenter)`）挂到里面的 SelectionDock /
     * GlassCapsuleBar 上，就变成「在 Crossfade 自己的包裹盒里对齐」= 失效 ——
     * 根 Box 于是按默认把这一层放到左上角。
     */
    @Test
    fun theFloatingBarAlignsThroughTheCrossfadeNotItsInnerChild() {
        val code = stripComments(home)
        assertTrue(
            "dockModifier 必须接在包裹容器上（`Box(modifier = dockModifier)`）—— 挂到内部的\n" +
                "SelectionDock/GlassCapsuleBar 会变成在包裹盒里对齐，被根 Box 顶到左上（真机截图：底栏压到顶栏上）",
            code.hasSnippet("Box(modifier = dockModifier)"),
        )
    }

    /**
     * 底栏按键动画三档（用户 2026-10 要求"都做"）：颜色过渡 + 选中块滑入 + 轻微放大。
     *
     * 为什么源码扫：`animateColorAsState`/`Animatable` 的接线编译器管不到（漏接只是"没动画"，
     * 不会编译失败），而规格必须留在 Motion.kt（运动唯一真源）且减动效要能瞬切。
     */
    @Test
    fun theBottomBarItemAnimatesColorSlideAndScale() {
        val code = stripComments(home)
        val motionCode = stripComments(
            File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText(),
        )
        assertTrue(
            "选中块的颜色必须走 animateColorAsState（硬切是旧形态：底片啪一下换上）",
            code.hasSnippet("animateColorAsState(") && code.hasSnippet("BarSelectedColorSpec"),
        )
        assertTrue(
            "选中块要「从旧项那一侧滑进来」：Animatable + BarPillSlideSpec + slideFrom",
            code.hasSnippet("Animatable(0f)") && code.hasSnippet("BarPillSlideSpec") &&
                code.hasSnippet("slideFrom = barSlideDirection"),
        )
        assertTrue(
            "轻微放大走 animateFloatAsState + BarPillScaleSpec",
            code.hasSnippet("animateFloatAsState(") && code.hasSnippet("BarPillScaleSpec"),
        )
        assertTrue(
            "规格只能在 Motion.kt 里定义，且减动效要能瞬时 snap（三档都不例外）",
            motionCode.hasSnippet("internal val BarSelectedColorSpec") &&
                motionCode.hasSnippet("internal val BarPillSlideSpec") &&
                motionCode.hasSnippet("internal val BarPillScaleSpec") &&
                motionCode.hasSnippet("BarPillSelectedScale"),
        )
    }

    /**
     * **贴底提示必须避让悬浮底栏**（这一类用户报过多次：收藏提示、选择上限提示、
     * 设置页「开始记录」）。口径收敛到一处常量 `BottomTipLift`：只要悬浮底栏在场，
     * 所有贴底提示都抬它（底栏是**画在内容之上**的覆盖层，光靠内容区 padding 避不开）。
     */
    @Test
    fun bottomTipsLiftAboveTheFloatingBar() {
        val bar = File("src/main/java/com/paneplay/ui/glass/GlassBar.kt").readText()
        assertTrue(
            "抬高量与判据必须是**一处**：BottomTipLift + bottomTipOffset(style, selecting)",
            bar.hasSnippet("internal val BottomTipLift: Dp = BottomBarHeight + 24.dp") &&
                bar.hasSnippet("internal fun bottomTipOffset(): Dp = BottomTipLift"),
        )
        listOf(
            "feature/home/HomeScreen.kt",
            "ui/theme/SettingsDialog.kt",
        ).forEach { rel ->
            val src = stripComments(File("src/main/java/com/paneplay/$rel").readText())
            val ok = if (rel.hasSnippet("SettingsDialog")) {
                // 设置页**已经没有自己的宿主**了（宿主唯一在首页，见 allBottomTipsUseTheSameHost）：
                // 这里判"确实没长出新宿主"，避免又出现两处父容器不同、差一个底栏的老问题。
                !src.hasSnippet("TopLevelSnackbarHost(")
            } else {
                src.hasSnippet("ui.glass.bottomTipOffset()")
            }
            assertTrue("$rel 的贴底提示必须走共用的 bottomTipOffset 判据（两处不一致过一次）", ok)
        }
    }

    /** 底栏支持**横向拖动切换 tab**（参考实现 FloatingBottomBar 的核心交互之一）。 */
    @Test
    fun capsuleBarSupportsHorizontalDragToSwitchTabs() {
        val src = stripComments(home)
        assertTrue(
            "胶囊底栏必须接横向拖动、越阈值切到相邻 tab",
            // 现在是**共享药丸**：跟手 snapTo + 松手 spring 落位 + 落到哪项切哪项
            src.hasSnippet("pillIndex.snapTo(") &&
                src.hasSnippet("settleBarPill(pillIndex, landed.toFloat(), pillReducedMotion)") &&
                src.hasSnippet("HomeTab.entries.getOrNull(landed)?.let(switchTab)"),
        )
    }

    /** **所有贴底提示必须同一个宿主**（首页与设置页）：宿主不同 → 宽度/形状/位置都不一样。 */
    @Test
    fun allBottomTipsUseTheSameHost() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页**不许自建宿主**（它就是第二个宿主 → 同一个抬高量落在另一个父容器上，" +
                "两页高度差一个底栏；用户报障）",
            !settings.hasSnippet("TopLevelSnackbarHost(") &&
                !settings.hasSnippet("SnackbarHostState()"),
        )
        val home = stripComments(
            File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText(),
        )
        assertTrue("提示宿主由首页收，且它要收一个 state 入参", home.hasSnippet("TopLevelSnackbarHost("))
    }

    /** **MD3 档选择栏必须抬到手势条之上**（`navigationBarsPadding` 要放在 `height` 之前）。 */
    @Test
    fun selectionDockClearsTheNavigationBar() {
        val dock = stripComments(
            File("src/main/java/com/paneplay/feature/home/SelectionDock.kt").readText(),
        )
        assertTrue(
            "选择栏 MD3 档必须 navigationBarsPadding().height(BottomBarHeight)（顺序不能反，" +
                "反了会把 64dp 内容再压一次）",
            dock.hasSnippet("modifier.navigationBarsPadding().height(BottomBarHeight)"),
        )
    }

    /** **贴底提示在两档底栏下抬高量必须相同**（Popup 锚窗口底，不分档）。 */
    @Test
    fun tipsAreLiftedTheSameInEveryBarTier() {
        val bar = stripComments(
            File("src/main/java/com/paneplay/ui/glass/GlassBar.kt").readText(),
        )
        assertTrue(
            "抬高量必须与底栏档无关（曾经按档分：玻璃 88 / 停靠 24 → 停靠档提示正好压在底栏上）",
            bar.hasSnippet("internal fun bottomTipOffset(): Dp = BottomTipLift"),
        )
    }

    /** **底栏共享药丸**（照参考 `FloatingBottomBar`）：一枚块在整条栏里跟手移动、松手弹簧落位。 */
    @Test
    fun bottomBarPillIsSharedAndFollowsTheFinger() {
        val src = stripComments(home)
        assertTrue(
            "药丸必须由整条栏画（pillFraction/pillWidthFraction），且两处调用点都让位",
            src.hasSnippet("pillFraction = { (pillIndex.value + 0.5f) / pillCount }") &&
                // 选择态隐去药丸走 alpha，宽度不许再按状态归零（归零 = 节点离场 = 闪一下）
                src.hasSnippet("pillWidthFraction = 1f / pillCount") &&
                src.hasSnippet("pillAlpha = pillAlpha") &&
                src.hasSnippet("label = \"barPillAlpha\"") &&
                // 3 个 tab 走一个 forEach 字面量 + 设置项一处 = 2 处，覆盖底栏四项
                (src.split("showOwnPill = false,").size - 1) == 2,
        )
        assertTrue(
            "拖动中必须 snapTo（弹簧会拖不动）；落位与外部切 tab 才走 BarPillSpring",
            src.hasSnippet("pillIndex.snapTo(") &&
                src.hasSnippet("settleBarPill(pillIndex, pillTarget, pillReducedMotion)") &&
                src.hasSnippet("settleBarPill(pillIndex, landed.toFloat(), pillReducedMotion)"),
        )
        val bar = stripComments(
            File("src/main/java/com/paneplay/ui/glass/GlassBar.kt").readText(),
        )
        assertTrue(
            "药丸必须画在内容之下且不改布局（drawBehind）",
            bar.hasSnippet("BarPillIndicator(") && bar.hasSnippet("pillFraction: (() -> Float)? = null"),
        )
        val pill = stripComments(
            File("src/main/java/com/paneplay/ui/glass/BarPill.kt").readText(),
        )
        assertTrue(
            "药丸节点不许随状态进出组合：宽度归零只跳过绘制，显隐走 alpha（否则文字底下瞬现一块色块）",
            pill.hasSnippet("alpha: Float = 1f") &&
                pill.hasSnippet("if (paintAlpha <= 0f || widthFraction <= 0f) return@Canvas") &&
                // 组合期的提前 return 只允许留「没有 fraction」这一种
                !pill.hasSnippet("if (fraction == null || widthFraction <= 0f) return"),
        )
        assertTrue(
            "弹簧规格必须在 Motion.kt（规格唯一真源）",
            File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText()
                .hasSnippet("internal val BarPillSpring = spring<Float>(dampingRatio = 1f, stiffness = 300f)"),
        )
    }

    /** **全应用只有一处贴底提示宿主**（首页那处）：设置页靠首页把 state 传进来。 */
    @Test
    fun tipsRenderFromASingleHost() {
        // 对比工作台是**另一个整屏页面**（与首页不同屏），它自己的宿主不算分叉；
        // 要守的是「首页与设置页共用同一个宿主」。
        val homeSrc = stripComments(
            File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText(),
        )
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertEquals("首页必须恰好一处宿主", 1, homeSrc.split("TopLevelSnackbarHost(").size - 1)
        assertEquals(
            "设置页必须**零处**宿主（它收首页传进来的 state）",
            0,
            settings.split("TopLevelSnackbarHost(").size - 1,
        )
        assertTrue(
            "设置页必须收首页传进来的 state（形参声明在 SettingsScreen）",
            settings.hasSnippet("snackbarHostState: androidx.compose.material3.SnackbarHostState,"),
        )
    }

    /** **发新提示前先顶掉旧的**（M3 默认是排队：上一条走完才轮到下一条）。 */
    @Test
    fun tipsReplaceInsteadOfQueueing() {
        val snackbar = stripComments(
            File("src/main/java/com/paneplay/ui/theme/TopLevelSnackbar.kt").readText(),
        )
        assertTrue(
            "helper 必须先把当前那条 dismiss 掉",
            snackbar.hasSnippet("internal suspend fun androidx.compose.material3.SnackbarHostState.showReplacing(") &&
                snackbar.hasSnippet("currentSnackbarData?.dismiss()"),
        )
        // 业务侧只许调 helper；helper 里两处（无动作的 showReplacing、带动作的 showActionReplacing）
        // 都各自只调一次 showSnackbar —— 逐文件判，别用总数（新增一个 helper 就会被误判成"业务侧又直调了"）。
        val main = File("src/main/java/com/paneplay").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .associate { it.name to stripComments(it.readText()) }
        val offenders = main.filterKeys { it != "TopLevelSnackbar.kt" }
            .filterValues { it.hasSnippet("showSnackbar(") }
            .keys
        assertTrue(
            "`showSnackbar(` 只许出现在 helper 内部（业务侧一律走 showReplacing / showActionReplacing）：$offenders",
            offenders.isEmpty(),
        )
        assertEquals(
            "helper 自己两处各一次（带动作的那条也必须先 dismiss 再发）",
            2,
            main.getValue("TopLevelSnackbar.kt").split("showSnackbar(").size - 1,
        )
    }

    /** 药丸画在**独立绘制节点**上（挂在玻璃表面同一节点会被着色层缓存 → 只会闪）。 */
    @Test
    fun barPillDrawsInItsOwnNode() {
        val bar = stripComments(
            File("src/main/java/com/paneplay/ui/glass/GlassBar.kt").readText(),
        )
        assertTrue(
            "GlassCapsuleBar 必须把药丸交给 BarPillIndicator（独立节点），而不是自己 drawBehind",
            bar.hasSnippet("BarPillIndicator(") && !bar.hasSnippet("drawRoundRect("),
        )
    }

    /** **根层底栏必须显式贴底**：Scaffold 的底栏槽会自动贴底，根 Box 不会。 */
    @Test
    fun rootLevelDockedBarIsBottomAligned() {
        val src = stripComments(home)
        assertTrue(
            "根层的 dockedBarSlot 必须包在 Box(contentAlignment = Alignment.BottomCenter) 里 —— " +
                "少了它底栏会摆到屏幕最上面、压住状态栏（用户报障，真机图 1255）",
            src.hasSnippet("contentAlignment = Alignment.BottomCenter) {") &&
                src.hasSnippet("dockedBarSlot()"),
        )
    }

    /**
     * **顶栏必须跟页面一起滑**（2026-11-02 用户拍板「乙」）。
     *
     * 之前普通态顶栏挂在 `Scaffold(topBar)` 槽里，切 tab 时只有顶栏与底栏之间那块在动，
     * 标题原地瞬间换字；设置页是整窗页、标题跟着滑 —— 同一块屏幕上两套动作（用户 m06237 报障）。
     *
     * 现在普通态顶栏画在页面里（`HomeTabTopBar`），选择态/搜索态仍留在槽里：
     * 它们是跨 tab 的模态状态，跟着某一页滑会在切换途中消失。
     */
    @Test
    fun tabTopBarSlidesWithItsPage() {
        val src = stripComments(home)
        assertTrue(
            "顶栏必须画在页面里（随页整屏滑），且全文件只有这一条外壳 `HomeTopBar`：" +
                "否则切目的地时标题原地换字、与设置页不同形",
            src.hasSnippet("private fun HomeTopBar(") &&
                src.substringAfter("HorizontalPager(").hasSnippet("HomeTopBar("),
        )
        // 顶栏不走 Scaffold 的 topBar 槽：槽是**占位**（把内容推下去），槽高一变就牵动内容区 ——
        // 2026-11-03 逐帧实测，退出选择态那一帧整页下移 64dp（= 一个顶栏高）下一帧弹回，就是用户说的「闪一下」。
        assertTrue(
            "顶栏不许再走 Scaffold 的 topBar 槽（槽会占位，槽高一变就把内容区推动一下）",
            src.hasSnippet("topBar = {},") && !src.hasSnippet("topBar = topBar@{"),
        )
        assertTrue(
            "页面顶栏必须**无条件**在页面里（按形态增删会让内容区高度变一次）",
            src.substringAfter("HorizontalPager(").hasSnippet("HomeTopBar(") &&
                !src.hasSnippet("if (topBarMode == HomeTopBarMode.NORMAL)"),
        )
        assertTrue(
            "选择/搜索态**不许**再叠第二条顶栏：`modalTopBar` 那层覆盖 AnimatedContent 必须已删除" +
                "（它就是用户说的「选中态还是覆盖状态」）",
            !src.hasSnippet("if (mode != HomeTopBarMode.NORMAL)") &&
                !src.hasSnippet("label = \"modalTopBar\""),
        )
        assertTrue(
            "带子槽里的顶栏不得再吃一遍状态栏 inset：两处调用（tab 分支、全部会话页带子）" +
                "都画在已经让过状态栏的带子里，`windowInsets` 必须归零（漏一处就双重让位）",
            Regex("windowInsets = WindowInsets\\(0, 0, 0, 0\\)").findAll(src).count() == 2,
        )
    }

    /**
     * **缩略图进度条只有一份实现**（2026-11-02）：
     * 视频库与历史播放都调 `ThumbnailProgressBar`，谁都不许再内联一个 `LinearProgressIndicator`。
     *
     * 两页原本各写一遍（历史页内联 M3 组件、视频库手搓两层 Box），高度/轨道色/贴边会慢慢走偏 ——
     * 用户提出「播放进度改成缩略图里的进度条」时，两页必须长得一样。
     */
    @Test
    fun watchProgressBarHasOneImplementation() {
        val library = stripComments(
            File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
        )
        val history = stripComments(
            File("src/main/java/com/paneplay/feature/home/HistoryVideoList.kt").readText(),
        )
        assertTrue(
            "两页都必须调共用件 ThumbnailProgressBar（高度/颜色只有一处定义）",
            library.hasSnippet("ThumbnailProgressBar(") && history.hasSnippet("ThumbnailProgressBar("),
        )
        assertFalse(
            "不许在页面里再内联 LinearProgressIndicator（那就等于第二份实现）",
            library.hasSnippet("LinearProgressIndicator(") || history.hasSnippet("LinearProgressIndicator("),
        )
    }
}
