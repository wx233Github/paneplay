package com.paneplay.ui.theme

import com.paneplay.compareSources
import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import com.paneplay.stripLineComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 撤销类提示**接通**门（源码级）：三处提示必须共用同一套升降运动，且宿主要按退场状态决定去留。
 *
 * 为什么需要它：动画"看起来做了"没人能证伪——行为门（`UndoTipRetractTest`）只覆盖浮层的
 * 驻留/拆除与反馈行的不可点，**接线**（哪个调用点还在自己写 `slideInVertically`、
 * 哪个宿主又在数据置空当帧拆窗口）只有源码判定拦得住。这与
 * `OffsetRowStabilityTest`/`SettingsOverlayPlacementTest` 同一思路。
 *
 * 三条判据，各自能区分两态（反向实验见各断言 message）：
 *  ① 升降运动的实现只有一处（`Motion.kt`），各处只准调 `undoTipEnter/undoTipExit`；
 *  ② 三处宿主都用 `needsUndoTipHost()` 决定是否保留——只看数据是否为空的话，退场动画永远不播
 *     （这正是改前「入场柔和、消失硬切」的成因）；
 *  ③ 标记撤销的提示必须**显式**传 `SnackbarDuration.Short`（M3 在 actionLabel 非空时默认
 *     Indefinite，靠默认值等于「永不自动消失」）。
 */
class UndoTipMotionWiringTest {
    private val motion = File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText()
    private val snackbarHost = File("src/main/java/com/paneplay/ui/theme/TopLevelSnackbar.kt").readText()
    private val compareScreen = compareSources()
    private val panel = File("src/main/java/com/paneplay/feature/compare/ControlDrawerPanel.kt").readText()
    private val placeholderBar =
        File("src/main/java/com/paneplay/feature/compare/UndoPlaceholderBar.kt").readText()
    private val inspection =
        File("src/main/java/com/paneplay/feature/compare/InspectionPage.kt").readText()
    private val mainActivity = File("src/main/java/com/paneplay/MainActivity.kt").readText()
    private val homeScreen = File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText()

    @Test
    fun liftMotionHasSingleImplementation() {
        val code = stripLineComments(motion)
        // 同一函数里减动效（snap）与正常（弹簧）各一条，故允许 1~2 处；关键是**不散落到别的文件**
        assertTrue(
            "升降运动的实现必须只在 Motion.kt 里（正常 + 减动效两条分支）：散落到各调用点后，" +
                "改一处不会影响另外两处、减动效分支也守不住。实测 " +
                Regex("slideInVertically\\(").findAll(code).count() + " 处",
            Regex("slideInVertically\\(").findAll(code).count() in 1..2 &&
                Regex("slideOutVertically\\(").findAll(code).count() in 1..2,
        )
        assertTrue(
            "位移必须用 M3 FastSpatial 的官方数值（damping 0.6 / stiffness 800）：" +
                "本项目解析到的 material3 1.4.0 里 `MaterialTheme.motionScheme` 是 internal、取不到，" +
                "只能引用 token 数值（与 CompareScreen.RecordKeyColorSpec 同法）",
            code.hasSnippet("spring(dampingRatio = 0.6f, stiffness = 800f)"),
        )
        assertTrue(
            "淡入淡出必须用 FastEffects（damping 1.0 / stiffness 3800，不允许 overshoot）",
            code.hasSnippet("spring(dampingRatio = 1f, stiffness = 3800f)"),
        )
        // 只查**恢复气泡**这一段：CompareScreen 里别处本来就有横滑/录制键的 slide*，
        // 全文件查会误判（首版就这么假红过）
        // 气泡之后到文件末尾已无别的声明（原 `ResumeBubbleLast` 锚点类随秒数读数一并删除），
        // 故取到文件末尾即可；日后若在气泡后面新增声明，这里必须补回 `.substringBefore(...)` 边界。
        val bubbleCode = stripLineComments(compareScreen)
            .substringAfter("internal fun ResumeUndoBubble")
        assertTrue(
            "各调用点不得自己写 slideIn/slideOut：顶层 Snackbar 与恢复气泡都只能调 undo*Enter/Exit",
            !stripComments(snackbarHost).hasSnippet("slideInVertically") &&
                !stripComments(snackbarHost).hasSnippet("slideOutVertically") &&
                !bubbleCode.hasSnippet("slideInVertically") &&
                !bubbleCode.hasSnippet("slideOutVertically"),
        )
        assertTrue(
            "恢复气泡必须复用同一套进退场（undoTipEnter/undoTipExit）",
            stripLineComments(compareScreen).hasSnippet("enter = undoTipEnter()") &&
                stripLineComments(compareScreen).hasSnippet("exit = undoTipExit()"),
        )
    }

    @Test
    fun hostsStayAliveUntilExitFinishes() {
        val hostCode = stripLineComments(snackbarHost)
        val bubbleCode = stripLineComments(compareScreen).substringAfter("internal fun ResumeUndoBubble")
        val panelCode = stripLineComments(panel)
        assertTrue(
            "顶层 Snackbar 宿主必须用 needsUndoTipHost() 判断去留：只看 currentSnackbarData 是否为空，" +
                "数据置空当帧就拆了 Popup，退场动画永远不播（改前真机观感：柔和出现、硬切消失）",
            hostCode.hasSnippet("needsUndoTipHost()"),
        )
        assertTrue(
            "恢复气泡宿主同样要留到退场跑完",
            bubbleCode.hasSnippet("state.needsUndoTipHost()"),
        )
        assertEquals(
            "面板反馈行的两个写入点（时间对齐组、视频列表组）都要按退场状态保留节点：" +
                "少了它，组归属被清空的那一帧行就消失，折叠动画不会播",
            2,
            Regex("feedbackState\\.needsUndoTipHost\\(\\)").findAll(panelCode).count(),
        )
    }

    @Test
    fun reducedMotionUsesSnapNotNoneTransitions() {
        val code = stripLineComments(motion)
        assertTrue(
            "减动效必须走 snap()：`visibleState` 版 AnimatedVisibility 在 EnterTransition.None/" +
                "ExitTransition.None 下过渡永不结束（实测 currentState 恒 true、探针跑 1.2 秒仍不翻），" +
                "needsUndoTipHost() 就一直是 true → 宿主永远拆不掉（真机等于留个吞触摸的空窗口）",
            code.hasSnippet("slideInVertically(snap())") && code.hasSnippet("slideOutVertically(snap())"),
        )
        val panelCode = stripLineComments(panel)
        assertTrue(
            "面板反馈行同样只能用 snap() 表达减动效（同一坑：零动画过渡不结束）",
            panelCode.hasSnippet("fadeIn(snap())") &&
                panelCode.hasSnippet("fadeOut(snap())") &&
                panelCode.hasSnippet("expandVertically(snap(),") &&
                panelCode.hasSnippet("shrinkVertically(snap(),"),
        )
    }

    @Test
    fun undoSnackbarPassesExplicitShortDuration() {
        // 业务侧现在一律走 `showReplacing`（它先把上一条顶掉，否则 M3 会排队）；
        // 时长由 helper 的默认值给死 Short（≈4s），不再每个调用点各写一遍。
        assertTrue(
            "对比页的提示必须走 showReplacing",
            stripLineComments(compareScreen).hasSnippet("showReplacing("),
        )
        val helper = stripLineComments(
            File("src/main/java/com/paneplay/ui/theme/TopLevelSnackbar.kt").readText(),
        )
        assertTrue(
            "带「撤销」的提示必须是 Short（≈4s）：M3 在 actionLabel 非空时默认走 Indefinite，" +
                "靠默认值等于「永不消失」",
            helper.hasSnippet("androidx.compose.material3.SnackbarDuration.Short"),
        )
    }

    @Test
    fun panelFeedbackFoldIsShorterThanItsContainer() {
        val foldMs = Regex("PanelFeedbackFoldMs\\s*=\\s*(\\d+)").find(panel)?.groupValues?.get(1)?.toInt()
        assertTrue("找不到 PanelFeedbackFoldMs 常量", foldMs != null)
        // 承载它的两个容器分别是 tween(250)（时间对齐组）与 tween(220)（折叠组内容）
        assertTrue(
            "反馈行自身折叠时长（${foldMs}ms）必须短于承载它的容器 animateContentSize（220~250ms）：" +
                "等长会叠成两拍——行先收完、容器再追着收，观感是「收两下」",
            foldMs!! < 220,
        )
    }

    /**
     * 行内撤销占位条必须复用同一套运动 token（唯一真源仍是 `Motion.kt`）。
     *
     * 判据各能区分两态：调用点自写 `spring(...)`、或用别处的位移参数 → 红；`snap()` 分支被删 → 红。
     */
    @Test
    fun placeholderBarReusesMotionTokens() {
        val code = stripLineComments(placeholderBar)
        assertTrue(
            "占位条的位移必须引用 Motion.kt 的 UndoTipShiftSpec（与升降浮层同源 FastSpatial）：" +
                "各调用点自写 spring(...) 后，改一处不会影响别处、减动效分支也守不住",
            code.hasSnippet("UndoTipShiftSpec"),
        )
        assertTrue(
            "占位条的透明度必须引用 Motion.kt 的 UndoTipFadeSpec（FastEffects，不 overshoot）",
            code.hasSnippet("UndoTipFadeSpec"),
        )
        assertTrue(
            "占位条不得自造 spring 数值（位移/透明度的唯一真源是 Motion.kt）",
            Regex("spring\\(").findAll(code).count() == 0,
        )
        assertTrue("减动效必须走 snap()（与三处提示同一条约定）", code.hasSnippet("snap()"))
        assertTrue(
            "条底进度线只能用 `tween(UndoPlaceholderWindowMs, LinearEasing)`（时长取共享常量），" +
                "且必须写明它是**时长表达**而不是运动 token；" +
                "另起一个「运动时长真源」就会和 Motion.kt 漂移",
            code.hasSnippet("UndoPlaceholderWindowMs") &&
                code.hasSnippet("LinearEasing") &&
                code.hasSnippet("时长表达"),
        )
    }

    /**
     * 未激活的矮条**不得参与命中**：留在树里的透明矮条会挡掉下层原行 ✕/✎ 的点击
     * （可点原型踩过 `opacity: 0` 仍参与命中测试的坑；Compose 里 `clickable(enabled = false)`
     * 同样仍在命中路径上）。
     */
    @Test
    fun inactivePlaceholderNeverTakesHits() {
        val code = stripLineComments(placeholderBar)
        assertTrue(
            "矮条只在可见时（deleted 或回放未归零）才组合：常驻树里的透明矮条会吃掉原行点击",
            code.hasSnippet("if (barVisible)"),
        )
        assertTrue(
            "矮条可见性判据必须同时含「已占位」与「回放未归零」两态",
            code.hasSnippet("deleted || shift >"),
        )
        assertTrue("撤销入口必须按 enabled 分流（未激活走纯排版分支）", code.hasSnippet("if (enabled) {"))
        val idle = code.substringAfter("private fun UndoPlaceholderUndoLabelIdle(").substringBefore("\n}")
        assertTrue(
            "找不到未激活撤销入口的实现：把 enabled 分流删成「永远 TextButton」后本门必须红",
            idle.isNotBlank(),
        )
        for (forbidden in listOf("clickable", "pointerInput", "TextButton", "Button(", "IconButton")) {
            assertTrue(
                "未激活的撤销入口不得挂 $forbidden：禁用态点击节点仍在命中路径上，会挡掉下层原行。" +
                    "实测片段：$idle",
                !idle.contains(forbidden),
            )
        }
    }

    /** 两处宿主必须「暂存 → 到点提交」，且占位期关掉行内其它点击。 */
    @Test
    fun hostsStageThenCommitAndDisableRowActionsWhilePending() {
        val panelCode = stripLineComments(panel)
        val inspectionCode = stripLineComments(inspection)
        val hostCode = stripLineComments(mainActivity)
        assertTrue(
            "循环预设行必须走行内占位槽位（否则删除后没有撤销入口）",
            panelCode.hasSnippet("UndoPlaceholderSlot("),
        )
        val loopRowCode = panelCode
            .substringAfter("val pendingDelete = pendingLoopDeletes.any", "")
            .substringBefore("if (loopRanges.isNotEmpty())", "")
        assertTrue(
            "前置：必须能定位到循环预设行的渲染块（锚点文案改了要同步改本门，否则本门是空转）",
            loopRowCode.isNotBlank(),
        )
        assertTrue(
            "占位期循环行内的「目标路/循环/删除/备注」必须一并关闭：interactable 要接到 enabled 上。" +
                "实测 enabled = interactable 出现 " +
                Regex("enabled = interactable").findAll(loopRowCode).count() + " 处",
            Regex("enabled = interactable").findAll(loopRowCode).count() >= 4,
        )
        assertTrue(
            "标记行必须走行内占位槽位",
            inspectionCode.hasSnippet("UndoPlaceholderSlot(") &&
                inspectionCode.hasSnippet("pendingMarkerDeletes"),
        )
        assertTrue(
            "标记行占位期四处点击（整行跳转 / 备注编辑 / 跳转按钮 / 删除）都要关",
            inspectionCode.hasSnippet("clickable(enabled = interactable, onClick = onSeek)") &&
                inspectionCode.hasSnippet("clickable(enabled = interactable, onClick = onEditNote)") &&
                inspectionCode.hasSnippet("TextButton(onClick = onSeek, enabled = interactable)") &&
                inspectionCode.hasSnippet("IconButton(onClick = onDelete, enabled = interactable)"),
        )
        // 五族（视频/会话/循环/标记/整卡清空）全部收进 StagedDeletion（2026-12-03）：
        // 宿主里不再为任何一族各写一条 delay —— 手写窗口只剩视频库文件删除一处。
        assertEquals(
            "宿主手工计时的只剩视频库文件删除一处（其余五族走 StagedDeletion 装置）",
            1,
            Regex("delay\\(UndoPlaceholderWindowMs\\)").findAll(hostCode).count(),
        )
        assertTrue(
            "五族必须走统一的 StagedDeletion 窗口实现（不许再各写一份 forEach + LaunchedEffect）",
            hostCode.hasSnippet("StagedDeletionPerItemEffect(") &&
                hostCode.hasSnippet("StagedDeletionBatchEffect(") &&
                hostCode.hasSnippet("onItemElapsed = { commitVideoDelete(it) }") &&
                hostCode.hasSnippet("onBatchElapsed = { commitSessionDeletes() }") &&
                hostCode.hasSnippet("onItemElapsed = { commitLoopDelete(it) }") &&
                hostCode.hasSnippet("onItemElapsed = { commitMarkerDelete(it) }") &&
                hostCode.hasSnippet("onBatchElapsed = { commitLoopClear() }"),
        )
        assertTrue(
            "点删除只准暂存（requestLoopDelete / requestMarkerDelete）：点击回调里直接删就等于没有撤销窗口",
            hostCode.hasSnippet("onDeleteLoop = { index -> requestLoopDelete(index) }") &&
                hostCode.hasSnippet("onDeleteMarker = { index -> requestMarkerDelete(index) }") &&
                hostCode.hasSnippet("commitLoopDelete(") &&
                hostCode.hasSnippet("commitMarkerDelete("),
        )
        assertTrue(
            "标记删除的撤销入口已移入行内占位条：Snackbar 不得再留动作分支（否则两处撤销入口并存）",
            !hostCode.hasSnippet("snackbarActionLabel") && !hostCode.hasSnippet("markerUndoPending"),
        )
    }

    /**
     * 「视频列表」行：第三处行内占位条宿主，但**播放语义回到改造前的原语义**
     * （点删除当帧停播并移出画面 → 窗口走满才落地 → 窗口内撤销可完整恢复）。
     *
     * 为什么是源码门：面板是私有组件、`VideoOrderList` 更是 private，行为门只能测到隔离的
     * `UndoPlaceholderSlot`（见 `UndoPlaceholderVideoRowTest.undoRestoresTheRowInPlace`）。
     * 「点删除那一刻画面到底变没变」这一态只有调用链的源码判定拦得住——两种语义都编译得过：
     * 一种当帧少一路（本轮口径），另一种让那一路继续播到窗口结束（上一轮口径）。
     */
    @Test
    fun videoRowStopsOnFrameThenCommitsAfterWindow() {
        val panelCode = stripLineComments(panel)
        val hostCode = stripLineComments(mainActivity)
        val rowCode = functionBody(panelCode, "VideoOrderList")
        assertTrue(
            "视频列表行必须走行内占位槽位（否则点删除后没有撤销入口）",
            rowCode.hasSnippet("UndoPlaceholderSlot(") && rowCode.hasSnippet("\"已删除视频\""),
        )
        assertTrue(
            "占位期行内控件（眼睛/垃圾桶/改名）必须一并关闭：interactable 没接到 enabled 上就还能点。" +
                "实测 enabled = interactable 出现 " +
                Regex("enabled = interactable").findAll(rowCode).count() + " 处",
            Regex("enabled = interactable").findAll(rowCode).count() >= 3,
        )
        assertTrue(
            "占位期该行不得参与长按拖动排序（拖动改的是同一份 displayOrder，正等着提交）",
            rowCode.hasSnippet("it.id !in pendingVideoDeletesState"),
        )
        assertTrue(
            "面板必须把暂存态喂给列表行，并把「撤销」接回宿主",
            panelCode.hasSnippet("pendingVideoDeletes = pendingVideoDeletes") &&
                panelCode.hasSnippet("onUndoVideoDelete = onUndoVideoDelete"),
        )
        assertTrue(
            "接线必须走 requestVideoDelete（点击回调里直接 deleteVideoSlot 就等于没有撤销窗口）。" +
                "实测调用点：${
                    Regex("requestVideoDelete\\(").findAll(hostCode).count()
                } 处 / deleteVideoSlot: ${
                    Regex("deleteVideoSlot\\(").findAll(hostCode).count()
                } 处",
            Regex("requestVideoDelete\\(").findAll(hostCode).count() == 2 &&
                Regex("deleteVideoSlot\\(").findAll(hostCode).count() == 2,
        )
        val request = functionBody(hostCode, "requestVideoDelete")
        val commit = functionBody(hostCode, "commitVideoDelete")
        val undo = functionBody(hostCode, "undoVideoDelete")
        val landing = functionBody(hostCode, "deleteVideoSlot")
        assertTrue(
            "点删除必须**当帧**就停播并退出活跃集（原语义：与改造前的点击逐条等价）：" +
                "`videoDeletions.stage(identity)` + `stop()` + `applyActiveSources()`。实测：$request",
            request.hasSnippet("videoDeletions.stage(identity)") &&
                request.hasSnippet("players.getOrNull(identity)?.stop()") &&
                request.hasSnippet("applyActiveSources()"),
        )
        assertTrue(
            "当帧段不得顺手落地：`removedSlots` 与释放都推迟到窗口走满（否则列表行当帧消失、" +
                "矮占位条没有承载位）：$request",
            !request.hasSnippet("removedSlots.value =") && !request.hasSnippet("finalizeDeleteVideoSlot"),
        )
        assertTrue(
            "到点才落地，并沿用既有收尾（释放播放器 / 清该路设置）：落地段写 `removedSlots`、" +
                "commit 接 `deleteVideoSlot` + `finalizeDeleteVideoSlot`。实测 landing=$landing commit=$commit",
            landing.hasSnippet("removedSlots.value = removed + identity") &&
                commit.hasSnippet("deleteVideoSlot(identity)") &&
                commit.hasSnippet("finalizeDeleteVideoSlot()"),
        )
        assertTrue(
            "落地段不得再复核 canDelete：那个决定在点删除那一刻已经做过并且已经生效（当帧移出画面），" +
                "落地时再判一遍，判不过就会把一路已 `stop()`、不会自动 `prepare()` 的路放回画面" +
                "（黑格且永不就绪）。实测：$landing",
            !landing.hasSnippet("canDelete"),
        )
        assertTrue(
            "撤销必须完整恢复播放（不是只摘暂存）：走既有的 `reattachSource` + `prepare()` 恢复链、" +
                "并重算可播集合（否则该路在就绪/纠偏/seek 处被判成不可播）。实测：$undo",
            undo.hasSnippet("videoDeletions.drop(identity)") &&
                undo.hasSnippet("coordinator.reattachSource(") &&
                undo.hasSnippet("players.getOrNull(identity)?.prepare()") &&
                undo.hasSnippet("refreshPlayableSources()"),
        )
        assertTrue(
            "到点提交的键必须取**身份序号**（它本身就是唯一值；用内容/下标做键会把协程错配到另一路）",
            hostCode.hasSnippet("StagedDeletionPerItemEffect(") &&
                hostCode.hasSnippet("onItemElapsed = { commitVideoDelete(it) }"),
        )
    }

    /**
     * 撤销窗口时长**唯一真源** = `UndoPlaceholderBar.kt` 的 `UndoPlaceholderWindowMs = 3_500L`
     * （用户裁决：统一 3.5 秒，与面板 `animateContentSize` 同一节奏）。
     *
     * 判据两态可分：常量改回 `4_000L` → 红；进度线的 `tween` 丢掉常量、抄一份 raw 毫秒 → 红。
     */
    @Test
    fun undoWindowIsThreeAndAHalfSecondsAndSingleSourced() {
        assertTrue(
            "撤销窗口必须统一 3.5 秒（进度线、三处宿主的 delay、文案说明全指它）。实测 " +
                Regex("UndoPlaceholderWindowMs\\s*=\\s*\\S+").find(placeholderBar)?.value,
            placeholderBar.hasSnippet("internal const val UndoPlaceholderWindowMs = 3_500L"),
        )
        assertTrue(
            "进度线的时长必须引用同一常量（`durationMillis = UndoPlaceholderWindowMs.toInt()`）：" +
                "抄一份 raw 毫秒后，进度线与落地时机就会各走各的",
            placeholderBar.hasSnippet("durationMillis = UndoPlaceholderWindowMs.toInt()"),
        )
        for ((name, src) in listOf(
            "ControlDrawerPanel.kt" to panel,
            "InspectionPage.kt" to inspection,
            "MainActivity.kt" to mainActivity,
        )) {
            assertTrue(
                "$name 的撤销窗口计时必须引用 UndoPlaceholderWindowMs，不得留 raw 毫秒副本",
                !src.hasSnippet("4_000") && !src.hasSnippet("4000"),
            )
        }
    }

    /**
     * 视频删除的撤销入口**只准有一处**（行内占位条）：面板底部反馈行不得再挂「撤销」。
     *
     * 两处入口并存时，用户点哪一处都只算一次撤销，另一处在窗口内仍可点 → 第二次点击会落到
     * 「已恢复」或空动作上（机械上像 bug）。`panelMessage` 机制本身仍服务其它消息
     * （如 `onClearLoop` 的「清除全部循环」），这里只针对视频删除这一条路径。
     */
    @Test
    fun videoDeleteDropsThePanelUndoEntry() {
        val hostCode = stripLineComments(mainActivity)
        val request = functionBody(hostCode, "requestVideoDelete")
        val landing = functionBody(hostCode, "deleteVideoSlot")
        assertTrue(
            "删除路径（当帧段 + 落地段）都不得再写 `panelMessageAction = \"撤销\"` 或塞 `pendingLoopUndo`：" +
                "撤销入口已由行内占位条承接，两处并存时第二次点击会凭空冒出一条「已恢复」：" +
                "request=$request landing=$landing",
            !request.hasSnippet("pendingLoopUndo") &&
                !landing.hasSnippet("pendingLoopUndo") &&
                !request.hasSnippet("action = \"撤销\"") &&
                !landing.hasSnippet("action = \"撤销\""),
        )
        val undo = functionBody(hostCode, "undoVideoDelete")
        assertTrue(
            "「已删除视频 N / 已恢复视频 N」这类文案必须已从删除路径移除（用户裁决：行内占位条本身就是反馈，" +
                "再写一条面板反馈属于重复信息）：实测 request=$request undo=$undo",
            !request.hasSnippet("已删除视频") &&
                !request.hasSnippet("已恢复视频") &&
                !undo.hasSnippet("已删除视频") &&
                !undo.hasSnippet("已恢复视频"),
        )
        assertTrue(
            "删除路径的守门提示仍要写进「视频列表」组（否则渲染到别的折叠组、收起时看不到）：实测：$request",
            request.hasSnippet("至少保留") && request.hasSnippet("PanelMessageSection.VIDEO_LIST"),
        )
        assertTrue(
            "面板反馈行的「撤销」暂存（`pendingLoopUndo`）已随整卡矮条**整块删除**：删除类撤销只准存在于" +
                "占位条里（行内 / 整卡）。任何写入点再塞 `pendingLoopUndo` 或写 `panelMessageAction = \"撤销\"`，" +
                "都会与整卡矮条并存 → 窗口内第二次点击凭空冒出一条「已恢复」",
            !stripComments(hostCode).hasSnippet("pendingLoopUndo") &&
                !stripComments(hostCode).hasSnippet("panelMessageAction = \"撤销\""),
        )
    }

    /**
     * ① 项目库会话行：确认弹窗整块删除，点「删除」只进暂存（宿主 `sessionStore` / `sessionRevision` 不动）。
     *
     * 为什么是源码门：「点删除那一帧磁盘到底动没动」在行为门里够不到——`sessionStore` 与
     * `sessionRevision` 都长在 `MainActivity` 上，行为门只能装 `HomeScreen`（它拿到的是两个回调）。
     * 两种写法都编译得过：一种只暂存、一种当帧真删；只有调用链的源码判定拦得住。
     */
    @Test
    fun sessionDeleteRemovesTheRowAndUndoesFromTheBottomNotice() {
        val home = stripLineComments(homeScreen)
        val hostCode = stripLineComments(mainActivity)
        assertTrue(
            "「删除会话？」确认弹窗与 `deleteVisible` 状态必须整块删除（不留悬空引用）",
            !home.hasSnippet("deleteVisible") && !home.hasSnippet("删除会话？"),
        )
        val rowCode = functionBody(home, "ProjectRow")
        assertTrue(
            "会话行不再原地塌成占位矮条（用户 2026-12-01 选「方向二」：与视频删除同一套，行立即消失）：" +
                "行体里不该再有 UndoPlaceholderSlot 或「已删除会话」",
            !rowCode.hasSnippet("UndoPlaceholderSlot(") && !rowCode.hasSnippet("已删除会话"),
        )
        assertTrue(
            "行内不得再有长按动作（用户 2026-10-31 拍板「按长不保留」，行尾 ⋮ 是唯一菜单入口）",
            !rowCode.hasSnippet("onLongClick") && !rowCode.hasSnippet("combinedClickable("),
        )
        assertTrue(
            "行菜单里的「删除」只能请求宿主（`onRequestDelete()`）",
            rowCode.hasSnippet("onRequestDelete()"),
        )
        assertTrue(
            "待删项必须在**列表输入处**就滤掉（行立即消失）；只靠渲染层隐藏会让行数不变、空态不出现。" +
                "实测宿主：$hostCode",
            hostCode.hasSnippet("sessions = homeSessions.filterNot { it.id in pendingSessionDeletes }"),
        )
        assertTrue(
            "首页必须拿到批次提示与整批撤销回调",
            hostCode.hasSnippet("sessionDeleteNotice = sessionDeleteNotice") &&
                hostCode.hasSnippet("onUndoSessionDeletes = ::undoSessionDeletes"),
        )
        assertTrue(
            "底部提示必须是「已删除 N 个会话 · 撤销」（与视频那条同一句式）",
            home.hasSnippet("已删除 ") &&
                home.hasSnippet("个会话") &&
                home.hasSnippet("showActionReplacing(") &&
                home.hasSnippet("actionLabel = \"撤销\""),
        )
        val request = functionBody(hostCode, "requestSessionDelete")
        val undo = functionBody(hostCode, "undoSessionDeletes")
        val commit = functionBody(hostCode, "commitSessionDeletes")
        assertTrue(
            "点删除只准进暂存并起提示：`sessionStore` 与 `sessionRevision` 在当帧段都必须原样不动。" +
                "实测：$request",
            request.hasSnippet("sessionDeletions.stage(session.id)") &&
                request.hasSnippet("SessionDeleteNotice(") &&
                !request.hasSnippet("sessionStore.delete") &&
                !request.hasSnippet("sessionRevision"),
        )
        assertTrue(
            "撤销＝整批摘回（磁盘与 sessionRevision 从未改动）。实测：$undo",
            undo.hasSnippet("sessionDeletions.clear()") &&
                undo.hasSnippet("sessionDeleteNotice = null") &&
                !undo.hasSnippet("sessionStore.delete") &&
                !undo.hasSnippet("sessionRevision"),
        )
        assertTrue(
            "窗口走满才整批落地：`sessionStore.delete(...)` 与 `sessionRevision++` 各一次、都在 commit 段。" +
                "实测：$commit",
            commit.hasSnippet("sessionStore.delete(it)") && commit.hasSnippet("sessionRevision++"),
        )
        assertTrue(
            "计时必须**一批一个窗口**（键取「有无暂存」），否则连删多个时每条各自计时、提示计数对不上。" +
                "2026-12-03 起该窗口由 StagedDeletionBatchEffect 提供（键就是 pending.isNotEmpty()）",
            hostCode.hasSnippet("StagedDeletionBatchEffect(") &&
                hostCode.hasSnippet("onBatchElapsed = { commitSessionDeletes() }"),
        )
    }

    /**
     * ③ 整卡占位条：点「清除全部预设并退出循环」当帧不清空、不退出循环，列表区被一条 32dp 矮条替代。
     *
     * 判据两态可分：当帧就 `loopRanges = emptyList()` → 红；N 用 `loopRanges.size` 现算 → 红
     * （行为门 `UndoPlaceholderLoopClearCardTest` 用「快照 3 / 列表 2」把 N 这一条也量了一遍）。
     */
    @Test
    fun loopClearCardStagesThenCommitsAndReplacesTheList() {
        val panelCode = stripLineComments(panel)
        val hostCode = stripLineComments(mainActivity)
        val request = functionBody(hostCode, "requestLoopClear")
        val undo = functionBody(hostCode, "undoLoopClear")
        val commit = functionBody(hostCode, "commitLoopClear")
        assertTrue(
            "点清空必须**只进暂存**（`loopRanges` 整体快照）：当帧不得清空、不得退出循环、不得落盘——" +
                "窗口内数据原样，撤销才不需要恢复逻辑。实测：$request",
            request.hasSnippet("loopClearDeletion.stage(loopRanges)") &&
                !request.hasSnippet("loopRanges = emptyList()") &&
                !request.hasSnippet("activeLoopIndex = -1") &&
                !request.hasSnippet("saveSession()"),
        )
        assertTrue("撤销＝丢快照（数据从未改动）。实测：$undo", undo.hasSnippet("loopClearDeletion.clear()"))
        assertTrue(
            "窗口走满才真正清空并退出循环（沿用原 `onClearLoop` 的落地动作：清空 + activeLoopIndex=-1 + " +
                "saveSession）。实测：$commit",
            commit.hasSnippet("loopRanges = emptyList()") &&
                commit.hasSnippet("activeLoopIndex = -1") &&
                commit.hasSnippet("saveSession()"),
        )
        assertTrue(
            "接线必须走 requestLoopClear（点击回调里直接清空就等于没有撤销窗口），并把快照条数与整卡" +
                "撤销回调喂给面板",
            hostCode.hasSnippet("onClearLoop = ::requestLoopClear") &&
                hostCode.hasSnippet("pendingLoopClearCount = loopClearDeletion.pending.firstOrNull()?.size ?: 0") &&
                hostCode.hasSnippet("onUndoLoopClear = ::undoLoopClear"),
        )
        assertTrue(
            "整卡暂存必须有常驻计时（同 delay(UndoPlaceholderWindowMs) 家族），否则窗口走满也不会落地",
            hostCode.hasSnippet("onBatchElapsed = { commitLoopClear() }") && hostCode.hasSnippet("loopClearDeletion.drain()"),
        )
        assertTrue(
            "循环组列表区必须被矮条替代（`pendingLoopClearCount > 0` 分支），且文案 N 取**宿主快照**：" +
                "用 `loopRanges.size` 现算会印错数（窗口内 loopRanges 原样未动）",
            panelCode.hasSnippet("\"已清除 \$pendingLoopClearCount 个循环预设\"") &&
                panelCode.hasSnippet("if (pendingLoopClearCount > 0)") &&
                !panelCode.hasSnippet("loopRanges.size} 个循环预设"),
        )
        assertTrue(
            "面板必须把这两条接进来（漏接会编译失败；这里顺带锁住参数名，防改成默认值静默拿默认）",
            panelCode.hasSnippet("pendingLoopClearCount: Int") && panelCode.hasSnippet("onUndoLoopClear: () -> Unit"),
        )
    }
}
