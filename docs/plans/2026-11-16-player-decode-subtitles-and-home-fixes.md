# 2026-11-16 4K 黑屏取证 · 字幕 · 首页九项反馈（定稿）

> 定稿于独立评审之后。评审方指出的 7 处事实/机制错误已逐条核实并采纳；我保留的 2 处原判断在 §0.2 说明理由。
> 本文件是**施工方案**，落码后结论搬进 `docs/design-log.md`。

## 0. 评审判定摘要（已核实的纠正）

| 我原来的写法 | 核实结果 | 依据 |
|---|---|---|
| 「全仓没有 `onPlayerError`」 | **错**。多路工作区（`MainActivityPlayers.kt:450-460`）与 `:thumb`（`ThumbnailService.kt:228-230`）都有；只有**单播播放页**这条缺 | 实测 grep |
| 「`codecs=null` ⇒ CodecPrivate 可能缺失」 | **过度推断**，撤回。`codecs-string` 是可选键；Matroska 宽高不依赖 avcC | `VideoMetadata.kt:120-150` |
| 「`findDecoderForFormat` 做能力预检并据此阻断/提示」 | **不成立**。`ALL_CODECS` 含软解，对 `video/avc` 恒真；仓里只拿它判 DV | `VideoMetadata.kt:203`、`VideoPlaybackDecision.kt` |
| 「§D 闪一下是 `SizeTransform`」 | **错**。两个分支都是 `Row(fillMaxSize)`，容器尺寸恒定 → `SizeTransform` 是空操作 | `HomeScreen.kt:1302-1340` |
| 「§H 修法：`topInset = 0.dp` 或横幅进列表」 | **两条都不对**。正解是补形参按需传（KDoc 早就写明），搬横幅会丢两个出口 | `VideoLibraryTab.kt:1478-1493` |
| 「§I 三态槽进共用件」 | **不行**。全部会话页无三态/无搜索/无滚动感知，抽进去等于装死状态 | `HomeScreen.kt:1924-1970` |
| 「§I 的门用 `topBarGlassRecorder(` 计数」 | **弱于现有门**，改为逐串断言 | `TopBarGlassWiringTest.kt:28-58` |

两处我保留原判断（附理由）：

- **§B 的字幕主线路仍按用户决定走 libass 立项**。评审建议「先用 media3 `SsaParser` 自绘覆盖层、libass 只在它不合格时再上」，但用户 2026-11-16 已明确「直接立项 libass」。故方案取：**先修黑底（今天就能交付）→ 再跑 S0 取证确认这条轨是 ASS 且能拿到 header → 建 libass 链**；评审提到的 `SsaParser` 作为 S0 的对照物（用来验证「我们能不能拿到 header/style」），不作为替代终态。
- **§C 不动 `AnimatedContent` 换成自建 pager**（评审点：先测再改）。采纳「先测」，但把 pager 明确写为**测出「中断跳变」时的既定修法**，而不是含糊的备选 —— 因为 `snapForDestination` 那套「猜方向」在任意时刻重定向时必然正确性不足，这一条与是否测得无关。

## 1. 事情清单与定案

| # | 事项 | 定案 |
|---|---|---|
| A | 4K MKV 黑屏（从头也黑）+ 缩略图取不到 | 先取证（三处读数），再按读数定性；不给猜测性用户提示 |
| B | 字幕黑底 / 要「与 Only Player 看齐」 | ①今天修黑底；②S0 取证；③libass 立项（S1–S3） |
| C | tab 连按两次第二次更快 | 先仪器化（记录 + 预热），确认为中断跳变则改连续索引 pager |
| D | 选择态底栏标题闪 | 取消 M3 chip 的选中色动画 + 定宽；门锁宽度稳定 |
| E | 调参面板占满屏 | 复用 `BottomPanel`（加 `dim`/`bottomAligned`），限高 + 贴底 |
| F | 纯黑缩略图被当成功 | 逐档校验 + 黑图兜底 + 不缓存黑图 + 像素采样在 IO |
| G | 树形收回错位 | 以 `firstVisibleItemIndex + firstVisibleItemScrollOffset` 为锚，`firstOrNull`，折叠帧不挂 `animateItem` |
| H | 间距过大 + 「模糊失效」 | 间距：`FolderOverview`/`FolderTreeList` 补 `topInset` 形参；模糊：横幅改**覆盖层**、列表回到整页高，内容重新从带子下穿过 |
| I | 全部会话 / 设置二级页无模糊 | 只抽「chrome」：`HomeTopBarBand(height, statusBarInset, backdrop, content)`；三态槽留在首页；另两页各自改成「列表从带子下穿过」的结构 |

## A. 4K 黑屏：先取证，再定性

### A1 三处读数（本批先做，约 30 行，不碰布局）

1. `app/src/main/java/com/guanlan/compare/MainActivityPlayer.kt:152-171` 的 `prog:live` 行补 `state=`/`pwr=`/`buf=`（`player.playbackState`/`playWhenReady`/`bufferedPosition`）——采样器每秒已在跑，零新增成本，下一次复现即可三分类（IDLE(error) / BUFFERING 卡住 / paused）。
2. `app/src/main/java/com/guanlan/compare/MainActivityPlayer.kt:406` 的 `playerQueueListener` 补 `onPlayerError(error: PlaybackException)`（照抄 `MainActivityPlayers.kt:450-460`：`errorCodeName` + `message` + `crashReporter.record` + 一个用户可见出口），补 `onPlaybackStateChanged` 在 IDLE/BUFFERING/READY/ENDED **变化时**打一行（现在只在 ENDED 打）。
3. 解码器级读数只有真播放器拿得到 → 在 `app/src/main/java/com/guanlan/compare/feature/player/PlaybackService.kt` 持有的 `ExoPlayer` 上挂 `AnalyticsListener`：`onVideoDecoderInitialized` / `onVideoInputFormatChanged` / `onAudioInputFormatChanged`（打 `decoderName`、`initializationDurationMs`、codec string/profile/level/尺寸）。

### A2 定性与出口（拿到读数之后才做）

- 判据表：`state=IDLE` 且 `play:error code=ERROR_CODE_DECODING_*` → 解码器/格式；`state=BUFFERING` 且 `buf` 不涨、`pos` 不动 → 数据源/读取；`state=READY` 但 `onRenderedFirstFrame` 不来 → 表面/渲染。
- 出口文案必须由读数生成（`本机解码器拒绝该流（ERROR_CODE_DECODING_FORMAT_UNSUPPORTED）` 这类），**禁止**在读数缺失时给「不支持 4K」这种猜测结论。
- 看门狗：5 s 内 `currentPosition` 未变**且** `playbackState != READY` → 提示 + 「用系统播放器打开 / 只播音频 / 导出日志」三个动作。
- **能力预检只进日志**：`MediaCodecInfo.VideoCapabilities`（`isSizeSupported`/`getSupportedHeightsFor`）打一行，不做阻断（`findDecoderForFormat` 对 `video/avc` 恒真、对软解恒真）。
- 另修一处叙述不一致：`app/src/main/java/com/guanlan/compare/playback/DecoderMode.kt:12` 的 KDoc 称 `HARDWARE` 档「硬解优先、软解兜底」，但全仓没有 `setEnableDecoderFallback`（`DecoderMode.kt:77-104`）→ 二选一：补 `setEnableDecoderFallback(mode.allowsSoftware)`，或改 KDoc。**本方案取补开关**（否则「仅硬解」与「自动」两档在硬解 init 失败时行为相同，档位就是假的）。

## B. 字幕

- **B0（今天交付）**：`app/src/main/java/com/guanlan/compare/feature/player/PlayerScreen.kt:519-524` 的 `PlayerView` 取 `subtitleView` 后设 `CaptionStyleCompat(WHITE, TRANSPARENT, TRANSPARENT, EDGE_TYPE_OUTLINE, BLACK, null)` + `setApplyEmbeddedStyles(true)` + `setApplyEmbeddedFontSizes(true)`。这一行直接消掉「白字黑底、颜色被覆盖」（media3 的 `CaptionStyleCompat.DEFAULT` 背景就是不透明黑）。
- **B0.5**：`meta:ok` 行补每条轨的 `mime=`、`initData=` 长度（现在只有视频轨一条汇总），用来回答「这支文件到底有没有字幕轨、是不是 `text/x-ssa`」——日志里 `tracks=2` 说明**4K 那支没有字幕轨**，字幕问题是另一批文件，取证要落在对的文件上。
- **B1（S0 取证 spike，只读）**：用 media3 的 `MatroskaExtractor` + `DefaultSubtitleParserFactory`（1.11.1 自带 `SsaParser`/`SsaStyle`/`SsaDialogueFormat`）读一支番剧，打印：轨 mime、`Format.initializationData` 长度、`[Script Info]`/`[V4+ Styles]` 行数、3 条 `SsaDialogueFormat` 的字段。**这决定 libass 的输入怎么拿**（能拿到 header 就不必自写 Matroska 解析）。
- **B2（S1 构建链）**：`externalNativeBuild` + CMake + 预编译 libass/freetype/harfbuzz；版本写进 `gradle/libs.versions.toml`（唯一真源）；`abiFilters` 与 `targetAbi` 四档的关系、包体预算、NDK 版本一并落进 `docs/rules-build.md`。
- **B3（S2 渲染）**：`ass_library_init`/`ass_renderer_init`/`ass_set_frame_size`（用**视频显示矩形**，不是屏幕）/`ass_set_pixel_aspect`/`ass_set_fonts`（字体提供者读 `/system/fonts`）/逐帧 `ass_render_frame` → RGBA → Compose 覆盖层（复用 `VideoBadgeLayout` 那套 letterbox 矩形数学）。
- **B4（S3 同步与回退）**：位置驱动（复用 `prog:live` 采样）、seek/变速/暂停重排；设置页「字幕：系统 / libass（实验）」；非 ASS 轨或 libass 失败 → 自动回退 B0 的样式。**退出条件**：libass 上线后若 B0 那行仍是唯一回退路径则保留，若与 libass 冲突则删掉 `setCaptionStyle` 并记录。

## C. tab 二次加快：先测，再按结论改

- **C1 仪器化**：`HomeScreen.kt` 的 `switchTab` 记 `nanoTime`，在目标页首次布局（`Modifier.onGloballyPositioned` 一次）打 `glass:tab=… switchMs=…`；同时把「首次组合成本」与「中断」分开：日志带上 `retargeted=`（`destination` 是否在动画中变化）。
- **C2 若为首次组合成本**：预热目标页（复用 `HomeScreen.kt:718-723` 设置页那套 `Box(size(0.dp))` + `SideEffect` 手法），让两次一样快。
- **C3 若为中断跳变**：按既定修法换**连续索引 + `Animatable`**（`pageIndex.animateTo(target.ordinal)`，绘制在 `(i - index) * width`，只画相邻两页），`snapForDestination` 降级为「只决定是否 snap」。代价清单：`SaveableStateHolder` 逐页、`clipToBounds` 两层不透明底、减动效 `snap()`、`HomeShellWiringMotionTest` 里 `label = "homeTabContent"` 一类的断言要重写。
- **区分设计路径**：`switchTab` 里 `wasOverlayOpen`（从「全部会话/收藏路径」回来）本来就是 `snap`，用户报的「第二次更快」若落在这条路上属设计行为，C1 的日志要能区分。

## D. 选择态底栏闪：先摘掉 chip 的选中色动画

三个候选原因，按成本从低到高处理：

1. `SelectionDock.kt` 里 `InputChip(selected = true)` 用 M3 的选中颜色动画 —— 首次组合时从「未选中色」动到「选中色」，就是一眼「闪」。**改为显式 `InputChipDefaults.inputChipColors(...)`（selected 与 unselected 同色）或直接自绘胶囊**。
2. `Modifier.widthIn(max = 132.dp)` → `width(132.dp)`（定宽），消除换内容时的横向重排。
3. 若仍闪 → 录屏逐帧比对（判据：相邻帧 chip 左缘位移 ≤ 1px、背景色差 ≤ 2/255）。

门：Compose 测试里进选择态后推进时钟，断言 chip 宽度与颜色在 3 个采样点一致（`onGloballyPositioned` + `getBoundsInRoot`）。

## E. 调参面板：复用 `BottomPanel`，不新造外壳

- `app/src/main/java/com/guanlan/compare/ui/glass/BottomPanel.kt` 已支持 `maxHeight`（自适应上限档）与遮罩强度（`Scrim.Modal`）。**加两个参数**：`dim: Float = Scrim.Modal`（真机调参要能看见顶栏 → 传 `0f`）、`bottomAligned: Boolean = false`（调参面板贴底，避免盖住顶栏）。
- `TopBarGlassTuningSheet` 改为 `BottomPanel(title = "顶栏玻璃（临时）", dim = 0f, bottomAligned = true, maxHeight = 0.45 * 屏高)`，内容保持 `verticalScroll`；`FLAG_DIM_BEHIND` 那段 `DisposableEffect` 一起搬进 `BottomPanel`（否则「不要暗压」会复发）。
- 高度依据 `TopBarGlassHeight + statusBarInset`，**不写死 64dp**（`HomeScreen.kt:846/905`）。

## F. 纯黑缩略图：逐档优先，黑图兜底

在 `app/src/main/java/com/guanlan/compare/media/library/LibraryThumbnailCache.kt` 的 `loadLibraryThumbnail` 内：

- 把 `artworkTier() ?: systemTier()` 拆开，逐档取，**记录第一个非空但判黑的结果**（`blackFallback`），继续下一档；全部走完 `return 可用结果 ?: blackFallback`（与 `ThumbnailFrameSelection` 的「都不达标也别返回 null」同一哲学，避免把「首页黑场」的视频变成永久无图）。
- 只对**抓帧档**强制亮度门（从视频里取的帧才该重取）；artwork/system 只做「降级优先」。
- 判黑的图**不写缓存**；`getPixels` 在 `Dispatchers.IO` 上算（核 `VideoLibraryTab.kt:1279` 的调度器）。
- 同步改既有门：`LibraryThumbnailChainTest`、`LibraryThumbnailFallbackTest`。

## G. 树形收回错位：锚 `firstVisibleItem*`，不用被点行的 offset

- `FolderTreeList` 的折叠动作里：先取 `listState.firstVisibleItemIndex` / `firstVisibleItemScrollOffset`，折叠后 `listState.requestScrollToItem(index, offset)`（foundation 1.12.0 有该 API，非 suspend、下一测量生效）。
- 被点的那一行可能根本不在视口内 → 用 `firstOrNull` + 兜底，不写 `visibleItemsInfo.first {}`（会抛 `NoSuchElementException`）。
- 折叠那一帧 `animateItem()` 不挂（沿用文件里 `reducedMotion` 的既有开关思路），避免「先按旧位置动一帧再被拽回」。

## H. 间距与「模糊失效」

- **间距**（真 bug，同模式漏实例）：`FolderOverview`（`VideoLibraryTab.kt:976-987`）与 `FolderTreeList`（`FolderTreeList.kt:69`）补 `topInset: Dp` 形参，调用点按 FLAT 同一口径传 `if (state.partialAccess || state.indexHidden) 0.dp else LocalTopBarInset.current`。
- **「模糊失效」**（结构问题）：横幅现在是 `Column` 里的固定块，列表被压在它下面 → 任何行都到不了玻璃带下方，`topBarGlassRecorder` 只能采样到页面底色。改法：横幅改为 **覆盖层**（`Box` 叠在列表上、自带不透明底），列表恢复整页高度、`contentPadding.top = inset + 横幅高`。这样滚动时行会从横幅**和**玻璃带下方穿过，模糊有内容可采样，两个出口也仍在屏上。
- 若用户认为「横幅应当跟着滚走」，再改成 `item(0)`（会丢出口可达性，需明确取舍）。

## I. 顶栏 chrome 抽取（只抽 chrome）

- 新增 `app/src/main/java/com/guanlan/compare/ui/glass/HomeTopBarBand.kt`：`internal fun HomeTopBarBand(statusBarInset: Dp, backdrop: Backdrop?, tuning: TopBarGlassTuning, alpha: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit)` —— 只含「高度 + 状态栏 inset + 软边遮罩 + 玻璃面 + 内容槽」。**三态槽、搜索框、长按手势留在首页**。
- 三处接入：首页（替换现有带子块）、`SettingsDialog.kt` 的 `SettingsLayer`（`Scaffold.topBar` 槽 → 带子；`←` 进内容槽；`Scaffold(contentWindowInsets = 0)` 保留）、`SessionListSheet`（`HomeScreen.kt:1924-1970` 的 M3 `TopAppBar` → 带子 + 自己的返回按钮，返回仍由外层宿主承担）。
- 后两页还需要「列表从带子下穿过」的结构改造（各自 `LazyColumn` 全高 + `contentPadding.top = inset`），这是它们没有模糊的直接原因。
- 门：逐处断言（沿用 `TopBarGlassWiringTest:28-58` 的形态）——三处都含 `HomeTopBarBand(`、`androidx.compose.material3.TopAppBar(` 只在 `HomeTopBar`/`HomeTopBarBand` 内、`LocalTopBarInset provides` 与 `top = 8.dp + topInset` 不变。

## 执行顺序

- **P0（取证 + 一行修复）**：A1 三处读数、B0 字幕黑底、B0.5 轨 mime 日志、`DecoderMode` 的 fallback 开关（或改 KDoc）。
- **P1（UI 十条，文件互不重叠，可并行）**：F（缩略图）、G+H（视频库布局）、D+E（底栏 chip 与调参面板）、C1（转场仪器化，主会话）。
- **P2（结构）**：C2/C3（先看 C1 读数）、I（抽 chrome）、B1→B4（libass）。
- **收尾**：相关门 → 收尾全量单测（每阶段最多一次）→ 320/390 dp 与 200% 出图 → 只出一个包。

## 并行分工

| 执行体 | 文件 | 交付 | 验证 |
|---|---|---|---|
| A（子代理） | `media/library/LibraryThumbnailCache.kt`、同目录两个测试 | §F | 新门 3 例 + 反向验证（删亮度门必红） |
| B（子代理） | `feature/home/VideoLibraryTab.kt`、`feature/home/FolderTreeList.kt` | §G、§H | 源码门 + `requestScrollToItem` 行为门 + 出图 |
| C（子代理） | `feature/home/TopBarGlassTuningSheet.kt`、`feature/home/SelectionDock.kt`、`ui/glass/BottomPanel.kt` | §D、§E | 门 + 反向验证 + 320dp 出图 |
| 主会话 | `MainActivityPlayer.kt`、`feature/player/PlaybackService.kt`、`feature/player/PlayerScreen.kt`、`playback/DecoderMode.kt`、`feature/home/HomeScreen.kt`、`ui/theme/SettingsDialog.kt`、`ui/glass/HomeTopBarBand.kt`（新） | §A、§B0、§C、§I | 各节门 + 全量 + 出包 |

约束：子代理**不跑 Gradle**（主会话统一编译与测试，避免并发构建 OOM 与 build 目录争用）；子代理交付时须列出「改了哪些文件/哪些行、加了哪些断言、哪些既有门会因此失效」。
