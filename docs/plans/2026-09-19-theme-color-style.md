# 外观页「色调」：8 固定色调 + 自定义色板 2026-09-19

>**部分已被取代（2026-09-25）**：本文件 §二 / §七 关于「禁止色彩风格单选、禁止动态取色」的结论
> **仅适用于当时的前提**（`material-kolor 2.0.0`，无 `ColorSpec`，无 `specVersion` 参数）。
> 已升级至 `5.0.1` 并做 `3-a` 量化重测后，「色彩风格」（精选 5 种）与「色彩空间」
> （SPEC_2021/2025）+「莫奈取色」（系统壁纸）**均已实现**，现行判据见 `docs/rules-ui.md`。
> 本文件保留原始实证数据与决策理由，不得再作为「不做这些功能」的依据。

> 需求来源：用户参考图（NeriPlayer「主题设置」页）+ 仓库 `https://github.com/cwuom/NeriPlayer`。
> **状态：已实现**（分支 `feature/theme-settings`）。本文件保留实证数据与决策理由。
> 参考实现真源：依赖 `com.materialkolor:material-kolor:5.0.0`；主题入口 `ui/theme/NeriTheme.kt`；种子清单 `data/settings/ThemeDefaults.kt`。

## 〇、最终方案（用户 2026-09-19 拍板）

外观页「色调」段 = **每行 4 个固定色调 × 2 行** + 下方默认收起的「自定义色调」展开区（三滑杆 / 实时预览 / 直接使用 / 加入色板 / 我的色板）。外观页三段的顺序为**屏幕方向 → 主题模式 → 色调**。

| # | 项 | 决定 |
|---|---|---|
| A | 引入 `material-kolor` | 引入（**2.0.0**，不是参考实现的 5.0.0——5.x 要 Compose Multiplatform 坐标，见 §一） |
| B | 色彩空间 2021/2025 | 不做（`ColorSpec.SpecVersion` 是 4.x 概念，4.x 依赖 `compose 1.10.0-alpha05`） |
| C | 动态取色 | 不做（本项目无「封面」，只有视频首帧；换视频换色会与徽章/热力图/ROI 的语义色打架） |
| D | `PaletteStyle` 风格单选 | **不做**，理由见 §二（六种风格主色逐位相同） |
| E | 8 个固定色调 | 见 §三 |
| F | 自定义色板 | 见 §四 |
| G | 自定义色 × 中性色的归属 | **G1**：自定义色**只覆盖强调色**，中性色阶仍由 `ThemeMode` 四套 base 决定 |

**G1 vs G2 的实测依据**：G2（中性色跟随）做出来的观感与 G1 差别极小——生成器输出的「有色白」只有 4~8/255 的染色
（紫 `#F8F9FA` → `#FDF7FF` 差 5、蓝差 5、青绿差 4；只有黄/橙的卡片色差到 18~20 才勉强可觉）。
代价却是要重校 6 条被真机报障修出来的表面约束。**已渲染三列并排对照图**给用户确认（当时的 `neutral-demo.html`），用户选 G1。

## 一、参考图机制拆解（读源码所得）

| 参考图元素 | 真身 |
|---|---|
| 「动态取色」开关 | `dynamicLight/DarkColorScheme()`（系统壁纸）；「跟随封面」是各页把封面 `ImageBitmap` 交给 `themeColorOrNull()` 单独实现的 |
| 「色彩风格」6 项 | `com.materialkolor.PaletteStyle`（官方 9 种） |
| 「色彩空间 2021 / 2025」 | `ColorSpec.SpecVersion`——**material-kolor 4.x 才引入**，低版本无此概念 |
| 每项「标签 + 副标题 + 右侧勾」 | 纵向单选列表 |
| 自定义取色 | `HsvPicker`（色相/饱和/明度三滑杆，**无三方库**，自写 `AndroidColor.RGBToHSV`）；色板 = `PRESET_COLORS` + 用户追加项（`themeColorPaletteFlow`） |

**依赖实证**：`material-kolor 2.0.0` 可引入且**不顶掉 androidx BOM**——`:app:dependencies` 显示
`jetbrains.compose.material3:1.6.11 → androidx.compose.material3:1.2.1 → 1.3.1`（本项目用高者），回退链干净。
签名与实际使用一致：`dynamicColorScheme(primary, isDark, isAmoled = false, style)`（非 Composable 重载，普通 JVM 单测可直调）。

## 二、为什么不做「色彩风格」（实测数据）

探针在 app 内跑同版本 `material-kolor`，9 种 `PaletteStyle` × 明暗 × 种子导出真实色值（原始数据曾落在 `generated-colors.txt`）：

| PaletteStyle | primary | primaryContainer |
|---|---|---|
| TonalSpot / Neutral / Vibrant / Expressive / Rainbow / FruitSalad | `#6750A4` | `#E9DDFF` |
| Monochrome | `#000000` | `#432B7E` |
| Fidelity / Content | `#4F378A` | `#6750A4` |

**六种风格的 `primary` 与 `primaryContainer` 逐位相同**，差异只落在 `secondary`/`tertiary`，
而本项目几乎不上屏这两个色 → 做成单选控件等于「点了没反应」。
生成因此固定走 `PaletteStyle.TonalSpot`（= Android 官方默认观感）。

> 参考图里切风格看着「整页都变了」，是因为它把风格也作用到了**中性色**，且那张卡本身更亮更暖；
> 不是风格改变了主色。这条是本次实测推翻的原始假设。

**生成式表面色不会破坏本项目 6 条表面约束**：90 组组合（9 风格 × 2 档 × 5 种子）全部满足
`surface == background`、卡片与底 ≥12/255、`outline` vs `highest` ≥12/255；`lowest` 与 `background` 差 ≤8/255
（AMOLED「卡片=纯黑靠描边辨形」策略仍可用）。极端种子（白/黑/灰/纯红）也可读（主色落 `#5D5F5F`/`#C00100` 等）。

## 三、8 个固定色调

| 名 | 种子 hex | 来源 |
|---|---|---|
| 紫 | `#6750A4` | 项目原有 |
| 蓝 | `#0061A4` | 项目原有 |
| 青绿 | `#00897B` | 新增（参考实现 `00897B`） |
| 绿 | `#146C2E` | 项目原有 |
| 黄 | `#FBC02D` | 新增（参考实现 `FBC02D`） |
| 橙 | `#8B5000` | 项目原有 |
| 玫红 | `#984061` | 项目原有 |
| 洋红 | `#C425A8` | 新增（参考实现 `C425A8`） |

- **每行 4 个 × 2 行**。一行 8 个在 320dp（分段内容宽 284dp）下每格仅约 35dp，色点之间无空隙、
  只能横向滑动才看得全；4 列每格 71dp 还剩 27dp 余量，**320dp 到 200% 字阶都稳定两行四列**。
- 色点显示的是**该色调在当前档位下实际生效的主色**（种子 `#FBC02D` 的黄显示为 `#795900`）。
- ~~选中符号沿用双色勾（白勾 + `onSurface` 描边）~~ → **已废弃**：现行是**白色单色勾、无描边**（`ui/theme/PaletteSwatch.kt:128`「为什么不再是双色勾」、`docs/rules-ui.md:19`）。

## 四、自定义色板

- 展开区：色相 / 饱和 / 明度三条**自绘渐变滑杆** + 实时预览色块与 `#RRGGBB` + 「直接使用」「加入色板」「移出色板」+「我的色板」。
- **滑杆为什么自绘**：M3 默认 `Slider` 是「纯主色轨道 + 竖条把手」，而这三条必须让轨道自己表达取值范围
  （色相=彩虹、饱和=灰→本色、明度=黑→本色），要渐变就只能自绘；把手随之画成「实心圆 + 2dp 描边」。
- ~~**色板选中态**：缩成 32dp + 4dp 底色缝 + 2dp `onSurface` 环~~ → **已废弃、且现行明令禁止**：现行与固定色调**同一枚单色白勾**（`ui/theme/ToneCheckMark`，`ToneSection.kt:222/:224`「不要给色板单独换一套选中语言（曾用过『缩成 32dp + 底色缝 + 主色环』）」）。
- **显示归属**：「自定义色调」行左侧小色点 = **当前生效色**（状态位）；展开区色块与 `#RRGGBB` = **滑杆当前值**。
- 展开区的滑杆值**不写主题**——每拖一下都改主题会让整个界面在 4K 播放期间反复重建。
- 持久化键：`tone_seed` / `tone_custom`（`0xRRGGBB`，缺省 -1 = 未选）/ `tone_palette`（逗号分隔 hex）。
  禁止旧的 `app_palette` 不再读取（旧存档静默回落默认色；项目未上线、无外部用户，不需要迁移代码）。

## 五、落地文件

| 文件 | 内容 |
|---|---|
| `ui/theme/ToneSeed.kt` | `ToneSeed` 枚举（8 色 + 标签 + `fromStoredValue`）、`colorSchemeFor(seed, themeMode, systemDark)` 唯一取色点、`primaryColorFor` |
| `ui/theme/Theme.kt` | 四套 `*SurfaceBase`（中性色阶唯一出处）+ `surfaceBase(themeMode, dark)` + `VideoCompareTheme`（旧 `AppPalette` / `accent()` / `dynamicColor` 参数已删） |
| `ui/theme/PaletteSwatch.kt` | 单色勾 `ToneCheckMark`、色点直径常量 `ToneDotSize`；原 4 列网格与「自定义色调」行已于 2026-12-09 随取色器改版删除（选题色只走弹窗） |
| `ui/theme/ToneSection.kt` | 「色调」段整体：网格 + 收起式展开区 + **自绘渐变滑杆**（不用 M3 `Slider`，理由见 §四）+ 我的色板 |
| `MainActivity.kt` | 三个状态 + `persistToneSeed`/`persistCustomSeed`/`persistTonePalette` |

## 六、验证

| 门 | 覆盖 |
|---|---|
| `ThemeSurfaceVariantTest`（7 条，JVM） | 四套中性 base 不回归（AMLOLED 纯黑、奶油暖白、卡片/描边/色阶） |
| ~~`PaletteDotRowTest`~~（已退役：2026-12-09 随 4 列网格一并删除，未再复建；原 3 条，Robolectric NATIVE 取像素） | 320dp 必须**恰好 2 行 × 4 列**、最右留 ≥6dp、两行圆心距 ≥ 圆直径；选中勾真画出来（反向实验：改列数 5 与「每个点都画勾」各实测变红）；200% 字阶仍 4 列 |
| `PreviewRenderTest.toneSection`（出图） | 收起 / 展开无自定义色 / 展开有色板 三态 |
| `SettingsDialogLayoutTest` + `SettingsDialogNarrowLayoutTest`（出图） | 五个二级页明暗各一遍 + 320dp × 1x/200% 字阶 |
| 全量 `testDebugUnitTest --rerun-tasks` | **398 条 · 0 失败** |

## 七、明确不做

- 禁止`PaletteStyle` 风格单选（§二 已证无观感效果）。
- 禁止动态取色（用户确认）。
- 禁止色彩空间 2021/2025（需升 4.x，会连带升整套 Compose）。
- 不照搬参考图的大圆角浮卡 + 卡内说明段（违反本项目设置页分段形制与「禁止连续嵌套卡片」）。
- 不动四套中性色 base 的既有值、不动 `ThemeMode` 五档语义。
- 不留两份配色源（旧 `AppPalette` 已删，5 个旧色成为 `ToneSeed` 的 5 个成员）。
