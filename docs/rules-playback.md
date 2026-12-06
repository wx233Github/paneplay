# 实现契约（PanePlay）

> 本文件是 `AGENTS.md` 的下沉明细，**改 `playback/`、`analysis/`、`session/`、表面生命周期或任何 seek/同步行为前必读**。
> 常驻索引在 `AGENTS.md` §3；「同一事实只在一处写」（`AGENTS.md` §8）——改动只改一处。


## 播放与同步

- **逻辑时间轴**：以参考路为锚点，`logicalPosition = ref 位置`；各路目标位置 = `logical + offset`。
- **`derivedLogicalPosition()` 锚点**：参考路未独立→以参考路为锚；参考路独立→临时换一条未独立、就绪、可播的同步路当锚；全无→返回 null 冻结不覆盖。否则参考路独立后，拖它或拖同步路都会错推 logical。
- **seek 语义**：seek 期间所有路先 `pause()` 定位到同一目标，全部就绪后统一 `play()`。禁止「先就绪先播、后面追移动时间轴」。`ENDED` 的路也必须参与 seek（`seekTo` 会离开 ENDED）；**seek 结算必须放行 clamp 到片尾的 ENDED 路**（`updateSeekProgress` 里 ENDED 且目标 ≥ 片尾−100ms 视为已到位）——否则长短不一会话的全局 seek/恢复永不 settle（800ms 超时作废后全路停 0）。
- **全局 seek 每路只派发一次**：`dispatchSeek` 的已派发集合必须在 seek **之前**取「就绪或已 ENDED」快照、seek 后立刻逐路记账（seek 之后按 `isReady` 反查恒为空 → 位置循环每拍重派 → 一次全局 seek 放大成十余轮解码器 flush）。JVM 测试 `globalSeekDispatchesEachSourceOnceWhileItSettles` 锁死。seek 对齐期（`hasPendingSeek || seekResumePending`）禁止单路 `playSource` 抢跑。
- **seek 后防来回抽动**：显式 seek 后 2 秒内 `correctDrift` 不做 reseek（`lastExplicitSeekAtMs` 节流）；`playAt`/`playSource` 追位置阈值 250ms；seek 提交后 1.5s 内位置循环不回写逻辑位置。`isSeeking` 包含对齐期，缓冲转圈只在真实播放缓冲时显示。seek 时序固定 `onSeekStart → onSeekPreview → onSeekCommit → onSeekEnd`，页面重组不得重复提交。
- `PlaybackCoordinator.pause()` 会清空 inFlightSeek/queuedSeek——seek 后立即 pause 会丢 seek。playSource 重入节流（<2s）用专用时间戳，不能读全局 seekTo 记录（会误伤未就绪路就绪后的合法补 seek）。
- **恢复**：取 logicalPos 不能恒用 `lastPositions[refIdx]`（参考路已独立时它只是独立媒体位），应取一条未独立同步路的存档位。恢复 seek settle 后、`playAt` 未从恢复位走起前，写回块不得把 logicalPositionMs 读回实时低值。`saveSession` 前不得把 autoReplay 重置为 false（存档写 false、恢复读不回）。系统返回必须在 saveSession 前存盘（`BackHandler` 的 COMPARE→PROJECTS 分支与 `onReturnHome` 对齐）。
- **偏移调整有两个入口，不能混用**：用户按 `±10ms`/手输走 `applyOffset`（登记 + **立即把该路重定位到「逻辑位 + 新偏移」**）；会话恢复/存档回填走 `setOffset`（**只登记**，位置交给后续对齐链路）。只登记时偏移要等 `correctDrift` 生效，而纠偏死区是 120ms ⇒ 单次 10ms 落在死区内什么都不做、要连按 12 次才动（真机「按了没有反馈」）。立即重定位用单路轻量定位：**不能用 `seekSource`**（会把同步路 `detached`，语义错）、**不能用 `seekTo`**（全局锚定会抖动其余路）。独立路只登记不重定位。门 `PlaybackCoordinatorTest.applyOffset*`、`OffsetIndicatorTest.interactiveEntryRelocates`。
- **漂移纠偏**：死区 120ms 进 / 40ms 出（更小的差值一律忽略）；20~250ms 用速度 0.97/1.03 微调（双阈值滞回 + 最小驻留 700ms）；>250ms 才 reseek（每路 2 秒节流，目标 = 逻辑位置本身，不做前瞻）。定位期间暂停逻辑位回写与自动纠偏。**异步档（allSourcesAsync）整体不做 correctDrift**——自动循环把短路回 0 后会被按逻辑轴 reseek 回片尾，死循环尾部缓冲。
- **追不上的路要主动退避**：判定用「10s 窗口内 reseek ≥ 3 次」（不能用「连续 N 次没落进容差」——那种路每次都落到了目标只是站不住，会一直自愈永不触发）。自愈路径：用户显式 sync（`seekTo`/`playAt`/`syncRestore` 清退避）与 30 秒冷却后放行一次。日志 `backoff src=… N秒内 reseek M 次仍站不住`。
- **降级不锁场，且必须告知 SyncCoordinator**：降级集合写入必须走 `setDegraded`/`clearDegraded` 单一出口并同步 `coordinator.setExcludedFromSync`，状态切换落日志。**参考路永不降级**。coordinator 不知道降级会导致「降级 → 拽回 → 再缓冲」死循环。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。**`buffer:end` 的 `lost` 是累计内插丢帧**（4K60 HDR 下各漏若干帧属正常，持续两位数增长不等于解码失败；判「这条路不行」要看它是否持续 BUFFERING + reseek 纠缠）。
- **播放态 UI 读「请求」不读「出帧」，但必须排除播完**：读 `playWhenReady`（经 `PlayerController.isPlayRequested`），禁止读 `ExoPlayer.isPlaying`——它表示正在出帧，缓冲期为 false，会让缓冲 spinner 不显示、重缓冲时图标闪回「播放」。
  **但 `playWhenReady` 在 `STATE_ENDED` 后仍为 true**（它是「意图播放」不是「正在出帧」），只读它会把播完的路算成在播 → 工具栏全播完后仍显「暂停全部」（不切「重播全部」），且 `togglePlayback` 的 `shouldPlay = !anySourcePlayingState` 把首点判成暂停，要再点一次才真重播（用户报障「播放按钮不自动变重播、要手点一下」）。
  **且 `dispatchSeek` 定位前必须 `pause()`，会把 `playWhenReady` 一并擦掉**——重播走 seek 链（`seek(0, resume=true)`）时会读成未播放，按钮先闪播放键再跳回暂停键（用户报障「点重播先显示未播放状态」）。
  三条在播判据（`isSourcePlaying`/`anySourcePlaying`/`anySyncSourcePlaying`）统一走**唯一实现** `PlaybackCoordinator.isActivelyPlaying() = (isPlayRequested || seekResumePending) && !isEnded`，禁止任一处另写 `isPlayRequested`；
  待恢复重播本身就是要播的意图。禁止**不得**给 `seekResumePending` 加 detached 限定——恢复期 `playAt` 遍历 `activePlayers()`、独立路同样 `play()`（契约「位置独立、播放跟随」），提前读作「在播」是前瞻正确，加了限定反而让该路在对齐完成时跳一下（`pendingSeekResumeAnticipatesPlaybackForDetachedSourceToo` 锁死）。
  `pauseSync`/`pauseAll` 必须清 `seekResumePending`（否则用户主动暂停会被撑成「在播」，`userPauseDuringPendingSeekResumeStillShowsPaused` 锁死）。裸 ExoPlayer 状态不驱动 Compose 重组，必须经可观察镜像。
- **播放/暂停作用域分两档**：独立路位置独立、**播放也独立**——用户手势（双击中央/单格播放键）只作用同步集合（`pauseSync`/`playAtSync`/`anySyncSourcePlaying`）；工具栏按钮文案是「播放全部/暂停全部」，走全量（`pauseAll`/`playAt`）含独立路。离场/重建/换源用 `pauseAll`，恢复链路的统一起播走 `playAt`。全局 seek 与 A-B 循环只作用于同步集合；同步恢复清除 detached 并重对齐。
- **同步作用域的命令只走 `synchronizedPlayers()`**：seek/纠偏/步进、整体暂停与播放、长按变速、整体消音统一收口到该集合。禁止混用 `activePlayers()`（含独立路）——会让全局命令泄漏到独立路。
- **`sourceSeekCommit` 分支顺序**：detached 路优先单路 `seekSource` → 异步档 `seekSource` → 同步档全局锚定。同步档拖任意路（含 REF）= 全局 seekTo；异步档单路定位并标 detached。漏 detached 分支会让独立路拖进度条不响应，却把其余同步路拉去对齐。
- **单路速度**：判定 `allSourcesAsync || coordinator.isSourceDetached(sourceId)`（入口 `onSourceSpeedChange`）；同步档的同步路调速度=改全局，但必须显式 `coordinator.clearSourceSpeed(sourceId)` 清残留覆盖（`setPlaybackSpeed` 的 `speedFor` 会保留旧覆盖）。单路速度不跨会话持久化（恢复忽略 sourceSpeeds，codec 字段兼容保留）。`onSourceDetach` 必须 `saveSession()`（detachedSources 随会话持久化）。
- **长短不一的同步重播**：全播完（allEnded）→ 全局 seek(0) 重播；部分路播完（短路先 ENDED）→ 点短路自身 tile 走单路重看并变独立路（`toggleSourcePlay` 的 atEnd 分支：seek(0)+play、脱同步）。`onToggleSourcePlay` 同步档分支必须把 `coordinator.isSourceEnded(sourceId)` 也纳入单路重看，否则短路走全局 togglePlayback → `allActiveSourcesReady()` 恒 false → 卡「等待准备」。
- **工具栏自动循环（autoReplay）**：随会话存档恢复（新会话 `loadVideos` 才重置）。同步档 = 同步集合全部非独立路 ENDED 才整体回 0；异步档/独立路 = 各自 ENDED 各自回 0，走 `coordinator.replaySource`（不用 `seekSource`——会把异步路误转独立且 ENDED 路落成暂停停首帧）；按路节流 800ms。
- **播完露出重播入口**（判据 `ReplayEntryPolicy`）：单路 `ENDED` 时该路控制层强制露出（`shouldRevealControlsOnEnded`），否则「单格播放键」的播完态图标虽已是 `Replay`，但整颗被 `showSurfaceControls` 藏着，手机无 hover/焦点 = 看不到任何重播入口。
  工具栏左固定键在全播完时切 `Replay` +「重播全部」（`isGlobalReplay`），禁止仍显 PlayArrow+「播放全部」。两处判定在 `autoReplay` 开启时**一律为假**（正在循环，没有停留态）。`isGlobalReplay` 里 `anySourcePlaying` 优先于 `allEnded`——播完态由位置循环汇聚、与播放态差一拍，两值同真时按「在播」显示。
  判定读**可观察镜像**（`endedSourcesState`/`allSourcesEndedState`，位置循环内汇聚），禁止直读 `coordinator.isSourceEnded`（裸 ExoPlayer 状态不驱动重组）。
- **A-B 循环**（UI 名「区间循环」）：手动激活/退出、激活态不持久化；多组列表持久化、行内互斥激活；循环回跳不拉异步路；偏移微调 ±10ms/次。
- **长按变速**：入口只有「视频画面任意位置 = `holdSpeed` 变速快进」一处，**只在播放态进入**（暂停态无效果，只会留一个假的「倍速播放中」徽章）。收尾必须另挂 `pointerInput` 等抬手发 hold-end，且走 try/finally 兜底（持按中控件离组或自动隐藏会取消手势协程，漏发会永久污染 speed/静音/音频）。自动隐藏抑制在着手(down)即生效。长按态的可观察性由 `publishHoldState()` 写 `holdActiveState`/`holdSourceState` 两个 `mutableStateOf` 保证（长按目标路的徽章读它们，不读普通 `mutableSetOf`）——不要让徽章显隐取决于「长按期间是否恰好有别的 state 触发重组」。
带「无音频时钟」目的的长按变速只允许 `PlaybackCoordinator.setAudioRenderingDisabledForSync()`（同步集合）或 `setSourceMuted(sourceId, true)` + 还原（独立路）——禁止**禁止写全局 `isMuted`**（用户可见、随会话存档持久化，且 `endHoldStep` 有提前 return 的路径会让静音永久残留）；音量滑杆不得用 `enabled = !isMuted` 禁用（会锁死用户）。
- 变速期进度条位置回写必须放行；抑制位须用 coordinator 原始 seek 分量（`hasPendingSeek`/`isSeekResumePending`/`hasPendingPositionCorrection`），不能用 `isSeeking`（含 `isHoldStepping()`，变速时恒 true 会把放行反杀）。
- **步进**：点按走步长（时间 5/10/30/60 秒、逐帧 1/3/5/10 帧，均可自定义），连发定位走 `stepSeekAll` 轻量 seek（不走 pause/统一恢复时序——350ms 连发下完整时序 settle 不齐，inFlightSeek 常挂会吞掉后续 playAt，表现=缓冲常驻、松手不恢复）。长按步进键已删除，步进键只做轻点单步。
- **`SlimSlider` 是自绘控件**，必须用 `semantics { progressBarRangeInfo }` 暴露进度，否则 TalkBack 与自动化测试都读不到。
- **缓冲参数＝统一 `10s/10s`，不分档**：`setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)` + `targetBufferBytes=16MB` + `prioritizeTimeOverSizeThresholds=true`。
  禁止改回 `max=50s`，禁止再按分辨率/长按态分档（`LoadControl` 在 Builder 时定型、之后不可更换，而播放器在 `onCreate` 就先建了、元数据是异步读的，分档判定恒 false；且 `shouldContinueLoading` 里 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，4x 配 max=50s 会朝 40s 播放量加载 → OOM，`prioritizeTimeOverSizeThresholds=true` 还让这支绕过字节上限）。
- **显示器帧率跟随关闭**：`ExoPlayer.Builder.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)`，并用 `applyRequestedMaxRefreshRate`（`View.setRequestedFrameRate`，API 34+）投最高刷新率。4 路源帧率各异（24/25/27/30fps）各自下发会让最后一个写入者胜出，整个 App 被拖到 24~30Hz。**播放中停在 60Hz 是 LTPO 系统行为，不要再当 bug 修**；勿用 `preferredDisplayModeId` 强制选模式（会抢掉 HDR 播放需要的模式），周期重投也已删除（无效）。
- **解码方式三档**：`DecoderMode` = 自动（`HARDWARE`，默认，硬解优先 + 软解兜底）/ 仅硬解（`HARDWARE_ONLY`，无兜底，硬解不支持的路**直接播不了**；对比页属危险档）/ 仅软解（`SOFTWARE`）；
  持久化键 `decoder_mode`（按 `prefValue` 存，未知值回落自动档）。Media3 1.11 无 `MediaCodecVideoDecoderFactory`，三档都经 `DefaultRenderersFactory.setMediaCodecSelector`；
  过滤规则**只有一份实现** `filterDecoderInfos(mode, infos)`（纯函数，门 `DecoderModeTest`），由 `selectorFor(mode)` 翻译成 selector（自动档直接用 `MediaCodecSelector.DEFAULT`，不白包一层；
  DV 分支从 `baseSelector` 取，故自动继承同一档的过滤）。切换需重建播放器（保留观察状态，等全部 READY 后 seek 回原位置）。多路（≥3 路）提示按档位**穷尽 `when`（无 else）**分叉：仅软解提示 CPU；
  自动提示「部分可能软解或黑屏」；**仅硬解提示「超出的视频将无法播放」**。
- **FFmpeg 软解兜底挂在视频渲染器上**：工厂是 `playback/FfmpegVideoRenderersFactory`（`allowFfmpegVideo = mode.allowsSoftware`），**覆写 `buildVideoRenderers`** 且在 `super` 之后 `out.add(...)` 追加 nextlib 的 `FfmpegVideoRenderer` —— 顺序即优先级（`DefaultTrackSelector` 挑表内第一个支持者），插到最前会让所有文件都走软解。
  **不得覆写 `buildTextRenderers`**：nextlib 自带的 `NextRenderersFactory` 覆写了它且不调 super，会把 media3 原生 `TextRenderer` 从表里拿掉，2026-11-16 的字幕修复（`CaptionStyleCompat` 白字透明底）会静默回退成白字黑底；
   **`buildAudioRenderers` 可挂 `FfmpegAudioRenderer`**（音频优先 FFmpeg：`videoRenderersFactory` 对允许软件解码的档——自动、仅软解——传 `preferFfmpegAudio = mode.allowsSoftware` 恒开；「仅硬解」档不挂）。2026-12-05 判定：某 AVC 文件的 AAC 轨在 `MediaCodecAudioRenderer` 下**永远不就绪**（`audio-advance` 不触发、位置恒 0、整盘卡 BUFFERING），而**同一文件「硬件视频 + FFmpeg 音频」音画俱正常**（日志 `video-init c2.qti.avc.decoder` + `audio-init ffmpeg…-aac` + `first-frame` + READY）；故音频与视频解耦：视频仍硬解优先，只把音频前置 FFmpeg。**必须复用入参 `audioSink`、不得自建 `AudioSink`、不得套任何 `AudioProcessor`** —— 自建 AudioSink 才是倍速/纠偏破音真根因，复用默认 sink 则改速行为与原生逐字一致（`setEnableAudioOutputPlaybackParameters(false)` 仍恒关）。**不设运行时看门狗、不通过 `session.setPlayer` 换播放器做解码切换**：2026-12-05 实测换播放器会丢视频表面、新播放器不出帧（重建后无首帧而当黑屏）。单播侧硬解失败重试在 `PlaybackService`：判据 = `ERROR_CODE_DECODING_FAILED|DECODER_INIT_FAILED` + `ExoPlaybackException.TYPE_RENDERER` + `rendererFormat.sampleMimeType` 为 `video/*`，同一 mediaId **只重试一次**，用 `SOFTWARE` 档重建播放器 → 搬媒体项与位置 → `session.setPlayer` → 释放旧播放器（顺序不可颠倒）。
  门 `FfmpegFallbackWiringTest`。
- **TS 的杜比视界必须走 bundled 解析链**（`media/ts/DolbyVisionExtractorsFactory` → `DolbyVisionTsPayloadReaderFactory` → `DolbyVisionH265Reader`）：TS 的 DV 信令只在 PMT 描述符里（`0xB0`，或 `0x05` + `"DOVI"`），官方 `TsExtractor`/`H265Reader` 不解析它，且 `isVclBodyNalUnit` 会把杜比 RPU（NAL 62/63）排除在样本之外 → 画面偏绿。
  禁止以下已证伪的做法：换 `MediaParserExtractorAdapter` 后端（实测无效，且平台无 TS 时间戳窗口参数 → 时长打回未知、进度条拖不动）、只改 `MediaCodecSelector` 不改 Format（候选解码器 mime 不一致会被丢弃）、自写 `ProgressiveMediaExtractor`（sniff 不复位读指针会 1961 次重 init、全片播不了）。
  `DolbyVisionFormatRewriter` 已删，不得复活。
- **`H265Reader` 的 fork 只许三处逻辑改动**（构造器接 `DolbyVisionConfig`、`parseMediaFormat` 标 DV + **仅 profile 5 且字段为 `NO_VALUE` 时**合成 BT2020/ST2084、`isVclBodyNalUnit` 追加 NAL 62/63）。
  另有**一类必需的机械适配**：官方源的 7 处 checkerframework 注解（`@RequiresNonNull`/`@EnsuresNonNull`/`@MonotonicNonNull`）换成 `@Nullable`——`checker-qual` 不在 app 的编译类路径上（是 media3 的 compileOnly 依赖），保留会编译失败；
  该注解仅编译期有效、不影响运行时。**将来对齐上游时这三类要一起重做**。色彩合成**只对 profile 5**：交叉兼容档（8.x）基础层是标准 HEVC、SPS 已给正确色彩（可能是 HLG 而非 PQ），覆盖会弄坏它。
- **预检**：未知 metadata 交给 Media3 尝试，不臆断高风险。Dolby Vision 在解码器缺失或屏幕不支持时整路拒播（`VideoPlaybackDecisionPolicy`）。
- **seek 预览**：只在拖动进度条（位移超阈值）时出现，点击（无移动）直接 seek；拖动中缓存命中秒出帧、未命中先占位；手势结束立即清空。横滑拖动中**只发 `onSourceSeekPreview`** 让画面跟随、抬手才 `commit`（避免每帧一次真实 seek 风暴）。预览用窗口级 Popup；**Popup offset 相对直接父布局**（按窗口绝对坐标传会随 tile 位置整体错位，必须减父容器 `boundsInWindow` 原点）。
- **重新加载该路会回写位置**：`reloadSource` 重载前记位置、该路 READY 后只 seek 本路（不触发全体 seek；禁止原先只做 stop/setMediaItem/prepare 不记账位置，参考路归零会把逻辑位置拖回 0），判定抽到 `ReloadRestorePolicy`（含 `targetPositionMs` 的夹取与超窗口放弃）并由 `ReloadRestorePolicyTest` 锁住。
- **恢复会话时独立路批量落位**：走 `coordinator.seekDetachedSources(positions, nowMs)` 一次批量（禁止逐路 `coordinator.seekSource(...)`——它每调用一次就把全体同步路写进 `lastExplicitSeekAtMs`，4 路连点等于恢复期间位置循环被整体静默）；恢复链路的 `restorePositionAfterReload` 同属这条链，同步恢复的清退避出口是 `coordinator.syncRestore`。
- **独立路并入全局 seek 对齐链路**：`queueDetachedPositions` 登记 + `dispatchDetachedSeek` 与同步路同拍派发（`seekTo` 内、`updateSeekProgress` 每拍补派未就绪的），复用同样的 `pause()+seekTo` 定位语义；独立路不参与 `updateSeekProgress` 的 settle 判定。禁止**不要在这里补 `pause()`**——恢复时全路本就是暂停态，而 `pause()` 会清 `inFlightSeek/queuedSeek` 把即将派发的 seek 作废。
- **音频**：恒为全音频（每路启音轨）+ 每路独立音量，`player.volume = 主音量 × 该路音量`。`PlaybackCoordinator.applyAudioSelection` 是多路音频写入的**唯一出口**（按路记录已下发的音轨开关与目标音量、值未变即跳过）。
  唯一绕过去重的直写入口 `setAudioRenderingDisabledForSync` **自己负责** `appliedAudioRendering.clear()`（本地图未清则之后 `applyAudioSelection` 会误判「值未变」而不恢复音轨）。
  **单路出声已整体删除**，`ComparisonSession.audioSource` 的位置槽保留（第 5 位）恒写 `"all"`。**纠偏改速的三项配套不得删**：`setEnableAudioOutputPlaybackParameters(false)`、双阈值滞回、改速最小驻留 700ms。
  该开关**恒为 `false` 不得开启**：2026-09-21 真机实测开启后两路在固定时间段同时爆音（改速排空音频处理器链所致）；旧 API 名 `setEnableAudioTrackPlaybackParams` 已废弃、只是转发到新名，不得再用。

- **「打开即自动播放」是全局开关（`AutoPlayPreference.onOpen`），覆盖两条起播途径、机制各在一处**：①**视频库单播**＝点视频库单个视频进 PLAYER 页，`MainActivityPlayer.openPlayer` 内 `controller.prepare()` 后 `if (AutoPlayPreference.onOpen) controller.play()`；
  ②**对比会话工作区**＝就绪汇聚回调里 `if (!playCommandIssued && allActiveSourcesReady() && AutoPlayPreference.onOpen) { playCommandIssued = true; coordinator.playAt(...) }`。
  关闭时两者都停在第 0 帧等用户手动点；手动 `togglePlayback` 走独立路径不受开关影响。持久化键 `auto_play_on_open`（缺省 true＝保持原「打开即播放」）。**排查「关了还自动播」必须先分清是单播还是会话——两条门控不在同一处**。

## 检查页与证据

- **ROI 已从代码彻底移除**（2026-10-01）：检查页的 ROI 行、框选入口与清除按钮已随页面收窄移除，「放大看局部」由双指缩放承担；框选实现（`VideoPane` 的拖动分支、共用表面的描边与坐标换算、页面的 roi 参数）与导出侧的 ROI 放大区/标签已整条删除，老存档里存过的框也不再恢复（恢复了就是给旧会话画一个清不掉的框 + 「ROI 局部放大」条）。会话 codec 的 `roi` 位置槽保留（追加式演进、不删位置槽），读出即忽略、不再写入。`analysis/RegionOfInterest.kt` 保留：它现在只服务**裁剪模式**的切片几何（消费者为 `CompareScreen` 的 `cropRegion`/`applyCropMatrix` 与 `CroppedVideoPane`），与框选无关。
- **冻结链**：进入记 `inspectionPositionMs` 并暂停全部播放器，返回自动恢复进页前播放；页内移动标记/定位更新冻结位置并清空旧的冻结帧对（`clearInspectionEvidence`），不得静默沿用。`FrameInspectionImage` 是冻结帧组合渲染器（缩放/平移图层由调用方经其必传 `modifier` 传入），不是 ROI/保存的前置条件。
- 实时闪烁仅 2 路会话支持（非 2 路禁用选项并显示原因）；闪烁频率统一毫秒（预设 250/500/1000），禁止检查页不得硬编码默认 500L。
- 观察证据（标记 + 复合 PNG）是检查页唯一出口，控制面板不承载；破坏性删除用可撤销 Snackbar，不用确认弹窗。
- 会话源用 URI 引用不复制；恢复前全量可访问性检查，任一不可达整体拒绝恢复；分享导入的 URI 权限须持久化，否则重启无法恢复。
- 检查页是**外层整页滚动**，因此共享视频表面必须关闭自身内容滚动（`contentScrollable = false`），避免 Compose 垂直滚动嵌套与无限高度约束；画面容器 16:9。
- **取帧一律走官方 `FrameExtractor`（`media3-inspector-frame`）**：`FramePairExtractor` 不得再用 `MediaMetadataRetriever.getFrameAtTime`——官方 javadoc 明确后者「不保证该位置有帧、返回附近一帧」，且 `OPTION_CLOSEST` 在无关键帧时开销显著更大。调用点必须在 IO 线程（`getFrame(...).get()` 阻塞等待）。此路径从文件重新解码，**不保证与 ExoPlayer 正在显示的 HDR 画面逐像素一致**，界面须如实标注来源；缩略图那条链的 MMR 规则不在此列（见「缩略图」各条）。
- **对齐恒为「朝高分辨率那一路」**（`FrameAlignment.align`）：低分辨率一路升采样到高分辨率尺寸、高分辨率一路保持原生像素；**禁止降采样**（把 4K 目标压回 1080p 会抹掉要判的超分细节）。检查页没有对齐档位选择器，会话 `alignmentMode` 是 legacy 位置槽（见「数据与实现纪律」）。
  对齐结果带 `resampleNote`（形如「目标帧 1920×1080 → 3840×2160（双线性升采样）」），**必须一路带到界面与证据**：检查页画面区常驻显示该行（无重采样则显示「两帧同为 W×H，未缩放」）。滤波器名只读 `FrameResampler.BILINEAR_LABEL` / `FrameResampler.LANCZOS_LABEL`，禁止各调用点自己写死。
  **放大手法按方向分工**（判据在纯函数 `FrameAlignment.plan`，门 `FrameAlignmentTest` 双向断言）：**被放大的是参考 → Media3 官方 `LanczosResample`**（经 `FrameExtractor.Builder.setEffects(listOf(scaleToFit(w, h)))` 在抽帧管线内完成，不自己写 AGSL 着色器）；
  **被放大的是目标 → CPU 双线性**（不给待检验的一路注入新振铃，免得插值痕迹被当成算法伪影）。**两帧宽高比不同 → 等比缩放 + 居中留边（黑边），禁止非等比拉伸**（真机报障 2026-10-01：16:9 参考被拉成 9:16 的目标尺寸、人脸整体变形），`resampleNote` 随之补「宽高比不同已留边」（判据在 `FrameResampler.scale`，门 `FrameAlignmentTest.mismatchedAspectIsLetterboxedNotStretched` 量留边行数、反向验证把容差调大即红）。
  官方 `scaleToFit` 保比例，结果尺寸与对方不一致、或抽帧失败 → 回落双线性，且 `resampleNote` 必须写**实际**用过的手法。**留边帧的内容画幅必须随结果交出去**（`AlignedFrames.paddedContentAspect`/`paddedSideIsReference` → `FramePair.referenceContentAspect`/`targetContentAspect`）：并排显示要靠它裁掉黑边，位图上看不出来（留边区就是黑的，与画面本身的黑边分不开，扫像素猜不可靠）。
- **导出证据只写缩放事实**：复合 PNG 头部不写 PSNR/SSIM（连「未计算」占位也不许有），只写 `ObservationEvidenceMetadata.resampleLine` 那一行（重采样过照抄 `resampleNote`，否则「两帧同为 W×H，未缩放」）；另带参考/目标路与时间、检查方式、可选性能与解码行（ROI 标签随 ROI 去掉，不再写）。单帧指标（PSNR/SSIM）管线已于 2026-10-01 随「分析当前帧」整体删除（见 `docs/design-log.md`）。
- **取帧失败必须是明确的失败态**：`inspectionPair == null` 且帧操作已停 = 失败，画面区状态行显示失败原因；**禁止**只写「正在提取对比帧…」——pair 恒为 null 时「还在提取」与「提取失败」无法区分，用户看到的是一次不存在的中转等待。

## 数据与实现纪律

- REF 唯一性由角色变更、导入确认与会话恢复三处共同维护（恰好一个 REF）；选择新 REF 自动降级旧参考路，角色点击同步更新 sourceRoles 与 referenceSource。
- **会话 codec 追加式演进**：新字段追加末尾，旧会话缺字段按默认读；**已废字段只保留位置槽、不删槽**（`audioSource` 第 5 位、`liveComparisonMode` 第 21 位）——codec 按索引读写，删槽会让所有已存会话整体错位。`decode` 的字段数**上界必须去掉**（曾硬编码成 36 与 encode 字段数正好相等，追加字段忘抬高就 `require` 失败 → `runCatching{}.getOrNull()` 静默丢弃整条会话）。detached 当前位置不跨应用持久化，但 Activity/播放器重建期间保留。
- **视频身份 `"video-N"` 由下标派生，禁止重排 `selectedUris`/`players` 来改显示顺序**：`sourceRoles`/`referenceSource`/`analysisTargetSource`/`offsetsMs`/`markers[].sourceId`/`loops[].target`/`sourceVolumes`/`perSourceMuted`/`sourceSpeeds`/`detachedSources` 全按身份键，重排数组要求全部同步置换，漏一处即静默错位（调音量作用到别的视频上且不报错）；
  且格位换绑 player = 重绑表面 = 黑帧。顺序只落**座位表** `displayOrder[slot] = 身份序号`（空表 = 自然顺序），`videos` 按显示序装配、身份与格位分离。门 `VideoDisplayOrderTest`、`VideoReorderSurfaceStabilityTest`（后者判 PlayerView **实例与绑定**都不变；
  只判实例的弱版本曾漏掉换绑缺陷而假绿）。
- **可换序的分格网格必须所有 pane 同父**：`Column{Row{pane}}` 跨行换序会让 pane 换父容器 → View 重建 → 表面销毁；`FlowRow` 同样不可用（测量时索取 intrinsic 尺寸，而 `VideoPane` 含 `BoxWithConstraints` → SubcomposeLayout 不支持 intrinsic，直接抛异常）。定案 `ReorderablePaneGrid`（自定义 `Layout`，显式 `Constraints` 测量，组合顺序按身份固定、换序只改 `placeRelative`）。**真机已复验（2026-09-28）：拖拽换序不出现黑帧**，即「换序不重挂表面」在真实 SurfaceView 上同样成立。
- **编号跟显示位置、绑定跟身份**：`CompareVideo.displayNumber` 由装配方（`MainActivity` 的 `videos = VideoDisplayOrder.normalize(...).mapIndexedNotNull { slot, identity -> ... }`）写入 `slot + 1`，是「身份 → 编号」的**唯一**换算点；
  其余显示点（画面徽章、检查页、偏移行、循环目标下拉、seek 预览）只读该字段，禁止各自从 `id` 反解（否则拖序后停在旧值——用户报障「顺序调换了但视频 n 不变」）。绑定（偏移/音量/标记/循环目标）一律继续用身份键 `video-N`，**禁止**改成用显示编号，否则拖序后设置会挂到别的视频上。
  `displayNumber == 0`（未填）时回落身份编号。排序列表显示**文件名**（同名按身份补「(n)」后缀），不带位置序号。门 `VideoDisplayNumberTest`。
- **循环目标失效两侧必须同判据**：`loops[].target` 存身份键；身份在本会话查不到（如新会话路数变少）时，**界面**显示「整体」、**执行**（循环回跳）走整体分支，两侧用同一条判据。禁止界面显示裸键（`video-2`）而执行侧静默什么都不做（用户以为在整体循环、实际循环没动）。替换视频（`replaceSingleVideo`）只换格位内容、身份键不变，故**不清空**循环目标。
- **路数变更只走槽位停用，禁止压缩 `selectedUris`**：身份键 `"video-N"` 由下标派生，压缩数组要求同步置换 9 类按位置状态，漏一处即静默错位。停用记 `removedSlots`（已删除，**入档**）与 `hiddenSlots`（已隐藏，**不入档**，重进默认可见）；四类视图（画面路 / 列表行 / 活跃数 / 可加空槽）一律经 `VideoSlotPolicy` 导出，禁止各处自行 filter。路数上限 4、下限 2，判据恒取**活跃路数**（隐藏与删除都减它，但隐藏不改变列表行数）；不可用一律用禁用态（`enabled = false`），不得用出现/消失表达。编号只数画面路（停用槽不占号）。门 `VideoSlotPolicyTest`。
- **活跃路一律走 `activeSourceIds`/`activeIdentities`/`activePlayers`，禁止 `players.take(selectedUris.size)`**：后者把隐藏与已删除的槽也算进「应该就绪/应该播完」，而停用路 `stop()` 后既非 `READY` 也非 `ENDED` → 「等待所有视频准备完成」卡死、「重播全部」不出现、恢复定位必然超时（真机已复现三条）。
  三者同源，都以 `inactiveSlots = removedSlots + hiddenSlots` 为准；`activeSourceIds` **不得**基于 `playableSourceIds`（它只在 `loadVideos` 算一次，补路的新槽不在其中 → 添加后无法播放）。
  需要「全部路」语义时加 `@allow-all-sources` 豁免。取身份号必须 `activePlayers.zip(activeIdentities)` 配对，`forEachIndexed` 的下标是**活跃序号**不是身份号。门 `ActiveSourceSetTest`。
- **改变槽位内容后必须 `refreshPlayableSources()`**：`playableSourceIds`（答「本设备能不能正确解码」，拦杜比视界）原先只在 `loadVideos` 算一次，补路/撤回/重建播放器/替换单路都不重算它，而它在 6 个消费点被判据使用（就绪判定、纠偏、seek、`syncActive`）→ 新槽被判「不可播」，整页无法播放。四处统一调用 `MainActivity.refreshPlayableSources()`。它与 `activeSourceIds` 分工不同、不可互替：后者答「本次会话参不参与」（拦隐藏/已删除）。
- **`stop()` 过的路恢复时必须显式 `prepare()`**：`stop()` 后 `prepare()` 不会自动重来，`readyStates` 恒 false → 卡「等待所有视频准备完成」。隐藏恢复与**删除撤回**两处都要 prepare（撤回分支曾漏，真机复现）。门 `ActiveSourceSetTest`。
- **已 `release()` 的播放器不得再复用**：`ExoPlayer.release()` **不清 timeline**，`mediaItemCount` 仍是旧值（1.11.1 实测 release 前后都是 1），故「删除 → 撤回窗口过期 → 点加号补路」复用该槽时，挂载判据 `mediaItemCount == 0` 恒 false → **静默跳过挂载** → 新路永不加载（画面空白）。
  `rebuildPlayersForSlots` 必须在挂载循环前用 `releasedPlayerSlots(players)` 找出已释放的下标并 `createExoPlayer` 换掉；**不得**改为从 `players` 列表移除元素（下标 = 身份号，全仓按 `players[identity]` 取实例，移除即全仓错位）。
  门 `ReleasedPlayerSlotTest`（用真实 `ExoPlayer` 复现 release 语义）。
- **隐藏与删除的资源策略不同**：隐藏只 `stop()` 并**保留播放器实例**（可瞬时恢复；重建会重挂表面 → 黑 80~150ms）；删除在**撤回窗口过期后**才 `release()` 并清空该路设置（`offsetsMs`/`sourceRoles`/`sourceVolumes`/`sourceMutedSources`/`sourceSpeeds`/`videoNames`/`markers[].sourceId`/`liveBitrateBps`/`playbackTelemetry`/`readyStates`/`blockedStates`/`bufferStartsAtMs`/`renderTrackers`/`bitrateInFlight`/`performanceStates`/`syncTelemetry`/`degradedSources`）。
  **删除过的槽位会被 `VideoSlotPolicy.availableSlots` 优先复用**，故凡**以身份为键**的状态都必须在此清掉，否则被下一个视频静默继承（码率沿用旧值、漂移峰值被 `SyncTelemetryCalculator.update` 的 previousPeak 继承、`degradedSources` 残留让新路被排除出同步纠偏）；
  新增此类容器时同步登记，门 `SlotStateCleanupTest` 扫 `finalizeDeleteVideoSlot` 函数体锁定（瞬态容器可登记豁免并写明理由）。恢复隐藏路走 `coordinator.reattachSource`（**不得**用 `seekSource`——它内部 `detachedSourceIds.add`，会把恢复的路永久标成独立路），并显式 `prepare()`（被 `stop()` 的路不会自动重来，否则 readyStates 恒 false 卡在「等待准备」）。
  加号补路**复用已删除的槽位**（身份键被新视频继承，故不新造身份），补路须清该槽旧别名并异步读元数据（不读则列表名回落编号，要重进会话才出文件名）。隐藏或删除**参考路**时走共用的 `ensureReferenceIsActive()` 自动改指剩余活跃路。
  循环目标指向被隐藏或已删除的路时退回「整体」，界面与执行两侧同判据。
- **会话 id 稳定、不随路数变化**：`currentSessionId` 只在 `loadVideos`（新建/恢复会话）定型，`saveSession` 复用它。禁止用 `selectedUris.joinToString("|")` 现算——增删路数会改该串，而 `SessionLibrary.upsert` 按 id 判重 → 补一路就在项目库里多出一条新会话（真机已复现）。同理 `removedSlots` 必须在 `loadVideos` **之前**恢复，且 `loadVideos` 只在非恢复流程清空它。
- **项目库显示活跃路数**：`HomeScreen.kt` 用 `session.activeVideoCount`（= `videoUris.size` − 已删除槽数；隐藏是临时态不入档、不计入），**不得**用 `videoUris.size` —— 删除不压缩该数组，直接显示会让删掉一路后路数不变（真机报障）。
- 会话持久化字段：参考路、偏移、步长、步进模式、音量、每路音量与静音（sourceVolumes/perSourceMuted）、速度、角色、标记、ROI（**legacy 位置槽**：页面已无 ROI 任何入口，读出即忽略，不恢复、不导出）、检查模式、对齐模式（**legacy 位置槽**，codec `offset+14`：只照位读写、不参与任何逻辑，对齐恒为朝高分辨率自动对齐；
  删掉中间这格会让其后字段整体错位、老存档被静默丢弃）、性能覆盖、视频标识与参数覆盖（videoOverlayEnabled，**默认关**）、高级指标展开（**legacy 位置槽**：指标区已删，保留只为 codec 下标不错位）、分析目标、闪烁间隔、A-B 循环区间（loopStartMs/loopEndMs）、静音、显示模式、同步/异步档（asyncMode）、工具栏自动循环（autoReplay）、**每路自定义名与显示顺序**（videoNames 按身份存、displayOrder 座位表）、**已删除槽位**（removedSlots），codec 末尾追加三槽；
  抽屉开关、页面位置、弹窗状态、**隐藏态**属界面状态，不持久化，也不触发播放器重建、暂停或重新 seek。
- 步长档位：`InspectionSettings.stepTimeOptionsMs`（5/10/30/60 秒）与 `stepFrameOptions`（1/3/5/10 帧），`stepMs` 默认 5000；FPS 模式按参考路实际帧率算单帧时长（`FrameStepPolicy`）。
- 缩略图：`VideoThumbnailReader` 最长边 512；**持久缓存**在 `cacheDir/thumbnails/`（键 = `SHA-256(uri:指纹)`），跨进程传输文件在 `cacheDir/thumb-transport/`（主进程读走即删）；HomeScreen 另持 `LruCache(64)` 键 uri。
- **缩略图必须先查磁盘缓存再取帧**：读取顺序 = 磁盘缓存 → MMR → `:thumb` 进程，抓到的新图也要落盘。缓存键**必须含文件指纹**（`OpenableColumns.SIZE`）**与 `CACHE_ALGORITHM_VERSION`**：只用 URI 哈希会在用户换同名文件后长期显示旧图；
  不含算法版本则改了选帧/渲染逻辑后**旧缓存继续命中**，表现为「修了跟没修一样」（2026-09-23 实测）。**指纹取不到时跳过缓存**（拿不可靠的键缓存比不缓存更糟）。改任何影响「取哪一帧/怎么渲染」的逻辑 → **必须递增 `CACHE_ALGORITHM_VERSION`**。
  门 `ThumbnailCpuPathForbiddenTest.readerConsultsDiskCacheBeforeGrabbing`（判读取路径上真有查询，不是「存在缓存类」——类写了没接线与根本没做缓存症状完全相同）、`.diskCacheKeyIncludesAlgorithmVersion`、`ThumbnailDiskCacheTest`（含指纹变化必须不命中、损坏/空文件必须删掉、超限必须淘汰）。
- **取帧时间点禁止写死 0ms；MMR 必须用 `OPTION_CLOSEST`**：片头黑场/淡入是常见剪辑手法，固定取第 0 帧必然全黑。在 `ThumbnailFrameSelection.candidateTimestampsMs()`（1/2/3/5/8/12 秒）各取一帧、按平均亮度挑**第一个达标的**；首个候选点够亮就立刻停手（正常视频不因此变慢）。全都不达标时**取最亮的那张，禁止返回空**。黑帧阈值 `BLACK_LUMINANCE_THRESHOLD`（16，保守取值）。
  **禁止 `OPTION_CLOSEST_SYNC`**：它取的是**关键帧**（AOSP `MediaMetadataRetriever.java` 原文「a sync frame that has a timestamp closest to …」），关键帧间隔常超过 3 秒 → 多个候选**返回同一张**、亮度完全相同，筛选形同虚设（2026-09-23 真机「黑开头没变化」根因）。`OPTION_CLOSEST` 才取「最接近时刻的帧，不必是关键帧」。
  **候选点最远必须 ≥ 8 秒**：2026-09-23 真机读数显示杜比视界演示片在 0/1/2/3 秒四点**全部** `lum=0`，旧候选（止于 3 秒）整段落在黑场里，筛选等于没做。
  **禁止用 `OPTION_CLOSEST_SYNC` 探测**（2026-09-24 真机**证伪**「关键帧探测 + CLOSEST 精取」的省时方案）：同一时间点 `t=5000ms`，`OPTION_CLOSEST_SYNC` 给 `lum=16`（达标）、`OPTION_CLOSEST` 给 `lum=5`（暗）—— **两者取的是不同的帧**。于是探测在 `t=5s` 就误判达标并收手，精取交付的却是暗帧；反不如用 CLOSEST 扫到 `t=12s` 拿 `lum=36` 的亮帧。**探测值必须就是交付值**，这条路上没有便宜的近似。判据引用 `OPTION_CLOSEST` 时**必须带逗号**，否则会被 `OPTION_CLOSEST_SYNC` 前缀误命中。
  门 `ThumbnailFrameSelectionTest`（`darkFirstFrameIsSkipped` / `brightFirstFrameWins` / `allDarkPicksBrightestInsteadOfGivingUp` / `candidatesCoverLongBlackIntro`）、`ThumbnailCpuPathForbiddenTest.frameTimeIsNotHardcodedToZero`（同时判禁用 `OPTION_CLOSEST_SYNC`）。
- **GPU 抓帧路径禁止 `seekTo`；改用「按间隔多帧采样」越过片头黑场**（2026-09-23 真机两轮定论）：这条路径服务的正是 MPEG-TS / 杜比视界，而这类流**时长常常未知**（`MainActivityPlayers.kt` 的 `TS_TIMESTAMP_SEARCH_BYTES` 就是为「PCR 扫不到 → 时长为 `TIME_UNSET` → 拖不动」加的）。时长未知时 `seekTo` 落不到目标位置、等不到新帧 → 空等到超时（真机实证：`thumb:service dark lum=1, seek 1000ms` 之后就是 `thumb:client timeout`）→ 该 URI 连败两次**触发熔断** → 进程存活期间再也不尝试。
  **采样必须加速播放**（`GRAB_PLAYBACK_SPEED`）：采样按**墙钟**推进，实时播放时 6 秒预算只覆盖约 6 秒内容，而真机实测黑场长达**十余秒** —— `Dolby OnOff.ts` 采满 16 次、`chosen lum=5`（阈值 16），交出的仍是暗图。倍速过高会因丢帧拖长实际推进时间，收益反降，故取 3。
  **采样机制**：不 seek，让播放**自然推进**；按 `SAMPLE_INTERVAL_MS`（400ms）节流的是**读回**（`glReadPixels` 很贵），始终只留最亮的一张，直到够亮或 `SAMPLE_BUDGET_MS`（6s）用尽。超时/预算用尽时**交出最亮帧而非判失败**——失败连败两次触发熔断会让该 URI 彻底没有缩略图。
帧回调必须**每帧消费**（`updateTexImage`），不得因「不需要这一帧」跳过：否则 BufferQueue 堆满 → 解码器阻塞 → 后续帧不再到达。且 `captureFrame` 里**不得**再调一次 `updateTexImage`（会消费掉下一帧，使「取到的帧」与「刚通知的帧」错位）。
  门 `ThumbnailCpuPathForbiddenTest.serviceMustNotSeekWhileGrabbing` / `.serviceSamplesMultipleFrames` / `.grabberConsumesEveryFrameExactlyOnce` / `.grabberPlaysFasterToCrossLongBlackIntro`。
- **MPEG-TS 必须直接跳过 MMR 探测**：系统 `MediaMetadataRetriever` 对 TS **必然**读不出元数据，而那次尝试实测耗 **2.23 秒**（真机读数 2026-09-24：`thumb:read` 11:43:43.926 → `no metadata` 11:43:46.153），结论每次都一样。
  按容器预判（`VideoContainerMime.isMpegTs`，认 `.ts`/`.m2ts`/`.mts`）直接走 `:thumb`，TS 总耗时 6.9s → 约 4.7s。即使某个 TS 其实 MMR 能读，跳过它也只是走 GPU 路径（同样出图），**不会出错图**。
  门 `ThumbnailCpuPathForbiddenTest.readerSkipsMmrForTransportStream`（同时判「判定写了但没接线」这一态）、`VideoContainerMimeTest.mpegTsPredicateCoversAllExtensionsWithoutFalsePositives`（覆盖三种扩展名，且不得误判其他容器）。
- **MMR 读不出元数据的容器必须记住**：MPEG-TS 这类容器**每次都必然**走到 `no metadata, defer to thumb process`，单次实测耗 **2.5 秒**。`VideoThumbnailReader.mmrUnusableUris` 记下该 URI，下次直接走 `:thumb`。键用 URI 字符串——**容器是否被系统解析器支持是容器级属性**，与文件内容无关，故用户换文件也不必重试。门 `ThumbnailCpuPathForbiddenTest.mmrRemembersUnsupportedContainers`（判「只加不查」也算缺——只加不查等于没记忆）。
- **MMR 取帧必须用 `BitmapParams` 指定 `ARGB_8888`**（防御性修复，2026-09-23）：真机读数（`cfg=ARGB_8888`）**证明 DV 全黑的实际原因是片头黑场，并非本项**；本项挡的是另一类真实缺陷，故保留。
  HDR/DV 流取帧时系统可能返回 `Config#HARDWARE`（或 F16）位图，而 `Bitmap.getPixels()` 对 HARDWARE **直接抛 `IllegalStateException`**（AOSP `Bitmap.java`：`checkHardware("pixel access is not supported on Config#HARDWARE bitmaps")`）。
  亮度计算走 `getPixels`，异常被 `runCatching` 吞掉 → 亮度恒为 0 → 每一帧都被判成黑帧 → 选帧逻辑等于失效，且 `compress`/缩放也走不了软件路径。门 `ThumbnailCpuPathForbiddenTest.mmrRequestsSoftwareReadableBitmap`（同时判 `setPreferredConfig` 与 `Bitmap.Config.ARGB_8888`——只判前者会放过传其他 config 的写法）、`.cacheAlgorithmVersionBumpedPastBrokenRelease`（版本 ≥ 7）。
- **面包屑里的缩略图读数必须有独立导出入口**：`设置 → 诊断 → 缩略图 → 导出诊断`（`exportThumbnailDiagnostic`）把 `thumb:` 行写到 Downloads。**不要依赖崩溃报告**——`exportCrashReport` 开头判 `report.isBlank()` 直接返回，于是「不崩溃但表现异常」（如 DV 缩略图全黑）时用户手上没有任何导出路径，排查只能靠猜。该导出**不依赖任何开关**（`RuntimeLog` 默认关且不跨重启），且导出后**不清**面包屑（可能连续导出几次复现）。
- **缩略图抓帧禁止走 CPU 平面读取，必须走 GPU**（真机根因，2026-09-23 第六轮定论）：链路是 `SurfaceTexture` → 外部纹理 → 离屏 FBO（目标尺寸）→ `glReadPixels`，实现在 `media/thumb/GlFrameGrabber`。
  `VideoThumbnailReader` 里**不得出现** `ImageReader` / `getPlanes` / `packNv21` / `frameFormatCandidates`。理由（五轮真机面包屑 + AOSP `media/jni/android_media_Utils.cpp` 真源）：厂商私有 10bit 格式（`0x7fa30c09`）的缓冲**CPU 侧不可访问**，两条分支都 SIGSEGV —— 配 `YCBCR_P010` 时 `isPossiblyYUV` 返回 false、绕开厂商 `lockAsyncYCbCr`，`getPlanes()` 能过但读数据崩；
  配 `YUV_420_888` 时 `isPossiblyYUV` 落 `default: return true`，于是**去调厂商对该私有格式的 `lockAsyncYCbCr`**，`getPlanes()` 当场崩（真机实证：`thumb:cvt step=6` 之后 `thumb:cvt planes` 从未出现）。
  GPU 侧正常，依据是同一流在播放器里能正常出画。门 `ThumbnailCpuPathForbiddenTest`。
- **缩略图抓帧必须跑在 `:thumb` 独立进程**（`ThumbnailService`，`android:process=":thumb"`）：native SIGSEGV 绕过所有 Java 兜底，进程内 `try/catch` 完全无效，**崩溃隔离是保证首页不崩的唯一手段**。门 `ThumbnailCpuPathForbiddenTest.serviceRunsInSeparateProcess`（读 Manifest 判 `android:process`）。
- **GL 资源必须在创建它的线程上释放**：EGL 上下文属于「当前线程」，抓帧器 `close()` 必须投递到工作线程（`ThumbnailService.complete` 里的 `Handler(worker.looper).post { … }`）；在协调线程直接 close 会把 `eglMakeCurrent`/`glDelete*` 作用到 current 并不在本线程的上下文上。解绑表面（`setVideoSurface(null)`）可跨线程，顺序仍是**先解绑、再释放 GL、最后 release 播放器**。门 `ThumbnailCpuPathForbiddenTest.glResourcesAreClosedOnOwningThread`。
- **抓帧失败必须熔断**：同一 URI 连败 `ThumbnailProtocol.FAILURE_LIMIT`（2）次后不再发请求（成功才清零）。少了它首页每次重组都会重新拉起 `:thumb` 进程再崩一次，表现为首页持续卡顿——比缩略图缺失更糟。门 `ThumbnailProtocolTest.guard*`。
- **抓帧必须用 `DolbyVisionExtractorsFactory`**，禁止裸 `ExoPlayer.Builder(ctx).build()`：官方 `TsExtractor` 不解析 PMT 里的杜比视界描述符，且把 RPU（NAL 62）/增强层（NAL 63）排除在样本外 → 视频轨一个样本都拿不到、一帧都不渲染（表现为永远超时）。门 `ThumbnailCpuPathForbiddenTest.serviceUsesDolbyVisionExtractorsFactory`。
- **`MediaMetadataRetriever` 读不出元数据时不要取帧，交给 `:thumb` 进程**（防御性，非崩溃根因）：`VideoThumbnailReader.readWithRetriever` 里 `extractMetadata` 返回 null/≤0 时直接返回 null，不调 `getFrameAtTime`。
  理由：MMR 读不出某容器的宽高即很可能不支持它，没必要赌。**注意 2026-09-22 的教训**：当时把这条当成 native 崩溃根因是**误读**（那份报告的面包屑被截断，完整链条显示 `getFrameAtTime` 正常返回 null 后继续走了后续路径）。
  **读面包屑必须先读头部与完整链路，不得只取末尾片段**：头部（包信息 / 版本号 / 耗时汇总）是最快暴露异常的位置，链路要取起止之间的全部记录 —— 只看到末尾几行容易把「中途截断」当成「崩溃点」。
- 同模式的其它 MMR 取帧点（`analysis/` 的 `SeekPreviewExtractor`）目前**无条件直调 `getFrameAtTime`**，对 TS 源存在读不出帧（或崩溃）风险（2026-09-22 仅报告、未修，待确认）。检查页那条链已改走官方 `FrameExtractor`，两个单张导出（保存参考帧/保存差异图）已随入口一并删除（见本节「取帧一律走官方」条）。
- **GPU 读回必须处理字节序与行序**：`glReadPixels(GL_RGBA, GL_UNSIGNED_BYTE)` 的字节序是 `R,G,B,A`，直接按 int 读在小端设备上会 R/B 对调；GL 原点在**左下**、`Bitmap` 在**左上**，读回必须翻行。两者写错都**不抛异常**，只表现为花屏/倒置。门 `ThumbnailProtocolTest.rgbaBytesMapToArgbWithoutChannelSwap` / `multiColumnRowsDoNotShift`（判据用 R/G/B 互不相同的像素，对称色会让通道错位假绿）。
- **表面释放顺序不可颠倒**：先 `player.setVideoSurface(null)` 解绑，再释放 GL 抓帧器，最后 `player.release()`；反序会让解码器写进已释放的 `ANativeWindow`（同 SIGSEGV）。官方 `Player` 文档即写「表面销毁时 `setVideoSurface(null)`」。
- 保守播放判定按单帧像素量（3168×1440 这类横竖均低于 3840/2160 的 4K 级必须命中）。
- **播放器重建/换源/分析等异步操作必须核对请求代际及 URI、目标、位置等关键状态**，防旧结果覆盖当前状态，异常路径完成收尾。
- **Focus 重构边界**：仅重组 Compose 页面层；`PlaybackCoordinator` 的同步核心、播放器、会话、标记、ROI 与导出逻辑全部保留，不做迁移。
- dex 内中文字符串是 Modified UTF-8，`strings` 默认抓不到；核对进包结果用 grep 直接匹配 UTF-8 字节。

## 页面过渡与视频表面

- **SurfaceView 是独立 Surface**，不能可靠参与父容器的裁剪、位移与叠放；同画布裁剪拼接路径必须用 `TextureView`（HDR/DV 兼容性需真机验证）。
- **旋转黑屏**：非 SDR 视频走 `SurfaceView`，靠 media3 内置 `PlayerView$Api34.setSurfaceLifecycleToFollowsAttachment`（SDK 34+；1.11 实测 `PlayerView$Api34.setSurfaceLifecycleToFollowsAttachment(SurfaceView)` 仍在）接管旋转；
  禁止重绑（`clearVideoSurfaceView→setVideoSurfaceView` 会引爆 `ERROR_CODE_UNSPECIFIED`），重建兜底已删。VideoPreview 以方向变化为强制重绑信号（orientationKey），onRelease 先 `setPlayer(null)` 断绑再随重组重绑；
  `PlayerView` 需 `setEnableComposeSurfaceSyncWorkaround(true)`。
- **检查页表面归还**：检查页的 4 路 VideoPreview 是瞬态表面（`transientSurface=true`，不登记），与工作区 PlayerView 抢同一批 player；归还时必须把工作区那只 view **先 `player=null` 再赋回原 player**——`PlayerView.setPlayer` 对同一实例直接早退（media3 1.11 字节码 `this.player == player → return`），早退则 surface 永不归还、工作区黑一帧。诊断看 `pv:<id> release ... transient=` 与 `pv:<id> handback rebound=`。
- **黑帧与预热门控**：video surface 在 View 之间搬动 = 解码器 flush + 从关键帧重解（暂停态同样），是**纯黑 80~150ms**；挪归还时机只是把黑帧搬到别处露出。现契约：① 手势一开始（progress 首次 >0）就 `WorkspaceSurfaceRegistry.reclaimToWorkspace()` 收回表面并逐路重绑；
  ② 提交滑出**起跳前** `awaitWorkspaceWarm`（信号 = `PlaybackPerformanceTracker.lastRenderAtMs()`，上限 `SURFACE_WARM_TIMEOUT_MS=250ms`，超时照常滑出）；
  ③ 非手势离开走 `leaveInspectionWarmed()`（已预热时**同步换页**，走协程会让调用方在换页前复位进度）；④ 手势取消 `reacquireTransient()` 把表面还给检查页瞬态 View；圆角用 `WindowInsets.getRoundedCorner`（API 31+，取不到回退常量）。
  彻底解（后置）：检查页不持有活表面，进页时逐路 PixelCopy 抓帧显示位图。
- **返回预测动效**（设置→播放→「返回预测」，默认关）：单一真源 `navigation/PredictiveBackMotion`，**四个离场页**（工作区、检查页、设置页、设置二级页）必须全部只调它导出的原语（`foregroundScale/foregroundShiftPx/flingTargetPx/closingAlpha/foregroundCornerRadiusDp/backgroundScrimAlpha/commitInterpolator/cancelInterpolator`）——各自手写会出现「圆角漏传落回 32dp 常量」「压根没画底层 scrim」「误用跟手曲线当提交曲线」「起跳点只清 fling 不清 progress」这类编译期合法但观感不统一的写法，`SettingsOverlayWiringTest.allExitingPagesShareTheSameMotionPrimitives` + `everyExitingPageUsesDeviceCornerAndScrim`（计数）守；
  形态按真机截图拟合定案，不得再改：手势段**不缩放**（`foregroundScale` 恒 1.0），顶层 `x = W·p`（跟手上限 = **整屏**，用户确认「从右滑到左能把整个顶层划出去」），底层 `x = 0.25·(顶层位移 − W)`（**同向向右、速度是顶层 1/4**；
  p=1 时归位 0 正好完全露出）；位移走线性 `clamp(progress)`，不用系统前快后缓曲线；**入参必须是顶层实际位移**（含 fling 补完量）而非裸 progress，传 progress 会让松手段底层脱节露白；两者都挂在 `if (手势中)` 里（`backgroundShiftPx` 静止值 = −0.25W，无条件挂会把整页推出屏）；
  底层暗化 `alpha = 0.5·(1 − mergedProgress)`（**越划越亮、到底完全不暗**，用户：「暗色也是一样，从右往左逐渐亮起来」；入参必须是合成进度而非单独 fling，否则提交段又从 0 暗回去）；松手 `FLING_DURATION_MS`（现 450ms）补完；
  **换页在动画末尾执行**；跟手曲线 `PathInterpolator(0.1,0.1,0,1)`；取消段 240ms 滑回、不导航不存盘。勿改成纯位移翻页模型。
- **点击进入子页的动画**（照参考实现 `LyraVoid/FolkPatch` 的 `NavTransitions.kt`）：子页 `slideInHorizontally(initialOffsetX = { it })`＝从右缘整屏滑入 + **420ms** 减速曲线（`ENTER_DURATION_MS` / `enterInterpolator`，不用参考实现的 `tween(340)`——实测偏快），首页 `-it/4 + fadeOut()`；
  实现方式是把宿主的进度从 1 动画到 0（`PredictivePageBackHost` 的 `progress` 语义是「离场进度」）。不许再在页里自建离场进度/进场标志（2026-10-28 已并入宿主）。**scrim 与「首页自身 alpha」是两条互斥通路**：手势/返回路径只走 scrim（首页 alpha 恒 1）、点击进入只走首页淡出，同时开会双倍压暗。

**已提交的返回不可被后续手势的取消撤销**：`catch (CancellationException)` 不只覆盖「用户中途取消手势」，**后续手势会取消上一发处理器的协程**——连续快滑时它会把已经决定的那次返回连动画带 `onDone` 一起撤销（真机日志 14:32:55：`fling p=1.00 f=1.00` 后同一毫秒冒出 `settle 1.00->0.00`，此后无 `flip: commit`、下次手势 `dest=` 仍是 COMPARE = 页面根本没换）。三个处理器各持「提交中」标志，catch 里 `if (!commitInFlight)` 才滑回；门 `SettingsOverlayWiringTest.committedBackCannotBeUndoneByLaterGesture`。

**每一发补间动画都必须能被取消**（代际号 + cancel 句柄）**且其 `onDone` 必须在落地复核前置条件**：补间跑 `FLING_DURATION_MS`（现 450ms），期间用户完全可能已经切页/点了视频，末尾无条件执行捕获的 `performBack()`/`closeSettings()`/`currentGroup = null` 会拿**新状态**再切一次——「从播放页返回项目库立即点视频不进入」「返回后立即点设置没反应」都是这个，且**代际号拦不住**（`onAnimationEnd` 在递增之后才调 onDone）。
修法：调用点捕获出发地，落地写成 `if (appDestination == departure) performBack()`；覆盖页（设置二级页/全部会话/显示范围）统由 `PredictivePageBackHost` 持有代际号与 cancel 句柄，落地复核 `stillActive`（`if (stillActive) currentDismiss()`）。
宿主的 `settle` 里 `onDone` 必须**无条件**调（曾写成 `if (target >= 1f) onDone()`，而点击进入那发 target=0 → 回调永不执行 → `entering` 永卡 true → 底页淡出/压暗分流永久停在进场态 = 「暗度与播放页不一致」）。
返回处理器一律叠 `&& overlayVisible/settingsOpen`：覆盖层淡出期间 composable 仍活着，不让位就会吃掉页面级返回（只把子页置空，用户看不到变化 = 「回不到项目库、只能循环」）。门：`SettingsOverlayWiringTest` 的 `everySettleAnimationIsCancellable`/`settleCallbacksRecheckPreconditionAtLanding`/`subPageCallbackRunsOnEnterToo`（按函数体判且先剥注释——只判字符串会被注释与别的引用蒙混过关）。

**动效三个数值口径**：提交段曲线**线性**（`PathInterpolator(0.05,0.7,0.1,1)` 前 **10% 时长**就走完 0.06→0.62，读成「一松手就飞完」；线性把整段时长均摊，门 `commitPhaseIsLinear`）；进入时长 **420ms**（门 `enterDurationIsLongEnough`）；**入场进度不得在组合期读浮点**——`flipActive` 只读布尔 `entryActive`，浮点值只在 `graphicsLayer{}` 绘制期读（读浮点 = 动画每帧重组整个 `CompareScreen`，真机日志 `ui=98fps p99=33 max=107 slow=24/246`；门 `entryProgressIsNotReadDuringComposition`）。

**落地闪两条真根因**：① **必须先换页、后复位**（`setPredictiveProgress(0f)` 排在导航之前会把「恢复 identity 的离场页」画上屏幕）；② 变换只认手势开始时定性的 `predictiveClosingDest`（离场页），不认实时 page。复位还须等换页真正落地（组合感知 destination 变化比 commit 晚 31~60ms）。
- **不上 NavHost**：底层页（项目库/工作区）必须常驻组合，PlayerView 表面才能全程不搬迁；NavHost 会真正卸载离场页触发重绑（=黑帧），其返回栈/深链/状态保存本项目全用不到。代价是手写方须自己维护「动画跑完→换页→复位」的严格顺序（逐帧状态打 `flip:` 日志便于核对）。
- **edge-to-edge 手势条区横带**：`enableEdgeToEdge` 需显式 `SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)`（默认样式浅色主题垫白 scrim）；`window.isNavigationBarContrastEnforced` 关闭；面板延伸到屏底（否则页面 Scaffold 背景会从面板下方露出）。排查顺序：先看带子是否随主题翻转（系统层），再看是否页面背景色（布局层）。

## 缓冲与性能（现行值）

| 配置 | 值 | 依据 |
|------|-----|------|
| LoadControl `minBuffer`／`maxBuffer` | 10s／10s | min＝max 的旧配方是 bursty（装满→耗尽→重装）；maxBuffer 太小放不下完整 GOP 会无限停滞 |
| `bufferForPlayback`／`bufferForPlaybackAfterRebuffer` | 1s／5s | seek 后快速 READY／重缓冲后多缓冲点再播 |
| `targetBufferBytes` | 16MB/路 | 多路内存给足（依赖 `largeHeap`） |
| `prioritizeTimeOverSizeThresholds` | true | 装载优先级按时间而非字节 |
| `ProgressiveMediaSource` 加载检查间隔 | 32KB | 默认 1MB 在并发加载时反应迟钝 |
| `largeHeap` | 开启 | 4 路解码 + 缓冲默认堆吃紧，GC 频繁 → 卡顿 |
| 音频改速 | `setEnableAudioOutputPlaybackParameters(false)` | 恒关；开启会爆音，见「播放与同步 → 音频」三项配套 |
| UI 遥测刷新 | 500ms | 每 100ms 写 mutableStateMap 会强制 Compose 重组拖慢 UI 线程 → 渲染延迟 → 缓冲；控制面板打开时降频到 250ms |
| 高频 state 独立存放 | `isPlayingState` / `logicalPositionState` 各自一个 `mutableStateOf` | Compose 失效粒度是 **state 对象本身**：位置每 50ms 写一次会连带失效读过 `isPlaying` 的根 lambda，使 `videos` 与 `PerVideoControls` 每拍重建且跳过失败。**新增高频 state 不得再塞进已有 state 对象** |
| 解码方式遥测 | `onVideoDecoderInitialized` + `DecoderInfo` | 显示每路硬解/软解，排查软解瓶颈 |

## 已知限制（容器与缩略图）

- **已知缺口（杜比视界）**：① MPEG-TS 缩略图：抓帧已改走 **GPU + `:thumb` 独立进程**（`media/thumb/`，规则见本文「已知限制（容器与缩略图）」）；`ImageReader` 的 CPU 平面读取经五轮真机证伪（厂商 10bit 缓冲 CPU 侧不可访问）已整块删除；真机已出图并复验（2026-09-24 读数：六路全部取到有画面的帧）；杜比视界演示片片头黑场（数秒至十余秒）靠**MMR 候选扩到 12 秒 + GPU 加速播放多帧采样**越过，**MPEG-TS 另按容器预判跳过 MMR 探测**（每次省约 2.2 秒白费扫描）。② PMT 里只有 registration（`0x05`+`"DOVI"`）而无 `0xB0` 的流读不到 profile/level，仍按 HEVC 处理（靠 DV 解码器优先序兜底）。
