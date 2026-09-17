# 性能与设备的调查档案（VideoCompare）

> 这里是**过程与证据**，回答「我们当初怎么知道的」。常驻规则 `AGENTS.md` 只留「现在该怎么做」；
> 排查相关问题时按需从这里取证，改约束前先看这里有没有被判死的方案。
> 新增内容请带**日期 + 判据**（日志读数、命令输出、实测数字），没有判据的推测不要写进来。

## 一、界面卡顿调查（2026-09 结案）

**根因**：全部真机验证都在可调试包上做。`quick` 变体是 `initWith(debug)`，debuggable 包 ART 只 JIT、
Compose 带源码信息，界面普遍慢 2~4 倍。换 `perf`/`release`（非 debuggable + baseline profile）后
设置页/控制面板/工具栏均流畅——用户报的「滑动卡顿」随之消失。

**已排除项**（都做过反向验证，勿重开）：

| 嫌疑 | 排除方式 |
|---|---|
| 视频层与视频表面 | 无会话时开设置一样卡 |
| 探针自身（采样器/计时） | 关日志一样卡 |
| `LazyColumn` 惰性容器 | 改 `Column + verticalScroll` 手感无变化（改动本身有效） |
| 每拍重组 | 修好后 `recomp` 行整段消失，卡顿无变化 |
| 我方 `onGloballyPositioned` | 实测 `coords avg=0.1~0.3ms`/窗 |
| 无障碍语义机器 | 占滑动段 9~11%，差额无证据 |

**仍成立但优先级落底**：滑动时主线程样本集中在跨图层坐标查询族（`updateMatrix`/`mapBounds`），
静置 0%、滑动 29~44%，发起者未定、疑为 debug 构建产物；要用非混淆包取 `hot` 三段链第二段才能定位。

**两条离线线索**：

- M3 1.3.1 的 `SegmentedButton` 用了三种昂贵手段——`IntrinsicSize.Min` 内在测量、每子项两趟 measure、
  每按钮一个 `Animatable`；（控制面板 4 个分段行、设置页 3 个）。我方代码零处 `IntrinsicSize`（已 grep）。
- 首次装 `perf`/`release` 头几次启动偏慢（安装期 dexopt + baseline profile 后台落地），跑过一两次再评价手感。

## 二、构建产物相关（2026-09-11 实测）

- **不要用 APK 的 MD5 判断新旧**：同一源码连跑两次 `assemblePerf --rerun-tasks`，APK MD5 不同
  （`822774bf…` / `7357e1d4…`），而内部三个 dex 的 MD5 **逐字节一致**——差异只来自打包时间戳与签名块。
  可靠做法：非混淆包解 dex 后 `grep -la "<本轮新类名>"`，或比对 dex 的 MD5；`release` 查
  `app/build/outputs/mapping/release/mapping.txt`。
- **变体实测耗时**（2026-09-11）：`perf` 全量 2m41s / 增量 70s；`quick` 全量 2m40s / 增量 31s；
  `release` 全量 6m05s。`quick` 慢 2~4 倍的原因是既无 AOT 也无 baseline profile。
- `release`（R8）下 `hot` 行不输出（`MainThreadSampler` 按类名前缀过滤，类名被重命名）——
  这是 `perf` 变体（非 debuggable 且不混淆）存在的理由。
- 日志别放 `app/build/outputs/apk/<变体>/`：`assemble* --rerun-tasks` 会清空该目录，放 `/root/runtime-logs/`。
  覆盖安装（变体间同 applicationId、同 debug 签名）不丢会话与偏好。

## 三、内存与 OOM 归因（2026-09-12）

- **「无栈崩溃」的定性次序**：报告里出现 `Failed to allocate a N byte allocation ... <1% of heap free after GC`
  时，指向的是**存活对象占满堆**，不是某处申请大块、更不是缓冲配置——两次崩在毫无关系的分配点
  （`String.format` 的 `formatTime`、无障碍语义快照 `updateSemanticsNodesCopyAndPanes`）正是「堆已被别处吃满、
  谁分配谁倒」的特征。此时直接上归因读数，不要沿「缓冲吃内存」续猜。
- **心跳 `mem` 行**：`mem pss=… java=… native=… graphics=… a11y=… preview=…M thumb=…M players=N`
  （`Debug.getMemoryInfo` 分类统计 + 预览帧与缩略图实际占用）。**10s 降频会漏掉突发高峰**——
  2319 日志 `java` 稳定在 ~186M 不涨，而崩溃报告说崩溃瞬间堆已满；两者矛盾只能解释为堆被某次突发吃满、
  采样每次都错过（且 `hot` 行实证 `Debug.getMemoryInfo` 自己占主线程 33~50%）。故另加零成本每拍
  `java heap=…/… gc=<计数>` 行，用 GC 计数区分「持续攀爬＝泄漏」与「尖峰后回落＝突发分配」。
- **`RuntimeLog` 写盘队列**：原用 `Executors.newSingleThreadExecutor`，其 `LinkedBlockingQueue` **无界**，
  每行日志都要新建 `FileOutputStream`/`Writer` 开关一次文件；低内存设备上写盘跟不上就无限积压待写闭包。
  已换 `ThreadPoolExecutor` + `ArrayBlockingQueue(256)` + `DiscardPolicy`（满了丢新行，诊断日志丢行可接受、
  OOM 不可接受），`mem` 行加 `logQ=` 直接观测积压深度。**开日志与不开日志的堆走势要分开比较**。
- **探针与状态累积结构均已核实为有界**（`MainThreadSampler`/`FrameJankSampler`/`RecompositionProbe`），不是泄漏源。

## 四、刷新率与帧率（2026-09-12 结案）

- **播放中停在 60Hz 是 LTPO 系统行为，不要再当 bug 修**：`applyRequestedMaxRefreshRate` 投最高刷新率
  （`View.setRequestedFrameRate`，API 34+），但 2253 日志显示**连投 33 拍**（每 2.5s 重投）
  `requested=120Hz ok=true`、`actual` 恒为 60Hz，且同一时段系统刷新率选择里**看不到 120Hz 选项**——
  LTPO 面板只在触摸/内容变化时升频，播放静态视频天然停在 60。`display:` 行保留 `actual` 读数以区分
  「系统降频」与「应用卡顿」。**勿用 `preferredDisplayModeId` 强制选模式**（会抢掉 HDR 播放需要的模式）；
  播放中周期重投已删除（无效）。
- **显示器帧率跟随关闭**：media3 自 1.3 默认开启帧率匹配（字节码核对：
  `MediaCodecVideoRenderer.changeFrameRateStrategy` 默认 0=ONLY_IF_SEAMLESS），播放期经
  `Surface.setFrameRate(fps×速度, FIXED_SOURCE)` 把整屏刷新率钉到视频帧率。4 路源帧率各异（24/25/27/30fps）
  各自独立下发 → 最后一个写入者胜出，整个 App（含全部 Compose 滑动与动画）被拖到 24~30Hz。

## 五、缓冲参数的历史与教训（2026-09-12 定案）

现行值见 `docs/rules-playback.md`「缓冲与性能（现行值）」表。这里是**为什么曾经不是这样**：

- `max=50s` 是 r16（`2334b27`）为解决「min=max bursty / 8x 快进缓冲深度被夹」引入的，同期还加了「保守档 64MB」，
  崩溃随 r16 之后出现；r18（`aa07817`）夹回了保守档但留下通用的 `max=50s`，直到 r34 才彻底统一成 10s/10s。
- **分档（按分辨率/长按态）从未生效**：`LoadControl` 在 `ExoPlayer.Builder` 时定型、之后不可更换，
  而 `createExoPlayer()` 在 `onCreate` 就先建了播放器（元数据在 `loadVideos` 协程里异步读，那一刻 `videoMetadata`
  是空的），所以「启动→播放→长按 4x」这条真机崩溃路径上判定恒 false。
- **`max=50s` 在倍速下按倍率放大**：`shouldContinueLoading` 里 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，
  4x 配 max=50s 就是朝 **40s 播放量**加载（4K 15Mbps ≈ 75MB/路），两路叠加把 512MB 堆顶满 → OOM
  （两次栈落在毫无关系的分配点，其中一次是 `AsynchronousMediaCodecCallback.flush`）；而且
  `prioritizeTimeOverSizeThresholds=true` 让这一支**完全绕过 16MB 字节上限**。
- **真机解码墙（实测）**：3168×1440@30（15.2Mbps）与 1440×3168@60 的 HEVC 多路解码 fps 仅 2.3/1.1 且掉帧 0——
  多路卡顿源于解码器产不动帧，不是 LoadControl/缓冲配置问题，别往缓冲调参方向修。
  `buffer:end` 的 `lost` 是**累计内插丢帧**，同源同帧率两路各跑一份播放器、4K60 HDR 下各漏若干帧属正常；
  判「这条路不行」要看它是否持续 `BUFFERING` + reseek 纠缠。

## 六、同步纠偏的完整读数（2026-09-12）

- **死区 60→120ms 的推理链**：2306 日志的 `driftspeed` 逐次读数显示漂移生命周期是 `d=0 → 73 → 72 → 0`，
  每 9 秒一轮；按 2.5s 心跳位对比算出漂移增速**恰好 0.9ms/s**——9 秒只攒得出 8ms，不可能从 0 涨到 73。
  结论：那 ±70ms 是**周期性量测台阶**（渲染帧位置相对逻辑时钟的整帧量化），不是累积漂移。
  此前所有阈值调参（20→60ms、驻留 700ms、双阈值滞回、方向锁）都在追这个不存在的东西：每 9 秒为一次台阶
  改两次速，代价是音频爆点，收益近乎零。**实测确认（2319 日志）：85 秒稳态播放 `spdW` 冻结在 2
  （改前 93 秒 26 次），`driftspeed` 仅启动时 2 条，`skips=3` 不再增长。**
- **破音的归因过程**：真机日志 `audio:underrun` **0 次**（解码没有饿着 AudioTrack）、`skips` 以 8~20 次/秒持续
  增长（漂移反复跨过纠偏阈值），两者并置即锁定「改速」而非「解码」。**加计数器不接输出等于没有读数**
  （踩过：`driftSpeedSkips` 加上去了但没落日志）。
- **`SyncCorrection` 双阈值滞回的必要性**：单阈值必然极限环——追到阈值内就停 → 恢复 1.0x → 漂移再超标 →
  又追（真机 60ms 单阈值实测仍有 0.25 次/秒改速）。
- **退避判据的选择**：**不能用「连续 N 次没落进容差」**——追不上的路每次都落到了目标、只是站不住
  （1~2 秒内又落后回去），这类路会一直自愈、永不触发退避。必须用「10s 窗口内 reseek ≥ 3 次」判
  「反复需要拽＝跟不上」。真机证据：某路每次 reseek 都让它重新进 BUFFERING（690/1505/202ms），
  缓冲期间又落后 → 漂移再超阈值 → 再拽，每 2 秒一轮永不停。
- **降级必须告知 coordinator**：coordinator 原先不知道 degraded，`correctDrift` 每 2 秒把降级路 reseek 一次，
  reseek 让它重新 BUFFERING、回 READY 又立刻撤销降级，形成死循环（真机 2154 日志：65 秒 12 次 reseek、
  该路全程 spinner、累计丢帧 1951 而另一路仅 96）。

## 七、性能条「徽章横跳」与它的冻结机制（2026-09-14 结案）

**问题的真身**：长按步进期间各路每 **350ms** 一次步进 seek，播放状态机 `state=2/3` 跟着每 350ms 翻转，
性能条上 fps / 丢帧 / 漂移 / 状态几枚胶囊就在「缓冲 ↔ 正常」间反复换脸——用户报的「徽章横跳」。

**三代演化**（每步都有提交，别只看最后一步）：

| 提交 | 日期 | 做法 | 结果 |
|---|---|---|---|
| `55566c9` | 09-07 | `SyncTelemetry` 增 `navigating`（由 `seekApplying` 注入），导航期**整行冻结**成一枚「定位中 ▸」 | 横跳根治，但纯 seek 也显示「定位中」，观感像僵住 |
| `33d63e9` | 09-07 | 增 `navigatingLabel`，前进变速显示「快进 2.0x ▸」（吸收 YouTube 长按反馈） | 冻结期间有信息了 |
| `fa9f319` | 09-08 | 收窄为**只冻结有动作标签的**（`navigating && label.isNotEmpty()`） | 「定位中」僵停观感消失 |
| `cf52efd` | 09-13 | 长按提示统一搬去**视频居中的 `HoldSpeedBadge`**，性能条不再重复显示同一件事（顶掉三条读数不划算）→ 整段冻结分支连同 `return` 删除 | 冻结机制整体移除 |
| `3ce37a2` | 09-14 | 清掉失去消费点的 `navigating` / `navigatingLabel` 字段与每拍写入 | 死链清零 |

**最终决定（2026-09-14 拍板）**：**不恢复冻结**。seek / 步进 / 纠偏期间性能条照常实时刷新，
`state=2/3` 的 350ms 振荡会可见地闪——这是刻意接受的现状。

**⚠️ 因此**：以后再报「拖进度条 / 步进时性能条在闪」「徽章反复切换」，按本条结案处理，不要重新立项调查。

---

## 八、跑不掉的约束（供决策时对照）

- 本机内存 1.9G（`MemTotal: 2014856 kB`）。**「多 worker 全量构建会在 `mergeExtDex*` 被静默中断」
  （无 `BUILD SUCCESSFUL`、APK 摘要不变）是 2026-09-11 的现象，当时的 swap 只有 2G**；
  2026-09-14 扩到 4GB 后，用不传 `--max-workers` 的 `assemblePerf --rerun-tasks` 复测**成功**
  （3m1s）——即该现象当前未复现，别再当成必然会发生的事来规划构建。
- `--max-workers=2` 在本机等于默认值：`nproc=2`，`gradle.startParameter.maxWorkerCount` 探针实测
  **不传 = 2**（另用最小 Gradle 工程独立复现该读数）。它的价值只是「不依赖环境默认值」，不是并行上限，
  与 agent 一次发几条 bash 无关。
- **agent 单轮并发 bash 无闸门**（2026-09-14 实测）：单轮发 8 条各 `sleep 12` 的 bash，
  起止时间戳各落在 0.47s 内、总墙钟 12.5s——**全并发**（若串行应为 96s）。并发数的真正天花板是
  **上下文预算**：每次调用最多 50KB / 2000 行，8 条最坏 ≈ 400KB ≈ 10 万 token。
- `free -h` 的 `available` 才是可用内存：本机 `Cached` 常年 300~400M，`MemFree 88M` 而 `MemAvailable 303M`。
- 唯一验证回路是用户手动装 APK（VPS 无 adb/设备）——每条未验证的结论都换一次用户往返，所以
  math/logic 先跑单测、性能类先取运行日志读数，再宣称修好。

---

## 九、进入播放页 124ms 重帧的归因（2026-09-17）

**症状**：`PROJECTS→COMPARE` 的 420ms 入场动画期间出现 `max=124ms` 重帧（4 份真机日志共 30 个
`frame` 窗、7 个重帧窗，重帧 100% 落在入场那两拍）。

**⚠ 先把仪器修对再谈结论**——本轮先修掉两个自有探针缺陷，否则下面所有读数都不可信：

| 仪器 | 缺陷 | 后果 |
|---|---|---|
| `FrameJankWindow` | 慢帧阈值读**上一窗**的刷新率、行尾打印读**本窗**主导 Hz | 60↔120Hz 切换窗（正是入场那两拍）`slow=` 系统性虚高：标签 60Hz、`p99=22ms` 却报 `slow=107/189` |
| `FrameJankWindow` | 慢帧按**整窗主导 Hz** 判，不按该帧自身刷新率 | LTPO 掉到 60Hz 时每帧 16.6ms 标准帧被 120Hz 阈值（15ms）记成慢帧 |
| `MainThreadSampler` | `className in set` 漏掉所有**嵌套类** | 探针自己的 `FrameJankSampler$frameCallback$1` 占 6~9% 样本（注释说排掉、实际没排）；`AndroidUiDispatcher$dispatchCallback$1` 等管线类也漏，导致「排掉管线后能当发起者的只有应用代码」这条意图整个失效 |

**归因结论（分层，可证的部分与不可证的部分分开）**：

- **可证**：`memoryAttributionLine()`（`Debug.getMemoryInfo` 读 `/proc/self/smaps` + 无障碍查询）
  每 10s 在主线程算一次，主线程采样点名它 **8~9%**，栈是
  `memoryAttributionLine ⟸ access$memoryAttributionLine ⟸ startPositionUpdates$1.invokeSuspend`。
  实测 **每一行 `mem` 前都有 36~44ms 主线程空洞**（8/8，四份日志一致）——即这一处实占约 40ms。
- **可证**：7 个重帧窗 **全部**含 `pv: factory`（`release`-only 的窗 0 个），4 路 PlayerView 重建
  合计约 64ms。
- **❌ 不可证**：这两处**加起来也到不了 124ms**。另有两处重帧窗内**既无 `mem` 也无采样点名**，
  且有 `VideoPreview$lambda / AbstractComposeView.onMeasure / StaticLayoutFactory23.create` 的强样本。
  124ms **不是单一 owner**，写「= mem 行」或「= 表面重建」都是过度断言（本轮各自犯了两次，已改）。
  分布口径下 `max` 是每窗最大值，三处共存，**不能按加法分解**。

**已落地的改动（一处）**：`memoryAttributionLine` 整行移到 `Dispatchers.IO` + `runCatching`
（诊断读数抛异常会崩 App），`players.size` 在主线程取快照再传入（跨线程读 `mutableListOf` 是数据竞争）。
门 `MemoryAttributionOffMainThreadTest`（位置判据，非数量判据）+ 反向实验实测变红。

**⚠ 未做**：`p99` 每窗 16~33ms、`slop` 50 左右的持续面仍在，7 个重帧窗里只有 4 个有两处 owner 之一。
`a11y=true`（`com.omarea.vtools` / `hello.litiaotiao.app` 两个第三方无障碍服务开启）与重帧的
相关性很高但不构成因果——需要断言「关掉无障碍后重帧消失」才成立，目前没有该实验数据。
