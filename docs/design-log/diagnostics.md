# 设计记录 · 诊断与取证

> `docs/design-log.md` 的分册之一（2026-12-02 拆分，内容逐字未改）。按主题收纳，新增记录追加到对应分册。

## 五、缓冲、内存与崩溃

> **本节已去重（2026-09-19）**：这些读数的正本在各专门档案，此处不再重复，避免同一读数两处漂移。
> · `max=50s` 的历史、`RuntimeLog` 写盘队列、60Hz/LTPO、`buffer:end lost`、真机解码墙 → `docs/perf-history.md` 第三/四/五节
> · 「无栈崩溃」的定性次序 → `docs/perf-history.md` 第三节
> · 崩溃三条通道、导出不清的后果 → `docs/rules-diagnostics.md`
## 2026-10-26 冷启动闪一下：先补「启动期取证能力」

上一轮按「顺序抖动」改了 `sameContent` + id 次级键，真机反馈：**每次启动还是闪，但手动刷新不闪**。
这条判据直接否掉了「内容淡入」这个解释（手动刷新同样会走 revision），说明问题只在**冷启动路径**上，
而冷启动那几百毫秒内的日志原本采不到：`RuntimeLog.log()` 在开关关闭时直接 return，且开关「重启后默认关」——
用户开开关的动作永远晚于问题发生。

所以先补取证能力（不改动 UI 行为）：
- `RuntimeLog.attach(context)` 在 `MainActivity` 最早处按持久化值恢复开关；`updateRecording(v)` 写回 prefs
  （名字避开 `enabled` 的自动 setter，否则 JVM 签名冲突）。设置页改用 `updateRecording`。
- 新增两行启动期读数：`boot:cache-seeded n=` 与
  `lib:refresh changed= prev= rows= sameSet=`。
门：`RuntimeLogPersistenceTest`（开关活过重启；默认关）。

下一步取证动作（用户侧）：设置 → 诊断 → 打开「运行日志」→ 杀进程 → 冷启动复现 → 导出日志。
判读：若 `lib:refresh changed=false`，则闪与刷新无关，要转向「首帧/缩略图/主题」这条线；
若 `changed=true` 且 `sameSet=true`，则是字段差异，可按行比对定位。
## 2026-10-26 冷启动闪一下：真因是 `frameRate` 不落盘却参与内容比较（日志实证）

设备日志（`RuntimeLog`，开关已支持跨重启保留）：

```
19:00:05.496 [main] boot:cache-seeded n=173
19:00:08.048 [main] lib:refresh changed=true prev=173 rows=173 sameSet=true
```

`changed=true` 但 `sameSet=true`、条数相同 → 同一批视频、逐字段比较有差异。差异字段是
`LibraryVideo.frameRate`：它**不在 `LibraryVideoCodec` 里**（缓存不落盘），冷启动时缓存那 173 条全是
`null`，而查询结果里相机录像从 `CAPTURE_FRAMERATE` 拿到了值 → 逐字段比较必然不等 → `contentRevision++`
→ 播一次 300ms 内容淡入 ＝「每次启动闪一下」；手动刷新时列表已是查询结果（帧率已有值），两边相等 → 不闪，
与真机观察完全吻合。

修法（用户拍板 A）：`sameContent` 里把**不落盘的派生字段从 diff 中投影掉**
（`stableForDiff() = copy(frameRate = null)`）。不选「把 frameRate 写进缓存」（B），因为懒读回填
（`loadLibraryFrameRate` 走 MediaExtractor）与查询值本来就会不同，B 会把闪从冷启动挪到手动刷新。
门：`LibraryContentSameTest.frameRateOnlyDifferenceIsNotAContentChange`（双向）。将来新增派生字段一并加进 `stableForDiff`。
## 2026-11-07 播放列表改「乙方案」：行压到 56dp、读数换体积·已看%、补搜索/靶心/滚动条

**报障链路**：用户先说「播放列表怎么没有视频的缩略图，横竖屏的图标换一个」→ 补齐缩略图；随后「返回按键用 md3 样式，"30项"该大一些，删除播放列表的视频缩略图不会更新的」→ 修掉 `produceState` 串图；再「播放列表的排序不合理」（另案，见上条）；最后讨论「播放列表的 UI 优化」，三方向（甲 抽屉化 / 乙 列表化 / 丙 聚焦化）里用户定（原话）「用乙，把缩略图的时间角标放到右上角，把第二行改成视频大小加上已看 x%，给视频定位换一个更符合的图标，先改好html」，随后又改（原话）「1靶心 2视频库不是有数据吗？缺的话就不显示那一段。 把视频库和播放列表的时长角标挪到右下角」与「1留 2挪 3删除带 4 秒撤销不需要」——即：保留缩略图进度条、角标挪右下、删除**无撤销**。

**为什么必须先量再改**：卡片竖屏只有 `fillMaxHeight(0.45f)`≈380dp，旧版行高 86dp → 一屏 3.7 行，178 项要滚 48 屏。原型里实测：45% 高度剩 3.6 行（grabber 又吃掉 8px）、56dp 行高 5.1 行、展开搜索再少 0.9 行。所以「搜索默认折叠」「计量写 12 / 178 而不是 178 项」不是审美，是一屏只有五行时唯一的位置感来源。

**否决掉的**：给列表做「按片名首字分组 + 粘性组头」——中文片名下每个字一组（第/慢/光/雨/铁），组头比正文还密，实测是负优化，已从原型删掉，别再试。「4 秒撤销 toast」也不要（用户明确不要撤销）。

**体积从哪来（方案 B）**：`RecentVideo` 当初按「播放记录」设计，只存 5 个字段，`recordRecentVideos` 里 `LibraryVideo.sizeBytes` 就在手上却没写下去 —— 不是拿不到，是当初没记。修法是让记录自己带体积（codec 追加第 6 段，老记录读 0 → 那几行不写体积，下次播放补上），而不是渲染时按 uri 去查库：库是「现在磁盘上有什么」，最近播放是「历史上放过什么」，无媒体权限 / 显示范围过滤 / 文件被删这三种情形下查库反而查不到，那几行仍要显示。

`MediaMetadata` 没有体积字段 → 只能走 `extras`：`playerMediaItem` 写、`syncPlayerQueue` 与 `onMediaItemTransition` 读回。漏任一处，换片后第二行「4.7 GB」静默消失（队列是真身，`playerQueue` 只是镜像）。

**字号那次真被绊了一下**：320dp×200% 出图里时长角标被裁成「1:30:」——「1:30:23」在 200% 字阶下要 ~110dp，缩略图只有 64dp 宽。角标是压在画面上的水印、不是正文，故用 `CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1f))` 锁住它；同一张图里标题「正在播放」被省略成「正…」，改成 `maxLines = 2` 才读得出是哪个页面。

**门**：`PlayerScreenTest.playlistRowsShowSizeAndWatchedProgress`（"2.0GB · 已看 25%" / "4.7GB · 未看" / 体积未知只剩「未看」）、`PlayerScreenTest.searchingFiltersTheRowsButKeepsOriginalIndexes`（搜索默认折叠 → 展开过滤 → 点行仍报原始下标 4）、`PlayerWiringTest.theFileSizeTravelsThroughTheQueue`、`PlayerWiringTest.thePlaylistKeepsSearchLocateAndScrim`、`RecentVideoTest.codecKeepsTheFileSizeAndLegacyRecordsReadItAsUnknown`。

**三条反向验证**（`cp` 还原并核 md5）：删掉 `.setExtras(...)` → `theFileSizeTravelsThroughTheQueue` 红（`PlayerWiringTest.kt:886`）；`rows` 恒返回全量 → `searchingFiltersTheRowsButKeepsOriginalIndexes` 红（`PlayerScreenTest.kt:480`）；`sizeText` 置 null → `playlistRowsShowSizeAndWatchedProgress` 红（`PlayerScreenTest.kt:437`）。
## 2026-11-08 进度读数改「跟着播放头」，第二行改「已看/总长」（B 站写法）

**报障原话**：「打勾已看完的视频重播不会重新计算播放进度比，还有播放进度不是1～9的走，是会跳着走的，短时长我可以接受，但是长时间的视频不应该这样啊。先讨论」

**四条叠加的根因**（都是我自己上一轮加的）：

| 层 | 位置 | 行为 |
|---|---|---|
| 内存表 | `MainActivityPlayer.recordLiveProgress` | `if (resolved > previous)` —— 值变小直接丢，日志里连 `prog:live` 都不打 |
| 合并 | `PlaybackProgress.mergedProgressMs` | `maxOf(快照, 实时表)` |
| 面板当前行 | `PlayerPanel` 行内 | 再与播放头取一次大者 |
| 前提 | `setMediaItems(队列, startIndex, 0L)` | 打开视频**永远从 0 开始**（无续播） |

四件事相乘：重播一支看完的片子，实时值一路被丢，读数卡在旧值（100% / 96%）不动，直到播放头**真的越过旧值**才跳上去。短片几秒钟就追上了，所以「短时长我可以接受」；两小时的片子要等十几分钟，于是「跳着走」。第二层不是 bug：整数百分比对两小时片子是 **1% = 72 秒**，天然一格。

「只增不减」是 2026-11-07 为修「往回拖不该把已看 60% 降成 2%」加的——同一句判据在两个方向上各错一次，说明它判的其实是「哪种变化算用户意图」，而不该由数据结构替用户决定。现在改成**播放头为准**（覆盖写），「往回拖」这个旧问题的正解不是 max，而是记录「最后位置」而不是「最远位置」。

**用户拍板（原话）**：「1甲 2消失 3长的和短的不应该统一吗？不如把时间角标放到标题下面行，像b站的显示方式…」→「1去掉 2不带空格 3不动」

**落码**：

- `PlaybackProgress.mergedProgressMs` 改成「有实时值就用实时值」，`recordLiveProgress` 覆盖写（只保留 `resolved <= 0` 这一条丢弃）。
- 第二行读数：`playlistTimeText(进度, 时长)` —— 没看过 / 已看完只给总长 `16:08`；看了一部分 `0:31/16:08`（斜杠**不留空格**）；总长读不到 `已看 0:31`；不足 1 秒仍算没看过。`playlistMetaText` 组装成 `0:31/16:08 · 4.7GB`（**时间在前**：320dp×200% 截断时先丢体积）。
- 缩略图撤掉时长角标（读数已在第二行），只留贴底 2dp 进度条 + 右上角对勾。对勾与进度条读同一个「播放头优先」的值 ⇒ **重播一开始即掉勾**。
- `watchedLabel` / `COMPLETED_LABEL` 删除（三档阈值只剩「看完」这一条判据，由 `watchedCompleted` 承担）；顺带清掉 `PlayerPanel.kt` 里因此失效的 5 个 import。

**门**：`PlaybackProgressTest.theLiveTableFollowsThePlayhead`（实时值比快照小也照用）、`PlaybackProgressTest.theTimeTextReadsAsWatchedOverTotal`、`PlayerScreenTest.playlistRowsShowSizeAndWatchedProgress`、`PlayerScreenTest.finishedRowsReadAsWatchedThroughAndTinyProgressReadsAsUnwatched`、`PlayerWiringTest.theLiveProgressFeedsThePlaylistAndSurvivesTheItemSwitch`（新增三条：覆盖写不带 `resolved > previous`、面板当前行读播放头、缩略图里没有 `DisplayFormat.duration(item.durationMs)`）。

**反向验证四条**（`cp` 备份还原并核 md5：`PlaybackProgress.kt` `fd8d96dc56dd86b52b71ffaad09faab6`、`MainActivityPlayer.kt` `7bf006f8144225920301333c1f6fc6d4`、`PlayerPanel.kt` `2243b86096cfe4031b51b21d3f89d985`）：改回 `maxOf` → `theLiveTableFollowsThePlayhead` 红（`PlaybackProgressTest.kt:40`）；内存表改回只增不减 → 红（`PlayerWiringTest.kt:1088`）；面板当前行改回取大者 → 红（`PlayerWiringTest.kt:1093`）；把 `DisplayFormat.duration(item.durationMs)` 加回缩略图 → 红（`PlayerWiringTest.kt:1098`）。四条各自命中不同的断言行，说明它们是四条判据而不是一条。
## 2026-11-09 播放列表切换时时间读数闪一下 `0:00`

**报障**：用户先报「切换时先显示 00:xx 再跳到 xx:xx」（已用 `onPositionDiscontinuity` 修掉半秒那一拍），随后又报「来回切时间的数字会闪一下」并附 14 秒录屏。

**怎么取证的**：录屏 1080×2376、874 帧。用 `ffmpeg` 按 10fps 抽出第二行读数的窄条（`crop=440:40:250:1392`）竖着拼成一张图，逐行读就是一条时间轴：`0:12/0:23` → `0:13/0:23` → **`0:00/0:23`（一帧）** → `0:13/0:23`。再用 30fps 复采同一个位置，确认那一帧 `0:00` 确实只存在一帧——所以是"闪"，不是"停"。

**根因**：两处各自都能造出一帧 0。①`onMediaItemTransition` 里把 `positionMs` 清零（当初是为了不让新行顶着上一支的位置），清零到续播定位落地之间必然渲染出一帧 `0:00`；②`onPositionDiscontinuity` 在定位生效前会收到一次 `positionMs = 0` 的回调，直接采用就等于把 0 画上去。

**改法**：让界面在换片那一刻就"知道"目标位置，而不是等播放器告诉它。宿主新增 `playerPendingResumeMs`（三处换片都写：交队列、`seekToQueueItem`、自然连播），`PlayerScreen` 收 `pendingResumeMs` 形参；`onMediaItemTransition` 直接 `positionMs = pendingResumeMs`，不再清零；`onPositionDiscontinuity` 走纯函数 `positionAfterDiscontinuity(reported, shown, sinceItemChange)`——换片 1 秒内的 0 认（那是新一支的开头），之后再来 0 视为抖动、保留原读数。

**门**：`PlaybackProgressTest.aZeroRightAfterTheItemChangeIsRealButALateZeroIsJitter`（三态）、`PlayerWiringTest.theCurrentRowFollowsDiscontinuitiesInsteadOfThePoll`（源码门：必须走纯函数、不许 `positionMs = 0L`、宿主三处都写 `playerPendingResumeMs`）。反向验证：把两处都改回旧写法 → 该门红（`30 tests completed, 1 failed`）。

**教训**：这类"闪一帧"的缺陷靠读代码很难确认（两处清零都各有正当理由），必须**先把录屏抽成帧、把读数排成时间轴**，才能确定它是一帧、以及是哪一帧。窄条裁剪 + 竖拼比看整屏截图有效得多。
## 2026-11-16（五续）九项反馈第二轮：黑屏取证补读数、字幕黑底、黑图兜底、横幅改覆盖层

**字幕「白字黑底、颜色被覆盖」**：`PlayerView` 从未配置过 `CaptionStyle`，吃的是系统无障碍字幕样式，而 `CaptionStyleCompat.DEFAULT` 的背景色就是不透明黑——内嵌字幕的颜色与底全被它盖掉。修法：`PlayerScreen` 显式给 `CaptionStyleCompat(白字, 透明底, 透明底, EDGE_TYPE_OUTLINE, 黑描边, null)` + `setApplyEmbeddedStyles(true)`/`setApplyEmbeddedFontSizes(true)`，内嵌 ASS 样式恢复生效。ASS 定位/动画要还原须 libass（NDK），已立项按 B1→B4 走，先取证 spike。

**4K MKV 黑屏没有错误读数**：单播路径没接 `onPlayerError`、解码器级事件全无——黑屏时日志只能证明「位置没动」，证不了「为什么」。补三处读数：①`MainActivityPlayer` 的队列监听补 `onPlayerError` + `onPlaybackStateChanged`（只在状态变化时打）；②新文件 `playback/DecoderDiagnostics.kt`：一份 `AnalyticsListener`（解码器初始化/输入格式/首帧渲染），播放页与服务（`diagnosticsTag` 区分）共用；③`prog:live` 行补 `state=/pwr=/buf=`。出口与看门狗（5s 位置未变且 state≠READY → 提示+导出日志）属 A2，待真机读数定性后再接。另：`DecoderMode` KDoc 称软解兜底但工厂从未开过——补 `setEnableDecoderFallback(mode.allowsSoftware)`。

**缩略图纯黑图进缓存**：亮度门只挂在跨进程抓帧档，列表的四档链里「系统缩略图」档没有门，黑图直接当封面缓存、抓帧档永远轮不到。修法：每档出图后过同一份 `keep()` 亮度门，判黑不缓存、落到链尾；全失败时返回记下的第一张黑图兜底（`blackFallback`）——列表不能没有东西可点。

**视频库顶部提示条让位两次**：横幅自己补一份 `LocalTopBarInset`，列表层内部又让一次 = 用户报的「间距过大」，且列表被裁在横幅下、任何行都不会从玻璃带下穿过 = 「模糊失效」。修法：横幅改**覆盖层**（不占布局），高度用 `onSizeChanged` 实测后并入 `contentTopInset = LocalTopBarInset.current + 横幅高`，三档列表统一传它。规则已同步进 `docs/rules-ui.md` 的**顶部固定块只让位一次**一条。

**全部会话页顶栏无模糊**：它与设置二级页各画各的 M3 `TopAppBar`，不在玻璃采样层作用域。抽 `ui/glass/PageTopBarBand.kt`（mode/backdrop/tuning/状态栏一段的公共外壳），全部会话页先接入（内嵌 `HomeTopBar`，`windowInsets` 归零、底透明，玻璃由带子画）。

**tab 连按两次第二次更快**：机制是 `AnimatedContent` 转场中改目标从当前进度起步。先仪器化再决定：`switchTab` 记 `SystemClock` 起点，新目的地**首次布局**时打 `glass:tab=… switchMs=… retargeted=…`（按目的地去重、一次切换一行）；预热/snap 等手段等真机读数说话。旧 `LaunchedEffect(destination) glass:tab=` 行被该读数取代。

**门同步**：`PlayerWiringTest` 的「服务必须用共用工厂」判据从字面量放宽为正则（调用点新增 `diagnosticsTag = "single"` 具名参数）；`TopBarGlassWiringTest`（外壳计数 2→3、固定块让位整段重写）、`HomeShellWiringTest`（外壳计数、windowInsets 归零计数 1→2）、`LibraryThumbnailFallbackTest`（锚 `keep()` 包裹）按新结构改写。`meta:tracks`（`VideoMetadata` 逐轨 mime + csd 长度）是为字幕取证补的读数——4K 那支 tracks=2 本来就没有字幕轨，字幕问题在另一批文件上。
