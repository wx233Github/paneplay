package com.paneplay.feature.player

import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import com.paneplay.stripXmlComments
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 播放页的**接线**门（源码级）。
 *
 * 为什么必须源码判：这一页的绝大部分行为都发生在「异步顺序」与「Activity 生命周期」里 ——
 * 元数据要不要先于建播放器、什么时候请求转向、退出时先交表面还是先 release、返回链有没有
 * 这枚分支，**全都编译得过**，而错一处的表现分别是「转两次屏」「返回直接退出 App」
 * 「解码器往正在解绑的表面里写」。行为门只能装到「播放器就绪之前」那一态。
 *
 * 每条判据都能区分两态（反向实验见各 message）。
 */
class PlayerWiringTest {
    /**
     * 播放页的**行为**已按既有约定搬到 `MainActivityPlayer.kt`（状态仍留在 MainActivity）。
     * 故判据在这两个文件上合并搜索 —— 只读 MainActivity 会让搬家后的门指向空处
     * （函数找不到 → 假红；`contains` 类断言更糟：会静默变成恒假/恒真）。
     */
    private val main = File("src/main/java/com/paneplay/MainActivity.kt").readText() +
        "\n" + File("src/main/java/com/paneplay/MainActivityPlayer.kt").readText()
    private val screen = File("src/main/java/com/paneplay/feature/player/PlayerScreen.kt").readText()
    private val layer = File("src/main/java/com/paneplay/feature/player/PlayerGestureLayer.kt").readText()
    private val zoomState = File("src/main/java/com/paneplay/feature/player/PlayerZoomState.kt").readText()
    private val service = File("src/main/java/com/paneplay/feature/player/PlaybackService.kt").readText()
    private val moreMenu = File("src/main/java/com/paneplay/feature/player/PlayerMoreMenu.kt").readText()
    private val filter = File("src/main/java/com/paneplay/feature/player/VideoFilter.kt").readText()
    private val panel = File("src/main/java/com/paneplay/feature/player/PlayerPanel.kt").readText()
    private val comparison = File(
        "src/main/java/com/paneplay/feature/compare/ComparisonDisplaySurface.kt",
    ).readText()
    private val capsule = File(
        "src/main/java/com/paneplay/feature/player/PlayPauseCapsule.kt",
    ).readText()
    private val progress = File(
        "src/main/java/com/paneplay/feature/player/PlaybackProgress.kt",
    ).readText()
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val queue = File(
        "src/main/java/com/paneplay/feature/player/PlayerQueue.kt",
    ).readText()

    /**
     * 打开顺序：**先读元数据 → 再定方向 → 再接播放器与表面**。
     *
     * R19 之后播放器本体住在后台服务里，这里连的是 `MediaController`：判据从「先于 createExoPlayer」
     * 变成「先于 connectPlayerController」，但**为什么仍是这个顺序没变** ——
     * 元数据同时决定转向与表面类型。
     *
     * 反向实验（把 `playerMetadata = metadata` 挪到连接之后）→ 本条红。
     */

    /**
     * 滤镜的**跨层接线**：界面发命令、服务挂效果链。
     *
     * 三件都是编译器管不到的：
     * ① `setVideoEffects` 是 **ExoPlayer 独有的 API**，而播放页拿到的是 `MediaController`
     *    （`Player` 接口）—— 界面侧根本没有可调用的对象，谁把效果链挂到真播放器上必须显式接线；
     * ② 自定义命令的**动作名必须带包名**（裸名会与其它应用撞名，而撞名时系统只静默不投递）；
     * ③ 恒等时必须**摘掉**效果（回空表），不是"挂一条 no-op" —— 后者同样让播放器走 GL 合成路径。
     */
    @Test
    fun filterIsAppliedInsideTheServiceBecauseTheUiOnlyHoldsAController() {
        val serviceCode = stripComments(service)
        assertTrue(
            "效果链必须挂在服务里的 ExoPlayer 上（37 之后挂/摘都要经共用判定，" +
                "所以这里判「调用了 setVideoEffects」而不是某一行字面量 —— 字面量判据会挡着正确的重构）",
            serviceCode.hasSnippet("setVideoEffects(") &&
                serviceCode.hasSnippet("VideoFilterEffects.build(settings)"),
        )
        assertTrue(
            "自定义命令的动作名必须带包名",
            serviceCode.hasSnippet("com.paneplay.action.SET_VIDEO_FILTER"),
        )
        assertTrue(
            "必须实现 onCustomCommand 才能收到界面发来的参数",
            serviceCode.hasSnippet("override fun onCustomCommand("),
        )
        assertTrue(
            "必须把自定义命令声明进会话可用命令（否则 controller 发不出去）",
            serviceCode.hasSnippet("setAvailableSessionCommands("),
        )

        val mainCode = stripComments(main)
        assertTrue(
            "界面侧改参数要即时发命令（否则面板改了画面不动）",
            mainCode.hasSnippet("sendCustomCommand(") &&
                mainCode.hasSnippet("PlaybackService.filterCommand()"),
        )
        assertTrue(
            "连上控制器后要把当前参数同步过去（否则进播放页时用的是默认值），" +
                "且必须**带上开播前读到的动态范围** —— 发命令时还没 prepare，服务侧拿不到 videoFormat，" +
                "只靠轨道自查会把杜比视界漏过去（真机实测：DV 接进 GL 合成后颜色不对甚至播不了）",
            mainCode.hasSnippet("PlaybackService.filterArgs(videoFilterSettings, playerMetadata?.dynamicRange)"),
        )
        assertTrue(
            "服务侧挂链前必须走共用判定，且**没挂过就一个 API 都别调**（空表同样会走到渲染器）",
            stripComments(service).hasSnippet("filterEffectsAllowed(settings, dynamicRange, exo.videoFormat)") &&
                stripComments(service).hasSnippet("if (!allowed && !filterAttached) return"),
        )
        assertTrue(
            "恒等必须回空表",
            stripComments(filter).hasSnippet("if (safe.isIdentity) return emptyList()"),
        )
    }

    @Test
    fun metadataIsResolvedBeforeThePlayerAndSurfaceAreCreated() {
        val open = functionBody(main, "openSingleVideo")
        val dataAt = open.indexOf("playerMetadata = metadata")
        val connectAt = open.indexOf("connectPlayerController(")
        assertTrue("打开流程必须写回元数据", dataAt >= 0)
        assertTrue("打开流程必须连播放器（R19 起是连服务，不是自己建）", connectAt >= 0)
        assertTrue(
            "元数据必须**先于**连播放器：它同时决定转向与表面类型（SDR→TextureView / 非 SDR→SurfaceView），" +
                "表面类型后改要多重建一次 View（黑一下）",
            dataAt < connectAt,
        )
        assertTrue(
            "异步读元数据后必须核对请求代际（URI 与目的地都要对）：期间用户可能已经返回或点了另一支",
            open.hasSnippet("if (playerRequest?.uri != uri || appDestination != AppDestination.PLAYER) return@launch"),
        )
        assertTrue(
            "必须用工作区那份 `mediaItemFor` 挂媒体（它按容器写好 mimeType，TS 与杜比视界就靠这一步）",
            main.hasSnippet("mediaItemFor(uri).buildUpon()"),
        )
    }

    /** 转向**只请求一次**：读不到元数据时不请求，否则会先横再竖转两次。 */
    @Test
    fun orientationIsRequestedOnlyAfterTheAspectRatioIsKnown() {
        val open = functionBody(main, "openSingleVideo")
        val portraitAt = open.indexOf("playerVideoIsPortrait = metadata")
        val rotateAt = open.indexOf("applyOrientation(AppDestination.PLAYER)")
        assertTrue("必须记下「是不是竖屏视频」", portraitAt >= 0)
        assertTrue("必须为播放页请求过转向", rotateAt >= 0)
        assertTrue(
            "转向只能在拿到比例之后请求：先请求再改会转两次（用户看到「先横过去再竖回来」）",
            portraitAt < rotateAt,
        )
        assertTrue(
            "播放页的转向必须按视频比例分流（竖屏视频进竖屏、横屏进横屏）",
            functionBody(main, "applyOrientation").hasSnippet("forDestination == AppDestination.PLAYER") &&
                main.hasSnippet("playerVideoIsPortrait == true"),
        )
    }

    /** 退出：存进度 → 复位方向与系统栏 → **等表面交回去再** release。 */
    @Test
    fun closingSavesProgressResetsWindowAndReleasesAfterHandingBackTheSurface() {
        val close = functionBody(main, "closeSingleVideo")
        assertTrue(
            "退出必须把播放进度写回最近播放（阶段 9 起与「退到后台」共用同一份 `savePlayerProgress`）",
            close.hasSnippet("savePlayerProgress("),
        )
        assertTrue(
            "进度回写的实体落在 `savePlayerProgress` 里：两处调用同一份，字段集合不会漂移",
            functionBody(main, "savePlayerProgress").hasSnippet("recentVideoStore.record("),
        )
        assertTrue("退出必须复位方向（否则首页留在横屏）", close.hasSnippet("applyOrientation(AppDestination.PROJECTS)"))
        assertTrue("退出必须恢复系统栏", close.hasSnippet("setSystemBarsHidden(false)"))
        assertTrue(
            "释放播放器必须等组合跑完这一帧（组合先把 PlayerView 拆掉、onRelease 里 pv.player = null 跑完）：" +
                "顺序反了就是解码器往正在解绑的表面里写",
            close.hasSnippet("mainHandler.post") && close.hasSnippet("player.release()"),
        )
        assertFalse(
            " 这里的等一帧**不得用 withFrameNanos**：它要求协程上下文带 MonotonicFrameClock，" +
                "而 lifecycleScope 没有 —— 真机上每次退出播放页都抛 IllegalStateException" +
                "（现象是返回即崩溃、用户看到的就是直接退出 App）。" +
                "本门第一版恰好把这个写法断言成了必须有，是反向的教训，故现在反过来禁掉它。",
            // 负向断言必须先剥注释：这段代码的注释里就写着「不能用 withFrameNanos」
            stripComments(close).hasSnippet("withFrameNanos"),
        )
        assertTrue(
            "位置要在 release **之前**取（released 的播放器读位置没有意义）",
            close.indexOf("player?.currentPosition") < close.indexOf("player.release()"),
        )
    }

    /** 沉浸全屏由当前控制器的实际播放状态驱动。 */
    @Test
    fun immersiveFullScreenHidesAndRestoresSystemBars() {
        assertTrue(
            "进页、连接控制器和当前控制器的播放状态变化都更新系统栏，转屏不接管",
            functionBody(main, "openSingleVideo").hasSnippet("updatePlayerSystemBars()") &&
                functionBody(main, "connectPlayerController").hasSnippet("updatePlayerSystemBars()") &&
                functionBody(main, "onIsPlayingChanged").hasSnippet("if (host.playerInstance === player) host.updatePlayerSystemBars()") &&
                functionBody(main, "updatePlayerSystemBars").hasSnippet("setSystemBarsHidden(!playerControlsVisible)") &&
                !functionBody(main, "onConfigurationChanged").hasSnippet("updatePlayerSystemBars"),
        )
        val impl = functionBody(main, "setSystemBarsHidden")
        assertTrue("必须真的 hide 系统栏，不是只调图标明暗", impl.hasSnippet("controller.hide("))
        assertTrue("退页要能恢复", impl.hasSnippet("controller.show("))
        assertTrue(
            "必须设 systemBarsBehavior：否则用户从边缘划入叫不出系统栏（等于把自己锁在全屏里）",
            impl.hasSnippet("BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE"),
        )
    }

    /** 返回链：播放页必须有分支，且排在 `else -> finish()` **之前**。 */
    @Test
    fun backChainHandlesThePlayerPageBeforeFallingThroughToFinish() {
        assertTrue(
            "返回链必须有一枚播放页分支：漏了会落到 `else -> finish()`，按返回**直接退出 App**",
            main.hasSnippet("appDestination == AppDestination.PLAYER -> closeSingleVideo()"),
        )
        // 判据必须在**剥掉注释**的源码上算：这枚分支旁边那句注释本身就写着
        // 「必须排在 `else -> finish()` 之前」，拿原文比索引会命中注释里的字面量
        // （第一版就是这么假红的，而且是同一个测试里的第二次同类假红）。
        val code = stripComments(main)
        val backAt = code.indexOf("val performBack")
        assertTrue("必须能定位到 performBack", backAt >= 0)
        val branchAt = code.indexOf("appDestination == AppDestination.PLAYER -> closeSingleVideo()", backAt)
        val finishAt = code.indexOf("else -> finish()", backAt)
        assertTrue(
            "播放页分支必须落在 performBack 的 `else -> finish()` 之前（实测 branch=$branchAt finish=$finishAt）",
            branchAt in backAt until finishAt,
        )
        assertTrue(
            "开启了「返回预测」时播放页也要能返回（工作区那条预测返回链只认 isCompareWorkbench）",
            main.hasSnippet("appDestination == AppDestination.PLAYER && !settingsOpen"),
        )
    }

    /** 导航与生命周期：组合条件、恢复守卫、销毁释放。 */
    @Test
    fun navigationAndLifecycleWireThePlayerPageCorrectly() {
        assertTrue(
            "CompareScreen 的组合条件必须按**比较工作台**判，不能用 `!= PROJECTS`：" +
                "后者会把播放页也算进来，两套视频表面同窗口",
            main.hasSnippet("selectedUris.size >= 2 && appDestination.isCompareWorkbench"),
        )
        assertTrue(
            "播放页不可从 instance state 恢复（播放器与入参都是进程内的，复原出来是空转黑页）",
            main.hasSnippet("?.takeIf { it != AppDestination.PLAYER }"),
        )
        assertTrue(
            "onDestroy 必须释放播放页那只私有播放器（它不在 `players` 里，漏了解码器会活过 Activity）",
            functionBody(main, "onDestroy").hasSnippet("teardownPlayerInstance()"),
        )
        assertTrue(
            "播放页必须真的被组合出来（只写状态不画页面 = 点了没反应）",
            main.hasSnippet("if (appDestination == AppDestination.PLAYER) {") && main.hasSnippet("PlayerScreen("),
        )
    }

    /** 视频表面的纪律与工作区同源，且**不登记**进工作区表面注册表。 */
    @Test
    fun surfaceDisciplineMatchesTheWorkspace() {
        assertTrue(
            "必须开 Compose 表面同步开关（SurfaceView 旋转/布局变化的官方兜底）",
            screen.hasSnippet("setEnableComposeSurfaceSyncWorkaround(true)"),
        )
        assertTrue(
            "销毁时必须先与 player 断绑（旧表面的销毁回调会把 surface 清成 null）",
            screen.hasSnippet("view.player = null"),
        )
        assertTrue("全屏播放用「适配」，不做裁剪", screen.hasSnippet("RESIZE_MODE_FIT"))
        assertTrue(
            "必须关掉 media3 自带控制器：本页有自己的控件层，两套同框会重叠",
            screen.hasSnippet("useController = false"),
        )
        assertTrue(
            " 不得登记进 WorkspaceSurfaceRegistry：那套是工作区与检查页抢同一批 player 的归还协议，" +
                "本页的播放器私有且退出即 release（判据剥注释：KDoc 里的反例说明不算代码）",
            !stripComments(screen).hasSnippet("WorkspaceSurfaceRegistry"),
        )
        assertTrue(
            "表面类型必须按动态范围选，未知时回落 TextureView（工作区踩过「null 算成非 SDR」）",
            screen.hasSnippet("metadata?.dynamicRange?.let { it != VideoDynamicRange.SDR } == true"),
        )
    }

    /**
     * 手势层接线（阶段 7）。
     *
     * 编译管不住的三态：判据各写一份（灵敏度/半屏/缩放态优先级漂移）／长按收尾没有独立出口
     * （`onLongPress` 之后不会再有回调，漏了 hold-end 会让速度与静音**永久**残留）／
     * 音量有两个写入点互相覆盖。
     */
    @Test
    fun gestureLayerIsWiredAndKeepsSingleSourcesOfTruth() {
        assertTrue(
            "宿主必须把设置、亮度与长按倍速喂给播放页（漏传 → 手势全走默认关，等于没有手势）",
            main.hasSnippet("gestures = gestureSettings") &&
                main.hasSnippet("onBrightnessChange = ::applyBrightness") &&
                main.hasSnippet("holdSpeed = holdSpeed"),
        )
        assertTrue("播放页必须真的组合手势层", screen.hasSnippet("PlayerGestureLayer("))
        assertTrue(
            "手势判据必须走 `PlayerGesturePolicy`（灵敏度、半屏、缩放态优先、双击分区各自一份会漂移）",
            layer.hasSnippet("PlayerGesturePolicy.verticalSide(") &&
                layer.hasSnippet("PlayerGesturePolicy.brightnessAfter(") &&
                layer.hasSnippet("PlayerGesturePolicy.volumePercentAfter(") &&
                layer.hasSnippet("PlayerGesturePolicy.doubleTapAction(") &&
                layer.hasSnippet("PlayerGesturePolicy.seekTargetMs(") &&
                layer.hasSnippet("PlayerGesturePolicy.shouldEnterHold("),
        )
        assertTrue(
            "灵敏度常数只准有一份（在 policy 里）：手势层自己再写一个 0.8 就会与工作区漂移",
            !stripComments(layer).hasSnippet("0.8f") && PlayerGesturePolicy.VERTICAL_FULL_SWEEP == 0.8f,
        )
        assertTrue(
            "长按收尾必须另挂 pointerInput 等抬手 + try/finally 兜底（持按中控件离组会取消手势协程）",
            layer.hasSnippet("pointerInput(holdActive)") &&
                layer.hasSnippet("try {") &&
                layer.hasSnippet("} finally {") &&
                layer.hasSnippet("latestTargets.onHoldEnd()"),
        )
        assertTrue(
            "音量只能有一个写入出口（长按静音也走它）：两处各写一次会互相覆盖，长按结束后音量是错的",
            screen.hasSnippet("player?.volume = if (holdActive) 0f else volumePercent / 100f"),
        )
        assertTrue(
            "长按倍速同样收在一处（开始提速、抬手回落到用户选的倍速）：两处各写一次会互相覆盖",
            screen.hasSnippet("player?.setPlaybackSpeed(if (holdActive) holdSpeed else playbackSpeed)"),
        )
        assertTrue(
            " 不得写全局 isMuted（用户可见且随会话存档持久化）：本页用私有播放器的音量表达静音",
            !stripComments(screen).hasSnippet("isMuted"),
        )
        assertTrue(
            "手势提示必须复用工作区那份生命周期实现（手势中常显、抬手延时收）",
            screen.hasSnippet("GestureFlashLifetime(clock = flashClock)") &&
                screen.hasSnippet("GestureFlashRecycler("),
        )
    }

    /**
     * 双指缩放与平移（真机第 11/13 条报障后的重做，2026-10-03）。
     *
     * 编译管不住的三态，每一条都对应一个真机症状：
     * ① 挂了 `Modifier.transformable` → 「双指缩放时灵时不灵、放大后单指平移纹丝不动」
     *    （它的取消判据是 `event.changes.fastAny { it.isConsumed }`，而本层单指拖动在越过 slop 后
     *    会 consume，单指只要先动过一拍，整个捏合就被判 canceled）；
     * ② 多指观察层只写标志、不真的 consume → 「双指缩放又没屏蔽其他手指」
     *    （`detectDragGestures` 的取消同样依赖被 consume，不抢就只有标志晚一拍）；
     * ③ 宿主不接 `onZoomGesture`／不接限位 → 手势层发了没人管，或能把画面拖出框外露出底色。
     */
    @Test
    fun pinchZoomIsSelfBuiltAndConsumesBeforeTheSingleFingerDrag() {
        val code = stripComments(layer)
        assertTrue(
            "缩放手势必须自建（`calculateZoom` + `calculatePan`）：" +
                "挂 `Modifier.transformable` 会被本层单指拖动的 consume 判成 canceled",
            code.hasSnippet("event.calculateZoom()") && code.hasSnippet("event.calculatePan()"),
        )
        assertFalse(
            " 不得再挂 `Modifier.transformable`（真机第 11/13 条报障的根因，见方法注释）",
            code.hasSnippet("transformable"),
        )
        assertTrue(
            "缩放层必须复用工作区那份消费判据 `VideoZoomPolicy.shouldConsumeGesture`：" +
                "另写一套「两指或已放大」的判断会与工作区漂移",
            code.hasSnippet("VideoZoomPolicy.shouldConsumeGesture("),
        )
        assertTrue(
            "多指时观察层必须**真的 consume**（只写标志不消费，单指拖动不会取消，" +
                "捏合期间画面还在跑亮度/音量）",
            functionBody(layer, "PlayerGestureLayer").let { body ->
                body.hasSnippet("if (multi) {") &&
                    body.substringAfter("if (multi) {").hasSnippet("it.consume()")
            },
        )
        assertTrue(
            "缩放限位必须走共用纯函数（`clampOffset` 在 scale==1 时返回 Zero，捏回原大小自动居中）",
            zoomState.hasSnippet("VideoZoomPolicy.clampOffset(") &&
                zoomState.hasSnippet("VideoZoomPolicy.clampScale("),
        )
        assertTrue(
            "宿主与手势层必须共用**同一份**缩放态：`PlayerZoomState` 是引用型 holder，" +
                "用两个 Float 形参会带来一拍的快照窗口 —— 放大后的单指位移会被判成亮度/音量" +
                "（真机两次报「放大后拖不动/松手像断触」都落在这一拍）",
            screen.hasSnippet("val zoom = remember { PlayerZoomState() }") &&
                screen.hasSnippet("zoom = zoom,") &&
                layer.hasSnippet("zoom: PlayerZoomState,"),
        )
        assertTrue(
            " 宿主不得再自留一份缩放态（两份状态就是那个快照窗口本身）",
            !stripComments(screen).hasSnippet("var zoomScale by remember") &&
                !stripComments(screen).hasSnippet("var zoomOffset by remember"),
        )
        assertTrue(
            "平移限位必须用**手势层自己的** size：宿主上报的尺寸副本晚一拍或被漏掉时，" +
                "`clampOffset(boxWidth = 0)` 会把平移余量算成 0（症状是「放大看得见、就是拖不动」）",
            layer.hasSnippet("boxWidth = size.width.toFloat()") &&
                layer.hasSnippet("boxHeight = size.height.toFloat()"),
        )
        assertTrue(
            "捏合必须真的写进共用缩放态（只读不写 = 手势层拿不到任何结果）",
            layer.hasSnippet("zoom.applyGesture("),
        )
    }

    /**
     * 进度条与 seek 预览接线（阶段 7 下半段 / R17）。
     *
     * 编译管不住的三态：预览另起一条管线（第二份 worker/缓存/代际号会漂移）／
     * 点击也弹预览（规则明写点击直接 seek）／弹窗 offset 用窗口绝对坐标（随父容器整体偏移）。
     */
    @Test
    fun seekBarReusesTheSharedPreviewPipelineAndKeepsTheTapDragSplit() {
        assertTrue(
            "宿主必须喂 seekTargets 与预览帧（漏了就没有预览，也会让提交无处可去）",
            main.hasSnippet("seekTargets = PlayerSeekTargets(") && main.hasSnippet("preview = sourceSeekPreview"),
        )
        val preview = File("src/main/java/com/paneplay/MainActivitySeekPreview.kt").readText()
        // 判据必须**限定在播放页那个函数体里**：同一文件里工作区的 `previewSourceSeek` 也有
        // 一模一样的「查缓存 + 投递」两行，拿整个文件判会被它满足（第一版就是这么逃逸的）。
        val playerPreview = functionBody(preview, "previewPlayerSeek")
        assertTrue(
            "预览必须复用工作区那条链路（同一个 channel + 同一份缓存），不得另起一条管线",
            playerPreview.hasSnippet("seekPreviewRequests.trySend(") &&
                playerPreview.hasSnippet("seekPreviewCache.get(SeekPreviewKey.from("),
        )
        assertTrue(
            "缓存命中必须立即显示（拖过的位置秒出预览，不等异步提取）",
            playerPreview.hasSnippet("?.let { sourceSeekPreview = it }"),
        )
        assertTrue(
            "提交必须真的 seek 到目标，并作废在途预览（代际号 +1）",
            functionBody(preview, "commitPlayerSeek")
                .let { it.hasSnippet("playerInstance?.seekTo(positionMs.coerceAtLeast(0L))") && it.hasSnippet("seekGestureId += 1L") },
        )
        assertTrue(
            "点击与拖动的区分必须走 `PlayerSeekDragSession`（写在回调里就只测得到症状）",
            screen.hasSnippet("PlayerSeekDragSession()") &&
                screen.hasSnippet("seekSession.onValueChanged(target)") &&
                screen.hasSnippet("seekSession.finish()?.let(seekTargets.onCommit)"),
        )
        assertTrue(
            "位置↔比例的换算必须走 `PlayerSeekPolicy`（各自一份会在时长未知时各算各的）",
            screen.hasSnippet("PlayerSeekPolicy.positionForFraction(") &&
                screen.hasSnippet("PlayerSeekPolicy.fractionFor("),
        )
        assertTrue(
            "预览弹窗坐标必须走 `PlayerSeekPolicy.previewPopupOffset`（它负责减父容器原点）",
            screen.hasSnippet("PlayerSeekPolicy.previewPopupOffset(") &&
                screen.hasSnippet("rootOrigin = it.boundsInWindow().topLeft"),
        )
        assertTrue(
            "拖到一半离场必须收掉预览（不收就留给下一页一个半开的弹窗）",
            screen.hasSnippet("if (seekSession.active) seekTargets.onCancel()"),
        )
    }

    /**
     * 画中画接线（阶段 8 / R18）。
     *
     * 编译管不住的四态：manifest 少了 `supportsPictureInPicture`（按钮点了抛异常）／
     * `configChanges` 少了 `smallestScreenSize`（进出 PiP 重建 Activity = 黑屏一闪 + 从零准备）／
     * 比例没夹（超宽视频直接崩）／首页也能进 PiP。
     */
    @Test
    fun pictureInPictureIsWiredAndScopedToThePlayerPage() {
        val manifest = stripXmlComments(File("src/main/AndroidManifest.xml").readText())
        assertTrue(
            "manifest 必须声明 supportsPictureInPicture，否则 enterPictureInPictureMode 抛异常",
            manifest.hasSnippet("android:supportsPictureInPicture=\"true\""),
        )
        assertTrue(
            "configChanges 必须含 smallestScreenSize：PiP 要求 Activity 自行处理它，" +
                "少了就会在进出 PiP 时重建 Activity —— 播放器与表面都住在里面，重建即黑屏一闪",
            manifest.hasSnippet("smallestScreenSize"),
        )
        val enter = functionBody(main, "enterPlayerPip")
        assertTrue(
            "进 PiP 必须先过 `PlayerPipPolicy.canEnterPip`（只有播放页 + 设备支持才进）",
            enter.hasSnippet("PlayerPipPolicy.canEnterPip("),
        )
        assertTrue(
            "比例必须经 `PlayerPipPolicy.aspectRatio` 夹取（超出 [0.4184, 2.39] 会抛 IllegalArgumentException）",
            main.hasSnippet("PlayerPipPolicy.aspectRatio(") && main.hasSnippet("fun MainActivity.pipRational()"),
        )
        assertTrue(
            "进出 PiP 的状态必须由 `onPictureInPictureModeChanged` 写入（唯一写入点）",
            functionBody(main, "onPictureInPictureModeChanged").hasSnippet("playerInPip = isInPictureInPictureMode"),
        )
        assertTrue(
            "自动进 PiP 也只在播放页开：进/出播放页各同步一次（不改回来会在首页按 Home 弹出空窗口）",
            functionBody(main, "syncPipAutoEnter").hasSnippet("appDestination == AppDestination.PLAYER") &&
                main.hasSnippet("syncPipAutoEnter()"),
        )
        assertTrue(
            "播放页必须按 PiP 状态收掉控件与手势（判据只走 policy，不各写一份）",
            screen.hasSnippet("PlayerPipPolicy.showsControls(inPictureInPicture)") &&
                screen.hasSnippet("PlayerPipPolicy.acceptsGestures(inPictureInPicture)"),
        )
        assertTrue(
            "宿主必须把 PiP 状态与入口喂给播放页，且设备不支持时不给目标（给了也点不动）",
            main.hasSnippet("inPictureInPicture = playerInPip") &&
                main.hasSnippet("pipTargets = if (pipSupported) {"),
        )
        assertTrue(
            "必须设 `setSourceRectHint` 并接上画面矩形的上报：不设的话系统只能从整屏缩放推进 PiP，" +
                "而 Lint 的 `PictureInPictureIssue` 正是在提醒 targetSdk ≥ 31 且声明 PiP 时两件事都要做",
            // 剥注释：`pipParams` 的 KDoc 里就写着 `setSourceRectHint`，不剥会被注释满足
            stripComments(main).hasSnippet("builder::setSourceRectHint") &&
                main.hasSnippet("onVideoBoundsChange = { rect ->") &&
                screen.hasSnippet(".onGloballyPositioned { pipTargets?.onVideoBoundsChange(it.boundsInWindow()) }"),
        )
        assertTrue(
            "周期回写必须先启动（控制器连上后）再谈取消，且退出与 onDestroy 都要停：" +
                "后台继续播放时只在 onStop 存一次，进程被回收会让恢复位置落后整段后台时长",
            // 认**调用点**而不是整个文件：函数定义本身也含 `startPlayerProgressSaver()`
            functionBody(main, "connectPlayerController").hasSnippet("startPlayerProgressSaver()") &&
                main.hasSnippet("MainActivity.PROGRESS_SAVE_INTERVAL_MS") &&
                functionBody(main, "closeSingleVideo").hasSnippet("stopPlayerProgressSaver()") &&
                functionBody(main, "teardownPlayerInstance").hasSnippet("stopPlayerProgressSaver()"),
        )
        assertTrue(
            "周期回写与 onStop 必须走同一条路径（`saveCurrentPlayerProgress`）：" +
                "两处各读一次位置与时长，字段集合迟早不一致",
            functionBody(main, "onStop").hasSnippet("saveCurrentPlayerProgress()") &&
                main.hasSnippet("fun MainActivity.saveCurrentPlayerProgress()"),
        )
    }

    /**
     * 后台播放接线（阶段 8 下半段 / R19）。
     *
     * 编译管不住的几态：服务自己建播放器（配置只修一处）／服务端复刻 Activity 偏好文件名
     * （改个类名静默换回默认解码方式）／控制器连了一半就退出（漏一个连着的会话 → 前台通知常挂）／
     * manifest 漏 `foregroundServiceType`（34+ 上 `startForeground` 直接抛 SecurityException）。
     */
    @Test
    fun backgroundPlaybackIsHostedByTheServiceAndSharesThePlayerFactory() {
        val service = File("src/main/java/com/paneplay/feature/player/PlaybackService.kt").readText()
        val manifest = stripXmlComments(File("src/main/AndroidManifest.xml").readText())

        // 2026-11-16：调用点加了 `diagnosticsTag = "single"`（单播路径的解码读数也走同一份
        // AnalyticsListener），所以判据放宽成「头两个实参必须还是共用工厂」的正则，允许后续具名参数。
        // 2026-11-17：硬解失败后要换软解重播，播放器改由 `createPlayer(mode)` 统一建（两处配置必须
        // 逐字一致），故判据改成「建播放器的那一处仍走共用工厂」+「首次创建用界面下发的档位」。
        assertTrue(
            "服务必须用共用的 `buildExoPlayer`：自己 new 一个 Builder 就是第二条配置来源 ——" +
                "工作区那条路的 OOM 修好了，它这条还挂着老参数（「只修一处」的典型）",
            Regex("""buildExoPlayer\(this,\s*mode,\s*diagnosticsTag""").containsMatchIn(service) &&
                service.hasSnippet("createPlayer(decoderModeProvider())"),
        )
        assertFalse(
            "服务里不得出现裸 `ExoPlayer.Builder(`",
            stripComments(service).hasSnippet("ExoPlayer.Builder("),
        )
        // 忽略空白再匹配：链式调用换行/缩进一变，字面匹配就会假红（而改动本身是对的）
        val compactService = stripComments(service).filterNot { it.isWhitespace() }
        // 判据写成「同一条链上三件事都在、且顺序对」，而不是整串字面量：
        // 链中间插一个 `.setCallback(...)`（滤镜命令需要）就会让整串匹配假红 —— 那是**改动正确却被判错**。
        // 要守的其实只有三件：服务持有会话、设了 session activity、链尾 build()。
        val chainStart = compactService.indexOf("MediaSession.Builder(this,exo)")
        val chainEnd = compactService.indexOf(".build()", chainStart)
        assertTrue("会话必须由服务持有并在同一处 build", chainStart >= 0 && chainEnd > chainStart)
        val chain = compactService.substring(chainStart, chainEnd)
        assertTrue(
            "会话必须**设了 session activity**（通知与锁屏控制的落脚点）：少了它编译照样过、播放照常，" +
                "唯独通知点不动",
            chain.hasSnippet(".setSessionActivity(openAppIntent())"),
        )
        assertTrue(
            "会话活动必须是显式 Immutable 的 PendingIntent（API 31+ 强制）",
            service.hasSnippet("FLAG_IMMUTABLE"),
        )
        assertTrue(
            "释放顺序不可颠倒：先解绑会话、再释放播放器（反序会让通知回调落到已释放对象）",
            service.indexOf("session?.release()") < service.indexOf("player?.release()"),
        )
        assertTrue(
            "音频焦点交给系统（切走/来电时自动让路）——与工作区那几路**刻意不同**，那里由协调器统一管音量与音轨",
            service.hasSnippet("setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus= */ true)"),
        )
        assertTrue(
            "解码方式由界面侧在连接前写入；服务端不得复刻 Activity 级偏好文件名" +
                "（`getPreferences()` 用的是局部类名，改个类名就静默回落默认，且没有任何提示）",
            main.hasSnippet("PlaybackService.decoderMode = decoderMode") &&
                !stripComments(service).hasSnippet("getSharedPreferences("),
        )
        assertTrue(
            "manifest 必须有前台服务声明 + mediaPlayback 类型（缺一在 34+ 上 startForeground 抛 SecurityException）",
            manifest.hasSnippet("android:name=\".feature.player.PlaybackService\"") &&
                manifest.hasSnippet("android:foregroundServiceType=\"mediaPlayback\"") &&
                manifest.hasSnippet("FOREGROUND_SERVICE_MEDIA_PLAYBACK"),
        )
        assertTrue(
            "媒体项必须带 MediaMetadata 标题：不设的话系统通知上显示的就是一串 URI",
            main.hasSnippet("mediaItemFor(uri).buildUpon()") && main.hasSnippet("MediaMetadata.Builder()"),
        )
        assertTrue(
            "必须真的用上唤醒锁（`setWakeMode`）：media3-session 的清单里带进 `WAKE_LOCK`，" +
                "声明了不用上就只是多余的能力声明；而后台播放恰恰需要它（息屏后 CPU 休眠会掐断解码）",
            service.hasSnippet("exo.setWakeMode(C.WAKE_MODE_LOCAL)"),
        )
        assertTrue(
            "必须显式移除 media3-session 合并进来的 `ACCESS_NETWORK_STATE`：本项目不播网络媒体，" +
                "留着等于对外声明一个「会看网络状态」的能力，与「不联网、不上传」的立场不符",
            manifest.hasSnippet("android:name=\"android.permission.ACCESS_NETWORK_STATE\"") &&
                manifest.hasSnippet("tools:node=\"remove\""),
        )
        assertTrue(
            "控制器是异步连上的，回来时必须再核对一次 URI 与目的地",
            functionBody(main, "connectPlayerController")
                .hasSnippet("if (playerRequest?.uri != uri || appDestination != AppDestination.PLAYER)"),
        )
        assertTrue(
            "退出时必须把「还没连上」的那一发按掉：漏掉的会话会让服务以为界面还在，前台通知常挂",
            functionBody(main, "closeSingleVideo").hasSnippet("playerControllerFuture?.let { pending ->"),
        )
    }

    /**
     * 准备期**什么都不画**（用户口径 2026-10-07）。
     *
     * 判据：`PlayerScreen` 的真实代码里不得出现进度圈 —— 空窗（读元数据 + 连后台服务，几百毫秒）
     * 保持纯黑，与两家参考实现一致：mpvEx 的控件层全由 `controlsShown &&` 门控，
     * only_player 的进度圈只在 `hasRenderedFirstFrame` 之后出现。
     *
     * 为什么要一枚源码门：这条行为只在「播放器还没就绪」那一态可见，行为门装不上去；
     * 而注释挡不住后人「好心补一枚转圈」。
     *
     * 反向实验（把 `CircularProgressIndicator` 加回空窗分支）→ 本条红。
     */
    @Test
    fun thePreparingWindowDrawsNothing() {
        assertFalse(
            "准备期不得画进度指示：空窗刻意纯黑，与参考实现一致（不要补回转圈）",
            stripComments(screen).hasSnippet("CircularProgressIndicator"),
        )
    }

    /**
     * 播放页「视频信息」的轨道来源必须是 **live 播放器**，且播放器还没报轨道时退回 `metadata`。
     *
     * 为什么只能源码扫描：这两件事都在 `PlayerScreen` 内部由已有形参算出，形参无默认值 →
     * 漏传编译就过不去；能悄悄变的只有「换一个数据源」（例如图省事再读一遍文件 —— 那会看到
     * 与正在播的那条流不一致的轨道，自适应换档后就对不上了）。
     */
    @Test
    fun videoInfoTakesTracksFromTheLivePlayerAndFallsBackToMetadata() {
        val body = stripComments(screen)
        assertTrue(
            "轨道必须取自 live 播放器：player?.currentTracks 经 videoTrackInfoFromPlayerTracks",
            body.hasSnippet("videoTrackInfoFromPlayerTracks(player?.currentTracks)"),
        )
        assertTrue(
            "播放器还没给出轨道时要退回开播前读到的 metadata（有数据就不该画「读不到」）",
            body.hasSnippet("?: videoTrackInfoFromMetadata(metadata)"),
        )
        assertTrue(
            "「更多」键必须真的打开菜单，而不是只画了个图标",
            body.hasSnippet("contentDescription = \"更多\"") &&
                body.hasSnippet("onClick = onOpenMore") &&
                body.hasSnippet("panelRoute = PlayerPanelRoute.Menu"),
        )
        assertTrue(
            "点菜单里的「视频信息」必须先关卡片再开面板（两级同时开着会互相抢返回键）",
            body.hasSnippet("panelRoute = null") && body.hasSnippet("videoInfoOpen = true"),
        )
    }

    /**
     * 「更多」菜单必须用**参考实现的磁贴网格布局**（用户要求照 only_player）。
     *
     * 三要素一起判：磁贴网格（不是竖排列表）、磁贴内「图标在上、标签在下、居中」、磁贴高度 84dp。
     * 这类"布局是否符合参考"的约束编译器管不到，只能源码扫描（值本身抽成了常量，避免散落在布局里）。
     */
    @Test
    fun theMoreMenuFollowsTheReferenceTileGridLayout() {
        val code = stripComments(moreMenu)
        assertTrue(
            "照参考实现用磁贴网格（LazyVerticalGrid + GridCells.Adaptive），不是竖排列表",
            code.hasSnippet("LazyVerticalGrid(") &&
                code.hasSnippet("GridCells.Adaptive(minSize = MoreTileMinWidth)"),
        )
        assertTrue(
            "磁贴内容必须居中（图标在上、标签在下）",
            code.hasSnippet("horizontalAlignment = Alignment.CenterHorizontally") &&
                code.hasSnippet("verticalArrangement = Arrangement.Center"),
        )
        assertTrue("磁贴高度照参考实现的 84dp", code.hasSnippet("MoreTileHeight = 84.dp"))
    }

    /**
     * 图标组必须落在参考实现规定的**槽位**上（m00648 投诉的那一版把滤镜/PiP 全塞进了顶栏）。
     *
     * 参考实现的 `PlayerControlSlot` 是四个固定坑位：顶栏只有返回与菜单，滤镜属 MENU 槽（磁贴），
     * 画中画属角落组（底栏右端）。这类「图标放错位置」编译器管不到 —— 顶栏多一枚照样编译、
     * 出图也能看，只有真机上才显得不像参考，所以留一枚源码门。
     */
    @Test
    fun theIconGroupsSitInTheReferenceSlots() {
        val body = stripComments(screen)
        assertTrue(
            "顶栏的返回用 MD3 的无圈箭头（用户 2026-11-05「返回按钮是 md3 的样式吗」选只换图形），菜单仍是三横线",
            body.hasSnippet("Icons.AutoMirrored.Outlined.ArrowBack") &&
                body.hasSnippet("contentDescription = \"返回\"") &&
                body.hasSnippet("Icons.Outlined.Menu") &&
                !body.hasSnippet("Icons.Default.MoreVert") &&
                !body.hasSnippet("Icons.Outlined.ArrowCircleLeft"),
        )
        assertTrue(
            "播放键照参考用描边图标",
            body.hasSnippet("Icons.Outlined.PlayArrow") && body.hasSnippet("Icons.Outlined.Pause"),
        )
        assertFalse(
            "滤镜已挪进「更多」菜单的磁贴，播放页里不该再有 Tune 图标",
            body.hasSnippet("Tune"),
        )
        assertTrue(
            "画中画照用户 2026-11-05 的口径挪到顶栏右上角，用描边图标",
            body.hasSnippet("Icons.Outlined.PictureInPictureAlt") &&
                !body.hasSnippet("Icons.Default.PictureInPicture") &&
                body.hasSnippet("contentDescription = \"画中画\""),
        )
        assertTrue(
            "上一支/下一支在底栏播放键之后（参考实现的 PREVIOUS / NEXT 槽）",
            body.hasSnippet("Icons.Outlined.SkipPrevious") && body.hasSnippet("Icons.Outlined.SkipNext"),
        )
        assertTrue(
            "右下角落组照参考的三枚：屏幕方向 / 播放列表 / 倍速",
            body.hasSnippet("Icons.Outlined.ScreenRotation") &&
                body.hasSnippet("Icons.Outlined.PlaylistPlay") &&
                body.hasSnippet("Icons.Outlined.Speed") &&
                body.hasSnippet("contentDescription = \"旋转\"") &&
                body.hasSnippet("contentDescription = \"播放列表\"") &&
                body.hasSnippet("contentDescription = \"倍速\""),
        )
        assertTrue(
            "滤镜磁贴必须在「更多」菜单里",
            stripComments(moreMenu).hasSnippet("label = \"滤镜\""),
        )
    }

    /**
     * 角落控件的三个出口必须真的接到宿主上（编译器只能保证「传了」，保不了「传的不是空壳」）。
     *
     * 挡的是这一态：播放页形参齐全、按钮也画了，但宿主传了 `onRotate = {}`、
     * `playlist = PlayerPlaylist(emptyList(), {})` —— 界面看起来完全正常，点下去没反应。
     */
    @Test
    fun theCornerControlOutletsAreWiredToTheHost() {
        val host = stripComments(main)
        assertTrue(
            "旋转要真的改屏幕方向（照参考实现的 rotate()；记住旋转方向开启时写偏好、关闭时直切）",
            host.hasSnippet("val target = if (landscapeNow)") &&
                host.hasSnippet("SCREEN_ORIENTATION_SENSOR_PORTRAIT") &&
                host.hasSnippet("screen_orientation_uri_") &&
                host.hasSnippet("requestedOrientation = target"),
        )
        assertTrue(
            "播放列表要拿冻结的队列当数据源、点行走播放器的队列（控制器还没连上时才退化成重新打开）",
            host.hasSnippet("playlist = PlayerPlaylist(") &&
                host.hasSnippet("seekToQueueItem(index)"),
        )
    }

    /**
     * 播放列表必须是**播放器自己的队列**（用户 2026-11-05 拍板要真删除与真重排）。
     *
     * 挡的是「界面上加了一枚 ✕ 和一段拖动，实际只动了宿主那份快照」那一态 ——
     * 那样删掉的行下次进页面又回来、拖完的位置对播放器毫无影响，而界面上一切正常。
     */
    @Test
    fun thePlaylistIsThePlayersRealQueue() {
        val host = stripComments(main)
        val panel = stripComments(
            File("src/main/java/com/paneplay/feature/player/PlayerPanel.kt").readText(),
        )
        assertTrue(
            "整段队列要一次交给播放器（不是拆成单条 setMediaItem）",
            host.hasSnippet("controller.setMediaItems(") && !host.hasSnippet("controller.setMediaItem("),
        )
        assertTrue(
            "队列不写盘：退出与换片时都清空（否则下次开别的视频会带着上一轮的队列）",
            host.hasSnippet("controller.clearMediaItems()") && host.hasSnippet("player.clearMediaItems()"),
        )
        assertTrue(
            "换片 / 删除 / 重排 / 上一支 / 下一支都落在播放器队列上",
            host.hasSnippet("seekToQueueItem(index)") &&
                host.hasSnippet("seekToQueueItem(playerQueueIndex - 1)") &&
                host.hasSnippet("seekToQueueItem(playerQueueIndex + 1)") &&
                host.hasSnippet("removeMediaItem(index)") &&
                host.hasSnippet("moveMediaItem(from, to)"),
        )
        assertTrue(
            "队列一变就抄回界面状态（否则删了一行、拖完一次列表还停在旧内容）",
            host.hasSnippet("override fun onTimelineChanged(") &&
                host.hasSnippet("override fun onMediaItemTransition(") &&
                host.hasSnippet("syncPlayerQueue(player)"),
        )
        assertTrue(
            "只剩一支时不给删除键（删空队列播放器就没内容了）",
            panel.hasSnippet("if (playlist.items.size > 1)"),
        )
    }

    /**
     * 卡片返回键也走 MD3 无圈箭头；缩略图的状态必须**按 uri 重建**。
     *
     * 后半条是机器可以判的形态门：`produceState(initialValue, key)` 只让 producer 重跑，
     * `remember` 出来的状态对象不跟着 key 换，`if (value == null)` 于是永远读到上一支的图 ——
     * 删掉一行后下面每一行都顶着前一行的缩略图（用户 2026-11-06 报的那一版）。
     * 出图与 Robolectric 都看不出「图是哪一支的」，所以只能钉住这个写法。
     */
    @Test
    fun thePanelBackButtonIsMd3AndThumbnailsAreKeyedByUri() {
        val panel = stripComments(
            File("src/main/java/com/paneplay/feature/player/PlayerPanel.kt").readText(),
        )
        assertTrue(
            "卡片的返回键用 MD3 无圈箭头（与播放页顶栏一致）",
            panel.hasSnippet("Icons.AutoMirrored.Outlined.ArrowBack"),
        )
        assertFalse(
            "不要再出现圆圈箭头（那是参考实现自家 MingCute 的图形）",
            panel.hasSnippet("ArrowCircleLeft"),
        )
        assertTrue(
            "缩略图状态按 uri 重建",
            panel.hasSnippet("remember(key)") && panel.hasSnippet("LaunchedEffect(key)"),
        )
        assertFalse(
            "produceState<...>(initialValue, key) 会留下上一支的图，不要再用",
            panel.hasSnippet("produceState<"),
        )
        assertTrue(
            "卡片子页的返回键是关卡片，不是回「更多」页（用户 2026-11-06 报障）",
            panel.hasSnippet("onBack = if (shown == PlayerPanelRoute.Menu) null else onDismiss"),
        )
        assertFalse(
            "面板不再有「回根菜单」这条出口",
            panel.hasSnippet("onBack: () -> Unit"),
        )
        assertTrue(
            "行按 uri 建 key，删行/重排时行状态才不会串（搜索过滤后下标会变，key 必须仍是 uri）",
            panel.hasSnippet("key = { it.value.uri.toString() }"),
        )
        assertTrue(
            "行要带动画：删掉的行为整列滑过去并把被删行淡出收拢（fadeIn 关闭以免每次滚入都淡入卡顿，位置动画保留）",
            panel.hasSnippet(".animateItem("),
        )
        assertFalse(
            "滚动定位不能拿 items.size 当 key —— 删一行就会把列表拉回当前项",
            panel.hasSnippet("LaunchedEffect(playlist.items.size)"),
        )
    }

    /**
     * 「所见即队列」：播放列表的队列必须来自用户点开那一刻**眼前那份列表**，而不是最近播放。
     *
     * 判据三组，缺一组这条链路就断在不同地方：
     * ① 库/收藏的回调把**同批可见视频**一起交出来（只给单支 → 宿主无从知道邻居是谁）；
     * ② 三个渲染分支各自交的是**它自己那份**（树形交展开后的行、文件夹内交该文件夹、收藏交当前层）；
     * ③ 进入播放页时来源变了才重建，否则沿用缓存（删掉的行、拖过的顺序才不会复原）。
     *
     * 只看 `playerQueueOf(` 存在是不够的 —— 它一直存在，坏的是喂给它的那份列表。
     */
    @Test
    fun thePlaylistQueueIsTheListTheUserWasLookingAt() {
        val libraryCallbacks = File(
            "src/main/java/com/paneplay/feature/home/LibraryUiState.kt",
        ).readText()
        val favorites = File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText()
        val library = File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText()

        assertTrue(
            "库的回调必须连着同批可见视频一起交出去，否则宿主不知道邻居是谁",
            libraryCallbacks.hasSnippet("val onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit"),
        )
        listOf("visible", "treeOpenableVideos", "folderVideos").forEach { list ->
            assertTrue(
                "库的「$list」分支必须交它自己那份列表",
                library.hasSnippet("callbacks.onOpenVideo(video, $list)"),
            )
        }
        assertTrue(
            "收藏页交当前层排出的视频",
            favorites.hasSnippet("callbacks.onOpenVideo(it, favoriteVideos)"),
        )

        // 两个入口各用各的 key，且都把**同批可见视频**交给 `playerQueueOriginOf`；
        // 写成裸 `PlayerQueueOrigin(` 不行 —— 换回「最近播放」那一态照样能凑出来。
        assertTrue(
            "库入口必须按「所见列表」构造队列",
            main.hasSnippet("playerQueueOriginOf(\"library:"),
        )
        assertTrue(
            "收藏入口必须按「所见列表」构造队列",
            main.hasSnippet("playerQueueOriginOf(\"favorites\""),
        )
        assertTrue(
            "同一来源再次进入要沿用缓存队列（否则删掉的行、拖过的顺序会复原）",
            main.hasSnippet("playerQueueReusable(playerQueueOriginKey, incoming, playerQueue, request)"),
        )
    }

    /**
     * 换片后的读数要**立刻**跟上，不能等 500ms 轮询。
     *
     * 反向面（用户 2026-11-09 报的）：切到一支有进度的视频，那一行先显示 `00:xx`，
     * 半秒后才跳成真实位置 —— 因为换片时读数被清零，而新的位置只有下一次轮询才拿到。
     * 播放器的 `onPositionDiscontinuity`（换片、seek、续播定位都会触发）带的就是新位置。
     */
    @Test
    fun theCurrentRowFollowsDiscontinuitiesInsteadOfThePoll() {
        val page = stripComments(screen)
        assertTrue(
            "位置不连续时必须当场校正读数",
            page.hasSnippet("override fun onPositionDiscontinuity(") &&
                page.hasSnippet("applyReportedPosition(newPosition.positionMs.coerceAtLeast(0L), source = \"discontinuity\")"),
        )
        assertTrue(
            "换片瞬间要顶住续播目标，不能清零（清零就是闪一帧 0:00）",
            page.hasSnippet("positionMs = pendingTargetMs") && !page.hasSnippet("positionMs = 0L"),
        )
        assertTrue(
            "轮询也必须走同一个写入口（换片后那一拍读到的就是落地前的 0）",
            page.hasSnippet("applyReportedPosition(runCatching { target.currentPosition }") &&
                !page.hasSnippet("positionMs = runCatching { target.currentPosition }"),
        )
        assertTrue(
            "换片目标必须从**队列条目自己的记录**算（`resumeTargetFor`），不许读宿主状态：" +
                "宿主写 state 到重组合落地有 1~4ms 窗口，换片回调正好落在里面 —— " +
                "2026-11-10 日志里 `prog:pending src=seekTo ms=16374` 之后 4ms 就打出 " +
                "`prog:pos src=transition reported=0 pending=0`，读到的仍是上一版（0 或上一支的目标）",
            page.hasSnippet("fun resumeTargetFor(mediaId: String): Long") &&
                page.hasSnippet("resumePositionMs(item.progressMs.coerceAtLeast(0L), item.durationMs)") &&
                page.hasSnippet("pendingTargetMs = resumeTargetFor(mediaItem?.mediaId.orEmpty())") &&
                !page.hasSnippet("latestPendingResumeMs"),
        )
        assertTrue(
            "那条靠宿主状态喂目标的链路已整条删除（参数、状态、三处写入都不许回来）",
            !main.hasSnippet("playerPendingResumeMs") && !page.hasSnippet("pendingResumeMs: Long"),
        )
    }

    /**
     * 换片要「接着上次看」（用户 2026-11-08 拍板「甲」）。
     *
     * 反向面：三处里任何一处退回「从 0 开始」，都编译得过、界面也正常，只是每次点开都从头播 ——
     * 这正是报障「播放列表里切换有进度的视频怎么是重新开始」的形态，所以只能靠源码门钉住。
     */
    @Test
    fun theQueueResumesFromTheStoredPosition() {
        val host = stripComments(main)
        assertTrue(
            "交队列时必须给起始位置（原来第三参硬写 0L）",
            host.hasSnippet("val startPositionMs = resumePositionFor(uri)") &&
                host.hasSnippet("startIndex,\n                    startPositionMs,"),
        )
        assertTrue(
            "续播位置由纯函数算（看完的回 0，边缘回 0）",
            host.hasSnippet("resumePositionMs(progressMs, durationMs)"),
        )
        assertTrue(
            "播放列表点行 / 上一支 / 下一支共用一个口，且不再直接 seekToDefaultPosition",
            host.hasSnippet("seekToQueueItem(index)") && !host.hasSnippet("seekToDefaultPosition"),
        )
        assertTrue(
            "外部 app 递来的单支不续播（用户从别的 app 点开＝现在就看）",
            host.hasSnippet("playerResumeEnabled = origin?.key?.startsWith(\"external:\") != true"),
        )
        assertTrue(
            "续播要给一句提示",
            host.hasSnippet("playerResumeNotice = \"从 \$text 继续\""),
        )
        assertTrue(
            "提示只显示一次：界面显示后回调宿主清空",
            screen.hasSnippet("LaunchedEffect(resumeNotice)") &&
                screen.hasSnippet("onResumeNoticeShown()"),
        )
    }

    /**
     * 播放列表这一版的三样装置必须在（用户 2026-11-07 定稿的乙方案）。
     *
     * 这几样都不是「好看」：卡片竖屏只有 45% 高、一屏五行左右 —— 搜索、靶心、常驻滚动条
     * 是长列表唯一的位置感与回位手段；遮罩则把卡片从亮色列表页里分出来。
     */
    @Test
    fun thePlaylistKeepsSearchLocateAndScrim() {
        assertTrue("第二行读数要由纯函数算（时间 + 体积）", panel.hasSnippet("internal fun playlistMetaText("))
        assertTrue(
            "整个播放列表不再显示体积（用户 2026-11-08：体积一列彻底撤掉）",
            !panel.hasSnippet("DisplayFormat.size(") && !panel.hasSnippet("sizeBytes"),
        )
        assertTrue(
            "第二行的时间读数走 `playlistTimeText`，且是「已看/总长」而不是百分比",
            panel.hasSnippet("playlistTimeText(progressMs") && progress.hasSnippet("internal fun playlistTimeText("),
        )
        assertTrue(
            "第二行只剩时间读数（不再拼体积）",
            panel.hasSnippet("playlistTimeText(") && panel.hasSnippet("isCurrent = item.isCurrent"),
        )
        assertTrue(
            "看完的行写「已看完」，交给右上角对勾一起表达",
            progress.hasSnippet("COMPLETED_LABEL = \"已看完\""),
        )
        assertTrue(
            "时长未知时只剩「已看 0:30」，不编假总长",
            progress.hasSnippet("已看 \$watched"),
        )
        assertTrue("靶心回到当前项", panel.hasSnippet("Icons.Outlined.MyLocation"))
        assertTrue("搜索默认折叠，标题栏只给一枚放大镜", panel.hasSnippet("Icons.Outlined.Search"))
        assertTrue("卡片后面压 0.32 遮罩", panel.hasSnippet("background(Color.Black.copy(alpha = Scrim.Modal))"))
        assertTrue("「12 / 178」比「178 项」有位置感", panel.hasSnippet("{current + 1} / "))
    }

    /**
     * 亮度只在**视频页**接管、离页写回（用户 2026-11-07 报障「调一支视频的亮度整个 App 变暗」）。
     *
     * 三件编译器都管不到：接管必须挂在 `appDestination` 这一层（逐页挂必漏一条路径）、
     * 离开时写的必须是**进页前的快照**而不是当前值（写当前值等于没还原）、
     * 还原值可能是「跟随系统」哨兵，不能当 0 亮度写进窗口。
     */
    @Test
    fun theBrightnessIsTakenOverOnlyOnVideoPagesAndRestoredOnExit() {
        val code = stripComments(main)
        assertTrue(
            "接管必须挂在目的地这一层（进/离页路径有好几条，逐条挂必漏）",
            code.hasSnippet("DisposableEffect(appDestination)") &&
                code.hasSnippet("if (ownsBrightness) enterBrightnessOwner()") &&
                code.hasSnippet("onDispose { if (ownsBrightness) exitBrightnessOwner() }"),
        )
        assertTrue(
            "只有播放页与对比页算视频页",
            code.hasSnippet("appDestination == AppDestination.PLAYER") &&
                code.hasSnippet("appDestination == AppDestination.COMPARE"),
        )
        assertTrue(
            "离开时必须写回进页前的快照（写当前值 = 根本没还原）",
            code.hasSnippet("writeWindowBrightness(com.paneplay.playback.brightnessOnLeavingVideoPage(snapshot))"),
        )
        assertTrue(
            "还原值是 -1（跟随系统）时不能当亮度写进窗口：0 是全黑",
            code.hasSnippet("android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE"),
        )
        assertFalse(
            "亮度手势的写口必须只有一处（两处各写一次必然漏节流/漏还原）",
            code.split("window.attributes = window.attributes.apply { this.screenBrightness").size > 2,
        )
    }

    /**
     * 双击播放/暂停的中央胶囊：**只由双击触发**、并且 600ms 后自收。
     *
     * 判的是接线而不是观感：提示挂在 `togglePlay` 上时，按底栏播放键也会在画面正中闪一块，
     * 而任何一条「看得到胶囊」的正向断言都仍然是绿的。
     */
    @Test
    fun thePlayCapsuleIsOnlyForTheDoubleTapAndTimesOutOnItsOwn() {
        val code = stripComments(screen)
        assertTrue(
            "双击分支自己置胶囊状态并自增序号（序号 = 连按也能重新计时）",
            code.hasSnippet("playCapsulePaused = wasPlaying") && code.hasSnippet("playCapsuleSeq++"),
        )
        assertTrue(
            "停留时长 600ms（用户 2026-11-07 定档）",
            capsule.hasSnippet("PlayerPlayCapsuleHoldMs = 600L"),
        )
        assertTrue(
            "计时到点必须自己收（常驻提示等于在画面上贴膏药）；" +
                "形态与计时都在共用组件里，播放页与对比页各用一份实例",
            capsule.hasSnippet("delay(PlayerPlayCapsuleHoldMs)") && capsule.hasSnippet("visible = false"),
        )
        assertTrue(
            "底栏播放键走不带胶囊的那个出口",
            code.hasSnippet("onTogglePlay = togglePlay,"),
        )
        assertFalse(
            "底栏播放键不得再借手势层那份（借了就会弹中央提示）",
            code.hasSnippet("onTogglePlay = { targets.onTogglePlay() }"),
        )
    }

    /**
     * 面板高度改成「按行数自适应」（用户 2026-11-07 定 D 方案）。
     *
     * 钉住两件事：高度是算出来的（`playerPanelCardHeightDp`），以及**旧的写死比例已经撤掉** ——
     * 后者才是这一轮真正的回归点：留着 `fillMaxHeight(0.45f)` 的话新公式算得再对也不生效。
     */
    @Test
    fun thePanelHeightComesFromTheRowCountInsteadOfAFixedFraction() {
        val code = stripComments(panel)
        assertTrue(
            "高度必须经 `playerPanelCardHeightDp` 算出来再落到 Modifier 上",
            code.hasSnippet("playerPanelCardHeightDp(") && code.hasSnippet(".height(cardHeightDp.dp)"),
        )
        assertFalse(
            "旧写法必须撤干净：留着 `fillMaxHeight(45%)` 就会盖掉算出来的高度。" +
                "（文件里还有几处 `fillMaxHeight()` 属于滚动条与行内进度条，不算卡片高度，故只钉这一条）",
            code.hasSnippet("fillMaxHeight(PlayerPanelPortraitHeightFraction)"),
        )
        assertTrue(
            "竖屏封顶 70%、横屏不封顶（横屏可用高本来就短）",
            code.hasSnippet("PlayerPanelHeightCapFraction = 0.70f"),
        )
    }

    /**
     * 「看完跳到下一支变未看」这一条缺陷的四段接线。
     *
     * 四段缺任一段，现象都一样：刚播完的那支在列表里仍是「未看」。它们全是编译器管不到的 ——
     * 采样跑不跑、转场时上一支有没有落地、列表读的是快照还是并上实时表。
     *
     * 反向实验：把 `progressMs = mergedProgressMs(...)` 改回只读 `recentPositionByUri` → 本条红。
     */
    @Test
    fun theLiveProgressFeedsThePlaylistAndSurvivesTheItemSwitch() {
        val code = stripComments(main)
        assertTrue(
            "每秒采一拍当前进度（只喂内存表）",
            code.hasSnippet("PROGRESS_SAMPLE_INTERVAL_MS") &&
                code.hasSnippet("fun MainActivity.sampleLivePlaybackProgress()"),
        )
        assertTrue(
            "转场前要把**上一支**的进度落盘：`playerRequest` 马上被改成新这一支",
            code.hasSnippet("val previous = host.playerRequest") &&
                code.hasSnippet("host.savePlayerProgress(previous, positionMs, previous.durationMs)"),
        )
        assertTrue(
            "播到尾要记满（内存表 + 落盘），否则差最后这一拍",
            code.hasSnippet("override fun onPlaybackStateChanged(playbackState: Int)") &&
                code.hasSnippet("host.recordLiveProgress(request.uri.toString(), durationMs, durationMs, source = \"ended\")"),
        )
        assertTrue(
            "播放列表读 `max(落盘快照, 实时表)`",
            code.hasSnippet("mergedProgressMs(") && code.hasSnippet("liveMs = livePlaybackProgressByUri["),
        )
        assertTrue(
            "退出播放页不采集（对比页那几路与最近播放无关）",
            code.hasSnippet("appDestination != AppDestination.PLAYER"),
        )
        assertTrue(
            "换片记多少要看播放器给的 reason：自然播完按总长记满（用户 2026-11-08 定「甲」）",
            code.hasSnippet("progressOnItemTransition(reason, previous.durationMs, sampledMs)") &&
                code.hasSnippet("host.recordLiveProgress(uri, positionMs, previous.durationMs, source = \"transition\")"),
        )
        assertTrue(
            "只有 AUTO / REPEAT 算播完：SEEK（手动换片）与 PLAYLIST_CHANGED（删/拖）不算",
            progress.hasSnippet("MEDIA_ITEM_TRANSITION_REASON_AUTO") &&
                progress.hasSnippet("MEDIA_ITEM_TRANSITION_REASON_REPEAT"),
        )
        assertTrue(
            "内存表是**覆盖写**：重播一支看完的片子要从 0 重新算，不许写成只增不减",
            code.hasSnippet("livePlaybackProgressByUri[uri] = resolved") &&
                !code.hasSnippet("resolved > previous"),
        )
        assertTrue(
            "面板当前行的进度读播放头（不是与记录取大者）",
            panel.hasSnippet("if (item.isCurrent) currentPositionMs else item.progressMs") &&
                !panel.hasSnippet("maxOf(item.progressMs, currentPositionMs)"),
        )
        assertTrue(
            "缩略图上不再画时长角标（时长读数搬到第二行）",
            !panel.hasSnippet("DisplayFormat.duration(item.durationMs)"),
        )
    }

    /**
     * 对比页切片/整帧格的双击：直接挂在既有的 `detectTapGestures` 上（用户 2026-11-08 定「甲」），
     * 中间那格用与播放页**同一份**胶囊组件。
     *
     * 为什么判源码：这三格拿不到可注入的假 `PerVideoControls`，行为门的装置成本远高于风险；
     * 而这里真正会错的是「只接了一半」—— 左右接了中间没接、或自己又写了第二份胶囊。
     */
    @Test
    fun theCroppedPanesAnswerDoubleTapsWithTheSharedCapsule() {
        val code = stripComments(comparison)
        assertTrue(
            "双击必须接在既有 detectTapGestures 上（甲），不是另起一个 pointerInput",
            code.hasSnippet("onDoubleTap = { offset ->") &&
                code.hasSnippet("GestureZonePolicy.zoneOf(offset.x, size.width.toFloat())"),
        )
        assertTrue(
            "左右 1/3 进退、中间 1/3 播放暂停，都受设置页开关控制",
            code.hasSnippet("gestures.doubleTapSeekEnabled") &&
                code.hasSnippet("gestures.doubleTapPlayEnabled") &&
                code.hasSnippet("controls.onSourceSeekCommit(") &&
                code.hasSnippet("controls.onToggleSourcePlay(video.id)"),
        )
        assertTrue(
            "提示用共用胶囊（提示组件只有一份实现）",
            code.hasSnippet("PlayPauseCapsule(seq = zonePlayCapsuleSeq, paused = zonePlayCapsulePaused)"),
        )
        assertFalse(
            "不许自己再造一份胶囊",
            code.hasSnippet("RoundedCornerShape(PlayerPlayCapsuleCorner)"),
        )
    }

    /**
     * 外部 app「打开方式」的接入（用户 2026-11-08「使用其他app打开视频没有关联到本app」）。
     *
     * 三件都是编译器管不到的：
     * ① manifest 里必须有 `ACTION_VIEW` + 视频 MIME 通配 —— 少了它，系统「打开方式」里根本列不出我们
     *    （原来只有 SEND / SEND_MULTIPLE，所以只出现在「分享」菜单里）；
     * ② `ACTION_VIEW` 必须与 `SEND` 分开处理：SEND 走多选对比（`canStartComparison` 要求 2~4 路），
     *    单支进来会被这条判据挡掉，表现就是「点开没反应」；
     * ③ 外部单支的队列来源必须是它自己（`external:` 键），否则会误沿用上一次的库队列。
     */
    @Test
    fun externalAppsCanOpenAVideoWithUs() {
        assertTrue(
            "manifest 必须声明 VIEW + 视频 MIME，否则「打开方式」里没有本应用",
            // 判**带引号的完整 action 名**：`VIEW` 是 `VIEW_OFF` 之类的前缀，裸 contains 会假绿
            manifest.hasSnippet("android:name=\"android.intent.action.VIEW\"") &&
                manifest.hasSnippet("android:mimeType=\"video/*\""),
        )
        assertTrue("必须真的处理 VIEW", main.hasSnippet("Intent.ACTION_VIEW"))
        assertTrue("外部视频走单独入口", main.hasSnippet("private fun openExternalVideo("))
        assertTrue("队列来源按 uri 区分", main.hasSnippet("key = \"external:"))
        assertTrue("单支也要能进播放页", main.hasSnippet("items = listOf(request)"))
    }

    /**
     * 面板进场必须是「从下往上位移」，不是「从卡片中心缩放」（用户 2026-11-10 选定 B 弹簧）。
     *
     * 挡的是退回 `fadeIn() + scaleIn(0.96f)` 那一态：面板锚在底边，中心缩放会让底边往屏幕外跑、
     * 上边往上抬，看起来是「胀出来」；而且 fade 与 scale 各跑各的默认曲线，中段整张卡半透明、
     * 文字在动 —— 这就是用户报的「不丝滑」。两者都编译得过、静态截图也看不出，只能在源码里钉死。
     */
    @Test
    fun thePanelSlidesUpInsteadOfZoomingFromTheCenter() {
        assertTrue(
            "进场要走位移（slideInVertically），不能是缩放",
            panel.hasSnippet("slideInVertically(") &&
                !panel.hasSnippet("scaleIn(") &&
                !panel.hasSnippet("scaleOut("),
        )
        assertTrue(
            "位移用弹簧（B 方案），阻尼取自常量",
            panel.hasSnippet("animationSpec = spring(") &&
                panel.hasSnippet("dampingRatio = PlayerPanelSpringDamping") &&
                panel.hasSnippet("stiffness = Spring.StiffnessMediumLow"),
        )
        assertTrue(
            "透明度单独一条时钟、只要 80ms（否则中段整卡半透明、文字发虚）",
            panel.hasSnippet("fadeIn(animationSpec = tween(PlayerPanelFadeInMs))") &&
                panel.hasSnippet("private const val PlayerPanelFadeInMs = 80"),
        )
        assertTrue(
            "退场反向位移 + 240ms 加速离场，位移比进场小",
            panel.hasSnippet("slideOutVertically(") &&
                panel.hasSnippet("PlayerPanelExitMs, easing = FastOutLinearInEasing") &&
                panel.hasSnippet("PlayerPanelEnterOffsetDivisor = 13") &&
                panel.hasSnippet("PlayerPanelExitOffsetDivisor = 15"),
        )
    }
}
