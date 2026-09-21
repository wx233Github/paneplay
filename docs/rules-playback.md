# 实现契约（VideoCompare）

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
- **漂移纠偏**：死区 120ms 进 / 40ms 出（更小的差值一律忽略）；20~250ms 用速度 0.97/1.03 微调（双阈值滞回 + 最小驻留 700ms）；>250ms 才 reseek（每路 2 秒节流，目标 = 逻辑位置本身，不做前瞻）。定位期间暂停逻辑位回写与自动纠偏。**异步档（allSourcesAsync）整体不做 correctDrift**——自动循环把短路回 0 后会被按逻辑轴 reseek 回片尾，死循环尾部缓冲。
- **追不上的路要主动退避**：判定用「10s 窗口内 reseek ≥ 3 次」（不能用「连续 N 次没落进容差」——那种路每次都落到了目标只是站不住，会一直自愈永不触发）。自愈路径：用户显式 sync（`seekTo`/`playAt`/`syncRestore` 清退避）与 30 秒冷却后放行一次。日志 `backoff src=… N秒内 reseek M 次仍站不住`。
- **降级不锁场，且必须告知 SyncCoordinator**：降级集合写入必须走 `setDegraded`/`clearDegraded` 单一出口并同步 `coordinator.setExcludedFromSync`，状态切换落日志。**参考路永不降级**。coordinator 不知道降级会导致「降级 → 拽回 → 再缓冲」死循环。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。**`buffer:end` 的 `lost` 是累计内插丢帧**（4K60 HDR 下各漏若干帧属正常，持续两位数增长不等于解码失败；判「这条路不行」要看它是否持续 BUFFERING + reseek 纠缠）。
- **播放态 UI 读「请求」不读「出帧」，但必须排除播完**：读 `playWhenReady`（经 `PlayerController.isPlayRequested`），禁止读 `ExoPlayer.isPlaying`——它表示正在出帧，缓冲期为 false，会让缓冲 spinner 不显示、重缓冲时图标闪回「播放」。**但 `playWhenReady` 在 `STATE_ENDED` 后仍为 true**（它是「意图播放」不是「正在出帧」），只读它会把播完的路算成在播 → 工具栏全播完后仍显「暂停全部」（不切「重播全部」），且 `togglePlayback` 的 `shouldPlay = !anySourcePlayingState` 把首点判成暂停，要再点一次才真重播（用户报障「播放按钮不自动变重播、要手点一下」）。**且 `dispatchSeek` 定位前必须 `pause()`，会把 `playWhenReady` 一并擦掉**——重播走 seek 链（`seek(0, resume=true)`）时会读成未播放，按钮先闪播放键再跳回暂停键（用户报障「点重播先显示未播放状态」）。三条在播判据（`isSourcePlaying`/`anySourcePlaying`/`anySyncSourcePlaying`）统一走**唯一实现** `PlaybackCoordinator.isActivelyPlaying() = (isPlayRequested || seekResumePending) && !isEnded`，禁止任一处另写 `isPlayRequested`；待恢复重播本身就是要播的意图。禁止**不得**给 `seekResumePending` 加 detached 限定——恢复期 `playAt` 遍历 `activePlayers()`、独立路同样 `play()`（契约「位置独立、播放跟随」），提前读作「在播」是前瞻正确，加了限定反而让该路在对齐完成时跳一下（`pendingSeekResumeAnticipatesPlaybackForDetachedSourceToo` 锁死）。`pauseSync`/`pauseAll` 必须清 `seekResumePending`（否则用户主动暂停会被撑成「在播」，`userPauseDuringPendingSeekResumeStillShowsPaused` 锁死）。裸 ExoPlayer 状态不驱动 Compose 重组，必须经可观察镜像。
- **播放/暂停作用域分两档**：独立路位置独立、**播放也独立**——用户手势（双击中央/单格播放键）只作用同步集合（`pauseSync`/`playAtSync`/`anySyncSourcePlaying`）；工具栏按钮文案是「播放全部/暂停全部」，走全量（`pauseAll`/`playAt`）含独立路。离场/重建/换源用 `pauseAll`，恢复链路的统一起播走 `playAt`。全局 seek 与 A-B 循环只作用于同步集合；同步恢复清除 detached 并重对齐。
- **同步作用域的命令只走 `synchronizedPlayers()`**：seek/纠偏/步进、整体暂停与播放、长按变速、整体消音统一收口到该集合。禁止混用 `activePlayers()`（含独立路）——会让全局命令泄漏到独立路。
- **`sourceSeekCommit` 分支顺序**：detached 路优先单路 `seekSource` → 异步档 `seekSource` → 同步档全局锚定。同步档拖任意路（含 REF）= 全局 seekTo；异步档单路定位并标 detached。漏 detached 分支会让独立路拖进度条不响应，却把其余同步路拉去对齐。
- **单路速度**：判定 `allSourcesAsync || coordinator.isSourceDetached(sourceId)`（入口 `onSourceSpeedChange`）；同步档的同步路调速度=改全局，但必须显式 `coordinator.clearSourceSpeed(sourceId)` 清残留覆盖（`setPlaybackSpeed` 的 `speedFor` 会保留旧覆盖）。单路速度不跨会话持久化（恢复忽略 sourceSpeeds，codec 字段兼容保留）。`onSourceDetach` 必须 `saveSession()`（detachedSources 随会话持久化）。
- **长短不一的同步重播**：全播完（allEnded）→ 全局 seek(0) 重播；部分路播完（短路先 ENDED）→ 点短路自身 tile 走单路重看并变独立路（`toggleSourcePlay` 的 atEnd 分支：seek(0)+play、脱同步）。`onToggleSourcePlay` 同步档分支必须把 `coordinator.isSourceEnded(sourceId)` 也纳入单路重看，否则短路走全局 togglePlayback → `allActiveSourcesReady()` 恒 false → 卡「等待准备」。
- **工具栏自动循环（autoReplay）**：随会话存档恢复（新会话 `loadVideos` 才重置）。同步档 = 同步集合全部非独立路 ENDED 才整体回 0；异步档/独立路 = 各自 ENDED 各自回 0，走 `coordinator.replaySource`（不用 `seekSource`——会把异步路误转独立且 ENDED 路落成暂停停首帧）；按路节流 800ms。
- **播完露出重播入口**（判据 `ReplayEntryPolicy`）：单路 `ENDED` 时该路控制层强制露出（`shouldRevealControlsOnEnded`），否则「单格播放键」的播完态图标虽已是 `Replay`，但整颗被 `showSurfaceControls` 藏着，手机无 hover/焦点 = 看不到任何重播入口。工具栏左固定键在全播完时切 `Replay` +「重播全部」（`isGlobalReplay`），禁止仍显 PlayArrow+「播放全部」。两处判定在 `autoReplay` 开启时**一律为假**（正在循环，没有停留态）。`isGlobalReplay` 里 `anySourcePlaying` 优先于 `allEnded`——播完态由位置循环汇聚、与播放态差一拍，两值同真时按「在播」显示。判定读**可观察镜像**（`endedSourcesState`/`allSourcesEndedState`，位置循环内汇聚），禁止直读 `coordinator.isSourceEnded`（裸 ExoPlayer 状态不驱动重组）。
- **A-B 循环**（UI 名「区间循环」）：手动激活/退出、激活态不持久化；多组列表持久化、行内互斥激活；循环回跳不拉异步路；偏移微调 ±10ms/次。
- **长按变速**：入口只有「视频画面任意位置 = `holdSpeed` 变速快进」一处，**只在播放态进入**（暂停态无效果，只会留一个假的「倍速播放中」徽章）。收尾必须另挂 `pointerInput` 等抬手发 hold-end，且走 try/finally 兜底（持按中控件离组或自动隐藏会取消手势协程，漏发会永久污染 speed/静音/音频）。自动隐藏抑制在着手(down)即生效。长按态的可观察性由 `publishHoldState()` 写 `holdActiveState`/`holdSourceState` 两个 `mutableStateOf` 保证（长按目标路的徽章读它们，不读普通 `mutableSetOf`）——不要让徽章显隐取决于「长按期间是否恰好有别的 state 触发重组」。
带「无音频时钟」目的的长按变速只允许 `PlaybackCoordinator.setAudioRenderingDisabledForSync()`（同步集合）或 `setSourceMuted(sourceId, true)` + 还原（独立路）——禁止**禁止写全局 `isMuted`**（用户可见、随会话存档持久化，且 `endHoldStep` 有提前 return 的路径会让静音永久残留）；音量滑杆不得用 `enabled = !isMuted` 禁用（会锁死用户）。
- 变速期进度条位置回写必须放行；抑制位须用 coordinator 原始 seek 分量（`hasPendingSeek`/`isSeekResumePending`/`hasPendingPositionCorrection`），不能用 `isSeeking`（含 `isHoldStepping()`，变速时恒 true 会把放行反杀）。
- **步进**：点按走步长（时间 5/10/30/60 秒、逐帧 1/3/5/10 帧，均可自定义），连发定位走 `stepSeekAll` 轻量 seek（不走 pause/统一恢复时序——350ms 连发下完整时序 settle 不齐，inFlightSeek 常挂会吞掉后续 playAt，表现=缓冲常驻、松手不恢复）。长按步进键已删除，步进键只做轻点单步。
- **`SlimSlider` 是自绘控件**，必须用 `semantics { progressBarRangeInfo }` 暴露进度，否则 TalkBack 与自动化测试都读不到。
- **缓冲参数＝统一 `10s/10s`，不分档**：`setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)` + `targetBufferBytes=16MB` + `prioritizeTimeOverSizeThresholds=true`。禁止改回 `max=50s`，禁止再按分辨率/长按态分档（`LoadControl` 在 Builder 时定型、之后不可更换，而播放器在 `onCreate` 就先建了、元数据是异步读的，分档判定恒 false；且 `shouldContinueLoading` 里 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，4x 配 max=50s 会朝 40s 播放量加载 → OOM，`prioritizeTimeOverSizeThresholds=true` 还让这支绕过字节上限）。
- **显示器帧率跟随关闭**：`ExoPlayer.Builder.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)`，并用 `applyRequestedMaxRefreshRate`（`View.setRequestedFrameRate`，API 34+）投最高刷新率。4 路源帧率各异（24/25/27/30fps）各自下发会让最后一个写入者胜出，整个 App 被拖到 24~30Hz。**播放中停在 60Hz 是 LTPO 系统行为，不要再当 bug 修**；勿用 `preferredDisplayModeId` 强制选模式（会抢掉 HDR 播放需要的模式），周期重投也已删除（无效）。
- **解码方式**：设置可切换硬解/纯软解，`DecoderMode` 持久化 `decoder_mode`；Media3 1.11 无 `MediaCodecVideoDecoderFactory`，软硬解通过 `DefaultRenderersFactory.setMediaCodecSelector` 控制（软解 selector 过滤 `softwareOnly`）；切换需重建播放器（保留观察状态，等全部 READY 后 seek 回原位置）；软解模式不提示硬件解码器数量，改为 CPU 提示。
- **TS 的杜比视界必须走 bundled 解析链**（`media/ts/DolbyVisionExtractorsFactory` → `DolbyVisionTsPayloadReaderFactory` → `DolbyVisionH265Reader`）：TS 的 DV 信令只在 PMT 描述符里（`0xB0`，或 `0x05` + `"DOVI"`），官方 `TsExtractor`/`H265Reader` 不解析它，且 `isVclBodyNalUnit` 会把杜比 RPU（NAL 62/63）排除在样本之外 → 画面偏绿。禁止以下已证伪的做法：换 `MediaParserExtractorAdapter` 后端（实测无效，且平台无 TS 时间戳窗口参数 → 时长打回未知、进度条拖不动）、只改 `MediaCodecSelector` 不改 Format（候选解码器 mime 不一致会被丢弃）、自写 `ProgressiveMediaExtractor`（sniff 不复位读指针会 1961 次重 init、全片播不了）。`DolbyVisionFormatRewriter` 已删，不得复活。
- **`H265Reader` 的 fork 只许三处逻辑改动**（构造器接 `DolbyVisionConfig`、`parseMediaFormat` 标 DV + **仅 profile 5 且字段为 `NO_VALUE` 时**合成 BT2020/ST2084、`isVclBodyNalUnit` 追加 NAL 62/63）。另有**一类必需的机械适配**：官方源的 7 处 checkerframework 注解（`@RequiresNonNull`/`@EnsuresNonNull`/`@MonotonicNonNull`）换成 `@Nullable`——`checker-qual` 不在 app 的编译类路径上（是 media3 的 compileOnly 依赖），保留会编译失败；该注解仅编译期有效、不影响运行时。**将来对齐上游时这三类要一起重做**。色彩合成**只对 profile 5**：交叉兼容档（8.x）基础层是标准 HEVC、SPS 已给正确色彩（可能是 HLG 而非 PQ），覆盖会弄坏它。
- **预检**：未知 metadata 交给 Media3 尝试，不臆断高风险。Dolby Vision 在解码器缺失或屏幕不支持时整路拒播（`VideoPlaybackDecisionPolicy`）。
- **seek 预览**：只在拖动进度条（位移超阈值）时出现，点击（无移动）直接 seek；拖动中缓存命中秒出帧、未命中先占位；手势结束立即清空。横滑拖动中**只发 `onSourceSeekPreview`** 让画面跟随、抬手才 `commit`（避免每帧一次真实 seek 风暴）。预览用窗口级 Popup；**Popup offset 相对直接父布局**（按窗口绝对坐标传会随 tile 位置整体错位，必须减父容器 `boundsInWindow` 原点）。
- **重新加载该路会回写位置**：`reloadSource` 重载前记位置、该路 READY 后只 seek 本路（不触发全体 seek；禁止原先只做 stop/setMediaItem/prepare 不记账位置，参考路归零会把逻辑位置拖回 0），判定抽到 `ReloadRestorePolicy`（含 `targetPositionMs` 的夹取与超窗口放弃）并由 `ReloadRestorePolicyTest` 锁住。
- **恢复会话时独立路批量落位**：走 `coordinator.seekDetachedSources(positions, nowMs)` 一次批量（禁止逐路 `coordinator.seekSource(...)`——它每调用一次就把全体同步路写进 `lastExplicitSeekAtMs`，4 路连点等于恢复期间位置循环被整体静默）；恢复链路的 `restorePositionAfterReload` 同属这条链，同步恢复的清退避出口是 `coordinator.syncRestore`。
- **独立路并入全局 seek 对齐链路**：`queueDetachedPositions` 登记 + `dispatchDetachedSeek` 与同步路同拍派发（`seekTo` 内、`updateSeekProgress` 每拍补派未就绪的），复用同样的 `pause()+seekTo` 定位语义；独立路不参与 `updateSeekProgress` 的 settle 判定。禁止**不要在这里补 `pause()`**——恢复时全路本就是暂停态，而 `pause()` 会清 `inFlightSeek/queuedSeek` 把即将派发的 seek 作废。
- **音频**：恒为全音频（每路启音轨）+ 每路独立音量，`player.volume = 主音量 × 该路音量`。`PlaybackCoordinator.applyAudioSelection` 是多路音频写入的**唯一出口**（按路记录已下发的音轨开关与目标音量、值未变即跳过）。唯一绕过去重的直写入口 `setAudioRenderingDisabledForSync` **自己负责** `appliedAudioRendering.clear()`（本地图未清则之后 `applyAudioSelection` 会误判「值未变」而不恢复音轨）。**单路出声已整体删除**，`ComparisonSession.audioSource` 的位置槽保留（第 5 位）恒写 `"all"`。**纠偏改速的三项配套不得删**：`setEnableAudioOutputPlaybackParameters(false)`、双阈值滞回、改速最小驻留 700ms。该开关**恒为 `false` 不得开启**：2026-09-21 真机实测开启后两路在固定时间段同时爆音（改速排空音频处理器链所致）；旧 API 名 `setEnableAudioTrackPlaybackParams` 已废弃、只是转发到新名，不得再用。

## 检查页与证据

- **ROI 状态三分离**：`isRoiMode`（编辑模式开关）、`roiRect`（已保存归一化坐标）、`roiStart`/`roiEnd`（手势临时值）；切换编辑模式不清除 ROI，只有「清除 ROI」（`onRoiChange(null)`）才删除。框选手势由 VideoPane 的 `pointerInput` drag 处理，ROI 投影到当前分析目标；坐标归一化保存（视频尺寸/旋转/同画布网格变化时仍有效）。
- **冻结链**：进入记 `inspectionPositionMs` 并暂停全部播放器，返回自动恢复进页前播放；页内移动标记/定位更新冻结位置并清空旧指标（`clearInspectionEvidence`），不得静默沿用。`FrameInspectionImage` 是冻结帧组合渲染器，不是 ROI/分析/保存的前置条件。
- 实时闪烁仅 2 路会话支持（非 2 路禁用选项并显示原因）；闪烁频率统一毫秒（预设 250/500/1000），禁止检查页不得硬编码默认 500L。
- 观察证据（标记 + 复合 PNG）是检查页唯一出口，控制面板不承载；破坏性删除用可撤销 Snackbar，不用确认弹窗。
- 会话源用 URI 引用不复制；恢复前全量可访问性检查，任一不可达整体拒绝恢复；分享导入的 URI 权限须持久化，否则重启无法恢复。
- 检查页是**外层整页滚动**，因此共享视频表面必须关闭自身内容滚动（`contentScrollable = false`），避免 Compose 垂直滚动嵌套与无限高度约束；画面容器 16:9。指标初始为空，点击「分析当前帧」后才显示，禁止预填演示数据。

## 数据与实现纪律

- REF 唯一性由角色变更、导入确认与会话恢复三处共同维护（恰好一个 REF）；选择新 REF 自动降级旧参考路，角色点击同步更新 sourceRoles 与 referenceSource。
- **会话 codec 追加式演进**：新字段追加末尾，旧会话缺字段按默认读；**已废字段只保留位置槽、不删槽**（`audioSource` 第 5 位、`liveComparisonMode` 第 21 位）——codec 按索引读写，删槽会让所有已存会话整体错位。`decode` 的字段数**上界必须去掉**（曾硬编码成 36 与 encode 字段数正好相等，追加字段忘抬高就 `require` 失败 → `runCatching{}.getOrNull()` 静默丢弃整条会话）。detached 当前位置不跨应用持久化，但 Activity/播放器重建期间保留。
- 会话持久化字段：参考路、偏移、步长、步进模式、音量、每路音量与静音（sourceVolumes/perSourceMuted）、速度、角色、标记、ROI、检查/对齐模式、性能覆盖、视频标识与参数覆盖（videoOverlayEnabled，**默认关**）、高级指标展开、分析目标、闪烁间隔、A-B 循环区间（loopStartMs/loopEndMs）、静音、显示模式、同步/异步档（asyncMode）、工具栏自动循环（autoReplay）；抽屉开关、页面位置、弹窗状态属界面状态，不持久化，也不触发播放器重建、暂停或重新 seek。
- 步长档位：`InspectionSettings.stepTimeOptionsMs`（5/10/30/60 秒）与 `stepFrameOptions`（1/3/5/10 帧），`stepMs` 默认 5000；FPS 模式按参考路实际帧率算单帧时长（`FrameStepPolicy`）。
- 缩略图：`VideoThumbnailReader` 最大宽 512 无缓存，HomeScreen 持 `LruCache(64)` 键 uri。
- 保守播放判定按单帧像素量（3168×1440 这类横竖均低于 3840/2160 的 4K 级必须命中）。
- **播放器重建/换源/分析等异步操作必须核对请求代际及 URI、目标、位置等关键状态**，防旧结果覆盖当前状态，异常路径完成收尾。
- **Focus 重构边界**：仅重组 Compose 页面层；`PlaybackCoordinator` 的同步核心、播放器、会话、标记、ROI、分析与导出逻辑全部保留，不做迁移。
- dex 内中文字符串是 Modified UTF-8，`strings` 默认抓不到；核对进包结果用 grep 直接匹配 UTF-8 字节。

## 页面过渡与视频表面

- **SurfaceView 是独立 Surface**，不能可靠参与父容器的裁剪、位移与叠放；同画布裁剪拼接路径必须用 `TextureView`（HDR/DV 兼容性需真机验证）。
- **旋转黑屏**：非 SDR 视频走 `SurfaceView`，靠 media3 内置 `PlayerView$Api34.setSurfaceLifecycleToFollowsAttachment`（SDK 34+；1.11 实测 `PlayerView$Api34.setSurfaceLifecycleToFollowsAttachment(SurfaceView)` 仍在）接管旋转；禁止重绑（`clearVideoSurfaceView→setVideoSurfaceView` 会引爆 `ERROR_CODE_UNSPECIFIED`），重建兜底已删。VideoPreview 以方向变化为强制重绑信号（orientationKey），onRelease 先 `setPlayer(null)` 断绑再随重组重绑；`PlayerView` 需 `setEnableComposeSurfaceSyncWorkaround(true)`。
- **检查页表面归还**：检查页的 4 路 VideoPreview 是瞬态表面（`transientSurface=true`，不登记），与工作区 PlayerView 抢同一批 player；归还时必须把工作区那只 view **先 `player=null` 再赋回原 player**——`PlayerView.setPlayer` 对同一实例直接早退（media3 1.11 字节码 `this.player == player → return`），早退则 surface 永不归还、工作区黑一帧。诊断看 `pv:<id> release ... transient=` 与 `pv:<id> handback rebound=`。
- **黑帧与预热门控**：video surface 在 View 之间搬动 = 解码器 flush + 从关键帧重解（暂停态同样），是**纯黑 80~150ms**；挪归还时机只是把黑帧搬到别处露出。现契约：① 手势一开始（progress 首次 >0）就 `WorkspaceSurfaceRegistry.reclaimToWorkspace()` 收回表面并逐路重绑；② 提交滑出**起跳前** `awaitWorkspaceWarm`（信号 = `PlaybackPerformanceTracker.lastRenderAtMs()`，上限 `SURFACE_WARM_TIMEOUT_MS=250ms`，超时照常滑出）；③ 非手势离开走 `leaveInspectionWarmed()`（已预热时**同步换页**，走协程会让调用方在换页前复位进度）；④ 手势取消 `reacquireTransient()` 把表面还给检查页瞬态 View；圆角用 `WindowInsets.getRoundedCorner`（API 31+，取不到回退常量）。彻底解（后置）：检查页不持有活表面，进页时逐路 PixelCopy 抓帧显示位图。
- **返回预测动效**（设置→播放→「返回预测」，默认关）：单一真源 `navigation/PredictiveBackMotion`，**四个离场页**（工作区、检查页、设置页、设置二级页）必须全部只调它导出的原语（`foregroundScale/foregroundShiftPx/flingTargetPx/closingAlpha/foregroundCornerRadiusDp/backgroundScrimAlpha/commitInterpolator/cancelInterpolator`）——各自手写会出现「圆角漏传落回 32dp 常量」「压根没画底层 scrim」「误用跟手曲线当提交曲线」「起跳点只清 fling 不清 progress」这类编译期合法但观感不统一的写法，`SettingsOverlayWiringTest.allExitingPagesShareTheSameMotionPrimitives` + `everyExitingPageUsesDeviceCornerAndScrim`（计数）守；形态按真机截图拟合定案，不得再改：手势段**不缩放**（`foregroundScale` 恒 1.0），顶层 `x = W·p`（跟手上限 = **整屏**，用户确认「从右滑到左能把整个顶层划出去」），底层 `x = 0.25·(顶层位移 − W)`（**同向向右、速度是顶层 1/4**；p=1 时归位 0 正好完全露出）；位移走线性 `clamp(progress)`，不用系统前快后缓曲线；**入参必须是顶层实际位移**（含 fling 补完量）而非裸 progress，传 progress 会让松手段底层脱节露白；两者都挂在 `if (手势中)` 里（`backgroundShiftPx` 静止值 = −0.25W，无条件挂会把整页推出屏）；底层暗化 `alpha = 0.5·(1 − mergedProgress)`（**越划越亮、到底完全不暗**，用户：「暗色也是一样，从右往左逐渐亮起来」；入参必须是合成进度而非单独 fling，否则提交段又从 0 暗回去）；松手 `FLING_DURATION_MS`（现 450ms）补完；**换页在动画末尾执行**；跟手曲线 `PathInterpolator(0.1,0.1,0,1)`；取消段 240ms 滑回、不导航不存盘。勿改成纯位移翻页模型。
- **点击进入子页的动画**（照参考实现 `LyraVoid/FolkPatch` 的 `NavTransitions.kt`）：子页 `slideInHorizontally(initialOffsetX = { it })`＝从右缘整屏滑入 + **420ms** 减速曲线（`ENTER_DURATION_MS` / `enterInterpolator`，不用参考实现的 `tween(340)`——实测偏快），首页 `-it/4 + fadeOut()`；实现方式是把子页进度从 1 动画到 0（`subProgress` 语义是「子页离场进度」）。**scrim 与「首页自身 alpha」是两条互斥通路**：手势/返回路径只走 scrim（首页 alpha 恒 1）、点击进入只走首页淡出，同时开会双倍压暗。

**已提交的返回不可被后续手势的取消撤销**：`catch (CancellationException)` 不只覆盖「用户中途取消手势」，**后续手势会取消上一发处理器的协程**——连续快滑时它会把已经决定的那次返回连动画带 `onDone` 一起撤销（真机日志 14:32:55：`fling p=1.00 f=1.00` 后同一毫秒冒出 `settle 1.00->0.00`，此后无 `flip: commit`、下次手势 `dest=` 仍是 COMPARE = 页面根本没换）。三个处理器各持「提交中」标志，catch 里 `if (!commitInFlight)` 才滑回；门 `SettingsOverlayWiringTest.committedBackCannotBeUndoneByLaterGesture`。

**每一发补间动画都必须能被取消**（代际号 + cancel 句柄）**且其 `onDone` 必须在落地复核前置条件**：补间跑 `FLING_DURATION_MS`（现 450ms），期间用户完全可能已经切页/点了视频，末尾无条件执行捕获的 `performBack()`/`closeSettings()`/`currentGroup = null` 会拿**新状态**再切一次——「从播放页返回项目库立即点视频不进入」「返回后立即点设置没反应」都是这个，且**代际号拦不住**（`onAnimationEnd` 在递增之后才调 onDone）。修法：调用点捕获出发地，落地写成 `if (appDestination == departure) performBack()`（设置页复核 `settingsOpen`、子页复核 `currentGroup`）；三处各自持有代际号与 cancel 句柄，打开动作里也必须 `cancel()` + 递增。子页 `animateSubPage` 的 `onDone` 必须**无条件**调（曾写成 `if (target >= 1f) onDone()`，而点击进入那发 target=0 → 回调永不执行 → `subEntering` 永卡 true → 首页 alpha 恒 0 且 scrim 被永久跳过 = 「暗度与播放页不一致」）。返回处理器一律叠 `&& overlayVisible/settingsOpen`：覆盖层淡出期间 composable 仍活着，不让位就会吃掉页面级返回（只把子页置空，用户看不到变化 = 「回不到项目库、只能循环」）。门：`SettingsOverlayWiringTest` 的 `everySettleAnimationIsCancellable`/`settleCallbacksRecheckPreconditionAtLanding`/`subPageCallbackRunsOnEnterToo`（按函数体判且先剥注释——只判字符串会被注释与别的引用蒙混过关）。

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
