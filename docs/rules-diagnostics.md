# 诊断与取证（VideoCompare）

> 本文件是 `AGENTS.md` 的下沉明细，**排查问题、取证据、改日志/崩溃报告/探针前必读**。
> 常驻指针在 `AGENTS.md` §8「诊断与取证流程」。

**运行日志 = 应用内手动开关（设置→诊断），与构建类型无关，纯手机可导出（不需 adb）**，每次启动清空一次。基标：`RuntimeLog`（内存环形缓冲 CAP=2000 + 异步落盘 `filesDir/runtime.log`，写盘队列是 `ArrayBlockingQueue(256)` + **计数式拒收**（原 `DiscardPolicy` 静默丢行，导出的是「看似完整实际漏行」的日志）；`droppedCount()` 计入队列拒收与 CAP 淘汰，导出头必打）。实测约 3.1 行/秒 → 只覆盖最近 **10.7 分钟**，更早的被冲掉，导出要趁早。**导出按钮的判据是 `RuntimeLog.hasContent()`（有没有内容），🚫 不是开关状态**：关开关不删内容（只有导出成功后的 `clear()` 才删），拿开关当判据会出现「数据在、按钮却灰着」而导不出来（`RuntimeLogTest` + `SettingsDialogLayoutTest` 各守一面）。诊断页行内只有「开关 + 日志按钮」，**不放任何状态文字/容量条/「无记录」**（按钮亮灰已表达）；日志的查看/复制/导出三个入口合并在「日志」弹窗里。**日志开关一拨开就生效**，用 `SnackbarHost` 轻提示（就四个字「开始记录」，🚫 不附说明词）（🚫 弹窗打断、🚫 做成确认弹窗——那样开关拨到位却没在记；⚠ `SnackbarHostState` 必须 `remember`，否则每次重组换实例、提示永不显示）。**只有崩溃报告导出要二次确认**，弹窗标题「崩溃报告」、内容**就是本次落盘路径**（`crashReportTargetPath`，🚫 不写提示词）；日志导出不要确认。**系统级退出记录（`getHistoricalProcessExitReasons`）读的是系统记录、不随应用数据清除**——🚫 把它当「本次可导出的崩溃报告」：导出只清 SharedPreferences 会让同一条旧记录每次启动复活（用户报的 bug）；用已导出时间戳过滤（`CrashReporterTest` 两态门：导出过的不复活、导出后新崩的仍要报）。

**导出成功后 `RuntimeLog.clear()` + `crashReporter.clear()` 并置 `crashReportAvailable=false`**——不自动清就会「同一份旧报告跟着每一份导出反复出现」，把「这次有没有崩」淹没。**判断有无新崩溃一律看报告里的 `timestamp=` 是否晚于安装时间**。设置页副文本须反映真实有无。

标记命名：`player:`(playbackState)、`players:rebuildAll`、`buffer:start/end`(附 `spinner`/`seekAligned`/`dec=`/`lost`)、`bitrate:`、`coord:`(drift/reseek)、`hb pos=…|rN:state硬软fps(src:帧率)`(2.5s 心跳，画解码墙时间线)、`frame ui=…fps disp=…Hz slow=` + `frame-gap`、`java heap=…/… gc=`(每 2.5s)、`mem`/`logQ=`(每 10s，`Debug.getMemoryInfo` 自己占主线程 33~50%，故降频)、`recomp`、`display:`、`hot`(主线程栈采样)、`pv:`(表面重绑/归还)、`flip:`(页面过渡逐帧)、`crop:`、`hold`/`hold-end`、`resume:seekTo`、`reload:seekTo`、`activity:configChange`、`degraded src=…`。

**崩溃三条通道**：Java 崩溃走 `setDefaultUncaughtExceptionHandler` 写 `last_report`；native abort / 低内存被杀 / ANR **不走该 handler**，只能靠 `getHistoricalProcessExitReasons(pkg, 0, 5)`（**pid 必须传 0**——传 `Process.myPid()` 只查当前活着这个 pid 的旧记录，被 SIGKILL 的那次 pid 不同永远查不到）。`exportableReport()` 无栈时回落系统级退出摘要，`hasExportableReport()` 决定导出按钮可用性；崩溃报告本身带上 `state=` 现场读数（`CrashReporter.stateProvider`）——两次崩溃的栈落在毫无关系的地方，只看栈无法归因。

**写盘队列与堆归因**：`RuntimeLog` 用 `ThreadPoolExecutor` + `ArrayBlockingQueue(256)` + `DiscardPolicy`（🚫 不用无界队列——每行日志新建 `FileOutputStream` 开关一次文件，低内存设备上写盘跟不上就无限积压，积压项是待写闭包），`clear()` 顺带清空队列。**开日志与不开日志的堆走势必须分开比较**。拿到「无栈崩溃」（`Failed to allocate a N byte allocation ... <1% of heap free after GC`）时指向的是**存活对象占满堆**，不是某处申请大块、更不是缓冲配置——此时不要沿「缓冲吃内存」续猜，直接上归因读数 `memoryAttributionLine()`（`Debug.getMemoryInfo` 分类统计 + 预览帧与缩略图实际占用；它在主线程自己占 33~50%，故降频）与零成本的每拍 `java heap=…/… gc=` 行（`Runtime` 字段 + `Debug.getRuntimeStat`），用 GC 计数区分「持续攀爬＝泄漏」与「尖峰后回落＝突发分配」。

**无电脑时的采集面 = 运行日志 + 自建应用内探针**（READ_LOGS 普通应用拿不到）。现有探针：`FrameJankSampler`（帧耗时分布/刷新率/慢帧归属）、`MainThreadSampler`（主线程栈采样热点）、`RecompositionProbe`（重组计数与布局耗时）——均已核实为有界，不是泄漏源。**性能/卡顿类问题优先用探针取直接读数，别只用加日志行堆轮次**；一个假设被自己的数据否证时，立刻换能直接读数的观测手段，不要再用同一仪表续试下一个假设。
