# AGENTS.md

> 仓库内协作规格：**判据与禁令**（每条都挡着一类已踩过的坑），不写历史与理由。
> 结构：① 项目概述　② 项目结构　③ 开发约束　④ UI/交互规范　⑤ 构建与运行　⑥ 测试与验证　⑦ 外部依赖　⑧ 项目特有工作流　⑨ 已知限制　⑩ 目录级规则。
> 「为什么长成这样」、被否决的方案、真机报障症状在 `docs/design-log.md`；性能/内存调查过程在 `docs/perf-history.md`；单次方案记录在 `docs/plans/`（按需读，不进常驻预算）。
> 改完本文件跑 `tools/agents_doc_check.sh`。产品语义档案在 MindOS `🚀 项目/产品/VideoCompare/`（目录名仍是旧名，产品现叫 PanePlay）。

## 1. 项目概述

**项目用途**

Android 端**多路视频同框同步观察**工具「PanePlay」：把参考（REF）、超分、补帧（CMP）等多路视频放在同一逻辑时间轴并排播放，用真实播放表现做主观画质与运动伪影判断。**明确不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器分析、HTML/PDF 报告、自动异常判定。

**技术栈**

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3（BOM 版本见 `gradle/libs.versions.toml`，**跟随官方最新稳定版**；新 API 与实验 API 按收益评估后可用）；主题 token 规则见 §4「设计来源与视觉方向」 |
| 播放 | Media3 ExoPlayer，每路一个播放器；视频表面按内容分流：SDR → `TextureView`，非 SDR（HDR/DV）→ `SurfaceView` |
| 构建 | AGP 9.2.0 / Kotlin 2.4.20 / Gradle 9.4.1 / JDK 17 / compileSdk 37 / targetSdk 35 / minSdk 29 |

## 2. 项目结构

| 包 | 职责 |
|----|------|
| `playback/` | 同步核心：`PlaybackCoordinator`（逻辑时间轴）、`PlaybackPerformanceTracker`、`PlaybackTelemetry`、各 Policy |
| `analysis/` | 暂停帧检查：取帧与对齐（`FramePairExtractor`/`FrameAlignment`/`FrameResampler`）、差异图、热力图、seek 预览（`SeekPreviewExtractor`/`SeekPreviewCache`） |
| `feature/compare/` `feature/home/` | Compose 界面：对比工作区、首页导入 |
| `session/` | 会话持久化（URI/偏移/角色/速度/标记/每路音量与静音；`roi`/`alignmentMode` 为 legacy 位置槽），本地存储，不复制原始视频 |
| `media/` `selection/` `navigation/` `ui/` | 容器 MIME/元数据/缩略图、多选导入、导航、主题与共用 UI 原语 |
| `diagnostics/` `export/` `feedback/` | 崩溃报告、观察证据导出、UI 反馈 |

完整包清单见 `app/src/main/java/com/paneplay/`；测试在 `app/src/test`、`app/src/testDebug`。

## 3. 开发约束

> **明细已下沉** → 改以下模块前**必读**对应文件（未读 = 该约束不生效）。

| 文件 | 何时必读 | 含 |
|---|---|---|
| `docs/rules-playback.md` | 改 `playback/` `analysis/` `session/` `navigation/`、表面生命周期、任何 seek/同步行为 | 播放与同步 · 检查页与证据 · 数据与实现纪律 · 页面过渡与视频表面 · 缓冲与性能（现行值） |
| `docs/rules-player.md` | 改 `feature/player/` `MainActivityPlayer.kt`、播放页手势、PiP、后台播放 | 播放器与后台服务 · 空窗与控件显隐 · 沉浸/转向/表面 · 手势（竖滑·双击·长按·缩放） · 画中画与后台播放 · 进度回写 · 权限与导航 |
| `docs/rules-ui.md` | 改 `feature/` `ui/`、控制面板、设置页、手势 | 页面与布局结构 · 设计来源与视觉方向 · 尺寸、字体与颜色 · 组件复用与约束 · 交互行为 · 修改前后的验证要求 |
| `docs/rules-diagnostics.md` | 排查问题、取证据、改日志/崩溃报告/探针 | 运行日志与导出判据 · 崩溃三通道 · 写盘队列与堆归因 · 应用内探针 |

**常驻总则（不下沉）**：
- **缓冲参数＝统一 `10s/10s`，不分档**：`setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)`。禁止改回 `max=50s`，禁止按分辨率/长按态分档——`LoadControl` 在 Builder 时定型，分档判定恒 false。取值来由与崩溃读数见 `docs/perf-history.md`。
- **`buffer:end` 的 `lost` 是累计内插丢帧**（4K60 HDR 下漏若干帧属正常；判「这条路不行」看是否持续 BUFFERING + reseek 纠缠）。
- **异步操作必须核对请求代际**及 URI/目标/位置，防旧结果覆盖当前状态。
- **不上 NavHost**：底层页（项目库/工作区）必须常驻组合，PlayerView 表面才能全程不搬迁。
- **Focus 重构边界**：仅重组 Compose 页面层；同步核心、播放器、会话、标记与导出逻辑全部保留。

## 4. UI / 交互规范

> **明细已下沉** → `docs/rules-ui.md`（6 个子节：页面与布局结构 · 设计来源与视觉方向 · 尺寸字体与颜色 · 组件复用与约束 · 交互行为 · 修改前后的验证要求）。
> 总则：以 Android Compose 实现为准，静态 HTML 只做行为镜像，禁止用静态稿反向决定架构。

**常驻总则（不下沉）**：
- **视觉方向**：简约手机工具界面、真实视频优先、低装饰、单一强调色——完整方向与禁令清单见 `docs/rules-ui.md`「设计来源与视觉方向」（此处不重复，防两处漂移）。
- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题统一定义 `ColorScheme`、`Typography`、`Shapes`，一律经 `MaterialTheme(colorScheme, typography, shapes)` 读 token，不在业务组件散落 raw hex、临时字号和无规则圆角。
- **组件优先**：用稳定 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。禁止为已有 M3 组件再造低配仿制品。
- **验收门禁**：UI 结构变更的必过项（编译 / JVM 单测 / 320·390dp 与横屏出图 / 文本·控件溢出检查 / **125%·150%·200% 字阶模拟**，以及必须真机确认的清单）见 `docs/rules-ui.md`「修改前后的验证要求」。

## 5. 构建与运行

### 命令

```bash
# 日常真机开发 / 性能验证（默认）：非 debuggable（AOT + baseline profile）+ 不混淆（`hot` 行与栈可用）
./gradlew assemblePerf -PtargetAbi=arm64-v8a
# 仅确需 debuggable 时（JDWP / adb run-as）；性能读数失真，不得据此判卡顿
./gradlew assembleQuick -PtargetAbi=arm64-v8a
# 交付分发（R8 后类名被重命名，追不了栈）
./gradlew assembleRelease -PtargetAbi=arm64-v8a
# 单元测试（一律用它；旧的 testQuickUnitTest 已删除）
./gradlew testDebugUnitTest   # 全量＝不带 --tests 的完整运行
# Kotlin 格式（ktlint 1.5.0；下载：https://github.com/pinterest/ktlint/releases/tag/1.5.0 的 `ktlint`
# 单文件，放 PATH 即可。规则取舍见仓库根 .editorconfig 与 docs/rules-build.md）
ktlint "app/src/**/*.kt" "*.gradle.kts"
# 重组可跳过性报告（无需真机）→ app/build/compose_compiler/，看 app_quick-composables.txt
./gradlew compileQuickKotlin --rerun-tasks
# 离线出图（无需真机）→ app/build/roborazzi/；必须 debug 变体（ui-test-manifest 的 ComponentActivity）
./gradlew testDebugUnitTest --tests "*PreviewRenderTest*" -Proborazzi.test.record=true
```

产物在 `app/build/outputs/apk/{perf,quick,release}/`，文件名 `app-arm64-v8a-<变体>.apk`。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则全部 ABI + 通用包，仅用于最终分发。

> **明细已下沉** → `docs/rules-build.md`（构建变体表与四条判据 · 签名与密钥 · 环境与前置约束：SDK、内存与并发、真机交付回路）。**构建、出包、真机交付前必读**。

## 6. 测试与验证

**测试分层纪律**：出图（给人看）与门（给机器判）分开，不得混写。

- **出图**：`PreviewRenderTest`（无断言的统一入口，切场景状态出多张；**每个测试只能调一次 `setContent`**），不进常规轮。
- **门**：必须能失败，判据要能区分两态——量真实像素的几何约束走 `VideoBadgeLayoutTest`（`leftEdgesAlign` 锁两条左边缘 <1dp、`stripGapStaysTight` 锁 2~6dp 间隙），行/位判定走 `DetachedBadgeRowTest`（改回旧形态实测 73px 红）；「纵向范围相交」分不出「同一行」与「上下两行」，必须用纵向**中心距**。提示**时长**归 `GestureFlashLifetimeTest`（手势中常显、抬手后延时收、一次性提示三个时刻）。
- **手势类改动必须补端到端门**：源码字符串扫描只能证明「参数传了」，证不了「手势真的会调到它」。`GestureBrightnessE2ETest` 用真实 `VideoPane` + 左半屏竖滑断言回调被调用，并带**右半屏音量对照组**（区分装置坏了与分支坏了）。装置坑两条：假 `Player` 要让 `getApplicationLooper()` 返回主 Looper（否则 `PlayerView.setPlayer` 抛 IllegalArgumentException）；测试根 Box 必须限成视频 pane 的真实高度（16:9），用全屏高度时 `0.8*height` 落到 pane 外、手势收不到事件。
- 不新增「只出图、零断言」的 `@Test`；不要把能机器判的约束只写在注释里，也不要用源码扫描替代编译器能强制的（漏传必传参数 → 编译失败）。
- **同类缺陷的处置要落成门，但按三档定强度**：A 档（同一坑已复发过，或涉时序/代际/两处必须同步）→ 必须落行为门；B 档（布局数值、可点区域、常量范围）→ 落像素或常量断言，别写源码扫描；C 档（一次性文案、颜色微调、只有真机能验的帧率与解码器）→ 写明只能人工核的判据即可，不必落门。既不落门又不写理由 → 不得当作已处理。既有 52 枚源码扫描门的分档与改造清单见 `docs/plans/2026-12-01-test-gate-inventory.md`。
- 源码字符串扫描门只留编译器管不到的：接线是否传参（`BrightnessWiringTest`/`GestureSettingsWiringTest`）、同一判定是否只有一份实现（`VideoOverlayPolicyResolveTest`）、透传参数有没有被加回默认值（`GesturePlumbingTest`——参数无默认值时漏传必然编译失败，门只为消灭「有默认值 → 静默拿默认值」那一态）。
- **反向验证必须确认测试真的跑了**：看 `app/build/test-results/.../TEST-*.xml` 里的 `<failure message=…>` 是否为自己那条断言，`BUILD FAILED` 也可能是编译错。**别用 `git checkout <file>` 还原实验用的临时改动**（会丢掉该文件正在做的真实改动），用 `cp` 备份/还原。
- **无真机时的离线视觉通道**：Roborazzi（Robolectric NATIVE 图形）能把 Compose 组件真渲染成 png（`app/src/testDebug/.../ControlPanelLayoutTest.kt`，含 390dp/320dp 两档）；非 Compose 依赖要用 `Proxy` 造一个假 `Player`（只读 id/角色/元数据）挡掉。改面板结构/字号/间距后先在这里出图比，不必装包。

**测试框架**：JUnit 4 + Robolectric（NATIVE 图形，可断言真实像素）+ Roborazzi（离线出图）+ `androidx.compose.ui:ui-test-junit4`（Compose 测试规则）。**测试位置**：`app/src/test`（JVM 单测 + Robolectric 行为门）、`app/src/testDebug`（Roborazzi 出图，必须 debug 变体）。运行命令见 §5「命令」。**验收门禁 / 控件清单核对**见 §4 末两条。

## 7. 外部依赖

- **版本唯一真源**：`gradle/libs.versions.toml`；改依赖先改它，不在 `build.gradle.kts` 写死版本。技术栈版本号见 §1 表格，本节点名坐标与约束。
- **Compose Material 3**：版本见 §1 表格与 `gradle/libs.versions.toml`，不重复。
- **Media3**（`media3-exoplayer` / `media3-ui` / `media3-session` / `media3-inspector-frame`）：软硬解机制与 `DecoderMode` 见 `docs/rules-playback.md`「解码方式三档」。
- **测试依赖**：JUnit + Robolectric + Roborazzi + `androidx.compose.ui:ui-test-junit4`（详见 §6）。
- **权限与服务**：manifest 有 8 个 `<uses-permission>` 元素＝7 条真权限（`READ_MEDIA_VIDEO`、`READ_MEDIA_VISUAL_USER_SELECTED`、`READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`MANAGE_EXTERNAL_STORAGE`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`），另把 `ACCESS_NETWORK_STATE` 以 `tools:node="remove"` 显式移除；`WAKE_LOCK` **不由本文件声明、而是 media3-session 合并带入**（后台播放 `setWakeMode(C.WAKE_MODE_LOCAL)` 需要它，刻意保留）—— 故 APK 的合并清单为 9 条 = 这 7 条 + media3-session 的 `WAKE_LOCK` + androidx 自动生成的 `com.paneplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（自授权、无新增能力，源码里 0 处声明）；服务两个 —— `PlaybackService`（`foregroundServiceType="mediaPlayback"`、`exported=false`）与 `ThumbnailService`（`process=":thumb"`）。**无 INTERNET 权限**：不联网、不上传、无分析后端（见 §1「明确不做」）仍成立。
- **文档来源**：Android 官方 Compose Material 3 文档为基线；产品语义档案在 MindOS `🚀 项目/产品/VideoCompare/`。

## 8. 项目特有工作流

### 诊断与取证流程

> **明细已下沉** → `docs/rules-diagnostics.md`（运行日志与导出判据 · 崩溃三通道 · 写盘队列与堆归因 · 应用内探针）；**排查问题、取证据、改日志/崩溃报告/探针前必读**。

### 变更与交付流程

- **改代码顺序**：先跑单测/源码门（快）→ 再用运行日志取证 → 最后才请用户装包；VPS 无 adb，一次往返成本高（见 `docs/rules-build.md`「环境与前置约束」末条）。
- **交付**：交付轮 `--rerun-tasks` 全量重建并核对产物真含新代码，交付物 = APK 路径由用户手动安装（见 `docs/rules-build.md`「构建变体」）。
- **改数据/存档格式**：会话 codec **追加式演进、不删位置槽**（见 `docs/rules-playback.md`「数据与实现纪律」）；设置持久化键改名会让老存档回落默认（如 `ComparisonDisplayMode` 按 `name` 存）。
- **改规则文件**：见下条「文档维护流程」。

### 文档维护流程

- 除 `README.md`（可留 emoji 做视觉锚点）外，仓库内文档与代码注释一律不用 emoji，`✅`/`⚠` 这类状态标记改写文字。**引用外部路径里的 emoji 不算**（如 MindOS 目录名）。
- 只写「判据 + 动作」：条件句、禁令、值、入口名。**理由、演化史、真机报障症状写进 `docs/design-log.md`**；性能读数与调查过程写进 `docs/perf-history.md`。读代码或跑命令即知的事实不进常驻。
- 一条一主题，短句优先；禁止有序/无序列表堆叠成段，并列信息上表格。同一事实只在一处写（正文与表格不要各写一遍）。
- 新增禁令前先 grep 全文查重与冲突（含 `docs/rules-*.md`）：已有条款能覆盖的就地补全，不另起新条。
- **下沉文件与根索引同步**：改约束只改一处；把某条从根移入下沉文件（或反向）时，同步更新 §3/§4 索引表的「触发条件/覆盖内容」列。
- **体积上限**：≤ **150 行**注意力预算（经验值，超了 agent 注意力会稀释）。超限时**先查有没有史书混进来，禁止为凑体积删约束**；若内容都是真判据，则下沉到 `docs/rules-*.md`（见 §10）。
- 改完跑 `tools/agents_doc_check.sh`。它只覆盖**能机器判**的部分：本文点名的测试类/标识符是否还存在、常量表（缓冲、阈值、尺寸）是否与代码一致、少量已删符号有没有被当现役引用。**它查不出**「正向引用的功能是否还在」（如「面板里有 X 行」而 X 已被删）、时序叙述、被删机制——这几类要人工核（`grep -rn` 功能名、`git log -S"<符号>"` 看它何时消失）。

## 9. 已知限制

- **明细已下沉** → `docs/rules-playback.md`「已知限制（容器与缩略图）」（杜比视界缩略图抓帧、PMT 无 `0xB0` 的读取限制）。
- **暂缓项（再上条件）**：FrameMetrics（UI Janky）——条件是真机多路播放掉帧但解码 fps 正常。

## 10. 目录级规则

根目录 `AGENTS.md` 是**唯一常驻**文件；子目录**不新建** `AGENTS.md`（本项目统一走本文件 + §3/§4 索引 + 按需读的下沉明细）。
`docs/rules-playback.md`、`docs/rules-ui.md`、`docs/rules-player.md`、`docs/rules-diagnostics.md`、`docs/rules-build.md` 是**下沉明细**（按需读、不进常驻预算），由本文件 §3/§4 的索引表点名；新增下沉文件必须在索引表登记，并把 `tools/agents_doc_check.sh` 的 `DOCS` 数组同步（否则拆出去的一半无人校验）。
不为「更细一点」而拆分——同一事实只在一处写（见 §8）。
