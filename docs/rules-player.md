# 单视频播放页契约（PanePlay）

> `AGENTS.md` 的下沉明细，**改 `feature/player/` `MainActivityPlayer.kt`、播放页手势、PiP、后台播放前必读**。
> 与 `docs/rules-playback.md` 的分工：那边管**多路同步核心**（协调器、纠偏、表面注册表、缓冲、检查页），
> 本文件只管**单视频播放页**（一个播放器、一个表面、一套自己的手势）。两处都涉及时以更具体的一条为准。

## 播放器与后台服务

- 播放器唯一工厂是 `buildExoPlayer(context, decoderMode, dolbyVisionHint)`；`PlaybackService` 里不得再 `new Builder`（那是第二条配置来源）。
- 播放页的播放器住在 `PlaybackService : MediaSessionService`，界面侧持 `MediaController`（实现 `Player`），故 `PlayerScreen` 的形参类型是 `Player?` 而非 `ExoPlayer?`。
- 连接是**异步**的（`MediaController.Builder(...).buildAsync()`）：回调里必须核对 URI 与目的地（`playerRequest?.uri != uri || appDestination != PLAYER` → `controller.release()` 后返回）；退出时还要把「还没连上」的那一发按掉（`playerControllerFuture`），否则漏一个连着的会话 = 前台通知常挂。
- `PlaybackService.decoderMode` 必须在建服务内播放器**之前**赋值。

## 空窗（播放器未就绪）与控件显隐

- `player == null` 期间**什么都不画**（纯黑）：不得放进度圈、不得放片名。判据 `PlayerWiringTest.thePreparingWindowDrawsNothing`。
- 控件**进入即隐藏**：`controlsVisible` 初值为 `false`；点画面切换显隐；播放中 3 秒自动收起；**暂停时不收**（那会儿用户正要操作）。
- 空窗时长本身不是缺陷项：它由元数据读取（`VideoMetadataReader`，`MediaExtractor`）与跨进程控制器连接两段构成，缩短它需先有分段计时读数。

## 控件层形态（照参考实现 only_player）

- **一层整屏遮罩 + 无底条控件**：`Color.Black.copy(alpha = 0.3f)` 铺满画面，顶栏/底栏本身**不画背景条**。不要给顶栏/底栏加 `background(Black@0.35)` 的横条。
- **显隐走 `AnimatedVisibility` 淡入淡出**（150ms），条件仍是 `controlsVisible && PlayerPipPolicy.showsControls(inPictureInPicture)`。
- **顶栏三枚触点**：返回（`Icons.AutoMirrored.Outlined.ArrowBack`，MD3 顶栏导航图标的无圈箭头）+ 片名 + 画中画（设备支持时才有）+ 「更多」（`Icons.Outlined.Menu`，三横线），各 **40dp 触点 + 24dp 图标**；`windowInsetsPadding(systemBars ∪ displayCutout)` + 内外 4dp / 8dp，片名 `bodyLarge` + Medium、白色、`weight(1f)` 单行省略。图标一律**描边**（参考实现是 MingCute 线性集），不要退回 `Filled.*` 实心图标。
- **槽位照参考实现 `PlayerControlSlot` 分**：顶栏 = 返回 + 画中画 + 菜单；**滤镜属「菜单」槽**（磁贴，见下节）；**旋转 / 播放列表 / 倍速属角落组**（底栏右端，参考 `DefaultBottomRightControls`）。用户 2026-11-05 指定「pip 放右上角、右下角完整按照 Only Player 的功能实现」，画中画因此留在顶栏。不要把滤镜塞回顶栏、也不要让角落组退回只有一枚。门 `PlayerWiringTest.theIconGroupsSitInTheReferenceSlots` + `PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`。
- **40dp 是显式 `.size(PlayerControlsButtonSize)`**：M3 `IconButton` 的**布局**尺寸本来就是 40dp（最小触区只扩触摸范围、不撑布局，实测喂 `LocalMinimumInteractiveComponentSize provides Dp.Unspecified` 前后量到同一个 40dp，已删掉那段无效包裹），把它变成 48dp 的只有人自己写的 48。门 `PlayerControlsLayoutTest.topBarButtonsStayAtFortyDp`（改成 48dp 实测红）。
- **底栏两行**：第一行进度条独占（轨高 4dp、主色实心 + `White@0.3` 底轨、拇指 14dp = 白 2dp 描边 + 主色实心、`thumbTrackGapSize = 0`、不画 stop indicator、轨端离屏边 30dp = 8 + 15 + 7）；第二行「播放键 + 两行时间 + 上一支 + 下一支 + `Spacer(weight(1f))` + 角落组」。播放键是 **28dp 纯图标**（重播 / 暂停 / 播放，`Crossfade(tween(120))`），不加 `FilledTonalButton` 之类底片。
- **上一支 / 下一支**是 24dp 触点（照参考的 `PREVIOUS` / `NEXT` 槽），常驻不隐藏、只按队列可用性置灰（禁用色 `White@0.4`）；队列口径见下节。
- **角落组（底栏右端）**：`PlayerCornerControls`，40dp 触点，次序 **播放列表 → 方向 → 倍速**（`Icons.Outlined.PlaylistPlay / ScreenRotation / Speed`；
  用户 2026-11-05「播放列表按键放到右下第一位置」）。两枚常规图标 24dp，**方向那枚 20dp**（`PlayerCornerRotateIconSize`——`ScreenRotation` 字形几乎顶满 24dp 画布，与邻座并排时大一圈，用户同日「旋转图标太大了吧」；
  门 `PlayerControlsLayoutTest.theRotateGlyphIsSmallerThanItsNeighbours`，判的是未合并树里的图标节点）。方向那枚要「设备换方向」的图形，别用圆环箭头 `RotateRight`——用户 2026-11-05「横竖屏的图标换一个，这个看着不像」，参考是 MingCute `Rotation`：一横一竖两块圆角矩形 + 一角箭头。
  三枚都是真功能：旋转按**当前屏幕方向取反**（不写方向偏好）、播放列表打开卡片的那一页、倍速打开播放速度页；不要画成永远灰着的装饰。门 `PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`（同行 + 次序 + 贴右）、`PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage`。
- **时间两行**：第一行当前位置（点一下切 `-剩余`，片长未知时留在位置）、第二行总长 `White@0.6`（片长未知不画）。读数只用 `PlayerSeekPolicy.positionText/remainingText` + `DisplayFormat.duration`。
- **进度条用 `Slider(value = fractionFor(...))` 形态**而非 `SliderState`：拖动位置是本地 state（`dragPositionMs`），持 `SliderState` 还要反向同步，会与拖动互相覆盖。

## 沉浸、转向与表面

- **系统栏藏起来后 `WindowInsets.systemBars` 的 bottom 恒为 0**，故底栏底部必须叠一层 `systemBars ∪ systemBarsIgnoringVisibility ∪ systemGestures ∪ displayCutout` 的 `only(WindowInsetsSides.Bottom)`（union 取各边最大、不叠高），横向仍只用 `systemBars ∪ displayCutout` 的 `only(Horizontal)`；否则全面屏手势条直接压在第二排按钮上（用户 2026-11-05 报「底部控件没有给出手机全面屏手势的间距」）。不要用 `navigationBarsPadding()` 顶替（同为零），也不要把 `systemGestures` 用到左右（会把整排内容横向挤进来）。
- 单视频播放页仅在播放器实际播放（`Player.isPlaying`）时隐藏系统栏（`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`）；暂停、尚未开始、缓冲、播完或退出时恢复。系统栏不按方向分流。对比页的「全屏播放」不隐藏系统栏。
- 转向按**视频比例**：竖屏视频 `ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT`、否则 `ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE`；**元数据未到手时一律不请求转向**（否则先按横屏请求、再改竖屏 = 用户看到转两次）。
- 读不到比例时按横屏回落（主流视频是横的）。manifest 的 `configChanges` 含 `orientation|screenSize|screenLayout|smallestScreenSize`，故转向不重建 Activity。

## 手势（唯一实现：`PlayerGestureLayer` + 纯函数 `PlayerGesturePolicy`）

- **竖滑**：左半屏亮度、右半屏音量；分区按**手势起点**判（按当前位置判会在滑过中线时中途换功能）；基准为 `min(宽,高) × VERTICAL_FULL_SWEEP`；亮度下限 `MIN_BRIGHTNESS`。
- **双击**：缩放态 → 复位缩放（全站口径）；未缩放时左/中/右 = 快退 / 播放暂停 / 快进。
  - **中央播放/暂停提示**：双击中央才弹的中央胶囊（40dp 高、圆角 20dp、`Black@0.6` 底、20dp 图标 + 14sp「已暂停 / 已播放」），淡入 160ms、停留 **600ms** 自收。文案取**动作前**的播放态（正在播 → 这一下暂停 →「已暂停」）。
    底栏播放键不弹：它本来就在画面上，再叠一层提示是噪音。计时用自增序号重启（`playCapsuleSeq`），值相同也要能重新计时。形态与计时都在**共用组件** `PlayPauseCapsule`（`feature/player/PlayPauseCapsule.kt`）：播放页与对比页的切片/整帧格各用一份实例，不许在页面里再写一份胶囊样式。
    门 `PlayerScreenTest.doubleTapInTheMiddleShowsTheCapsuleAndItFadesByItself`、`PlayerWiringTest.thePlayCapsuleIsOnlyForTheDoubleTapAndTimesOutOnItsOwn`。
  - **对比页切片/整帧格的双击**（用户 2026-11-08 定「甲」）：直接接在 `CroppedComparisonSurface` 既有的 `detectTapGestures` 上（`onDoubleTap`），代价是单击（选中该格/切格内控件层）要等双击判定窗口，换来一套手势语义。
    分区与开关与滚动/同屏完全一致（左/右 1/3 进退、中 1/3 播放暂停，取 `gestures.doubleTapSeekEnabled / doubleTapPlayEnabled / doubleTapSeekMs`）；中间用中央胶囊、左右仍用顶部文字胶囊。
    同步档的 `onSourceSeekCommit` 以**被点这一路**为锚换算整条逻辑轴，所以只给这一路发起不会破同步。门 `PlayerWiringTest.theCroppedPanesAnswerDoubleTapsWithTheSharedCapsule`。
- **亮度归属只到视频页**：窗口亮度是 **Activity 级**的（首页/库/播放页/对比页共用一个 `window`），所以进视频页要记下原值、离页**写回**。接管点挂在 `appDestination` 那一层（`DisposableEffect(appDestination)`），不要逐页 `onDispose` —— 进/离页路径有库、最近、收藏、换片、PiP 回退好几条，逐条挂必漏一条，漏了就是「调一支视频的亮度，整个 App 跟着变暗且退出去不复原」（用户 2026-11-07 报障）。还原值可能是「跟随系统」哨兵，写窗口前要经 `writeWindowBrightness`（`BRIGHTNESS_OVERRIDE_NONE`），不能当 0 写（0 = 全黑）。
  - 「记住亮度」= **下次进视频页沿用上次的亮度**，离页仍然还原。不要实现成「退出后保持」——那等于把这个开关变成重新打开用户报的那个泄漏。
  - 纯函数 `brightnessOnEnteringVideoPage` / `brightnessOnLeavingVideoPage`，门 `BrightnessOwnershipTest`、`PlayerWiringTest.theBrightnessIsTakenOverOnlyOnVideoPagesAndRestoredOnExit`。
- **长按变速**：只在**播放态**进入；`holdSpeed` + 静音；收尾必须**另挂 `pointerInput` 等抬手**并 try/finally 兜底，且 `onHoldEnd` 里必须调 `flashLifetime.endGesture()`（漏了 = 倍速徽章永久常挂）。
- **缩放**：状态**唯一持有者**是 `PlayerZoomState`（手势层与画面层共用同一份实例；宿主再留一份会带来一拍的快照窗口，放大后的单指位移会被判成亮度/音量）；限位走 `VideoZoomPolicy.clampScale/clampOffset`，用**手势层自己的 `size`**，不复制宿主的 `paneSize`。
- **多指分流**：观察层走 `PointerEventPass.Initial`；缩放态（`VideoZoomPolicy.isZoomed`）不消费单指，让给 `transformable` 平移。
- **出口唯一**：音量只有 `player.volume = if (holdActive) 0f else volumePercent / 100f`，倍速只有 `setPlaybackSpeed(if (holdActive) holdSpeed else playbackSpeed)`（`playbackSpeed` 就是倍速面板改的那个 state，两处各写一次会互相覆盖）。不写全局 `isMuted`（用户可见、随会话持久化）。
- 提示复用 `GestureFlashLifetime` + `GestureFlashRecycler` + `LocalGestureFlashClock`，不另造一套计时。

## 画中画与后台播放

- 入口判据 `PlayerPipPolicy.canEnterPip(appDestination == PLAYER, pipSupported)`；只有播放页 `setAutoEnterEnabled(true)`（否则首页按 Home 也会弹一个空 PiP 窗）。
- 比例必须经 `PlayerPipPolicy.aspectRatio` 夹进 `[0.4184, 2.39]`：`setAspectRatio` 对越界值直接抛 `IllegalArgumentException`。
- `setSourceRectHint` 传视频面在窗口里的矩形；矩形空（还没测量出画面）时不设。
- 进 PiP 后收掉控件与手势，判据 `PlayerPipPolicy.showsControls(inPictureInPicture)`。

## 进度回写

- 退出与**30 秒周期**共用 `saveCurrentPlayerProgress()`（`PROGRESS_SAVE_INTERVAL_MS`）；周期任务在换片、退出、`onDestroy` 三处都要停。
- R19 起播放器在服务里继续跑，故 `onStop` 与周期两处都必须写，任一缺失都表现为「后台回来位置落后」。
- **会话内还有一张实时表**（用户 2026-11-07 报「看完跳到下一支，那支变成未看」）：`livePlaybackProgressByUri`（uri → 位置，**跟着播放头覆盖写**），播放页每 **1 秒**采样（`PROGRESS_SAMPLE_INTERVAL_MS`，只喂内存表、不写盘），`onMediaItemTransition` 前先把**上一支**的进度落盘（此刻 `playerRequest` 还没换，过了这一行就再也不知道上一支看到哪）；
  记多少由播放器给的 `reason` 决定 —— `progressOnItemTransition(reason, 总长, 采样值)` 只在 `MEDIA_ITEM_TRANSITION_REASON_AUTO`（自然播完换下一支）与 `_REPEAT`（循环回开头）按**总长记满**，`_SEEK`（手动换片）与 `_PLAYLIST_CHANGED`（删/拖）只用采样值；
  总长未知时退回采样值。不要只看采样值：每秒采一拍，30 秒的片子 28.2 秒跳走就只记 94%，「已播完」被写成「已看 94%」，`onPlaybackStateChanged(STATE_ENDED)` 记满并落盘。播放列表读数取 `mergedProgressMs(落盘快照, 实时表)` —— **实时值优先**（不是取大者）。
  门：`PlaybackProgressTest.aNaturalTransitionCountsTheWholeVideo` + `PlayerWiringTest.theLiveProgressFeedsThePlaylistAndSurvivesTheItemSwitch`。
  内存表不许写成「只增不减」：打开视频永远从 0 开始（无续播），取大者会让重播一支看完的片子的读数卡在旧值不动、直到播放头越过旧值才一路跳上去（用户 2026-11-08「进度会跳着走」「打勾的重播不会重新计算」）。跨会话仍是「最后位置」覆盖。
  不要只靠 30 秒回写：播完自动换下一支这条路径从来没写过，而列表又是进页那一刻的快照。
  - 第二行读数 **只有时间、没有体积**（用户 2026-11-08「整个播放列表都不再显示体积」）：`playlistMetaText(item, currentPositionMs)` = `playlistTimeText(进度, 时长, isCurrent)`。
    四态（B 站写法）：没看过 → 只给总长 `16:08`（**不写「未看」**，缺省就是没看过）；看了一部分 → `0:31/16:08`（斜杠**不留空格**，省 6dp）；已看完 → **`已看完`** 三个字（+ 右上角对勾）；总长读不到（MediaStore 没索引到，日志里 178 项中有 88 项 `dur=0`）→ `已看 0:31`，不编一个假总长。
    正在播的那一行**恒给「已看/总长」**（含 `0:00/16:08`）：换片瞬间播放头在 0，按「没看过」判会退化成只写总长，看起来与「没看过」的行一模一样（用户 2026-11-08「切换时会先显示总时长」）。`DisplayFormat.duration(0)` 返回 null，所以「已看」那段要兜 `0:00`。
    `positionMs` 只有**一个写入口** `applyReportedPosition(reported)`，轮询 / 换片 / `onPositionDiscontinuity` 三处都经它，判据是纯函数 `positionAfterReport(reported, shown, pendingTarget, sinceItemChange)`：正数直接采用；
    报 0 且刚换片（≤ `POSITION_FLASH_WINDOW_MS` = 1s）时顶住 `pendingTargetMs`（没有目标才是真从头）；远期来的 0 当抖动忽略。换片回调**不许清零**，直接 `positionMs = pendingTargetMs`；
    总长读不到时也不许把已知值抹成 0。两条都是「闪一帧」的成因（用户 2026-11-09「来回切时间的数字会闪一下 / 00:xx 闪到 xx:xx」）。门 `PlayerWiringTest.theCurrentRowFollowsDiscontinuitiesInsteadOfThePoll`。
    不要退回百分比：整数百分比对两小时片子是「1% = 72 秒」，天然跳格且读不出还剩多久。门 `PlaybackProgressTest.theCurrentRowAlwaysShowsWatchedOverTotal` + `theTimeTextReadsAsWatchedOverTotal`、`PlayerScreenTest.playlistRowsShowTimeAndDropTheSizeColumn`、`PlayerWiringTest.thePlaylistKeepsSearchLocateAndScrim`。
  - 看完另有一枚**对勾**：`watchedCompleted(progressMs, durationMs)` 与缩略图进度条同源，命中时缩略图**右上角**叠 16dp 主色圆 + 11dp 的白勾。它读的是同一个「播放头优先」的进度值，所以**重播一开始就掉勾**（用户 2026-11-08 要的就是这个）。门 `PlaybackProgressTest.watchedCompletedMatchesTheLabel` + `PlayerScreenTest.finishedRowsReadAsWatchedThroughWithTheCheckmark`（数 `播放列表已看完` 节点）。
  - 进度记录是**唯一数据源**，它的条数上限就是「能有进度的行数」：`RecentVideoLibrary.LIMIT = 500`（存储）、`DISPLAY_LIMIT = 30`（首页最近播放只展示前 30 条）。不要把存储上限拉回 30 —— 178 项的文件夹里只有最近 30 支有进度，其余全显示「没看过」（用户 2026-11-08 报「178 个视频后面都显示未看」）。

## 权限与导航

- 后台播放通知权限 `POST_NOTIFICATIONS`（13+ 才是运行时权限）：**不在起播时申请**；入口是设置页「播放」组的「后台播放通知」一行（`NotificationPermission` + `PlayerWiringTest`/`NotificationPermissionTest`）。判据 `NotificationPermission.isGranted(sdkInt, runtimeGranted)`：API 32 及以下**恒真**。
- `AppDestination.PLAYER` 是独立目的地：`performBack` 的 `when` 里必须在 `else -> finish()` **之前**加 PLAYER 分支，否则按返回直接退出 App；instance state 恢复要排除 PLAYER（`?.takeIf { it != AppDestination.PLAYER }`，恢复出来是空转黑页）。
- 退出顺序固定：取位置 → 落目的地 → 恢复系统栏 → 记最近播放 → **等一帧** → `stop()` + `release()`。等帧只能 `mainHandler.post`（在 `lifecycleScope` 里用 `withFrameNanos` 必抛 `IllegalStateException`），判据 `PlayerWiringTest`。
- 进入播放页有四条路：项目库 / 收藏 / 最近播放 / **外部 app 用「打开方式」**（`ACTION_VIEW`）。外部那条在 manifest 用单独的 `intent-filter`（`android.intent.action.VIEW` + `android:mimeType="video/*"`）声明 —— 只声明 `SEND`/`SEND_MULTIPLE` 时「分享」菜单里有我们、「打开方式」里没有（用户 2026-11-08 报障）。
  处理在 `handleShareIntent` 里**先判 `ACTION_VIEW`**：单支直接进播放页（`openExternalVideo`，队列来源 `external:<uri>`、只有这一支，上一支/下一支置灰），不要让它走 `SEND` 那条路 —— 那里要 `VideoSelection.canStartComparison`（2~4 路），单支会被挡掉，表现是「点开没反应」。
  外部 URI 多半是一次性读权限，故**不写进最近播放**。门 `PlayerWiringTest.externalAppsCanOpenAVideoWithUs`（判带引号的完整 action 名，裸 `VIEW` 会被 `VIEW_OFF` 之类前缀假绿）。

## 滤镜（单视频播放页）

- **效果链只能挂在服务里**：播放页拿到的是 `MediaController`（`Player` 接口），而 `setVideoEffects` 是 **`ExoPlayer` 独有**的 API —— 界面侧没有可调用的对象。故界面只负责发参数，由 `PlaybackService` 把 `VideoFilterEffects.build(settings)` 挂到真播放器上。
- **参数通路走自定义 `SessionCommand`**（动作名 `com.paneplay.action.SET_VIDEO_FILTER`，**必须带包名**：裸名会与其它应用撞名，而撞名时系统只静默不投递）。选它而不是像 `decoderMode` 那样用静态字段，是因为滤镜要**播放中即时生效** —— 静态字段没有「变了」这个事件。自定义命令必须经 `onConnect` 的 `setAvailableSessionCommands` 声明（在 `DEFAULT_SESSION_COMMANDS` **之上**追加，整份替换会把默认会话命令砍掉）。
- **`Brightness` / `Contrast` / `HslAdjustment.adjustSaturation` 收的都是增量，0 = 不变**（`isNoOp` 判据是「矩阵 == 单位阵」或 `x == 0`）。把倍率直传给 `Contrast` 会「对比拉到爆」且一路静默；直传给 `Brightness` 则在 >1 时 **`IllegalArgumentException: brightness value outside of range from -1f to 1f`**（用户一拖亮度滑杆就崩）。换算集中在 `VideoFilterEffects` 一处，全部传 `倍率 - 1`。门：`VideoFilterTest`（行为 + 源码判据）。
- **非 SDR（HDR/DV）绝不能挂效果链**（真机实测：DV 接进 GL 合成后**颜色不对、甚至播不了**）。判定只有一处：`filterEffectsAllowed(settings, dynamicRange, videoFormat)` —— ①恒等不挂；②`dynamicRange` 非 SDR 不挂（`null`/`UNKNOWN` = 没读出来，放行，由第③层兜）；③服务侧按**当前**视频轨的 `ColorInfo.isTransferHdr` 复判（宿主那份范围可能没读到）。UI 置灰与命令行判定共用 `VideoDynamicRange?.allowsFilterEffects()`，**不许各写一份**。
- **空表也会碰渲染路径**：`ExoPlayerImpl.setVideoEffects` 没有空表短路（直接 `sendRendererMessage`），`MediaCodecVideoRenderer.setVideoEffects` 也没有 `isEmpty` 早退 —— 所以服务侧「**没挂过就一个 API 都别调**」（`if (!allowed && !filterAttached) return`），「摘掉效果」只在确实挂过时才发空表。宿主发命令时必须把 `dynamicRange` 一起带过去（发命令时还没 `prepare`，服务侧拿不到 `videoFormat`）。
- **恒等必须回空表**（`if (safe.isIdentity) return emptyList()`）：挂一条 no-op 的效果同样会让播放器走 GL 合成路径（多一层帧拷贝），与玻璃 DEFAULT 档「不许挂录制层」同一条纪律。参数一律先 `clamped()`；存档是一个 `亮度|对比|饱和|色相` 的串（键 `video_filter`），坏数据回落默认、越界**夹回边界**。
- **锐化与 Gamma 不做**：`media3-effect` 没有这两个现成效果（逐类清点过 AAR），要用 `ColorLut` 自造查找表或 `ConvolutionFunction1D` 自卷核 —— 属真做事，不放进「最小验证」。面板里明说了这一点。
- **真机未验**：Effect 需要 GL 上下文，非 SDR（`SurfaceView`）与 Dolby Vision 路径能否挂上尚未在设备上确认。

## 播放页浮动卡片（`PlayerPanel`：菜单 / 播放列表 / 播放速度）

- **形态是屏内浮动卡片**（参考实现 `MenuOverlayView` → `FloatingPlayerPanel`），不是 `ModalBottomSheet`：竖屏贴底居中、横屏贴右占 **45% 宽**（最多 400dp），外边距 12dp、圆角 28dp、**无投影**（不要回到 `shadow(16.dp)`：卡片四周已经压了 0.32 遮罩，投影只会在卡缘多一圈暗晕，开合动画跟着缩放一起糊，用户 2026-11-10 报的就是这个）；
  底色 **`surfaceContainerLow`（不透明）** + 1dp `onSurface@0.1` 描边 —— 这两样照 Material 3 的模态底面板：容器色位是 `colorSurfaceContainerLow`、`tonalElevation = 0`、resting elevation 只有 **1dp**（`m3.material.io/styles/elevation/tokens`、material-components-android `BottomSheet.md`），1dp 在 0.32 遮罩上等于看不见；
  不要改成半透明（亮画面会从卡片里透出来）、不要把 1dp 提到 6dp 当"层次感"（那是 dialog 的档，卡片厚度会变成一个框）。点卡片外任意处、返回键、或再点一次「更多」之外的入口都走 `onDismiss`。
- **卡片高度按行数算，不再写死比例**（用户 2026-11-07 定 D 方案，报障原话「现在的播放列表真的有 45% 显示面积吗」）：`playerPanelCardHeightDp(availableHeightDp, headerHeightDp, rowHeightDp, landscape)` = `clamp(可用高 × 45%, 标题栏 + 6 行 × (行高 + 行距) + 6dp, 可用高 × 70%)`，横屏不压 70% 顶。
  行高由**当前字阶**算（`bodyMedium.lineHeight + labelSmall.lineHeight` 与 64dp 16:10 缩略图取大者，再加 8dp×2 内边距），所以 160% 字阶下卡片跟着长高、行数不变（旧的 45% 在 160% 字阶只剩 3.6 行）。
  横屏算出来小于可用高时靠 `CenterEnd` 对齐自动变「垂直居中短卡」：手机横屏（可用高 < 目标高）仍取满高、观感与改造前一致，平板横屏收成 6 行高的短卡。不要再写 `fillMaxHeight(PlayerPanelPortraitHeightFraction)`。
  门 `PlayerPanelHeightTest`（三挡尺寸算术）、`PlayerScreenTest.thePlaylistPanelGrowsToSixRows`（量布局实物：390×844 下必须 420dp）、`PlayerWiringTest.thePanelHeightComesFromTheRowCountInsteadOfAFixedFraction`。
- **显隐由 `visible` 驱动，不用 `if` 摘子树**（`if (visible)` 只有进场没有退场，卡片会「啪」地消失）。动画是**位移 + 弹簧**，不要退回 `fadeIn() + scaleIn(0.96f)`：面板锚在底边，中心缩放会让底边往屏幕外跑、上边往上抬，观感是「胀出来」而不是「升起来」；
  且 fade 与 scale 各跑各的默认曲线，中段整张卡半透明、文字在动，用户 2026-11-10 报的「不丝滑」就是这个。现行值：进场 `slideInVertically(spring(dampingRatio = 0.6f, stiffness = StiffnessMediumLow), initialOffsetY = { it / 13 })`（420dp 卡 ≈ 32dp，过冲约 3dp）`+ fadeIn(tween(80))`（透明度必须单独一条时钟且在 80ms 内到位，否则中段文字发虚）；
  退场 `slideOutVertically(tween(240, FastOutLinearInEasing), { it / 15 }) + fadeOut(tween(240))`；遮罩 `fadeIn/fadeOut(tween(200))`，比卡片先落定。
  门 `PlayerWiringTest.thePanelSlidesUpInsteadOfZoomingFromTheCenter`。
- **卡片是有路由的一页容器**：`PlayerPanelRoute { Menu, Playlist, PlaybackSpeed }`，`route == null` 即关闭；关闭时内容停在**最后那一页**播完退场（照参考实现的 `lastVisibleRoute`，否则关卡片会先闪回菜单）。子页标题栏左侧是返回键（`Icons.AutoMirrored.Outlined.ArrowBack`，「关闭卡片」，与播放页顶栏同一枚 MD3 无圈箭头），**动作是关卡片回画面**——参考实现回根菜单，但用户 2026-11-06 明确「播放列表返回按钮怎么是回到更多页面」，所以子页一次退回视频；根菜单没有返回键。标题左对齐、右端挂计量（`titleMedium`），播放列表页的计量是「第几支 / 共几支」。
- **开卡片先收控件、关卡片放回**（参考实现 `hideControls()` → 关闭时 `showControls()`）：不收的话顶栏压在卡片上方抢同一块画面；关掉不放回则用户会觉得页面卡住。
- **条目的排列形状照参考实现**：`LazyVerticalGrid(GridCells.Adaptive(92.dp))`（磁贴最小宽 92dp），每项是 **84dp 高的磁贴**（图标在上、标签在下、居中）—— 参考实现的 `MenuRootContent` 就是这个形状，**不要退回「图标左 + 文案 + 右箭头」的列表行**（那是 `MenuTileButton` 之外的另一种观感，同屏两套语义要用户学两次）。门 `PlayerWiringTest.theMoreMenuFollowsTheReferenceTileGridLayout`。
- **「更多」键在顶栏最右端**（`Icons.Outlined.Menu`，参考实现 `ControlsTopModernView` 的 `btn_menu`）。它有多条路由，我们目前是**视频信息 + 滤镜**两条 —— **加条目只动这个菜单，不再动顶栏**：参考实现的 `MENU` 槽就是收这类「不常用但要有」的开关，顶栏只留返回与菜单两枚。
- **滤镜从顶栏迁进菜单**（参考实现把 `VIDEO_FILTERS` 归 `MENU` 槽）：磁贴点击 → `panelRoute = null` + `filterSheetOpen = true`，与「视频信息」同一条两级切换纪律。门 `PlayerMoreMenuTest.moreMenuOpensTheFilterSheetFromItsTile`。
- **两级弹层不许叠**：点「视频信息」必须先 `panelRoute = null` 再 `videoInfoOpen = true`（滤镜同理）。
- **播放列表页 = 播放器自己的队列**（`PlayerPlaylist(items, onSelect, onRemove, onMove)`，数据是 `playerQueue` 对播放器队列的镜像，由 `syncPlayerQueue` 从 `onTimelineChanged`/`onMediaItemTransition` 抄回）。
  形状按用户 2026-11-07 定稿的「乙」方案：**行高 56dp 量级**（内边距 h8/v8、行距 2dp —— 一屏 5 行，比旧版 86dp 行少滚 13 屏）、**行首 64dp 宽 16:10 缩略图**（`loadVideoThumbnail` 取图，取不到画 `Icons.Outlined.Movie` 20dp 占位）、片名 `bodyMedium` **单行**（当前项 `SemiBold`）、**第二行读数 `labelSmall` = `0:31/16:08`**（`playlistMetaText` → `playlistTimeText`；
  当前项读播放器的 `currentPositionMs`；不写体积，用户 2026-11-08 撤掉整列）、缩略图**贴底 2dp 进度条 + 右上角看完对勾**（不再画时长角标——时长读数搬到第二行，用户 2026-11-08）、行尾 ✕。
  行为：点行 `seekToQueueItem(i)` 换片（按续播规则定位，见「接着上次看」）、✕ `removeMediaItem(i)` 出队（**无撤销**）、长按拖动 `moveMediaItem(from, to)` 重排、**打开时**滚到当前项。
  - 滚动定位只能 `LaunchedEffect(Unit)`（每次打开跑一遍）：拿 `items.size` 当 key 的话，删一行效果就重启、列表被拉回正在播的那一行（用户 2026-11-06 报障）。门 `PlayerScreenTest.removingARowKeepsTheScrollPosition`（装置里正在播的必须是**非首行**，否则 `if (current > 0)` 不滚、门假绿）。
  - 行按 **uri 做 key**（`items(rows, key = { it.value.uri.toString() })`）+ 每行 `Modifier.animateItem()`：删行时整列滑过去、被删行淡出收拢；没有 key 时行状态（缩略图、拖动态）会留在原槽位上。
  - **第二行可缺**：时间读不到总长时只能说「已看 0:31」；连进度与总长都没有才整段不画——不许留一个孤零零的「·」。
  - **第二行不再有体积**：体积链路（`PlayerRequest.sizeBytes` / `RecentVideo` 第 6 段 / `MediaMetadata.extras` / `PlayerPlaylistItem.sizeBytes`）已随用户 2026-11-08 的「撤掉体积列」整条删除。不要为「省一次跨进程搬运」再把体积塞回 `MediaMetadata` 的附加字段 —— 它对界面不再有读者。
  - **当前项标记是「左缘 4dp 主色竖条 + 行底 `surfaceContainerHighest` + 片名 SemiBold」三样**，不再在缩略图里画播放圈：64×40 的缩略图上角标与圆圈实测重叠 16×7px（角标挪到底边后两者仍然抢同一条下沿）。
  - 竖条必须用行自身的 `.drawBehind { drawRect(currentMarkerColor, Size(4.dp.toPx(), size.height)) }` 画，不要塞一个 `fillMaxHeight()` 的子 Box：列表项拿到的是**无限高约束**，`fillMaxHeight()` 算出来是 0（2026-11-07 实测：竖条自落码起一直没画出来，全靠底色与 SemiBold 顶着，所有结构断言都看不出这一态）。颜色要在组合作用域先取出（`drawBehind` 的 lambda 是 DrawScope）。门是**像素门** `PlayerScreenTest.theCurrentRowPaintsItsPrimaryBarOnTheLeftEdge`（`captureToImage().toPixelMap()` 扫左缘找主色像素）。
  - ✕ **仅当队列 >1 项**才画（删空队列 = 播放器无媒体项）；不许写成只有文字的列表（用户 2026-11-05「播放列表怎么没有视频的缩略图」）。
  - **长列表的三样装置**（一屏只有五行，缺一样就没有位置感）：标题栏右端计量写 **`N / M`（第几支 / 共几支）**、标题栏两枚 40dp 动作键 —— 放大镜（**搜索默认折叠**，展开才出 `OutlinedTextField`，过滤只改「看哪几行」、动作仍拿**原始下标**）与**靶心** `Icons.Outlined.MyLocation`（滚回当前项）、列表右侧 **4dp 常驻滚动条**（不足一屏不画，拇指最小 24dp）。
  - **卡片后面压 `Scrim.Modal`（0.32）遮罩**：卡片浮在亮色列表页/画面上，没有遮罩边界读不出来（这个档位是全应用模态遮罩的唯一真源，不要在播放页另写一个 alpha）。
  - **接着上次看（用户 2026-11-08 拍板「甲」）**：`resumePositionMs(进度, 总长)`（不足 1 秒 / 已看完 / 距末尾 ≤1 秒 → 0，总长未知按进度）由 `resumePositionFor(uri)` 收口，进度取 `mergedProgressMs(落盘快照, 实时表)`。
    三个落点必须一致：交队列时给起始位置（`setMediaItems(…, startIndex, startPositionMs)`）、点行/上一支/下一支走 `seekToQueueItem(index)`（`seekTo(index, 续播位置)`；
    `seekToDefaultPosition` 就是「从头」，等于没做）、自然连播（`reason == AUTO`）也按同一规则续播。外部 `ACTION_VIEW` 递来的单支不续播（用户从别的 app 点开＝现在就看）：判据 `playerResumeEnabled`，由 `openSingleVideo` 按来源 key 的 `external:` 前缀落定。
    续播时给一次顶部文字胶囊 `从 0:31 继续`（`playerResumeNotice` → `PlayerScreen` 的 `flashOnce`，显示后回调清空，不要留成常驻状态，否则转屏/回 PiP 会再弹一遍）。门 `PlaybackProgressTest.theResumePositionSkipsTheStartAndTheEnd` + `PlayerScreenTest.theResumeNoticeIsShownOnceAndThenCleared` + `PlayerWiringTest.theQueueResumesFromTheStoredPosition`。
  - 重排落点走纯函数 `playlistDropIndex(from, dragY, itemHeights)`：判据是**中心距离最近**（「纵向范围相交」分不出「同一行」与「已越过」），没量到高度的行用平均值兜底。门 `PlayerPlaylistOrderTest`（6 例：下移/上移/抖动不动/越界/未量行兜底/空列表）。
  -**缩略图状态必须按 uri 重建**：`remember(key) { mutableStateOf(LibraryThumbnailCache.get(key)) }` + `LaunchedEffect(key)`，不要用 `produceState(initialValue, key)` —— 后者只让 producer 重跑，`remember` 出来的状态对象不跟 key 换，`if (value == null)` 永远读到上一支的图，删掉一行后下面每行都顶着前一行的缩略图（用户 2026-11-06 报的那一态）。
  - 门 `PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage`（含「每行一枚缩略图」计数，找未合并树）、`PlayerScreenTest.theRemoveButtonIsHiddenWhenOnlyOneItemIsQueued`、`PlayerWiringTest.thePlaylistIsThePlayersRealQueue`、`PlayerWiringTest.thePanelBackButtonIsMd3AndThumbnailsAreKeyedByUri`（后半条钉的就是上面这个写法，出图与 Robolectric 都看不出「图是哪一支的」）。
- **播放速度页**：步进键（±0.01）+ 大号数值、滑杆 0.2~4.0、十枚预设 `FilterChip`（0.2/0.5/0.75/1/1.5/2/2.5/3/3.5/4），选中判据按「百分之一为单位的整数」比，别比格式化字符串。参考实现还有「跳过静音」开关，不搬：`skipSilenceEnabled` 不在 `androidx.media3.common.Player` 接口上（只有 `ExoPlayer` 有），本页拿的是跨进程 `MediaController`。门 `PlayerScreenTest.speedPageChangesThePlaybackSpeedAndGoesBack`。

## 换片要顶住的目标位置，从队列条目算，不读宿主状态

`onMediaItemTransition` 里要立刻给新行一个正确的位置读数，否则新行先画一帧 `0:00`（用户 2026-11-09「来回切时间的数字会闪一下」）。目标值取 `resumeTargetFor(mediaItem.mediaId)`：在 `playlist.items` 里按 uri 找到那一条，用它的 `progressMs` / `durationMs` 过 `resumePositionMs` —— 与宿主 `resumePositionFor` 同一判据。

不要把这个目标从宿主状态读进来（曾经是 `playerPendingResumeMs → pendingResumeMs` 形参，即使套了 `rememberUpdatedState` 也不行）：宿主写 state 到重组合落地有 1~4ms 窗口，换片回调正好落在里面。2026-11-10 的日志把这一点钉死了：`prog:pending src=seekTo ms=16374` 之后 **4ms** 就打出 `prog:pos src=transition reported=0 pending=0`，接着 `prog:shown … text=0:00/0:23` 一帧，再由 `discontinuity` 改回 `0:16/0:23`。同一份日志里还有反向一态：读到上一支的目标，先画成 `已看完` 再跳到 `0:00/0:14`。两种都是「读到了上一版」，所以判据必须不依赖时序。

另外：监听器建在 `DisposableEffect(player)` 里**只建一次**，凡是在监听器/长生命周期协程里要用的形参，一律先 `val latest = rememberUpdatedState(param)` 再读（这条仍然成立，只是本处不再用形参当目标）。门 `PlayerWiringTest.theCurrentRowFollowsDiscontinuitiesInsteadOfThePoll`。

## 上一支 / 下一支（队列）

- **入队来源 = 用户点开那一刻眼前那份列表**（「所见即队列」，用户 2026-11-06 拍板方案 B）：库/收藏的回调把**同批可见视频**一起交出来（`onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit`），最近播放交 `recentPlayerRequests`；宿主按 `PlayerQueueOrigin(key, items)` 收。key 取 `library:<folderPath>` / `favorites` / `recent`。
-不要退回「队列 = 最近播放」：那是看过的顺序，与眼前这批视频无关 —— 从文件夹点开第二支，「上一支」仍灰着、「下一支」却是上个礼拜看的另一支片子（用户 2026-11-06 报的「排序不合理」）。
- **进入播放页那一刻落成队列**（只在 `appDestination != PLAYER` 时算），随后**整段**交给播放器：`controller.setMediaItems(queue.map { playerMediaItem(...) }, startIndex, 0L)`。此后队列的真相在播放器里，`playerQueue` 只是它的镜像（`syncPlayerQueue`）。
- **同一来源再次进入时沿用缓存**（`playerQueueReusable(playerQueueOriginKey, incoming, playerQueue, request)`：来源键相同且这一支仍在缓存队列里）：否则删掉的行、拖过的顺序一退出播放页就复原。队列仍**不写盘**，进程结束即清空。
- **换片 / 删除 / 重排 / 上一支 / 下一支全部落在播放器队列上**：`seekToDefaultPosition(i)`、`removeMediaItem(i)`、`moveMediaItem(from, to)`、`seekToPreviousMediaItem()`、`seekToNextMediaItem()`。不要退回「重新 `openSingleVideo` 拆播放器再连一次」——那会黑一帧，且删除/重排对播放器毫无影响。门 `PlayerWiringTest.thePlaylistIsThePlayersRealQueue`。
- **换片要跟着换 `playerRequest`**：`onMediaItemTransition` 里更新它（进度回写按当前项、`mediaId = uri`），并重读元数据 → `applyOrientation` / `syncPipAutoEnter` / 重发滤镜命令。不更新就会把进度写回上一支。
- **队列不写盘**（用户 2026-11-05「1不写盘」）：`closeSingleVideo` 与 `teardownPlayerInstance` 都 `clearMediaItems()`，退出即清空。不要为了「下次打开还在」偷偷落盘。
- **当前这一支不在来源列表里 → 插到队首**（`playerQueueOf`）：例如刚加进文件夹就点了它，「下一支」仍可翻；队首的「上一支」灰着。
-不要在 `openSingleVideo` 里读盘（`loadAll()` 会卡住进入那一帧）：队列只认界面已经算好的那份列表。门 `PlayerQueueTest`（纯函数：三种入队 + 三种复用判定）、`PlayerWiringTest.thePlaylistQueueIsTheListTheUserWasLookingAt`（三个渲染分支各交自己那份、宿主按来源构造）、`PlayerScreenTest.skipButtonsFollowTheQueueAndCallBack`（禁用态 + 真回调）。
- **轨道来源是 live 播放器**：`videoTrackInfoFromPlayerTracks(player?.currentTracks)`。自适应换档后只有「正在播的那组」是对的，挑选规则 = 优先 `isSelected` 的组、没有选中项时退回第一组。不要图省事再读一遍文件：那会显示与当前播放流不一致的轨道。
- **兜底顺序**：live 轨道取不到时退回开播前读到的 `metadata`（`videoTrackInfoFromMetadata`）—— 手上已有分辨率/帧率却画「读不到轨道信息」是骗用户。两者都没有才画失败态，且**文案与列表侧不同**（「播放器还没有给出轨道信息」，而不是「文件可能已删除或容器不受支持」）。
- 面板渲染与列表侧**同一实现**：`ui/videoinfo/VideoInfoSheet.kt` 的 `InfoBody`（列表侧入口是选择态顶栏 ⓘ，规则在 `docs/rules-ui.md` 的**视频信息面板**一条）。门：`VideoTrackInfoMappingTest`（纯函数 9 例）、`PlayerMoreMenuTest`（行为 2 例，含元数据兜底那一态）、`PlayerWiringTest.videoInfoTakesTracksFromTheLivePlayerAndFallsBackToMetadata`（接线）。
