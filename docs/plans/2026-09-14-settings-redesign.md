# 设置页重设计（2026-09-14）

> 方向来源：用户给的两张参考图（图 1「外观」二级页：卡片即分组 + 大块选择器 + 色点 + 带勾开关；图 2：一卡一类的设置首页）。
> 出图与比选件：`ui-preview/settings-redesign/index.html`（三案可切、明暗可切、200% 字阶可切）+ 同目录 png。
> 本文件是**施工前的完整方案**：已拍板项、差异审计、精确改动清单、契约与门、分步顺序、风险。

## 一、已拍板

| 项 | 决定 | 依据 |
|---|---|---|
| 页面架构 | **B 案：导航卡首页 + 二级页** | 用户 2026-09-14 选「用 b 方案」 |
| 开关形态 | **不自绘**，维持 M3 `Switch` | 用户拍「不带✔」（参考图开关带勾，M3 无此形态） |
| 色点选中态 | **④ 双色勾**：44dp 色点 + 「白勾 + 深色描边」 | 用户拍「用 4 双色勾」 |
| 配色数量 | **7 → 5**（紫罗兰 / 蓝 / 绿 / 橙 / 玫红），色点可放到 44dp | 用户拍「砍到 5 个」 |

## 二、差异审计（参考图 vs 现状）

| 轴 | 参考图 | 观澜现状 | 处置 |
|---|---|---|---|
| 页面架构 | 一卡一类 → 二级页（`← 外观`） | 单页弹窗 5 组分区 + 底部「完成」 | 改（B 案） |
| 分组容器 | 浅灰圆角卡（24dp），组标题进卡 | 白底、无框 `labelMedium` 标题 + 留白分段 | 改（卡片分组） |
| 选择器 | 图标 + 文字等宽大块（高 ~64dp） | `ChoicePill` 40dp 胶囊 | 改用大块 |
| 色点 | 44dp + 花瓣徽章 + 勾 | 30dp + 2dp 圆描边 | 改（44dp + 双色勾），配色 7→5 |
| 开关 | 带 ✓ 指示图标 | M3 `Switch` | 不改（用户拍板） |
| 顶栏 | 二级页 `← 标题` | 弹窗内只有「设置」标题 | 二级页加返回行 |

参考图两图来自两个不同 App，只在「控件形态」上重合；本方案取的是**架构 + 容器 + 形态**三者的并集，不逐像素照搬（参考图的「MD3 2021 / M3e 2025」「色调/活力/内容/表现/彩虹」等项在观澜无对应功能，不引入）。

## 三、范围（9 个文件）

### 1. `ui/theme/Theme.kt` — 配色 7 → 5

- `AppPalette` 枚举（`:21-29`）删 `INDIGO("靛青")`、`TEAL("青绿")`。
- `accent()`（`:43-108`）删对应两个 `when` 分支。
- `fromStoredValue`（`:31-33`）已对未知值回落 `PURPLE`，删项后旧偏好`indigo/teal` 自动回落，**不必写迁移代码**。

> 备选（未采纳）：枚举保留 7 项、只在设置页显示前 5 个。否决理由：`accent()` 会留下永不生效的分支（本仓库明确禁止悬空定义），且偏好里仍可能出现选不回来的值。

> ⚠️ 这是**用户可见的兼容性变化**：已把配色设成靛青/青绿的用户，升级后主题变回紫罗兰且无法改回。

### 2. `ui/theme/PaletteSwatch.kt` — 改为色点行（双色勾形态）

- `PaletteDotRow`：色点 30dp → **44dp**，选中态 = 白勾 + 深色描边的 `Canvas` 勾（不再画 2dp 描边环）；未选中不加描边；标签 `labelSmall`。
- 点击热区 ≥ 44dp（`sizeIn(minWidth = 48.dp, minHeight = 48.dp)`）。
- **删除 `PaletteSwatchGrid` 与 `PaletteSwatch`**（全仓 grep 无调用点，仅自引用；`ui/theme/PaletteSwatch.kt` 内 60~78 行）。

### 3. `ui/theme/ChoicePill.kt` — 追加「大块选择器」组件

- 新增 `ChoiceBlockGroup` / `ChoiceBlock`：等高（含图标时 ~64dp）、圆角 18dp、等宽、**未选中底 = `surfaceContainerLowest`**（压在卡片上时是「卡上的白块」）、选中 = `primaryContainer`。
- **200% 字阶下的护法**：`heightIn(min = ...)` 不用固定 `height`；`distribute = false` + `itemMinWidth` 供窄屏/放大时改横向滚动。
- `ChoicePill` 系列保留（控制面板与检查页仍在用），**不动**。

### 4. `ui/theme/SettingsDialog.kt` — 主体重写

```text
设置（首页，5 张导航卡）
├─ 播放   解码方式 / 回到上次播放状态 / 返回预测
├─ 外观   明暗模式 / 配色方案 / 屏幕方向
├─ 手势   7 个开关 + 双击跳幅（原折叠区内容，二级页内直接展开，不再折叠）
├─ 诊断   崩溃报告 / 运行日志 + 导出反馈
└─ 关于   版本 / 开源许可
```

- 新组件：`SettingsNavCard`（图标 + 标题 + 一句摘要 + `›`）、`SettingsSubPage`（`← 组名` 返回行 + 内容）。
- 新增 `var subPage by remember { mutableStateOf<SettingsGroup?>(null) }`；`SettingsGroup` 枚举 = 5 组，持图标、标题、摘要。
- 段落标题改「组标题进卡片」（`labelMedium`，卡片内 16dp 左上）。
- 「完成」按钮两层都在（底部固定）。
- 卡片底 `surfaceContainerHigh`（当前白底弹窗里才有对比）。
- 子页切换加滑动/淡入过渡（`Motion.kt` 已有 token，具体曲线实现时定）。

### 5. `MainActivity.kt` — 三处

| 位置 | 改动 |
|---|---|
| `:2142`（`SettingsVisibility.isOpen` 降频门控） | 保持不变；`SettingsVisibility` 的 `DisposableEffect` 由**最外层**弹窗内容持有（整棵弹窗树存活），**不能挂到子页**——否则切子页时整页失效 |
| `:3088-3100` 崩溃报告导出反馈 | 文案保持，挂到**诊断子页**的 `exportFeedback` |
| `:3166` 运行日志导出反馈 | 同上 |

### 6-7. 两个宿主页（调参，不改结构）

- `feature/home/HomeScreen.kt:191`、`feature/compare/CompareScreen.kt:1050`：`SettingsDialogContent` 参数表不变（宿主零改动是目标；若新增 `initialGroup` 参数则两处同步）。

### 8-9. 测试

- `testDebug/.../ui/theme/SettingsDialogLayoutTest.kt`：改造为「首页 + 5 个子页」逐个出图；**字阶用 200% 且加屏高 1600dp**（参照 `ControlPanelLayoutTest.renderAtFontScale` 的 `CompositionLocalProvider(LocalDensity provides Density(1f, fontScale))`，**不要**用 `LocalConfiguration` 覆盖——该 local 在 API 34+ 由 Compose 自管，改了不生效）。
- 新增 `SettingsNavTest`（若做）：断言 5 张卡可见、点「外观」后出现「明暗模式」与返回行。

## 四、契约与连带影响

| 契约 | 现状 | 改后 | 风险 |
|---|---|---|---|
| 返回键 | 弹窗只有「关闭」一层（用户手动点） | 二级页按返回 → 回首页；首页按返回 → 关闭弹窗 | 需 `BackHandler`；弹窗内已有 `onDismissRequest`，注意不要双重关闭 |
| `SettingsVisibility.isOpen` | 弹窗开合登记，驱动位置轮询 50ms→250ms 降频 | 不变，但登记点必须在最外层 | 挂错层会让整段降频失效（面板掉帧主驱动） |
| 导出反馈 | 内联在「完成」上方（`exportFeedback`） | 移到诊断子页内 | AGENTS 已记「Popup 层级低于 Dialog」，反馈必须留在 Dialog 窗口内 → 保持 `exportFeedback` 通道不变 |
| 弹窗尺寸 | 520dp 宽上限 + 88dvh 高上限、内容滚动 | 同上 | 首页 5 张卡在 844dp 屏约 480dp 高，不再滚动；子页更高但内容少 |
| 偏好持久化 | `app_palette` 存 `AppPalette.name` | 同上（5 个名字） | 见 §三.1 的兼容性警告 |
| 折叠状态 | 「手势」组默认收起（`gesturesExpanded`） | 手势二级页内容直接展开（不再需要折叠） | 设置项**不减少**，只是搬家 |

## 五、门与出图计划

| 门 | 内容 | 失败即回归 |
|---|---|---|
| `SettingsDialogLayoutTest` | 390×844、320×640 两档 × {首页, 5 个子页} | 卡片溢出、文案折行、色点挤爆 |
| 字阶变体 | 200% × 屏高 1600dp（同 `ControlPanelLayoutTest` 手法） | 大块选择器竖排、色点标签重叠（本轮已在 case 图上实测暴露） |
| `ChoicePillGeometryTest` | 沿用（选择器几何） | `ChoiceBlock` 若进横向滚动容器，需覆盖 `distribute=false` 分支 |
| 新增色点几何门 | 5 个 44dp 色点 + 间距在 320dp 内不溢出、选中勾不被裁 | 现无门；参考 `VideoBadgeLayoutTest` 的「量真实像素」写法 |
| 反向验证 | 每条门改回旧形态必须变红（`<failure message=…>` 确认是自己那条断言） | 沿用仓库纪律 |

## 六、分步实施顺序

1. **配色 7→5**（Theme.kt + PaletteSwatch 色点改形）→ 跑门 → 可单独提交、单独出图核对。
2. **ChoiceBlockGroup**（新组件 + 几何门）→ 出图确认 40dp 胶囊与大块并存不冲突。
3. **设置首页导航卡**（骨架 + 5 卡 + 返回行 + BackHandler + 5 个子页壳）→ 出图。
4. **把现有 5 组控件搬进对应子页**（纯搬家，逐组核对控件清单不丢：解码方式、回到上次播放状态、返回预测、明暗模式、配色、屏幕方向、7 个手势开关 + 双击跳幅、崩溃报告、运行日志、版本、开源许可）。
5. **清理**：`PaletteSwatchGrid`/`PaletteSwatch` 删除、`gesturesExpanded` 折叠逻辑删除（若不再需要）。
6. **全量 `--rerun-tasks` 重建 + 装包真机确认**（旋转、返回键层级、导出反馈可见性、深色主题）。

每步独立提交，格式 `<type>(settings): <中文动词开头 summary>`。

## 七、风险与回滚

| 风险 | 处置 |
|---|---|
| 弹窗内两层路由破坏现有返回语义 | 第 3 步单独提交，真机先验返回键；异常可回退到单页（第 1、2 步成果保留） |
| 44dp 色点在 320dp 上溢出 | 已有实拍（`dot-style-44dp-320.png`）；若真机发现溢出，退路是色点降到 40dp 或容器内横向滚动 |
| `SettingsVisibility` 挂错层导致面板掉帧 | 降频门控放最外层 `DisposableEffect(Unit)`，真机看 `frame ui=` 与设置页滚动段日志 |
| 砍配色引起用户投诉 | §三.1 的兼容性警告需在交付说明里写明 |

## 八、待确认

| # | 项 | 我的取法 |
|---|---|---|
| 1 | 「大块选择器」带不带图标（参考图带：浅色/深色/系统各一图标） | **带**（解码方式、明暗模式带图标；屏幕方向不带）。若要一致去图标，说一声即可 |
| 2 | 手势二级页是否还保留「展开/收起」 | **不保留**（二级页本身就是收纳，再折叠是两层抽屉） |
| 3 | 子页切换要不要滑动动画 | **要**（淡入 + 轻微位移，具体参数沿用 `Motion.kt` 既有曲线） |

> 三项都不阻塞开工：取法已写在表内，实施时按此执行；若要改，在第 1 步之前的任一轮回复里说即可。
