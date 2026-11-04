# 撤销占位条·追加宿主（① 项目库会话行 / ③ 整卡批量清除）（2026-10-04）

> 前置：运动真源与组件见 `docs/plans/2026-10-04-undo-inline-placeholder-a.md`（槽位恒 48dp、条体 32dp、上下平移、进度线走满 **3.5 秒**、撤销靠右 ≥44dp、减动效 `snap()` 且不画进度线、未激活矮条不进命中）。
> 路径约定：源码路径省略 `app/src/main/java/com/guanlan/compare/` 前缀。

## 一、裁决摘要

| 宿主 | 裁决 | 依据 |
|---|---|---|
| ① 项目库会话行 | **做**；**去掉**「删除会话？」确认弹窗（单一路径：点删除 → 行内矮条 + 3.5 秒撤销） | 用户口径「b」 |
| ② 工具条编辑弹窗 | **排除（不做）** | 它不是固定行高的列表行，而是 `LazyVerticalGrid(GridCells.Fixed(perRow))` + `CELL` 方格（`feature/compare/ToolbarEditorDialog.kt:192-199,492`）；且"移出"发生在编辑器弹窗内、由 `onConfirm` 一次性提交（`MainActivity.kt:2928-2933`），编辑器语义不应再叠撤销窗口 |
| ③ 批量清除循环预设 | **做**，用**整卡占位条**新形态（见 §三） | 用户口径「就按默认形态做」 |

## 二、① 项目库会话行（`feature/home/HomeScreen.kt`）

现状锚点：
- 行渲染：`HomeScreen.kt` 的 `LazyColumn` → `items(sortedSessions, key = { it.id })` → `ProjectRow(session, onOpen=…, onDelete = { onDeleteSession(session) }, onRename=…)`（`:147`）
- 确认弹窗：`HomeScreen.kt:283-288` 的 `AlertDialog(title = { Text("删除会话？") })` + `deleteVisible` 状态（`:227` 的 `onDelete: () -> Unit`）
- 落地接线：`MainActivity.kt:2304-2307`
  ```kotlin
  onDeleteSession = { session ->
      sessionStore.delete(session.id)
      sessionRevision++
  },
  ```

改动：
1. **删掉确认弹窗与 `deleteVisible` 状态**（含 `AlertDialog` 及其 `import`，不得留悬空引用）。
2. 点行内删除 → **只进暂存** `pendingSessionDeletes`（会话数据与 `sessionRevision` 都不动）→ 该行原位套 `UndoPlaceholderSlot`（文案「已删除会话」）。
3. 3.5 秒到点 → 落地：`sessionStore.delete(session.id)` + `sessionRevision++`，行从列表消失。
4. 撤销 → 从暂存摘掉即可（数据没变过，无需恢复）。
5. 窗口内该行不得可点（打开会话/改名等一律 `enabled = false`）。
6. 与既有三处宿主共用同一套 `pendingXxx` + `request/undo/commit` + 常驻 `delay(UndoPlaceholderWindowMs)`。

门（判据必须能区分两态）：
- 点删除当帧：`sessionStore` 未被调用（源码门/行为门），行仍在列表且行数不变；
- 撤销后：仍未调用 `sessionStore.delete`，行恢复可点；
- 到点后：`sessionStore.delete` 被调用一次、`sessionRevision` 自增一次。

## 三、③ 整卡占位条（`feature/compare/ControlDrawerPanel.kt` 同步卡 · 清空循环预设）

现状锚点：
- 入口：`ControlDrawerPanel.kt:569` `RowIconButton(Icons.Default.DeleteSweep, "清除全部预设并退出循环", onClick = onClearLoop)`；参数声明 `:218`
- 落地：`MainActivity.kt:2705-2712` 的 `onClearLoop = { … pendingLoopUndo = { … } }`（今天用面板底部反馈行的「撤销」兜）

形态（用户口径「默认形态」）：
1. 点「清除全部预设并退出循环」→ **先不透支**：`loopRanges` 整体快照进 `pendingLoopClears`，**当帧不清空、不退出循环**；列表区被**一条 32dp 矮条**替代（文案「已清除 N 个循环预设」，N = 快照条数）+ 右侧「撤销」+ 底部进度线 3.5 秒。
2. 撤销 → 丢弃快照（列表与循环态从未变化，无需恢复动作）。
3. 3.5 秒到点 → 落地：真正清空 `loopRanges` 并退出循环（沿用今天 `onClearLoop` 的落地动作），矮条随内容消失。
4. 高度变化由同步卡的 `animateContentSize` 承载（**这一步允许动高度**，与单行宿主不同）；矮条本体仍 32dp、`primaryContainer` 底、先 `clip` 后涂底（同 §组件）。
5. 窗口内不得再触发第二条清空（按钮 `enabled = false`）。

门：
- 点清空当帧：`loopRanges` 条数不变、循环未退出、矮条出现且高 32dp；
- 撤销后：`loopRanges` 条数不变、矮条消失；
- 到点后：`loopRanges` 清空 + 循环退出各发生一次；
- 文案 N 取自快照条数（注入 N 错误时能红）。

## 四、顺序与依赖

- **等 (b) 视频删除回原语义 + 窗口 3.5s 那一轮落定并复核通过后**再动：两处都要改 `MainActivity.kt`（唯一写者约束，避免并发）。
- 实施顺序：① → ③；每处完成即跑相关门，两处都完再跑一次全量单测与出图。

## 五、不做

- 不做 ②（理由见 §一）；不为批量清除新增浮条/弹窗；不改既有三处宿主的行为；不动那份历史真源稿（A/B/C；`mockups/undo-inline-placeholder.html` 已删，可从提交取回）。
