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

## 沉浸、转向与表面

- 进播放页 `setSystemBarsHidden(true)`、退出 `false`（`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`）。全仓**只有播放页**调它：对比页的「全屏播放」是铺满窗口的 `Dialog`，不隐藏系统栏，不算沉浸。
- 转向按**视频比例**：竖屏视频 `ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT`、否则 `ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE`；**元数据未到手时一律不请求转向**（否则先按横屏请求、再改竖屏 = 用户看到转两次）。
- 读不到比例时按横屏回落（主流视频是横的）。manifest 的 `configChanges` 含 `orientation|screenSize|screenLayout|smallestScreenSize`，故转向不重建 Activity。

## 手势（唯一实现：`PlayerGestureLayer` + 纯函数 `PlayerGesturePolicy`）

- **竖滑**：左半屏亮度、右半屏音量；分区按**手势起点**判（按当前位置判会在滑过中线时中途换功能）；基准为 `min(宽,高) × VERTICAL_FULL_SWEEP`；亮度下限 `MIN_BRIGHTNESS`。
- **双击**：缩放态 → 复位缩放（全站口径）；未缩放时左/中/右 = 快退 / 播放暂停 / 快进。
- **长按变速**：只在**播放态**进入；`holdSpeed` + 静音；收尾必须**另挂 `pointerInput` 等抬手**并 try/finally 兜底，且 `onHoldEnd` 里必须调 `flashLifetime.endGesture()`（漏了 = 倍速徽章永久常挂）。
- **缩放**：状态**唯一持有者**是 `PlayerZoomState`（手势层与画面层共用同一份实例；宿主再留一份会带来一拍的快照窗口，放大后的单指位移会被判成亮度/音量）；限位走 `VideoZoomPolicy.clampScale/clampOffset`，用**手势层自己的 `size`**，不复制宿主的 `paneSize`。
- **多指分流**：观察层走 `PointerEventPass.Initial`；缩放态（`VideoZoomPolicy.isZoomed`）不消费单指，让给 `transformable` 平移。
- **出口唯一**：音量只有 `player.volume = if (holdActive) 0f else volumePercent / 100f`，倍速只有 `setPlaybackSpeed(if (holdActive) holdSpeed else 1f)`。🚫 不写全局 `isMuted`（用户可见、随会话持久化）。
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

## 「更多」菜单（视频信息的入口）

- **条目的排列形状照参考实现**：`LazyVerticalGrid(GridCells.Adaptive(92.dp))`（磁贴最小宽 92dp），每项是 **84dp 高的磁贴**（图标在上、标签在下、居中）—— 参考实现的 `MenuRootContent` 就是这个形状，**不要退回「图标左 + 文案 + 右箭头」的列表行**（那是 `MenuTileButton` 之外的另一种观感，同屏两套语义要用户学两次）。门 `PlayerWiringTest.theMoreMenuFollowsTheReferenceTileGridLayout`。
- **结构对齐参考实现 only_player**：顶栏**最右端**一枚「更多」（`Icons.Default.MoreVert`）打开 `PlayerMoreSheet`。参考实现的同名菜单（`ControlsTopModernView` 的 `btn_menu`，`contentDescription = 菜单`）有 20 多条路由（静音/字幕/音轨/解码器/倍速/画面比例/视频信息/视频滤镜…），我们目前只有「视频信息」一条 —— **加条目只动这个面板，不再动顶栏**：320dp × 200% 字阶下顶栏已有 5 枚元素，片名只剩「一部名…」（出图 `player-more-sheet-320-font200.png` 实测），再加就要挤掉片名。
- **两级弹层不许叠**：点「视频信息」必须先 `moreSheetOpen = false` 再 `videoInfoOpen = true`。两个 `ModalBottomSheet` 同时在场会互相抢返回键。
- **轨道来源是 live 播放器**：`videoTrackInfoFromPlayerTracks(player?.currentTracks)`。自适应换档后只有「正在播的那组」是对的，挑选规则 = 优先 `isSelected` 的组、没有选中项时退回第一组。🚫 不要图省事再读一遍文件：那会显示与当前播放流不一致的轨道。
- **兜底顺序**：live 轨道取不到时退回开播前读到的 `metadata`（`videoTrackInfoFromMetadata`）—— 手上已有分辨率/帧率却画「读不到轨道信息」是骗用户。两者都没有才画失败态，且**文案与列表侧不同**（「播放器还没有给出轨道信息」，而不是「文件可能已删除或容器不受支持」）。
- 面板渲染与列表侧**同一实现**：`ui/videoinfo/VideoInfoSheet.kt` 的 `InfoBody`（列表侧入口是选择态顶栏 ⓘ，见 `docs/rules-ui.md`「视频信息面板」）。门：`VideoTrackInfoMappingTest`（纯函数 9 例）、`PlayerMoreMenuTest`（行为 2 例，含元数据兜底那一态）、`PlayerWiringTest.videoInfoTakesTracksFromTheLivePlayerAndFallsBackToMetadata`（接线）。
