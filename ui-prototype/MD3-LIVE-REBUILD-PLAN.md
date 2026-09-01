# VideoCompare 按 md3-live.html 完全重构 Android 对比页规划

> 基准：`ui-prototype/md3-live.html`（97KB 全内联 SPA 原型，唯一验收基准）。
> 目标：Android Jetpack Compose 的**对比页 UI 层**按该基准完全重构；`PlaybackCoordinator` 同步核心、播放器、会话、标记、ROI、分析、导出逻辑全部保留（架构 #5）。
> 本文件为交付物，确认后按 §7 实施。

---

## 1. 核心决策（已确认）

**时间轴模型：完全照 html。** 删除底部集中 `TransportBar`，播放/进度/时间轴归位到**单路 tile 内控制层** + 工具条「播放全部」实心键；步进/循环/标记/速度等能力挪进**控制面板**与**单路更多菜单**。

---

## 2. 功能归位映射（TransportBar → md3-live 各位置）

| 现有 Android 能力（TransportBar） | md3-live 归位 | 状态 |
|------|------|------|
| 播放/暂停 全部 | 工具条第 1 格「播放全部」实心 FilledIconButton；各单路 tile 内也有播放/暂停 | 🔴 重构 |
| 进度条 / 时间 | 每路 tile 内 `tile-range` + 单路时间 | 🔴 重构 |
| 后退 / 前进（步进） | 控制面板「播放与显示」→ 步进模式（时间/逐帧）+ 步长（40ms/200ms/1s）；检查页逐帧步进 | 🟠 挪 |
| 速度 | 控制面板「播放与显示」→ 速度(0.5x/1.0x/2.0x)；单路更多菜单「播放速度」 | 🟠 挪 |
| A-B 循环 | 控制面板「同步」→ 起点/终点/清除 | 🟠 挪 |
| 同步恢复 | 工具条「同步」+ 控制面板「同步」→ 同步恢复按钮 | ✅ |
| 音频源 / 全局音量 | **删音频源选择 UI**（md3-live 无此概念）；**默认全音频**（每路启音轨，照 md3-live）；工具条「音量」popover(主音量+静音)；每路 tile 控制层保留「静音」按钮 | 🔴 删UI |
| 观察标记添加 | 单路 tile 更多菜单补「添加标记」（已确认）；检查页保留标记列表 | ✅ 已定 |
| 显隐进度条浮层 | 单路 tile 控制层「更多」菜单 | 🟠 |

---

## 3. 组件重构清单（按 md3-live 基准）

### 3.1 全局工具条 `globalToolbar`（7 格）
`播放全部(实心) · 同步 · 音量 · 亮度 · 控制 ‖ 检查 · 布局(aria-pressed)`
- Android `WorkspaceToolbar` 现 5 格（控制/检查/同步/亮度/布局），补「播放全部」实心键 +「音量」popover。
- 布局按钮三态轮换 分屏→紧凑→同画布（已实现）。

### 3.2 单路 tile `videoTile`
`video-frame → video-head(角色徽章+状态label) → 右上 replace 文件夹 → telemetry(fps+漂移) → degraded-note → 单路控制层`
- **单路控制层**（视频内）：播放/暂停 · `tile-range` 进度 Slider · 时间 · 静音 · **更多**。
- **单路更多菜单**（视频内 popover，无遮罩）：**添加标记** / 重新加载 / 画面比例 / 全屏播放。
  - 已定：**「播放速度」从单路菜单删除**（速度全局，归控制面板「播放与显示」）；**「添加标记」补入**（调 `onAddMarker`）。
  - ⚠️ **支撑项**：「重新加载」= 单路解码重建（接 `applyDecoderMode` 类似，需新增）；「画面比例」= **全局 resizeMode**（已拍板引入 fit/crop，**全局**，多路对比显示一致；md3-live 仅占位 snackbar 无实际选项，Android 需定义 fit/crop/16:9 三档）；「全屏播放」= 复用既有全屏 Dialog。R2 需接入 handler，否则空按钮。
- 状态优先级 ERROR>BUFFERING>SELECTED>READY，颜色分层（已实现）；ERROR/BUFFERING 层。
- `source-volume-inline`：长按音量单路音量条（已实现，渲染进 tile 内）。
- 移除现有单路控制层的「全屏」独立按钮（改为更多菜单的「全屏播放」）。

### 3.3 控制面板 `controlPanel`（三组，ModalBottomSheet）
- **同步**：参考路(锚点说明) + 每路偏移(±10ms/自定义) + A-B 循环(起点/终点/清除) + **同步恢复**。
  - ⚠️ **同步恢复按钮缺失**：md3-live 控制面板同步组有「同步恢复」（`data-action="sync"`），Android `ControlDrawerPanel` 同步组现缺此按钮，需补。
- **播放与显示**：布局(分屏/紧凑/同画布 segmented) + 播放方式(同步播放/闪烁 + 闪烁频率) + 步进模式 + 步长 + 自定义步长 + 速度。
  - ⚠️ **闪烁已存在**：Android 闪烁（blink）已有完整实现（ControlDrawerPanel/InspectionPage/LiveComparisonMode/InspectionMode），控制面板「同步/闪烁」与检查页「检查方式-闪烁」双处并存——控制面板是播放中闪烁、检查页是冻结帧闪烁，确保不重复实现、只对齐 UI。
  - **🔴 步进触发按钮**（P0 已定）：内嵌「后退/前进」触发（`onStep(-1/+)`），与步进模式/步长配置同组，是步进的**触发**入口。
  - ⚠️ 体验权衡：步进是播放中高频逐帧操作，藏在 ModalBottomSheet 内可发现性低；已按用户建议放此，如后续觉得不便可迁单路 tile 控制层（可选增强，非阻塞）。
- **画面覆盖**：视频标识与参数(switch) + 性能覆盖(switch) + 缓冲统计(switch) + 重置统计。

### 3.3 控制面板 `controlPanel`（三组，ModalBottomSheet）
Android `ControlDrawerPanel` 现已是「同步 / 播放与画面 / 画面覆盖」三组（**已对齐 md3-live 三组**，仅命名「播放与画面」应对齐「播放与显示」；同步组已含 每路偏移/自定义 + A-B循环(起点/终点/清除)；播放与显示组已含 显示布局/比较方式(同步/闪烁)/闪烁频率/步进模式+步长+自定义）。
- **补齐**：① 播放与显示组加「速度」选择（md3-live 有 0.5x/1.0x/2.0x，Android 现无）；② 步进组内嵌「后退/前进」触发按钮（`onStep(-1/+)`，P0 已定）；③ 移除「音频」组（监听音频源，用户已拍板）。

### 3.4 设置弹窗 `settingsDialog`（四组）
- **播放**：解码方式(硬解优先/纯软解 segmented + 状态说明)。
- **外观**：明暗模式(跟随系统/浅色/深色) + 配色方案(7 套 palette-swatch，紫罗兰默认)。
- **诊断**：崩溃报告导出。
- **关于**：版本 + 开源许可。

### 3.5 检查页 `inspectPage`（已较完整，微调）
冻结位置+4路已暂停 → REF/CMP 帧对 → 检查方式(并排/闪烁/叠加/擦除/热力图) → 分析目标与ROI → 辅助指标(PSNR/SSIM 收敛为次级) → 观察标记 → 查看像素/保存观察。
- ⚠️ **检查页逐帧步进一致性（三方矛盾，见 §4-13）**：AGENTS.md「analysis/ 暂停帧检查：逐帧步进、seek 预览」声称检查页有逐帧步进；但 Android `InspectionPage.kt` **无 `onStep` 参数**、md3-live `inspectPage()` **也无步进按钮**（仅查看）。→ 结论：md3-live 基准无检查页步进，**不画蛇添足**；步进触发已定于控制面板「播放与显示」组。AGENTS.md 该描述与实现/基准不符，随迁移一并校准 AGENTS.md。

### 3.6 项目库 `projectsPage`（微调）
page-heading + 新建对比(primary) + 最近项目列表 + 空态。

### 3.7 弹层 `popover`
- volume / brightness 紧凑 Slider 弹层（锚定工具条，已实现）。
- 屏幕方向（跟随设备/竖屏/横屏 segmented）。
- 更多菜单（页面级）：compare = 屏幕方向/切换布局/重新选择视频/导出观察。

### 3.8 同画布 `canvasView`（子代理评审补充）
每区角色徽章；选中区 `zoneAnchor` 轻量控制（播放/检查）；仅选中区显示轻控（AGENTS.md #99：同画布只显示复合画布和选中路轻量控制，不重复四套完整进度条）。Android 侧 `SameCanvas` 分支已建，需核对覆盖层（含轻控）对齐。

### 3.9 导入确认 `importPanel`（子代理评审补充）
md3-live `importPanel()`（含角色下拉 `role-menu` + 拖拽重排 `reorderImport`）；Android `VideoImportConfirmationSheet.kt`。角色 M3 下拉/REF 唯一性（#113）/拖拽重排已实现，需确认与本基准归位一致。

### 3.10 横屏布局（子代理评审补充）
md3-live `preview: landscape`：TopAppBar 隐藏 + 2×2 主舞台 + 右纵向全局工具。当前 `CompareScreen` 恒渲染 `ComparisonTopBar`，无横屏隐藏分支。补：横屏隐藏 TopAppBar + 工具条右置纵向（AGENTS.md 播放器结构）。

---

## 4. 迁移注意点与关键风险（AGENTS.md 硬约束）

1. **音频性能契约（⚠️ 真机验证项）**：删除「音频源选择」UI，**默认全音频（用户拍板，照 md3-live `sourceMuted=[false×4]`）**。但 AGENTS.md 原记录「仅音频源路启用音轨，非音频路 setTrackTypeDisabled(AUDIO, true)；多路 AudioTrack 写回压会阻塞播放器 → 缓冲」。此为**行为镜像 → 真实实现的偏离**，真机必须验证多路同时出声是否触发缓冲/卡顿；若触发需回归「仅参考路出声」。落地：删音频源 UI；保留全局主音量 + 每路静音按钮。
2. **单路 tile 进度条 = 全局同步 seek**：同步模式拖动单路进度必须走逻辑时间轴（`logicalPosition` + `onSeekCommit`），严禁单路 `player.seekTo` 抢跑（seek 对齐期禁止单路 playSource 抢跑）。参考 #12 seek 顺序。
3. **删 TransportBar 连动**：其 `ProgressTrack`（标记点/循环区间/seek 预览/seek 回调）须可复用到单路 tile 控制层，或收敛为共享组件。单路 tile 尺寸小，标记点/循环区间的密度问题需处理。
3b. **🔴 步进触发会静默丢失（P0，子代理评审）**：`onStep(-1L)`/`onStep(+1L)` 唯一触发在 TransportBar（CompareScreen.kt:905/915）；检查页/FrameInspectionDialog 均无。md3-live 也无步进渲染按钮（仅 handler）。计划把步进归位为「控制面板步进模式+步长」是**配置**非**触发**。补：控制面板「播放与显示」组内嵌「后退/前进」步进触发按钮（`onStep(-1/+)`），否则删 TransportBar 后无任何单步触发入口。
3c. **控制抽屉「音频」组处理**：`ControlDrawerPanel.kt:83/212` 仍有「监听音频源」+音量组（DrawerGroup Headphones）。删音频源 UI + 默认全音频后，该组功能来源变化——md3-live 面板无音量组、主音量在工具条 popover，应移除该「音频」组（主音量归工具条+每路静音），避免残留「监听音频源」无意义项。
4. **能力不静默丢失（架构 #104）**：TransportBar 承载的 播放/暂停/进度/时间/步进(±)/步长/速度/循环/标记/静音/音量/同步恢复/监听音频 必须全数归位，禁止部分重写过程中移除可用功能。
5. **compact 覆盖层**：以 md3-live 为准——`compactGrid` 复用完整 `videoTile`（含完整控制层，完整 tile，用户已拍板）。
5b. **🔴 单路播放/进度语义——已定 B（每路独立播/停），落地语义必须「seek 到逻辑位置再播」**：md3-live 单路 `source-play` 每路独立。Android 落地 B 的关键：单路播放**不允许从该路当前位置播**，必须**先 seek 到当前逻辑时间轴位置再播**（复用 `playSourceAt`/`playSource`，`PlaybackCoordinator.kt:60/167` 已具备该语义）。单路暂停 = 该路 `player.pause()`。这样：
   - 点单路暂停 = 该路停止跟随（独立查看），其余路继续同步；如降级不锁场。
   - 点单路播放 = 该路对齐回逻辑位置后再播，`恢复跟随同步`。
   - **「播放全部」/「同步恢复」必须清除独立暂停，统一拉起所有路**（需定义该路参与标志）。
   - **seek 对齐期（`hasPendingSeek || seekResumePending`）仍禁单路抢跑**（AGENTS.md 硬约束），`playSourceAt` 内需补对齐期守卫（现状 `playSourceAt` 只有 `!isReady` 守卫，无对齐期守卫）。
   结论：B **不毁同步**，而是「暂停某路独立看 / 恢复某路回同步」的粒度控制，落地即 `playSourceAt` + 单路 pause，最小改动，不动现有同步逻辑。

### 待定决策点（随 B 连带）
- **速度：全局 vs 每路**：Android 现状全局（`basePlaybackSpeed` 统一，所有路 `player.playbackSpeed=basePlaybackSpeed`）。md3-live 有控制面板「速度」+ 单路菜单「播放速度(tile-speed)」。**每路独立速度会放大漂移破坏同步**（AGENTS.md 漂移纠偏假设统一速度 + 0.97/1.03 微调）。→ 建议**速度保持全局**（控制面板「播放与显示」组），单路菜单不重复。
- **画面比例（fit/crop）：全局 vs 每路**：Android 现状固定 16:9。已拍板引入 fit/crop。**多路同步对比须显示一致** → 建议画面比例**全局**（所有路统一 fit/crop），放单路菜单仅作入口或改放控制面板「播放与显示」。
6. **控制面板「布局」segmented 与工具条布局按钮重复**：md3-live 二者都有（工具条 aria-pressed + 面板 segmented），保持一致。
7. **无状态栏**：对比页不渲染 NavigationBar/Rail/PlayerStatusBar（md3-live 无），确保无残留状态卡。
8. **触控/尺寸**：单路控制层在 320dp 窄屏 4 路下拥挤，按钮/进度条须 ≥48dp 命中区（对照 md3-live verify-md3.js 的 320/390 门禁）。
9. **seek 预览**：Android 现有 SeekPreviewCache 拖动预览，md3-live 单路 tile-range 无预览图。删 TransportBar 后是否保留单路 seek 预览（或归控制面板/检查页）待定。
10. **屏幕方向**：md3-live 更多菜单有「屏幕方向（跟随设备/竖屏/横屏）」；Android 需确认 `requestedOrientation` 已接入。
11. **MD3 Token**：主题 7 配色/明暗沿用阶段 1 定稿 Theme.kt；单路 tile 上媒体覆盖层用 `--media-*`（不随主题翻转，压在真实视频像素上）。
12. **🟠 音量模型差异**：Android 现是**全局统一** `coordinator.setAudioVolume(...)`（`ReferenceTimeline.playerVolume` 转换），非每路独立。md3-live 是 `masterVolume × sourceVolumes[]`（每路独立）。要「照 html」每路独立音量（`source-volume-inline`）+ 主音量，需**新增每路 `player.setVolume`** + 移除非音频路 `setTrackTypeDisabled(AUDIO)` 限制（与全音频联动，AGENTS.md 性能契约处已验证）。

---

## 5. 实施步骤（每步可编译 + 可独立验证）

| 步 | 内容 | 验证 |
|----|------|------|
| R1 | 工具条补「播放全部」实心键 +「音量」popover；补「屏幕方向」弹层 | compile + 截图 |
| R2 | 单路 tile 控制层重做（播放/进度/时间/静音/更多）+ 单路更多菜单；**先行收敛 TransportBar 的 ProgressTrack 为共享组件**（标记/循环/seek 回调），供单路 tile-range 复用 | compile + 截图 |
| R3 | 移除底部 `TransportBar`；进度/标记/循环/seek 能力全部转入单路 tile 控制层 | compile + 真机 |
| R4 | 控制面板扩为三组（同步/播放与显示/画面覆盖），收编 步进触发/步长/速度/A-B循环 | compile |
| R5 | 设置弹窗四组（播放/外观/诊断/关于）收编 解码/主题:明暗/7配色/崩溃报告/版本 | 现状仅主题+解码，**需真补齐** |
| R6 | 检查页 + 项目库 + 弹层按基准微调；AGENTS.md 同步更新 | 全量回归 |

---

## 6. 验收门禁

- 编译 + JVM 单测全过（Level 1）。
- 对比页截图对照 md3-live：工具条 7 格、单路 tile 控制层、控制面板三组、检查页、项目库、设置弹窗。
- 真机：多路渲染、单路控制层自动隐藏（暂停/点击/拖动出现，播放中隐藏）、单路进度全局 seek 不破坏同步、删 TransportBar 后能力无丢失。
- 320/390dp 手机 + 横屏截图，文本/控件无溢出、触控 ≥48dp。

---

## 7. 待你确认的决策点

1. ✅ 单路 tile 更多菜单补「添加标记」（已定）。
2. ✅ 删「音频源选择」UI + **默认全音频**（用户拍板）；已标注真机验证多路 AudioTrack 写回压。主音量 = 全局乘数 × 每路音量（`source-volume-inline`）。
3. ✅ compact 用**完整 tile**（用户拍板）。
4. ✅ 步进触发位置：控制面板「播放与显示」组内嵌「后退/前进」（用户拍板「都按建议」）。
5. ✅ 控制抽屉「音频」组：移除「监听音频源」组，主音量归工具条 popover + 每路静音（用户拍板）。
6. ✅ **画面比例**：改用 **全局 fit/crop/16:9 三档**（用户拍板，改 16:9 契约入计划 §3.2）。
7. **seek 预览**：删 TransportBar 后，单路 tile 拖动进度是否保留预览图（可选，非阻塞）。
8. 除上述第 6 点外，其余可按 R1→R6 开工。

---

## 8. 多视角分析——补充缺口（2026-08-25 追加）

从 功能完整性 / 状态一致性 / 交互路径 / 性能 / 无障碍 / 信息架构 多视角交叉核验 `md3-live` vs Android 现状，补充以下缺口（按优先级）：

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G1 | **对比页顶栏「更多」菜单错位** | 功能完整性 | md3-live 更多菜单按 page 分类：compare=屏幕方向/切换布局/重新选择视频/导出观察；inspect=保存参考帧/保存差异图/重新选择视频。Android 对比页顶栏更多现 = 保存参考帧/保存差异图/**解码方式**（混入检查页动作+多了解码方式），**缺** compare 应有的 屏幕方向/切换布局/导出观察 | 按 page 分类对齐：对比页更多=屏幕方向/切换布局/重新选择视频/导出观察；「保存参考帧/差异图」仅检查页；「解码方式」归设置弹窗 |
| G2 | **速度档位不一致** | 状态一致性 | md3-live 控制面板「速度」3 档（0.5x/1.0x/2.0x）、单路菜单 4 档（0.5x/1.0x/1.5x/2.0x，**含 1.5x**）两处不一致；Android 全局 `basePlaybackSpeed`。速度已定**全局**，档位需统一 | 统一为 4 档（0.5x/1.0x/1.5x/2.0x），单路菜单不再重复速度 |
| G3 | **设置弹窗仅 2 组** | 功能完整性 | Android `showSettingsSheet` 仅 主题+解码方式 两组，缺 md3-live 设置的 配色方案/诊断(崩溃报告)/关于(版本/开源许可)，且用 `ModalBottomSheet` 非标准 `Dialog` | 扩为四组（播放/外观/诊断/关于），改标准 `Dialog`（对齐 §3.4） |
| G4 | **紧凑完整 tile 高度风险** | 性能/视觉 | 用户拍板紧凑用完整 tile（照 md3-live `compactGrid`）。4 路一屏看全，每路仅 ~180dp，需装 角色徽章+状态label+换源+telemetry+完整控制层；md3-live 靠 `.compact-grid` CSS 压缩比例，Android 无对应压缩 | 真机验证紧凑 4 路是否溢出/不可读；必要时紧凑态精简 telemetry/进度条（仅动画/布局压缩不删功能） |
| G5 | **解码方式双重入口** | 交互路径 | Android 顶栏更多菜单 + 设置弹窗都含「解码方式」（重复）；md3-live 仅设置弹窗「播放」组 | 移除顶栏更多菜单的「解码方式」，归设置弹窗 |
| G6 | **AGENTS.md 校准** | 契约 | 行 40「高频全局动作」含「监听音频」（已拍板删音频源）；行 41「紧凑同屏按可用高度均分每路」未要求精简（「不重复四套进度条」仅限同画布）——澄清与拍板一致 | 校准 AGENTS.md：删「监听音频」、工具条清单去监听音频、明确紧凑≠精简 |

> 结论：G1/G2/G3 为**实打实缺口**，开工时并入 R1/R4/R5；G4 需真机；G5/G6 为收尾校准。

### 补充（多视角第二轮：性能/架构/信息完整性）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G7 | **单路进度条重组放大** | 性能/架构 | `logicalPositionMs` 现作为参数下传（CompareScreen.kt:1272 `PerVideoControls`）。删 TransportBar 后，4 路 tile 控制层进度条/时间都读取它；位置循环每 100ms 更新 → 触发 CompareScreen→workspace→4 路 tile **整条链重组**。AGENTS.md 缓冲性能记录过「位置循环每 100ms 写 mutableStateMap 会拖慢 UI 线程 → 渲染延迟 → 缓冲」。 | 单路进度条降频读取：用 `derivedStateOf`（仅在 `value/100` 变化时重组）或 `LaunchedEffect` 每 500ms（与遥测一致）拉取逻辑位置更新进度条，不随全局位置 state 全链重组 |
| G8 | **单路独立恢复未重置 speed** | 架构 | B 语义下单路暂停后经 `playSourceAt` 恢复，但该函数未重置 `player.playbackSpeed = basePlaybackSpeed`；若该路此前被 `correctDrift` 微调（0.97/1.03），恢复后残留纠偏系数 | `playSourceAt`/`playSource` 恢复单路时重置 `playbackSpeed = basePlaybackSpeed`（随 B 落地） |
| G9 | **displayMode 三态持久化** | 状态一致性 | ✅ 已确认：`DISPLAY_MODE_KEY` + session `displayMode` 字段 + `valueOf` 均支持 COMPACT，无向后兼容问题 | 无动作（确认项） |
| G10 | **对比页缺 ENDED 播放态** | 信息完整性 | md3-live `videoTile` 六种播放态（playing/paused/buffering/degraded/ended/error），ended 显示「已播完 · 重播（replay）」。Android 对比页状态分层（ERROR/BUFFERING/SELECTED/READY）**无 ended 分支**；多路同步中短视频播完无提示 | 补 ended 播放态 UI：某路播完显示「已播完 · 重播」按钮（`onReplay` 触发该路 `playSourceAt` 统一恢复或仅该路重播，复用 B 语义） |

> 结论：G7/G8/G10 为**实打实需处理的缺口**（性能/正确性/信息完整性），并入 R2/R3；G9 为确认项。至此多视角分析已覆盖 功能/状态/交互/性能/无障碍/信息架构/架构完整性 七个维度。

### 补充（多视角第三轮：屏幕适配/边缘路径/数据真实性）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G11 | **导入确认缺拖拽重排** | 功能完整性 | md3-live `importPanel` 用 `reorderImport` **拖拽重排**（drag_indicator 点阵手柄，决定「第 N 路」显示顺序）；Android `VideoImportConfirmationSheet` 用 `forEachIndexed + FilterChip` 设角色，**只有角色选择、无拖拽重排**——用户无法调整「哪个视频显示在第 1 位」（分屏单列最上/同画布左上） | **需确认**：导入确认是否补拖拽重排（照 md3-live）、还是接受「角色 FilterChip + 添加序固定」等价实现 |
| G12 | `regions(1)` 返回空 | 边缘路径 | ✅ 消除：导入强制 ≥2 路（MainActivity.kt:330 `canStartComparison`），`regions(sourceCount) else -> emptyList()` 仅为防御分支，实际不会出现 1 路同画布 | 无动作（确认项） |
| G13 | **数据真实性（勿迁移 mock）** | 数据真实性 | md3-live 的 PSNR（32.48 dB）/SSIM（0.9482）/fps（59.8/57.2）/漂移均为 **mock** 展示值；Android 检查页 PSNR/SSIM 来自真实 `FrameQualityMetrics`、fps 来自 `DecoderCounters`。迁移 UI 时**不得把基准 mock 数字硬编码进 Android** | 仅迁移 UI 结构与展示逻辑，数据一律接 Android 真实遥测/分析结果 |
| G14 | **横屏 compact 行为** | 屏幕适配 | AGENTS.md「横屏使用 2×2 稳定网格」；md3-live 状态机 `preview: mobile/landscape/desktop` 下 mode 行为需确认。Android 已做「竖屏单列/横屏 2×2」，compact 在横屏是否也切 2×2 | 真机确认横屏布局按钮切换行为；必要时横屏忽略 compact（恒 2×2） |

> 结论：G11 需你确认是否照搬拖拽；G13 为迁移纪律（勿迁移 mock 数字）；G14 真机确认；G12 确认项。

### 补充（多视角第四轮：会话持久化/源丢失）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G15 | **会话持久化缺每路独立音量/静音/亮度** | 状态一致性/架构 | Android 会话字段仅全局 `audioVolumePercent`/`muted`/`playbackSpeed`（ComparisonSession.kt:12/15/26），**无** `sourceVolumes[]`（每路音量）/`sourceMuted[]`（每路静音）/亮度。md3-live 有 `masterVolume × sourceVolumes[]` 每路独立音量 + `sourceMuted[]` 每路静音 + `brightnessLevel`。且 Android 音量现为**全局统一** `coordinator.setAudioVolume()`，无每路 `player.setVolume` 接口 | 若照搬每路独立音量/静音：① 新增 `PlayerController`/`Media3PlayerController` 每路 `setVolume`；② 会话持久化补 `sourceVolumes`/`sourceMuted`/`brightness` 字段（追加式编码，#63）；③ 每路音量 = `masterVolume × sourceVolumes[i]`。亮度为运行时工具，可持久化可仅 UI 态 |
| G16 | **源丢失降级态** | 错误恢复 | 会话按 URI 引用不复制视频；源文件被删/移动后打开会话该路黑屏/报错、用户不知道原因。session history 已列为「Android 迁移必做项」。md3-live 不模拟文件系统，无此 UI | 某路源不可用时该路显示「源不可用」降级态（其余路可看），不黑屏困惑；可复用 degraded 状态分层。**Android 迁移必做** |
| G17 | **缓冲/性能回退预案（全音频）** | 性能 | 用户拍板默认全音频（每路启音轨）。AGENTS.md 明确「多路 AudioTrack 写回压会阻塞播放器 → 缓冲」（真机实测）。这是**最大的真机风险点** | 真机验证，若触发缓冲/卡顿则**触发预案**：回退「仅参考路出声」+ 其余路 `setTrackTypeDisabled(AUDIO)`，保留每路静音/音量 UI |

> 结论：G15 是功能级改动（新增每路 volume API + 会话字段），随 R2 每路音量实现；G16 为 Android 迁移必做（源不可用降级）；G17 为**真机性能回退预案**（全音频有缓冲风险，需备好回退路径）。

### 补充（多视角第五轮：契约/架构一致性）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G18 | **导入角色硬编码 REF 违规（#113）** | 契约 | `updateImportRole`（MainActivity.kt:779）**硬编码 `index != 0`** 拒绝非第 1 路为 REF（statusMessage「请保留视频 1 为参考路」），且只改 `pendingImportRoles[index]` **不同步 `referenceSource`**。直接违反 AGENTS.md **#113**：「选择新 REF 自动降级旧参考路，角色点击必须同步更新 sourceRoles 与 referenceSource，导入确认不得硬编码仅第 1 路可为 REF」；也与 md3-live `role-menu`（选某路 REF 自动降级其他路）偏离。**既有契约违规（P0）** | 重构导入角色为 md3-live 语义：任意路可设 REF（`role == REF` 时自动把其他路降级为 CMP）+ 同步更新 `pendingImportRoles` 与 `referenceSource`，删除 `index != 0` 硬编码 |
| G19 | **同画布缺选中路轻控** | 契约/架构 | Android SAME_CANVAS 分支（ComparisonDisplaySurface.kt:110）仅裁剪合成，**无 `zoneAnchor` 选中路轻控**（md3-live `canvasView` 每区角色徽章 + 选中区底部中央「播放全部/检查该路」）。AGENTS.md #99「同画布只显示复合画布和**选中路轻量控制**」 | 补同画布选中路轻控：点击区选中该路，显示轻量「播放/检查」控制（复用 B 语义单路播放 |
| G20 | **横屏工具条右置纵向** | 屏幕适配 | `isLandscape` 已传入 `VideoWorkspace`（CompareScreen.kt:508/704），但 WorkspaceToolbar 横屏是否**右置纵向**未确认（AGENTS.md「横屏右侧纵向全局工具」） | 确认横屏工具条布局；若实为顶部横向则改右置纵向 |

> 结论：G18 为 **P0 既有契约违规**（重构导入确认必改）；G19/G20 为契约/适配项，随 R 步骤。

### 补充（多视角第六轮：seek 时序/交互正确性）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G21 | **单路进度条失 seek 时序（#12）** | 交互正确性 | `PerVideoControls`（CompareScreen.kt:1134）仅暴露 `onSeekTo`，丢失完整时序 `onSeekStart/onSeekPreview/onSeekCommit/onSeekEnd/onSeekCancel`（CompareScreen 参数 243-248 有，TransportBar 用，但未传进单路 tile）。单路进度条现 `onValueChange = { onSeekTo(...) }` **实时直接 seek**、每次滑动触发，违反 #12「seek 必须保留 onSeekStart→Preview→Commit→End 顺序，页面重组不得重复提交 seek」，且丢失「拖动中 Preview / 松手 Commit」分离（与 seek 预览逻辑冲突） | 补全 `PerVideoControls` 的 seek 时序字段：进度条 `onValueChange = onSeekPreview`、`onValueChangeFinished = onSeekCommit`，外包 `onSeekStart/End`；不得每次滑动调 seek |

> 说明：G21 是 4.3 简化引入的缺口（当时只留 onSeekTo），迁移照 md3-live 单路进度条时必须接回完整时序，否则与 seek 预览（SeekPreviewCache）和 #12 冲突。

### 补充（多视角第七轮：Android 自适应/会话兼容）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G22 | **会话 codec 上限与新增字段冲突（#63）** | 会话兼容 | `ComparisonSessionCodec.decode` 用 `require(parts.size in 6..25)`，**上限定死 25**；当前 encode 恰好 25 字段。G15 要新增 每路音量/静音/亮度（3 个新字段，且每路为数组需 `joinToString(",")`）后，encode 产出 28 部分 → decode 直接 `require` 失败「Invalid comparison session」。#63 追加式 `getOrNull(offset+N) ?: 默认` 本身正确（旧字段索引不变），但**硬上限未同步新字段数** | 新增字段后把 `require(parts.size in 6..X)` 上限 X 提到与新字段数匹配；新字段一律追加到 listOf 末尾（旧索引不变），decode 用 `getOrNull(offset + N) ?: 默认` 读取 |

> 说明：G22 只在真正新增每路音量/静音/亮度字段时触发；若最终决定每路音量/静音不持久化（只运行时），此缺口不触发。但因 G15 计划持久化多路音量/静音，需前瞻同步上限。

### 补充（多视角第八轮：页间一致性）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G23 | **检查页误显示单路播放控制层（#102）** | 页间一致性 | InspectionPage（InspectionPage.kt:237）调 `SharedComparisonSurface` **未传 `controls`** → 用默认 `PerVideoControls()`（CompareScreen.kt:1134，`isPlaying=false`），触发 VideoPane `if (!controls.isPlaying)` 显示单路播放控制层（播放/进度/时间/静音/全屏）。但检查页是**冻结帧工作区**（#102），无播放语义——按钮空转（`onPlayPause/onSeekTo` 默认 `{}`）、进度恒 0、时间 00:00，误导用户且违反「页面只读冻结」。另：换源按钮因 `isInspectionTarget` 守卫已隐藏（CompareScreen.kt:1250）✓，但播放控制层**无此守卫**。且 InspectionPage 传的 `isPlaying` 与 `controls.isPlaying` 是两条独立通道（不一致） | 检查页显式传「隐藏控制层」的 `controls`（加 `controlsVisible: Boolean` 标志，检查页传 false），使单路播放控制层不在冻结帧工作区渲染；统一 `isPlaying` 与 `controls.isPlaying` 通道 |

> 说明：G23 是 4.3 加单路控制层时未考虑检查页继承共享 surface 的遗漏（换源/播放控件都从 compare 页流向检查页，换源守卫了、播放控件漏了）。迁移照 md3-live（检查页为只读冻结帧对、无播放控件）时必须修复。

### 补充（多视角第九轮：播放状态完整性）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G10-UI | **播放状态 UI 缺 ENDED / 重播（G10 展开）** | 播放状态完整性 | 播放核心已处理 ENDED（PlaybackCoordinator:131/147/157「ENDED 路参与 seek」、Media3 STATE_ENDED），但 UI 层 `display.state` 仅 缓冲/错误/未就绪/异常/注意（CompareScreen statusLabel，PerformanceStatus 枚举仅 NORMAL/WARNING/ERROR）。**无「已播完」**。短视频（URL 片段）播完后该路静止、状态恢复到正常，用户无提示且不知可重播。md3-live 六播放态含 ended（replay icon） | 补 ENDED 到 `display.state` 映射（「已播完」，复用状态优先级分层，ENDED 可作 SELECTED 下的子态）；重播入口（该路 seekTo(0) 后统一恢复，走既有「ENDED 参与 seek」逻辑）；记入 R2 单路 tile 状态覆盖层 |

> 说明：ENDED 重播不是新播放逻辑（播放核心 `isEnded`/seek 已支持），而是 **UI 未暴露** 该状态。迁移 md3-live 六态全覆盖时须把 ended 加进单路状态 label。

### 补充（多视角第十轮：多窗口/尺寸适配）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G24 | **横竖屏/布局判定标准不统一（分屏/多窗口隐患）** | 多窗口/尺寸适配 | `ComparisonDisplaySurface.kt:272/348` 用 `configuration.orientation`（**屏幕方向**）；`CompareScreen.kt:307` 用 `WorkspaceLayout.forWidth(screenWidthDp)`（**宽度**）+ `:308` `isLandscape`（orientation）——两套标准混用。Android 分屏/自由窗口/平板下 `widthDp` 与 `orientation` 不一致（竖屏手机开分屏：widthDp 增大但仍报 portrait → 判为竖屏却宽 2×2 放不下）。md3-live 用 `preview: landscape`（**基于窗口**），AGENTS.md「通过窗口尺寸适配」 | 统一为**基于窗口尺寸**判定：`isLandscape` 改 `configuration.screenWidthDp > configuration.screenHeightDp`（或 `BoxWithConstraints` maxWidth>maxHeight），`WorkspaceLayout.forWidth` 与 `isLandscape` 用同一基准；记入 R1 布局 |

> 说明：4.1 用 `LocalConfiguration.orientation` 判横竖屏在传统全屏手机成立，但分屏/多窗口/平板下不准，且与 md3-live「基于窗口 preview」不一致。G24 是 4.1 的潜在隐患。

### 补充（多视角第十一轮：无障碍）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G25 | **单路控制层进度条缺时间语义（无障碍）** | 无障碍 | `VideoPane` 单路控制层 `Slider`（CompareScreen.kt:1271，valueRange=0..durationMs）缺 `semantics` 时间标注——Compose 默认只播报毫秒数值（如 32000），读屏用户无法得知是「00:32」。md3-live 用 `<output>` + aria-valuetext 播报时间。AGENTS.md 已有先例（「进度 Slider 缺 aria-valuetext，只播报 0~100 非时间」为已知 P1） | 补 `Modifier.semantics { stateDescription = formatTime(logicalPositionMs) }`（复用 Android 现有 `formatTime`）。同查 ControlDrawer 与 TransportBar 的 Slider 一并补齐 |

> 说明：md3-live 的 `<output>`（如 00:32/00:16）会在迁移到 Compose 时对应 `Slider` 的 value 标签或 `stateDescription`。这是「视觉达标但读屏不达标」类缺口，verify-md3.js 门禁只测视觉/触控、不测读屏，须人工核对。

### 补充（多视角第十二轮：动效/微交互）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G26 | **单路控制层隐藏无过渡动画** | 动效 | md3-live `.video-controls` 隐藏带过渡（opacity + translateY 8px，`.18s ease`，`:274`）；Android VideoPane 控制层 `if (!controls.isPlaying)` **硬切换**（无 AnimatedVisibility/animateFloatAsState，CompareScreen.kt 1258 附近只见 graphicsLayer zoom）。播放中控制层突隐、无渐出滑移，与 md3-live 降噪过渡不符 | 控制层用 `AnimatedVisibility`/`animateFloatAsState` 补 opacity+translateY 过渡（尊重系统「移除动画」） |
| G27 | **reduced-motion 遍历**（确认项） | 动效 | md3-live `@media (prefers-reduced-motion: reduce)`（:487）全局降动画。Android Compose `animate*AsState`/`AnimatedVisibility` 默认尊重系统「移除动画」（`LocalViewConfiguration` 时长缩放），`spinner`/拖拽若要尊重需确认不硬编码 | 用标准 `animate*AsState`/`AnimatedVisibility`（自动尊重），避免自绘无限动画不降级；作为验收项人工核对 |

> 说明：G11 拖拽重排照搬时含 FLIP 动画（CSS `.import-row` transform transition），Android 用 `animateItemPlacement`/`animate*AsState` 对应。

### 补充（多视角第十三轮：URI 权限/持久化）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G28 | **单路换源未补持久 URI 权限（4.2 引入）** | URI 权限 | `takePersistableUriPermission` 仅在 MainActivity:336（新会话导入）调用；`replaceSingleVideo`（单路换源）更新 `selectedUris[index]=newUri` 后**未调用**。换源 URI 来自 `OpenDocument`（persistable），但未 `takePersistableUriPermission` → 重启会话该新 URI 无持久访问权限（黑屏/报错）。其余路有权限、仅该路失效，难排查 | 换源后补 `contentResolver.takePersistableUriPermission(newUri, FLAG_GRANT_READ_URI_PERMISSION)`；确认 `singleVideoPicker` 用 `OpenDocument`（persistable）非 `GetContent` |

> 说明：G28 与既有「源丢失降级」(G16) 相关但不同——G16 是源文件被删（权限在，文件没了）；G28 是换源后**权限没拿**（文件在，权限缺）。两者都会导致该路黑屏。

### 补充（多视角第十四轮：生命周期/音频焦点）

| # | 缺口 | 视角 | 分析 | 动作 |
|---|------|------|------|------|
| G29 | **播放器无音频焦点/后台生命周期处理（G17 放大）** | 生命周期 | MainActivity 仅 `onDestroy`（:746），无 onStop/onPause。ExoPlayer 无 `setAudioAttributes`、无 `setHandleAudioBecomingNoisy`、无 `setWakeMode`（grep 全无）。**G17 全音频会让多路同时请求音频焦点** → 与电话/其他 app 冲突、来电/拔耳机不暂停、切后台继续解码（多路 720p）耗电。这是 Android 既有问题，但全音频把它放大为实际 bug | 主音频路（参考路）`setAudioAttributes(usage=MEDIA, content=...)` 请求焦点、其余路不请求焦点（`setAudioAttributes(usage=... )` 但不作为 focus 主）；统一 `setHandleAudioBecomingNoisy` 到参考路；onStop 暂停（确认产品行为：切后台暂停 vs 继续） |

> 说明：md3-live 是浏览器（音频焦点由系统统一处理），无此语义；Android 迁移时 G17「默认全音频」必须配齐音频焦点处理，否则多路出声会相互干扰/与系统冲突。

### 补充（多视角第十六轮：安全/数据隐私 + G7 性能根因）

| # | 项 | 视角 | 分析 | 动作 |
|---|-----|------|------|------|
| S1 | 安全/数据隐私 **达标** | 安全 | grep 无 http/okhttp/Retrofit/上传；崩溃报告仅本地 SharedPreferences `crash_report`；会话 URI 本地存储；导出走 MediaStore（本地相册）。纯本地工具，无网络、无隐私外泄 | 无缺口 |
| G7 | **单路进度条重组根因（深化）** | 性能 | `logicalPositionMs` 是 `PerVideoControls` 字段（:1136），位置循环每 100ms 重建 `PerVideoControls` 对象 → `VideoPane` 接收**整个 controls** 无法跳过重组，全 tile（含 cover/角色/遥测）每 100ms 重组；进度条 value（:1272）连带 | 拆 `logicalPositionMs` 出 `PerVideoControls`（独立参数/SnapshotState），或 `VideoPane` 用 `derivedStateOf` 只订阅进度条；进度条 `value` 用优化后的 state |

> G7 根因确认：不是「进度条该动」，而是「**整个 tile 每 100ms 随位置重建**」——`logicalPositionMs` 塞进了 controls 聚合对象，破坏了 Compose 的 recomposition 跳过（参数变了）。

### 补充（多视角第十七轮：拖拽交互正确性）

| # | 项 | 视角 | 分析 | 动作 |
|---|-----|------|------|------|
| G11 | **拖拽完整契约深化** | 交互 | md3-live 拖拽是完整 DnD，非仅「能拖」：`.drag-handle` `touch-action:none`（:433）+ `::before inset:-4px` 补 48dp 触控；pointerdown 缓存行 top + `setPointerCapture`（:1073）；pointermove 跟手 `translateY`（:1079）+ 让位（:1096）；`pointercancel`（:1114）；`.import-row.dragging` primary 高亮。**`reorderImport` 同步 files/roles/previews 换位、REF 唯一性保持** | Android 用 Compose `pointerInput`+`detectDragGestures`（自动缓存/捕获/cancel）实现等价：`touch-action:none`→`Modifier.pointerInput`、跟手 translateY+让位+落位、`.dragging` 高亮→`animateColorAsState`、**拖拽后 roles/previews 换位且 REF 唯一性重新校验**；注意导入是 ModalBottomSheet，拖拽需与 sheet 滚动隔离（touch-action:none） |

> G11 不只是「加拖拽」，是「加完整 DnD 契约 + 重排后角色/REF/预览同步换位」——这是导入排序正确性的核心（REF 唯一性 #113 在重排后仍须成立）。

### 补充（多视角第十八轮：会话保存一致性）

| # | 项 | 视角 | 分析 | 动作 |
|---|-----|------|------|------|
| S2 | 会话变更即时保存 **达标** | 一致性 | `onDisplayModeChange`/`onStepModeChange`/`onPlaybackSpeedChange`/标记 add/delete/update 回调均即时 `saveSession()`（MainActivity:453/489/491/499/561/583/585/594/653-658），SharedPreferences `.apply()` 异步落盘。杀进程/系统回收不丢 | 无缺口 |
| G30 | **ROI 变更未即时保存** | 一致性/持久化 | `onRoiChange`（MainActivity:670-673）只更新 `roiRect` + 清 `analysisMessage`/`analysisMetricSnapshot`，**无 `saveSession()`**。ROI 是会话持久化字段（#11 ROI、#16 归一化坐标），杀进程/退出后 ROI 丢失 | 补 `saveSession()`（或 ROI 手势结束保存）；对照 `roiEnabled`/清除 ROI 分支同查 |

> 对比：标记/displayMode/stepMode 等会话字段变更都即时 save，唯独 ROI 未 save——同类字段遗漏，属持久化一致性缺口。

### 补充（多视角第十九轮：会话列表刷新/换源持久化）

| # | 项 | 视角 | 分析 | 动作 |
|---|-----|------|------|------|
| G31 | **replaceSingleVideo 未持久化/未刷新**（P0，4.2 引入） | 一致性/持久化 | `replaceSingleVideo`（MainActivity:1029-1072）更新 `selectedUris[index]=newUri` + `videoMetadata[newUri]` 后**无 `saveSession()`、无 `sessionRevision++`**（对比 `saveSession()` 末尾 :1738 会递增 `sessionRevision`）。后果：① 换源只在内存，重启后会话仍引用**旧 URI**（旧源已删→黑屏，与 G28 叠加）；② 返回项目库 `remember(sessionRevision)`（:679）不失效，列表仍显示旧源/旧标题 | `replaceSingleVideo` 末尾补 `saveSession()`（会触发 `sessionRevision++`）；换源后项目库列表正确刷新 |

> G28 是「换源后权限没拿（重启该路无权限）」，G31 是「换源后会话没存（重启回旧源）」——4.2 单路换源的两个伴随缺陷，都因「replaceSingleVideo 流程未完整收尾（未拿权限 + 未 save）」。

### 补充（多视角第二十轮：国际化 + 缓存失效）

| # | 项 | 视角 | 分析 | 动作 |
|---|-----|------|------|------|
| I1 | 国际化 **达标**（单语言） | i18n | 无 `strings.xml`（res 仅 layout/values），全硬编码中文。AGENTS.md 无 i18n 要求、产品单语言版 | 非缺口；如需多语言须迁移 strings.xml（另行决策） |
| G32 | **videoMetadata 换源残留**（P2） | 缓存失效 | `videoMetadata`（:161 mutableStateMapOf keyed by uri），`replaceSingleVideo` 更新 `videoMetadata[newUri]`（:1052）但**不清除旧 `videoMetadata[oldUri]`**。多次换源累积陈旧 metadata | 换源时 `videoMetadata.remove(oldUri.toString())` |

> I1 是产品决策（单语言版 justified）；G32 是「换源流程未清理旧缓存」的 P2 残留（与 G28/G31 同源：replaceSingleVideo 收尾不完整）。

### 补充（多视角第二十一轮：性能遥测遮挡）

| # | 项 | 视角 | 分析 | 动作 |
|---|-----|------|------|------|
| G33 | **性能遥测遮挡单路控制层**（P1，AGENTS.md 硬约束违反） | 性能/遮挡 | `VideoPane` 单路控制层 `if (!controls.isPlaying)` `align(BottomCenter)`（:118，播放/进度 Slider/时间/静音/全屏）；性能遥测 `PerformanceStrip` `align(BottomCenter).fillMaxWidth()`（:279）——**两者同锚底部重叠**。`performanceOverlayEnabled` 开启时遥测 `fillMaxWidth()` 盖住进度条/时间/播放按钮。HTML 已改「缓冲遮罩不盖进度行」，Android 未对齐 | 遥测改 `align(TopCenter)`（顶部，与角色徽章同侧），或控制层之上独立分层，不遮挡进度/播放控件 |

> AGENTS.md 明令「性能遥测不得遮挡进度和播放控件」。Android 的遥测与控制层均 `align(BottomCenter)` 导致重叠——HTML 原型已修复此问题（缓冲遮罩不盖进度行），Android 未跟上。
