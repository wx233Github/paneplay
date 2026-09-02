# MD3-Live 高保真复刻规格（Phase 1-5 解析 + 映射 + 逐组件实测账本）

> 本文档是**活账本**，不是一次性解析产物。每次改「与 md3-live.html 不一致」的控件时：先用 Playwright 实测该控件真实值（bounding box + computed style）写入 §5，再与 Android 代码 diff，复现后用同一测量值校验。禁止凭记忆打补丁。

> 依据《HTML UI → 项目 UI 高保真复刻规范》第一~五阶段。设计稿设计源 = `ui-prototype/md3-live.html`（唯一视觉基准）。
> **优先级修正**：用户已拍板约束 > HTML/CSS 设计稿 > 当前旧 UI > 框架默认 > AI 判断。
> Typography 层**沿用 Android `Type.kt`**（用户拍板，不参考 md3-live）。

---

## 1. Global Tokens（已从 `:root` 抽取）

### 1.1 颜色（浅色默认）

| Token | 值 | Android 对应 |
|-------|-----|-------------|
| `--primary` | `#6750a4` | `AppPalette` accent.primary（紫） |
| `--on-primary` | `#ffffff` | colorScheme.onPrimary |
| `--primary-container` | `#e9ddff` | primaryContainer |
| `--on-primary-container` | `#241461` | onPrimaryContainer |
| `--secondary` / `--secondary-container` | `#625b71` / `#e8def8` | secondary 对应 |
| `--tertiary` / `--tertiary-container` | `#7d5260` / `#ffd8e4` | tertiary 对应 |
| `--error` / `--error-container` | `#ba1a1a` / `#ffdad6` | error 对应 |
| `--background` / `--surface` | `#ffffff` | background/surface |
| `--surface-variant` | `#e7e0ec` | surfaceVariant |
| `--surface-container-*` | `lowest #fff` / `low #f7f2fa` / `#f3edf7` / `high #ece6f0` / `highest #e6e0e9` | 部分映射 surfaceContainer* |
| `--outline` / `--outline-variant` | `#79747e` / `#cac4d0` | outline / outlineVariant |
| `--scrim` | `rgba(0,0,0,.42)` | scrim |

### 1.2 媒体/状态色（压在视频像素上，**保 Android 高对比值**）

| Token | md3-live 值 | Android（MediaTokens） |
|-------|------------|----------------------|
| `--media-overlay` | `rgba(17,18,17,.84)` | 遮罩（高对比保留） |
| `--media-overlay-soft` | `rgba(17,18,17,.70)` | 软遮罩 |
| `--media-black` / `--media-on` / `--media-muted` / `--media-divider` | 黑/白/灰/半透白 | media 系列 |
| `--status-ready` / `--status-warning` / `--status-error` | `#b4f0d0` / `#ffd9a0` / `#ffb4ab` | **不照搬**（浅背景原型值，Android 用视频上高对比色） |
| `--snackbar` / `--on-snackbar` | `#30332f` / `#fff` | snackbar |

### 1.3 形状 / 尺寸 / 阴影

| Token | 值 | Android 对应 |
|-------|-----|-------------|
| `--small` 8 / `--medium` 12 / `--large` 16 / `--extra-large` 24 | 圆角 | `AppShapes` 8/12/16/24 ✅ |
| `--touch` 48 | 触控命中区 | M3 默认 48 ✅ |
| `--icon-size` 20 | 图标 | M3 默认 24（**Android 用 M3 默认，不缩到 20**） |
| `--visual-button` 38 / `--visual-button-small` 36 | 视觉按钮 | M3 40（同上一律 M3 默认） |
| `--page-space` 12 | 页面边距 | `Spacing.page` ✅ |
| `--shadow-1` / `--shadow-3` | 阴影 | M3 elevation token |
| `--mono` | 等宽字体 | `FontFamily.Monospace` ✅ |

### 1.4 7 Palette（accent 三族浅/深）

| Palette | swatch | 浅 primary | 深 primary |
|---------|--------|-----------|-----------|
| 紫罗兰 | `#6750a4` | `#6750a4` | `#d0bcff` |
| 蓝 | `#0061a4` | `#0061a4` | `#a2c9ff` |
| 绿 | `#146c2e` | `#146c2e` | `#87d695` |
| 橙 | `#8b5000` | `#8b5000` | `#ffb878` |
| 玫 | `#984061` | `#984061` | `#ffb0c8` |
| 靛 | `#4355b9` | `#4355b9` | `#b9c3ff` |
| 青绿 | `#00696e` | `#00696e` | `#4cd9df` |

✅ 与 `Theme.kt` `AppPalette` 逐值对齐（已实现）。

---

## 2. Component Tree（从 DOM/模板抽取）

```
ProjectPage
├── page-heading（副题「创建或继续本地多路视频观察会话。」）
├── project-action.primary「新建对比」（icon+ 标题「新建对比」+ small「导入 2~4 路视频并确认角色」）
└── section-title「最近项目」+ session-row（thumb + meta「4 路 · 2 个标记 · 3 分钟前」+ play icon）

PlayerPage
├── global-toolbar
│   ├── filled-icon-button（播放全部/暂停全部）
│   ├── icon-button sync（同步恢复）
│   ├── icon-button volume（全局音量）
│   ├── icon-button brightness（屏幕亮度）
│   ├── icon-button control（打开控制面板）
│   ├── toolbar-spacer
│   ├── icon-button inspect（检查当前帧）
│   └── icon-button mode:（布局三态 split/compact/canvas）
└── media-stage
    └── video-tile（split/compact 复用；canvas 为 zone 合成）
        ├── video-frame（视频预览）
        ├── source-volume-inline（长按该路音量，内联 range）
        ├── video-head
        │   ├── badge（角色 REF·参考 / CMP·超分）
        │   └── state-label（READY/BUFFERING/DEGRADED/ENDED/ERROR）
        ├── replace-button（右上 folder 换源）
        ├── telemetry（fps / 漂移）
        ├── degraded-note（已降级 · 不阻塞其他路）
        ├── video-controls
        │   ├── local-play（播放/暂停/重播）
        │   ├── tile-range（进度）
        │   ├── compact-time（00:20/00:32）
        │   ├── source-mute（静音）
        │   └── tile-more（更多菜单）
        └── buffering-layer / error-layer

InspectPage
├── freeze-bar（冻结位置 00:20.950 + N 路已暂停）
├── frame-pair（frame-view×2 + badge + roi）
├── inspect-section「检查方式」segmented（并排/闪烁/叠加/擦除/热力图）
├── inspect-section「分析目标与 ROI」（分析目标 + ROI 编辑区域）
├── inspect-section「辅助指标」（analysis card）
├── inspect-section「观察标记」（marker 列表 + 查看像素/保存观察）
```

---

## 3. State Model（从 JS 抽取）

| 状态 | 取值 | 说明 |
|------|------|------|
| `page` | projects / compare / inspect | 页面 |
| `mode` | split / compact / canvas | 布局三态 |
| `routes` | 2~4 | 路数 |
| `selected` | index | 选中路（canvas 轻控锚定） |
| `panel` | null/controls/settings/import/source-volume/tile-more/volume/brightness | 弹层 |
| `theme` | system/light/dark | 主题 |
| `state` | playing/paused/buffering/degraded/ended/error | 全局播放态 |
| `sourcePlaying[]` / `sourceMuted[]` / `sourceVolumes[]` / `sourceControlsVisible[]` | per-source | 每路独立 |

⚠️ 关键：md3-live `sourcePlaying[]` 是「每路独立播放」。Android 架构约束是**严格逻辑时间轴同步**，单路播放须先 `playSourceAt` 对齐逻辑位置再播（已拍板 B 方案，不复现「各自独立乱播」）。

---

## 4. Phase 6 待实现差异（剔除用户已拍板项）

| 差异 | 基准 | Android 现状 | 优先级 | 状态 |
|------|------|-------------|--------|------|
| 单路控制层常驻+渐变 | `.video-controls` 常驻 + 底部渐变 | 播放中隐藏、纯黑条 | ✅ 已修 `ffd5038` |
| 顶栏/检查弹窗更多菜单锚定 | DropdownMenu 挂 ⋮ | Popup 相对全屏叠视频 | ✅ 已修 `ffd5038` |
| 控制面板同步组 | 参考路两行/视频N偏移/A-B循环 | 单行/角色后缀/循环播放 | ✅ 已修 `73a9fd6` |
| ~~state-label 状态标签~~ | badge+state-label 并排 | 单徽章 | ⛔ 用户拍板**不拆**（O4/O8） |
| ~~video-head 拆分~~ | badge 不可点+state-label | 单徽章可点分配角色 | ⛔ 用户拍板保留（O4） |
| 字体 | md3-live Typography | Type.kt | ⛔ 用户拍板沿用 Android |

**结论**：Phase 1-5 token/组件/状态已对齐（其中大部分为既有 `Theme.kt`/`AppShapes`/`MediaTokens`/`Spacing` 成果）；Phase 6 结构差异中「未违反用户拍板」的三项已修。剩余为真机验收项。

---

## 5. 逐组件实测值账本（Playwright 实时测量，视口 390×844 @2x）

> 每条记录真实测量值，下轮改同控件直接引用，不重测。CSS px = dp（web 1px=1dp）。

| 组件 | 测量值（bounding box / computed style） | 观测结论 | 日期 |
|------|--------------------------------------|---------|------|
| `.top-app-bar` | y=0, h=52, bg=#FFFFFF | Android 顶栏更高（含状态栏），复现 offset 需按 dp 折算 | 2026-09-03 |
| `.global-toolbar` | y=52, h=52, bg=transparent | 紧贴顶栏之下 | 2026-09-03 |
| `.badge.ref` | y=121, h=22, bg=rgb(103,80,164) 紫, color=#fff | 角色徽章；REF 用主题紫，非 REF 用 media-overlay | 2026-09-03 |
| `.popover.compact-slider-popover` | y=64, h=40, bg=rgb(...) 0.88 半透明, 右上角, 宽=min(320px,vw-16px) | 基准 **top:64 right:12**（CSS px）；Android 竖屏顶栏更高，offset 需 dp 折算下移到工具条下方 | 2026-09-03 |
