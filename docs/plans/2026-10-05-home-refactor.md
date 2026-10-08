# 首页重构·视频库与播放页（2026-10-05）

> 已批准方案「观澜首页重构方案（审计修订版）」的实施记录。**待定项**（不入必做）：网络串流 / SMB / WebDAV / 外挂字幕音轨。
> 路径约定：源码路径省略 `app/src/main/java/com/guanlan/compare/` 前缀；门类名一律在 `app/src/test` 或 `app/src/testDebug` 下真实存在。

## 一、需求 → 落点

| 需求 | 落点 | 门 |
|---|---|---|
| 首页直接显示全部视频（列表默认） | `feature/home/VideoLibraryTab.kt` 的 `VideoGridOrList`（LIST 走 `LazyColumn`；GRID 走 `GridCells.Adaptive(150.dp)`） | `HomeShellTest` |
| 可切文件夹模式（**三档**：平铺 / 文件夹 / 树形目录） | `LibraryContentMode.FLAT/FOLDER/FOLDER_TREE`；文件夹档走 `FolderOverview`/`FolderBreadcrumb`（+ 进出动效与预测返回），树形档走纯函数 `LibraryFolderTree.build` + `FolderTreeList`；布局拆两套键（`library_view_mode` / `library_folder_view_mode`） | `HomeShellTest.folderOverviewMatchesByFolderName` |
| 排序（**字段 × 方向**：标题/时长/位置/大小/日期各双向） | `media/library/VideoLibraryQuery.sort` + `VideoSortField`；键 `library_sort_field` × `library_sort_ascending`（旧键 `library_sort` 已废）；比较器**手工构造**（`compareBy(comparator, selector)` 与 `thenComparator` 在该位置推断失败） | `VideoLibraryQueryTest` |
| 显示隐藏目录视频（**两个独立开关，默认均关**） | `VideoLibraryQuery.query(context, ignoreNoMedia, indexHidden)`：可见走 `MediaStore.Video`，隐藏走 `MediaStore.Files` + `media_type=0 AND mime_type LIKE 'video/'`；键 `library_index_hidden`（`.` 开头）与 `library_ignore_nomedia`（默认关 = **不忽略**）—— 2026-10-07 由单个 `library_include_hidden` 拆开 | `VideoLibraryQueryTest`、`SettingsPersistenceWiringTest.hiddenFolderIndexingSwitchesBothDefaultToOff`、`LibraryUiPreferencesTest.theTwoHiddenFolderSwitchesAreIndependentAxes` |
| 搜索 | `VideoLibraryQuery.search`；文件夹模式下兼配文件夹名（`matchFolderName = contentMode==FOLDER && openedFolderPath==null`） | `HomeShellWiringTest`、`HomeRenderTest` |
| 旧首页 → 底栏「**历史播放**」 | `feature/home/HomeScreen.kt` 外壳 + `HomeTab.VIDEOS/RECENT`；页内**段切换器**切「播放记录 / 对比会话」（**普通 M3 表面，不共用底栏玻璃** —— 它在内容区录制层子树内部，采样同一个 backdrop 会自采样，真机 AGSL 崩；2026-10-08 真机回归后撤除），两个列表都用 `HistoryVideoList`（行样式照参考图七：「相对时间 · 体积 · 分辨率」+ 行尾 ⋮；**上一支播放的那条片名用主题强调色** —— 注意该强调色标在**视频页**（库列表）那一条上，不在历史页，由纯函数 `lastPlayedUri` 取 `lastPlayedAtMillis` 最大者）。注：早先那版横滚 `RecentVideoStrip` **已删** | `HomeShellTest`、`RecentVideoStoreTest` |
| 底栏**四项**（视频/历史播放/收藏/设置）默认 MD3 / 可切胶囊两档玻璃 | `ui/glass/GlassBar.kt` 的 `BottomBarStyle`（MD3/毛玻璃/液态玻璃）+ `GlassCapsuleBar`；键 `bottom_bar_style` 按**枚举名**存；前四项里**设置是动作不是 tab**（`selected` 恒 false、不进 `HomeTab`），底栏文案读 `HomeTab.bottomBarLabel`（**≤2 字**，320dp×200% 下更长会被截断） | `BottomBarGlassModeTest`（10 例）、`SettingsPersistenceWiringTest` |
| 长按选择建对比 + 悬浮 docker 栏 | `feature/home/SelectionDock.kt`（玻璃档与底栏同档位；可逐个移除；≥2 出「开始」）；上限复用 `VideoSelection.limitForComparison` | `HomeShellTest`、`HomeShellWiringTest` |
| 打开视频全屏 / 按比例自适应 | `feature/player/PlayerScreen.kt` + `MainActivity.openSingleVideo`：**先读元数据 → 再定方向 → 再接播放器与表面**（元数据同时决定转向与表面类型） | `PlayerWiringTest.metadataIsResolvedBeforeThePlayerAndSurfaceAreCreated` |
| 手势（竖滑左亮度右音量、双击分区、长按倍速、双指缩放） | `feature/player/PlayerGestureLayer.kt` + `PlayerGesturePolicy.kt`（纯逻辑）；灵敏度与工作区同源（`VERTICAL_FULL_SWEEP = 0.8f`） | `PlayerGesturePolicyTest`（10）、`PlayerGestureE2ETest`（10，每分支配对照组） |
| 进度条 seek 预览缩略图 | `feature/player/PlayerSeekPolicy.kt`（`PlayerSeekDragSession` 区分点击/拖动）+ 复用工作区那条预览链路（同一 CONFLATED channel、同一 worker、同一份 `SeekPreviewCache`） | `PlayerSeekPolicyTest`（10）、`PlayerWiringTest` |
| 画中画 | `feature/player/PlayerPipPolicy.kt`（**比例必须夹到 [0.4184, 2.39]**，否则 `setAspectRatio` 抛异常）+ `MainActivity.enterPlayerPip/syncPipAutoEnter`；manifest `supportsPictureInPicture` + `configChanges` 含 `smallestScreenSize` | `PlayerPipPolicyTest`（6）、`PlayerScreenTest`、`PlayerWiringTest` |
| 后台播放 | `feature/player/PlaybackService.kt`（`MediaSessionService` 持有播放器）+ 界面侧 `MediaController`；服务用共用的 `buildExoPlayer`（根包，全项目唯一播放器工厂） | `PlayerWiringTest.backgroundPlaybackIsHostedByTheServiceAndSharesThePlayerFactory` |

## 二、数据层与权限（含 AOSP 依据）

- **隐藏目录的视频不在 `MediaStore.Video` 视图里**：AOSP `ModernMediaScanner.resolveMediaTypeFromFilePath` 对隐藏目录/隐藏文件名的项写 `media_type = MEDIA_TYPE_NONE`，而 `DatabaseHelper` 的 `video` 视图条件是 `media_type=3`。故只能查 `MediaStore.Files`。`.nomedia` 目录被 `SKIP_SUBTREE` 整棵跳过，**任何 API 都取不到** —— 设置项文案不得承诺。
- **公开 API 面**：`MediaStore` 无 `QUERY_ARG_MATCH_HIDDEN`、`MediaColumns` 无 `IS_HIDDEN`（本地 android-37 的 `javap` 实测）。
- **权限分档**：33+ `READ_MEDIA_VIDEO`；29~32 `READ_EXTERNAL_STORAGE` + `maxSdkVersion="32"`（不带上限时 33+ 上这条会被按废弃宽权限直接拒绝）。

## 三、判据收口（阶段 9 审计）

`AppDestination` 三判据分工，**不得互换**：

| 问什么 | 判据 | 不改的理由 |
|---|---|---|
| 是不是覆盖页（在首页之上） | `isOverlayPage` | `!= PROJECTS` 这个写法在新增目的地时会静默把它算进来（阶段 6 的 PLAYER 就是那个多出来的） |
| 是不是比较工作台 | `isCompareWorkbench`（COMPARE\|INSPECT） | 两者共用同一批播放器与同一个会话；原先 `onStop` 写 `== COMPARE`，**在检查页退到后台不存盘**（本阶段修掉的真缺陷） |
| 是不是某一页 | 照旧点名枚举 | 检查页的表面回收、播放页的 PiP/返回分支只对那一页成立，收口会把语义弄糊 |

门 `NavigationConvergenceTest` 同时锁「该用哪个判据」与「哪一类判定不该收口」。

## 四、验证纪律（本任务积累）

- **源码门一律先剥注释**（含 XML 注释）：`!= AppDestination.PROJECTS`、`smallestScreenSize`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 都被自己的说明注释满足过。
- **判据范围必须落在被判函数体内**：整文件判会被同名代码满足（工作区的 `previewSourceSeek` 与播放页的 `previewPlayerSeek` 写法相同）。
- **辅助函数要不认识的写法必须响亮失败**：认不出扩展函数写法 `fun MainActivity.xxx(`、把表达式体函数读到下一个函数的花括号，两种情况都造成过假绿。
- **反向验证逐条独立**：同一测试里前面的断言失败会遮住后面的，需逐个还原再跑。
- 读数只认 `app/build/test-results/testDebugUnitTest/TEST-*.xml` 的 `tests=/failures=/errors=`；`BUILD SUCCESSFUL` 可能是 UP-TO-DATE 复用旧结果。

## 五、真机确认清单（逐条：操作 → 期望 → 失败长什么样）

Robolectric 与离线出图覆盖不到的部分。**每条都要能区分「坏」与「没做到」**，故写明失败形态。

> **状态（2026-10-07 一轮真机反馈后重排）**
> - **已通过**：第 **1–29、34** 条 —— 用户口径「没提的就是通过了」。
> - **待复测**：第 **30–33、35–38** 条（都是用户报过问题、随后被我改过的）。
> - **无法测试**：第 **36** 条（需要一支带内嵌封面的 mp4，已定为后续目标）。
> - **本轮新增**：第 **39–41** 条（动画补齐 / 底栏 4 项 / 收藏页下钻）。
> 已通过的那些**不再重列**，保留在下文只作操作说明的历史记录；新报的问题往 39 之后追加，本清单不再无限膨胀。

**A 权限与视频库**

1. 首次进「视频」tab → 弹系统媒体权限 → 允许后列出全部视频。拒绝后页内「去授权」能再次申请。
2b. **「所有文件访问」授权回路**：库顶栏 ⋮ → 打开「隐藏文件/目录」→ 未授权时列表上方出现提示条 + **「去授权」** → 点它跳到系统设置的「所有文件访问」页 → 打开开关 → **返回 App 必须自动重扫**（读数行由「需要权限」变成「查到 N 个」）。不重扫就是缺陷 —— 授权走系统设置、没有 `onActivityResult`，`onResume` 是唯一的重查时机。拿到权限后 `.nomedia` 目录里的视频**也会出现**（这一档是用户自己的取舍，与参考实现一致）。
2. 库顶栏 ⋮ → 打开「隐藏文件/目录」→ 列表上方必须出现一行读数：**「查到 N 个隐藏视频」** 或 **「系统媒体库没有返回隐藏目录中的视频」**。判定：出现「查到 N≥1」= 这条链路通了；出现「没有返回」= 本机系统媒体库确实不含隐藏目录（`.nomedia` 目录系统压根不扫描），**此时开关不生效是设计如此，不是缺陷**，但读数行必须出现 —— 读数行不出现才是缺陷（那说明开关没接线）。**默认关必须成立**：首次进入不得显示隐藏目录里的片子，也不得有读数行。
3. 列表/网格切换、文件夹模式进入与面包屑返回、排序（**字段 × 方向**，见第 31 条）：每项切换后**杀进程重进仍生效**。

**B 底栏与选择栏（玻璃判据只能真机看）**

4. 设置 → 外观 → 底栏观感切「毛玻璃 / 液态玻璃」：两档必须**一眼可辨**（液态档应透出下层并被折射；毛玻璃更实、更模糊）。两档看着一样就是已知的真机报障类型。
5. 长按列表视频进选择态：悬浮栏出现且与底栏**同一档位**；逐个 ✕ 可移除；选满 2 个出现「开始」。
6. 胶囊档下内容区底部不被浮层遮住（列表最后一项能滚到浮层之上）。

**C 列表与搜索**

7. 行样式符合参考图：缩略图 + 右上角时长角标 + 标题 + 「体积 · 日期」；无缩略图时占位图标不与时长角标重叠（320dp + 200% 字阶是已知最坏组合）。
8. 搜索命中文件名子串；文件夹模式下文件夹名也命中；退出搜索回到原列表位置；**搜索框开着时按系统返回 = 清词关框**。
8b. 文件夹模式下点进一个文件夹 → **按系统返回应回到文件夹总览**（面包屑消失、文件夹行回来），**不得回桌面**（真机报障）；总览态返回则由宿主管（同首页返回）。

**D 播放页**

9. 点一支视频 → 全屏播放；横屏视频进横屏、竖屏视频进竖屏。**不得转两次**（先横再竖即缺陷）。
10. 竖滑（左亮度 / 右音量）：读数胶囊跟随，抬手后约 1.5 秒收起。
11. 双击左/中/右 = 快退/播放暂停/快进，提示为一次性（约 700ms）；**放大状态下双击 = 复位缩放**而非跳转。
12. 长按画面：出现「倍速播放中 2x」且**静音**；抬手恢复原速与原音量（残留即缺陷）。
13. 双指缩放/平移（两轮真机报障：「缩放时灵时不灵/放大后拖不动」「只有首次有效，松手后像断触」）：**先用一根手指在画面上拖一下（会走一次亮度/音量读数），再落第二根手指捏合** —— 这一串必须照常放大；**捏合时画面顶部必须出现「缩放 N.Nx」读数**（没有读数 = 手势事件压根没到这一层，请把这句回报，它是为定位这条专门加的现场证据）；松手后再捏一次必须继续变（第二次无效即缺陷）；放大后**单指拖动平移**画面、不得被拖出框外（露底色即缺陷）；捏合过程中**不得**同时跑亮度/音量读数；双击复位。
14. 进度条：**点击直接跳转且不弹预览图**；拖动超过约 1 秒才弹预览缩略图、跟随拇指、**抬手才真正跳转**。预览图不出现 = 提取链问题；弹窗整体偏移 = 父容器原点没减。
15. 返回（含手势返回）回到首页。**不得直接退出 App** —— 这是新增目的地最典型的漏分支症状。

**E 画中画与后台播放**

16. 播放页**上滑回桌面**（全面屏手势；有 Home 键的等价）：API 31+ 应直接进 PiP（<31 也应进）；PiP 窗口按视频比例、**无控件、无手势**；点系统展开按钮回全屏后**控件与手势必须恢复**、播放位置连续（回片头即缺陷）。
17. 播放页切到别的 App / 息屏：**声音继续**；通知出现且标题是片名（**不是一串 URI**）；通知的播放/暂停有效。
18. 其他 App 出声或来电时自动让路（音频焦点）。
19. 从播放页返回首页：播放停止、通知消失（服务应自行退出）。**不得留常挂通知**。
20. 播放页**暂停态**上滑回桌面 / 切走：PiP 与后台播放各自的表现要符合预期（暂停态不该只留一个黑窗口）；回到 App 后画面与控件正常、位置连续。
21. 首页（不在播放页）上滑回桌面：**不得**弹出 PiP 窗口（此条恒真，仅作回归确认——首页没有播放器实例）。

**F 2026-10-07 本轮新增（原「更早的」条目已随实现收口，以下为后加项）**

22. **冷启动不再闪空态**：杀进程重进「视频」tab → 列表**直接出现**（有缓存时）。首次安装（无缓存）才允许出现骨架屏；骨架期间**不得**出现「还没有找到视频」。
23. **文件夹返回保位**：文件夹模式进一个文件较多的文件夹 → 滚到中间 → 返回总览 → **必须停在原位**（回顶部即缺陷）。
24. **胶囊底栏/选择栏透出下层内容**：切到毛玻璃/液态玻璃档 → 列表滚到底 → 底栏**下方应能看到内容从它底下穿过**（不是一块不透明浅色板）；同时**最后一项仍能滚到浮层之上并点得到**。
25. **两个隐藏目录开关彼此独立**：分别开「隐藏文件/目录」与「忽略 .nomedia 目录」，各自行为应单独生效；**默认均关**；从老版本升级上来时两个开关都应是「关」。
26. **后台播放通知**：设置 → 播放 → 「后台播放通知」显示「未开启」+「去开启」→ 点它应跳到**本应用的通知设置页**（不是应用详情页）；返回 App 后状态变「已开启」；此后后台播放时通知栏应出现该通知。
27. **进入单视频播放页**：控件**默认全隐藏**、准备期**纯黑且无转圈**；点一下画面才出现控件；返回不得直接退出 App。
28. **冷启动耗时**：缓存播种是 `onCreate` 里的**同步读**（上界估算约 240KB，非实测）→ 观察冷启动有无可感知卡顿；明显卡顿就要改成分片读或降低封顶条数。
29. **遇到播不了的文件就记下来**：编码 / 容器 / 机型 / 现象（黑屏、有声无画、报错）。FFmpeg 软解兜底已评估但**暂不接入**，要等这类样本积累后再定（评估数字与增量清单见 §6）。

30. **收藏（底栏第三 tab）**：视频列表长按选中 1 个 → 顶栏「收藏」→ 新建收藏夹 → 「移动到…」建嵌套 → 面包屑返回。**删除夹子必须连子孙一起消失**；收藏的视频被删/移走后该行**仍留在原位**、副标题「找不到该文件」、点不动（不得静默消失）。
31. **显示方式面板**：顶栏「显示方式」→ ①浏览模式切「树形目录 / 文件夹 / 平铺」；②**布局两套**（视频列表↔网格、文件夹列表↔网格）各自记住；③排序按「字段 × 方向」逐个切（标题/时长/位置/大小/日期），**点即生效、没有确定键**，列表要立刻重排；④显示内容 8 项逐项开关，行内副标题的**字段顺序必须稳定**（不随点开关的先后变化）。
32. **树形目录**：展开/折叠是**点文件夹行**（不是下钻）；**中间层没有直属视频的目录也要出现在树里**（否则树断成两截）；折叠父级时子孙的展开态一并收起。
33. **视频信息面板**：长按选中**恰好 1 个**时顶栏 ⓘ 可用、**多选时必须置灰**；面板要有「文件」「视频轨道」两段；**读不到时必须显示「读不到轨道信息」而不是一片空白**；有码率时区分「比特率」与「平均码率（按大小/时长估算）」两种标签。
34. **图一（显示范围 / 管理文件夹）**：库顶栏 ⋮ → 两个入口 → 勾选后列表**立刻过滤**；**已被排除的目录仍要出现在勾选面板里**（否则点不回来）；重启后勾选保留。
35. **文件夹进出动画 + 返回手势**：进出要有方向感过渡；**开着「返回预测」时手势拖动过程中文件夹要跟着动**、松手回弹/提交正确；关掉预测返回时退回普通返回；系统关动画时瞬切不卡。
36. **缩略图内嵌封面**：找一支带封面（poster/artwork）的 mp4，列表缩略图应显示**封面**而不是黑帧；用 4K 大封面验一次不卡顿、不 OOM。
37. **滤镜（单视频播放页）**：控件层「滤镜」→ 四条滑杆（亮度/对比/饱和度/色相）拖动时**画面实时变化**；「重置」回 100% / 0°；杀进程重进设置仍在。
    ⚠ **非 SDR（HDR/DV）与 SurfaceView 路径能否挂上效果链，是本轮唯一没验的点** —— 挂不上就如实记下（这是平台的 GL 限制，不是缺陷），并确认此时**不影响正常播放**。
38. **播放页「更多」菜单 + 视频信息**（对齐参考实现 only_player 把入口放菜单里的做法）：播放页顶栏**最右端**「更多」→ 菜单里出现「视频信息」→ 点它面板要出来（「文件」+「视频轨道」两段都在）。
    - **点完菜单必须自己关掉**：两级弹层叠着会互相抢返回键（用户会觉得"返回没反应"）。
    - 轨道要显示**正在播的那条流**：拿一份自适应片源切换清晰度/标档，分辨率应跟着变（读到的是第一组就说明挑选逻辑坏了）。
    - **刚进播放页还没起播时**打开：应显示开播前读到的分辨率/帧率，**不是**「读不到轨道信息」（手上有数据却画失败态是骗用户）。
    - 顶栏此时是**五枚元素**（返回 + 片名 + 滤镜 + 画中画 + 更多），320dp 下片名只剩「一部名…」——**可接受**（出图 `player-more-sheet-320-font200.png` 实测），但要确认没有把某一枚挤掉。

39. **界面切换的动效（⑩ 六处全做）**：①底栏三 tab、②顶栏三形态（选择态↔搜索态↔普通）、③进/出选择态（选择栏↔底栏）、④浏览模式三档（平铺/文件夹/树形）、⑤树形展开/折叠、⑥收藏页进/出收藏夹 —— 前五处应看到**约 180ms 的淡入淡出**（不是硬跳）；第 ⑥ 处是**层级进出**，应有**方向感**且手势拖动时内容跟着手指走。系统关动画时应当**瞬切**（不是卡在半路）。
40. **底栏 4 项**：视频 / 历史播放 / 收藏 / **设置**（设置是动作，点它开设置覆盖层，**不该出现选中态**）。顶栏的设置齿轮**已撤**。重点看两件事：① **320dp 窄屏**下四个标签不被截断（MD3 档离线出图已确认排得下）；② **胶囊玻璃档**（毛玻璃/液态玻璃）下四项**均分宽度**是否够——这一档离线出不了图，只能真机看。
41. **收藏页下钻**：进收藏夹有方向感过渡、返回时反向；开「返回预测」时**拖到一半松手应回弹**、拖到底才退出；夹内页面的背景**不透出根级文字**（35 那个 bug 的同型）。

42. **点文件夹标题不会跳进别的文件夹**（点击穿透）—— 文件夹模式与收藏夹里都一样。**操作**：进任一文件夹（或收藏夹），点标题那一行（`←` 右边的名字/空白处）。**期望**：页面**原地不动**。**失败长什么样**：跳进了另一个文件夹（真机 2026-10-08：在「视频」里点标题，进了 playwright）。**为什么必须人工核**：离线装置里上层列表自己占着指针，穿透只发生在标题行，而标题行与下层文件夹行的几何重叠取决于当时的排序与行高，390dp 出图复现不出稳定重叠（按坐标的行为门实测不判别，已删）。机器能判的只有「两层都挂了 `blockPointerFallThrough()`」。

43. **设置页像底栏项一样转过去**：打开设置后**底栏要一直在**（能被点），第 4 项「设置」显示选中态、再点一次关掉；点「视频/历史/收藏」应当**切走并关掉设置**（不是停在被盖住的页面上）；首页设置页**没有 `×`**（退出走底栏或系统返回）；**对比页顶栏不该再有设置键**。失败长什么样：底栏被整页盖住 / 点 tab 没反应 / 还能看到 × 或对比页的设置齿轮。
44. **历史页是 F 方案**：顶部一排「对比会话」横条（最多 3 张 + 「全部」），下面是「播放记录」长列表，**没有段切换器**。要点：① 点会话卡**直接进那次对比**；②「全部」开的完整列表里能**重命名/删除/撤销**；③ 一个会话都没有时，「全部」仍在（点进去看到「还没有对比会话」）。
45. **显示范围 / 管理文件夹是整页**：进去后是**整页 + 顶栏「←」**（不是从底部升起的弹层），返回键和「←」都能回到设置首页。

## 六、未完成 / 待裁决

- **`AGENTS.md` §7 已同步落地（2026-10-07）**：原「manifest 零 `uses-permission`」条改为「权限与服务」条 —— 实测是 **7 条** `uses-permission`（不是早期记的 5 条：后又加了 `MANAGE_EXTERNAL_STORAGE` 与 `READ_MEDIA_VISUAL_USER_SELECTED`）+ `ACCESS_NETWORK_STATE` 以 `tools:node="remove"` 显式移除 + 两个服务（`PlaybackService` / `ThumbnailService`）；Media3 那条补齐 `media3-session`/`media3-inspector-frame`。同时新增 `docs/rules-player.md`（单视频播放页契约，52 行）并在 §3 索引表、§10 清单与 `tools/agents_doc_check.sh` 的 `DOCS` 数组登记；`docs/rules-ui.md` 补 10 行（首页外壳/底栏两档/悬浮预留进 contentPadding/选择栏同档位/视频库三态/标题 maxLines/两个隐藏目录开关/通知行）。
- **产品可选项已集中到 `docs/design-log.md`**的「2026-10-07 产品可选项（评估过、暂不接入）」一节：FFmpeg 软解兜底（`nextlib-media3ext`）、网络串流 / SMB / WebDAV / 外挂字幕音轨、解码器黑名单 —— 各带代价与再启用条件，本节不再重复（同一事实只在一处写）。
- **隐藏目录的方向已定（2026-10-03，用户拍板）**：照 mpvEx / only_player 的做法引入
  `MANAGE_EXTERNAL_STORAGE` + **卷根文件系统遍历**（`media/library/VolumeScanner.kt`），与 MediaStore 合流去重。
  原因是另两条路都不成立：MediaStore 侧已被真机证伪（隐藏项是 `media_type=0`，第三方查询取不到）；
  SAF 目录树未经实测。代价如实记：这是受限权限（见 manifest 注释）。
  开关语义**已拆成两条独立轴（2026-10-07）**：`library_index_hidden`（`.` 开头的目录与文件，默认关）
  与 `library_ignore_nomedia`（默认关 = **不忽略** `.nomedia`，对齐 only_player 的
  `shouldIgnoreNoMediaFiles = false`）。旧键 `library_include_hidden` 已删 → **老存档两个开关都回落默认**。

### 交付前机器检查（`lintDebug`）查出的三条（**待裁决，尚未修**）

项目工作流里没有 lint（`AGENTS.md` §5 未列），故 `lintDebug` 失败（229 条）不代表本次引入的回归；其中 3 条 `NewApi` 经行号区间比对确认是**既有代码**（`setRequestedFrameRate` API 35、`getSupportedHdrTypes` API 34）。以下三条在**本次新增代码**里：

**2026-10-07 现状核对**：P2、P3 两条**已在后续轮次随手修掉**（P2：`MainActivityPlayer.kt` 的 `pipParams()` 已调 `setSourceRectHint`；P3：`PlayerScreen` 的 `modifier` 已是第一个带默认值的形参）。**P1 也已实现**：`LibraryUiState.partialAccess` + `PartialAccessBanner`（「只显示了你选择的视频」+「改为全部」）+ `MainActivity` 的 `libraryPartialAccess` 接线全在。下表保留原始记录。

| 级别 | 问题 | 复现/影响 | 修法 |
|---|---|---|---|
| P1 | Android 14+ **部分媒体授权**未处理（`READ_MEDIA_VISUAL_USER_SELECTED`） | 权限弹窗里选「选择照片和视频…」后：`READ_MEDIA_VIDEO` 不算已授权 → 首页判为未授权、只显示「去授权」引导，而 MediaStore 其实会返回被选中的那些视频 | 把「部分授权」当第三种状态：照常列 MediaStore 能返回的内容，另给一行「改为允许访问全部」 |
| P2 | PiP 只调了 `setAutoEnterEnabled`，未调 `setSourceRectHint` | 进 PiP 的转场动画从整屏缩放（系统不知道视频画面在哪），观感比应有的差 | 记下视频面在窗口坐标里的矩形，随 `PictureInPictureParams` 一起传 |
| P3 | `PlayerScreen` 的 `modifier` 不是第一个可选形参 | 违反 Compose 约定（调用点靠具名传参，暂无实害） | 把 `modifier` 提到可选形参首位 |

## 七、2026-10-07 一轮：剩余待办收口

- **已实现**：视频库缓存播种（`LibraryVideoCache`，私有文件 + 追加式 codec + 10 例门）＋ 骨架屏第三态（`LibraryUiState.loading`）＋ 删播放页空窗转圈（与两个参考实现一致）＋ 文件夹返回保位（4 个容器显式接 state、按路径托管）＋ 悬浮底栏预留改走 `contentPadding`（附几何门：旧写法实测差 96dp）＋ 隐藏目录开关拆两条 ＋ 后台播放通知的**设置页一行**引导（`NotificationPermission`）。
- **两个参考实现都没解决通知权限**（全仓检索：mpvEx 373 文件只声明不申请、only_player 740 文件连声明都没有），故本项是自定方案，不是照搬。
- **同类清点的真实规模比记录的大**：记录写「stripComments 4 处重复」，机械全量列举后实为 **7 处 strip 类 + 4 处 body 类**；已合并 9 处，`memberBody`/`bodyOf` 两处保留（切片语义是「到下一个成员声明为止」、含声明行，调用方的断言按那个范围写，换共享版属判据变更）。
- **一条必须记住的教训**：把 `stripComments` 升级成「也吃 `/* … */` 块」后，MainActivity 字符串里的字面 `/*` 让非贪婪正则吞掉了 `onStop` 的真实代码，`NavigationConvergenceTest` 报红 —— 块注释正则**不能用在任意文件上**。现拆成两个助手：默认 `stripComments`（逐行、安全）与 `stripCommentsAndBlocks`（显式危险，仅两处已确认无该字面量的门使用）。
- **验证读数**：`./gradlew testDebugUnitTest --rerun-tasks --no-build-cache` → **171 类 / 1061 例 / 0 失败 / 0 错误**（基线 169 类 / 1037 例）。`tools/agents_doc_check.sh` 42 项通过。
- **残余风险（已核，接受）**：播种缓存可能含**本应用之外**删掉的视频（缓存只在查询成功时整份重写，故陈旧窗口仅限「上次退出后、别处删了文件」）。渲染需要已授权，界面在授权分支前先判权限，故未授权时不渲染；已授权时那一行会在查询回来（约百毫秒）后被替换掉，用户在此期间点它可能起播失败。不为此加存在性探测（过度设计），列为真机观察项。
- **新门「320dp×200% 下通知行仍渲染」的区分力如实记**：它守的是「这一行在该最坏档位下仍被渲染 + 行内容落在段内可用宽内」；**溢出这一路结构上不可能发生**（文案带 `Modifier.weight(1f)`，实测注入三倍长文案照样绿）。另记一条测量坑：判该行的几何**不能用根坐标** —— 二级页是从右侧滑入的层，实测整页被平移约 188dp（连没碰过的 `解码方式` 也量到 `left=188`），用根坐标会把整页偏移误判成这一行的错。
- **真机项统一在 §5 清单**（本轮新增为 22–28 条），本处不再重列（同一事实只在一处写）。
