# 设计记录 · 播放、同步与解码

> `docs/design-log.md` 的分册之一（2026-12-02 拆分，内容逐字未改）。按主题收纳，新增记录追加到对应分册。

## 三、独立路（detached）

**「独立」曾名不副实**：早期独立只对 seek/循环/纠偏生效、不对速度生效，用户报「独立视频的逻辑没有了」→ 现同步档下独立路也走单路速度。

**播放作用域分两档是 2026-09-13 拍板改的**：旧契约是「独立路位置独立、播放不独立」。

**恢复时独立路并入全局 seek 对齐链路**：原先独立路走旁路入口，在「全部 READY 之前」就下 seek，与同步路的统一时序落在不同媒体管线阶段，日志实测独立路比同步路晚 601ms 出画面（同步 +92ms / 独立 +693ms）。

**恢复时独立路批量落位**：原先逐路 `seekSource`，而它每调用一次就把**全体**同步路写进 `lastExplicitSeekAtMs`（显式 seek 后 2 秒不纠偏的窗口），4 路连点等于恢复期间位置循环被整体静默——用户报「点独立播放后退出重进，独立路加载明显变慢」。

**`onSourceDetach` 必须 saveSession**：detachedSources 随会话持久化，不存盘退出即丢。
## 四、seek、同步与音频

**`dispatchSeek` 的资格快照必须在 seek 之前取**：`seekTo` 会立刻让路离开 READY，若用 seek 之后的 `isReady` 反查已派发集合，集合恒为空 → 每拍重新 `pause+seekTo`。真机日志：一次全局 seek 被放大成十余轮解码器 flush，掉帧 lost 9→81。

**ENDED 且目标贴近片尾视为已到位**：若任何 ENDED 都判未到位，被 clamp 到自身时长的短路一到即 ENDED，长短不一会话的全局 seek/恢复永不 settle（800ms 超时作废后全路停 0）。

**seek 期间禁止单路抢跑**：先就绪的路去追移动中的逻辑位置会反复 seek → 无限转圈。seek 期间所有路先 pause 定位到同一目标，全部就绪后统一 play。

**漂移纠偏死区 120ms（进）/ 40ms（出）**：2306 日志的 `driftspeed` 逐次读数显示漂移生命周期是 `d=0 → 73 → 72 → 0`，每 9 秒一轮；按 2.5s 心跳位对比算出漂移增速**恰好 0.9ms/s**——9 秒只攒得出 8ms，不可能从 0 涨到 73。那 ±70ms 是**周期性量测台阶**（渲染帧位置相对逻辑时钟的整帧量化），不存在的累积漂移。此前所有阈值调参（20→60ms、驻留 700ms、双阈值滞回、方向锁）都在追这个不存在的东西：每 9 秒为一次台阶改两次速，代价是音频爆点，收益近乎零（追完仍残留 5ms）。2319 日志实测：85 秒稳态播放 `spdW` 冻结在 2（改前 93 秒 26 次），`skips=3` 不再增长。

**教训：`spdW` 这类总量计数器读不出「抖动 / 真漂移 / 周期性台阶」**，必须先有逐次的原因读数（`driftspeed` 行）再调参数。

**破音真根因 = 纠偏反复改速触发音频管线排空**：`DefaultAudioSink.setPlaybackParameters` 在 AudioTrack 已初始化时置 `afterDrainParameters`，每改一次速就 drain 一次音频处理器链（Sonic 被 flush → 不连续 → 破音）。真机日志 `audio:underrun` **0 次**（解码没饿着 AudioTrack）而 `skips` 以 8~20 次/秒增长，两者并置即锁定「改速」而非「解码」。三项配套：`setEnableAudioTrackPlaybackParams(true)`（改速走 AudioTrack 混音器层即时生效）、双阈值滞回（单阈值必然极限环：追到阈值内就停 → 恢复 1.0x → 漂移再超标 → 又追，实测 0.25 次/秒）、改速最小驻留 700ms。

**追不上的路要主动退避**：某路解码跟不上时，每次 reseek 都让它重新进 BUFFERING（真机 690/1505/202ms），缓冲期间又落后 → 漂移再超阈值 → 再拽，每 2 秒一轮永不停。判定**不能**用「连续 N 次没落进容差」——那种路每次都落到了目标、只是站不住（1~2 秒内又落后回去），会一直自愈、永不触发。

**降级必须告知 SyncCoordinator**：coordinator 原先不知道降级，`correctDrift` 每 2 秒把降级路 reseek 一次，reseek 让它重新 BUFFERING、回 READY 又立刻撤销降级，形成「降级 → 拽回 → 再缓冲」死循环（真机 2154 日志：65 秒 12 次 reseek、该路全程 spinner、累计丢帧 1951 而另一路仅 96）。

**恢复位取法与写回抑制**：恢复块取 logicalPos 不能恒用 `lastPositions[refIdx]`——参考路已独立时它只是独立媒体位。恢复 seek settle 后、`playAt` 未从恢复位走起前，写回块不得把 logicalPositionMs 读回实时低值（1249 日志实锤：pos=2705 被拖到 1554）。

**autoReplay 不得在存档前重置**：先重置再 `saveSession` 会把 false 写进存档、恢复读不回。

**长按变速的音频边界归口（2026-09-14）**：`isMuted` 用户可见、随会话存档持久化，而 `endHoldStep` 有一条在恢复之前 return 的路径（`holdWasPlaying` 缺失）——静音就永久残留，且旧代码 `enabled = !isMuted` 会把用户锁死在不可交互的弹层里。历史上 `55873fa` 把长按收进同步集合后，长按**一路**会静音**所有同步路**。

**恢复会话时的音频写入必须去重**：`applyAudioSelection` 会被连环调用十余次（setMuted/setAudioVolume/每路音量与静音各一次），不去重则 6ms 内下发 56 次、每次都重建 trackSelectionParameters；因此按路记录已下发的音轨开关与目标音量、值未变即跳过。

**变速期进度条位置回写**：抑制位不能用 `isSeeking`（该属性含 `isHoldStepping()`，变速时恒 true 会把放行反杀）；曾用 `holdStepMode` 具名量表达「逐跳模式」，逐跳回看删除后该量恒 false，仅作读法保留。

**`sourceSeekCommit` 漏 detached 分支**：独立路拖进度条不响应，却把其余同步路拉去对齐。

**播放态 UI 读「请求」不读「出帧」**：`ExoPlayer.isPlaying` 表示正在出帧，缓冲期为 false——读它会让缓冲 spinner 不显示、重缓冲时图标闪回「播放」。裸 ExoPlayer 状态不驱动 Compose 重组，必须经可观察镜像。
## 六、页面过渡与视频表面

**SurfaceView 是独立 Surface**，不能像普通视图一样可靠参与父容器的裁剪、位移与叠放（同画布裁剪拼接路径因此必须用 TextureView）。

**旋转黑屏**：重绑是毒药（`clearVideoSurfaceView→setVideoSurfaceView` 会引爆 `ERROR_CODE_UNSPECIFIED`），重建兜底已删。

**检查页表面归还**：瞬态表面拆绑时 `pv.player=null` 会把 player 的 video surface 清成 null，必须把工作区那只 view 先 `player=null` 再赋回原 player 才算真重绑——`PlayerView.setPlayer` 对同一实例直接早退（media3 1.11.0 字节码 `this.player == player → return`；2026-09-19 升级后复核仍在），早退则 surface 永不归还、工作区黑一帧（落地闪真根因）。

**落地闪两条真根因**：① 复位时机——`setPredictiveProgress(0f)` 排在导航之前会把「恢复 identity 的离场页」画上屏幕（`performBack` 携带的 `pause()`/`saveSession()` 慢帧）；② 变换归属——变换只认手势开始时定性的离场页，不认实时 page，否则残留 progress 会错变换刚上台的页面。复位还须等换页真正落地：组合感知到 destination 变化比 commit 晚 31~60ms，抢跑会让离场页停在屏幕上几帧。

**黑帧定性**：player 的 video surface 在两个 View 之间搬动 = 解码器 flush + 从关键帧重解（暂停态同样），这段是**纯黑 80~150ms**；挪「归还时机」只是把黑帧搬到别处露出。彻底解（后置）：检查页不持有活表面，进页时逐路 PixelCopy 抓帧显示位图。

**不上 NavHost**：底层页必须常驻组合，PlayerView 表面才能全程不搬迁；NavHost 会真正卸载离场页触发重绑（=黑帧），其返回栈/深链/状态保存本项目全用不到，官方也明说「拦截根 Activity 返回会禁用回桌面动画」。代价是手写方须自己维护「动画跑完→换页→复位」的严格顺序。

**返回预测动效**：AOSP 跨 Activity 两段式。曾试过纯位移翻页模型，已撤回。
## 二十六、第七轮真机反馈（2026-09-16）：面板横屏行距 + 设置页暗化残留 + 进播放页闪一帧

### 横屏控制面板「播放与显示的选项都粘在一起」

不是横向被拉伸（实测胶囊宽 74dp、右余量 76dp 都正常），而是**纵向相邻行首尾相接**：
`SettingRow` 只有 `heightIn(min = 40.dp)`，而胶囊本身就是 40dp 高，三行紧挨时
「布局」`bottom=548` / 「步进模式」`top=548`、`bottom=588` / 「步长」`top=588` ——竖直间隙 **0dp**。
成排读起来像一整块，竖屏因为行数少一直没被注意。

修法：`SettingRow` 加 `modifier` 参数，`SegSettingRow` 的 inline 分支传
`Modifier.padding(vertical = 4.dp)`（等价 8dp 行距）。

**这道门原先只有竖屏 390/320dp 两档，横屏从未被任何出图/断言覆盖**——所以问题一路漏到用户手上。
新增横屏 480dp 档（真机 SHORT_LANDSCAPE 上面板宽 = `(屏宽−96).coerceAtMost(480)`），
并按**节点边界**断言相邻行间隙 ≥3dp（`pillRowsAreNotTouchingInLandscape` / `...InPortrait`），
反向实验（去掉纵向留白）实测两条都红：`间隙只有 0.0dp`。

### 设置页返回后「还是变暗」

上一轮只修了页面级 `settlePredictiveBack` 的取消分支，**设置页那层 scrim 的渲染条件**
没改。它画在 `AnimatedVisibility` **外面**（覆盖层淡出后它仍在组合里），条件只有
`settingsProgress > 0 || settingsFling > 0`：只要进度被任何路径留在 (0,1)，黑罩就永久压在底下的
播放器上。修法：条件叠 `settingsOpen &&`——设置页开着时这层被整屏页盖住、本来也看不见，
不误伤任何可见状态。另在 `closeSettings()` 落一行读数（`settings:close p= f=`），
真机若再报，日志直接给出残值、不必再靠肉眼猜是哪条路径留的。

### 从项目页进入播放页「会闪一下」

`loadVideos` 里 `appDestination = COMPARE` 之后，进入动画的起点是由
`LaunchedEffect(appDestination)` 置的——effect 在**组合之后**才跑，于是目的地变化的那一帧
先以 identity（x=0，整页已就位）画一次，下一帧才跳到屏外开始滑入。

修法：抽 `beginEntryAnimation()`，在赋值**同一拍**调用（`LaunchedEffect` 里的调用保留为幂等兜底）。
加 `enteringFromAnotherPage` 守卫：`loadVideos` 也会被「Activity 重建后恢复」调用，那时已在播放页，
再滑一次是多余的整屏位移。

门：`entryAnimationStartsAtTheSameBeatAsNavigation`（`appDestination = COMPARE` 之后必须紧跟
`if (enteringFromAnotherPage) beginEntryAnimation()`，且该函数只允许一处实现）、
`settingsScrimRequiresSettingsOpen`。两条各自反向实验实测变红。

### 本轮提交前发现的一处不确定项（记录，未动手）

「回到上次播放没有对同步模式的独立视频处理」是上一轮（第六轮）的反馈项，本轮未复现、
未取证，也不在本次三条之内——根因未确认前不猜改（全局 §5）。留待有日志/复现路径时再定位。

### 设置页进场动画（2026-09-17）

原先打开设置只有 `AnimatedVisibility` 的默认淡入，在 4 路视频之上读起来像「突然盖上来」。
补一条**从右缘整屏滑入**，取值与曲线直接复用 `PredictiveBackMotion`：这正是本项目
「点进子页」已定的动画语言（`slideInHorizontally(initialOffsetX = { it })` + 420ms 减速 +
`enterInterpolator`），设置页作为同级整屏页不该另起一条曲线。

三个持有量分开，互不复位：

| 量 | 驱动 |
|---|---|
| `settingsPredictiveProgress` / `settingsPredictiveFling` | 手势跟手 + 提交补完（离场） |
| `settingsEntryProgress` / `settingsEntryActive` | 进场那一次动画 |

复用离场那对会让两套状态互相复位（二级页的 `subProgress`/`subEntering` 也是同样理由）。
组合期只读 `settingsEntryActive` 布尔量，浮点值只在 `graphicsLayer` 绘制期读——
与工作区那条铁律同源，否则动画每帧重组整个覆盖层。

`closeSettings()` 里补一句 cancel：进场动画若还在跑，退场淡出会带着「整屏外」的位移走，
观感像又滑了一下；停掉并归位后，退场回到纯淡出（与原行为一致）。

### 「项目页进播放页动画卡顿」——候选定位（尚未取证）

用户报的是**已经装了「组合期不读浮点」那一版**之后的卡顿，所以上一轮那个修复没吃干净。
读代码得到三个候选，都在动画起始的那几帧里，但**是哪一条占主导、现在无从判定**：

| 候选 | 依据 |
|---|---|
| 同一拍有 39 条同步语句 | `beginEntryAnimation()`（L2013）到 `lifecycleScope.launch`（L2053）之间实测 39 条，含 5 个集合 `clear()`、`SeekPreviewCache.clearAndRecycle()`、`coordinator.setActiveSources(emptySet())` |
| 4 路 `player.stop() + clearMediaItems()` | 同段末尾，主线程、每路都要拆解码/表面 |
| 整个 `CompareScreen` 首次套上 `graphicsLayer` | `flipActive` 从 false 翻 true 会把含 4 个 PlayerView 的整棵子树重新渲染进一个图层，且正好与两路 4K60 起播叠在一起 |

**上一轮的日志不能用来定这个案**：`guanlan-runtime-log_0916-2303.txt` 里 `flip:` 行数为 0
（进入动作没被录到），`workspace n=71` 那些窗口对应的是已进页后的操作。
所以这一轮只补取证手段，不改实现（全局 §5：根因不明禁止直接实施修复）：

- `beginEntryAnimation()` / 动画结束各落一行 `flip: enter start dur=…ms` / `flip: enter end`，
  归入既有 `flip:` 族 —— 下次日志里这两行的时间戳就是动画区间，直接与
  `frame ui=… | workspace n=… max=…` 的慢帧数对齐，不必再靠「哪个窗口慢」反推。

进场与退场在 `AnimatedVisibility` 上**不再叠 BUFF 淡入**：位移已承担动画，再叠淡入会在头
150ms 把半透明整页压在 4 路视频上（观感发虚）。参考实现的 `slideInHorizontally` 本身不淡入，
工作区那只也是 `alpha = 1f`。退场保持淡出不变。门 `settingsEntryAnimationIsWiredAndGuarded`
第三条锁这一点（本项目在「scrim 与首页 alpha 两条通路同时开 = 双倍压暗」上已踩过一次，同类收口）。

### 进入播放页卡顿定位（2026-09-17，日志定案）

用户附 `guanlan-runtime-log_0917-1100.txt`。第一条决定性证据来自我上一轮自己加的读数：

```
38.927  flip: enter start dur=420ms   ← ① loadVideos 改 appDestination 同拍
39.064  flip: enter start dur=420ms   ← ② LaunchedEffect(appDestination) 又启动一次
39.507  flip: enter end               ← 只等到 ② 结束
```

`enter start` 共 **4 次**、`enter end` 只 **2 次** —— **进入进度有两个写者**。第二个动画在
39.064ms 把 `entryProgress` 重设回 1：页面「滑到约 65% 啪一下弹回屏外」，随后两个动画逐帧
互相覆盖同一个值（抖动），最后先结束的那个把 `entryActive=false` 摘掉图层（硬切）。

这是我上一轮「修闪一帧」留下的半成品：加了同拍启动却**没删** `LaunchedEffect` 里那份重复实现。
所以「卡顿」的主因不是性能，是**重复动画**——观感坏掉，不是慢。

### 两个主线程 IO：探针点名，非推测

`hot` 采样直接给出函数名与占比，且正落在动画那几帧：

| 热点 | 占比 | 位置 |
|---|---|---|
| `MainActivity.mediaItemFor ⟸ displayNameFor` | 10% | `loadVideos` 循环内，每路一次同步 `ContentResolver.query` |
| `MainActivity.computeBitrateAtReady` | 9% | READY 回调（恒主线程），每路开一次 fd 读文件大小 |

`setMediaItem`（L2189）在 `withContext(Dispatchers.IO)` **块外**，所以整段落主线程。
帧读数佐证：`frame ui=104fps max=124ms slow=19/261`、`ui=91fps max=140ms slow=51/234`。

修法：`displayNameFor` 加缓存并在已有的 IO 块里 `warmDisplayNames(uris)` 预热；
`computeBitrateAtReady` 的文件大小读取挪进 `withContext(IO)`，在飞标记用独立 `HashSet`
（不往 `liveBitrateBps` 塞 `-1` 哨兵——那是数据字段，哨兵被谁格式化了就是假码率）。

**上一轮列的三个候选两个被否掉**：同拍 39 条同步语句、4 路 `stop()+clearMediaItems()`
都没出现在 hot 采样里；`CompareScreen` 首次套 `graphicsLayer` 在 hot 里但基线窗口同样出现，
非进入独有。这正是不猜改的价值——猜就会去优化那 39 条，而真凶是重复动画。

### 自己写出来的两个 bug（记录，供同类排查）

`displayNameCache` 第一版是普通 `HashMap` + `displayNameCache[key]?.let { return it }`：
① 预热在 IO 线程写、主线程读，普通 HashMap 并发扩容会 rehash 成环；
② 显示名**允许为 null**，用「查出来是 null 就重查」等于 null 永不入缓存、缓存形同虚设。
改 `Collections.synchronizedMap`（不用 `ConcurrentHashMap`——它不接受 null 值）+ `containsKey` 判命中。
## 2026-09-17 11:40 真机报「直接进不去播放页了」——上轮 P0 修复自己造成的回归

用户装机后报「直接进不去了播放页了」。日志 `flip: enter start` 有、**`enter end` 一次都没有**：

```
11:40:36.260  flip: enter start dur=420ms   ← 进入播放页
11:40:40.519  flip: fling ...               ← 用户只能靠返回手势出来
```

`beginEntryAnimation()` 只剩「把进度置成 1f（页面在整屏外）」，**没有任何人再把它动画回 0**。
上一轮为消灭「两个写者」把 `LaunchedEffect` 里的重复 `ValueAnimator` 删掉，**却忘了把动画本体
搬进 `beginEntryAnimation`**——两半拆开、各留一处，等于把动画整个删掉。

不可自愈是这次最要命的地方：再点一次视频时 `appDestination` 已是 `COMPARE`，
`enteringFromAnotherPage` 恒 false → 不再启动动画 → 永久停在屏外。

**门为什么没拦住**：旧门判的是「`entryProgress` 写入点恰好 2 处」。删掉动画后恰好剩
「置起点 1 处 + 回项目库复位 1 处」= 2 处，**全绿**。教训：数量类判据只能发现「多了一个写者」，
发现不了「唯一的写者少做了一半」。改成结构性判据——置起点与「动画回就位」必须在**同一个成员**里、
且 `enter start` / `enter end` 两条读数成对。反向实验（把动画本体再删一次）实测变红。

配套两处：① `LaunchedEffect(PROJECTS)` 复位时要连动画一起 `cancel()`，否则下一帧照旧把值写回来；
② `onAnimationCancel` 后 Android **仍会**调 `onAnimationEnd`，用 `cancelled` 把「被打断」与「真跑完」
分开——否则「start/end 成对」这条回归探针会被重入时的假 end 蒙过去。

**假阳性第 5 次**：新门判「`LaunchedEffect(appDestination)` 里不得有 `ValueAnimator`」时，
匹配到了我自己刚写的那句注释（「只清进度的话，在跑的那只 ValueAnimator…」）→ 加 `code()`
先剥整行注释再判。顺带踩一个 Kotlin 坑：**块注释可嵌套**，KDoc 正文里写块注释起始符
会让整个文件变成未闭合注释（`e: Missing '}'` / `Unclosed comment`）。

### 同一函数里只修了一半：`contentResolver.getType` 也是主线程 binder 往返

`mediaItemFor()` 里问 provider 的事实有**两个**：`displayNameFor`（`ContentResolver.query`）
与 `contentResolver.getType`。第一版只缓存了前者，第二次真机采样的 `mediaItemFor` **仍有 17%（x6）**
—— 剩下的就是 getType。两者同类、同函数、同拍，必须成对缓存（`resolverMimeCache` +
`warmUriQueries` 一次预热两个）。`isVideoUri()` 是同一个函数的兄弟调用点，一并走缓存。

门也按「成对」写：既判两个缓存都存在，也判它们的**热路径**（`mediaItemFor` / `isVideoUri`）
不得直拨 `contentResolver.getType`。两条反向实验（绕过缓存 / 预热只留一个）各自实测变红。

### 1212 日志复核：P1 早已修好、P0「表面重建」被自家读数否掉、P2 仪器确实在说谎

**① P1 不是「只做了一半」，是早就在包里了。** 上一轮我说 `contentResolver.getType` 还漏在
主线程、`mediaItemFor` 仍有 17%——**错**。`resolverMimeCache` + `warmUriQueries` 在
提交 `203fd44`（12:09:39）里，而用户装的那个包构建于 12:09:09、**编辑早于构建**，解 dex
两个符号都在包内；1212 日志里 `mediaItemFor` 的 hot 采样为 **0 条**（1100 日志有 3 条）。
我当时引的两行「还是主线程」是**我自己写的解释性注释**，不是调用点。

**② P0「CompareScreen 不常驻 → 每次重建 PlayerView」确实存在，但没有我说的那么贵，
而且不是违规。** 实测每次进页 420ms 动画的成本归属（4 次样本均值）：

| 环节 | 成本 | 占比 |
|---|---|---|
| 表面 inflate（`pv: factory`×4） | 64ms | 10~17% |
| `loadVideos` 同步序言（stop/clear/setMediaItem/prepare×4） | 123ms | ~27% |
| 解码/缓冲到首帧 | 272ms | ~59% |
| 合计 | 458ms | |

我引的 AGENTS 第 187 行是「**底层页**（项目库/工作区）必须常驻组合」——进播放页时项目库
**确实**常驻；回项目库时离场的是顶层（对比页）。规则约束的是**下层不被卸载**，没有禁止
顶层离场释放。所以「违反明文」这条判据本身就是错的：离场释放 4 路解码器与表面是**正确设计**
（否则在项目库页白占 4 个解码会话）。真正剩下的是进入动画头两帧里挤进 64ms inflate
（`pv: factory` 落在 `enter start` 后 +32ms），对应实测 `workspace max=116ms` 那一帧。

**③ P2 坐实：`slow=` 在切刷新率的窗口里系统性失真，因为阈值与行尾 Hz 不同源。**
`effectiveRefreshHz`（判定用）读的是**上一窗**的主导刷新率，行尾打印却是本窗的。进/退播放页
正好是 60↔120Hz 切换的两拍，于是：

| 窗口标签 | n | p99 | 报的 slow | 按本窗阈值应为 |
|---|---|---|---|---|
| 60Hz | 189 | 22ms | **107** | ~0（60Hz 阈值 31ms） |
| 60Hz | 180 | 32ms | **107** | ~2 |
| 120Hz | 266 | 24ms | 2 | ~3 |

按 120Hz 阈值（15ms）才能解释 107 这个数——即阈值读的是**上一窗的 120Hz**、标签写的是
本窗的 60Hz。修法：把阈值与打印 Hz 收口到同一个 `effectiveHz`，并把两条口径都带进读数
（行尾另加 `threshold=Nms`），这样下次复发时数字自证其来源。门 `FrameJankWindowTest`
（60Hz 下 16ms 标准帧不得算慢 / 阈值与 Hz 同源 / 逐界面分解与总数自洽 / 无采样回落 60Hz
且 Hz 与阈值仍同源），反向实验（阈值退回上一窗口径）实测变红。

**④ 因此「P0 = 让 CompareScreen 常驻组合」不做。** 三条独立证据都指向「不值得、且判据站不住」：
① 表面 inflate 只占进页成本的 10~17%，改掉它也省不下那 400ms 媒体准备；
② 我引的 AGENTS 条款约束的是**底层页不被卸载**（进播放页时项目库确实常驻），顶层离场
释放 4 路解码器与表面是**正确设计**——在项目库页白占 4 个解码会话更糟；
③ 真正占 59% 的是解码/缓冲到首帧，与组合结构无关。
按项目规矩（根因不明不实施修复），这轮只记录判据与读数，不动结构。

**⑤ 剩下的真问题要等仪器修好再测。** 修 P2 前，进/退播放页那两个窗口的 `slow=` 恰好
是**错的**（它们是 60Hz 标签 + 上一窗 120Hz 阈值），而我正是拿这两个数当「进页卡顿」
的证据。修完之后 `slow=` 才可信，届时重导一份日志看 `max=` 那一帧落在哪个环节
（`pv: factory` / `buffer:start` / `flip: enter`）——比现在猜结构更省事。
## 2026-09-20 「同步」一词消歧：面板分组改名「时间对齐」

**症状**：同一个词在一屏里指三件事——工具栏的作用域键（同步档/异步档）、工具栏的恢复键（同步恢复）、
控制面板的分组标题（同步）。用户会把「偏移调整」误当成作用域开关。

**处置（只改文案，不动逻辑）**：
- 控制面板分组标题「同步」→「**时间对齐**」。该段装的是「以参考路（REF）为锚点 + 各路偏移 + 区间循环」，
  做的是对齐，标题就该说对齐。
- 工具栏恢复键「同步恢复」→「**恢复对齐**」。它读起来像"恢复同步档"，实际动作是把各路重新拉回逻辑位置；
  「恢复对齐」这个名字在本文档 2026-09-16 那节已经定过（当时为避免三名同词给该动作定的名），此处对齐它。

**为什么不动作用域键**：把上面两处改掉后，「同步」在本产品里只剩「作用域档位」这一个义项，
而项目文档里这个概念本来就叫**作用域**（`docs/rules-playback.md`「播放/暂停作用域分两档」）。
留一个正确的义项比把三个都改掉更省、也更不容易漂移。

**回归保护**：面板分组标题与工具栏标签都没有测试钉住（已 grep 确认），
所以本次只改了文案；`docs/rules-ui.md` 的工具栏顺序清单同步更新。
## 2026-09-21 杜比视界 TS 偏绿 + media3 1.11 爆音：两条根因与方案 A

**症状（用户报障，按出现顺序）**：

| 报障 | 说明 |
|---|---|
| TS 杜比视界画面偏绿 | MP4 正常，`.ts` 偏绿；且**旧版两者都不正常**，所以不是本轮引入的回归 |
| 两路爆音 | 「特定时间段、两路都有」，1.8.1 无此现象 |
| TS 无项目库缩略图 | 用户同意暂缓（`thumb:null ... stage=init`） |

**爆音根因 = media3 升级本身，不是项目代码**。项目音频代码与 1.8.1 时代**逐字节相同**（只差包名），
升到 1.11 后出现爆音。1.11.x 里 `setEnableAudioTrackPlaybackParams` 已废弃、只是转发到
`setEnableAudioOutputPlaybackParameters`，音频管线同时被重做（`AudioSink.configure` 参数改 data class、
`AudioProcessor` 感知 seek、PCM 缓冲默认固定 500ms）。关掉该开关即消失 —— 同一个开关在两代实现下行为不同。
→ 现行值 `setEnableAudioOutputPlaybackParameters(false)`，见 `docs/rules-playback.md` 里**音频**三项配套那一段。

**偏绿根因 = 容器解析层，不是解码器层**。真机日志把 mime / codecs / 解码器三者逐一排除：

- `malformed` TS 的视频轨对系统 `MediaExtractor` **根本不可见**（`meta:novideo seg=.../Dolby OnOff.ts tracks=1`）；
- 靠自写 PMT 探针才拿到 profile 5 / level 6（`dv:probe ... via=b0`）；
- 一旦把 mime、codecs、解码器**全部**对齐到 DV（`video:format src=video-0 mime=video/dolby-vision codecs=dvhe.05.06`、
  `buffer:end ... dec=c2.qti.dv hw=硬`），**仍然偏绿**，且唯一残留差异是色彩未设（`transfer=null space=null`）。

精确定位在 media3 真源（解包 1.11.1 的 sources jar 逐行读）：
`H265Reader.SampleReader.isVclBodyNalUnit(int)` 是 `nalUnitType < 32 || nalUnitType == 40`，
于是杜比 RPU（NAL 62）与增强层（NAL 63）**既不算画面体也不算前缀**，被排除在样本之外。
仪表实证：600 个样本 `written` 比 `committed` 多 432,299 字节 ≈ 587 个 RPU（≈736 B/帧）。
MP4 路不受影响 —— 它从样本表读整段样本，不经这套 NAL 分类。**该实现 1.8.1 与 1.11.1 逐字节相同**，
所以升级解决不了它（上游 commit `5e2e577 Fix Dolby Vision NAL unit handling` 只改了 `NalUnitUtil.isNalUnitSei`，没碰这个分类）。

**Profile 5 为什么特别**：它是唯一非交叉兼容档，基础层用私有 IPT-PQ-c2 色彩空间，SPS VUI 不带色彩信令
→ 解码器收到 0:0:0:0 就渲染成绿/品红。交叉兼容档（8.x）基础层是标准 HEVC、SPS 已给正确色彩（可能是 HLG 而非 PQ），
**不得覆盖**。合成条件因此必须是「仅 profile 5，且逐字段仅在 `NO_VALUE` 时才填」——
真实 SPS 实测 `colorSpace=-1 colorTransfer=-1 colorRange=1`，`colorRange` 已有值就不该被覆盖成 LIMITED。

**被否决的方案（每条都真跑过）**：

| 方案 | 否决原因 |
|---|---|
| 换 MediaParser 后端（API 30+） | 真机实测**无效**：mime/codecs/解码器仍全部对齐、画面照样偏绿（`dv:path 后端=MediaParser API=36`）。且平台无 TS 时间戳搜索窗口参数 → 顺带把已修好的 TS 时长**打回未知**（`bitrate:video-0 dur=0 reason=dur-not-ready`，进度条拖不动）。 |
| 自写 `ProgressiveMediaExtractor` 做 sniff | 「sniff 失败未复位读指针 + 全部失败当成成功」→ Loader 反复重新 init，**13 秒 1961 次**，所有视频都播不了。教训：官方 `BundledExtractorsAdapter` 已处理好 init 幂等/peek 复位/首个候选兜底，**能委托就不要自己实现**。 |
| 在 `MediaCodecSelector` 里硬塞 DV 解码器（不改 Format） | 被 ExoPlayer 丢弃：候选解码器 mime 必须与 `Format.sampleMimeType` 一致。只换解码器不够。 |
| 只 fork `H265Reader` 再把 profile/level 从外部注入 | 一度是工作假设（因 1.11.1 的 `EsInfo` 没有 `dolbyVisionConfig` 字段）。后来发现 `EsInfo.descriptorBytes` 保留了 PMT 原始描述符 → 可在自定义工厂里解析，于是**保留了这条路，但数据源改为解析器自己读 PMT**，不再依赖外部探针缓存。 |

**方案 A（用户拍板，已实施）= 移植上游 PR #3280「support Dolby Vision in HLS/TS streams」**。
该 PR 截至 media3 1.11.1 **未合入任何发布版**（Google Maven 最新就是 1.11.1，无 1.12.x）。落地形态：

- `media/ts/DolbyVisionH265Reader.java` —— 逐字 fork 官方 `H265Reader`，3 处逻辑改动
  （另有 7 处 checkerframework 注解换成 `@Nullable`：`checker-qual` 不在 app 编译类路径上，
  保留会编译失败，属机械适配而非逻辑改动）：
  ① 构造器多接 `DolbyVisionConfig`；② `parseMediaFormat` 标 DV mime/codecs + 仅 profile 5 合成色彩；
  ③ `isVclBodyNalUnit` 追加 NAL 62/63（本地常量，因 1.11.1 的 `NalUnitUtil` 没有 DV_RPU/DV_EL）。
- `media/ts/DolbyVisionTsPayloadReaderFactory.java` —— **不需要 fork `TsExtractor`**（它是 final，但是 public 构造
  可注入 `TsPayloadReader.Factory`）：在工厂里从 `esInfo.descriptorBytes` 认 `0xB0`（交给上面的 reader）
  与 `0x05 + "DOVI"`（把 `stream_type=0x06` 的 private PES 接回 H265 分支 —— 1.11.1 不认 DOVI 会传出 `-1`，
  视频轨会**整条丢失**）。官方 `getClosedCaptionFormats` 是 private，**完整移植**（用户指定），CC 能力不缩水。
- `media/ts/DolbyVisionExtractorsFactory.java` —— `DefaultExtractorsFactory` 是 final 且无「自定义 payload reader 工厂」
  配置项，所以包装它并把产出的 `TsExtractor` 换成带我们工厂的那个（保留 `setTsExtractorTimestampSearchBytes`）。
- `media/DolbyVisionFormatRewriter.kt` **已删**（用户指定），连带 MediaParser 后端一起撤掉 → 回 bundled 路径，
  TS 时长回归**一并修好**。

**验证（用户真机确认 1 / 2 / 3 全部正常）**：TS 颜色、TS 进度条可拖动、普通视频播放。

**装置坑（写下来免得再踩）**：给解析器写端到端门时，手写 PSI section 极易出错且排查成本极高 ——
media3 的 `SectionReader` 用 `Util.crc32(...) != 0` 校验，**CRC 不对整段 section 被丢弃**（症状是「一条轨道都建不出来」，
很容易误判成解析器有 bug）；第二字节还必须带 `section_syntax_indicator=1`（`0xB0`）。
最终改为**用 ffmpeg 产出真实 TS 固化成测试资源**（`app/src/test/resources/ts/`，两个 gz 合计 22KB）：
`plain_hevc.ts.gz` 是 ffmpeg 原样，`dovi_profile5.ts.gz` 在其后追加 `0xB0` 描述符并重算 CRC32。
另一条：驱动 `BundledExtractorsAdapter` 时必须复刻 ExoPlayer Loader 对 `RESULT_SEEK` 的语义
（**重开数据源再 init**，`init` 在 extractor 已存在时只替换 input 并返回）——自己 seek 会死循环（实测 1998 次）。

**保留的已知限制**：只有 `registration` 描述符而没有 `0xB0` 时，规范里读不到 profile/level，构造不出 DV 配置，
该流仍按 HEVC 处理（靠 DV 解码器优先序兜底）。用户样本命中 `0xB0`，不受影响。
## 2026-10-02 播放页手势：缩放态禁用其他手势、双击清除缩放

- **用户拍板**：「播放页触发双指缩放后禁用其他手势，双击为清除缩放」；**单击保留**控件层显隐
  （不消费位移、不与其他手势冲突，放大看局部时仍需收/放控件层）。
- **判据单一真源**：新增纯函数 `VideoZoomPolicy.isZoomed(scale, offset)`（放大或残留平移都算缩放态），
  手势分派只认它。
- **三处分派**：①拖动块（音量/亮度/进退）缩放态整块 `return@pointerInput`，**且缩放态必须进 `pointerInput` 的 key**
  ——lambda 只在挂载时跑一次，不进 key 就装/卸不掉检测器；②长按（变速快进）缩放态不动作；
  ③双击：缩放态＝复位 1.0x 并居中（**所有页面通用**），未缩放时才是分区进退/播放。
- **顺手删掉一个关不掉的开关**：`GestureSettings` 里那个「双击复位」开关全项目仅像素检视页在用，
  统一成「已缩放即复位」后没有消费者 ⇒ 字段与 KDoc 一并删除（检查页同步去掉该实参），
  设置页「双指缩放」文案补「放大后双击复位、其余手势暂停」。
- **端到端门 + 反向验证**：`GestureBrightnessE2ETest.doubleTapClearsZoomInsteadOfPlayPause`——捏合放大到 3.7x 后
  双击中央，倍率提示必须消失且**不**触发播放/进退；把双击分支的判据摘掉 ⇒ 该门红，报
  「缩放态双击必须清除缩放（实测倍率 3.7）」。
- **删掉一条弱门（重要教训）**：先写的 `zoomedPaneIgnoresBrightnessSwipe`（缩放态左半屏竖滑不得调亮度）
  在**摘掉判据后仍然绿**——`scale > 1` 时缩放层本来就消费了所有单指位移，拖动检测器收不到事件，
  两态结果相同 ⇒ 分不出真假，按「弱装置不入门」删除。拖动块的守卫改由源码接线门
  `GesturePlumbingTest.zoomedStateDisablesOtherGestures` 守（断言 key、提前 return、长按不动作、双击复位四处）。
- **读数**：全量 782 例 / 0 失败 / 1 跳过。
## 2026-11-05 单视频播放页照 only_player 复刻控件层与「更多」菜单（手势视觉不做）

**需求**（用户原话）：「复刻Only Player的视频播放界面ui设计到单视频播放界面」；范围由用户拍板（m00105）：「我的想法是除了手势的视觉效果之外都复刻出来」——控件骨架 + 菜单浮动卡片照抄，侧竖条/双击半屏椭圆/长按 overlay/中央 InfoView 这些手势视觉不做，保留原有顶部文字胶囊。

**参考实现实测**（`/tmp/only_player_ref`，`feature/player`）：整屏一层 `Black@0.3` 遮罩、控件本身无底条；顶栏 `padding(h4, v4)` + `systemBars ∪ displayCutout`（bottom 置 0），按钮 40dp/图标 24dp、片名 `body1` + Medium 单行省略；底栏 `padding(h8, v8)` + `spacedBy(4dp)`，进度条独占一行（轨高 4dp、`White@0.3` 底轨、拇指 14dp = 白 2dp 描边 + 主色、`thumbTrackGapSize = 0`、无 stop indicator、轨端离屏边 30dp = 8 + 15 + 7 拇指半径），第二行是 28dp 纯图标播放键 + 两行时间（第一行可点切成 `-剩余`，第二行恒为总长 `White@0.6`）；「菜单」键在顶栏最右端，打开的是屏内浮动卡片（`FloatingPlayerPanel`：边距 12dp、圆角 28dp、投影 16dp、竖屏 45% 高 / 横屏 45% 宽最多 400dp、磁贴网格 `Adaptive(92dp)` + 84dp 磁贴），开菜单先 `hideControls()`、关菜单 `showControls()`。

**决定**：形态照抄、材质走 `MaterialTheme`（参考用自家 panel token，我们不用 raw hex）；菜单从 `ModalBottomSheet` 换成屏内浮动卡片（`PlayerMoreMenu`），`PlayerMoreSheet` 整文件删除。

**落码**：`app/src/main/java/com/guanlan/compare/feature/player/PlayerScreen.kt`（控件层重写 + 常量 `PlayerControlsButtonSize/IconSize/PlayerPlayPauseIconSize/PlayerProgressTrackHeight/ThumbSize/SideInset/ScrimAlpha/FadeMs`）；`app/src/main/java/com/guanlan/compare/feature/player/PlayerMoreMenu.kt`（新文件）；`PlayerSeekPolicy.kt` 增 `positionText`/`remainingText`。

**教训（一条被实验否定的假设）**：原以为 40dp 触点必须 `LocalMinimumInteractiveComponentSize provides Dp.Unspecified` 才压得住 M3 的 48dp 最小触区。反向实验把它删掉后量到**完全相同**的 40dp —— M3 `IconButton` 的最小触区只扩触摸范围、不撑布局尺寸，那段包裹是纯死代码，已删。真正会把它变成 48dp 的只有人自己写的 `.size(48.dp)`。

**反向验证（四条，全部实测红，`cp` 还原后 md5 一致）**：顶栏按钮改 `size(48.dp)` → `PlayerControlsLayoutTest.topBarButtonsStayAtFortyDp` 红；`PlayerProgressSideInset` 改 0dp → `theSeekbarKeepsItsOwnRowAndSideInset` 红；`MoreTileHeight` 改 92dp → `PlayerWiringTest.theMoreMenuFollowsTheReferenceTileGridLayout` 红；「更多」`onClick` 改成空 lambda → `PlayerWiringTest.videoInfoTakesTracksFromTheLivePlayerAndFallsBackToMetadata` 红。

**出图**：`player-preparing-390.png`、`player-preparing-320-font200.png`（320dp + 200% 字阶下五枚元素仍排得下，片名保留「一部名字…」）、`player-preparing-844-landscape.png`、`player-more-menu-390.png`、`player-more-menu-320-font200.png`、`player-more-menu-844-landscape.png`（卡片贴右、45% 宽）。390dp 图实测：拇指左缘 23dp、轨道右端 359dp —— 与「轨端离屏边 30dp、拇指中心落在 30dp」一致（像素首末非黑列 46px/718px ÷ 2）。

**没做**：手势视觉（用户明确排除）；`PlayerGestureLayer` 的上报通道因此未改。
## 2026-11-05 播放页图标组按参考的「槽位」归位 + 滤镜入菜单 + 真实上一支/下一支

**报障**（用户原话，m00648）：「你好好看看Only Player的播放界面，怎么你就复刻了一个播放键呢」——附 only_player 横屏实机截图：顶栏 = 圆圈箭头返回 + 长片名 + 一枚三横线菜单；底栏 = 全宽进度条 + 下一行「描边播放键 · 两行时间 · 上一集 · 下一集 · 弹性空隙 · 右下三枚角落图标」。

**根因**：上一轮只复刻了控件骨架的**尺寸与间距**，没照参考的**图标槽位**：滤镜 `Tune`、画中画、三点 `MoreVert` 三枚实心图标全堆在顶栏，底栏 `Spacer(weight(1f))` 之后是空的；返回是光秃箭头（参考是圆圈箭头 `MingCuteArrowLeftCircle`）、播放键是实心（参考是描边 `MingCutePlay`）。参考实现的 `PlayerControlSlot { TOP_RIGHT, BOTTOM_RIGHT, MENU, HIDDEN }` 就规定了「顶栏只留返回与菜单、滤镜属 MENU 槽、角落控件属底栏右端」。

**用户拍板**（ask_user_question 三问）：右下角只放 PiP、滤镜改成菜单里的一枚磁贴；图标用 Material Outlined 近似（不引 MingCute 图标库）；上一集/下一集「完整做好」。

**决定**：顶栏压到两枚触点（返回 + 菜单）；画中画进底栏右端角落组（`pipTargets == null` 时整组不画）；滤镜进「更多」菜单第二块磁贴；上一支/下一支实做 —— 队列 = **最近播放**的快照，进入播放页那一刻冻结，当前这一支不在其中时插到队首（于是「下一支」永远有得翻）。队列只取最近播放的理由：项目库顺序由排序/筛选在界面层算、收藏是可嵌套的树，宿主层都没有「眼前的上一支」。

**落码**：`app/src/main/java/com/guanlan/compare/feature/player/PlayerScreen.kt`（`PlayerSkipTargets` 数据类 + 强制形参 `skipTargets`、图标换 `Icons.Outlined.*`、`PlayerControlsTopBar(title, onBack, onOpenMore)`、底栏加上一支/下一支与 `PlayerCornerControls(pipTargets)`、`PlayerControlsButton` 加 `enabled` + `PlayerControlsDisabledAlpha = 0.4f`）；`app/src/main/java/com/guanlan/compare/feature/player/PlayerMoreMenu.kt`（`onOpenFilter` + 滤镜磁贴）；新文件 `app/src/main/java/com/guanlan/compare/feature/player/PlayerQueue.kt`（`playerQueueOf`）；`MainActivity.kt`（`playerQueue` / `recentPlayerRequests` 两个宿主字段 + `PlayerScreen` 调用点算 `playerQueueIndex` + 首页把 `homeRecentVideos` 映射成快照）；`MainActivityPlayer.kt`（`openSingleVideo` 仅在进入播放页时冻结队列）。

**门**：`PlayerQueueTest`（纯函数三态：在序列里保名次 / 不在序列里插队首 / 空历史就这一支）、`PlayerScreenTest.skipButtonsFollowTheQueueAndCallBack`（队首「上一支」禁用 + 「下一支」真回调）、`PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`（画中画在进度条下一行、与播放键同行、贴右端 ≤12dp）、`PlayerMoreMenuTest.moreMenuOpensTheFilterSheetFromItsTile`（滤镜磁贴开弹层且菜单让位）、`PlayerWiringTest.theIconGroupsSitInTheReferenceSlots`（槽位源码门：播放页里不得再有 `Tune`）。

**教训**：顶栏那三枚实心图标编译得过、出图也「不难看」，所以上一轮四条门全绿——**形态类的复刻必须把「谁在哪个槽位」写成门**，否则只能等用户装机看图。这次补的 `theIconGroupsSitInTheReferenceSlots` 与 `theCornerControlsSitAtTheBottomRight` 就是对着这个漏点写的。
## 2026-11-07 亮度外溢、双击播放提示、面板高度按行数算（含一条「竖条根本没画出来」的像素发现）

**报障原话**（m03245）：「单个视频的亮度调节影响对了整个app的亮度了。给双击播放/暂停增加胶囊提示。现在的播放列表真的有45%显示面积吗？先讨论」；面板高度随后定为「D 按行数自适应」，横屏追问后定「方案一」（一条公式两用）。

**亮度为什么外溢**：窗口亮度是 **Activity 级**的，首页/库/播放页/对比页共用一个 `window`；`applyBrightness` 是全仓唯一写入口，却**没有任何还原点**（`BRIGHTNESS_OVERRIDE_NONE` 从未出现过），而且「记住亮度」这个开关虽在 `GestureSettings` 与设置页里，全仓**没人读它** —— 三件事叠起来，就是「调一支视频的亮度，整个 App 跟着变暗，退出也不复原」。接管点放在 `appDestination` 那一层（`DisposableEffect`），不逐页挂 `onDispose`：进/离播放页的路径有库、最近、收藏、换片、PiP 回退好几条，逐条挂必漏一条。还原值可能是「跟随系统」哨兵，必须经 `writeWindowBrightness` 换成 `BRIGHTNESS_OVERRIDE_NONE`，**不能当 0 写**（0 = 全黑，真机上就是黑屏）。「记住亮度」实现成「下次进视频页沿用上次的亮度」，离页仍还原 —— 实现成「退出后保持」等于把这个开关变回用户报的那个泄漏。

**双击播放/暂停的提示为什么一直缺**：`PlayerGesturePolicy.doubleTapAction` 已经会返回 `TOGGLE_PLAY`，`PlayerGestureLayer` 也确实调到了 `onTogglePlay()`，但那条路径**不带任何提示**，而进退用的是另一条 `onFlashDuringGesture`。补的是「只给双击」的中央胶囊：底栏播放键不弹（它本来就在画面上，再叠一层是噪音），600ms 自收，文案取**动作前**的播放态。这里踩过一个坑：底栏原本写 `onTogglePlay = { targets.onTogglePlay() }`，把胶囊也弹一次，必须抽成共用的 `togglePlay` 只给手势路径加提示。

**45% 到底是多大**：用户截图（1380×3036，密度 3.0）量出卡片上沿在屏高 **41.7%** 处、卡片高 421.7dp、标题栏 66dp、可见 4 行 + 第 5 行半截。原因是 `fillMaxHeight(0.45f)` 取的是**可用区**（屏高 − 安全区 − 上下外边距 = 748dp）的 45% = 337dp，占屏只有 39.9%；而 160% 字阶下行高被撑到 ~74dp，一屏只剩 3.6 行。所以「D 按行数算」不是换个百分比，是把高度定义从「屏的几分之几」换成「标题栏 + 6 行 + 内边距」，行高由当前字阶算出来 —— 字阶一变，卡片跟着长高，行数不变。横屏同一公式算出小于可用高时靠 `CenterEnd` 自动变居中短卡：手机横屏（可用 342dp < 目标 420dp）仍满高、观感与改造前一致，平板横屏收成短卡。

**门**：`BrightnessOwnershipTest`（四态：没开记住沿用当前 / 开了用存档 / 存档 −1 与 0 回落 / 离页还原快照）、`PlayerPanelHeightTest`（竖屏 748→420、1600→720、手机横屏 342→342、平板横屏 728→420、可用高 0→0）、`PlayerScreenTest.doubleTapInTheMiddleShowsTheCapsuleAndItFadesByItself`、`PlayerScreenTest.thePlaylistPanelGrowsToSixRows`（量布局实物 420dp ±2 —— 纯函数算对了不等于界面拿到了）、`PlayerWiringTest` 三条源码门。

**反向验证**（一次改三处、`cp` 还原核 md5）：撤 `onDispose { exitBrightnessOwner() }`、`PlayerPlayCapsuleHoldMs = 0L`、`.height(cardHeightDp.dp)` 换回 `fillMaxHeight(PlayerPanelPortraitHeightFraction)` → 实测红五条。其中一次是**假红**：门的初版断言「文件里不得出现 `.fillMaxHeight()`」，而滚动条与行内进度条合法地用了它 —— 改成只钉 `fillMaxHeight(PlayerPanelPortraitHeightFraction)`。源码门里写「全文件不许出现某 API」几乎总会误伤，判「某个特定用法消失」才准。

**顺带的真发现：当前项的竖条一直没画出来**。出图后按像素抽样，第一行左缘 `x=38..56` 全是 `surfaceContainerHighest` 底色，整幅图里主色 `(103,80,164)` 只出现在「已看 50%」那行文字上 —— 4dp 主色竖条自「乙方案」落码起就不存在。根因：竖条写成一个 `fillMaxHeight()` 的子 Box，而 LazyColumn 的**列表项拿到无限高约束**，`fillMaxHeight()` 算出来是 0；结构断言、源码门、目视缩略图都看不出这一态。改成在行 Box 上 `.drawBehind { drawRect(currentMarkerColor, Size(4.dp.toPx(), size.height)) }`（高度就是行高，也没有 z 序问题），并补**像素门** `PlayerScreenTest.theCurrentRowPaintsItsPrimaryBarOnTheLeftEdge`（`captureToImage().toPixelMap()`，扫 `x∈[12,32)` 找蓝通道占优的像素 > 20 个），删掉整段 `drawBehind` 实测变红。教训：`fillMaxHeight()` / `fillMaxWidth()` 在**滚动容器**里等于 0；颜色、描边这类「画出来的东西」只能靠像素门守。
## 2026-11-08 「播完了还显示已看 94%」：换片时不信采样，信播放器给的 reason

**报障**：用户看过上一版后追问（原话）「播放列表显示已播完的视频时不应该是要更新进度吗？先讨论」。上一版补了「换片前把最后一拍写盘」，但没判「这次换片是不是因为播完」。

**为什么只看采样不够**：采样 1 秒一拍，`liveProgressToRecord` 的容差只有 1 秒。300 秒的片子差 1 秒仍是 99.6%（≥99.5% 算看完，侥幸过关），30 秒的短片差 1.8 秒就只剩 94% —— 短片越容易露馅。`onPlaybackStateChanged(STATE_ENDED)` 也指望不上：队列里有 3 支时 `STATE_ENDED` 只在整个队列放完才来，前两支永远等不到。

**落码**：`PlaybackProgress.progressOnItemTransition(reason, durationMs, sampledMs)`，`MEDIA_ITEM_TRANSITION_REASON_AUTO`（自然播完换下一支）与 `_REPEAT`（循环回开头）按总长记满，`_SEEK`（手动换片）与 `_PLAYLIST_CHANGED`（删/拖）只用采样值；总长未知（≤0）退回采样值 —— 宁可显示「已看 94%」，也不凭猜写一个假总长。`onMediaItemTransition` 拿到 `reason` 后：先 `recordLiveProgress(uri, 记满值, …)` 让列表当场变，再 `savePlayerProgress` 落盘。

**没改的语义（已与用户确认）**：会话内仍是 `max` 合并、「看完即锁定」，所以重看不会把「已看完」降回「已看 N%」；跨会话仍是「最后位置」覆盖（推 10% 就退出，记录会被整体覆成 10%）。这两条不一致是有意的，写进了 `docs/rules-player.md` 的进度回写段，别哪天当 bug 修掉。

**门**：`PlaybackProgressTest.aNaturalTransitionCountsTheWholeVideo`（AUTO / REPEAT 记满、SEEK / PLAYLIST_CHANGED 不记满、总长 0 退回采样值）、`PlayerWiringTest.theLiveProgressFeedsThePlaylistAndSurvivesTheItemSwitch` 新增两条断言（转场要把 `reason` 传进去、只有 AUTO/REPEAT 算播完）。

**反向验证**（`cp` 还原并核 md5：`PlaybackProgress.kt` `30884d32f19cc51347b03a546de4322a`、`MainActivityPlayer.kt` `79d0cc424cefd79e0315bc8c9bb4dc9f`）：把 `reason` 判定换成恒 `false` + 转场固定传 `_SEEK` → `PlaybackProgressTest > aNaturalTransitionCountsTheWholeVideo FAILED`、`PlayerWiringTest > theLiveProgressFeedsThePlaylistAndSurvivesTheItemSwitch FAILED`（`34 tests completed, 2 failed`）。
## 2026-11-16（续）软边遮罩从来没生效过；页头四处不同步；毛玻璃参数补预设

**症状**（用户五问，原话节选）
- 「底栏的tab切换速度太快了，标题与选中态过渡动画不丝滑，你认为是速度太快还是动画不好导致的？长按标题调的毛玻璃只是这四个参数吗？不对吧，看看主流毛玻璃的参数是什么，还有长按标题调参数不要有暗压，还有顶栏下边的分割线怎么调都是存在的（上分割线是没有了吗。还有构建包时附带的时间信息怎么没有在版本信息中了？」

**五问的判定**：两个是速度、两个是实现错误、一个是我漏传参数。
- **下分割线「怎么调都在」= 真 bug，不是参数不足**。遮罩原先写在同一条修饰符链上：`Modifier.glassSurface(...).then(Modifier.graphicsLayer { compositingStrategy = Offscreen }.drawWithContent { drawContent(); drawRect(渐变, BlendMode.DstIn) })`。修饰符链里外层先画，`graphicsLayer` 的离屏缓冲里只有 `drawWithContent` 自己那个矩形，`drawContent()` 里**没有玻璃**（玻璃由同链前面的 `glassSurface` 画在外层画布上）→ `DstIn` 乘的是一张空图，渐变从落地那天起就没生效过。这解释了为什么拖动「底边渐隐」滑块毫无反应。改法：外层 `Box` 挂 `graphicsLayer{alpha; Offscreen}` + `drawWithContent`，玻璃降为它的子节点。
- **标题与选中态不丝滑 = 一条带子上四套时间轴**：退出键 0ms（瞬时插 48dp，把标题起点推右一截）、标题 180ms + 1/16 屏宽（≈24dp，读不出方向）、动作组 180ms 只淡、底板 120ms。逐帧证据（1.00→1.54s 每 60ms 抽帧）：1.30s 帧 ✕ 已整块在最左且旧标题与三枚图标同帧变灰；1.36–1.42s 新旧两组叠在同一位置；1.48s 才干净。改法：`TopBarContentFadeMs = 180` 一处常量、退出键自己展开、标题横移 1/6、底板同一个数。
- **tab 切换太快 = 速度，不是曲线**：220ms 走完整屏、峰值速度约 5 屏/秒。改 300ms + `cubic-bezier(.05,.7,.1,1)`（强调减速），位移量仍是整屏。
- **毛玻璃只有四个参数 = 参数面确实窄**：`backdrop 2.0.1` 的 `GlassSpec` 只表达 `blur/band/surfaceAlpha`。主流实现（iOS 26 / Acrylic / CSS 社区）有 8–9 维，其中噪点、色散库没有，内高光（`HighlightStyle`）、内阴影（`InnerShadow`）、折射（`lens` 的两个布尔）库有能力但未接。这一轮先补**可切换预设**（把主流数值折到我们这四个维度上），其余维度在面板 KDoc 里列清缺口。
- **构建时间缺失 = 我出包时没传 `-PbuildStamp`**：该字段当时默认空，日常出包就不带它，版本行退化成只剩提交号。改法：默认取构建此刻（`LocalDateTime.now()`），代价是配置缓存每次失效。

**踩到的坑**
- `AnimatedVisibility` 写在 `navigationIcon` 的 lambda 里会命中 `ColumnScope` 重载，直接 `DSL_SCOPE_VIOLATION` 编译失败 —— 必须抽成顶层 composable。这类框架重载冲突只能靠编译暴露，先看仓库里既有写法最快。
- `app/build.gradle.kts` 里 `java` 是 `JavaPluginExtension`，写 `java.time.LocalDateTime` 会解析到那个扩展并报 `Unresolved reference 'time'` —— 要在脚本顶部 `import`。

**未做**：噪点、内高光、内阴影、折射、色散五个维度没接（库缺或需另开绘制路径）；设置↔tab 整屏横移仍无像素门，只能真机核。

## 2026-12-05 AAC 音轨让整盘卡在首帧后 BUFFERING；会话缩略图排序不更新；移动位置后库刷新滞后

**症状**（用户原话节选）
- 「分析这个视频无法播放的原因，我在其他软件里都能正常播放的」「播放只出现首帧画面，可以读取缩略图、视频信息，软解也是一样」「能播放，有声音」。
- 「对已缓存的视频在其他软件中去移动位置，怎么在本软件中更新位置很慢，手动刷新也没用……我看到是靠自动刷新重新加载的」。
- 「历史页的会话对比排序切换后缩略图不会更新」。

**问题一判定：AAC 轨在 `MediaCodecAudioRenderer` 下永远不就绪，拖死整盘**
- 证据：ffprobe 显示文件标准（H.264 High 1080p30 CFR + AAC-LC 44.1k 双声道），日志 `dec:single first-frame` 出首帧后 `prog:sample pos=0 state=BUFFERING buf=10033 load=0` 恒卡、`audio-advance` 从不触发；对比日志里同源 HEVC 版本（同款 AAC）`state=3 READY` 正常。
- 逐步排除：FFmpeg 视频解码（`dec:ffmpeg force-only`）同样只出首帧 → 推翻「视频解码器」；`DIAG_DISABLE_AUDIO` 关音轨后立即可播 → 锁定音轨。
- 修复：音频优先走 `FfmpegAudioRenderer`（`preferFfmpegAudio`，复用入参 `audioSink`）。真机验证音画俱正常。社区同类：androidx/media #893（需 `EXTENSION_RENDERER_MODE_PREFER`）、#291/#442（音频 PTS 导致首帧不渲染）。
- 自动兜底：最终**不设运行时看门狗、不靠 `session.setPlayer` 换播放器**。早期「看门狗检测卡缓冲→整体切 `SOFTWARE` 重建」版实测仍黑屏；日志证明是 `session.setPlayer` 换播放器后**视频表面未重绑、新播放器不出帧**（重建后无 `dec:single first-frame`），并非软件解码不行（全新 `SOFTWARE` 构建有首帧、能播）。故改为**建播放器时就把音频前置 FFmpeg**（自动/仅软解档），从根上避免卡死，无需换播放器。硬件视频本体一直正常（20:46 日志 `video-init c2.qti.avc.decoder` 首帧 + READY）。

**问题二判定：无「所有文件访问」时手动刷新只能查 MediaStore，陈旧行摘不掉**
- 手动 `refreshLibrary(deepScan=true)` 在 `!AllFilesAccess` 时退化为纯 MediaStore 查询；被别家 App 移走的文件旧行指向已不存在路径、打开抛 `FileNotFoundException`。
- 修复：`VideoLibraryQuery.query(verifyByContentUri=true)`（手动刷新）对陈旧行用内容 URI 打开判 `FileNotFoundException` 剔除（只认此异常，SecurityException/IO 抖动一律保留）。彻底定位到新路径仍依赖 MediaStore 重扫/授权（未做）。

**问题三判定：`ProjectThumbnail` 按 `videoUris.first()` 取封面且 `produceState` 只绑 `session.id`**
- 排序只改座位表 `displayOrder`、不重排 `videoUris`，故排序切换后封面与 key 都不变 → 缩略图不更新。
- 修复：封面按 `displayOrder` 取首个未删槽 URI，`produceState` 的 key 换成该 URI。

**门**：`FfmpegFallbackWiringTest`（放宽为「复用 audioSink、不得自建 AudioSink/AudioProcessor、改速仍应用层」）、`PlayerWiringTest`（service 仍走 `buildExoPlayer(this, mode, diagnosticsTag`）。全量单测 1587 通过。
