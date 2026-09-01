# VideoCompare 播放器主界面 MD3 重构规划 v3

## 0. 设计结论

这次重构的主体是**媒体播放器**，不是项目管理工作台。

项目库继续保留，负责新建、恢复和删除本地对比会话；打开会话后进入独立的播放器主页面。播放器页面不显示原有底部三导航栏，也不把项目、对比、检查做成同级底部 Tab。

最终信息结构：

```text
项目库
  -> 打开会话
播放器主页面
  -> 视频内单路控制
  -> 顶部全局播放状态与功能调度
  -> 检查/分析作为播放器上的工具状态或弹层
  -> 返回项目库
```

本规划根据用户提供的横屏/竖屏截图、当前 Android 源码和主流媒体应用检索结果重新整理。当前静态页 `md3-preview.html` 的“项目工作台 + 底部导航”方向作废，后续重做，不在其上继续叠加功能。

## 1. 参考证据与设计取舍

### 1.1 YouTube 移动播放器

YouTube 官方无障碍文档说明，播放器控制在用户触碰播放器后出现，并支持控制自动隐藏计时器。YouTube 官方设计文章强调让视频成为主内容，把不立即需要的动作收进更低层级，减少对视频的遮挡。

采用：

`视频为主内容 -> 控件在视频内按需显示 -> 不常用功能进入顶部工具或更多菜单`

参考：

- https://support.google.com/youtube/answer/6087602
- https://blog.youtube/inside-youtube/design-principles-use-put-creators-center-stage/

### 1.2 VLC Android

VideoLAN Android 文档将已播放时间、Seek bar、总时长/剩余时间和高级播放选项视为播放器控制的一部分，而不是独立页面导航。

采用：

`每个视频有自己的时间与进度控制；音频、速度和跳转属于媒体控制层`

参考：

- https://wiki.videolan.org/documentation:android

### 1.3 DaVinci Resolve Viewer

Blackmagic 官方手册把 Viewer 的功能工具放在画面上方，把 scrubber 和 transport controls 放在 Viewer 下方。上方工具负责 Image Wipe、Split Screen、Highlight 等查看方式，下方工具负责播放和定位。

采用：

`视频上方：整体播放状态、同步、显示方式、检查与功能调度`

`视频内部：每路独立播放/暂停/前进/后退/本路进度`

参考：

- https://documents.blackmagicdesign.com/UserManuals/DaVinci-Resolve-17-Colorist-Guide.pdf
- https://documents.blackmagicdesign.com/UserManuals/DaVinci-Resolve-16-Beginners-Guide.pdf

### 1.4 多画面播放器

多画面播放器通常将多个视频放在网格中，并区分“当前音频/当前操作路”和其他路；非当前路可以降低控制层显示，避免多个控制条同时抢占画面。当前项目的用户需求更强调每路独立控制，因此保留每路控制条，但采用自动隐藏与选中强调，避免四组控制永久同时高亮。

## 2. 用户已确认的交互契约

| 项目 | 已确认方案 |
|---|---|
| 首页入口 | 保留项目库入口；打开项目后直接进入播放器主页面 |
| 播放器导航 | 播放器页面取消原有底部三导航栏；使用返回按钮、项目标题和更多菜单返回项目库或切换会话 |
| 分屏播放 | 每路视频独立播放、暂停、前进、后退和进度定位 |
| 全局控制 | 播放器上方提供整体播放状态、同步和功能调度 |
| 同画布 | 默认整体控制；点击区域后出现该路轻量控制和选中状态 |
| 全局工具位置 | 优先放在视频上方，遵循用户提供的图片和 Viewer 类应用惯例 |
| UI 技术 | Android 使用 Jetpack Compose Material 3；媒体控制允许使用基于 MD3 token 的自定义 overlay，不使用另一套视觉系统 |

### 2.2 已确认的控件显示规则

分屏模式下，每路控制条播放中自动隐藏；暂停、点击视频、拖动进度或选中某一路后显示。用户截图所示的控制条视为“暂停/交互态”，不是播放时永久遮挡画面的状态。

## 3. 播放器页面骨架

### 3.1 总体结构

```text
PlayerScreen
├── PlayerTopAppBar
│   ├── 返回项目库
│   ├── 会话名 / 路数 / 当前参考路
│   ├── 全局播放状态
│   ├── 同步状态
│   ├── 显示方式
│   ├── 检查/分析
│   ├── 设置
│   └── 更多
├── GlobalToolBar
│   ├── 播放全部 / 暂停全部
│   ├── 同步恢复 / 重新对齐
│   ├── 分屏 / 同画布
│   ├── 监听音频源 / 静音
│   ├── 检查当前帧
│   └── 更多功能调度
├── MediaStage
│   ├── SplitMode：2/3/4 个独立 VideoSurface
│   └── SameCanvasMode：一个复合画布 + 选中区域轻控
└── PlayerStatusBar
    ├── 总体状态、路数、解码状态
    ├── A-B 循环和标记摘要
    └── 保存观察/打开控制面板等次级操作
```

播放器页面没有 `NavigationBar`，没有 `NavigationRail`，没有“项目/对比/检查”同级导航。检查是播放器上的功能入口，不是顶层导航目的地。

### 3.2 顶部全局工具栏

截图中的顶部黑色圆形工具组保留其“媒体工具台”概念，但使用 MD3 组件语义重做：

| 视觉元素 | MD3 实现 |
|---|---|
| 主播放/暂停 | `FilledIconButton`，主色或高亮色状态 |
| 同步恢复 | `IconButton` / `FilledTonalIconButton`，带状态层 |
| 分屏/同画布 | `SingleChoiceSegmentedButtonRow` 或 `SegmentedButton` |
| 监听/静音 | `IconButton`，当前音频源用 `AssistChip` 显示 |
| 检查当前帧 | `FilledTonalButton` 或带文本的 `Button` |
| 设置/更多 | `IconButton` + `DropdownMenu` |

宽屏：全局工具栏位于视频组上方，横向排列。

手机：仍位于视频组上方；宽度不足时分两行或横向滚动，但不移到底部三导航栏。播放按钮和同步按钮始终优先可见，检查、设置和更多可收进菜单。

## 4. 分屏模式

### 4.1 视频排列

| 设备/路数 | 布局 |
|---|---|
| 宽屏 2 路 | 2 列，两个完整 16:9 tile |
| 宽屏 3 路 | 2 列稳定网格，第三路占一个完整 tile，不拉伸 |
| 宽屏 4 路 | 2×2 网格，四个完整 16:9 tile |
| 手机 2~4 路 | 单列纵向滚动，每个 tile 固定 16:9 |
| 横屏手机 | 根据可用宽度切换 2 列或单列，不允许控制条挤压视频高度 |

灰边必须属于视频自身的 `fit` 显示结果时才保留；由外层 tile 宽高不稳定造成的灰区必须消除。不可播放路必须显示错误语义，不得只显示一块黑色。

### 4.2 单路视频内控制层

每个分屏 tile 都是独立媒体控制宿主，控制层位于该视频内部底部，使用半透明 `Surface` 承载：

```text
┌──────────────────────────────┐
│ REF · 参考                 READY │
│                              ↻ │
│          视频画面              │
│                              │
│ ◀  Ⅱ  ▶   00:32.4 ─────  🔊  ⛶ │
└──────────────────────────────┘
```

每路最小控制集合：

`后退一步/时间 -> 播放暂停 -> 前进一步/时间 -> 本路进度 -> 本路静音/监听状态`

可选控制进入本路更多菜单：

`速度、单路重载、画面比例、全屏该路、解码状态`

单路控制不修改全局逻辑时间轴的锚点语义。单路 seek 后由同步核心按既有策略处理其他路；全局播放/暂停仍能作用于全部路。

### 4.3 单路状态

每路 tile 顶部显示角色和状态：

`REF / 超分 / 补帧 / 视频 4`、`READY / BUFFERING / DEGRADED / ERROR / ENDED`。

状态层的显示优先级：

`ERROR > BUFFERING > SELECTED > READY`。

错误路提供重试按钮；参考路错误仍然阻止整体恢复播放，比较路错误按现有降级规则不锁住其他路。

## 5. 同画布模式

同画布是一个完整 16:9 的复合显示区域，不重复绘制四套完整控制条。

默认状态：

`顶部全局工具栏 + 复合画布 + 总体状态`

交互状态：

`点击某个区域 -> 该区域出现轻量播放/暂停按钮、角色徽标和选中边框 -> 再次点击空白处取消选择`

轻量控制只包含：

`播放/暂停、选中路的状态、进入该路检查`。

同画布中不直接显示四个独立 seek bar，避免用户误以为四路可以脱离复合画布单独变更位置。

## 6. 项目库与进入播放器

项目库仍是应用入口，但不再通过底部三导航承载：

```text
ProjectHome
├── TopAppBar：VideoCompare / 设置
├── 新建对比
├── 最近会话
└── 会话操作：打开、重命名、删除
```

打开会话后执行：

`ProjectHome -> PlayerScreen`

播放器返回项目库使用 TopAppBar 返回按钮或更多菜单。播放器中不显示项目库、对比、检查三项底部导航。

导入确认仍使用 MD3 `ModalBottomSheet`/窄屏 `Dialog`，确认完成后直接进入 `PlayerScreen`，不经过另一个工作台首页。

## 7. 检查与分析入口

检查不再作为底部导航目的地，而是从播放器上方全局工具栏进入：

- `检查当前帧`：打开检查 overlay 或检查 sheet，保持当前播放器上下文
- `分析当前帧`：在检查面板中显示 PSNR/SSIM、对齐模式和分析目标
- `ROI`：选中一路后在对应视频或同画布区域上操作
- `保存观察`：从检查面板或全局更多菜单进入

检查面板仍复用现有冻结帧、ROI、分析和导出逻辑，不重写播放核心。

## 8. MD3 视觉实现

### 8.1 视觉方向

采用“图片优先的媒体播放器 + MD3 组件语义”，不强行把播放器做成浅色企业后台。

保留图片中的关键视觉语言：

| 图片语言 | MD3 化实现 |
|---|---|
| 青绿色主强调 | 自定义 Material 3 `primary` / `primaryContainer` |
| 黑色媒体控制条 | `Surface` 使用深色 `surfaceContainerHighest`，不使用纯黑包围全页面 |
| 青色主播放按钮 | `FilledIconButton` 主状态层 |
| 黄色功能按钮 | `tertiaryContainer` / `tertiary`，用于检查、观察和标记 |
| 白色视频边框 | tile 的 `outlineVariant` 或选中态 `primary` 边界 |
| 顶部媒体工具台 | MD3 `TopAppBar` + `Surface` 工具组 |
| 圆形媒体图标 | MD3 IconButton 触控容器，视觉圆形，至少 48dp |

页面背景使用低对比的浅灰绿或深色媒体背景；不使用大面积营销式渐变，不在视频后面放装饰性卡片。

### 8.2 MD3 组件映射

| 功能 | 组件 |
|---|---|
| 项目入口 | `Scaffold`、`TopAppBar`、`ListItem`、`Card` |
| 播放器顶部 | `TopAppBar`、`Surface`、`IconButton`、`FilledIconButton` |
| 单路控件 | `Surface`、`IconButton`、`Slider`、`AssistChip` |
| 全局布局选择 | `SegmentedButton` |
| 功能菜单 | `DropdownMenu` |
| 控制面板 | `ModalBottomSheet` 或 `Dialog` |
| 错误路 | `Card`、`Icon`、`Text`、`FilledTonalButton` |
| 检查工具 | `FilterChip`、`Slider`、`Switch`、`Button` |
| 反馈 | 顶层 `SnackbarHost` |

自定义媒体 overlay 只负责视频内空间、自动隐藏和单路状态；按钮尺寸、颜色角色、文字和状态层全部复用 Material 3 主题。

## 9. 静态原型重做范围

现有 `md3-preview.html` 作废，不在其上局部修补。重新制作静态预览，默认进入项目库；点击会话进入播放器页面。

必须展示的静态状态：

| 状态 | 内容 |
|---|---|
| 项目库 | 新建、最近会话、打开会话、设置 |
| 播放器·分屏 | 4 路 2×2、每路内部控制条、顶部全局工具栏 |
| 播放器·分屏·手机 | 4 路纵向、内部控制条、无底部三导航 |
| 播放器·同画布 | 单一复合画布、默认整体控制、点击区域轻控 |
| 播放器·播放中 | 单路控制自动隐藏，只显示状态和必要操作 |
| 播放器·暂停 | 单路控制全部显示，贴合用户截图 |
| 播放器·失败路 | 错误语义、重试、其他路继续播放 |
| 全局控制 | 播放全部、同步、布局、检查、监听源、设置、更多 |
| 检查面板 | 当前帧、ROI、分析指标、保存观察 |
| 导入确认 | 角色、顺序、开始对比 |

静态状态参数：

`?page=projects`、`?page=player`、`?mode=split|canvas`、`?routes=2|3|4`、`?state=playing|paused`、`?selected=1|2|3|4`、`?preview=mobile|desktop`。

静态页面不接真实播放器，但视频区域使用与用户截图相同的媒体构图比例和错误路状态；重点验证控件是否在视频内、全局工具是否位于视频上方、项目入口是否没有错误的底部导航。

## 10. Android 实装边界

保留并继续使用：

`PlaybackCoordinator`、各路独立 ExoPlayer、逻辑时间轴、seek 对齐、漂移纠偏、降级集合、`CroppedPlayerHost`、会话 codec、帧提取、ROI、PSNR/SSIM 和 PNG 证据导出。

优先重构的 UI 边界：

| 阶段 | 内容 |
|---|---|
| 1 | 重做项目入口与 PlayerScreen 页面壳，移除播放器页底部导航 |
| 2 | 把单路控制抽为独立 `VideoControlOverlay`，绑定每路 Player 状态 |
| 3 | 把整体调度抽为 `GlobalPlayerToolbar`，放到视频组上方 |
| 4 | 分屏/同画布分别实现独立控制和选中轻控 |
| 5 | 将检查、分析、导入确认、设置接入播放器上下文 |
| 6 | 进行 2/3/4 路、横竖屏、播放/暂停/seek/失败路真机回归 |

## 11. 新验收标准

| 验收项 | 必须满足 |
|---|---|
| 进入项目 | 进入播放器主页面，不出现底部三导航 |
| 分屏 | 每个视频可独立播放/暂停/前进/后退/定位 |
| 全局工具 | 位于视频上方，能控制整体播放状态和功能调度 |
| 同画布 | 默认整体控制，选中区域后出现轻量单路控制 |
| 控件位置 | 分屏单路控制确实位于各自视频内部 |
| 播放态 | 控制层可自动隐藏，视频主体不被持续遮挡 |
| 暂停态 | 控件重新出现，时间和进度清楚可读 |
| 路失败 | 有错误语义和恢复路径，不以纯黑块代替 |
| MD3 | 使用 Material 3 组件和 token，不混入旧黑色导航体系 |
| 横竖屏 | 视频比例稳定，工具栏不挤压视频，不依赖底部导航完成主操作 |

## 12. 本轮纠偏覆盖

本节优先级高于前文的同名内容，针对最新截图反馈冻结具体范围。

### 12.1 Google MD3 视觉基线

上一版的青绿色整页背景、巨大黑色胶囊工具条和自绘装饰形状全部移除。播放器采用 Google Material 3 的层次关系：

`background -> surface -> surfaceContainerLow/High -> primary action`

页面根背景使用中性浅色 surface，顶栏使用 `TopAppBar` 的 surface，视频区使用独立 `Card`/`Surface`，只有视频内部控制层使用半透明深色 overlay。主色采用低饱和森林青绿，选中态使用 `primaryContainer`，危险/失败使用 `errorContainer`，标记和提示使用 `tertiaryContainer`。

明确禁止：整页渐变、装饰性大标题、所有功能都塞进黑色胶囊、同一层级混用不同圆角、用颜色单独表达播放器状态。

### 12.2 顶栏与顶部功能工具

顶栏拆成两层，避免一个超宽黑条承担所有功能：

```text
TopAppBar
├── 返回项目库
├── 会话名 + 4 路 + 当前参考路
├── READY / 解码状态
├── 设置
└── 更多

GlobalMediaToolbar（surfaceContainer，非纯黑）
├── 播放全部 / 暂停全部
├── 同步恢复
├── 静音 + 音量 Slider 弹层
├── 屏幕方向：竖屏 / 横屏 / 跟随设备
├── 屏幕亮度 Slider 弹层
├── 分屏 / 同画布 SegmentedButton
├── 检查当前帧
└── 功能控制面板
```

主动作只保留一个 `FilledIconButton`；其他使用 `IconButton`、`FilledTonalIconButton` 或带文字的 `Button`。每个图标必须有 tooltip/contentDescription，触控目标保持 48dp。

### 12.3 项目现有功能必须完整回到控制面板

控制面板不再只展示布局和音频，必须覆盖当前 `ControlDrawerPanel`、`FrameInspectionDialog` 和 `SettingsDialog` 已有能力：

| 分组 | 必须包含 |
|---|---|
| 同步 | 参考路、每路提前/延后/自定义偏移、A-B 起点、终点、清除、同步恢复 |
| 播放与显示 | 分屏/同画布、同步播放/闪烁、闪烁频率、时间/逐帧模式、步长、自定义步长、速度 |
| 画面覆盖 | 视频标识与参数、性能覆盖、缓冲统计、重置统计 |
| 音频 | 监听音频源、静音、音量、监听状态 |
| 检查与分析 | 暂停帧检查、分屏/闪烁/叠加/擦除/热力图、ROI、高级指标、当前帧分析 |
| 观察证据 | 观察标记、添加/定位/编辑/删除、保存观察、保存参考帧、保存差异帧 |

控制面板在手机使用 `ModalBottomSheet`，宽屏使用 MD3 drawer/side sheet。每个分组使用 `ListItem`、`SingleChoiceSegmentedButtonRow`、`FilterChip`、`Switch`、`Slider` 和 `Button`，不再用低对比自绘小方块替代标准组件。

### 12.4 设置必须保留项目能力并补充清晰层级

设置页至少包含：

`播放 -> 硬解优先/软解 -> 主题跟随系统/浅色/深色 -> 诊断 -> 崩溃报告导出 -> 版本信息`

设置页使用标准 `Dialog`/`BasicAlertDialog`，分组标题使用 `titleSmall`，选择使用 `SingleChoiceSegmentedButtonRow`，主操作使用 `FilledButton`，关闭使用顶栏 `IconButton`。屏幕亮度和屏幕方向属于播放器全局工具，不放进设置页，避免用户误以为它们是启动偏好。

### 12.5 新增的屏幕调节能力

用户已确认：

| 能力 | 语义 | 入口 |
|---|---|---|
| 静音/音量 | 当前监听源的整体音频 | 顶部音频 IconButton + Slider 弹层；控制面板同步显示 |
| 屏幕方向 | 竖屏、横屏、跟随设备 | 顶部方向 IconButton，状态菜单明确显示当前选项 |
| 屏幕亮度 | Android 设备屏幕亮度，不改变视频像素 | 顶部亮度 IconButton + Slider 弹层 |

亮度和方向静态页先做交互演示；Android 实装时分别接系统窗口亮度和 requested orientation，必须在真机确认权限、系统栏和返回行为。

### 12.6 静态预览必须新增的验收状态

新版 `md3-preview.html` 必须展示：

`音量弹层`、`静音状态`、`屏幕方向菜单`、`屏幕亮度弹层`、`完整控制面板`、`完整设置弹窗`、`检查/分析入口`、`播放中自动隐藏单路控件`、`暂停态单路控件`、`顶栏更多菜单`。

### 12.7 官方规范依据

本轮使用的 Google/Android 官方规范：

- Material 3 Top app bar：https://m3.material.io/components/app-bars/guidelines
- Material 3 Icon buttons：https://m3.material.io/components/icon-buttons/guidelines
- Material 3 Segmented button：https://m3.material.io/components/segmented-buttons/guidelines
- Material 3 Color roles：https://m3.material.io/styles/color/roles
- Material 3 Tone-based surfaces：https://m3.material.io/blog/tone-based-surface-color-m3
- Android adaptive navigation：https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation
- Compose ModalBottomSheet：https://developer.android.com/develop/ui/compose/components/bottom-sheets


## 13. 官方 Material 3 规范校正版 v5

本节覆盖前文冲突内容，优先级最高。依据用户指定的 Android 官方文档：

- https://developer.android.google.cn/develop/ui/compose/designsystems/material3?hl=zh-cn
- https://developer.android.google.cn/develop/ui/compose/components/app-bars?hl=zh-cn
- https://developer.android.google.cn/develop/ui/compose/components/icon-button?hl=zh-cn
- https://developer.android.google.cn/develop/ui/compose/components/segmented-button?hl=zh-cn
- https://developer.android.google.cn/develop/ui/compose/components/bottom-sheets?hl=zh-cn
- https://developer.android.google.cn/develop/ui/compose/layouts/adaptive/build-adaptive-navigation?hl=zh-cn

### 13.1 规范结论

Material 3 的实现基础是统一的：

```kotlin
MaterialTheme(
    colorScheme = colorScheme,
    typography = typography,
    shapes = shapes,
) {
    AppContent()
}
```

静态原型必须镜像这三个主题子系统，不能用多轮局部 CSS 覆盖模拟 M3。每个自定义媒体 overlay 只处理视频内空间和媒体状态，按钮视觉、状态色、触控尺寸、文字层级必须对应 M3 token。

### 13.2 设计读取

这是一个面向画质观察人员的手机媒体工具，不是 Material 组件画廊，也不是营销页面。

`视频内容优先 -> 简约低装饰 -> 高频动作可见 -> 低频功能渐进披露 -> M3 组件承担状态和可访问性`

设计参数：

`DESIGN_VARIANCE=4`、`MOTION_INTENSITY=2`、`VISUAL_DENSITY=7`

禁止：整页渐变、超大标题、伪 Hero、黑色胶囊包裹所有功能、连续嵌套卡片、8~10px 正文、Emoji/文字伪图标、重复设置入口。

### 13.3 页面与导航模型

顶级页面必须对应 Android 当前真实目的地：

```text
项目（PROJECTS）
对比（COMPARE）
检查（INSPECT）
```

手机使用 `NavigationBar`，横屏/中等窗口使用 `NavigationRail` 或 `NavigationSuiteScaffold`。不能把导航栏误解为“宽屏预览开关”；删除的是开发预览切换，不是产品导航。

页面职责：

| 页面 | 内容 | 顶层操作 |
|---|---|---|
| 项目 | 本地会话、新建、最近会话 | 设置、更多 |
| 对比 | 多路视频、整体调度、单路控制 | 返回、设置、更多 |
| 检查 | 冻结帧、ROI、PSNR/SSIM、标记、证据 | 返回、设置 |

导入确认使用 `ModalBottomSheet`；暂停帧像素检查作为检查页内部的 Dialog/Sheet；控制面板使用 `ModalBottomSheet`；设置使用 `Dialog` 或完整设置页。

### 13.4 TopAppBar 规则

使用小型 `TopAppBar`，而不是自绘品牌栏或大型标题头：

```text
navigationIcon: 返回/项目图标
 title: 当前页面或会话名称
 actions: 1~2 个最高频的关键操作
```

对比页 TopAppBar 只放：返回、会话名、设置、更多。不能再放“新建加号 + 设置 + 更多 + 全局工具 + 分屏切换”。项目页不显示返回按钮；检查页不显示新建或播放器专属菜单。

### 13.5 高频工具规则

对比页的高频全局工具使用标准 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`，不做一整块自绘工具卡：

```text
播放全部、同步恢复、监听音频、屏幕亮度、检查、控制
```

低频入口进入 `DropdownMenu` 或控制面板：

```text
屏幕方向、分屏/同画布、解码方式、速度、循环、性能覆盖、导出
```

音量和亮度使用 `Slider` 弹层；静音使用 `IconToggleButton`；所有图标按钮保留 contentDescription/tooltip，视觉尺寸可以紧凑但触控目标不能小于 48dp。

### 13.6 分段按钮规则

分屏/同画布、同步/闪烁、时间/逐帧、主题和解码方式等互斥选项使用 `SingleChoiceSegmentedButtonRow` + `SegmentedButton`。它只用于 2~5 个并排选项，不承担所有功能导航，不与普通 IconButton 混在同一视觉容器中。

### 13.7 视频 tile 与右上角资源替换

视频 tile 是页面的主体，不是普通 Card 列表。每路保持稳定 16:9，路与路之间使用小间距和轻边界；播放中自动隐藏单路控制，暂停/点击/拖动时显示。

右上角按钮的唯一语义是：

```text
更换该路视频资源
```

实现契约：

```text
点击视频 N 右上角文件夹 IconButton
-> 打开 Android ActivityResultContracts.OpenDocument
-> 接受 video/*
-> 保留当前角色和该路 offset
-> 替换该路 URI/metadata/thumbnail
-> 重新准备该路播放器
-> 不改变参考路和逻辑时间轴
```

静态原型必须使用文件夹 SVG 图标和 `<input type=file accept="video/*">` 作为行为镜像。`retry` 只用于 DEGRADED/ERROR 中央恢复按钮，不能与资源更换按钮共用语义。

### 13.8 横屏布局

横屏不是另一个产品模式，而是同一页面的自适应布局：

```text
NavigationRail | 2×2 视频网格 | 右侧/底部高频媒体动作
```

视频网格使用稳定 16:9；右侧工具栏不重复顶栏的低频设置；不使用黑色竖向胶囊承载所有动作。手机竖屏使用 `NavigationBar` 和单列视频，横屏使用 `NavigationRail`/`NavigationSuiteScaffold` 和 2×2 网格。

### 13.9 主题 token

Android `Theme.kt` 使用完整 `ColorScheme`、`Typography`、`Shapes`，支持系统深色主题；Android 12+ 可使用动态颜色并保留项目 fallback。静态稿颜色只映射这些角色：

| 用途 | M3 角色 |
|---|---|
| 页面底色 | `background` / `surface` |
| 普通容器 | `surfaceContainerLow`/`surfaceContainer` |
| 主动作 | `primary` + `onPrimary` |
| 选中态 | `primaryContainer` + `onPrimaryContainer` 或 `secondaryContainer` + `onSecondaryContainer` |
| 错误路 | `errorContainer` + `onErrorContainer` |
| 观察标记/ROI | `tertiaryContainer` + `onTertiaryContainer` |
| 普通文字 | `onSurface` / `onSurfaceVariant` |
| 分隔线 | `outlineVariant` |

禁止用纯黑页面背景、纯白文字配浅色容器、单独写 raw hex 作为组件行为色。

### 13.10 Typography 与 Shape

静态稿按 M3 角色映射，不再使用展示页字号：

```text
titleLarge  22/28：页面或 Dialog 标题
titleMedium 16/24：TopAppBar/分区标题
bodyLarge   16/24：主要正文
bodyMedium  14/20：常规说明
bodySmall   12/16：辅助信息
labelLarge  14/20：按钮文字
labelMedium 12/16：状态/选择标签
labelSmall  11/16：遥测和极少量辅助标签
```

统一 Shape 规则：

`small=8dp`、`medium=12dp`、`large=16dp`、`extraLarge=24dp`；按钮和 IconButton 使用组件默认形状或圆形，不允许页面级别混合 8、10、13、14、16、20、24 等无规则半径。

### 13.11 实施顺序

| 阶段 | 工作 | 结果 |
|---|---|---|
| 1 | 清理 `Theme.kt`，定义完整 M3 tokens | Android 与静态稿共享语义 |
| 2 | 重写 `Scaffold`/TopAppBar/NavigationBar/Rail 页面壳 | 项目、对比、检查成为真实页面 |
| 3 | 用标准 IconButton、SegmentedButton、Slider、Switch、Dialog、ModalBottomSheet 替换自绘组件 | 组件状态和触控规范一致 |
| 4 | 重做 PlayerScreen：视频主体优先，单路 overlay，右上角更换资源 | 播放器符合参考图的布局逻辑 |
| 5 | 恢复检查页完整功能 | 冻结帧、ROI、PSNR/SSIM、标记、导出可独立使用 |
| 6 | 同步静态原型，只保留 HTML 交互镜像 | 静态稿不再反向决定 Android 架构 |
| 7 | 编译、单测、手机/横屏截图、真机播放回归 | 完成前验收 |

### 13.12 验收门禁

必须同时满足：

```text
项目页、对比页、检查页都是页面级目的地
手机 NavigationBar / 横屏 NavigationRail 可用
TopAppBar 不超过一行主要操作
视频首屏为视觉主体
右上角文件夹按钮能替换指定路视频资源
retry 只用于错误恢复
单路控制在视频内部，播放中可自动隐藏
全局工具不重复设置/布局/方向入口
所有图标来自统一 SVG/Compose Icon 家族
无 Emoji/文字伪图标
无渐变、无整页黑色胶囊、无多层 CSS override
HTML、JavaScript、Android 编译和单测通过
```

本规划完成后，新会话从第 1 阶段开始，不继续在旧 `md3-clean.css` 上追加覆盖；先改 Android Compose 页面壳，再同步静态原型。

## 14. 截图布局校正版 v6（2026-08-25，最高优先级）

本节覆盖 §3、§6、§7、§9、§11、§13.3、§13.8、§13.11 中与播放器导航和空间结构冲突的内容。

### 14.1 核心原则

`用户截图决定播放器空间骨架 -> Google 官方 Material 3 决定组件、视觉、状态与可访问性`

禁止把截图理解成配色参考后继续沿用旧工作台布局；禁止在播放器页面增加 NavigationBar、NavigationRail、项目/对比/检查同级导航或独立 PlayerStatusBar。检查仍是页面级能力，但从播放器全局工具进入。

### 14.2 页面关系

```text
项目库
  -> 打开会话
独立播放器
  -> 全局工具“检查当前帧”
页面级检查
  -> 返回播放器
```

项目库和检查使用小型 TopAppBar；播放器竖屏使用小型 TopAppBar，横屏为沉浸媒体舞台并隐藏 TopAppBar。

### 14.3 播放器布局

```text
竖屏
TopAppBar：返回 / 四路播放器 / 设置 / 更多
GlobalToolbar：播放、同步、监听源、方向、静音、亮度、检查、控制
Video 1（16:9 + 内部 transport）
Video 2（16:9 + 内部 transport）
Video 3（16:9 + 内部 transport）
Video 4（16:9 + 内部 transport）
```

```text
横屏
Video 1 | Video 2 | GlobalToolbar
Video 3 | Video 4 | GlobalToolbar
```

横屏视频舞台使用 2×2 稳定网格，右侧工具垂直排列并可滚动；无侧栏、底栏、状态卡。竖屏 320dp 下若截图式单排容不下全部单路操作，保持后退/播放/前进/进度/监听的 48dp 触控目标，把全屏/更多浮到该 tile 右下，不得缩小到低于 Material 触控标准。

### 14.4 MD3 组件映射

| 截图语义 | Compose Material 3 |
|---|---|
| 顶部返回和标题 | `TopAppBar` |
| 全局主播放 | `FilledIconButton` |
| 同步恢复 | `FilledTonalIconButton` |
| 普通媒体动作 | `IconButton` / `IconToggleButton` |
| 检查当前帧 | `tertiaryContainer` 强调的 IconButton |
| 音量、亮度 | IconButton + `Slider` 弹层 |
| 屏幕方向、布局、速度 | `DropdownMenu` / `SingleChoiceSegmentedButtonRow` |
| 完整控制 | `ModalBottomSheet`（宽屏侧面板） |
| 设置 | `Dialog` |
| 单路控制 | 基于 M3 token 的自定义媒体 overlay，48dp 触控目标 |

TopAppBar 只承载返回、一个标题和设置/更多两个关键动作；不得塞入全局播放工具。颜色、排版、形状从 `MaterialTheme` 读取，媒体 overlay 的半透明色集中为媒体 token。

### 14.5 静态验收

新版 `md3-preview.html` 是唯一布局基准。Playwright 必须检查：播放器不存在 `.nav-bar/.nav-rail/.status-bar`；横屏 TopAppBar 隐藏；横屏 GlobalToolbar 为右侧纵向；320/390dp 无横向溢出；所有交互命中区 ≥48dp；播放中单路控制自动隐藏；暂停态 transport 在视频内部；换源按钮固定右上且只表示换源；控制面板、设置、导入、检查、错误和降级状态可用。
