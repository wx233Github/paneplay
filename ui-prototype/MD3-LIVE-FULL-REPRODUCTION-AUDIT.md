# MD3-Live 全页面复现审计账本

> 状态：审计整理完成，尚未修改 Android 实现。
> 基准：`ui-prototype/md3-live.html`，唯一视觉与交互结构基准。
> 复现优先级：用户已拍板约束 > `md3-live.html` > 当前旧 UI > M3 默认 > AI 判断。
> 字体：字号、字重、字体族沿用 Android `Type.kt`，不迁移 HTML Typography。
> 闪烁频率：统一使用毫秒（ms），不转换成 Hz。

## 1. 使用说明

本文件把多轮审计合并成可执行账本。编号不再按审计轮次递增，同一根因只保留一条。原始轮次记录已由本文件中的证据、风险和处理方向覆盖。

| 状态 | 含义 |
|---|---|
| `CONFIRMED` | 当前代码路径已经直接证明存在问题 |
| `RESOLVED` | 已按处理方向修复并通过编译与 JVM 回归（涉及真机的项仍需 D1-D31 验收） |
| `NEEDS_TEST` | 代码存在风险，但必须用单测、UI 测试或真机行为确认 |
| `PRODUCT_DECISION` | 行为取舍需要用户拍板，不能自行改变 |
| `INTENTIONAL` | 用户已经确认保留的偏离，不作为缺陷 |

优先级只表示处理顺序，不表示所有条目都已经修复。当前文件仅是审计和实施依据，不代表 Android 已完成复现。

> 状态（2026-09-04）：A-01～A-34 全部完成（A-24 重试改走 reloadSource 统一恢复链、A-25 blocked 层改为真实换源动作、A-23 用 restorePositionJob 取消实现旧任务失效、A-32 收敛为两条显示规则、A-34 seek 预览链重挂单路）；全部涉及真机的项仍需 D1-D31 验收。

## 2. 已确认保留项

| 项 | 当前约定 |
|---|---|
| 字体 | 使用 Android 原有 `Type.kt`，不照搬 HTML 字体和字号 |
| 检查画面 | 使用真实 `SharedComparisonSurface`，不改成静态 frame-pair |
| 分析目标 | 保留 Android 的真实目标切换，不迁移 HTML 的 mock 固定目标 |
| 单路徽章 | 保留 Android 单徽章和角色分配交互，不拆成 badge + state-label |
| 单路状态 | 保留 Android 性能态表达，不强行改成 HTML 播放态标签 |
| 单路步进 | 保留视频内前进/后退按钮 |
| 单路速度 | 每路独立控制；控制面板速度仍为全局速度 |
| 单路进度 | 单路独立 seek；同步恢复时重新对齐全部路 |
| 音频 | 默认全音频，每路独立音量和静音 |
| 视频覆盖色 | 保留 Android 在真实视频上的高对比色，不直接使用 HTML 浅色 media token |
| HTML mock 数据 | 不把示例文件名、固定时长、固定 fps、固定指标数字写入 Android |
| URL 状态 | Android 使用原生状态、会话和导航，不复制 HTML URL 状态机制 |

## 3. HTML 结构基线

### 3.1 设置 Dialog

`settingsDialog()` 的契约是：标题「设置」；播放、外观、诊断、关于四组；组标题使用 primary 色；组间分隔；宽度 `min(520px, calc(100vw - 24px))`；最大高度 `88dvh`；内容滚动；底部只有右对齐「完成」。

播放组包含解码 segmented 和随选项变化的说明；外观组包含明暗 segmented、7 色四列 palette grid 和选中 check；诊断组为「崩溃报告 / 最近 1 条 / 导出」；关于组为「版本 / 开源许可 / 查看」。

### 3.2 控制面板

手机端是底部 panel，最大高度 `88dvh`，顶部 sticky header 和 `28px × 4px` 拖拽把手；宽屏是从顶部 `64px` 开始的右侧 panel，宽度 `min(400px, 45vw)`。

三组固定为同步、播放与显示、画面覆盖。布局、播放方式、闪烁频率、步进模式、步长、速度使用连续 segmented；画面覆盖的 switch 只控制覆盖层显示，不停止统计采集或改变视频网格。

### 3.3 检查页

检查页是单列无外层卡片结构：freeze-bar、frame-pair、检查方式、分析目标与 ROI、辅助指标、观察标记。检查方式为「并排 / 闪烁 / 叠加 / 擦除 / 热力图」；分析为空时在辅助指标组显示「分析当前帧」；有指标时显示指标和「重新分析」；查看像素与保存观察位于观察标记组。

### 3.4 响应式

| 状态 | HTML 契约 |
|---|---|
| 手机竖屏 | TopAppBar、横向 7 格工具条、视频纵向排列 |
| 手机短横屏 | 横屏且高度不超过 `600px`；隐藏 TopAppBar；2×2 舞台；右侧约 `68px` 纵向工具条 |
| 普通宽屏/PC | 最小宽度 `700px` 且不属于短横屏；保留 TopAppBar；横向工具条；两列视频；控制面板右侧 |
| PC 工具条 | 播放到控制靠左，spacer 将检查和布局推到右侧 |
| PC 检查页 | 仍为单列检查结构 |
| 窄屏 segmented | `max-width: 520px` 时允许分段控件换行 |

### 3.5 已确认参数决定

| 项 | 已确认方案 | 实现语义 |
|---|---|---|
| 偏移微调 | `±10ms` | 控制面板左右微调按钮每次移动 10ms，自定义输入仍保留 |
| 步长分类 | `FPS` / `s` | FPS 模式按参考路实际帧率计算单帧步进；s 模式按毫秒值执行并以秒展示 |
| 闪烁间隔 | `250ms / 500ms / 1000ms` | UI、会话和真实画面全部使用 ms，不转换成 Hz |
| 单路速度 | `0.5x / 1.0x / 1.5x / 2.0x` | 每路独立保存、恢复和应用 |
| detached | 位置独立，但接受全局播放/暂停 | 全局 seek 和 A-B 循环只作用于同步路；同步恢复重新纳入全部路 |

FPS 模式沿用现有 `FrameStepPolicy`，不把帧率错误地当作固定毫秒值。s 模式的具体快捷档位只在不改变上述分类的前提下按控制面板实现核对，不再把 HTML 的 mock 数字直接当成产品契约。

## 4. 已确认缺陷

### 4.1 P0：状态和数据正确性

| 编号 | 状态 | 范围 | 证据 | 风险 | 处理方向 |
|---|---|---|---|---|---|
| A-01 | `RESOLVED` | ROI 编辑 | `CompareScreen.kt:602` 在关闭 ROI 编辑时调用 `onRoiChange(null)` | 结束编辑会删除已保存 ROI，违反 ROI 三态契约 | 关闭编辑只改 `isRoiMode`；只有明确清除动作才删除 ROI |
| A-02 | `RESOLVED` | ROI 双击 | `VideoPane.kt:1288-1292` 双击重置缩放时调用 `onRoiChange(null)` | 普通双击缩放会静默删除 ROI | 双击只处理缩放，不触碰 ROI |
| A-03 | `RESOLVED` | ROI 保存 | `MainActivity.kt:711-715` 的 `onRoiChange` 更新内存并清空指标，但没有 `saveSession()` | ROI 在旋转、重建或返回后可能丢失 | ROI 新建、拖动和清除都即时保存 |
| A-04 | `RESOLVED` | 角色变更 | `MainActivity.kt:674-680` 的 `onRoleChange` 只更新 `sourceRoles` | 画面显示的 REF 可能与逻辑时间轴、分析目标和音频跟随路不一致 | 角色变更统一更新唯一 REF、参考路、时间轴、分析目标和音频关系 |
| A-05 | `RESOLVED` | 导入角色 | `updateImportRole()` 只处理「选择新 REF」；把唯一 REF 改成 CMP 时不会指定新 REF | 导入草稿可以提交零个 REF，之后 `referenceSource` 退回 `video-0`，角色却仍不是 REF | 禁止提交零 REF，或自动指定另一条为 REF |
| A-06 | `RESOLVED` | 参考路错误 | `onPlayerError()` 无条件 `degradedSources.add(sourceId)` | 参考路也会被剔除必须就绪集合，违反「参考路永不降级」 | 参考路错误保持阻塞错误，不进入 degraded 集合 |
| A-07 | `RESOLVED` | 单路独立播放 | `PlaybackCoordinator.playSource()` 未检查 detached；`toggleSourcePlay()` 会调用它 | 单路独立 seek 后暂停再播放，可能被重新拉回全局逻辑位置 | detached 路恢复播放只使用自身位置，只有同步恢复才重新对齐 |
| A-08 | `RESOLVED` | READY 抢跑 | `MainActivity.kt:1203-1218` READY 回调调用 `playSource()`，没有排除 detached 路 | detached 路重新 READY 或重缓冲后可能被全局回拉 | READY 自动恢复跳过 detached 路 |
| A-09 | `RESOLVED` | 单路 seek | `seekSource()` 在播放器未播放时无条件 `play()` | 全局暂停时拖动单路进度会意外只播放该路 | 保存/传入该路 seek 前播放意图，暂停态 seek 后保持暂停 |
| A-10 | `RESOLVED` | 恢复会话 | `restoreSession()` 先调用会重置默认状态并立即 `saveSession()` 的 `loadVideos()`，之后才写回会话字段，末尾没有再次保存 | 打开最近会话可能先把原配置覆盖为默认配置 | 媒体加载和配置恢复分离，恢复完成后再保存 |
| A-11 | `RESOLVED` | 检查页保存参考帧 | `captureReferenceFrame()` 固定传入 `logicalPositionMs` | 检查页导出的参考帧可能不是冻结条显示的时间点 | 检查页统一使用 `inspectionPositionMs` |
| A-12 | `RESOLVED` | 检查页保存差异图 | `saveDifferenceFrame()` 固定传入 `logicalPositionMs` | 差异图可能和冻结画面、指标不在同一时间点 | 参考帧、差异图、观察证据共用冻结快照 |
| A-13 | `RESOLVED` | 暂停帧异常 | `openFrameInspection()` 没有 `try/finally` | 抽帧异常后 `isFrameOperationRunning` 可能永久为 true | 所有帧操作统一 finally 收尾并反馈失败 |
| A-14 | `RESOLVED` | 复合 PNG 尺寸 | `ObservationPngComposer.compose()` 的 `outputHeight` 在差异图和 ROI 同时存在时漏算 ROI 高度 | ROI 详情绘制到画布边界外，导出证据被截断 | 分别计算差异区和 ROI 区高度并相加 |
| A-15 | `RESOLVED` | 导出失败 | 三个 PNG 保存函数先 `MediaStore.insert()`，失败时不删除 URI | 相册可能留下空文件或不完整文件 | 使用 `IS_PENDING` 或失败删除已插入 URI |

### 4.2 P1：生命周期和状态恢复

| 编号 | 状态 | 范围 | 证据 | 风险 | 处理方向 |
|---|---|---|---|---|---|
| A-16 | `RESOLVED` | 播放器重建 | `applyDecoderMode()`、`replaceSingleVideo()` 只恢复全局音量/静音/速度，没有恢复每路音量、每路静音和每路速度 | 解码切换或换源后观察状态丢失 | 抽出统一的 per-source 状态恢复函数 |
| A-17 | `RESOLVED` | 每路速度保存 | `onSourceSpeedChange` 没有 `saveSession()`；session/codec 只有全局速度字段 | 重启、重建、换源后每路速度丢失 | 增加兼容的每路速度字段，旧会话回退全局速度 |
| A-18 | `RESOLVED` | 新建会话 | `loadVideos()` 清理多数 map，但没有清理 `sourceVolumes` 和 `sourceMutedSources` | 新视频复用 `video-N` ID 后可能继承旧路音量/静音 | 新建对比时清理路级短期状态，再应用新会话/默认值 |
| A-19 | `RESOLVED` | 重建 detached | 新 coordinator 没有恢复 detached 集合和单路位置 | 解码切换或换源后独立路可能静默重新参加同步 | 明确并实现重建策略，不能静默改变同步状态 |
| A-20 | `RESOLVED` | 全局静音保存 | `onMuteChange` 更新 coordinator 但没有 `saveSession()`，session 却包含 `muted` | 重启后全局静音状态可能恢复错误 | 修改全局静音时保存会话 |
| A-21 | `RESOLVED` | 视频覆盖保存 | `isVideoOverlayEnabled` 有 Activity 恢复状态，但不在 session/codec 中 | Activity 重建和会话恢复结果可能不同 | 按会话契约持久化，或明确改为纯临时状态 |
| A-22 | `RESOLVED` | 旧加载任务 | `onDestroy()` 没有取消 `mediaLoadJob` | Activity 销毁后媒体任务仍可能写入状态并持有 Context | 销毁时取消任务并使 generation 失效 |
| A-23 | `RESOLVED` | 旧恢复任务 | `restorePositionAfterReload()` 每次启动未保存的协程，没有 generation 校验 | 连续换源/切换解码时，旧任务可能用旧位置 seek 新播放器 | 绑定 media generation，旧任务结果直接丢弃 |
| A-24 | `RESOLVED` | 错误重试 | `VideoPane.kt:1540` 直接调用 `video.player.prepare()`；`reloadSource()` 也直接 stop/prepare | 状态 map、错误态、降级集合、统计和同步恢复没有统一更新 | 重试与重新加载共用统一恢复链 |
| A-25 | `RESOLVED` | blocked 状态按钮 | blocked 层显示「关闭」，点击分支没有实际动作 | 用户看到可点击文字但点击无效 | 改为真实的返回/换源动作，或使用 disabled 状态 |
| A-26 | `RESOLVED` | 检查闪烁设置 | 检查页真实画面曾固定传入 `blinkIntervalMs = 500L`，未使用页面状态 | 控制面板修改的毫秒值不会影响检查页真实闪烁 | 统一传入当前 `blinkIntervalMs`，明确检查模式优先级。【2026-09-04 复核】首轮修复漏改 `InspectionVisual` 内的 `SharedComparisonSurface` 调用（仍硬编码 500L），本轮补传并打通参数 |
| A-33 | `RESOLVED` | 检查页嵌套滚动闪退 | 真机 crash_1：`InspectionPage` 整页 `verticalScroll` 包住 `SplitComparisonSurface` 自带的视频列 `verticalScroll`，内层拿到无限高约束抛 `IllegalStateException`，点检查即闪退 | 任何竖屏/宽屏进检查页必崩 | `SharedComparisonSurface`/`SplitComparisonSurface` 加 `contentScrollable` 参数，检查页传 `false` 去掉内层滚动，外层整页滚动承担；对比页不受影响 |
| A-34 | `RESOLVED` | seek 预览链断裂 | R3 删 TransportBar 后全局预览管线失去唯一触发与展示（`SeekPreviewStrip`/`previewSeek`/`CompareScreen.onSeek*` 全部死代码），单路拖动预览被降级为即时 commit | 拖动无预览图，违反 AGENTS seek 预览契约 | 预览管线重挂到单路 seek：tile `onSeekPreview`→`previewSourceSeek`（单 URI 请求、320px 提取、缓存命中秒出）；拖动中拇指跟手；提交/结束/取消清预览；删除死参数链与 `SEEK_STABLE_WINDOW_MS`/`lastSeekCommitAtMs` 死守卫 |
| A-27 | `RESOLVED` | 分析状态保存 | `onInspectionModeChange`、`onAlignmentModeChange` 只更新内存，部分路径不保存 | 重启后检查方式或对齐方式可能恢复旧值 | 观察状态变更统一保存，并清理不匹配指标 |

### 4.3 P1：导入、URI 和媒体数据

| 编号 | 状态 | 范围 | 证据 | 风险 | 处理方向 |
|---|---|---|---|---|---|
| A-28 | `RESOLVED` | 分享导入权限 | `handleShareIntent()` 直接进入草稿，没有像文件选择器一样申请可持久读取权限 | 重启后分享 URI 可能无法恢复 | 处理 incoming grant flags；不可持久化时在提交前提示或转入私有存储 |
| A-29 | `RESOLVED` | 分享路数反馈 | 超过 4 路时直接 `limitForComparison()`，没有反馈截断 | 用户可能误以为全部视频已导入 | 明确提示实际导入路数 |
| A-30 | `RESOLVED` | 元数据失败 | metadata 为 null 时仍构造 0×0/UNKNOWN profile 并继续 prepare | 页面无法区分读取失败和真实未知值 | 保留 Media3 尝试，但 UI 标明元数据读取失败 |
| A-31 | `RESOLVED` | 会话名时机 | `loadVideos()` 计算会话名时使用旧 `referenceSource`，之后才依据角色设置新参考路 | 当前 REF 与会话标题中的参考视频名可能不一致 | 先规范化角色和 referenceSource，再生成会话名 |
| A-32 | `RESOLVED` | 时长来源 | 导入确认使用 metadata，播放控制使用 ExoPlayer duration，证据使用 metadata，未知值没有统一状态 | 同一路在不同页面显示不同时间或占位值 | 实施时收敛为两条显示规则：tile 总时长 ≤0 显示 `--:--`（formatDuration）；规格为空显示「未知规格」/「媒体信息未知」（0×0 不再直出）。四态映射：读取中→`--:--`、已知→真实值、未知→占位文本、失败→A-30 加载提示 + 占位文本 |

## 5. 需要测试才能定案的风险

| 编号 | 状态 | 范围 | 当前依据 | 验证方法 |
|---|---|---|---|---|
| T-01 | `RESOLVED` | detached 与 `playSourceAt()` | 审计轮次记录时守卫缺失；P0 批次已补守卫 | 补 coordinator 行为测试：detached 路 playSourceAt 保持自身位置、同步路对照对齐、markSourceDetached 重建脱同步直到 syncRestore |
| T-02 | `NEEDS_TEST` | detached 与 A-B 循环 | 全局循环调用 `seek(loopStartMs, resume=true)`，detached 路作用域未定义 | 真机验证循环前后各路位置，并先确定产品语义 |
| T-03 | `RESOLVED` | detached 单路步进 | 中央按钮视觉上属于单路，但 `onStep` 传入全局 `::step` | 拍板单路作用域（对齐单路进度独立决策）：`stepSource` 走 `seekSource`（继承 detached/暂停保持语义），复用全局步进模式/步长；顺带删除 CompareScreen 顶层死参数 `onStep` |
| T-04 | `NEEDS_TEST` | 单路 seek 手势 | 空实现已补齐：`onSourceSeekStart/Preview/End/Cancel` 接入会话状态，拖动只出预览帧（复用 SeekPreviewCache/Session，占位→替换），提交才 `seekSource`，取消/结束清预览；拖动中拇指本地跟手 | 真机拖动、取消、播放中/暂停态分别验证预览与提交时序 |
| T-05 | `NEEDS_TEST` | 过期分析结果 | 分析异步任务完成时没有上下文代际校验 | 在分析期间切换目标、ROI、位置和换源，确认旧结果不能覆盖新状态 |
| T-06 | `NEEDS_TEST` | 过期暂停帧 | 抽帧完成时没有校验 URI、目标、位置和 media generation | 抽帧期间换源、切目标、离开检查页，确认旧 pair 被丢弃 |
| T-07 | `NEEDS_TEST` | 证据快照 | `saveObservation()` 同时读取缓存 pair、当前 metadata、当前 ROI 和当前性能状态 | 导出期间改变目标/换源/ROI，检查 PNG 与元数据是否一致 |
| T-08 | `NEEDS_TEST` | ENDED 重播 | 已有 Replay 图标，但需确认 seek 能离开 ENDED 并恢复单路播放 | 短视频播放结束后暂停、重播、同步恢复分别验证 |
| T-09 | `NEEDS_TEST` | 三档画面比例 | FIT/FILL/ZOOM 传入多条渲染路径，同画布另有裁剪坐标 | 在分屏、紧凑、同画布的 2/3/4 路下实测黑边、裁剪和比例 |
| T-10 | `NEEDS_TEST` | 播放器 surface | TextureView/SurfaceView、全屏、旋转和同画布组合较多 | 真机验证 SDR、HDR/DV、全屏、旋转和布局切换 |
| T-11 | `NEEDS_TEST` | 手机/PC 断点 | Android 用宽高和 600dp，HTML 用短横屏 600px、普通宽屏 700px | 实测手机竖屏、手机短横屏、平板横屏和 PC，核对 TopAppBar/工具条/舞台 |
| T-12 | `NEEDS_TEST` | 控件自动隐藏 | 手动显示、自动隐藏、底部点击和视频主体各有点击处理 | 播放中点出控件、点音量条、点菜单、点空白区域，确认只发生一次状态转换 |
| T-13 | `NEEDS_TEST` | PC hover/focus | HTML 依靠 `:hover`、`:focus-within`、tile `tabindex=0` 控制可见性 | 鼠标 hover、键盘 focus、离开 tile 后确认控制层和 degraded-note 状态 |
| T-14 | `NEEDS_TEST` | 弹层焦点 | HTML 有 focus trap、Escape 和关闭后的焦点恢复，Android 由多个 M3 容器分别处理 | 键盘 Tab/Escape、系统返回、触控外部点击和 TalkBack 实测 |
| T-15 | `NEEDS_TEST` | 导入拖拽 | Android 已有实时让位动画，但滚动、焦点和触摸冲突未确认 | 320dp、长列表、鼠标、触屏和 TalkBack 分别验证 |
| T-16 | `NEEDS_TEST` | 资源销毁 | Bitmap、播放器、mediaLoadJob、seek preview 和重复检查入口分散清理 | 反复进出检查页、换源、旋转、销毁 Activity，观察内存和后台回调 |
| T-17 | `NEEDS_TEST` | 错误/缓冲状态 | 错误、BUFFERING、DEGRADED、ENDED 的 UI 和恢复链条较复杂 | 人为制造不可解码、短视频、缓冲和参考路错误，核对状态集合和反馈 |

## 6. 待用户确认的行为分歧

| 编号 | 状态 | 分歧 | HTML | Android 当前 | 需要决定 |
|---|---|---|---|---|---|
| D-01 | `RESOLVED` | 偏移快捷步长 | ±10ms | 原为 ±100ms | 按 ±10ms 实现，自定义输入仍保留 |
| D-02 | `RESOLVED` | 步长分类 | FPS / s | 原为时间值与逐帧混合表达 | UI 分为 `FPS` 和 `s`；FPS 按实际参考帧率，s 按毫秒值执行 |
| D-03 | `RESOLVED` | 闪烁毫秒预设 | 250/500/1000ms | Android 原为 300/500/800/1200ms | UI 和内部只使用 ms |
| D-04 | `RESOLVED` | 当前观察位置 | HTML 原型状态随页面状态存在 | session 不保存 `logicalPositionMs` | 不跨应用持久化当前位置；Activity/播放器重建期间保留当前位置 |
| D-05 | `RESOLVED` | detached 路位置 | HTML 没有真实 detached 播放模型 | Android 已实现 detached seek | 位置独立但接受全局播放/暂停；全局 seek/A-B 排除 detached；同步恢复全部重连 |
| D-06 | `RESOLVED` | 方向持久化 | HTML 由原型状态控制 | Android 是运行时 `requestedOrientation` | 拍板：方向不写入会话文件，只保证 Activity 重建期间一致（`ORIENTATION_KEY` 进 savedInstanceState，用户显式选过竖/横才恢复） |
| D-07 | `RESOLVED` | 元数据失败 | 原型使用固定 mock 元数据 | Android 允许 Media3 尝试未知媒体 | 拍板：放行 + 显示「未知规格」/「媒体信息未知」，不阻止确认；真播不了由错误层与重试兜底（A-30/A-32 已铺） |
| D-08 | `RESOLVED` | 删除标记撤销 | HTML 提供撤销 snackbar | Android 只有删除 | 拍板：补撤销——删除后 Snackbar 带「撤销」动作，点击恢复到原位置（`markerUndoPending` 暂存，过期/新消息清理），不做历史栈 |

## 7. 页面结构差异

以下是尚未归入播放数据正确性的 UI 复现项。它们属于结构差异，不与上面的播放核心问题混合处理。

| 编号 | 优先级 | 范围 | Android 当前 | 处理方向 |
|---|---|---|---|---|
| UI-01 | P0 | 设置 Dialog | 首页和播放页各自维护一套内容、宽度和内边距 | 抽共享 `SettingsDialogContent`，统一 HTML 结构和真实状态回调 |【已实施 2026-09-04】
| UI-02 | P0 | 短横屏/PC | `isLandscape = width > height` 会把所有横屏设备当短横屏 | 区分短横屏、普通宽屏和手机竖屏 |【已实施 2026-09-04】
| UI-03 | P0 | 检查页容器 | Android 使用多个 `InspectionCard`，HTML 使用无外层卡片 section | 按 HTML section 顺序和分隔关系重排，保留真实 surface |【已实施 2026-09-04】
| UI-04 | P1 | 设置 Dialog 尺寸 | 首页最大 650dp，播放页最大 520dp | 统一为窗口宽度减 24dp、最大 520dp、最大高度 88% |【已实施 2026-09-04】
| UI-05 | P1 | 设置诊断状态 | 首页禁用无报告导出，播放页语义不完全一致 | 共用真实 `crashReportAvailable` 和 disabled 语义 |【已实施 2026-09-04】
| UI-06 | P1 | 设置滚动 | 两处滚动容器和 Dialog 属性不统一 | 共用滚动内容和关闭/完成行为 |【已实施 2026-09-04】
| UI-07 | P1 | 控制面板 | 手机无基准拖拽把手，panel 边界和 header 行为不统一 | 补 handle、sticky header 和明确滚动边界 |【已实施 2026-09-04】
| UI-08 | P1 | 控制按钮 | A-B、同步恢复、重置等仍复用 `FilterChip` | 按 HTML 使用 text/tonal button；不改变真实回调 |【已实施 2026-09-04】
| UI-09 | P1 | 控制面板参数 | 步长应分为 FPS/s；偏移和闪烁值已按参数决定固定；单路速度缺 1.5x | 按第 3 节决定改 UI 和真实状态链 |【已实施 2026-09-04】
| UI-10 | P1 | 检查页文案/归属 | 「对照」与「并排」、指标标题和分析/保存按钮位置不同 | 按 HTML section 和文案复现，保留真实分析目标 |【已实施 2026-09-04】
| UI-11 | P1 | 窄屏 segmented | 5 项检查方式在 320dp 仍可能单行挤压 | 允许换行或采用等价的可操作连续分段布局 |【已实施 2026-09-04】
| UI-12 | P1 | PC 工具条 | 普通宽屏缺 HTML 的 toolbar spacer | 普通宽屏左侧操作 + spacer + 检查/布局右侧；竖屏继续均分 |【已实施 2026-09-04】
| UI-13 | P1 | PC 控制面板 | Android 380dp 居中靠右全高，HTML 从顶部 64px 开始、宽度 400/45vw | 按宽屏基准重建容器位置和宽度 |【已实施 2026-09-04】
| UI-14 | P1 | PC 检查页 | Android 宽屏拆成左右两列，HTML 是单列 | 保持单列，宽屏只扩展内容宽度 |【已实施 2026-09-04】
| UI-15 | P1 | 项目库宽屏 | Android 新建入口仍单列，HTML 为两列 action grid | 纳入宽屏首页布局复现 |【已实施 2026-09-04】
| UI-16 | P1 | 方向选择 | Android 为 BottomSheet，HTML 为 popover segmented 且有当前选中态 | 复现方向 popover 和 selected 语义，保留真实旋转回调 |【已实施 2026-09-04】
| UI-17 | P1 | tile transient panel | 单路音量条、速度菜单、更多菜单和隐藏状态缺少统一互斥模型 | 一个 tile 同时只允许一个 transient panel |【已实施 2026-09-04】
| UI-18 | P1 | PC 无障碍/键盘 | Android 缺少 HTML tile focus、菜单 focus trap、焦点恢复和 hover 等价行为 | 按 T-13/T-14 实测后补语义，不凭截图猜交互 |【已实施 2026-09-04：tile focus/hover、空格单路播放、Escape 关闭 tile transient panel】
| UI-19 | P2 | reduced motion | HTML 支持 `prefers-reduced-motion`，Android 未见统一分支 | 使用系统动画偏好决定是否缩短非必要过渡 |【已实施 2026-09-04：读取系统动画缩放，淡入淡出改即时过渡】
| UI-20 | P2 | snackbar | HTML 支持滑动关闭，Android 使用标准 M3 Snackbar | 暂保 M3，除非明确要求逐行为复现 |【已实施 2026-09-04：顶层 Snackbar 支持横向滑动关闭】
| UI-21 | P1 | 弹窗层级 | 真机反馈通知被弹窗盖住：`SnackbarHost` 在 Scaffold 内，Dialog/ModalBottomSheet 是独立窗口天然更高；基准 `.snackbar z-index:40 > 弹层 31`，通知应浮在弹窗上面 | 弹窗/抽屉打开时状态提示不可见 | 评估窗口级 Popup snackbar（Activity 根部渲染），真机验证与 Dialog 的窗口层级关系后替换两页 Scaffold 通知通道 |【已实施 2026-09-04】

## 8. 实施顺序

`P0 状态根因 -> P0 页面结构 -> P1 会话/异步 -> P1 导入/证据 -> P1 响应式 -> P1 无障碍 -> P2 视觉细节`

### 阶段一：先修状态根因

处理 A-01 至 A-15：ROI 三态、唯一 REF、参考路错误、detached 恢复意图、检查冻结位置、暂停帧异常收尾、复合 PNG 高度和导出失败清理。

验收重点是：修改角色不分离参考路；关闭 ROI 编辑不删除 ROI；暂停态单路 seek 不抢播；三个证据入口使用同一冻结位置；差异图和 ROI 同时存在时 PNG 不截断。

### 阶段二：统一生命周期和会话

处理 A-16 至 A-27：统一播放器重建、换源、reload、错误 retry 的恢复链；补每路速度 codec；修复恢复会话保存顺序；为分析、抽帧和恢复任务建立代际校验。

### 阶段三：统一导入和证据数据

处理 A-28 至 A-32：分享 URI 权限、超量导入反馈、元数据失败状态、会话名生成时机、时长状态。

### 阶段四：按基准复现页面结构

处理 UI-01 至 UI-21：共享设置 Dialog；重建短横屏/普通宽屏/PC 状态；控制面板和检查页 section；工具条、方向 popover、单路 transient panel；键盘/焦点、reduced motion 和 Snackbar 滑动关闭均已补齐。控制面板参数按第 3 节已确认的偏移、FPS/s 步长分类和 ms 闪烁间隔实现。

### 阶段五：真机验收与残余交互确认

T-02、T-04 至 T-17 仍是 NEEDS_TEST，只验证真实设备上的播放、渲染、资源生命周期、PC 输入和窗口层级，不代表对应代码完全缺失。

## 9. 最终验收矩阵

| 层级 | 验收内容 | 最低证据 |
|---|---|---|
| 单测 | codec 兼容、唯一 REF、ROI 三态、detached、ENDED、PNG 高度和错误清理 | `testQuickUnitTest` |
| 编译 | Compose/API/播放器接口无回归 | `compileQuickKotlin` |
| UI | 设置、控制面板、检查页、320/390dp、短横屏、PC | Android UI 截图或设备实测 |
| 播放 | 多路同步、单路 detached、错误/缓冲/ENDED、全音频 | 真机视频行为 |
| surface | 分屏、紧凑、同画布、FIT/FILL/ZOOM、全屏、旋转、HDR/DV | 真机画面和状态记录 |
| 证据 | 冻结位置、分析目标、ROI、参考帧、差异图、观察 PNG 一致 | 导出文件内容检查 |
| 输入 | 返回层级、外部关闭、Escape、焦点、TalkBack、拖拽 | 真机/宽屏交互记录 |

验证命令：

```bash
./gradlew :app:compileQuickKotlin --max-workers=2
./gradlew :app:testQuickUnitTest --max-workers=2
./gradlew :app:assembleQuick -PtargetAbi=arm64-v8a --max-workers=2
```

## 10. 当前结论

A-01 至 A-34、T-01、T-03、D-01 至 D-08、UI-01 至 UI-21 均已有对应代码实现或明确决策，并完成了本机编译/单元测试；本账本已完成代码实施收口。

仍未完成的是设备验收：T-02、T-04 至 T-17，以及 UI-21 的 Popup 与 Dialog 实际窗口层级确认。它们需要 Android 真机或具备图形/输入/解码能力的设备环境，不能用 JVM 测试代替。

核心状态链：

`角色变更 -> 唯一 REF -> 逻辑时间轴`

`单路 seek -> detached -> 播放/重建/同步恢复`

`检查定位 -> inspectionPositionMs -> 分析/导出`

`会话恢复 -> media generation -> 播放器状态复原`
