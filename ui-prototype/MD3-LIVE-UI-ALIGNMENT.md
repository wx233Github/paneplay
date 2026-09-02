# MD3-live UI 对齐重构规划

> **实施状态**：P0-1/P0-2（工具条顺序+布局图标）、P0-3（冻结条）、P0-4（检查方式分段）、P0-5（标记删除）、P1-3（查看像素）、P1-5/P1-6（音量/亮度数值）已完成；O1（单路音量弹层：每路 setVolume + 默认全音频 + 会话持久化 G15/G22）✅；O2（ENDED 重播）✅；O3（项目库 icon 8dp 方块）✅；O5（更多菜单 icon）核对已带 leadingIcon（对齐）。O4/O6/O7/O8 标注不动（结构/规范差异，见 §6）。P1-2（分析目标）保留 chip 单选；D3（导入时长）保持真实元信息（G13）。

> 基准：`ui-prototype/md3-live.html`（全内联单文件，唯一验收基准）。
> 范围：**UI 层**——页面壳、顶栏、工具条、单路 tile、控制面板、设置、导入、更多/音量/亮度/方向弹层、检查页。
> 不做：播放核心（同步/seek/漂移/解码）、会话持久化、分析算法（已在 R1-R6 完成，本规划只列 UI 偏差）。
> 字体：**字号/字重/字体族沿用 Android 原有设计**，不参考 md3-live Typography（用户已拍板）。
> 配色：以当前代码为准 = **7 色**（AppPalette.entries），只需调样式与 check 图标，不加色。

---

## 0. 全局约定（重构时统一遵守）

| 项 | 约定 |
|----|------|
| 组件 | 优先 M3 稳定组件：`IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`SingleChoiceSegmentedButtonRow`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`ExposedDropdownMenuBox` |
| 形状 | M3 token：small 8 / medium 12 / large 16 / extraLarge 24；图标按钮保持 48dp 最小触控 |
| 密度 | 播放器内视频优先，控件最小；工具条 icon-only；文字 12sp+ |
| 顶栏矩阵 | 项目库=标记+标题+设置；对比=返回+会话名+设置+更多；检查=返回+标题+更多（无设置） |
| 播放器 | 无 NavigationBar/Rail/底栏；检查从工具条进入；返回项目库走 TopAppBar 返回 |

---

## 1. 已对齐项（无需改动，验收确认即可）

| 页 | 项 | 与基准 |
|----|----|--------|
| 项目库 | 删除重复页级大标题、删除「继续观察」卡、新建对比卡（无箭头） | ✓ |
| 项目库 | 分区「最近项目」、行右 play 三角、相对时间元信息、无排序下拉 | ✓ |
| 项目库 | 空态「还没有对比项目」 | ✓ |
| 设置弹窗 | 居中 Dialog、四组（播放/外观/诊断/关于）、配色 4 列 grid+check、解码「硬解优先/纯软解」、开源许可 | ✓ |
| 工具条 | 播放全部（实心）、同步恢复、音量、亮度、检查入口、控制面板入口 | ✓（仅顺序待调） |
| 对比页 | 顶栏返回+会话名+设置+更多；更多菜单按 page 分类 | ✓ |
| 单路 tile | 右上换源、顶部遥测、badge/state 优先级 | ✓ |
| 导入面板 | 缩略图+元信息+角色下拉+拖拽（含让位动画） | ✓ |
| 控制面板 | 三组（同步/播放与显示/画面覆盖）、同步恢复、参考路只读、偏移[◀][▶]、播放方式 | ✓ |
| 同画布 | 选中路轻控（角色名+播放+检查）锚底部中心 | ✓ |

---

## 2. 差距清单（相对 md3-live.html）

### P0（结构不一致，按基准修正）

| # | 页/组件 | 基准 | Android 现状 | 修正 |
|---|---------|------|--------------|------|
| P0-1 | 工具条顺序 | 播放 / 同步 / 音量 / 亮度 / **控制** / **检查** / **布局** | 播放 / 同步 / 音量 / 亮度 / 布局 / 检查 / 控制 | 顺序调整为 控制(5)→检查(6)→布局(7) |
| P0-2 | 工具条·布局按钮 | 用 `split`/`compact`/`canvas` 图标 + `icon-button`（非 tonal）+ `aria-pressed` | 用 `GridView` 单一图标 + `FilledTonalIconButton` | 换三态对应图标（SplitScreen/GridView 类映射），改 `IconButton`，循环三态 |
| P0-3 | 检查页冻结条 | `freeze-bar`：自由原点 + 「冻结位置 00:20.950」+「4 路已暂停」 | 顶部无冻结条 | 补 freeze-bar（冻结位置 + 当前暂停状态） |
| P0-4 | 检查方式组件 | `segmented`（连续按钮组，选中 `secondary-container`） | `FlowRow` + `CompactInspectionChip`（分散 chip） | 改 `SingleChoiceSegmentedButtonRow` 连续分段 |
| P0-5 | 检查页观察标记 | `marker-row` 含 定位 / 编辑 / **删除** | 仅 定位 / 编辑（无删除） | 每行补「删除」按钮（走 `onDeleteMarker`） |

### P1（组件/细节不一致，按基准收敛）

| # | 页/组件 | 基准 | Android 现状 | 修正 |
|---|---------|------|--------------|------|
| P1-1 | 单路控制层·步进 | 单路控制只有 播放/进度/时间/静音/更多 **5 格，无 ⏮⏭** | 单路控制行含 ⏮⏭（5771 新增） | 决策点：删单路 ⏮⏭，步进触发并入控制面板「播放与显示」组（后退/前进） |
| P1-2 | 检查页分析目标 | `setting-row` 显示「分析目标 CMP·超分」（strong 只读） | chip 单选（可选） | 对齐为只读显示当前目标（下拉/点击显式切换） |
| P1-3 | 检查页「查看像素」 | `查看像素` 按钮（打开像素辅助） | 无 | 补按钮（接已有 `onOpenFrameInspection`） |
| P1-4 | 导入行元信息 | `1920x1080 · H.264 · 00:32`（含时长） | 用 `VideoMetadataLabel.format`（分辨率/编码/fps/码率，无时长） | 决策点：补时长字段或保持真实信息（G13 不迁移 mock 数字，建议保持真实） |
| P1-5 | 音量 popover | `volume-popover-bar`：静音切换 + 滑杆 + 数值%（含已静音 disabled + 显示「静音」） | 静音 IconButton + Slider，无数值% | 补数值显示（`xx%` / 静音） |
| P1-6 | 亮度 popover | 亮度图标 + 滑杆 + 数值% | Slider 无数值 | 补数值显示 |
| P1-7 | 更多菜单·对比 | 菜单：屏幕方向 / 切换布局 / 重新选择视频 / 导出观察 | 已按 page 分类（G1 落地） | 与基准核对 icon 与文案 |
| P1-8 | 设置弹窗·解码说明 | 说明随选中切换（硬解优先→「优先使用硬件解码器…」；纯软解→「全部走软解，切换后需重建播放器」） | 有说明 | 核对文案语义已随选切换 |

### P2（装饰/次要，按基准尽量对齐）

| # | 页/组件 | 基准 | Android 现状 | 修正 |
|---|---------|------|--------------|------|
| P2-1 | 项目库缩略图 | `.thumb` 纯背景图（16:9） | 渐变底色 fallback + 图 | 保持渐变兜底（无图时），有图时纯 cover |
| P2-2 | 方向弹层 | 跟随设备/竖屏/横屏 segmented | 已实现 | 核对样式（segmented vs 其它） |
| P2-3 | 单路 tile 降级 | `degraded-note`「已降级 · 不阻塞其他路」（hover 显） | 未核对 hover 态 | 核对降级提示展示 |

---

## 3. 待确认决策点（实施前拍板）

| # | 决策 | 选项 | 建议 |
|---|------|------|------|
| D1 | 单路步进 ⏮⏭ 去留 | A 删（对齐基准 5 格），步进触发移控制面板 | **已定：保留单路步进**（不删 ⏮⏭） |
| D2 | 检查页显示 | 保留 `SharedComparisonSurface`（真实 surface） | **已定：保留真实 surface**（不改成静态 frame-pair） |
| D3 | 导入行时长 | 补时长字段 / 保持真实元信息 | 保持真实（G13） |
| D4 | 检查方式 | 改 `SingleChoiceSegmentedButtonRow` | **已定：改连续分段**（对齐基准） |

---

## 4. 实施顺序（确认后执行）

1. **对比页工具条**（P0-1/P0-2）：改顺序 + 布局三态图标映射 + 改 `IconButton`。
2. **检查页**（P0-3/P0-4/P0-5 + P1-2/P1-3）：补冻结条、改连续分段、补标记删除、补查看像素。
3. **弹层**（P1-5/P1-6/P1-7/P2-2）：音量/亮度补数值、更多菜单文案 icon。
4. **导入元信息**（P1-4/D3）：按决策处理。
5. **单路控制层**（P1-1/D1）：按决策删/移步进。
6. `assembleQuick + testQuickUnitTest` 回归 + APK 进包抽查。

## 6. 二次审计遗漏（与基准深入逐组件比对后补充）

| # | 优先级 | 项 | 基准 | Android 现状 | 说明 |
|---|--------|----|------|--------------|------|
| O1 | P1 | 单路音量弹层 | 长按单路喇叭弹 `source-volume`（该路音量滑杆+数值），普通点击才静音 | 单路控制层只有静音，无单路音量 | **真实功能差距**；关联 G15（会话持久化单路音量）/G17（全音频）；需每路 `player.setVolume(master×source)` |
| O2 | P2 | ENDED 重播 | 单路播完 `ended` 时播放键变 `replay` | 播放/暂停用 `PlayArrow/Pause`，无 ENDED 分支 | 播完态视觉反馈 |
| O3 | P2 | 项目库 icon 形状 | 新建对比 icon 容器 40px **8dp 圆角方块** | 20dp **圆形** | 形状偏差 |
| O4 | P2 | 单路 tile 视频头 | `video-head` = badge(角色) + state-label(状态) 并排 | 单个徽章（●角色·参数，可点击弹角色分配） | **拍板保留现状**（2026-09-02）：Android 信息更全、角色分配交互保留，不拆 |
| O8 | P2 | 单路状态标签 | `state-label` 播放态 READY/BUFFERING/DEGRADED/ENDED/ERROR | `PerformanceStrip` 性能态（正常/注意/缓冲/错误） | **拍板保留现状**：Android 用性能态（维度不同） |
| O5 | P2 | 更多菜单 icon | menu 每项带 icon（rotate/compare/folder/download） | `DropdownMenuItem` 未带 leading leadingIcon | icon 缺失 |
| O6 | P2 | 方向弹层形态 | `popover`（segmented：跟随设备/竖屏/横屏） | `ModalBottomSheet` | 形态差异 |
| O7 | P2 | snackbar 滑动关闭 | 支持水平滑动关闭（滑动关主动增强） | M3 Snackbar 无滑动 | 超出 M3 规范，可忽略 |
| O8 | P2 | 状态标签语义 | 单路状态（READY/BUFFERING/DEGRADED/ENDED/ERROR） | `PerformanceStrip` 性能状态（正常/注意/缓冲/错误/未就绪/异常） | 维度不同（性能 vs 播放态），Android 用性能态合理 |

---

## 5. 验证门禁

- 每批次改动后 `compileQuickKotlin`；
- 全部完成后 `assembleQuick -PtargetAbi=arm64-v8a testQuickUnitTest`；
- APK 进包抽查新字符串（dex）;
- UI 结构变更需 320/390dp 截图 + 横屏截图 + 文本/控件溢出检查（本机无设备，真机项标注）。

---

## 7. 设计规范对照表（md3-live → Android，全 6 类 token）

> 2026-09-02 对照结论。md3-live token 定义在 `md3-live.html` `<style>` 内（行 10-59）。字体按用户拍板沿用 Android 原设计，不参考基准。

### 7.1 颜色（M3 ColorScheme）——已对齐

| md3-live | Android | 判定 |
|----------|---------|------|
| `--primary #6750a4`、surface/containers 全套（浅 10-48 / 深 63-91） | `Theme.kt` `LightColors`/`DarkColors`，7 palette（紫罗兰主调 #6750a4） | ✅ 逐值对应 |

### 7.2 圆角——已对齐

| md3-live | Android | 判定 |
|----------|---------|------|
| `--small 8 / --medium 12 / --large 16 / --extra-large 24`（50-53） | `AppShapes` 8/12/16/24 | ✅ 一致 |

### 7.3 视频 overlay 色——集中化（值不同是正确）

| md3-live | Android | 判定 |
|----------|---------|------|
| `--media-overlay rgba(17,18,17,.84)`、`--status-ready #b4f0d0`、`--status-warning #ffd9a0`、`--status-error #ffb4ab`（37-45） | `MediaTokens.kt` 集中 21 处，**保留 Android 高对比值**（如 `statusNormal #7EE2A8`） | ⚠️ 已集中；值不同因压视频深底需高对比，不照搬浅背景值（正确） |

### 7.4 间距——值一致，未集中 token

| md3-live | Android | 判定 |
|----------|---------|------|
| `--page-space 12px`（58） | compare 页多处 `padding(horizontal = 12.dp)`（CompareScreen:585/595/883/913） | ⚠️ 数值一致；散落未抽 |

### 7.5 触控/图标/按钮圆——Android 遵循 M3 默认

| md3-live | Android | 判定 |
|----------|---------|------|
| `--touch 48px`（54） | `IconButton` 默认 48dp | ✅ 一致 |
| `--icon-size 20px`（55） | M3 `Icon` 默认 24dp | ⚠️ md3-live 原型紧凑化；Android 遵循 M3 官方默认，**建议不动**（见下） |
| `--visual-button 38 / --visual-button-small 36`（56-57） | M3 `Filled*IconButton` 默认 40dp | ⚠️ 同上，Android 遵循 M3 默认 |

### 7.6 类型角色/字体——按约定

| md3-live | Android | 判定 |
|----------|---------|------|
| `--mono` 等宽 + 10-20px（59） | `Type.kt` 类型角色；数值/时间用 `FontFamily.Monospace`（InspectionPage/ControlDrawerPanel/CompareScreen） | ✅ 按约定（等宽沿用） |

### 7.7 组件按钮变体——已对齐

| md3-live | Android | 判定 |
|----------|---------|------|
| filled / tonal / tertiary / icon（217-236） | `FilledIconButton`/`FilledTonalIconButton`/`IconButton` 标准 M3，工具栏 7 格 | ✅ 已对齐 |

**结论**：颜色/圆角/触控/等宽/按钮变体已对齐。剩余 2 项为**非强制**：间距（值 12dp 一致，仅散落）；icon/按钮圆（Android 用 M3 官方默认 24/40，比基准 20/36 更符合 AGENTS「组件优先/官方文档」，建议不强行改）。
