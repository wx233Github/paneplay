# 架构加深：十个候选的决策树与执行计划

> 来源：2026-12-02 架构评审计（两个独立子会话 + 主会话复核），报告在 `/tmp/architecture-review-20261202-232205.html`（不入库）。
> 本文件把十个候选逐条走完「约束 → 目标形状 → seam 内容 → 测试处置 → 风险」，并给出批次。**代码未动。**
> 术语固定：module / interface / depth / seam / adapter / leverage / locality。

## 0. 三条不可违背的既有约定

任何加深方案先过这三条，冲突则先改规则再改代码：

| 约定 | 出处 | 影响哪些候选 |
|---|---|---|
| **不上 NavHost**：底层页常驻组合，`PlayerView` 表面全程不搬迁 | `AGENTS.md` §3、`docs/rules-playback.md:193` | #02、#05 |
| **会话 codec 追加式演进、不删位置槽** | `AGENTS.md` §5、`docs/rules-playback.md:94` | #07（只允许「新写读路径 + 迁移」，不允许删槽） |
| **缓冲参数统一 10s/10s，禁止分档** | `AGENTS.md` §3 末条 | #06（同步状态 module 不得把缓冲参数当变量收进去） |

## 1. 候选总表

| # | 候选 | 强度 | 依赖 | 批次 | 受影响测试（文件/用例） | 主要风险 |
|---|---|---|---|---|---|---|
| 04 | 删除→窗口→撤销收成一个 module | 强烈建议 | 无 | **B1** | 14 / 152 | 5 处行为门需合并，键语义变化 |
| 09 | 零深度 module 清扫 | 强烈建议 | 无 | **B1** | 散在 20+ 文件 | 误删「唯一实现」型门 |
| 01 | `CompareScreenArgs` 129 项收组 | 强烈建议 | 无 | **B2** | 17 / 179 | 24 个静默 `{}` 默认值去掉后暴露编译错（这是目的） |
| 03 | 设置页 63 形参 + 全局副作用内收 | 强烈建议 | 无 | **B2** | 54 / 541 | 面最大，需先补降频行为门 |
| 02 | 页面离场收敛成一个 module | 强烈建议 | 03（共用设置宿主） | **B3** | 21 / 234 | 触「不上 NavHost」判定 |
| 05 | Coordinator 重建不变量内收 | 强烈建议 | 02 | **B3** | 4 / 90 | 假 Player 装置需重写 |
| 06 | 同步状态单一持有者 | 值得探索 | 05 | **B4** | 17 / 196 | 触及纠偏阈值，需真机复验 |
| 07 | 会话 codec 自描述化 + 迁移链 | 值得探索 | 无 | **B4** | 6 / 120 | 老存档兼容，必须新写读路径并存 |
| 08 | 视频库查询单入口 + 显式失败 | 值得探索 | 无 | **B4** | 8 / 121 | 刷新路径行为差异 |
| 10 | 缩略图跨进程契约补全 | 试探性 | 08 | 暂缓 | 21 / 263 | 真机 EGL 路径无法在 JVM 验证 |

## 2. 逐条决策树

### #04 删除 → 窗口 → 撤销

**证据**：5 个 pending 家族（循环/标记/视频/会话/清空）各有一套「暂存集合 + 提交函数 + 计时协程 + 占位条 + 计数」；键的选择三套（`identityHashCode` / 序号 / id）；两个 notice 类型分居两个包。

**约束**：撤销窗口时长 `UndoPlaceholderWindowMs` 已是常量，不得在 module 里再分档；会话删除必须保持「行立即消失 + 底部提示」（用户 2026-12-01 选定 `docs/rules-ui.md` 的「方向二」口径）。

**目标形状**：`StagedDeletion<T>` —— 持有待删项、身份、窗口、撤销/落地四个动作；接口只有「stage / undoAll / commitNow / pendingIds」，不暴露计时器与集合。五个使用点作为 adapter，各自只提供「怎么真删」与「删完通知谁」。

**seam 后面放什么**：键的选择（统一按稳定 id，取不到退回内容哈希）、窗口计时（单一 `LaunchedEffect`，键取「有无暂存」）、并发 staging 的合并规则、落盘顺序。

**测试处置**：现有 5 套行为门（`SessionDeleteRemoves…`、`VideoDeletionWiring`、`UndoTipMotionWiring`、`UndoPlaceholderLayout`、`LoopRecordingWiring` 的删除分支）→ 保留 1 套针对 module 的门（stage→undo→commit 三态）+ 每家族一条 adapter 接线断言；`UndoPlaceholderLayout` 的像素门保留（它验的是占位条高度，属 B 档判据）。

**风险**：键语义若从 `identityHashCode` 改为内容哈希，同内容两项会被合并 → 必须先写一条「两项同内容仍是两条」的门再改。

### #09 零深度 module 清扫

**证据**：11 个纯转发 module，其中 6 个生产零调用（`OffsetInput`、`PlaybackUiState`、`PlaybackTelemetryCalculator.fps`、`WorkspaceNavigation`、`ReloadRestorePolicy.shouldRestore`、`FrameStepPolicy.frameIndex`）。

**约束**：删除前必须确认门没有被「唯一实现」性依赖；`WorkspaceNavigation` 删除后其测试类一并删（它测的是零调用者，且本计划不预设类名以便门随实现消失）。

**目标形状**：不新建 module，只做三件事：① 纯转发的内联回调用点；② 零调用者整块删除（含其测试）；③ 「测试与被测分居」的（`ReloadRestorePolicy`）把真循环抽进 module 让测试覆盖真路径。

**测试处置**：删掉的每条都要在提交信息里写「原判据去哪了」；`ReloadRestorePolicy` 新增一条覆盖真循环的门（两个超时 10s/15s 必须显式参数化，不许硬编码）。

**风险**：`AnalysisTarget`、`ReferenceTimeline` 这类有 5 个调用点的，内联后调用点会各写一遍参数 → 该项只做「合并成有意义的 module」，不做内联，避免退化成 #01 的问题。

### #01 CompareScreenArgs

**证据**：129 个字段与 129 个形参完全同构，133 行 1:1 转发；24 个默认值是 `{}`。

**约束**：`functionBody`/`hasSnippet` 型接线门里有若干盯「这三份清单是否对齐」，加深后应删而不是改判据；`CompareScreen` 的重组可跳过性报告（`compileQuickKotlin`）改动后要重跑，确认没有引入跨组读。

**目标形状**：按 `HomeScreen` 已验证的五个组：`CompareShell`（目的地/返回/沉浸）、`CompareSurfaces`（各路 surface 与 registry）、`ComparePanels`（控制面板/检查入口）、`CompareNotices`（提示与撤销）、`CompareSession`（会话读写与标记）。默认值一律不给。

**测试处置**：接线门保留「组必须传」这一层，删掉「逐项列全」的断言；`CompareScreen` 相关的 179 个用例全部保留（行为门不动）。

**风险**：129 → 五组的映射本身是一次判断；错组不会编译失败（类型相同）。缓解：先按调用点的高频同时出现聚组，再用「删除测试」检查分组是否真的减少跳转。

### #03 设置页

**证据**：63 个形参分三层转发；`SettingsVisibility` 是全局可变单例，组合内容槽即置真 → 位置轮询永久降频到 250ms；`settingsSubPageOpen` 是手抄的镜像布尔。

**约束**：设置页形制是「整屏页 + 自己的 TopAppBar」（`docs/rules-ui.md`），不得改成 Dialog；底栏命中门依赖「画的那部分读进度、不读 `settingsSubPageOpen`」这条既有判据，迁移时必须保留。

**目标形状**：`SettingsHost` 持有可见性、二级页栈、降频策略与内容槽；`SettingsState` 按分组承载 63 项。`SettingsVisibility` 降为 host 内部状态，外部不得读。

**测试处置**：先补一条**行为门**（组合设置内容槽 → 轮询间隔真的变成 250ms），再迁移；现有 541 个用例中 `SettingsDialogLayoutTest`、`SettingsOverlay*`、`HomeSettingsEntryTest` 保留。

**风险**：面最大；若一次迁移到底，`MainActivity` 会有几百行同步改动。缓解：分两步——先「内部收组不改外部」，再「外部改读 host」。

### #02 页面离场

**证据**：4 份实现 + 2 处 180ms 字面量 + 3 条 `indexOf`/计数型断言。

**约束**：**触「不上 NavHost」**——递进层级（设置首页→二级页、收藏根→夹内）不能换实现方式，只能在现有「覆盖层 + pager」之上收敛状态；离场动画的时长/曲线归 `Motion.kt` 与 `PredictiveBackMotion` 统一。

**目标形状**：`PageDeparture` —— 持有 progress / fling / 代际 / 提交态 / 时长；四种离场作为 adapter。`VideoLibraryTab` 的 `1f - progress` 取反移进 adapter。

**测试处置**：3 条偏移型断言改成行为门（提交期的新手势必须被吞掉、取消必须回零、两页共用同一时长）；`PredictiveBackCoverageTest` 的层级顺序断言保留（它验的是结构，不是实现）。

**风险**：`WorkspaceSurfaceRegistry` 的回收时机与离场状态强耦合（`settlePredictiveBack` 在提交前回收），迁移时这两者必须同批处理，否则会复现「检查页返回闪一下」。

### #05 Coordinator 重建

**证据**：9 步仪式 4 份；双份真相（`isReady` vs `readyStates`）；`PlayerRoster` 可变公开成员；顺序泄漏三条。

**约束**：表面不搬迁；`setBufferDurationsMs` 与 `LoadControl` 不得进入新 module 的变量（Builder 期定型，分档恒 false）。

**目标形状**：`SessionRuntime` —— 持有「池形状 + 每路运行态 + 时间轴」三者，重建是它内部一次构造；外部只表达「换成这几路」。就绪/缓冲/降级/渲染统计收进去，宿主不再维护四张 map。

**测试处置**：`PlaybackCoordinatorTest` 90 个用例保留在 coordinator 层；新增 `SessionRuntime` 的门覆盖「换一路时四张 map 同步更新」（测试类随实现命名，本计划不预设类名）；假 Player 的三条私有语义模拟移进 adapter 内部一次。

**风险**：`restorePerSourcePlaybackState` 必须先于 `setMediaItem`、`queueDetachedPositions` 必须先于 `seekTo` 这两条顺序，若在新 module 里表达成构造参数顺序，编译期无法保证 → 用「单次构造 + 内部固定顺序」而不是参数顺序。

### #06 同步状态

**证据**：`SyncCorrection.forDrift(driftMs, correcting=false)` 被显示链用不传滞回；徽章可能显示与真判决不同的档。

**约束**：阈值（120/40/250ms）不得改；`buffer:end` 的 `lost` 语义不动；纠偏改速会影响音频管线（破音来源），任何改动需真机验。

**目标形状**：`SyncState` —— 单一持有者，输出「本路是否同步中 / 正在纠什么档 / 当前 drift」；显示与 `correctDrift` 都读它。

**测试处置**：现有 196 个 Sync 用例保留；新增一条「显示档位 == 纠偏档位」的门（这正是当前缺的那条）。

**风险**：调真实纠偏路径；须真机播放两路以上验证无破音、无极限环。**B4 最后一环，前四批完成后单独做。**

### #07 会话 codec

**证据**：无版本字段；41 个位置槽；声明顺序 ≠ 线上顺序；5 个无消费者槽；解码 `runCatching{}.getOrNull()` 静默丢会话。

**约束**：**追加式演进、不删位置槽**——所以只能「新写读路径 + 迁移」，旧位置槽保留为 legacy 段，不得删。

**目标形状**：新格式自带 `schemaVersion` 与字段名；`migrate(from, bytes)` 链负责位置槽 → 命名槽；旧槽只出现在迁移函数里。解码失败时把原因写进运行日志（不再静默）。

**测试处置**：现有 120 个用例保留；新增往返门：所有历史版本样例 → 新格式 → 再读回，逐字段相等；新增「解码失败必须留日志」门。

**风险**：老存档兼容是硬要求；必须先拿到真实老存档样本（真机导出）再做迁移链，否则迁移只测到自己的构造。

### #08 视频库查询

**证据**：`query` 与 `queryByIds` 各写一遍四道过滤；失败语义一个 `emptyList` 一个 `null`；`DurationBackfill`/`ResolutionBackfill` 同模板复制。

**约束**：`docs/rules-ui.md` 的「隐藏行 duration 留 0」是既有行为，backfill 迁移不得改变最终展示值。

**目标形状**：`VideoRows` —— 单一取数入口（一次流水线，`Result` 区分「查询失败」与「确实没有」）；backfill 作为流水线一步。

**测试处置**：121 个用例保留；新增「失败与空必须可区分」门。

**风险**：增量刷新路径（`queryByIds`）被删后，刷新语义变化会影响「新增行亮一下」的既有门。

### #10 缩略图跨进程

**证据**：键名两侧各写；超时先后靠两常量配合；文件一次性；服务端算不出缓存键；两套降级 + 两份黑帧判据。

**约束**：`:thumb` 独立进程不得去掉（10bit 缓冲 CPU 侧不可访问，五轮真机证伪）；EGL 路径无法在 JVM 验证。

**目标形状**：`ThumbnailRequest` 完整契约（键 + 超时策略 + 文件生命周期 + 缓存归属）；降级编排只保留 cache 里那一套。

**处置**：**暂缓**。理由：收益是「读协议即知两侧义务」，但验证必须在真机，且 #08 会先动取数路径 — 两者同批会互相干扰。

## 3. 批次与验收

| 批次 | 内容 | 验收 |
|---|---|---|
| **B1** | #04 + #09 | 全量单测绿；5 套撤销门合成 1 套；删除项在提交信息里写明判据去向；CI 三关绿 |
| **B2** | #01 + #03（各分两步） | 全量绿；`compileQuickKotlin` 重组报告无新增跨组读；320/390dp 出图不变 |
| **B3** | #02 + #05 | 全量绿；预测返回四条路径行为门通过；真机确认「检查页返回不闪」 |
| **B4** | #06 + #07 + #08 | 全量绿 + 真机上多路播放无破音/极限环；老存档往返门通过 |

每批独立提交、独立跑 CI。**任一批失败不进入下一批**。

## 3.5 执行状态（2026-12-03，B1 落地）

### #09 零深度 module 清扫：完成

删除 11 个文件（8 个 module + 3 个门），判据去向写在各调用点或既有行为门里：

| 删除项 | 判据去向 |
|---|---|
| `OffsetInput` / `PlaybackUiState` / `WorkspaceNavigation`（+ 其测试类） | 生产零调用，测试只测自身；整块消失 |
| `ReferencePosition` / `SessionUriAccess` / `PlaybackAction` / `AnalysisOperation` | 内联回唯一/少数调用点，行为由调用方的行为门覆盖 |
| `FrameCapture` | 三处内联 `positionMs.coerceAtLeast(0L) * 1_000L` |
| `FrameStepPolicy.frameIndex` | 生产零调用，函数与其用例一并删 |
| `PlaybackTelemetryCalculator.fps` | 生产零调用（真 fps 在 `PlaybackPerformanceTracker`），连同两条用例删除 |

`ReloadRestorePolicy.shouldRestore` 从「只被测试调用」变成**两处真循环的判据**（`MainActivityPlayers` 10s 单路、`MainActivityPlayerRestore` 15s 全体），新增 `TIMEOUT_ALL_MS`；测试与真路径合一。

### #04 删除/撤销：第一批（2/5 家族）

新增 `ui/StagedDeletion.kt`：状态（pending / token）+ 语义（stage / drop / clear / drain）+ 两个窗口实现（`StagedDeletionPerItemEffect` 逐条、`StagedDeletionBatchEffect` 整批）。**视频删除**与**会话删除**已迁入，接线门按新契约改写（不再断言 `pendingVideoDeletes + identity` 这类集合运算）。

**未迁的 3 个家族**：循环预设行、标记行、整卡清空。原因不是时间，是**依赖**：它们的 `pending*` 列表是经 `CompareScreen` 的 args 一路传到 `ControlDrawerPanel` / `InspectionPage` 的 UI 参数（面板用它画矮占位条）。把状态类型换成 module 会同时改动那 133 行的 args 转发——那正是 #01 的工作。顺序因此被固定：**#01 先做，#04 收尾**。

### 拆文件（#01 的第一步，已完成）

`CompareScreen.kt` 4934 → 四件：入口/Args 1529、画格 2035、工具栏 1182、覆盖层 375。纯移动，
函数体一字未改；跨文件引用的顶层声明 `private → internal`；7 个接线门改读「对比页整包」
（`SourceScanSupport.compareSources`），判据仍是「这段接线在不在」，不因文件搬家而红。
`ControlDrawerPanel` 的局部 `formatTime` 更名 `formatDraftTime`（同名跨文件 internal 会冲突）。

### 全量验证

`testDebugUnitTest` 1566 用例、0 失败（较 B1 前少 16 条：均属被删 module 与死函数的自测）。

### #01 收参数：完成（2026-12-03）

127 个平铺形参 + 129 个同构字段 → 八组（`CompareInputs.kt`）：shell 15 / session 18 / transport 30 /
appearance 18 / loops 17 / inspection 17 / telemetry 5 / notices 9。签名与 `CompareScreenArgs` 各剩 8 项，
转发 133 行 → 8 行；函数体顶部本地别名读回原名，129 处引用一字未改。
**只在宿主一处构造**（测试不直接构造 CompareScreen），所以改动面比 `HomeScreen` 那次小得多。

行数：`CompareScreen.kt` 4934 → 1195，四文件合计 5121 → 新增 `CompareInputs.kt` 179 行。

### #03 设置页：完成（2026-12-03）

两处摩擦中，**副作用泄漏这一处**的现场已经定位：

- `SettingsDialog.kt:345-346` 在内容槽首次组合时 `SettingsVisibility.isOpen = true`、`onDispose` 复位；
- `MainActivity.kt:5353` 用它把位置回写循环从 50ms 降到 250ms；
- `HomeScreen.kt:717` 的注释记录了这个后果：「会被置 true 时轮询**永久**降频，且隐藏副本与可见页各跑一份副作用」——所以预热只组一帧就撤。

也就是说：**一个组合动作改变了另一个 module 的调度频率**，而这条约束只写在注释里。
**已做（2026-12-03）**：删除 `SettingsVisibility` 全局单例，判据收敛成
`playback/PositionPollPolicy.intervalMs(drawerOpen, flipOn, settingsOpen)` —— 三项都是宿主自己的 state，
设置页不再写任何全局量；新增 3 条 JVM 门锁「只有这三项能降频」。首页预热设置页的那段说明同步改写
（不再因为「组过一帧」而改变轮询，理由只剩「隐藏副本会各跑一遍副作用」）。

**参数分组（同日）**：63 项 → 六组（`SettingsInputs.kt`）：host 8 / motion 4 / playback 10 /
appearance 30 / library 3 / diagnostics 8。签名与 `SettingsScreenArgs` 各剩 6 项，转发 63 行实参 → 6 行，
函数体用本地别名读回原名。四个测试装置（`SettingsDialogLayoutTest` 三处、`ThemeReveal*E2ETest` 各一处）
跟着改构造；「`subPageHost` 不可给默认值」那条门改读 `SettingsInputs.kt`，判据不变。

代价记录：源解析脚本第一次跑时把「外层 `SettingsScreen(` 里套 `SettingsScreenArgs(`」当成扁平实参，
生成了空组——`git checkout` 还原后改成定位 `SettingsScreenArgs(` 才对。同类批量改写必须先打印解析计数
（应为 63）再写文件。

### #04 删除/撤销：完成（2026-12-03，五族合一）

后三族（循环预设行、标记行、整卡清空）迁入 `StagedDeletion`。循环与标记是 data class（值相等的两条
确实是两条），于是 `StagedDeletion` 增加 `byIdentity` 一档：键为包了 `===` 的 `IdentityKey`，
与原先手写的 `identityHashCode` 本位一致；视频走序号、会话走 id 仍用默认 `equals`。
宿主手写 `delay` 窗口从 4 处降到 1 处（只剩视频库文件删除）。新增 `StagedDeletionTest` 三条。

### #06 同步状态：完成（2026-12-03）

显示链 `SyncTelemetryCalculator.update` 原先不传 `correcting`，滞回退化成单阈值——
纠偏仍以 0.97x 追 60ms 时徽章已显示「已同步」。现在 `PlaybackCoordinator.isDriftCorrecting(sourceId)`
提供给宿主一并传入；新增 `SyncTelemetryMatchesCorrectionTest`（17 个漂移取值 × 两态逐一比对）。
阈值 120/40/250 与纠偏路径未动，只改读数语义。

### #07 会话 codec：完成（2026-12-03，缺真机老存档样本）

写入侧改成 `v2|名字:base64值|…`，读取侧按前缀分叉：有前缀按名取，无前缀仍按位置取，
老槽一格未删。`loadAll` 的解码失败改为带 index/字节数/异常的运行日志（`session:decode-fail`）。
5 处「截断模拟老版本」的既有用例改为先 `positionalFrom(encode(...))` 还原真实旧格式再截断。
**残余风险**：没有真机导出的老存档样本，「老存档可读」只由编码器自己产出的旧格式串验证。

### #08 视频库查询：完成（2026-12-03，共用收尾流水线）

`query` 与 `queryByIds` 各写一遍的三道收尾（剔回收站 → 剔确认已删 → 容器内容复核）抽成
`refineCandidates`，顺序固定（读文件头最贵放最后），日志的 live / tsDropped 由它一并给出。
新增门：调用点必须恰好 2 处、另两道判据各恰好 1 处。

**失败语义（2026-12-03 收尾）**：两条路径原先把「查询失败」返回成空表 / null，全量刷新读到空表
就把列表覆盖成空、并把空表写进冷启动播种缓存——一次 provider 抖动表现成「视频突然全没了，
重启也没恢复」。现在统一返回 `LibraryQueryOutcome`（`Rows` / `Failed`）：失败时保留旧列表、
跳过落盘，并写一行 `lib:refresh query-failed keep=N`。两条取数入口仍分开（过滤条件不同），
但失败语义只有一种。

### #02 页面离场：核查后判定「已收敛，不再新增抽象」（2026-12-03）

复核现状：四条离场里三条（设置二级页、全部会话、收藏夹页）**已经**共用同一个
`PredictivePageBackHost`（`SettingsDialog.kt:304`、`HomeScreen.kt:1580` 经 `HomeOverlayLayer` 递归），
退场时长也只有一处 `PredictiveBackMotion.PAGE_TRANSITION_MS`；计划里说的「4 份实现 + 2 处 180ms
字面量」中，另外两个 180 与页面离场无关（`Motion.ContentSwitchFadeSpec` 是内容切换淡入、
`TopBarContentFadeMs` 是顶栏淡入），合并它们会让两件不同的动效共用一个常数，**不做**。

剩下第四条：`VideoLibraryTab` 的文件夹下钻。它是**另一种机制**——内容层自己做位移
（`1f - folderProgress` 镜像），不是覆盖层；它自己的两个返回处理器与 `PredictivePageBackHost`
内部那两个是同构的，而「预测返回与普通返回互斥」已有门
（`HomeShellWiringSessionsTest`「同一发返回被两处处理会退两层」）。
把它改成走 host 需要重排视频库的布局层（内容层 → 覆盖层），属于会动观感的改动，
且只能靠真机判断，**不做**。

结论：本项不新增 `PageDeparture` 抽象。既有 host 已是单一实现，再包一层只会把
「谁是进度真源」变成间接的。

### #05 Coordinator 重建：可静态验证的一段已完成

`rebuildAllPlayers` 与 `switchSession` 里重复的「清四张表 + 重算可播集合 + 恢复各路状态」
收进 `resetPerSourceRuntime`（顺序写进 KDoc：restore 必须早于 `setMediaItem`），
门为 `RebuildRitualTest`（清表四连各恰好一处、refresh 在 restore 前、两条路径都调它）。

**未做**：整块 `SessionRuntime`（池形状 + 每路运行态 + 时间轴一次构造）。它要把 4 张 map
并进一个对象，而重建顺序错误的表现是黑屏/黑帧而非断言失败——必须真机验，且当前
`PlaybackCoordinator` 的 90 个用例是在现有形状上写的，换形状等于同时重写它们。

### #10 缩略图跨进程：已做（2026-12-03，只动契约位置）

原计划暂缓，用户复核后要求做。三处「两侧各记一份小抄」合一：

| 契约 | 原来 | 现在 |
|---|---|---|
| URI 键名 | 客户端与服务端各有 `private const val KEY_URI = "uri"` | `ThumbnailProtocol.KEY_URI` |
| 服务端退出时间 | 服务端里写死 `GRAB_TIMEOUT_MS + 2_000L`，约定只写在客户端注释里 | `ThumbnailProtocol.serverTimeoutMs()` + `SERVER_GRACE_MS` |
| 传输文件名规则 | 哈希命名只在服务端 `writeJpeg`；客户端只会删服务端返回的路径 | `ThumbnailProtocol.transportFile(cacheDir, uri)` |

门：`ThumbnailProtocolContractTest`（键名只此一处、服务端晚于客户端、传输路径同 URI 幂等/换 URI 换文件）；
`ThumbnailCpuPathForbiddenTest.serviceTimeoutIsLaterThanClient` 的判据从字面量改成走共享常量。

**未做**：把「降级次序」也收进协议。它已经在 `LibraryThumbnailCache` 一处（封面 → 系统缩略图 →
抓帧 → 黑帧兜底），没有第二份，不需要搬。**真机验证项**：缩略图仍能出图（本轮只动契约位置）。

第 129 项要按「本来属于同一种东西」分成 5~6 组，改动面是 `CompareScreen` 签名 + `CompareScreenArgs`
字段 + 转发函数 + 宿主唯一调用点 + 17 个测试装置的构造处。拆文件已把改动面从 4934 行压到 1529 行，
下一步在 `CompareScreen.kt` 内做（做法与 `HomeScreen` 的 `HomeShellInputs` 那套一致：分组入参 + 函数体内本地别名，
既有门一字不改）。

## 4. 明确不做

- 拆 Gradle 模块、引入 Hilt：收益要等团队规模，当前单模块编译 2 分钟。
- 把源码扫描门整体改写：48 枚里没有一枚能被证明冗余（见 `2026-12-01-test-gate-inventory.md`），本轮只随加深顺带删「因为接口不表达顺序才存在」的那几条。
- 改缓冲参数、改同步阈值、改撤销窗口时长：这些是既有判据，不属于架构演进。

## 4.5 全量验证读数（2026-12-03 收尾）

| 项 | 读数 |
|---|---|
| 全量单测 | 1577 用例 / 0 失败（本轮起点 1566） |
| ktlint | 0 问题 |
| 文档门 | 58 项通过 |
| CI | #62（workflow_dispatch, perf）三步全绿 |

## 5. 验证矩阵（每批必跑）

```bash
./gradlew testDebugUnitTest                       # 全量 1582 用例
ktlint "app/src/**/*.kt" "*.gradle.kts"           # 格式门
bash tools/agents_doc_check.sh                    # 文档-代码一致性（58 项）
git push  # 让 CI 独立跑一遍，不看本地结论
```

真机项（无法在 JVM 验）：预测返回四条路径、检查页返回不闪、多路播放无破音、缩略图跨进程。
