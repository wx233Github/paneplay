# UI 与交互规范（VideoCompare）

> 本文件是 `AGENTS.md` 的下沉明细，**改 `feature/`、`ui/theme/`、控制面板、设置页或手势前必读**。
> 常驻索引在 `AGENTS.md` §4；总则：以 Android Compose 实现为准，静态 HTML 只做行为镜像。


> 以 Android Compose 实现为准，静态 HTML 只做行为镜像，禁止用静态稿反向决定架构。

## 页面与布局结构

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

## 设计来源与视觉方向

- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题必须统一定义 `ColorScheme`、`Typography`、`Shapes`，一律经 `MaterialTheme(colorScheme, typography, shapes)` 读 token，🚫 不在业务组件散落 raw hex、临时字号和无规则圆角。
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。🚫 整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标、仅凭颜色表达状态。

## 尺寸、字体与颜色

- **音量条规格**：popover 320dp（`coerceAtMost maxWidth - 16`），锚定对应工具条按钮（竖屏水平居中、横屏贴列左缘），`surfaceContainerLowest`（alpha 0.88）；单路音量条嵌对应 tile 底部控制层上方。三条音量 bar 共享规格：圆角 12dp、高 40dp、左右 padding 12dp、间距 10dp、图标 20dp、数值区 42dp。
- **字重唯一真源 = `ui/theme/Type.kt`**：页面里🚫 不写 `fontWeight = ...`、🚫 不写 `style.copy(fontWeight=...)`，需要强调就换角色（`titleSmall` = 14sp/Medium 专给行内强调与等宽数值）。唯一例外：`ChoicePill.kt` 的选中态（选中 Medium/未选中 Normal）收在文件内单点函数 `pillLabelWeight()`。
- **排版与形状**：用 M3 类型角色（`titleLarge/Medium/Small`、`bodyLarge/Medium/Small`、`labelLarge/Medium/Small`）；正文不得降到 8~10sp。**禁止硬编码 sp**——统一走 `MaterialTheme.typography`，映射基准 11sp→labelSmall、12sp→bodySmall、13/14sp→bodyMedium、15/16sp→titleMedium、22sp→titleLarge、10sp 微标签升 labelSmall；需要差异时用 `style.copy(fontWeight/fontFamily/color)` 覆盖（检查页冻结时间大数值 18sp 允许 copy 覆盖）。形状 small 8dp / medium 12dp / large 16dp / extraLarge 24dp；图标按钮保持 Material 最小触控目标。
- **选择器规格**（`ui/theme/ChoicePill.kt`）：独立 16dp 圆角胶囊、裸排（无外层软底槽）、彼此 4dp 间距、高 40dp，选中填 `primaryContainer` + `onPrimaryContainer`，未选中也要有浅色底片 `surfaceContainerHighest` + `onSurfaceVariant`（纯透明时在浅色卡面上成排看像散落文字而非一组选项）。**选项直接坐在弹窗体面上时改用同文件的 `ChoiceBlock`**（底片取 `surfaceContainerLowest`＝与窗体同色，靠选中填色区分）——弹窗体面与 `Highest` 只差 3~6% 亮度，成排看像灰色印子。二者横向滚动容器里都必须 `distribute = false` + `itemMinWidth`（无限宽约束下 `weight` 解析为 0，选项会缩成细条）。几何由 `ChoicePillGeometryTest` 守，底色对比由 `SettingsDialogLayoutTest` 守。

## 组件复用与约束

- **组件映射**：分屏 `SplitComparisonSurface` / 紧凑同屏 `CompactComparisonSurface` / 同画布裁剪 `CroppedComparisonSurface`，三者共用 `SharedComparisonSurface`（在 `ComparisonDisplaySurface.kt` 里按显示模式分派）；设置页整屏由 **MainActivity 顶层覆盖层**渲染（`SettingsScreen`，唯一调用点）。
- **组件优先**：用稳定 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。🚫 为已有 M3 组件再造低配仿制品；🚫 全项目 `SingleChoiceSegmentedButtonRow`/`SegmentedButton`/`FilterChip`（选择器统一走 `ChoicePillGroup`/`ChoicePillItem`）。
- **视频表面控件禁用默认涟漪**：铺在画面上的按钮一律 `interactionSource = remember { MutableInteractionSource() }` + `indication = null`（或 `pointerInput` + `detectTapGestures`）——`clickable` 默认的 `LocalIndication` 在视频上表现为一块与控件形状无关的方形暗色块。
- **标识层判定只允许一份实现**：两条渲染路径（逐路 `VideoPane` / 裁剪·整帧 `CroppedVideoPane`）都必须走 `VideoOverlayPolicy.resolve()`（独立徽章三态判定在 `VideoOverlayPolicy.shouldShowDetachedBadge`，有单测），🚫 各自拼装显隐判定；调用方**只补垂直上提**，水平内缩只认 `OverlayHorizontalInset = 10.dp`，谁都不许再补。上提量只认 `overlayVisibility.badgeRowRendered`（比 `showBadge` 多排除 markOnly 档，避免悬空上提），🚫 不读含 `controlsVisible` 的量（控件一显隐性能条就上下跳）。
- **性能条与长按徽章不在视频标识的淡出层里**：两者各自 `if` 独立渲染——关掉视频标识后不得跟着一起不可见（`overlayAlpha` 的判据是「视频标识开 或 该路是独立路」，两处都只加在 `VideoMetadataOverlay` 自己身上，180ms 淡入淡出，减动效 snap）。长按徽章由 `controls.holdActive` + `controls.holdSourceId` 驱动、**只在该长按目标路**渲染（多路同框时长按只作用一路，画每路上会同时出现多个），位置是 `VideoPane` 内 `Alignment.TopCenter`（胶囊样式 `▸▸ 倍速播放中 4.0x`，深色 0.6 alpha）。徽章自带 `padding(bottom = 10.dp)`、性能条 `Row` 自带 `padding(vertical = 5.dp)`，两者叠加是 15dp 空档；上提量 `PerformanceStripOverlapOffset = (-11).dp`（`CompareScreen.kt` 顶层常量，两条渲染路径用同一个），收敛到约 4dp 间隙（只回收徽章底 padding 的 `-6.dp` 实测仍留 9dp）。
- **工具条**：三段式——左固定「播放全部」、右固定「切换布局」，中间滑动区顺序 = 同步/异步（`Sync`/`CallMerge`/`CallSplit` 图标，🚫 不用文字表达该状态） → 同步恢复 → 视频循环播放 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查。竖屏为屏幕底部悬浮胶囊（`ToolbarCapsule`，`shapes.large` 16dp 圆角 + `surfaceContainerHigh` 不透明 + `shadowElevation 3`，高 48dp、上下外边距 8dp、宽屏上限 560dp），🚫 不做毛玻璃（Compose blur 糊的是自身内容不是下层视频）。内容底部内缩 `ToolbarScrollInset` = 脚位 + 16。自动隐藏走 `HideOnScroll` 语义（隐藏态不接点击），只认用户输入不认惯性；无滚动可挂的布局改由播放态驱动同一动画。**胶囊必须渲染在 Scaffold 内容层内**（放外面时页面飞走了胶囊还停在原地）。检查页与控制面板打开时胶囊让位。
- **工具条滚动位置提升到页面层**：面板打开时胶囊整个离开组合，`ScrollState` 必须由 `CompareScreen` 持有。
- **弹层**：竖屏胶囊在底部，音量/亮度 popover 从按钮**上方**弹出（横屏仍在按钮左侧）；Popup 必须提升为窗口级定位（锚定 `horizontalScroll` 内子元素会错乱）；窗口级反馈走 `TopLevelSnackbarHost`（视觉规格：`widthIn(min = 半屏宽)` + 左右 16dp 留白 + 贴底）。**Popup 层级低于 Dialog 窗口**——设置页的导出反馈必须走 Dialog 自己的 `exportFeedback`（Dialog 窗口内的 AlertDialog），🚫 **不能写 `statusMessage`**（它的宿主是 Popup，设置页开着时提示被整个盖住等于没提示）；其它面板内触发的反馈用 panelMessage（3.5s 自动清除，撤销暂存随之作废；字号 `labelSmall`，动作按钮走行尾 `TextButton`）。

## 交互行为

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

## 修改前后的验证要求

- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 与横屏截图、文本/控件溢出检查；**必须含 125%/150%/200% 字体缩放模拟**。播放连续性、多路渲染、控制层自动隐藏、资源替换、ROI、主题、屏幕方向必须真机确认。
- **控件清单核对**：任何 UI 重构/主题/面板重写后核对既有控件仍在（音量滑杆、速度控制、标记文本、模式开关、暂停帧检查、视频徽标）。**发现某控件消失时，先 `git log -S"<控件名>"` 找到是哪个提交丢的、读懂当时的意图，再决定补回还是确认删除**。
