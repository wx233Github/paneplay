# 视频列表：删除 / 隐藏 / 添加路数（2026-09-29）

> 需求：在「视频列表」折叠组内提供删除单路、隐藏单路、增补路数三件事。
> 本文件记录定案方案、改动清单、门设计与验证计划。

## 一、需求与定案

用户原话与逐条澄清结论：

| 项 | 定案 |
|---|---|
| 组名 / 图标 | 「视频列表」+ `Icons.Default.List`（原「视频排序」+ `SwapVert`） |
| 行右侧 | `眼睛` 隐藏（两态）、`删除` 删除、`重命名` 重命名；**撤掉 `↑` `↓`** |
| 排序 | 仅长按拖拽（2026-09-28 真机已验证可用，按钮的兜底理由消失） |
| 隐藏 | 画面不显示；列表**保留一行**置灰显示「已隐藏」；播放器 `stop()` 但**保留实例**；设置保留；**不入存档** |
| 删除 | 画面不显示；列表**无此行**；3.5 秒撤回窗口过后 `release()` 并**清空该路设置**；入存档 |
| 添加 | 列表行数 < 4 时在该组底部显示加号；**可多选**，超量取前 N 并提示；补进空槽 |
| 编号 | 跟**显示位置**（沿用 2026-09-26 的 `displayNumber`），隐藏/删除后自动连续 |
| 循环目标 | 指向隐藏或已删除的路时退回「整体」（界面与执行两侧同判据） |
| 路数 | 上限 4、下限 2（恒以**活跃路数**为准） |
| 持久化 | codec 末尾追加 `removedSlots` 一槽；隐藏是临时态，不入档 |

## 二、地基：为什么用「槽位停用」而不是压缩数组

身份键 `video-N` **由 `selectedUris` 下标派生**，全仓约 27 处用
`substringAfterLast('-').toIntOrNull()` 反解回下标；`selectedUris` 约 90 处引用
（22 处 `.indices`、23 处 `getOrNull`/`[i]`）。

真删除并压缩数组 → 后面所有下标前移 → 必须同步置换 9 类按位置存的状态
（`sourceRoles`/`referenceSource`/`analysisTargetSource`/`offsetsMs`/`markers[].sourceId`/
`loops[].target`/`sourceVolumes`/`perSourceMuted`/`sourceSpeeds`/`lastPositions`/`detachedSources`），
漏一处即静默错位。这正是 2026-09-25 排序功能刻意绕开的那条路。

故：**槽位与身份键全程不动**，只记录「哪几格不用了」。

- `removedSlots: Set<String>`：已删除（**入存档**）
- `hiddenSlots: Set<String>`：已隐藏（不入存档）
- `selectedUris` 物理长度 = 曾分配过的槽数（≤ 4），**只增不减**（仅 `loadVideos` 重建时重置）

四种视图由这两个集合导出，全部为纯函数（见 §三）：

| 视图 | 定义 | 用途 |
|---|---|---|
| 画面路 | 不在 removed、不在 hidden | `videos` 装配、渲染 |
| 列表行 | 不在 removed（hidden 也算） | 「视频列表」行 |
| 活跃路数 | 画面路数量 | 播放、上下限判定 |
| 可加空槽 | `removed ∪ [selectedUris.size, 4)` | 加号补路 |

## 三、改动清单

### 新增

1. `app/src/main/java/com/guanlan/compare/session/VideoSlotPolicy.kt`（纯逻辑 object）
   - `visibleIdentities(removed, hidden, count): List<Int>` — 画面路
   - `listedIdentities(removed, count): List<Int>` — 列表行（含隐藏）
   - `activeCount(...)` / `canHide(...)` / `canUnhide(...)` / `canDelete(...)` / `canAdd(...)`
   - `availableSlots(removed, currentSize): List<Int>` — 加号可填的槽位（removed 优先、再向后扩）
   - `normalize(removed, count)` — 坏数据兜底（越界剔除；剔除后若活跃 < 2 则清空 removed）
2. `app/src/test/java/com/guanlan/compare/session/VideoSlotPolicyTest.kt` — 门（§四 ①②③）

### 修改

| 文件 | 改动 |
|---|---|
| `feature/compare/ControlDrawerPanel.kt` | 组名/图标；行右侧 `眼睛删除重命名`；加号行；隐藏行置灰与「已隐藏」 |
| `MainActivity.kt` | `hiddenSlots`/`removedSlots` 状态；三个回调（隐藏/删除/添加）；删除撤回暂存；`playableSources` 合并 |
| `MainActivityPlayers.kt` | 隐藏 `stop()`；删除 `release()` + 重建；添加 `createExoPlayer` |
| `feature/compare/CompareScreen.kt` | 装配 `videos` 时按 `VideoSlotPolicy.visibleIdentities` 过滤 |
| `session/ComparisonSession.kt` + `ComparisonSessionCodec.kt` | 追加 `removedSlots` 槽（`offset+36`，追加式演进） |
| `docs/rules-playback.md` | 新增常驻判据（§五） |

## 四、门设计（每条都做双向验证）

1. **槽位语义门** `VideoSlotPolicyTest`：删除中间一路后，剩余路的身份键与设置**不得错位**。
   反向实验：把 `visibleIdentities` 改成「压缩数组」实现 → 必红。
2. **编号连续门**：隐藏/删除后编号为 1..N，无跳号无重复。
   反向实验：编号改回按身份算 → 必红。
3. **路数边界门**：活跃数 = 2 时 `canHide`/`canDelete` 为 false；活跃数 ≥ 3 时为 true；
   隐藏行恒可 `canUnhide`/`canDelete`。加号在「列表行数 < 4」时为 true。
4. **撤回门**：撤回窗口内恢复原状（含设置）；窗口过期后设置确已清空。
5. **循环目标门**：目标指向隐藏或已删除的路时，界面与执行两侧都走「整体」。
6. **UI 门**（出图 + 像素/语义）：隐藏行置灰、加号可见性、`眼睛删除重命名` 存在性与禁用态。

## 五、拟写入 `docs/rules-playback.md` 的常驻判据

- **路数变更只走槽位停用，禁止压缩 `selectedUris`**：身份键 `video-N` 由下标派生，
  压缩数组要求同步置换 9 类按位置状态，漏一处即静默错位。停用记 `removedSlots`（入档）
  与 `hiddenSlots`（不入档），四类视图全部由 `VideoSlotPolicy` 纯函数导出。
- **恒以活跃路数为上下限判据**：上限 4、下限 2；删到活跃 2 路时隐藏与删除置灰
  （禁用态，不得用出现/消失表达）。
- **隐藏与删除的资源策略不同**：隐藏 `stop()` 保留播放器实例（可瞬时恢复，不重挂表面）；
  删除在撤回窗口过期后 `release()` 并清空该路设置（含 `markers[].sourceId` 匹配项）。

## 六、验证计划

1. 纯逻辑门（快）→ 2. 编译 → 3. 全量单测 → 4. 出图核观感 →
5. `agents_doc_check.sh` → 6. 交付轮 `--rerun-tasks` 全量重建 + 解 dex 核验 → 7. 真机验证（用户）
   —— **7 已完成（2026-09-30 用户确认通过）**：全量单测 133 类 / 745 用例 / 0 失败；
   `agents_doc_check.sh` 40 项通过；perf 包解 dex 核验 5 项符号命中。
