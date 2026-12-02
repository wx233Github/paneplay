# 源码扫描门盘点（2026-12-01）

按 AGENTS 的落门分档（A 复发/时序类、B 布局数值类、C 只能人工核类）把现有测试过一遍，回答两个问题：这类门该不该有这么多、哪些可以改造或删掉。

## 一、口径与实测

判据：测试文件里读 `src/main` 下的源码并断言字符串 → 记为源码扫描门。

| 项 | 数量 | 用例数 |
|---|---|---|
| 测试文件总数（`app/src/test`） | 189 | 约 1300 |
| 其中读源码的 | **48** | 410 |
| 其余（纯逻辑／Compose 行为） | 141 | 890 |
| 出图测试（`app/src/testDebug`，无断言） | 40 | — |

48 个里再分两类，性质差别很大：

| 类型 | 判据 | 数量 | 代表 |
|---|---|---|---|
| 重扫描门 | 读源码次数 ≥ 3，断言基本都落在源码字符串上 | 15 | 原「首页接线条」(80 次/83 用例，已拆)、`PlayerWiringTest`(23/31)、`SettingsOverlayWiringTest`(22/20) |
| 轻扫描门 | 逻辑测试为主，只带一条「接线还在吗」的断言 | 33 | `LibraryUiPreferencesTest`(1 次/9 用例)、`VideoLibraryQueryTest`(5/26) |

结论先给：**该砍的不是数量，是重扫描门的集中度**——原「首页接线条」 一个文件 83 个用例、80 次读源码，是维护成本的最大单点；其余轻扫描门成本极低，删了反而丢保险。

## 二、按档位分类

### A 档（保留，强度不动）：时序、代际、两处必须同步、唯一实现

| 门 | 用例 | 守什么 |
|---|---|---|
| `HomeShellWiringSupport` | 83 | 页面过渡、返回互斥、构建时刻来源、会话删除口径等十余条契约 |
| `PlayerWiringTest` | 31 | 效果链必须挂在服务里的播放器、命令名带包名 |
| `SettingsOverlayWiringTest` | 20 | 进入动画起点只允许一处实现、`appDestination` 与动画同拍 |
| `ThumbnailCpuPathForbiddenTest` | 20 | 禁止 `ImageReader`（厂商 10bit 缓冲 CPU 映射不可访问） |
| `UndoTipMotionWiringTest` | 13 | 升降运动只在 `Motion.kt`、M3 官方数值 |
| `VideoOverlayPolicyResolveTest` | 12 | 同一判定只有一份实现 |
| `ColorWiringTest` | 11 | 主题参数有默认值，漏传不会编译失败 |
| `GesturePlumbingTest` | 4 | 透传参数被加回默认值 |
| `DetachedGestureCoverageTest` | 1 | 每格必须挂共用拖动块、不得另写一份检测器 |
| `SlotStateCleanupTest` | 1 | 按身份为键的状态在切会话时必须清理 |
| `SessionScopedUiStateResetTest` | 1 | 同上，另一条路径 |
| `MemoryAttributionOffMainThreadTest` | 1 | 调用点唯一 + 必须在 IO 线程算 |
| `ActiveSourceSetTest` | 3 | 活跃路判定不得写 `players.take(n)` |
| `HoldMuteIsolationTest` | 2 | 长按不得写 `isMuted`（会落盘并放大到全部同步路） |
| `NavigationConvergenceTest` | 4 | 目的地判定收敛到 `isOverlayPage` |
| `PredictiveBackCoverageTest` | 7 | 各页不得自己注册预测返回 |
| `SettingsGlassWiringTest` | 3 | 总档必须同时改四处 |
| `SettingsOverlayPlacementTest` | 2 | 设置是内容区目的地，不是覆盖层 |
| `SettingsPersistenceWiringTest` | 3 | 写盘与读回成对 |
| `SessionIdentityWiringTest` | 1 | 恢复会话沿用 `session.id`，不得 upsert 出新会话 |
| `LibraryAutoRefreshWiringTest` | 3 | 必须注册 MediaStore 观察者 |
| `VideoDeletionWiringTest` | 5 | 先摘行再等窗口、窗口过完才真删 |
| `MediaActionsWiringTest` | 6 | 退出选择必须挂顶栏 `navigationIcon` |
| `ReplaceSourcePickerWiringTest` | 5 | 更换入口先弹面板 |
| `FfmpegFallbackWiringTest` | 6 | 只能覆写 `buildVideoRenderers`/`buildTextRenderers` |
| `DecoderModeTest` | 8 | 自动档原样返回、仅硬解不留软件解码器 |
| `BrightnessWiringTest` | 2 | 亮度必须真传参 |
| `GestureSettingsWiringTest` | 2 | 设置页手势开关必须传回调 |
| `LoopRecordingWiringTest` | 15 | 切片边界只允许一处定义 |
| `InspectionOverlayWiringTest` | 3 | 覆盖层补状态栏内边距、禁用 `safeDrawing` |

### B 档（判据保留，改造实现方式）

这些守的是**常量与几何**，不该靠字符串扫描：数值改了要重写断言字符串，而直接断言常量或量像素都能达到同样强度。

| 门 | 用例 | 改造方式 |
|---|---|---|
| `TopBarGlassWiringTest` | 18 | blur 半径上下界（≥12dp、≤30dp）改为断言常量本身 |
| `BottomBarGlassModeTest` | 10 | 默认档 `isGlass=false` 等改为断言枚举/常量 |
| `SettingsRowGrammarTest` | 6 | 图标形参有无默认值，改为检查函数签名（Kotlin 反射/编译期更稳） |
| `SliderGlassWiringTest` | 6 | 采样源选择改为像素门（借用上一帧会拖影，出图能看出来） |
| `FavoritesWiringTest` | 9 | 圆角与点击层顺序改为出图比对 |
| `OffsetRowStabilityTest` | 2 | 行内控件不得条件包裹 → 改像素门（行内控件横向位置） |
| `OffsetIndicatorTest` | 3 | 偏移值在 ‹ › 之前 → 改像素门 |
| `ScrollFadeWiringTest` | 6 | 两缘判定改行为门（滚到中间时两缘都可见） |
| `ScrimWiringTest` | 4 | 遮罩强度 0.32 改为引用常量断言 |

`UndoPlaceholderLayoutTest` 已经是像素门（量 48dp 槽位内相邻行 top 不动），是这一档的样板，不需要改。

### C 档（只能人工核，不必落门）

现有门里没有纯 C 档：三处曾疑似「锚点消失后静默通过」，逐个核过后**都不成立**——

| 门 | 核查结果 |
|---|---|
| `MmrFrameRequiresMetadataTest` | 锚点缺失会直接红（`assertTrue("找不到 readWithRetriever", start >= 0)`），不是空转 |
| `DurationBackfillTest` | 同上，找不到目标函数即失败 |
| `VideoInfoDetailTest` | 9 条里 1 条扫源码（长短单元格排法），另 8 条是纯逻辑；那条改像素门收益有限，维持现状 |

结论：这三处属于「锚点断言到位」的 A 档，保留。

## 三、动作清单

| 动作 | 数量 | 具体 |
|---|---|---|
| 保留不动 | 39 个 A 档 | 见上表（含上一条核过的 3 个） |
| 改造为常量/像素断言 | 9 个 B 档 | 见上表 |
| 人工核是否空转 | 3 个（已核，均不空转） | `MmrFrameRequiresMetadataTest`、`DurationBackfillTest`、`VideoInfoDetailTest` |
| **本次删除** | **0 个** | 没有一个能证明「已被别的门完全覆盖」——删任何一枚都是净损失 |

## 四、重扫描门的收敛（已完成，2026-12-01）

原单文件 83 个用例 / 80 次读源码，已按主题拆成 5 个类，判据一条未改：

| 新类 | 用例 | 覆盖 |
|---|---|---|
| `HomeShellWiringBarTest` | 20 | 底栏档位、预留、胶囊、提示条抬升与换场 |
| `HomeShellWiringMotionTest` | 20 | tab 横移、淡切、顶栏随页滑、层级页进场 |
| `HomeShellWiringLibraryTest` | 14 | 持久化、查询、缩略图、行点击判定、刷新与高亮 |
| `HomeShellWiringSettingsTest` | 17 | 设置页、面板、菜单、关于与版本行 |
| `HomeShellWiringSessionsTest` | 12 | 会话、历史、收藏与文件夹下钻 |

7 个被扫源文件读一次即缓存，放在公共底座 `HomeShellWiringSupport`（`protected val`）。验证：拆分前后用例数 83 = 83，全部分主题类跑绿；文档里 13 处 `旧类名.方法` 引用同步改成新类名。

## 五、不做的

- 不删任何现有门（无实证兜底）
- 不为「降低数量」重写逻辑测试
- 不在本文件里给 B 档排期：它们只在对应界面下次真改动时顺手改，避免为改门而改门

## 六、ktlint 全量格式化的实测代价（2026-12-02）

试过一次完整的 `ktlint --format`（`ktlint_official` + 关掉行宽/命名/注释排版规则），随后**回滚**，原因是有硬数字：

| 项 | 数值 |
|---|---|
| 被格式化的文件 | 384 |
| 改动行数 | 约 33,000（关掉行宽后仍有 10,000） |
| 格式化后失败的测试 | **33 个（全是源码扫描门）**，占 1582 的 2% |

失败的 33 个全是同一类成因：门里钉的是**源码原文片段**（`contains("controls = PerVideoControls(")`），
而格式化把这一行折成了两行，片段再也匹配不到。修法是把每条断言的锚点按新排版重写一遍——
33 条不是不可能，但每条都要读懂门在守什么，属于一次性但不可跳过的活。

结论：**这条路的成本不是「历史记录变糊」，而是「33 枚门要重写锚点」**。顺序建议：

1. 先把 A 档里「已经被行为门覆盖」的扫描门降级或删掉（减少需要重写锚点的数量）；
2. 再把剩下门的锚点改成**空白无关**匹配（比较时压平连续空白），这样以后再格式化不会重演；
3. 最后才做全量格式化 + 接 CI。

在 3 之前，CI 不接 `ktlintCheck`。

## 七、结论（2026-12-02 收尾）

原来的顺序被实际路径改写了：先做了「让门对排版免疫」，格式化才落地。

| 步骤 | 结果 |
|---|---|
| 1. 片段匹配改成空白无感（`hasSnippet`，1546 处） | 完成。判据不变，代价是不再能断言换行与缩进宽度 |
| 2. 修依赖排版的边界（`SettingsOverlayWiringTest` 取 `flipActive` 到 `val flipModifier`） | 完成。原边界「下一个顶层 val」在格式化后会把绘制期合法的读取并进来而误红 |
| 3. 全量格式化 | 完成：317 文件、约 1 万行，**不改 token**（换行与逗号类规则全部关掉） |
| 4. 接 CI | 完成：ktlint 1.5.0 钉死版本，与本地同一命令 |

**未删除任何门**：本轮逐个看下来，48 枚里没有一枚能被证明「已被别的门完全覆盖」，
删任何一枚都是净损失。所以「减少门的数量」这条不成立，真正的收益是「门不再因排版误红」。
