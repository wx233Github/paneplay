# AGENTS.md

> 仓库内协作规格：架构约束、构建测试、环境与开发约定。产品语义的完整档案在 MindOS 知识库 `🚀 项目/产品/VideoCompare/`（`00-项目总览.md`、`10-项目进度.md`），改动前先对照。

## 项目定位

Android 端**多路视频同框同步观察**工具「**观澜**」（2026-09-04 命名，取「观水有术，必观其澜」；启动图标为「映月」adaptive icon，资源 `ic_launcher_bg/fg` + `mipmap-anydpi-v26`）：把参考（REF）、超分、补帧（CMP）等多路视频放在同一逻辑时间轴并排播放，用真实播放表现做主观画质与运动伪影判断。

**明确不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器分析、HTML/PDF 报告、自动异常判定。当前帧 PSNR/SSIM、差异图、热力图仅作暂停帧检查辅助能力；保存观察证据（复合 PNG）是主导出物。

## 技术栈

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3；统一由 `MaterialTheme(colorScheme, typography, shapes)` 提供颜色、排版和形状 token，手机/横屏通过 Material 3 自适应导航与窗口尺寸适配；媒体 overlay 允许自定义布局，但按钮、状态、文字和触控语义必须复用 M3 组件与主题 |
| 播放 | Media3 ExoPlayer，每路一个独立播放器，视频表面按内容分流：SDR 走 `TextureView`、非 SDR（HDR/DV）走 `SurfaceView`（surfaceClass 动态）；可调画面比例（适配/填充/裁剪，`AspectRatioFrameLayout` 三档） |
| 构建 | AGP 8.9.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01 / Gradle 8.11.1 / JDK 17 / compileSdk 36 / minSdk 29 |

## 代码结构

| 包 | 职责 |
|----|------|
| `playback/` | 同步核心：`PlaybackCoordinator`（逻辑时间轴）、`PlaybackPerformanceTracker`、`PlaybackTelemetry`、各 Policy |
| `analysis/` | 暂停帧检查：PSNR/SSIM、差异图、热力图、ROI、seek 预览（`SeekPreviewExtractor`/`SeekPreviewCache`）；逐帧步进归播放层（控制面板「播放与显示」组） |
| `feature/compare/` `feature/home/` | Compose 界面：对比工作区、首页导入 |
| `session/` | 会话持久化（URI/偏移/角色/速度/ROI/标记/每路音量与静音），本地存储，不复制原始视频 |
| `media/` | 容器 MIME、元数据、缩略图 |
| `diagnostics/` `export/` `feedback/` | 崩溃报告、观察证据导出、UI 反馈 |
| `selection/` `navigation/` `ui/theme/` | 多选导入、导航、主题 |

## Material 3 UI 架构约束

> 设计与实现以 Android Compose 为主，静态 HTML 只做行为镜像，禁止用静态稿反向决定 Android 架构。

- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题必须统一定义 `ColorScheme`、`Typography`、`Shapes`，页面和组件通过 `MaterialTheme` 读取 token，不在业务组件散落 raw hex、临时字号和无规则圆角。
- **页面关系**：项目库是应用入口；打开会话进入独立播放器；检查由播放器全局工具进入页面级检查功能。播放器不放项目/对比/检查底栏或侧栏，返回项目库使用小型 TopAppBar 返回按钮。返回键层级固定：检查页 -> 对比页，控制抽屉 -> 对比页，工作区 -> 项目库，不能直接跳出应用。
- **自适应播放器**：竖屏为 TopAppBar + 屏幕底部悬浮胶囊工具（2026-09-11 胶囊化：原为顶栏下的横向占位带，视频区因此回吃约 52dp）+ 2~4 路 16:9 单列；横屏无顶栏行（返回/设置并入右侧工具条上下固定区，全布局模式统一、切换零变化，2026-09-08），右侧放纵向全局工具（同为胶囊，横屏卡的是高度，不放底部横条）；整帧路径（分屏/同画布整帧）按容器长宽比自适应排布（`adaptiveGrid`：候选网格选每路内切 16:9 尺度最大——2路横=两列/竖=两行，3路横=2×2占3格/竖=三行，4路横=2×2/竖=四行；仅依赖容器比例与路数，旋转才重算）；同画布裁剪保持固定切片（每格是复合画布对应切片，不适用自适应）。截图决定空间骨架，M3 决定组件、颜色、排版、形状和状态层级。
- **页面壳**：使用 `Scaffold` + 小型 `TopAppBar`。TopAppBar 只承载导航图标、一个标题和 1~2 个关键操作；禁止自绘品牌 Hero 顶栏、重复设置入口和两行操作栏。
- **组件优先**：优先使用稳定版 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`SingleChoiceSegmentedButtonRow`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。禁止为已有 M3 组件再造低配 CSS/Compose 仿制品。
- **播放器内容优先**：对比页打开后视频必须成为首屏主体。导出观察进对比页更多菜单；解码、速度、步进（模式/步长）、循环进控制面板；前进/后退步进触发在单路控制层；性能进画面覆盖组。
- **分屏与同画布**：布局三态（分屏 split / 紧凑同屏 compact / 同画布 canvas）。竖屏分屏为单列 16:9 视频；紧凑同屏按可用高度均分每路、可一屏看全；横屏/展开窗口使用 2×2 稳定网格。同画布只显示复合画布和选中路轻量控制，不重复绘制四套完整进度条。
- **单路控制层**：控制层必须位于该路视频内部（含前进/后退步进、播放/暂停、进度 Slider、时间、每路静音与音量（长按喇叭弹该路音量滑杆）、更多，更多菜单含 添加标记/重新加载/画面比例（全局三档）/全屏播放）；**长按步进键**：前进=4x 临时变速快进、后退=暂停逐跳回看（编程速度上限 8f，UI 速度菜单仍限 0.5~2）；长按期间及结束后 600ms 内抑制逻辑位置回写（参考路渲染帧位置滞后于累加目标，立即回写会时间倒退）；进度条走全局 seek 时序（onSeekStart→Preview→Commit→End，点击无位移直接 seek，位移超阈值显示预览图）；播放中自动隐藏，暂停、点击、拖动或选中后出现，隐藏用淡入淡出过渡。性能遥测置于视频顶部（角色徽章下方），不得遮挡底部进度和控制控件；状态优先级为 `ERROR > BUFFERING > SELECTED > READY`。
- **右上角按钮语义**：每路视频右上角文件夹 `IconButton` 只表示“更换该路视频资源”，不得与 retry/刷新混用。点击后打开 `ActivityResultContracts.OpenDocument`（`video/*`），保留该路角色和 offset，替换 URI/metadata/thumbnail 并重建该路播放器，不改变参考路和逻辑时间轴。`retry` 只用于 DEGRADED/ERROR 的解码恢复。
- **检查页职责**：由播放器全局工具进入，提供冻结位置、参考/目标帧、对照/闪烁/叠加/擦除/热力图、分析目标、ROI、当前帧 PSNR/SSIM、标记和证据导出。控制面板不得重复承载完整检查页功能。
- **页面顶栏操作矩阵**：项目库顶栏 = 标题「项目库」+ 设置；对比页顶栏（竖屏）= 标题「当前会话名」+ 设置（**无返回按钮，2026-09-09 拍板**：回项目库走系统返回手势/返回键），横屏无顶栏行；检查页顶栏 = 返回播放器 + 标题「检查当前帧」+ 仅更多（无设置）。MoreVert 菜单：项目库与对比页不渲染，检查页含保存参考帧/保存差异图/重新选择视频。亮度与屏幕方向是运行时工具：不进顶栏常驻，也不作为启动偏好重复出现。
- **设置与控制**：手机控制面板 = 主窗口浮层（非 Dialog，全方向统一，见「UI 组件规格」）；设置使用标准 Dialog 或完整设置页。设置至少覆盖解码方式（播放）、明暗模式与配色方案（外观）、诊断报告（诊断）、版本与开源许可（关于）；亮度与屏幕方向是播放器运行时工具，不作为启动偏好重复出现；屏幕方向三选项（跟随设备/竖屏/横屏）在设置页持久化，工具条方向键为临时直切（不写偏好）；旋转不重建 Activity（configChanges），播放器/进度/标记/循环等状态跨旋转保留
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。禁止整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标和仅凭颜色表达状态。
- **排版与形状**：使用 M3 类型角色（`titleLarge/Medium/Small`、`bodyLarge/Medium/Small`、`labelLarge/Medium/Small`）；正文不得降到 8~10sp。**字号禁止硬编码 sp**（2026-09-04 拍板：按设置页字阶统一全项目）——统一走 `MaterialTheme.typography` 角色，映射基准：11sp→labelSmall、12sp→bodySmall、13/14sp→bodyMedium、15/16sp→titleMedium、22sp→titleLarge、10sp 微标签升 labelSmall；需要差异时用 `style.copy(fontWeight/fontFamily/color)` 覆盖，检查页冻结时间大数值（18sp）允许 copy 覆盖。统一形状比例：small 8dp、medium 12dp、large 16dp、extraLarge 24dp；图标按钮保持 Material 最小触控目标。
- **版本边界**：项目当前 Compose BOM 为 `2024.12.01`；使用该版本稳定提供的 Material 3 API。未经依赖升级确认，不直接采用最新 M3 Expressive 实验 API。
- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 手机截图、横屏截图及文本/控件溢出检查；播放连续性、多路渲染、控制层自动隐藏、资源替换、ROI、主题和屏幕方向必须真机确认。**控件清单核对**：任何 UI 重构/主题/面板重写后必须核对既有控件仍在（音量滑杆、速度控制、标记文本、模式开关、暂停帧检查、含原始视频名的媒体信息、视频徽标），对比前后控件清单——部分重写曾静默移除可用功能。



## 实现契约（改代码前对照）

> 本节是实现契约的唯一真源（原「架构约束」与「实现细节账本」合并），改代码前对照。

### 播放与同步

- **逻辑时间轴**：以参考路为锚点，`logicalPosition = ref 位置`；各路目标位置 = `logical + offset`。
- **参考路变独立的锚点坑（2026-09-08，2b0653b）**：位置回写块以前恒用参考路 realtime 位置推导 logical。当短路是参考路、被 tile 重看改脱成独立后：拖独立参考条→logical 仍从它新位置推导→全体同步路跟随（“拖它控制其他路”）；拖同步路→全局 seek 到目标、下一拍 logical 被没动的参考路拉回→“拖了无效退回到参考时间”。改 `derivedLogicalPosition()`：参考路未独立→以参考路为锚；参考路独立→临时换一条未独立、就绪、可播的同步路当锚；全无→返回 null 冻结不覆盖。
- **seek 语义**：seek 期间所有路先 `pause()` 定位到同一目标，全部就绪后统一 `play()` 起步。禁止"先就绪先播、后面追移动时间轴"。
- `ENDED` 的路也必须参与 seek（`seekTo` 会离开 ENDED）：短视频播完后再 seek 必须能恢复。
- **seek 结算放行 clamp 到片尾的 ENDED 路（2026-09-09，60ee671）**：`updateSeekProgress` 的 settle 判定原来任何 ENDED 路都 return false——但自定义目标被 clamp 到自身时长的短视频一到即 ENDED，致长短不一会话全局 seek/恢复永不 settle、800ms 超时作废后全路停 0（重进从 0 起播总根因）。现 ENDED 且目标≥片尾-100ms 视为已到位。
- seek 对齐期（`hasPendingSeek || seekResumePending`）禁止单路 `playSource` 抢跑——先就绪的路去追移动中的逻辑位置会反复 seek → 无限转圈。
- **全局 seek 每路只派发一次（2026-09-10，b98ffc1）**：`dispatchSeek` 的已派发集合必须在 seek **之前**取「就绪或已 ENDED」快照并在 seek 后立刻逐路记账；旧版在 seek 之后按 `isReady` 反查，而 `seekTo` 会让播放器立刻离开 READY → 反查恒为空 → 位置循环每拍重新 `pause`+`seekTo`，一次全局 seek 被放大成 800ms 内十余轮重派（每次都是解码器 flush）。真机日志：各路 seek 十余次、掉帧 lost 9→30 / 3→81 / 12→30、恢复定位长时间不收敛。JVM 测试 `globalSeekDispatchesEachSourceOnceWhileItSettles` 锁死此行为（修复前实测 4 次）。
- `isSeeking` 包含对齐期，缓冲转圈只在真实播放缓冲时显示，seek 中不显示。
- **seek 后防来回抽动**：显式 seek 后 2 秒内 `correctDrift` 不做 reseek（速度微调平滑追上，`lastExplicitSeekAtMs` 节流）；`playAt`/`playSource` 追位置阈值 250ms（纠偏阈值内直接播不 seek）；seek 提交后 1.5s 内位置循环不回写逻辑位置（参考路收敛中，避免进度条跳到目标又被拉回）。
- seek 时序固定 `onSeekStart → onSeekPreview → onSeekCommit → onSeekEnd`，页面重组不得重复提交 seek。
- `PlaybackCoordinator.pause()` 会清空 inFlightSeek/queuedSeek——seek 后立即 pause 会丢 seek；检查页抽帧路径已无多余 pause。
- playSource 重入节流（<2s）用专用时间戳，不能读全局 seekTo 记录（会误伤未就绪路就绪后的合法补 seek）。
- **恢复逻辑位取法对齐 derivedLogicalPosition 锚点（999387d）**：恢复块取 logicalPos 不能用 `lastPositions[refIdx]` 恒当参考路为锚——参考路已独立时它自己的 lastPositions 只是独立媒体位，应取一条未独立同步路的存档位（1231 日志实锤恢复 seek 到 1242 实际停在 4670）。
- **恢复定位窗口抑制逻辑位写回（029683d）**：恢复 seek settle 后、playAt 未真正从恢复位走起前，写回块会把 logicalPositionMs 读回实时低值（1249 日志实锤 pos=2705 拖到 1554）；`saveSession` 前不得把 autoReplay 重置为 false（26d0dbc，存档写 false 恢复读不回）。
- **系统返回必须在 saveSession 前存盘（e6d64ea）**：`BackHandler` 的 COMPARE→PROJECTS 分支与 `onReturnHome` 对齐（pause+saveSession），横屏顶栏返回已删，用户用系统返回退出不该绕过存档——否则拖动后位置不记录（1303 日志实锤重进回固定快照）。
- **漂移纠偏**：<20ms 忽略；20~250ms 用速度 0.97/1.03 微调（渐进漂移不触发缓冲）；>250ms 才 reseek（每路 2 秒节流防 chase，目标 = 逻辑位置本身，不做前瞻）；定位期间暂停逻辑时间回写与自动纠偏；**异步档（allSourcesAsync）整体不做 correctDrift**（各路自由自走：自动循环把短路回 0 后，按逻辑轴算预期位落到片尾 clamp 值，2s 节流一过就 reseek 回片尾 → ENDED → 死循环尾部缓冲，0909 日志实锤）。
- **降级不锁场**：某路持续缓冲或解码失败可标记为 degraded，从"必须就绪集合"剔除，不阻塞其余路播放/seek/漂移；**参考路永不降级**。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。
- **预检**：4K/HDR/DV 走保守加载、低缓冲、不自动重定位；未知 metadata 交给 Media3 尝试，不臆断高风险。
- **解码方式**：设置可切换硬解/纯软解，`DecoderMode` 持久化 `decoder_mode`；Media3 1.8.1 无 `MediaCodecVideoDecoderFactory`，软硬解通过 `DefaultRenderersFactory.setMediaCodecSelector` 控制（软解 selector 过滤 `softwareOnly`）；切换需重建播放器，工作区顶部也可直接切（保留观察状态，等全部 READY 后 seek 回原位置）；软解模式不提示硬件解码器数量，改为 CPU 提示。
- 步进双通道：点按走步长（40ms/200ms/1s/FPS）；长按接管=前进 4x 变速 / 后退暂停逐跳回看，连发定位走 `stepSeekAll` 轻量 seek（不走 pause/统一恢复时序——350ms 连发下完整时序 settle 不齐，inFlightSeek 常挂会吞掉后续 playAt，表现=缓冲常驻、松手不恢复）。
- 长按导航契约：hold-end 走 try/finally 兜底（持按中控件离组或自动隐藏会取消手势协程，漏发 hold-end 会永久污染 speed/静音/音频）；自动隐藏抑制在着手(down)即生效（pressingActive）；holdRepeats 依播放态分支（播放=变速不连发，暂停=逐跳连发）。
- 变速期进度条位置回写必须放行（否则松手回原点）；抑制位不能用 `isSeeking`（该属性含 `isHoldStepping()`，变速时恒 true 会把放行反杀），须用 coordinator 原始 seek 分量（hasPendingSeek / isSeekResumePending / hasPendingPositionCorrection）+ 仅逐跳的 holdStepMode。整链改动一次性定清，不做隐式部分回退。
- 单路速度按每路 basePlaybackSpeed 纠偏（同步档调任何路速度=全局速度，异步档仅本路）；单路速度不跨会话持久化（恢复忽略 sourceSpeeds，codec 字段兼容保留）。
- 同步档拖任意路（含 REF）进度条 = 全局 seekTo；异步档单路走 seekSource 并标 detached，任何路（含 REF）都可独立定位。`sourceSeekCommit` 分支顺序：**detached 路优先单路 seekSource**（仅该路定位，不碰同步集合）→ 异步档 seekSource → 同步档全局锚定。曾漏 detached 分支：短路播完变独立路后拖其进度条落同步全局 seek，全局只动同步路、独立路不动（进度条不响应）却把其余路拉去对齐（缓冲/定位中）——18ea176 修。
- detached 路保持独立媒体位置但接受全局播放/暂停；全局 seek 与 A-B 循环只作用于同步集合；同步恢复清除 detached 并重对齐。
- A-B 循环（UI 名「视频循环」）：手动激活/退出、激活态不持久化；多组列表持久化、行内互斥激活；循环回跳不拉异步路。偏移微调 ±10ms/次。
- 长短不一的视频同步模式重播：全播完（allEnded）→ 全局 seek(0) 重播；**部分路播完（短路先到 ENDED）→ 点短路自身 tile 走单路重看并变独立路**（`toggleSourcePlay` 的 atEnd 分支：seek(0)+play、脱同步、同步恢复可拉回）。曾误改 `anyEnded 即全局归 0` 违背此语义（4e3f749 撤回）。修复（777541b）：`onToggleSourcePlay` 同步档分支原来把短路也拖进全局 togglePlayback → allActiveSourcesReady() 恒 false → 卡「等待准备」无法重播；现把 `coordinator.isSourceEnded(sourceId)` 也纳入单路重看分支，短路播完点自己 tile 即独立重看。
- 工具栏自动循环（autoReplay，随会话存档恢复——退出时保存当前开关值，新会话 loadVideos 才重置）：同步档=同步集合全部非独立路 ENDED 才整体回 0；异步档/独立路=各自 ENDED 各自回 0 续播（走 `coordinator.replaySource`：不改 detached 标记、不看旧播放态直接 play——走 seekSource 会把异步路误转独立且 ENDED 路 isPlaying=false 落成暂停停首帧）；按路节流 800ms 防多路连续 ENDED 互吞触发。⚠ 退出存档前**不得**把 autoReplay 重置为 false——否则存档写 false、恢复读不回（26d0dbc 修）；异步档**整体不做 correctDrift**（自动循环回 0 被按逻辑轴拉回片尾死循环，0909 日志实锤，playback 同步核心需保留此约束）。
- **seek 预览**：预览图只在拖动进度条时出现（位移超阈值才算拖动）；点击（无移动）不显示预览直接 seek；拖动中缓存命中秒出帧，未命中先占位、提取完成替换，手势结束立即清空。预览用窗口级 Popup（不被 tile clip 限制）；**Popup offset 是相对直接父布局的（2026-09-08 33291d1 真机实锤）**：按窗口绝对坐标传 offset 会随 tile 位置整体错位（预览跑到条下/条中），必须减去父容器 boundsInWindow 原点。

### 检查页与证据

- **ROI 状态三分离**：isRoiMode（编辑模式开关）、roiRect（已保存归一化坐标）、roiStart/roiEnd（手势临时值）；切换编辑模式不清除 ROI，只有「清除 ROI」（onRoiChange(null)）才删除；框选手势由视频表面 VideoPane 的 pointerInput drag 处理，ROI 投影到当前分析目标；坐标归一化保存，视频尺寸/旋转/同画布网格变化时仍有效。
- 冻结链：进入记 `inspectionPositionMs` 并暂停全部播放器，返回自动恢复进页前播放；页内移动标记/定位更新冻结位置并清空旧指标，不得静默沿用。
- 实时闪烁仅 2 路会话支持（非 2 路禁用选项并显示原因）；闪烁频率统一毫秒（预设 250/500/1000），检查页不得硬编码默认 500L。
- 观察证据（标记 + 复合 PNG）是检查页唯一出口，控制面板不承载；破坏性删除用可撤销 Snackbar，不用确认弹窗。
- 会话源用 URI 引用不复制；恢复前全量可访问性检查，任一不可达整体拒绝恢复；分享导入的 URI 权限须持久化，否则重启无法恢复。
- 检查页移动端画面容器固定 16:9；指标初始为空，点击「分析当前帧」后才显示，禁止预填演示数据。

### UI 组件规格

- 工具条三段式：左固定「播放全部」、右固定「切换布局」，中间滑动区顺序 = 同步/异步 → 同步恢复 → 视频循环播放 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查；「检查」是检查页唯一入口。
- 工具条胶囊（2026-09-11）：竖屏浮在工作区之上的屏幕底部（`ToolbarCapsule`：`shapes.large` 16dp 圆角 + surfaceContainerHigh 不透明 + shadowElevation 3，高 48dp、上下外边距 8dp、宽屏上限 560dp），内容底部内缩 `ToolbarScrollInset`=脚位+16（滚到底时胶囊落进空档，对标参考实现 `_kFuncBarInset`）；**不做毛玻璃**（Compose blur 糊自身内容不是下层视频）。自动隐藏同参考实现 `HideOnScroll` 语义：手指向下滚→滑出、向上滚/到顶→滑回，隐藏态不接收点击；紧凑同屏/同画布/横屏/闪烁无滚动可挂，改由播放态驱动同一动画（播放中隐藏、暂停回来）——要改回「底部预留空间」只动这一处。检查页与控制面板打开时胶囊让位。
- 工具条弹层方向按位置定：竖屏胶囊在底部，音量/亮度 popover 从按钮**上方**弹出（横屏仍在按钮左侧）。
- 音量/亮度 popover：320dp（coerceAtMost maxWidth-16），锚定对应工具条按钮（竖屏水平居中、横屏贴列左缘），surfaceContainerLowest(alpha 0.88)；单路音量条嵌对应 tile 底部控制层上方。三条音量 bar 共享规格：圆角 12dp、高 40dp、左右 padding 12dp、间距 10dp、图标 20dp、数值区 42dp。
- 面板内触发的操作反馈用面板内嵌状态行 panelMessage（顶层 Snackbar 会被浮层/Sheet 遮挡），3.5s 自动清除且撤销暂存随之作废；Snackbar 保留给导入/导出等非面板场景。跨屏瞬时反馈走 MainActivity 顶层 TopLevelSnackbarHost（window-level Popup，能盖过 Dialog/BottomSheet 窗口）；Snackbar 滑动关闭超阈值触发且保留撤销动作。
- 播放页视频控件默认隐藏（controlsVisible 初始 false），换源按钮同受显隐控制；Popup 锚定 horizontalScroll 内子元素会错乱——弹层必须提升为窗口级定位；控制面板打开时位置循环 50→250ms 降频（面板挡屏时 tile 时间 250ms 精度足够，每 50ms 逻辑位置回写触发全 item 重组是面板滑动掉帧主驱动）。
- 图标语义：同步分区 Sync、画面覆盖 Visibility、同步/异步状态 CallMerge/CallSplit（用户禁止用文字表达该状态）；操作反馈形态按语义择优（图标/文字/混合/着色），不强制图形化。
- 播放速度档位：控制面板「播放与显示 → 速度」3 档（0.5x/1x/2x）；单路 ⋯ 菜单 4 档（0.5x/1x/1.5x/2x），选择即时生效。
- tile 键盘闭环：Tab 聚焦、hover 显示控制层、空格操作当前路、Escape 关闭菜单。
- 性能条：漂移当前值是唯一对外同步质量数字；注意态仅变橙不叠文字；detached 路漂移胶囊值恒为 '--'，「独立」文字只在视频徽章一处。
- 设置弹窗 520dp 宽上限、88dvh 滚动高度上限；UI 验证除 320/390dp 外必须含 125%/150%/200% 字体缩放模拟。
- 控制面板宿主=主窗口浮层（非 Dialog，全方向统一）：三分支（MOBILE/SHORT_LANDSCAPE/DESKTOP）并入 CompareScreen 主布局尾部浮层——scrim（无背景色、只接收点击关闭；桌面/短横屏让开右锚工具条列，竖屏全屏）+ AnimatedVisibility 滑入滑出；`Modifier.align()` 必须放 AnimatedVisibility 自身（写在被包的 Surface 上会编译通过但运行时脱离 Box 布局，面板从 (0,0) 排）。竖屏几何：bottom sheet 从内容高起并封顶 66% 屏、面板延伸到屏底、内容底 padding=导航栏+2dp（**工具条胶囊化后不再有顶部实测锚点**：面板打开时胶囊已隐藏，`toolbarBottomPx` 机制随之删除）；横屏（SHORT_LANDSCAPE）：右缘=end 60（工具条列 48+页边距 12）+挖孔 displayCutout，四角 16dp 圆角。
- edge-to-edge 手势条区横带三层坑：enableEdgeToEdge 需显式 SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)（默认样式浅色主题垫白 scrim）；window.isNavigationBarContrastEnforced 关闭（手势模式系统自动垫对比层）；页面 Scaffold 背景会从面板下方露出——面板延伸到屏底解决。排查顺序：先看带子是否随主题翻转（系统层），再看是否页面背景色（布局层）。
- 组件映射：分屏 SplitComparisonSurface / 紧凑同屏 CompactComparisonSurface / 同画布 CroppedComparisonSurface，三者共用 SharedComparisonSurface；项目库与对比页设置弹窗共用 SettingsDialogContent。
- **Focus 重构边界**：Focus 重构仅重组 Compose 页面层；PlaybackCoordinator 的同步核心、播放器、会话、标记、ROI、分析与导出逻辑全部保留，不做迁移。

### 页面过渡与表面

- **SurfaceView 裁剪限制**：SurfaceView 是独立 Surface，不能像普通视图一样可靠参与父容器的裁剪、位移与叠放；同画布裁剪拼接路径必须使用 TextureView（HDR/DV 兼容性需真机验证）。
- **旋转黑屏终局**：非 SDR 视频走 SurfaceView（surfaceClass=SurfaceView），media3 内置 `PlayerView$Api34.setSurfaceLifecycleToFollowsAttachment`（1.8.1 起存在，SDK 34+ 生效）接管旋转；重绑是毒药（clearVideoSurfaceView→setVideoSurfaceView 会引爆 ERROR_CODE_UNSPECIFIED），重建兜底已删；VideoPreview 以方向变化为强制重绑信号（orientationKey），onRelease 先 setPlayer(null) 断绑再随重组重绑，Media3 PlayerView 需 setEnableComposeSurfaceSyncWorkaround(true)；rebuildAllPlayers()（applyDecoderMode 抽出：释放全部重建 + restorePerSourcePlaybackState + restorePositionAfterReload）用于解码切换/换源；Popup 层级低于 Dialog 窗口，Dialog 内反馈须内嵌或 AlertDialog；横屏挖孔 displayCutout 推离右置工具条，右锚面板同步 windowInsetsPadding(displayCutout)。
- **检查页表面归还**：检查页的 4 路 VideoPreview 是瞬态表面（`transientSurface=true`，不登记），与工作区 PlayerView 抢同一批 player；瞬态表面拆绑时 `pv.player=null` 会把 player 的 video surface 清成 null，必须把工作区那只 view **先 `player=null` 再赋回原 player** 才算真重绑——`PlayerView.setPlayer` 对同一实例直接早退（media3 1.8.1 字节码 `this.player == player → return`），早退则 surface 永不归还、工作区黑一帧（落地闪真根因）。诊断看运行日志 `pv:<id> release ... transient=` 与 `pv:<id> handback rebound=`。
- 返回预测动效（设置→播放→「返回预测」，默认关）：单一真源 `navigation/PredictiveBackMotion`，AOSP 跨 Activity 两段式——手势段离场页缩 0.9 + 右移 5%−8dp + 设备真实窗口圆角（`WindowInsets.getRoundedCorner`，API 31+，取不到回退常量），底层 3% 视差 + 恒定 scrim；提交段 450ms 飞出（整页+96dp）且 alpha 前 20% 清零，**换页在动画末尾执行**；跟手曲线 `PathInterpolator(0.1,0.1,0,1)`；取消段 240ms 滑回、不导航不存盘。曾改为纯位移翻页模型（2026-09-10），已按用户要求撤回。
- 落地闪两条真根因（勿再退回）：① 复位时机——`setPredictiveProgress(0f)` 一旦排在导航之前，`performBack` 携带的 `pause()`/`saveSession()` 慢帧（日志实锤 jank 108ms）就把「恢复 identity 的离场页」画在屏幕上，必须**先换页、后复位**；② 变换归属——变换只认手势开始时定性的 `predictiveClosingDest`（离场页），不认实时 `page`，否则残留 progress 会把刚上台的页面错变换。复位（progress 与 fling 一起，fling 控制离场页 alpha，=1 时 alpha=0）还须等**换页真正落地**——组合感知到 destination 变化那一轮，实测比 commit 晚 31~60ms；抢跑会让离场页恢复 alpha 停在屏幕上几帧（`d51df26`）。
- 黑帧定性与预热门控（录屏抽帧实锤，别再回退）：player 的 video surface 在两个 View 之间搬动 = 解码器 flush + 从关键帧重解，暂停态也一样，这段是**纯黑 80~150ms**（61.6fps 抽帧量到 4 帧全黑 + 81ms 黑段）；所以「归还时机」怎么挪都只是把黑帧搬到哪里露出，不解决。现契约：① 手势一开始（progress 首次 >0、检查页仍整页盖着工作区）就 `WorkspaceSurfaceRegistry.reclaimToWorkspace()` 收回表面并按帧逐路重绑；② 提交滑出**起跳前**必须 `awaitWorkspaceWarm`——等工作区每路真的渲染出新帧（信号=已有 `VideoFrameMetadataListener` → `PlaybackPerformanceTracker.lastRenderAtMs()`，上限 `SURFACE_WARM_TIMEOUT_MS=250ms`，超时照常滑出），日志 `flip: warm[fling|leave] ready=… waited=…ms`；③ 非手势离开检查页（返回键/箭头）走 `leaveInspectionWarmed()`，已预热时**同步换页**（走协程会让调用方在换页前复位进度，检查页弹回全屏=再造一次闪）；④ 手势取消（含提交动画被接管）`reacquireTransient()` 把表面还给检查页瞬态 View，否则页内改冻结位置不再出帧。彻底解（尚未做，用户拍板后置）：检查页不再持有活表面，进页时逐路 PixelCopy/getBitmap 抓帧显示位图，过渡期一次都不搬表面。
- **不上 NavHost（2026-09-10 定，勿再提重构）**：底层页（项目库/工作区）必须常驻组合才能让 PlayerView 表面全程不搬迁，而 NavHost 会真正卸载离场页从而触发重绑（=黑帧）；其返回栈/深链/状态保存三个收益本项目全用不到，且官方明说「拦截根 Activity 返回会禁用回桌面动画」。代价是手写方须自己维护「动画跑完→换页→复位」的严格顺序。逐帧状态用 `flip: fling/end p=… f=… closing=… dest=…` 打进运行日志（真机实锤：commit 时 `progress=1.0` = 复位不再早于导航）。

### 数据与构建验证

- REF 唯一性由角色变更、导入确认与会话恢复三处共同维护（恰好一个 REF）；选择新 REF 自动降级旧参考路，角色点击同步更新 sourceRoles 与 referenceSource。
- 会话 codec 追加式演进：新字段追加末尾，旧会话缺字段按默认读；detached 当前位置不跨应用持久化，但 Activity/播放器重建期间保留。
- 会话持久化字段：参考/音频源、偏移、步长、步进模式、音量、每路音量与静音（sourceVolumes/perSourceMuted）、速度、角色、标记、ROI、检查/对齐模式、性能覆盖、高级指标展开、分析目标、闪烁间隔、A-B 循环区间（loopStartMs/loopEndMs）、静音、显示模式、实时比较模式、同步/异步档（asyncMode）、工具栏自动循环（autoReplay，随「回到上次播放状态」恢复）；抽屉开关、页面位置、弹窗状态属界面状态，不持久化，也不触发播放器重建、暂停或重新 seek。
- 步长预设 40ms/200ms/1s；FPS 模式按参考路实际帧率算单帧时长，s 模式以秒展示、毫秒执行。
- 缩略图：VideoThumbnailReader 最大宽 512 无缓存，HomeScreen 持 LruCache(64) 键 uri。
- 保守播放判定按单帧像素量（3168×1440 这类横竖均低于 3840/2160 的 4K 级必须命中）。
- **真机解码墙（实测）**：3168×1440@30（15.2Mbps）与 1440×3168@60 的 HEVC 多路解码 fps 仅 2.3/1.1 且掉帧 0——多路卡顿源于解码器产不动帧，不是 LoadControl/缓冲配置问题，别往缓冲调参方向修。
- dex 内中文字符串是 Modified UTF-8，`strings` 默认抓不到；核对进包结果用 grep 直接匹配 UTF-8 字节。
- 播放器重建/换源/分析等异步操作必须核对请求代际及 URI、目标、位置等关键状态，防旧结果覆盖当前状态，异常路径完成收尾。

## 缓冲与性能（真机多路 720p 调优后沉淀）

| 配置 | 值 | 依据 / 原因 |
|------|-----|-------------|
| LoadControl `minBuffer=maxBuffer` | 10s | min≠max 是 bursty 行为（装满→耗尽→重装），min=max 的 drip-style 减少 rebuffer；maxBuffer 太小放不下一个完整 GOP（720p 常见 2~4s）会无限停滞（官方 issue #4014 + Akamai） |
| LoadControl `bufferForPlayback` | 1s | seek 后快速 READY，配合"统一恢复"提速 |
| LoadControl `bufferForPlaybackAfterRebuffer` | 5s | 重缓冲后多缓冲点再播，避免反复 |
| LoadControl `targetBufferBytes` | 16MB/路 | 多路内存给足（依赖 largeHeap） |
| `ProgressiveMediaSource` 加载检查间隔 | 32KB | 默认 1MB 在并发加载时反应迟钝，官方建议降到 KB 级 |
| 音频渲染 | 默认全音频（每路启音轨）+ 每路独立音量：`player.volume = 主音量 × 该路音量`（长按单路喇叭设）；`PlaybackCoordinator.applyAudioSelection` 是多路音频写入的唯一出口，按路记录已下发的音轨开关与目标音量，值未变即跳过（恢复会话会连环调用它十余次，不去重则 6ms 内下发 56 次；两个直写入口 `setAudioRenderingDisabledAll`/`setAudioRenderingDisabled` 负责作废缓存） | **真机风险**：多路 AudioTrack 写回压会阻塞播放器 → 缓冲；G17 备好回退预案「仅参考路出声」 |
| 显示器帧率跟随 | **关闭**：`ExoPlayer.Builder.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)` | media3 自 1.3 默认开启帧率匹配（字节码核对：`MediaCodecVideoRenderer.changeFrameRateStrategy` 默认 0=ONLY_IF_SEAMLESS），播放期经 `Surface.setFrameRate(fps×速度, FIXED_SOURCE)` 把整屏刷新率钉到视频帧率。4 路源帧率各异（24/25/27/30fps）各自独立下发 → 最后一个写入者胜出，整个 App（含全部 Compose 滑动与动画）被拖到 24~30Hz（用户报「与手机刷新率不匹配」）。比对工具要四路同拍 + UI 跟手，不要帧率匹配 |
| `largeHeap` | 开启 | 4 路解码 + 缓冲默认堆吃紧，GC 频繁 → 卡顿 |
| UI 遥测刷新 | 500ms | 位置循环每 100ms 写 mutableStateMap 会强制 Compose 重组拖慢 UI 线程 → 渲染延迟 → 缓冲；同步核心逻辑不依赖该频率 |
| 高频 state 独立存放 | `isPlayingState` / `logicalPositionState` 各自一个 `mutableStateOf` | Compose 失效粒度是 **state 对象本身**而非字段：位置每 50ms 写一次会连带失效读过 `isPlaying` 的根 `setContent` lambda，使 `videos` 与 `PerVideoControls`（40+ lambda；全项目无 stability 配置，`List`/`Map`/自定义类全判不稳定）每拍重建且跳过失败；拆开后每拍只有读位置的 `SingleSourceControls` 重组。**新增高频 state 不得再塞进已有 state 对象** |
| 解码方式遥测 | `onVideoDecoderInitialized` + `DecoderInfo` | 显示每路硬解/软解，排查软解瓶颈 |

## 性能纵深（暂缓，YAGNI）

> 判断为「暂不做」，留下触发条件以免真机测出卡顿时重头分析。

- **libyuv（PSNR/SSIM SIMD）**：已做无依赖 Kotlin 整数化（Y 通道 + 就地算 luma），数值不变；暂缓因需 NDK/CMake 且本机内存 1.9G（Gradle daemon 曾被杀）。**再上条件**：真机 4K 暂停帧检查单次 >80ms，且 Kotlin 优化已加不进。
- **FrameMetrics（UI Janky）**：未接；暂缓因需接渲染层，产品以解码 fps 为主指标。**再上条件**：真机多路播放掉帧但解码 fps 正常（解码 fps 不含 UI 渲染卡顿）。

## 诊断运行日志（2026-09-08 起料齐全）

**运行日志 = 应用内手动开关（设置→诊断），与构建类型无关，纯手机可导出（不需 adb）**。基标：`RuntimeLog`（内存环形缓冲 CAP=2000 + 异步落盘 filesDir/runtime.log）。标记命名：`player:`(playbackState,来自 Listener)、`buffer:start/end`(显式缓冲，附 `spinner`=转圈可见 `seekAligned`=seek对齐，同转圈策略同源；顺带 `dec=`硬软解/解码器/fps/lost)、`bitrate:`(码率 READY 触发一次)、`coord:`(onDiagnostic drift/reseek)、`hb pos=…|rN:state硬软fps(src:帧率)`(2.5s 心跳，画解码墙时间线，替代无电脑时的 logcat)、`jank[@workspace/settings]`、`activity:configChange`。**无电脑时的采集**：READ_LOGS 普通应用拿不到，采集面 = 运行日志 **+ 自建应用内探针**（采样器/计数/计时），日志是默认通道而非唯一通道；解码墙靠 `hb`/`buffer` 的 fps 下降推断；性能/卡顿类问题优先自建探针取直接读数，别只用加日志行堆轮次。现有探针：`FrameJankSampler`（帧耗时分布/刷新率/慢帧归属）、`MainThreadSampler`（主线程栈采样热点）、`RecompositionProbe`（重组计数与布局耗时）。

## 构建与测试

```bash
# **日常真机开发 / 性能验证（默认用它）**：非 debuggable（= release 的 AOT 路径与 baseline profile）
#   + 不混淆（类名保留，MainThreadSampler 的 `hot` 行与栈追踪可用）
./gradlew assemblePerf -PtargetAbi=arm64-v8a --max-workers=2

# 仅在确实需要 debuggable 时才用（附加 JDWP 调试器 / `adb shell run-as` 读应用文件）；
#   debuggable=true，性能读数失真，不得据此判断卡顿
./gradlew assembleQuick -PtargetAbi=arm64-v8a --max-workers=2

# 交付分发（压缩 + 资源收缩，最终产物；R8 后类名被重命名，追不了栈）
./gradlew assembleRelease -PtargetAbi=arm64-v8a --max-workers=2

# 单元测试（JVM）
./gradlew testQuickUnitTest --max-workers=2

# 重组可跳过性报告（无需真机）：产出 app/build/compose_compiler/
# 看 app_quick-composables.txt：`restartable skippable` 后面列出的 unstable/unused 参数
./gradlew compileQuickKotlin --max-workers=2 --rerun-tasks

# 离线出图（无需真机）：控制面板/工具条等 Compose 组件渲染成 png，出图在 app/build/roborazzi/
# ⚠ 必须用 **debug** 变体：只有 debug 才带 ui-test-manifest 的 ComponentActivity；
#   用 testQuickUnitTest 会报「Unable to resolve activity for Intent … ComponentActivity」
./gradlew testDebugUnitTest --tests "*ControlPanelLayoutTest*" --max-workers=2 -Proborazzi.test.record=true
```

> **本机无设备时的离线视觉通道**：Roborazzi（Robolectric NATIVE 图形）能把 Compose 组件真渲染成 png（`app/src/testDebug/java/.../ControlPanelLayoutTest.kt`，含 390dp/320dp 两档）。改面板结构/字号/间距后先在这里出图用眼睛比，不必装包看真机。注意非 Compose 依赖要挡：面板测试用 `Proxy` 造了一个假 `Player`（只读 id/角色/元数据，不解码）。
>
> 其他离线通道：Compose 编译器报告（是否每拍重组）、`RecompositionProbe` 运行期计时、`testQuickUnitTest` 里的纯逻辑单测。

产物：`app/build/outputs/apk/perf/`（**日常开发默认**）、`.../quick/`（需 debuggable 时）、`.../release/`（分发），文件名均形如 `app-arm64-v8a-<变体>.apk`。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则构建全部 ABI + 通用包，仅用于最终分发。

**变体取舍（实测，2026-09-11）**：

| 变体 | `debuggable` | baseline.prof | R8 | 全量构建 | 增量（改 1 个 .kt） | 用途 |
|---|---|---|---|---|---|---|
| `perf` | **false** | 有 | 关 | 2m41s | 70s | **日常开发 + 性能验证 + 追栈** |
| `quick` | **true** | 无 | 关 | 2m40s | 31s | 仅需 debuggable 时 |
| `release` | false | 有 | 开 | 6m05s | 更久 | 分发 |

> `perf` 变体是 `initWith(release)` 后关 `isMinifyEnabled`/`isShrinkResources`，因此继承 release 的两项关键属性：**非 debuggable**（ART 走 AOT，而非 debuggable 包安装时就做 dexopt）与 **打包 baseline profile**（`assets/dexopt/baseline.prof`，ProfileInstaller 安装后预编译热点方法）——这两项就是 release 流畅的直接原因（已静态核对：`aapt2 dump xmltree` 看 `debuggable` 属性、`unzip -l` 看 `baseline.prof`）。`quick` 两者都没有，因此界面响应慢 2~4 倍。
>
> **`perf` 与 `quick` 的差异只有一句 `android:debuggable`（已逐个核对）**：代码里零处 `BuildConfig.DEBUG`、零处 `FLAG_DEBUGGABLE`/`isDebuggable`、`CrashReporter` 无构建类型门控，两个变体 manifest 的 diff 只有 `debuggable="true"` 一行；诊断能力（`frame`/`recomp`/`hb`/`coord`/`a11y`/`buffer:`/`hot`/崩溃报告/日志导出）在 perf 上全部可用。换用 perf 的代价只有三样，均不属本项目工作流（装包 → 用手机 → 应用内导出日志）：附加 JDWP 调试器、`adb shell run-as` 读应用文件、Android Studio profiler 挂载。

**交付前验证**：告知 APK 可下载前，必须 `--rerun-tasks` 强制全量重建，再验证产物真的包含新代码——Gradle 增量缓存可能跳过重编译产出旧包。

> ⚠ **不要用 APK 的 MD5 判断新旧**（2026-09-11 实测）：同一个源码连跑两次 `assemblePerf --rerun-tasks`，APK MD5 分别是 `822774bf…` 与 `7357e1d4…`，而**内部三个 dex 的 MD5 逐字节一致**——APK 的差异只来自打包时间戳与签名块。拿 APK MD5 对比只会永远报「变了」，等于没查。
>
> **可靠做法（按产物类型选）**：
> - 非混淆包（`perf` / `quick`）：`unzip -o -q <apk> "classes*.dex"` 后 `grep -la "<本轮新类或方法名>" classes*.dex`，或比对 dex 的 MD5；
> - `release`（R8 重命名，dex 里没有原名）：查 `app/build/outputs/mapping/release/mapping.txt` 里是否出现本轮新类/新方法名。
> - 应用侧还有一层保险：设置 → 关于 → 版本 / 日志头已带构建变体（如 `0.1.0 · perf`）。

⚠ **性能类结论一律以 `perf` 或 `release` 包为准**：`quick`（`initWith(debug)`）是可调试构建，ART 不做 AOT、不打 baseline profile、Compose 带源码信息，界面响应普遍慢 2~4 倍；用它的 `frame ui=` / `slow=` 判卡顿会得到完全失真的结论（本项目一度据此追了多轮，见「真机待验」）。要追热点栈就用 `perf`（类名未混淆）；`frame`/`recomp`/`hb`/`coord` 三个包都能用，`hot` 行只在 `quick`/`perf` 上有。

## 真机待验（2026-09-11）

> ⚠ **已结案：滑动卡顿的根因是「所有真机验证都在可调试构建上做」**。`quick` 变体是 `initWith(debug)`——debuggable 包下 ART 不做 AOT（只有 JIT）、Compose 带源码信息、无 R8，Compose 界面在这种包上普遍慢 2~4 倍；用户报的三个界面（设置页 / 控制面板 / 工具栏）换成 `assembleRelease` 与 `perf` 包后**均流畅**。
>
> **硬规则（日常开发与性能验收都用 `perf`）**：`./gradlew assemblePerf -PtargetAbi=arm64-v8a --max-workers=2`——非 debuggable，与 release 同一 AOT 路径与 baseline profile，且不混淆所以能追栈；与 `quick` 的差异只有 `debuggable` 一句（已逐个核对，见「构建与测试」）。要验最终产物才用 `release`。**不得再拿 quick/debug 包的 `frame ui=` 读数判断真实性能**：本轮为此烧掉多轮真机采集与探针开发，全部建立在「debug 本来就慢」这个从未被检验的前提上。
>
> ⚠ **首次安装 `perf`/`release` 的头几次启动会偏慢**：非 debuggable 包安装时做 dexopt、baseline profile 由 ProfileInstaller 在后台分批落地，装完跑过一两次、放几分钟再评价手感；不要拿「刚装完那几秒」判卡顿。
>
> 覆盖安装：所有变体 `applicationId` 相同、同为 debug 签名，直接装即可，会话与偏好不丢。
>
> ⚠ 日志别放 `app/build/outputs/apk/<变体>/`：`assemble* --rerun-tasks` 会清空该目录（已踩过，两份日志被构建删掉）。放 `/root/runtime-logs/`。

**`release` 包（R8）下的诊断能力差异（已核 `mapping.txt`）**；日常开发用 `perf` 无此限制：`frame` / `recomp`（标签是字符串字面量，含 `panelLayout`、`coords`）/ `hb` / `coord` / `buffer:` / `a11y:` 全部照常；**`hot` 行不输出**——`MainThreadSampler` 按类名前缀过滤（`com.example.videocompare`、`androidx.compose.ui.*`），而 release 里应用类与 Compose 内部类都被重命名（`MainThreadSampler -> C2.i`、`AndroidComposeView -> s0.t`、`NodeCoordinator -> r0.a0`）。**这一项正是 `perf` 变体的存在理由**：它非 debuggable（真实性能）且不混淆（栈可用），已验 `perf` dex 里 `MainThreadSampler` / `AndroidComposeView` 类名原样保留。

**已排除项（附证据，勿重开）**：

- 视频层 / 视频表面：从项目库开设置（无会话、无视频）**一样卡**。
- 探针自身（`MainThreadSampler` 每 10ms 挂起主线程）：关掉运行日志后**一样卡**。
- 控制面板 `LazyColumn` 惰性容器：改 `Column+verticalScroll` 后手感无变化（离线门禁实测重测次数 5→0，`a7a8068`）。改动本身有效，但不是主因。
- 每拍重组：设置页滚动段 `recomp` 行整段消失。
- 我方 `onGloballyPositioned`：`coords n=5 avg=0.1~0.3ms`/窗，量级可忽略。
- 无障碍语义机器：a11y 类帧只占滑动段 9~11%，而坐标链占 29~44%，差额无证据（已撤回）。

**仍成立的观察（优先级落底：只在真机再出现可感知卡顿时才动）**：滑动时主线程样本集中在「跨图层坐标查询」族（`updateMatrix`/`mapBounds`；静置 0.0%、滑动 29~44%），发起者未定；这批坐标链很可能本身就是 debug 构建的产物（JIT 下框架代码被反复采样），换 release 后未再复现卡顿。真要重开，先取 `hot` 三段链第二段（**需非混淆包**）。

**本项目已落地的性能改动（保留）**：

- 控制面板滚动容器：`LazyColumn` → `Column + verticalScroll`（离线门禁：滚动 5 次重测内容 5→0）。
- 页面根 `graphicsLayer` 条件化（返回预测关时不再常挂真图层）。
- 设置弹窗纳入位置轮询降频（`SettingsVisibility`），与控制面板同为 250ms。
- 项目库放开 5 条会话上限（同时让它能当「无视频滚动」基准页）。
- 出图核对：`./gradlew testDebugUnitTest --tests "*ControlPanelLayoutTest*" -Proborazzi.test.record=true` → `app/build/roborazzi/panel-top.png`（390dp）与 `panel-narrow.png`（320dp）。

**面板布局重的离线线索（已核字节码，未再验证；将来 release 下若仍觉面板滑动重再看）**：M3 1.3.1 的 `SegmentedButton` 同时用了三种昂贵手段——①`Modifier.width(IntrinsicSize.Min)`（内在测量，O(子树) 重复测量）；②`SegmentedButtonContentMeasurePolicy` 对每个子项做**两趟 measure**；③每个按钮带 `Animatable` + `createCompositionCoroutineScope`。控制面板有 4 个分段行、设置页 3 个。我方代码零处 `IntrinsicSize`（已 grep）。

## 环境注意事项（踩过的坑）

- **项目路径**：`/root/项目/video-compare`（2026-08-04 从 `video-compare-src/` 移出）。
- **内存与构建**：本机内存仅 1.9G，曾出现 `Gradle build daemon disappeared unexpectedly`（被 OOM 杀掉）。已处理：2G swap（`/swapfile`）+ `gradle.properties` 限制 Gradle daemon `-Xmx1024m`、Kotlin daemon `-Xmx768m`；构建始终加 `--max-workers=2`。内存充足的环境可调回 1536m，低内存机器务必保留。
- **不要把两个 `--rerun-tasks` 任务并进一次 Gradle 调用**（2026-09-11 实测）：`./gradlew testQuickUnitTest assemblePerf --rerun-tasks` 会在 `compilePerfKotlin` 阶段抛 `java.lang.OutOfMemoryError: Java heap space`（Kotlin daemon 768m 不够同时供两个变体编译），报错形态是「Compilation error. See log for more details」，需加 `2>&1 | grep -E "^e: "` 才看得到真实原因。**改为分两条命令跑即稳定通过**（各自 1m23s / 2m53s）。另：构建前若 `free -h` 显示可用内存 <300M，先 `./gradlew --stop` 再 `pkill -f KotlinCompileDaemon` 释放残留 daemon（本机实测残留曾占 962MB）。
- **构建输出重定向到文件后 grep，不要为读报错重跑构建**（2026-09-11 教训）：本机一次 `--rerun-tasks` 全量构建 **2m40s~3m15s**，同一轮里为换 grep 模式连跑 3 次同一个失败构建，白烧约 7.5 分钟。正确做法：`./gradlew ... > /tmp/build.log 2>&1` 跑一次，之后对文件反复 grep。**`--rerun-tasks` 只在交付/验证产物时用**；日常改代码用增量构建（约 70s），不要为了「看会不会崩」反复全量重建。
- **SDK 路径**：Android SDK 在 `/opt/android-sdk`（platform-36 + build-tools 35.0.0 + platform-tools），环境变量写在 `/etc/profile.d/android-env.sh`（`JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT`）。新终端需 `source /etc/profile.d/android-env.sh`。

## 开发约定

- **日常节奏**：装 `perf` 验手感与性能（非 debuggable、`hot` 行可用）→ 跑 `testQuickUnitTest` 验逻辑 → 改 UI 结构/字号/间距先跑 `testDebugUnitTest` 出图核对；`quick` 只在确需 debuggable 时才装。三者互不干扰，详见「构建与测试」。
- 播放连续性、缓冲提示、ROI 手势、主题切换、能力告警、多路渲染必须真机确认，不能仅凭构建成功宣称完成。

