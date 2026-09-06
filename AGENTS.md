# AGENTS.md

> 仓库内协作规格：架构约束、构建测试、环境与开发约定。产品语义的完整档案在 MindOS 知识库 `🚀 项目/产品/VideoCompare/`（`00-项目总览.md`、`10-项目进度.md`），改动前先对照。

## 项目定位

Android 端**多路视频同框同步观察**工具「**观澜**」（2026-09-04 命名，取「观水有术，必观其澜」；启动图标为「映月」adaptive icon，资源 `ic_launcher_bg/fg` + `mipmap-anydpi-v26`）：把参考（REF）、超分、补帧（CMP）等多路视频放在同一逻辑时间轴并排播放，用真实播放表现做主观画质与运动伪影判断。

**明确不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器分析、HTML/PDF 报告、自动异常判定。当前帧 PSNR/SSIM、差异图、热力图仅作暂停帧检查辅助能力；保存观察证据（复合 PNG）是主导出物。

## 技术栈

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3；统一由 `MaterialTheme(colorScheme, typography, shapes)` 提供颜色、排版和形状 token，手机/横屏通过 Material 3 自适应导航与窗口尺寸适配；媒体 overlay 允许自定义布局，但按钮、状态、文字和触控语义必须复用 M3 组件与主题 |
| 播放 | Media3 ExoPlayer，每路一个独立播放器，视频表面 `TextureView` + 可调画面比例（适配/填充/裁剪，`AspectRatioFrameLayout` 三档） |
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

> MD3 重构已全部实施收官（阶段 1-5、G1-G33、R1-R6）；原计划/决策/验收文档（`ui-prototype/MD3-*.md`、`md3-live.html`、`verify-md3.js`）已于 2026-09-05 全部归档删除，需要时从 git 历史找回。设计与实现以 Android Compose 为主，静态 HTML 只做行为镜像，禁止用静态稿反向决定 Android 架构。

- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题必须统一定义 `ColorScheme`、`Typography`、`Shapes`，页面和组件通过 `MaterialTheme` 读取 token，不在业务组件散落 raw hex、临时字号和无规则圆角。
- **页面关系**：项目库是应用入口；打开会话进入独立播放器；检查由播放器全局工具进入页面级检查功能。播放器不放项目/对比/检查底栏或侧栏，返回项目库使用小型 TopAppBar 返回按钮。
- **自适应播放器**：竖屏为 TopAppBar + 横向全局工具 + 2~4 路 16:9 单列；横屏隐藏 TopAppBar，视频使用稳定 2×2 主舞台，右侧放纵向全局工具。截图决定空间骨架，M3 决定组件、颜色、排版、形状和状态层级。
- **页面壳**：使用 `Scaffold` + 小型 `TopAppBar`。TopAppBar 只承载导航图标、一个标题和 1~2 个关键操作；禁止自绘品牌 Hero 顶栏、重复设置入口和两行操作栏。
- **组件优先**：优先使用稳定版 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`SingleChoiceSegmentedButtonRow`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。禁止为已有 M3 组件再造低配 CSS/Compose 仿制品。
- **播放器内容优先**：对比页打开后视频必须成为首屏主体。全局工具条（7 格）承载播放全部（实心键）、同步恢复、音量 popover、屏幕亮度、布局、检查、控制；屏幕方向、导出观察进对比页更多菜单（切换布局由工具条布局键承担，不进菜单）；解码、速度、步进（模式/步长）、循环进控制面板；前进/后退步进触发在单路控制层；性能进画面覆盖组。
- **分屏与同画布**：布局三态（分屏 split / 紧凑同屏 compact / 同画布 canvas）。竖屏分屏为单列 16:9 视频；紧凑同屏按可用高度均分每路、可一屏看全；横屏/展开窗口使用 2×2 稳定网格。同画布只显示复合画布和选中路轻量控制，不重复绘制四套完整进度条。
- **单路控制层**：控制层必须位于该路视频内部（含前进/后退步进、播放/暂停、进度 Slider、时间、每路静音与音量（长按喇叭弹该路音量滑杆）、更多，更多菜单含 添加标记/重新加载/画面比例（全局三档）/全屏播放）；进度条走全局 seek 时序（onSeekStart→Preview→Commit→End，点击无位移直接 seek，位移超阈值显示预览图）；播放中自动隐藏，暂停、点击、拖动或选中后出现，隐藏用淡入淡出过渡。性能遥测置于视频顶部（角色徽章下方），不得遮挡底部进度和控制控件；状态优先级为 `ERROR > BUFFERING > SELECTED > READY`。
- **右上角按钮语义**：每路视频右上角文件夹 `IconButton` 只表示“更换该路视频资源”，不得与 retry/刷新混用。点击后打开 `ActivityResultContracts.OpenDocument`（`video/*`），保留该路角色和 offset，替换 URI/metadata/thumbnail 并重建该路播放器，不改变参考路和逻辑时间轴。`retry` 只用于 DEGRADED/ERROR 的解码恢复。
- **检查页职责**：由播放器全局工具进入，提供冻结位置、参考/目标帧、对照/闪烁/叠加/擦除/热力图、分析目标、ROI、当前帧 PSNR/SSIM、标记和证据导出。控制面板不得重复承载完整检查页功能。
- **页面顶栏操作矩阵**：项目库顶栏 = 标题「项目库」+ 设置（应用标记已删，2026-09-04）；对比页顶栏 = 返回项目库 + **当前会话名**（非泛化「四路播放器」）+ 设置（无更多，屏幕方向已迁工具条）；检查页顶栏 = 返回播放器 + 标题「检查当前帧」+ 仅更多（无设置）。MoreVert 菜单：项目库与对比页不渲染，检查页含保存参考帧/保存差异图/重新选择视频。亮度与屏幕方向是播放器运行时工具，不进顶栏常驻。
- **设置与控制**：手机控制面板使用底部 Dialog（2026-09-04 拍板，弃 ModalBottomSheet：其展开锚点不受内容限高控制；Dialog 底部容器高度上限 = 可用屏高-顶栏-工具条，顶部不超工具栏）；设置使用标准 Dialog 或完整设置页。设置至少覆盖解码方式（播放）、明暗模式与配色方案（外观）、诊断报告（诊断）、版本与开源许可（关于）；亮度与屏幕方向是播放器运行时工具，不作为启动偏好重复出现；屏幕方向三选项（跟随设备/竖屏/横屏）在设置页持久化，工具条方向键为临时直切（不写偏好）；旋转不重建 Activity（configChanges），播放器/进度/标记/循环等状态跨旋转保留
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。禁止整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标和仅凭颜色表达状态。
- **排版与形状**：使用 M3 类型角色（`titleLarge/Medium/Small`、`bodyLarge/Medium/Small`、`labelLarge/Medium/Small`）；正文不得降到 8~10sp。**字号禁止硬编码 sp**（2026-09-04 拍板：按设置页字阶统一全项目）——统一走 `MaterialTheme.typography` 角色，映射基准：11sp→labelSmall、12sp→bodySmall、13/14sp→bodyMedium、15/16sp→titleMedium、22sp→titleLarge、10sp 微标签升 labelSmall；需要差异时用 `style.copy(fontWeight/fontFamily/color)` 覆盖，检查页冻结时间大数值（18sp）允许 copy 覆盖。统一形状比例：small 8dp、medium 12dp、large 16dp、extraLarge 24dp；图标按钮保持 Material 最小触控目标。
- **版本边界**：项目当前 Compose BOM 为 `2024.12.01`；使用该版本稳定提供的 Material 3 API。未经依赖升级确认，不直接采用最新 M3 Expressive 实验 API。
- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 手机截图、横屏截图及文本/控件溢出检查；播放连续性、多路渲染、控制层自动隐藏、资源替换、ROI、主题和屏幕方向必须真机确认。



## 架构约束（改代码前必读）

- **逻辑时间轴**：以参考路为锚点，`logicalPosition = ref 位置`；各路目标位置 = `logical + offset`。
- **seek 语义**：seek 期间所有路先 `pause()` 定位到同一目标，全部就绪后统一 `play()` 起步。禁止"先就绪先播、后面追移动时间轴"。
  - `ENDED` 的路也必须参与 seek（`seekTo` 会离开 ENDED）：短视频播完后再 seek 必须能恢复。
  - seek 对齐期（`hasPendingSeek || seekResumePending`）禁止单路 `playSource` 抢跑——先就绪的路去追移动中的逻辑位置会反复 seek → 无限转圈。
  - `isSeeking` 包含对齐期，缓冲转圈只在真实播放缓冲时显示，seek 中不显示。
- **漂移纠偏**：<20ms 忽略；20~250ms 用速度 0.97/1.03 微调（渐进漂移不触发缓冲）；>250ms 才 reseek（每路 2 秒节流防 chase，目标 = 逻辑位置本身，不做前瞻）；定位期间暂停逻辑时间回写与自动纠偏。
- **降级不锁场**：某路持续缓冲或解码失败可标记为 degraded，从"必须就绪集合"剔除，不阻塞其余路播放/seek/漂移；**参考路永不降级**。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。
- **预检**：4K/HDR/DV 走保守加载、低缓冲、不自动重定位；未知 metadata 交给 Media3 尝试，不臆断高风险。
- **解码方式**：设置可切换硬解/纯软解，`DecoderMode` 持久化 `decoder_mode`；Media3 1.10.x 无 `MediaCodecVideoDecoderFactory`，软硬解通过 `DefaultRenderersFactory.setMediaCodecSelector` 控制（软解 selector 过滤 `softwareOnly`）；切换需重建播放器，工作区顶部也可直接切（保留观察状态，等全部 READY 后 seek 回原位置）；软解模式不提示硬件解码器数量，改为 CPU 提示。
- **seek 后防来回抽动**：显式 seek 后 2 秒内 `correctDrift` 不做 reseek（速度微调平滑追上，`lastExplicitSeekAtMs` 节流）；`playAt`/`playSource` 追位置阈值 250ms（纠偏阈值内直接播不 seek）；seek 提交后 1.5s 内位置循环不回写逻辑位置（参考路收敛中，避免进度条跳到目标又被拉回）。
- **seek 预览**：预览图只在拖动进度条时出现（位移超阈值才算拖动）；点击（无移动）不显示预览直接 seek；拖动中缓存命中秒出帧，未命中先占位、提取完成替换，手势结束立即清空。

## 缓冲与性能（真机多路 720p 调优后沉淀）

| 配置 | 值 | 依据 / 原因 |
|------|-----|-------------|
| LoadControl `minBuffer=maxBuffer` | 10s | 官方 issue #4014 + Akamai：min≠max 是 bursty 行为（装满→耗尽→重装），min=max 的 drip-style 显著减少 rebuffer |
| LoadControl `maxBuffer` | ≥ 10s | 官方 issue #4014：maxBuffer 太小放不下一个完整 GOP（720p 常见 2~4s）会无限停滞 |
| LoadControl `bufferForPlayback` | 1s | seek 后快速 READY，配合"统一恢复"提速 |
| LoadControl `bufferForPlaybackAfterRebuffer` | 5s | 重缓冲后多缓冲点再播，避免反复 |
| LoadControl `targetBufferBytes` | 16MB/路 | 多路内存给足（依赖 largeHeap） |
| `ProgressiveMediaSource` 加载检查间隔 | 32KB | 默认 1MB 在并发加载时反应迟钝，官方建议降到 KB 级 |
| 音频渲染 | 默认全音频（每路启音轨）+ 每路独立音量：`player.volume = 主音量 × 该路音量`（长按单路喇叭设） | **真机风险**：多路 AudioTrack 写回压会阻塞播放器 → 缓冲；G17 备好回退预案「仅参考路出声」 |
| `largeHeap` | 开启 | 4 路解码 + 缓冲默认堆吃紧，GC 频繁 → 卡顿 |
| UI 遥测刷新 | 500ms | 位置循环每 100ms 写 mutableStateMap 会强制 Compose 重组拖慢 UI 线程 → 渲染延迟 → 缓冲；同步核心逻辑不依赖该频率 |
| 解码方式遥测 | `onVideoDecoderInitialized` + `DecoderInfo` | 显示每路硬解/软解，排查软解瓶颈 |

## 性能纵深（暂缓，待真机触发后评估，YAGNI）

> 判断为「暂不做」，但需留下触发条件以免真机测出卡顿时重头分析。

| 项 | 当前状态 | 为什么暂缓 | 触发条件（再上） |
|----|----------|-----------|-----------------|
| libyuv（PSNR/SSIM SIMD） | 已做无依赖 Kotlin 整数化（Y 通道 + 就地算 luma），数值不变 | 需 NDK/CMake；本机内存 1.9G，装/编译整套工具链有 OOM 风险（Gradle daemon 曾被杀） | 真机 4K 暂停帧检查实测顿（单次 >80ms），且 Kotlin 优化已加不进 |
| FrameMetrics（UI Janky） | 未接 | 需接渲染层；产品以解码 fps 为主指标 | 真机多路播放实测掉帧但解码 fps 正常（解码 fps 不含 UI 渲染卡顿） |

## 实现细节账本（2026-09-06 自记忆库归并）

> 主节之下的实现契约，改代码前对照；来源为记忆库审计归并，此处为唯一真源。

### 播放与同步

- seek 时序固定 `onSeekStart → onSeekPreview → onSeekCommit → onSeekEnd`，页面重组不得重复提交 seek。
- `PlaybackCoordinator.pause()` 会清空 inFlightSeek/queuedSeek——seek 后立即 pause 会丢 seek；检查页抽帧路径已无多余 pause。
- playSource 重入节流（<2s）用专用时间戳，不能读全局 seekTo 记录（会误伤未就绪路就绪后的合法补 seek）。
- 同步档拖任意路（含 REF）进度条 = 全局 seekTo；异步档单路走 seekSource 并标 detached，任何路（含 REF）都可独立定位。
- detached 路保持独立媒体位置但接受全局播放/暂停；全局 seek 与 A-B 循环只作用于同步集合；同步恢复清除 detached 并重对齐。
- 单路速度按每路 basePlaybackSpeed 纠偏（同步档调任何路速度=全局速度，异步档仅本路）；单路速度不跨会话持久化（恢复忽略 sourceSpeeds，codec 字段兼容保留）。
- A-B 循环（UI 名「视频循环」）：手动激活/退出、激活态不持久化；多组列表持久化、行内互斥激活；循环回跳不拉异步路。偏移微调 ±10ms/次。
- 参考路永不降级（必需集合）；某路失败仍按必需集合移除该路。REF 降级默认：前两路→超分，第三/四路→补帧。

### 检查页与证据

- 冻结链：进入记 `inspectionPositionMs` 并暂停全部播放器，返回自动恢复进页前播放；页内移动标记/定位更新冻结位置并清空旧指标，不得静默沿用。
- 实时闪烁仅 2 路会话支持（非 2 路禁用选项并显示原因）；闪烁频率统一毫秒（预设 250/500/1000），检查页不得硬编码默认 500L。
- 观察证据（标记 + 复合 PNG）是检查页唯一出口，控制面板不承载；破坏性删除用可撤销 Snackbar，不用确认弹窗。
- 会话源用 URI 引用不复制；恢复前全量可访问性检查，任一不可达整体拒绝恢复；分享导入的 URI 权限须持久化，否则重启无法恢复。

### UI 组件规格

- 工具条三段式：左固定「播放全部」、右固定「切换布局」，中间滑动区顺序 = 同步/异步 → 同步恢复 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查；「检查」是检查页唯一入口。
- 音量/亮度 popover：320dp（coerceAtMost maxWidth-16），锚定对应工具条按钮（竖屏水平居中、横屏贴列左缘），surfaceContainerLowest(alpha 0.88)；单路音量条嵌对应 tile 底部控制层上方。三条音量 bar 共享规格：圆角 12dp、高 40dp、左右 padding 12dp、间距 10dp、图标 20dp、数值区 42dp。
- 面板内触发的操作反馈用面板内嵌状态行 panelMessage（顶层 Snackbar 会被浮层/Sheet 遮挡），3.5s 自动清除且撤销暂存随之作废；Snackbar 保留给导入/导出等非面板场景。跨屏瞬时反馈走 MainActivity 顶层 TopLevelSnackbarHost（window-level Popup，能盖过 Dialog/BottomSheet 窗口）；Snackbar 滑动关闭超阈值触发且保留撤销动作。
- 播放页视频控件默认隐藏（controlsVisible 初始 false），换源按钮同受显隐控制；Popup 锚定 horizontalScroll 内子元素会错乱——弹层必须提升为窗口级定位。
- 检查页移动端画面容器固定 16:9；指标初始为空，点击「分析当前帧」后才显示，禁止预填演示数据。
- 图标语义：同步分区 Sync、画面覆盖 Visibility、同步/异步状态 CallMerge/CallSplit（用户禁止用文字表达该状态）；操作反馈形态按语义择优（图标/文字/混合/着色），不强制图形化。
- 播放速度档位：控制面板「播放与显示 → 速度」3 档（0.5x/1x/2x）；单路 ⋯ 菜单 4 档（0.5x/1x/1.5x/2x），选择即时生效。
- tile 键盘闭环：Tab 聚焦、hover 显示控制层、空格操作当前路、Escape 关闭菜单。
- 性能条：漂移当前值是唯一对外同步质量数字（peakDrift 已删不再展示）；注意态仅变橙不叠文字；detached 路漂移胶囊值恒为 '--'，「独立」文字只在视频徽章一处。
- 设置弹窗 520dp 宽上限、88dvh 滚动高度上限；UI 验证除 320/390dp 外必须含 125%/150%/200% 字体缩放模拟。

### 数据与构建验证

- 组件映射：分屏 SplitComparisonSurface / 紧凑同屏 CompactComparisonSurface / 同画布 CroppedComparisonSurface，三者共用 SharedComparisonSurface；项目库与对比页设置弹窗共用 SettingsDialogContent。
- REF 唯一性由角色变更、导入确认与会话恢复三处共同维护（恰好一个 REF）；选择新 REF 自动降级旧参考路，角色点击同步更新 sourceRoles 与 referenceSource。
- 会话 codec 追加式演进：新字段追加末尾，旧会话缺字段按默认读；detached 当前位置不跨应用持久化，但 Activity/播放器重建期间保留。
- 步长预设 40ms/200ms/1s；FPS 模式按参考路实际帧率算单帧时长，s 模式以秒展示、毫秒执行。
- 缩略图：VideoThumbnailReader 最大宽 512 无缓存，HomeScreen 持 LruCache(64) 键 uri。
- 保守播放判定按单帧像素量（3168×1440 这类横竖均低于 3840/2160 的 4K 级必须命中）。
- **真机解码墙（实测）**：3168×1440@30（15.2Mbps）与 1440×3168@60 的 HEVC 多路解码 fps 仅 2.3/1.1 且掉帧 0——多路卡顿源于解码器产不动帧，不是 LoadControl/缓冲配置问题，别往缓冲调参方向修。
- dex 内中文字符串是 Modified UTF-8，`strings` 默认抓不到；核对进包结果用 grep 直接匹配 UTF-8 字节。
- 播放器重建/换源/分析等异步操作必须核对请求代际及 URI、目标、位置等关键状态，防旧结果覆盖当前状态，异常路径完成收尾。

## 构建与测试

```bash
# 日常真机迭代（arm64 快速包，跳过 R8）
./gradlew assembleQuick -PtargetAbi=arm64-v8a --max-workers=2

# 交付分发（压缩 + 资源收缩）
./gradlew assembleRelease -PtargetAbi=arm64-v8a --max-workers=2

# 单元测试（JVM，约 155 项）
./gradlew testQuickUnitTest --max-workers=2
```

产物：`app/build/outputs/apk/quick/app-arm64-v8a-quick.apk`（调试）、`.../release/app-arm64-v8a-release.apk`（分发）。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则构建全部 ABI + 通用包，仅用于最终分发。

## 环境注意事项（踩过的坑）

- **项目路径**：`/root/项目/video-compare`（2026-08-04 从 `video-compare-src/` 移出）。
- **低内存 OOM**：本机内存仅 1.9G，曾出现 `Gradle build daemon disappeared unexpectedly`（daemon 被系统 OOM 杀掉）。已处理：启用 2G swap（`/swapfile`）+ `gradle.properties` 限制 Gradle daemon `-Xmx1024m`、Kotlin daemon `-Xmx768m`。新环境若内存充足可调回 1536m，但低内存机器务必保留限制并加 swap。
- **SDK 路径**：Android SDK 在 `/opt/android-sdk`（platform-35 + build-tools 34.0.0 + platform-tools），环境变量写在 `/etc/profile.d/android-env.sh`（`JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT`）。新终端需 `source /etc/profile.d/android-env.sh`。
- **构建内存**：始终加 `--max-workers=2`，避免并发任务叠加吃爆内存。

## 开发约定

- 根因修复优先，不接受表面补丁；同一问题 2 次修复失败后停止打补丁，重新分析根因。
- 单元测试覆盖关键路径/边界/错误路径，改动同步补测试。
- 播放连续性、缓冲提示、ROI 手势、主题切换、能力告警、多路渲染必须真机确认，不能仅凭构建成功宣称完成。
- 提交信息格式：`<type>(scope): <中文摘要>`，如 `fix(playback): seek 对齐后再统一播放`。

## 会话交接（2026-08-28）：MD3-live 重建完成（R1-R6 + G19）

**状态**：Android 侧按 `md3-live.html`（全内联无外部依赖版，97KB）重构，删掉旧 TransportBar 底座，能力全部归位到单路 tile / 控制面板 / 工具条。R1（工具条）/ R2（单路控制层）/ R3（删 TransportBar）/ R4（控制面板三组）/ R5（设置弹窗四组）/ R6（页面校准 + REF/换源/持久化 P0）+ G19（同画布选中路轻控）已完成。相关提交：`0b1c600`（R1-R6+G19 主代码）、`d2877f7`（文档引用）、`e3b42d4`（设置 Dialog + swatch 收口）、`e29ab16`（性能纵深补记）。JVM 门禁（compile + 单测）全绿。

**基准**：静态原型基准已退役（`ui-prototype/` 目录 2026-09-05 清零）。MD3-live 重建收官后原型与实现已分歧（工具条 8 格等新基准以本文件记录为准），静态稿不再作为验收依据；历史原型/脚本/文档全部在 git 历史可查。

**架构变更（相对 v4.2）**：
- 删底部 `TransportBar`；播放/进度/时间/静音/标记、seek 时序（onSeekStart→Preview→Commit→End）全部归位单路 tile 控制层（播放中自动隐藏 + 淡入淡出）。
- 全局工具条 8 格（2026-09-04 新基准）：三段式 左固定播放全部（实心键）/ 中间滑动区（同步异步作用域开关、同步恢复、音量 popover、屏幕亮度、屏幕方向、检查、控制）/ 右固定切换布局。横屏右置纵向、竖屏顶部横向，中间区均可滑动。md3-live.html 基准未同步，以本条为准。
- **同步/异步作用域（2026-09-04 拍板）**：工具条开关全局切换、不持久化（重进默认同步）。同步档：拖任何路进度条=全局 seek、步进=全局步进、调任何路速度=全局速度（推翻 T-03「步进永远单路」）。异步档：操作哪路哪路 detach（进度条/步进/速度仅本路，纠偏不拉），徽章常显「·独立」，tile 菜单「回到同步」单路拉回，循环回跳不拉异步路。每路独立速度不跨会话保留（恢复会话忽略旧 sourceSpeeds 字段，防速度漂移风暴）。单路操作不再隐式转异步——状态只由开关决定。
- **A-B 循环（2026-09-04 拍板）**：多组预设列表（codec 30，旧单组区间迁移为首项）；设起点/终点→添加入列表，行内「循环/停止」互斥激活；激活态不持久化，重进默认不循环；「清除」清全部预设并退出。
- 控制面板三组：同步（参考路[只读，逻辑时间轴锚点]/偏移[◀][▶微调+自定义]/循环[起点/终点/清除]/同步恢复）/ 播放与显示（布局/播放方式[同步播放/闪烁]/闪烁频率/速度/步进模式/步长[含自定义]）/ 画面覆盖（视频标识/性能覆盖/缓冲统计）。
- 设置弹窗四组：播放（解码）/ 外观（明暗 + 7 配色）/ 诊断（导出崩溃报告）/ 关于（版本 + 开源许可）。
- 布局三态：分屏 / 紧凑同屏（一屏看全）/ 同画布（选中路轻控）。
- 画面比例三档（适配/填充/裁剪）；单路更多菜单 = 添加标记/重新加载/画面比例/全屏播放。
- 单路播放语义 B（逐路对齐逻辑时间轴再播，不毁同步）；速度/画面比例全局；默认全音频 + 每路独立音量（长按喇叭设单路音量） + G17 回退预案。

**保留物**：`ui-prototype/` 已清零；`/tmp/rollback-backup/`、`/tmp/phase1-backup/` 为临时目录，可能被清理，需要时从 git 恢复。

**已知实现偏差（已收口）**：
- 设置弹窗已按 md3-live 基准改居中 `Dialog`（`e3b42d4`）。
- 配色 swatch 已改从 `Theme.kt` 的 `AppPalette.swatchColor()` 读取（`e3b42d4`），不再硬编码。

**2026-09-02：按基准复现 UI 收口（db31d1b）**
- **复现口径（用户拍板）**：结构/布局/组件/状态与 `md3-live.html` 基准一致；**字号/字重/字体沿用 Android 原设计**，不参考基准 Typography。
- 本轮复现：单路控制层时间改「当前/总长」（`00:20/00:32`）；音量 popover 静音时滑杆 `disabled` + 显示「静音」。
- **拍板保留现状（不拆）**：单路 tile 视频头仍为单个可点徽章（●角色·参数），不拆成 badge+state-label；状态标签沿用性能态（`PerformanceStrip` 正常/注意/缓冲/错误），不改为播放态 READY/BUFFERING/DEGRADED/ENDED/ERROR（O4/O8）。
- 有意偏离（用户之前拍板，不因复现推翻）：单路控制层 ⏮⏭ 步进按钮、单路更多菜单「添加标记」、单路「播放速度」删除（速度全局）、检查页真实 surface（非静态 frame-pair）、分析目标真实切换（非 mock）。
- **提交纪律**：不要用 `git add -A`——会误把 `ui-prototype/` 未跟踪原型资产带进提交；只 `git add` 具体文件（本次曾误带，已修正）。

**设计规范对照结论（颜色/圆角 token，`9ce9bbf`）**：
- M3 主题 token 已对齐基准：7 配色（`Theme.kt` `AppPalette` 紫/蓝/绿/橙/玫/靛/青绿）、圆角（`AppShapes` 8/12/16/24）、字号（`Type.kt`，按用户拍板不参考基准）。
- 新增 `ui/theme/MediaTokens.kt`：集中画在视频像素上的覆盖层色（性能状态、角色标记点、媒体遮罩、视频上文本、ROI 边界、差异图伪彩），替换 22 处散落 hardcode。**保留 Android 高对比值，不照搬 md3-live 浅背景的 `--status-*`/`--media-*` 值**（压在视频深底上，场景不同）。HomeScreen 缩略图装饰渐变不属此列、保留原样。

**下一步**：真机验收按本文件「开发约定」总纲逐项确认（原 D1-D31 清单见 git 历史），历轮重点：全音频回退、全屏 surface、方向切换状态保留。本机无 Android 设备，需设备注入后逐项确认。

## 会话交接（2026-09-03）：审计账本 P0/P1 状态正确性修复完成

md3-live 全量复现审计（原 `ui-prototype/MD3-LIVE-FULL-REPRODUCTION-AUDIT.md`，10 轮审计整理成的统一账本，2026-09-05 已随闭环清理删除）实施收官：A-01～A-32 全部 `RESOLVED`。提交 `c14cdb1`（P0+P1 状态与证据链）与 `e99f0e4`（A-32 时长/规格未知态）。

- **P0 状态链**：ROI 三态（关编辑/双击不再删 ROI）+ 即时保存；角色变更统一归一化为恰好一个 REF；参考路错误不再进 degraded；detached 路守卫覆盖 playSource/playSourceAt/correctDrift/全局 seek，暂停态单路 seek 保持暂停；检查页统一用 `inspectionPositionMs`；暂停帧提取 finally 收尾；复合 PNG 差异图+ROI 高度修正；PNG 写入失败删除残留 MediaStore 记录。
- **会话恢复链**：恢复期间 `isRestoringSession` 禁止中途 `saveSession()`（防默认状态覆盖磁盘）；进程死亡恢复 `persistSession=false`；`onDestroy` 取消 `mediaLoadJob`；`restorePositionJob` 取消退路旧位置写入新播放器。
- **重建恢复**：解码切换/换源共用 `restorePerSourcePlaybackState`（每路偏移/速度/音量/静音 + detached 标记与位置，位置等全部 READY 后恢复）。
- **持久化扩展**：session 新增 `sourceSpeeds`/`videoOverlayEnabled`（codec 27→29，旧会话回退全局速度/默认开）。
- **导入与错误路径**：分享导入补持久权限尝试与不可持久化提示、截断反馈；元数据读取失败状态提示；错误重试改走 `reloadSource` 统一恢复链（清错误态/降级集合）；blocked 层「关闭」改真实「更换视频」。
- **A-32 收敛**：四态简化为两条显示规则——tile 总时长 ≤0 显示 `--:--`（`formatDuration`），规格空显示「未知规格」/「媒体信息未知」（0×0 不直出）。
- **单路步进语义（T-03 拍板）**：视频中央前进/后退按钮改为单路步进 `stepSource`（走 `seekSource`，继承 detached/暂停保持语义，复用全局步进模式/步长），不再步进全局时间轴；`PerVideoControls.onStep` 签名为 `(String, Long)`，CompareScreen 顶层旧 `onStep` 死参数已删。
- **遗留（已定夺）**：旧 `ui-prototype/index.html`（v4.2 原型被清空约 760 行的那份）已于 2026-09-05 经用户确认删除，挂账销案。

**注意**：pi-web 的 magic-context 打 tag 补丁在 `node_modules` 的 `dist/index.js`，`pi update`/重装会覆盖，需按记忆 #130 重打。

## 静态原型现状（2026-08-25，截图布局重构）

> 范围：本节描述的是**旧基线 `md3-preview.html`**（含 `md3-prototype.css`/`md3-prototype.js`，已于 2026-09-05 删除）的静态验收细节，仅作历史参照。新基准已切换为**全内联单文件 `md3-live.html`**（无外部 css/js，已验证），Android 主题以 `Theme.kt` 的 7 套 palette（紫 #6750a4 主调）为准；两套原型的差异以 `MD3-LIVE-REBUILD-PLAN.md` / `MD3-LIVE-EXECUTION-ORDER.md` 决策为准。

> 最新决策：上一版“三页面 + NavigationBar/Rail + 状态卡”的播放器布局作废。截图决定播放器的空间骨架，Google 官方 Material 3 文档决定视觉、组件、状态和可访问性；禁止只在旧布局上换颜色、圆角或按钮。

**页面关系**：`项目库 -> 独立播放器 -> 页面级检查`。播放器不渲染 NavigationBar、NavigationRail 或 PlayerStatusBar；检查从播放器全局工具进入，返回后恢复播放器上下文。

**播放器结构**：
- 竖屏：小型 TopAppBar（返回、标题、设置、更多）-> 横向全局工具 -> 2~4 路 16:9 视频单列。
- 横屏：TopAppBar 隐藏 -> 2×2 视频主舞台 -> 右侧纵向全局工具；无侧栏、底栏或状态卡。
- 单路：右上文件夹只负责换源；暂停/交互时显示视频内单排 transport，播放中自动隐藏；320dp 下全屏/更多按钮浮到 tile 右下，保证其余控制 48dp。

**MD3 映射**：TopAppBar 只承载返回、标题和 1~2 个关键操作；全局工具使用 IconButton / FilledIconButton / FilledTonalIconButton / tertiaryContainer 强调；音量和亮度使用 Slider；互斥选项使用 SegmentedButton；复杂控制使用 ModalBottomSheet；颜色、排版、形状只读取主题角色。依据 Android 官方 `app-bars`、`icon-button`、`bottom-sheets`、`slider`、`designsystems/material3` 文档。

**已覆盖的验收状态**：六种播放态（playing/paused/buffering/degraded/ended/error）、分屏/紧凑/同画布、2~4 路、控制面板三组（同步、播放与显示、画面覆盖）、设置、导入确认、音量与静音、亮度、方向、顶栏与单路菜单、深色主题、播放中单路控件自动隐藏。

**URL 状态参数**：`page` `preview` `mode` `routes` `state` `selected` `panel` `analysis` `mute` `theme`。

**主题**：md3-live.html 内联的 `--md-*` token 与 Android `Theme.kt` 的 7 套 palette（ColorScheme/Typography/Shapes）逐值镜像；`--media-*` / `--status-*` 不随主题翻转（压在真实视频像素上），JS 把 `system` 解析成实际 light/dark 后写 `data-theme`。md3-live 为单文件、无独立 css（`md3-prototype.css` 属旧基线）。

**验证脚本（已退役）**：原 `ui-prototype/verify-md3.js`（Playwright，45 用例）随原型基准一并归档。检查项：JS 错误、横向溢出、文本裁切、触控目标 <48dp、字号 <11px、覆盖层叠字、同画布轻控越格；播放器出现旧导航/状态卡直接失败；横屏 TopAppBar 未隐藏或工具栏未置右纵向直接失败。

```bash
# 预览服务（后台）
cd ui-prototype && nohup python3 -m http.server 4173 --bind 127.0.0.1 >/tmp/s.log 2>&1 &

# 跑验收：自动找真正装了 playwright 的 _npx 缓存目录
# （直接 head -1 会抽到没装 playwright 的缓存，必须按目录存在筛）
cd /root/项目/video-compare
for d in /root/.npm/_npx/*/node_modules; do [ -d "$d/playwright" ] && PW=$d && break; done
NODE_PATH=$PW node ui-prototype/verify-md3.js
```

截图输出到 `/tmp/proto-shots/`，明细报告在 `/tmp/proto-report.json`；可用 `MD3_BASE` / `MD3_OUT` 覆盖地址和输出目录。

**沉淀的两条经验**：
- 数字检查抓不到「叠字」——绝对定位的覆盖层互相压时既不溢出也不裁切，必须单独算矩形交集。降级提示压住状态标签、同画布轻控压住相邻区徽章，都是靠这条抓出来的。
- 改 `md3-prototype.js` 用短锚点或按行号 splice。该文件是超长单行模板串，长 `oldText` 匹配不可靠，曾因此把文件改坏（残留旧函数尾巴）。

**下一步**：静态原型（`md3-live.html`）为唯一验收基准。Android 迁移 R1-R6 + G19 已完成并提交（`0b1c600`），转入真机验收（见 `MD3-LIVE-DEVICE-ACCEPTANCE.md`）。原型资产保持未跟踪。

## 会话交接（2026-09-05）：旋转黑屏战役收官 + 构建链升级 + 面板浮层化 + edge-to-edge 三层坑

**旋转黑屏（贯穿多轮的真机问题）定案**：
- **结论**：media3 1.5.1 在 Android 14+ 设备上，PlayerView(SurfaceView) 旋转后表面静默断开（playerState=3 正常、videoSize 正常、帧无处输出）。升级 **media3 1.10.1** 后官方修复接管（Android 14+ PlayerView 内部启用 `setSurfaceLifecycle(FOLLOWS_ATTACHMENT)`），旋转不再黑屏、无需重建。
- **重绑是毒药（勿再尝试）**：`clearVideoSurfaceView→setVideoSurfaceView` 的 detach-attach 会让该设备 codec 直接炸（250ms 后 `ERROR_CODE_UNSPECIFIED`）；TextureView 直绑因 `videoSurfaceView as? TextureView` 恒 null 从未执行过。旋转重建兜底（applyDecoderMode 复用链）也已删除——升级后重建是纯代价。
- **取证手段**：`diagnostics/RuntimeLog` 环形缓冲（400 条，设置页手动开关+导出，导出成功自动停止记录）记录旋转/播放器状态机/表面生命周期，黑屏类问题先导日志再动手，禁止盲修。
- 相关提交：`d7d9fae`/`1351e4d`（升级链）、`fd57fc4`（删重建）、`0bf428d`（RuntimeLog）。

**控制面板宿主=主窗口浮层（非 Dialog，全方向统一）**：
- Dialog 自带 dim（背景变暗）、独立窗口坐标系（与工具条对不齐）、点击外关闭需自绘——三分支（MOBILE/SHORT_LANDSCAPE/DESKTOP）全部并入 CompareScreen 主布局尾部浮层：scrim（无背景色、只接收点击关闭、让开工具条带）+ AnimatedVisibility 滑入滑出。
- **Compose 陷阱（编译通过但运行失效）**：`Modifier.align()` 写在被 AnimatedVisibility 包住的 Surface 上时，隐式接收者让编译通过、实际脱离 Box 布局——面板从 (0,0) 排（竖屏全屏盖状态栏、横屏落左上）。align 必须放 AnimatedVisibility 自身。
- 竖屏几何：顶部=工具条实测底边（`onGloballyPositioned` 锚定，弃常量——挖孔/状态栏高度设备差异免疫），高度封顶 66% 屏（内容多时视频上半常驻），面板延伸到屏底、内容底 padding=导航栏+2dp。
- 横屏（SHORT_LANDSCAPE）几何：右缘=end 60（工具条列 48+页边距 12，同树同语义贴合）+挖孔 displayCutout，四角 16dp 圆角（凹陷压住视频，24 会露角）。
- 相关提交：`7ee730a`/`35e94a3`/`afbb393`/`72f5b16`/`db81028`/`00d5157`/`e8e591c`。

**edge-to-edge 手势条区横带三层坑（浅色白带/深色亮带）**：
1. `enableEdgeToEdge` 导航栏样式 auto——浅色主题垫白色 scrim → 显式 `SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)`；
2. `window.isNavigationBarContrastEnforced` 默认 true——手势模式系统自动垫对比层 → 关闭；
3. 页面 Scaffold 背景色从面板下方露出——面板延伸到屏底（内容 padding 让位手势条）解决。
排查顺序：先看带子是否随主题翻转（=系统层）、再看是否为页面背景色（=布局层）。

**环境变更**：build-tools 34→35.0.0、platform-35→36（media3 1.10.1 要求 compileSdk 36）。SDK 经 `sdkmanager` 安装于 `/opt/android-sdk`。

**真机待验**：旋转不黑屏且无转圈（media3 官方修复生效的直接证据）；横屏面板右缘贴工具条列、右下角不露视频丝；竖屏面板顶贴工具条、66% 封顶、滑到底仅剩手势条本身；浅色/深色模式手势条区无突兀色带。
