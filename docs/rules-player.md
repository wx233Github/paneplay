# 单视频播放页契约（VideoCompare）

> `AGENTS.md` 的下沉明细，**改 `feature/player/` `MainActivityPlayer.kt`、播放页手势、PiP、后台播放前必读**。
> 与 `docs/rules-playback.md` 的分工：那边管**多路同步核心**（协调器、纠偏、表面注册表、缓冲、检查页），
> 本文件只管**单视频播放页**（一个播放器、一个表面、一套自己的手势）。两处都涉及时以更具体的一条为准。

## 播放器与后台服务

- 播放器唯一工厂是 `buildExoPlayer(context, decoderMode, dolbyVisionHint)`；🚫 `PlaybackService` 里不得再 `new Builder`（那是第二条配置来源）。
- 播放页的播放器住在 `PlaybackService : MediaSessionService`，界面侧持 `MediaController`（实现 `Player`），故 `PlayerScreen` 的形参类型是 `Player?` 而非 `ExoPlayer?`。
- 连接是**异步**的（`MediaController.Builder(...).buildAsync()`）：回调里必须核对 URI 与目的地（`playerRequest?.uri != uri || appDestination != PLAYER` → `controller.release()` 后返回）；退出时还要把「还没连上」的那一发按掉（`playerControllerFuture`），否则漏一个连着的会话 = 前台通知常挂。
- `PlaybackService.decoderMode` 必须在建服务内播放器**之前**赋值。

## 空窗（播放器未就绪）与控件显隐

- `player == null` 期间**什么都不画**（纯黑）：不得放进度圈、不得放片名。判据 `PlayerWiringTest.thePreparingWindowDrawsNothing`。
- 控件**进入即隐藏**：`controlsVisible` 初值为 `false`；点画面切换显隐；播放中 3 秒自动收起；**暂停时不收**（那会儿用户正要操作）。
- 空窗时长本身不是缺陷项：它由元数据读取（`VideoMetadataReader`，`MediaExtractor`）与跨进程控制器连接两段构成，缩短它需先有分段计时读数。

## 控件层形态（照参考实现 only_player）

- **一层整屏遮罩 + 无底条控件**：`Color.Black.copy(alpha = 0.3f)` 铺满画面，顶栏/底栏本身**不画背景条**。🚫 不要给顶栏/底栏加 `background(Black@0.35)` 的横条。
- **显隐走 `AnimatedVisibility` 淡入淡出**（150ms），条件仍是 `controlsVisible && PlayerPipPolicy.showsControls(inPictureInPicture)`。
- **顶栏三枚触点**：返回（`Icons.AutoMirrored.Outlined.ArrowBack`，MD3 顶栏导航图标的无圈箭头）+ 片名 + 画中画（设备支持时才有）+ 「更多」（`Icons.Outlined.Menu`，三横线），各 **40dp 触点 + 24dp 图标**；`windowInsetsPadding(systemBars ∪ displayCutout)` + 内外 4dp / 8dp，片名 `bodyLarge` + Medium、白色、`weight(1f)` 单行省略。图标一律**描边**（参考实现是 MingCute 线性集），🚫 不要退回 `Filled.*` 实心图标。
- **槽位照参考实现 `PlayerControlSlot` 分**：顶栏 = 返回 + 画中画 + 菜单；**滤镜属「菜单」槽**（磁贴，见下节）；**旋转 / 播放列表 / 倍速属角落组**（底栏右端，参考 `DefaultBottomRightControls`）。用户 2026-11-05 指定「pip 放右上角、右下角完整按照 Only Player 的功能实现」，画中画因此留在顶栏。🚫 不要把滤镜塞回顶栏、也不要让角落组退回只有一枚。门 `PlayerWiringTest.theIconGroupsSitInTheReferenceSlots` + `PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`。
- **40dp 是显式 `.size(PlayerControlsButtonSize)`**：M3 `IconButton` 的**布局**尺寸本来就是 40dp（最小触区只扩触摸范围、不撑布局，实测喂 `LocalMinimumInteractiveComponentSize provides Dp.Unspecified` 前后量到同一个 40dp，已删掉那段无效包裹），把它变成 48dp 的只有人自己写的 48。门 `PlayerControlsLayoutTest.topBarButtonsStayAtFortyDp`（改成 48dp 实测红）。
- **底栏两行**：第一行进度条独占（轨高 4dp、主色实心 + `White@0.3` 底轨、拇指 14dp = 白 2dp 描边 + 主色实心、`thumbTrackGapSize = 0`、不画 stop indicator、轨端离屏边 30dp = 8 + 15 + 7）；第二行「播放键 + 两行时间 + 上一支 + 下一支 + `Spacer(weight(1f))` + 角落组」。播放键是 **28dp 纯图标**（重播 / 暂停 / 播放，`Crossfade(tween(120))`），🚫 不加 `FilledTonalButton` 之类底片。
- **上一支 / 下一支**是 24dp 触点（照参考的 `PREVIOUS` / `NEXT` 槽），常驻不隐藏、只按队列可用性置灰（禁用色 `White@0.4`）；队列口径见下节。
- **角落组（底栏右端）**：`PlayerCornerControls`，40dp 触点，次序 **播放列表 → 方向 → 倍速**（`Icons.Outlined.PlaylistPlay / ScreenRotation / Speed`；用户 2026-11-05「播放列表按键放到右下第一位置」）。两枚常规图标 24dp，**方向那枚 20dp**（`PlayerCornerRotateIconSize`——`ScreenRotation` 字形几乎顶满 24dp 画布，与邻座并排时大一圈，用户同日「旋转图标太大了吧」；门 `PlayerControlsLayoutTest.theRotateGlyphIsSmallerThanItsNeighbours`，判的是未合并树里的图标节点）。方向那枚要「设备换方向」的图形，🚫 别用圆环箭头 `RotateRight`——用户 2026-11-05「横竖屏的图标换一个，这个看着不像」，参考是 MingCute `Rotation`：一横一竖两块圆角矩形 + 一角箭头。三枚都是真功能：旋转按**当前屏幕方向取反**（不写方向偏好）、播放列表打开卡片的那一页、倍速打开播放速度页；🚫 不要画成永远灰着的装饰。门 `PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`（同行 + 次序 + 贴右）、`PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage`。
- **时间两行**：第一行当前位置（点一下切 `-剩余`，片长未知时留在位置）、第二行总长 `White@0.6`（片长未知不画）。读数只用 `PlayerSeekPolicy.positionText/remainingText` + `DisplayFormat.duration`。
- **进度条用 `Slider(value = fractionFor(...))` 形态**而非 `SliderState`：拖动位置是本地 state（`dragPositionMs`），持 `SliderState` 还要反向同步，会与拖动互相覆盖。

## 沉浸、转向与表面

- **系统栏藏起来后 `WindowInsets.systemBars` 的 bottom 恒为 0**，故底栏底部必须叠一层 `systemBars ∪ systemBarsIgnoringVisibility ∪ systemGestures ∪ displayCutout` 的 `only(WindowInsetsSides.Bottom)`（union 取各边最大、不叠高），横向仍只用 `systemBars ∪ displayCutout` 的 `only(Horizontal)`；否则全面屏手势条直接压在第二排按钮上（用户 2026-11-05 报「底部控件没有给出手机全面屏手势的间距」）。🚫 不要用 `navigationBarsPadding()` 顶替（同为零），也不要把 `systemGestures` 用到左右（会把整排内容横向挤进来）。
- 进播放页 `setSystemBarsHidden(true)`、退出 `false`（`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`）。全仓**只有播放页**调它：对比页的「全屏播放」是铺满窗口的 `Dialog`，不隐藏系统栏，不算沉浸。
- 转向按**视频比例**：竖屏视频 `ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT`、否则 `ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE`；**元数据未到手时一律不请求转向**（否则先按横屏请求、再改竖屏 = 用户看到转两次）。
- 读不到比例时按横屏回落（主流视频是横的）。manifest 的 `configChanges` 含 `orientation|screenSize|screenLayout|smallestScreenSize`，故转向不重建 Activity。

## 手势（唯一实现：`PlayerGestureLayer` + 纯函数 `PlayerGesturePolicy`）

- **竖滑**：左半屏亮度、右半屏音量；分区按**手势起点**判（按当前位置判会在滑过中线时中途换功能）；基准为 `min(宽,高) × VERTICAL_FULL_SWEEP`；亮度下限 `MIN_BRIGHTNESS`。
- **双击**：缩放态 → 复位缩放（全站口径）；未缩放时左/中/右 = 快退 / 播放暂停 / 快进。
- **长按变速**：只在**播放态**进入；`holdSpeed` + 静音；收尾必须**另挂 `pointerInput` 等抬手**并 try/finally 兜底，且 `onHoldEnd` 里必须调 `flashLifetime.endGesture()`（漏了 = 倍速徽章永久常挂）。
- **缩放**：状态**唯一持有者**是 `PlayerZoomState`（手势层与画面层共用同一份实例；宿主再留一份会带来一拍的快照窗口，放大后的单指位移会被判成亮度/音量）；限位走 `VideoZoomPolicy.clampScale/clampOffset`，用**手势层自己的 `size`**，不复制宿主的 `paneSize`。
- **多指分流**：观察层走 `PointerEventPass.Initial`；缩放态（`VideoZoomPolicy.isZoomed`）不消费单指，让给 `transformable` 平移。
- **出口唯一**：音量只有 `player.volume = if (holdActive) 0f else volumePercent / 100f`，倍速只有 `setPlaybackSpeed(if (holdActive) holdSpeed else playbackSpeed)`（`playbackSpeed` 就是倍速面板改的那个 state，两处各写一次会互相覆盖）。🚫 不写全局 `isMuted`（用户可见、随会话持久化）。
- 提示复用 `GestureFlashLifetime` + `GestureFlashRecycler` + `LocalGestureFlashClock`，不另造一套计时。

## 画中画与后台播放

- 入口判据 `PlayerPipPolicy.canEnterPip(appDestination == PLAYER, pipSupported)`；只有播放页 `setAutoEnterEnabled(true)`（否则首页按 Home 也会弹一个空 PiP 窗）。
- 比例必须经 `PlayerPipPolicy.aspectRatio` 夹进 `[0.4184, 2.39]`：`setAspectRatio` 对越界值直接抛 `IllegalArgumentException`。
- `setSourceRectHint` 传视频面在窗口里的矩形；矩形空（还没测量出画面）时不设。
- 进 PiP 后收掉控件与手势，判据 `PlayerPipPolicy.showsControls(inPictureInPicture)`。

## 进度回写

- 退出与**30 秒周期**共用 `saveCurrentPlayerProgress()`（`PROGRESS_SAVE_INTERVAL_MS`）；周期任务在换片、退出、`onDestroy` 三处都要停。
- R19 起播放器在服务里继续跑，故 `onStop` 与周期两处都必须写，任一缺失都表现为「后台回来位置落后」。

## 权限与导航

- 后台播放通知权限 `POST_NOTIFICATIONS`（13+ 才是运行时权限）：**不在起播时申请**；入口是设置页「播放」组的「后台播放通知」一行（`NotificationPermission` + `PlayerWiringTest`/`NotificationPermissionTest`）。判据 `NotificationPermission.isGranted(sdkInt, runtimeGranted)`：API 32 及以下**恒真**。
- `AppDestination.PLAYER` 是独立目的地：`performBack` 的 `when` 里必须在 `else -> finish()` **之前**加 PLAYER 分支，否则按返回直接退出 App；instance state 恢复要排除 PLAYER（`?.takeIf { it != AppDestination.PLAYER }`，恢复出来是空转黑页）。
- 退出顺序固定：取位置 → 落目的地 → 恢复系统栏 → 记最近播放 → **等一帧** → `stop()` + `release()`。等帧只能 `mainHandler.post`（在 `lifecycleScope` 里用 `withFrameNanos` 必抛 `IllegalStateException`），判据 `PlayerWiringTest`。

## 滤镜（单视频播放页）

- **效果链只能挂在服务里**：播放页拿到的是 `MediaController`（`Player` 接口），而 `setVideoEffects` 是 **`ExoPlayer` 独有**的 API —— 界面侧没有可调用的对象。故界面只负责发参数，由 `PlaybackService` 把 `VideoFilterEffects.build(settings)` 挂到真播放器上。
- **参数通路走自定义 `SessionCommand`**（动作名 `com.guanlan.compare.action.SET_VIDEO_FILTER`，**必须带包名**：裸名会与其它应用撞名，而撞名时系统只静默不投递）。选它而不是像 `decoderMode` 那样用静态字段，是因为滤镜要**播放中即时生效** —— 静态字段没有「变了」这个事件。自定义命令必须经 `onConnect` 的 `setAvailableSessionCommands` 声明（在 `DEFAULT_SESSION_COMMANDS` **之上**追加，整份替换会把默认会话命令砍掉）。
- **`Brightness` / `Contrast` / `HslAdjustment.adjustSaturation` 收的都是增量，0 = 不变**（`isNoOp` 判据是「矩阵 == 单位阵」或 `x == 0`）。把倍率直传给 `Contrast` 会「对比拉到爆」且一路静默；直传给 `Brightness` 则在 >1 时 **`IllegalArgumentException: brightness value outside of range from -1f to 1f`**（用户一拖亮度滑杆就崩）。换算集中在 `VideoFilterEffects` 一处，全部传 `倍率 - 1`。门：`VideoFilterTest`（行为 + 源码判据）。
- **非 SDR（HDR/DV）绝不能挂效果链**（真机实测：DV 接进 GL 合成后**颜色不对、甚至播不了**）。判定只有一处：`filterEffectsAllowed(settings, dynamicRange, videoFormat)` —— ①恒等不挂；②`dynamicRange` 非 SDR 不挂（`null`/`UNKNOWN` = 没读出来，放行，由第③层兜）；③服务侧按**当前**视频轨的 `ColorInfo.isTransferHdr` 复判（宿主那份范围可能没读到）。UI 置灰与命令行判定共用 `VideoDynamicRange?.allowsFilterEffects()`，**不许各写一份**。
- **空表也会碰渲染路径**：`ExoPlayerImpl.setVideoEffects` 没有空表短路（直接 `sendRendererMessage`），`MediaCodecVideoRenderer.setVideoEffects` 也没有 `isEmpty` 早退 —— 所以服务侧「**没挂过就一个 API 都别调**」（`if (!allowed && !filterAttached) return`），「摘掉效果」只在确实挂过时才发空表。宿主发命令时必须把 `dynamicRange` 一起带过去（发命令时还没 `prepare`，服务侧拿不到 `videoFormat`）。
- **恒等必须回空表**（`if (safe.isIdentity) return emptyList()`）：挂一条 no-op 的效果同样会让播放器走 GL 合成路径（多一层帧拷贝），与玻璃 DEFAULT 档「不许挂录制层」同一条纪律。参数一律先 `clamped()`；存档是一个 `亮度|对比|饱和|色相` 的串（键 `video_filter`），坏数据回落默认、越界**夹回边界**。
- **锐化与 Gamma 不做**：`media3-effect` 没有这两个现成效果（逐类清点过 AAR），要用 `ColorLut` 自造查找表或 `ConvolutionFunction1D` 自卷核 —— 属真做事，不放进「最小验证」。面板里明说了这一点。
- **真机未验**：Effect 需要 GL 上下文，非 SDR（`SurfaceView`）与 Dolby Vision 路径能否挂上尚未在设备上确认。

## 播放页浮动卡片（`PlayerPanel`：菜单 / 播放列表 / 播放速度）

- **形态是屏内浮动卡片**（参考实现 `MenuOverlayView` → `FloatingPlayerPanel`），🚫 不是 `ModalBottomSheet`：竖屏贴底居中占 **45% 高**、横屏贴右占 **45% 宽**（最多 400dp），外边距 12dp、圆角 28dp、投影 16dp；底色 `surface@0.96` + 1dp `onSurface@0.1` 描边（参考实现用自家 panel token，我们走 `MaterialTheme`）。点卡片外任意处、返回键、或再点一次「更多」之外的入口都走 `onDismiss`。
- **显隐由 `visible` 驱动，不用 `if` 摘子树**：进 `fadeIn + scaleIn(0.96)`、出 `fadeOut + scaleOut(0.96)` —— `if (visible)` 只有进场没有退场，卡片会「啪」地消失。
- **卡片是有路由的一页容器**：`PlayerPanelRoute { Menu, Playlist, PlaybackSpeed }`，`route == null` 即关闭；关闭时内容停在**最后那一页**播完退场（照参考实现的 `lastVisibleRoute`，否则关卡片会先闪回菜单）。子页标题栏左侧是返回键（`Icons.AutoMirrored.Outlined.ArrowBack`，「关闭卡片」，与播放页顶栏同一枚 MD3 无圈箭头），**动作是关卡片回画面**——参考实现回根菜单，但用户 2026-11-06 明确「播放列表返回按钮怎么是回到更多页面」，所以子页一次退回视频；根菜单没有返回键。标题左对齐、右端挂计量（`titleMedium`），播放列表页的计量是「第几支 / 共几支」。
- **开卡片先收控件、关卡片放回**（参考实现 `hideControls()` → 关闭时 `showControls()`）：不收的话顶栏压在卡片上方抢同一块画面；关掉不放回则用户会觉得页面卡住。
- **条目的排列形状照参考实现**：`LazyVerticalGrid(GridCells.Adaptive(92.dp))`（磁贴最小宽 92dp），每项是 **84dp 高的磁贴**（图标在上、标签在下、居中）—— 参考实现的 `MenuRootContent` 就是这个形状，**不要退回「图标左 + 文案 + 右箭头」的列表行**（那是 `MenuTileButton` 之外的另一种观感，同屏两套语义要用户学两次）。门 `PlayerWiringTest.theMoreMenuFollowsTheReferenceTileGridLayout`。
- **「更多」键在顶栏最右端**（`Icons.Outlined.Menu`，参考实现 `ControlsTopModernView` 的 `btn_menu`）。它有多条路由，我们目前是**视频信息 + 滤镜**两条 —— **加条目只动这个菜单，不再动顶栏**：参考实现的 `MENU` 槽就是收这类「不常用但要有」的开关，顶栏只留返回与菜单两枚。
- **滤镜从顶栏迁进菜单**（参考实现把 `VIDEO_FILTERS` 归 `MENU` 槽）：磁贴点击 → `panelRoute = null` + `filterSheetOpen = true`，与「视频信息」同一条两级切换纪律。门 `PlayerMoreMenuTest.moreMenuOpensTheFilterSheetFromItsTile`。
- **两级弹层不许叠**：点「视频信息」必须先 `panelRoute = null` 再 `videoInfoOpen = true`（滤镜同理）。
- **播放列表页 = 播放器自己的队列**（`PlayerPlaylist(items, onSelect, onRemove, onMove)`，数据是 `playerQueue` 对播放器队列的镜像，由 `syncPlayerQueue` 从 `onTimelineChanged`/`onMediaItemTransition` 抄回）。形状按用户 2026-11-07 定稿的「乙」方案：**行高 56dp 量级**（内边距 h8/v8、行距 2dp —— 一屏 5 行，比旧版 86dp 行少滚 13 屏）、**行首 64dp 宽 16:10 缩略图**（`loadVideoThumbnail` 取图，取不到画 `Icons.Outlined.Movie` 20dp 占位）、片名 `bodyMedium` **单行**（当前项 `SemiBold`）、**第二行读数 `labelSmall` = `体积 · 已看 x%`**（`playlistMetaText`：体积走 `DisplayFormat.size`，比例走 `thumbnailProgressFraction`；当前项比例用播放器的实时 `currentPositionMs` 覆盖）、缩略图**贴底 2dp 进度条**、**右下角**时长角标（`bottom 5dp` 让开进度条）、行尾 ✕。行为：点行 `seekToDefaultPosition(i)` 换片、✕ `removeMediaItem(i)` 出队（**无撤销**）、长按拖动 `moveMediaItem(from, to)` 重排、**打开时**滚到当前项。
  - 滚动定位只能 `LaunchedEffect(Unit)`（每次打开跑一遍）：拿 `items.size` 当 key 的话，删一行效果就重启、列表被拉回正在播的那一行（用户 2026-11-06 报障）。门 `PlayerScreenTest.removingARowKeepsTheScrollPosition`（装置里正在播的必须是**非首行**，否则 `if (current > 0)` 不滚、门假绿）。
  - 行按 **uri 做 key**（`items(rows, key = { it.value.uri.toString() })`）+ 每行 `Modifier.animateItem()`：删行时整列滑过去、被删行淡出收拢；没有 key 时行状态（缩略图、拖动态）会留在原槽位上。
  - **第二行两段都可缺**：体积 0 就不写、时长读不到就不写「未看」（那会把「没索引到时长」谎报成「没看过」），两段都缺整行不画——🚫 不许留一个孤零零的「·」。
  - **当前项标记是「左缘 4dp 主色竖条 + 行底 `surfaceContainerHighest` + 片名 SemiBold」三样**，🚫 不再在缩略图里画播放圈：64×40 的缩略图上角标与圆圈实测重叠 16×7px（角标挪到底边后两者仍然抢同一条下沿）。
  - ✕ **仅当队列 >1 项**才画（删空队列 = 播放器无媒体项）；🚫 不许写成只有文字的列表（用户 2026-11-05「播放列表怎么没有视频的缩略图」）。
  - **长列表的三样装置**（一屏只有五行，缺一样就没有位置感）：标题栏右端计量写 **`N / M`（第几支 / 共几支）**、标题栏两枚 40dp 动作键 —— 放大镜（**搜索默认折叠**，展开才出 `OutlinedTextField`，过滤只改「看哪几行」、动作仍拿**原始下标**）与**靶心** `Icons.Outlined.MyLocation`（滚回当前项）、列表右侧 **4dp 常驻滚动条**（不足一屏不画，拇指最小 24dp）。
  - **卡片后面压 `Scrim.Modal`（0.32）遮罩**：卡片浮在亮色列表页/画面上，没有遮罩边界读不出来（这个档位是全应用模态遮罩的唯一真源，🚫 不要在播放页另写一个 alpha）。
  - **文件体积必须跟着队列走一圈**：`MediaMetadata` 没有体积字段，只能走 `extras` —— `playerMediaItem` 写 `putLong(PlayerMediaItemSizeExtra, sizeBytes)`，`syncPlayerQueue` 与 `onMediaItemTransition` 都要读回。漏一处，换片后第二行的「4.7 GB」就静默消失（队列是真身、`playerQueue` 只是镜像）。`RecentVideo.sizeBytes` 是追加的第 6 位（老记录读 0 → 那几行不写体积，下次播放补上）。门 `PlayerWiringTest.theFileSizeTravelsThroughTheQueue`。
  - 重排落点走纯函数 `playlistDropIndex(from, dragY, itemHeights)`：判据是**中心距离最近**（「纵向范围相交」分不出「同一行」与「已越过」），没量到高度的行用平均值兜底。门 `PlayerPlaylistOrderTest`（6 例：下移/上移/抖动不动/越界/未量行兜底/空列表）。
  - 🚫 **缩略图状态必须按 uri 重建**：`remember(key) { mutableStateOf(LibraryThumbnailCache.get(key)) }` + `LaunchedEffect(key)`，不要用 `produceState(initialValue, key)` —— 后者只让 producer 重跑，`remember` 出来的状态对象不跟 key 换，`if (value == null)` 永远读到上一支的图，删掉一行后下面每行都顶着前一行的缩略图（用户 2026-11-06 报的那一态）。
  - 门 `PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage`（含「每行一枚缩略图」计数，找未合并树）、`PlayerScreenTest.theRemoveButtonIsHiddenWhenOnlyOneItemIsQueued`、`PlayerWiringTest.thePlaylistIsThePlayersRealQueue`、`PlayerWiringTest.thePanelBackButtonIsMd3AndThumbnailsAreKeyedByUri`（后半条钉的就是上面这个写法，出图与 Robolectric 都看不出「图是哪一支的」）。
- **播放速度页**：步进键（±0.01）+ 大号数值、滑杆 0.2~4.0、十枚预设 `FilterChip`（0.2/0.5/0.75/1/1.5/2/2.5/3/3.5/4），选中判据按「百分之一为单位的整数」比，别比格式化字符串。参考实现还有「跳过静音」开关，🚫 不搬：`skipSilenceEnabled` 不在 `androidx.media3.common.Player` 接口上（只有 `ExoPlayer` 有），本页拿的是跨进程 `MediaController`。门 `PlayerScreenTest.speedPageChangesThePlaybackSpeedAndGoesBack`。

## 上一支 / 下一支（队列）

- **入队来源 = 用户点开那一刻眼前那份列表**（「所见即队列」，用户 2026-11-06 拍板方案 B）：库/收藏的回调把**同批可见视频**一起交出来（`onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit`），最近播放交 `recentPlayerRequests`；宿主按 `PlayerQueueOrigin(key, items)` 收。key 取 `library:<folderPath>` / `favorites` / `recent`。
- 🚫 不要退回「队列 = 最近播放」：那是看过的顺序，与眼前这批视频无关 —— 从文件夹点开第二支，「上一支」仍灰着、「下一支」却是上个礼拜看的另一支片子（用户 2026-11-06 报的「排序不合理」）。
- **进入播放页那一刻落成队列**（只在 `appDestination != PLAYER` 时算），随后**整段**交给播放器：`controller.setMediaItems(queue.map { playerMediaItem(...) }, startIndex, 0L)`。此后队列的真相在播放器里，`playerQueue` 只是它的镜像（`syncPlayerQueue`）。
- **同一来源再次进入时沿用缓存**（`playerQueueReusable(playerQueueOriginKey, incoming, playerQueue, request)`：来源键相同且这一支仍在缓存队列里）：否则删掉的行、拖过的顺序一退出播放页就复原。队列仍**不写盘**，进程结束即清空。
- **换片 / 删除 / 重排 / 上一支 / 下一支全部落在播放器队列上**：`seekToDefaultPosition(i)`、`removeMediaItem(i)`、`moveMediaItem(from, to)`、`seekToPreviousMediaItem()`、`seekToNextMediaItem()`。🚫 不要退回「重新 `openSingleVideo` 拆播放器再连一次」——那会黑一帧，且删除/重排对播放器毫无影响。门 `PlayerWiringTest.thePlaylistIsThePlayersRealQueue`。
- **换片要跟着换 `playerRequest`**：`onMediaItemTransition` 里更新它（进度回写按当前项、`mediaId = uri`），并重读元数据 → `applyOrientation` / `syncPipAutoEnter` / 重发滤镜命令。🚫 不更新就会把进度写回上一支。
- **队列不写盘**（用户 2026-11-05「1不写盘」）：`closeSingleVideo` 与 `teardownPlayerInstance` 都 `clearMediaItems()`，退出即清空。🚫 不要为了「下次打开还在」偷偷落盘。
- **当前这一支不在来源列表里 → 插到队首**（`playerQueueOf`）：例如刚加进文件夹就点了它，「下一支」仍可翻；队首的「上一支」灰着。
- 🚫 不要在 `openSingleVideo` 里读盘（`loadAll()` 会卡住进入那一帧）：队列只认界面已经算好的那份列表。门 `PlayerQueueTest`（纯函数：三种入队 + 三种复用判定）、`PlayerWiringTest.thePlaylistQueueIsTheListTheUserWasLookingAt`（三个渲染分支各交自己那份、宿主按来源构造）、`PlayerScreenTest.skipButtonsFollowTheQueueAndCallBack`（禁用态 + 真回调）。
- **轨道来源是 live 播放器**：`videoTrackInfoFromPlayerTracks(player?.currentTracks)`。自适应换档后只有「正在播的那组」是对的，挑选规则 = 优先 `isSelected` 的组、没有选中项时退回第一组。🚫 不要图省事再读一遍文件：那会显示与当前播放流不一致的轨道。
- **兜底顺序**：live 轨道取不到时退回开播前读到的 `metadata`（`videoTrackInfoFromMetadata`）—— 手上已有分辨率/帧率却画「读不到轨道信息」是骗用户。两者都没有才画失败态，且**文案与列表侧不同**（「播放器还没有给出轨道信息」，而不是「文件可能已删除或容器不受支持」）。
- 面板渲染与列表侧**同一实现**：`ui/videoinfo/VideoInfoSheet.kt` 的 `InfoBody`（列表侧入口是选择态顶栏 ⓘ，见 `docs/rules-ui.md`「视频信息面板」）。门：`VideoTrackInfoMappingTest`（纯函数 9 例）、`PlayerMoreMenuTest`（行为 2 例，含元数据兜底那一态）、`PlayerWiringTest.videoInfoTakesTracksFromTheLivePlayerAndFallsBackToMetadata`（接线）。
