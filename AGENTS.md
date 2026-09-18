# AGENTS.md

> 仓库内协作规格：**判据与禁令**（每条都挡着一类已踩过的坑），不写历史与理由。
> 结构：① 项目概述　② 项目结构　③ 开发约束　④ UI/交互规范　⑤ 构建与运行　⑥ 测试与验证　⑦ 外部依赖　⑧ 项目特有工作流　⑨ 已知限制　⑩ 目录级规则。
> 「为什么长成这样」、被否决的方案、真机报障症状在 `docs/design-log.md`；性能/内存调查过程在 `docs/perf-history.md`。
> 改完本文件跑 `tools/agents_doc_check.sh`。产品语义档案在 MindOS `🚀 项目/产品/VideoCompare/`。

## 1. 项目概述

**项目用途**

Android 端**多路视频同框同步观察**工具「观澜」：把参考（REF）、超分、补帧（CMP）等多路视频放在同一逻辑时间轴并排播放，用真实播放表现做主观画质与运动伪影判断。**明确不做**：整段 PSNR/SSIM、质量曲线、VMAF、网络视频、服务器分析、HTML/PDF 报告、自动异常判定。

**技术栈**

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3（BOM `2024.12.01`，只用该版本稳定 API，🚫 不碰最新 M3 Expressive 实验 API）；主题 token 规则见 §4「设计来源与视觉方向」 |
| 播放 | Media3 ExoPlayer，每路一个播放器；视频表面按内容分流：SDR → `TextureView`，非 SDR（HDR/DV）→ `SurfaceView` |
| 构建 | AGP 8.9.3 / Kotlin 2.0.21 / Gradle 8.11.1 / JDK 17 / compileSdk 36 / targetSdk 35 / minSdk 29 |

- **主要模块**：包职责表见 §2。
- **运行/构建环境**：本机约束（SDK 路径、内存、Gradle 限制）与命令见 §5；外部依赖与版本真源见 §7。

## 2. 项目结构

| 包 | 职责 |
|----|------|
| `playback/` | 同步核心：`PlaybackCoordinator`（逻辑时间轴）、`PlaybackPerformanceTracker`、`PlaybackTelemetry`、各 Policy |
| `analysis/` | 暂停帧检查：PSNR/SSIM、差异图、热力图、ROI、seek 预览（`SeekPreviewExtractor`/`SeekPreviewCache`） |
| `feature/compare/` `feature/home/` | Compose 界面：对比工作区、首页导入 |
| `session/` | 会话持久化（URI/偏移/角色/速度/ROI/标记/每路音量与静音），本地存储，不复制原始视频 |
| `media/` `selection/` `navigation/` `ui/theme/` | 容器 MIME/元数据/缩略图、多选导入、导航、主题 |
| `diagnostics/` `export/` `feedback/` | 崩溃报告、观察证据导出、UI 反馈 |

完整包清单见 `app/src/main/java/com/example/videocompare/`；测试在 `app/src/test`、`app/src/testDebug`。

## 3. 开发约束

> **明细已下沉** → 改以下模块前**必读**对应文件（🚫 未读 = 该约束不生效）。

| 文件 | 何时必读 | 含 |
|---|---|---|
| `docs/rules-playback.md` | 改 `playback/` `analysis/` `session/` `navigation/`、表面生命周期、任何 seek/同步行为 | 播放与同步 · 检查页与证据 · 数据与实现纪律 · 页面过渡与视频表面 · 缓冲与性能（现行值） |
| `docs/rules-ui.md` | 改 `feature/` `ui/theme/`、控制面板、设置页、手势 | 页面与布局结构 · 设计来源与视觉方向 · 尺寸、字体与颜色 · 组件复用与约束 · 交互行为 · 修改前后的验证要求 |

**常驻总则（不下沉）**：
- **缓冲参数＝统一 `10s/10s`，不分档**（`setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)`）。🚫 改回 `max=50s`，🚫 按分辨率/长按态分档（`LoadControl` 在 Builder 时定型，分档判定恒 false；4x 配 max=50s 会朝 40s 播放量加载 → OOM）。
- **`buffer:end` 的 `lost` 是累计内插丢帧**（4K60 HDR 下漏若干帧属正常；判「这条路不行」看是否持续 BUFFERING + reseek 纠缠）。
- **异步操作必须核对请求代际**及 URI/目标/位置，防旧结果覆盖当前状态。
- **🚫 不上 NavHost**：底层页（项目库/工作区）必须常驻组合，PlayerView 表面才能全程不搬迁。
- **Focus 重构边界**：仅重组 Compose 页面层；同步核心、播放器、会话、标记、ROI、分析与导出逻辑全部保留。

## 4. UI / 交互规范

> **明细已下沉** → `docs/rules-ui.md`（6 个子节：页面与布局结构 · 设计来源与视觉方向 · 尺寸字体与颜色 · 组件复用与约束 · 交互行为 · 修改前后的验证要求）。
> 总则：以 Android Compose 实现为准，静态 HTML 只做行为镜像，🚫 禁止用静态稿反向决定架构。

**常驻总则（不下沉）**：
- **视觉方向**：简约手机工具界面，真实视频优先、低装饰、少容器、少阴影、单一强调色。🚫 整页渐变、营销式 Hero、连续嵌套卡片、巨大黑色胶囊、Emoji/文字伪图标、仅凭颜色表达状态。
- **官方基线**：遵循 Android 官方 Compose Material 3 文档；主题统一定义 `ColorScheme`、`Typography`、`Shapes`，一律经 `MaterialTheme(colorScheme, typography, shapes)` 读 token，🚫 不在业务组件散落 raw hex、临时字号和无规则圆角。
- **组件优先**：用稳定 M3 `IconButton`/`FilledIconButton`/`FilledTonalIconButton`、`Slider`、`Switch`、`DropdownMenu`、`Dialog`、`ModalBottomSheet`、`SnackbarHost`。🚫 为已有 M3 组件再造低配仿制品。
- **验收门禁**：UI 结构变更至少完成编译、JVM 单测、320/390dp 与横屏截图、文本/控件溢出检查；**必须含 125%/150%/200% 字体缩放模拟**。播放连续性、多路渲染、控制层自动隐藏、资源替换、ROI、主题、屏幕方向必须真机确认。

## 5. 构建与运行

### 命令

```bash
# 日常真机开发 / 性能验证（默认）：非 debuggable（AOT + baseline profile）+ 不混淆（`hot` 行与栈可用）
./gradlew assemblePerf -PtargetAbi=arm64-v8a
# 仅确需 debuggable 时（JDWP / adb run-as）；性能读数失真，不得据此判卡顿
./gradlew assembleQuick -PtargetAbi=arm64-v8a
# 交付分发（R8 后类名被重命名，追不了栈）
./gradlew assembleRelease -PtargetAbi=arm64-v8a
# 单元测试（一律用它；testQuickUnitTest 已废弃——前者是严格超集且耗时几乎相同）
./gradlew testDebugUnitTest
# 重组可跳过性报告（无需真机）→ app/build/compose_compiler/，看 app_quick-composables.txt
./gradlew compileQuickKotlin --rerun-tasks
# 离线出图（无需真机）→ app/build/roborazzi/；⚠ 必须 debug 变体（ui-test-manifest 的 ComponentActivity）
./gradlew testDebugUnitTest --tests "*PreviewRenderTest*" -Proborazzi.test.record=true
```

产物在 `app/build/outputs/apk/{perf,quick,release}/`，文件名 `app-arm64-v8a-<变体>.apk`。`targetAbi` 可换 `armeabi-v7a`/`x86`/`x86_64`；不传则全部 ABI + 通用包，仅用于最终分发。

### 构建变体

| 变体 | debuggable | baseline.prof | R8 | 全量 | 增量 | 用途 |
|---|---|---|---|---|---|---|
| `perf` | **false** | 有 | 关 | 2m41s | 70s | **日常开发 + 性能验证 + 追栈** |
| `quick` | **true** | 无 | 关 | 2m40s | 31s | 仅需 debuggable 时 |
| `release` | false | 有 | 开 | 6m05s | 更久 | 分发 |

- ⚠ **性能类结论一律以 `perf`/`release` 包为准**：`quick` 是 debuggable 构建，用它读 `frame ui=` 判卡顿会得到失真结论（曾据此追了多轮）。
- **不要用 APK MD5 判新旧**：同一源码连跑两次 `--rerun-tasks`，APK MD5 变而内部 dex 逐字节一致（差异只来自打包时间戳与签名块）。非混淆包解 dex 后 `grep -la "<本轮新类或方法名>" classes*.dex`；`release` 查 `app/build/outputs/mapping/release/mapping.txt`。设置→关于→版本也会带变体（如 `0.1.0 · perf`）。
- **交付轮**必须 `--rerun-tasks` 全量重建，再按上一条验证产物真含新代码（增量缓存可能跳过重编译产出旧包）。**中间轮次出包用增量即可**（只为自检/取证，不交用户），只有「要给用户装的那一轮」才全量——实测本会话 18 次 gradle 调用累计 20.7 分钟，其中 46% 花在每轮都全量重建上，而项目规则要求的只是交付轮。
- **验证按交付节点集中执行**（全局 §6）：改源码门时只跑该门（`--tests "*Wiring*"` 实测 3s），全量单测（实测 106s，其中 14 个 Robolectric 类占 112s）与多档出图只在收尾轮做；反向实验**合并成一次调用**（多道门用多个 `--tests` 一并跑），🚫 一道门一次 gradle。

### 环境与前置约束

- **无 Lint / 格式检查命令**：本仓未接 ktlint/detekt/spotless，唯一自动检查是 `tools/agents_doc_check.sh`（文档-代码一致性）。
- 项目路径 `/root/项目/video-compare`；SDK 在 `/opt/android-sdk`（platform-36 + build-tools 35.0.0 + platform-tools）。**每个新 shell 先 `source /etc/profile.d/android-env.sh`**——不 source 时 Gradle 报「SDK location not found」（本机没有 `local.properties`）。
- **内存与构建**：本机 `nproc = 2`（Gradle 默认也是 2 workers，命令里不必再写 `--max-workers=2`）；内存 1.9G + 4GB swap，`gradle.properties` 限 Gradle daemon `-Xmx1024m`、Kotlin daemon `-Xmx768m`。**不要把两个 Gradle 命令并发跑**（daemon 叠加会 OOM）。判断够不够看 `available` 与 `SwapFree`、不看 `MemFree`；只剩两三百兆时先 `./gradlew --stop && pkill -f KotlinCompileDaemon`（⚠ 会连带杀掉其他会话在用的 daemon，只在确实需要时做）。
- **一次 Gradle 调用只跑一个 `--rerun-tasks` 任务**：两个一起会在 `compilePerfKotlin` 抛 `OutOfMemoryError: Java heap space`，报错形态是「Compilation error. See log for more details」，需 `2>&1 | grep -E "^e: "` 才看得到真实原因。**输出先重定向到文件再反复 grep，不要为读报错重跑构建**。
- 涉及真机验证的改动，VPS 上没有 adb/设备，只有用户手动安装 APK 这一条回路——每一轮未经验证的断言都要花掉一次完整往返，所以先跑单测/源码门、再用运行日志取证，最后才请用户装包。

## 6. 测试与验证

**测试分层纪律**：出图（给人看）与门（给机器判）分开，不得混写。

- **出图**：`PreviewRenderTest`（无断言的统一入口，切场景状态出多张；**每个测试只能调一次 `setContent`**），不进常规轮。
- **门**：必须能失败，判据要能区分两态——量真实像素的几何约束走 `VideoBadgeLayoutTest`（`leftEdgesAlign` 锁两条左边缘 <1dp、`stripGapStaysTight` 锁 2~6dp 间隙），行/位判定走 `DetachedBadgeRowTest`（改回旧形态实测 73px 红）；「纵向范围相交」分不出「同一行」与「上下两行」，必须用纵向**中心距**。提示**时长**归 `GestureFlashLifetimeTest`（手势中常显、抬手后延时收、一次性提示三个时刻）。
- **手势类改动必须补端到端门**：源码字符串扫描只能证明「参数传了」，证不了「手势真的会调到它」。`GestureBrightnessE2ETest` 用真实 `VideoPane` + 左半屏竖滑断言回调被调用，并带**右半屏音量对照组**（区分装置坏了与分支坏了）。装置坑两条：假 `Player` 要让 `getApplicationLooper()` 返回主 Looper（否则 `PlayerView.setPlayer` 抛 IllegalArgumentException）；测试根 Box 必须限成视频 pane 的真实高度（16:9），用全屏高度时 `0.8*height` 落到 pane 外、手势收不到事件。
- 🚫 不新增「只出图、零断言」的 `@Test`；不要把能机器判的约束只写在注释里，也不要用源码扫描替代编译器能强制的（漏传必传参数 → 编译失败）。
- 源码字符串扫描门只留编译器管不到的：接线是否传参（`BrightnessWiringTest`/`GestureSettingsWiringTest`）、同一判定是否只有一份实现（`VideoOverlayPolicyResolveTest`）、透传参数有没有被加回默认值（`GesturePlumbingTest`——参数无默认值时漏传必然编译失败，门只为消灭「有默认值 → 静默拿默认值」那一态）。
- ⚠ **反向验证必须确认测试真的跑了**：看 `app/build/test-results/.../TEST-*.xml` 里的 `<failure message=…>` 是否为自己那条断言，`BUILD FAILED` 也可能是编译错。**别用 `git checkout <file>` 还原实验用的临时改动**（会丢掉该文件正在做的真实改动），用 `cp` 备份/还原。
- **无真机时的离线视觉通道**：Roborazzi（Robolectric NATIVE 图形）能把 Compose 组件真渲染成 png（`app/src/testDebug/.../ControlPanelLayoutTest.kt`，含 390dp/320dp 两档）；非 Compose 依赖要用 `Proxy` 造一个假 `Player`（只读 id/角色/元数据）挡掉。改面板结构/字号/间距后先在这里出图比，不必装包。

**测试框架**：JUnit 4 + Robolectric（NATIVE 图形，可断言真实像素）+ Roborazzi（离线出图）+ `androidx.compose.ui:ui-test-junit4`（Compose 测试规则）。**测试位置**：`app/src/test`（JVM 单测 + Robolectric 出图门）、`app/src/testDebug`（Roborazzi 出图，必须 debug 变体）。运行命令见 §5「命令」。**验收门禁 / 控件清单核对**见 §4 末两条。

## 7. 外部依赖

- **版本唯一真源**：`gradle/libs.versions.toml`；改依赖先改它，不在 `build.gradle.kts` 写死版本。技术栈版本号见 §1 表格，本节点名坐标与约束。
- **Compose Material 3**：版本与「只用稳定 API」禁令见 §1 表格，不重复。
- **Media3**（`media3-exoplayer` / `media3-ui`）：软硬解机制与 `DecoderMode` 见 §3「播放与同步 → 解码方式」。
- **测试依赖**：JUnit + Robolectric + Roborazzi + `androidx.compose.ui:ui-test-junit4`（详见 §6）。
- **无第三方服务**：manifest 零 `uses-permission`、无 INTERNET 权限（不联网、不上传、无分析后端，见 §1「明确不做」）。
- **文档来源**：Android 官方 Compose Material 3 文档为基线；产品语义档案在 MindOS `🚀 项目/产品/VideoCompare/`。

## 8. 项目特有工作流

### 诊断与取证流程

**运行日志 = 应用内手动开关（设置→诊断），与构建类型无关，纯手机可导出（不需 adb）**，每次启动清空一次。基标：`RuntimeLog`（内存环形缓冲 CAP=2000 + 异步落盘 `filesDir/runtime.log`，写盘队列是 `ArrayBlockingQueue(256)` + **计数式拒收**（原 `DiscardPolicy` 静默丢行，导出的是「看似完整实际漏行」的日志）；`droppedCount()` 计入队列拒收与 CAP 淘汰，导出头必打）。实测约 3.1 行/秒 → 只覆盖最近 **10.7 分钟**，更早的被冲掉，导出要趁早。**导出按钮的判据是 `RuntimeLog.hasContent()`（有没有内容），🚫 不是开关状态**：关开关不删内容（只有导出成功后的 `clear()` 才删），拿开关当判据会出现「数据在、按钮却灰着」而导不出来（`RuntimeLogTest` + `SettingsDialogLayoutTest` 各守一面）。诊断页行内只有「开关 + 日志按钮」，**不放任何状态文字/容量条/「无记录」**（按钮亮灰已表达）；日志的查看/复制/导出三个入口合并在「日志」弹窗里。**日志开关一拨开就生效**，用 `SnackbarHost` 轻提示（就四个字「开始记录」，🚫 不附说明词）（🚫 弹窗打断、🚫 做成确认弹窗——那样开关拨到位却没在记；⚠ `SnackbarHostState` 必须 `remember`，否则每次重组换实例、提示永不显示）。**只有崩溃报告导出要二次确认**，弹窗标题「崩溃报告」、内容**就是本次落盘路径**（`crashReportTargetPath`，🚫 不写提示词）；日志导出不要确认。**系统级退出记录（`getHistoricalProcessExitReasons`）读的是系统记录、不随应用数据清除**——🚫 把它当「本次可导出的崩溃报告」：导出只清 SharedPreferences 会让同一条旧记录每次启动复活（用户报的 bug）；用已导出时间戳过滤（`CrashReporterTest` 两态门：导出过的不复活、导出后新崩的仍要报）。

**导出成功后 `RuntimeLog.clear()` + `crashReporter.clear()` 并置 `crashReportAvailable=false`**——不自动清就会「同一份旧报告跟着每一份导出反复出现」，把「这次有没有崩」淹没。**判断有无新崩溃一律看报告里的 `timestamp=` 是否晚于安装时间**。设置页副文本须反映真实有无。

标记命名：`player:`(playbackState)、`players:rebuildAll`、`buffer:start/end`(附 `spinner`/`seekAligned`/`dec=`/`lost`)、`bitrate:`、`coord:`(drift/reseek)、`hb pos=…|rN:state硬软fps(src:帧率)`(2.5s 心跳，画解码墙时间线)、`frame ui=…fps disp=…Hz slow=` + `frame-gap`、`java heap=…/… gc=`(每 2.5s)、`mem`/`logQ=`(每 10s，`Debug.getMemoryInfo` 自己占主线程 33~50%，故降频)、`recomp`、`display:`、`hot`(主线程栈采样)、`pv:`(表面重绑/归还)、`flip:`(页面过渡逐帧)、`crop:`、`hold`/`hold-end`、`resume:seekTo`、`reload:seekTo`、`activity:configChange`、`degraded src=…`。

**崩溃三条通道**：Java 崩溃走 `setDefaultUncaughtExceptionHandler` 写 `last_report`；native abort / 低内存被杀 / ANR **不走该 handler**，只能靠 `getHistoricalProcessExitReasons(pkg, 0, 5)`（**pid 必须传 0**——传 `Process.myPid()` 只查当前活着这个 pid 的旧记录，被 SIGKILL 的那次 pid 不同永远查不到）。`exportableReport()` 无栈时回落系统级退出摘要，`hasExportableReport()` 决定导出按钮可用性；崩溃报告本身带上 `state=` 现场读数（`CrashReporter.stateProvider`）——两次崩溃的栈落在毫无关系的地方，只看栈无法归因。

**写盘队列与堆归因**：`RuntimeLog` 用 `ThreadPoolExecutor` + `ArrayBlockingQueue(256)` + `DiscardPolicy`（🚫 不用无界队列——每行日志新建 `FileOutputStream` 开关一次文件，低内存设备上写盘跟不上就无限积压，积压项是待写闭包），`clear()` 顺带清空队列。**开日志与不开日志的堆走势必须分开比较**。拿到「无栈崩溃」（`Failed to allocate a N byte allocation ... <1% of heap free after GC`）时指向的是**存活对象占满堆**，不是某处申请大块、更不是缓冲配置——此时不要沿「缓冲吃内存」续猜，直接上归因读数 `memoryAttributionLine()`（`Debug.getMemoryInfo` 分类统计 + 预览帧与缩略图实际占用；它在主线程自己占 33~50%，故降频）与零成本的每拍 `java heap=…/… gc=` 行（`Runtime` 字段 + `Debug.getRuntimeStat`），用 GC 计数区分「持续攀爬＝泄漏」与「尖峰后回落＝突发分配」。

**无电脑时的采集面 = 运行日志 + 自建应用内探针**（READ_LOGS 普通应用拿不到）。现有探针：`FrameJankSampler`（帧耗时分布/刷新率/慢帧归属）、`MainThreadSampler`（主线程栈采样热点）、`RecompositionProbe`（重组计数与布局耗时）——均已核实为有界，不是泄漏源。**性能/卡顿类问题优先用探针取直接读数，别只用加日志行堆轮次**；一个假设被自己的数据否证时，立刻换能直接读数的观测手段，不要再用同一仪表续试下一个假设。

### 变更与交付流程

- **改代码顺序**：先跑单测/源码门（快）→ 再用运行日志取证 → 最后才请用户装包；VPS 无 adb，一次往返成本高（见 §5「环境与前置约束」末条）。
- **交付**：交付轮 `--rerun-tasks` 全量重建并核对产物真含新代码，交付物 = APK 路径由用户手动安装（见 §5「构建变体」）。
- **改数据/存档格式**：会话 codec **追加式演进、🚫 不删位置槽**（见 `docs/rules-playback.md`「数据与实现纪律」）；设置持久化键改名会让老存档回落默认（如 `ComparisonDisplayMode` 按 `name` 存）。
- **改规则文件**：见下条「文档维护流程」。

### 文档维护流程

- 只写「判据 + 动作」：条件句、禁令、值、入口名。**理由、演化史、真机报障症状写进 `docs/design-log.md`**；性能读数与调查过程写进 `docs/perf-history.md`。读代码或跑命令即知的事实不进常驻。
- 一条一主题，短句优先；禁止有序/无序列表堆叠成段，并列信息上表格。同一事实只在一处写（正文与表格不要各写一遍）。
- 新增禁令前先 grep 全文查重与冲突（含 `docs/rules-*.md`）：已有条款能覆盖的就地补全，不另起新条。
- **下沉文件与根索引同步**：改约束只改一处；把某条从根移入下沉文件（或反向）时，同步更新 §3/§4 索引表的「触发条件/覆盖内容」列。
- **体积上限**：≤ **150 行**注意力预算（经验值，超了 agent 注意力会稀释）。超限时**先查有没有史书混进来，禁止为凑体积删约束**；若内容都是真判据，则下沉到 `docs/rules-*.md`（见 §10）。
- 改完跑 `tools/agents_doc_check.sh`。它只覆盖**能机器判**的部分：本文点名的测试类/标识符是否还存在、常量表（缓冲、阈值、尺寸）是否与代码一致、少量已删符号有没有被当现役引用。**它查不出**「正向引用的功能是否还在」（如「面板里有 X 行」而 X 已被删）、时序叙述、被删机制——这几类要人工核（`grep -rn` 功能名、`git log -S"<符号>"` 看它何时消失）。

## 9. 已知限制

- **已知缺口**：「裁剪/整帧」路径（`CroppedVideoPane`）没有手势层（音量/亮度/进退/双击/缩放/长按全缺），由 `DetachedGestureCoverageTest` 以 `@Ignore` 记着，等方向拍板（补手势层 / 明示不支持）。
- **暂缓项（再上条件）**：libyuv（PSNR/SSIM SIMD）——需 NDK/CMake 且本机内存吃紧，条件是真机 4K 暂停帧检查单次 >80ms 且 Kotlin 整数化优化已加不进。FrameMetrics（UI Janky）——条件是真机多路播放掉帧但解码 fps 正常。

## 10. 目录级规则

根目录 `AGENTS.md` 是**唯一常驻**文件；子目录**不新建** `AGENTS.md`（本项目统一走本文件 + §3/§4 索引 + 按需读的下沉明细）。
`docs/rules-playback.md`、`docs/rules-ui.md` 是**下沉明细**（按需读、不进常驻预算），由本文件 §3/§4 的索引表点名；新增下沉文件必须在索引表登记，并把 `tools/agents_doc_check.sh` 的 `DOCS` 数组同步（否则拆出去的一半无人校验）。
🚫 不为「更细一点」而拆分——同一事实只在一处写（见 §8）。
