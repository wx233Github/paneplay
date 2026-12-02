# 设计记录 · 视频库、收藏与列表

> `docs/design-log.md` 的分册之一（2026-12-02 拆分，内容逐字未改）。按主题收纳，新增记录追加到对应分册。

## 2026-09-25 「播放页调整视频排序」：为何落点是座位表而非重排数组

**需求**：播放页能改视频同框顺序（用户原文：「增加功能：在播放页可以调整视频排序」）。
经多轮确认拍板：入口 = 控制面板新增折叠组；交互 = 面板内长按拖拽（兼给上下移按钮）；
命名 = 会话内可重命名；顺序落点 = **座位表**（不重排 `selectedUris`/`players`）。

**为什么不能重排 `selectedUris`/`players`**（决定性）：
全仓身份 `"video-N"` 由**下标派生**（`MainActivity.kt` 多处 `"video-$index"`），
且 9 类状态按位置存：`sourceRoles` / `referenceSource` / `analysisTargetSource` / `offsetsMs` /
`markers[].sourceId` / `loops[].target` / `sourceVolumes` / `perSourceMuted`（`sourceSpeeds`、`lastPositions`、`detachedSources`）。
重排数组要求这 9 类**全部同步置换**，漏一处即静默错位（角色/偏移/音量/标记/循环挂到别的视频上）。
更硬的一条：`players` 重排会让格位换绑 player = 重绑视频表面 = **纯黑 80~150ms**（真机结论，见 §播放与同步）。
故顺序只落在**座位表** `displayOrder[slot] = 身份序号`，`videos` 按显示序装配、身份与格位分离，
渲染层与各消费点（按 `id` 取偏移/音量/标记）无需感知排序。

**渲染层：为什么必须换掉 `Column > Row` 嵌套网格**（实测三段）：
① 原实现 `Column { rows.forEach { Row { pane } } }` 跨行换序会让 pane **换父容器** → View 重建 → 表面销毁；
② 先改 `FlowRow`（所有 pane 同父）→ **渲染即崩**：`FlowRow` 测量时索取 intrinsic 尺寸，
   而 `VideoPane` 内含 `BoxWithConstraints`（SubcomposeLayout）→ `IllegalStateException`；
③ 定案 **自定义 `Layout`**（`ReorderablePaneGrid`）：显式 `Constraints` 测量、永不触发 intrinsic，
   组合顺序按**身份序号**固定、换序只改 `placeRelative` 落点 → View 实例全程复用。
门 `VideoReorderSurfaceStabilityTest` 守三类判据：实例同一性、**绑定同一性**（`PlayerView.player`
必须仍是它自己那路）、排布跟随。反向实验：去掉 `key(id)` 后 4 个用例全红，
失败点正是「表面被绑到别的路的 player 上」；只查实例同一性的弱判据版本**曾漏掉该缺陷而假绿**。

**装置坑**：`java.lang.reflect.Proxy` 造的假 `Player` 会拦下 `equals`/`hashCode`，
漏处理会让每个假 player 与任何对象都不相等 → 绑定判据**在初始态**就报错，
看起来像实现坏了。断言一律用 `assertSame`（身份比较），并在代理里显式处理 `equals`/`hashCode`/`toString`。

**持久化**：codec 末尾追加两槽 `videoNames`(offset+34) / `displayOrder`(offset+35)，
遵守「追加式演进、不删位置槽」。`displayOrder` 读到重复/越界/个数不符/非数字一律回落空表
（不修补）；`videoNames` 按**身份**存、长度补齐到路数（只写非空的会让后面的名字错位）。
`videoNames` 与 `VideoMetadata.displayName` 严格分开：后者参与容器 MIME 判定
（`VideoContainerMime.preferFor`/`isVideoUri`），被别名覆盖会让 MPEG-TS 预判失效（每次白费约 2.2 秒扫描）。

### 补一轮：拖动浮起改圆角 + 让位动画（2026-09-25）

用户反馈两条：「拖动的背景改成圆角的」「拖动的让位增加动画效果」。

**圆角**：`.clip(MaterialTheme.shapes.small)`（8dp）挂在拖动行上，配 `surfaceContainerHighest`
浮起底色——同 `ToolbarEditorDialog` 的拖动行语言，也同 `FoldSection` 的卡片边界 token。
门 `VideoOrderDragRenderTest.draggingRowBackgroundIsRounded`：在拖动行上逐行量高亮块宽度，
要求**存在渐宽过程**（实测顶部 9 行才达满宽）。反向实验：去掉 `clip` 后宽度恒 684 → 门变红。

**让位动画**：`Column` 的流式定位无法动画（行的 y 由布局算，没有可动画的目标值），
故把容器从 `Column` 换成 `Box`（高度显式 `rowHeight * size`），每行自己用
`offset { }` 落位：被拖行跟手（`slot*rowPx + dragOffsetY`，**不带**动画，否则拖动发黏），
其余行按 `slot * rowPx` 走 `animateFloatAsState(tween(180))` 滑到新格位。
门 `ControlPanelLayoutTest.videoOrderRowsAnimateToNewSlotInsteadOfJumping`：
冻结 `mainClock`、推进到 tween 中途采样，要求被让位行处于起终点**之间且未到位**。
反向实验：把 `animateFloatAsState` 换回直接取值（无动画）→ 门变红。

**这一轮踩到的三个装置坑（都曾让门假失败/假绿，记下来免得再踩）**：
① 测试用的 `ControlDrawerPanelUnderTest` **没传 `onMoveVideo`**（走默认空实现）→
   顺序永远不变，「装置前提」断言先失败，门根本走不到动画判据。
② `onAllNodesWithText("视频 1", substring)[0]` 命中的是**「时间对齐」段里更靠前的**
   「视频 1 · REF」（该段默认展开），不是排序列表的行 → 位置测的是别的行。
   解法：先点「时间对齐」折叠掉它。
③ 圆角门的 `band` 若按**宽度阈值**过滤，会把圆角**收边的窄行**本身滤掉，
   于是 `bottom` 落到直线段上、与 `mid` 等宽 → 门静默失效。必须用「高亮像素的 y 范围」
   定 bbox，不能按宽度筛。

---
## 2026-09-26 「视频 n 不跟排序变」：编号改按显示位置算

**报障**：用户拖完序后问「视频的顺序调换了，但是视频 n 还是不变，是不是有点怪」。

**原因**：`CompareVideo.displayLabel()` 从 `id`（`"video-N"`）反解编号，而 `id` 是**身份**
（按导入下标派生）——排序只改 `displayOrder` 座位表，身份不动，于是画面徽章、检查页、
循环目标的编号全都停在导入时的值上。

**修法（用户拍板）**：
- `CompareVideo` 增加 `displayNumber`，由装配方在 `MainActivity` 的
  `videos = VideoDisplayOrder.normalize(...).mapIndexedNotNull { slot, identity -> ... }`
  写入 `slot + 1`。**身份与位置的换算只在这一处**，其余显示点只读该字段。
- `displayNumber == 0`（测试构造等未填）回落身份编号，保证旧调用点不出「视频 0」。
- **排序列表改显示文件名**（`orderListLabel`）：列表若显示「视频 N」，拖完序会出现
  「1. 视频 4」这种两个数字打架的行。同名（同一文件导入两次）按**身份序号**补后缀
  「(2)」「(4)」——用身份而非位置，拖动后后缀不变。文件名不同时不出现数字。
- 其余位置（画面徽章、检查页、偏移行、循环目标下拉、seek 预览）保持「视频 n」，n 自动跟位置。
- `MainActivitySeekPreview` 的预览标签原是 `index + 1`，改用
  `displayPositionOfIdentity(index)` 从座位表反查位置。
`SeekPreviewExtractor` 内 `labels.getOrElse { "视频 ${index + 1}" }` 两处兜底**未改**：
  调用方恒传等长 labels（单路），该分支不可达，属既有防御性代码。

**循环目标的两侧一致性（本轮一并修）**：
目标存身份键，失效（身份在本次会话不存在，如新会话路数变少）时界面原来会**把内部键当名字印出来**
（显示 `video-2`），而执行侧 `playerFor(...) != null` 判断失效后静默什么都不做——用户以为在整体循环、
实际循环没动。现两侧统一为「查不到即整体」：界面显示「整体」，执行走整体回跳。
替换视频（`replaceSingleVideo`）只换格位内容、**身份键不变**，故不清空循环目标，目标继续跟着那一格。

**门**：新增 `VideoDisplayNumberTest`（8 用例）锁「编号跟位置、绑定跟身份、同名消歧、
无文件名不空白」；反向实验把 `videoNumberLabel()` 改回按身份算 → 两条核心断言精确变红。
`ControlPanelLayoutTest` 里 4 条依赖旧文案（`"1. 视频 1"`）的门同步改写：取行改按文件名，
其中「列表按显示序排」由「文本存在」升级为**纵向次序**判据（存在性证明不了第 1 行是它）。

### 补一轮：重命名对话框未预填默认名（2026-09-28）

**报障**：用户问「视频排序的未经过重命名的视频，进去重命名不应该显示默认名吗」。

**原因**：`renameDraft = video.customName.orEmpty()` —— 未命名时是空串，输入框只有 placeholder，
用户得照着列表里的名字从零重打一遍。

**修法**：预填**列表里显示的名称**（`renameInitialDraft`）；保存时若草稿与默认名一致
（= 用户没改）写空串，而不是把默认名固化进 `videoNames`（`renameValueToPersist`）。
固化会留下「假自定义名」：以后改默认名规则时它们不跟着变，会话存档里还多一堆冗余字符串。

**装置坑（本轮的主要成本，记下来免得再踩）**：`AlertDialog` + `OutlinedTextField` 在
Robolectric 下**无法进入 idle** —— 光标闪烁是无限动画。开/关 `mainClock.autoAdvance`
两种姿态都试过：关掉后 `waitForIdle` 超时（60s，AppNotIdleException），
推进时间后 `waitForIdle` 依旧超时，对话框关闭后同样卡住。
判据还试过 `onNodeWithText`（命中的是列表行，缺陷态照样绿）、`isDialog()`（面板不是 Dialog 宿主，
恒不匹配）、`onAllNodesWithText` 计数（正常态只有 1 处，文本框内容不在 Text 节点里）。
**结论：不要把这条判据压在 UI 上**，改为把判定抽成 `renameInitialDraft` / `renameValueToPersist`
两个纯函数直测（UI 只调用）。反向实验：两函数各注入缺陷态 → 两条门精确变红。
## 2026-09-28 视频排序相关四项真机复验通过

前述「播放页调整视频排序」全部四条链路已在真机确认，此前挂在各章节的离线结论至此闭合
（Robolectric 只到像素/语义层，表面与手感必须真机判）：

| 项 | 离线判据 | 真机结论 |
|---|---|---|
| 拖拽调序 | `VideoReorderSurfaceStabilityTest`（实例与绑定同一性、排布跟随） | **通过** |
| 拖动浮起圆角 | `VideoOrderDragRenderTest`（高亮块须有渐宽过程） | **通过** |
| 让位动画 | `ControlPanelLayoutTest.videoOrderRowsAnimateToNewSlotInsteadOfJumping` | **通过**（手感顺滑） |
| 编号跟显示位置 | `VideoDisplayNumberTest`（跟位置、绑定跟身份） | **通过**（拖序后编号跟着变） |
| 重命名预填默认名 | `renameInitialDraft` / `renameValueToPersist` 纯函数门 | **通过** |

**关键一条**：拖拽换序**没有出现黑帧**。这是本功能唯一无法离线证实的风险点
——`ReorderablePaneGrid` 用自定义 `Layout` 让所有 pane 同父、组合顺序按身份固定、
换序只改 `placeRelative`，从而避免 View 重建；真机确认该结论成立，
即「换序不重挂表面」在真实 SurfaceView 上也成立，不再只是 Robolectric 的推断。

**仍未真机验证的（与本功能无关，勿混记）**：`docs/plans/2026-09-26-control-panel-glass.md`
的面板玻璃真折射、`docs/plans/2026-09-14-settings-redesign.md` 的设置页改版，
两者的「待用户装包」状态维持不变。
## 2026-09-29 「视频列表」：删除 / 隐藏 / 增补路数

**需求**：在折叠组内提供删除单路、隐藏单路、增补路数（用户逐条拍板，定案见
`docs/plans/2026-09-29-video-list-add-remove.md`）。组名由「视频排序」改「视频列表」、
装饰图标 `SwapVert` → `List`；行右侧 `↑ ↓ 重命名` → `眼睛 删除 重命名`（上下移按钮撤掉——它当初是
「拖拽在无真机环境下无法验证」的兜底通道，2026-09-28 真机确认拖拽可用后理由消失）。

**地基：槽位停用，不压缩数组**。身份键 `"video-N"` 由 `selectedUris` 下标派生（全仓约 27 处
反解、约 90 处引用），压缩数组会让后面所有下标前移，必须同步置换 9 类按位置存的状态，
漏一处即静默错位。故槽位与身份键**全程不动**：`removedSlots`（已删除，**入存档**）与
`hiddenSlots`（已隐藏，**不入存档**）。四类视图（画面路 / 列表行 / 活跃数 / 可加空槽）
统一由 `session/VideoSlotPolicy.kt` 纯函数导出，禁止各处自行 filter。

**隐藏 vs 删除**（用户明确区分）：

| | 隐藏 | 删除 |
|---|---|---|
| 列表 | 保留一行，显示「文件名 · 已隐藏」 | 无此行 |
| 播放器 | `stop()`，**保留实例** | 撤回窗口过期后 `release()` |
| 设置（偏移/音量/角色/标记） | 保留 | 清空 |
| 存档 | 不入档（重进默认可见） | 入档 |
| 恢复 | 点眼睛随时恢复 | 仅 3.5 秒撤回窗口内 |

**删除为什么不当场 `release()`**：窗口内用户可能点撤销，而重建播放器会让那格表面重新挂载
（黑 80~150ms）。故当场只 `stop()` + 标记，`release()` 与清设置推迟到反馈行消失时
（复用循环删除的 `pendingLoopUndo` / `setPanelMessage` 机制与其过期时机）。

**加号**：列表行数 < 4 时出现（隐藏不改变行数、删除才减），可多选，超量取前 N 并提示；
**复用已删除的槽位**（身份键被新视频继承），故「身份永不变」在补路时同样成立。

**编号**：只数画面路——隐藏与已删除的路不占号。装配点先滤掉停用槽再写 `displayNumber`，
否则恢复后会跳号。

**循环目标**：指向被隐藏/删除的路时退回「整体」，与 2026-09-26 建立的「查不到即整体」
同一条判据（界面与执行两侧一致）。

**门**（全部做了双向验证）：
- `VideoSlotPolicyTest`（19 用例）：删中间一路后**剩余身份不得前移**、编号连续、
  路数边界、隐藏行恒可恢复/可删、加号空槽复用、坏数据兜底。
  反向实验：改成压缩数组语义 → 3 条变红；去掉删除下限判定 → 1 条变红。
- `VideoDisplayNumberTest`：编号只数画面路。
- `ControlPanelLayoutTest`：新增隐藏行标注与两态图标门、加号可见性双向门。
  反向实验：去掉「已隐藏」标注与两态图标 → 变红；加号改 `if (false)` → 变红。
- `videoOrderRowsAnimateToNewSlotInsteadOfJumping`：触发方式由点「下移」按钮改为
  **真实长按拖拽**（按钮已撤），判据落点由被拖行改为**被让位的行**——被拖行是跟手的
  （不带 tween），拿它当判据会量到手指位移（实测起点=670 途中=628 终点=766 而失败）。

**两个装置坑**：
1. 测试装置漏传 `canHideVideo`/`canDeleteVideo`（走 `false` 默认值）→ 出图里眼睛与垃圾桶
   是禁用态淡色，看着像没做完；出图装置应反映生产常态。
2. 该门前必须先采一次样再推进时钟：`fetchSemanticsNode` 会强制同步一次组合，
   使 `moveBy` 触发的状态变更生效、让位动画从那一刻起注册计时；少了这步，
   `advanceTimeBy` 是在动画注册**之前**推进的，采样读到起点值 → 门以「没有中间态」假红。

**隐藏行的垃圾桶恒可用**（按行判据）：删掉隐藏路不减少画面路数，故不受下限约束——
这处一开始写成全局标志，与 `VideoSlotPolicy.canDelete` 不一致，已修正为按行判。

### 补一轮：反馈行按**归属组**渲染（2026-09-29，含一次返工）

**报障**：用户问「已隐藏和已恢复的提示怎么在时间对齐区呢」。

**原因**：`panelMessage` 反馈行是**全组共用**的一块 UI，而它被写在「时间对齐」折叠组的内容末尾
（`ControlDrawerPanel.kt`）。所以「视频列表」里点的隐藏/删除，提示却出现在上面一组。

**走过的两步**（第一版被用户否掉，记下来免得再绕）：
1. 先改成**所有折叠组之外的底部固定区**（想一次性解决"收起某组就看不到提示"）；
2. 用户改为要求**回到各自区域**——反馈紧挨触发它的控件才读得懂在说哪件事。
   最终实现：反馈行带归属组 [PanelMessageSection]，渲染进对应折叠组的**卡片内部底部**。

**代价与纪律**：提示只在**该组展开时**可见（用户已知悉并接受）。因此每个写入点
**必须如实标注归属组**，漏标 = 提示无处渲染、静默不显示——这比放到别处更难发现。
全仓写入点已逐一核对（循环类 → `ALIGNMENT`，隐藏/删除/补路类 → `VIDEO_LIST`）。

出图 `app/build/roborazzi/panel-feedback-in-section.png`（用例
`ControlPanelLayoutTest.panelFeedbackRowInOwningSection`）：收起「时间对齐」、只开
「视频列表」，验证提示落在正确的组内。

**撤回时长保持 3.5 秒**（未单独延长）：延长会同时推迟播放器真正 `release()` 的时机。
## 2026-09-29 视频列表增删的真机缺陷与系统性修复

用户真机复验报 6 条，我按「基数/遍历/判据」三类用法**系统枚举**后又查出 16 条同根问题，
共修 22 条。这一轮的教训比功能本身更重要：**前两轮我说"查完了"，实际只看了自己改过的文件**。

### 根因：把「全部槽」当成「活跃路」

`players.take(selectedUris.size)` 与 `selectedUris.indices` 这两个写法把**隐藏与已删除的槽**
也算进「应该就绪 / 应该播完 / 应该统计」的范围。而停用路 `stop()` 之后既不是 `READY`
也不是 `ENDED`，于是：

| 判据 | 后果（均已真机复现） |
|---|---|
| `readySourcesRequiredForPlay.all { ready }` | 「等待所有视频准备完成」卡死，整页按播放无反应 |
| `all { STATE_ENDED }`（5 处） | 工具栏「重播全部」不出现、播完不重置播放态 |
| `allReady` 轮询（恢复链） | 15 秒超时，恢复位置落不下去 |
| `playableSourceIds` 减停用槽 | 补路的新槽不在其中 → 添加视频后无法播放 |

该写法在本仓曾有 **16 处**。逐处手改易漏，故新增唯一真源与源码门：

- `activeSourceIds` / `activeIdentities` / `activePlayers`（`MainActivity.kt`），
  三者同源：都以 `inactiveSlots = removedSlots + hiddenSlots` 为准。
`activeSourceIds` **不能**写成 `playableSourceIds` 减停用槽——那个集合只在 `loadVideos`
  算过一次，补路的新槽不在其中。
- 门 `ActiveSourceSetTest`：扫源码禁止再出现 `players.take(selectedUris.size)`，
  需要「全部路」语义时加 `@allow-all-sources` 显式豁免。
门的剥注释逻辑必须也剥**块注释**：KDoc 里常引用被禁写法作反例。

### 下标语义（批量替换引入的坑）

`activePlayers.forEachIndexed { index -> "video-$index" }` —— `activePlayers` 的序号是
**活跃序号**，隐藏中间一路后它与**身份号**不再相等，会把遥测/时长写到别的路上。
4 处改用 `activePlayers.zip(activeIdentities)` 配对取身份。

### 其余修复

- **恢复隐藏路变独立路**：`seekSource` 内部 `detachedSourceIds.add(sourceId)`，
  一次恢复就永久标独立。改用 `reattachSource`（单路回归同步语义：清 detached、对齐逻辑位置）。
- **恢复后卡「等待准备」**：被 `stop()` 的路不会自动重来，恢复时必须显式 `prepare()`。
- **补路多出新会话**：会话 id 原为 `selectedUris.joinToString("|")`，增删路数即改 id →
  `SessionLibrary.upsert` 按 id 判重 → 多出一条。改为稳定 `currentSessionId`，只在
  `loadVideos` 定型。
- **补路名显示「视频n」**：补路未读元数据 → 列表名回落编号。补 `resolveAddedMetadata` 异步读。
- **补路继承旧别名**：复用的槽若被删除过，`videoNames[slot]` 残留旧名，已清空。
- **参考路兜底不一致**：隐藏分支原无兜底；删除分支有段自相矛盾的二次赋值
  （先设 `remaining.first()` 又用 `SourceRolePolicy.normalize` 覆盖成下标 0）。
  抽成共用 `ensureReferenceIsActive()`，按用户拍板「允许隐藏参考路并自动改指剩余路」。
- **恢复链时序**：`removedSlots` 原在 `loadVideos` **之后**回填，导致已删除的路被当成活跃路
  加载一轮。提前到之前，并让 `loadVideos` 只在**非恢复**流程清空它。
- **播完态基数**：`endedNow.size == selectedUris.size` → 改用 `activeIdentities.size`。
- **UI**：加号行改整行可点（原只有 40dp 图标）、高度 48dp、前导量补齐与把手对齐；
  反馈行出现时 `animateScrollTo` 自动滚进视口（原在滚动区外，用户看不到也点不到「撤销」）。

### 撤回的判断

复查时我列的第 20 条（`sustainedBuffer`）与第 24 条（隐藏路位置被写 0）经核实**不成立**，
已撤回——第 24 条是 `ExoPlayer.stop()` 不带 `reset=true` 时不清位置，第 20 条在 `any` 语义下
不受影响。凭印象写结论是这轮的另一处教训。

### 补一轮：真机复验后的 4 条（2026-09-29）

上一轮修完 22 条后真机复验仍报 4 条，根因如下（都是「改了定义没改消费点」或「同坑只修了一半」）：

1. **添加视频仍无法播放**：我上轮把 `activeSourceIds` 改成基于 `selectedUris.indices`（不再依赖
   `playableSourceIds`），但下游 **6 个消费点仍读 `playableSourceIds`**（`3162`/`3220`/`3248`/`3505`
   等），而该集合只在 `loadVideos` 算一次、补路从不重算 → 新槽被判「不可播」→ 不参与就绪判定、
   纠偏与 seek 全被跳过。修法：抽出 `refreshPlayableSources()`（按当前 URI + `videoMetadata`
   重算），补路、撤回、`rebuildAllPlayers`、`replaceSingleVideo` 四处统一调用。
   两者分工不可混：`playableSourceIds` 答「本设备能不能正确解码」（拦杜比视界），
   `activeSourceIds` 答「本次会话参不参与」（拦隐藏/已删除）。
2. **多出一个弹窗提示**：`resolveAddedMetadata` 里我写了 `statusMessage = "已添加视频 N"`，
   而 `statusMessage` 在播放页是弹窗/toast 形态。补路的反馈只该走面板 `panelMessage`。
3. **项目页路数不更新**：`HomeScreen.kt` 显示 `session.videoUris.size`，而删除不压缩该数组 →
   路数恒定。改为 `session.activeVideoCount`（= 总槽数 − 已删除槽数；隐藏是临时态不计入）。
4. **删除后撤回无法播放**：撤回分支只回退了 `removedSlots`，**没有重新 `prepare()`**。
   删除时调了 `stop()`，`prepare()` 不会自动重来 → `readyStates` 恒 false → 卡「等待所有视频
   准备完成」。这与「隐藏后恢复」是同一个坑，上轮我只修了隐藏。

**教训**：改「集合的定义」时必须同时扫**消费点**；同类坑（stop 后未 prepare）要一次找全，
不能只修报障的那一处。

### 补二轮：系统性枚举出的两项（2026-09-29）

上一轮 4 条缺陷背后其实是**两个通用模式**，故本轮不再抽查，改用这两个模式做系统性枚举：

1. **改了集合定义没跟消费点** → 已由上一轮修完（`refreshPlayableSources` 统一入口）。
2. **同坑只修一半** → 本轮的两项都由此查出。

**A. 补路复用已 `release()` 的播放器（高危，静默失败）**

`finalizeDeleteVideoSlot` 里 `release()` 了播放器，但**不从 `players` 列表移除**（下标 = 身份号，
移除即全仓错位）。而 `VideoSlotPolicy.availableSlots` 让删除过的槽**优先复用**，于是
「删除一路 → 撤回窗口过期 → 点加号补路」会把新视频填回同一槽，走
`rebuildPlayersForSlots` 时判据是 `if (player.mediaItemCount == 0)`。

写这句话的人假设「`release()` 过的播放器内部是空的」——**实测不成立**：

```
PROBE release: before=1 after=1 isReleased=true
```

用真实 `ExoPlayer`（Robolectric 可构造）直测：`release()` 只置 `playerReleased` 标志、
停内部线程，**不写 `playbackInfo.timeline`**（反汇编 `ExoPlayerImpl.release()` 全部引用符号里
timeline 只有读取）→ `mediaItemCount` 保留旧值 1 → 判据恒 false → **静默跳过挂载** → 新路
永不加载。旁证：`loadVideos` 清理路径（`MainActivity.kt:3021`）有 `if (player.isReleased)` 防御，
`rebuildPlayersForSlots` 没有 → 是漏改。

**选方案 2（挂载前换掉已释放实例），不选方案 1（删除时从列表移除）**：后者会让格位整体前移，
而全仓大量代码按 `players[identity]` 取实例，移除即全仓错位。判据抽纯函数
`releasedPlayerSlots`（`MainActivityPlayers.kt:113`），门 `ReleasedPlayerSlotTest` 用真实
`ExoPlayer` 判三态：release 后 count 仍非 0（机制）、能识别出已释放槽（修复）、正常实例不误判
（防过度重建 → 表面重挂 → 黑帧）。

**B. 删除清理清单不全（咬第二次）**

第一次漏的是码率/遥测/就绪态；本轮系统性枚举**全部以 `String` 为键的容器**后，发现我上一轮
列的 5 项**本身也不全**，又查出 2 个有真实影响的：

- `syncTelemetry`：峰值被 `SyncTelemetryCalculator.update` 的 `previousPeak` 继承 → 新视频
  一上来就显示上一个视频的漂移峰值。
- `degradedSources`：残留让补路后的新视频被 `readySourcesRequiredForPlay` 与
  `setExcludedFromSync` 当成降级路排除出同步纠偏（画面不纠偏）。

最终清单 12 项。逐次手改必然再漏，故加门 `SlotStateCleanupTest`：扫全仓「以 `String` 为键的
容器声明」，减掉显式登记豁免的瞬态项（长按手势现场、连点 seek 目标、自动重播节流戳等，
逐条写理由），其余每个名字都必须出现在 `finalizeDeleteVideoSlot` 函数体内。

**D 项更正**：本文件上一节写的「第 24 条（隐藏路位置被写 0）经核实不成立」当时是**凭印象**
下的结论（依据是「`stop()` 默认 `reset=false` 时保留位置」，但 coordinator 层是否另有缓存
没核）。本轮补上实测：

```
PROBE stop: beforeStop=5000 afterStop=5000 timelineEmpty=false state=1
```

`stop()` 后 `currentPosition` 保留原值、timeline 非空，`coordinator.sourcePositionMs()` 拿到的
仍是真实位置 → **确实不会写 0**，结论不变，但这次有可复核证据。

**教训**：本次 A 项在工作区被越权改动（用户当时只批准 B 与 D、A 只要白话解释）。授权范围要
严格遵守，「顺手一起改」也是越界。

### 真机复验通过（2026-09-30）

用户装 perf 包复验，本轮 A、B 两项修复**均通过**：之前在「删除一路 → 撤回窗口过期 → 点加号
补路」路径上新视频不起播（A 项 `releasedPlayerSlots` 挂载前换实例解决了它），删除清理清单扩到
12 项后（B 项）亦未再出现码率/遥测/漂移峰值沿用旧值、新路被误排除出同步纠偏的现象。

至此 2026-09-29「视频列表」增删功能的三轮缺陷全部关闭（用户报的 6 条 + 系统枚举 16 条 +
真机复验 4 条 + 本轮 A/B 两项）。D 项（隐藏路位置被写 0）经实测确认**不成立**，无对应改动。

上一节「补二轮」里 A、B 的修复自本日起状态为**已验证**，不再是离线推断。

### 检查页：只留目标格、并排可上下、只留双指缩放（2026-10-01）

用户口径：并排「明明可以上下对比」、擦除「没什么用」、ROI「还不如默认就支持双指缩放」，并要求只谈
功能/排版/交互，不要配色圆角类细节。

**改前实测**（1213×3455 真机截图逐像素扫描；屏宽约 360dp、density≈3.4）：并排把两帧塞进一个 16:9 盒
（盒 1048×589px，实际画面带只有 295px 高），上下各空出约 41dp；4 路在竖屏是单列堆叠，控制区被推到
几个 16:9 之后；检查页手势被显式全关，冻结帧看不到像素级细节。

**决策与理由**

1. 画面格只渲染目标路一格（格内即两帧对比）。对比层本来就把两帧画在同一格里，其余路再各自成格
   只会把控制区推远；同时不再继承工作区的分格模式——裁剪档会把整帧切成局部，与「冻结帧整帧对比」
   的用途冲突。
2. 并排方向交给屏幕形状（竖屏上下、横屏左右），显式选择优先。横屏上下两帧各只剩很窄一条，
   方向是几何决定的；纯手动要求用户每次旋转后自己切一遍。
3. 移除擦除（WIPE）：滑杆式对比在冻结帧上要额外拖一次才看得到，实际使用率低；位置给差异图
   （与「保存差异图」同一算法 `DifferenceImageGenerator.absoluteDifference`，此前只能存相册再看）。
   兼容性不用迁移：会话里 `inspectionMode` 存字符串，`MainActivity` 恢复时的
   `runCatching { InspectionMode.valueOf(...) }.getOrDefault(SPLIT)` 已能兜住旧值。
4. 1:1 放大没有放进「检查方式」：那一排是互斥模式，而缩放是可与任一模式叠加的级别，放进去会出现
   「选了 1:1 就不能叠加」的语义矛盾；`VideoZoomPolicy.clampScale` 上限 4× 也需先放宽（4K 帧在
   308dp 宽预览上 1:1 约需 3.7×，已经贴顶）。
5. 手势只开双指缩放/平移、其余显式关。两帧同处一格，缩放天然同步，不需要另做联动开关；关掉的是
   播放期工具（音量/亮度/进退/双击），保留显式声明是为了不落回「默认值全开」那个旧坑。

**本轮未做（下一批）**：冻结位置逐帧微调、在冻结帧处建标记、1:1 缩放入口、指标失效提示。

### 检查页取帧换官方 FrameExtractor、对齐收敛到自动、指标移出证据（2026-10-01，第二轮）

上一节列出「未做」四项后，用户就取帧来源与对齐方式给出选择：取帧换**官方一等公民**、
对齐**收敛到自动**。本轮的取舍与依据如下。

**取帧改用 `media3-inspector-frame` 的 `FrameExtractor`**（`FramePairExtractor`）。旧实现是
`MediaMetadataRetriever.getFrameAtTime(..., OPTION_CLOSEST)`，官方 javadoc 明确它「不保证该位置
有帧、会返回附近一帧」，且 `OPTION_CLOSEST` 在无关键帧时要解前一关键帧起的所有中间帧。`FrameExtractor`
的取帧语义与 HDR 行为都是明文的（HDR 输入产出 `BT2020_HLG` 位图）。代价与遗留风险：官方对「HDR 抽帧
Bitmap」与「SurfaceView 播放画面」的一致性**不作保证**，所以界面与证据都如实标注「从文件重新解码」这
一来源；`getFrame(...).get()` 是阻塞等待，调用点必须放 IO 线程（已是协程 `Dispatchers.IO`）。

**对齐收敛到自动（删掉「严格/自动缩放」两档选择器）**：档位与检查页用途冲突——同一对帧按档位不同会
算出**两组不可比的读数**，而用户要的是「哪一种更接近参考」。改为恒为**朝高分辨率那一路**对齐：低分辨率
一路升采样到高分辨率尺寸，高分辨率一路保持原生像素。依据是 Netflix VMAF FAQ（把低分辨率那路升采样到
1080）与 NTIRE 超分评测（在超分输出的高分辨率下与 HR ground truth 比较）。**禁止降采样**——旧实现恒
把目标缩到参考尺寸，4K 目标会先被抹掉要判的超分细节。跨分辨率的读数不可横向比较（VMAF FAQ：「拿苹果
比橘子」），所以检查页画面区常驻显示一行重采样说明（形如「目标帧 1920×1080 → 3840×2160（双线性升
采样）」），辅助指标区另标「数值不可跨分辨率比较」。

**放大手法按方向分工（用户拍板 B）**：最初打算写 AGSL bicubic，但 Android 无内建 bicubic、只能自写
`RuntimeShader`（Android 13+），而本机 Robolectric 编译不了 AGSL——画面偏移/过冲这类错误离线看不出来
（本项目液态玻璃已有同类先例），盲写等于把风险推迟到真机。查证时拆开 `media3-effect` 1.11.1 的 AAR 发现
**Media3 自带 `LanczosResample implements GlEffect`**（`GlEffect extends Effect`，静态工厂 `scaleToFit(w,h)`），
可直接挂到已在使用的 `FrameExtractor.Builder.setEffects(...)` 上，由抽帧管线在 GPU 内完成放大——官方件、
生产在用，风险从「自写着色器」降为「官方件是否按预期生效」。于是定为：**被放大的是参考 → Lanczos**
（标准答案更清楚不吃亏）；**被放大的是目标 → CPU 双线性**（待检验的那一路不注入新振铃，免得把插值痕迹
判成算法伪影）。判据落在纯函数 `FrameAlignment.plan`，官方 `scaleToFit` 保比例、结果尺寸与对方不一致时
回落 CPU 双线性，此时 `resampleNote` 写实际用过的手法（绝不显示 Lanczos 而实际是双线性）。
bicubic 不再列为待办。

**两个单张导出移除**：「更多」菜单的「保存参考帧」「保存差异图」与其实现在本轮一并删除（入口、`FrameCapture`
的保存函数、整份单张差异图实现与对应测试、两个 `OperationFeedback` 档位）。依据：用户已拍板观察证据
只留**复合 PNG**一条出口，单张图能从复合图里看、却多带一半的保存/失败提示链路与两套文件名规则。会话
codec 不含这两项，删除无存档兼容问题。

**指标移出导出证据**：复合 PNG 头部不再写 PSNR/SSIM（含「未计算」占位），改为写一行**这张图有没有被
重采样**的事实（无重采样时写「两帧同为 W×H，未缩放」）。理由：证据会离开应用、脱离界面上下文，孤立的
两个数字容易被当成段间质量结论；而「有没有升采样过」才是看图的人判断「能不能当像素证据」的必要信息。
指标仍在检查页内显示，其身份键由「对齐方式」换成 `resampleNote`（同一位置、同一 ROI、同一重采样状态
才算同一份指标——跨分辨率的读数混用会得出错误结论）。

**检查页可在冻结帧处建标记 + 毫秒精度**：上一轮「未做」项里的「在冻结帧处建标记」落地为「观察标记」区
的一枚「在此帧添加标记」，位置取当前冻结毫秒；标记行时间从 `mm:ss` 改为与冻结条一致的 `mm:ss.SSS`
（冻结位置可逐帧微调，秒级精度看不出相邻标记的差别）。

**顺带修掉的两处中间态**：① 检查页提取失败时，画面内只写「正在提取对比帧…」——`pair` 恒为 null 时
「还在提取」与「提取失败」无法区分，界面会永久停在一次不存在的中转等待；现拆成三态（提取中 / 失败 +
原因 / 就绪且已重采样显示说明行）。② 会话 `alignmentMode` 槽位不再有档位可写，但 codec 按**下标**
读写，删掉中段这一格会让其后所有字段左移、老存档被 `loadAll` 的 `runCatching` 静默丢弃——故槽位与
`AlignmentMode` 枚举保留并标注 legacy，新存档恒写 `AUTOMATIC`，读取侧不据它做任何分支。


### 检查页收窄为纯主观工具：缩放修到可见层、改名「像素检视」、去更多菜单与 ROI/分析当前帧（2026-10-01，第三轮）

**双指缩放「看不到效果」的根因是图层挂错了对象**：手势层一直挂在帧盒上，状态也真的在变
（帧盒右下角的倍率提示会亮），但 `graphicsLayer(scale/translation)` 只套在两处 `VideoPreview`
上——而检查页真正显示的画面是尺寸与帧盒等大的冻结帧对比层 `FrameInspectionImage`，它是视频表面的
**同级兄弟**、不在任何缩放图层内，于是捏合缩的一直是被它整块盖住的那层视频。修法：`FrameInspectionImage`
增加**必传** `modifier`，`when (mode)` 整块包进 `Box(modifier)`，调用点传与 `VideoPreview` 完全相同的
条件化图层（`zoomScale == 1f && zoomOffset == Offset.Zero` 时不挂，性能契约与注释照旧）；ROI 局部放大条
留在 Box **外面**——它是「局部」这层信息本身，跟着捏合二次放大会让条上的比例不再对应画面。门
`InspectionPageLayoutTest.pinchOnReferenceFrameEnlargesTheVisibleFrozenFrame` 走真实 `VideoPane`
路径捏合「参考帧」节点，断言**渲染宽度**变大（对照组=捏合前宽度），并带倍率提示出现作为装置自检
（区分「手势没接上」与「图层没挂」）。

**检查页改名「像素检视」**：顶栏标题与两处无障碍文案（帧盒上的入口图标、共享表面工具条）由
「检查当前帧」统一改为「像素检视」，旧名只在本行留档。中途一版打算叫「观帧」，被用户否掉——名字要说清
「看的是像素」这件事，不是「观看一帧」这个动作。改名不动 `ComparePage.INSPECT` 的枚举标签
「检查与分析」，也不改导航与测试标识符。

**顶栏更多菜单整块删除**：⋮ 里唯一一项「重新选择视频」与单路控制层的「更换该路视频」
（`onReplaceSource`，两处消费点：非检查目标路的右上角按钮与阻断/错误覆盖层）能力重复，留着只是一个
误导入口。于是连机制一起删：`ComparisonTopBar` 的 `moreMenuContent` 参数、`moreExpanded` 状态与
MoreVert 块、检查页的菜单内容、`CompareScreen.onChooseVideos` 及其在 `MainActivity` 的接线。
`pickVideos`（`registerForActivityResult`）保留——首页「选择视频」仍在用。MoreVert 图标本身保留，
单路控制层的「更多」（回到同步/独立播放/添加标记/重新加载/全屏播放）不受影响。

**ROI 与「分析当前帧」一起删掉**：ROI 的「放大看局部」已被双指缩放取代，剩下唯一用途是「限定指标
统计区域」；而「分析当前帧」是页面上唯一把画面变成数字的入口——单帧 PSNR/SSIM 虽被授权，但它让整个
页面朝着「跑指标」倾斜，与项目「不做客观指标、用真实播放表现做主观判断」的定位一直摩擦。删除范围：
ROI 行/框选入口/清除按钮、「辅助指标」整块（PSNR/SSIM 卡、两路动态范围告警、跨分辨率提示、「分析
当前帧」按钮与空态文案）、`MainActivity.analyzeCurrentFrame`、`analysis/FrameQualityAnalysis.kt`、
`analysis/PsnrAnalyzer.kt`、`analysis/FrameQualityMetrics.kt`（含各自测试）、`ObservationMetricSnapshot`
与 `forObservation`、`OperationFeedback.ANALYSIS` 档。**保留**的四处各有理由：① 「分析目标」选择器
（它决定检查方式对比的是哪一路，不是指标入口）；② 对齐与 `resampleNote` 链路（画面区那行缩放事实是
判断「能不能当像素证据」的依据）；③ 会话 `roi` 与 `advancedMetricsExpanded` 位置槽——codec 按下标读写，
删掉中段会让其后字段整体左移、老存档被静默丢弃，故标注 legacy 保留。
**2026-10-01 追加（ROI 死链清除）**：当时「按共用层不擅自删」保留的 ROI 描边、导出 `roiLabel` 与 `VideoPane`
的框选实现，已随同一批收尾整条删除（主源码零代码引用；导出侧 ROI 放大区与标签同时消失，老存档里的框也
不再恢复，避免画出清不掉的框与局部放大条）。`analysis/RegionOfInterest.kt` 保留但收窄为**裁剪模式切片几何**，
`SsimAnalyzer` 因唯一消费者（指标链）已删而一并删除（缩略图取帧那套权重在自己的实现里，注释已改指向它）。

**2026-10-01 收尾补记：复位与捏合手势（承接上一节）**

- **复位为什么用双击**：检查页把音量/亮度/进退/播放双击全部显式关掉后，**双击是唯一空闲的手势**，不会与任何
  现有交互抢同一通道。工作区里双击已被进退/播放占用；`CompareScreen` 里那句「原先双击=复位，现在改由长按
  一拍后自动复位承担」的注释所描述的**实现从来没存在过**（全仓只有捏合处会写 `zoomScale`），本轮一并改正。
  实现为 `GestureSettings.doubleTapZoomResetEnabled`（默认关、仅本页打开），双击回 1.0x 并居中；门挂在
  `InspectionPageLayoutTest.pinchOnReferenceFrameEnlargesTheVisibleFrozenFrame` 内（反向验证：把开关关掉 →
  「双击后倍率提示必须消失」变红）。
- **捏合从 `Modifier.transformable` 改为自建手势**：检查页与工作区都在整页 `verticalScroll` 里，两者会互抢——
  官方 `transformable` 文档自己要求 `canPan = { scale != 1f }` 才能在可滚动容器里正常工作，且 Compose 1.4 起
  有过 transform 与 scroll 互吃的已知问题（社区 issue 的修复排在 1.5）。真机表现就是「双指缩放触发不了」：
  第一根手指一动被外层滚动判定走，第二指落下时已错过捏合窗口。改法（社区一致解法）：`pointerInput` +
  `awaitEachGesture`，按纯函数 `VideoZoomPolicy.shouldConsumeGesture(按下指针数, scale)` 决定谁消费位移——
  两指在手抢占、已放大时单指平移画面、未放大且单指让给滚动与单击/双击。**证据边界**：离线门只能证明「消费规则
  正确 + 缩放真的生效」，**触发率必须真机验**（合成事件不经过真实滚动竞争）。

**2026-10-01 第二轮真机报障：竖屏画面被拉伸 + 只能从屏幕边缘滑动（承接上一节，并改掉其中一条判据）**

用户报「竖屏视频被对比时画面被拉伸，只能从屏幕边缘滑动」。两条独立根因，都在检查页：

- **画面拉伸**：`FrameAlignment.align` 只按目标宽高缩放，没管宽高比——16:9 参考帧（1280×720）被**非等比**拉到
  9:16 的目标尺寸（1440×2560），人脸整体变形。改法：`FrameResampler.scale` 先比宽高比（容差 0.01），不一致时
  **等比缩放 + 居中留边**（黑边），`resampleNote` 补「宽高比不同已留边」。门
  `FrameAlignmentTest.mismatchedAspectIsLetterboxedNotStretched` 量留边行数（16:9 内容放进 9:16 画布应约 810 行，
  拉伸会是 2560 行）；反向验证把容差调到 999f 即红（实测报「实测内容 2560 行，期望约 810」）。
- **整页滚不动**：帧盒上除了捏合层，还常挂着 `detectDragGestures`（音量/亮度/进退那条）。它**一运行就消费单指
  拖动**，与内部 `seekEnabled/volumeEnabled/brightnessEnabled` 判据无关；检查页三者全关却照样挂着 → 视频区盖住
  大半屏（竖屏对时帧盒高约 1387dp），用户只剩框外窄边能滑。改法：三者全关时提前 `return@pointerInput`，不挂
  拖动检测器。定位靠反向实验逐个排除：拿掉检查页的 `VideoPreview`（不是它）、把 `shouldConsumeGesture` 改成
  恒不消费（也不是它），剩下 `detectDragGestures` 一改就通。
- **判据修正（覆盖上一节的那条）**：`VideoZoomPolicy.shouldConsumeGesture` 不再看 `scale`，**只认「两指在手」**——
  单指永远让给整页滚动，放大后的平移也归两指。上一节「已放大时单指平移画面」在实践中表现为「放大一次后整页再也
  滚不动」，正是本次报障的形态。门 `InspectionPageLayoutTest.singleFingerDragOnFrameScrollsThePage`（含非视频区
  对照组）与 `singleFingerDragStillScrollsAfterZooming` 直接断言注入的 `ScrollState.value`——早先用「节点语义坐标」
  测过一版，节点越界后语义位置不可信（实测 0.0 / 3192.0 反向跳变），故改为注入滚动状态读数值。

**2026-10-02 第三轮真机报障：并排黑边不裁 + 放大后画面挪不动（改掉上一节的两条形态）**

用户先确认「不拉伸了」，随即报「上下的黑边不裁剪掉吗」，再报「双指缩放触发后，滑动画面需要滑动也跟着移动，
现在是屏幕上下滑动」。两条都落在上一批改动的收尾上：

- **黑边为什么要裁、以及为什么只在并排裁**：黑边是为对齐加的——宽高比不同的两帧要落在**同一像素网格**上
  （差异图/热力图逐像素相减、叠加要叠得上、闪烁要同尺寸才判得出），低分辨率那一路只能等比缩放后居中留边。
  但并排是**目视**对比，不需要像素网格，按共同画布（9:16）摆就把 16:9 参考帧上下各留一条黑边（占该帧高度约 68%，
  320dp 屏上白扔近半屏）。改法：对齐结果把留边帧的**内容画幅**交出来（`AlignedFrames.paddedContentAspect` /
  `paddedSideIsReference` → `FramePair.referenceContentAspect` / `targetContentAspect`），并排按各帧内容画幅定盒、
  `ContentScale.Crop` 居中裁掉留边（位图还是共同画布那张，不额外留一份裁剪位图、不重复占内存）。其余四种方式
  保持共同画布：那里的空边是「这帧就是矮一截」的如实表达，裁掉反而会让两帧看起来同尺寸。
  **内容画幅必须由对齐结果显式带出**，不能靠扫位图黑边反推——留边区本来就是黑的，与画面本身的黑边分不开。
  帧盒高度随之改用纯函数 `pairLayerHeight`（原 `pairRowFactor` 只给倍数，留边后倍数不再成立）。
  证据边界：离线门 `InspectionPageLayoutTest.letterboxedReferenceIsCroppedInsteadOfShowingBlackBars` 量显示盒比例
  （必须是内容画幅 16:9）与盒顶一行的像素（不得是纯黑），反向验证把 `referenceAspect` 换回位图比例即红；
  **导出证据仍带黑边**（它按共同画布排版，与差异图同源），这是刻意的、不是漏改。
- **放大后单指平移恢复（覆盖上一节「只认两指」的判据）**：上一节把消费判据收窄为「只认两指」，前提是「已放大时
  单指平移」被当成了「整页滚不动」的原因；但后续反向实验证明真因是 `detectDragGestures` 常挂（已修），
  与缩放判据无关。收窄后的代价是放大后画面挪不动、看不到局部，正是本次报障。现判据 = `pressedPointers >= 2 ||
  scale > 1f`：未放大时单指让给整页滚动（保住 2026-10-01 那条报障的修复），已放大后单指平移画面。
  取舍：放大状态下想让整页滚动，需在画面框外拖动，或双击复位后拖（复位路径本页本来就有）。
  门 `InspectionPageLayoutTest.singleFingerDragPansTheFrameAfterZooming`（同一段竖滑：`ScrollState.value` 不得变 +
  真实像素必须变）与 `singleFingerDragOnFrameScrollsThePage`（未放大时必须滚）互为反向对照。

**2026-10-02 追加（横屏夹住的处置：留白，不是一律留白）**

用户拍板「横屏下留白」，并明确「横屏进像素检视会跳成竖屏」这条**保持不变**（不改方向策略），本轮不出包。
规则不是「横屏一律留白」——那会让正常的并排也退回带黑边。判据是 `isFrameHeightConstrained(算出来的帧盒高度,
可用高度)`：夹住时并排退回 `Fit` 完整显示、不裁内容；没夹住仍 `Crop` 裁留边。横屏固定格实测只给约 175px 高，
而按 16:9 + 9:16 并排摆需要内容宽 ÷1.125（远超预算），属于夹住形态，且改前一直如此（新旧高度公式同值）。
装置坑记一笔：这个形态走整页时帧盒落在首屏之外，像素采样取不到（实测恒 0 黑像素，两态都「绿」过一次），
所以该门改成**直接渲染对比层并限在 300×80dp**；判定式本身另配纯函数单元门（含「高度无上限 → 不算夹住」那一态，
防止竖屏整页滚动被误判）。

**2026-10-02 方案 A 落地：像素检视改「取景器 + 托盘」**

用户拍板方向 A（三案对照里的「取景器 + 托盘」）后落地。
版面从「一条长滚动」改成**四带固定**：①画面区 `weight(1f)`（保底 180dp，帧盒居中）②状态行（提取中/失败/
重采样说明，无文案不占高）③检视工具条：五种方式**等宽 5 格**（图标 + 2 字短标签）④可折叠托盘（模式参数/
排列/目标/标记，默认展开）+ 动作行（唯一主按钮「保存观察」，次要「加标记」）。冻结读数改成压在画面左上角的
浮层（`FreezeReadout` 复用 `FreezeBar` 内容）。为什么：旧版整页滚动把画面与控件串成一条，竖屏对时帧盒高约
1387dp，看画面要滚、控件被推到几屏之外；横滚胶囊在 320dp 下必然把最后一格（热力图）推出屏外；两个按钮权重
相同（加标记甚至更宽）。

- **几何：整层等比缩小取代了上一轮的「夹住 → Fit 留白」**。两帧"整层"的自然高度超过可用高度时，用
  `pairLayerFitScale` 把整层一起缩小——上下与左右排列共用，每帧显示盒仍按内容画幅定尺寸；缩放等比 ⇒
  两帧同尺度、画面完整、相对几何不变。用户当初的要求是「宁可小、不要裁」，等比缩小同样满足且比 Fit 更好
  （Fit 是在被压坏的盒子里再塞整幅，两帧尺度会不一致）；`isFrameHeightConstrained` 与其单元门随之删除。
- **装置三坑（都实测踩过）**：①`Modifier.height(自然高度)` 会被父约束夹回盒高 → 第一帧吃掉全部高度、
  第二帧拿到 0（整块不画）；②`Modifier.requiredHeight(自然高度)` 让节点尺寸远大于盒子 → 父 Box 的落点偏到
  盒外（**整幅空白**）；正解是 `wrapContentHeight(unbounded = true, align = Top)`（内容按自然尺寸测量、
  节点尺寸仍被夹回盒高）。③`graphicsLayer` 缩放层内的节点语义 bounds 不可靠（同一节点时而报未缩放尺寸、
  时而报 0×0）→ 门改用**冻结读数浮层**当画面探针 + 整幅像素按行聚类量黑块。
- **动作行必须在底部滚动容器之外**：放进滚动区后，标记一多（实测 40 条）主按钮会被卷出屏、语义 bounds
  变 0×0。
- **门的变化**：删掉 `singleFingerDragOnFrameScrollsThePage`（立论是"整页滚动"，随版面取消；"未放大时单指
  不消费"由纯函数门 `VideoZoomPolicyTest` 守）；`ScrollFadeWiringTest` 的通用调用点名单去掉 InspectionPage
  （该页已无横滚，回退成裸横滚时由同文件 ③ 先红）；原「夹住 → Fallback 留白」门改写成
  `clampedSideBySideShrinksWholeLayerInsteadOfReshapingFrames`（量两帧显示盒比例）；新增
  `pinnedBandsStayInViewportInOrderAndTrayScrolls`（三带在屏内、顺序正确、动作行整条在屏内、底部区可滚）
  与 `allFiveInspectionModesFitInOneRowWithoutScrolling`（五格在屏内且等距）；字阶门由 1 条（200%）扩成
  3 条（125/150/200%，各出图）。
- **读数**：全量单测 762 例 / 0 失败 / 1 跳过；`tools/agents_doc_check.sh` 40 项通过；检查页出图 13 张
  （390 竖屏、320dp、横屏、字阶三档、并排、留边、夹住、加标记）。
- **待真机**：画面区占比与观感、5 格触控命中、托盘折叠手感；并排上下时 9:16 素材对在竖屏固定画面区里会被
  整层缩小到约 1/3 宽（这是 A 的物理代价，要更大需切「左右」或用双指放大）。

**2026-10-02 第二轮：真机四条报障的根因与修正（方案 C + 标记列表形态）**

- **报障与像素实测**（截图 1380×3036、390dp 宽、density≈3.54；逐行扫描 + 局部裁图看清）：
  1. 「五个对比遮住画面」——工具条那一段（y1180–1620）里视频在 5 格**之间与四周全部透出**，而离线渲染图
     没有这个现象 ⇒ 病灶是画面区**没有裁剪**、且垫在冻结帧下面的**活视频表面比画面区大**（各带高度本身是对的，
     所以按"带重叠"去排查会白费）。
  2. 「左右对比下 9:16 画面重复出现在另一路里」——左格（16:9 参考）里同时能看到参考帧剧照**和** 9:16 的
     目标路活视频：冻结帧盖不满的地方露出了下面的活画面。
  3. 「顶栏也看不到」——y0–150 是纯白（顶栏背景在画），但标题与返回箭头一个都没有 ⇒ 覆盖层只补了
     `navigationBars`，顶栏顶到屏幕最上沿被系统状态栏盖住。
  4. 「N 路已暂停没有意义」——读数浮层删掉路数，只留冻结时间。
- **修正**：画面区 `clipToBounds()` + 对比层 `graphicsLayer(clip = true)`；`inspectionPair != null` 时
  **不再画活视频表面**（`VideoPreview` 调用点加条件，抽取中仍显示作过渡）；覆盖层改
  `WindowInsets.safeDrawing`（顶栏可见，同时让就地编辑备注时键盘不挡输入框）；读数只留时间。
- **版面从方案 A 改方案 C（用户拍板）**：画面区不再一律吃满余高，改按 `pairLayerHeight` 的**内容画幅定高**
  （上限 = 可用高度 − `BottomBandsMinHeight` 136dp − `ActionRowHeight` 72dp，保底 180dp），余高归**常驻展开**
  的托盘（托盘 `weight(1f)`、内容在托盘内滚）。理由：真机 16:9 内容下画面上下各留一大片底色，而托盘展开占
  42% 屏仍嫌挤——把余高按内容分配，两边都不浪费。
- **标记列表（用户拍板 B+C）**：行高 61dp → 48dp、三枚无字图标 → 两枚（跳到该位置 / 删除）、备注改**就地
  编辑**（删掉 `AlertDialog`）、默认折叠 2 条 + 「展开全部 N 条」、空备注灰字「未命名」。实测依据：旧行距 61dp
  而一行文字只有 10dp 高、标签到图标之间空 105dp、默认备注就是「标记」二字（零信息量）。删除的**撤销本来就
  有**（D-08：`markerUndoPending` + Snackbar「撤销」，时长是 M3 默认 Short ≈ 4 秒），本轮只复用未改。
- **时码（用户拍板形态 2）**：列表短码按单位切换——`< 1 分钟 → 7.8s`、`1 分钟–1 小时 → 1:23.4`、
  `≥ 1 小时 → 1:03:21.4`，**截断到 0.1 秒不四舍五入**（59.96s 不能进位成 `1:00.0`）；毫秒只留在顶部读数、
  会话存档与导出证据。依据：`00:07.804` 宽 62dp 而备注只 22dp，9 个字符里 5 个是精度装饰。
- **装置坑（本轮新踩）**：①`onAllNodesWithContentDescription` 在缩放层附近读到的是**整层合并盒**（横屏侧并排
  实测两帧都报 `819.6×364`），这条门因此不能再用语义盒判帧盒比例——改判「两帧同尺度 + 并排」，帧盒比例交给
  像素门；②Roborazzi 的 `captureRoboImage` 在没开 `-Proborazzi.test.record=true` 时是**空操作**，我一度把
  旧 PNG 当新证据看（此后出图一律带 record 标志，且先看文件时间戳）。
- **读数**：全量单测 770 例 / 0 失败 / 1 跳过（新增 8 条门：`MarkerTimecodeTest` 5 条、
  `InspectionOverlayWiringTest` 2 条、标记列表 1 条）；反向验证把 5 处缺陷各自改回去、分别变红（行高 61dp →
  实测 122px 红、行内换回全毫秒、关掉折叠、内边距只补导航栏、活视频无条件画），改动用 `cp` 备份还原并 md5 核对；
  出图重录 15 张（含新增 `inspection-markers.png`）。
- **待真机**：顶栏是否完整可见、工具条是否不再压画面、左右排列是否还有重复画面、标记行 48dp 手感与就地编辑的
  键盘行为、托盘常驻后画面占比；并排上下时 9:16 素材对被整层缩小的代价仍未解（方案 C 下画面区按内容定高，
  缩得比方案 A 少，但素材本身的比例差还在）。
## 2026-10-18 刷新反馈（第二轮）：转圈看不见、淡入像"闪一下"、底栏闪烁

用户报三件：刷新"没看到改变、没有动效，新内容直接硬插入"；非玻璃档从设置页切到别的底栏项"底栏会闪烁"。

**一、淡入其实在跑，但观感是"闪一下"。** 探针实测（Robolectric 受控时钟 + 像素读数）：换内容后
第 80ms 首行区域 `min=212 / dark_px=0`（几乎全透明），+440ms 恢复 —— 机制没问题。问题在两点：
①整块 `snapTo(0f)` 会让列表**先消失一帧**再淡入，读起来是"闪一下"而不是"新内容浮进来"；
②220ms 太短，眼还停在顶栏转圈上。改法：起点抬到 `0.15`、时长拉到 300ms。

**二、转圈"看不见"是因为它没有最短时长。** 小库上查询只有几十毫秒，转圈闪一帧就没了。改法：
`refreshIndicatorRemainingMs` 按已用时长补到 500ms；补时长期间内容已落地（只让指示器多留一会儿），
延迟后**复核代际**——否则期间新发起的刷新会被旧的那次关掉转圈。

**三、行级插入动画。** 光有整块淡入，新增那一行仍是"硬插入"。列表与网格的 item 都挂
`Modifier.animateItem()`（减动效不挂）。`animateItem()` 是 `LazyItemScope` 的成员扩展，
只能在 item lambda 里取，在列表外面先算好会编译不过。

**四、底栏闪烁的根因是"同一份底栏有两个父节点"。** 非玻璃档原先按 `pageLevelOpen` 二选一：
没开页面级目的地时画在 `Scaffold.bottomBar` 槽，开了就改画根层。从设置页点「收藏」那一帧，
根层那份立即消失、槽里那份新建，而设置页还要 180ms 淡出、正盖着槽里那份 → 观感是"底栏先没了、
淡出完又突然出现"，节点还重建了一次。改法：底栏**恒在根层只画一份**，槽里任何时候都只放等高
`Spacer` 占位（与 M3 `NavigationBar` 自带导航栏 inset 对齐）。节点不迁移，闪烁从结构上消失。

**五、"返回预测"从手势开关里拆出来独立成卡。** 它管的是系统返回手势，不是播放器手势；混在一串
播放器手势里语义不对（用户 2026-10-18 拍板）。
## 2026-10-26 每次启动「刷新完闪一下 + 内容位置跳」

真机：每次启动都闪，且内容位置跳一下。根因两条，都在「缓存播种 vs 本次查询」的判据上：

1. `val changed = rows != libraryVideos`（MainActivity）。列表相等是**有序**比较，而缓存播种那份的顺序
   来自上次查询、本次结果的顺序来自「MediaStore + 文件系统扫描」合流 —— 跨进程不保证一致，
   于是每次冷启动都判成「内容变了」→ 播一次 300ms 内容淡入（起点 alpha 0.15）＝ 闪一下。
   改为 `VideoLibraryQuery.sameContent(old, new)`：按 id 对齐逐字段比较、与顺序无关；重复 id 时退化成有序比较。
2. 排序的最后一级只到「名称」：名字/日期/体积同值的项（同目录同名、同一天导入的一批）相对顺序由底层顺序决定
   → 列表里那几项自己换位置 ＝ 位置跳一下。补 `withIdTieBreak`（`_ID` 唯一）后比较器成为全序，输出与输入顺序无关。

门：新增 `LibraryContentSameTest`（顺序不同→不算变；字段变/少行/换行→算变；重复 id 退化；五档排序 × 升降序输出与输入顺序无关）。
## 2026-10-27 预测返回收口：统一离场变换 + 显示范围页接入

用户指出两点：①新加的两处（设置页根层、「全部会话」页）返回效果与设置页二级页**不一样**；
②「媒体库」下的「显示范围 / 管理文件夹」整页也能用预测返回。

1. **统一变换**：新增 `PredictiveBackMotion.predictivePageBack(progress, fling, deviceCornerDp)`
   （水平位移 + `foregroundScale` 缩 0.9 + `foregroundCornerRadiusDp` 设备圆角裁剪），
   与 `animatePredictiveBack(...)`（提交 450ms / 取消 240ms，曲线同一真源）成对使用。
   设置页根层、「全部会话」页、显示范围页三处全部改用它 —— 原先各自写的「淡出 + 轻微缩小」已删。
   （这类"各写一份"是观感漂移的根源：曲线、时长、圆角任一处分叉，用户就会看到"不一样"。）
2. **`FolderScopePage` 接入预测返回**：新增 `predictiveBackEnabled` 参数（无默认值，漏传编译失败），
   `BackHandler` 改为 `enabled = !predictiveBackEnabled` 与预测返回按开关互斥；
   调用点（`MainActivity`）补传 `predictiveBackEnabled`。

门：`PredictiveBackCoverageTest` 扩到四组 —— 设置页根层（处理器 + 落地复核 + 取消滑回 + 统一变换）、
全部会话页（互斥 + 统一变换）、显示范围页（同上）、宿主传参。
## 2026-10-30 刷新反馈换成「新增行亮一下」：撤掉整层淡入 + 补骨架交接

真机报障（用户）：「首次进入 app / 手动刷新时，有新视频的话，视频列表/文件夹是闪一下的动画」。

- 现场：`libraryContentRevision` 升版本号 → `VideoLibraryTab` 把**整层内容** alpha 从 0.15
  用 300ms 拉回 1。这不是内容跳动，是整页透明度被拉下去又拉回来。首次进 app 与手动刷新共用
  同一条链路（判据是内容版本号，不是刷新动作）。
- 演化史：design-log 第 37 条「丙方案」（顶栏转圈 + 刷新完淡入一次）是用户拍板的；2026-10-18
  已把起点 0f→0.15、220ms→300ms 仍嫌闪。**这条路已到极限**：再抬就不是「浮进来」而是「没变化」。
- 做法：先出静态对比页（五个手机框并排、可重播、含附录；稿 `mockups/refresh-feedback.html` 已删，可从提交取回），
  用户拍板 **D**（新增行高亮 600ms）**+ 附录项**（骨架→内容 160ms 淡入）。
  落码：
  - `Motion.kt` 删 `RefreshContentFadeSpec`/`RefreshContentFadeFrom`/`refreshContentFadeIn`，
    增 `NewRowFlashSpec`(600ms)/`NewRowFlashMaxAlpha`(0.10)/`SkeletonHandoffFadeSpec`(160ms)
    与 `Modifier.newRowFlash(color, alpha)`（透明度在**绘制期**读，600ms 不触发重组）。
  - `VideoLibraryQuery.addedUris(previous, current)`：按 id 求差集，**冷启动与「只掉了行」返回空集**
    ——否则整页亮一遍，等于把撤掉的闪一下换个样子搬回来。
  - `MainActivity.refreshLibrary` 先落 `libraryAddedUris` 再升版本号；`LibraryUiState.addedUris` 下发。
  - `VideoLibraryTab`：`rowFlash` Animatable 从 1 退到 0，只给新增那几行；整层透明度只剩骨架交接
    那一档（`handoffAlpha`，`fromSkeleton` 门控）。行/格的绘制顺序是 **选中底色 → 高亮 → 内容**。
- 反向验证（都实测红过）：`NewRowFlashMaxAlpha` 改 0.5 → `NewRowFlashRenderTest` 报
  「实测 127」；`NewRowFlashSpec` 改 100ms → `RefreshMotionTest` 两条红；
  去掉 `addedUris` 冷启动守卫 → `LibraryContentSameTest` 报 `expected:<[]> but was:<[…2, …3]>`；
  去掉「没有新增就不亮」守卫 → `HomeShellWiringTest` 红。
- 一处刻意的取舍：骨架与内容**不重叠**淡接（骨架消失后内容从 0 淡上来，160ms）。真重叠要求两者
  同处一个 Box，得把 `VideoLibraryTab` 的三段早退（未授权 / 骨架 / 空态）重排成一层；同一背景色下
  这 160ms 的空白帧看不出差别，不值得为它动那段结构。
## 2026-10-30 「显示范围 / 管理文件夹」头部重做 + 长按选择态的删除/重命名

- 症状（用户三次报）：①勾选后提示行由两行变一行、整个列表向上跳一行；②说明文字贴屏幕边缘、
  首字像被切；③长按选择态只有 ⓘ//✕ 三个图标，删不掉也改不了名；④刷新回来有新视频时列表
  自动滚走了、看不到新增行。
- 决策链：先出两个静态对比页（`scope-header-jump.html` 比「不跳」的四种做法、
  `folder-scope-styles.html` 比四种视觉风格；两稿已删，可从提交取回），用户先选 S1，看稿时提出「原来 D 稿的
  底色和清除是有重点的，现在全是文字」，遂改选 **S4 工具条带 + 顶栏右侧纯图标 ✕**，
  并拍板「统一 16dp」「✕ 不带文字」「菜单里显示选中数量」。
- 落码：
  - 头部三段**高度与勾选状态无关**：顶栏 ✕（仅勾选时画，顶栏定高）、说明行常驻 `minLines = 2`、
    通栏条带（`surfaceVariant` + `heightIn(min = 44.dp)`，左状态右折叠；原 `6/6` 与「清除」
    `TextButton` 一并删掉——计数说两遍、按钮三种形态都是噪音）。
  - `LibraryContentHorizontalPadding = 16.dp` 成为**四个列表页 + 范围页头部 + 两条提示条**的
    同一条竖线；树行因此去掉自带的 `4.dp`（否则 16+4=20 反又差 4dp）。
  - 长按选择态：✕ 进 `HomeTopBar` 新开的 `navigationIcon` 槽（最左），原位置换成 ⋮ 菜单
    「删除 N 个项目 / 重命名」；部分授权时两项置灰、菜单底部留一行**可点**的指路。
  - 真写文件：删除走 `MediaStore.createDeleteRequest`（用户可取消，取消不算成功），
    改名 `createWriteRequest` → `ContentResolver.update(DISPLAY_NAME)`；成功后必须
    `FavoriteStore.retarget` 迁移收藏身份（收藏按绝对路径存 key），会话/最近播放/缩略图
    缓存的 key 是 URI，天然不受影响。改名撞名不改 `(2)`，用对话框内联报错挡住。
  - 刷新回来**保守回顶**：仅当列表本来就在顶部（`firstVisibleItemIndex == 0`）才滚回 0，
    停在中间时不动——用户明确要求「别抢我的滚动位置」。
- 反向验证（都实测红过，`cp` 备份还原后 `md5sum` 核对）：
  说明行改成「勾选后消失」→ `FolderScopePageLayoutTest` 报
  `expected:<166.0> but was:<120.0>`（跳 46px）；✕ 改成常驻 → 同门红（`assertDoesNotExist` 失败）；
  `createDeleteRequest` 换 `createWriteRequest` → `deleteGoesThroughTheSystemConfirmation` 红
  （该门后来随「删除改应用内确认」改名为 `deletingConfirmsInTheAppAndSkipsTheSystemPromptWhenAllowed`）；
  回顶判据改 `>= 0` → `refreshScrollsToTopOnlyWhenTheListWasAlreadyAtTheTop` 红；
  `VideoNameRules` 只比精确相等 → 只改大小写那一条红（改 `equals(ignoreCase = true)` 后绿）。
- 取舍：说明行**不设** `maxLines`。原先写 `maxLines = 2` 更"整齐"，但 200% 字阶下会把
  「一个都不勾 = 不限范围」截成「一个都不勾 = 不限…」——原则是「页头高度不随勾选变」，
  不是「页头必须两行」；文案是常量，放开行数不会带来跳动。
## 2026-10-30 显示范围页：勾选改「只有勾选框管」、父目录清不掉、删除改应用内确认

- 真机报障三条（同一次）：①「点了子目录之后，父目录再也清不掉」；②「只有打勾框是勾选，
  其他为展开/收起」；③删除界面还是系统那张脸，要改成 MD3。
- ①的根因是**两套判据**：画勾选框用双向前缀匹配（我或子孙在集合里就显示已勾），点击只看
  「我自己在不在集合里」。勾了 `A/B` 后点父 `A` 只会把 `A` 加进集合，画面几乎无变化。
  修法：抽 `FolderScopeSelection`（`stateOf` / `toggle` / `isToggleable`），显示与点击共用
  一份前缀语义；父目录第一下清整棵子树。四态 `ON / INHERITED / PARTIAL / OFF` 中
  `INHERITED`（被上级捎带）半选 + 38% 不透明、点它只弹提示，`PARTIAL`（子孙有勾）半选但可点。
- 求子树必须用 `LibraryFolderTree.allPaths(tree)`：`tree` 只有根节点，直接
  `tree.map { it.path }` 会漏掉子目录 —— 这个错第一版就写进去了，是
  `FolderScopePageLayoutTest.tappingAParentClearsTheSubtreeEvenWhenOnlyAChildWasSelected`
  实测 `expected:<[]> but was:<[DCIM/Camera, DCIM]>` 抓出来的。
- ②的落地：整行与行首箭头都调 `expandToggle`，`TriStateCheckbox` 是唯一勾选入口；清除 ✕ 由
  裸 `IconButton` 换 `FilledTonalIconButton`（用户原话「清理按键不显眼」——同色同重的细线 ✕
  读起来像装饰）。
- ③按用户选的「乙」：先弹应用内 `DeleteVideosDialog`（M3），有「所有文件访问」或 API 29 时
  确认完直接删（`deleteVideosWithoutPrompt`），没那个权限才回退系统 `createDeleteRequest`。
  代价是权限不足时连弹两次，已接受；收益是主路径的删除界面终于是应用自己的。
- 反向验证（`cp` 备份还原，`md5sum` 核对）：去掉祖先守卫 → `FolderScopeSelectionTest` 红；
  行点击改回 `toggle` → 交互门两条红；删除分支写死走系统框 → 接线门红（第一版门写成
  `contains("AllFilesAccess.isGranted(this)")` 被 `syncAllFilesAccess()` 那处同名调用放过，
  收紧成整句条件后才红）；✕ 退回裸 `IconButton` → 门红；`allPaths` 退回根节点 → 布局门红。
- 出图：`home-selection-menu-390`、`home-selection-menu-320-font200`、`home-delete-dialog-390`。
  320dp + 200% 下选择态标题被截成「已选…」，是既有的 `maxLines = 1` 行为（省略号收尾、不溢出），
  不在本次范围内。
## 2026-10-31 收藏页改版：失联行对齐、顶栏 ＋、搜索，以及五个列表统一 16dp

报障原话（用户，附 1380×3036 真机截图）：审评收藏页 UI。截图量出来的三条硬伤：
失联行文字比其它行左移 80dp；「新建收藏夹」卡片底色 (254,242,228) vs 页面 (255,248,242)
只有 1.03:1；列表内容左边缘 24dp 而标题 16dp。

- 失联行左移的成因在 `FavoriteRow` 的 `when`：文件夹行 `FolderBadge()`、找到的视频
  `LibraryVideoThumbnail(...)`，两者都是 104×64；失联只摆一枚 24dp 星形，后面的文字
  自然被带前一整截。修法不是加点内边距去凑，而是补一个**同尺寸的占位片** `LostBadge`
  （`surfaceContainerHighest` 实心底 + 星形）。用户先问「虚线/实心在 html 没看到啊」——
  第一版对比区两个框都没画星形、虚线只差 1px 边，等于没做；重做成 1:1 三框（虚线 / 实心 /
  虚线 2× 放大）后选定**实心**：低分辨率屏上虚线会糊成灰线，反而更像没加载出来。
- 「新建收藏夹」从列表首行撤掉、入口改顶栏 ＋：那张卡与页面只差 1.03:1，边界根本读不出来；
  顺带把它从「列表第一行」这个位置解放出来（搜索时它也不该参与过滤）。空态按用户要求
  **只留说明文字**，不放按钮。
- 收藏页补搜索。搜索词住在宿主（`searchActive/searchQuery` 与库页共用一条搜索顶栏），
  收藏页只按标题过滤**当前这一层**：跨层搜要么得画路径、要么点进去落到别的层，两种都难解释。
  空态因此分两种文案（「没有匹配的收藏」/「还没有收藏」），否则搜不到时会被读成「收藏没了」。
- 失联行给出口：行尾 ⋮ 里加「重新定位…」，候选 = 媒体库里**同名**的视频，选中后
  `FavoriteStore.replaceTarget(id, …)` 改身份。**不用系统文件选择器**：SAF 给的 URI 拿不到
  绝对路径，而收藏存的就是绝对路径 —— 拿一个 SAF URI 回来反而写不进 `targetKey`。
  没有同名候选时该菜单项置灰（点了也没得选）。
- 「列表回到 16dp」的对照读数是：现状 24（留白 12 + 行内 12）、改成 16 留白后 28
  （16 + 12）、甲方案 16（16 + 0）。用户选甲（标题不动）。顺着这个问题又盘出**另外三处**
  同样带 12dp 行内边距的列表：历史播放行、会话横条（12dp，比标题还缩 4）、全部会话行。
  用户回「都收」，于是五处一次收齐。
- 反向验证（`cp` 备份还原，`md5sum` 核对）：行内 12dp 加回去 →
  `FavoritesLayoutTest` 实测 `expected:<130.0> but was:<142.0>`；失联行退回裸星形 →
  `expected:<130.0> but was:<50.0>`（两条对齐门同时红）；顶栏 ＋ 改写成
  `newFavoriteFolderOpen = false` → 接线门红。门本身也踩过一次假绿：默认语义树里
  `onNodeWithText` 拿到的是**整行**（合并语义）节点，它的 left 恒为 16dp —— 换成
  `useUnmergedTree = true` 才量到文字自己，第一版实测正是 16.0。
- 出图：`home-favorites-390`（三行同基线、失联行实心片）、`home-favorites-320-font200`
  （200% 下列表不溢出）、`home-favorites-search-390`（输入「删掉」后只剩一行、位置不动）。
## 2026-10-31 收藏夹下钻改页面级目的地、圆角容器收口、会话卡涟漪只压缩略图

用户一次报五条：①收藏子目录返回图标不在 16dp；②在子目录里切底栏项再切回收藏变空白；③收藏子目录与「全部会话」要用设置页同款的返回预测动画；④历史页会话卡圆角啃到「N 路 · 时间」；⑤长按涟漪与视频选中态背景是方的。

### 现场与根因

| 报障 | 根因 |
|---|---|
| ① | 上一轮把「横向留白统一由滚动区 16dp 提供」推到所有行，但**面包屑在 `LazyColumn` 之外**，拿不到滚动内边距，删掉行内 12dp 后落到 0dp |
| ② | 下钻状态一半存一半不存：`openedFolderId` 是 `rememberSaveable`、叠层进度 `drillProgress` 是普通 `remember`；切 tab 回来层级还在、进度归零 → 夹内那层 `alpha = 0` 画成透明，标题栏仍在，看着就是「有标题、内容空白」（用户确认「返回一次就回到收藏首页」，说明那层还是活的） |
| ③ | 三处动画三套实现：设置二级页走宿主默认整屏滑、全部会话单独 `enter = SlideFade`（只滑 1/14 + 淡）、收藏下钻是手写的「底页不动 + 0.08 压暗 + 上层纯淡入」 |
| ④ | `SessionCard` 整张卡是一个 `Surface(onClick, shape = 12dp)`，涟漪就是那块 12dp 圆角矩形，压在文字上 |
| ⑤ | 行根 `fillMaxWidth().background(...).combinedClickable(...)` 既没圆角也没裁切 → 底色铺到屏幕边、涟漪是方角 |

### 决定（用户在对比页上拍的）

- ③ 选**乙**：滑动范围 = 整页（标题栏跟着一起滑），夹内的标题栏属于每一层；
- ⑤ 选 **A**：色块左右各让 16dp、圆角 12dp，与标题、缩略图、勾选框同一条竖线；
- ④ 选 **P2**：涟漪只挂缩略图，卡片本体 `indication = null`。

### 落码

1. **收藏夹下钻 = 页面级目的地**：`HomeScreen` 里给收藏夹加一层 `PredictivePageBackHost(name = "favorite-folder")`，`favoriteTrail: List<Long>` 用 `rememberSaveable`；`FavoritesTab` 只画当前层（新形参 `levelId`/`onOpenFolder`/`onJumpToLevel`），内部 `openedFolderId`/`drillProgress`/`drillJob`/`animateDrill`/`enterFolder`/`exitFolder`/两个返回处理器与双层叠加全部删除；夹内页 `FavoritesFolderPage` 自带 `TopAppBar(← + 夹名)`。切 tab 清空 trail（与设置页/全部会话一致），夹被删时退到最近存活的那层。
2. **圆角容器**：九行（库列表/网格/文件夹概览/文件夹瓦片/树行/历史行/收藏行/移动目标行/首页项目行）统一 `clip(MaterialTheme.shapes.medium)` 且放在承载点击的那一层 —— 底色与涟漪必然同形。
3. **会话卡**：卡片 `indication = null`，缩略图 `.indication(pressInteraction, ripple())` + 圆角。
4. **面包屑**：自己补 16dp（不在列表里的行没有滚动内边距可借）。
5. **全部会话**：去掉 `enter = SlideFade`，与设置二级页同一套。
6. **宿主补指针拦截**（顺带发现的真缺陷）：四个整窗页原先只有库页自己挂了 `blockPointerFallThrough()`，其余页面空白处点一下会穿给下面的 tab 内容（在设置页空白一点就打开了下面的视频）。收口到宿主前景层，一处覆盖四页。

### 反向验证（都实测红过，`cp` 备份/还原后 `md5sum` 核对一致）

| 实验 | 红在哪 |
|---|---|
| 删掉 `LibraryVideoRow` 的 `clip` | `VideoLibraryTab.kt 的 LibraryVideoRow 必须自己带圆角…`（第一版门只数总数 ≥7，删一行仍绿 —— **假绿**，已改成逐行判「body 里有 clip 且早于 clickable」） |
| 历史行外层加 `clipToBounds()` | `HistoryVideoList.kt 不许用外层 clipToBounds() 代替行自己的圆角（会切掉涟漪的四角…）` |
| 卡片去掉 `indication = null` | `卡片本体必须关掉自带 indication（否则涟漪又压在文字上）` |
| `favoriteTrail` 改回普通 `remember` | `层级必须 rememberSaveable（切 tab / 重建后还在那一层，而不是发白）` |
| 宿主去掉 `blockPointerFallThrough()` | `整窗页（设置/全部会话/显示范围/收藏夹）的指针拦截必须收口在宿主里…` |

行为门 `LibraryBackNavigationTest.favoritesFolderSurvivesATabRoundTrip`：进夹 → 切「视频」→ 切回「收藏」→ 断言回到根级且**列表真的画出来**（不能是「有标题、内容空白」）。这条第一版断言写成「切回来还在夹里」被实测否掉 —— 实际约定是切底栏项就离开这一页（与设置页/全部会话一致），所以改成判「回到根级 + 根级列表可见」。
## 2026-11-02 五项：顶栏并入滑动层、进度改缩略图进度条、版本行、收藏夹定位、下拉刷新

**用户口径**（m06347 + m06492）：「先出顶栏钉住不动/顶栏并入滑动层的 html，其他问题先讨论：显示内容的播放进度改成进度条出现在视频缩略图里面，版本号文字重叠了，创建收藏夹时在列表附近不会自动定位过去，视频库的手动刷新改成在顶部时下滑刷新（松手刷新，反向就取消刷新），去掉刷新按钮」→ 看过稿页后拍板「顶栏乙 · 进度条默认 · 版本行甲 · 定位甲 · 删转圈 + 只认手势」。

**① 顶栏并入滑动层（乙）**。现场：tab 切换时内容整屏横移，顶栏却挂在 `Scaffold(topBar)` 槽里原地不动、`title = activeTab.label` 瞬间换字；设置页是整窗页，标题跟着一起滑 —— 同一块屏两套动作。改法：普通态顶栏抽成 `HomeTabTopBar(tab)` 画进 `AnimatedContent` 的 content（每页各带一份），选择态/搜索态仍留槽里（它们是跨 tab 的模态状态，跟某一页滑会在切换途中消失），槽里写 `HomeTopBarMode.NORMAL -> Unit`。顶栏搬进页面后必须 `windowInsets = WindowInsets(0, 0, 0, 0)`：内容区已被 Scaffold 的 `insets` 让过状态栏，再让一次会多一条空白。

**② 播放进度改成缩略图里的进度条**。现场：进度是副标题里的文字项，而网格格根本不画副标题 —— 这一项在网格布局下等于失效。改法：`LibraryVideoThumbnail(progressMs = …)` 贴底画 3dp 条（画在选中蒙版之前），副标题删掉「已看 mm:ss / mm:ss」。历史页原本就内联了一个 `LinearProgressIndicator`（同高 3dp），于是把两者收成共用件 `ThumbnailProgressBar`（`libraryRowSubtitle` 不再吃 `progressMs`）。比例换算 `thumbnailProgressFraction`：没看过/时长不可用 → 不画。

**③ 版本行重叠**。现场：`DiagnosticRow` 是 `Row { Text(label, weight(1f)); trailing() }`，而版本值是「不带权重的等宽长串」（`0.1.0 · perf · d8dee4f 10-28 18:55 · 包 11-02 01:52`）—— 它先按自身宽度量走，把标签挤成只剩一个字、值自己再折行。改法：`VersionRow` 上下两行（标签一行、值一行占满宽），与标签互不争宽。

**④ 新建收藏夹后不定位**。现场：排序是「夹子在前、同级按加入时间倒序」→ 新建的夹永远落在当前层第一条，但列表停在中段时用户看不到它，也不知道建到哪去了。改法：计 `createdToken`，`LaunchedEffect` 里 `listState.animateScrollToItem(0)` + 复用刷新新增行那套 `newRowFlash` 闪第一行（不需要 id 通路，因为新夹必然在第一）。只有第一行闪 —— 整列都闪等于没定位。

**⑤ 刷新改下拉**。现场：入口在 ⋮ 菜单里，顶栏另画一枚转圈当反馈 —— 同一件事两个入口，且转圈在自动重查时也会亮，读起来像列表自己在动。改法：库页内容包进 `PullToRefreshBox`（M3 自带「松手才刷 / 反向退回即取消 / 过阈值才触发」），删掉菜单项与顶栏转圈；指示器只认 `gestureRefresh`（用户手势），自动重查不点亮。

**门与反向验证**：新增 `HomeShellWiringTest.tabTopBarSlidesWithItsPage` / `refreshingOnlyHappensByPullingDown` / `versionValueGetsItsOwnLine` / `watchProgressBarHasOneImplementation`、`FavoritesWiringTest.newFolderScrollsIntoViewAndFlashes`，改写 `LibraryRowTextTest.progressIsDrawnAsABarInsteadOfSubtitleText`、`HomeShellTest.theTopBarNeverDrawsARefreshSpinner`。五条反向实验各自实测变红（去掉 tab 页不透明底 / 顶栏放回槽 / 去掉 `PullToRefreshBox` / `VersionRow` 换回 `DiagnosticRow` / 去掉 `animateScrollToItem`），文件按 `md5sum` 还原一致。

**出图踩的坑**：第一版 `home-thumb-progress-390.png` 与基线 `home-list-390-md3.png` **字节完全相同** —— 进度条受「播放进度」显示项控制，而 `LibraryDisplayField.DEFAULT` 里没有它，出图装置没开这一项就等于没画。加上 `displayFields = DEFAULT + PROGRESS` 后才有条。
## 2026-11-02 续：冷启动看不见新增、高亮太快、不定位

**用户口径**（m06941/m06979）：只讨论有缓存时首次打开 app 那条；另外「列表已画出来之后的刷新 600ms 太快」「不会自动定位过去」；随后拍板「你合理的判断一下」→ 按建议落地。

**① 冷启动不亮 = 判据把"变化"定义成了"变化发生在我画出来之后"**。现场：缓存先播种（`MainActivity.kt:2768`）、真正的查询在 `onResume` 补（`MainActivity.kt:156` → `:2109`），高亮却靠 `lastContentRevision`——它用**当前**版本号初始化（`VideoLibraryTab.kt` 的 `mutableIntStateOf(state.contentRevision)`）。查询若在列表页第一次组合之前落地，`LaunchedEffect` 首跑就 `return`，一次都不亮。改法：抽纯函数 `shouldFlashNewRows(contentRevision, addedUris, lastFlashedRevision)`，**初值 -1**，只要当下有新增就必亮一次，亮完按版本号去重（切 tab 回来不重播）。抽成纯函数是为了能被机器判：源码上「用当前版本号初始化」与「用 -1 初始化」长得几乎一样，扫描判不出来。

**② 600ms 太快 = 形状问题，不只是时长**。原规格是 600ms 的 1 → 0 直线淡出，人眼能抓住的只有开头两三百毫秒。改成「线性时钟 + 纯形状函数」：时钟 1200ms 匀速 0 → 1，`newRowFlashAlpha` 给形状——亮起 120ms → 停住 600ms → 退 480ms，峰值 10% → 14%。取 1800ms 以上会被读成「选中态底色」，故封顶。

**③ 不定位 = 旧策略只覆盖"本来就在顶部"**。旧门 `refreshScrollsToTopOnlyWhenTheListWasAlreadyAtTheTop` 保证「停在中段时不抢滚动位置」，但冷启动本来就在顶部，那条策略等于什么都不做。新规则：**新增行不在屏上才滚过去**，目标是**第一条新增**在**渲染列表**（过范围白/黑名单 + 搜索之后的 `visible`）里的下标（不是 0）；在屏上就只亮不滚。文件夹总览与文件夹内部不参与且**不消费**这次新增（画的是文件夹、滚动由 `FolderContent` 托管），回到平铺列表时补亮。

**反向验证**（四条，都实测变红、`cp` 还原后 `md5sum` 一致）：

| 实验 | 红点 |
|---|---|
| `lastFlashedRevision` 初值改回 `state.contentRevision` | `HomeShellWiringTest.refreshFeedbackIsWiredToTheHostState` |
| 滚动判据改回 `firstVisibleItemIndex == 0` | `MediaActionsWiringTest.newRowsAreScrolledToOnlyWhenTheyAreOffScreen` |
| `NewRowFlashMaxAlpha` 降到 0.02 | `NewRowFlashRenderTest.midFlashTintsTheSurfaceWhileIdleRowsStayUntouched` |
| 形状函数换成直线淡出 | `RefreshMotionTest.newRowFlashShapeRisesHoldsThenFades` |

**出图**：`home-new-rows-flash-390.png` / `home-new-rows-flash-320-font200.png`（拍在停住段；`show()` 新增 `clockHoldMs` 参数，用 `mainClock.autoAdvance = false` 停住时钟，否则 `waitForIdle` 会把动画一路跑完、只剩"已退干净"那一帧）。
## 2026-11-02 续二：冷启动新增仍不亮（二次失败）＋ 收藏页删除也闪

**用户反馈**（m07206）：「还是不行啊，而且收藏夹删除也会高亮」+ 7.7s 录屏。逐帧取样（10fps，行背景 20×20 平均色）整段平直无任何偏色 → 确实一次都没亮。

**停止在"时序"这条路上继续猜**：上一版把初值改成 -1，方向对但没动**信号的生命周期**。这次换观测对象——看宿主那份集合怎么被写：`libraryAddedUris` 是「本次查询的差集」，每次重查都整份覆盖。于是只要紧跟一次"没有新增"的重查（`onResume` 的权限同步、开关切换、授权回来都会触发），它就被写成空集；列表页第一次组合晚于这一拍时，拿到的已经是空集 —— 与初值无关，永远不亮。

**改法（把信号从"每次覆盖"改成"待办"）**：宿主只在**真有新增**时覆盖 `libraryAddedUris`；清空只发生在界面真的亮过之后（新增回调 `LibraryCallbacks.onNewRowsShown()`）。界面判据退化成纯函数 `shouldFlashNewRows(addedUris, firstNewIndex)`：待播非空 + 渲染列表里能找到行。文件夹总览/文件夹内部照旧不消费。

**收藏页删除也闪**：`LaunchedEffect(createdToken, rows.firstOrNull()?.id)` 把首行 id 也当键 —— 删掉第一条时 id 变了而 `createdToken` 仍非 0，于是重跑一次、闪一下。改成只按 `createdToken` 判、用已消费的 `flashedToken` 去重，`rows.first().kind == FOLDER` 只用来等新夹真的落到列表。顺带修掉一处：`newFolderFlash` 还在用旧语义 `snapTo(1f) → animateTo(0f)`，在"时钟 0→1 + 形状函数"的新规格下会在动画**中段**亮起（正是用户看到的"删除也高亮"的观感来源），已改成 `snapTo(0f) → animateTo(1f)`。

**反向验证**（三条，都实测变红、`cp` 还原后 `md5sum` 一致）：

| 实验 | 红点 |
|---|---|
| 空重查也覆盖待播集合（改回 `libraryAddedUris = added`） | `HomeShellWiringTest.refreshFeedbackIsWiredToTheHostState` |
| 界面不消费（删掉 `callbacks.onNewRowsShown()`） | 同上 |
| 收藏页去掉 `flashedToken` 去重 | `FavoritesWiringTest.newFolderScrollsIntoViewAndFlashes` |

**仍未拿到读数的地方**：如果装上这版还是不亮，说明 `added` 本身就是空集（缓存里已经有这支视频，或查询没跑）。为此在刷新与播放两处各留了一行日志：`lib:refresh changed=… prev=… rows=… added=N`、`lib:flash n=… first=…`（还有消费时的 `lib:shown n=…`）——开「设置 → 诊断 → 运行日志」复现一次并导出，就能直接看出是"没有新增"还是"有新增但没亮"。
## 2026-11-02 续三：刷新后"在顶部也不定位"——按落位之后的布局判

**现场**（用户 15:53 录屏 12.1s，1080×2376，装在 `11-02 11:02` 包上，关于页版本行读数确认）：
在列表顶部下拉刷新，新录的视频（`Record_2026-11-02-15-53-…` 3.4MB）出现在第一行，但一帧之后整行被顶到屏幕上方只露下半截，
列表既没对齐到它、也没回到顶部。逐帧取样：8.4s 首行还是 `10-45-1…`，9.0s 换成 `15-53-…`，10.2s 起该行上沿被切掉。

**根因**：上一版判据是"新增行不在屏上才滚"，而它读的是**换数据之前那一帧**的 `layoutInfo`。
那一刻可见区是 `[0..7]`、新增行下标 0 ⇒ 判成"在屏上、不用滚"。
但 `LazyColumn` 带 `key`，数据一变会按 key **锚住旧首行**，新行被插到视口上方 —— 于是谁也没把列表对回去。

**改法**：两读。等帧之前读 `atTop()`（旧布局 = 用户当时的位置），`repeat(2) { withFrameNanos { } }` 之后读
`visibleIndexes()`（新布局），判据 `wasAtTop || firstNew !in visibleIndexes()`，滚动统一 `animateScrollToItem(firstNew, scrollOffset = 0)`。
"本来在顶部 → 一定对齐"正是用户这次要的；"停在中段 → 只在不在屏上时滚"保留上一版的取舍。

**门**：`MediaActionsWiringTest.newRowsAreRevealedAfterTheLayoutSettles`（断言两读顺序、`repeat(2) { withFrameNanos { } }`
必须早于判据、`atTop()` 必须早于等帧、两档状态对象都接上）。反向实验：删掉等帧那一行 → 红。
顺带发现这条门原来拿 `LaunchedEffect(state.contentRevision, state.addedUris)` 当锚点，键在 v3 改过之后锚点失效
（`substringAfter` 找不到就返回原串，门等于在整份文件里搜），已改成 `LaunchedEffect(state.addedUris)`。
## 2026-11-02 续四：新增行改「静态上色到用户滚动」+ 定位改用「手势滚动记录」

**真机现场**（20:24 录屏，1080×2376，装的是 `· 包 11-02 16:13`）：下拉刷新后新行 `Record_2026-11-02-20-24-…`
在 7.08s 只露出下半截（`2.0MB · 62fps · 1080×2376` 那行可见、片名在屏外），7.14s 才被用户手动划上来；
整段没有任何着色（新行右侧底色 6.95→9.10s 恒为 `252,245,245`，14% 主色应有的 `222,228,219` 一次都没出现）。

**根因一（定位）**：判断「本来在不在顶部」用的是 `atTop()` 现读 `layoutInfo`，但这段代码跑在**新数据落位之后**。
`LazyColumn` 带 `key` 会把旧首行锚住 = 新行被插到视口上方半行，此时首项 offset 为负 → `atTop()` 判 false，
而「新增行在不在屏上」判 true（露半截也算在屏上）→ 两个条件都不成立 → 不滚。
改法：`listAtTop` / `gridAtTop` 由 `snapshotFlow` 只在 `isScrollInProgress` 时更新（用户手势留下的读数），
定位判据改用这份记录；自己发起的滚动置 `autoScrolling` 以免被当成用户滚动。

**根因二（着色）**：`rowFlash` 是 1200ms 一次性动画，且 `newRowFlashAlpha` 在进度 0 与 1 两端都返回 0 ——
用户没盯住那一秒就什么都看不到。离线探针（挂真 `VideoLibraryTab`，先空集再置 `addedUris`）读到
`consumedAtEnd=1`（effect 整条跑完），另一个探针直接挂两个 `LibraryVideoRow` 比像素
（`flash = { 0.4f }` → `232,223,242`；`flash = null` → `253,247,255`）证明绘制链本身正常。
故不再赌时机：新增行改传 `NewRowFlashHoldProgress` **静态上色**，直到用户自己滚动列表才由
`onNewRowsShown()` 消费掉（两档列表各一个收集器）。

**门**：`HomeShellWiringTest.refreshFeedbackIsWiredToTheHostState`（静态着色 + 消费点两处 + 反判 `rowFlash.animateTo(` 已删）、
`MediaActionsWiringTest.newRowsAreRevealedAfterTheLayoutSettles`（`wasAtTop` 取自记录 + `autoScrolling` 两处）。
反向实验：`val wasAtTop = true` → 红「「本来在顶部」必须取自手势滚动留下的记录」；
`newRowFlashAlpha = { 0f }` → 红「新增行必须静态着色」。
## 2026-11-02 续五：取消选中时页面跳动 + 收藏新建夹的定位与着色

**真机现场**（用户 2026-11-02）：①退出选择态时「标题下移又恢复」；②新建收藏夹「没有高亮也没有定位」。

**跳动根因**：顶栏三形态原来包在 `Scaffold(topBar)` 里的 `Crossfade` 中。普通态的画在**页面里**（乙方案，
随 tab 整屏横移），选择/搜索态画在**槽里**。退出选择态时 `topBarMode` 立刻变 NORMAL，槽里的选择态还要淡出 180ms，
这期间两层同时在场、槽高仍在 → 页面被顶下去一整个顶栏高度，淡出结束再弹回来。
改法：跨层切换改直接 `when (topBarMode)` 瞬时切（同层模态态之间才谈得上过渡）。
门：`HomeShellWiringTest.contentSwitchesUseTheSharedFadeSpecAndRespectReducedMotion` 现在断言
`label = "homeTopBar"` 出现 **0** 次、且 `rememberContentSwitchSpec()` 从四处降到三处。反向实验：把 Crossfade 塞回去 → 红。

**收藏新建夹根因**：高亮沿用一次性动画（`snapTo(0f)` → `animateTo(1f, newRowFlashSpec)`），
与库页新增行是同一个毛病 —— 要求用户恰好在那一秒看屏幕；且动画两端 alpha 都为 0，没盯住就等于没反馈。
改法：与库页统一成**静态着色**（`NewRowFlashHoldProgress`），着色留到用户自己滚动列表才由
`snapshotFlow { listState.isScrollInProgress }` 清掉；自己那次 `animateScrollToItem(0)` 用 `autoScrolling` 排除，
否则刚滚完就把着色清掉。门：`FavoritesWiringTest.newFolderScrollsIntoViewAndFlashes` 改判静态着色 + 滚动清空。
反向实验：着色改回 `0f` → 红。
## 2026-11-03 续七：收藏新建夹按 id 定位（不再假定排第一）

用户拍板「先按 B 做」：`FavoriteCallbacks.onAddFolder` 从 `-> Unit` 改成 `-> Long`（回传新夹 id），
`MainActivity.addFavoriteFolder` 把 `FavoriteStore.addFolder` 的返回值透出去，`FavoritesTab` 记 `createdFolderId`，
`FavoriteLevel` 用 `rows.indexOfFirst { it.id == targetId }` 取**真实下标**再 `animateScrollToItem(index, scrollOffset = 0)`，
着色按 id 命中该行（`highlightedId`），等一帧让新行落位后再滚（与库页同一套时序）。
门：`FavoritesWiringTest.newFolderScrollsIntoViewAndFlashes` 现在判 id 通路 + 真实下标 + 静态着色 + 滚动清空；
反向实验：把滚动的目标改回 `0` → 红「按 id 找它在当前层的真实下标」。
运行日志补 `fav:flash token=… rows=… index=…`，用于真机区分「effect 没跑」与「跑了但没画出来」。
## 2026-11-03 续九：新增行着色改成「有操作就收 / 最多 3 秒」

**背景**：着色从「一次性闪光」改成「静态保持」是为了让用户看得见，但保持条件是「用户滚动列表」——
于是打开后什么都不做，那一屏就一直泛着 14% 主色，读起来像选中态（用户 2026-11-03 报障并拍板改法）。

**改法**：两页同一套收起口径 ——
①**任何按下**即收：`Modifier.pointerInput { awaitPointerEventScope { awaitPointerEvent(PointerEventPass.Initial) } }`
（Initial 段只观察、不消费，不影响行点击与下拉刷新）；
②**满 3 秒**兜底：`LaunchedEffect(addedUris) { delay(NewRowHighlightTimeoutMs); if (非空) onNewRowsShown() }`（收藏页对 `highlightedId` 同理）。
常量只留一处：`Motion.kt` 的 `NewRowHighlightTimeoutMs = 3_000L`。

**门**：`HomeShellWiringTest.newRowHighlightIsDismissedByAnyActionOrTimeout`（两页都要有 `delay(NewRowHighlightTimeoutMs)`
与 `PointerEventPass.Initial` + `PointerEventType.Press`，常量必须是 3_000L）；
`refreshFeedbackIsWiredToTheHostState` 里原先「消费点恰好 2 处」收紧成 `>= 2`（滚动两档），新增的两处收起由前者单独钉。
反向实验：删掉库页的 `delay(...)` → 实测红「VideoLibraryTab.kt 的着色必须 3 秒后自动收起」，`cp` 还原后 `md5sum` 一致。
## 2026-11-04 删除视频改成「乐观移除 + 3.5 秒撤销窗口」

**报障**：用户「删除视频不能先在视频库移除吗，现在有延迟」。

**现场（改前链路）**：`HomeScreen` 确认框 → `leaveSelection()` → `onDeleteVideos` → `deleteVideosWithoutPrompt` 在 IO 线程删文件 → **成功后才** `refreshLibrary()`（MediaStore + 文件系统扫描）→ `libraryVideos = rows` 列表才换。也就是说「点确认」到「行消失」之间，界面完全没有反馈；`requestDeleteVideos` 的注释里还写着「本地不做乐观删除：重查一遍媒体库才算数」——延迟是那条设计决定的直接后果。两条分支（直接删 / 系统删除请求）都一样。

**决定**（用户拍板「乙」）：确认后**立刻**摘行 + 底部给可撤销的提示，3.5 秒窗口过后才真删；删成功只做静默对账（不亮转圈）。

**落码**：新增 `app/src/main/java/com/guanlan/compare/media/library/VideoDeletion.kt`（`VideoDeleteNotice(count, token)`、`withoutUris`、`restoreVideoRows`）；`MainActivity` 里 `requestDeleteVideos` 改为「暂存 + 乐观移除 + `delay(UndoPlaceholderWindowMs)` 后 `commitStagedVideoDeletion()`」，新增 `undoStagedVideoDeletion()`、`performVideoDeletion()`（原分档逻辑）、失败/系统框取消都 `restoreVideoRows`；`refreshLibrary(showIndicator: Boolean = true)`（后台对账不亮指示器），骨架条件收紧成「首次加载」（`libraryVideos.isEmpty() && !libraryLoaded`，删空后不再闪骨架）；`HomeScreen` 新增 `videoDeleteNotice` / `onUndoVideoDelete` 两个**无默认值**形参 + `LaunchedEffect(videoDeleteNotice?.token)` 的 Indefinite Snackbar（`actionLabel = "撤销"`）。

**反向验证**（五条，全部实测红，`cp` 还原后 `md5sum` 一致）：去掉乐观移除 →「删除确认后必须先把行从列表里摘掉」；`delay(UndoPlaceholderWindowMs)` → `delay(0L)` → 同门变红（窗口常量断言）；撤销不还原行 →「撤销必须按原位插回」；`restoreVideoRows` 改成追加 → `VideoDeletionTest.restorePutsRowsBackAtTheirOriginalIndexes` 红；提示动作改「确定」→ 提示门红。

**门**：`VideoDeletionWiringTest`（5 例：顺序 / 窗口后才真删 / 撤销还原 / 失败与取消还原 + 静默对账 / 提示接线）、`VideoDeletionTest`（4 例：只摘目标、插回原位、不重复插、末尾插入）。

**出图**：`home-delete-undo-390.png`（行已消失、提示条挂「已删除 2 个视频 · 撤销」）、`home-delete-undo-320-font200.png`（320dp + 200% + 两位数条数，提示与「撤销」仍单行不溢出）。
## 2026-11-04 收藏夹的文件夹图标放大到与影片图标同尺寸（44dp）

**报障**：用户「收藏夹的文件图标改成和影片大小一样」。

**现场**：`FavoritesTab.FolderBadge` 的 `Icon(Icons.Default.Folder, …)` 是 `Modifier.size(28.dp)`；同一列里失联行用共用件 `LostMediaBadge`，影片图标是 `LostMediaIconSize` = 44dp（2026-10-31 用户选定）。两枚图标并排差一圈。

**决定**：文件夹图标直接用 `LostMediaIconSize`，尺寸只留那一处定义，不另起常量。

**落码**：`app/src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt` 的 `FolderBadge` 改 `Modifier.size(LostMediaIconSize)`，KDoc 记下 24dp → 28dp → 44dp 的由来。

**反向验证**：改回 `Modifier.size(28.dp)` → `FavoritesWiringTest.folderBadgeIconIsAsBigAsTheLostMediaIcon` 实测红（「文件夹图标必须与失联占位的影片图标同尺寸」），`cp` 还原后 `md5sum` 一致。

**出图**：`home-favorites-390.png` / `home-favorites-320-font200.png` 目视两枚图标等大、320dp+200% 不溢出。
## 2026-11-05 播放页：画中画回顶栏右上角，右下角补齐参考实现的 旋转 / 播放列表 / 倍速

**需求**（用户原话，m00956）：「pip放右上角，右下角完整按照Only Player的功能实现」——上一轮把画中画塞进了底栏右端角落组，而参考实现的角落组是 `DefaultBottomRightControls = [ROTATE, PLAYLIST, PLAYBACK_SPEED]` 三枚真功能。

**参考实现实测**：`ui/PlayerControlBindings.kt` 把 `ROTATE` 绑 `Execute(onRotate)`、`PLAYLIST` 绑 `OpenPanel(MenuRoute.Playlist)`、`PLAYBACK_SPEED` 绑 `OpenPanel(MenuRoute.PlaybackSpeed)`，菜单磁贴与角落按钮**共用同一份绑定**；`isAvailable=false` 整枚不渲染、`isEnabled=false` 渲染但点不动。旋转是「按当前屏幕方向取反」（`state/RotationState.kt` 的 `rotate()`，不写方向偏好）。播放列表是一列「序号 + 片名」，当前项高亮、打开时滚到当前项、点行走 `seekToItem`。倍速页是步进键 + 大号数值 + 滑杆 + 十枚预设 chip + 「跳过静音」开关。三者在参考里都是同一个浮动卡片的子页，带返回键回根菜单。

**决定**：
- 画中画挪回顶栏（片名之后、「更多」之前）；角落组三枚 = 旋转 / 播放列表 / 倍速，都是真功能。
- 卡片升级成**有路由的容器** `PlayerPanel`（`Menu / Playlist / PlaybackSpeed`），关闭时内容停在最后那一页播完退场（照参考的 `lastVisibleRoute`，否则关卡片会先闪回菜单）；`PlayerMoreMenu.kt` 只留菜单页内容 `PlayerMenuContent`。
- 播放列表的数据源用宿主已冻结的 `playerQueue`（最近播放快照），**不给删除与拖动重排**：参考那份是它自己的播放队列，我们这份是历史快照，删了就是删历史。
- 倍速页不搬「跳过静音」：`setSkipSilenceEnabled` 在 `androidx.media3.common.Player` 接口上不存在（`javap` 核实 1.11.1 只有 `setPlaybackSpeed`/`setVolume`/`COMMAND_SET_SPEED_AND_PITCH`），本页拿的是跨进程 `MediaController`，够不到 `ExoPlayer` 独有方法。

**落码**：新文件 `app/src/main/java/com/guanlan/compare/feature/player/PlayerPanel.kt`（`PlayerPanelRoute`、`PlayerPlaylist`/`PlayerPlaylistItem`、`PlayerPanel`、`PlayerPanelCard`、`PlayerPanelHeader`、`PlayerPlaylistContent`、`PlayerSpeedContent` + 全部常量）；`PlayerMoreMenu.kt` 退成菜单页内容；`PlayerScreen.kt`（`moreMenuOpen` → `panelRoute`、新增 `playbackSpeed` state 并把它接进倍速唯一出口 `setPlaybackSpeed(if (holdActive) holdSpeed else playbackSpeed)`、强制形参 `playlist`/`onRotate`、顶栏加画中画、角落组换三枚）；`MainActivity.kt`（调用点给 `playlist` 与 `onRotate`，旋转直接改 `requestedOrientation`、不碰方向偏好）。

**门**：`PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage`（旋转真回调、播放列表页打开、点另一支真回调）、`PlayerScreenTest.speedPageChangesThePlaybackSpeedAndGoesBack`（点 2.0× 后大号数值与 chip 都变、返回键回根菜单）、`PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`（三枚 40dp、与播放键同行、左到右次序 旋转→播放列表→倍速、贴右 ≤12dp，且画中画回到顶栏）、`PlayerWiringTest.theIconGroupsSitInTheReferenceSlots`（三枚角落图标 + 三个 contentDescription）、`PlayerWiringTest.gestureLayerIsWiredAndKeepsSingleSourcesOfTruth`（倍速出口只有一处，断言串随 `playbackSpeed` 更新）。

**反向验证（四条，全部实测红，`cp` 还原后 md5 一致）**：旋转键 `onClick` 置空 → `PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage` 红；播放列表行 `clickable` 置空 → 同一门红；倍速 chip `onClick` 置空 → `PlayerScreenTest.speedPageChangesThePlaybackSpeedAndGoesBack` 红；角落组删掉倍速那枚 → `PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight` 红。

**出图**：`player-playlist-390.png`（序号 + 片名两行 + 当前项高亮与播放图标）、`player-speed-390.png`、`player-speed-844-landscape.png`（卡片贴右占 45% 宽）、`player-speed-320-font200.png`（200% 字阶下内容超出 45% 高度、卡片内滚动）、`player-preparing-390.png`（顶栏三枚触点 + 底栏右下三枚角落控件的新形态）。

**踩坑**：① 次序断言初版写成「左缘递减」，实测「播放列表 232dp」直接红——左到右是**递增**，改成 `left > previousLeft`；② 倍速 chip 的选中判据初版比格式化字符串（`speedText(speed) == speedText(preset)`），改成「百分之一为单位的整数」相等，免得格式化四舍五入把两档判成同一档。
## 2026-11-05 播放列表行补缩略图 + 方向图标换成「设备换方向」

**需求**（用户原话，m01270）：「播放列表怎么没有视频的缩略图，横竖屏的图标换一个，这个看着不像」——两件事：播放列表页从只有文字变成带图的行；角落组那枚方向键换成参考那种图形。

**参考实现实测**：`AppIcons.Rotation = MingCuteRotation`（`core/ui/.../designsystem/MingCuteRotation.kt`）画的是**一横一竖两块圆角矩形 + 右上角一支小箭头**，语义标签 `R.string.screen_rotation` —— 是「设备换方向」，不是我们原来用的圆环箭头 `Icons.Outlined.RotateRight`（那看着像「刷新」）。参考自己的播放列表（`ui/PlaylistView.kt`）**没有缩略图**，只有序号 + 片名 —— 所以这一项是按我们的界面口径加的，不是照抄参考。

**决定**：
- 方向键换 `Icons.Outlined.ScreenRotation`（最近似的 Material Outlined 图形，与其余图标同一套）。
- 播放列表行首加 **64×36 缩略图**（16:9，`shapes.small` 圆角），序号列**撤掉**（缩略图自带辨识度，再塞序号会把片名挤到两行还放不下）。
- 取图统一到**一个入口** `loadVideoThumbnail(context, uri)`（`media/library/LibraryThumbnailCache.kt`）：`loadLibraryThumbnail`（内嵌封面优先 → 系统缩略图）→ 取不到再 `VideoThumbnailReader.read` 抓帧并回填 `LibraryThumbnailCache`。原因：列表里的行有两种 URI —— 库点开的是 MediaStore（系统缩略图够用），「导入…」进来的是 SAF/`file:`（系统那档恒 null），只留一条路必有一类永远是占位图标。历史播放原来自己拼过这两路，本次一并收到这个入口（它额外写的那层 `ThumbnailCache` 保留，读回路径不变）。

**落码**：`PlayerPanel.kt`（`PlayerPlaylistItem` 加 `uri: Uri`；新增 `PlaylistThumbnail`，64×36 + `Icons.Outlined.Movie` 占位 + `testTag("播放列表缩略图")`；行距 4dp → 2dp，行内竖向 padding 10dp）；`PlayerScreen.kt`（`RotateRight` → `ScreenRotation`）；`LibraryThumbnailCache.kt`（新增 `loadVideoThumbnail`）；`HistoryVideoList.kt`（改调共用入口，删掉重复的两路兜底与两个 coroutine import）；`MainActivity.kt`（`playlist` 的 items 带上 `request.uri`）。

**门**：`PlayerScreenTest.cornerControlsTriggerRotateAndOpenThePlaylistPage` 里加「每行一枚缩略图」的计数断言（`onAllNodesWithTag("播放列表缩略图", useUnmergedTree = true)` 恰好 = 行数）；`PlayerWiringTest.theIconGroupsSitInTheReferenceSlots` 的图标串改判 `Icons.Outlined.ScreenRotation`。

**反向验证**：删掉 `PlaylistThumbnail(uri = item.uri)` 那一行 → 上面的计数门实测红（`expected:<2> but was:<0>`），`cp` 还原后 md5 与改动版一致。

**踩坑**：行本身是可点击节点，子树语义被合并 —— `onAllNodesWithTag` 不传 `useUnmergedTree = true` 会拿到 0 个，看着像「缩略图根本没画」。

**出图**：`player-playlist-390.png`（三支：缩略图 + 片名两行，当前支高亮 + 播放图标；Robolectric 里没有真实媒体，故显示占位影片图标）、`player-preparing-390.png`（角落组第一枚已换成 `ScreenRotation`）。
## 2026-11-05 播放列表升级成播放器真队列（✕ 出队 + 长按重排）+ 返回键换 MD3 无圈箭头

**起因**（用户原话）：m01683「1乙 2 先评判一下Only Player的ui设计，再说复刻」、m01700「片名 2 行，分辨率不要了，其他的复刻过来」、m01718「都要。被oom的原因还不是能避免吗？」、m01743「1不写盘 2动  改好了再用 systemd-run --scope 跑一次交付构建做验证」。

**为什么旧实现注定做不了删除与重排**：此前播放页只持一个 `MediaController`，队列是宿主里「最近播放快照冻结」的那份 `playerQueue`，播放器里只有**一条** `MediaItem`；点播放列表的另一支是重新 `openSingleVideo`（拆播放器再连一次）。在这种结构上画 ✕ 与拖动只能是界面层的假动作：删掉的行下次进页面又回来，拖完的位置对播放器毫无影响。

**口径**：队列的真相搬进播放器 —— 进页时 `controller.setMediaItems(queue.map { playerMediaItem(...) }, startIndex, 0L)`，此后换片 `seekToDefaultPosition(i)`、出队 `removeMediaItem(i)`、重排 `moveMediaItem(from, to)`、上一支/下一支 `seekToPreviousMediaItem()/seekToNextMediaItem()`；`playerQueue` 降级成镜像，由 `onTimelineChanged` / `onMediaItemTransition` 经 `syncPlayerQueue(player)` 抄回。`onMediaItemTransition` 里同步更新 `playerRequest`（进度回写按当前项、`mediaId = uri`）并重读元数据 → 重新转向、重算 PiP、重发滤镜命令。**不写盘**（用户指定）：`closeSingleVideo` 与 `teardownPlayerInstance` 都 `clearMediaItems()`，退出即清空。

**视觉照参考的七点、按用户砍掉分辨率**：标题带计量「正在播放 · N 项」；缩略图 96dp 宽 16:10（原 64×36）；右下时长角标；当前项中央 26dp 半透明播放圈 + 片名 SemiBold；片名两行（原来两行、参考三行，用户定两行）；行尾 ✕ **仅当队列 >1 项**；打开时滚到当前项。

**重排落点**：`playlistDropIndex(from, dragY, itemHeights)`，判据是**中心距离最近**（「纵向范围相交」分不出「还在原行」与「已越过」），没量到高度的行用已量行平均值兜底。

**返回键**：用户问「返回按钮是 md3 的样式吗」→ 我们此前用的是 `Icons.Outlined.ArrowCircleLeft`（圆圈箭头），那是参考实现自家 MingCute 的 `MingCuteArrowLeftCircle`，不是 MD3。选「只换图形」：`Icons.AutoMirrored.Outlined.ArrowBack`，触区仍 40dp（320dp×200% 那一排要排得下）。注意 `ArrowCircleLeft` 同时是面板子页「返回菜单」的图标，那枚保持不动。

**坑**：media3 的 `Player` 没有 `seekToMediaItem`（编译报 `Unresolved reference`），换片是 `seekToDefaultPosition(i)`；`onAllNodesWithContentDescription` 是 `androidx.compose.ui.test` 的顶层扩展，不是 rule 的成员（与 `onNode` 相反），漏 import 编译不过；行是可点击节点会合并子树语义，找缩略图/✕ 必须 `useUnmergedTree = true`。
## 2026-11-06 播放列表三处返工：卡片返回键换 MD3、计量放大、缩略图跟着删行走

**报障**（用户原话）：「返回按键用md3样式，"30项"该大一些，删除播放列表的视频缩略图不会更新的」——附真机截图，卡片标题行左侧仍是圆圈箭头、右侧「30 项」是脚注大小。

**缩略图那条是真 bug**（不是观感）：`PlaylistThumbnail` 用的是 `produceState<Bitmap?>(initialValue = LibraryThumbnailCache.get(key), key)`。`produceState` 的实现是 `remember { mutableStateOf(initialValue) }` + `LaunchedEffect(key)`——key 变了只重启 producer，**状态对象还是原来那个**，块内 `if (value == null)` 看到的是上一支的图，于是什么都不做。列表又是 `itemsIndexed` 没有 key，删掉一行后同一个槽位换成了另一支视频，行状态被复用 → 下面每一行都顶着前一行的缩略图，标题却是新的。修法：`remember(key) { mutableStateOf(LibraryThumbnailCache.get(key)) }` + `LaunchedEffect(key)`，状态跟着 uri 重建。

**另外两处**：卡片返回键 `Icons.Outlined.ArrowCircleLeft` → `Icons.AutoMirrored.Outlined.ArrowBack`（与播放页顶栏同一枚，圆圈箭头是参考实现自家 MingCute 的图形）；计量 `labelMedium` → `titleMedium`（280dp 卡片里 12sp 读起来像脚注）。

**门**：`PlayerWiringTest.thePanelBackButtonIsMd3AndThumbnailsAreKeyedByUri`——后半条钉住 `remember(key)`/`LaunchedEffect(key)` 且不许再出现 `produceState<`。这类「图是哪一支的」出图看不出来、Robolectric 也取不到 Bitmap 内容，只能钉写法。

**反向验证**：把 `remember(key)` 改回 `remember` → 该门实测红；`cp` 还原后 `PlayerPanel.kt` md5 见交付记录。
## 2026-11-06 播放列表：子页返回直接关卡片、删行不再被拉回、删行带动画

**报障原话**：「播放列表返回按钮怎么是回到更多页面，还有删除播放列表视频在非首位时，会被拉回首位，给删除增加动画」。

**三件事的根因**

| 问题 | 根因 |
|---|---|
| 子页返回落到「更多」页 | 照抄了参考实现的 `FloatingPlayerPanel` 路由纪律（子页返回键回根菜单）。参考实现里根菜单是用户的主入口，回菜单算「上一级」；但在我们这里用户是**从画面直达播放列表**的，回菜单等于凭空多出一层 |
| 删一行列表跳回正在播的那一行 | 打开时的自动滚动写成 `LaunchedEffect(playlist.items.size)`。删行让 `size` 变，效果重启，`scrollToItem(当前项)` 又跑了一遍 —— 用户手在第 7 行，列表自己跳回正在播的第 3 行 |
| 删行是瞬间塌掉 | 行没有 key、也没有 `animateItem`：`itemsIndexed` 默认按 index 认行，删完中间一行，后面每行的内容都往前挪一格，观感是「整块换掉」而不是「一行抽走」 |

**改法**：`PlayerPanel` 去掉 `onBack` 形参，子页箭头与系统返回一律 `onDismiss`（contentDescription 改「关闭卡片」）；滚动定位改 `LaunchedEffect(Unit)`；行加 `key = { _, item -> item.uri.toString() }` 与 `Modifier.animateItem()`。

**门**：`PlayerScreenTest.removingARowKeepsTheScrollPosition`（10 支、正在播的放在第 3 支、滚到第 10 支删掉，断言第 9 支仍可见且第 3 支不在组合里）+ `PlayerScreenTest.speedPageChangesThePlaybackSpeedAndGoesBack` 末段（返回后卡片整张消失、且不出现「更多」）+ `PlayerWiringTest.thePanelBackButtonIsMd3AndThumbnailsAreKeyedByUri` 新加四条源码断言（`onBack = if (shown == PlayerPanelRoute.Menu) null else onDismiss`、无 `onBack: () -> Unit`、`key = { _, item -> item.uri.toString() }`、`.animateItem()`、无 `LaunchedEffect(playlist.items.size)`）。

**反向验证与一次假绿**：把 `LaunchedEffect(Unit)` 改回 `items.size` → 门**第一次仍绿**：装置里正在播的是第 1 支，`if (current > 0)` 不成立，旧代码本来也不会滚。把正在播的挪到第 3 支、行数加到 10 支之后同一改动才红。教训记在门注释里：**滚动类断言必须让「该滚」与「不该滚」两态都成立**，否则测的是「没滚」这件事本身。

**出图**：`player-playlist-390.png` 重录（行 key 变化后缩略图不再串位）。
## 2026-11-06 播放列表排序不合理：队列来源从「最近播放」换成「眼前那份列表」

**报障原话**：「播放列表的排序不合理。先讨论」。讨论后用户拍板（原话）「选b，其他你推荐」——采方案 B「所见即队列」，其余四项按推荐定：排序键跟随来源列表当前排序、筛选/搜索按所见结果、走到末尾停住不接最近播放、删除/重排在本进程内记住。

**根因不是排序键选错，是数据源选错**：队列一直来自 `recentPlayerRequests`（`RecentVideoStore.loadAll()` 按 `lastPlayedAtMs` 倒序、上限 30 条）。于是

| 症状 | 由来 |
|---|---|
| 刚点开一支，「上一支」恒灰 | 当前这支就是 recent[0]，`hasPrevious = index > 0` 不成立 |
| 「下一支」翻到的是上个礼拜看的片子 | recent 是「看过的顺序」，与眼前这批视频的排列无关 |
| 顺序与库里看到的对不上 | 库里按名称/时间排，队列按播放时间排 |
| 队列里塞着 30 支跨文件夹的无关视频 | 来源是全应用历史，不是当前文件夹 |

**为什么选 B 而不是「只修顺序」**：项目库的可见列表本身已经是「按文件夹分组 + 用户选的排序 + 搜索/显示范围过滤」的结果，把**那份**交给队列，同文件夹相邻的效果自然就有了，不必另写一层目录查询；收藏、最近播放各自成队列，语义一致。当时还权衡了「同文件夹队列（C）」（要另查目录、忽略当前排序与搜索）与「手动队列（D）」（要新的交互与持久化，与「不写盘」冲突）。

**落码**：`LibraryCallbacks.onOpenVideo` / `FavoriteCallbacks.onOpenVideo` 改成 `(LibraryVideo, List<LibraryVideo>) -> Unit`，三个渲染分支各交自己那份（`visible` / `treeOpenableVideos` / `folderVideos`，收藏交当前层）；宿主按 `PlayerQueueOrigin(key, items)` 收，key 取 `library:<folderPath>` / `favorites` / `recent`；`playerQueueReusable(cachedOriginKey, incoming, cachedQueue, current)` 判断能否沿用缓存（来源键相同、且这一支仍在缓存队列里），否则 `playerQueueOf(request, incoming.items)` 重建。`PlayerRequest` 顺带带上 `durationMs`（`LibraryVideo.toPlayerRequest()`），播放列表缩略图的时长角标在进页前就有数据。

**门**：`PlayerQueueTest`（三种入队 + 三种复用判定）、`PlayerWiringTest.thePlaylistQueueIsTheListTheUserWasLookingAt`（回调必须交同批可见视频、三个分支各交自己那份、宿主按来源构造、复用函数被调用）、`PlayerScreenTest.skipButtonsFollowTheQueueAndCallBack`（禁用态与真回调）。

**反向验证与一次假绿**：把库入口的 `origin = playerQueueOriginOf("library:…", siblings)` 改回 `PlayerQueueOrigin("library:…", recentPlayerRequests)` → 新门红。第一版门判的是裸串 `origin = PlayerQueueOrigin(` + `items = siblings.map { it.toPlayerRequest() }`，**改坏库入口那一条仍然绿** —— 因为收藏入口那份一模一样的代码还在，两处共用同一串，全局 `contains` 分不出坏的是哪一支。改成按 key 前缀分别判（`playerQueueOriginOf("library:` / `playerQueueOriginOf("favorites"`），并把这层映射收进 `playerQueueOriginOf(key, videos)` 一个函数，才做到「改哪一支就红哪一支」。教训与「滚动类断言要两态都成立」同类：**同构代码有两份时，源码门必须按分支分别下判据**。
## 2026-11-08 「看完跳到下一支，那一支变未看」的四段根因 + 对比页切片/整帧的双击

**报障原话**：「看完的视频跳到下一个视频后，这个视频看过的视频变成了"未看"。给对比页的切片、整帧模式使用双击手势。先讨论」。截图里三行并存：当前那支「0:05 未看」、「存在感 零 09.mp4 7:34 已看 0%」、再往下 96%/95% —— 三种读数各来自一条不同的路径，所以只修一处必然修不干净。

**四处叠加**：①进度只在「退出播放页 / 退到后台 / 每 30 秒」写盘，且写的永远是**当前这一支**；②`onMediaItemTransition`（播完自动换下一支）只重建队列、换 `playerRequest`、重读元数据，**一句进度都没写**；③播放列表的「已看 x%」是进页那一刻用首页「最近播放」快照算好的 map，会话内不重算；④`playlistMetaText` 见到 `progressMs > 0` 就写「已看 N%」，0.4% 四舍五入成「已看 0%」。只有当前这一支的读数是活的（它取 `max(旧值, 实时位置)`），所以「一边看它一边变、跳走就归零」。

**选定**（用户原话「1 甲 + 未看 <1% + 已看完、2 甲 + 中央胶囊」）：甲 = 宿主建**会话内实时进度表**、不换来换去地读盘；文案加「未看 / 已看完」两档；双击直接接在既有的 `detectTapGestures` 上，提示用播放页那颗中央胶囊。

**落码**：`feature/player/PlaybackProgress.kt` 三个纯口径（`liveProgressToRecord` 尾部 1 秒内记满、`mergedProgressMs` 只增不减、`watchedLabel` 三档）；`MainActivity.livePlaybackProgressByUri`（`mutableStateMapOf`，读它就是读 Compose 状态，进度变了列表当场重组）；`MainActivityPlayer` 里与 30 秒回写**分开**的第二条协程每秒采样（只喂内存表），`onMediaItemTransition` 前把上一支落盘、`onPlaybackStateChanged(STATE_ENDED)` 记满并落盘。

**为什么两条路径不能合并**：采样要 1 秒一次才有「当场」的手感，而 `RecentVideoStore.record` 每次都全量重放 —— 跟着采样走等于每秒写一次盘；反过来只靠落盘，播完换下一支那条路径永远补不上。所以「显示」和「持久化」各走各的。

**双击那一侧**：`CroppedComparisonSurface` 原本只有 `detectTapGestures { onTap }`，新增 `onDoubleTap` 后单击要等双击窗口（约 300ms）——这是「甲」的已知代价，用户接受；换来的是与滚动/同屏完全相同的语义（左/右 1/3 进退、中 1/3 播放暂停、都受设置页开关控制）。同步档的 `onSourceSeekCommit` 以**被点这一路**为锚换算整条逻辑轴，所以只给这一路发起不破同步。

**踩坑（两处都是「同一份形态有两处使用者」带来的）**：
- 胶囊样式原先写在 `PlayerScreen` 里，给对比页复用时抽成 `PlayPauseCapsule`（形态 + 计时一起搬），于是 `PlayerWiringTest` 里那两条「胶囊 600ms」「收尾计时」的字符串断言跟着搬去新文件 —— 断言写在旧文件上会恒假，看起来像「门还绿着」，实际测的是空气。
- 双击一落进裁剪刀，`CroppedPaneControlsTest` **十个用例一起红**：它们的 `tapZone()` 只 `waitForIdle()`，不推进虚拟时钟，`onTap` 永远等不到。这正是「单击被推迟」这一代价的实测证据；修法是 helper 里 `mainClock.advanceTimeBy(1_000L)`，不是把双击挪去别处。

**门**：`PlaybackProgressTest`（采样值/尾部记满/只增不减/三档文案/时长未知不画）、`PlayerScreenTest.finishedRowsReadAsWatchedThroughAndTinyProgressReadsAsUnwatched`（「1.0GB · 已看完」与「1.0GB · 未看」并存，且全文不许出现「已看 100%」「已看 0%」）、`PlayerWiringTest.theLiveProgressFeedsThePlaylistAndSurvivesTheItemSwitch`（四段接线）、`PlayerWiringTest.theCroppedPanesAnswerDoubleTapsWithTheSharedCapsule`（甲乙分界：接在既有 `detectTapGestures` 上、不另起 `pointerInput`、不自己再造一份胶囊）。

**反向验证**（`cp` 还原并核 md5）：把「≥99.5% → 已看完」改成 `false ->` → `finishedRowsReadAsWatched…` 红；把 `progressMs = mergedProgressMs(...)` 改回只读快照 → `theLiveProgressFeeds…` 红；删掉 `onDoubleTap` 整段 → `theCroppedPanesAnswerDoubleTaps…` 红。

**顺带**：`SlotStateCleanupTest` 会扫出「以 `String` 为键的容器」并要求在清理函数里处理，`livePlaybackProgressByUri` 按 URI 记读数、**刻意**不随槽位清理（换源删槽后仍要显示已看比例），已登记进该门的 `exempt` 并写明理由。
## 2026-11-08 「178 个视频都显示未看」的三条根因：体积没接线、进度只存 30 条、外部打开缺 VIEW

**报障原话**：「1-178个视频后面都显示未看啊，也都有时长」「播放列表根本就没有体积的显示」「使用其他app打开视频没有关联到本app」。

**体积为什么一列全空**：链路是 `LibraryVideo.sizeBytes` → `playerQueueOriginOf` → `PlayerRequest.sizeBytes` → `playerMediaItem` 写 `MediaMetadata.extras` → `syncPlayerQueue` 读回 → `PlayerPlaylistItem.sizeBytes` → `DisplayFormat.size`。前一次改「方案 B」时把 extras 那两段都补了、也补了门，**但库 → 队列的映射只带了 `durationMs`**，于是 `sizeBytes` 恒 0、`DisplayFormat.size(0)` 返回 null，第二行只剩进度文案。反向验证：删掉 `sizeBytes = it.sizeBytes` 一行 → `PlayerQueueTest.theOriginCarriesDurationAndSizeForThePanel` 与 `PlayerWiringTest.theFileSizeSurvivesTheLibraryToOneQueueMapping` 双双红。**教训**：一条字段要跨四五次搬运时，门只钉中间几段会漏掉最容易漏的那一段（这次是「映射」），而且漏了之后 UI 表现为「静默少一段文案」，不会报错。

**为什么 178 行全是「未看」**：`RecentVideoLibrary.LIMIT` 当时是 30，而这份记录同时充当**播放进度的唯一来源**；180 项的文件夹里只有最近 30 支可能有记录，其余 148 支永远落在「没看过」那一档。30 这个数是「首页最近播放一眼够点」的展示需求，不该兼任数据上限。改成 `LIMIT = 500`（存储）+ `DISPLAY_LIMIT = 30`（首页展示），两者分开。

**为什么写「未看」本身就是错的**：查了 Plex / Jellyfin / YouTube / B 站生态，主流一律把「未开始」画成**缺省**（Plex 帮助页原话：没有进度条、没有 watched 标签就代表没看过）。一屏五行里四行写着「未看」，读起来像「什么都没记住」。故 `watchedLabel` 在 <1 秒或 <1% 时返回 null（不写任何状态字），播完写「已看完」并在缩略图**右上角**打勾（右下角是时长角标）——`watchedCompleted` 与文案同源。

**外部打开为什么没反应**：manifest 只有 `SEND`/`SEND_MULTIPLE`（所以「分享」菜单里有我们），**没有 `ACTION_VIEW`**，系统「打开方式」里列不出本应用。补上 VIEW filter 后还要注意：`SEND` 那条路要求 2~4 路（`VideoSelection.canStartComparison`），单支塞进去会被挡掉，所以 VIEW 必须单独分支、直接进单视频播放页（队列来源 `external:<uri>`，只有这一支）。

**门怎么写的教训**：`manifest.contains("android.intent.action.VIEW")` 会被 `VIEW_OFF` 之类的前缀假绿（我第一次反向验证就遇上了：把 action 改成 `VIEW_OFF`，门仍然是绿的）。改成判**带引号的完整 action 名** `android:name="android.intent.action.VIEW"` 才红得起来。

**验证**：全量单测 212 类 / 1460 用例 0 失败；反向验证两条（体积映射、manifest 的 VIEW）实测红并 `cp` 还原；出图 `player-playlist-390.png` 三行分别读到「4.4GB」「1.2GB · 已看 50%」「20.0GB · 已看完」+ 右上角对勾。
## 2026-11-08 播放列表第二行改成「已看/总长」、撤掉体积列、换片改为接着上次看

**报障链路**：用户先说「打勾已看完的视频重播不会重新计算播放进度比，还有播放进度不是 1～9 的走，是会跳着走的」（上一轮已改成「跟着播放头」），随后「看完的视频改成只显示已看完+打勾」「在播放列表切换视频对于已经有观看进度的视频怎么是重新开始播放呢」「切换时会先显示总时长」。最后定口径（原话）「1甲 整个播放列表都不再显示体积 2甲 3按你的建议 4给」。

**为什么撤体积而不是「已看完 · 20.0GB」**：一列里只有看完的行缺体积，读起来像没读到；而且「这支多长」在看完后也没地方看。换成第二行只放时间读数后，「已看完」三个字 + 右上角对勾已经够用，体积这一整条链路（`PlayerRequest.sizeBytes` → `extras` → `PlayerPlaylistItem.sizeBytes`）随之删除。

**「跳着走」是两层**：①上一轮的「只增不减」让重播读数卡在旧值（已修）；②整数百分比对两小时片子是 1% = 72 秒，天生跳格 —— 时间读数把这个根因一起去掉，`watchedLabel` 的三档阈值也只剩「看完」一条判据。

**换片从头播**：全仓没有任何「读进度再 seek」的代码（`setMediaItems(…, 0L)` 与 `seekToDefaultPosition`）。改法是把三处收进一个口：`resumePositionMs` 判边界（不足 1 秒 / 已看完 / 距末尾 ≤1 秒 → 0）、`resumePositionFor` 取数（落盘快照与实时表取实时值）、`seekToQueueItem` 定位（点行、上一支、下一支共用）。外部 `ACTION_VIEW` 递来的单支不续播：用户从别的 app 点开一支视频，意图是「现在看这个」。

**「切换时先显示总时长」是漏了清零**：`positionMs` 每 500ms 才轮询一次，换片瞬间新行会先顶着上一支的位置渲染一拍；此时若按「进度 <1 秒 → 只给总长」判，正在播的那一行看起来与「没看过」完全一样。两手都改：`onMediaItemTransition` 里清零 `positionMs`/`durationMs`，且**正在播的行恒给「已看/总长」**（含 `0:00/16:08`）。`DisplayFormat.duration(0)` 返回 null，所以「已看」那段要兜 `0:00` —— 少了这个兜底，同一行又退化成只写总长（测试第一次就红在这里）。

**门**：`PlaybackProgressTest.theCurrentRowAlwaysShowsWatchedOverTotal` / `theResumePositionSkipsTheStartAndTheEnd`、`PlayerScreenTest.playlistRowsShowTimeAndDropTheSizeColumn` / `finishedRowsReadAsWatchedThroughWithTheCheckmark` / `theResumeNoticeIsShownOnceAndThenCleared`、`PlayerWiringTest.theQueueResumesFromTheStoredPosition`（交队列给起始位置、三处换片走同一口、外部不续播、提示只显示一次）。反向验证两条：`startPositionMs` 改回 `0L` → 续播门红；把 `!isCurrent` 那一半条件删掉 → 当前行门红。
## 2026-11-10 播放列表面板去掉 16dp 投影

**报障**（用户原话）：「弹出播放列表开始时四周有阴影啊」。

**成因**：卡片 `Modifier.shadow(elevation = 16.dp, shape, clip = false)` 是照参考实现的 `FloatingPlayerPanel` 抄的 —— 参考那张卡**直接浮在视频上、背后没有遮罩**，所以需要投影把卡片从画面里挑出来。我们 2026-11-07 起在卡片后压了 `Scrim.Modal`（0.32），底色又是 `surface@0.96` 的近不透明，投影此时只是在卡缘多一圈暗晕：开合动画里 `scaleIn(0.96f)` 会让这圈暗晕跟着缩放，开头那几帧最显眼（那时卡片还在 `fadeIn`、半透明，暗晕却已经在）。

**改法**：删掉 `.shadow(...)` 与 `PlayerPanelElevation` 常量，分层交给「0.32 遮罩 + `surface@0.96` 底 + 1dp `onSurface@0.1` 描边」。出图 `player-playlist-390.png` 复核：卡缘干净，行内容与角标不受影响。

**判据写进 `docs/rules-player.md`**：面板形态那一条改成「圆角 28dp、**无投影**」，并写明不要回到 `shadow(16.dp)` 及原因。
## 2026-11-15 视频库缩略图失败可重试；时长兜底接到视频信息面板

**症状**（用户原话）：「我视频库现在有两个视频是无时长，一个是无缩略图（都能正常播放），最近的视频都是手机录屏的，为什么其他没有问题呢？」

**根因**
- 时长：`VideoLibraryQuery` 只读 `MediaStore.MediaColumns.DURATION`；录屏的文件在部分机型上这一列是空，`VolumeScanner` 那一路更是直接写死 `durationMs = 0L`。列表在 `durationMs <= 0` 时整块不画角标 —— 看起来就是「这条没有时长」，其实文件能播。
- 缩略图：三级读取（内存/磁盘缓存 → `MediaStore.loadThumbnail` → `:thumb` 进程抓帧，`GRAB_TIMEOUT_MS = 8s`）任一档失败后，`ThumbnailFailureGuard` 熔断同一 URI 的后续尝试，而 UI 把 `null` 当**终态**画成「空底 + 影片图标」——与「图还在读」长得一模一样，用户没有任何出口，只能重启应用碰运气。

**改法**
- 时长：新增 `DurationBackfill`（每支只试一次，读不到仍返回 0）+ `rememberEffectiveDurationMs`，列表角标/进度条/视频信息面板统一走它；面板的 `libraryVideoFileRows`、`averageBitrateText` 改成可传时长，避免「列表显示 1:02、点开详情是「—」」。
- 缩略图：`attempt` 进 `produceState` 的 key = 点击重跑一次读取；重试前 `VideoThumbnailReader.retry(uri)` 清熔断（不清则熔断短路，点了等于没点）。首页会话行（跨进程抓帧那一档）同样处理。

**踩到的坑（都记在这里，免得下次重犯）**
- 反向验证第一轮「删掉 attempt key 门仍绿」：因为 `finished` 当时按 `(cacheKey, attempt)` 记忆 —— 点击后 `finished` 立刻归假，「重试」自己消失，断言 `!retryShowing()` 假通过。改成只按 cacheKey 记，第二轮才红（`ComposeTimeoutException: Condition still not satisfied after 10000 ms`）。
- 「重试」文字与时长角标在 320dp + 200% 字阶下必叠：那一格缩略图只有约 110×64dp，而 200% 的角标自己就占满整格。试过挪到左上、缩成 `maxLines = 1`，都还是压着。最终定的不是藏东西，而是**换图标**：左上角在失败态由影片图标变刷新图标（固定 20dp，不随字号放大），时长角标照常画 —— 图标贴顶、角标贴底，200% 下也不相交。文字方案在这一格上从一开始就没有空间，硬塞只会二选一：要么压掉角标（等于把刚修好的「没时长」又藏回去），要么压掉重试。选择态不挂那颗图标的可读名与点击（点这一格是勾选，不是重读），勾选 ✓ 在正中，三者互不干涉（390dp 出图复核）。

**未做**：设置与 tab 之间那段整屏横移没有像素门，只能真机核（判据见 `docs/rules-ui.md`）。
