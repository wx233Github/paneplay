# 设计记录 · 构建与交付

> `docs/design-log.md` 的分册之一（2026-12-02 拆分，内容逐字未改）。按主题收纳，新增记录追加到对应分册。

## 2026-10-19 第四轮：真机仍偏 16dp 的根因 + 内部版本号

**症状**：新包（1592a28）装机后，⋮ 菜单右边距仍是 32dp（实测新截图 88px）。实验室同一几何是 16dp。
说明代码在设备上多补了一次。

**根因**：`positionOnScreen()` 对 `contentOffset` 的反应在各实现里不一致 —— 真机上它**不含**我们施加的
位移，而我按「含」去还原（`rawRight = 测量值 + shiftPx`），等于把位移算了两遍；上界 `coerceIn` 把它
钉在 16dp，于是「稳定地多推 16dp」。实验室里它含位移，所以两边结论相反。

**改法**：不再做「还原」——只在 **`shiftPx == 0`** 时采信读数（此时测量值就是 M3 原位置），量到就锁死
（`rawRightPx >= 0` 直接返回）。两种实现（含/不含 offset）都对。复位从「打开时」挪到「关闭时」：
打开时复位与 popup 首次 layout 的先后不保证，可能把刚量到的位移又清掉。
## 内部版本号（用户要求）

排障时「你装的是哪个包」只能靠这个答，之前靠包文件时间戳推断、来回确认三轮。做法：构建时注入
`GIT_HASH`（`git rev-parse --short HEAD`）与 `GIT_TIME`（提交时间），「关于 → 版本」显示成
`0.1.0 · perf · <hash> <提交时间>`。不写「构建时刻」——那会让配置缓存每次失效，且同一提交会出现多个版本。
## 2026-10-27 低内存构建口径（OOM 止血）

这台机器 1.9G 物理内存，`assemblePerf --rerun-tasks` 的 D8 合并反复 OOM（`D8: java.lang.OutOfMemoryError`），
甚至把整轮单测杀掉（日志停在 `> Task :app:testDebugUnitTest`，无 BUILD 行）。调整并实测：

| 参数 | 改前 | 改后 | 结果 |
|---|---|---|---|
| `org.gradle.jvmargs` | `-Xmx1024m` | **`-Xmx768m`** | 可用 |
| `kotlin.daemon.jvmargs` | `-Xmx768m` | `-Xmx768m`（试过 512m） | **512m 编译直接 OOM**，必须留 768m |
| `org.gradle.parallel` | `true` | **`false`** | 峰值显著下降 |
| 命令行 | 默认 workers | **`--max-workers=1`** | 全量单测 5m29s 通过，结束后仍余 ~1GB |

纪律：先 `./gradlew --stop && pkill -f KotlinCompileDaemon` 再跑；**不要**在测试与出包之间不清理就连跑。
## 2026-11-01 续四：设置页入场「整屏白闪」的真根因（底页算成 `−p·宽`）+ 版本行补构建时刻

**用户报障**：「tab 切到设置页动画不一致」（7.23s 录屏），并纠正我上一轮把原因归到顶栏：不一致的是**切入切出设置页这一下本身**，和另外三个页面对不上。

**帧证据**（1080×2376 / 30fps，逐帧量白色像素列）：

| 时刻 | 纯白（`r=g=b≥249`）列占比 | 说明 |
|---|---|---|
| 5.067s（进场首帧） | **87%** | 整屏几乎全白 |
| 5.101s | 4% | 白带收缩到屏幕中部 |
| 5.134s | 2% | 缝消失 |

同一位置量 tab→tab 切换（1.37s）：没有任何纯白列，两层严丝合缝地铺满。

**根因**：`PredictivePageBackHost` 的 Destination 底页位移写成 `−p·宽`，而前景是 `+p·宽` —— 两层**朝相反方向同时离开屏幕**。进场时 `p` 从 1 开始，等于底页一上来就在 `−1·宽`（整屏外），前景在 `+1·宽`（整屏外），中间露出 `(2p−1)` 屏宽的白底，再随动画合拢。这是「整屏白闪一下再拼回来」，和 tab 的「一张横条整体平移」完全不是一回事。

**改法**：底页 `(p−1)·宽`。这样两层**永远正好差一屏**（底页在前景左边一格），进场 = 整条左移一屏、退场 = 整条右移一屏，与 `AnimatedContent` 里 tab 的 `slideIn/slideOut` 几何完全一致。

**为什么原有的三枚像素门都是绿的**：它们只取 x=5%（靠左，任何写法的底页都盖得住）和 x=80%（前景），中间的缝正好落在采样点之间；而源码门只能证明表达式在，证明不了两个表达式加起来是什么形状。新门 `destinationKeepsTheBackdropAdjacentToTheForeground` 专门取 **x=45% / 55%**：p=0.6 时底页铺到 0.6W，这两点必须是底页；写回 `−p·宽` 时实测 `r=g=b=250`（窗口白底），与真机读数同形。

**顺带**（同一次交付）：`GIT_HASH`/`GIT_TIME` 随提交固定，未提交的重复出包在关于页完全一样 —— 而这正是当初加内部版本号要解决的「分清装的是哪个包」。版本行末尾加 `· 包 MM-DD HH:MM`，值由 `-PbuildStamp` 注入，**默认空**：日常构建不传，配置缓存照旧命中；只有交付那一次传入，本来就要整包重建，多一次缓存失效无感。门 `aboutShowsTheInternalBuildId` 扩成三问（注入方式、默认空、版本行真的拼上去）。

**仍未统一的一处**（未改，等拍板）：tab 切换时顶栏在 `Scaffold(topBar)` 槽里不动、标题原地瞬变（`title = activeTab.label`）；设置页是一整窗页，顶栏跟着滑。要让两者彻底同形需把顶栏搬进滑动层（三形态各渲染一份）。
## 2026-11-16（四续）构建时刻必须每次现算，不能留在 BuildConfig

**症状**：上一轮把 `BUILD_STAMP` 从「默认空」改成「没传就取此刻」后，04:57 出的包里版本行写着 `· 包 11-16 03:14`。

**根因**：值是在**配置阶段**算的，而 Gradle 配置缓存会把它连同整份配置一起冻住——同一会话里后续构建复用那条缓存，时间戳就永远停在第一次算出来的那一刻。`--rerun-tasks` 只重跑任务、不重跑配置，所以交付包也躲不过。

**改法**：`app/build.gradle.kts` 新增 `generateBuildStamp` 任务（`outputs.upToDateWhen { false }`，`preBuild` 依赖它），每次构建往 `build/generated/buildStampRes/values/build_stamp.xml` 写一份字符串资源；版本行读 `stringResource(R.string.build_stamp)`，播放进度日志也改读它。`BuildConfig.BUILD_STAMP` 字段整块删掉（留着会变成两个真源）。实测：连续两次跑该任务，值从 `05:13` 变 `05:14`。

**踩到的坑**：AGP 拒绝把 `Provider` 交给 `sourceSets`（`You cannot add Provider instances to the Android SourceSet API`），只能用 `File(layout.buildDirectory.get().asFile, "generated/buildStampRes")` 这种静态路径，任务依赖自己挂在 `preBuild` 上。另外 `SettingsDialog.kt` 在 `ui.theme` 包下，`R` 要显式 import。
