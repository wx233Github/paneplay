# UI 与交互规范（PanePlay）

> 本文件是 `AGENTS.md` 的下沉明细，**改 `feature/`、`ui/theme/`、控制面板、设置页或手势前必读**。
> 常驻索引在 `AGENTS.md` §4；总则：以 Android Compose 实现为准，静态 HTML 只做行为镜像。


> 以 Android Compose 实现为准，静态 HTML 只做行为镜像，禁止用静态稿反向决定架构。

## 页面与布局结构

- **页面壳**：`Scaffold` + 小型 `TopAppBar`，只承载导航图标、一个标题、1~2 个关键操作。禁止自绘品牌 Hero 顶栏、重复设置入口、两行操作栏。
- **页面关系**：项目库是入口 → 独立播放器 → 页面级检查。播放器不放项目/对比/检查底栏或侧栏。返回键层级固定：检查页 → 对比页，控制抽屉 → 对比页，工作区 → 项目库，不能直接跳出应用。
- **顶栏操作矩阵**：视频库 = 标题「视频」+ 搜索 + 显示方式 + ⋮（**无设置** —— 设置已搬到底栏第 4 项，见下）；历史播放 = 标题「历史播放」+ 搜索 + 清扫；对比页（竖屏）= 标题「当前会话名」+ 设置（**无返回按钮**，回项目库走系统返回键），横屏无顶栏行；检查页 = 返回播放器 + 标题「像素检视」，**无更多菜单**（2026-10-01 用户拍板移除，顶栏 ⋮ 机制已整块删除、不得再加回）。MoreVert 只存在于单路控制层。
- **播放器内容优先**：对比页打开后视频必须成为首屏主体。导出观察只在检查页「保存观察」（观察证据唯一出口）；解码、速度、步进、循环进控制面板；步进触发在单路控制层；性能进画面覆盖组；「检查」是检查页唯一入口。
- **自适应播放器**：竖屏 = TopAppBar + 屏幕底部悬浮胶囊工具 + 2~4 路 16:9 单列；横屏无顶栏行（返回/设置并入右侧纵向工具条），右列是占位列不压画面。整帧路径按容器长宽比自适应排布（`adaptiveGrid`：候选网格选每路内切 16:9 尺度最大，仅依赖容器比例与路数，旋转才重算）；同画布裁剪保持固定切片。「裁剪/整帧」只显示复合画布和选中路轻量控制，不重复绘制四套进度条。
- **布局四态**（`ComparisonDisplayMode`，标签「滚动/同屏/裁剪/整帧」）：枚举名与持久化值不变（`SPLIT`/`COMPACT`/`SAME_CANVAS`/`SAME_CANVAS_FULL`，按 `name` 存，改名会让老存档回落默认）。
- **检查页职责**：由播放器全局工具进入，提供冻结位置、参考/目标帧、对照/闪烁/叠加/差异图/热力图、分析目标、标记（可在**冻结位置**直接「加标记」；列表行时码用短码、单位随时长切换，见下条「观察标记列表」）、证据导出（「保存观察」复合 PNG 是观察证据唯一出口；单张「保存参考帧」「保存差异图」与顶栏更多菜单均已移除）。ROI 与「分析当前帧」已于 2026-10-01 随页面收窄一并删除（老存档里的 ROI 也不再恢复，避免画出清不掉的框与局部放大条）：「放大看局部」由双指缩放承担，单帧 PSNR/SSIM 管线不再存在（依据见 `docs/design-log.md`）。对齐**没有选择器**：恒为朝高分辨率那一路对齐（规则见 `docs/rules-playback.md`「检查页与证据」）。控制面板不得重复承载完整检查页功能。
- **检查页画面与手势**（2026-10-01）：画面格**只渲染目标路一格**（格内即参考帧与目标帧的对比），不继承工作区的滚动/同屏/裁剪分格；无目标时退回参考路一格。「并排」摆放方向默认**自动**（竖屏上下、横屏左右；上下时每帧占满内容宽），可在检查方式处显式选上下/左右，**并排按各帧内容画幅摆放**（`FramePair.referenceDisplayAspect`/`targetDisplayAspect`）并用 `ContentScale.Crop` 把对齐留边的黑边裁掉——按共同画布摆会给 16:9 参考帧上下各留一条黑边（真机报障 2026-10-02「上下的黑边不裁剪掉吗」，门 `InspectionPageLayoutTest.letterboxedReferenceIsCroppedInsteadOfShowingBlackBars`）；
  其余四种方式（闪烁/叠加/差异图/热力图）恒共用共同画布，那里的空边是「这帧就是矮一截」的如实表达、不裁。**摆不下时整层等比缩小、绝不裁内容**（判据 `pairLayerFitScale(整层自然高度, 可用高度)`，上下与左右排列共用；
  缩放是等比的，两帧显示盒比例不变）——逐帧各自适配会把其中一帧压窄（横向就不可比），按盒子裁切则会把画面内容切掉（用户 2026-10-02 明确「宁可小、不要裁」）；门 `InspectionPageLayoutTest.clampedSideBySideShrinksWholeLayerInsteadOfReshapingFrames`（左右：量两帧显示盒比例）与 `clampedStackedPairShrinksBothFramesTogether`（上下：量两帧黑块像素宽度必须相等）。
  实现上必须用 `wrapContentHeight(unbounded = true, align = Top)` 让内容按自然尺寸测量、节点尺寸仍被夹回盒高；换成 `requiredHeight(自然高度)` 会让父 Box 的落点偏到盒外（实测整幅空白）。
  帧盒高度按纯函数 `pairLayerHeight`（含 `PairStackGap`）算（改排列或改画幅必须同步它，否则帧被卡片裁掉或画面下方空出一条）。手势**只开双指缩放/平移**，其余（音量/亮度/进退）显式关；**三个拖动类手势全关时不得挂 `detectDragGestures`**——它一运行就消费单指拖动（与内部开关无关），检查页正是三者全关，挂着就整页在视频区滚不动（真机报障 2026-10-01「只能从屏幕边缘滑动」）；
  消费判据是纯函数 `VideoZoomPolicy.shouldConsumeGesture(pressedPointers, scale)` = **两指在手或已放大**：未放大时单指不消费（本页已无整页滚动，见下条版面契约），已放大后单指平移画面（真机报障 2026-10-02「放大后画面挪不动」），门 `InspectionPageLayoutTest.singleFingerDragPansTheFrameAfterZooming`（断言 `ScrollState.value` 不变 + 真实像素改变）+ 纯函数门 `VideoZoomPolicyTest`；
  **放大后的平移必须限位**：`VideoZoomPolicy.clampOffset(offset, 帧盒宽, 帧盒高, scale)`，四向余量 = `(scale − 1) × 边长 / 2`（`graphicsLayer` 以中心缩放、再按父坐标平移），未放大时一律归零；
  **缩放变化的同一帧也要重新夹一次**（捏小后旧偏移会超界）。放大的价值是看局部，不是把画面拖出框外露出底色（用户 2026-10-02 拍板）；门 `InspectionPageLayoutTest.panStopsAtTheLimitInsteadOfDraggingTheFrameOut`（整幅纯黑帧 ⇒ 黑像素数＝画面盖住的面积，连拖三次后不得明显减少）+ 纯函数门 `VideoZoomPolicyTest.clampsPanOffsetToHalfTheOverflow`。
  **双击＝清除缩放**（2026-10-02 拍板，**所有页面通用**：缩放态双击回 1.0x 并居中；未缩放时双击才是分区进退/播放）；**缩放态禁用其他手势**：长按变速、横滑进退、竖滑音量/亮度一律不动作——判据是纯函数 `VideoZoomPolicy.isZoomed(scale, offset)`，拖动块 `if (isZoomed) return@pointerInput` 且**缩放态必须进 `pointerInput` 的 key**（lambda 只在挂载时跑一次，不进 key 就装/卸不掉检测器）；
  单击仍切换控件层（不吃位移、不与其他手势冲突）；门 `GestureBrightnessE2ETest.doubleTapClearsZoomInsteadOfPlayPause`（端到端）与 `GesturePlumbingTest.zoomedStateDisablesOtherGestures`（源码接线：拖动块不挂 + 长按不动作 + 双击清除缩放）；
  拖动类**没有端到端门**：缩放层本就消费了单指位移，摘掉判据回调也不触发（弱装置已删）；缩放图层必须挂在**冻结帧对比层**上（`FrameInspectionImage` 的必传 `modifier`，未缩放时不挂），挂到被它整块盖住的视频表面上时捏合只有状态变化、画面纹丝不动（2026-10-01 真机报障根因），端到端门 `InspectionPageLayoutTest.pinchOnReferenceFrameEnlargesTheVisibleFrozenFrame`。
  擦除（WIPE）已移除，位置给差异图；老存档的 `WIPE` 按 `InspectionMode.valueOf` 失败回落并排。
- **检查页版面（整页滚动版，2026-10-02 第二次拍板）**：版面 = **一条整页滚动的内容流**（`Column(verticalScroll)`），块序 画面区 → 状态行 → 检视工具条 → 托盘 → 动作行；每块按内容高度占位，**页面里不得出现第二处 `verticalScroll`**（同向嵌套滚动在无界高父容器里会被 Compose 直接抛 `Vertically scrollable component was measured with an infinity maximum height constraints`）。
  ①**画面区高度不夹上限**（由对比层自己决定：`pairLayerHeight`；未出帧时 16:9）——这是 2026-10-02 真机报障「9:16 的画面被裁切」的根因：画面带按内容画幅定高、帧盒按自然高度，两个口径不一致 ⇒ `pairLayerFitScale` 拿到的可用高度＝自然高度、恒为 1；
  865dp 的层被居中塞进 541dp 的带里，上下各裁约 162dp（16:9 参考帧只剩约 31dp 一条）。整页滚动后帧盒高度＝画面区高度，既不需要缩小也不会裁。②状态行（只在**提取中/失败**两态出现：圆点 + 文案；**就绪态整行不渲染**——2026-10-02 用户拍板去掉「目标帧 1280×720 → 1440×2560（双线性升采样，宽高比不同已留边）」这类提示，对齐/重采样说明只写进证据 PNG 头部）③检视工具条：五种检查方式**等宽 5 格**（图标 + 2 字短标签；
  横滚会把最后一格推出屏外）④托盘（**常驻展开、无折叠入口、自己不滚**，内容顶部留 10dp）⑤动作行（主按钮「保存观察」+ tonal「加标记」）——动作行**随页面滚动**（用户拍板「滑动时整个页面都移动」），不再钉在屏幕底部。**画面内容必须裁在画面区内**：`clipToBounds()` + 对比层 `graphicsLayer(clip = true)`。
  **检查目标不画外框**（2026-10-02 用户拍板④「不要外框」）：`ComparisonDisplaySurface` 与 `VideoPane` 里那两处 `2dp MediaTokens.roiBorder` 描边已删、遗留 token 一并删除——这一页只有一块对比画面，框不承担「区分哪一路」的信息（由面板「分析目标」说明）。
  **冻结帧就绪后不得再画活视频表面**（仅 `inspectionPair == null` 时画），门 `InspectionOverlayWiringTest.liveVideoSurfaceIsHiddenOnceFrozenPairIsReady`。
  **顶栏必须完整可见、且覆盖层不得吃键盘高度**：覆盖层补 `WindowInsets.systemBars.union(WindowInsets.displayCutout)`（只补导航栏时顶栏会顶到屏幕最上沿）；不得用 `safeDrawing`——它**含键盘高度**（= systemBars ∪ displayCutout ∪ ime），键盘一弹整页被从外面按键盘高度压掉、下方留一大片空白（用户 2026-10-02 报「备注会抬出一大片空白」）；
  键盘避让放在**页面滚动内容**里（`InspectionPage` 根 Column 上 `verticalScroll` 之后的 `imePadding()`），页面保持整高、输入框仍能滚到键盘上方。门 `InspectionOverlayWiringTest.inspectionOverlayPadsStatusBars`、`InspectionOverlayWiringTest.inspectionOverlayDoesNotSwallowKeyboardHeight`。
  **画面内零覆盖**：冻结时间、标识徽章、性能条一律不压在待判像素上（冻结读数浮层与其内容、毫秒格式化函数已整块删除；检查页调 `SharedComparisonSurface` 时 `isVideoOverlayEnabled`/`performanceOverlayEnabled` **硬传 false**，两个参数已从 `InspectionPage` 签名删除）。
  **参数行一律「名称在左、控件在右」**：复用控制面板的 `SettingRow`，排列/闪烁间隔用 `ChoicePillGroup` 均分右侧，分析目标多路时右侧换行，透明度滑杆保留「名称左 / 数值右 + 滑杆在下」。**排列「自动」档：画幅混搭（一横幅一竖幅）改左右**（判据 `isMixedAspect`；
  显式上下/左右优先于它），为什么：上下堆 16:9 + 9:16 两行高度是 2.3 倍宽度，屏幕上必然一大一小。为什么换掉横滚胶囊：320dp 屏下 5 × 76dp + 间隙必然超宽，最后一格被推出屏外。门：`wholePageScrollsAsOneFlowAndHasNoInnerScroller`（单指从画面区上滑必须滚整页——真机报障 2026-10-01「只能从屏幕边缘滑动」的回归门；
  拖托盘要继续滚同一滚动量）、`allFiveInspectionModesFitInOneRowWithoutScrolling`、`trayHasNoCollapseEntry`、`pictureBandCarriesNoOverlayText`、`paramRowsKeepLabelLeftControlRight`、`PairOrientationTest.autoUsesSideBySideWhenAspectsAreMixed`、`mixedAspectPairIsFullyVisibleAtNaturalHeight`（手机窗口 + 16:9/9:16 混搭 + 显式上下 ⇒ 两帧完整、各保持内容画幅，像素上各画出一个黑块）。
  最后一条是补 2026-10-02 那次漏：当时的"缩小"门把对比层塞进 300×200 的盒子测、页面级门全在 1600dp 超高窗口里跑，「带被夹到上限」这组口径冲突**从未被复现**。
- **观察标记列表**（2026-10-02）：行高 = `MarkerRowHeight` **48dp**（M3 最小触控；旧版行距 61dp、两条就吃掉 122dp）；行内 = 短时码 + 备注 + **两枚动作**（**文字「跳转」**（主色 `TextButton`，2026-10-02 由 ◎ 定位图标改）/ **垃圾桶图标** `Icons.Default.Delete`（原 ✕ 关闭图标）），整行可点 = 跳转、备注自己那层可点 = **就地编辑**（输入框自动获焦，✓ 或输入法 Done 提交；
  旧形态是 Edit 图标开 `AlertDialog`，已删）；**编辑态点输入框以外的区域＝取消**（丢弃草稿 + 收键盘，提交仍只归 ✓/Done）——刻意做成**取消而非提交**（误提交一次就把备注改了）；实现是只在编辑态挂的 `detectTapGestures`（只吃点击、拖动自行取消，不抢整页滚动），画面区/视频表面会吃掉点击（点那里不取消，托盘与空白区会），门 `InspectionPageLayoutTest.tappingOutsideNoteEditorCancelsWithoutCommitting`；
  空备注显示灰字「未命名」（`MarkerNotePlaceholder`）——**不写默认备注、不沿用上一条**（否则导出证据时容易被当成事实读）；默认只露 `MarkerPreviewCount`(2) 条 + 「展开全部 N 条」**整行入口**（`fillMaxWidth` 居中、高 40dp；
  它管的是「列表有多长」，不是某条标记），展开后由**整页滚动**承载（页面里没有第二层滚动容器）；**标题只写「观察标记」不带计数**（计数只出现在展开入口的文案里）；删除走既有撤销通道（`markerUndoPending` + Snackbar「撤销」，`MainActivity` 已有）。
  门：`InspectionPageLayoutTest.markerRowsAreCompactCollapsedAndEditableInPlace`（行高/折叠/占位/就地编辑）、`addMarkerButtonPassesFrozenPositionAndRowUsesShortTimecode`。
- **列表时码＝短码、单位随时长切换**（`formatMarkerTime`，纯函数）：< 1 分钟 `7.8s`、1 分钟–1 小时 `1:23.4`、≥ 1 小时 `1:03:21.4`；**截断到 0.1 秒、不四舍五入**（59.96 秒不能进位成 `1:00.0`，那等于把「不到一分钟」说成一分钟）。**只有列表用短码**：会话存档与导出证据仍用毫秒 `mm:ss.SSS`（页面上的毫秒冻结读数已于 2026-10-02 随「画面内零覆盖」删除）（列表是索引，点一下就跳过去，毫秒在那里只是 5 个字符的精度装饰，宽度是备注的 3 倍）。门 `MarkerTimecodeTest`（三档单位 + 不进位 + 负数归零）。
- **面板**：宿主是主窗口浮层（非 Dialog），`Modifier.align()` 必须放**承载动画的容器自身**（`AnimatedVisibility` / `Crossfade` / `AnimatedContent`）—— `align` 按**最近的 BoxScope** 解析，挂到容器**内部**的子树就变成「在容器的包裹盒里对齐」= 失效（真机 2026-10-08：悬浮底栏被包进 `Crossfade` 后 `BottomCenter` 失效，整条跑到左上、压在顶栏上）；
  竖屏 bottom sheet 封顶 66% 屏并延伸到屏底、内容底 padding = 导航栏 + 2dp；横屏右缘 = end 60 + 挖孔 `displayCutout`。面板内开关行用 `heightIn(min = 48.dp)` 而非固定 `height(48.dp)`（字阶放大时固定高度会裁掉半行）。
  **面板条目归属**：无「重置统计」行（已删除）；「自定义偏移」是行内图标钮（48dp 触控，图标 18dp），不是文字钮（窄屏要靠省宽度而不是挤文字）。面板必须过字阶门（`ControlPanelLayoutTest` 的 `panelLargeFontFull`/`panelNarrowLargeFontFull`，200% fontScale 高屏整页出图）。
- **设置页形制**：**整屏页**（不是弹窗）：铺满全屏、顶栏 `TopAppBar`（首页 =「设置」+ `×` 关闭；二级页 = `←` + 组名）、内容宽屏限宽 640dp 居中（官方「不要让单栏设置项拉满全宽」）。**首页一段一类 → 二级页**（`SettingsGroup` **六组**：播放/**媒体库**/外观/手势/诊断/关于 —— 「媒体库」承载「显示范围 / 管理文件夹」，原先挂在库页 ⋮ 里，2026-10 搬进设置；
  外观页按**五张组卡**分区：①深浅色模式（屏幕方向/主题模式）②主题颜色（莫奈取色/色调）③色彩风格 ④色彩空间 ⑤界面（**玻璃质感总档** / 按位置覆盖 / 编辑工具栏）——组标题+副标题压在卡上方、组间距 20dp、组内段间距 2dp，段序号**在组内重新计数**（否则组内首段拿不到 16dp 外角、会读成「一条被细缝切开的列表」而不是若干张卡））。
  列表是**分段形态**（`SettingsSegment`）：段间距 2dp、**首段上两角与末段下两角 16dp、其余角一律 5dp**（数值抄参考实现 `FolkPatch` `SplicedColumnGroup` 的 `CornerRadius=16.dp`/`ConnectionRadius=5.dp`/`targetTopPadding=2.dp`，禁止**不要再用截图反推**——截图是 360dp/4x，按 3x 换算会得出「3dp/18dp/6dp」整组偏大），不是「每段各自 24dp 圆角」——那样会读成 5 张浮卡。
  行规格**只有一套**：段内 `padding(horizontal = 16.dp, vertical = 12.dp)` + 标题 `ListRowTitleTextStyle`（16sp/Medium）+ 副标题 `ListRowSubtitleTextStyle`（14sp/Normal）（= 65dp 段高，参考图实测 65.2dp）；
  不得再给单行加自己的纵向 padding/`heightIn(min=48.dp)`——首页 18/16、开关行 minHeight 48、诊断行 6dp 三套规格并存正是「分段尺寸不统一」的成因。二级页不再有页内返回行（回首页只走顶栏 `←` 与系统返回）。
  **打开设置暂停全部播放器、关闭后恢复到进页前的播放态**（`openSettings`/`closeSettings`，判据是进页前 `isPlaying || anySourcePlayingState`）。**手势组不再折叠**（二级页本身就是收纳层）。
  **色调段**（不是「配色方案」）：只有**一行入口** `ToneColorRow`（`#RRGGBB` + 色块 + 箭头），点开 `ToneEditorDialog`。**不再有固定色调色点行**：2026-12-09 按 v6 稿删除，选题色只走弹窗里的「我的色板」（32dp 方块 chips，选中画 2dp 强调环 + 右上 × 徽标删除）+ 取色器；不要因为「以前有 8/9 个色调」就把它加回来。
  **色点显示的是该色调在当前档位下实际生效的主色**（种子 `#FBC02D` 的黄显示为 `#795900`），所以 `isDark` 必须取 `themeMode.resolveDark(...)`。**弹窗 `ToneEditorDialog` → `ToneEditor`**：页首「色调」固定 → 滚动区（「我的色板」chips + `+` 新增 + 色值行：36dp 预览块 + 可编辑 `BasicTextField`）→ 取色区**两页签**（网格取色 / 滑块取色，共用同一份色相·饱和·明度，切页签不跳变）→ 页脚**两键同级**。
  **色值可手改**：`#` 可省、大小写不敏感、满六位即生效；非法输入只把该格文字染红、不提交；失焦或回车补成 `#RRGGBB`（`ToneHexPattern`）。**页脚「取消 / 完成」同级**：同高 44dp、同圆角 22dp、各占一半、都不填充，取消 `onSurfaceVariant`、完成 `primary`；**取消＝回滚**（内存态与 prefs 一起写回进入弹窗时的值，`ToneEditorState.cancel()`），不做二次确认。
  禁止**不要用 M3 `Slider`**：默认滑杆是「纯主色轨道 + 竖条把手」，而这三条必须让**轨道自己表达取值范围**（色相=彩虹环、饱和=灰→本色、明度=黑→本色），看不出往左往右是什么；轨道要渐变就只能自绘，把手随之画成圆。轨道 8dp 高圆角 + 横向 `Brush.horizontalGradient`，把手是实心圆 + 2dp `onSurfaceVariant` 描边（压在渐变任意位置都看得见）；
  触摸区高 40dp（不用精准落在细轨道上）。**色板「选中」**：选中态＝外圈 2dp `primary` 强调环（留 2dp 间隙）+ 右上角 16dp × 徽标（点它移除该色；长按色块为兜底入口）。v6 稿已去掉白色勾，随固定色调退出，勾件与其配色工具一并删除，不要再加回。
  **矩阵取色**（网格页）：12 列 × 5 行、格 22dp、圆角 4dp、缝 2dp（12 列 = 30°/格，生成后主色 ΔE00≈15.8 可分辨；更细的列在 268dp 宽下点不中）；纵轴明度 10%–100%（`ToneValueMin`）、横轴色相 0–360°；准星 = 黑 45% 外圈 3dp + 白内圈 2dp（压在任何格色上都看得见）；**连续跟手、不吸附**（1° 的 ΔE00 仅 0.54，吸附只增加跳动，精度靠色值输入框与滑块页签）。
  **拖动只改内存态**：拖动中每帧只调 `onCustomSeedPreview`，写盘由 `ToneWriteDebounceMs`（120ms）节流后 `commit()`；点色板色块、移除色块属离散动作，立即落盘。
  **持久化键**：`tone_seed`（色调名）/`tone_custom`（`0xRRGGBB`，缺省 -1 = 未选）/`tone_palette`（逗号分隔 hex）+ 取色三项 `dynamic_color`（布尔）/`color_style`/`color_spec_version`（按枚举 `name` 存）；
  禁止旧的 `app_palette` 不再读取（旧存档静默回落默认色）。
- **色彩风格**（`ui/theme/ColorStyle.kt`）：**精选 8 种**（`TONAL_SPOT`标准/`VIBRANT`鲜明/`EXPRESSIVE`表现/`FIDELITY`还原/`NEUTRAL`中性/`RAINBOW`彩虹/`FRUIT_SALAD`果盘/`MONOCHROME`单色），界面用**横排可滚动胶囊**（`ChoiceScrollRow`，照参考实现 `LyraVoid/FolkPatch` 的 `ColorStylePicker`：圆角 20dp、选中填 `primaryContainer` + 放大 1.05x 弹性动画、未选中 `surfaceContainerLow`）。
  取舍标准是「**摆出来是否看得出区别**」，不是「上游有几项」——**删 `Content` 的依据（实测，80 组合 × 28 色位逐位比对）**：它与 `Fidelity` 的差异**只落在 `tertiary` 族**（浅色档 3 项：`tertiary`/`tertiaryContainer`/`onTertiaryContainer`；
  深色档 4 项，多一个 `onTertiary`），其余 24 个色位逐位相同；而本项目 `tertiary` 只用 1 处、`tertiaryContainer` 用 0 处 → 两个胶囊都是「点了没反应」。不要因为「上游还有 Content」就补回来（参考实现 NeriPlayer 同样只放 `Fidelity`；
  `ColorStyleTest.contentIsExcludedBecauseItOnlyDiffersInTertiary` 守依据仍成立）。横排一行能**一眼扫完**，故保留横排形态。**另一组实测事实（不是实现缺陷）**：6 种彩色风格的 `primary`/`primaryContainer` 生成结果**逐位相同**（紫种子下都 `#6750A4`/`#E9DDFF`），差异只在 `secondary`/`tertiary`；
  真正拉开主色的只有 `Monochrome`（主色变黑）、`Fidelity`（主色变 `#4F378A`）。这是 `material-kolor` 按规范的既有行为，FolkPatch 与 NeriPlayer 都照原样使用——**禁止**为此自创生成算法或改写上游色值（`ColorStyleTest.colorStyleDelegatesToUpstreamPaletteStyleUnmodified` 守）。
  标签**不得叫「默认」**（与工具栏观感的「默认」同屏撞名）。
- **色彩空间**（`ColorSpecVersion`）：只有 `SPEC_2021`(缺省) / `SPEC_2025` 两版，即 `ColorSpec.SpecVersion`，界面用**两格并排分段**（`ChoiceBlockGroup` + 图标，照 FolkPatch 的 `ColorStandardSelector`）。
  类型名**不叫** `ColorSpace`（那是 `androidx.compose.ui.graphics.ColorSpace`，与本项无关）。它**同时作用于色彩风格的生成**（`style` 与 `specVersion` 是生成函数的两个入参，`generatedScheme` 内一次调用取全，禁止拆两次调用再各取一半色）。
  实测（8 风格全量）：`primaryContainer` 会变的**只有 3 种**（`TonalSpot` `#E9DDFF`→`#BBA2FD`、`Vibrant` 同、`Expressive` `#E9DDFF`→`#CAB6FF`），其余 5 种两版逐位相同；
  但「`primaryContainer` 相同」不等于整条色阶相同——实测 `Neutral` 的 `secondary`/`tertiary` **仍会变**，故两组判据不同（敏感组守 `primaryContainer` 可辨，不敏感组只守 `primary`+`primaryContainer`）。
  判据见 `ColorStyleTest`。
- **颜色过渡分档：同档渐变 420ms、跨档瞬时**（`Theme.kt` 的 `crossesLightnessTier` + `ColorTransitionDurationMs`）。同明暗档内换色调/开莫奈/切风格时用 `animateColorScheme` 让颜色**渐变**（对齐 NeriPlayer 的 `ThemeColorTransitionDurationMs = 420` + `FastOutSlowInEasing`）；
  **跨明暗档（浅色系 ↔ 深色系）必须走 `snap()` 瞬时**。**为什么跨档不能渐变**（2026-09-25 真机报障「动画效果不对」）：`animateColorScheme` 用 `Color.VectorConverter` **逐通道**插值，`background` 与 `onBackground` **各自独立**——浅色档背景亮（`#FDF7FF`，亮度 0.95）正文暗（`#1D1B20`，0.014），深色档正好**互换**，两条插值线半路**交叉**、交叉点即「正文与背景同色」。
  实测 420ms 中途：浅→深正文对比度最低 **1.10:1**（卡片/次级文字 **1.03:1**）、浅→纯黑 **1.25:1**，而正文门槛 4.5:1 → 整屏先糊成一团灰再变清。同档内换色（紫→蓝/黄/单色）背景亮度几乎不动、全程 ≥16:1，故渐变安全——**修法是分档，不是删掉动画**。
  判据用 `segment.initialState/targetState` 的背景亮度差（阈值 `LightnessTierThreshold = 0.2f`，实测同档内最大差 0.033、跨档最小 0.88，26 倍余量），**不要**自己存「上一次档位」的可变状态。
  为什么用 `animateColorScheme` 而不是逐色 `animateColorAsState`：它一次覆盖 48 个色位（含 M3E 的 `*Fixed`），漏一个就会在过渡中闪现旧色；已核对这 48 个色位在本项目 material3 **1.4.0** 里全部存在（BOM 把 material-kolor 5.0.1 声明的 1.5.0-alpha22 压回 1.4.0），无 `NoSuchFieldError`。
  门：`ColorWiringTest.animationSpecBranchesOnLightnessTier`（**接线**门——纯函数门证不了 `Theme.kt` 真拿它分支，反向实验证实删掉 `if` 后纯函数门照样全绿）、`ColorLinkageTest.crossTierColorChangeSnapsInsteadOfGradient` + `naiveGradientAcrossTiersWouldBreakContrast`（反向证据，若上游改成感知空间插值会变红、提示可重新评估）。
- **莫奈取色**（`ui/theme/MonetColor.kt`）：取**系统壁纸主色当种子**，再走 `colorSchemeFor` 生成（禁止直接用 material3 的 `dynamicLight/DarkColorScheme`：那样风格与色彩空间两项会全失效）。`minSdk = 29` 而 Monet 由 **API 31** 引入，取不到时必须回落所选色调（禁止留「开关打开却毫无变化」的态）；组合期用 `rememberMonetSeedColor` 缓存（禁止每帧重取）。**莫奈开启时只有色调置灰；色彩风格与色彩空间都继续生效**——壁纸色只是换个种子，风格算法照样套得上。禁止不要置灰色彩风格（曾一度如此，用户实测报「开启莫奈取色时色彩风格用不了」）。
- **置灰不等于降透明度**：`Modifier.alpha` **不拦触摸**（自绘滑杆走 `pointerInput`，alpha 对它完全无效），必须把 `enabled` 传进 `clickable`/`selectable`，且置灰时强制收起自定义色调面板（`panelExpanded = expanded && enabled`）。
- **设置页的行只有三种，共用一套骨架**（用户 2026-11-12 拍板「图标加上，其他按你的建议来」）：`SettingsRow(icon, title, subtitle, onClick, trailing)` 是唯一实现，三个壳 `SettingsLinkRow`（跳转）/ `SettingsPickerRow`（选择）/ `SettingsSwitchRow`（开关）都套它。
  ①副标题装什么——选择行装**当前值**、跳转/开关行装说明；②右件只有两种——**`›`**（`SettingsRowChevron`，`Icons.AutoMirrored.Filled.KeyboardArrowRight`）与 `Switch`；
  **不许再出现 `▾`**（`Icons.Filled.ArrowDropDown`）：设置页的选择全是浮层菜单，两种箭头并存时「有的转 180°、有的不转」看起来像坏了一半。③图标 24dp、与文字间距 12dp、**每行都有**（同组内不许只给部分行加）；
  行自己不加内边距——段的 `padding(h16, v12)` 是唯一来源，行里再叠一层就是 32dp 缩进 + 88dp 段高。④菜单选中一律**单选圈**（`RadioButton(selected, onClick = null)`），菜单最小宽 `MinMenuWidth = 200.dp`（112dp 排不下「单选圈 + 液态玻璃」）。
  门：`SettingsRowGrammarTest`（五条：骨架唯一 / 图标形参不许有默认值 / 尾件唯一 / 选中圈 / 菜单 200dp）、`HomeShellWiringLibraryTest.theSettingsPagesShareOneSelectionRowGrammar`（行为面：值做副标题、无 ▾、锚点只包箭头）。
  图标形参**不给默认值**：有默认值就能悄悄少传一枚而页面照常渲染，无默认值时漏传直接编译失败。
- **段内选项排布**（`AppearanceChoice.kt`）：色彩风格用**横排可滚动胶囊** `ChoiceScrollRow`——圆角 20dp、选中填 `primaryContainer` + 放大 1.05x（弹性动画）、未选中 `surfaceContainerLow`。
  色彩空间用**两格并排分段** `ChoiceBlockGroup` + 图标（`Build`=2021 / `AutoAwesome`=2025）。横排必须走 `horizontalScroll`（`ChoicePillGroup` 系的 `distribute = false` 语义）：无限宽约束里 `weight` 恒为 0，均分会让选项缩成看不见的细条；
  胶囊的放大只作用视觉（`graphicsLayer`），**不改测量尺寸**（否则相邻项互相推挤、滚动位置跳）。色彩风格**不得回退成纵向列表**：8 项排成 8 行会把设置页撑得很长，且失去「一眼扫完」的意义（`ColorWiringTest` 守）。
  屏幕方向三选项（跟随设备/竖屏/横屏）在设置页持久化，工具条方向键为临时直切（不写偏好）；旋转不重建 Activity，播放器/进度/标记/循环等状态跨旋转保留。
- **诊断页导出与弹窗**（`SettingsDialog.kt`）：行内**只有开关 + 「日志」按钮**，禁止状态文字、禁止容量条、禁止「无记录」（按钮的亮/灰已表达）。日志窗（`LogViewerDialog`）承载查看/复制/导出；
  320dp 内容宽 264dp，行内堆不下第四个元素。**日志导出不要二次确认**；**只有崩溃报告导出要确认**，且弹窗标题「崩溃报告」、内容**就是本次落盘路径**（`crashReportTargetPath`，导出成功后换新文件名），不要写「导出后会清除」这类提示词。
  **日志开关一拨开就生效**，用 `SnackbarHost` 轻提示，文案**就四个字「开始记录」**、不附任何说明词——禁止弹窗打断，禁止做成确认弹窗（那会让开关拨到位却没在记）。承载轻提示的 `SnackbarHostState` **必须 `remember`**：直接构造时每次重组换新实例，`showSnackbar` 挂在旧实例上、宿主永不显示（实测语义节点为 0）。
  `LogViewerDialog` 的标题与页面行标签同名，测试断言标题必须限定 `isDialog()` 子树，否则命中两个节点。**导出按钮判据 = `RuntimeLog.hasContent()`**，不是开关状态（关开关不删内容 → 「数据在、按钮却灰着」）。
  门：`SettingsDialogLayoutTest`（关开关仍可导出 / 无内容必灰 / 崩溃导出点按钮不直接导出且弹窗含路径 / 崩溃行无「无记录」 / 拨开关立即生效且只有 Snackbar）+ `RuntimeLogTest` + `CrashReporterTest`。
  `RuntimeLog` 是**进程级单例**，出图类必须有 `@After` 调 `RuntimeLog.clear()`，否则上一条用例留下的「记录中」会让后续所有截图里开关都是开的（实测踩过）。
- **外观页的首组不吃组间距**（用户 2026-11-11 报「标题下面空太大」）：`AppearanceGroupCard(firstInPage = true)` → `padding(top = if (firstInPage) 0.dp else AppearanceGroupGap)`。
  原因：其它五个子页首块是**卡片**（外层 8dp + 段内 12dp），外观页首块是**组标题**（无卡片内边距），再叠 20dp 组间距就比别的子页低 8dp（出图实测 194px vs 178px @390dp/2x）。不许给外观页单独调魔数、不许把 `AppearanceGroupGap` 整体改小（组与组之间要它）。
  门：`theAppearancePageStartsWithNoGroupGap`（源码）+ `appearanceStartsWithTheSameBaselineAsOtherSubPages`（像素：外观首块墨迹顶与播放页首块相差 ≤16px；
  容差留给「标题文字的行高空隙」，把首组改回吃 20dp 实测差 50px）。
- **设置是首页内容区的一个目的地**（2026-11-15 改：原先它是根层整窗页 + 宿主 `kind = Destination`，两套转场并存 → 用户报「切到设置比切 tab 慢、选中态还被顶栏盖着」）：`HomeTab` 仍是三个 tab，设置**不进枚举**（枚举常量名是 `rememberSaveable` 的持久化键，加成员会让老存档的 tab 恢复错位）；
  目的地由 `HomeDestination`（`VIDEOS/RECENT/FAVORITES/SETTINGS`，`SETTINGS.tab == null`）表达，`val destination = if (settingsOpen) HomeDestination.SETTINGS else HomeDestination.of(activeTab)`——`settingsOpen` 仍由 `MainActivity` 持有（三处页面级返回让位与「从设置回来续播」都靠它），本页只把它当推导输入。
  `settingsContent` **全文件只许出现 2 次**：内容区 `HorizontalPager` 的 `HomeDestination.SETTINGS` 页里一整窗 `Surface`（2026-11-16 起真的画满整窗：外层只让底边，顶部交给页头那条带子；
  与 tab 页同一台 pager、同一套转场规格，`tabSwitchGate.snapForDestination` 仍管「从层级页切过来时不参与动画」）+ 0 尺寸预热一份（见下）。不许再让设置走 `PredictivePageBackHost`：那会与 tab 的内容转场叠成两条通道，曲线再一致也慢半拍（实测进场首帧已在 53% 处 = 整棵设置页首次组合被算进了转场第一帧）。
  **空闲预热**：设置是唯一「转场第一帧才第一次组合」的目的地，故在 `!settingsPrewarmed && !settingsOpen` 时用 `Box(Modifier.size(0.dp)) { settingsContent(snackbarHostState) }` + `SideEffect { settingsPrewarmed = true }` 组合一帧即撤（`SideEffect` 在本次组合提交后执行 → 撤得确定；
  `LaunchedEffect`+`withFrameNanos` 不保证组合过一次）。不许改成常驻隐藏副本：`SettingsVisibility.isOpen` 会恒 true，位置轮询永久降级到 250ms。**返回语义**：设置首页**不许**接管返回（停在分组列表按返回＝回桌面、播 back-to-home 动画），与三个 tab 一致；
  二级页的返回由 `SettingsScreen` 内部宿主接管。不许再写 `BackHandler(enabled = settingsOpen)`（真机 2026-10-28 报「设置首页无法直接返回桌面」就是它）。切 tab 时先关设置：`switchTab` 里 `if (wasSettings) onCloseSettings()`，并让 `tabSwitchGate.snapForTab = tab` 让内容不参与动画。
  门：`settingsPresentsAsABottomBarDestination`、`settingsPageLivesInTheAlwaysComposedShell`（`settingsContent(` 恰 2 处 + 含 0 尺寸预热 + `!BackHandler(enabled = settingsOpen)` + `!PredictivePageKind.Destination`）。
  **底栏始终可见可点**（页面是内容区目的地，底栏画在采样层之外）；点其它 tab **先关设置**（`switchTab` 里 `if (wasSettings) onCloseSettings()`，否则页面换在设置底下、用户看不到变化）；
  首页设置页**没有 `×`**，二级页的「←」保留；设置有两个入口（首页底栏第 4 项、对比页顶栏齿轮），打开后都落在同一个目的地。
覆盖页（设置二级页 / 全部会话 / 显示范围 / 管理文件夹）的预测返回**只有一份实现**：`navigation/PredictivePageBackHost(active, predictiveEnabled, onDismiss, backdrop, content, …)` —— 一个 Box 里画三层：底页（补位 `backgroundShiftPx` + 进场期间淡入）、层间压暗（`backgroundScrimAlpha`）、前景（位移 + 设备圆角裁剪，`foregroundScale` 恒 1 → **不缩放**）；
进度/手势/提交 450ms/取消 240ms/进场全在宿主内部；**被外部置空**（切底栏项、关设置连带收范围页）时播**页面过渡**（滑 1/14 屏宽 + 淡，`PAGE_TRANSITION_MS=180`，不补位不压暗——底页同拍也在离开），不许把预测返回那套搬到这里。
宿主**只有一种形态**（2026-11-15：`kind = Destination` 那套随「设置并入内容区」一并撤除，全仓只剩层级页这一种，返回处理器无条件登记；旧「两副形态」的整屏横移分支、`destinationInterpolator()` 与「等前景页排完版再进场」那套测量也一并删掉）。
页里不许再注册 `BackHandler`/`PredictiveBackHandler`，不许自己套变换或算压暗（三处各写一份 = 「同一发返回三页三个观感」，2026-10-27/28 连报）。**宿主里的两个返回处理器**写在层栈之后，并用 `key(activationEpoch)` 包住，`activationEpoch` **只在 `active` 变真时 +1**（不许改成条件组合：手势协程没跑完时 `removeCallback` 会让平台侧接管状态悬空，7edecb2）。
机制：`PredictiveBackHandler`/`BackHandler` 都在 `DisposableEffect(dispatcher, lifecycleOwner)` 里 `addCallback`、**只注册一次**，`enabled` 变化只翻 `isEnabled`、不重排队列 → 优先级 = **该宿主首次组合的时刻**。
设置页整页在 `AnimatedVisibility(visible = settingsOpen)` 里、打开设置才组合，其二级页宿主因此比常驻的显示范围页注册得晚 → 永久压在最上面（真机 2026-10-29「显示范围滑返回第一次没反应、第二次才轮到自己」；
只把处理器挪到文件末尾修不掉）。门：`BackPriorityTest` 两枚——树内顺序 + **真实时间线**（后变成页面的那一层登顶，改前实测 `expected:<[scope]> but was:<[settings-subpage]>`）+ `PredictiveBackCoverageTest`（源码：代次与顺序不许回退）。
层级 = Scaffold 内容（含设置这个目的地）→ 全部会话 → 显示范围（**嵌套宿主**：范围页宿主包住全部会话宿主，底页逐层传入）；玻璃底栏的采样层包住**所有页面层**、底栏本身画在采样层之外（在里层会自采样，在外层会透出被盖住的 tab 内容）。
门：`PredictiveBackCoverageTest`（结构：只剩宿主这一份实现）+ `PredictivePageBackHostRenderTest`（像素：p=0.6 时底页必须**同时**被压暗与补位，取 x=5%/15%/80% 三点）+ `BackPriorityTest`（返回只落到最上面那一页）+ `DockFollowsFullScreenPagesTest`。

**模态遮罩只有一个真源**：`ui/theme/Scrim.Modal = 0.32f`（对齐 Material 3 scrim）。① 预测返回的层间压暗取它（`BACKGROUND_SCRIM_MAX = Scrim.Modal`，公式 `α = 0.32×(1−p)`，起点最重、拖到底为 0）；
② 面板（显示方式 / 视频信息等 `BottomPanel`）**必须显式设 window dim**：`DialogProperties` 没有 dim 参数，不设就吃系统默认 `android:backgroundDimAmount = 0.6`（真机截图实测 0.59，明显偏重）。
不许再写字面量；调遮罩强度时不得顺手删「点面板外关闭」的透明点击层（两者无关）。**唯一例外**：播放页控件层那层 `0.3` 画面压暗**不是模态遮罩**（不拦触摸、不拦返回，只随控件显隐淡入淡出），值照参考实现只写在 `PlayerScreen.kt` 的 `PlayerControlsScrimAlpha`，不并入 `Scrim.Modal`。
门：`ScrimWiringTest`。门：`PredictiveBackCoverageTest`（只剩宿主一份实现；设置首页不拦返回；关设置连带收起范围页）。设置页遗留的 `settingsPredictiveProgress` / `settleSettingsPredictive` 已随宿主收口删除；
不许再引入全局 depth/层号注册表（`OverlayBackBackdrop` 已删）。手势页的「返回预测」**独立成一张只含它的小卡**（它管的是系统返回手势，不是播放器手势；用户 2026-10-18 拍板），不得再塞回手势开关列表。
首页无版本页脚，版本只在「关于」组；「关于」组 = 版本 + 开源许可（行尾「查看」开 `AlertDialog`）。构建时刻由 `generateBuildStamp` 在**执行阶段**写进字符串资源（`R.string.build_stamp`；
`upToDateWhen { false }` 每次构建重算，`-PbuildStamp` 显式传入优先），版本行读它而不是 `BuildConfig`；不许放回 `buildConfigField`——配置缓存把配置阶段的值冻住，2026-11-16 实测 04:57 出的包写着 03:14；
不许退回「默认空」（空值让版本行只剩提交号，两次未提交的出包看起来完全一样）。版本行是**上下两行**（`VersionRow`：标签一行、值一行占满宽）——值与标签同处一行时，不带权重的等宽长串会先按自身宽度量走，把 `weight(1f)` 的标签挤成只剩一个字、值再自己折行（2026-11-02 真机报「版本号文字重叠」）。
门：`HomeShellWiringSettingsTest.versionValueGetsItsOwnLine`。设置页二级页由宿主播进出与离场：`backdrop` = 设置首页层、`content` = 二级页整层（含顶栏，不许只把变换挂在内容列上——顶栏原地不动会读成「只有内容在缩放」）；
**首页层必须无条件渲染**在 `backdrop` 里，写成 `if (currentGroup == null) SettingsHome(...)` 会让离场时露出**一整屏空白**（真机报障「二级页返回先白屏一下」）；补间的代际号/取消/落地复核都在宿主内，调用方只提供 `onDismiss`。
设置页开着时页面级 `BackHandler`/`PredictiveBackHandler` 仍须 `&& !settingsOpen` 让位；首页的搜索/选择两条返回也要 `&& !settingsOpen`（藏在设置页后面接管 = 「按了没反应」）。
项目库在**手机**（`smallestScreenWidthDp < 600`）恒竖屏，唯一出口 `applyOrientation()`；转屏请求要**最早发**：预测返回提交（`settlePredictiveBack` 的 `target>from` 分支）时就按**目标页**发一次，不等 450ms 飞出动画跑完、也不排在 `pauseAll()`/`saveSession()` 之后（日志实测那两处分别追加 142ms 与 200ms）；
手势取消（`cancelled`）必须 `applyOrientation()` 还原，否则「手势取消了屏幕却转竖了」。`SettingsOverlayWiringTest` 守两件编译期管不到的事：关闭必须走 `closeSettings()`（直写 `settingsOpen = false` 会跳过恢复播放）、`SettingsScreen` 只能有一个调用点。
离线出图门 `SettingsDialogLayoutTest`（首页 + 6 个二级页逐个出图，明暗各一遍；`SettingsDialogNarrowLayoutTest` 出 320dp × 1x/200% 字阶）+ `ToneCancelRollbackTest`（页脚取消＝回滚：色相·饱和·明度与 prefs 一起退回进入弹窗时的值；
选中勾必须真的画出来（判据是「白或深色像素成片」，不是固定白——勾色随色点亮度变），反向实验改「每个点都画勾」实测变红；行列判定必须用纵向**中心距**，用「纵向范围相交」会把同一行判成两行）。出图门**必须用 `decorView.draw()` 在进程内取像素**，不要 `captureRoboImage` 落盘再读文件——Recording 关掉时它是空操作，测试会拿上一次的旧 png 断言，门永远不会红（本项目实测踩过）。
分段几何由 `SettingsSegmentGeometryTest` 守（5 段 + 段间距 2~4dp + 首段「上角 ≥12dp 且下角 ≤10dp」+ 末段对称；反向实验改「每段都大圆角」实测红）。

- **首页外壳**（2026-10-07）：**三个 tab（视频 / 历史播放 / 收藏）**由 `HomeTab` 枚举定义，**默认 VIDEOS**；枚举常量名是持久化键（`activeTab` 走 `rememberSaveable`、按 `name` 存）——改显示名只许改 `label`，改常量名会让进程被杀后的恢复回落默认 tab。
  **「历史播放」页内再用胶囊组切两个子列表**（播放记录 / 对比会话），各自用 `SaveableStateProvider(section)` 托管；两栏**并列**、不再同屏，故各自**必须画空态**（共用 `EmptyStateHint`）——旧的横滚条是「空表什么都不画」，两栏并列后那样就是一片空白页。
  tab 内容必须用 `rememberSaveableStateHolder().SaveableStateProvider(activeTab)` 托管（`when` 分支一走整棵销毁，容器内部 `rememberLazyListState` 是 `rememberSaveable`、注册随销毁被摘掉 → 切回来滚动位置归零）。
  不上第三方导航组件（见 `AGENTS.md` §3「不上 NavHost」）。
- **底栏两档容器不同，不得同时组合**：`BottomBarStyle.MD3` 也画在**根层底中**（M3 `NavigationBar` + `NavigationBarItem`；`Scaffold.bottomBar` 槽只放等高 `Spacer` 占位，见下条）；
  两档胶囊（毛玻璃 / 液态玻璃）走**根 Box 底中浮层** `GlassCapsuleBar`（不占布局位）。判据：MD3 档 M3 会给容器挂 `SelectableGroup` 语义、胶囊档不会 —— 门 `HomeShellTest`；
  胶囊项必须 `selectable(role = Role.Tab)`。**第 4 项「设置」是动作不是 tab**（`selected` 恒 false、点它开顶层设置覆盖层、**不进 `HomeTab`** —— 设置是覆盖层不是页面，进了会让「进程被杀后恢复」多出一种非法态；
  顶栏不再有设置齿轮）。**底栏按键动画三档**（颜色过渡 / 选中块从旧项那一侧滑入 / tab 内容整页横移），规格只在 `Motion.kt`（`BarSelectedColorSpec`/`BarPillSlideSpec`/`BarPillScaleSpec` + `destinationPagerSpec`），减动效一律 `snap`；
  方向由目的地序号决定，底栏选中块与内容位移**同源**（`barSlideDirection`）。带方向的切换必须用 `HorizontalPager`（`Crossfade` 表达不了方向）；不许退回 `AnimatedContent` + 固定总时长：转场中途改目标时 Compose 从当前进度起步、时长不变 → 剩余越短越快，读起来就是「连按两次第二次更快」（用户 2026-11-17 报并定「换成 pager」）。
  **底栏文案必须 ≤2 字**（读 `HomeTab.bottomBarLabel`，页标题仍用完整 `label`）：320dp × 200% 字阶下四项里 4 个字的「历史播放」会被截断（出图实测），门 `bottomBarLabelsStayWithinTwoCharactersSoTheyFitAtTheLargestFontScale`。
- **悬浮底栏的预留只能进滚动容器的 `contentPadding`**：`FloatingBarReserve = CapsuleBarHeight + 32.dp`（胶囊 64 + 上下 8×2 = 80dp 视觉带，再留 16dp 余量）由宿主算出后经 `bottomInset` 形参交给各 tab，最终落在 `libraryContentPadding(bottomInset)` 与 `pagePadding` 的 `bottom` 上。
  不得写成容器外层 `padding(bottom = FloatingBarReserve)`：那样滚动区在半空被截断，底栏底下只剩页面背景，玻璃看起来就是一块不透明浅色板（真机报障「胶囊底栏/选择栏透不出下层内容」）。门：`HomeShellWiringSupport`（结构：预留不得出现在容器 padding）＋ `HomeShellTest.capsuleTierLetsTheContentRunUnderTheBar`（几何：滚动容器下边缘必须等于窗口底边，改回旧写法实测差 96dp）。
- **选择态用 `SelectionDock` 取代底栏，且与底栏共用同一玻璃档位**（同一个 `BottomBarStyle`）：两档的容器选择同底栏（MD3 走 `Scaffold.bottomBar`、胶囊走浮层）；选中项以 `InputChip` + ✕ 表达，选满 `VideoSelection.canStartComparison` 才出现「开始」。选择态顶栏除「退出选择」外只放**对这批选中项做的事**（当前是「收藏」：把选中视频加入收藏，且**不退出选择态**，用户可接着点「开始」）。
- **收藏页**（2026-10-07）：收藏夹树与视频在**同一个列表**里（`FavoritesTab`，leading 按类型换图标），夹下钻是页面级目的地，**夹内页自带顶栏「← + 夹名」**（标题随层一起滑 = 乙方案），页内不再画「← 当前文件夹名」那种面包屑 —— 2026-10-31 出图发现顶栏 ← 与面包屑 ← 上下叠着，同一页两个返回入口；
  空表自己画空态。数据侧只存**目标身份**（视频 = 绝对路径；`favoriteKeyOf` 是唯一实现，加入与失联判定共用它）：URI / 体积 / 日期**一律不落盘**，渲染时按路径从库里取现成值 —— 于是系统重扫换了 URI **不需要任何事后修补**（参考实现要写 `updateLocalVideoTarget` 正是因为把 URI 当身份存了）。
  找不到对应行的收藏**标记失联、不删除**：行留在原位、不可点、副标题写「找不到该文件」。单条操作用行尾 ⋮（移动到… / 删除），删除**含子孙**。门：`FavoriteLibraryTest`（纯逻辑：幂等/级联/移动三处拒绝/面包屑/失联）、`FavoriteStoreTest`（跨实例读回/坏行跳过/批量写/级联）。
  　**2026-10-31 改版（六项）**：①失联行左侧必须是与缩略图**同尺寸**的实心占位片（`LostMediaBadge` 共用件：`surfaceContainerHighest` + **44dp 影片图标居中**，不画虚线描边——低分辨率屏上会糊成灰线；
  不许各页自己再写一份，2026-10-31 报「被删除的视频背景没有统一」＝历史页 `fillMaxSize()` 场记板 vs 收藏页 24dp 星形）；②失联副标题不再用 `error` 红（那颜色只留给要用户处理的错误）；③行尾 ⋮ 里给「重新定位…」，候选 = 媒体库里**同名**视频（不走 SAF 选文件：拿不到绝对路径，而收藏存的正是路径），落盘 `FavoriteStore.replaceTarget(id, …)` 后 `favoritesRevision++`；
  ④「新建收藏夹」入口在**顶栏 ＋**，列表首行**不留创建卡**（那张卡底色与页面只差 1.03:1，边界看不见）；建完必须**滚到它自己那一条并静态着色**：`FavoriteCallbacks.onAddFolder` **回传新夹 id**（`createdFolderId`），按 `rows.indexOfFirst { it.id == targetId }` 取它在当前层的**真实下标**，`listState.animateScrollToItem(index, scrollOffset = 0)`，着色用 `NewRowFlashHoldProgress` **留到用户自己滚动列表**才消失。
  不许再假定「新夹永远排第一」而直接滚 0：该层只要还有更新的夹子/排序变化就会滚错行（用户 2026-11-02「怎么不像视频库那样定位」）；不许靠一次性动画（真机三次读成「没有反馈」）；整列都闪等于没定位；不许只按 `createdToken` 判，必须配已消费的 `flashedToken` 去重 —— 删掉第一条时首行 id 也会变，否则一次删除也闪（用户 2026-11-02 报障））；
  ⑤顶栏另给搜索（与库页同位置），只过滤**当前这一层**，空态要能区分「没有匹配的收藏」与「还没有收藏」；⑥文件夹副标题 `N 个视频 · M 个收藏夹`（替换原来含混的「N 项」）。**文件夹行的图标与失联占位的影片图标必须一样大**（`LostMediaIconSize` = 44dp，用户 2026-11-04：「收藏夹的文件图标改成和影片大小一样」）；
  不许在 `FolderBadge` 里写死 28dp / 24dp（旧档会让同列两枚图标差一圈）。门：`FavoritesWiringTest.folderBadgeIconIsAsBigAsTheLostMediaIcon`。门：`FavoritesLayoutTest`（失联行与正常行文字左边缘相等、行落在 16dp、列表里没有「新建收藏夹」行、搜索不挪位）、`FavoritesWiringTest`（顶栏两枚入口、搜索词与对话框状态真的传进去、`replaceTarget` 真的落盘、五处列表同基线、行圆角容器、会话卡涟漪只压缩略图）。
  　**夹下钻是页面级目的地**（2026-10-31）：点开收藏夹 = 往 `HomeScreen` 的页面栈压一层 `PredictivePageBackHost(name = "favorite-folder")`，与设置二级页同一套整屏滑（不许再在 `FavoritesTab` 里叠第二层自绘过渡）；
  层级序列 `favoriteTrail: List<Long>` 必须 `rememberSaveable`（不许是普通 `remember`：切底栏再回来就成「有标题、内容是白的」——当年层级存了、叠层进度没存，进度归零 = 夹内那层透明度 0），切 tab 一律清空、收藏夹被删时退到最近存活的一层。
  夹内页 `FavoritesFolderPage` 自带顶栏（`←` + 夹名，标题随层一起滑 = 乙方案）。**不在 `LazyColumn` 里的行（提示条、折叠按钮、页内头部）必须自己补 `LibraryContentHorizontalPadding`**（滚动区的 16dp 只对内边距生效，漏了就是文字贴屏幕边 —— 上一轮漏的正是面包屑）。
  门：`HomeShellWiringSessionsTest.favoritesDrillDownIsAPageLevelDestination`。
- **视频库必须是三态**：加载中（`state.loading && videos.isEmpty()` → `LibrarySkeleton`，与真实容器同一份 `contentPadding` 与列规则、刻意不做呼吸动画；骨架 → 真实内容用 `SkeletonHandoffFadeSpec` **160ms** 淡上来，不许硬切——首帧硬切读成「列表突然跳出来」）／空（`EmptyStateHint` 一类提示 + 导入出口）／有数据。
  不得用 `videos.isEmpty()` 反推「设备上没有视频」——列表初值就是空表而查询跨帧返回，只看空表会让首帧先闪一下空态。门：`HomeShellTest`（加载态两条：`loadingLibraryShowsNeitherTheEmptyNoticeNorTheGrantGuide` + 对照组 `finishedButEmptyLibraryStillShowsTheEmptyNotice`）。
- **刷新只能下拉**（2026-11-02 用户拍板）：⋮ 菜单里**不再有**「刷新」、顶栏**不再画转圈**。库页内容整体包进 `PullToRefreshBox(isRefreshing = gestureRefresh && state.refreshing, …)`：松手才刷、反向退回即取消、过阈值才触发（M3 官方实现自带这三条，不许自己写滑动判定或阈值）。
  指示器只在**手势**触发时亮（`gestureRefresh`）——进入页面/授权回来的自动重查不得点亮它，否则读起来像列表自己在动。重查**真的换了内容**时**只给本次新增的那几行上色**（`LibraryUiState.addedUris` + `newRowFlash`；
  峰值 `NewRowFlashMaxAlpha` = **0.14**，列表本身的透明度**一动不动**）。上色**不靠动画**（2026-11-02 第三次报障后改）：`newRowFlashAlpha` 的 1200ms 时钟只在**收藏页新建夹**那一处用；
  列表里的新增行改传 `NewRowFlashHoldProgress`（落在停住段的静态值），**保持着色，直到用户有别的操作**（按下即算：点行、点顶栏、开始滑）**或满 3 秒**（`NewRowHighlightTimeoutMs`）才消费掉 —— 一次性闪光要求用户恰好在那一秒看屏幕，真机上三次都被读成「有新增却看不见」；
  反过来只认「滚动」会让页面一直泛着底色、读起来像选中态（用户 2026-11-03 拍板）。不许再把整层内容淡入（2026-10-30 用户拍板撤掉：整页先变 15% 再浮回来，真机两次都读成「刷新完闪一下」；起点抬到 0.15 已是这条路的极限，不是能调好的参数）。
  首帧骨架期**不算**刷新（骨架本身就是反馈，两个指示器同时出不叫反馈）。规格只在 `Motion.kt`（`RefreshIndicatorFadeSpec` 160ms / `NewRowFlashSpec` **1200ms 时钟** / `NewRowFlashRiseMs` 120 / `NewRowFlashHoldMs` 600 / `NewRowFlashFadeMs` 480 / `NewRowFlashMaxAlpha` **0.14**；
  减动效一律 `snap`）。高亮只画**新增**那几行：`addedUris` 由宿主按 id 求差集后下发，**只有「缓存为空的首装」与「只是掉了行」返回空集** —— 否则整页亮一遍等于把撤掉的闪一下换个样子搬回来。`addedUris` 是**待播信号**而不是"本次查询的差集"：宿主只在**真有新增**时覆盖它（`if (added.isNotEmpty()) libraryAddedUris = added`），只有界面调了 `LibraryCallbacks.onNewRowsShown()` 才清空；
  判据是纯函数 `shouldFlashNewRows(addedUris, firstNewIndex)`（非空 + 屏上能找到行）。按"每次查询覆盖"下发时，紧跟其后的空重查会在列表页第一次组合之前把它抹掉，冷启动于是永远不亮（真机 2026-11-02 两次报障）。
  高亮画在行/格的**选中底色之上、内容之下**（两者同时出现时仍读得出「这是刚来的」）。刷新状态必须有**最短可见 500ms**（`RefreshIndicatorMinVisibleMs` + `refreshIndicatorRemainingMs`：小库查询只有几十毫秒，不补时长等于没有反馈；
  补时长时内容已落地，只让下拉指示器多留一会儿；延迟后必须复核代际）。新增行要有**插入动画**（列表与网格的 item 都挂 `Modifier.animateItem()`，减动效不挂）。淡入判据不得用「刷新结束」或 `videos` 的实例身份（内容没变的重查、探测补帧率那类局部更新都会白闪一次）；
  判据必须是 **`VideoLibraryQuery.sameContent(old, new)`（按 id 对齐、与顺序无关）** —— 冷启动时缓存播种那份与本次查询结果常只差顺序（MediaStore + 文件系统扫描合流，顺序跨进程不稳定），用列表相等会把每次启动都判成「变了」→ 每次启动闪一下。
  列表排序的**最后一级必须是 id**（`withIdTieBreak`）：名字/日期/体积同值的项只到名称一级时，相对顺序由底层顺序决定，列表会自己换位置。门：`LibraryContentSameTest`（`sameContent` + `addedUris` 四态）、`NewRowFlashRenderTest`（像素：时钟 0.3（停住段）的行必须比时钟 0 的行暗 25~45，强度降到 0.02 实测差 5 → 红）。
  门：`HomeShellTest.theTopBarNeverDrawsARefreshSpinner`（自动重查与手势两态都不得出现「正在刷新」+ 量「搜索」图标左边缘不位移）、`HomeShellWiringLibraryTest.refreshingOnlyHappensByPullingDown`（菜单里没有「刷新」+ 内容包在 `PullToRefreshBox` 里 + 指示器只认手势）、`RefreshMotionTest`（受控时钟取中段必须落在两端之间；
  时长窗口；减动效当帧到位）、`HomeShellWiringLibraryTest.refreshFeedbackIsWiredToTheHostState`。
- **顶部标题一律 `maxLines = 1`**：200% 字阶下标题折行会把顶栏撑到约 150dp（出图实测），顶栏高度必须与字阶无关。
- **视频库的显示设置收在一个「显示方式」面板里**（顶栏那枚图标打开 `DisplayModeSheet`），不再散成「视图切换 / 内容模式切换 / 排序菜单」三枚按钮：面板 = 浏览模式（平铺 / 文件夹 / **树形目录**）+ **两套布局**（视频 `library_view_mode`、文件夹 `library_folder_view_mode`，合成一个键就表达不出「文件夹用列表、视频用网格」）+ 排序（**字段 × 方向**：`library_sort_field` × `library_sort_ascending`）+ 显示内容（`library_display_fields`）。
  **面板里的选项点了即时生效**，没有「确定/取消」——与本页其它开关同一口径，也省掉「取消后状态回滚」那一类坑。面板内的选择器用 `ChoiceBlockGroup`/`ChoiceBlock`（**一整条槽 + 槽内选中块**，2026-10 照 only_player 改的形态：槽 `surfaceContainerHigh`、选中块 `surfaceContainerLowest` 凸起、未选中透明；
  此前"每项各带底片"会读成一排浮块，且未选中与窗体只差几个百分点亮度、成排看像灰印子）；选项**均分铺满**（`distribute = true`，两项就各占一半，不许左对齐留白），因此这些小节**不套**横向滚动容器（无限宽约束下 `weight` 恒为 0）；
  「显示内容」是**实心块 + `FlowRow`**（自动换行、不滚动）。门：`HomeShellTest.displayModeSheetOpensFromTheTopBarAndAppliesImmediately`（打开面板 + 五组都在 + 点一下当场上报 + 勾显示项是**加**不是替换 + 点方向不改字段）、`SettingsPersistenceWiringTest.librarySettingsGoThroughTheSingleWrapperOnTheSamePrefsFile`（新键/读/写清单）、`LibraryUiPreferencesTest`。
- **排序字段比参考实现多一个「日期」**：参考四字段是标题/时长/位置/大小，而日期是本库**现行默认**（最近改动的排前面），去掉它默认排序被迫换成别的、整个列表观感都会变。方向标签**按字段变**（时长写 A-Z/Z-A 读不通，用「短→长/长→短」）。`library_sort` 旧键已删：老存档回落「日期 + 降序」= 旧默认 `DATE_DESC`，**观感不变**。
- **目录树由 `folderPath` 现算，不落盘、不引 Room**（`LibraryFolderTree`，纯函数）：路径串自带全部层级，落盘要多一套失效逻辑；**没有直属视频的中间层照样建出来**（只有 `A/B/c.mp4` 时不建 `A` 会把树断成两截）。树里点文件夹行是**展开/折叠**（不是下钻，否则退化成文件夹模式加个图标）；展开顺序是「子目录整棵 → 本级视频」。门：`LibraryFolderTreeTest`。
- **文件夹进出动效与预测返回**：总览与文件夹内容**两层同时在场**（总览在底、内容叠在上面按 `folderProgress` 位移），**不得写 if/else 互斥** —— 退场那一发里被清掉的那层会立刻消失，观感是「内容先没了、总览才回来」（设置页二级页「首页层必须无条件渲染」是同一个坑）。
  进度 1 = 内容就位、0 = 总览；位移取 `graphicsLayer` 里的 **`size.width`**（图层自身宽度），**不另存 paneSize 副本**（漏报/晚报会算成 0，本项目踩过一次）。**推入式**：旧层（总览）**不动**，新层从右整屏滑入，旧层上压一层按进度驱动的暗化（`DrillScrimMaxAlpha = 0.08f`）—— 两层同时位移会被读成「整页在滑」（真机反馈「不丝滑」后由视差改成推入式；
  `BACKGROUND_PARALLAX_FACTOR` 仍服务对比页那套翻转，不再用于文件夹/收藏夹下钻）。**预测返回与普通 `BackHandler` 必须互斥**（`predictiveBackEnabled` 一开一关），同时启用会让一发返回退两层或直接退出 App；
  手势 progress 拿 `PredictiveBackMotion.interruptStart/applyGestureProgress` 换算成「离开行程」再镜像回进度，不另写一份相反的映射。**补间必须可被打断**（先 cancel 在跑的那一发）且**落地复核出发地**（`openedFolderPath == departure`）——满速补间跑 400ms+，期间用户可能已经点了别的目录，无条件置 null 会把新开的那个关掉。
  **减动效走 `snap`**（不是 `duration = 0`）。门：`LibraryBackNavigationTest.predictiveBackEnabledStillExitsTheFolder`（开关打开后同一发返回仍只退文件夹、且不退出 App）、`HomeShellWiringSessionsTest.folderTransitionIsDrivenByProgressAndKeepsTheTwoBackPathsExclusive`（位移由进度驱动 + 两路返回互斥 + 落地复核 + 减动效分支，其中落地复核**判在 `animateFolder` 函数体内** —— 整文件判会被取消分支里同名的一句满足）。
  **收藏页的夹下钻已不在这条路上**（2026-10-31 改：走页面级目的地与宿主，见 §收藏页）；`FavoritesTab` 里不许再出现 `openedFolderId`/`drillProgress`/`DrillScrimMaxAlpha`/自注册返回处理器。
  门 `LibraryBackNavigationTest.backExitsAFavoritesFolderInsteadOfLeavingTheTab`（行为门：根级无「返回上一级」行 → 点开夹出现 → 按返回消失）。
- **同级内容切换只做淡、不做位移**（**底栏 tab 除外**，它做整页横移，见本条末）：浏览模式三档 / 页头标题与动作槽共**两**处调用（`Regex("rememberContentSwitchSpec\\(\\)")` 计 2；
  第三处「悬浮底栏的 tab 行 ↔ 选择行」2026-11-16 改用 `rememberBarContentSwap()` 的串行两段，见「底栏换场」那条）（顶栏三形态 2026-11-02 已撤出这条：见本条末「顶栏随页面一起滑」），一律走 `ui/theme/Motion.kt` 的 `rememberContentSwitchSpec()`（`ContentSwitchFadeSpec` = `tween(180)`；
  **减动效 `snap()`**）。这几处没有「从哪来」的方向语义，加位移反倒像页面在跳；**层级进出**才要方向感（见上一条）。`Crossfade` 的每一层必须按**自己的键**托管状态（`SaveableStateProvider(tab)`），否则退场层会用新状态渲染、淡变等于没变。
  顶栏那处因为 `Crossfade` 只能吃一个 `targetState`，条件先收成 `HomeTopBarMode` 枚举再分派。门：`HomeShellWiringMotionTest.contentSwitchesUseTheSharedFadeSpecAndRespectReducedMotion`（规格只能在 Motion.kt、减动效必须 snap、三处各恰好一次、树形按 `reducedMotion` 决定挂不挂 `animateItem`）。
  **页面级目的地不在这条路上**（2026-11-01 起走宿主的整屏滑，`ContentShiftSpec`/`rememberContentShiftSpec` 已删）。　**底栏目的地切换是整页横移，由 `HorizontalPager` 承担**（2026-10-31 定形态，参 `only_player`；
  2026-11-01 去掉旧页淡化；2026-11-17 用户定「连按换成 pager」，`AnimatedContent` 整段撤除）：内容区唯一一台 `HorizontalPager`（页序 = `HomeDestination.entries`，三 tab + 设置首页四页，`userScrollEnabled = false`），`LaunchedEffect(destination)` 里按**剩余页距**驱动 —— `remainingPages = targetPage - (currentPage + currentPageOffsetFraction)`，`snapForDestination` 命中走 `scrollToPage`（零动画），否则 `animateScrollToPage(animationSpec = destinationPagerSpec(remainingPages, reducedMotion))`。
  规格：每页 **400ms** + `CubicBezierEasing(0.4f, 0f, 0.2f, 1f)`，`DestinationSlideMinMs = 120` / `DestinationSlideMaxMs = 1_200` 夹取，减动效 `snap()`。
  400ms 这个基数按**峰值速度**定，不靠手感试：220ms + 标准曲线 = 12.4 屏/秒；300ms + 强调减速 `(.05,.7,.1,1)` 因起点斜率是标准曲线的 14 倍、把 70% 位移压在头 1/4 时间，峰值反而 **46.6**（用户 2026-11-16 连报两次「太快」，第二次正是被这条曲线坑的）；
  400ms + 标准曲线 = 6.8，与 Material 整屏转场一致。**时长必须按剩余页距算**：固定总时长 + 从当前进度起步 = 剩余越短越快，就是「连按两次第二次更快」的成因（改前 `AnimatedContent` 实测就是这条）。
  pager 必须 `Modifier.fillMaxSize().clipToBounds()`（否则滑入中的页面画到顶栏/底栏那圈 inset 上）。不许退回「位移 `w / 14` + 交叉淡化」（约 26px，读成「瞬间换完」）、退场那层不许叠 `fadeOut`（半透明旧页透出窗口底色 = 幽灵/发白）、不许只退 1/4 屏（旧的「退 1/4 屏」参数已删）。
  **tab 与设置首页共用同一台 pager 与同一个规格函数**（`destinationPagerSpec`），不许各写一份时长曲线；宿主那套「底栏目的地」整屏横移已随 2026-11-15 改造撤除（`destinationInterpolator()` 已删）。
  门：`tabSwitchingMovesWholePagesWithoutFading`（含「按剩余页距算时长」「设置页必须用同一函数」两条）。**顶栏整体在内容层，`Scaffold` 的 `topBar` 槽留空**（2026-11-03 定；
  此前顶栏跨两层的写法是「闪一下」的成因）：①普通态顶栏由 `HomeTopBar(...)` 画在页面里（`HorizontalPager` 的 page content 内、`SaveableStateProvider` 之外），**无条件在场**——切 tab 时标题与动作跟内容同拍整屏横移，与设置页那种整窗页同形；
  ②选择态/搜索态是跨 tab 的模态状态，画在同一个内容层里、**盖在页面顶栏之上**（`if (topBarMode != HomeTopBarMode.NORMAL)` 的不透明 `Box`，`align = TopStart`），只盖不占位；
  ③`Scaffold(topBar = {})` 恒空 —— 槽是**占位**（把内容推下去），槽高一变就牵动内容区。实测证据（2026-11-03 真机 6.66s 录屏逐帧）：退出选择态那一帧整页下移 **192px = 64dp = 一个顶栏高**、下一帧弹回（槽还没重新测量、页面顶栏已经冒出来），用户读成「闪一下」；
  同一录屏里搜索态进出**零位移**。所以不许再把模态顶栏放回 `Scaffold` 槽、不许再按形态增删页面顶栏（`if (topBarMode == HomeTopBarMode.NORMAL) { HomeTabTopBar(...) }` 会让内容区高度变一次）、不许再"三种形态都画"去钉高度（那就是「两条顶栏上下叠着」，真机 2026-11-03 截图）。
  顶栏画在内容层里时一律 `windowInsets = WindowInsets(0, 0, 0, 0)`（状态栏那段由 `Scaffold` 的 `insets` 让过，再让一次会多一条空白）；模态顶栏的画布必须不透明（否则与下面那条页面顶栏文字叠影）。
  门：`tabTopBarSlidesWithItsPage`（槽恒空 + 页面顶栏无条件 + 模态顶栏在 `HorizontalPager(` 之后 + 两处 `WindowInsets(0, 0, 0, 0)` + 模态画布不透明）、`enteringAndLeavingModalTopBarsNeverMovesTheList`（行为：普通/选择/退出选择/进出搜索，列表首行 y 一律不动；
  反向实验把页面顶栏加回条件渲染 → 实测红）。**tab 内容页必须自带不透明底**（pager 的 page content 里 `Box`/`Column(Modifier.fillMaxSize().background(colorScheme.background))` 包住 `SaveableStateProvider`，一处覆盖三个 tab）：三个页面自己都没有底色，两层同时在场时下层那页的行会从上层页的空隙里透出来 —— 真机 2026-11-01 切到「收藏」途中，行间露出历史播放的片名与「找不到该文件 · 14 小时前」，整屏像两页叠影（删 `fadeOut` 只是把「变淡透出」换成「原样透出」，不解决）。
  门：`tabContentPagesPaintAnOpaqueBackground`。
- **视频信息面板**（`ui/videoinfo/VideoInfoSheet.kt`；列表侧与播放页侧**共用同一套渲染** `InfoBody`，只有数据来源不同）从**选择态顶栏**的「视频信息」进入，且**只在恰好选中 1 个时可用**（多选时「这条视频的信息」指代不明）；
  不可用时**只置灰不隐藏**（行内控件不得随值出现/消失）。参考实现是长按直接弹，我们的长按已经定义成「进选择态」，接在选择态之后两个交互才不打架。数据：文件名/位置/大小/时长/格式来自列表项本身（格式由文件名推，见 `VideoContainerMime`），轨道读数（编解码器/分辨率/帧率/比特率/码流串/音频）走 `media3-inspector` 的 `MediaExtractorCompat`（**同步** `getTrackFormat`）。
  **必须有失败态**：读不出来要画「读不到轨道信息」，画空白会让人以为这个文件没问题。**轨道没写码率时不猜**：另出一行「平均码率」= 文件大小 / 时长，且标签里写明「按大小/时长估算」——把估算值挂在「比特率」下会让人以为读到了容器里的实测值。
  `MediaExtractorCompat` **不实现** `AutoCloseable`（javap 核对过），只能 `try/finally` 显式 `release()`。播放页那侧另有入口：顶栏「更多」菜单里的「视频信息」，数据取自 `player.currentTracks`（详见 `docs/rules-player.md` 的**更多**菜单一条）。
  门：`VideoTrackInfoLabelTest`（未知编码器回落 MIME 原样而不是「未知」占位）、`HomeShellTest.videoInfoEntryFollowsTheSingleSelectionRule` + `videoInfoEntryIsDisabledWhenMoreThanOneIsSelected` + `bitrateTextsKeepDeclaredAndEstimatedValuesApart`。
- **目录白/黑名单是「显示层过滤」，不是「不扫描」**：主源是系统 MediaStore，我们控制不了它的索引范围，所以「显示范围」（`library_scope_included`，空 = 不限）与「管理文件夹」（`library_scope_excluded`）都只在**出去之前裁一遍**。
  文案必须与之一致（叫「显示范围」，不得叫「扫描目录」，否则用户会问「我限制了范围为什么还查得到别的」）。过滤**只写一处**：`VideoLibraryTab` 的 `scoped`（在 `sorted` 之前），后面所有形态（平铺/文件夹/树形、总览条数、文件夹内容）都从它派生 —— 接错一层就会出现「设置生效了、列表没变」这类静默失效。
  `LibraryUiState.videos` **保持全量**：勾选面板要列出被排除的目录，拿过滤后的列表会让面板形成死角（排除了就再也点不回来）。**排除优先于包含**；前缀匹配必须落在**路径分隔符**上（裸 `startsWith` 会让排除 `A/B` 连带排掉 `A/B2`）。
  勾选态显示与点击判据共用一份前缀语义（三态规则见 §「显示范围 / 管理文件夹」），不许两处各写一套。入口在库页溢出菜单（「显示范围…」「管理文件夹…」），与「隐藏文件/目录」「忽略 .nomedia」同族，不进设置页。门：`LibraryScopeTest`（含键钉住）、`HomeShellTest.excludedFolderDisappearsFromTheList`（过滤真的作用到列表）、`HomeShellTest.manageFoldersSheetReportsTheTickedFolder`（面板勾选直接上报）。
- **「帧率」显示项的数据来源**：查询先白拿 `MediaStore.MediaColumns.CAPTURE_FRAMERATE`（**API 30+ 才查** —— minSdk 29 上查未知列会让整次查询失败；且它通常只有相机录像才有），取不到再由**可见行**懒读容器头 `MediaFormat.KEY_FRAME_RATE`（`loadLibraryFrameRate`：结果含「读不出来」进进程级 `LibraryFrameRateCache`，上限 2000、同一 URI 只付一次）。
  这是「列表页不得逐项跑 `MediaExtractor`」的**唯一例外**，且只在用户打开「帧率」显示项时发生。文案 `frameRateText`：保留两位、只去末尾的 0（24.000 → `24fps`、23.976 → `23.98fps`；
  不把 23.976 抹成 24 —— 补帧/超分判读要看这一档），读不到**整项不显示**（同「播放进度」口径）。帧率**不落盘**（不在 `LibraryVideoCodec` 里：查询回来就有，为它改缓存格式不划算）。门：`LibraryRowTextTest`（格式 + 位置在日期之后 + 未知不出项）、`LibraryFrameRateCacheTest`（读不出来也要记住，否则每次滚回来都重开容器）、`HomeShellTest.frameRateDisplayFieldReachesTheRowSubtitle`（宿主 → 行 → 副标题整条接线）、`HomeShellWiringLibraryTest.frameRateIsProbedLazilyPerVisibleRowThroughTheCache`。
- **缩略图取图链路**：**内嵌封面优先** → 系统 `loadThumbnail` 兜底 → null 占位（2026-10-14 用户拍板「甲」，理由见 `docs/design-log.md` 第 36 条：`loadThumbnail` 给的是某一帧，带封面的片子应当显示封面）。
  代价靠三层挡：结果进 `LibraryThumbnailCache`（同一 URI 只付一次）、读取在 `Dispatchers.IO`、只对**可见行**取图；`loadThumbnail` 只认能提供缩略图的 **content URI**，文件系统那一路（`VolumeScanner` 产出的行）是 `file:` URI、必然失败 —— 系统那档对它恒为 null。
  解码必须经 `inJustDecodeBounds` 量尺寸 + `embeddedArtworkSampleSize` 抽样（内嵌封面常按原始分辨率存放，直接解码会瞬时吃掉几十 MB）。门：`LibraryThumbnailFallbackTest`（抽样数学 + 回退顺序 + 调用点必须传 `filePath`）。
  **视频行的取图唯一入口是 `loadVideoThumbnail(context, uri)`**（`media/library/LibraryThumbnailCache.kt`）= `loadLibraryThumbnail` → 取不到再 `VideoThumbnailReader.read` 抓帧并回填缓存：从库点开的行是 MediaStore URI（系统缩略图够用），导入进来的行是 SAF/file URI（系统那档恒 null），只留一条路就有一类永远显示占位图标。视频库 / 历史播放 / 播放列表共用它，各页不要再自己拼「两路兜底」。
- **时长读不到要兜底、缩略图读不到要留出口**（2026-11-15 用户报「视频库两个视频没有时长、一个没有缩略图，但都能正常播放」）：时长一律经 `rememberEffectiveDurationMs(video)`（`DurationBackfill` 每支只试一次；
  读不到仍是 0，不许编 0:00），列表角标、进度条比例、视频信息面板三处必须吃同一个值（`libraryVideoFileRows(video, durationMs)` / `averageBitrateText(video, durationMs)`，漏传只有默认值兜着、编译器不管）。
  缩略图读不到靠自己逐档降级，**不给用户重试入口**：`loadLibraryThumbnail` 一条链跑完四档（内存缓存 → 内嵌封面 → `loadThumbnail` → `VideoThumbnailReader.read` 跨进程抓帧，命中即写回缓存）；
  抓帧档全进程串行（`Semaphore(1)`：起解码器 + `:thumb` 往返，并发会抢显存拖慢列表）；失败记下时间戳、**60s 窗口**内不再重抓，`ThumbnailFailureGuard` 也**只关一个窗口**（`FAILURE_WINDOW_MS`，两处共用同一个常量）——不许做成永久熔断：一次偶发失败（`:thumb` 进程正忙）会把这条视频永久钉在占位图上，只有重启才恢复（2026-11-15 报障的一半原因）。
  过期自动再试，用户切个页面回来自己就好了。不许再给「点一下重跑同一条链路」的按钮：2026-11-15 用户报「按了也没有啥作用」，根因正是列表与历史页各走一套链路（列表那条根本没有抓帧档），点刷新重跑的是必败路径。读不到就画占位 `Icons.Default.Movie`（与「还在读」同外观）。
  门：`DurationBackfillTest`、`LibraryThumbnailChainTest`（四档顺序 + TTL 内不重抓 + `clearGrabFailuresForTest()` 后可重试）、`LibraryThumbnailFallbackTest.embeddedCoverArtWinsOverTheSystemThumbnail`、`ThumbnailProtocolTest.guardReopensAfterItsWindow`（窗口内短路、到期放行且清记录、其它 URI 不受影响；
  时钟注入不真等）。

  **角标与占位图标的位置统一**（2026-11-07 用户定）：时长角标在缩略图**右下**（视频库 `bottom 6dp` 让开 3dp `ThumbnailProgressBar`），占位 `Icons.*.Movie` 图标在**左上**；不要角标右上 + 占位左下的旧组合（两角被占，进度条又贴底，中间一层挤不下）。**播放列表例外**（2026-11-08 用户定）：时长读数搬进第二行（`0:31/16:08`，**不显示体积**），缩略图**不画时长角标**，只留贴底 2dp 进度条与**右上角**「已看完」对勾（16dp 主色圆 + 11dp 白勾，`PlaylistCompletedBadgeSize`）。


## 设计来源与视觉方向

- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题必须统一定义 `ColorScheme`、`Typography`、`Shapes`，一律经 `MaterialTheme(colorScheme, typography, shapes)` 读 token，不在业务组件散落 raw hex、临时字号和无规则圆角。
- **列表行字号单一真源**（2026-11-22）：`ui/theme/Type.kt` 的 `ListRowTitleTextStyle`（16sp/22/Medium）与 `ListRowSubtitleTextStyle`（14sp/20/Normal）是**所有列表行**标题/副标题的唯一来源（对齐 Only Player/miuix：标题 16sp Medium、副标题 14sp）。新增列表行一律引用它，禁止就地 `copy(fontWeight=…)` 或回到 `titleSmall`/`labelSmall`。
- **内部密集面板保留旧字号**（2026-11-22 用户拍板）：`titleSmall`(14sp/Medium)、`labelSmall`(11sp/Medium)、`bodySmall`(12sp/Normal) 继续用于**信息密集的内部面板**——视频（播放）列表、更换视频面板、对比会话视频控制面板、下拉菜单、媒体信息、显示方式面板、提示信息弹窗等及其同类；这些**不要**套用上面的 16/14 列表行 token。两类分工写死：列表页 = 16/14，内部面板 = 旧字号。
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。禁止整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标、仅凭颜色表达状态。
- **显示方式面板**：内部间距照参考 `QuickSettingsDialog`（`SectionSpacing = 14.dp`）—— **节间 14dp、标题→选项 10dp**；「布局」只有**一条**（视频与文件夹共用，点一次两处一起变）；「显示内容」是**实心块**（未选中 = 无描边纯底色块 `surfaceContainerHighest`、选中 = `primary` 实心 + `onPrimary`），不得用 M3 `FilterChip`（未选中态默认带描边，用户报「未选择态不要线条边框」，且选中态太淡「看着不明显」）。门：`displayPanelMatchesTheReferenceSpacingAndHasNoOutlinedChips`。
- **「全部会话」是同一窗口内的页面**（不是 `Dialog`：用户报「像盖了一层弹窗、状态栏被压暗」，而且切页后它还叠在上面、**要按返回才露出对比页**）：点会话必须**先关本页再跳**；页面开着时首页顶栏让位（页面自带「← + 全部会话」）；行内时间用**相对时间** `relativePlayedAt(...)`（与顶部会话卡一致）、缩略图用 `rememberThumbnailSize()`、左右间距用 `libraryContentPadding(bottomInset)`（都是与收藏页/视频页同一份真源）。门：`allSessionsIsASameWindowPageNotADialog`、`allSessionsReusesTheSharedTimeThumbnailAndPaddingSources`。
- **「播放进度」画成缩略图里的进度条**（2026-11-02 用户拍板）：`LibraryVideoThumbnail(progressMs = …)` 贴底画一条 3dp 条 —— 实现是共用件 `ThumbnailProgressBar`（视频库与历史播放同一份，不许各写一套或内联 `LinearProgressIndicator`），**不再进副标题文字** —— 网格格不画副标题，写成文字时这一项在网格布局下等于失效。
  比例换算在 `thumbnailProgressFraction`（没看过、时长不可用一律不画；越界按满格）。条画在选中蒙版**之前**，选中态整格盖住它。门：`LibraryRowTextTest.progressIsDrawnAsABarInsteadOfSubtitleText`、`HomeShellWiringBarTest.watchProgressBarHasOneImplementation`。
  `HomeRenderTest.homeListWithWatchProgressBars`（含一格没看过作对照）。
- **缩略图：内嵌封面优先、系统缩略图兜底**（2026-10-14 用户拍板「甲」）：`LibraryThumbnailCache` 写成 `readEmbeddedArtwork(...) ?: system` —— 系统缩略图（`loadThumbnail`）对视频给的是**某一帧**，带 cover art 的片子应当显示封面。
  内嵌封面比 binder 调用贵，靠三层挡：结果进 `LibraryThumbnailCache`（同一 URI 只付一次）、读取在 `Dispatchers.IO`、列表是 `LazyColumn` 只对可见行取图；若真机快速滑动仍见卡顿，下一步加「廉价探测」（只对 MP4 家族扫容器头有无 `covr` 原子，有才走 MMR）。
  验证素材：`testdata/cover-art-sample.mp4`（封面纯品红）。门：`LibraryThumbnailFallbackTest.embeddedCoverArtWinsOverTheSystemThumbnail`。
- **底栏高度有两个常量，各管一档，不得互相顶替**：`ui/glass/GlassBar.kt` 的 `BottomBarHeight`（= **80dp**，停靠档 M3 `NavigationBar` 的真高，也被选择栏/占位板/提示抬高量引用）与 `CapsuleBarHeight`（= **64dp**，悬浮胶囊的自身高度，用户 2026-11-11「上下间距太大、观感偏肥大」）。
  悬浮档整条视觉带 = 胶囊 64 + 外间距上下各 **8dp** = **80dp**，与停靠档同重（换档时内容不跳）；折射带按胶囊高度的 25% = **16dp**（`CapsuleBarHeight / 4`，不许照抄 80/4=20 的绝对值）。
  **不许为观感去改 `BottomBarHeight`**：它曾经就是 64dp 而真底栏是 80dp，一处错账引发四处 16dp 跳动；改胶囊观感只能动 `CapsuleBarHeight` 与那 8dp 外间距。门：`BottomBarHeightTest.theCapsuleDockMatchesTheDockedBarAsAVisualBand`（胶囊 64 且 64+8×2 = 80）。
  凡是"要跟底栏一样高"的地方都引用它：底栏让位时的占位板、选择栏、玻璃胶囊、页面底部预留、提示抬高量（`FloatingBarReserve` / `BottomTipLift`）。曾经它写成 64dp 而真底栏是 80dp ✗ → 一处错账引发四处 16dp 跳动（切设置/全部会话内容跳、页面最后一行被压、换底栏观感跳、进选择态跳）。
  门：`BottomBarHeightTest` —— 在 **app 同尺寸窗口**（`w320dp-h640dp`）里量**真实** M3 `NavigationBar` 的容器高度并断言相等（量真实组件比钉死数字强：M3 改规范也会红）。
- **玻璃质感是「一个总档 + 按位置覆盖」，不是四枚并列三选一**（用户 2026-11-11：同一个「毛玻璃」要选四次）：`feature/compare/GlassLevel`（`DEFAULT`/`FROSTED`/`LIQUID`）是唯一取值入口，**四处**（`BottomBarStyle` / `ToolbarGlassMode`（工具栏）/ `PanelGlassMode` / `SliderGlassMode`）全部由它的映射函数派生（`toXxx()` 与反向，不许任何一处自己写 `when` 分支）。
  **顶栏彻底不在这四处里**（用户 2026-11-15 拍板）：它只有一个布尔开关 `top_bar_blur`（设置 → 外观 → 界面 → **顶栏模糊**，默认**关**；开 = `ToolbarGlassMode.FROSTED` 的 8dp 模糊 + 固定软边，关 = `ToolbarGlassMode.DEFAULT` + 不透明底），既不跟随总档、也不再分「毛玻璃/液态玻璃」与边界三档；
  不许让 `applyGlassLevel` 顺手改顶栏。旧键只用于迁移：`migrateTopBarBlur(enabled, level, total)`（旧档非 `DEFAULT` → 开，`DEFAULT` 或没设过 → 关）、`top_bar_edge` 不再读。
  改总档 = **四处一起改 + 五个键一起落盘**（`glass_level` + 四个旧键）：只写新键会让下次读档时的迁移把总档推回底栏那一级，用户看到「改了总档，重启后没变」。迁移规则见 `migrateGlassLevel`（四处同级 → 总档取该级、覆盖关；
  四处不同级 → 总档取**底栏**那一级、覆盖**开**、四处旧值原样保留 —— 用户一眼看到的那处档位不会在打开设置页的瞬间变掉）。「按位置覆盖」关闭时四处细分行**不渲染**；「界面」组段数 = `3 + overrideRows(4) + topBarRows(1)`（玻璃质感 / 按位置覆盖 / 覆盖四行 / 顶栏模糊 / 编辑工具栏），写死段数会让圆角与段序号错位。
  门：`GlassLevelTest`（四路映射往返 + 迁移三态 + 未知存档回落）、`SettingsGlassWiringTest`（四处都写、五键都落盘、覆盖开关落盘、界面组只剩一个下拉 + 覆盖开关、段数 `3 + overrideRows + topBarRows`）、`SliderGlassWiringTest.settingsPageHasSliderGlassRowAndWiring`（滑块条那行仍接原回调，经映射）、`TopBarGlassWiringTest.theTopBarHasItsOwnSwitch`（`title = "顶栏模糊"` 存在、档位/边界两行不存在、`migrateTopBarBlur(`、`if (topBarBlur) ToolbarGlassMode.FROSTED else ToolbarGlassMode.DEFAULT`）。
- **底栏槽恒放等高占位、底栏恒在根层**：`Scaffold.bottomBar` 槽**任何时候**都只放 `Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())`（M3 `NavigationBar` 自带导航栏 inset，占位板必须带同一个），真底栏只在根 Box 的底中画**一份**。
  不许再按 `pageLevelOpen` 在「槽」与「根层」之间二选一：那样切页面时底栏节点被销毁重建，且与整窗页 180ms 淡出不同步 → 真机「从设置页切到别的底栏项，底栏先消失、淡出完又突然出现」（2026-10-18 报障）。门：`settingsPresentsAsABottomBarDestination`（`dockedBarSlot()` 只许 1 次调用）、`rootLevelDockedBarIsBottomAligned`。
- **底栏只在「顶层 tab 与设置首页」出现，任何二级页都不出现**（用户 2026-11-11 拍板；主流 App 一致）：二级页集合 = 设置子页 / 全部会话 / 收藏夹内页 / 显示范围与管理文件夹。实现 = `HomeScreen` 的 `DockLayer(blocked, progress, content)`，两档（停靠 / 悬浮）都要套；
  `progress` 取四个覆盖页宿主 + 设置子页宿主 `progressForSibling()` 的 **`minOf`**（任一页就位就藏），与页面**同一条进度**逐帧驱动（不许用 `AnimatedVisibility(布尔)` + 自己的补间：页面还没退完底栏就弹回来）。
  **`graphicsLayer` 的 alpha 只管画、不管命中测试** —— 光淡到 0 会留下一条「看不见却能点」的死区（门 `DockFollowsFullScreenPagesTest.aFadedOutDockDoesNotSwallowTaps` 实测红），所以进度归零后整层必须**离开组合**（`blocked` 布尔量来自 `settingsSubPageOpen` / `showAllSessions` / `favoriteTrail.isNotEmpty()` / `folderScope != null`，由宿主下发、无默认值）。
  **被盖住时不再预留高度**：Scaffold 底栏槽的占位 `Spacer` 与 `contentBottomInset` / `pageBottomInset` 三处都必须跟同一个 `dockBlocked` 一起收（只收一处会让内容在推进/退出时跳一行；
  一处都不收就是「设置子页底部还有空白」）。采样层的层级不变：底栏仍画在采样层之外。门：`theDockHidesWithThePageThatCoversIt`（接线：`progressForSibling()` + `minOf` + 两档各一处 `DockLayer` + 两处状态透传 + 设置页不许自建宿主）、`DockFollowsFullScreenPagesTest`（像素两态 + 触摸）。
- **层级页（全部会话 / 显示范围 / 收藏夹）是整窗页，且共用一层容器栈**：z 序 = Scaffold 内容（含设置目的地）→ 全部会话 → 显示范围 → 收藏夹 → 底栏最上；表面必须铺满**整个窗口**（含状态栏/导航栏区域），否则离场位移带不动那两条。
  容器 = 嵌套的 `PredictivePageBackHost`（见上条），**玻璃底栏的采样层包住整栈、底栏画在采样层外**：采样层只包 Scaffold 内容区时，底栏透出的是被覆盖页盖住的 tab 内容（真机 2026-10-28「管理文件夹页底栏里是历史播放缩略图」）。
  由此**首页顶栏不再让位**（让位会让内容区高度突变 → 进页面 UI 跳动）；停靠档底栏抽成 `dockedBarSlot` **一处实现、唯一调用点在根层**（页面开着时正好画在页面之上，不随页面开关迁移节点）。**整窗页必须吞掉子节点没消费的指针**：收口在宿主前景层的 `Modifier.fillMaxSize().blockPointerFallThrough()`（页面里没有可点子节点的地方——标题行右侧、列表下方空白——点下去会穿给同一父容器里下层的 tab 内容）。
  不必也不许各页自己再挂一份。门：`pageLevelDestinationsRenderFullWindowAtRoot`、`everyPageLevelDestinationSharesOneHostMotion`（设置与 tab 共用 `targetState = destination` + 三个 `HomeOverlayLayer`）、`bottomBarGlassIsStyleDrivenAndOnlyInTheGlassTiers`、`PredictiveBackCoverageTest`（采样层必须包住宿主）、`HomeShellWiringSessionsTest.bothDrillDownLayersBlockPointerFallThrough`（库页两层 + 宿主各有、收藏页没有）。
- **底栏项不许带 ripple**（`indication = null`）：选中反馈由**共享药丸的移动**承担，再叠一层 M3 ripple 会出现「先冒出一个灰块、再切过去」（各项底片已让位，ripple 直接画在透明底上）。门：`allSessionsPageAlignsAndFades` 内那条。
- **贴底提示（Snackbar）只有一个宿主，在首页**：`TopLevelSnackbarHost` 全仓**首页一处**（设置页收首页传进来的 `snackbarHostState`，不许自建 state/宿主）。为什么：Popup 的位置按**父容器**算，两处宿主父容器不同 → 同一个抬高量会差**一个底栏**（真机实测 55dp）。抬高量唯一判据 `bottomTipOffset()` = `BottomBarHeight + 24dp`，不分档、不分页。门：`allBottomTipsUseTheSameHost`、`tipsRenderFromASingleHost`、`bottomTipsLiftAboveTheFloatingBar`。
- **发新提示前先顶掉旧的**：业务侧一律走 `SnackbarHostState.showReplacing(...)`（内部 `currentSnackbarData?.dismiss()` 后再 show），时长固定 `Short`。不许直接 `showSnackbar`（M3 是**排队**的：「收藏 → 取消收藏」会看到第二条等第一条）。门：`tipsReplaceInsteadOfQueueing`。
- **底部面板自适应高度**：`BottomPanel(fixedHeight = null, maxHeight = 屏高比例)` —— 装得下就贴着内容收、装不下才滚。不许写死 `fixedHeight`（会出现「内容全显示完了、下面那截空白还能滚」）。门：`displayPanelWrapsItsContent`。
- **「全部会话」页**：`TopAppBar` 的窗口 inset 归零（宿主已吃过一次，否则标题下移一个状态栏）；进出与设置二级页**同一套整屏滑**（不再单独指定进场形态：宿主只有「整屏滑」一种，同一件事三页三种观感，2026-10-28 报障）；退场期 `BackHandler` 必须让位（`active` 形参）。**行尾入口与其它三个列表页同形**：⋮ + 共用 `AppDropdownMenu`（重命名/删除），不保留长按开底部弹层（2026-10-31 用户拍板「长按不保留」；改前那枚 ▶ 是纯装饰、点了没反应）。门：`allSessionsPageAlignsAndFades`、`theSessionRowOffersTheSameOverflowMenuAsOtherLists`。
- **玻璃档底栏的共享药丸画在独立节点上**（`ui/glass/BarPill.kt` 的 `BarPillIndicator`）：不许挂在玻璃表面那一个节点上用 `drawBehind` —— 玻璃表面是 AGSL 着色器，同节点绘制会被那一层缓存，药丸逐帧变化不重绘，观感就是「只会闪」（真机报障）。几何抽成纯函数 `barPillLeftPx(...)`（内容区 = 整宽扣 `contentPadding`，不扣就整体偏）；落位抽成 `settleBarPill(...)`（减动效 snap）。门：`barPillDrawsInItsOwnNode`、`bottomBarPillIsSharedAndFollowsTheFinger`、`BarPillTest`（几何中段 + 逐帧 + 减动效瞬移）。
- **贴底提示的抬高量只有一处判据**：`ui/glass/GlassBar.kt` 的 `bottomTipOffset()` = `BottomTipLift = BottomBarHeight + 24dp`，**不分底栏档、不分页**（提示宿主是 Popup、锚窗口底，所以停靠档也要抬一个底栏高，否则压住底栏）。门：`bottomTipsLiftAboveTheFloatingBar`、`theTipLiftsForTheFloatingBarToo`。
- **面板内容铺到卡片边**（`ui/glass/BottomPanel.kt`）：卡片只有**外边距 16dp**，内容区**不再叠水平内边距**（参考 `AppDialog` 只有 `.padding(top = 12.dp)`）——叠了每边 = 16+20 = 36dp，内容明显被收窄。两个面板共用该组件，改一处即两处对齐。门：`panelContentGoesEdgeToEdgeInsideTheCard`。
- **面板的紧凑值只作用在显示方式面板**：`ChoiceBlockGroup` 默认 `itemMinHeight = 44.dp` **不得改**（共用件），只有显示方式面板传 **40dp**；小节标题用 `titleSmall`（**14sp**，照参考的 `subtitle`；原来是 16sp）。门：`compactPanelSpacingIsScopedToTheDisplaySheet`。
- **所有贴底提示必须是同一个宿主组件**：首页与设置页都用 `TopLevelSnackbarHost`（自绘 Popup 胶囊：宽度/形状/横滑甩掉/抬高量同源）。不得再用原生 `SnackbarHost`（通栏一条、位置不同 —— 用户报「开始记录与收藏提示不一样」，两张图都拍了）。门：`allBottomTipsUseTheSameHost`。
- **设置页不吃窗口 inset**：宿主（首页 Scaffold）的内容区已 `.padding(insets)` 吃过一次，设置页的 `Scaffold` 必须 `contentWindowInsets = WindowInsets(0,0,0,0)`、`TopAppBar` 必须 `windowInsets = WindowInsets(0,0,0,0)` —— 否则整页含标题下移一个状态栏（用户报「设置标题比别的 tab 低」）。门：`settingsPageTakesNoWindowInsets`。
- **MD3 档选择栏要抬到手势条之上**：写 `modifier.navigationBarsPadding().height(BottomBarHeight)`，**顺序不能反**（`height` 在前会把底栏高的内容再压一次）。悬浮档由调用方加 padding，组件内只管 MD3 档。门：`selectionDockClearsTheNavigationBar`。
- **横向滚动的边缘渐隐**（`ui/theme/ScrollFade.kt`，2026-09-25 统一）：**唯一实现**是 `ScrollFadeBox`（通用横滚容器）+ `Modifier.scrollFadeMask`（`DstOut` 擦除），不得在别处再定义第二份 `scrollFadeMask`（`ScrollFadeWiringTest.fadeMaskHasSingleDefinition` 守；
  此前 `LiquidGlass.kt` 与 `SettingsDialog.kt` 各写一份、后者用的还是被前者注释否定的旧 `background(Brush)` 写法）。**左右两侧都要做**：只判断 `canScrollForward` 时，滑到中间状态左端同样有内容被硬切一半，用户以为「到头了」（真机口径「主题模式的右边做了，左边是否也需要呢」）；
  两侧的渐变方向**必须相反**（右缘 `Transparent→Black`、左缘 `Black→Transparent`，掩码色只取 alpha 用，不能用主题底色）。判据类型分工：接线在不在看 `ScrollFadeWiringTest`（源码结构 6 条），像素真的被擦了看 `ScrollFadeRenderTest`（testDebug，左右各一条 + 装置自检），机制是否 `DstOut` 看 `LiquidGlassToolbarTest.scrollFadeErasesToUnderlay`。
  装置三坑：①下层必须与内容**异色**（白内容 + 白掩码时注入缺陷照样绿）；②滚动位置必须**从中间开始**（位置为 0 时 `canScrollBackward = false`、左缘本就不该有渐隐，测它会误判成缺陷）；③取像素必须在进程内 `decorView.draw()`，不能落盘再读（Recording 关掉时是空操作、门永远不红）。
  当前 4 处横滚全已覆盖：设置页主题模式、设置页双击间隔、色彩风格段（这 3 处走 `ScrollFadeBox`）+ 工具条（自实现左右两侧，因需配液态玻璃的 `matchParentSize`，由 `ScrollFadeWiringTest.toolbarFadeCoversBothDirections` 单独守）。
  检查页的检查方式自 2026-10-02 起改为等宽 5 格、不再横滚（`InspectionModeToolbar`，门 `allFiveInspectionModesFitInOneRowWithoutScrolling`）。
- **跨明暗档的切换用「从点击处扩散」的揭示动画**（`ui/theme/ThemeReveal.kt`，2026-09-25）：深浅档互切时，旧主题那一帧被冻结、新主题从**点击位置**圆形扩散盖满全屏（`ThemeRevealDurationMs = 420`，与颜色渐变的 `ColorTransitionDurationMs` 是**两个独立常量**，各管各的）。
  禁用两件事：①**禁止把 content 组合两次**（经典「旧在下、新蒙上」双层方案）——本项目底层页常驻组合、视频表面是 `TextureView`/`SurfaceView`，组合两份会让表面重绑=黑帧（AGENTS.md「不上 NavHost」同源约束）；
  改用**一份内容** `layer.record { drawContent() }` 抓帧，揭示期间停录、图层里恰是旧主题那一帧。②**禁止把进度归零写成 `LaunchedEffect` 里的 `snapTo(0f)`**——必须在组合期 `remember(reveal) { Animatable(if (reveal == null) 1f else 0f) }`，否则 reveal 变非空后第一帧进度仍是 1、会闪一下新主题。
  旧帧用**反向圆** `clipPath(circle, clipOp = ClipOp.Difference) { drawImage(snapshot) }` 盖在上面（圆内露新、圆外仍旧）。**抓帧必须 `layer.toImageBitmap()` 物化成不可变位图**（2026-09-25 真机报「没有揭示动画」的根因）：`GraphicsLayer` 存的是**绘制指令**不是像素，主题一变图层内容跟着变，「圆外」露出的就是新主题 → 旧帧与新帧同色、看上去只是瞬间切换。
  权威实现 `ThemeAnimator` 的 `ThemeAnimationNode.runAnimationSuspend()` 同样先 `toImageBitmap()` 再 `drawImage`。**揭示期间必须停止录制**（2026-09-25 真机报「先闪一下新底色再出动画」的根因）：`toImageBitmap()` 是 suspend，点击后要等一拍才拿到快照；
  这一拍里 `themeMode` 已变成新档，若此时再 `layer.record{}` 就会把**新主题**录进图层、全屏铺开 = 那一闪。故 `layer.record` 全文件只允许出现在**空闲分支**（`reveal == null`）一次，揭示期（含快照未就绪那一帧）直接 `drawLayer(layer)` 复用图层里残留的旧内容；
  快照状态用 `remember(reveal)` 重建，否则第二次揭示会沿用上一次的快照（反向切换同样闪一下）。对标 `ThemeAnimator` 的 `RecordStatus` 两阶段协议（先捞初始帧、再允许改主题），本项目用「揭示期停录」达到同一效果。
  半径必须取**点击位置到四角的最远距离**（`hypot(maxOf(x, w-x), maxOf(y, h-y))`，不是 `max(w, h)`），圆心 = 点击 Offset。坐标必须做 `positionInRoot` 换算（`onGloballyPositioned` 记自身位置，绘制时 `origin.minus(selfOrigin)`）——不要假设「宿主铺满全屏所以原点重合」，设置页入场时有 translationX。
  触发走 `LocalThemeRevealTrigger`（`staticCompositionLocalOf<((Offset) -> Unit)?>`），不要给 `onThemeModeChange` 加参穿 4 层。门：`ThemeRevealTest`（4 条，纯函数：最远角半径/中心半对角/四象限对称/时长）、`ColorWiringTest.theRevealIsWiredIntoTheSettingsOverlay`（**接线**门）、`ThemeRevealE2ETest`（**端到端**，真点胶囊断言触发+圆心落在胶囊 bounds 内）、`ThemeRevealHostE2ETest`（**宿主级**，装置逐字复刻 `AnimatedVisibility`+`graphicsLayer(clip)`+`Surface`+真 `SettingsScreen`，判据=圆外采样与揭示前逐位相同）。
  **E2E 判据必须拿被点控件的真实 bounds 当参照**，禁止退回「x > 0」「y > 0」这类弱判据——实测反向注入「漏掉 positionInRoot 换算」时弱判据**全绿**（放过真缺陷），改为「圆心落在胶囊 `boundsInRoot` 矩形内」后精确变红（圆心 y=48 vs 胶囊 545~633，偏 497px）。
- **状态栏图标跟随 App 档位而非系统深浅**（`MainActivity.kt` setContent 开头的 `SideEffect`）：`enableEdgeToEdge(SystemBarStyle.auto(...))` **只看系统深浅色**、与 App 内 `themeMode` 无关（且只在 onCreate 求值一次）→ 选「深色」而系统浅色时图标仍是深色、在深背景上隐身。
  修法是按 `themeMode.resolveDark(systemDark)` 重设 `WindowInsetsControllerCompat.isAppearanceLightStatusBars`/`isAppearanceLightNavigationBars`。
  语义是**反的**：`isAppearanceLightStatusBars = true` 表示「背景浅色 → 图标用深色」，故取值要 `!barsDark`。
- **主题模式五档**（`ui/theme/ThemeMode.kt`）：`SYSTEM/LIGHT/CREAM/DARK/AMOLED`，语义对齐参考实现 `REBEL-ROOT/omni-browser`（那版是 `followSystem/dark/amoled/creamy` 四个**互斥**布尔，本项目收成单个枚举）。
  **奶油色只作用于浅色分支、AMOLED 只作用于深色分支**；五档互斥，切走再切回不保留变体（不要另加「奶油色底色」「纯黑」开关——那会把互斥态拆成两组、多出一份状态）。**标签最多两字**（跟随/浅色/奶油/深色/纯黑）：5 项均分 320dp 的 284dp 内容宽，每项约 53dp，三字必被 `ChoiceBlock` 的 `maxLines = 1` 截成「跟随…」。
  **主题行按容器宽自适应**（`ThemeModeChoiceRow`）：`BoxWithConstraints` 实测容器 + `TextMeasurer` 量最宽标签，均分放得下就用 `ChoiceBlockGroup`，放不下改横向滚动（200% 字阶下五个选项会被全压成「…」，离线实拍复现过）。
  判据是**语义**而不是几何：横向滚动会给容器挂 `HorizontalScrollAxisRange`，均分分支没有（量「溢出/右边缘」两分支都是 452>320，无区分力——实测踩过）。
- **整套色阶由种子生成**（`Theme.kt`，2026-09-25 完全联动 Q1=A）：背景/卡片/次级文字**全部跟随色调与莫奈取色**。禁止不要退回「四套手写 base + 只覆盖强调色」——那样开莫奈取色只变主色、背景与组标题纹丝不动（用户实测的原始缺陷），且不会让任何既有门变红，只有 `ColorLinkageTest` 能抓。
  生成器给不出的两项由项目补齐（禁止不要删）：①**奶油档暖化** `warmCreamNeutrals`（生成器不认「奶油」，实测浅色与奶油在生成器下逐位相同，四档 distinct 只有 3）——固定增量 `CreamWarmDelta = 0.080f`、只饰中性色不动强调色与 `error`，且必须**固定施加**（写成「够暖就跳过」会让黄/橙种子与浅色档撞色）；
  ②**`scrim` 半透明**（生成器给不透明纯黑，弹窗/底部弹层会失去层次）。
- **奶油档只压蓝通道**：`warmCreamNeutrals` 算法 = **只把 B 减 `CreamWarmDelta`，R 与 G 都不动**。奶油的「黄」= **R ≈ G > B**，黄味全来自蓝被压下去。**禁止**给 R/G 加系数（曾写成「抬 R + 压 G + 压 B」，那是把 R 与 G **拉开**、出来是**粉／鲑鱼色**：紫种子底色 `#FFF3EE`、卡片 `#FBE2DD`，卡片 R−G 高达 25，真机报「一点都不像奶油」）。
  正确配方下紫种子底色 `#FDF7EB`、卡片 `#ECE6DA`，与旧手写奶油 `#FAF8F5`/`#EAE4DA` **逐通道只差 2/2/0**。增量**不能小**：`0.030` 时紫种子 `#FDF7F7`（G − B = 0，淡粉白，是用户上一次报的形态）；
  `0.080` 才有 G − B ≥ 12 的明确黄味。也禁止向旧色 `#FAF8F5` 锚点插值（实测 `outline` 掉到 1.96~2.59、`onSurfaceVariant` 掉到 2.91~3.67，双双破对比度门槛）。门：`ColorLinkageTest` 的 `creamWarmsByLoweringBlueOnly`（逐位比对浅色档，锁算法形状）、`creamCardsAreWarmToo`（卡片也必须暖）、`creamWarmthIsSubstantial`（暖差 ≥10/255）。
- **色阶生成必须缓存**（`Theme.kt` / `PaletteSwatch.kt` / `ToneSection.kt`）：`colorSchemeFor` 必须包在 `remember(入参...)` 里，色点主色必须 `remember` 后**批量**算（`associateWith`），`ToneSection` 的实时主色同样。
  **为什么是硬要求**：`ColorScheme` **没有覆写 `equals`**（javap 实测 0 个），而 `animateColorScheme` 内部走 `updateTransition` + 48 次 `getTargetState`，`updateTransition` **靠 `equals` 判断「目标值变没变」**——不缓存则每帧新建实例都被判为「目标又变了」，动画**永不收敛**、每帧重置并触发重组，形成自我维持的死循环（真机症状：**「和色调有关的操作之后滑动一直掉帧」+「动画烂完了」是同一个根因**）。
  另：单次完整色阶生成实测 ~0.8ms（SPEC_2025 首次 8ms），8 个色点现算 = 6.2ms/帧，而 60fps 帧预算仅 16.7ms。删掉 `remember` 后**所有功能与色值门照样全绿**（颜色是对的，只是卡），只有真机手感能发现——`ColorWiringTest.colorGenerationIsCachedToAvoidRecompositionLoop` 代机器守。
- **各档硬约束**（换实现载体不等于放宽判据，由 `ThemeSurfaceVariantTest`/`ThemeContrastTest` 守）：`surface` 与 `background` 必须同值（`Scaffold` 用 `background`、顶栏用 `surface`，不同值会在顶栏下留色带，真机报障）；
  `outline` 与 `surfaceContainerHighest` 拉开 ≥12/255（`Switch` 关态描边与底片同色会让开关整个看不见，真机报障）；卡片（`surfaceContainerHigh`）与页面底差 ≥12/255；
  AMOLED 页面底必为纯黑 + 边框差 ≥8/255 + 卡片差 ≥12/255；容器色阶单调。四档底色必须互不相同。**对比度门槛**：`onSurfaceVariant` 对任一底色 ≥4.5:1、`outline` ≥3:1——现在是**全部 8 个种子 × 4 档**都验（对比度成了种子的函数，只测紫种子会漏掉黄/橙这类极亮或极暗色相）。
- **AMOLED 必须自补中性容器压暗**（`Theme.kt` 的 `amoledCrushedNeutrals()`，2026-09-25 回归修复）：生成器的 `isAmoled = true` **只改 `background`/`surface`/`onSurface` 三个色位**，其余 7 个中性容器（`surfaceDim`/`surfaceBright`/`surfaceContainerLowest`/`surfaceContainerLow`/`surfaceContainer`/`surfaceContainerHigh`/`surfaceContainerHighest`）与深色档**逐位相同**（实测两者 `surfaceContainerHigh` 都是 `#2B292F`）→ 卡片与分段底色不变黑，AMOLED 看着就是深色档。
  禁止不要删这个修补（改用「整套交给生成器」时必须带上它）。系数按比例**压暗**而非写死纯灰（保留种子色相与层次）：`surfaceDim 0.18`/`surfaceBright 0.38`/`surfaceContainerLowest 0.10`/`surfaceContainerLow 0.22`/`surfaceContainer 0.32`/`surfaceContainerHigh 0.46`/`surfaceContainerHighest 0.54`/`surfaceVariant 0.28`/`outline 0.82`/`outlineVariant 0.32`。
  最紧的是 `outline` 对**最亮容器**须 ≥3:1，把 outline 系数调到 0.62 实测掉到 2.62:1 破门。**判据必须用「通道和差」而不是相对亮度差**——极暗区 WCAG 亮度分不出来（`Lowest` 深色 `#0F0D13` vs AMOLED `#010101` 亮度差只有 1.0/255，通道和差却有 44）。
  门：`ThemeSurfaceVariantTest.amoledNeutralsAreCrushedTowardBlackNotEqualToDark`（逐色位比对 7 个中性容器，通道和差 ≥20/255）。那三条只覆盖 3 个色位的 AMOLED 旧门（`amoledCardBorderStaysVisibleOnPureBlack`/`cardColorSeparatesFromPageBackground`/`outlineSeparatesFromHighestContainer`）**全都发现不了这个回归**。
- **明暗归属只有一处判定**：`ThemeMode.resolveDark(systemDark)`（`SYSTEM` 读系统、其余四档自决）。业务代码不要自己写 `themeMode == DARK || themeMode == AMOLED`——多一个判定点就多一处漏改；
  禁止也不要读 `isSystemInDarkTheme()` 推当前主题（`isDark` 取 `themeMode.resolveDark(systemDark)`：用户选深色而系统停在浅色时，整页会错用浅色档的主色）。**配色来源只有一处**：`ToneSeed.kt` 的 `colorSchemeFor(seed, themeMode, systemDark, style, specVersion)`——整套色阶（强调色 + 中性色）一次生成，内部唯一调用 `generatedScheme`，风格与色彩空间在此合流（禁止不要拆成两次调用再各取一半色，那样 `primary` 与 `surface` 来自不同规范的色阶、对比度配对不成立）。
  不要在别处再手写一份 hex 表（旧 `AppPalette` 已删）。**色点显示的实时主色必须跟随风格与色彩空间**（`primaryColor`/`primaryColorFor` 要传这两项）——否则用户切到「单色」后主色已变而色点仍是旧色。

## 尺寸、字体与颜色

- **音量条规格**：popover 320dp（`coerceAtMost maxWidth - 16`），锚定对应工具条按钮（竖屏水平居中、横屏贴列左缘），`surfaceContainerLowest`（alpha 0.88）；单路音量条嵌对应 tile 底部控制层上方。三条音量 bar 共享规格：圆角 12dp、高 40dp、左右 padding 12dp、间距 10dp、图标 20dp、数值区 42dp。
- **字重唯一真源 = `ui/theme/Type.kt`**：页面里不写 `fontWeight = ...`、不写 `style.copy(fontWeight=...)`，需要强调就换角色（`titleSmall` = 14sp/Medium 专给行内强调与等宽数值）。唯一例外：`ChoicePill.kt` 的选中态（选中 Medium/未选中 Normal）收在文件内单点函数 `pillLabelWeight()`。
- **排版与形状**：用 M3 类型角色（`titleLarge/Medium/Small`、`bodyLarge/Medium/Small`、`labelLarge/Medium/Small`）；正文不得降到 8~10sp。**禁止硬编码 sp**——统一走 `MaterialTheme.typography`，映射基准 11sp→labelSmall、12sp→bodySmall、13/14sp→bodyMedium、15/16sp→titleMedium、22sp→titleLarge、10sp 微标签升 labelSmall；
  需要差异时用 `style.copy(fontWeight/fontFamily/color)` 覆盖。形状 small 8dp / medium 12dp / large 16dp / extraLarge 24dp；图标按钮保持 Material 最小触控目标。
- **选择器规格**（`ui/theme/ChoicePill.kt`）：独立 16dp 圆角胶囊、裸排（无外层软底槽）、彼此 4dp 间距、高 40dp，选中填 `primaryContainer` + `onPrimaryContainer`，未选中也要有浅色底片 `surfaceContainerHighest` + `onSurfaceVariant`（纯透明时在浅色卡面上成排看像散落文字而非一组选项）。
  **需要"一组里选一个"的语义时改用同文件的 `ChoiceBlockGroup` + `ChoiceBlock`**：组容器是**一整条槽**（`surfaceContainerHigh`），选项在槽内 —— 选中块 `surfaceContainerLowest`（比槽亮一档，像凸起）、未选中透明（槽色透出）。
  2026-10 照 only_player 改成这个形态：此前"每项各带自己的底片"读成"一排浮块"，不成组；且未选中底片与窗体只差 3~6% 亮度，成排看像灰色印子。ⓘ 2026-10 起**显示方式面板**改成**均分铺满**（`distribute = true`，两项就各占一半），因此那些小节**不得**再套横向滚动容器——`distribute = true` 要求容器不是横向无限约束（无限宽下 `weight` 恒为 0，选项会缩成细条）；
  需要换行的组（「显示内容」）改用 `FilterChip` 之外的**自绘实心块** + `FlowRow(maxItemsInEachRow = 3)`，**不滚动**。几何由 `ChoicePillGeometryTest` 守，底色对比由 `SettingsDialogLayoutTest` 守。

- **历史页 = 会话横条 + 播放记录长列表**（F 方案）：顶部横向会话卡（最多 `MaxStripSessions` 张 +「全部」）+ 下面 `HistoryVideoList`；**不得**再引入段切换器与滑动收起（会话是进入对比流程的唯一入口，不能被"切栏"藏起来）；
  「全部」开 `SessionListSheet` 复用同一套会话行（重命名/删除/撤销）；**会话删除与视频删除同一套口径**（用户 2026-12-01 选「方向二」）：点删除那一刻行就从传入列表里滤掉，底部挂 Snackbar「已删除 N 个会话 · 撤销」（`sessionDeleteNotice` 驱动、`showActionReplacing`、Indefinite），一批一个 3.5 秒窗口（键取「有无暂存」，连删多个只倒一次计时），撤销＝整批摘回、窗口走满才动 `sessionStore`；
  不再有行内占位矮条（`UndoPlaceholderSlot` 只留给循环/标记/视频三处）。门：`UndoTipMotionWiringTest.sessionDeleteRemovesTheRowAndUndoesFromTheBottomNotice`、`HomeShellTest.deletingASessionRemovesTheRowAndTheBottomNoticeUndoesIt`，空表也要保留「全部」入口（否则会话空态没有入口可到）。
  **失联行**（文件被删/移走）判据 `historyVideoMissing(video, libraryVideo)`＝**媒体库 URI 且库里查不到** ——不能只看「库里查不到」：「导入…」进来的 SAF 视频本来就不进媒体库列表，那样会把它冤枉成丢失；
  占位用 `LostMediaBadge`（与收藏页同一份），副标题改成「找不到该文件 · 相对时间」（改前只静默少掉体积与分辨率，「21 天前」和正常记录长得一样）。门：`HistorySubtitleTest.subtitleSaysTheFileIsGoneWhenItIs` / `.safImportsAreNotCalledMissingJustBecauseTheLibraryCannotSeeThem`、`FavoritesWiringTest.lostPlaceholderHasExactlyOneImplementation`。
- **「显示范围 / 管理文件夹」是整页覆盖页**（`FolderScopePage`，走 `PredictivePageBackHost`；页内不许再自注册返回处理器，见 §层级页）。头部三段**高度与勾选状态无关**（用户 2026-10 报「勾选后提示行由两行变一行，UI 会跳」）：顶栏 `← | 标题 | ✕`（**✕ 只在有勾选时画**，动作是清除勾选；
  顶栏定高故出现不引起跳动）→ 说明行常驻、`minLines = 2`（不设 `maxLines`：文案是常量，截断只会在 200% 字阶把「一个都不勾 = 不限范围」吃掉；黑名单页文案更长，按一行设计必跳）→ 通栏条带（`Surface(surfaceVariant)` + `heightIn(min = 44.dp)`；
  左「当前：不限范围」/「已选 N 个目录」，右「折叠全部」/「展开全部」**双向**）→ 列表。条带内不再重复计数（原 `6/6` 已删）。树形行复用视频库那一套（`TreeFolderRow` 尾部插槽放勾选框），行副标题写「N 个视频」+「· M 个子目录」；
  空库给一句「媒体库里还没有视频，导入后这里会出现可选目录。」而不是空列表。**交互与三态**（用户 2026-10-30）：**只有勾选框管勾选**，整行与行首箭头都管展开/收起（点行不再勾选）；勾选框是三态 `TriStateCheckbox`，判据与点击共用 `FolderScopeSelection` 一份前缀语义 —— `ON`（自己勾了）／`INHERITED`（被上级捎带包含：**半选 + 降到 38% 不透明**，点它只弹提示「要取消请先取消上级目录」，不改状态）／`PARTIAL`（子孙里有勾：半选，可点，一下清掉整棵子树）／`OFF`。
  不许再写「显示用双向前缀匹配、点击只看自己在不在集合里」两套判据 —— 那会让勾过的父目录永远清不掉（真机 2026-10-30）。求子树必须用 `LibraryFolderTree.allPaths(tree)`（`tree` 只有根节点，`.map { it.path }` 会漏掉子目录）。
  清除 ✕ 用 `FilledTonalIconButton`（带底色；裸 `IconButton` 与标题同色同重、读起来像装饰）。门：`FolderScopePageLayoutTest`（勾选前后首行 y 相同、✕ 出现条件、展开↔折叠双向、副标题计数、空态文案、说明行与状态文字同左基线、行点击只展开、勾选框才改集合、父目录一下清子树、被包含行半选且给提示）、`FolderScopeSelectionTest`（纯函数四态与子树清理）、`MediaActionsWiringTest.scopePageTogglesOnlyFromTheCheckboxAndKeepsTheClearingButtonVisible`。
- **列表页共用一条 16dp 横向基线**：`LibraryContentHorizontalPadding = 16.dp`（用户 2026-10 拍板，M3 标准边距），由 `libraryContentPadding`、范围页头部、列表上方两条提示条共用；
  树行起点只剩缩进 `TreeIndentStep * depth`（不许再自带 4dp —— 16+4=20 就与头部差 4dp）。**收藏行 / 历史播放行 / 会话横条 / 全部会话行一律不得再自带横向内边距**（2026-10-31 用户「都收」：五处列表同一条竖线，行内再叠 12dp 就成 28dp、比同页标题多缩 12dp；
  会话横条 `LazyRow` 的 `contentPadding` 也用同一常量）。门：`MediaActionsWiringTest.listsShareOneHorizontalBaseline`、`FavoritesWiringTest.allVideoListsShareTheSixteenDpBaseline`，几何门 `FavoritesLayoutTest.rowsStartOnTheLexiconLeftBaselineOfSixteenDp`（判文字左边缘 = 16 + 缩略图 104 + 间距 10 = 130dp；
  反向实验把行内 12dp 加回去实测 142.0）。
- **长按选择态顶栏**：退出选择 ✕ 在**最左**（`HomeTopBar` 的 `navigationIcon` 槽），动作位末尾换成 ⋮ 菜单 ——「删除 N 个项目」/「重命名」（仅单选可用）；部分授权时两项置灰，菜单底部留一行**可点**的「当前只授权了部分视频，无法修改」跳系统设置（置灰而不给出口 = 死路）。门：`MediaActionsWiringTest.selectionBarPutsTheExitOnTheLeftAndTheMediaActionsInTheMenu`。
- **视频文件的两个写操作**：①删除是**乐观移除 + 3.5 秒撤销窗口**（用户 2026-11-04 拍板「乙」）：先过应用内 M3 确认框（`DeleteVideosDialog`，2026-10-30 拍板），确认那一刻**立刻**把行按 uri 从列表里摘掉（`withoutUris`），底部挂一条 `Snackbar`「已删除 N 个视频 · 撤销」（`SnackbarDuration.Indefinite`，由宿主 `videoDeleteNotice` 驱动，置空即收起）；
  窗口 = `UndoPlaceholderWindowMs`（3.5s，与会话删除同口径），**过完窗口才动文件**（有「所有文件访问」或 API 29 → `deleteVideosWithoutPrompt` → `VideoFileEditor.delete`；
  没有该权限才回退系统确认 `MediaStore.createDeleteRequest`，用户取消不算成功，那时会连弹两次是权限不足的必然结果）；删成功只做**静默对账**（`refreshLibrary(showIndicator = false)`）。
  撤销、删除失败、系统框取消三处都必须**按原位插回**（`restoreVideoRows`：按原下标、其余行相对顺序不变），不许靠重查还原（整屏会挪位）；不许写回「删完才重查、列表才换」（真机 2026-11-04 报「点了删除有延迟」，全程无反馈）；
  缓存（`libraryVideoCache`）不跟着乐观写 —— 只由对账后的查询写，真删失败或窗口内被杀时冷启动还能把它们找回来；门：`VideoDeletionWiringTest`（顺序：先摘行再等窗口、窗口过完才真删、撤销/失败都还原、提示带「撤销」且 Indefinite）、`VideoDeletionTest`（插回原位、不重复插入）；
  ②改名是**真改文件名**（`createWriteRequest` → `ContentResolver.update(DISPLAY_NAME)`，用户 2026-10 拍板不用本地别名）：对话框只回传基名、扩展名固定不可编辑，空名/含 `/ \ : * ? " < > |`/尾点/同目录重名（忽略大小写）→ 内联红字且确定键禁用，不自动改成 `(2)`；
  改名成功后**必须迁移收藏身份**（`FavoriteStore.retarget`，收藏按绝对路径存 key，不迁移就成了一条点不开的僵尸收藏）；会话/最近播放/缩略图缓存的 key 是 URI，不必迁移。门：`VideoNameRulesTest`、`MediaActionsWiringTest.deletingConfirmsInTheAppAndSkipsTheSystemPromptWhenAllowed` / `renameChangesTheRealFileAndMigratesTheFavoriteKey`。
- **刷新回来的新增行**：只给新增那几行**静态上色**（见 §刷新反馈；判据是**待播集合** `addedUris`，不是版本号变化），定位规则是**本来就在顶部 → 一定对齐到第一条新增；停在中段 → 只在它不在屏上时滚**。「本来在不在顶部」只能取**手势滚动**留下的记录（`listAtTop` / `gridAtTop`，由 `snapshotFlow` 只在 `isScrollInProgress` 时更新），不许现读 `layoutInfo`：本 effect 跑在新数据落位**之后**，那时按 key 锚定的结果是「新增行露半截、首项 offset 为负」，现读会判成「不在顶部、且在屏上、不用滚」——真机 15:53 与 20:24 两次录屏都是这个形态（刷新后新行只露下半截，得手动划上去）。
  `repeat(2) { withFrameNanos { } }` 之后只用来读「新增行在不在屏上」（`visibleIndexes()`）；下标必须从**渲染列表**（过范围白/黑名单 + 搜索之后的 `visible`）的第一条新增算，用 `animateScrollToItem(firstNew, scrollOffset = 0)`（不许永远滚到 0）。
  我们自己发起的定位滚动要置 `autoScrolling`，否则刚滚完就被当成「用户动手」当场把着色消费掉。着色**不常驻**：任何按下（`PointerEventPass.Initial` 只观察不消费）或 `NewRowHighlightTimeoutMs`（3 秒）到期都收掉；
  两页（库页与收藏）同一套口径。门：`HomeShellWiringLibraryTest.newRowHighlightIsDismissedByAnyActionOrTimeout`。列表/网格两档都要接；文件夹总览与文件夹内部不参与，也**不消费**这次新增 —— 回到平铺列表时再上色。
  门：`MediaActionsWiringTest.newRowsAreRevealedAfterTheLayoutSettles` + `HomeShellWiringLibraryTest.refreshFeedbackIsWiredToTheHostState` + `NewRowsFlashDecisionTest`。
- **「显示方式」与「视频信息 / 媒体信息」都是整页**（2026-10 用户多次要求；参考实现里它们是**路由页**，不是弹层）：用**全屏 `Dialog`**（`usePlatformDefaultWidth = false`）承载 —— 只有窗口级承载才盖得住首页的顶栏与底栏；每页自带顶栏「← + 标题」与 `BackHandler`；视频信息那页右上角「更多信息」再进一层「媒体信息」页，返回**连关两层**。

## 组件复用与约束

- **组件映射**：分屏 `SplitComparisonSurface` / 紧凑同屏 `CompactComparisonSurface` / 同画布裁剪 `CroppedComparisonSurface`，三者共用 `SharedComparisonSurface`（在 `ComparisonDisplaySurface.kt` 里按显示模式分派）；设置页由**根层整窗页**的 `settingsContent` 槽渲染（`SettingsScreen`，唯一调用点）。
- **行内控件不得随值出现/消失**：表达「当前不可用」只能用 `enabled=false`（配自绘降透明度——`tint` 是显式传入时不随 M3 `DisabledContentColor` 走），不能用条件显示。控件增删会让该行其余控件横移，若触发点是用户自己的操作（如按箭头改偏移）就是「越交互越跳」。门 `OffsetRowStabilityTest`（含量化注入反向实验）。真机 2026-09-26 一眼否掉条件显示版。
- **组件优先**：用稳定 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。禁止为已有 M3 组件再造低配仿制品；禁止全项目 `SingleChoiceSegmentedButtonRow`/`SegmentedButton`/`FilterChip`（选择器统一走 `ChoicePillGroup`/`ChoicePillItem`）。
- **下拉菜单统一观感**（全仓只走 `ui/AppDropdownMenu`，用户 2026-10-18 拍板）：①**锚点**：菜单必须挂在**只包触发件**的 wrap `Box` 上，不得放进撑满宽度的容器 —— `DropdownMenu` 锚的是父布局节点，否则菜单从行的左边缘/标题那侧弹出（真机 2026-10-02 控制面板参考路、2026-10-18 解码方式各犯一次；
  Popup 是独立窗口、语义坐标分不出两态，**没有位置门**，靠出图复核）；②**圆角、宽度与边距**：`shape = MaterialTheme.shapes.large`（16dp）+ `widthIn(min = MinMenuWidth = 200.dp, max = 屏宽 − 32.dp)`（112dp 排不下「单选圈 + 液态玻璃」，2026-11-12 提到 200dp），随内容自适应；
  **定位自己算**（`MenuPopupPositionProvider`）：水平方向**只平移、不改对齐** —— `x = clamp(锚点左, 16dp, 屏宽 − 16dp − 菜单宽)`（与 Floating UI 的 `shift` + padding 同义）；
  不得回退成 M3 的「start → end 对齐锚点 → 贴窗口」三档 —— 同一控制条上相邻两个触发件会得到一左一右两种对齐（真机 2026-10-20 报倍速菜单偏移）；也不得贴到 0（M3 贴窗口那档是 0，正是「菜单贴边」的来源）。
  **进场动画**由「设置 → 外观 → 菜单动效」决定（`MenuMotion`：两段式/落位/滑入/逐项浮现 × 640/920ms + 关闭；宿主写 `MenuMotionState.current`，菜单组合期读取 ——不用 `CompositionLocalProvider` 再包一层，那会撞 `SettingsOverlayPlacementTest` 的层级判据）：**不做整层 alpha 淡入**（2026-11-10 用户逐帧核对后改「新甲」：容器底与页面底只差 12/255，整层淡到 0.6 时卡片本体看不见、投影却先被读到 → 读成「影子先立起来、卡片后长出来」，落定那一下影子还突然变实；
  整层 `alpha` 只来自 `layerAlpha` 这条动画：**展开方向 `snap()`**（第一帧即实色）、**收回方向仍按 `exitSpec` 淡出**（用户 2026-11-11「收起按以前的来」——不给淡出就会变成盯着一条越缩越细的实心卡片）；
  `alpha` 另供「逐项浮现」档的内容淡入。门 `HomeShellWiringSettingsTest.dropdownMenusKeepAScreenEdgeMarginOnlyWhenNeeded` 守两件事：`this.alpha = alpha` 不许回来、`this.alpha = layerAlpha` + `if (targetState) snap() else exitSpec` 必须在）+ **卡片真长高**（高度 0 → 最终高度，200ms 减速曲线，用户 2026-10-20 选定方案 B —— 圆角与阴影全程跟着卡片走）。
  高度在变 = 布局尺寸在变，所以**外层必须用一个固定高度的空盒子把 `Popup` 撑住**（先 `SubcomposeLayout` 量一次最终高度；测量副本要 `clearAndSetSemantics {}`，且 `Constraints.maxHeight` 必须给上界，否则内部 `verticalScroll` 会抛异常）—— 窗口尺寸恒定，定位器才不会被每帧重算。
  不得用 `AnimatedVisibility` 之类改「是否参与布局」（首帧尺寸不准 → 位置被重算 → 边框跳动）；不得动**缩放**（带阴影卡片缩放时阴影逐帧重算 → 边框闪）；也不得用 `clipRect` 裁剪露出（底边会被切掉圆角与阴影，真机 2026-10-21 报「下半部分圆角有阴影」）。
  位移逻辑是纯函数 `menuPositionX/menuPositionY`，门 `AppDropdownMenuShiftTest` + `AppDropdownMenuPixelTest`（渲染后量真实像素 ≥16dp；边距改 0 实测 0px 变红）；
  ④**箭头**：设置页的**选择行右件一律是 `›`**（`SettingsRowChevron` = `Icons.AutoMirrored.Filled.KeyboardArrowRight`，见「设置页的行只有三种」条），不许出现 `▾`（`Icons.Filled.ArrowDropDown`）与字符 `▾`：选择全是浮层菜单，没有「就地展开」这回事；
  ⑤**选中态按场景**：当前值型（解码方式）用 `RadioButton` + 当前项加粗，参考路保留尾部对勾，命令型（各 ⋮、倍速、循环目标路）**不加**标记。门：`HomeShellWiringSettingsTest.allDropdownMenusGoThroughTheSharedComponent`（除共用件外不得有裸 `DropdownMenu(`）、`theSettingsPagesShareOneSelectionRowGrammar`（值作副标题 / 无 ▾ / 单选圈 / 锚点只包箭头）。
- **列表行 / 卡片：可点击的那一层自己就是圆角容器**（2026-10-31 用户报「长按涟漪和选中态背景是方的」）：行根写成 `Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).combinedClickable(…).background(选中色)` —— 底色与涟漪必然同形，「底色圆了、涟漪还是方的」在结构上不可能再出现。
  不许在外层套 `clipToBounds()` 顶替：那会把涟漪伸到四角的部分切掉，看起来像缺一角；也不许只给 `background` 加 `RoundedCornerShape`（涟漪仍跟点击节点走）。热区不缩，只让绘制内缩。**会话横条卡（历史页）例外**：涟漪只挂缩略图（`combinedClickable(indication = null)` + 缩略图 `.indication(pressInteraction, ripple())`），卡片本体不画 indication —— 整卡一个 `Surface(onClick)` 时，12dp 圆角涟漪会啃掉「N 路 · 时间」那行字（用户 2026-10-31 报「圆角影响到标题下面的字」）。
  门：`FavoritesWiringTest.rowsPaintTheirOwnRoundedShape`（五个文件都有同一个圆角常量、都不许 `clipToBounds()`）、`FavoritesWiringTest.sessionCardRippleOnlyCoversTheThumbnail`。
- **视频表面控件禁用默认涟漪**：铺在画面上的按钮一律 `interactionSource = remember { MutableInteractionSource() }` + `indication = null`（或 `pointerInput` + `detectTapGestures`）——`clickable` 默认的 `LocalIndication` 在视频上表现为一块与控件形状无关的方形暗色块。
- **标识层判定只允许一份实现**：两条渲染路径（逐路 `VideoPane` / 裁剪·整帧 `CroppedVideoPane`）都必须走 `VideoOverlayPolicy.resolve()`（独立徽章三态判定在 `VideoOverlayPolicy.shouldShowDetachedBadge`，有单测），禁止各自拼装显隐判定；调用方**只补垂直上提**，水平内缩只认 `OverlayHorizontalInset = 10.dp`，谁都不许再补。上提量只认 `overlayVisibility.badgeRowRendered`（比 `showBadge` 多排除 markOnly 档，避免悬空上提），不读含 `controlsVisible` 的量（控件一显隐性能条就上下跳）。
- **性能条与长按徽章不在视频标识的淡出层里**：两者各自 `if` 独立渲染——关掉视频标识后不得跟着一起不可见（`overlayAlpha` 的判据是「视频标识开 或 该路是独立路」，两处都只加在 `VideoMetadataOverlay` 自己身上，180ms 淡入淡出，减动效 snap）。
  长按徽章由 `controls.holdActive` + `controls.holdSourceId` 驱动、**只在该长按目标路**渲染（多路同框时长按只作用一路，画每路上会同时出现多个），位置是 `VideoPane` 内 `Alignment.TopCenter`（胶囊样式 `▸▸ 倍速播放中 4.0x`，深色 0.6 alpha）。
  徽章自带 `padding(bottom = 10.dp)`、性能条 `Row` 自带 `padding(vertical = 5.dp)`，两者叠加是 15dp 空档；上提量 `PerformanceStripOverlapOffset = (-11).dp`（`CompareScreen.kt` 顶层常量，两条渲染路径用同一个），收敛到约 4dp 间隙（只回收徽章底 padding 的 `-6.dp` 实测仍留 9dp）。
- **工具条**：三段式——左固定槽 / 中间滑动区 / 右固定槽；**放哪些功能、什么顺序由 `ToolbarConfig`（`feature/compare/ToolbarConfig.kt`）决定**，不再写死位置。默认 = 左固定「播放全部」、右固定「切换布局」，中间滑动区顺序 = 同步/异步（`Sync`/`CallMerge`/`CallSplit` 图标，不用文字表达该状态） → 恢复对齐 → 自动重播 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查。
  用户经 **设置 → 外观 → 「编辑工具栏」** 改（弹窗 `ToolbarEditorDialog`：点可选项加入、长按拖动排序、拖到两端即固定、右上角重置/取消/确认）；配置随会话存档（codec `offset+33`，存 `serialize()` 的**字符串**形态——不得让 `session/` 依赖 UI 类型，同 `displayMode` 存 `"SPLIT"`）。
  竖屏为屏幕底部悬浮胶囊（`ToolbarCapsule`，`shapes.large` 16dp 圆角，高 48dp、上下外边距 8dp、宽屏上限 560dp），**必须渲染在 Scaffold 内容层内**（放外面时页面飞走了胶囊还停在原地）；
  检查页与控制面板打开时胶囊让位。内容底部内缩 `ToolbarScrollInset` = 脚位 + 16。自动隐藏走 `HideOnScroll` 语义（隐藏态不接点击），只认用户输入不认惯性；无滚动可挂的布局改由播放态驱动同一动画。**录制态（`LoopRecordingPhase != IDLE`）下中间滑动区被 A/X/B 三键整组接管**（不往 `ToolbarConfig` 加项、不进「编辑工具栏」）：A=设起点、B=设终点（起点未打时 `enabled=false`）、X=确认或取消——A+B 有效时 X 显示打勾（点击＝加入列表并立即循环），否则显示叉（点击＝丢弃）。
  X 与返回键是仅有的两个退出入口；录制期工具栏**恒不自动隐藏**（三键是唯一入口，藏起来就没法打点/取消）。不得给胶囊加录制描边/脉冲（试过又撤：用户拍板 2026-09-27 去掉，含横屏竖列那种「整列外框」形态）。**打点反馈画在底部进度条上**：草稿区间用 alpha 0.28 高亮 + 两端 3dp 加粗竖线（对比已激活区间的 alpha 0.15 + 2dp 竖线，录制态更实、压在已激活之上）；
  B 未打时高亮只到当前播放位置（跟着画面长）。不要再加到视频卡片顶边那种细带（用户拍板去掉，且它曾整条被视频表面盖住）。三键底色过渡走 **M3 官方 Effects 弹簧** `spring(dampingRatio = 1f, stiffness = 3800f)`（= 官方 `ExpressiveMotionTokens` 的 FastEffects 值；
  damping 1f 是官方要求「颜色不得 overshoot」）、三键外观铁律：**底色**可在点亮/熄灭间过渡，**内容色（字母/图标）任何状态都必须不透明可见**——禁止把 contentColor 也写成 `copy(alpha = 0f)`（会让未点亮的键整颗消失；
  真机报障「刚录制只显示 b」「选中 a 只显示 a」即此）。未点亮底色用可见的浅底片`surfaceContainerHighest`（同 `ChoicePill` 惯例，不用 `Color.Transparent`——它是透明**黑**，lerp 会让浅色底先经过灰，实测 (190,189,191)）。
  被禁用的键（B）外观与另外两键的未点亮态**完全一致**，必须显式传 `disabledContainerColor/disabledContentColor` 指向同一组动画值（否则套 Compose 默认禁用色 = 中性灰 `D9D9D9` 实心圆，一排浅底里只有它抢眼）。
  打勾图标切换用**官方默认形状**：旧图标 `fadeOut(tween(90))` **完全**淡出后新图标才`fadeIn(tween(220, delayMillis = 90))` + `scaleIn(initialScale = 0.92f)` 淡入（M3 明确禁止两枚内容同时半透明重叠：messy frames）；
  打勾方向额外加 `RECORD_KEY_CHECKMARK_DELAY_MS = 60`，取消/离场方向不加。缩放幅度不得加大到 0.55 之类——20dp 小图标上读起来像弹进来。退出走**离场相位**：`EXITING` 期间草稿**原样保留**，`delay(LoopRecordingPolicy.EXIT_MS)` 之后才清——立刻清会让卡片顶部 A→当前 进度带先塌成零宽再淡出。
  `EXIT_MS` 是离场动画与清草稿时机的**唯一真源**，不得在任何地方硬编码等值字面量（`LoopRecordingWiringTest.exitDurationHasSingleSourceOfTruth` 守，实测 `tween(260)` 会被抓）。
- **工具条观感三档**（`feature/compare/LiquidGlass.kt`，设置 → 外观 → 「工具栏观感」：默认 / 毛玻璃 / 液态玻璃，**默认 = 默认档**，键 `toolbar_glass_mode` 按枚举 `name` 存）：走 `io.github.kyant0:backdrop`（两件套：视频区挂 `Modifier.layerBackdrop` 录制、胶囊用 `Modifier.drawBackdrop` 采样）。
  `DEFAULT` = 不透明 `surfaceContainerHigh` + `shadowElevation 3` 现状（**不挂录制层**，零开销）；`FROSTED` = 只模糊**不折射**；`LIQUID` = 边缘折射 + 轻模糊 + 高光。
  三条硬约束：① 玻璃形状必须 `CornerBasedShape`（`shapes.large` 满足），其余 shape 会让 `lens()` 抛 `UnsupportedOperationException`；② 采样源与玻璃件**不能互为父子**（同层录制会自采样），故录制只挂视频区；
  ③ 默认档必须**完全不挂** `layerBackdrop`（挂着就每帧录整个视频区），判据是实现里非玻璃档原样返回 Modifier，门 `disabledLayerAttachesNothing` 守。
  > **折射带必须严格小于胶囊半高**（`ToolbarCapsuleHeight / 2` = 24dp）——这是本档的核心几何约束，也是真机缺陷的直接成因。库着色器是 `if (-sd >= refractionHeight) return 原样;`：`refractionHeight` 是**「距边缘多少像素内做折射」的作用带宽度**，不是透镜厚度。
  一旦 ≥ 半高，**整个元素都落在折射带内**、边缘采样被推到元素之外，观感是「整片被拉糊」= 毛玻璃。曾取 24dp（抄 `LiquidBottomTabs`，那是 **64dp** 高组件、24dp 只占其 37.5%），搬到我们 **48dp** 胶囊上恰好 = 半高 24dp → 真机报「这不是毛玻璃吗，哪里有液态玻璃效果」。
  现 `LIQUID` 用 `band 12dp / amount 24dp`（与本项目胶囊**同高**的 `LiquidButton` 取值），门 `refractionBandStaysInsideCapsule` 由常量与高度**算出**判定（改坏任一边都变红，已双向验证）。
  参考库所有组件都遵循 **`amount = 2 × band`**（`LiquidToggle` 5/10、`LiquidButton` 12/24）。
  > **不要抄错参考对象**：`LiquidButton`（48dp，`blur 2 / lens 12,24`）与 `LiquidBottomTabs`（64dp，`blur 8 / lens 24,24`）参数不同，**按元素尺寸选**，不能混用。
- **控制面板玻璃**（`LiquidGlass.kt` 的 `panelGlass` / `PanelGlassMode`，设置 → 外观 → 「面板观感」：不使用 / 毛玻璃 / 液态玻璃，**默认 = 默认档**（档名与工具栏统一，设置项文字为「默认 / 毛玻璃 / 液态玻璃」），键 `panel_glass_mode` 按枚举 `name` 存）：**三种布局都生效**（竖屏 bottom sheet + 横屏右锚浮层；
  横屏面板同样压在视频上，故**录制层横竖屏都要挂**——曾只挂竖屏，横屏面板采样不到东西、只剩半透明色，真机报「横向的面板没有液态玻璃效果」）。注意这与**工具栏胶囊**判据不同：胶囊在横屏竖排于视频右侧、不重叠，横屏不启用玻璃。**与工具栏档位各自独立**（用户 2026-09-26 拍板；
  面板面积是胶囊 8 倍以上，两处最优档未必相同；旧值 `FOLLOW_TOOLBAR` 静默回落 `OFF`，不迁移）。录制层挂载判据必须**合流全部玻璃消费方**（工具栏胶囊 / 控制面板 / 滑块条，`Modifier.toolbarGlassLayer` 取三个布尔；
  门 `disabledLayerAttachesNothing` 逐路反向实验）。
  >**各档参数必须逐档取，不得写成常量**。`panelGlass` 曾把 `blur`/`lens` 写成常量 ⇒ 毛玻璃档也折射、且两档外观完全相同，真机报「跟随工具栏时液态玻璃没有效果」。`PanelGlassModeTest` 直接比较两档参数守这条（离线渲染验不出来：没有真折射）。
  >**卡面只做一层半透明填色，不得自己再挂模糊**。曾写成卡面也 `drawBackdrop { blur() }` ⇒ **双层模糊**（面板已糊过下层），只增加泛白、不增玻璃感，真机报「看着泛白」；且那层卡面模糊在两档取值相同，会把档位间的模糊差距**淹没**掉（两档因此看起来一样）。这正是 Apple「avoid applying the material to both layers」的字面情形。
  >**卡上可读性靠文字光晕托底，不靠卡面加实**（`Type.kt` 的 `withTextHalo`，WCAG Technique **G17**「provide a halo around the text」）。曾在 `ColorScheme`/`Typography` 层穷举 2304 组参数，确认「看得出玻璃」与「文字达 WCAG」在纯叠色下**无解**（卡面要到 0.70+ 才达标，那时视频只剩约 12%）。
  光晕是画在文字背后的实色、**自己就是文字的直接底色** ⇒ 可读性由「前景色 × 光晕色」决定，与卡面透明度、视频内容**无关**，两个旋钮就此解耦（`panelCardAlpha` 因此能低到 0.32）。落点是**嵌套 `MaterialTheme` 换 typography**（`LocalTypography` 在 material3 里是 internal）：面板文字全部显式传了 `color` 与 `style`，`LocalContentColor` / `LocalTextStyle` / `ProvideTextStyle` **三条路都不通**。
  光晕色取 `surfaceContainerLowest`（跟随主题生成器，`onSurface` 对它达标本就是既有硬约束），故**不要硬编码黑/白**；只覆盖面板子树，不动全局 `AppTypography`。
  >**两档的可见差异必须做在「大面积可见」的维度上 —— 即面板表面色（`PanelGlassMode.surfaceAlpha`），不能只做在模糊量级上**。面板约 **85% 面积是卡片**，卡片只透出约 33% 的光，模糊差异在卡片上被打到三成（实测 16px 尺度：毛玻璃残留 0.15 / 液态 0.73，差 0.58；透过卡片只剩 0.19），而差异明显的分组间隙只有 8dp 宽。故连调两轮模糊倍数（2.0×→2.5×）都被报「两档没区别」；改做表面色后 **0.55 : 0.30**（透出 45% : 70%，差 25 个百分点）才大面积可辨。门 `modesDifferInLargeAreaVisibility` 判「表面色差 ≥20 个百分点且毛玻璃更实」（反向实验：两档取同值 = 被报「没区别」那一版 ⇒ 精确变红）。
  >**两档模糊差距也必须够大**（下限判据，不是目标）。`PanelGlassModeTest` 守：模糊差距 **≥2.5×**（`8/4`＝2.0× 那一版真机报「两档一样」，故阈值必须严于 2×；现值 16/6），折射带 **≥胶囊档 12dp 的 3 倍**（同一绝对值搬到 400dp+ 面板上只占 3%、退化成头发丝；现值 40dp）。**不要照抄小尺寸组件（胶囊/`LiquidButton`）的绝对值当面板参数**——折射/模糊的观感正比于**占元素高度的比例**，不是绝对 dp。
  > **不要移植胶囊的 12dp 折射带**：面板高 400dp+，12dp 只占 3%，折射退化成边缘一条细线。面板取官方 playground **Glass Bottom Sheet** 的 `blur 4 / lens 16,32`（同为 `amount = 2 × band`），Apple 亦明确「larger sizes … more pronounced lensing」。表面色 `PanelGlassSurfaceAlpha 0.50`（高于胶囊 0.40，同源依据「a larger size is more opaque」）。
  > 门 `PanelGlassTest` 两条：玻璃态≠实色（下层纯色、左实右玻）、**采样不错位**（下层左红右绿、**两侧都是玻璃**，断言左红绿各自成立且反向色相为负）。**「把卡内实色块也调淡」要逐个点名，不要把 `ColorScheme` 整体覆盖**——那会连带改掉 `Slider` 轨道、`Switch` 未选中态等 M3 自发取色的控件，并让可读性门算的底色不再真值。当前只点名两处：卡面半透明填色（`panelCardAlpha`）与选项胶囊未选中底片（`LocalUnselectedPillAlpha`，选中态 `primaryContainer` **故意不参与**，否则看不出选中）。
- **滑块条观感三档**（`feature/compare/LiquidGlass.kt`，键 `slider_glass_mode`，设置 → 外观 → 「滑块条观感」：默认 / 毛玻璃 / 液态玻璃，**音量条与亮度条共用一档**，用户 2026-10-05 拍板）：三个落点（工具栏全局音量、工具栏屏幕亮度、逐路·裁剪档内嵌音量）共用 `PopoverSliderBar` + `SliderGlassShell`，`DEFAULT` 不挂录制层、零开销。
  参数走 `GlassSpec`（`blur` / `band` / `surfaceAlpha`，`amount = 2 × band`）：外壳 `SliderShellHeight = 40dp` ⇒ 折射带 10dp（占 25%，与胶囊同比例）、两档 8dp vs 2dp 与 0.55 vs 0.30。
  门 `SliderGlassModeTest` 守「逐档取参 / band 严格小于外壳半高且按 25% 定比例 / 两档表面色差 ≥20 个百分点且毛玻璃更实 / 模糊 ≥2.5×」，判据由常量与元素高度算出，改坏任一边都变红。
  >**玻璃件必须在同一窗口内，且不得位于录制容器内部**。`Dialog` / `AlertDialog` / `ModalBottomSheet` / `Popup` 在 Android 上都是独立窗口（`WindowManager` 子窗口），录制层跨不过去 ⇒ 只会画出半透明表面色 + 高光。故工具栏音量/亮度两条弹层**从 `Popup` 改成页内浮层**（`ToolbarSliderPopoverOverlay`：位置仍由 `ToolbarPopoverPositionProvider` 算，外点收起用全屏透明点击层、返回键用 `BackHandler`，与 `PopupProperties(focusable = true)` 逐项等价）。不得放回 `Popup`（门 `toolbarSlidersAreNotHostedInPopup` 守）。
  >**逐路音量条必须用「本格」的小录制层**（`Modifier.paneGlassRecorder` + `PaneVolumePopover` 自己的 backdrop）：它在本格录制容器**内部**，借页面级那个会采到自己上一帧（拖影）。挂载条件 = 本格音量条打开**且**档位要玻璃。门 `paneVolumePopoverSamplesItsOwnPaneLayer` 守「传的是哪一个」。
  >**通知弹窗与设置页不挂玻璃**（2026-10-05 撤）。通知：毛玻璃/液态两档在 48dp 高的条上真机出**直角亮块 + 深色晕圈**（默认档干净 ⇒ 异常在玻璃的效果层，实测把玻璃挪到外层 `Box`、换 8dp 轻阴影都不能消），用户拍板整条撤除 —— `PopupGlassMode`、键 `popup_glass_mode`、设置行与相关门都已删除，通知回到实色 `primaryContainer`。设置页：`SettingsDialog` 的 `Scaffold` 自带不透明 `containerColor`，整页玻璃被整块盖住、只在缝隙漏出一条视频色带；要大改内层底色才能真显出来，属未做项。
  >**设置页外观卡的「界面」组段数 = `3 + overrideRows + topBarRows`**（玻璃质感总档 / 按位置覆盖 / 覆盖开启时插 4 行：工具栏、面板、滑块条、底栏 / 顶栏模糊开关，恒 1 行 / 编辑工具栏），档位选择统一走 `SettingsPickerRow`（`AppDropdownMenu` + `RadioButton`）；320dp + 200% 字阶下的标签可读性由 `SettingsDialogLayoutTest` 逐行点名（「毛玻璃」「液态玻璃」全页各出现 3 次，必须用 `onAllNodesWithText`）。**已知边界**：冻结帧对比层（检查页）不在格内录制子树里 ⇒ 该状态下逐路音量条退化为半透明表面色。
- **玻璃表面色与渐隐**：胶囊表面色 alpha **0.4**、面板 **0.5**（各按自身尺寸取，见上面两条；「larger size is more opaque」）。0.72 真机实测观感是「盖了层白色遮罩」（胶囊内 (238,228,205) vs 胶囊外视频圆点 (246,195,142)，图案被洗平），门 `surfaceAlphaStaysTranslucent` 用**透出率**判据守（0.4 ⇒ 约 0.6，0.72 ⇒ 约 0.28）。
  滚动边缘渐隐**必须走 `scrollFadeMask`（DstOut 擦除）**，禁止 `background(渐变到胶囊底色)`：叠底色在玻璃态等于叠第二层表面色（0.4+0.4→0.64），末端满 alpha 处出硬台阶（用户报「图标不是渐渐淡出、是被截断的」）；
  DstOut 必须与内容同处 `CompositingStrategy.Offscreen` 图层（挂掩码自身无效，那层里只有渐变矩形）。门 `scrollFadeErasesToUnderlay` 判据 = **末端必须露出下层**——不能用「相邻像素无突跳」，`Transparent→Black` 与 `→White` 在 DstOut 下都无突跳、分不出对错（反向实验实测踩过）。
- **顶栏玻璃是「叠层 + 让位 + 滚动感知」，不是「给顶栏换个底色」**（用户 2026-11-12 拍板乙 + B 无分隔线）：首页 tab 内容是 `Box(fillMaxSize) { 内容(挂 `topBarGlassRecorder`，并挂 `nestedScroll` 收滚动信号) ; 顶栏条 }`，顶栏条**叠在内容之上**、高度 = 状态栏 + `TopBarGlassHeight = 64.dp`（2026-11-16 起通栏，见下）；
  页面自己从 `contentPadding.top` 让出这一份（`libraryContentPadding` 读 `LocalTopBarInset`，不要逐层加形参、也不要用容器外层 padding —— 后者会把滚动区在半空截断）。**静止在顶部时页头完全透明**，内容滚过 8px 才在 120ms 内淡入（`topBarSurfaceAlpha`）；
  不画分隔线/阴影（B 方案：滚动后只有材质差）。**设置页也是这条带子的使用者**（2026-11-15 起设置是内容区目的地），**2026-11-16 起两者一起整窗画**（用户要求消掉「顶栏上下两条分割线」）：外层 `Box` 只让**底边**（`.padding(bottom = insets.calculateBottomPadding())`），带子高度 = `TopBarGlassHeight + statusBarInset`、玻璃铺满整条直到屏幕顶，`HomeTopBar` 用 `modifier = Modifier.padding(top = statusBarInset)` 压到状态栏下面；
  `LocalTopBarInset` 与之一致地提供「状态栏 + 64dp」。不许再把整份 `insets` 让在带子外层：玻璃会被 `clipToBounds()` 裁在状态栏以下，状态栏那一带是不透明底色，交界就是用户说的**上线**（截图实测 Δ−16.8 / y≈152；
  模糊、白纱、渐隐三个参数都只作用在带子内部，调不掉它）。设置页同步整窗：`SettingsLayer` 的 `Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0))` 仍归零（底边外层已让），但 `TopAppBar` **恢复默认 `windowInsets`** 自己吃状态栏，否则标题比 tab 页低一条状态栏（用户 2026-11-15 报「切进设置标题下移很多」）。
  门：`theGlassBandReachesTheTopOfTheScreen`。**顶部固定块只让位一次**（2026-11-16 改：横幅/读数条是**覆盖层**，列表占满整页从玻璃带底下穿过 —— 提示条把列表顶下去时首行永远滚不到玻璃带下方，就是用户报的「模糊没生效」）：视频库页 `contentTopInset = LocalTopBarInset.current + 横幅实测高度`（`bannerHeightPx` 来自覆盖层 `onSizeChanged`，不用常量——文案会换行、字阶会放大），FLAT/文件夹/树形三档统一传 `topInset = contentTopInset`；
  历史播放页无横幅，传 `topInset = 0.dp`。不许再让横幅参与布局（两层都让 = 用户报的「一大段间距」）、也不许无条件传 0.dp（内容会钻进玻璃带）。默认档 = 不挂录制层 + 不透明外壳（零开销）。**九个数来自运行时状态**（`TopBarGlassTuning`：模糊 / 白纱 / 亮度 / 对比 / 饱和度 / 折射带宽 / 折射强度 / 内高光 / 内暗边，外加结构项底边渐隐；
  每维一键落盘 `top_bar_tuning_*`），不再逐档写死常量。亮度、对比、饱和一起走库的 `colorControls(brightness, contrast, saturation)`（反编译确认的形参顺序，`0 / 1 / 1` 是恒等变换）；
  不许把 `vibrancy()` 当降饱和用（它**无参**，只提饱和）。内高光与内暗边走 `drawBackdrop` 的 `highlight` / `innerShadow` 具名参数（`Highlight.Default.copy(alpha = …)` / `InnerShadow.Default.copy(alpha = …)`），不要自绘这两条线（库按圆角与光照算，自绘直边会把圆角元素画成方框）。
  噪点（Acrylic 的去色噪声）与色散（iOS 的 `uDispersion`）库没有对应 effect，本轮不做。调参入口是**临时**的：长按页头标题开「顶栏玻璃（临时）」面板（`Dialog` 必须摘掉系统暗压 `FLAG_DIM_BEHIND` + `setDimAmount(0f)` —— 面板存在的意义就是看清背后顶栏的真实观感，压暗后对比的是假的），面板里除十个滑块（分「模糊与厚度 / 颜色 / 边缘」三组）还列**可切换预设**（`TopBarGlassTuning.Presets`：现行 / iOS 常规 / iOS 通透 / Acrylic / macOS / CSS 常用，数值来源见该类 KDoc；
  饱和上限放到 200% 才容得下网页玻璃的 180%），定稿后连入口一起删。**下分割线不许靠调参掩盖**（用户 2026-11-16 拍板「直接不再显示，而不是调试它」）：软边遮罩必须画在**玻璃之外的一层**——外层 `Box` 挂 `graphicsLayer { alpha; compositingStrategy = CompositingStrategy.Offscreen }` + `drawWithContent` 做 `DstIn`，玻璃是它的**子节点**。
  不许把遮罩链回玻璃自己身上（`glassSurface(...).then(graphicsLayer{Offscreen}.drawWithContent{…})`）：修饰符链外层先画，离屏缓冲里只有遮罩那个矩形、`drawContent()` 里没有玻璃 → `DstIn` 乘空图 = 渐变**从未生效**，用户调多久都不会变。
  **页头四处内容同一台钟**：`TopBarContentFadeMs = 180` 一处常量，退出键自己 `AnimatedVisibility(expand/shrink + fade)` 展开（不许 `if` 瞬时插入：48dp 一出现就把标题起点推右一截）、标题槽横移 1/6 屏宽（1/16 ≈ 24dp 读不出方向）、动作组只淡、底板淡入同一个数。
  退出键要抽成顶层 composable：就地写在 `navigationIcon` lambda 里会命中 `ColumnScope` 重载、报 `DSL_SCOPE_VIOLATION`。门：`theTopBarGlassNumbersComeFromTheTuningState`（九维逐一接线 + 九个键逐一落盘 + 面板十行都在）、`theSoftEdgeMasksTheGlassItself`、`theTopBarContentSharesOneClock`、`theTuningPanelOffersPresetsAndNoDim`。
  播放页顶栏同一套，但**只对 SDR 生效**（非 SDR 走 `SurfaceView` 采不到）。门 `TopBarGlassWiringTest`（录制层 / 柱体真画 `glassSurface` / 让位 / 滚动淡入且无 `Divider` / 设置页不画页头 / 底栏隐藏不留白 / 固定块只让位一次 / 播放页 SDR 判据 / 编辑工具栏必须被渲染）。
- **顶栏软边固定、不再分档**（2026-11-15 撤掉 `TopBarEdgeStyle` 与其键 `top_bar_edge`）：「不加线」与「看不出有一条边」不是一回事 —— 玻璃底板把页头提亮一档、再加 64dp 硬切，下沿就是一条亮→暗的台阶。
  所以软边**无条件**挂上（底板最后用 `BlendMode.DstIn` 竖向渐变吃掉，渐隐比例取自 `topBarTuning.fadeFraction`，且必须与内容同处 `CompositingStrategy.Offscreen` 图层），开关关闭时改画不透明底色。
  不许再引入「白纱硬切 / 无边界」两种分支：用户 2026-11-15 明确「不再区分毛玻璃和液态玻璃，边界也是」。门 `TopBarGlassWiringTest.theTopBarSoftEdgeIsAlwaysOn`（`BlendMode.DstIn` + `topBarTuning.fadeFraction` + `compositingStrategy = CompositingStrategy.Offscreen` + `surfaceColor = MaterialTheme.colorScheme.background` + 全仓无 `TopBarEdgeStyle`）。
- **底栏换场：外壳常驻、只换内容**（2026-11-15 改，替代原来「两个外壳直接 if/else 换」）：悬浮档的 `GlassCapsuleBar` 只有**一个**，里面用 `AnimatedContent(targetState = selecting, label = "barContentSwitch")` 在「导航行」与「选择行」（`SelectionDockContent`）之间换 —— **先进后退、不重叠**：旧内容 80ms 退完，新内容再 80ms 进（`rememberBarContentSwap()`，`BarContentSwapMs = 80`；
  位移 1/16 高度），**外壳与投影不参与动画**。不许让进出同时跑：四个 tab 标签与视频 chip 挤在同一个 64dp 里同时在场、还各自反向移 4dp，就是用户 2026-11-16 报的「选择态底栏出现的视频标题闪一下」（旧做法重建外壳会让胶囊投影从 0 涨上来，用户 2026-11-13 报「切选中态四周阴影闪一下」）。
  选择态由 **`pillAlpha`（`animateFloatAsState` 跟换场时钟：退用 `barSwap.outFade`、进用 `barSwap.inFade`）** 隐去药丸，`pillWidthFraction` 恒为 `1f / pillCount`。
  不许再把 `pillWidthFraction` 按状态打到 0：`BarPillIndicator` 组合期一旦因宽度归零提前 `return`，节点就随状态进出组合，而药丸画在文字**下面** —— 退出选择态时一块 `secondaryContainer` 色的圆角块会在淡入中的 tab 标签底下瞬现，就是用户 2026-11-17 报的「选择态底栏出现的视频标题还是会闪一下」。
  宽度归零只许作为 `Canvas` 内的「这一帧不画」判据。停靠档（M3 `NavigationBar` ↔ 胶囊 `Surface`）**仍是两个外壳**，按 `if (selecting)` 直接换。门 `HomeShellWiringBarTest.selectionDockReplacesTheBottomBarAndSharesItsStyle`（`SelectionDock(` / `SelectionDockContent(` / `targetState = selecting,` / `if (selecting) {` 各 1 处）、`bottomBarPillIsSharedAndFollowsTheFinger`（`pillAlpha` 通道 + `BarPill.kt` 不许有组合期宽度归零的 `return`）、`contentSwitchesUseTheSharedFadeSpecAndRespectReducedMotion`（`label = "barContentSwitch"` + `GlassCapsuleBar(` 全文件 1 处）、`theBottomBarSwapsItsContentOneAfterTheOther`（两段各 80ms、进场的淡入与位移入**各自**带 `delayMillis`、HomeScreen 里不许另写 `tween(BarContentSwapMs`）。
- **顶栏只有一条外壳、三态在同一带子里换内容**（2026-11-15 改）：浏览 / 选择 / 搜索三态共用页头带子里的**同一条** `TopAppBar`（`private fun HomeTopBar(title, navigationIcon, windowInsets, containerColor, actions)`，全文件只此一处；
  标题与动作都是槽位），`when (topBarMode)` 只换槽里装什么 —— 导航图标只 `SELECTION` 给 ✕，标题 `NORMAL`→`Text(tab.label, maxLines = 1)` / `SELECTION`→`Text("已选择 N")` / `SEARCH`→`HomeSearchField`，动作按态分派（库页 `LibraryTopBarActions`、收藏页搜索+新建、选择态 info+收藏+⋮、搜索态 ✕）。
  不许再写成「页面自带一条 + 外层 `AnimatedContent(targetState = topBarMode, label = "modalTopBar")` 覆盖一条」：两条带子叠着 → 用户报「选中态把顶栏盖住、切换像直接被替换」（2026-11-14）。
  也不许退回「一帧换掉」：内容槽的切换走淡入淡出（`ContentSwitchSpec`，`rememberContentSwitchSpec()` 全文件 1 处、尊重减弱动效），不占位、不动内容区高度。选择/搜索态玻璃带**常显**：`targetValue = if (topBarScrollPx > 8f || topBarMode != HomeTopBarMode.NORMAL) 1f else 0f`。
  门：`tabTopBarSlidesWithItsPage`（唯一 `TopAppBar`、`Regex("HomeTopBar\(")` 计 2 = 声明 + 调用、`!label = "modalTopBar"`、`Regex("windowInsets = WindowInsets\(0, 0, 0, 0\)")` 计 1）、`contentSwitchesUseTheSharedFadeSpecAndRespectReducedMotion`、`theTopBarFadesInOnScrollWithoutADivider`。
- **页头自己不许刷底色**：叠在内容上的那条顶栏必须传 `containerColor = Color.Transparent`（`HomeTopBar` 留了形参）。M3 `TopAppBar` 默认刷 `surface`，会把下面的玻璃底板整片盖住 —— 2026-11-13 真机「顶栏没有模糊」就是这条（录屏里顶栏带 112 帧恒为 `(246,247,253)`，方差不变）。门 `theOverlaidTopBarPaintsNoOpaqueSurfaceOfItsOwn`。
- **通栏页头不画投影、模态条不刷底色**：`glassSurface(..., drawShadow = false)` —— 投影在页头下沿会形成一条硬边，看上去就是「分隔线」，而 B 方案是「不加线也不加影」；选择/搜索态的模态条必须用 `containerColor = Color.Transparent` 且外层不刷 `.background(...)`，并且模态期间玻璃带常显（`topBarScrollPx > 8f || topBarMode != HomeTopBarMode.NORMAL`）—— 否则进出选择态等于把页头材质从玻璃切成实色再切回来（用户报的「选中态切换闪一下」）。门 `theTopBarGlassHasNoEdgeAndNoOpaqueModalSheet`。
- **底栏藏起来时，设置页也不许留栏高**：`SettingsScreen(contentBottomInset = if (settingsSubPageOpen) 0.dp else …)`，与首页那三处同源；只收首页不收设置页 = 用户报的「设置子页滑到底还有一大段空白」（实测 92dp）。门 `theSettingsSubPageStopsReservingTheDockHeight`。
- **`glassSurface` 的 `shape` 只能传圆角形状**（`CornerBasedShape`；要直角就传 `RoundedCornerShape(0.dp)`）：库的 `lens()` 只支持圆角矩形，传 `RectangleShape` 会在**挂载时**抛 `UnsupportedOperationException: Only RoundedRectangularShape or CornerBasedShape is supported in lens effects` —— 液态档下一进首页就崩（2026-11-12 真机启动闪退的根因）。约束靠形参类型收窄守（`glassSurface(shape: CornerBasedShape)`），不要退回 `Shape` 再靠门兜。
- **玻璃的已知边界与诊断**：`SurfaceView`（非 SDR 路）内容在独立图层、**采不到**（库作者确认 issue #98），`TextureView`（SDR 路）才有机会采到；采不到不崩，退化半透明表面色 + 高光。横屏竖列与视频区并列不重叠 → 不启用玻璃。
  真机自证日志：`rememberToolbarGlassBackdrop` 起手记 `glass: mode=… runtimeShader=… renderEffect=…`，用它分开「设备不支持」（<33 无折射 / <31 无模糊）与「采样没接上」（能力位 true 却无效果 ⇒ 对照同帧 `pv:…surfaceClass=`）。
  **离线出图看不到真折射**：Robolectric 的 AGSL 编译器编译不了本库着色器（`cannot swizzle value of type 'shader'`，sdk=34 抛异常）；Roborazzi `captureRoboImage` 录本库 `GraphicsLayer` 会让测试进程 SIGSEGV，**出图只用 `decorView.draw()` 进程内取像素**（门跑 `sdk = 30` 覆盖降级路径）。
  降级梯度由库自判：29~30 仅高光/阴影/半透明，31~32 加 `blur`/`vibrancy`，33+ 才有 `lens` 真折射。

> 旧条目的「不做毛玻璃」结论**只适用于 `Modifier.blur`**（糊自身内容而非下层视频）；液态玻璃走的是图层录制 + AGSL 折射，不是同一技术路径，故不构成冲突。
- **工具条滚动位置提升到页面层**：面板打开时胶囊整个离开组合，`ScrollState` 必须由 `CompareScreen` 持有。
- **列表重排**：拖动手势挂**容器**，不得逐项挂 `pointerInput`——列表一重排，逐项的手势节点会被反复重建，拖过一次即失效；且「松手才改顺序」不给其他项让位的反馈。拖动过程中实时改顺序。让位动画（`Modifier.animateItem`）**只在拖动期间**挂，不得常驻：首次测量与增删引起的行数变化都会触发多余位移动画，表现为「刚打开编辑器自己排一次队」与换行掉帧。容器高度不得用逐帧改 Dp 的方式（每帧重组 + Lazy 布局每帧重测量）。
- **测量回调里不得写快照态**：`onGloballyPositioned` / `onSizeChanged` 这类测量回调只许写普通容器（`Map` / 数组 / 普通对象）。写快照态会形成「测量 → 重组 → 再测量」回环，表现为持续闪烁。
- **`pointerInput` 里读外部状态一律经 `rememberUpdatedState`**：block 只在 key 变化时重启，启动时捕获的 lambda 会一直是旧的；直接读会写进已被替换掉的旧 state 对象，表现为控件「拖不动」（色相滑杆与拖动位移都踩过）。
- **弹层**：竖屏胶囊在底部，音量/亮度 popover 从按钮**上方**弹出（横屏仍在按钮左侧）；Popup 必须提升为窗口级定位（锚定 `horizontalScroll` 内子元素会错乱）；窗口级反馈走 `TopLevelSnackbarHost`（视觉规格：`widthIn(min = 半屏宽)` + 左右 16dp 留白 + 贴底）。
  工具栏音量/亮度两条弹层已改**页内浮层**（原因见「滑块条观感三档」）；窗口级通知仍走 `Popup`（`TopLevelSnackbarHost`），**Popup 层级低于 Dialog 窗口**这条结论依旧成立。设置页的导出反馈仍走自己的 `exportFeedback`（Dialog 窗口内的 AlertDialog：导出结果要与动作同屏可见、含文件路径）；
  其它面板内触发的反馈用 panelMessage（3.5s 自动清除，撤销暂存随之作废；字号 `labelSmall`，动作按钮走行尾 `TextButton`）。

## 交互行为

- **裁剪/整帧档（切片 · 整屏整帧）的手势与控制层是设计口径，不是缺口**：手势只含**单指拖动**（竖滑=音量/亮度、横滑=进退，复用 `paneDragGestures`）；**不含**双指缩放、双击分区进退、长按变速与手势提示浮层。
  **手机档**（`smallestScreenWidthDp < 600`）该档格内控制层只留**进度条 + 播放键**（`progressOnly`/`playOnly`），平板/大屏为完整控制条且不含「更多设置」⋮。控制条必须**贴该格底部**：调用方传 `Modifier.align(Alignment.BottomCenter)`，组件内必须真的把它接到 Row 上（曾经声明 `modifier` 却没用，真机表现为进度条顶到格顶）。
  门：`CroppedPaneControlsTest`（档位 + 摆位）、`CroppedPaneGestureTest`（拖动端到端）、`DetachedGestureCoverageTest`（两条路径复用同一份实现）。
- **单路控制层**：控制层必须位于该路视频内部（前进/后退步进、播放/暂停、进度 Slider、时间、每路静音与音量（长按喇叭弹该路音量滑杆）、更多——更多菜单含 独立播放/回到同步、添加标记、重新加载、画面比例、全屏播放）；禁止长按步进键已删除，步进键只做轻点单步。**长按期间及结束后 600ms 内抑制逻辑位置回写**（参考路渲染帧位置滞后于累加目标，立即回写会时间倒退）；进度条走全局 seek 时序，点击无位移直接 seek；播放中自动隐藏，暂停/点击/拖动/选中后出现，隐藏用淡入淡出过渡。性能遥测置于视频顶部（角色徽章下方），不得遮挡底部进度和控制控件；状态优先级 `ERROR > BUFFERING > SELECTED > READY`（性能条显示的状态字同理：错误/缓冲/未就绪/异常/注意/暂停/正常）。
- **右上角按钮语义**：每路视频右上角文件夹 `IconButton` 只表示「更换该路视频资源」，不得与 retry/刷新混用。点击后打开 `ActivityResultContracts.OpenDocument`（`video/*`），保留该路角色和 offset，替换 URI/metadata/thumbnail 并重建该路播放器，不改变参考路与逻辑时间轴。`retry` 只用于 DEGRADED/ERROR 的解码恢复。
- **tab 键盘闭环**：Tab 聚焦、hover 显示控制层、空格操作当前路、Escape 关闭菜单。
- **性能条读数**：漂移当前值是**唯一对外同步质量数字**（detached 路恒为 `'--'`，不显示巨大残差）；注意态仅变橙，不叠文字。
- **画面比例**：三档（适配/填充/裁剪）走 `AspectRatioFrameLayout` 的 resize mode，属全局设置。
- **真机踩坑**：`AnimatedVisibility` 放在 `Column` 内且未加限定名时，作用域扩展重载赢过顶层函数，必须写全限定名 `androidx.compose.animation.AnimatedVisibility(...)`。`ChoicePillGroup` 的出现/消失动画**只能用权重插值**（子项宽度由 `Row` 施加，`expandHorizontally` 无效，会瞬间出现）——新增选项从 `weightFraction = 0f` 动画到 `1f`（`extraOption` + `extraProgress`），其余项宽度由权重重算自然滑移；自定义步长值不在预设里时追加一枚胶囊并占选中态（否则四个预设都不选中，整行看起来「什么都没设」）。
- **手势开关在设置页**「播放 → 外观 → 手势 → 诊断 → 关于」的**手势分组（默认收起，整行可点展开）**；控制面板不留「手势」卡。**亮度手势默认关闭**（全局显示设置，误触代价比该路音量高），其余默认开。
- **手势设置参数不得带默认值**：`MainActivity → CompareScreen → VideoWorkspace → SharedComparisonSurface → VideoPane` 五层里任一环漏传都会静默落到默认 `GestureSettings()`，中间层漏传必须是编译错误。检查页显式传「全关」（`InspectionGestureSettings`），不依赖默认值。两个设置页宿主（`HomeScreen`/`CompareScreen`）都必须传 `onGestureSettingsChange`，其默认空实现已删。
- **视频表面手势**（音量/亮度/进退/双击/缩放/长按全在 `VideoPane` 的 `pointerInput`）逐条约束，每条都挡着一类已修过的真机缺陷：① **轴向锁定**——单指拖动先判竖/横，锁定后本次不再改判（否则斜滑会同时触发音量与 seek）；
  ② 判定阀值用 `LocalViewConfiguration.touchSlop`（AOSP 8dp），禁止**不用固定 px**；③ 音量/亮度按**手势起点**的左右半屏判定（用拖动中的当前位置会让手指滑过中线时中途换功能）；④ 竖滑用「起始值 + 浮点累计比例」，禁止**禁止每帧从「当前值 + 本帧位移」重算**（音量是 Int，`.toInt()` 截断向零会让正增量永不进位、负增量每帧都生效）；
  ⑤ 亮度写 `window.attributes` 按**时间**节流（≥16ms），不按变化量去重（按 1% 去重会「跳不过 1% 就不写」，观感像卡住）；⑥ 竖滑基准 = 短边 ×0.8；⑦ **多指分流**——单指拖动分支先检查「当前是否多指」并放弃（否则双指缩放的横向分量会被判成滑动进退），保留 `transformable(canPan = { scale > 1f })` 官方逃生舱；
  ⑧ 手势闭包经 `rememberUpdatedState(controls)` 读最新值——`pointerInput` 的 key 只有 `video.id`/`gestures`（加 `controls` 会让拖动中的手势反复重启），闭包按值捕获的是创建那刻的快照，值型字段（`brightness`、`sourceVolumeOpenFor`）会永久停在初始值；
  ⑨ 双击必须**真的 seek**（初版只闪提示没提交）；分区为「左/中/右三分 + 中央播放暂停」，跳幅档位 5/10/15/20/25/30 秒、默认 10；
- **手势提示的生命周期**：手势中常显、松手后延时收；音量/亮度 1.5s、进退/双击 700ms）由 `feature/compare/GestureFlashLifetime.kt` 统管——手势期间 `deadline = null` 不回收，只有 `endGesture`/`showOnce` 才起计时，不能用「拖动中每帧重开计时」或固定时长+文本当 key 近似。
- **亮度只能有一条数据通路**：手势与工具栏弹层都读 `PerVideoControls.brightness` / `.onBrightnessChange`，统一走 `applyBrightness`；`window.attributes` 写入只允许一处出口。
- **命名去重**：工具栏的「播完回到片头」叫**自动重播**（`autoReplay`，图标 Replay），面板里的 A-B 区间叫**区间循环**（图标 Repeat）——禁止两者不得同叫「视频循环」（一个名字指两个功能）；面板内「同步恢复」只作分组标题，动作按钮叫**恢复对齐**，不得与分组标题及工具栏的恢复图标三名同词。
- **控制面板「同步」卡**：卡内只有参考路 + 各路偏移行（**参考路行可切换**：点右侧 `视频 N · REF` 开下拉列全部路、当前参考带对勾；切换语义走 `SourceRolePolicy`——原参考路变「未分配」、不互换；弹层锚点按「下拉菜单统一观感」那条；
  该位置无源码门（Popup 是独立窗口、语义坐标分不出两态），由出图 `panel-reference-switch.png` 复核；门 `ControlPanelLayoutTest.referenceRowOpensMenuAndSwitchesAnchor`）（**值 + `‹` `›` + 铅笔**；
  值格式 `+30ms`/`−20ms`/`0ms`，**必须带符号**——裸数字读不出提前/延后、与同卡 `mm:ss` 混读，且要与按钮语义同向；`‹`/`›` 是 `±10ms`）+ **偏移归零钮**（`RestartAlt`，常驻；偏移= 0 时 `enabled=false` 置灰、点击无效）+ 区间循环行（空态 Waves 图标或草稿 `mm:ss → mm:ss` 文案，**常驻占位**；
  右侧一枚**「● 录制」键**，点击关面板并进入录制态，打点交给工具栏 A/X/B）+ 循环预设列表。不得再回退成旗标/终点/加号三键——那三键要求用户先关面板才能打点，面板一关键就没了。禁止**没有「恢复对齐」行**（与工具栏同一入口，面板不重复）；
  循环备注默认是一枚**行内铅笔图标钮**（弹 Dialog 编辑），有备注时只显示一行文字、不再有整宽输入框。面板反馈行 `panelMessage` 的位置固定在同步卡最下层（循环列表 + 「清除全部预设并退出循环」行**之后**、同步卡闭合之前）——不插在循环列表中间（会把下面的卡整体推下去）、不移到三张卡之外（折叠态下滑不到）。
- **撤销类提示的进出场**（顶层 Snackbar / 恢复状态气泡 / 面板反馈行）统一「从底升起 ↔ 反向收回」，三处的运动实现只在 `ui/theme/Motion.kt`（浮层升降走 M3 FastSpatial 数值 + FastEffects 淡入淡出；
  面板反馈行由行自身高度承载、`expandVertically`/`shrinkVertically` 取 `Alignment.Top`，时长 `PanelFeedbackFoldMs` 必须短于承载它的 `animateContentSize`）。
  宿主要留到退场跑完才拆（浮层判据 `needsUndoTipHost()`、反馈行判据由调用点传 `interactable`）——**只看数据是否为空当帧拆窗口，退场动画永远不播**。**减动效一律 `snap()`，禁用 `EnterTransition.None`/`ExitTransition.None`**：`visibleState` 版 `AnimatedVisibility` 在零动画下过渡永不结束（`currentState` 恒 true）→ 宿主永久留存，等于一个吞触摸的空窗口。
  **退场期一律不可交互**（反馈行动作按钮 `enabled=false`、气泡 `enabled=false`）：暂存此刻已作废，再点会凭空冒出新提示或平白 seek 回开头。带 `actionLabel` 的 Snackbar 必须**显式**传 `SnackbarDuration.Short`（M3 默认走 Indefinite = 永不自动消失）。
  门：`ui/theme/UndoTipMotionWiringTest`（接线唯一性/宿主保留/显式时长）+ `ui/theme/UndoTipRetractTest`（退场期驻留与不可点、减动效当帧拆）。
- **播放速度**：控制面板「播放与显示 → 速度」滑块 0.5x~2x（4 停），另有「长按快进速度」滑块 2x~8x（默认 2x，持久化 `hold_speed`）；单路 ⋯ 菜单 4 档（0.5x/1x/1.5x/2x），选择即时生效。

- **隐藏目录是两个独立开关，不是一个**（2026-10-07 拆开，键 `library_index_hidden` / `library_ignore_nomedia`，**默认均关但含义相反**）：`indexHidden` 关 = 不索引 `.` 开头的目录与文件；
  `ignoreNoMedia` 关 = **不忽略** `.nomedia` 目录（对齐 only_player 的 `shouldIgnoreNoMediaFiles = false`）。不得合成一条：合成后用户没法表达「只忽略 .nomedia、但仍不索引点目录」。
  读数行（「查到 N 个」/「系统媒体库没有返回」）只在 `indexHidden` 为真时出现。门：`LibraryUiPreferencesTest.theTwoHiddenFolderSwitchesAreIndependentAxes` + `theMergedHiddenFolderKeyStaysGone` + `VolumeScannerTest.prunePolicyKeepsTheTwoSwitchAxesIndependent`。
- **设置页「播放」组含「后台播放通知」一行**：文案随值（已开启 / 未开启），但**按钮只能置灰、不得消失**（`enabled = !notificationsGranted`）—— 这是「行内控件不得随值出现/消失」在设置行上的实例。判据 `NotificationPermission.isGranted(sdkInt, runtimeGranted)`：API 32 及以下恒真（那条权限那时还不是运行时的）。门 `NotificationPermissionTest`。

## 修改前后的验证要求

- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 与横屏截图、文本/控件溢出检查；**必须含 125%/150%/200% 字体缩放模拟**。播放连续性、多路渲染、控制层自动隐藏、资源替换、双指缩放（检查页）、主题、屏幕方向必须真机确认。
- **控件清单核对**：任何 UI 重构/主题/面板重写后核对既有控件仍在（音量滑杆、速度控制、标记文本、模式开关、暂停帧检查、视频徽标）。**发现某控件消失时，先 `git log -S"<控件名>"` 找到是哪个提交丢的、读懂当时的意图，再决定补回还是确认删除**。
