# 测试装置与门的写法

> 由 `AGENTS.md` §6 下沉而来（2026-12-02）：常驻只留「门要能失败、按三档定强度」，装置层面的坑放这里。
> 改测试、加门、调 Roborazzi 出图前读本文。

## 1. 判据必须能区分两态

写门先问「改回旧实现它会红吗」。三种常见的不合格判据（都真出过）：

| 写坏的判据 | 为什么判不出 | 换成什么 |
|---|---|---|
| 判「纵向范围相交」 | 「同一行」与「上下两行」都相交 | 量纵向**中心距** |
| 判「文字里有没有某段代码」 | 注释里写同样一句就满足了 | 先 `stripComments` 再判；否定断言尤其 |
| 判「同一个称呼出现几次」 | 散文与代码各写一遍也算 | 落进被判的函数体（`functionBody`） |

## 2. 几何与位置：量真实像素

- `VideoBadgeLayoutTest`：`leftEdgesAlign` 锁两条左边缘 <1dp；`stripGapStaysTight` 锁 2~6dp 间隙。
- `DetachedBadgeRowTest`：行/位判定。改回旧的独立排布形态实测 73px 红——这类判据要能给出「旧形态会红」的反向证据。
- `GestureFlashLifetimeTest`：提示**时长**的三态（手势中常显、抬手后延时收、一次性提示）分三个时刻断言。
- `UndoPlaceholderLayoutTest`：48dp 槽位内相邻行的 top 不动（像素门，不是源码扫描）。

## 3. 手势类改动必须补端到端门

源码字符串扫描只能证明「参数传了」，证不了「手势真的会调到它」。

`GestureBrightnessE2ETest`：真实 `VideoPane` + 左半屏竖滑，断言回调被调用；**必须带右半屏音量对照组**——否则装置坏了与分支坏了分不开。

装置两条坑（都踩过）：

- 假 `Player` 要让 `getApplicationLooper()` 返回主 Looper，否则 `PlayerView.setPlayer` 抛 `IllegalArgumentException`。
- 测试根 `Box` 必须限成视频 pane 的真实高度（16:9）。用全屏高度时 `0.8 * height` 落到 pane 外，手势收不到事件。

## 4. Roborazzi 出图（无真机时的唯一视觉通道）

Robolectric NATIVE 图形能把 Compose 组件真渲染成 png：`app/src/testDebug/.../ControlPanelLayoutTest.kt`，含 390dp / 320dp 两档。改面板结构、字号、间距后先在这里出图比，不必装包。

非 Compose 依赖要用 `Proxy` 造假的（只读 id / 角色 / 元数据）挡掉，别把整个播放器拖进测试。

## 5. 源码扫描门的公共件

`app/src/test/java/com/paneplay/SourceScanSupport.kt` 集中了 `stripComments`、`functionBody`、`hasSnippet`：

- 同一份辅助曾在三个门里各写一遍 → 三份必然漂移，漂移的那份不报错，只会让门从「能判」退化成「恒真」。
- `hasSnippet` 是空白无感的片段匹配：格式化工具会折行，但接线本身没变（2026-12-02 实测 `ktlint --format` 让 33 枚门误红）。代价：不能再用它断言换行与缩进宽度。
