# 撤销＝行内矮占位条（方案 A）实现规格（2026-10-04）

> 目标：把「删除一行 → 该行原地收成矮占位条 → 3.5 秒内可撤销 → 撤销则原位反向展开复原」落成 Compose 实现规格。
> 视觉与交互基准：**方案 A · 矮占位条**（原稿 `mockups/undo-inline-placeholder.html` 已删，可从提交取回）（同文件另有 B 原行压暗、C 行尾内联，均不采用）。
> **裁决（2026-10-04，用户口径「a+b」）**：外观取**方案 A**（`primaryContainer` 底的矮条 + 底部 2dp 进度线）；行高行为取**方案 B 的不跳位**——槽位恒 48dp，**不采用** A 原本的 48→32 行高收缩；**撤销入口置于条内右侧**（不再跟在「已删除」文本之后）。
> 路径约定：本文的源码路径省略 `app/src/main/java/com/guanlan/compare/` 前缀（与 `docs/rules-ui.md` 同例）。
> 运动基准：`ui/theme/Motion.kt` 是撤销类提示运动的**唯一真源**（见 `docs/rules-ui.md`「撤销类提示的进出场」）；本方案是第四处承载形态，**不得新增第二份运动实现**。

## 一、几何（零重排是硬约束）

| 量 | 值 | 说明 |
|---|---|---|
| 槽位高 `rowSlot` | **48dp 恒定** | 删除前后都不变；上下行**不得位移**（取 B 的不跳位；原型 A 的 `--row-h` 收缩不采用） |
| 条体高 `placeholderBar` | **32dp** | 居中于槽位，上下各留 8dp（原型 A 的 `--holder-h`） |
| 占位条配色 | 底 `primaryContainer`、字 `onPrimaryContainer` | 照原型 A 的 `.holder`；**不得**自造配色 |
| 条内倒计时刻度 | **2dp 进度线**，贴条体底缘，线性走满 3.5 秒 | 用户裁决（2026-10-04）：补回 3.5 秒进度**动画**；**不显示数字读数**。底 `rgba(103,80,164,.25)`、进度 `primary`（照原型 A） |
| 条内文案 | 左「已删除循环」，右侧「撤销」 | 撤销入口**靠右**（用户裁决），命中区 ≥44dp（原型里 ✕/✎ 视觉 30dp、用伪元素外扩到 44dp）；不与行尾其它图标重叠 |
| 命中测试 | 未激活的矮条必须 `pointer-events: none` | 矮条高度恒 32dp 后，`opacity:0` **仍会参与命中测试**并挡住行内 ✕（实测缺陷） |
| 撤销窗口 | **3.5 秒**，到点未撤销则永久删除 | 用户裁决（2026-10-04）＝保留窗口；进度线即剩余时间表达，无读数 |
| 减动效 | `snap()` 且**不显示进度动画** | 窗口仍为 3.5 秒（静默）；照项目惯例 `rememberReducedMotion()` |

- 相邻行位移判据：占位期间任一相邻行的 `top` 与删除前**逐像素相同**（门见 §五）。
- 判定「槽位不变」用的是 `rowSlot`（Modifier.height(48.dp)）而不是条体高：条体只是槽位的**子层内容**，所以高度动画不参与父布局测量。

## 二、状态机

```
Present --删除--> Placeholder(4s)  --撤销--> Restoring --> Present
                          \--到点--> Removed（提交删除，行消失、槽位收掉）
```

- **删除**：数据不立即删，走现有「暂存 → 到点提交」模式（对齐 `markerUndoPending` / `finalizeDeleteVideoSlot()` 的既有做法）；暂存态在 `Placeholder` 期间**必须可恢复**。
- **撤销**：恢复数据并反向播放（§三）；恢复后行回到 `Present`，焦点/滚动位置不变。
- **到点**：提交删除，槽位随列表内容自然消失；此后不可再撤销。
- **连删多行**：每行**独立计时**、独立恢复；不得共用一个计时器。
- **占位期间整行不可点**：只有条内「撤销」可点；行内其它图标（垃圾桶/⋮）在占位期 `enabled = false`。

## 三、运动（复用 Motion.kt，不得自造数值）

| 通道 | 规格 | 备注 |
|---|---|---|
| 原行 ↔ 矮条（上下平移） | 透明度 `UndoTipFadeSpec` ＋ **位移** `UndoTipLiftSpec` | **删除占位阶段不做任何高度动画**（行高一点都不变）；删除＝原行内容 `translateY(0) → -8dp` 并淡出，同时矮条 `translateY(10dp) → 0` 平移就位；撤销＝同参数**原路反向回放**（不分两拍） |
| 到点真删除时槽位收掉 | `UndoTipLiftSpec`（M3 FastSpatial 数值） | **只有这一步**会改变高度（整行移除）；对应原型 `--spatial` |
| 减动效 | `rememberReducedMotion()` → `snap()` | 禁止 `EnterTransition.None`/`ExitTransition.None`（零动画下过渡永不结束） |

- **反向恢复＝同一动画参数原路回放**：撤销与删除走同一组 spec，只是目标值相反；禁止给撤销单独换 easing 或时长。
- **承载容器节奏**：嵌在控制面板同步卡（`animateContentSize` 250ms / FoldSection 220ms）内时，条体高度动画必须**短于**容器动画（对齐既有 `PanelFeedbackFoldMs = 120ms` 的做法），否则出现「容器追着条体跑」的二次位移。
- 宿主存活判据：`MutableTransitionState<Boolean>.needsUndoTipHost()`（`currentState || targetState`）——数据清空当帧拆宿主会让反向恢复动画永远不播。

## 四、承载位置（本方案适用的两个列表）

| 宿主 | 位置 | 备注 |
|---|---|---|
| 标记列表（检查页） | `feature/compare/CompareScreen.kt`（`markers = markers` 处，1118 行） | 删除单条标记 → 该行矮占位 → 撤销恢复 |
| 循环预设列表（控制面板同步卡） | `feature/compare/ControlDrawerPanel.kt`（多循环预设列表，203 行附近） | 面板不用 `LazyColumn`（272 行注释：条目少且每条都重），矮条动画直接作用于行 Composable |

- **不替换**既有三处撤销提示（顶层 Snackbar / 恢复状态气泡 / 面板反馈行）：那是跨整页的提示位，本方案是**列表行内**的占位位；两者可并存，运动 token 共用。
- 到点提交删除后的反馈（如有）仍走既有反馈行，**不得**为本方案新增浮条、Toast 或弹窗。

## 五、门（必须能失败、判据区分两态）

| 门 | 判据 | 位置/命令 |
|---|---|---|
| `UndoPlaceholderLayoutTest`（新增） | 占位期间相邻行 `top` 与删除前逐像素相同；条体高读数 = 32dp；槽位高读数 = 48dp | `app/src/test`（Robolectric 像素/几何） |
| `UndoTipMotionWiringTest`（扩展） | 本方案的高度/透明度动画引用的是 `Motion.kt` 的同一 spec（唯一实现）；宿主存活用 `needsUndoTipHost()` | `app/src/test/java/com/guanlan/compare/ui/theme/` |
| `UndoTipRetractTest`（扩展） | 占位期行内其它图标不可点（`enabled = false`）；减动效时当帧拆、不残留空窗口 | 同上（testDebug） |
| 出图 | 占位条三态（刚删除 / 倒计时中 / 撤销恢复后）在 320dp 与 390dp 各一张 | `testDebug` Roborazzi（`PreviewRenderTest` 场景，不进常规轮） |

- 反向验证必须确认红的是**本方案自己的断言**（`app/build/test-results/.../TEST-*.xml` 的 `<failure message>`），不是编译错或别的门。

## 六、不做（本方案边界）

- 不加浮条／提示条／弹窗／模态框；不改 3.5 秒撤销窗口；不为撤销加二次确认。
- 不改 `docs/rules-ui.md` 已定的三处提示形态与 `SnackbarDuration.Short` 显式传参。
- 不动会话存档格式（暂存态只存在于内存与既有 `*_pending` 槽位惯例）。

## 七、残余风险（实现时先量）

- 条体高度动画与 `animateContentSize` 叠加时可能出现一次「二次位移」；实现时先在 320dp/390dp 各出一次图确认。
- 零重排门依赖 `onGloballyPositioned` 读数：如果 Robolectric 下坐标不稳定，改用「相邻行 `top` 差的断言」而不是绝对坐标（对齐既有 `VideoBadgeLayoutTest` 的做法）。
