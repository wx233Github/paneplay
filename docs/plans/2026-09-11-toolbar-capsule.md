# 工具条胶囊化方案（2026-09-11）

> 目标：把对比页的全局工具条从「占位带里的直角色」改成参考实现（flutter_server_box `lib/view/page/server/detail/view.dart:370-415`）那种**底部悬浮圆角胶囊**，同时让视频区拿回被占位吃掉的 52dp。
>
> 参考实现的机制已在源码核对：`Stack`+`Positioned(bottom:0)` 浮层、滚动内容 `bottomInset = 栏高+26`、`Material(elevation:3, color:surfaceContainerHigh, borderRadius:19, clipBehavior:antiAlias)`、横向 `ListView(shrinkWrap)` 收窄到内容宽（上限=屏宽−100）。**没有毛玻璃**——不透明纯色 + 圆角 + 阴影 + 两侧留白就是全部"悬浮感"来源。

## 一、选定方向（已拍板）

| 项 | 决定 |
|---|---|
| 竖屏 | 工具条移到**屏幕底部**，浮在工作区之上（D 方案） |
| 横屏 | 保持**右置竖列**，只把列做成圆角胶囊（C 方案） |
| 常驻按钮 | 全部保留（10 项＋播放/布局），不从工具条移走 |
| 高度 | 48dp（等于 Material 最小触控目标，不加高） |
| 形状 | 圆角 16dp（`MaterialTheme.shapes.large`，48dp 高的 1/3，与参考 19/56 同比例） |
| 配色 | `surfaceContainerHigh` 不透明 + `shadowElevation = 3.dp`（对齐参考；浅色不透明，不触碰 AGENTS「禁止巨大黑色胶囊」） |

出图证据（本机离线 Roborazzi，`app/build/roborazzi/`）：

- `toolbar-d-portrait-top.png` / `toolbar-d-portrait-bottom.png`：竖屏底部浮层，滚到底时胶囊落进内缩留白、不压任何东西。
- `toolbar-c-landscape.png`：横屏右列胶囊（每格 369×207，横屏放底部横条只有 254×143，故横屏不放底部）。
- 对照：`toolbar-a-top.png`（顶部浮层压住第 1 路徽章与换源键，已否）、`toolbar-e-portrait-band.png`（底部留白带，视频区反而比现状少 8dp，已否）、`toolbar-f-landscape-bottom.png`（横屏底部横条，已否）。

净收益（390×844）：视频区高度 732 → **788dp**（+52）。2 路与 3 路内容填不满，胶囊落在底部空白里，**零遮挡**；4 路溢出，胶囊会压住最后一路中部，但内容内缩 82dp，滚到底即可移出。

## 二、改动清单

### 1. `feature/compare/CompareScreen.kt` — 布局位置

现状（`:704-724`）：

```kotlin
if (isLandscape) {
    Row(...) { Box(Modifier.weight(1f)) { workspace() }; toolbar(true) }
} else {
    Column(...) { toolbar(false); Box(Modifier.weight(1f)) { workspace() } }
}
```

改为：

- 竖屏：删掉 `toolbar(false)` 那一行（工具条移出 Column），工作区独占剩余高度；胶囊放进**外层 `Box`（`:604` 起那个）**，`Modifier.align(Alignment.BottomCenter).padding(horizontal = Spacing.page, bottom = 8.dp)`，与工作区同层级浮在其上。
- 横屏：`Row` 结构不动，`toolbar(true)` 外面套胶囊 `Surface`（宽 48 + 内边距，列宽 48→56 或保持 60 占位不变，取"页边距 6 + 48 + 6"）。
- 胶囊渲染放在 `WorkspaceToolbar` 内部还是包一层？**包一层**（新增 `ToolbarCapsule` composable）：`WorkspaceToolbar` 的键/滚动/弹层逻辑一行不动，纯外壳加形状——风险最低，且横竖两向共用。

### 2. 中间滑动区与渐隐

`WorkspaceToolbar` 内两端渐隐（`:1298-1315` 横排、`:1293-1310` 竖列）用的是 `MaterialTheme.colorScheme.background`，进胶囊后会变成**白块**（`toolbar-c-landscape.png` 里音量与布局键之间那块白底就是它）。改法：

- 渐隐渐变色的两端换成胶囊底色（`surfaceContainerHigh`）；
- 滚动容器加 `Modifier.clip(MaterialTheme.shapes.large)`，让内容不越出圆角。

### 3. 控制面板（竖屏 MOBILE 分支）

- 面板打开时**胶囊隐藏**（面板内有全部控制项，且底部 sheet 会直接压住底部胶囊）。
- 随之可**删掉 `toolbarBottomPx` 整条机制**（`:548` 声明、`:600` 上报、`:869` scrim 顶部 padding、`:884/:901` 面板高度上界）：竖屏面板不再需要"顶到工具条下沿"，面板底部 sheet 从内容高起、封顶 66% 屏、底延伸到屏底，语义不变。
  - 确认无其它消费者后再删；`WorkspaceToolbar` 的 `onBottomInWindow` 参数一并移除。
- 横屏/宽屏（SHORT_LANDSCAPE / DESKTOP）面板锚在右侧，与胶囊不冲突，不动。

### 4. 弹层方向（踩过两次的坑，必须改）

`ToolbarPopoverPositionProvider`（`:1074-1095`）当前竖屏是 `y = anchorBounds.bottom + gap`（往下弹）。工具条到底部后往下弹会出屏，改为**按钮上方**：

```
横排（竖屏）：y = anchorBounds.top - popupContentSize.height - gapPx，x 保持水平居中
竖列（横屏）：不变（x = anchorBounds.left - width - gap，y = anchorBounds.top + gap）
```

### 5. 底部相关的既有元素避让

- 「已恢复上次播放状态」撤销气泡（`:825-850`，`Popup(BottomCenter)` + `padding(bottom = 56.dp)`）会与胶囊重叠 → 抬到胶囊 footprint 之上。
- `TopLevelSnackbarHost`（`:822`，`padding(bottom = 24.dp)`）是窗口级 Popup，会盖住胶囊 → 给它加可选 `bottomPadding` 参数，对比页传入胶囊 footprint。

### 6. 工具条自动隐藏（对照参考实现的 `HideOnScroll`，已拍板）

参考实现 `packages/fl_lib/lib/src/view/widget/hide_on_scroll.dart` 的机制（**照搬，不发明**）：

| 行为 | 参考做法 | 本项目取值 |
|---|---|---|
| 触发方向 | 手指反向拖动（`userScrollDirection == reverse`）→ 隐藏；正向拖动 / 到顶 → 显示；到位动画未完成时的滚动由手指接管 | 由 `ScrollState.value` 前后比较推导（Compose 的 `ScrollState` 没有 `userScrollDirection`） |
| 位移 | `AnimatedSlide` 移自身高度（完全移出该边） | 单进度驱动 `translationY = progress × 高度`（与 `AnimatedVisibility` 等价，且与工作区同在一层，不引入第二套布局） |
| 淡出 | `AnimatedOpacity` | 同一次动画里带上 alpha |
| 隐藏时穿点 | `IgnorePointer(ignoring = !shown)` | 隐藏态不接收点击 |
| 到位动画 | 延迟 250ms 后进入，`easeOutBack`（带回弹），300ms | 复用项目沉底的 `tween(220, FastOutSlowInEasing)`（面板/抽屉同源）；回弹曲线项目未沉淀，不新造 |
| 跟手动画 | 200ms，`easeOutCubic` | 同 220ms，隐藏比到位快一档 |

**两种模式的信号来源不同，必须分开处理**：

- **SPLIT（竖屏可滚动）**：走滚动信号。工作区滚动状态目前是 `SplitComparisonSurface` 内部的 `rememberScrollState()`（`ComparisonDisplaySurface.kt:344`），胶囊在 `CompareScreen` 里，**需把该 `ScrollState` 提到 `CompareScreen` 再向下传**（`VideoWorkspace` → `SharedComparisonSurface` → `SplitComparisonSurface`），滚动容器改用它。
- **COMPACT / 同画布 / 闪烁（有界填满、无滚动）**：没有滚动信号可挂，改成**播放态驱动同一动画**——播放中胶囊滑出隐藏，暂停后滑回。理由：① 这两种模式的语义是一屏看全，预留底部空间会让每格缩水（4 路竖屏每格少 18dp 高），比瞬时遮挡更伤；② 播放中本来就是「看画面」，与本项目 tile 控件「播放中自动隐藏、暂停后出现」同一套语言；③ 暂停后胶囊回来，全局播放键依旧可达（播放中的暂停由该路 tile 自带按钮完成）。
  这一条是从「无滚动信号」推出来的，不是参考实现直接给的：真机若觉得播放中拿不到全局键不顺手，改回「底部预留空间」即可，只动一处。
- **横屏右列：不参与自动隐藏**（实现时的修正）：它是**占位列**，不压在画面上，隐藏只会白白拿走设置/播放/布局三个键，没有任何遮挡收益。
- **实现方式（与本节初稿的差异）**：初稿写“把工作区 `ScrollState` 提到 CompareScreen”，实际改用了更小的 `nestedScroll` 预付滚动连接（`CompareScreen` 里的 `toolbarScrollConnection` 挂在包工作区的 Box 上）——不需要把滚动状态提升一级，也不需要穿透 `VideoWorkspace`→`SharedComparisonSurface`→`SplitComparisonSurface` 三层参数。隐藏动画用 `animateFloatAsState` + `graphicsLayer{ translationY/alpha }`，位移从**窗口底边**算起（`导航栏 inset + 脚位`，只移脚位会露出小半截）。

滚动内缩（SPLIT 的 `padding(bottom = 82.dp)`，对应参考实现 `_kFuncBarInset = 栏高 + 26`）保留：滚到底时胶囊落进空档，让它在滚动停止时也不压内容。

### 7. 文档

`AGENTS.md` 需同步（实现完成后一并改，不提前）：

- 「自适应播放器」条：竖屏工具条位置从"顶栏之下横向"改为"底部悬浮胶囊"；横屏右置竖列改胶囊。
- 「设置与控制」/「UI 组件规格」条：控制面板锚点不再依赖工具条实测底边；面板打开时胶囊隐藏；弹层方向按位置决定。

## 三、明确不做

- 不做毛玻璃：Compose `Modifier.blur` 糊的是自身内容不是下层视频，真背景模糊要走 API 31+ 窗口级 blur（影响整窗）。
- 不搬家按钮（亮度/屏幕方向/循环/同步恢复全部留在工具条）。
- 不为隐藏态新增手动开关（不做"固定显示胶囊"的设置项）。
- 不改三段式骨架（左固定播放 / 中间可滑 / 右固定布局）。
- 不动 `WorkspaceToolbar` 的键位与弹层逻辑。

## 四、验收

1. **离线出图**（先）：~~`--tests "*ToolbarCapsuleSketchTest*"`（现有 `UiLayoutTest.toolbarSmoke/toolbarNarrowSmoke` 同步更新）~~ → 这两个测试均**不存在**（草图测试未提交，见本文 §五）；现行出图入口是 `ToolbarCapsuleLayoutTest` / `PreviewRenderTest`（`./gradlew testDebugUnitTest --tests "*ToolbarCapsuleLayoutTest*" -Proborazzi.test.record=true`），覆盖 390/320dp × 125%/150%/200% 字阶 × 横竖两向。
2. **JVM 单测**：~~`./gradlew testQuickUnitTest --max-workers=2`~~ → **该任务已废弃**（`AGENTS.md` §5「构建与运行」；速查文件 `BUILDING.md` 已删，内容并入 AGENTS.md），现行命令是 `./gradlew testDebugUnitTest`（严格超集；`nproc=2` 即默认 worker 数，不必写 `--max-workers`）。
3. **真机（`perf` 包）**：
   - 竖屏 2/3 路：胶囊不压任何画面；4 路：滚到底胶囊下方无内容；
   - 紧凑同屏/同画布：最后一行不被压（第 6 节生效）；
   - 打开控制面板：胶囊隐藏、关闭后复现；
   - 音量/亮度弹层：从按钮**上方**弹出、不出屏、不盖按钮（横屏仍左侧弹出）；
   - 撤销气泡与 Snackbar 不被胶囊压住；
   - 自动隐藏：分屏向下滚胶囊滑出、向上滚/到顶滑回（动画不跳、隐藏态不吞点击）；紧凑同屏/同画布/横屏播放中滑出、暂停滑回；
   - 控件清单核对：作用域/同步恢复/循环/音量/亮度/方向/控制/检查 + 播放/布局 共 10 项全在，弹层功能正常；
   - 横屏：右列胶囊不挡画面，中间区可滑且渐隐为胶囊色（无白块）。

## 五、工作区状态提示

- 未提交：`app/src/testDebug/.../ToolbarCapsuleSketchTest.kt`（本轮草图测试，未 tracked）。
- 另有一个与本任务无关的未跟踪文件 `pelican-bike.svg`（非本轮产生，未处理）。

## 六、真机一轮后的修正（2026-09-11 晚）

用户真机反馈三条，根因与修法：

| 现象 | 根因 | 修法 |
|---|---|---|
| 横屏胶囊与控制面板重叠（之前是贴合的） | 横屏胶囊内加了 `padding(horizontal = 4.dp)` → 胶囊宽 56，而面板与 scrim 的 `end = 60` 是按「列宽 48 + 页边距 12」算死的 → 重叠 8dp（scrim 也盖住胶囊最左 8dp） | 去掉胶囊内那圈内边距，横屏胶囊宽 = 48（与竖屏胶囊厚度同值），占位回到 60，面板/scrim 一字不改 |
| 工具条播放键饱和度过高抢眼 | `FilledIconButton` 默认容器是 `primary`（纯深紫实心圆），衬在胶囊的 surfaceContainerHigh 淡紫底上成为唯一高饱和块（代码未改，底色变了把它顶出来） | 容器换 `primaryContainer` + 图标 `onPrimaryContainer`，仍是实心主操作、饱和度降一档 |
| 手势返回关控制面板时闪一下项目库 | 面板打开时**跟手段**已屏蔽（`p = if (controlDrawerOpen) 0f`，CompareScreen.kt:673）但**提交段**没屏蔽（`f = predictiveFling.value`）：松手后 fling 0→1，`closingAlpha` 前 20%（≈90ms）把整页 alpha 打到 0 并右移，露出常年常驻底层的项目库；飞出跑完才关面板并复位 | 面板打开时页面级预测返回整体不启用（`PredictiveBackHandler(enabled = … && !controlDrawerOpen)`，`BackHandler(enabled = … \|\| controlDrawerOpen)`），退回普通返回；并在 `flipModifier` 里把 `f` 也按 `controlDrawerOpen` 归零（防将来别处开面板又走同一组合） |

横屏胶囊 `padding(vertical = 8.dp)` 让竖列比改造前矮 16dp（原来 `fillMaxHeight` 顶满）：胶囊需要留白，中段是 `weight(1f) + verticalScroll`，9 个键仍全部可达。

## 七、真机二轮修正（2026-09-11 晚）

| 现象 | 根因 | 修法 |
|---|---|---|
| 恢复状态提示在屏时，工具条既不能滑也不能点 | 撤销气泡把底部间距写成 **Popup 内容内部的 padding**（`Modifier.padding(bottom = 72.dp)`）→ Popup 窗口按内容尺寸量，那片空白也被圈进窗口且不转发触摸 = 72dp 死区 | 底部避让改挂 **Popup 自身的 `offset`**，窗口只裹气泡本体 |
| 同一条提示显示两条 | `statusMessage` 同时喂给 HomeScreen（常驻底层）与 CompareScreen，两边各有一个 `SnackbarHostState` + 顶层 Popup；改造前两条都压 `bottom=24dp` 完全重合看不出来，错位后现形 | 按目的地分发：`appDestination == PROJECTS` 时才喂 HomeScreen |
| 视频循环键高饱和 | 开启态用 `primary` 纯主色实心（与播放键同一处根因） | 换 `primaryContainer` + `onPrimaryContainer` |
| 横屏胶囊与视频区两端不对齐 | 胶囊上下各 8dp 外边距 → 比视频区矮 16dp（实测 `video 0..772` vs `capsule 16..756`） | 去掉横屏胶囊的上下外边距，与视频区同为 Row 子项、两端齐平（实测 `both 0..772`） |

同类排查（全项目 Popup / 宿主）：

| 类别 | 命中 | 结论 |
|---|---|---|
| Popup 内容带底部 padding → 吞掉工具条触摸 | 撤销气泡、两个 `TopLevelSnackbarHost` | 都改 `offset`（后者影响所有 Snackbar，只是它自己会消失不易察觉） |
| 同一状态被两个宿主渲染 | `statusMessage`；`exportFeedback` 只在各自设置弹窗内渲染 | 只修前者 |
| 工具栏 `primary` 实心高饱和 | 播放键、视频循环键 | 都改 `primaryContainer` |
| 其它 Popup | 音量/亮度 popover（自定义 provider + focusable）、seek 预览（用 offset） | 无问题，不动 |

新增离线回归门：`ToolbarCapsuleLayoutTest.landscapeCapsuleMatchesVideoAreaHeight`——量真实 `onGloballyPositioned` 边界，胶囊与视频区上下必须齐平（<1px），这圈外边距一旦被加回来就在测试里红。

## 八、真机三轮修正（2026-09-11 晚）

| 现象 | 根因 | 修法 |
|---|---|---|
| 由播放页返回项目库时，工具条胶囊停留一段时间才消失 | 胶囊被放在 `CompareScreen` 根 `Box` 里、是 `Scaffold` 的**兄弟节点**；页面离场变换 `flipModifier` 挂在 `Scaffold` 上 → 提交段整页飞出+淡出时胶囊原地不动，要等组合真的换成项目库才消失（手势跟手阶段同理：整页缩到 0.9 并右移，胶囊不跟） | 把胶囊移进 `Scaffold` 内容层（新增一层 `Box(Modifier.fillMaxSize())` 作 `BottomCenter` 锚点），随整页变换一起动；不加自己的变换层（否则双重缩放） |

同一类问题的其它成员（当前**不处理**，仅登记）：

- 恢复撤销气泡与顶层 Snackbar 是 `Popup`（独立窗口），本质上不吃 `graphicsLayer` 变换，页面离场时会留在原地。两者都是数秒即消的瞬时提示，且撤销气泡只在刚恢复状态后的 5 秒内出现，先记录不动。
- 控制抽屉与检查页覆盖层各有自己的进出动画，不受影响。

## 九、控制面板排查与修正（2026-09-11 晚，第二轮）

诊断用离线图：`app/build/roborazzi/` 的 `panel-top.png`（390dp）、`panel-narrow.png`（320dp）、`panel-narrow-full.png`（320dp 整页）、`panel-font200-full.png` / `panel-narrow-font200-full.png`（200% 字阶整页）。

| # | 问题 | 证据 | 修法 |
|---|---|---|---|
| 1 | 「同步恢复 全部路重新对齐到逻辑位置」在 320dp 窄屏**压字重叠** | `panel-narrow.png`：主标签与灰字提示互相盖住 | 提示文字加 `maxLines = 1 + Ellipsis`；行内文案改「恢复对齐」 |
| 2 | 面板开关行固定 48dp，**200% 字阶下提示行被裁一半** | `panel-font200.png` 底部三行（角色、分辨率、编码 只剩上半截） | `height(48.dp)` → `heightIn(min = 48.dp) + padding(vertical = 4.dp)` |
| 3 | 「自定义偏移」文字钮在窄屏挤占宽度 | 320dp 三行各占一个文字钮 | 改行内图标钮 `Edit`（48dp 触控、图标 18dp） |
| 4 | 面板关闭键触控仅 40dp | `ControlDrawerPanel.kt:173` | 提到 48dp（Material 最小触控） |
| 5 | 「视频循环」一名指两功能（面板 A-B 区间 vs 工具栏播完重播） | 两处文案 | 面板改「区间循环」；工具栏与提示改「自动重播」（播完回到片头） |
| 6 | 「同步恢复」一词同时作分组标题与按钮标签 | 相邻两处 | 分组仍叫「同步」，动作按钮改「恢复对齐」 |
| 7 | 同步恢复用 `FilledTonalButton`（整块主色底），是面板里唯一实心色块 | `panel-top.png` | 改 `OutlinedButton` |
| 8 | 「重置统计」在「画面覆盖」分组内，语义不符 | 面板结构 | 移到面板尾部独立一行；文字改 `onSurfaceVariant`，不再是第二处主色 | 
| 9 | 面板内 6 个分段行（`SegmentedButton`）是 `IntrinsicSize.Min` + 两趟 measure + 每按钮一个 `Animatable` | AGENTS「已结案」离线线索 | **保留**：M3 1.3.1 的 `SegmentedButton` 没有 `contentPadding` 参数（字节码核对），4 项分段在 320dp@200% 实测不溢出，无可调项 |

**未采纳**：面板是否承载亮度与屏幕方向（用户明确排除，仍是工具栏运行时工具）。

**回归门（新增）**：`ControlPanelLayoutTest` 增加 `panelNarrowFull` / `panelLargeFontFull` / `panelNarrowLargeFontFull` 三个整页出图入口，以及 `renderAtFontScale(fontScale)` 渲染参数——字阶验证从「只测宽度」变成真渲染，固定高度行的裁剪今后会直接出图可见。

## 十、控制面板整体重设计（2026-09-11 晚，第三轮）

**用户拍板**：删除「播放方式」，实时闪烁功能彻底删除；面板结构走「A 紧凑行内」；行高放缓到 40dp。

### 1. 实时闪烁删除（已落地）

删掉 `LiveComparisonMode` 枚举文件、面板「播放方式」与「闪烁频率」两行、`ComparisonDisplaySurface` 的实时闪烁分支、`CompareScreen`/`MainActivity` 的全部参数与状态、`LIVE_COMPARISON_MODE_KEY` 的 savedState 存取。

**保留**：`ComparisonSession.liveComparisonMode` 字段（恒为 "SYNC"）。原因：codec 用 `parts.getOrNull(offset + N)` 按位置取后续字段，删字段会让**老存档整体错位**。字段已加注释说明其存在理由。检查页的闪烁（`InspectionSessionState.blinkIntervalMs` + `InspectionMode.BLINK`）是另一套，未动。

### 2. 面板结构重写（`ControlDrawerPanel.kt`）

| 项 | 旧 | 新 |
|---|---|---|
| 分组标题 | 主色图标 16dp + 粗体主色标题 + 分隔线 | 次要色 `labelMedium` 小字（可选灰字说明），无图标无分隔线 |
| 行形态 | 标签与控件各自成行/靠空格凑对齐 | 行内：标签列 72dp（随字号等比放至 1.5x）+ 右侧控件，垂直居中 |
| 行高 | 30~48dp 混杂 | `heightIn(min = 40.dp)`，字阶放大时自然变高不裁剪 |
| 主色用途 | 十余处（标题、图标、箭头、滑块值、按钮…） | 只留「当前值 / 激活态 / 循环激活」；行内图标默认次要色 |
| 行内图标钮 | `LoopIconButton` 32dp（低于 48dp 最小触控） | `RowIconButton` 40dp（行高上限内），图标 18dp |
| 分区 | 同步 / 播放与显示 / 画面覆盖 | 同（不再有播放方式） |
| 步长自定义键 | 独立一行 | 收进「步长」行尾 |
| 同步恢复行 | 左「同步恢复」+ 右按钮「恢复对齐」（同义重复） | 左「全部路重新对齐到逻辑位置」+ 右按钮「恢复对齐」 |
| 重置统计行 | 左「重置统计」+ 右按钮「重置」（同义重复） | 左「性能与缓冲统计」+ 右「重置」 |
| 响应式 | 无 | `inline = 宽度 >= 380dp && fontScale < 1.3`；不满足时标签在上、分段满宽 |

**高度实测**（像素扫描出图）：390dp 宽 **553dp**（旧版 635dp，缩短 82dp）；200% 字阶 760dp，**无裁剪**。

### 3. 新增/更新的离线回归门

- `ControlPanelLayoutTest`：`renderAtFontScale(fontScale)` 渲染参数 + `panelNarrowFull` / `panelLargeFontFull` / `panelNarrowLargeFontFull` 整页出图（200% 字阶 + 320dp 最坏组合）。
- `scrollMeasuresContentFewTimes`：滚动不得触发内容重测（原门，继续通过）。

### 4. 遗留（未做，登记）

- 面板仍未承载「亮度」与「屏幕方向」（用户明确排除，仍是工具栏运行时工具）。
- `SegmentedButton` 的 `IntrinsicSize.Min` + 两趟 measure 无法规避：M3 1.3.1 无 `contentPadding` 参数（`javap` 核对），4 项分段在 320dp@200% 实测不溢出，保留。

## 十一、面板排布定案：折叠分组（方案 C，2026-09-11 深夜）

**用户先看错、后更正**：上一轮选了「A 紧凑行内」，落地后反馈「排布太乱」，改为方案 C 折叠分组。

### 对照数据（离线出图，`app/build/roborazzi/`）

| 形态 | 图 | 高度 |
|---|---|---|
| 行内版（未落地即被否） | `panel-top.png`（旧） | 553dp（三段全展开的一整片） |
| D 分组卡片 | `variant-d-cards.png` | 944dp |
| E 分隔与节奏 | `variant-e-dividers.png` | 936dp |
| **C 折叠分组（选定）** | `panel-top.png`（默认态）/ `panel-all-expanded.png`（全展开） | **323dp / 594dp** |

「乱」的根因：仅靠次要色小字标题分段时，标题与正文行视觉权重持平，20 行糊成一片。

### 落地形态

- `FoldSection`：`shapes.medium` 圆角 + `surfaceContainer` 卡片；标题行 = 图标 16dp + 标题 + `ExpandMore`（展开时 `rotate(180f)`），行高 `heightIn(min = 48.dp)`，整行可点。
- 三段：「同步」（默认展开）/「播放与显示」/「覆盖与统计」（第三段标题并入重置行，原「画面覆盖」+ 末尾孤立的「重置统计」合并）。
- `expandedSections: Set<Int>`：**多段可同时展开**，避免「改布局要先收同步」的来回点击。属界面状态，不持久化。
- 展开/收起的内容用 `animateContentSize(tween(220))`，尊重 `rememberReducedMotion`。

### 新增行为回归门

`ControlPanelLayoutTest.foldSectionsDefaultCollapsedAndExpandOnTap`：默认只展开同步段（`布局`/`性能覆盖` 不存在）→ 点标题行后内容出现 → 多段并存 → 再点收起。**折叠形态的主要交互是「点标题行」，错了就是真机上「点了没反应」，仅出图看不出来。**

出图门补 `panelAllExpanded`（390dp 全展开）与 `panelLargeFontAllExpanded`（200% 字阶全展开，最坏组合，无裁剪）。

## 十二、选择器统一为独立胶囊（2026-09-11 深夜，第四轮）

**用户提供参考图**（两个托盘里一排独立胶囊、选中项填色）并要求"控制面板里的一些选项/按键完全可以按图片的样子设计"。经三问确认：**覆盖全部选择控件**；选中风格选**整排软底片**（最终落地为裸排 + 选中填色）；形状在两版对照图中选**16dp 圆角 + 裸排**，间距**紧凑 4dp**。

### 落地：`ui/theme/ChoicePill.kt`

- `ChoicePillGroup(distribute = true)`：`Row` + `spacedBy(4.dp)`，选项经 `ChoicePillGroupScope` 拿到 `RowScope` 后 `weight(1f)` 均分宽度。
- `distribute = false` + `itemMinWidth`：供**横向滚动**容器使用（无限宽约束下 `weight` 解析为 0，选项会缩成细条）。
- `ChoicePill`：高 40dp、`shapes.large` 16dp 圆角、选中 `primaryContainer` + `onPrimaryContainer` + Medium 字重、未选中透明底 + `onSurfaceVariant`；支持 `enabled`（置灰 0.38）与可选前置图标。
- `ChoicePillItem`：单个独立胶囊（不属于成组选择时用）。

### 替换点（全项目已无 M3 分段条与 FilterChip）

| 位置 | 原形态 |
|---|---|
| 控制面板 布局 / 步进模式 / 步长 | `SegmentedButton`（3 处） |
| 设置页 解码方式 / 明暗模式 / 屏幕方向 | `SegmentedButton`（3 处） |
| 检查页 检查方式（5 项，横向滚动） | `SegmentedButton` |
| 检查页 闪烁间隔 / 分析目标芯片 | `FilterChip` → `ChoicePillItem` |

顺带清掉 `HomeScreen` / `CompareScreen` 里三行不再使用的 `SegmentedButton*` import。

### 新增回归门

`ChoicePillGeometryTest`（离线，量真实边界）：`distribute=true` 时四项等宽且整排铺满 374dp（390 − 2×16 页边距）；`distribute=false` 时宽度必须等于 `itemMinWidth`。**换分段条最容易错的不是配色而是宽度**（`weight` 在滚动容器里恒为 0、漏传 `RowScope` 会退化成 wrap 宽度），这两种错单张出图容易被"看着还行"糊过去。
