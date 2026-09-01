# VideoCompare 按 md3-live.html 重构 —— 执行清单

> 由 `MD3-LIVE-REBUILD-PLAN.md`（方案）派生。方案定方向，本清单定**执行顺序**：把多视角审计（G1-G33 + 确认项）按 R 步骤归位，标注优先级/依赖/工作量，作为开工的单一依据。
> 基准：`ui-prototype/md3-live.html`。架构边界（#5）：同步核心/播放器/会话/标记/ROI/分析/导出**保留**，仅重构 UI 层。

---

## 0. 执行前置

| 项 | 状态 |
|----|------|
| 时间轴模型 | ✅ 完全照 html：删底部 TransportBar，播放/进度/时间轴归位单路 tile + 工具条播放键 |
| 单路播放语义 | ✅ 方案 B：单路播放=该路 seek 到逻辑位置再播（复用 `playSourceAt`），不毁同步 |
| 速度 | ✅ 全局（multi 路统一） |
| 画面比例 | ✅ 全局 fit/crop/16:9 三档（改 16:9 契约） |
| 音频 | ✅ 删音频源 UI + 默认全音频（真机验证，G17 回退预案） |
| compact | ✅ 完整 tile（非精简） |
| 步进触发 | ✅ 控制面板「播放与显示」组内嵌后退/前进 |
| 控制抽屉「音频」组 | ✅ 移除，主音量归工具条 popover + 每路静音 |

**开工前置已定**：§7.seek 预览——**保留预览图**。单路 tile 拖动进度时显示 `SeekPreviewCache` 预览帧（复用既有预览逻辑 + #12 时序的 `onSeekPreview`/`onSeekCommit`），删 TransportBar 后预览能力转入单路 tile。

---

## 1. R1 —— 工具条补齐（compile + 截图）

| 缺口 | 优先级 | 动作 | 依赖 |
|------|--------|------|------|
| G24 | P1 | 横竖屏/布局判定统一为**基于窗口尺寸**（`screenWidthDp>screenHeightDp`），`WorkspaceLayout.forWidth` 与 `isLandscape` 同基准 | 无 |
| G20 | P1 | 横屏工具条确认/改为**右置纵向** | G24 |
| — | — | 工具条补「播放全部」实心键（第 1 格）+「音量」popover（主音量+静音）+「屏幕方向」弹层 | 无 |
| G1 | P1 | 对比页顶栏更多菜单按 page 分类：屏幕方向/切换布局/重新选择视频/导出观察；保存参考帧/差异图仅检查页；解码方式归设置 | G3 |

**工作量**：约 1/3 天。（工具条 5→7 格、横屏右置、更多菜单分类）

---

## 2. R2 —— 单路 tile 控制层（compile + 截图）

**先行动作（顺序依赖）**：收敛 TransportBar 的 `ProgressTrack` 为共享组件（标记/循环/seek 回调），供单路 tile-range 复用。

| 缺口 | 优先级 | 动作 | 依赖 |
|------|--------|------|------|
| G21 | P0 | `PerVideoControls` 补全 seek 时序（onSeekStart/Preview/Commit/End/Cancel）；进度条 `onValueChange=Preview`、`onValueChangeFinished=Commit` | 共享组件 |
| — | — | 单路 tile 拖动进度保留 **seek 预览图**：`onSeekPreview` 触发 `SeekPreviewCache` 预览帧显示（拖动中），`onSeekCommit` 定稿并清空；拖动未超阈值（点击）不显示预览直接 seek | G21 |
| G7 | P1 | 拆 `logicalPositionMs` 出 `PerVideoControls`（独立参数/SnapshotState），`VideoPane` 用 `derivedStateOf` 只订阅进度条（防 100ms 全链重组） | G21 |
| G33 | P1 | 性能遥测改 `align(TopCenter)`（或独立分层），不与单路控制层（BottomCenter）重叠 | 无 |
| G26 | P1 | 单路控制层显隐用 `AnimatedVisibility`/`animateFloatAsState` 补 opacity+translateY 过渡 | 无 |
| G25 | P1 | 单路进度条 Slider 补 `semantics{ stateDescription = formatTime(...) }` | 无 |
| G8 | P1 | `playSourceAt`/`playSource` 恢复单路时重置 `playbackSpeed=basePlaybackSpeed` | 无 |
| G10-UI | P1 | 补 ENDED 播放态（「已播完·重播」，`onReplay`=该路 seekTo(0) 走 ENDED 参与 seek） | 无 |
| G2 | P2 | 速度档位统一 4 档（0.5/1.0/1.5/2.0），单路菜单不再重复速度 | — |
| G11 | P1 | 导入确认补**完整拖拽 DnD**（touch-action:none + pointerCapture + 跟手/让位/落位 + `.dragging` 高亮 + **重排后 roles/previews 换位且 REF 唯一性重校验**） | 导入 sheet（R6） |

**单路更多菜单**：添加标记（`onAddMarker`）/重新加载（需新增单路解码重建 handler）/画面比例（全局三档）/全屏播放（复用现有 Dialog）。
- 记入本节（非独立 R）：G18（#113 硬编码，属导入，可随 R2 或 R6）。

**工作量**：约 1 天。（共享组件收敛 + 控制层 + 菜单接入；G11 拖拽另计 0.5 天）

---

## 3. R3 —— 移除 TransportBar（compile + 真机）

| 缺口 | 优先级 | 动作 | 依赖 |
|------|--------|------|------|
| — | — | 删除底部 `TransportBar`；进度/标记/循环/seek 全部转入单路 tile 控制层 | R2 共享组件 |
| G19 | P1 | 同画布补 `zoneAnchor` 选中路轻控（点击区选中该路，显示「播放/检查」轻控） | R2 |
| G23 | P0 | 检查页显式传「隐藏控制层」controls（`controlsVisible=false`），防冻结帧工作区误显示空转播放控件 | R2 |
| G16 | P1 | 源丢失降级态（某路源不可用显示「源不可用」，其余路可看） | — |

**工作量**：约 1 天 + 真机。**真机门禁**：单路进度全局 seek 不破坏同步（seek 对齐期禁单路抢跑）、删 TransportBar 后能力无丢失。

---

## 4. R4 —— 控制面板三组（compile）

| 缺口 | 优先级 | 动作 | 依赖 |
|------|--------|------|------|
| G30 | P0 | `onRoiChange` 补 `saveSession()`（ROI 是持久化字段，现未存） | 无 |
| — | — | 播放与显示组补「速度」选择（0.5/1.0/2.0）+ 步进触发（后退/前进 onStep -1/+1） | 无 |
| G29 | P1 | 音频焦点：参考路 `setAudioAttributes` 请求焦点、其余路不请求；统一 `setHandleAudioBecomingNoisy`；onStop 暂停（确认产品行为） | G17 |
| G17 | P1 | 全音频真机验证；触发缓冲则回退「仅参考路出声」+ 其余路 `setTrackTypeDisabled(AUDIO)` | G29 |

**工作量**：约 0.5 天 + 真机。

---

## 5. R5 —— 设置弹窗四组（compile）

| 缺口 | 优先级 | 动作 | 依赖 |
|------|--------|------|------|
| G3 | P1 | 设置弹窗扩四组（播放/外观/诊断/关于），`ModalBottomSheet` 改标准 `Dialog` | G5 |
| G5 | P1 | 移除顶栏更多菜单的「解码方式」，归设置弹窗 | G3 |
| G15 | P1 | 会话持久化补每路 `sourceVolumes`/`sourceMuted`/亮度字段 + 每路 `player.setVolume` API + 每路音量 = master×source | G22 |
| G22 | P0 | 会话 codec `require(parts.size in 6..X)` 上限 X 与新字段数匹配；新字段追加到 listOf 末尾（#63 追加式） | G15 |
| G32 | P2 | 换源时 `videoMetadata.remove(oldUri)` | G31 |

**工作量**：约 0.5 天。（设置四组 + 会话 schema 扩展）

---

## 6. R6 —— 检查页/项目库/弹层 + AGENTS.md（全量回归）

| 缺口 | 优先级 | 动作 | 依赖 |
|------|--------|------|------|
| G18 | P0 | 导入角色重构为 md3-live 语义：任意路可 REF、选 REF 自动降级其他路为 CMP、同步 `pendingImportRoles` + `referenceSource`、删 `index!=0` 硬编码（#113） | R2 G11 拖拽 |
| G31 | P0 | `replaceSingleVideo`（4.2 换源）补 `saveSession()`（触发 sessionRevision++，项目库列表刷新） | 无 |
| G28 | P1 | 换源补 `takePersistableUriPermission(newUri)`；确认 `singleVideoPicker` 用 OpenDocument | G31 |
| G6 | P2 | AGENTS.md 校准：删「监听音频」、工具条清单、compact≠精简、ENDED 态 | — |
| G4 | P1 | 紧凑 4 路真机验证（~180dp/路是否溢出/可读）；必要时紧凑态精简 telemetry/进度条 | R2 |
| G14 | P2 | 横屏 compact 行为确认（恒 2×2） | R1 G24 |
| G13 | — | 迁移纪律：勿硬编码 md3-live mock 数字（PSNR/SSIM/fps），数据接真实 | — |
| G27 | P2 | reduced-motion 确认（标准 `animate*AsState` 自动尊重；spinner/拖拽人工核对） | — |
| I1 | — | 国际化：单语言版，中文硬编码 justified（如需 i18n 另议） | — |

**工作量**：约 0.5~1 天 + 真机回归。

---

## 7. 优先级总览

| 优先级 | 缺口 |
|--------|------|
| 🔴 P0 必修（正确性/契约） | G18（#113 硬编码）、G21（seek 时序 #12）、G22（codec 上限）、G23（检查页控制层）、G30（ROI 未存）、G31（换源未存） |
| 🟠 P1 补齐 | G1/G2/G3/G4/G5/G7/G8/G10-UI/G11/G15/G16/G17/G19/G20/G24/G25/G26/G28/G29/G33 |
| 🟢 P2/确认 | G6/G9/G12/G13/G14/G27/G32、I1/S1/S2（达标项） |
| 🔴 真机门禁 | G4/G14/G17/G20、全音频多路出声、删 TransportBar 能力无丢失、单路 seek 不破坏同步 |

**达标确认项（无需动作）**：G9（displayMode 三态）、G12（regions(1) 防御）、S1（安全无网络）、S2（会话即时保存）、I1（单语言）、错误边界容错、#102 检查页一致性。
