# 诊断与取证（PanePlay）

> 本文件是 `AGENTS.md` 的下沉明细，**排查问题、取证据、改日志/崩溃报告/探针前必读**。
> 常驻指针在 `AGENTS.md` §8「诊断与取证流程」。

### 运行日志与导出判据

**运行日志 = 应用内手动开关（设置→诊断），与构建类型无关，纯手机可导出（不需 adb）**，每次启动清空一次。基标：`RuntimeLog`（内存环形缓冲 CAP=2000 + 异步落盘 `filesDir/runtime.log`，写盘队列是 `ArrayBlockingQueue(256)` + **计数式拒收**（原 `DiscardPolicy` 静默丢行，导出的是「看似完整实际漏行」的日志）；
`droppedCount()` 计入队列拒收与 CAP 淘汰，导出头必打）。实测约 3.1 行/秒 → 只覆盖最近 **10.7 分钟**，更早的被冲掉，导出要趁早。**导出按钮的判据是 `RuntimeLog.hasContent()`（有没有内容），不是开关状态**：关开关不删内容（只有导出成功后的 `clear()` 才删），拿开关当判据会出现「数据在、按钮却灰着」而导不出来（`RuntimeLogTest` + `SettingsDialogLayoutTest` 各守一面）。
诊断页行内只有「开关 + 日志按钮」，**不放任何状态文字/容量条/「无记录」**（按钮亮灰已表达）；日志的查看/复制/导出三个入口合并在「日志」弹窗里。**日志开关一拨开就生效**，用 `SnackbarHost` 轻提示（就四个字「开始记录」，不附说明词）（禁止弹窗打断、禁止做成确认弹窗——那样开关拨到位却没在记；
`SnackbarHostState` 必须 `remember`，否则每次重组换实例、提示永不显示）。**只有崩溃报告导出要二次确认**，弹窗标题「崩溃报告」、内容**就是本次落盘路径**（`crashReportTargetPath`，不写提示词）；
日志导出不要确认。**系统级退出记录（`getHistoricalProcessExitReasons`）读的是系统记录、不随应用数据清除**——禁止把它当「本次可导出的崩溃报告」：导出只清 SharedPreferences 会让同一条旧记录每次启动复活（用户报的 bug）；
用已导出时间戳过滤（`CrashReporterTest` 两态门：导出过的不复活、导出后新崩的仍要报）。

### 导出后的清理

**导出成功后 `RuntimeLog.clear()` + `crashReporter.clear()` 并置 `crashReportAvailable=false`**——不自动清就会「同一份旧报告跟着每一份导出反复出现」，把「这次有没有崩」淹没。**判断有无新崩溃一律看报告里的 `timestamp=` 是否晚于安装时间**。设置页副文本须反映真实有无。

### 日志标记命名

标记命名：`player:`(playbackState)、`players:rebuildAll`、`buffer:start/end`(附 `spinner`/`seekAligned`/`dec=`/`lost`)、`bitrate:`、`coord:`(drift/reseek)、`hb pos=…|rN:state硬软fps(src:帧率)`(2.5s 心跳，画解码墙时间线)、`frame ui=…fps disp=…Hz slow=` + `frame-gap`、`java heap=…/… gc=`(每 2.5s)、`mem`/`logQ=`(每 10s，`Debug.getMemoryInfo` 自己占主线程 33~50%，故降频)、`recomp`、`display:`、`hot`(主线程栈采样)、`pv:`(表面重绑/归还)、`flip:`(页面过渡逐帧)、`crop:`、`hold`/`hold-end`、`resume:seekTo`、`reload:seekTo`、`activity:configChange`、`degraded src=…`、`dv:probe`(TS 杜比视界信令探针)、`lib:`(视频库：查询/扫描/缓存/所有文件访问/权限跳转)、`pip:`(画中画进出与比例)、`notif:`(后台播放通知权限的状态与跳转)。

### 崩溃三条通道

**崩溃三条通道**：Java 崩溃走 `setDefaultUncaughtExceptionHandler` 写 `last_report`；native abort / 低内存被杀 / ANR **不走该 handler**，只能靠 `getHistoricalProcessExitReasons(pkg, 0, 5)`（**pid 必须传 0**——传 `Process.myPid()` 只查当前活着这个 pid 的旧记录，被 SIGKILL 的那次 pid 不同永远查不到）。
`exportableReport()` 无栈时回落系统级退出摘要，`hasExportableReport()` 决定导出按钮可用性；崩溃报告本身带上 `state=` 现场读数（`CrashReporter.stateProvider`）——两次崩溃的栈落在毫无关系的地方，只看栈无法归因。
**报告必须带 `build=` 行（版本 · 变体 · 安装于 <时间>）**：`versionName` 恒为 `0.1.0`，同一天多轮包写出来完全一样，没有它就无法判定报告来自哪个包。**且 `last_report` 存的是格式化文本、SharedPreferences 不随覆盖安装清除 —— 报告必须记下产生它的安装时间（`report_installed_at`），`install()` 里先作废上一版留下的报告**（安装时间不符即整份丢弃）；
同理系统级退出记录只认 `timestamp >= 本包安装时间`。不加这两道过滤，换包后首次启动就会把上一版的崩溃当成「新包崩了」（2026-09-22 连踩两轮：装着 17:48 的包、三次导出拿到逐字节相同的 02:12 报告，而报告里没有本包必然产生的 `build=` 行 —— 那正是「这份不是新包产生的」的判据）。
**启动后几秒内的崩溃来不及开运行日志**（日志要手动拨开关且 `init()` 每次启动清文件），故关键路径的读数另存一份与开关无关的快照（如 `VideoThumbnailReader.lastDiagnostic`）并由 `stateProvider` 带进每份报告。
**原生崩溃（`REASON_CRASH_NATIVE`）必须采 `getTraceInputStream()` 并打信号行 + `backtrace:` 段**（`traceSummary`，上限 24 帧）：这类崩溃**没有 Java 栈**，Java 侧 `try/catch` 与 `runCatching` 一律无效，不采 tombstone 就只剩一句「Native崩溃」，无从归因（2026-09-22 实证：报告仅两行，除了「是 native 崩」什么也判不出）。
完整 tombstone 可达数百 KB，只截摘要。

### 写盘队列与堆归因

**写盘队列与堆归因**：`RuntimeLog` 用 `ThreadPoolExecutor` + `ArrayBlockingQueue(256)` + `DiscardPolicy`（不用无界队列——每行日志新建 `FileOutputStream` 开关一次文件，低内存设备上写盘跟不上就无限积压，积压项是待写闭包），`clear()` 顺带清空队列。
**开日志与不开日志的堆走势必须分开比较**。拿到「无栈崩溃」（`Failed to allocate a N byte allocation ... <1% of heap free after GC`）时指向的是**存活对象占满堆**，不是某处申请大块、更不是缓冲配置——此时不要沿「缓冲吃内存」续猜，直接上归因读数 `memoryAttributionLine()`（`Debug.getMemoryInfo` 分类统计 + 预览帧与缩略图实际占用；
它在主线程自己占 33~50%，故降频）与零成本的每拍 `java heap=…/… gc=` 行（`Runtime` 字段 + `Debug.getRuntimeStat`），用 GC 计数区分「持续攀爬＝泄漏」与「尖峰后回落＝突发分配」。

### 无电脑时的采集面（应用内探针）

**无电脑时的采集面 = 运行日志 + 自建应用内探针**（READ_LOGS 普通应用拿不到）。现有探针：`FrameJankSampler`（帧耗时分布/刷新率/慢帧归属）、`MainThreadSampler`（主线程栈采样热点）、`RecompositionProbe`（重组计数与布局耗时）——均已核实为有界，不是泄漏源。**性能/卡顿类问题优先用探针取直接读数，别只用加日志行堆轮次**；一个假设被自己的数据否证时，立刻换能直接读数的观测手段，不要再用同一仪表续试下一个假设。

### 崩溃面包屑（native 崩溃定位）

**定位 native 崩溃只能靠 `CrashBreadcrumb`（崩溃面包屑）**：`CrashBreadcrumb.mark(step)` 在关键路径**同步 append 落盘**（`File.appendText`，不排队）、**不受运行日志开关控制**、**启动不清空**（崩溃后重启仍读得到），由 `CrashReporter.exportableReport()` 输出为「崩溃前面包屑」段。
三处必须遵守：① 埋点要打在**操作之前**（崩在操作内部时，之后的埋点永不执行——这正是区分「崩在 acquire」与「崩在其后」的判据）；② 禁止改成异步/队列写盘，也不得复用它处（`RuntimeLog` 默认关 + 异步 + `clear()` 删文件，三条都不满足）；
③ 清理时机与 `crashReporter.clear()` 一致，**不得**在导出运行日志时清（否则崩后重启读不到）。面包屑是 tombstone 取不到时唯一的「崩在哪一步」来源。
