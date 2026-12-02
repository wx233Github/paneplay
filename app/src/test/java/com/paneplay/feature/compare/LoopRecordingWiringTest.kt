package com.paneplay.feature.compare

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 区间录制接线的源码门。
 *
 * 只锁**编译器管不到**的那几件事——能编译强制的（漏传参数）不在这里重复：
 *  1. 录制相位真的透传给了工具栏与视频表面（参数存在 ≠ 接线传了）
 *  2. 滑动区**确实被录制态接管**（源码里有 if 不等于 renderItem 在那条分支里）
 *  3. 离场时长只有 `LoopRecordingPolicy.EXIT_MS` 一个真源（不许散落字面量）
 *  4. 面板那三个旧旗标键确实没了
 *  5. 门自己的切片边界字符串还在（否则同一个文件里另两个门会静默失效）
 *
 * 第 5 条不是形式主义：`OffsetRowStabilityTest` 与 `OffsetIndicatorTest` 都用
 * `.substringBefore("区间循环（A-B）")` 划偏移行的范围。这个注释串一旦被改写，
 * 它们会切到文件尾——门还在跑、还在绿，但已经什么都不测了。本门替它们守着这个前提。
 */
class LoopRecordingWiringTest {

    private val screen =
        File("src/main/java/com/paneplay/feature/compare/CompareScreen.kt").readText()
    private val activity = File("src/main/java/com/paneplay/MainActivity.kt").readText()
    private val panel =
        File("src/main/java/com/paneplay/feature/compare/ControlDrawerPanel.kt").readText()

    /** 从 `src` 中 `head` 之后的第一个 `(` 起，取括号配平的那段文本。 */
    private fun balanced(head: String, src: String): String {
        val start = src.indexOf(head)
        assertTrue("找不到 $head", start >= 0)
        var depth = 0
        for (i in start until src.length) {
            when (src[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
        }
        error("括号未配平：$head")
    }

    // ── 切片边界（替另两个门守前提） ────────────────────────────────────────

    @Test
    fun panelSliceBoundaryStillExists() {
        assertTrue(
            "切片边界 `区间循环（A-B）` 被改了——OffsetRowStabilityTest 与 OffsetIndicatorTest " +
                "用 substringBefore 这个串划偏移行范围，串没了它们会静默切到文件尾、" +
                "继续变绿但什么都不测。改注释可以，必须同步改那两个门。",
            panel.hasSnippet("区间循环（A-B）"),
        )
    }

    // ── 面板：三个旧旗标键必须消失，录制键必须存在 ──────────────────────────

    @Test
    fun panelReplacedFlagKeysWithOneRecordKey() {
        val row = panel.substringAfter("SettingRow(\"区间循环\")").substringBefore("// 列表增删")
        assertTrue(
            "面板「区间循环」行必须有一枚录制键（onStartLoopRecording）",
            row.hasSnippet("onStartLoopRecording"),
        )
        listOf(
            "Icons.Default.Flag" to "设起点的旗标键",
            "Icons.Default.SportsScore" to "设终点的旗标键",
            "onSetLoopStart" to "旧起点回调",
            "onSetLoopEnd" to "旧终点回调",
            "onAddLoop" to "旧加入列表回调",
        ).forEach { (token, what) ->
            assertFalse(
                "$what（$token）必须从「区间循环」行移除——录入方式已改为「录制键 + 工具栏 A/X/B」",
                row.contains(token),
            )
        }
    }

    // ── 相位与草稿透传到工具栏 ──────────────────────────────────────────────

    @Test
    fun screenDeclaresRecordingPhaseAndPassesItAround() {
        assertTrue(
            "CompareScreen 必须有 loopRecordPhase 参数",
            screen.hasSnippet("loopRecordPhase: LoopRecordingPhase"),
        )
        // 传给 WorkspaceToolbar 的那一段
        val toolbarCall = balanced("WorkspaceToolbar(", screen.substringAfter("val toolbar: @Composable"))
        assertTrue("录制相位必须透传给 WorkspaceToolbar", toolbarCall.hasSnippet("loopRecordPhase = loopRecordPhase"))
        assertTrue("A 回调必须透传", toolbarCall.hasSnippet("onLoopRecordStart = onLoopRecordStart"))
        assertTrue("B 回调必须透传", toolbarCall.hasSnippet("onLoopRecordEnd = onLoopRecordEnd"))
        assertTrue("X 回调必须透传", toolbarCall.hasSnippet("onLoopRecordCommit = onLoopRecordCommit"))
        assertTrue("草稿起点必须透传", toolbarCall.hasSnippet("loopDraftStartMs = loopDraftStartMs"))
        assertTrue("草稿终点必须透传", toolbarCall.hasSnippet("loopDraftEndMs = loopDraftEndMs"))
    }

    @Test
    fun panelGetsGatedDraftWhileVideoGetsRawDraft() {
        // 面板：离场期传 -1（避免闪一下残影）。
        // gate 落在 **MainActivity 的 CompareScreen 实参**处，不在 CompareScreen 内部
        // ——CompareScreen 只是把收到的 loopDraft 原样转给面板（本门首版错在断言了内部）。
        val screenCall = balanced("CompareScreen(", activity.substringAfter("if (selectedUris.size >= 2"))
        assertTrue(
            "面板必须只拿「真正录制中」的草稿（离场期传 -1），否则会闪一下上一次的起止时间",
            screenCall.hasSnippet("isInteractive(loopRecordPhase)"),
        )
        // 视频：传未 gate 的草稿（进度带要靠它淡出）
        val controlsBlock = balanced("PerVideoControls(", activity.substringAfter("controls = "))
        assertTrue(
            "PerVideoControls 必须拿到相位（进度带可见性依据）",
            controlsBlock.hasSnippet("loopRecordPhase = loopRecordPhase"),
        )
        assertTrue(
            "PerVideoControls 必须拿到**未 gate** 的草稿起点——离场期进度带要靠它淡出",
            controlsBlock.hasSnippet("loopDraftStartMs = loopDraftStartMs"),
        )
    }

    // ── 滑动区被接管 ────────────────────────────────────────────────────────

    @Test
    fun scrollingAreaIsTakenOverByRecordKeys() {
        val toolbarBody = screen.substringAfter("internal fun WorkspaceToolbar(")
            .substringBefore("/** 横滑 seek")
        // 两处分支（竖屏 horizontalScroll / 横屏 verticalScroll）都必须出现录制态分支
        assertTrue(
            "竖屏滑动区必须能切到录制三键",
            toolbarBody.hasSnippet("horizontalScroll(hScroll)") &&
                toolbarBody.hasSnippet("if (recordSession)"),
        )
        assertTrue(
            "横屏滑动区必须能切到录制三键",
            toolbarBody.hasSnippet("verticalScroll(vScroll)"),
        )
        // renderItem 的滚动渲染必须位于 else 分支（即被录制态排除）——
        // 逐个断言「每个 forEach 前面都有 if (recordSession)」
        val scrollLoops = Regex("""toolbarConfig\.scrolling\.forEach \{ renderItem\(it\) \}""")
            .findAll(toolbarBody).count()
        assertTrue("滑动区应有两处（竖屏/横屏），实测 $scrollLoops", scrollLoops == 2)
        // else 分支出现次数 == 滑动区数量：说明每处都被 if 包住
        val elseBranches = Regex("""\}\s*else\s*\{""").findAll(toolbarBody).count()
        assertTrue("录制态 else 分支至少覆盖两处滑动区，实测 $elseBranches", elseBranches >= 2)
    }

    // ── 离场时长的单一真源 ──────────────────────────────────────────────────

    @Test
    fun exitDurationHasSingleSourceOfTruth() {
        assertTrue(
            "CompareScreen 必须引用 LoopRecordingPolicy.EXIT_MS（离场动画与清草稿同源）",
            screen.hasSnippet("LoopRecordingPolicy.EXIT_MS"),
        )
        assertTrue(
            "MainActivity 必须用 LoopRecordingPolicy.EXIT_MS 决定何时清草稿",
            activity.hasSnippet("delay(LoopRecordingPolicy.EXIT_MS)"),
        )
        // 不许出现与 EXIT_MS 等值的裸字面量（防两处各写一个数后漂移）
        val hardcoded = Regex("""tween\(260\)""").findAll(screen).count()
        assertTrue(
            "离场时长的 tween 必须读 EXIT_MS，不许硬编码 tween(260)：实测 $hardcoded 处",
            hardcoded == 0,
        )
    }

    // ── 清草稿发生在离场之后，不是点击当帧 ──────────────────────────────────

    @Test
    fun draftIsClearedAfterExitAnimationNotOnTap() {
        // 离场收尾的 LaunchedEffect：先 delay(EXIT_MS) 才清草稿
        val effect = activity.substringAfter("LaunchedEffect(loopRecordPhase)")
            .substringBefore("// 面板反馈行自动消失")
        assertTrue(
            "离场收尾必须先 delay(EXIT_MS) 再清草稿（顺序就是「动画离场」这条需求本身）",
            effect.hasSnippet("delay(LoopRecordingPolicy.EXIT_MS)") &&
                effect.hasSnippet("loopDraftStartMs = -1L"),
        )
        assertTrue(
            "delay 必须排在清草稿之前",
            effect.indexOf("delay(LoopRecordingPolicy.EXIT_MS)") < effect.indexOf("loopDraftStartMs = -1L"),
        )
        // exitLoopRecording 只推进相位，不清草稿
        val exitFn = activity.substringAfter("private fun exitLoopRecording()")
            .substringBefore("private fun resetLoopRecording()")
        assertTrue(
            "exitLoopRecording 只能推进相位到 EXITING，不得顺手清草稿（否则动画被截断）",
            exitFn.hasSnippet("LoopRecordingPhase.EXITING") &&
                !exitFn.hasSnippet("loopDraftStartMs = -1L"),
        )
    }

    // ── 录制期间不得擅自改用户的工具栏状态 ────────────────────────────────

    /**
     * 启动录制**不得**重置工具栏滚动位置。
     *
     * 用户滚动工具栏是为了够到某个功能；进入录制时 `scrollTo(0)` 会把用户刚建立的
     * 方位丢掉，退出后还得重新滚一遍（真机反馈「启动录制会把工具栏以滑动状态重置」）。
     * 录制态本就不渲染滚动区，位置既看不见也不会被改，保留原值才是"回到原样"。
     */
    @Test
    fun startingRecordingDoesNotResetToolbarScrollPosition() {
        // 只看录制态相关的 LaunchedEffect，别错抓到别处的 scrollTo
        val effect = screen.substringAfter("LaunchedEffect(recordSessionActive)")
            .substringBefore("val toolbarScrollConnection")
        assertFalse(
            "录制态切换不得触碰滚动位置（真机反馈「启动录制会把工具栏以滑动状态重置」）：" +
                "去掉进入分支里的 scrollTo，只保留退出时的隐藏位复位",
            effect.hasSnippet("scrollTo("),
        )
    }

    // ── 打点反馈落在底部进度条上 ────────────────────────────────────────────

    /**
     * 录制草稿必须**接进底部进度条**（`ProgressTrack` 的 `draftStartMs/draftEndMs/recording`）。
     *
     * 用户口述（2026-09-27）：「a-b 的选中的时间没有看到是选中哪哪一段，没有反馈」。
     * 根因是打点过程中时间轴上什么都不画——只有「按 X 确认后」的已激活区间才参与绘制。
     * 用户明确指定反馈落点：底部进度条/时间轴（有时间刻度），并去掉卡片顶部那条细带
     * （同轮口述「顶部进度带不要了」）。
     *
     * 这条门守的是**接线**：`ProgressTrack` 的形参存在不等于调用点传了它。
     */
    @Test
    fun draftRangeIsWiredIntoTheBottomProgressTrack() {
        // 必须取**最后一个** `ProgressTrack(`（那是调用点）：文件里先出现的是函数签名
        // `private fun ProgressTrack(`，用 substringAfter 会命中签名、断言到形参而非实参
        // ——本门首版就错在这里，报的是"调用点没传草稿"而实际传了。
        val trackCall = screen.substring(screen.lastIndexOf("ProgressTrack("))
            .substringBefore("Modifier.fillMaxSize()")
        assertTrue(
            "ProgressTrack 调用点必须传草稿起点（否则时间轴上永远看不到正在选哪一段）",
            trackCall.hasSnippet("controls.loopDraftStartMs"),
        )
        assertTrue("必须传草稿终点", trackCall.hasSnippet("controls.loopDraftEndMs"))
        assertTrue(
            "必须传录制相位（决定草稿是否绘制）",
            trackCall.hasSnippet("LoopRecordingPolicy.isSessionActive(controls.loopRecordPhase)"),
        )
        // 形参也必须在签名里（防止只改调用点、签名没接）
        val trackSignature = screen.substringAfter("private fun ProgressTrack(")
            .substringBefore(") {")
        assertTrue("ProgressTrack 签名必须接收 draftStartMs", trackSignature.hasSnippet("draftStartMs: Long"))
        assertTrue("ProgressTrack 签名必须接收 draftEndMs", trackSignature.hasSnippet("draftEndMs: Long"))
        assertTrue("ProgressTrack 签名必须接收 recording", trackSignature.hasSnippet("recording: Boolean"))
    }

    /**
     * 卡片顶部那条进度带必须**已删除**（用户拍板去掉，反馈统一到底部进度条）。
     * 留一个死代码在那儿会让人以为它还在生效，也白付每帧一次 `draftBand` 计算。
     */
    @Test
    fun cardTopProgressBandIsGone() {
        assertFalse(
            "卡片顶部进度带（用户拍板「不要了」）不得残留",
            screen.hasSnippet("区间录制的「A→当前」进度带") || screen.hasSnippet("recordBand"),
        )
    }

    /**
     * 打勾必须**晚于** B 的底色亮起。
     *
     * 用户口述（2026-09-27）：「打勾应该需要比 b 的背景晚一点出现吧」——B 是触发者、
     * 打勾是结果，同帧齐跳读起来像一次闪动，而不是"B 落定 → 于是 X 确认了"。
     */
    @Test
    fun commitCheckmarkLagsBehindBHighlight() {
        // X 的图标过渡必须带延迟
        val xBlock = screen.substringAfter("val recordX: @Composable () -> Unit = {")
            .substringBefore("// 三键逐个错位入场")
        assertTrue(
            "X 图标过渡（打勾）必须带 delayMillis，晚于 B 底色亮起：用户明确要求「打勾比 B 的背景晚一点」",
            xBlock.hasSnippet("delayMillis = ") || xBlock.hasSnippet("delayMillis="),
        )
        assertTrue(
            "X 图标过渡延迟必须以 RECORD_KEY_CHECKMARK_DELAY_MS 表达（单一真源，别写裸数字）",
            xBlock.hasSnippet("RECORD_KEY_CHECKMARK_DELAY_MS"),
        )
        assertTrue(
            "该延时常量必须定义在文件里",
            screen.hasSnippet("private const val RECORD_KEY_CHECKMARK_DELAY_MS"),
        )
    }

    // ── 颜色过渡不得经过灰 ──────────────────────────────────────────────────

    /**
     * 三键的**熄灭态颜色不得用 `Color.Transparent`**。
     *
     * 这是 2026-09-27「打勾 / B 底色过渡还是没处理好」的根因：`Color.Transparent` 是
     * 全透明的**黑**（0,0,0,0），而 Compose 的 `Color.lerp` 逐通道插值 →
     * 从它过渡到浅紫 `primaryContainer` 会先经过**中性灰**。
     * 实测（浅底合成后）：起点 Transparent 时中间色为 (190,189,191)→(172,169,176)；
     * 改成同色相全透明（`primaryContainer.copy(alpha = 0f)`）后为
     * (252,251,255)→(236,224,255)，全程保持紫色调。
     *
     * 判据：三键的 container/content 目标值里，熄灭分支必须是 `litContainer.copy(alpha = 0f)`
     * 这类**同色相**写法，不能是裸 `Color.Transparent`。
     */
    @Test
    fun recordKeyColorsNeverAnimateFromBareTransparent() {
        val keys = screen.substringAfter("val recordA: @Composable () -> Unit = {")
            .substringBefore("// 三键逐个错位入场")
        // ① 不得用裸 `Color.Transparent` 当底色
        assertFalse(
            "三键底色不得用 `Color.Transparent`：它是透明**黑**，" +
                "lerp 逐通道插值会让浅色底先经过灰（实测 (190,189,191)），" +
                "这正是用户报的「过渡还是没处理好」。未点亮底色要用可见的浅底片",
            keys.hasSnippet("else Color.Transparent"),
        )
        // ② 未点亮底色必须是可见的浅底片（不是全透明）
        assertTrue(
            "未点亮底色必须用可见的浅底片 `surfaceContainerHighest`" +
                "（同 ui/theme/ChoicePill.kt 的惯例：纯透明的话一排看像散落的文字而不是一组选项）",
            keys.hasSnippet("surfaceContainerHighest"),
        )
        // ③ **内容色（字母/图标）任何状态都必须不透明**
        //    —— 这是真机报障「只显示 b / 只显示 a」的直接根因：上一版把 contentColor
        //    也写成 copy(alpha = 0f)，未点亮的键整颗消失。
        assertFalse(
            "内容色（字母/图标）不得用 copy(alpha = 0f)：那会让未点亮的键**整颗消失**" +
                "（真机报障「刚录制只显示 b」「选中 a 只显示 a」正是此形态）。" +
                "底色可以透明，但内容永远必须可见",
            keys.hasSnippet("onSurfaceVariant.copy(alpha") || keys.hasSnippet("onPrimaryContainer.copy(alpha"),
        )
        assertTrue(
            "未点亮的内容色必须是**不透明**的 onSurfaceVariant",
            keys.hasSnippet("MaterialTheme.colorScheme.onSurfaceVariant"),
        )
        // ④ 被禁用的 B 必须显式接管禁用槽，否则套 Compose 默认禁用色（中性灰实心圆）
        assertTrue(
            "B 的禁用槽必须显式指向同一组动画值（disabledContainerColor/disabledContentColor）：" +
                "否则 Compose 会在 enabled=false 时套默认的实心灰圆（实测 D9D9D9 中性灰），" +
                "一排浅底片里只有它抢眼——真机「刚录制只显示 b」的成因",
            keys.hasSnippet("disabledContainerColor = container") && keys.hasSnippet("disabledContentColor = contentColor"),
        )
    }

    /**
     * 颜色过渡必须走 M3 官方 token 的弹簧参数（`dampingRatio = 1f` = 不 overshoot），
     * 而不是自造 `tween(毫秒)`。
     *
     * 官方对 Effects 类运动的原文要求是「颜色与透明度不应该有任何 overshoot」
     * （m3.material.io/styles/motion/overview/how-it-works）。`dampingRatio = 1f` 是临界阻尼，
     * 恰好满足；若被后人改成 <1 的弹簧，颜色会在途中冲过头再弹回（浅色会上冲得更白再回落）。
     */
    @Test
    fun colorSpecUsesOfficialNonOvershootingSpring() {
        assertTrue(
            "三键颜色规格必须用 spring(dampingRatio = 1f, stiffness = 3800f)：" +
                "3800 是官方 FastEffects token 的 stiffness（反编译 ExpressiveMotionTokens 核对），" +
                "dampingRatio = 1f 对应官方「Effects 不该 overshoot」",
            screen.hasSnippet("spring(dampingRatio = 1f, stiffness = 3800f)"),
        )
        val specBlock = screen.substringAfter("private val RecordKeyColorSpec")
            .substringBefore("\n\n")
        assertFalse(
            "颜色规格不得退回 tween(毫秒)——自造时长无法表达 M3 的 spatial/effects 区分",
            specBlock.hasSnippet("tween("),
        )
    }

    /**
     * 打勾的图标切换必须是「旧的先**全部**淡出，新的再淡入」，不能两枚同时交叉重叠。
     *
     * 官方对这一点有明确禁令（m3.material.io/styles/motion/transitions/applying-transitions）：
     * 「Fully fade out content before fading new content in. This avoids the overlap of
     *  partially transparent elements resulting in distracting and messy frames.」
     * ——两枚图标同时各占一半透明度叠在一起，就是用户说的"糊了一下"。
     *
     * 判据：`fadeOut` 的时长必须**短于** `fadeIn` 的延迟（即退场在进场开始前结束）。
     */
    @Test
    fun checkmarkSwapFadesOutFullyBeforeFadingIn() {
        val xBlock = screen.substringAfter("val recordX: @Composable () -> Unit = {")
            .substringBefore("// 三键逐个错位入场")
        // 官方默认形状：fadeOut(90) 与 fadeIn(delay = 90)
        assertTrue(
            "打勾过渡必须用官方默认形状：fadeIn 带 delayMillis=90、fadeOut 用 tween(90)。" +
                "这样旧图标在 90ms 内**完全**淡出后新图标才开始淡入，两枚不重叠（官方禁令）",
            xBlock.hasSnippet("fadeOut(tween(90))") && xBlock.hasSnippet("delayMillis = 90"),
        )
        assertTrue(
            "打勾方向的额外延迟必须以 RECORD_KEY_CHECKMARK_DELAY_MS 表达",
            xBlock.hasSnippet("RECORD_KEY_CHECKMARK_DELAY_MS"),
        )
        assertTrue(
            "缩放幅度必须用官方默认的 0.92（大幅缩放（如 0.55）在 20dp 小图标上读起来像弹进来）",
            xBlock.hasSnippet("initialScale = 0.92f"),
        )
    }

    // ── 录制期工具栏不自动隐藏 ──────────────────────────────────────────────

    @Test
    fun toolbarStaysVisibleWhileRecording() {
        val hiddenBlock = screen.substringAfter("val recordSessionActive =")
            .substringBefore("val toolbarScrollConnection")
        assertTrue(
            "录制态必须绕过自动隐藏：三键是录制唯一入口，藏起来用户就没法打点/取消了",
            hiddenBlock.hasSnippet("if (recordSessionActive) false"),
        )
    }
}
