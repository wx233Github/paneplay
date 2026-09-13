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
| 构建 | AGP 8.9.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01 / Gradle 8.11.1 / JDK 17 / compileSdk 36 / targetSdk 35 / minSdk 29 |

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
- **组件优先**：优先使用稳定版 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。禁止为已有 M3 组件再造低配 CSS/Compose 仿制品。
- **视频表面手势（2026-09-13）**：开关集合在 `playback/GestureSettings.kt`（全局偏好，与解码方式同库，**不进会话存档**），设置页与控制面板「手势」卡共用。批次：竖滑调音量（右半屏=该路音量）/亮度（左半屏=屏幕亮度）、横滑 seek、双指缩放、双击左/右三分区进退、双击中央播放暂停。**轴向锁定**：单指拖动先判定竖/横，锁定后本次手势不再改判——否则斜滑会音量与 seek 同时触发。阈值**必须用 `LocalViewConfiguration.touchSlop`（AOSP 8dp）而非固定 px**：项目初版写死 12px，在 3x 屏只有 4dp，比平台抖动阈值还小（调研：VLC 用 Δy/Δx>2 比例、mpv `min(w,h)/30`、CloudStream 2% 屏宽，无一家用绝对像素）。**音量/亮度按手势起点的左右半屏判定**，不能用拖动中的当前位置——手指从右半滑到左半会让音量中途变成亮度。**竖滑必须用「手势起始值 + 浮点累计比例」，不能每帧从「当前值 + 本帧位移」重算**：音量是 Int 百分比，`(当前 + 0.2).toInt()` **截断向零** → 上滑每帧都回到原整数（正增量永不进位）而下滑每帧都能减 1，这个正负不对称正是「下滑流畅、上滑丢失/停顿」的全部原因；亮度每帧读「当前亮度」还会与被去重的写盘值互相追不上。累计用浮点、只在最后取整，两侧才对称。**亮度写 `window.attributes` 按时间节流（≥16ms）不按变化量去重**——按 1% 去重时拖到 90% 附近会「跨不过 1% 就不写」，数值在段内来回摆动、观感像卡住。**竖滑基准用短边 ×0.8**（VLC 同款；mpv 0.667、CloudStream 0.5）。**多指分流**：单指拖动分支必须检查「当前是否多指」并放弃，否则两指缩放天然带横向分量会被判成滑动进退（调研里 Accepted 的解法就是按 pointer 数量分流）；`transformable(canPan = { scale > 1f })` 是官方逃生舱（scale=1 时不起 pan），保留。**手势闭包一律经 `rememberUpdatedState(controls)` 读最新值**：那些 `pointerInput` 的 key 只有 `video.id/isRoiMode/gestures`（不能加 `controls`，它每拍重建会让拖动中的手势反复重启），于是闭包按值捕获的是创建那一刻的整个 `controls` 快照——值型字段（`brightness`、`sourceVolumeOpenFor`）会永久停在初始值（真机现象：亮度手势「摆动后弹回 100%」、点画面收不起音量浮层），而 lambda 型字段（`sourceVolume`、`isSourcePlaying`）每次调用读实时 state 所以一直正常，这个不对称就是这个坑的指纹。**手势提示的生命周期由 `GestureFlashLifetime` 统管（`feature/compare/GestureFlashLifetime.kt`，纯逻辑 + 单测）**：语义是「手势中常显、松手后延时收」（用户拍板 + 调研一致：音量/亮度 1.5s、双击 700ms）。**不能用「拖动中每帧重开计时」近似**——手指按住不动就不再刷新，计时反倒在手指还按着时先到，提示会先消失；也不能用固定时长 + 文本当 key（同一档位反复给出相同字符串时 `LaunchedEffect` 不重启）。正确模型是手势期间 `deadline = null`（不回收），只有 `endGesture`/`showOnce` 才起计时。抽成独立类是为了让单测直接测生产代码，而不是在测试里复制一份模式（复制的那份测不出真代码的问题）。**横滑拖动中发 `onSourceSeekPreview` 让画面跟着走、抬手才 `commit`**（VLC/CloudStream/media3 同一做法；mpv 是连续 commit 的少数派），避免每帧一次真实 seek 风暴。**双击必须真的 seek**——初版只闪了提示没提交，真机报「有提示但不生效」。双击分区取「左/中/右三分 + 中央播放暂停」（NewPipe 同款，VLC 是 1/4-3/4、mpv 28/72），跳幅档位 5/10/15/20/25/30 秒默认 10（NewPipe 同款集合，VLC/mpv/CloudStream 默认也都是 10）。提示时长分档：进退/双击 700ms（调研带 450~800ms），音量/亮度 1.5s（调研带 1.5~2s）。**长按只在播放态进入**——暂停态长按没有任何可感知效果，只会留一个假的「倍速播放中」徽章。**长按语义已收拢**：长按入口只有「视频画面任意位置 = `holdSpeed` 变速快进」一处；步进键长按、后退回看长按、暂停态降级逐跳**全部删除**（回看走双击左半屏）。长按收尾必须另挂 `pointerInput` 等抬手发 hold-end（`detectTapGestures.onLongPress` 之后不再有回调，漏发会让速度/静音永久残留）。长按态经 `publishHoldState()` 同步成 `mutableStateOf`（原先读普通 `mutableSetOf` 能否显示取决于巧合）。双击复位缩放已移除（让位给进退/播放暂停）。
- **`holdActive` 可观察性（2026-09-13）**：`holdStepActive` 是普通集合，读它不产生重组订阅；长按徽章能出现原先纯靠位置循环每 50ms 写 state 顺带重组。现由 `publishHoldState()` 在增删后同步 `holdActiveState`/`holdSourceState` 两个 `mutableStateOf`，徽章只读这两项。
- **亮度只能有一条数据通路（2026-09-13）**：亮度手势读 `PerVideoControls.brightness` / `.onBrightnessChange`，而这两项是 data class 的**默认值**（1f / 空实现）——MainActivity 构造 controls 时漏传过整整一个版本，于是亮度手势全程空转、编译器不报错、既有测试不覆盖（真机报障「亮度手势没效果」）。现两处统一走 `applyBrightness`，工具栏亮度弹层也改从 `controls` 读同一份（杜绝两份状态漂移）。`BrightnessWiringTest` 锁住：controls 必须传这两项、`window.attributes` 写入只允许一处出口。
- **标识层判定只允许一份实现（2026-09-13）**：两条渲染路径（逐路 `VideoPane` / 裁剪·整帧 `CroppedVideoPane`）曾各自拼一套显隐判定，只改一处 → 另一处复发（真机报障「只开性能条时独立徽章还是不并排」）。现两条都走 `VideoOverlayPolicy.resolve()`，`VideoOverlayPolicyResolveTest.overlayDecisionHasSingleImplementation` 用源码扫描禁止再出现 `showBadge && VideoOverlayPolicy.shouldShow(...)` 的自行拼装。
- **顶部两层的水平内缩只有一份真源（2026-09-13）**：标识条内容起点 = 自身 `padding(start = 10.dp)`，性能条 = 自身内层 `padding(horizontal = 8.dp)` 再加调用方补的 `padding(start = 10.dp)` → 两条**永远不齐**（徽章在时差 2dp、不在时差 8dp，真机报障「视频标识条和性能条左侧没有对齐」）。现统一 `OverlayHorizontalInset = 10.dp`，调用方只补**垂直**上提，水平内缩谁都不许再补；`VideoBadgeLayoutTest.leftEdgesAlign` 量真实像素锁 <1dp，`VideoOverlayPolicyResolveTest` 源码扫描禁止调用方再补水平 padding。
- **手势类改动必须补端到端门（2026-09-13）**：源码字符串扫描只能证明「参数传了」，证不了「手势真的会调到它」。`GestureBrightnessE2ETest` 用真实 `VideoPane` + 左半屏竖滑断言回调被调用，并带**右半屏音量对照组**（区分「装置坏了」与「分支坏了」）。装置坑两条：假 `Player` 要让 `getApplicationLooper()` 返回主 Looper（否则 `PlayerView.setPlayer` 抛 IllegalArgumentException）；测试根 Box 必须限成视频 pane 的真实高度（16:9），用全屏高度时 `0.8*height` 落到 pane 外、手势根本收不到事件。
- **性能条位置只认「上方徽章有没有占位」（2026-09-13）**：位置原判定键是 `overlayActive`，它含 `controlsVisible` → 控件一显隐性能条就在「上提 4dp」与「左移 10dp」间跳（真机报障「性能条位置会在视频控件出现/消失时位移」）。现两条路径都改判 `overlayVisibility.showBadge`。
- **「独立」在只开性能条时并入**同一行**（2026-09-13）**：原判定只算「要不要显示」，渲染侧仍当两行画——只有「视频标识开」那一档真正并进一行，于是 markOnly 档呈现「独立」单独一行 + fps 在下一行（真机截图报障）。现 `OverlayVisibility.badgeRowRendered`（= `showBadge && !markOnly`）统一决定「徽章行渲不渲染」，markOnly 档改由 `PerformanceStrip(trailingDetached = true)` 在**末位**画「独立」（用户拍板落在性能条最后一个；放首枚会占掉 fps 的位置）；性能条上提量也改判 `badgeRowRendered`（用 `showBadge` 会在 markOnly 档悬空上提）。**判据只能用渲染后的纵向中心距**——两档在 `PerformanceStripOverlapOffset` 下纵向范围都相交，相交判据分不出两行；`DetachedBadgeRowTest` 走真实 `VideoPane` 断言中心距 <6px（退回两行实测 73px）。
- **只开性能条时独立徽章必须并排（2026-09-13）**：`VideoOverlayPolicy.resolve()` 统一判定顶部标识层的显隐与形态——三个开关独立，原先判定只看视频标识开关，于是「视频标识关 + 该路独立 + 单路控件不可见 + 性能条开」这一档漏掉独立徽章。该档 `markOnly=true`（只报「独立」二字，不铺开角色圆点与参数），并有单测锁住五种组合。
- **性能标识条不在视频标识的淡出层里（2026-09-13）**：`VideoMetadataOverlay`（视频标识 + 独立标记）外面有一层 `graphicsLayer { alpha = overlayAlpha }`，而 `overlayAlpha` 由「视频标识开 或 该路是独立路」决定。`PerformanceStrip` 原先也被圈在这一层里，于是**视频标识关掉后性能标识打不开**（不是开关坏，是被邻居的 alpha 带走），长按徽章同病（关标识后长按前进无提示）。现两者都在该层之外、各自 `if` 独立渲染。
- **播放器内容优先**：对比页打开后视频必须成为首屏主体。导出观察进对比页更多菜单；解码、速度、步进（模式/步长）、循环进控制面板；前进/后退步进触发在单路控制层；性能进画面覆盖组。
- **布局四态（`ComparisonDisplayMode`，标签 2026-09-11 改为「滚动/同屏/裁剪/整帧」）**：枚举名与持久化值不变（`SPLIT`/`COMPACT`/`SAME_CANVAS`/`SAME_CANVAS_FULL`，按 `name` 存，改名会让老存档回落默认）。滚动=逐路单列 16:9 可滚动；同屏=逐路压进一屏（可滚动看全 vs 一屏看全）；裁剪=合成画布按切片裁切填满；整帧=合成画布整帧（留黑边）。裁剪只显示复合画布和选中路轻量控制，不重复绘制四套完整进度条。
- **单路控制层**：控制层必须位于该路视频内部（含前进/后退步进、播放/暂停、进度 Slider、时间、每路静音与音量（长按喇叭弹该路音量滑杆）、更多，更多菜单含 添加标记/重新加载/画面比例（全局三档）/全屏播放）；**长按步进键**：前进=按 `holdSpeed` 临时变速快进（默认 2x，可调 2x~8x）、后退=暂停逐跳回看（跳幅 = holdSpeed × 400ms）；长按期间及结束后 600ms 内抑制逻辑位置回写（参考路渲染帧位置滞后于累加目标，立即回写会时间倒退）；进度条走全局 seek 时序（onSeekStart→Preview→Commit→End，点击无位移直接 seek，位移超阈值显示预览图）；播放中自动隐藏，暂停、点击、拖动或选中后出现，隐藏用淡入淡出过渡。性能遥测置于视频顶部（角色徽章下方），不得遮挡底部进度和控制控件；状态优先级为 `ERROR > BUFFERING > SELECTED > READY`。
- **右上角按钮语义**：每路视频右上角文件夹 `IconButton` 只表示“更换该路视频资源”，不得与 retry/刷新混用。点击后打开 `ActivityResultContracts.OpenDocument`（`video/*`），保留该路角色和 offset，替换 URI/metadata/thumbnail 并重建该路播放器，不改变参考路和逻辑时间轴。`retry` 只用于 DEGRADED/ERROR 的解码恢复。
- **检查页职责**：由播放器全局工具进入，提供冻结位置、参考/目标帧、对照/闪烁/叠加/擦除/热力图、分析目标、ROI、当前帧 PSNR/SSIM、标记和证据导出。控制面板不得重复承载完整检查页功能。
- **页面顶栏操作矩阵**：项目库顶栏 = 标题「项目库」+ 设置；对比页顶栏（竖屏）= 标题「当前会话名」+ 设置（**无返回按钮，2026-09-09 拍板**：回项目库走系统返回手势/返回键），横屏无顶栏行；检查页顶栏 = 返回播放器 + 标题「检查当前帧」+ 仅更多（无设置）。MoreVert 菜单：项目库与对比页不渲染，检查页含保存参考帧/保存差异图/重新选择视频。亮度与屏幕方向是运行时工具：不进顶栏常驻，也不作为启动偏好重复出现。
- **手势开关在设置页（2026-09-13）**：控制面板不再有「手势」卡（面板只留播放期要调的项），手势开关整体移到设置页「播放 → 外观 → 手势 → 诊断 → 关于」的**手势分组（默认收起，整行可点展开）**。**亮度手势默认关闭**（全局显示设置，误触代价比该路音量高，要用的自己开），其余默认开。
- **手势设置必须一路透传，参数不得带默认值（2026-09-13）**：`MainActivity → CompareScreen → VideoWorkspace → SharedComparisonSurface → VideoPane` 五层里任一环漏传，下游就落到默认 `GestureSettings()`（volume/seek/pinch/双击 = true、brightness = **false**）。`VideoWorkspace` 曾漏传（收下 `gestures` 却没往下给），真机报障因此呈现两个看似无关的症状：**设置里把其他手势全关了依旧能用**（下游根本没读设置）、**亮度手势无论开关都不生效**（下游恒为 false 默认值）。现该参数在全部路径**去掉了默认值**——中间层漏传变成编译错误，比任何源码扫描都可靠；`GesturePlumbingTest` 防人把默认值加回来。检查页显式传「全关」（`InspectionGestureSettings`），不再依赖默认值。
- **两个设置页宿主都必须传 `onGestureSettingsChange`（2026-09-13）**：设置页可从项目库与播放页两处打开，`MainActivity → HomeScreen` 曾只传了 `gestureSettings`（值）、漏了回调，HomeScreen 落到默认空实现 `{}` → 从项目库进设置页时**任何手势开关都点不动**（真机报障「设置页面手势各个功能无法打开关闭」）。危害链很容易误导排查：`brightnessEnabled` 默认 false 打不开 → 亮度手势必然无效；`volumeEnabled` 默认 true 不用打开就能用 → 症状呈「同一模式里音量能用、亮度不能用」的不对称。现主入口补传回调，并把三个可组合函数里该参数的**默认空实现全部删掉**（漏传改为编译失败），`GestureSettingsWiringTest` 双门锁住。
- **裁剪/整帧路径没有手势层（2026-09-13，已知未修）**：`CroppedVideoPane` 只有 ROI 框选，音量/亮度/进退/双击/缩放/长按全部缺失（逐路 `VideoPane` 有 15 处手势修饰符，裁剪只有 1 处）。`DetachedGestureCoverageTest` 以 `@Ignore` 记录该缺陷，等方向拍板（补手势层 / 明示不支持）。
- **设置页形制（2026-09-12）**：分区标题用 `labelMedium` + `onSurfaceVariant`（不用主色粗体，分组不是可操作项、不抢焦点），**去掉组间 `HorizontalDivider`**，由 `SettingsSection` 的上下 14dp/6dp 间距分段；**配色方案是一行 7 个圆形色点**（`PaletteDotRow`，30dp 圆点 + 下方标签、选中加粗描边 onSurface、整列可点），不用方形卡网格（方形卡 2 行 ×4 列占约 170dp 而信息量相同；圆点一行约 56dp）；**导出反馈内联在「完成」上方**（不留 AlertDialog——导出个日志要点两次「确定」，且 Popup 层级低于 Dialog）；**「打点」已删**（用户拍板，`markRuntimeLog` 全链一并移除）。离线出图门 `SettingsDialogLayoutTest` + `SettingsDialogTallLayoutTest`（h1400dp 高屏变体，专门看诊断段以下——844dp 屏上那段被 88dvh 截断，回归会蒙混过去）。 = 主窗口浮层（非 Dialog，全方向统一，见「UI 组件规格」）；设置使用标准 Dialog 或完整设置页。设置至少覆盖解码方式（播放）、明暗模式与配色方案（外观）、诊断报告与运行日志导出（诊断）、版本与开源许可（关于）、回到上次播放状态、返回预测；亮度与屏幕方向是播放器运行时工具，不作为启动偏好重复出现；屏幕方向三选项（跟随设备/竖屏/横屏）在设置页持久化，工具条方向键为临时直切（不写偏好）；旋转不重建 Activity（configChanges），播放器/进度/标记/循环等状态跨旋转保留
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。禁止整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标和仅凭颜色表达状态。
- **排版与形状**：使用 M3 类型角色（`titleLarge/Medium/Small`、`bodyLarge/Medium/Small`、`labelLarge/Medium/Small`）；正文不得降到 8~10sp。**字号禁止硬编码 sp**（2026-09-04 拍板：按设置页字阶统一全项目）——统一走 `MaterialTheme.typography` 角色，映射基准：11sp→labelSmall、12sp→bodySmall、13/14sp→bodyMedium、15/16sp→titleMedium、22sp→titleLarge、10sp 微标签升 labelSmall；需要差异时用 `style.copy(fontWeight/fontFamily/color)` 覆盖，检查页冻结时间大数值（18sp）允许 copy 覆盖。统一形状比例：small 8dp、medium 12dp、large 16dp、extraLarge 24dp；图标按钮保持 Material 最小触控目标。
- **版本边界**：项目当前 Compose BOM 为 `2024.12.01`；使用该版本稳定提供的 Material 3 API。未经依赖升级确认，不直接采用最新 M3 Expressive 实验 API。
- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 手机截图、横屏截图及文本/控件溢出检查；播放连续性、多路渲染、控制层自动隐藏、资源替换、ROI、主题和屏幕方向必须真机确认。**控件清单核对**：任何 UI 重构/主题/面板重写后必须核对既有控件仍在（音量滑杆、速度控制、标记文本、模式开关、暂停帧检查、视频徽标），对比前后控件清单——部分重写曾静默移除可用功能。**核对时若发现某控件确实消失，先用 `git log -S"<控件名>"` 找到它是哪个提交丢的、读懂当时的意图，再决定补回还是确认删除**——2026-09-14 就是这样查出两条：① 「音频源」下拉在 md3-live 重构（`0b1c600`）丢了消费点，退出前确认**删除**（连同 coordinator 的单路出声逻辑与 `InspectionSettings.audioSourceAfterReferenceChange`，只留 codec 位置槽）；② 「含原始视频名的媒体信息」（`StatLine` + `metadataLabel`）在 `ee8b6be` 与「缓冲统计」开关一同被删，用户确认**不再补回**（视频文件名现在只在顶栏的会话名里出现）。



## 实现契约（改代码前对照）

> 本节是实现契约的唯一真源（原「架构约束」与「实现细节账本」合并），改代码前对照。

### 播放与同步

- **逻辑时间轴**：以参考路为锚点，`logicalPosition = ref 位置`；各路目标位置 = `logical + offset`。
- **`derivedLogicalPosition()` 锚点**：参考路未独立→以参考路为锚；参考路独立→临时换一条未独立、就绪、可播的同步路当锚；全无→返回 null 冻结不覆盖。否则参考路独立后，拖它或拖同步路都会错推 logical（拖它带跑全体、拖同步路被拉回）。
- **seek 语义**：seek 期间所有路先 `pause()` 定位到同一目标，全部就绪后统一 `play()` 起步。禁止"先就绪先播、后面追移动时间轴"。
- `ENDED` 的路也必须参与 seek（`seekTo` 会离开 ENDED）：短视频播完后再 seek 必须能恢复。
- **seek 结算放行 clamp 到片尾的 ENDED 路**：`updateSeekProgress` 里 ENDED 且目标 ≥ 片尾-100ms 视为已到位。若任何 ENDED 都判未到位，被 clamp 到自身时长的短路一到即 ENDED，长短不一会话的全局 seek/恢复永不 settle（800ms 超时作废后全路停 0）。
- seek 对齐期（`hasPendingSeek || seekResumePending`）禁止单路 `playSource` 抢跑——先就绪的路去追移动中的逻辑位置会反复 seek → 无限转圈。
- **全局 seek 每路只派发一次**：`dispatchSeek` 的已派发集合必须在 seek **之前**取「就绪或已 ENDED」快照、seek 后立刻逐路记账。seek 之后按 `isReady` 反查恒为空（`seekTo` 立刻让播放器离开 READY）→ 位置循环每拍重派 → 一次全局 seek 放大成十余轮解码器 flush（真机掉帧 lost 9→81）。JVM 测试 `globalSeekDispatchesEachSourceOnceWhileItSettles` 锁死此行为。
- `isSeeking` 包含对齐期，缓冲转圈只在真实播放缓冲时显示，seek 中不显示。
- **seek 后防来回抽动**：显式 seek 后 2 秒内 `correctDrift` 不做 reseek（速度微调平滑追上，`lastExplicitSeekAtMs` 节流）；`playAt`/`playSource` 追位置阈值 250ms（纠偏阈值内直接播不 seek）；seek 提交后 1.5s 内位置循环不回写逻辑位置（参考路收敛中，避免进度条跳到目标又被拉回）。
- seek 时序固定 `onSeekStart → onSeekPreview → onSeekCommit → onSeekEnd`，页面重组不得重复提交 seek。
- `PlaybackCoordinator.pause()` 会清空 inFlightSeek/queuedSeek——seek 后立即 pause 会丢 seek；检查页抽帧路径已无多余 pause。
- playSource 重入节流（<2s）用专用时间戳，不能读全局 seekTo 记录（会误伤未就绪路就绪后的合法补 seek）。
- **恢复逻辑位取法**：恢复块取 logicalPos 不能恒用 `lastPositions[refIdx]`——参考路已独立时它只是独立媒体位；应取一条未独立同步路的存档位。
- **恢复定位窗口抑制逻辑位写回**：恢复 seek settle 后、`playAt` 未从恢复位走起前，写回块不得把 logicalPositionMs 读回实时低值；`saveSession` 前不得把 autoReplay 重置为 false（存档写 false、恢复读不回）。
- **系统返回必须在 saveSession 前存盘**：`BackHandler` 的 COMPARE→PROJECTS 分支与 `onReturnHome` 对齐（pause+saveSession），否则拖动后的位置不记录。
- **漂移纠偏**：<20ms 忽略；20~250ms 用速度 0.97/1.03 微调；>250ms 才 reseek（每路 2 秒节流防 chase，目标 = 逻辑位置本身，不做前瞻）；定位期间暂停逻辑位回写与自动纠偏。**异步档（allSourcesAsync）整体不做 correctDrift**——自动循环把短路回 0 后会被按逻辑轴 reseek 回片尾，死循环尾部缓冲。
- **追不上的路要主动退避（2026-09-12）**：某路解码跟不上时，每次 reseek 都让它重新进 BUFFERING（真机 690/1505/202ms），缓冲期间又落后 → 漂移再超阈值 → 再拽，每 2 秒一轮永不停。判定**不能**用「连续 N 次没落进容差」——那种路每次都落到了目标、只是站不住（1~2 秒内又落后回去），会一直自愈、永不触发；必须用「[RESEEK_BACKOFF_WINDOW_MS]=10s 窗口内 reseek ≥ 3 次」判「反复需要拽＝跟不上」。两条自愈路径：用户显式 sync（`seekTo`/`playAt`/`syncRestore` 清退避）与 30 秒冷却后放行一次。日志 `backoff src=… N秒内 reseek M 次仍站不住`。
- **降级不锁场，且必须告知 SyncCoordinator（2026-09-12）**：某路持续缓冲或解码失败可标记 degraded，从"必须就绪集合"剔除，不阻塞其余路；**参考路永不降级**。降级集合写入必须走 `setDegraded`/`clearDegraded` 单一出口并同步 `coordinator.setExcludedFromSync`——coordinator 原先不知道降级，`correctDrift` 每 2 秒把降级路 reseek 一次，reseek 让它重新 BUFFERING、回 READY 又立刻撤销降级，形成「降级 → 拽回 → 再缓冲」死循环（真机 2154 日志：65 秒 12 次 reseek、该路全程 spinner、累计丢帧 1951 而另一路仅 96）。`degraded` 状态切换落日志（`degraded src=… -> true/false`）。
- **播放中停在 60Hz 是 LTPO 系统行为，不要再当 bug 修（2026-09-12 结案）**：`applyRequestedMaxRefreshRate` 用 `View.setRequestedFrameRate`（API 34+）投最高刷新率，但 2253 日志显示**连投 33 拍**（每 2.5s 重投）`requested=120Hz ok=true`、`actual` 恒为 60Hz，同一时段参考图刷新率选择里**看不到 120Hz 选项**——LTPO 面板只在触摸/内容变化时升频，播放静态视频天然停在 60。省电已是默认，无需处理；`display:` 行保留 `actual` 读数以区分「系统降频」与「应用卡顿」。**勿用 `preferredDisplayModeId` 强制选模式**——会抢掉 HDR 播放需要的模式；播放中周期重投也已删除（无效）。
- **`buffer:end` 的 `lost` 是累计内插丢帧**：同源同帧率两路各跑一份播放器、解码器独立工作，4K60 HDR 下各漏若干帧属正常，`lost` 持续两位数增长不等于解码失败——判「这条路不行」要看它是否持续 `BUFFERING` + reseek 纠缠。
- **播放状态**：用户播放意图与单路 READY/BUFFERING 分离；未 READY 的路不参与漂移/FPS/性能统计。
- **缓冲参数＝统一 `10s/10s`，不分档（2026-09-12 定案，勿再分档）**：`setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)` + `targetBufferBytes=16MB` + `prioritizeTimeOverSizeThresholds=true`。**不要改回 `max=50s`，也不要再按分辨率/长按态分档**——两个理由都是实测的：① **分档从未生效**：`LoadControl` 在 `ExoPlayer.Builder` 时定型、之后不可更换，而 `createExoPlayer()` 在 `onCreate` 就先建了播放器（元数据在 `loadVideos` 协程里异步读，那一刻 `videoMetadata` 是空的），所以「启动→播放→长按 4x」这条真机崩溃路径上判定恒 false；② **`max=50s` 在倍速下按倍率放大**：`shouldContinueLoading` 里 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，4x 配 max=50s 就是朝 **40s 播放量**加载（4K 15Mbps ≈ 75MB/路），两路叠加把 512MB 堆顶满 → OOM（两次栈落在毫无关系的分配点，其中一次是 `AsynchronousMediaCodecCallback.flush`）；而且 `prioritizeTimeOverSizeThresholds=true` 让这一支**完全绕过 16MB 字节上限**。max 收到 10s 后 4x 只加载 10s（≈19MB/路）。**历史**：`max=50s` 是 r16（`2334b27`）为解决「min=max bursty / 8x 快进缓冲深度被夹」引入的，同期还加了「保守档 64MB」，而崩溃随 r16 之后出现——r18（`aa07817`）夹回了保守档但留下了通用的 `max=50s`，直到 r34 才彻底统一。
- **导出反馈的宿主（2026-09-12）**：设置页的导出反馈走 Dialog 自己的 `exportFeedback`（Dialog 窗口内的 AlertDialog），**不能写 `statusMessage`**——它的宿主 `TopLevelSnackbarHost` 是 Popup，层级低于 Dialog 窗口，设置页开着时提示被整个盖住等于没提示。`TopLevelSnackbarHost` 的视觉规格：`widthIn(min = 半屏宽)` + 左右 16dp 留白 + 贴底（Popup offset 避让），使其读起来是窗口级提示而不是窄屏上的小气泡。
- **`RuntimeLog` 写盘队列是 Java 堆增长的头号嫌疑（2026-09-12）**：原用 `Executors.newSingleThreadExecutor`，其 `LinkedBlockingQueue` **无界**——每行日志都要新建 `FileOutputStream`/`Writer` 开关一次文件，低内存设备上写盘跟不上就无限积压，积压项是待写闭包（Java 堆对象）。已换 `ThreadPoolExecutor` + `ArrayBlockingQueue(256)` + `DiscardPolicy`（满了丢新行，诊断日志丢行可接受、OOM 不可接受），`clear()` 顺带清空队列，`mem` 行加 `logQ=` 读数直接观测积压深度。**开日志与不开日志的堆走势必须分开比较**才能确认或排除这条。
- **「无栈崩溃」的定性次序（2026-09-12）**：崩溃报告拿到 `Failed to allocate a N byte allocation ... <1% of heap free after GC` 时，指向的是**存活对象占满堆**（不是某处申请大块，更不是缓冲配置）——两次崩在完全不同的分配点（`String.format` 的 `formatTime`、无障碍语义快照 `updateSemanticsNodesCopyAndPanes`）正是"堆已被别处吃满、谁分配谁倒"的特征。此时不要沿"缓冲吃内存"续猜，直接上归因读数：心跳同频输出 `mem pss=… java=… native=… graphics=… a11y=… preview=…M thumb=…M players=N`（`memoryAttributionLine()`，`Debug.getMemoryInfo` 分类统计 + 预览帧与缩略图实际占用）。**注意 `mem` 行的 10s 降频会漏掉突发高峰**：2319 日志的 `java` 稳定在 ~186M 不涨，而崩溃报告说崩溃瞬间堆已满——两者矛盾只能解释为堆被**某次突发**吃满、10s 采样每次都错过（且 `hot` 行实证 `Debug.getMemoryInfo` 自己占主线程 33~50%）。故另加零成本每拍 `java heap=…/… gc=<计数>` 行（`Runtime` 字段读取 + `Debug.getRuntimeStat`），用 GC 计数区分「持续攀爬＝泄漏」与「尖峰后回落＝突发分配」；崩溃报告本身也带上 `state=` 现场读数（`CrashReporter.stateProvider`）——两次崩溃的栈落在毫无关系的地方（`String.format` / 无障碍语义快照），只看栈无法归因。探针（`MainThreadSampler`/`FrameJankSampler`/`RecompositionProbe`）与状态累积结构均已核实为有界，不是泄漏源，别再回头查它们。
- **崩溃报告三条通道**（2026-09-12）：Java 崩溃走 `setDefaultUncaughtExceptionHandler` 写 `last_report`；native abort / 低内存被杀 / ANR **不走该 handler**，只能靠 `getHistoricalProcessExitReasons(pkg, 0, 5)`（**pid 必须传 0**——传 `Process.myPid()` 只查当前活着这个 pid 的旧记录，被 SIGKILL 的那次 pid 不同永远查不到，这是「崩溃报告导不出」的根因）。`exportableReport()` 无栈时回落系统级退出摘要，`hasExportableReport()` 决定导出按钮可用性；设置页副文本须反映真实有无（原来的"最近 1 条"恒显，无记录时按钮置灰却不说明原因）。
- **预检**：未知 metadata 交给 Media3 尝试，不臆断高风险。Dolby Vision 在解码器缺失或屏幕不支持时整路拒播（`VideoPlaybackDecisionPolicy`）。
- **解码方式**：设置可切换硬解/纯软解，`DecoderMode` 持久化 `decoder_mode`；Media3 1.8.1 无 `MediaCodecVideoDecoderFactory`，软硬解通过 `DefaultRenderersFactory.setMediaCodecSelector` 控制（软解 selector 过滤 `softwareOnly`）；切换需重建播放器，工作区顶部也可直接切（保留观察状态，等全部 READY 后 seek 回原位置）；软解模式不提示硬件解码器数量，改为 CPU 提示。
- 步进双通道：点按走步长（时间 5/10/30/60 秒、逐帧 1/3/5/10 帧，均可自定义）；长按接管=前进按 holdSpeed 变速 / 后退暂停逐跳回看，连发定位走 `stepSeekAll` 轻量 seek（不走 pause/统一恢复时序——350ms 连发下完整时序 settle 不齐，inFlightSeek 常挂会吞掉后续 playAt，表现=缓冲常驻、松手不恢复）。
- 长按导航契约：hold-end 走 try/finally 兜底（持按中控件离组或自动隐藏会取消手势协程，漏发 hold-end 会永久污染 speed/静音/音频）；自动隐藏抑制在着手(down)即生效（pressingActive）；holdRepeats 依播放态分支（播放=变速不连发，暂停=逐跳连发）。
- 变速期进度条位置回写必须放行（否则松手回原点）；抑制位不能用 `isSeeking`（该属性含 `isHoldStepping()`，变速时恒 true 会把放行反杀），须用 coordinator 原始 seek 分量（hasPendingSeek / isSeekResumePending / hasPendingPositionCorrection）+ 仅逐跳的 holdStepMode。整链改动一次性定清，不做隐式部分回退。
- 单路速度按每路 basePlaybackSpeed 纠偏（同步档调任何路速度=全局速度，异步档仅本路）；单路速度不跨会话持久化（恢复忽略 sourceSpeeds，codec 字段兼容保留）。
- **`sourceSeekCommit` 分支顺序**：**detached 路优先单路 `seekSource`**（仅该路定位，不碰同步集合）→ 异步档 `seekSource` → 同步档全局锚定。同步档拖任意路（含 REF）= 全局 seekTo；异步档单路定位并标 detached。漏 detached 分支会让独立路拖进度条不响应，却把其余同步路拉去对齐。
- **播放/暂停作用域分两档（2026-09-13 拍板，改自旧契约）**：独立路位置独立、**播放也独立**——用户手势（双击中央/单格播放键）只作用同步集合（`pauseSync`/`playAtSync`/`anySyncSourcePlaying`），独立路各有自己的播放态；工具栏按钮文案是「播放全部/暂停全部」，走全量（`pauseAll`/`playAt`）含独立路。离场/重建/换源用 `pauseAll`（否则退到后台独立路声音还在响），恢复链路的统一起播走 `playAt`（含独立路，避免独立路恢复后不出画面）。全局 seek 与 A-B 循环只作用于同步集合；同步恢复清除 detached 并重对齐。
- A-B 循环（UI 名「视频循环」）：手动激活/退出、激活态不持久化；多组列表持久化、行内互斥激活；循环回跳不拉异步路。偏移微调 ±10ms/次。
- **长短不一的同步重播**：全播完（allEnded）→ 全局 seek(0) 重播；**部分路播完（短路先 ENDED）→ 点短路自身 tile 走单路重看并变独立路**（`toggleSourcePlay` 的 atEnd 分支：seek(0)+play、脱同步）。`onToggleSourcePlay` 同步档分支必须把 `coordinator.isSourceEnded(sourceId)` 也纳入单路重看，否则短路走全局 togglePlayback → `allActiveSourcesReady()` 恒 false → 卡「等待准备」。
- **工具栏自动循环（autoReplay）**：随会话存档恢复（退出时保存当前开关值，新会话 `loadVideos` 才重置）。同步档 = 同步集合全部非独立路 ENDED 才整体回 0；异步档/独立路 = 各自 ENDED 各自回 0，走 `coordinator.replaySource`（不改 detached 标记、不看旧播放态直接 play；走 `seekSource` 会把异步路误转独立且 ENDED 路落成暂停停首帧）；按路节流 800ms 防多路连续 ENDED 互吞。⚠ 退出存档前**不得**把 autoReplay 重置为 false（存档写 false、恢复读不回）。
- **崩溃报告导出后即清除（2026-09-12）**：`CrashReporter.clear()` 原从未被调用 → 同一份旧报告每次导出都跟着带，把「这次有没有崩」淹没（连续几轮导出的都是同一条 15:35 的旧报告）。现在 `crashReportAvailable` 提为 state、启动时读一次、导出成功后清记录并置 false（按钮同步置灰）。**判断有无新崩溃一律看报告里的 `timestamp=` 是否晚于安装时间**。
- **日志容量与「打点」的用途（2026-09-12）**：`RuntimeLog` 环形缓冲 CAP=2000 行，本项目实测约 **3.1 行/秒** → 只覆盖最近 **10.7 分钟**，更早的被冲掉（所以导出要趁早，关键片段靠「设置→诊断→打点」钉住）。打点原实现只写 `MARK: 手动打点`，复看时不知道该点对应什么状态；现改为带上下文 `MARK: logical=… playing=… spdW=… video-N=pos…ms/drift…ms/stateN`，定位关键动作时段的起止都能一眼读出。
- **纠偏死区 60→120ms：追的是一个不存在的漂移（2026-09-12 换方向）**：2306 日志的 `driftspeed` 逐次读数显示漂移的完整生命周期是 `d=0 → 73 → 72 → 0`，每 9 秒一轮；按 2.5s 心跳位对比算出漂移增速**恰好 0.9ms/s**——9 秒只攒得出 8ms，不可能从 0 涨到 73。结论：那 ±70ms 是**周期性量测台阶**（渲染帧位置相对逻辑时钟的整帧量化），不是累积漂移。此前所有阈值调参（20→60ms、驻留 700ms、双阈值滞回、方向锁）都在追这个不存在的东西：每 9 秒为一次台阶改两次速，代价是音频爆点，收益近乎零（追完仍残留 5ms）。现死区 120ms（进）/40ms（出），让这类台阶一次都不响应——两路互差 120ms 对主观比对无感，远优于每 9 秒一次音频爆点。**实测确认（2319 日志）：85 秒稳态播放 `spdW` 冻结在 2（改前 93 秒 26 次），`driftspeed` 仅启动时 2 条，`skips=3` 不再增长。****教训：`spdW` 这类总量计数器读不出「抖动 / 真漂移 / 周期性台阶」，必须先有逐次的原因读数（`driftspeed` 行）再调参数。**
- **破音真根因＝纠偏改速触发音频管线排空（2026-09-12 实测定案）**：真机日志 `audio:underrun` **0 次**（解码没有饿着 AudioTrack）、`skips` 以 8~20 次/秒持续增长（漂移反复跨过纠偏阈值），两者并置即锁定「改速」而非「解码」。**最终定案：死区放到 120ms（见上一条），改速归零后破音消失——真凶是「为一个不存在的漂移反复改速」，不是改速机制本身。** 过程中另有两处改动保留（改速已归零，其单独贡献无法再归因，但均无害且是官方推荐配置）：① `videoRenderersFactory` 开 `setEnableAudioTrackPlaybackParams(true)`——改速走 AudioTrack 混音器层即时生效，不再走 `afterDrainParameters` + `drainToEndOfStream()` 那条「每改一次速排空一次音频处理器链」的路（Sonic 被 flush → 不连续 → 破音）；② `SyncCorrection` 双阈值滞回（进 60/出 20，现行 120/40）——单阈值必然极限环（追到阈值内就停 → 恢复 1.0x → 漂移再超标 → 又追）。③ `SyncCorrection` 改**双阈值滞回**（进 60ms / 出 20ms）——单阈值必然极限环：追到 60ms 内就停 → 恢复 1.0x → 漂移再涨过 60ms → 又追（真机 60ms 单阈值实测仍有 0.25 次/秒改速）。`hb … skips=N spdW=M` 两个计数同时落日志（writes=真正下发的次数，即排空次数）。**教训：加了计数器不接输出等于没有读数**（踩过）。② **纠偏改速触发音频管线排空**——`DefaultAudioSink.setPlaybackParameters` 在 AudioTrack 已初始化时置 `afterDrainParameters`，下次喂数据先 `drainToEndOfStream()`，即"每改一次速排空一次管线"。位置循环 50ms 一拍、`SyncCorrection` 死区只有 20ms，漂移在阈值附近来回即 1.0↔0.97 反复改速 = 反复排空。`applyDriftSpeed` 加 700ms 最小驻留（`DRIFT_SPEED_DWELL_MS`，reseek 前 `force` 放行），`driftSpeedSkips` 随心跳落日志（`hb … skips=N`）证明抖动曾发生——**只加计数器不接输出等于没有读数**（踩过）。项目**没开** `setEnableAudioTrackPlaybackParams`（默认 false）→ 走的就是 drain 那条路，不是 AudioTrack 原生变速。
- **seek 预览**：只在拖动进度条（位移超阈值）时出现；点击（无移动）直接 seek；拖动中缓存命中秒出帧，未命中先占位；手势结束立即清空。预览用窗口级 Popup（不受 tile clip 限制）；**Popup offset 相对直接父布局**——按窗口绝对坐标传会随 tile 位置整体错位，必须减父容器 `boundsInWindow` 原点。

### 检查页与证据

- **ROI 状态三分离**：isRoiMode（编辑模式开关）、roiRect（已保存归一化坐标）、roiStart/roiEnd（手势临时值）；切换编辑模式不清除 ROI，只有「清除 ROI」（onRoiChange(null)）才删除；框选手势由视频表面 VideoPane 的 pointerInput drag 处理，ROI 投影到当前分析目标；坐标归一化保存，视频尺寸/旋转/同画布网格变化时仍有效。
- 冻结链：进入记 `inspectionPositionMs` 并暂停全部播放器，返回自动恢复进页前播放；页内移动标记/定位更新冻结位置并清空旧指标，不得静默沿用。
- 实时闪烁仅 2 路会话支持（非 2 路禁用选项并显示原因）；闪烁频率统一毫秒（预设 250/500/1000），检查页不得硬编码默认 500L。
- 观察证据（标记 + 复合 PNG）是检查页唯一出口，控制面板不承载；破坏性删除用可撤销 Snackbar，不用确认弹窗。
- 会话源用 URI 引用不复制；恢复前全量可访问性检查，任一不可达整体拒绝恢复；分享导入的 URI 权限须持久化，否则重启无法恢复。
- 检查页移动端画面容器固定 16:9；指标初始为空，点击「分析当前帧」后才显示，禁止预填演示数据。

### UI 组件规格

- 工具条三段式：左固定「播放全部」、右固定「切换布局」，中间滑动区顺序 = 同步/异步 → 同步恢复 → 视频循环播放 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查；「检查」是检查页唯一入口。
- **工具条胶囊**：竖屏浮在工作区之上的屏幕底部（`ToolbarCapsule`：`shapes.large` 16dp 圆角 + surfaceContainerHigh 不透明 + shadowElevation 3，高 48dp、上下外边距 8dp、宽屏上限 560dp），内容底部内缩 `ToolbarScrollInset` = 脚位+16。**不做毛玻璃**（Compose blur 糊的是自身内容不是下层视频）。自动隐藏走 `HideOnScroll` 语义（向下滚滑出、向上滚或到顶滑回，隐藏态不接点击）：分屏用 `nestedScroll` 预付滚动连接驱动，只认用户输入、不认甩动惯性；紧凑同屏/同画布/闪烁无滚动可挂，改由播放态驱动同一动画（播放中隐藏、暂停回来）；横屏右列是**占位列不压画面**，故不自动隐藏。隐藏位移从窗口底边算起（导航栏 inset + 脚位）。**胶囊渲染在 Scaffold 内容层内**，不是页面根 Box 的兄弟节点：页面离场变换（`flipModifier`）挂在 Scaffold 上，放外面时页面飞走了胶囊还停在原地（真机现象：返回项目库时胶囊停留一段时间才消失）。检查页与控制面板打开时胶囊让位。
- 工具条弹层方向按位置定：竖屏胶囊在底部，音量/亮度 popover 从按钮**上方**弹出（横屏仍在按钮左侧）。
- 音量/亮度 popover：320dp（coerceAtMost maxWidth-16），锚定对应工具条按钮（竖屏水平居中、横屏贴列左缘），surfaceContainerLowest(alpha 0.88)；单路音量条嵌对应 tile 底部控制层上方。三条音量 bar 共享规格：圆角 12dp、高 40dp、左右 padding 12dp、间距 10dp、图标 20dp、数值区 42dp。
- 面板内触发的操作反馈用面板内嵌状态行 panelMessage（顶层 Snackbar 会被浮层/Sheet 遮挡），3.5s 自动清除且撤销暂存随之作废；Snackbar 保留给导入/导出等非面板场景。跨屏瞬时反馈走 MainActivity 顶层 TopLevelSnackbarHost（window-level Popup，能盖过 Dialog/BottomSheet 窗口）；Snackbar 滑动关闭超阈值触发且保留撤销动作。
- 播放页视频控件默认隐藏（controlsVisible 初始 false），换源按钮同受显隐控制；Popup 锚定 horizontalScroll 内子元素会错乱——弹层必须提升为窗口级定位；控制面板打开时位置循环 50→250ms 降频（面板挡屏时 tile 时间 250ms 精度足够，每 50ms 逻辑位置回写触发全 item 重组是面板滑动掉帧主驱动）。
- 图标语义：同步分区 Sync、画面覆盖 Visibility、同步/异步状态 CallMerge/CallSplit（用户禁止用文字表达该状态）；操作反馈形态按语义择优（图标/文字/混合/着色），不强制图形化。
- **选择器统一为 `ChoicePillGroup` / `ChoicePillItem`（`ui/theme/ChoicePill.kt`，2026-09-11 拍板）**：独立 16dp 圆角胶囊、裸排（无外层软底槽）、彼此 4dp 间距、高 40dp，选中填 `primaryContainer` + `onPrimaryContainer` 文字，**未选中也有浅色底片 `surfaceContainerHighest`**（参考图里选项是浅色块、选中项在其上填色；纯透明时在浅色卡面上只剩文字、成排看像散落文字而非一组选项）+ `onSurfaceVariant` 文字。**全项目禁用 M3 `SingleChoiceSegmentedButtonRow` / `SegmentedButton`**（它把选项缝在一起、内建描边、内用 `IntrinsicSize.Min` + 两趟 measure + 每按钮一个 `Animatable`；且默认勾图标须手动去掉）。另禁 `FilterChip`（检查页原闪烁/分析目标芯片已并入 `ChoicePillItem`）。横向滚动容器里必须 `distribute = false` + `itemMinWidth`（无限宽约束下 `weight` 解析为 0，选项会缩成细条）。几何由 `ChoicePillGeometryTest` 守住（等宽、铺满、`distribute=false` 时等于最小宽度）。底色对比由 `SettingsDialogLayoutTest` 守住（同一选择器落在白色对话框面与 `surfaceContainer` 卡片面上都要看得见）。
- **视频表面控件禁用默认涟漪（2026-09-11 真机反馈）**：铺在视频画面上的按钮一律 `interactionSource = remember { MutableInteractionSource() }` + `indication = null`（或 `pointerInput` + `detectTapGestures`）。`combinedClickable`/`clickable` 默认带 `LocalIndication` 涟漪，在深色/亮色视频上都表现为**一块与控件形状无关的方形暗色块**（真机现象：点静音图标闪方形暗块）；圆形按钮上的方形涟漪尤其突兀。已统一处：单路静音键、中央播放键、音量条点空白收起。
- **长按反馈＝视频区居中顶部倍率徽章（2026-09-12 定稿）**：`RepeatStepButton` 原实现长按 350ms 内**零视觉反馈**。形态演化：① 无 → ② 按钮上的描边进度环 → ③ 按钮上方的徽章 → ④ **视频区居中顶部**的深色胶囊徽章 `▸▸ 倍速播放中 4.0x`（参考图位置，定稿）。徽章由 `controls.holdActive` + `controls.holdSourceId` 驱动且只在该长按**目标路**上渲染（多路同框时长按只作用一路，画在每路上会同时出现多个），放在 `VideoPane` 内 `Alignment.TopCenter`。弃环的理由是语义——环表达「还要按多久才生效」（倒计时），而长按语义是「按住期间一直处于快进态」（状态）；B 站那枚表达的正是状态。后退长按语义是回看，`showSpeed=false` 时显示「回看中」不显示数字。**出图才暴露的坑**：徽章比按钮宽，早期放按钮上时把整行按钮间距推开（实测 34dp → 234dp）——这是搬到视频居中的直接原因之一。深色胶囊 0.6 alpha 在浅色视频底上实测可读。离线出图门 `StepHoldFeedbackTest`（deep/light 两种底色 + 动画半程/满程 + 后退态），走受控时钟 `mainClock.advanceTimeBy`——只捕 idle 的话倍率恒为 1.0x，看不出「数字在涨」。
- **单路速度与独立路（2026-09-12）**：`onSourceSpeedChange` 的判定是 `allSourcesAsync || coordinator.isSourceDetached(sourceId)`——**独立路在同步档下也是单路速度**（独立只对 seek/循环/纠偏生效而不对速度生效，等于「独立」名不副实，用户报「独立视频的逻辑没有了」）。同步档的同步路调速度=改全局，但必须显式 `coordinator.clearSourceSpeed(sourceId)` 清掉 coordinator 内残留覆盖（`setPlaybackSpeed` 的 `speedFor` 会保留旧覆盖，表现是「改全局速度后某一路卡在旧速度、菜单显示也对不上」）。`onSourceDetach` 必须 `saveSession()`（detachedSources 随会话持久化，不存盘退出即丢）。
- **命名去重（2026-09-11）**：工具栏的「播完回到片头」叫**自动重播**（`autoReplay`，图标 Replay），面板里的 A-B 区间叫**区间循环**（图标 Repeat）——两者都叫「视频循环」时一个名字指两个功能；面板内「同步恢复」只作分组标题，动作按钮叫**恢复对齐**，避免与分组标题及工具栏的恢复图标三名同词。
- **布局模式命名**：`ComparisonDisplayMode` 的四个标签按两个轴组合——基准（逐路排版 ↔ 合成画布切片）× 取景（滚动看全 / 压进一屏 / 裁切 / 整帧），即「滚动 / 同屏 / 裁剪 / 整帧」。旧名「分屏/紧凑同屏/同画布/同画布整帧」互相不成体系（单路时并不分屏、紧凑同屏的差别是能否一屏看全、整帧与分屏的单路整幅同词不同义）。
- **已删除：「缓冲统计」开关（2026-09-11）**：它显示的是每路重缓冲次数/时长，与「覆盖层」开关不同类，且行内拼接重复分辨率导致信息失真。同时删掉 `BufferingStats`、`bufferingStats` 状态与 `ControlPanelLayoutTest` 的注入。**运行日志的 `buffer:end` 行保留**（重缓冲数据仍可从日志取，去掉 count/total 字段，因为累计值只由这一处产出与消费）。
- **标识条与性能条的间隙（2026-09-12）**：徽章自带 `padding(bottom = 10.dp)`、性能条 `Row` 自带 `padding(vertical = 5.dp)`，两者叠加 15dp 空档；上提量 `PerformanceStripOverlapOffset = (-11).dp`（`CompareScreen.kt` 顶层常量，`ComparisonDisplaySurface` 那条路径同样要用），收敛到约 4dp。原为 `-6.dp` 只回收了徽章底 padding，实测视觉间隙 9dp（用户报「两个条间距大」）。`VideoBadgeLayoutTest.stripGapStaysTight` 量真实像素锁 2~6dp 窗口。
- **「独立」标识三态（2026-09-12）**：不再挂进视频标识开关——标识开=并入标识条同一行常显（`● · 1920×1080 · H.264 · 独立`，不随控件显隐）；标识关=跟视频控件一起显隐；非独立路不渲染。判定在 `VideoOverlayPolicy.shouldShowDetachedBadge(isEnabled, detached, controlsVisible)`，有单测。整条徽章走 `animateFloatAsState` 淡入淡出（180ms，减动效 snap），并使 `interactive = enabled && alpha > 0.5f` 防淡出中点到角色弹窗。**裁剪/整帧路径原先根本没传 `detached`**（`ComparisonDisplaySurface` 那条 `VideoMetadataOverlay` 调用），该模式的控件可见性用 `isSelected && zoneControlsVisible`。
- **独立路并入全局 seek 对齐链路（2026-09-12）**：恢复时独立路原先是旁路入口——`seekDetachedSources` 在「全部 READY 之前」就下 seek，而同步路等 `seekTo` 的统一时序；两条 seek 落在不同媒体管线阶段，日志实测独立路比同步路晚 601ms 出画面（11:49：同步 +92ms / 独立 +693ms）。现改 `queueDetachedPositions` 登记 + `dispatchDetachedSeek` 与同步路同拍派发（`seekTo` 内、`updateSeekProgress` 每拍补派未就绪的），并复用同步路同样的 `pause()+seekTo` 定位语义；独立路仍不参与 `updateSeekProgress` 的 settle 判定。**不要在这里补 `pause()`**——恢复时全路本就是暂停态，而 `pause()` 会清 `inFlightSeek/queuedSeek` 把即将派发的 seek 作废。
- **恢复会话时独立路批量落位（2026-09-12）**：`restorePositionAfterReload` 里独立路原先是逐路 `coordinator.seekSource(...)`——而 `seekSource` 每调用一次就把**全体**同步路写进 `lastExplicitSeekAtMs`（显式 seek 后 2 秒不纠偏的窗口），4 路连点等于恢复期间位置循环被整体静默，用户报「点独立播放后退出重进，独立路加载明显变慢」。现改 `coordinator.seekDetachedSources(positions, nowMs)` 一次批量（只记一次时间戳），并有单测锁住「只动独立路、不动同步路、标记保留」。
- **重新加载该路会回写位置（2026-09-11）**：`reloadSource` 只做 stop/setMediaItem/prepare，**原先不记账位置**——参考路归零会把逻辑位置拖回 0（表现为"参考路重载后从头播放"），非参考路被纠偏按逻辑轴 reseek 拉回（表现为"缓冲很久"）。现在重载前记位置、该路 READY 后只 seek 本路（不触发全体 seek），判定抽到 `ReloadRestorePolicy`（含 `targetPositionMs` 的夹取与超窗口放弃）并由 `ReloadRestorePolicyTest` 锁住。
- **工具条滚动位置提升到页面层（2026-09-11）**：面板打开时胶囊整个离开组合（`if (... && !controlDrawerOpen)`），`rememberScrollState()` 若留在 `WorkspaceToolbar` 内部会被重置 → 关闭面板后工具栏回到最左/最上。两条 `ScrollState` 现由 `CompareScreen` 持有并传入。
- **真机踩坑：`ColumnScope.AnimatedVisibility` 陷阱**：`AnimatedVisibility` 放在 `Column` 内且未加限定名时，作用域扩展重载赢过顶层函数，报 "cannot be called in this context with an implicit receiver"。写 `androidx.compose.animation.AnimatedVisibility(...)` 全限定。
- **选择器出现/消失动画只能用权重插值**：`ChoicePillGroup` 是均分行，子项宽度由 `Row` 施加，`AnimatedVisibility(expandHorizontally)` 对它无效（会瞬间出现）。新增选项从 `weightFraction = 0f` 动画到 `1f`，其余项宽度由权重重算自然滑移（`extraOption` + `extraProgress`）。
- **步长自定义值以额外胶囊呈现**：自定义值不在预设里时追加一枚胶囊并占选中态（否则四个预设都不选中，整行看起来"什么都没设"）；出现/消失走上面的权重动画。
- **控制面板「同步」卡（2026-09-12 定稿）**：卡内只有参考路 + 各路偏移行（值 + `‹` `›` + 铅笔）+ 区间循环行（空态 Waves 图标；旗标/终点/加号三键）+ 循环预设列表。**没有「恢复对齐」行**——它与工具栏 `Sync` 键同源（`coordinator.syncRestore` + 清速度 + 回同步档），入口放工具栏、面板不重复（2026-09-12 用户先要求面板删该行，同时确认工具栏那枚必须留着）。**没有「重置采样」行**（原 `onResetPerformance` → `performanceStates.clear()` 已删，性能标识会走自愈窗口）。循环备注默认是一枚**行内铅笔图标钮**（弹 Dialog 编辑），有备注时只显示一行文字、不再有整宽输入框。
- **面板反馈行在同步卡最下层**（`panelMessage`，2026-09-12）：位置 = 循环列表 + 「清除全部预设并退出循环」行**之后**、同步卡闭合之前。三者都试过：插在循环列表中间会把下面的卡整体推下去（用户报「ui 退位」）；移到三张卡之外则折叠态下滑不到（用户报「看不到、还跳出区间循环区域」）。定稿为同步卡最下层——它属循环操作反馈，就近归属；出现时只向下增长，且折叠卡天然限位。字号 `labelSmall`，动作按钮（撤销）走行尾 `TextButton`。
- **控制面板条目归属**：「重置统计」重置的是全局性能/缓冲遥测，放在面板尾部独立一行，不属「画面覆盖」分组（放组内会让人以为只重置覆盖层）；「自定义偏移」是行内图标钮（48dp 触控，图标 18dp），不是文字钮——窄屏要靠省宽度而不是挤文字。
- **面板必须过字阶门**：`ControlPanelLayoutTest` 的 `panelLargeFontFull` / `panelNarrowLargeFontFull` 用 `LocalDensity(fontScale = 2f)` 高屏高整页出图（`panel-font200-full.png` 等）；面板内开关行用 `heightIn(min = 48.dp)` 而非固定 `height(48.dp)`，固定高度会把提示行裁掉一半（字阶放大时已坐实）。
- 播放速度：控制面板「播放与显示 → 速度」滑块 0.5x~2x（4 停），另有「长按快进速度」滑块 2x~8x（默认 2x，持久化 `hold_speed`）；单路 ⋯ 菜单 4 档（0.5x/1x/1.5x/2x），选择即时生效。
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
- **返回预测动效（设置→播放→「返回预测」，默认关）**：单一真源 `navigation/PredictiveBackMotion`，AOSP 跨 Activity 两段式——手势段离场页缩 0.9 + 右移 5%−8dp + 设备真实窗口圆角（`WindowInsets.getRoundedCorner`，API 31+，取不到回退常量），底层 3% 视差 + 恒定 scrim；提交段 450ms 飞出（整页+96dp）且 alpha 前 20% 清零、**换页在动画末尾执行**；跟手曲线 `PathInterpolator(0.1,0.1,0,1)`；取消段 240ms 滑回、不导航不存盘。勿改成纯位移翻页模型（曾试过，已撤回）。
- **落地闪两条真根因（勿再退回）**：① 复位时机——必须**先换页、后复位**；`setPredictiveProgress(0f)` 排在导航之前会把「恢复 identity 的离场页」画上屏幕（`performBack` 携带的 `pause()`/`saveSession()` 慢帧）。② 变换归属——变换只认手势开始时定性的 `predictiveClosingDest`（离场页），不认实时 `page`，否则残留 progress 会错变换刚上台的页面。复位（progress 与 fling 一起，fling 控制离场页 alpha）还须等**换页真正落地**——组合感知到 destination 变化比 commit 晚 31~60ms，抢跑会让离场页停在屏幕上几帧。
- **黑帧定性与预热门控（勿再退回）**：player 的 video surface 在两个 View 之间搬动 = 解码器 flush + 从关键帧重解（暂停态同样），这段是**纯黑 80~150ms**；挪「归还时机」只是把黑帧搬到别处露出，不解决。现契约：① 手势一开始（progress 首次 >0、检查页仍盖着工作区）就 `WorkspaceSurfaceRegistry.reclaimToWorkspace()` 收回表面并逐路重绑；② 提交滑出**起跳前** `awaitWorkspaceWarm`——等工作区每路真渲染出新帧（信号 = `PlaybackPerformanceTracker.lastRenderAtMs()`，上限 `SURFACE_WARM_TIMEOUT_MS=250ms`，超时照常滑出），日志 `flip: warm[fling|leave] ready=… waited=…ms`；③ 非手势离开（返回键/箭头）走 `leaveInspectionWarmed()`，已预热时**同步换页**（走协程会让调用方在换页前复位进度）；④ 手势取消（含提交动画被接管）`reacquireTransient()` 把表面还给检查页瞬态 View，否则页内改冻结位置不再出帧。彻底解（后置）：检查页不持有活表面，进页时逐路 PixelCopy 抓帧显示位图。
- **不上 NavHost（勿再提重构）**：底层页（项目库/工作区）必须常驻组合，PlayerView 表面才能全程不搬迁；NavHost 会真正卸载离场页触发重绑（=黑帧），其返回栈/深链/状态保存本项目全用不到，官方也明说「拦截根 Activity 返回会禁用回桌面动画」。代价是手写方须自己维护「动画跑完→换页→复位」的严格顺序（逐帧状态打 `flip:` 日志便于核对）。

### 数据与构建验证

- REF 唯一性由角色变更、导入确认与会话恢复三处共同维护（恰好一个 REF）；选择新 REF 自动降级旧参考路，角色点击同步更新 sourceRoles 与 referenceSource。
- 会话 codec 追加式演进：新字段追加末尾，旧会话缺字段按默认读；detached 当前位置不跨应用持久化，但 Activity/播放器重建期间保留。
- 会话持久化字段：参考路、偏移、步长、步进模式、音量、每路音量与静音（sourceVolumes/perSourceMuted）、速度、角色、标记、ROI、检查/对齐模式、性能覆盖、视频标识与参数覆盖（videoOverlayEnabled）、高级指标展开、分析目标、闪烁间隔、A-B 循环区间（loopStartMs/loopEndMs）、静音、显示模式、同步/异步档（asyncMode）、工具栏自动循环（autoReplay，随「回到上次播放状态」恢复）；抽屉开关、页面位置、弹窗状态属界面状态，不持久化，也不触发播放器重建、暂停或重新 seek。**已废字段只保留位置槽、不删槽**：`audioSource`（单路出声入口已删）、`liveComparisonMode`（实时闪烁已删）——codec 按索引读写，删槽会让所有已存会话整体错位。
- 步长档位：`InspectionSettings.stepTimeOptionsMs`（5/10/30/60 秒）与 `stepFrameOptions`（1/3/5/10 帧），`stepMs` 默认 5000；FPS 模式按参考路实际帧率算单帧时长（`FrameStepPolicy`）。
- 缩略图：VideoThumbnailReader 最大宽 512 无缓存，HomeScreen 持 LruCache(64) 键 uri。
- 保守播放判定按单帧像素量（3168×1440 这类横竖均低于 3840/2160 的 4K 级必须命中）。
- **真机解码墙（实测）**：3168×1440@30（15.2Mbps）与 1440×3168@60 的 HEVC 多路解码 fps 仅 2.3/1.1 且掉帧 0——多路卡顿源于解码器产不动帧，不是 LoadControl/缓冲配置问题，别往缓冲调参方向修。
- dex 内中文字符串是 Modified UTF-8，`strings` 默认抓不到；核对进包结果用 grep 直接匹配 UTF-8 字节。
- 播放器重建/换源/分析等异步操作必须核对请求代际及 URI、目标、位置等关键状态，防旧结果覆盖当前状态，异常路径完成收尾。

## 缓冲与性能（历史调优沉淀，现行为上文「缓冲参数（2026-09-12 定案）」）

| 配置 | 值 | 依据 / 原因 |
|------|-----|-------------|
| LoadControl `minBuffer`／`maxBuffer` | 10s／50s（保守档 10s／10s） | 见上文「缓冲参数（2026-09-12 定案）」。min＝max 的旧配方是 bursty（装满→耗尽→重装）；maxBuffer 太小放不下一个完整 GOP（720p 常见 2~4s）会无限停滞（官方 issue #4014 + Akamai） |
| LoadControl `bufferForPlayback` | 1s | seek 后快速 READY，配合"统一恢复"提速 |
| LoadControl `bufferForPlaybackAfterRebuffer` | 5s | 重缓冲后多缓冲点再播，避免反复 |
| LoadControl `targetBufferBytes` | 16MB/路 | 多路内存给足（依赖 largeHeap） |
| LoadControl `prioritizeTimeOverSizeThresholds` | true | 装载优先级按时间而非字节，避免多路并发时按大小抢 |
| `ProgressiveMediaSource` 加载检查间隔 | 32KB | 默认 1MB 在并发加载时反应迟钝，官方建议降到 KB 级 |
| 音频渲染 | **恒为全音频**（每路启音轨）+ 每路独立音量：`player.volume = 主音量 × 该路音量`（长按单路喇叭设）；`PlaybackCoordinator.applyAudioSelection` 是多路音频写入的唯一出口，按路记录已下发的音轨开关与目标音量，值未变即跳过（恢复会话会连环调用它十余次，不去重则 6ms 内下发 56 次）。**两个绕过去重的直写入口 `setAudioRenderingDisabledForSync`（长按变速，只同步集合）/ `setAudioRenderingDisabled`（单路）各自的调用方负责 `appliedAudioRendering.clear()`**——本地图未清则之后 `applyAudioSelection` 会误判「值未变」而不恢复音轨（历史真机现象：长按变速后音轨渲染回不来）。**单路出声（只让某一路出声）的选择入口已于 2026-09-14 整体删除**：它原本有工具栏/控制面板的「音频源」下拉，md3-live 重构时丢了消费点，`audioSource` 与 `onAudioSourceChange` 在 `CompareScreen` 仅剩声明、零消费，而 coordinator 却仍按它把所有非选中路静音。`ComparisonSession.audioSource` 的**位置槽保留**（第 5 位，删掉会让老存档整体错位），恒写 `"all"`，音轨恒开。 | **真机风险**：多路 AudioTrack 写回压会阻塞播放器 → 缓冲；G17 备好回退预案「仅参考路出声」 |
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

**运行日志 = 应用内手动开关（设置→诊断），与构建类型无关，纯手机可导出（不需 adb）**。基标：`RuntimeLog`（内存环形缓冲 CAP=2000 + 异步落盘 filesDir/runtime.log）。标记命名：`player:`(playbackState,来自 Listener)、`players:rebuildAll`、`buffer:start/end`(显式缓冲，附 `spinner`=转圈可见 `seekAligned`=seek对齐，同转圈策略同源；顺带 `dec=`硬软解/解码器/fps/lost；重缓冲累计次数已随面板开关删除)、`bitrate:`(码率 READY 触发一次)、`coord:`(onDiagnostic drift/reseek)、`hb pos=…|rN:state硬软fps(src:帧率)`(2.5s 心跳，画解码墙时间线，替代无电脑时的 logcat)、`frame ui=…fps disp=…Hz slow=`+`frame-gap`(帧耗时分布与跨空洞帧)、`recomp`、`display:`、`hot`(主线程栈采样)、`pv:`(表面重绑/归还)、`flip:`(页面过渡逐帧)、`crop:`、`hold`/`hold-end`、`resume:seekTo`、`activity:configChange`、`MARK:`(手动打点)。**无电脑时的采集**：READ_LOGS 普通应用拿不到，采集面 = 运行日志 **+ 自建应用内探针**（采样器/计数/计时），日志是默认通道而非唯一通道；解码墙靠 `hb`/`buffer` 的 fps 下降推断；性能/卡顿类问题优先自建探针取直接读数，别只用加日志行堆轮次。现有探针：`FrameJankSampler`（帧耗时分布/刷新率/慢帧归属）、`MainThreadSampler`（主线程栈采样热点）、`RecompositionProbe`（重组计数与布局耗时）。

## 构建与测试

> `--max-workers=2` 的含义：本机 1.9G 内存下限制 **Gradle 同时跑的任务数**，防止 `mergeExtDex` 这类任务并发叠加被静默中断。它**只约束 Gradle 构建/测试命令**，与 agent 发几条 bash 调用、读几个文件无关（见「环境注意事项 → `--max-workers=2` 是防并发构建任务」）。**不要把两个 Gradle 命令并发跑**（两个 daemon 叠加会重新触发 OOM）。

```bash
# **日常真机开发 / 性能验证（默认用它）**：非 debuggable（= release 的 AOT 路径与 baseline profile）
#   + 不混淆（类名保留，MainThreadSampler 的 `hot` 行与栈追踪可用）
./gradlew assemblePerf -PtargetAbi=arm64-v8a --max-workers=2

# 仅在确实需要 debuggable 时才用（附加 JDWP 调试器 / `adb shell run-as` 读应用文件）；
#   debuggable=true，性能读数失真，不得据此判断卡顿
./gradlew assembleQuick -PtargetAbi=arm64-v8a --max-workers=2

# 交付分发（压缩 + 资源收缩，最终产物；R8 后类名被重命名，追不了栈）
./gradlew assembleRelease -PtargetAbi=arm64-v8a --max-workers=2

# 单元测试（一律用它，**不要**再跑 testQuickUnitTest）
#   实测 testDebugUnitTest 是 testQuickUnitTest 的严格超集（76 类 ⊇ 65 类，
#   comm 差集为空）且耗时几乎相同（都卡在编译那 ~30s）——两个都跑是纯浪费。
./gradlew testDebugUnitTest --max-workers=2

# ⚠️ 上面的 testQuickUnitTest 已废弃。曾在本会话被调用 98 次 ≈ 50 分钟纯浪费。
#   旧的「JVM 单测用 testQuickUnitTest」指引本身就是错的：src/test/ 是变体无关的，
#   两个变体都会跑它，差别只在 testDebug/ 那 10 个渲染类。

# 重组可跳过性报告（无需真机）：产出 app/build/compose_compiler/
# 看 app_quick-composables.txt：`restartable skippable` 后面列出的 unstable/unused 参数
./gradlew compileQuickKotlin --max-workers=2 --rerun-tasks

# 离线出图（无需真机）：控制面板/工具条等 Compose 组件渲染成 png，出图在 app/build/roborazzi/
# ⚠ 必须用 **debug** 变体：只有 debug 才带 ui-test-manifest 的 ComponentActivity；
#   用 testQuickUnitTest 会报「Unable to resolve activity for Intent … ComponentActivity」
./gradlew testDebugUnitTest --tests "*ControlPanelLayoutTest*" --max-workers=2 -Proborazzi.test.record=true
```

> **测试分层纪律（2026-09-13）**：出图（给眼睛看）与门（给机器判）分开，不得混写。
> - **出图**：`PreviewRenderTest`（无断言的统一出图入口，一个类、切场景状态出多张；**每个测试只能调一次 `setContent`**，第二次抛 `Cannot call setContent twice per test`）。跑法 `--tests "*PreviewRenderTest*" -Proborazzi.test.record=true`，不进常规轮。
> - **门**：必须能失败。量真实像素的几何约束走 `VideoBadgeLayoutTest`（改坏常量会红）、行/位判定走 `DetachedBadgeRowTest`（改回旧形态实测 73px 红）。**判据要选能区分两态的**——「纵向范围相交」分不出「同一行」与「上下两行」因为上提量让它们本就相交，必须用纵向**中心距**。
> - 🚫 不新增「只出图、零断言」的 `@Test`；也**不要**把能机器判的约束只写在注释里。
> - 🚫 能用编译器强制的（漏传必传参数 → 编译失败）不再写源码字符串扫描测试（`GesturePlumbingTest` 已按此删除）。
> - 源码字符串扫描门只保留编译器管不到的：接线是否传参（`BrightnessWiringTest`/`GestureSettingsWiringTest`）、同一判定是否只有一份实现（`VideoOverlayPolicyResolveTest.overlayDecisionHasSingleImplementation`）。
> - **透传参数门（`GesturePlumbingTest.transitValuesHaveNoDefault`）的定位要看清**：它查的是「默认值有没有被加回来」，**不是**「有没有漏传」。三态：① 有人加回默认值 → 门红；② 中间层漏传、参数已无默认值 → 编译器报错；③ 中间层漏传、参数**有**默认值 → 静默失效（`gestures` 就是这么失效六轮）。门的作用是消灭第 ③ 态（保住编译期兜底不被削弱），名单按缺陷类选：链上「≥2 层声明 + 函数体内按名转发」的值参数（`overlayOpacity` 5 层、`blinkIntervalMs` 4 层、`resizeMode` 5 层、`gestures` 6 层）。
> - ⚠️ **反向验证必须确认测试真的跑了**：`BUILD FAILED` 可能是编译错（改装错误）而非门红，看 `app/build/test-results/.../TEST-*.xml` 里的 `<failure message=...>` 是否为自己那条断言。另：**别用 `git checkout <file>` 还原实验用的临时改动**——它会把该文件正在做的真实改动一起丢掉（本轮踩过，CDS 的改动被清空后重做一遍）。用 `cp` 备份/还原。

> **本机无设备时的离线视觉通道**：Roborazzi（Robolectric NATIVE 图形）能把 Compose 组件真渲染成 png（`app/src/testDebug/java/.../ControlPanelLayoutTest.kt`，含 390dp/320dp 两档）。改面板结构/字号/间距后先在这里出图用眼睛比，不必装包看真机。注意非 Compose 依赖要挡：面板测试用 `Proxy` 造了一个假 `Player`（只读 id/角色/元数据，不解码）。
>
> 其他离线通道：Compose 编译器报告（是否每拍重组）、`RecompositionProbe` 运行期计时、`testDebugUnitTest` 里的纯逻辑单测。

产物：`app/build/outputs/apk/perf/`（**日常开发默认**）、`.../quick/`（需 debuggable 时）、`.../release/`（分发），文件名均形如 `app-arm64-v8a-<变体>.apk`。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则构建全部 ABI + 通用包，仅用于最终分发。

**变体取舍（实测，2026-09-11）**：

| 变体 | `debuggable` | baseline.prof | R8 | 全量构建 | 增量（改 1 个 .kt） | 用途 |
|---|---|---|---|---|---|---|
| `perf` | **false** | 有 | 关 | 2m41s | 70s | **日常开发 + 性能验证 + 追栈** |
| `quick` | **true** | 无 | 关 | 2m40s | 31s | 仅需 debuggable 时 |
| `release` | false | 有 | 开 | 6m05s | 更久 | 分发 |

> `perf` 是 `initWith(release)` 后关 `isMinifyEnabled`/`isShrinkResources`，因此继承 release 的 **非 debuggable**（ART 走 AOT + 安装期 dexopt）与 **baseline profile**（`assets/dexopt/baseline.prof`）——这两项就是 release 流畅的原因，`quick` 两者都没有，界面响应慢 2~4 倍。
>
> **`perf` 与 `quick` 只差一句 `android:debuggable`（已逐个核对）**：代码零处 `BuildConfig.DEBUG`、零处 `FLAG_DEBUGGABLE`/`isDebuggable`，两变体 manifest 只差 `debuggable="true"` 一行；诊断能力在 perf 上全部可用，代价只有附加 JDWP、`adb shell run-as`、AS profiler 三样（均不属本项目工作流）。

**交付前验证**：告知 APK 可下载前，必须 `--rerun-tasks` 强制全量重建，再验证产物真的包含新代码——Gradle 增量缓存可能跳过重编译产出旧包。

> ⚠ **不要用 APK 的 MD5 判断新旧**（2026-09-11 实测）：同一个源码连跑两次 `assemblePerf --rerun-tasks`，APK MD5 分别是 `822774bf…` 与 `7357e1d4…`，而**内部三个 dex 的 MD5 逐字节一致**——APK 的差异只来自打包时间戳与签名块。拿 APK MD5 对比只会永远报「变了」，等于没查。
>
> **可靠做法（按产物类型选）**：
> - 非混淆包（`perf` / `quick`）：`unzip -o -q <apk> "classes*.dex"` 后 `grep -la "<本轮新类或方法名>" classes*.dex`，或比对 dex 的 MD5；
> - `release`（R8 重命名，dex 里没有原名）：查 `app/build/outputs/mapping/release/mapping.txt` 里是否出现本轮新类/新方法名。
> - 应用侧还有一层保险：设置 → 关于 → 版本 / 日志头已带构建变体（如 `0.1.0 · perf`）。

⚠ **性能类结论一律以 `perf`/`release` 包为准**：`quick` 是 debuggable 构建，用它读 `frame ui=` 判卡顿会得到失真结论（本项目曾据此追了多轮）。

## 已结案的真机调查（勿重开）

**滑动卡顿根因 = 全部真机验证都在可调试包上做**：`quick` 是 `initWith(debug)`，debuggable 包 ART 只 JIT、Compose 带源码信息，界面普遍慢 2~4 倍；用户报的设置页/控制面板/工具栏换 `perf`/`release` 后均流畅。

**已排除项（勿重开）**：视频层与视频表面（无会话开设置一样卡）、探针自身（关日志一样卡）、`LazyColumn` 惰性容器（改 `Column+verticalScroll` 手感无变化，改动本身有效）、每拍重组（`recomp` 行整段消失）、我方 `onGloballyPositioned`（`coords avg=0.1~0.3ms`/窗）、无障碍语义机器（占滑动段 9~11%，差额无证据）。

**仍成立但优先级落底**：滑动时主线程样本集中在跨图层坐标查询族（`updateMatrix`/`mapBounds`，静置 0%、滑动 29~44%），发起者未定，疑为 debug 构建产物。要用非混淆包取 `hot` 三段链第二段才能定位。

**未再验证的离线线索**：M3 1.3.1 的 `SegmentedButton` 用了三种昂贵手段——`IntrinsicSize.Min` 内在测量、每子项两趟 measure、每按钮一个 `Animatable`；控制面板 4 个分段行、设置页 3 个。我方代码零处 `IntrinsicSize`（已 grep）。

**构建产物相关的三条硬事实**：

- 首次装 `perf`/`release` 头几次启动偏慢（安装期 dexopt + baseline profile 后台落地），跑过一两次再评价手感。
- `release`（R8）下 `hot` 行不输出——`MainThreadSampler` 按类名前缀过滤，R8 把应用类与 Compose 内部类都重命名了；`frame`/`recomp`/`hb`/`coord`/`buffer:`/`a11y:` 照常。**这是 `perf` 变体存在的理由**（非 debuggable 且不混淆）。
- 日志别放 `app/build/outputs/apk/<变体>/`——`assemble* --rerun-tasks` 会清空该目录。放 `/root/runtime-logs/`。覆盖安装（变体间同 applicationId、同 debug 签名）不丢会话与偏好。

## 环境注意事项（踩过的坑）

- **项目路径**：`/root/项目/video-compare`（2026-08-04 从 `video-compare-src/` 移出）。
- **内存与构建**：本机内存仅 1.9G（`MemTotal: 2014856 kB`），曾出现 `Gradle build daemon disappeared unexpectedly`（被 OOM 杀掉）。已处理：4G swap（`/swapfile`，2026-09-11 从 2G 扩；fstab 项不变，`swapoff -a && swapon -a` 可重挂）+ `gradle.properties` 限制 Gradle daemon `-Xmx1024m`、Kotlin daemon `-Xmx768m`。**`--max-workers=2` 只属于 Gradle 构建/测试命令，不约束 agent 的只读操作**——读文件、grep、git 查询等不依赖 Gradle、不吃内存的探查可以一次并发多条（全局规则：可并发的独立只读任务合并同轮）。内存充足的环境可把 daemon 调回 1536m。
- **`--max-workers=2` 是防并发构建任务，不是防并发命令**（2026-09-14 澄清）：Gradle 默认按 CPU 核数起 worker，本机 1.9G 内存在 worker 并发叠加时会在 `mergeExtDexQuick` 阶段被静默中断（无 `BUILD SUCCESSFUL`、APK 摘要不变）。加 `--max-workers=2` 把同时跑的 Gradle 任务压到 2 个——**它对「agent 一次发几条 bash」没有任何约束力**，把两者混为一谈会白白多耗轮次（2026-09-14 实测：整轮审查每轮只发 2 条调用，用户直接指出）。同时**不要并发跑两个 Gradle 命令**（两个 daemon 叠加会重新触发 OOM）。
- **`--max-workers=2` 在本机等于默认值（2026-09-14 实测）**：`nproc = 2`、`Runtime.availableProcessors() = 2`（无 cgroup CPU 配额），用 `gradle.startParameter.maxWorkerCount` 探针实测：不传参 -> 2；`--max-workers=1/2/4/8` -> 1/2/4/8。所以这个参数在这台机器上**是防御性显式声明**（换个多核机器或容器、或有人改了 `gradle.properties` 时才有实际约束），保留它的理由是「不依赖环境默认值」，不是为了压到比默认更低。
- **「内存不足」先查残留 daemon，别急着调参数**（2026-09-14 实测）：看到 `free -h` 可用内存只剩两三百兆就下调构建参数是**误诊**。实测证据：构建后 `free -h` 显示 `available 303M`、`Swap used 3.4G`，`./gradlew --stop && pkill -f KotlinCompileDaemon` 之后同一台机器变成 `available 1.2G`、`Swap used 1.0G`——差额全是**自己构建留下的 Gradle/Kotlin daemon**（单个 daemon 常驻 806MB，swap 里还压着 2.4GB）。所以：构建结束后若要继续做别的事、或下一次构建前怀疑内存紧张，**先 `./gradlew --stop` 再 `pkill -f KotlinCompileDaemon`**（注意：这会连带杀掉其他会话正在用的 daemon，只在确实需要时做）。
- **`free -h` 的 `available` 才是可用内存，`MemFree` 不是**：本机 `Cached` 常年 300~400M，`MemFree` 显示 88M 看着吓人其实可用（2026-09-14：`MemFree 88M` 而 `MemAvailable 303M`）。判断"够不够跑构建"看 `available` 与 `SwapFree` 两项。
- **不要把两个 `--rerun-tasks` 任务并进一次 Gradle 调用**（2026-09-11 实测）：`./gradlew testDebugUnitTest assemblePerf --rerun-tasks` 会在 `compilePerfKotlin` 阶段抛 `java.lang.OutOfMemoryError: Java heap space`（Kotlin daemon 768m 不够同时供两个变体编译），报错形态是「Compilation error. See log for more details」，需加 `2>&1 | grep -E "^e: "` 才看得到真实原因。**改为分两条命令跑即稳定通过**（各自 1m23s / 2m53s）。
- **构建输出重定向到文件后 grep，不要为读报错重跑构建**（2026-09-11 教训）：本机一次 `--rerun-tasks` 全量构建 **2m40s~3m15s**，同一轮里为换 grep 模式连跑 3 次同一个失败构建，白烧约 7.5 分钟。正确做法：`./gradlew ... > /tmp/build.log 2>&1` 跑一次，之后对文件反复 grep。**`--rerun-tasks` 只在交付/验证产物时用**；日常改代码用增量构建（约 70s），不要为了「看会不会崩」反复全量重建。
- **SDK 路径**：Android SDK 在 `/opt/android-sdk`（platform-36 + build-tools 35.0.0 + platform-tools），环境变量写在 `/etc/profile.d/android-env.sh`（`JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT`）。新终端需 `source /etc/profile.d/android-env.sh`。

## 开发约定

- **日常节奏**：装 `perf` 验手感与性能（非 debuggable、`hot` 行可用）→ 跑 `testDebugUnitTest` 验逻辑（**不要**再跑已废弃的 `testQuickUnitTest`）→ 改 UI 结构/字号/间距用 `--tests "*PreviewRenderTest*"` 出图核对；`quick` 只在确需 debuggable 时才装。详见「构建与测试」。
- 播放连续性、缓冲提示、ROI 手势、主题切换、能力告警、多路渲染必须真机确认，不能仅凭构建成功宣称完成。

