# AGENTS.md

> 仓库内协作规格：**判据与禁令**（每条都挡着一类已踩过的坑），不写历史与理由。
> 结构：① 项目概述　② 项目结构　③ 开发约束　④ UI/交互规范　⑤ 构建与运行　⑥ 测试与验证　⑦ 外部依赖　⑧ 项目特有工作流　⑨ 已知限制　⑩ 目录级规则。
> 「为什么长成这样」、被否决的方案、真机报障症状在 `docs/design-log.md`；性能/内存调查过程在 `docs/perf-history.md`。
> 改完本文件跑 `tools/agents_doc_check.sh`。产品语义档案在 MindOS `🚀 项目/产品/VideoCompare/`。

## 1. 项目概述

**项目用途**

Android 端**多路视频同框同步观察**工具「观澜」：把参考（REF）、超分、补帧（CMP）等多路视频放在同一逻辑时间轴并排播放，用真实播放表现做主观画质与运动伪影判断。**明确不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器分析、HTML/PDF 报告、自动异常判定。

**技术栈**

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3（BOM `2024.12.01`，只用该版本稳定 API，🚫 不碰最新 M3 Expressive 实验 API）；主题 token 规则见 §4「设计来源与视觉方向」 |
| 播放 | Media3 ExoPlayer，每路一个播放器；视频表面按内容分流：SDR → `TextureView`，非 SDR（HDR/DV）→ `SurfaceView` |
| 构建 | AGP 8.9.3 / Kotlin 2.0.21 / Gradle 8.11.1 / JDK 17 / compileSdk 36 / targetSdk 35 / minSdk 29 |

- **主要模块**：包职责表见 §2。
- **运行/构建环境**：本机约束（SDK 路径、内存、Gradle 限制）与命令见 §5；外部依赖与版本真源见 §7。

## 2. 项目结构

| 包 | 职责 |
|----|------|
| `playback/` | 同步核心：`PlaybackCoordinator`（逻辑时间轴）、`PlaybackPerformanceTracker`、`PlaybackTelemetry`、各 Policy |
| `analysis/` | 暂停帧检查：PSNR/SSIM、差异图、热力图、ROI、seek 预览（`SeekPreviewExtractor`/`SeekPreviewCache`） |
| `feature/compare/` `feature/home/` | Compose 界面：对比工作区、首页导入 |
| `session/` | 会话持久化（URI/偏移/角色/速度/ROI/标记/每路音量与静音），本地存储，不复制原始视频 |
| `media/` `selection/` `navigation/` `ui/theme/` | 容器 MIME/元数据/缩略图、多选导入、导航、主题 |
| `diagnostics/` `export/` `feedback/` | 崩溃报告、观察证据导出、UI 反馈 |

完整包清单见 `app/src/main/java/com/example/videocompare/`；测试在 `app/src/test`、`app/src/testDebug`。

## 3. 开发约束

### 播放与同步

- **逻辑时间轴**：以参考路为锚点，`logicalPosition = ref 位置`；各路目标位置 = `logical + offset`。
- **`derivedLogicalPosition()` 锚点**：参考路未独立→以参考路为锚；参考路独立→临时换一条未独立、就绪、可播的同步路当锚；全无→返回 null 冻结不覆盖。否则参考路独立后，拖它或拖同步路都会错推 logical。
- **seek 语义**：seek 期间所有路先 `pause()` 定位到同一目标，全部就绪后统一 `play()`。🚫「先就绪先播、后面追移动时间轴」。`ENDED` 的路也必须参与 seek（`seekTo` 会离开 ENDED）；**seek 结算必须放行 clamp 到片尾的 ENDED 路**（`updateSeekProgress` 里 ENDED 且目标 ≥ 片尾−100ms 视为已到位）——否则长短不一会话的全局 seek/恢复永不 settle（800ms 超时作废后全路停 0）。
- **全局 seek 每路只派发一次**：`dispatchSeek` 的已派发集合必须在 seek **之前**取「就绪或已 ENDED」快照、seek 后立刻逐路记账（seek 之后按 `isReady` 反查恒为空 → 位置循环每拍重派 → 一次全局 seek 放大成十余轮解码器 flush）。JVM 测试 `globalSeekDispatchesEachSourceOnceWhileItSettles` 锁死。seek 对齐期（`hasPendingSeek || seekResumePending`）🚫 禁止单路 `playSource` 抢跑。
- **seek 后防来回抽动**：显式 seek 后 2 秒内 `correctDrift` 不做 reseek（`lastExplicitSeekAtMs` 节流）；`playAt`/`playSource` 追位置阈值 250ms；seek 提交后 1.5s 内位置循环不回写逻辑位置。`isSeeking` 包含对齐期，缓冲转圈只在真实播放缓冲时显示。seek 时序固定 `onSeekStart → onSeekPreview → onSeekCommit → onSeekEnd`，页面重组不得重复提交。
- `PlaybackCoordinator.pause()` 会清空 inFlightSeek/queuedSeek——seek 后立即 pause 会丢 seek。playSource 重入节流（<2s）用专用时间戳，不能读全局 seekTo 记录（会误伤未就绪路就绪后的合法补 seek）。
- **恢复**：取 logicalPos 不能恒用 `lastPositions[refIdx]`（参考路已独立时它只是独立媒体位），应取一条未独立同步路的存档位。恢复 seek settle 后、`playAt` 未从恢复位走起前，写回块不得把 logicalPositionMs 读回实时低值。`saveSession` 前🚫 不得把 autoReplay 重置为 false（存档写 false、恢复读不回）。系统返回必须在 saveSession 前存盘（`BackHandler` 的 COMPARE→PROJECTS 分支与 `onReturnHome` 对齐）。
- **漂移纠偏**：死区 120ms 进 / 40ms 出（更小的差值一律忽略）；20~250ms 用速度 0.97/1.03 微调（双阈值滞回 + 最小驻留 700ms）；>250ms 才 reseek（每路 2 秒节流，目标 = 逻辑位置本身，不做前瞻）。定位期间暂停逻辑位回写与自动纠偏。**异步档（allSourcesAsync）整体不做 correctDrift**——自动循环把短路回 0 后会被按逻辑轴 reseek 回片尾，死循环尾部缓冲。
- **追不上的路要主动退避**：判定用「10s 窗口内 reseek ≥ 3 次」（🚫 不能用「连续 N 次没落进容差」——那种路每次都落到了目标只是站不住，会一直自愈永不触发）。自愈路径：用户显式 sync（`seekTo`/`playAt`/`syncRestore` 清退避）与 30 秒冷却后放行一次。日志 `backoff src=… N秒内 reseek M 次仍站不住`。
- **降级不锁场，且必须告知 SyncCoordinator**：降级集合写入必须走 `setDegraded`/`clearDegraded` 单一出口并同步 `coordinator.setExcludedFromSync`，状态切换落日志。**参考路永不降级**。coordinator 不知道降级会导致「降级 → 拽回 → 再缓冲」死循环。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。**`buffer:end` 的 `lost` 是累计内插丢帧**（4K60 HDR 下各漏若干帧属正常，持续两位数增长不等于解码失败；判「这条路不行」要看它是否持续 BUFFERING + reseek 纠缠）。
- **播放态 UI 读「请求」不读「出帧」**：读 `playWhenReady`（经 `PlayerController.isPlayRequested`），🚫 读 `ExoPlayer.isPlaying`——它表示正在出帧，缓冲期为 false，会让缓冲 spinner 不显示、重缓冲时图标闪回「播放」。裸 ExoPlayer 状态不驱动 Compose 重组，必须经可观察镜像。
- **播放/暂停作用域分两档**：独立路位置独立、**播放也独立**——用户手势（双击中央/单格播放键）只作用同步集合（`pauseSync`/`playAtSync`/`anySyncSourcePlaying`）；工具栏按钮文案是「播放全部/暂停全部」，走全量（`pauseAll`/`playAt`）含独立路。离场/重建/换源用 `pauseAll`，恢复链路的统一起播走 `playAt`。全局 seek 与 A-B 循环只作用于同步集合；同步恢复清除 detached 并重对齐。
- **同步作用域的命令只走 `synchronizedPlayers()`**：seek/纠偏/步进、整体暂停与播放、长按变速、整体消音统一收口到该集合。🚫 混用 `activePlayers()`（含独立路）——会让全局命令泄漏到独立路。
- **`sourceSeekCommit` 分支顺序**：detached 路优先单路 `seekSource` → 异步档 `seekSource` → 同步档全局锚定。同步档拖任意路（含 REF）= 全局 seekTo；异步档单路定位并标 detached。漏 detached 分支会让独立路拖进度条不响应，却把其余同步路拉去对齐。
- **单路速度**：判定 `allSourcesAsync || coordinator.isSourceDetached(sourceId)`（入口 `onSourceSpeedChange`）；同步档的同步路调速度=改全局，但必须显式 `coordinator.clearSourceSpeed(sourceId)` 清残留覆盖（`setPlaybackSpeed` 的 `speedFor` 会保留旧覆盖）。单路速度不跨会话持久化（恢复忽略 sourceSpeeds，codec 字段兼容保留）。`onSourceDetach` 必须 `saveSession()`（detachedSources 随会话持久化）。
- **长短不一的同步重播**：全播完（allEnded）→ 全局 seek(0) 重播；部分路播完（短路先 ENDED）→ 点短路自身 tile 走单路重看并变独立路（`toggleSourcePlay` 的 atEnd 分支：seek(0)+play、脱同步）。`onToggleSourcePlay` 同步档分支必须把 `coordinator.isSourceEnded(sourceId)` 也纳入单路重看，否则短路走全局 togglePlayback → `allActiveSourcesReady()` 恒 false → 卡「等待准备」。
- **工具栏自动循环（autoReplay）**：随会话存档恢复（新会话 `loadVideos` 才重置）。同步档 = 同步集合全部非独立路 ENDED 才整体回 0；异步档/独立路 = 各自 ENDED 各自回 0，走 `coordinator.replaySource`（🚫 不用 `seekSource`——会把异步路误转独立且 ENDED 路落成暂停停首帧）；按路节流 800ms。
- **A-B 循环**（UI 名「区间循环」）：手动激活/退出、激活态不持久化；多组列表持久化、行内互斥激活；循环回跳不拉异步路；偏移微调 ±10ms/次。
- **长按变速**：入口只有「视频画面任意位置 = `holdSpeed` 变速快进」一处，**只在播放态进入**（暂停态无效果，只会留一个假的「倍速播放中」徽章）。收尾必须另挂 `pointerInput` 等抬手发 hold-end，且走 try/finally 兜底（持按中控件离组或自动隐藏会取消手势协程，漏发会永久污染 speed/静音/音频）。自动隐藏抑制在着手(down)即生效。长按态的可观察性由 `publishHoldState()` 写 `holdActiveState`/`holdSourceState` 两个 `mutableStateOf` 保证（长按目标路的徽章读它们，不读普通 `mutableSetOf`）——🚫 不要让徽章显隐取决于「长按期间是否恰好有别的 state 触发重组」。
带「无音频时钟」目的的长按变速只允许 `PlaybackCoordinator.setAudioRenderingDisabledForSync()`（同步集合）或 `setSourceMuted(sourceId, true)` + 还原（独立路）——🚫 **禁止写全局 `isMuted`**（用户可见、随会话存档持久化，且 `endHoldStep` 有提前 return 的路径会让静音永久残留）；音量滑杆🚫 不得用 `enabled = !isMuted` 禁用（会锁死用户）。
- 变速期进度条位置回写必须放行；抑制位须用 coordinator 原始 seek 分量（`hasPendingSeek`/`isSeekResumePending`/`hasPendingPositionCorrection`），🚫 不能用 `isSeeking`（含 `isHoldStepping()`，变速时恒 true 会把放行反杀）。
- **步进**：点按走步长（时间 5/10/30/60 秒、逐帧 1/3/5/10 帧，均可自定义），连发定位走 `stepSeekAll` 轻量 seek（🚫 不走 pause/统一恢复时序——350ms 连发下完整时序 settle 不齐，inFlightSeek 常挂会吞掉后续 playAt，表现=缓冲常驻、松手不恢复）。长按步进键已删除，步进键只做轻点单步。
- **`SlimSlider` 是自绘控件**，必须用 `semantics { progressBarRangeInfo }` 暴露进度，否则 TalkBack 与自动化测试都读不到。
- **缓冲参数＝统一 `10s/10s`，不分档**：`setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)` + `targetBufferBytes=16MB` + `prioritizeTimeOverSizeThresholds=true`。🚫 改回 `max=50s`，🚫 再按分辨率/长按态分档（`LoadControl` 在 Builder 时定型、之后不可更换，而播放器在 `onCreate` 就先建了、元数据是异步读的，分档判定恒 false；且 `shouldContinueLoading` 里 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，4x 配 max=50s 会朝 40s 播放量加载 → OOM，`prioritizeTimeOverSizeThresholds=true` 还让这支绕过字节上限）。
- **显示器帧率跟随关闭**：`ExoPlayer.Builder.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)`，并用 `applyRequestedMaxRefreshRate`（`View.setRequestedFrameRate`，API 34+）投最高刷新率。4 路源帧率各异（24/25/27/30fps）各自下发会让最后一个写入者胜出，整个 App 被拖到 24~30Hz。**播放中停在 60Hz 是 LTPO 系统行为，不要再当 bug 修**；🚫 勿用 `preferredDisplayModeId` 强制选模式（会抢掉 HDR 播放需要的模式），周期重投也已删除（无效）。
- **解码方式**：设置可切换硬解/纯软解，`DecoderMode` 持久化 `decoder_mode`；Media3 1.8.1 无 `MediaCodecVideoDecoderFactory`，软硬解通过 `DefaultRenderersFactory.setMediaCodecSelector` 控制（软解 selector 过滤 `softwareOnly`）；切换需重建播放器（保留观察状态，等全部 READY 后 seek 回原位置）；软解模式不提示硬件解码器数量，改为 CPU 提示。
- **预检**：未知 metadata 交给 Media3 尝试，不臆断高风险。Dolby Vision 在解码器缺失或屏幕不支持时整路拒播（`VideoPlaybackDecisionPolicy`）。
- **seek 预览**：只在拖动进度条（位移超阈值）时出现，点击（无移动）直接 seek；拖动中缓存命中秒出帧、未命中先占位；手势结束立即清空。横滑拖动中**只发 `onSourceSeekPreview`** 让画面跟随、抬手才 `commit`（避免每帧一次真实 seek 风暴）。预览用窗口级 Popup；**Popup offset 相对直接父布局**（按窗口绝对坐标传会随 tile 位置整体错位，必须减父容器 `boundsInWindow` 原点）。
- **重新加载该路会回写位置**：`reloadSource` 重载前记位置、该路 READY 后只 seek 本路（不触发全体 seek；🚫 原先只做 stop/setMediaItem/prepare 不记账位置，参考路归零会把逻辑位置拖回 0），判定抽到 `ReloadRestorePolicy`（含 `targetPositionMs` 的夹取与超窗口放弃）并由 `ReloadRestorePolicyTest` 锁住。
- **恢复会话时独立路批量落位**：走 `coordinator.seekDetachedSources(positions, nowMs)` 一次批量（🚫 逐路 `coordinator.seekSource(...)`——它每调用一次就把全体同步路写进 `lastExplicitSeekAtMs`，4 路连点等于恢复期间位置循环被整体静默）；恢复链路的 `restorePositionAfterReload` 同属这条链，同步恢复的清退避出口是 `coordinator.syncRestore`。
- **独立路并入全局 seek 对齐链路**：`queueDetachedPositions` 登记 + `dispatchDetachedSeek` 与同步路同拍派发（`seekTo` 内、`updateSeekProgress` 每拍补派未就绪的），复用同样的 `pause()+seekTo` 定位语义；独立路不参与 `updateSeekProgress` 的 settle 判定。🚫 **不要在这里补 `pause()`**——恢复时全路本就是暂停态，而 `pause()` 会清 `inFlightSeek/queuedSeek` 把即将派发的 seek 作废。
- **音频**：恒为全音频（每路启音轨）+ 每路独立音量，`player.volume = 主音量 × 该路音量`。`PlaybackCoordinator.applyAudioSelection` 是多路音频写入的**唯一出口**（按路记录已下发的音轨开关与目标音量、值未变即跳过）。唯一绕过去重的直写入口 `setAudioRenderingDisabledForSync` **自己负责** `appliedAudioRendering.clear()`（本地图未清则之后 `applyAudioSelection` 会误判「值未变」而不恢复音轨）。**单路出声已整体删除**，`ComparisonSession.audioSource` 的位置槽保留（第 5 位）恒写 `"all"`。**纠偏改速的三项配套不得删**：`setEnableAudioTrackPlaybackParams(true)`（改速走 AudioTrack 混音器层即时生效，绕开 drain 那条路）、双阈值滞回、改速最小驻留 700ms——每改一次速都会排空音频处理器链（破音来源）。

### 检查页与证据

- **ROI 状态三分离**：`isRoiMode`（编辑模式开关）、`roiRect`（已保存归一化坐标）、`roiStart`/`roiEnd`（手势临时值）；切换编辑模式不清除 ROI，只有「清除 ROI」（`onRoiChange(null)`）才删除。框选手势由 VideoPane 的 `pointerInput` drag 处理，ROI 投影到当前分析目标；坐标归一化保存（视频尺寸/旋转/同画布网格变化时仍有效）。
- **冻结链**：进入记 `inspectionPositionMs` 并暂停全部播放器，返回自动恢复进页前播放；页内移动标记/定位更新冻结位置并清空旧指标（`clearInspectionEvidence`），🚫 不得静默沿用。`FrameInspectionImage` 是冻结帧组合渲染器，不是 ROI/分析/保存的前置条件。
- 实时闪烁仅 2 路会话支持（非 2 路禁用选项并显示原因）；闪烁频率统一毫秒（预设 250/500/1000），🚫 检查页不得硬编码默认 500L。
- 观察证据（标记 + 复合 PNG）是检查页唯一出口，控制面板不承载；破坏性删除用可撤销 Snackbar，不用确认弹窗。
- 会话源用 URI 引用不复制；恢复前全量可访问性检查，任一不可达整体拒绝恢复；分享导入的 URI 权限须持久化，否则重启无法恢复。
- 检查页是**外层整页滚动**，因此共享视频表面必须关闭自身内容滚动（`contentScrollable = false`），避免 Compose 垂直滚动嵌套与无限高度约束；画面容器 16:9。指标初始为空，点击「分析当前帧」后才显示，🚫 禁止预填演示数据。

### 数据与实现纪律

- REF 唯一性由角色变更、导入确认与会话恢复三处共同维护（恰好一个 REF）；选择新 REF 自动降级旧参考路，角色点击同步更新 sourceRoles 与 referenceSource。
- **会话 codec 追加式演进**：新字段追加末尾，旧会话缺字段按默认读；**已废字段只保留位置槽、不删槽**（`audioSource` 第 5 位、`liveComparisonMode` 第 21 位）——codec 按索引读写，删槽会让所有已存会话整体错位。`decode` 的字段数**上界必须去掉**（曾硬编码成 36 与 encode 字段数正好相等，追加字段忘抬高就 `require` 失败 → `runCatching{}.getOrNull()` 静默丢弃整条会话）。detached 当前位置不跨应用持久化，但 Activity/播放器重建期间保留。
- 会话持久化字段：参考路、偏移、步长、步进模式、音量、每路音量与静音（sourceVolumes/perSourceMuted）、速度、角色、标记、ROI、检查/对齐模式、性能覆盖、视频标识与参数覆盖（videoOverlayEnabled）、高级指标展开、分析目标、闪烁间隔、A-B 循环区间（loopStartMs/loopEndMs）、静音、显示模式、同步/异步档（asyncMode）、工具栏自动循环（autoReplay）；抽屉开关、页面位置、弹窗状态属界面状态，不持久化，也不触发播放器重建、暂停或重新 seek。
- 步长档位：`InspectionSettings.stepTimeOptionsMs`（5/10/30/60 秒）与 `stepFrameOptions`（1/3/5/10 帧），`stepMs` 默认 5000；FPS 模式按参考路实际帧率算单帧时长（`FrameStepPolicy`）。
- 缩略图：`VideoThumbnailReader` 最大宽 512 无缓存，HomeScreen 持 `LruCache(64)` 键 uri。
- 保守播放判定按单帧像素量（3168×1440 这类横竖均低于 3840/2160 的 4K 级必须命中）。
- **播放器重建/换源/分析等异步操作必须核对请求代际及 URI、目标、位置等关键状态**，防旧结果覆盖当前状态，异常路径完成收尾。
- **Focus 重构边界**：仅重组 Compose 页面层；`PlaybackCoordinator` 的同步核心、播放器、会话、标记、ROI、分析与导出逻辑全部保留，不做迁移。
- dex 内中文字符串是 Modified UTF-8，`strings` 默认抓不到；核对进包结果用 grep 直接匹配 UTF-8 字节。

### 页面过渡与视频表面

- **SurfaceView 是独立 Surface**，不能可靠参与父容器的裁剪、位移与叠放；同画布裁剪拼接路径必须用 `TextureView`（HDR/DV 兼容性需真机验证）。
- **旋转黑屏**：非 SDR 视频走 `SurfaceView`，靠 media3 内置 `PlayerView$Api34.setSurfaceLifecycleToFollowsAttachment`（1.8.1 起，SDK 34+）接管旋转；🚫 重绑（`clearVideoSurfaceView→setVideoSurfaceView` 会引爆 `ERROR_CODE_UNSPECIFIED`），重建兜底已删。VideoPreview 以方向变化为强制重绑信号（orientationKey），onRelease 先 `setPlayer(null)` 断绑再随重组重绑；`PlayerView` 需 `setEnableComposeSurfaceSyncWorkaround(true)`。
- **检查页表面归还**：检查页的 4 路 VideoPreview 是瞬态表面（`transientSurface=true`，不登记），与工作区 PlayerView 抢同一批 player；归还时必须把工作区那只 view **先 `player=null` 再赋回原 player**——`PlayerView.setPlayer` 对同一实例直接早退（media3 1.8.1 字节码 `this.player == player → return`），早退则 surface 永不归还、工作区黑一帧。诊断看 `pv:<id> release ... transient=` 与 `pv:<id> handback rebound=`。
- **黑帧与预热门控**：video surface 在 View 之间搬动 = 解码器 flush + 从关键帧重解（暂停态同样），是**纯黑 80~150ms**；挪归还时机只是把黑帧搬到别处露出。现契约：① 手势一开始（progress 首次 >0）就 `WorkspaceSurfaceRegistry.reclaimToWorkspace()` 收回表面并逐路重绑；② 提交滑出**起跳前** `awaitWorkspaceWarm`（信号 = `PlaybackPerformanceTracker.lastRenderAtMs()`，上限 `SURFACE_WARM_TIMEOUT_MS=250ms`，超时照常滑出）；③ 非手势离开走 `leaveInspectionWarmed()`（已预热时**同步换页**，走协程会让调用方在换页前复位进度）；④ 手势取消 `reacquireTransient()` 把表面还给检查页瞬态 View；圆角用 `WindowInsets.getRoundedCorner`（API 31+，取不到回退常量）。彻底解（后置）：检查页不持有活表面，进页时逐路 PixelCopy 抓帧显示位图。
- **返回预测动效**（设置→播放→「返回预测」，默认关）：单一真源 `navigation/PredictiveBackMotion`，**四个离场页**（工作区、检查页、设置页、设置二级页）必须全部只调它导出的原语（`foregroundScale/foregroundShiftPx/flingTargetPx/closingAlpha/foregroundCornerRadiusDp/backgroundScrimAlpha/commitInterpolator/cancelInterpolator`）——各自手写会出现「圆角漏传落回 32dp 常量」「压根没画底层 scrim」「误用跟手曲线当提交曲线」「起跳点只清 fling 不清 progress」这类编译期合法但观感不统一的写法，`SettingsOverlayWiringTest.allExitingPagesShareTheSameMotionPrimitives` + `everyExitingPageUsesDeviceCornerAndScrim`（计数）守；形态按真机截图拟合定案，🚫 不得再改：手势段**不缩放**（`foregroundScale` 恒 1.0），顶层 `x = W·p`（跟手上限 = **整屏**，用户确认「从右滑到左能把整个顶层划出去」），底层 `x = 0.25·(顶层位移 − W)`（**同向向右、速度是顶层 1/4**；p=1 时归位 0 正好完全露出）；位移走线性 `clamp(progress)`，🚫 不用系统前快后缓曲线；**入参必须是顶层实际位移**（含 fling 补完量）而非裸 progress，传 progress 会让松手段底层脱节露白；两者都挂在 `if (手势中)` 里（`backgroundShiftPx` 静止值 = −0.25W，无条件挂会把整页推出屏）；底层暗化 `alpha = 0.5·(1 − mergedProgress)`（**越划越亮、到底完全不暗**，用户：「暗色也是一样，从右往左逐渐亮起来」；入参必须是合成进度而非单独 fling，否则提交段又从 0 暗回去）；松手 900ms 补完；**换页在动画末尾执行**；跟手曲线 `PathInterpolator(0.1,0.1,0,1)`；取消段 240ms 滑回、不导航不存盘。🚫 勿改成纯位移翻页模型。
- **点击进入子页的动画**（照参考实现 `LyraVoid/FolkPatch` 的 `NavTransitions.kt`）：子页 `slideInHorizontally(initialOffsetX = { it })`＝从右缘整屏滑入 + **420ms** 减速曲线（`ENTER_DURATION_MS` / `enterInterpolator`，🚫 不用参考实现的 `tween(340)`——实测偏快），首页 `-it/4 + fadeOut()`；实现方式是把子页进度从 1 动画到 0（`subProgress` 语义是「子页离场进度」）。⚠ **scrim 与「首页自身 alpha」是两条互斥通路**：手势/返回路径只走 scrim（首页 alpha 恒 1）、点击进入只走首页淡出，同时开会双倍压暗。

**已提交的返回不可被后续手势的取消撤销**：`catch (CancellationException)` 不只覆盖「用户中途取消手势」，**后续手势会取消上一发处理器的协程**——连续快滑时它会把已经决定的那次返回连动画带 `onDone` 一起撤销（真机日志 14:32:55：`fling p=1.00 f=1.00` 后同一毫秒冒出 `settle 1.00->0.00`，此后无 `flip: commit`、下次手势 `dest=` 仍是 COMPARE = 页面根本没换）。三个处理器各持「提交中」标志，catch 里 `if (!commitInFlight)` 才滑回；门 `SettingsOverlayWiringTest.committedBackCannotBeUndoneByLaterGesture`。

**每一发补间动画都必须能被取消**（代际号 + cancel 句柄）**且其 `onDone` 必须在落地复核前置条件**：补间跑 900ms，期间用户完全可能已经切页/点了视频，末尾无条件执行捕获的 `performBack()`/`closeSettings()`/`currentGroup = null` 会拿**新状态**再切一次——「从播放页返回项目库立即点视频不进入」「返回后立即点设置没反应」都是这个，且**代际号拦不住**（`onAnimationEnd` 在递增之后才调 onDone）。修法：调用点捕获出发地，落地写成 `if (appDestination == departure) performBack()`（设置页复核 `settingsOpen`、子页复核 `currentGroup`）；三处各自持有代际号与 cancel 句柄，打开动作里也必须 `cancel()` + 递增。⚠ 子页 `animateSubPage` 的 `onDone` 必须**无条件**调（曾写成 `if (target >= 1f) onDone()`，而点击进入那发 target=0 → 回调永不执行 → `subEntering` 永卡 true → 首页 alpha 恒 0 且 scrim 被永久跳过 = 「暗度与播放页不一致」）。返回处理器一律叠 `&& overlayVisible/settingsOpen`：覆盖层淡出期间 composable 仍活着，不让位就会吃掉页面级返回（只把子页置空，用户看不到变化 = 「回不到项目库、只能循环」）。门：`SettingsOverlayWiringTest` 的 `everySettleAnimationIsCancellable`/`settleCallbacksRecheckPreconditionAtLanding`/`subPageCallbackRunsOnEnterToo`（按函数体判且先剥注释——只判字符串会被注释与别的引用蒙混过关）。

**动效三个数值口径**：提交段曲线**线性**（`PathInterpolator(0.05,0.7,0.1,1)` 前 90ms 就走完 0.06→0.62，读成「一松手就飞完」；线性把 900ms 均摊，门 `commitPhaseIsLinear`）；进入时长 **420ms**（门 `enterDurationIsLongEnough`）；**入场进度不得在组合期读浮点**——`flipActive` 只读布尔 `entryActive`，浮点值只在 `graphicsLayer{}` 绘制期读（读浮点 = 动画每帧重组整个 `CompareScreen`，真机日志 `ui=98fps p99=33 max=107 slow=24/246`；门 `entryProgressIsNotReadDuringComposition`）。

**落地闪两条真根因**：① **必须先换页、后复位**（`setPredictiveProgress(0f)` 排在导航之前会把「恢复 identity 的离场页」画上屏幕）；② 变换只认手势开始时定性的 `predictiveClosingDest`（离场页），不认实时 page。复位还须等换页真正落地（组合感知 destination 变化比 commit 晚 31~60ms）。
- **🚫 不上 NavHost**：底层页（项目库/工作区）必须常驻组合，PlayerView 表面才能全程不搬迁；NavHost 会真正卸载离场页触发重绑（=黑帧），其返回栈/深链/状态保存本项目全用不到。代价是手写方须自己维护「动画跑完→换页→复位」的严格顺序（逐帧状态打 `flip:` 日志便于核对）。
- **edge-to-edge 手势条区横带**：`enableEdgeToEdge` 需显式 `SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)`（默认样式浅色主题垫白 scrim）；`window.isNavigationBarContrastEnforced` 关闭；面板延伸到屏底（否则页面 Scaffold 背景会从面板下方露出）。排查顺序：先看带子是否随主题翻转（系统层），再看是否页面背景色（布局层）。

### 缓冲与性能（现行值）

| 配置 | 值 | 依据 |
|------|-----|------|
| LoadControl `minBuffer`／`maxBuffer` | 10s／10s | min＝max 的旧配方是 bursty（装满→耗尽→重装）；maxBuffer 太小放不下完整 GOP 会无限停滞 |
| `bufferForPlayback`／`bufferForPlaybackAfterRebuffer` | 1s／5s | seek 后快速 READY／重缓冲后多缓冲点再播 |
| `targetBufferBytes` | 16MB/路 | 多路内存给足（依赖 `largeHeap`） |
| `prioritizeTimeOverSizeThresholds` | true | 装载优先级按时间而非字节 |
| `ProgressiveMediaSource` 加载检查间隔 | 32KB | 默认 1MB 在并发加载时反应迟钝 |
| `largeHeap` | 开启 | 4 路解码 + 缓冲默认堆吃紧，GC 频繁 → 卡顿 |
| 音频改速 | `setEnableAudioTrackPlaybackParams(true)` | 见「播放与同步 → 音频」三项配套 |
| UI 遥测刷新 | 500ms | 每 100ms 写 mutableStateMap 会强制 Compose 重组拖慢 UI 线程 → 渲染延迟 → 缓冲；控制面板打开时降频到 250ms |
| 高频 state 独立存放 | `isPlayingState` / `logicalPositionState` 各自一个 `mutableStateOf` | Compose 失效粒度是 **state 对象本身**：位置每 50ms 写一次会连带失效读过 `isPlaying` 的根 lambda，使 `videos` 与 `PerVideoControls` 每拍重建且跳过失败。**新增高频 state 不得再塞进已有 state 对象** |
| 解码方式遥测 | `onVideoDecoderInitialized` + `DecoderInfo` | 显示每路硬解/软解，排查软解瓶颈 |

## 4. UI / 交互规范

> 以 Android Compose 实现为准，静态 HTML 只做行为镜像，禁止用静态稿反向决定架构。

### 页面与布局结构

- **页面壳**：`Scaffold` + 小型 `TopAppBar`，只承载导航图标、一个标题、1~2 个关键操作。禁止自绘品牌 Hero 顶栏、重复设置入口、两行操作栏。
- **页面关系**：项目库是入口 → 独立播放器 → 页面级检查。播放器不放项目/对比/检查底栏或侧栏。返回键层级固定：检查页 → 对比页，控制抽屉 → 对比页，工作区 → 项目库，不能直接跳出应用。
- **顶栏操作矩阵**：项目库 = 标题「项目库」+ 设置；对比页（竖屏）= 标题「当前会话名」+ 设置（**无返回按钮**，回项目库走系统返回键），横屏无顶栏行；检查页 = 返回播放器 + 标题「检查当前帧」+ 仅更多。MoreVert 菜单：项目库与对比页不渲染。
- **播放器内容优先**：对比页打开后视频必须成为首屏主体。导出观察进对比页更多菜单；解码、速度、步进、循环进控制面板；步进触发在单路控制层；性能进画面覆盖组；「检查」是检查页唯一入口。
- **自适应播放器**：竖屏 = TopAppBar + 屏幕底部悬浮胶囊工具 + 2~4 路 16:9 单列；横屏无顶栏行（返回/设置并入右侧纵向工具条），右列是占位列不压画面。整帧路径按容器长宽比自适应排布（`adaptiveGrid`：候选网格选每路内切 16:9 尺度最大，仅依赖容器比例与路数，旋转才重算）；同画布裁剪保持固定切片。「裁剪/整帧」只显示复合画布和选中路轻量控制，不重复绘制四套进度条。
- **布局四态**（`ComparisonDisplayMode`，标签「滚动/同屏/裁剪/整帧」）：枚举名与持久化值不变（`SPLIT`/`COMPACT`/`SAME_CANVAS`/`SAME_CANVAS_FULL`，按 `name` 存，改名会让老存档回落默认）。
- **检查页职责**：由播放器全局工具进入，提供冻结位置、参考/目标帧、对照/闪烁/叠加/擦除/热力图、分析目标、ROI、当前帧 PSNR/SSIM、标记、证据导出（更多菜单含 保存参考帧/保存差异图/重新选择视频）。控制面板不得重复承载完整检查页功能。
- **面板**：宿主是主窗口浮层（非 Dialog），`Modifier.align()` 必须放 `AnimatedVisibility` 自身；竖屏 bottom sheet 封顶 66% 屏并延伸到屏底、内容底 padding = 导航栏 + 2dp；横屏右缘 = end 60 + 挖孔 `displayCutout`。面板内开关行用 `heightIn(min = 48.dp)` 而非固定 `height(48.dp)`（字阶放大时固定高度会裁掉半行）。**面板条目归属**：🚫 无「重置统计」行（已删除）；「自定义偏移」是行内图标钮（48dp 触控，图标 18dp），🚫 不是文字钮（窄屏要靠省宽度而不是挤文字）。面板必须过字阶门（`ControlPanelLayoutTest` 的 `panelLargeFontFull`/`panelNarrowLargeFontFull`，200% fontScale 高屏整页出图）。
- **设置页形制**：**整屏页**（不是弹窗）：铺满全屏、顶栏 `TopAppBar`（首页 =「设置」+ `×` 关闭；二级页 = `←` + 组名）、内容宽屏限宽 640dp 居中（官方「不要让单栏设置项拉满全宽」）。**首页一段一类 → 二级页**（`SettingsGroup` 五组：播放/外观/手势/诊断/关于）。列表是**分段形态**（`SettingsSegment`）：段间距 2dp、**首段上两角与末段下两角 16dp、其余角一律 5dp**（数值抄参考实现 `FolkPatch` `SplicedColumnGroup` 的 `CornerRadius=16.dp`/`ConnectionRadius=5.dp`/`targetTopPadding=2.dp`，🚫 **不要再用截图反推**——截图是 360dp/4x，按 3x 换算会得出「3dp/18dp/6dp」整组偏大），🚫 不是「每段各自 24dp 圆角」——那样会读成 5 张浮卡。行规格**只有一套**：段内 `padding(horizontal = 16.dp, vertical = 12.dp)` + 标题 `bodyLarge` + 副标题 `bodySmall`（= 65dp 段高，参考图实测 65.2dp）；🚫 不得再给单行加自己的纵向 padding/`heightIn(min=48.dp)`——首页 18/16、开关行 minHeight 48、诊断行 6dp 三套规格并存正是「分段尺寸不统一」的成因。二级页不再有页内返回行（回首页只走顶栏 `←` 与系统返回）。**打开设置暂停全部播放器、关闭后恢复到进页前的播放态**（`openSettings`/`closeSettings`，判据是进页前 `isPlaying || anySourcePlayingState`）。**手势组不再折叠**（二级页本身就是收纳层）。配色方案是一行 5 个圆形色点（`PaletteDotRow`：44dp 圆点 + 下方标签、选中画**双色勾**（白勾 + `onSurface` 描边），🚫 不再画描边圆环——环在 44dp 上只是「描边变粗」像按下），🚫 不用方形卡网格，🚫 不再加配色（320dp 内容宽 284dp，第 6 个就顶爆）。屏幕方向三选项（跟随设备/竖屏/横屏）在设置页持久化，工具条方向键为临时直切（不写偏好）；旋转不重建 Activity，播放器/进度/标记/循环等状态跨旋转保留。
- **设置页** 由 MainActivity 顶层覆盖层渲染（`AnimatedVisibility` + 全屏 `Surface`，🚫 不进 `AppDestination`——插进 flip/预测返回状态机后「离场页缩 0.9 + 右移」会作用在一张纯设置页上；覆盖层保证项目库/播放器全程留在组合里、PlayerView 表面不搬迁）。设置页开着时页面级 `BackHandler` 与 `PredictiveBackHandler` 都必须 `&& !settingsOpen` 让位（否则系统返回把底下的对比页翻走、设置还盖着）。首页🚫 无版本页脚，版本只在「关于」组；「关于」组 = 版本 + 开源许可（行尾「查看」开 `AlertDialog`）。设置页的返回预测与页面级同源 `PredictiveBackMotion`，用**独立**的 `settingsPredictiveProgress`/`settingsPredictiveFling`（共用会让设置页飞出时底下的播放器跟着变形），⚠ 复位只能放覆盖层的 `DisposableEffect.onDispose`——放 `closeSettings()` 里会闪一下设置页画面（退场动画期间复位=离场页恢复 identity），放二级页切换同理；二级页进出另有自己的 `subProgress`/`subFling`（⚠ 变换挂在二级页**整层** `SettingsLayer` 的 Scaffold 上——挂内容列时顶栏原地不动，观感是「只有内容在缩放」）；⚠ **首页层必须无条件渲染**、二级页叠在它之上，写成 `if (currentGroup == null) SettingsHome(...)` 会让离场动效推到 alpha=0 时露出**一整屏空白**（真机报障「二级页返回先白屏一下」）；⚠ 关页补间必须带代际号并在 `openSettings()` 里 cancel+ 递增，否则「返回后立刻点设置」会被那一发还在跑的动画顶飞进度、末尾再关掉刚开的页；设置页开着时页面级两个返回回调都必须让位，关掉「返回预测」开关时由 `BackHandler(enabled = settingsOpen && !predictiveBackEnabled)` 兜底。项目库在**手机**（`smallestScreenWidthDp < 600`）恒竖屏，唯一出口 `applyOrientation()`；⚠ 转屏请求要**最早发**：预测返回提交（`settlePredictiveBack` 的 `target>from` 分支）时就按**目标页**发一次，不等 450ms 飞出动画跑完、也不排在 `pauseAll()`/`saveSession()` 之后（日志实测那两处分别追加 142ms 与 200ms）；手势取消（`cancelled`）必须 `applyOrientation()` 还原，否则「手势取消了屏幕却转竖了」。`SettingsOverlayWiringTest` 守两件编译期管不到的事：关闭必须走 `closeSettings()`（直写 `settingsOpen = false` 会跳过恢复播放）、`SettingsScreen` 只能有一个调用点。离线出图门 `SettingsDialogLayoutTest`（首页 + 5 个二级页逐个出图，明暗各一遍；`SettingsDialogNarrowLayoutTest` 出 320dp × 1x/200% 字阶）+ `PaletteDotRowTest`（色点几何：320dp 下必须恰好 5 个色点、相邻留 ≥6dp、右侧留 ≥6dp；选中勾必须真的画出来，反向实验改「每个点都画勾」实测变红）。出图门**必须用 `decorView.draw()` 在进程内取像素**，🚫 不要 `captureRoboImage` 落盘再读文件——Recording 关掉时它是空操作，测试会拿上一次的旧 png 断言，门永远不会红（本项目实测踩过）。分段几何由 `SettingsSegmentGeometryTest` 守（5 段 + 段间距 2~4dp + 首段「上角 ≥12dp 且下角 ≤10dp」+ 末段对称；反向实验改「每段都大圆角」实测红）。

### 设计来源与视觉方向

- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题必须统一定义 `ColorScheme`、`Typography`、`Shapes`，一律经 `MaterialTheme(colorScheme, typography, shapes)` 读 token，🚫 不在业务组件散落 raw hex、临时字号和无规则圆角。
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。🚫 整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标、仅凭颜色表达状态。

### 尺寸、字体与颜色

- **音量条规格**：popover 320dp（`coerceAtMost maxWidth - 16`），锚定对应工具条按钮（竖屏水平居中、横屏贴列左缘），`surfaceContainerLowest`（alpha 0.88）；单路音量条嵌对应 tile 底部控制层上方。三条音量 bar 共享规格：圆角 12dp、高 40dp、左右 padding 12dp、间距 10dp、图标 20dp、数值区 42dp。
- **字重唯一真源 = `ui/theme/Type.kt`**：页面里🚫 不写 `fontWeight = ...`、🚫 不写 `style.copy(fontWeight=...)`，需要强调就换角色（`titleSmall` = 14sp/Medium 专给行内强调与等宽数值）。唯一例外：`ChoicePill.kt` 的选中态（选中 Medium/未选中 Normal）收在文件内单点函数 `pillLabelWeight()`。
- **排版与形状**：用 M3 类型角色（`titleLarge/Medium/Small`、`bodyLarge/Medium/Small`、`labelLarge/Medium/Small`）；正文不得降到 8~10sp。**禁止硬编码 sp**——统一走 `MaterialTheme.typography`，映射基准 11sp→labelSmall、12sp→bodySmall、13/14sp→bodyMedium、15/16sp→titleMedium、22sp→titleLarge、10sp 微标签升 labelSmall；需要差异时用 `style.copy(fontWeight/fontFamily/color)` 覆盖（检查页冻结时间大数值 18sp 允许 copy 覆盖）。形状 small 8dp / medium 12dp / large 16dp / extraLarge 24dp；图标按钮保持 Material 最小触控目标。
- **选择器规格**（`ui/theme/ChoicePill.kt`）：独立 16dp 圆角胶囊、裸排（无外层软底槽）、彼此 4dp 间距、高 40dp，选中填 `primaryContainer` + `onPrimaryContainer`，未选中也要有浅色底片 `surfaceContainerHighest` + `onSurfaceVariant`（纯透明时在浅色卡面上成排看像散落文字而非一组选项）。**选项直接坐在弹窗体面上时改用同文件的 `ChoiceBlock`**（底片取 `surfaceContainerLowest`＝与窗体同色，靠选中填色区分）——弹窗体面与 `Highest` 只差 3~6% 亮度，成排看像灰色印子。二者横向滚动容器里都必须 `distribute = false` + `itemMinWidth`（无限宽约束下 `weight` 解析为 0，选项会缩成细条）。几何由 `ChoicePillGeometryTest` 守，底色对比由 `SettingsDialogLayoutTest` 守。

### 组件复用与约束

- **组件映射**：分屏 `SplitComparisonSurface` / 紧凑同屏 `CompactComparisonSurface` / 同画布裁剪 `CroppedComparisonSurface`，三者共用 `SharedComparisonSurface`（在 `ComparisonDisplaySurface.kt` 里按显示模式分派）；设置页整屏由 **MainActivity 顶层覆盖层**渲染（`SettingsScreen`，唯一调用点）。
- **组件优先**：用稳定 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。🚫 为已有 M3 组件再造低配仿制品；🚫 全项目 `SingleChoiceSegmentedButtonRow`/`SegmentedButton`/`FilterChip`（选择器统一走 `ChoicePillGroup`/`ChoicePillItem`）。
- **视频表面控件禁用默认涟漪**：铺在画面上的按钮一律 `interactionSource = remember { MutableInteractionSource() }` + `indication = null`（或 `pointerInput` + `detectTapGestures`）——`clickable` 默认的 `LocalIndication` 在视频上表现为一块与控件形状无关的方形暗色块。
- **标识层判定只允许一份实现**：两条渲染路径（逐路 `VideoPane` / 裁剪·整帧 `CroppedVideoPane`）都必须走 `VideoOverlayPolicy.resolve()`（独立徽章三态判定在 `VideoOverlayPolicy.shouldShowDetachedBadge`，有单测），🚫 各自拼装显隐判定；调用方**只补垂直上提**，水平内缩只认 `OverlayHorizontalInset = 10.dp`，谁都不许再补。上提量只认 `overlayVisibility.badgeRowRendered`（比 `showBadge` 多排除 markOnly 档，避免悬空上提），🚫 不读含 `controlsVisible` 的量（控件一显隐性能条就上下跳）。
- **性能条与长按徽章不在视频标识的淡出层里**：两者各自 `if` 独立渲染——关掉视频标识后不得跟着一起不可见（`overlayAlpha` 的判据是「视频标识开 或 该路是独立路」，两处都只加在 `VideoMetadataOverlay` 自己身上，180ms 淡入淡出，减动效 snap）。长按徽章由 `controls.holdActive` + `controls.holdSourceId` 驱动、**只在该长按目标路**渲染（多路同框时长按只作用一路，画每路上会同时出现多个），位置是 `VideoPane` 内 `Alignment.TopCenter`（胶囊样式 `▸▸ 倍速播放中 4.0x`，深色 0.6 alpha）。徽章自带 `padding(bottom = 10.dp)`、性能条 `Row` 自带 `padding(vertical = 5.dp)`，两者叠加是 15dp 空档；上提量 `PerformanceStripOverlapOffset = (-11).dp`（`CompareScreen.kt` 顶层常量，两条渲染路径用同一个），收敛到约 4dp 间隙（只回收徽章底 padding 的 `-6.dp` 实测仍留 9dp）。
- **工具条**：三段式——左固定「播放全部」、右固定「切换布局」，中间滑动区顺序 = 同步/异步（`Sync`/`CallMerge`/`CallSplit` 图标，🚫 不用文字表达该状态） → 同步恢复 → 视频循环播放 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查。竖屏为屏幕底部悬浮胶囊（`ToolbarCapsule`，`shapes.large` 16dp 圆角 + `surfaceContainerHigh` 不透明 + `shadowElevation 3`，高 48dp、上下外边距 8dp、宽屏上限 560dp），🚫 不做毛玻璃（Compose blur 糊的是自身内容不是下层视频）。内容底部内缩 `ToolbarScrollInset` = 脚位 + 16。自动隐藏走 `HideOnScroll` 语义（隐藏态不接点击），只认用户输入不认惯性；无滚动可挂的布局改由播放态驱动同一动画。**胶囊必须渲染在 Scaffold 内容层内**（放外面时页面飞走了胶囊还停在原地）。检查页与控制面板打开时胶囊让位。
- **工具条滚动位置提升到页面层**：面板打开时胶囊整个离开组合，`ScrollState` 必须由 `CompareScreen` 持有。
- **弹层**：竖屏胶囊在底部，音量/亮度 popover 从按钮**上方**弹出（横屏仍在按钮左侧）；Popup 必须提升为窗口级定位（锚定 `horizontalScroll` 内子元素会错乱）；窗口级反馈走 `TopLevelSnackbarHost`（视觉规格：`widthIn(min = 半屏宽)` + 左右 16dp 留白 + 贴底）。**Popup 层级低于 Dialog 窗口**——设置页的导出反馈必须走 Dialog 自己的 `exportFeedback`（Dialog 窗口内的 AlertDialog），🚫 **不能写 `statusMessage`**（它的宿主是 Popup，设置页开着时提示被整个盖住等于没提示）；其它面板内触发的反馈用 panelMessage（3.5s 自动清除，撤销暂存随之作废；字号 `labelSmall`，动作按钮走行尾 `TextButton`）。

### 交互行为

- **单路控制层**：控制层必须位于该路视频内部（前进/后退步进、播放/暂停、进度 Slider、时间、每路静音与音量（长按喇叭弹该路音量滑杆）、更多——更多菜单含 独立播放/回到同步、添加标记、重新加载、画面比例、全屏播放）；🚫 长按步进键已删除，步进键只做轻点单步。**长按期间及结束后 600ms 内抑制逻辑位置回写**（参考路渲染帧位置滞后于累加目标，立即回写会时间倒退）；进度条走全局 seek 时序，点击无位移直接 seek；播放中自动隐藏，暂停/点击/拖动/选中后出现，隐藏用淡入淡出过渡。性能遥测置于视频顶部（角色徽章下方），🚫 不得遮挡底部进度和控制控件；状态优先级 `ERROR > BUFFERING > SELECTED > READY`（性能条显示的状态字同理：错误/缓冲/未就绪/异常/注意/暂停/正常）。
- **右上角按钮语义**：每路视频右上角文件夹 `IconButton` 只表示「更换该路视频资源」，🚫 不得与 retry/刷新混用。点击后打开 `ActivityResultContracts.OpenDocument`（`video/*`），保留该路角色和 offset，替换 URI/metadata/thumbnail 并重建该路播放器，不改变参考路与逻辑时间轴。`retry` 只用于 DEGRADED/ERROR 的解码恢复。
- **tab 键盘闭环**：Tab 聚焦、hover 显示控制层、空格操作当前路、Escape 关闭菜单。
- **性能条读数**：漂移当前值是**唯一对外同步质量数字**（detached 路恒为 `'--'`，不显示巨大残差）；注意态仅变橙，🚫 不叠文字。
- **画面比例**：三档（适配/填充/裁剪）走 `AspectRatioFrameLayout` 的 resize mode，属全局设置。
- **真机踩坑**：`AnimatedVisibility` 放在 `Column` 内且未加限定名时，作用域扩展重载赢过顶层函数，必须写全限定名 `androidx.compose.animation.AnimatedVisibility(...)`。`ChoicePillGroup` 的出现/消失动画**只能用权重插值**（子项宽度由 `Row` 施加，`expandHorizontally` 无效，会瞬间出现）——新增选项从 `weightFraction = 0f` 动画到 `1f`（`extraOption` + `extraProgress`），其余项宽度由权重重算自然滑移；自定义步长值不在预设里时追加一枚胶囊并占选中态（否则四个预设都不选中，整行看起来「什么都没设」）。
- **手势开关在设置页**「播放 → 外观 → 手势 → 诊断 → 关于」的**手势分组（默认收起，整行可点展开）**；控制面板不留「手势」卡。**亮度手势默认关闭**（全局显示设置，误触代价比该路音量高），其余默认开。
- **手势设置参数不得带默认值**：`MainActivity → CompareScreen → VideoWorkspace → SharedComparisonSurface → VideoPane` 五层里任一环漏传都会静默落到默认 `GestureSettings()`，中间层漏传必须是编译错误。检查页显式传「全关」（`InspectionGestureSettings`），🚫 不依赖默认值。两个设置页宿主（`HomeScreen`/`CompareScreen`）都必须传 `onGestureSettingsChange`，其默认空实现已删。
- **视频表面手势**（音量/亮度/进退/双击/缩放/长按全在 `VideoPane` 的 `pointerInput`）逐条约束，每条都挡着一类已修过的真机缺陷：① **轴向锁定**——单指拖动先判竖/横，锁定后本次不再改判（否则斜滑会同时触发音量与 seek）；② 判定阀值用 `LocalViewConfiguration.touchSlop`（AOSP 8dp），🚫 **不用固定 px**；③ 音量/亮度按**手势起点**的左右半屏判定（用拖动中的当前位置会让手指滑过中线时中途换功能）；④ 竖滑用「起始值 + 浮点累计比例」，🚫 **禁止每帧从「当前值 + 本帧位移」重算**（音量是 Int，`.toInt()` 截断向零会让正增量永不进位、负增量每帧都生效）；⑤ 亮度写 `window.attributes` 按**时间**节流（≥16ms），🚫 不按变化量去重（按 1% 去重会「跳不过 1% 就不写」，观感像卡住）；⑥ 竖滑基准 = 短边 ×0.8；⑦ **多指分流**——单指拖动分支先检查「当前是否多指」并放弃（否则双指缩放的横向分量会被判成滑动进退），保留 `transformable(canPan = { scale > 1f })` 官方逃生舱；⑧ 手势闭包经 `rememberUpdatedState(controls)` 读最新值——`pointerInput` 的 key 只有 `video.id/isRoiMode/gestures`（加 `controls` 会让拖动中的手势反复重启），闭包按值捕获的是创建那刻的快照，值型字段（`brightness`、`sourceVolumeOpenFor`）会永久停在初始值；⑨ 双击必须**真的 seek**（初版只闪提示没提交）；分区为「左/中/右三分 + 中央播放暂停」，跳幅档位 5/10/15/20/25/30 秒、默认 10；
- **手势提示的生命周期**：手势中常显、松手后延时收；音量/亮度 1.5s、进退/双击 700ms）由 `feature/compare/GestureFlashLifetime.kt` 统管——手势期间 `deadline = null` 不回收，只有 `endGesture`/`showOnce` 才起计时，🚫 不能用「拖动中每帧重开计时」或固定时长+文本当 key 近似。
- **亮度只能有一条数据通路**：手势与工具栏弹层都读 `PerVideoControls.brightness` / `.onBrightnessChange`，统一走 `applyBrightness`；`window.attributes` 写入只允许一处出口。
- **命名去重**：工具栏的「播完回到片头」叫**自动重播**（`autoReplay`，图标 Replay），面板里的 A-B 区间叫**区间循环**（图标 Repeat）——🚫 两者不得同叫「视频循环」（一个名字指两个功能）；面板内「同步恢复」只作分组标题，动作按钮叫**恢复对齐**，🚫 不得与分组标题及工具栏的恢复图标三名同词。
- **控制面板「同步」卡**：卡内只有参考路 + 各路偏移行（值 + `‹` `›` + 铅笔）+ 区间循环行（空态 Waves 图标；旗标/终点/加号三键）+ 循环预设列表。🚫 **没有「恢复对齐」行**（与工具栏同一入口，面板不重复）；循环备注默认是一枚**行内铅笔图标钮**（弹 Dialog 编辑），有备注时只显示一行文字、🚫 不再有整宽输入框。面板反馈行 `panelMessage` 的位置固定在同步卡最下层（循环列表 + 「清除全部预设并退出循环」行**之后**、同步卡闭合之前）——🚫 不插在循环列表中间（会把下面的卡整体推下去）、🚫 不移到三张卡之外（折叠态下滑不到）。
- **播放速度**：控制面板「播放与显示 → 速度」滑块 0.5x~2x（4 停），另有「长按快进速度」滑块 2x~8x（默认 2x，持久化 `hold_speed`）；单路 ⋯ 菜单 4 档（0.5x/1x/1.5x/2x），选择即时生效。

### 修改前后的验证要求

- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 与横屏截图、文本/控件溢出检查；**必须含 125%/150%/200% 字体缩放模拟**。播放连续性、多路渲染、控制层自动隐藏、资源替换、ROI、主题、屏幕方向必须真机确认。
- **控件清单核对**：任何 UI 重构/主题/面板重写后核对既有控件仍在（音量滑杆、速度控制、标记文本、模式开关、暂停帧检查、视频徽标）。**发现某控件消失时，先 `git log -S"<控件名>"` 找到是哪个提交丢的、读懂当时的意图，再决定补回还是确认删除**。

## 5. 构建与运行

### 命令

```bash
# 日常真机开发 / 性能验证（默认）：非 debuggable（AOT + baseline profile）+ 不混淆（`hot` 行与栈可用）
./gradlew assemblePerf -PtargetAbi=arm64-v8a
# 仅确需 debuggable 时（JDWP / adb run-as）；性能读数失真，不得据此判卡顿
./gradlew assembleQuick -PtargetAbi=arm64-v8a
# 交付分发（R8 后类名被重命名，追不了栈）
./gradlew assembleRelease -PtargetAbi=arm64-v8a
# 单元测试（一律用它；testQuickUnitTest 已废弃——前者是严格超集且耗时几乎相同）
./gradlew testDebugUnitTest
# 重组可跳过性报告（无需真机）→ app/build/compose_compiler/，看 app_quick-composables.txt
./gradlew compileQuickKotlin --rerun-tasks
# 离线出图（无需真机）→ app/build/roborazzi/；⚠ 必须 debug 变体（ui-test-manifest 的 ComponentActivity）
./gradlew testDebugUnitTest --tests "*PreviewRenderTest*" -Proborazzi.test.record=true
```

产物在 `app/build/outputs/apk/{perf,quick,release}/`，文件名 `app-arm64-v8a-<变体>.apk`。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则全部 ABI + 通用包，仅用于最终分发。

### 构建变体

| 变体 | debuggable | baseline.prof | R8 | 全量 | 增量 | 用途 |
|---|---|---|---|---|---|---|
| `perf` | **false** | 有 | 关 | 2m41s | 70s | **日常开发 + 性能验证 + 追栈** |
| `quick` | **true** | 无 | 关 | 2m40s | 31s | 仅需 debuggable 时 |
| `release` | false | 有 | 开 | 6m05s | 更久 | 分发 |

- ⚠ **性能类结论一律以 `perf`/`release` 包为准**：`quick` 是 debuggable 构建，用它读 `frame ui=` 判卡顿会得到失真结论（曾据此追了多轮）。
- **不要用 APK MD5 判新旧**：同一源码连跑两次 `--rerun-tasks`，APK MD5 变而内部 dex 逐字节一致（差异只来自打包时间戳与签名块）。非混淆包解 dex 后 `grep -la "<本轮新类或方法名>" classes*.dex`；`release` 查 `app/build/outputs/mapping/release/mapping.txt`。设置→关于→版本也会带变体（如 `0.1.0 · perf`）。
- **交付轮**必须 `--rerun-tasks` 全量重建，再按上一条验证产物真含新代码（增量缓存可能跳过重编译产出旧包）。**中间轮次出包用增量即可**（只为自检/取证，不交用户），只有「要给用户装的那一轮」才全量——实测本会话 18 次 gradle 调用累计 20.7 分钟，其中 46% 花在每轮都全量重建上，而项目规则要求的只是交付轮。
- **验证按交付节点集中执行**（全局 §6）：改源码门时只跑该门（`--tests "*Wiring*"` 实测 3s），全量单测（实测 106s，其中 14 个 Robolectric 类占 112s）与多档出图只在收尾轮做；反向实验**合并成一次调用**（多道门用多个 `--tests` 一并跑），🚫 一道门一次 gradle。

### 环境与前置约束

- **无 Lint / 格式检查命令**：本仓未接 ktlint/detekt/spotless，唯一自动检查是 `tools/agents_doc_check.sh`（文档-代码一致性）。
- 项目路径 `/root/项目/video-compare`；SDK 在 `/opt/android-sdk`（platform-36 + build-tools 35.0.0 + platform-tools）。**每个新 shell 先 `source /etc/profile.d/android-env.sh`**——不 source 时 Gradle 报「SDK location not found」（本机没有 `local.properties`）。
- **内存与构建**：本机 `nproc = 2`（Gradle 默认也是 2 workers，命令里不必再写 `--max-workers=2`）；内存 1.9G + 4GB swap，`gradle.properties` 限 Gradle daemon `-Xmx1024m`、Kotlin daemon `-Xmx768m`。**不要把两个 Gradle 命令并发跑**（daemon 叠加会 OOM）。判断够不够看 `available` 与 `SwapFree`、不看 `MemFree`；只剩两三百兆时先 `./gradlew --stop && pkill -f KotlinCompileDaemon`（⚠ 会连带杀掉其他会话在用的 daemon，只在确实需要时做）。
- **一次 Gradle 调用只跑一个 `--rerun-tasks` 任务**：两个一起会在 `compilePerfKotlin` 抛 `OutOfMemoryError: Java heap space`，报错形态是「Compilation error. See log for more details」，需 `2>&1 | grep -E "^e: "` 才看得到真实原因。**输出先重定向到文件再反复 grep，不要为读报错重跑构建**。
- 涉及真机验证的改动，VPS 上没有 adb/设备，只有用户手动安装 APK 这一条回路——每一轮未经验证的断言都要花掉一次完整往返，所以先跑单测/源码门、再用运行日志取证，最后才请用户装包。

## 6. 测试与验证

**测试分层纪律**：出图（给人看）与门（给机器判）分开，不得混写。

- **出图**：`PreviewRenderTest`（无断言的统一入口，切场景状态出多张；**每个测试只能调一次 `setContent`**），不进常规轮。
- **门**：必须能失败，判据要能区分两态——量真实像素的几何约束走 `VideoBadgeLayoutTest`（`leftEdgesAlign` 锁两条左边缘 <1dp、`stripGapStaysTight` 锁 2~6dp 间隙），行/位判定走 `DetachedBadgeRowTest`（改回旧形态实测 73px 红）；「纵向范围相交」分不出「同一行」与「上下两行」，必须用纵向**中心距**。提示**时长**归 `GestureFlashLifetimeTest`（手势中常显、抬手后延时收、一次性提示三个时刻）。
- **手势类改动必须补端到端门**：源码字符串扫描只能证明「参数传了」，证不了「手势真的会调到它」。`GestureBrightnessE2ETest` 用真实 `VideoPane` + 左半屏竖滑断言回调被调用，并带**右半屏音量对照组**（区分装置坏了与分支坏了）。装置坑两条：假 `Player` 要让 `getApplicationLooper()` 返回主 Looper（否则 `PlayerView.setPlayer` 抛 IllegalArgumentException）；测试根 Box 必须限成视频 pane 的真实高度（16:9），用全屏高度时 `0.8*height` 落到 pane 外、手势收不到事件。
- 🚫 不新增「只出图、零断言」的 `@Test`；不要把能机器判的约束只写在注释里，也不要用源码扫描替代编译器能强制的（漏传必传参数 → 编译失败）。
- 源码字符串扫描门只留编译器管不到的：接线是否传参（`BrightnessWiringTest`/`GestureSettingsWiringTest`）、同一判定是否只有一份实现（`VideoOverlayPolicyResolveTest`）、透传参数有没有被加回默认值（`GesturePlumbingTest`——参数无默认值时漏传必然编译失败，门只为消灭「有默认值 → 静默拿默认值」那一态）。
- ⚠ **反向验证必须确认测试真的跑了**：看 `app/build/test-results/.../TEST-*.xml` 里的 `<failure message=…>` 是否为自己那条断言，`BUILD FAILED` 也可能是编译错。**别用 `git checkout <file>` 还原实验用的临时改动**（会丢掉该文件正在做的真实改动），用 `cp` 备份/还原。
- **无真机时的离线视觉通道**：Roborazzi（Robolectric NATIVE 图形）能把 Compose 组件真渲染成 png（`app/src/testDebug/.../ControlPanelLayoutTest.kt`，含 390dp/320dp 两档）；非 Compose 依赖要用 `Proxy` 造一个假 `Player`（只读 id/角色/元数据）挡掉。改面板结构/字号/间距后先在这里出图比，不必装包。

**测试框架**：JUnit 4 + Robolectric（NATIVE 图形，可断言真实像素）+ Roborazzi（离线出图）+ `androidx.compose.ui:ui-test-junit4`（Compose 测试规则）。**测试位置**：`app/src/test`（JVM 单测 + Robolectric 出图门）、`app/src/testDebug`（Roborazzi 出图，必须 debug 变体）。运行命令见 §5「命令」。**验收门禁 / 控件清单核对**见 §4 末两条。

## 7. 外部依赖

- **版本唯一真源**：`gradle/libs.versions.toml`；改依赖先改它，不在 `build.gradle.kts` 写死版本。技术栈版本号见 §1 表格，本节点名坐标与约束。
- **Compose Material 3**：版本与「只用稳定 API」禁令见 §1 表格，不重复。
- **Media3**（`media3-exoplayer` / `media3-ui`）：软硬解机制与 `DecoderMode` 见 §3「播放与同步 → 解码方式」。
- **测试依赖**：JUnit + Robolectric + Roborazzi + `androidx.compose.ui:ui-test-junit4`（详见 §6）。
- **无第三方服务**：manifest 零 `uses-permission`、无 INTERNET 权限（不联网、不上传、无分析后端，见 §1「明确不做」）。
- **文档来源**：Android 官方 Compose Material 3 文档为基线；产品语义档案在 MindOS `🚀 项目/产品/VideoCompare/`。

## 8. 项目特有工作流

### 诊断与取证流程

**运行日志 = 应用内手动开关（设置→诊断），与构建类型无关，纯手机可导出（不需 adb）**，每次启动清空一次。基标：`RuntimeLog`（内存环形缓冲 CAP=2000 + 异步落盘 `filesDir/runtime.log`，写盘队列是 `ArrayBlockingQueue(256)` + `DiscardPolicy`）。实测约 3.1 行/秒 → 只覆盖最近 **10.7 分钟**，更早的被冲掉，导出要趁早。

**导出成功后 `RuntimeLog.clear()` + `crashReporter.clear()` 并置 `crashReportAvailable=false`**——不自动清就会「同一份旧报告跟着每一份导出反复出现」，把「这次有没有崩」淹没。**判断有无新崩溃一律看报告里的 `timestamp=` 是否晚于安装时间**。设置页副文本须反映真实有无。

标记命名：`player:`(playbackState)、`players:rebuildAll`、`buffer:start/end`(附 `spinner`/`seekAligned`/`dec=`/`lost`)、`bitrate:`、`coord:`(drift/reseek)、`hb pos=…|rN:state硬软fps(src:帧率)`(2.5s 心跳，画解码墙时间线)、`frame ui=…fps disp=…Hz slow=` + `frame-gap`、`java heap=…/… gc=`(每 2.5s)、`mem`/`logQ=`(每 10s，`Debug.getMemoryInfo` 自己占主线程 33~50%，故降频)、`recomp`、`display:`、`hot`(主线程栈采样)、`pv:`(表面重绑/归还)、`flip:`(页面过渡逐帧)、`crop:`、`hold`/`hold-end`、`resume:seekTo`、`reload:seekTo`、`activity:configChange`、`degraded src=…`。

**崩溃三条通道**：Java 崩溃走 `setDefaultUncaughtExceptionHandler` 写 `last_report`；native abort / 低内存被杀 / ANR **不走该 handler**，只能靠 `getHistoricalProcessExitReasons(pkg, 0, 5)`（**pid 必须传 0**——传 `Process.myPid()` 只查当前活着这个 pid 的旧记录，被 SIGKILL 的那次 pid 不同永远查不到）。`exportableReport()` 无栈时回落系统级退出摘要，`hasExportableReport()` 决定导出按钮可用性；崩溃报告本身带上 `state=` 现场读数（`CrashReporter.stateProvider`）——两次崩溃的栈落在毫无关系的地方，只看栈无法归因。

**写盘队列与堆归因**：`RuntimeLog` 用 `ThreadPoolExecutor` + `ArrayBlockingQueue(256)` + `DiscardPolicy`（🚫 不用无界队列——每行日志新建 `FileOutputStream` 开关一次文件，低内存设备上写盘跟不上就无限积压，积压项是待写闭包），`clear()` 顺带清空队列。**开日志与不开日志的堆走势必须分开比较**。拿到「无栈崩溃」（`Failed to allocate a N byte allocation ... <1% of heap free after GC`）时指向的是**存活对象占满堆**，不是某处申请大块、更不是缓冲配置——此时不要沿「缓冲吃内存」续猜，直接上归因读数 `memoryAttributionLine()`（`Debug.getMemoryInfo` 分类统计 + 预览帧与缩略图实际占用；它在主线程自己占 33~50%，故降频）与零成本的每拍 `java heap=…/… gc=` 行（`Runtime` 字段 + `Debug.getRuntimeStat`），用 GC 计数区分「持续攀爬＝泄漏」与「尖峰后回落＝突发分配」。

**无电脑时的采集面 = 运行日志 + 自建应用内探针**（READ_LOGS 普通应用拿不到）。现有探针：`FrameJankSampler`（帧耗时分布/刷新率/慢帧归属）、`MainThreadSampler`（主线程栈采样热点）、`RecompositionProbe`（重组计数与布局耗时）——均已核实为有界，不是泄漏源。**性能/卡顿类问题优先用探针取直接读数，别只用加日志行堆轮次**；一个假设被自己的数据否证时，立刻换能直接读数的观测手段，不要再用同一仪表续试下一个假设。

### 变更与交付流程

- **改代码顺序**：先跑单测/源码门（快）→ 再用运行日志取证 → 最后才请用户装包；VPS 无 adb，一次往返成本高（见 §5「环境与前置约束」末条）。
- **交付**：交付轮 `--rerun-tasks` 全量重建并核对产物真含新代码，交付物 = APK 路径由用户手动安装（见 §5「构建变体」）。
- **改数据/存档格式**：会话 codec **追加式演进、🚫 不删位置槽**（见 §3「数据与实现纪律」）；设置持久化键改名会让老存档回落默认（如 `ComparisonDisplayMode` 按 `name` 存）。
- **改规则文件**：见下条「文档维护流程」。

### 文档维护流程

- 只写「判据 + 动作」：条件句、禁令、值、入口名。**理由、演化史、真机报障症状写进 `docs/design-log.md`**；性能读数与调查过程写进 `docs/perf-history.md`。读代码或跑命令即知的事实不进常驻。
- 一条一主题，短句优先；禁止有序/无序列表堆叠成段，并列信息上表格。同一事实只在一处写（正文与表格不要各写一遍）。
- 新增禁令前先 grep 全文查重与冲突：已有条款能覆盖的就地补全，不另起新条。
- **体积上限**：Codex 默认在 32KiB 静默截断 AGENTS.md（超限丢整段指令；真源 `codex-rs/config/src/config_toml.rs` 的 `DEFAULT_PROJECT_DOC_MAX_BYTES`，可用 `project_doc_max_bytes` 放宽）；另设 ≤ **150 行**注意力预算（经验值）。超限时**先查有没有史书混进来，禁止为凑体积删约束**；本文件现状为**有意维持超门**（测量见 §9）。
- 改完跑 `tools/agents_doc_check.sh`。它只覆盖**能机器判**的部分：本文点名的测试类/标识符是否还存在、常量表（缓冲、阈值、尺寸）是否与代码一致、少量已删符号有没有被当现役引用。**它查不出**「正向引用的功能是否还在」（如「面板里有 X 行」而 X 已被删）、时序叙述、被删机制——这几类要人工核（`grep -rn` 功能名、`git log -S"<符号>"` 看它何时消失）。

## 9. 已知限制

- **已知缺口**：「裁剪/整帧」路径（`CroppedVideoPane`）没有手势层（音量/亮度/进退/双击/缩放/长按全缺），由 `DetachedGestureCoverageTest` 以 `@Ignore` 记着，等方向拍板（补手势层 / 明示不支持）。
- **暂缓项（再上条件）**：libyuv（PSNR/SSIM SIMD）——需 NDK/CMake 且本机内存吃紧，条件是真机 4K 暂停帧检查单次 >80ms 且 Kotlin 整数化优化已加不进。FrameMetrics（UI Janky）——条件是真机多路播放掉帧但解码 fps 正常。
- **文档体积超 Codex 32KiB 门**：超限即静默丢整段指令，而删到 32KiB 必然删约束——实测删净史书与全部解释性括注仍剩 **42KB**，因全文 **42%** 的体量就是 🚫 条款本身（🚫 条款 27KB / 全文 66KB）。现状为**有意维持超门**，不是待办。

## 10. 目录级规则

本仓根目录只有这一份 `AGENTS.md`（全仓唯一），覆盖全部子目录。
子目录出现与根文件不同、且**无法用根条款表达**的特殊约束时，才在该目录新建 `AGENTS.md`；新建后同步更新 `tools/agents_doc_check.sh` 的路径假设。
🚫 不为「更细一点」而拆分——同一事实只在一处写（见 §8）。
