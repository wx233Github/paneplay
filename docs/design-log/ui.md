# 设计记录 · 界面与交互

> `docs/design-log.md` 的分册之一（2026-12-02 拆分，内容逐字未改）。按主题收纳，新增记录追加到对应分册。

## 一、顶部覆盖层（视频标识 / 性能条 / 独立徽章）

**结构约定**：徽章与性能条同处一个顶部 `Column`，性能条靠流动自然贴徽章底边，不写硬编码 `top=30`（徽章显隐/高度变化都要能自动跟随）。

**默认关（2026-09-19 用户拍板）**：视频标识与参数默认不显示。默认值改在四处真源——`MainActivity.isVideoOverlayEnabled` 初值、`onCreate` 的 `savedInstanceState` 回落、`ComparisonSession.videoOverlayEnabled` 默认参数、`ComparisonSessionCodec` 的 `offset + 25` 缺省；旧存档里已显式写 `true/false` 的仍按存档走，只有字段缺失才落默认。

**alpha 只能加在标识条自己身上，不能加在 Column 上**。`overlayAlpha` 的判据是「视频标识开 或 该路是独立路」，加在 Column 上会把性能条一起隐掉——真机报障「视频标识关掉后性能标识打不开」。同理 `PerformanceStrip` 与长按徽章原先被圈在 `VideoMetadataOverlay` 外面的 `graphicsLayer(alpha)` 层里，关掉视频标识后跟着一起不可见，现各自独立 `if` 渲染。

**水平内缩只有一份真源**。标识条与性能条曾各带自己的水平 padding（徽章在时差 2dp、不在时差 8dp），真机报障「两条左侧没对齐」。现统一 `OverlayHorizontalInset`，谁都不许再补，调用方只补垂直上提。

**上提键只认「上方那行徽章实际有没有占位」**（`badgeRowRendered`）。曾用含 `controlsVisible` 的量作判据 → 控件一显隐性能条就上下跳；曾用 `badgeShown` → markOnly 档不渲染徽章行，上提会悬空。

**「独立」标识的演化**：① 最早并进「视频标识」开关；② 改成三态（标识开=并入同一行常显 / 标识关=跟控件显隐 / 非独立不渲染）；③ 用户报「只有性能条时，独立徽章没有和显示性能条时并排」→ 补 `markOnly` 档：只开性能条时**不渲染单独的徽章行**，由 `PerformanceStrip(trailingDetached = true)` 在**末位**画「独立」（用户拍板落末位；放首枚会占掉 fps 的位置）。

该档的判据**只能用渲染后的纵向中心距**——两档在 `PerformanceStripOverlapOffset` 下纵向范围都相交，用「相交」分不出「同一行」与「上下两行」；退回两行实测中心距 73px，门锁 <6px。

**「独立」文字只在视频徽章一处**；detached 路无对齐关系，性能条漂移胶囊恒为 `'--'`（早期显示巨大残差）。
## 二、手势

**阈值用 `LocalViewConfiguration.touchSlop`（AOSP 8dp），不用固定 px**。初版写死 12px，3x 屏只有 4dp，比平台抖动阈值还小。调研过的先例：VLC 用 Δy/Δx>2 比例、mpv `min(w,h)/30`、CloudStream 2% 屏宽——无一家用绝对像素。

**轴向锁定**：单指拖动先判竖/横，锁定后本次不再改判，否则斜滑会同时触发音量与 seek。

**音量/亮度按手势起点判左右半屏**：用拖动中的当前位置会让手指滑过中线时中途换功能。

**竖滑必须用「起始值 + 浮点累计比例」**：每帧从「当前值 + 本帧位移」重算时，音量是 Int，`(当前 + 0.2).toInt()` 截断向零会让正增量永不进位、负增量每帧都生效——症状是下滑流畅、上滑丢失。

**亮度按时间节流（≥16ms）而不是按变化量去重**：按 1% 去重会「跨不过 1% 就不写」，观感像卡住。

**手势闭包经 `rememberUpdatedState(controls)` 读最新值**：`pointerInput` 的 key 只有 `video.id`/`gestures`（加 `controls` 会让拖动中的手势反复重启），闭包按值捕获创建那刻的 `controls` 快照，值型字段（`brightness`、`sourceVolumeOpenFor`）会永久停在初始值。

**双击分区**取 NewPipe 同款「左/中/右三分 + 中央播放暂停」（VLC 是 1/4-3/4、mpv 28/72）。初版双击只闪提示没真的 seek，用户报「有提示但不生效」。

**长按收尾必须另挂 `pointerInput`**：`detectTapGestures.onLongPress` 触发后不再有回调；漏发 hold-end 会永久污染速度/静音/音频。自动隐藏抑制在着手(down)即生效。

**长按只在播放态进入**：暂停态长按没有任何可感知效果，只会在画面上留一个假的「倍速播放中」徽章（用户报障）。YouTube 的长按快进同样只在播放态有意义。

**手势提示的生命周期**由 `GestureFlashLifetime` 统管：早期用「每帧重开计时」近似「常显」，手指按住不动就不再刷新，计时反倒在手指还按着时先到——真机报障「上滑亮度持续久一点，提示一直不消失」。

**视频表面按钮禁用默认涟漪**：`combinedClickable`/`clickable` 默认带 `LocalIndication`，在视频上表现为一块与控件形状无关的方形暗色块（真机现象：点静音图标闪方形暗块）；圆形按钮上尤其突兀。

**长按反馈形态**：环表达「还要按多久才生效」（倒计时），长按语义是「按住期间一直处于快进态」（状态），故弃环取徽章。徽章比步进键宽，放按钮上会把整行按钮间距推开（实测 34dp → 234dp），因此搬到视频区居中顶部；深色 0.6 alpha 在浅色视频底上实测可读。

**已知缺口**：`CroppedVideoPane`（裁剪/整帧路径）没有手势层，音量/亮度/进退/双击/缩放/长按全缺，`DetachedGestureCoverageTest` 以 `@Ignore` 记着，等方向拍板（补手势层 / 明示不支持）。
## 七、检查页

**ROI 状态三分离**：切换编辑模式不清除 ROI，只有「清除 ROI」才删除（曾出现切模式丢框选）。坐标归一化保存，视频尺寸/旋转/同画布网格变化时仍有效。

**实时闪烁仅 2 路**：非 2 路会话禁用选项并显示原因。

**指标初始为空**：点击「分析当前帧」后才显示，禁止预填演示数据。

**检查页手势显式传全关**：默认值恰好把音量/进退/双击都打开——这正是「设置里全关了依旧能用」那个 bug 的同源陷阱。
## 八、布局与工具条

**工具条胶囊化（2026-09-11）**：竖屏原为顶栏下的横向占位带，视频区因此损失约 52dp。

**不做毛玻璃**：Compose blur 糊的是自身内容，不是下层视频。

**液态玻璃（2026-09-24）**：用户要求工具栏加液态玻璃、可开关（默认开），参考 `Kyant0/AndroidLiquidGlass`。选它而非自绘/窗口 blur 的理由：它是**真折射**（`Modifier.layerBackdrop` 把下层内容录进 `GraphicsLayer`，玻璃件用 AGSL RuntimeShader 采样变形），与 `Modifier.blur`（糊自身内容）不是同一路径——所以上面「不做毛玻璃」的结论对它不适用，两条并存。**第一版真机报「没有液态玻璃效果、像盖了层白遮罩」**，三个根因：① **抄错了参考对象**——本工具栏是浮在内容上的横胶囊，对应 `LiquidBottomTabs`（`blur 8dp / lens 24,24 / 表面色 0.4`），我却抄了 `LiquidButton`（48dp 小按钮，`blur 2dp / lens 12,24`），参数按小尺寸调过，整条工具栏上折射弱到看不出来；② **表面色 alpha 给到 0.72**，取像素证实胶囊内 (238,228,205) 与胶囊外视频圆点 (246,195,142) 几乎无差别、图案被洗平，观感就是白遮罩，改 0.4 对齐参考；③ **滚动边缘渐隐用叠底色实现**（`background(渐变到胶囊底色)`），玻璃态等于叠第二层表面色（0.4+0.4→0.64），末端满 alpha 处硬台阶，用户报「图标不是渐渐淡出、是被截断的」→ 改 `DstOut` 真擦除（`scrollFadeMask`）+ 与内容同处 Offscreen 图层。**踩过的坑**：④ Robolectric 的 AGSL 编译器编译不了本库着色器（`error: 50: cannot swizzle value of type 'shader'`），`sdk=34` 直接抛异常 → 门改跑 `sdk=30`（正好覆盖 `minSdk 29` 降级路径），真折射只能真机验；⑤ Roborazzi `captureRoboImage` 录制本库 `GraphicsLayer` 会让测试进程 **SIGSEGV**（exit 139，稳定复现），换 `decorView.draw()` 进程内取像素即正常 → 玻璃不做出图用例；⑥ **门写了两次才合格**：第一次「左右两侧文字不同」→「像素不同」仅凭文字就成立（弱断言）；第二次渐隐门用「相邻像素无突跳」，但 `→Black` 与 `→White` 在 DstOut 下都无突跳、注入缺陷照样绿（**反向实验才暴露**，故新增门必须做双向验证）；最终渐隐判据改为「末端必须露出下层」。库作者在 issue #98 确认 `SurfaceView`/`TextureView` **无法被 backdrop 捕获**——本项目非 SDR 路正是 `SurfaceView`，采不到属已知边界。

**第二版：三档（2026-09-24 夜）**：用户报「这不是毛玻璃吗，哪里有液态玻璃效果」，并要三档。**根因不是参数没抄准，而是抄错了对应物**：`LiquidBottomTabs` 的 `lens(24,24)` 是按 **64dp** 高组件定的（占 37.5%），搬到本项目 **48dp** 胶囊上恰好等于半高 —— 而库着色器的 `refractionHeight` 是**折射作用带宽度**（`if (-sd >= refractionHeight) return 原样`），带子 ≥ 半高时**整个元素都在折射带内**，边缘采样被推到元素之外，观感就是「整片被拉糊」= 毛玻璃。所以「看着像毛玻璃」是几何问题，不是强度问题：调大调小 amount 都没用，必须让带子小于半高。改用与胶囊同高的 `LiquidButton` 取值 `blur 2dp + lens(12,24)`（`amount = 2 × band` 是库内所有组件的共同比例）。同时把「毛玻璃」独立成档——用户明确要求三分：默认（不透明外壳）/ 毛玻璃（只 blur 不折射）/ 液态玻璃（折射 + 轻 blur）。**教训**：抄参考数值时必须同时抄它的**尺寸前提**，`24/24` 脱离 64dp 就不成立；新增几何门 `refractionBandStaysInsideCapsule` 由常量与高度算出，正是为挡住「换个尺寸就失效」这一类。

**OOM 教训**：本轮 `testDebugUnitTest` 全量与既有 daemon 叠加，把 1.9G 内存 + 4G swap 打满、命令被 kill。恢复：`pkill -f KotlinCompileDaemon; pkill -f GradleDaemon; ./gradlew --stop`；判断看 `available` 与 `SwapFree`，不看 `MemFree`。

**自动隐藏**：分屏用 `nestedScroll` 预付滚动连接驱动，只认用户输入、不认甩动惯性；紧凑同屏/同画布/闪烁无滚动可挂，改由播放态驱动同一动画；横屏右列是占位列不压画面，故不自动隐藏。隐藏位移从窗口底边算起（导航栏 inset + 脚位），只移脚位会露出小半截。

**胶囊必须渲染在 Scaffold 内容层内**：页面离场变换挂在 Scaffold 上，放外面时页面飞走了胶囊还停在原地（真机现象：返回项目库时胶囊停留一段时间才消失）。

**弹层方向按位置定**：竖屏胶囊在底部，音量/亮度 popover 从按钮**上方**弹出。Popup 必须提升为窗口级定位——锚定 `horizontalScroll` 内子元素会错乱。

**edge-to-edge 手势条区横带三层坑**：`enableEdgeToEdge` 需显式 `SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)`（默认样式浅色主题垫白 scrim）；`window.isNavigationBarContrastEnforced` 关闭（手势模式系统自动垫对比层）；页面 Scaffold 背景会从面板下方露出——面板延伸到屏底解决。排查顺序：先看带子是否随主题翻转（系统层），再看是否页面背景色（布局层）。

**控制面板宿主**：主窗口浮层而非 Dialog，三分支统一。`Modifier.align()` 必须放 `AnimatedVisibility` 自身——写在被包的 Surface 上会编译通过但运行时脱离 Box 布局，面板从 (0,0) 排。竖屏：bottom sheet 从内容高起并封顶 66% 屏、面板延伸到屏底；横屏：右缘=end 60 + 挖孔 `displayCutout`。

**工具条滚动位置必须提升到页面层**：面板打开时胶囊整个离开组合，`rememberScrollState()` 若留在 `WorkspaceToolbar` 内部会被重置 → 关闭面板后工具栏回到最左/最上。

**`ColumnScope.AnimatedVisibility` 陷阱**：放在 `Column` 内且未加限定名时作用域扩展重载赢过顶层函数，报 "cannot be called in this context with an implicit receiver"。

**选择器出现/消失动画只能用权重插值**：`ChoicePillGroup` 是均分行，子项宽度由 `Row` 施加，`AnimatedVisibility(expandHorizontally)` 对它无效（会瞬间出现）。

**禁用 `SingleChoiceSegmentedButtonRow`/`SegmentedButton` 的理由**：它把选项缝在一起、内建描边、内用 `IntrinsicSize.Min` + 两趟 measure + 每按钮一个 `Animatable`（M3 1.3.1 实测三种昂贵手段），且默认勾图标须手动去掉。已实（证）测：`ControlPanelLayoutTest.panelLargeFontFull` 用 `LocalDensity(fontScale = 2f)` 高屏整页出图，面板内开关行用固定 `height(48.dp)` 会把提示行裁掉一半。

**「重置统计」行已于 2026-09-11 删除**（原在面板第三张卡；`onResetPerformance` 与其专用重置逻辑一并移除，性能标识改走自愈窗口。`performanceStates` 本身**仍在**（现用于每路性能态，`MainActivity.kt:2245` `performanceStates.clear()`））。
## 九、设置页

**形制**：分区标题用 `labelMedium` + `onSurfaceVariant`（主色小标题与页面里所有主色元素抢焦点，分组本身不是可操作项）；去掉组间 `HorizontalDivider`，由 `SettingsSection` 的上下间距分段；配色方案是一行 7 个圆形色点（方形卡 2 行 ×4 列占约 170dp 而信息量相同，圆点一行约 56dp）；导出反馈内联在「完成」上方（导出个日志要点两次「确定」，且 Popup 层级低于 Dialog）。

**「打点」已删**（用户拍板，`markRuntimeLog` 全链一并移除）。

**手势分组默认收起、亮度手势默认关**：亮度是全局显示设置，误触代价比该路音量高。

**手势设置必须一路透传且参数无默认值**：`VideoWorkspace` 曾漏传（收下 `gestures` 却没往下给），真机报障因此呈现两个看似无关的症状：**设置里把其他手势全关了依旧能用**（下游根本没读设置）、**亮度手势无论开关都不生效**（下游恒为默认 `brightness = false`）。当初是「有默认值 → 静默拿默认值」，`gestures` 就这么失效了六轮。

**两个设置页宿主都必须传 `onGestureSettingsChange`**：`MainActivity → HomeScreen` 曾只传了值、漏了回调，HomeScreen 落到默认空实现 `{}` → 从项目库进设置页时**任何手势开关都点不动**。危害链很容易误导排查：`brightnessEnabled` 默认 false 打不开 → 亮度手势必然无效；`volumeEnabled` 默认 true 不用打开就能用 → 症状呈「同一模式里音量能用、亮度不能用」的不对称。

**配色方案 7 → 5，色点形态重做（2026-09-14 拍板）**：参考图给的方向是「卡片分组 + 大块选择器 + 色点 + 带勾开关」，~~据此把 `AppPalette` 从 7 个砍到 5 个~~ **本段所述 `AppPalette` 机制已于 2026-09-19 整体废弃**：现行为 8 个 `ToneSeed` + 自定义色调，`app_palette` 键不再读取（`ui/theme/ToneSeed.kt:10`「旧 AppPalette 已删」、`MainActivity.kt:236`）。以下保留当时推理：当时把 `AppPalette` 从 7 个砍到 5 个（紫罗兰 / 蓝 / 绿 / 橙 / 玫红，删 `INDIGO`/`TEAL`）、色点从 30dp 放大到 44dp 并改用**双色勾**（白勾 + 深色描边，浅色主题用 `onSurface`、深色主题用 `onPrimary`）。砍配色的直接原因是**尺寸**：7 个 44dp 色点 = 308dp，320dp 窄机上色点之间一点空隙都不剩、选中环会被容器切掉（实拍 `ui-preview/settings-redesign/dot-style-44dp-320.png`，本地稿已删）；5 个 = 220dp，每个色点还能余约 12dp。

> **项目未上线、当前无外部用户**：砍配色只影响开发机上的本地偏好（`app_palette` 里若存了 `INDIGO`/`TEAL` 会回落紫罗兰），不需要写迁移代码，也**不需要**在交付说明里提兼容性。`AppPalette.fromStoredValue` 本就对未知值回落 `PURPLE`。（该机制已废，见上一段。）
>
> 被否决的备选：枚举保留 7 项、只在设置页显示前 5 个——`accent()` 会留下永不生效的分支，违反「新定义的函数/配置项必须有真实调用点」。
## 十、命名与已废字段

**「自动重播」vs「区间循环」**：两者都叫「视频循环」时一个名字指两个功能（工具栏的 `autoReplay` / 面板里的 A-B 区间）。面板内「同步恢复」只作分组标题，动作按钮叫**恢复对齐**，避免与分组标题及工具栏的恢复图标三名同词。

**布局模式命名**按两个轴组合：基准（逐路排版 ↔ 合成画布切片）× 取景（滚动看全 / 压进一屏 / 裁切 / 整帧）。旧名「分屏/紧凑同屏/同画布/同画布整帧」互相不成体系（单路时并不分屏、紧凑同屏的差别是能否一屏看全、整帧与分屏的单路整幅同词不同义）。

**已废 codec 槽不能删**：`audioSource`（第 5 位，单路出声入口已删）、`liveComparisonMode`（第 21 位，实时闪烁已删）——codec 按索引读写，删槽会让所有已存会话整体错位。另：`decode` 的字段数**上界**已去掉——上界原先硬编码成 36 与 encode 字段数正好相等，追加字段忘了抬高会让 `require` 失败，而存档读取是 `runCatching{}.getOrNull()`，于是**整条会话被静默丢弃**（用户看到「项目库里的会话无故消失」）。
## 十一、菜单与控件清单

**控件清单核对方法**：UI 重构/主题/面板重写后对比前后控件清单；若发现某控件消失，先用 `git log -S"<控件名>"` 找到它是哪个提交丢的、读懂当时的意图，再决定补回还是确认删除。2026-09-14 这样查出两条：①「音频源」下拉在 md3-live 重构（`0b1c600`）丢了消费点，退出前确认**删除**（连同 coordinator 的单路出声逻辑与 `InspectionSettings.audioSourceAfterReferenceChange`，只留 codec 位置槽）；②「含原始视频名的媒体信息」（`StatLine` + `metadataLabel`）在 `ee8b6be` 与「缓冲统计」开关一同被删，用户确认**不再补回**（视频文件名现在只在顶栏的会话名里出现）。

**「缓冲统计」开关已于 2026-09-11 删除**：它显示的是每路重缓冲次数/时长，与「覆盖层」开关不同类，且行内拼接重复分辨率导致信息失真。运行日志的 `buffer:end` 行保留（重缓冲数据仍可从日志取，去掉 count/total 字段，因为累计值只由这一处产出与消费）。
## 十二、设置页改整屏（2026-09-14 二次改造）

**起因**：用户指出列表形状该学参考图（分段、首末大圆角），改完后又要求「设置页改成独立界面」。

**调研结论（官方口径，不是自己拍的）**：
- [Android 设置指引](https://developer.android.com/design/ui/mobile/guides/patterns/settings)：「For 15 or more settings, group related settings under a subscreen」→ 本项目 20 项，「首页分类 → 二级页」是官方要求的形态；「Use visual or intrinsic containment and headings between groups instead of individual items」→ 容器分组优先于留白；「Don''t allow single pane settings items to stretch to full width, instead set a max-width」→ 宽屏限宽。
- [AOSP Settings 指引](https://source.android.com/docs/core/settings/settings-guidelines)：「if the form has several fields, consider using a full-screen dialog」→ 整屏对话框是官方认可形态（跟独立 Activity 同一类），不是野路子。
- [M3 转场](https://m3.material.io/styles/motion/transitions/applying-transitions)：「Both Android and iOS should use platform defaults for forward and backward navigation」+「Don''t use a Lateral transition for navigating hierarchical screens」→ **上下级页面切换不要左右滑**（左右滑属于同级 tab 切换，会误导层级关系）；现用的 Crossfade 反而合规，做成「从左滑入」才是违背规范。
- [Apple HIG](https://developer.apple.com/documentation/foundation/adding-a-settings-interface-to-your-app)：官方明说 iOS「There is no standard way」，按改动频率决定入口位置。

**被否决的方案**：新增 `AppDestination.SETTINGS` 当独立目的地。理由是仓库既有硬约束「不上 NavHost」——它的 flip/预测返回状态机是按「离场页有视频表面可飞」设计的（缩 0.9 + 右移 + 底层视差），插进一张纯设置页要么飞得莫名其妙，要么要改 5 处 `appDestination` 分支与离场页判定。选了**顶层覆盖层**：项目库/播放器全程留在组合里、`PlayerView` 表面不搬迁（不会黑帧），两个入口只翻同一个开关。

**顺带删掉的**：「开源许可」整行（连同它的 `AlertDialog`）——原先它是挂在设置弹窗里的窗口级弹窗，而设置页已不是 Dialog，再挂要多一套宿主；官方也明确「不要在设置里放许可信息」。当前依赖仅 AndroidX Media3 / Compose / Material 3，均为 Apache-2.0 且不要求应用内展示许可文本。用户拍板「关于」组保留、内容只留版本行。

**踩到的坑**：
1. 设置页是覆盖层 → 页面级 `BackHandler` 与 `PredictiveBackHandler` 都必须叠加 `!settingsOpen`，否则系统返回手势会命中底下的页面级预测返回，把对比页翻走、设置还盖在上面。
2. 覆盖层最初被写在了项目库那个「常驻底层」`Box` **里面**，层级错了。改成与它平级。
3. 离线出图门 `SettingsSegmentGeometryTest` 之前用「非背景色」判段边界，会把 3dp 缝并进卡里（5 段判成 1 段）；必须按**卡片色本身**判，且探针列不能取太左（会落进首段圆角）。
4. `SettingsDialogLayoutTest` 里「关于」组的锚点文案是「开源许可」，删掉那行后门变红——改成「版本」。
## 十三、设置页按参考实现的源码对齐（2026-09-15）

**触发**：用户装机后报 7 条，其中三条是「尺寸不统一」「字体字重不统一」「诊断页比设置页大」，并给出参考仓库 <https://github.com/LyraVoid/FolkPatch>，要求**按它的源码实现**而不是照截图目测。

**踩到的最大一个坑**：此前所有数值是「量参考截图 + 猜缩放比例」得来的，猜的是 3x，实际是 **360dp/4x**。于是整组数值系统性偏大（段间距 2dp→量成 2.7dp、内圆角 5dp→量成 6dp、卡边距 16dp→量成 36dp），而「每组数值都略大一点」正好解释了用户看到的「大了些」。拿到源码后全部直接抄常量：

| 项 | 抄来的值 | 出处 |
|---|---|---|
| 外圆角 / 连接圆角 | 16dp / **5dp** | `SplicedColumnGroup.CornerRadius` / `.ConnectionRadius` |
| 段间距 | **2dp** | 同文件 `targetTopPadding` |
| 卡横向边距 | **16dp** | `SplicedColumnGroup` 外层 `padding(horizontal = 16.dp)` |
| 导航卡行 | `padding(horizontal = 24.dp, vertical = 14.dp)`、icon 24dp、间隔 20dp、箭头 20dp、标题 **bodyLarge** | `Settings.kt` 的 `SplicedSettingsItem` |
| 开关卡行 | `padding(16.dp)`、标题 **bodyLarge** + `Spacer(4.dp)` + 说明 `bodySmall` | `ToggleSettingCard.kt` |
| 顶栏标题 | `titleLarge` + **SemiBold** | `Settings.kt` / `GeneralSettingsScreen.kt` |

**「不统一」的真实成因**：我方首页用 `titleMedium` + 18/16dp、开关行用 `bodyMedium` + `heightIn(min=48.dp)`、诊断行用 `bodyMedium` + 6dp 纵向内边距——**三套互不相干的规格**，导致同一屏里段高从 32.5dp 到 93.5dp。参考实现只有一套（段内 padding + bodyLarge 标题 + bodySmall 副标题 = 65dp）。改后首页 5 段全是 **65.5dp**（参考图 65.2dp），播放/手势/诊断/关于页的两行段全部 72dp、单行段 47.5dp。

**保留的一处偏离**：参考实现的单行段（只有一行时）也撑到 65dp，我方诊断/关于页以 `padding(vertical = 12.dp)` 让单行段落在 47.5dp——行内是按钮/开关，48dp 触控目标足够，不必额外留白。

**其它同批改动**：功能名去口语化（轻按两下可进退 → 双击进退、轻按两下的时间延迟 → 双击时间间隔、滑动可进退 → 滑动进退、记住亮度级别 → 记住亮度）；双击时间间隔的 6 档加右缘渐隐提示（`scrollState.canScrollForward` 驱动，滚到底自动消失）；「开源许可」加回（用户要求，改由 `AlertDialog` 承接）；设置页接入返回预测动效；项目库在手机上恒竖屏。
## 十四、第二轮真机反馈（2026-09-15）：字重收口与关页闪屏

**用户报 6 条**：横屏返回项目库转竖太慢、二级页也要返回预测、去掉设置页版本页脚、字重统一到项目各处、从设置页返回闪一下设置页画面、多用并发任务。

### 字重：真源一直在，被系统性绕过

`ui/theme/Type.kt` 的 `AppTypography` **本来就是唯一真源**（8 个角色的字重全部显式定义，不是走 M3 默认）。问题是有 **16 处就地 `fontWeight =` 覆盖**绕过了它，包括我自己上一轮照参考实现加的那处（把已是 Bold 的 `titleLarge` 压回 SemiBold）。后果是同一语义在不同页面各成一个字重——子代理审计实测：**「卡片标题」5 种组合**（16/Bold、16/SemiBold、16/Normal、14/Normal、14/Bold）、顶栏 2 种、AlertDialog 标题 2 种。

收口动作：`Type.kt` 补 `headlineSmall`（M3 的 `DialogTokens.HeadlineFont` 指向它，不定义则 8 个弹窗标题全落 24sp/Regular，有人因此就地补 Bold 造出「24/Bold 孤例」）与 `titleSmall`（14sp/Medium，行内强调与等宽数值的语义位，此前全项目未使用）；删掉 13 处 `fontWeight =` 覆盖、把 3 处硬编码尺寸归位；`ChoicePill` 里复制三遍的「选中 Medium / 未选中 Normal」收成单点函数 `pillLabelWeight()`。

### 关页闪一下设置页：复位的时机错了

`closeSettings()` 里与 `settingsOpen = false` **同拍**复位预测返回进度。但退场动画还要跑约 300ms，这期间覆盖层仍在画，而复位 = 离场页恢复 identity = **完全可见**——用户看到的就是「退出设置页时闪一下设置页画面」。改成复位放在覆盖层 `DisposableEffect.onDispose`（真正离开组合那一刻）：早一拍会闪，晚一拍下次打开会带着上次位移。这与页面级 `predictiveResetPending` 是同一个坑的第二次出现。

### 转竖太慢：等错了时机

`applyOrientation()` 原本只挂在 `LaunchedEffect(appDestination)` 上，要等新目的地组合出来才跑，中间隔着预测返回的收起动画（几百毫秒）。改成在 `appDestination = PROJECTS` **赋值同拍**调用。

### 其余

二级页进出的返回预测动效（作用在子页内容上，顶栏不动；与 MainActivity 的关页处理器按 `enabled` 互斥，靠 Compose 返回回调的 LIFO 顺序天然分流）；设置页版本页脚删除（版本只在「关于」组）。
## 十五、第三轮真机反馈（2026-09-15）：设置页三条时序缺陷

### 二级页返回「只有内容在缩放」

变换挂在了内容 `Column` 上，顶栏 `TopAppBar` 在 `Scaffold` 里、不受影响 → 顶栏原地不动。主页面那套（`CompareScreen.flipModifier`）本来就是套在 **Scaffold** 上的。把 `subFlip` 上提到 `Scaffold(modifier = ...)`，层级对齐。

### 返回后立刻点设置点不动；再返回闪一下设置页

同一处代码造成的两个症状，都出在「复位时机」这一次改动上。复位只有**两个安全时机，缺一不可**：

| 复位位置 | 后果 |
|---|---|
| `closeSettings()` 同拍 | 淡出动画期间离场页恢复 identity → **闪一下设置页画面** |
| 覆盖层 `DisposableEffect.onDispose`（当前） | 正确 |

而只有 `onDispose` 会漏掉一种情况：**退场动画期间重新打开设置**——覆盖层是被**复用**的，`onDispose` 永不触发，`progress` 停在 1 → 整页被 `flingTargetPx` 平移到屏外（约一屏宽 + 96dp）→ 用户点不到顶栏的 `×`。故 `openSettings()` 必须**强制清零**，与 `onDispose` 成对。

两条约束写成一道门 `SettingsOverlayWiringTest.predictiveProgressResetIsPaired`，双向反向实验均实测变红（删 `openSettings` 清零 → 红；把复位搬回 `closeSettings` → 红）。

### 横屏返回项目库转竖仍要等

上一轮把 `applyOrientation()` 挪到了换页处同拍，但**排在 `saveSession()` 之后**——存盘是主线程同步写盘（snapshot 序列化 + 写文件，实测约 200ms），于是顺序变成「先卡 200ms 再发转向请求」。改成 `applyOrientation()` → `appDestination = PROJECTS` → `saveSession()`：转向请求先发出去让系统开始转，存盘那 200ms 与转屏动画并行。
## 十六、第四轮真机反馈（2026-09-15）：设置页三条，其中两条是上一轮自己修的产物

### 二级页返回先「白屏一下」

设置页只有**一层** `Scaffold`，二级页和首页是同一个 `Crossfade` 的两个状态。离场动效把整层 alpha 推到 0（`closingAlpha` 前 20% 清零）后，底下**什么都没有** → 露出的是更外层 `Surface` 的底色 = 一整屏空白。

对照项目库/播放页那一套，它们本来就是「底层常驻 + 前景飞走」：飞走时露出的底层是真实内容，所以没有白屏。设置页缺的正是这层底。

改成 `Box { 首页层（常驻）; 二级页层（叠上去做动效） }`，两层各有自己的顶栏与内容（`SettingsLayer` 复用一个私有 Composable）。顶层要 `pointerInput { detectTapGestures { } }` 吞掉空白处点击——否则点子页空白会命中底层的首页卡片、打开另一个设置组。

### 返回后立刻点设置偶尔没反应

上一轮我把复位挪到 `openSettings()` 之后，漏了另一半：**关页那一发 450ms 补间动画没有任何机制取消它**。用户在动画途中重开设置：

① 动画下一帧继续写 `settingsPredictiveProgress`（`from + (1-from)*t`）把刚清零的进度顶回 1 → 页面被平移到屏外；
② 动画末尾执行它闭包捕获的 `onDone()` = `closeSettings()` → 把刚打开的设置又关掉。

加上代际号（`settingsSettleGeneration`）与句柄 `settingsSettle`：`openSettings()` 里 `++` 并 `cancel()`，动画的 update/end 回调先比对代际号再生效。同款机制项目里已有先例（`settleGeneration` / `predictiveSettle` 用于页面级）。

### 横屏返回项目库还是要等

上一轮我为了「先转屏再存盘」调整了顺序，**把 `applyOrientation()` 放到了 `appDestination = PROJECTS` 之前**——而它正是按 `appDestination == PROJECTS` 决定要不要强制竖屏的。排在赋值前读到的是 `COMPARE`，算出普通偏好值 → 等于没转，只能等下一拍 `LaunchedEffect(appDestination)` 补救，于是又回到「等一下才竖」。

正确顺序三步：`appDestination = PROJECTS` → `applyOrientation()` → `saveSession()`（转屏须在存盘前，因为存盘是主线程同步写盘约 200ms）。

### 三道门

`SettingsOverlayWiringTest` 新增三条：`subPageFloatsAbovePersistentHomeLayer`（首页层不得被条件包住）、`predictiveProgressResetIsPaired` 补上「openSettings 必须 cancel+递增」、`returnToProjectsOrdersOrientationBetweenDestinationAndSave`（三步连写、且不得出现「存盘→转屏」）。三条均做反向实验确认会红——其中第一条**第一版是假门**（正则只匹配紧邻的 `{\s*SettingsHome`，而反例中间夹了一层 `SettingsLayer(...) {` 就被放过），补 `[^}]*` 后才真的红。
## 十七、第五轮真机反馈（2026-09-15）：转屏时机定案 + 动效统一 + 导出弹窗

本轮拿到了实际运行日志 `guanlan-runtime-log_0915-2116.txt`（145 行），三件事里有两件直接由日志定案。

### 转屏「还是要等一下」：第三次，这次有读数

日志时间线（两次返回都一样）：

| 时刻 | 事件 |
|---|---|
| 21:16:39.733 | `flip: fling from=0.07 dur=450ms`（松手，飞出动画开始） |
| 21:16:40.194 | `flip: commit`（动画跑完，才执行 `performBack` → `applyOrientation()`） |
| 21:16:40.337 | `activity:configChange orient=1`（系统真的转了） |

关键读数：**松手 → 转屏请求间隔 604ms**，而 `applyOrientation()` 本身只要约 1ms（它与 `configChange` 同毫秒）。也就是说这 604ms 全部是「等飞出动画 + 中间的多路暂停与存盘」。

前两轮我在改的是 `performBack` **内部**的顺序（`applyOrientation` 相对 `appDestination`/`pauseAll`/`saveSession` 的位置），那只能省下 142ms 与 200ms 两段；真正的大头是**根本没在松手时发请求**。血里还有一条独立证据：`hot` 栈采样显示 `MainActivity.applyOrientation ⟸ MainActivity$settlePredictiveBack$2$2.onAnimationEnd`——转屏确实是在动画末尾被调用的。

改法：`settlePredictiveBack` 的提交分支一进来就 `applyOrientation(AppDestination.PROJECTS)`（传目标页，不动 `appDestination`——提前换页会让飞出中的工作区被立刻卸载，可见跳变）；手势取消分支补 `applyOrientation()` 还原（否则「手势取消了、屏幕却转竖了」）。

### 「返回预测统一用播放页效果」

原本两套曲线并存：工作区提交段用 `PathInterpolator(0.05, 0.7, 0.1, 1)`，设置页与二级页各自写了一条（设置页误用 `slideFraction` 当提交插值器）。三条曲线三个观感。抽成 `PredictiveBackMotion.commitInterpolator()` / `cancelInterpolator()` 单一真源，四处离场页（工作区、检查页、设置页、设置二级页）全部改读它；圆角也统一经新增的 `rememberDeviceCornerRadiusDp()` 取设备真实窗口圆角。

### 「从二级页返回会闪一下」

`animateSubPage` 在 `onAnimationEnd` 里 `onDone()` 之后紧接着把 `progress`/`fling` 清 0。但 `graphicsLayer {}` 的块是**绘制期**求值、不是重组期：同一拍里「清 0」与「移除子页层」会让绘制跑在重组之前，画出一帧 identity 的子页盖在首页上。改成**进子页时**复位（`SettingsHome.onOpen`），与设置覆盖层那套配对复位同构。

### 日志导出改弹窗

原先是诊断页内的一行文字（当时理由是「Snackbar/Popup 宿主层级更乱」）。改成 `AlertDialog`，宿主是本覆盖层自己——**不能用 `MainActivity.statusMessage`**，它的宿主是 Popup，设置页开着时会被整个盖住等于没提示。出图门 `diagnosticsWithFeedback` 随之调整：弹窗有自己的窗口，`onRoot()` 会因「找到 2 个 root」失败，改用 `isDialog()` 那个窗口断言与出图。

### 新增门

`SettingsOverlayWiringTest` 补两条：提交段必须提前发转屏（`settlePredictiveBack` 里 `applyOrientation(AppDestination.PROJECTS)`）、取消分支必须还原方向。均做反向实验确认会红。
## 十八、第六轮真机反馈（2026-09-15）：返回预测「统一」到底统一什么

用户说「返回预测没有统一啊，设置页、子页面返回底层没有阴影效果」——前半句我上一轮理解成「曲线统一」就收工了，实际有**四类**不一致，逐处比对才全部暴露：

| # | 不一致 | 后果 | 修法 |
|---|---|---|---|
| ① | 二级页圆角调 `foregroundCornerRadiusDp(p)` **漏传第二个实参** → 落回 32dp 常量 | 同一次返回里三个页面圆角不同 | 传 `subDeviceCorner` |
| ② | 设置页、二级页**压根没画底层 scrim** | 离场时底层全亮，比播放页返回亮一档 | 各补一层 `backgroundScrimAlpha` |
| ③ | 设置页补间误用跟手曲线 `slideFraction` 当提交曲线；页面级取消段误用提交曲线常量 | 三段行程的手感不一致 | 全部改取 `commitInterpolator()`/`cancelInterpolator()` |
| ④ | 设置页/二级页手势起跳只清 `fling` 不清 `progress` | 上一轮动画被取消后残留进度，新手势第一帧视口突跳 | 两处都补清 `progress` |

根源是「同一套动效有四个消费点、每个都手写一遍变换链」。收口方式：把 `PredictiveBackMotion` 的原语作为唯一入口，并用门把四类漏法都钉住。

### 门自身踩的两个坑（都是「假门」）

`everyExitingPageUsesDeviceCornerAndScrim` 第一版判 `src.contains("backgroundScrimAlpha")`——但 `MainActivity.kt` 里**工作区那一处**就能让「设置页那处被删」蒙混过关，反向实验实测**没红**。改成按文件**计数**（MainActivity 2 处 = 工作区→项目库、设置页→底层）后才红。

第二版又因**注释里也提到函数名**而多数一处（`SettingsDialog.kt` 数出 2），先把注释行剔掉再计数才稳定。

`allExitingPagesShareTheSameMotionPrimitives` 同理：第一版把插值曲线也要求 `CompareScreen.kt` 出现，而它只是消费者（动画住在 `MainActivity.settlePredictiveBack`），门错了不是代码错了——按「变换原语 / 补间曲线」分两组判。
## 十九、返回动效改形态（2026-09-15）：去缩放、两层相对平移

用户原话：「返回动画不再缩放，而是底层和顶层相对平移，层级还是那个效果（只需去掉缩放），层级需要改变（保持变暗），返回的线性幅度增大一些。」

「层级」两次表述字面相反，按规则**先问再动**（用户答：指底层表现要改，不是叠放顺序；幅度取顶层 25% / 底层 −8%）。定案：

| 维度 | 改前 | 改后 |
|---|---|---|
| 顶层缩放 | 1 → 0.9 | **恒 1.0** |
| 顶层平移 | 右移约 5% 屏宽（右缘离屏 8dp） | 右移 **25%** 屏宽 |
| 底层 | 左移 3%「视差」（几乎不动） | 左移 **8%**，与顶层构成相对平移 |
| 跟手曲线 | 系统 `PathInterpolator(0.1,0.1,0,1)`（前快后缓） | **线性** `clamp(progress)` |
| 提交段 / 圆角 / scrim | — | 不变 |

两条实现细节：

① `foregroundScale()` **不删**、改成恒返回 1f。四个离场页都调它，删掉等于「各自删一行」，下次想加回缩放找不到收口处。

② 设置页的首页层（底层）原本**完全不动**——只给子页加了位移时，两层是「一层动一层钉住」，读起来仍是浮卡而不是翻页，与工作区→项目库那套（底层 `backgroundShiftPx`）不一致。给首页层补上 `homeShift` 变换。

「不缩放 + 位移线性 + 两层反向」三条都写进 `PredictiveBackMotionTest`（新增 4 条：不缩放（逐点断言 21 个采样）、顶层 25% 且半程线性、底层反向、位移单调 + 越界 clamp）。反向实验（把缩放与曲线加回来）实测两条红。

> 旧常量 `MAX_SCALE` / `EDGE_MARGIN_DP` 随之删除（无引用），`backgroundParallaxFraction` 改名 `backgroundShiftPx`。
## 二十、返回动效第三次定形（2026-09-15）：两层同向推进一整屏

用户否掉上一版（「方向错了」）后给出准确描述：「**顶层和底层的都向右移动，顶层刚好消失，底层也刚好完全出现的线性动画效果**」。

先做 HTML 交互原型（本地稿 `ui-preview/back-motion/index.html` 已删、未入库；4 种方向可拖可比）确认几何，并当场问清了两个会再次翻车的点：

① **底层是自己滑进来还是一直不动**——「刚好完全出现」有两种解法。用户选「甲：从左侧滑入补位」，于是几何闭合为
   顶层 `x = W·p`、底层 `x = W·(p−1)`：两层**速度相同、方向相同、右缘始终相差一个屏宽**，所以全程既无空隙（不会露白）也不会重叠，p=1 时顶层正好整屏出屏、底层正好整屏占满。

② 由此推出两个必须**删掉**的东西：提交段的额外 96dp 飞出（`FLING_DISTANCE_DP`）与离场页淡出（`closingAlpha`）——只要多飞 96dp 或多一层淡出，「刚好」那一刻就不成立。两者连同 `closingAlpha` 函数一并删除。

### 又一个「静止态没被条件包住」的 bug

底层位移挂成了无条件 `Modifier.graphicsLayer`——而 `backgroundShiftPx(0f, W) = −W`，静止时首页被整页推到屏幕左边。表现是设置首页**整片空白**。

**是出图门抓到的**（`SettingsSegmentGeometryTest` 报「这一列上找不到卡片色」），不是我看出来的。修完补了源码门 `backgroundShiftIsOnlyAppliedWhileGestureActive`（两处底层位移都必须被手势条件包住），反向实验确认会红。

### 门与测试的同步

`PredictiveBackMotionTest` 重写为新几何：`bothLayersAdvanceTogetherAndTileExactly`（两层右缘必须相差恰好一个屏宽）、`atGestureEndTopIsGoneAndBottomFillsScreen`（p=1 的两端）、`linearNotCurved`（半程必须正好一半，显式排除系统曲线给出的 0.895）、`flingTargetEqualsOneFullScreen`（提交终点必须**等于**跟手到底的位移）。
## 二十一、拿实拍视频定参（2026-09-16）：酷安返回手势的逐帧实测

用户给了 12s 录屏（1080×2376，酷安 App 的返回手势），要求「我要视频中的这个效果」。**不靠眼睛猜**，用 ffmpeg 抽帧 + 像素剖面做定量测量：

### 测法

抽 60fps 灰度帧 → 取中间水平带求 `|Δ列|` 的平均剖面 → 最强竖直边 = 顶层页左缘；同时在顶层左侧条带（一定是底层内容）上做逐帧互相关，求底层内容自身的位移。

### 读数

| 量 | 实测值 |
|---|---|
| 跟手段顶层位移 | x 40 → 290（@540 半分辨率）= **7.4% → 53.7%** 屏宽 |
| 跟手是否匀速 | Δedge ≈ **2.2px/帧** 恒定 → **线性** |
| 底层自身位移 | ≈ **2.3px/帧** → 与顶层 **同速同向** |
| 提交段 | 1.95s 释放 → 2.07s 完全离屏 = 约 **900ms** |

### 定案与踩到的坑

跟手用 `0.537W`、补完 `900ms` 到整屏、底层 `= 顶层位移 − W`。
**时长已改**：`FLING_DURATION_MS` 于 2026-09-16 由 900 改为 **450**（`navigation/PredictiveBackMotion.kt:74`）。本节及其后各节出现的 900ms **均为此前的实测读数**，不是现行值。

**底层函数的第一个版本传错了参数**：写成 `backgroundShiftPx(progress, W)`，即底层只跟随 `progress`。跟手段看不出问题（两层都动），但**松手段脱节**——顶层被 fling 补到整屏、底层还停在 `0.537W − W`，最后几帧直接露白。改成入参 = **顶层当前实际位移**（已含 fling 补完量），两个函数由同一个值驱动。

另一处「读表读错」：我看到「释放点 53.7%」就先写成了跟手终点。实际 53.7% 只是**用户松手那一刻**的位置——松手后页面还在继续加速推进（2.05→2.07s 冲到 382/540=70.7% 才换页）。跟手终点与提交终点是两个量，不能混。

### 门

`PredictiveBackMotionTest` 按实测重写：两层恒差一屏、跟手终点 = 0.537W（且断言 < 0.6W，防止又改回整屏）、提交终点 > 跟手终点（保证有补完段）、补完段末帧底层必须落到 0（防脱节）、`FLING_DURATION_MS == 900`、跟手半程 = 一半（线性，显式排除系统曲线给的 0.895 倍）。
## 二十二、返回动效第四次定形（2026-09-16）：同向 1/4 速的叠加视差

用户否掉「两层同速推进」那版（「方向还是不对」），改给三张截图 + 一段视频当基准。

### 测法（全部逐像素，不目测）

图2 是底层全屏（未暗）的参照帧。把图1、图2 左侧露出条带在图2 上做**一维互相关**，得到「底层内容此刻在底层页面里的水平位置」；顶层左缘直接按白底连续段找。

两点拟合 `底层 = −k·W·(1−p)` 得 **k = 0.25**（误差 0.5px / 1.2px @1440 宽）；拿视频 12 个采样点交叉验证，误差 2.7~3.7px（@540 宽）——两个独立数据集互证。

暗化同样用「同内容亮度比值」测：图1 比值 0.552、图2 0.593 → 线性拟合 `alpha = 0.5·(1−p)`（误差 0.002/0.007）。RGB 三通道比值完全相同（0.552/0.553/0.552）→ **纯黑遮罩**，不是带色叠加。

### 定案

| 量 | 值 | 依据 |
|---|---|---|
| 顶层 | `x = W·p` | 跟手上限 = 整屏（用户确认「从右滑到左，整个顶层划出去」） |
| 底层 | `x = 0.25·(顶层x − W)` | 同向向右、1/4 速；p=1 时归位 0 |
| 暗化 | `0.5·(1 − mergedProgress)` | 越划越亮，到底完全不暗 |

### 三次方向错误的分界

同一个手势我改了四版：**反向**（2026-09-15）→ **同速同向**（2026-09-16 上午）→ **1/4 速同向**（其实还有一版「只有顶层动」）。三次错的共同原因是**只拿文字描述去反推几何**，直到用户给出「两张不同时刻的截图 + 一张参照帧」这种**可测量**的输入才一次定准。教训写进流程：拿到可测量材料时先做拟合，不要先读一段话再动手。

### 门

`PredictiveBackMotionTest` 按实测重写：底层 = 0.25·(顶层−W)、方向必须同向（反向会红）、跟手上限 = 整屏、p=1 时底层归位 0、暗化两个实测采样点（p=0.101→0.448、p=0.180→0.407）、`mergedProgress` 连续性。反向实验（改回反向 1/4 速 + 0.537 跟手上限 + 恒定暗化）实测 **8 条全红**。
## 二十三、点击进入的动画 + 「点了没反应」的同类排查（2026-09-16）

用户报「**其他地方**也出现了返回设置页然后立即点击设置点不了」，并要求「参考它源代码写出点击进入的动画」（FolkPatch）。

### 一、同类排查（用户报的是一个点，实际是三处）

全项目补间动画清单：`settlePredictiveBack`（页面级）有代际号、`settleSettingsPredictive`（设置页）有、**`animateSubPage`（子页）既无代际号也无 cancel 句柄**。

子页那处的失败机理与设置页那处**完全相同**：用户「从子页返回首页、立刻再点某个组」时，上一发 340ms 补间仍在跑 ——

① 它的 `addUpdateListener` 下一帧把刚清零的 `subProgress` 顶回 1 → 子页立刻又飞出屏；
② 它的 `onAnimationEnd` 执行捕获的旧 `onDone()` → **把刚打开的子页关掉**（`currentGroup = null`）。

两件叠加 = 用户看到的「点了没反应」。修法与设置页同款：`subSettleGeneration` + `subSettle` 句柄 + 两处守卫（update 监听 / 结束回调），并在 `onOpen` 里 `cancel()` + 递增。

### 二、门的第一版是假门

先写的是「`SettingsDialog.kt` 里必须有 `subSettleGeneration` 这个标识符」——反向实验（删掉递增）**没红**，因为标识符在声明处、`onOpen` 递增处都还在。改成**按函数体切片**判（取 `private fun animateSubPage(` 到下一个顶层 `private fun` 之间），再断言「必须有 `subSettleGeneration++`、必须有 cancel、守卫出现 ≥2 次」，反向实验才真的红。

### 三、点击进入动画（照 `LyraVoid/FolkPatch` 的 `NavTransitions.kt`）

读参考实现（179 行全文）得到的关键定义：

| 时机 | 参考实现 | 本项目落地 |
|---|---|---|
| 进入设置页 | `slideInHorizontally(initialOffsetX = { it })`（从右缘整屏滑入） | 子页进度 1 → 0，顶层 `x = W·p` 自然给出整屏滑入 |
| 首页随进入 | `slideOutHorizontally(targetOffsetX = { -it / 4 }) + fadeOut()` | 首页位移 `0.25·(顶层−W)`（**与实测拟合一致**）+ alpha 淡出 |
| 返回 | `popExitTransition = scaleOut(0.9) + fadeOut()` / `popEnterTransition = slideInHorizontally(-it/4)` | 已有（离场缩放那套） |
| 时长 | 进入未指定 spec（Compose 默认 spring）；同文件淡入淡出用 `tween(340)` | 取 340ms，曲线 `enterInterpolator` |

**参考实现的底层 `-it/4` 与上一节的实测拟合值 0.25 完全一致**——两路独立证据互证，这个数可以放心。

### 四、差点发出一个双倍压暗的 bug

给首页层加 `alpha = mergedProgress(p)` 之后，**scrim 仍在画**：p=0.5 时首页亮度变成 `0.5 × 0.75 = 0.375`，而实测应为 `1 − 0.5×0.5 = 0.75`。

根因：scrim 与「首页自身 alpha」是**两条互斥通路** —— 手势/返回路径只走 scrim（实测首页 alpha 恒 1），点击进入只走首页淡出（参考实现是 `fadeOut`，不叠 scrim）。加 `subEntering` 状态把两者分开。
## 二十四、「点不了 / 回不去」的真根因（2026-09-16 第 5 轮）

用户连报五条，日志（`guanlan-runtime-log_0916-1340.txt`）只覆盖**进程启动后约 6 秒**（安装 13:37:23、首行 13:40:30、末行 13:40:36），**不含所描述的操作**，没有 `flip:` 行可读。改从代码落地。

### 真根因：补间的 onDone 没有复核前置条件

这是本会话第三次修同一个家族，前两次只修了「谁去 cancel 动画」，**没修「onDone 无条件执行」**：

```
t=0    松手 → settlePredictiveBack(1f) { performBack() }，这发补间跑 900ms
t=X    用户已经点了视频 → appDestination = COMPARE
t=900  onAnimationEnd → onDone() = performBack()
       performBack 看 appDestination == COMPARE → 把页面又切回 PROJECTS
```

表现就是「从播放页回到项目库立即点视频不会立即进入」。**补间代际号拦不住它** —— `onAnimationEnd` 是在 `settleGeneration++` **之后**才调 `onDone()` 的。

修法：调用点捕获出发地，落地复核。三处同款（页面级 `appDestination` / 设置页 `settingsOpen` / 子页 `currentGroup`）。

### 我自己在本轮引入的 bug

「点击进入子页」那发补间 `target=0f`，而 `animateSubPage` 的收尾写成 `if (target >= 1f) onDone()` → **回调永不执行** → `subEntering` 永卡 true →

- 首页 `alpha = mergedProgress(...)` 返回时从 0 起 → **返回先闪一帧空白**；
- scrim 条件 `subActive && !subEntering` 恒 false → **永不压暗** = 用户报的「其它地方暗度和播放页不一致」。

### 返回处理器没让位 → 无限循环

覆盖层 `settingsOpen=false` 后仍在做 300ms 淡出、composable 还活着，而子页那两个返回处理器只判 `currentGroup != null`、**不判设置页是否还开着** → 系统返回被它吃掉，只把 `currentGroup` 置空（用户看不到任何变化）→「回不到项目库、只能一直循环」。补 `overlayVisible = settingsOpen` 让位（与 MainActivity 两处口径一致）。

### 首次进入播放页/检查页没有动画

参考实现 `NavTransitions.kt` 里非底栏路由进入用 `slideInHorizontally(initialOffsetX = { it })`。本项目此前**只在返回方向有动效**。加 `entryProgress`（与 `predictiveProgress` 分开持有，避免两套状态互相复位），由 `LaunchedEffect(appDestination)` 驱动一次 340ms，复用同一套位移原语。

### 门又踩一次假阳性

`subPageCallbackRunsOnEnterToo` 第一版**对自己的注释报警**——那段注释里就写着错写法 `if (target >= 1f) onDone()`（用来说明为什么不能那样写）。加「先剥注释行」后才准。这与上一节「按函数体切片」是同一类教训：**源码门必须先把注释与别处引用排除掉**。
## 二十五、连续快滑把手势取消当成返回撤销（2026-09-16 第 6 轮）

用户：「没法从设置页子页面连续返回到项目页，会在设置页无限循环返回，手势是立即滑动返回立即松手」，
并附 `guanlan-runtime-log_0916-1433.txt`（这份覆盖了操作，是**决定性证据**）。

### 日志钉死的机理

```
55.791  flip: fling from=0.06 dur=900ms    提交段启动
56.542  flip: fling p=1.00 f=1.00          已推进到终点
56.543  flip: settle 1.00->0.00 dur=240ms同一毫秒整发被撤销
57.383  下一次手势 trace dest=COMPARE      页面根本没换（此后无 flip: commit）
```

`flip: settle` 只由 `catch (CancellationException)` 触发，而它第一件事是
`predictiveSettle?.cancel()` —— 把已经推到终点的提交动画连同 `onDone()` 一起废掉。

关键认知：**`CancellationException` 不只表示「用户中途取消了手势」**。
`PredictiveBackHandler` 的协程在处理器被重新注册/新一轮手势接管时同样被取消。
用户「立即滑动返回立即松手」＝ 连续快滑，于是**上一发已经决定的返回**被下一发撤销掉。

修法：三个处理器各持「提交中」标志（`predictiveCommitInFlight` / `settingsCommitInFlight` /
`subCommitInFlight`），松手提交时置位、落地时清；`catch` 里 `if (!commitInFlight)` 才滑回。

### 「松手时返回动画慢一点结束」

原来提交段用 `PathInterpolator(0.05, 0.7, 0.1, 1)`（系统 Emphasized 系）。真机日志实测
900ms 的行程里**前 90ms 就走完 0.06→0.62**，剩下 800ms 只在 0.62→1.00 之间爬——
观感就是「一松手瞬间飞走、然后拖着不动」，用户读成「结束得太快」。改**线性**，
位移均摊到整段。与跟手段的线性口径也一致（用户此前同样要求过）。

### 「进入播放页的动画太快了，还会导致卡顿」

两件事，第二件是我自己上一步引入的：

| 问题 | 机理 |
|---|---|
| 太快 | 340ms 取自参考实现里**淡入淡出**分支的 `tween(340)`，配减速曲线后肉眼只剩一瞬 → 改 420ms |
| 卡顿 | `flipActive = ... \|\| entryProgress.value > 0f` 在**组合期**读动画浮点值 → 动画每帧重组整个 `CompareScreen`。真机日志 `frame ui=98fps p99=33 max=107 slow=24/246`，hot 栈正落在 `CompareScreenKt.VideoPane` |

第二件与同文件既有的设计铁律直接冲突：「逐帧进度只在 `graphicsLayer` 绘制期读，
不参与组合」。改成组合期只读布尔 `entryActive`（起手 true 挂图层、结束 false 卸掉），
浮点值只留在绘制期。

### 门

| 门 | 内容 |
|---|---|
| `committedBackCannotBeUndoneByLaterGesture` | 三处标志存在 + `catch` 分支必须先判它 |
| `commitPhaseIsLinear` | 逐点断言插值器输出等于输入 |
| `enterDurationIsLongEnough` | `ENTER_DURATION_MS == 420` |
| `entryProgressIsNotReadDuringComposition` | `flipActive` 那一句不得出现 `entryProgress.value` |

**自实现线性插值器**：`android.view.animation.LinearInterpolator.getInterpolation` 在普通 JVM
单测里是 not-mocked（抛 RuntimeException），用它门就只能退化成判字符串。改纯 Kotlin
`object` 后 `commitPhaseIsLinear` 才真的量到数值。

**这一轮的门又踩了两次假阳性**（同一类，第三次）：
① `committedBackCannotBeUndoneByLaterGesture` 第一版正则匹配到了**注释**（注释里
   正引用着 `CancellationException` 与 `CommitInFlight`），反向实验**没红**；
② `entryProgressIsNotReadDuringComposition` 第一版判「全文不得出现 `entryProgress.value`」，
   而它出现在 `graphicsLayer{}` 里是**正解** → 对自己的正解报警；改成只判 `flipActive` 那一句，
   又因为该表达式跨三行、正则只吃第一行而**再次没红**。
教训固化：源码门一律「先剥注释 + 按语义切片（表达式取整段，不取第一行）+ 反向实验必须红」。
## 2026-09-20 工具栏「功能栏自定义」：真机报障 5 轮与根因

**背景**：用户要求工具栏不再写死位置，而是**功能栏自定义**（放哪些功能、什么顺序），
编排入口按用户给的参考图做成**弹窗**（否决了「长按工具栏就地编辑」）。存档随会话走，
用 `id=L|R|S|H` 的字符串形态（`session/` 不得 import UI 类型，同 `displayMode` 存 `"SPLIT"`）。

**被否决的外部方案**：官方 `Modifier.dragAndDropSource/dragAndDropTarget` 是给跨组件/跨应用传
`ClipData` 的（拖动影子 + 数据封装），对「同一页内重排」过重；第三方重排库本项目一律克制依赖。
最终走手写：**手势挂容器 + 拖到哪格就实时 swap + `Modifier.animateItem()` 让位**。

**真机报障与根因（按出现顺序，每条都花了至少一轮往返）**：

| 症状 | 根因 |
|---|---|
| 拖动**不跟手**（连报 3 轮） | `detectDragGesturesAfterLongPress` 的第二个参数（= `change.positionChange()`）在本版本实测**恒为 0**；而「换位」用的是绝对坐标 `change.position`，所以表现为**换位实时生效、被拖的格子停在原地**。判定方法：补偿项会精确抵消槽位移动，于是 `视觉位置 = 槽位 + 累积位移 ≡ 初始位置` —— 这个组合只有「位移增量恒为 0」能解释，光看代码推不出来，是**问了用户两个问题**（拖动时格子有没有变大浮起 / 其他格子是实时还是松手才让位）才定位的。修法：位移改用**绝对坐标自己差分**，不依赖该 API 的语义。 |
| 拖过一次就**再也拖不动**、其他格子**不让位** | 每格各挂一个 `pointerInput` + 松手才归位：列表一重排，这些手势节点被反复重建；且拖动过程中不 swap，用户看不出会落到哪。改为**手势挂容器**。 |
| 换行时**持续闪烁** | 在 `onGloballyPositioned`（**测量回调**）里写**快照态** → 测量↔重组形成回环。改为非快照容器（普通 Map / 数组 / 普通对象）。**测量回调里绝不写快照态**。 |
| 一行↔两行**掉帧**（连报 2 轮） | `animateItem()` **常驻**：1) 首次测量时 `perRow` 从默认值收敛到实测值 → 所有格子位置变了 → 触发一次排列动画（用户看到「刚打开它自己排了一次队」）；2) 增删功能引起行数变化时 10 路位移动画同时跑，与高度变化互相拉扯。改为**只在拖动期间挂**、高度改**瞬时**（`animateDpAsState` 每帧改 Dp → 全页每帧重组 → Lazy 布局每帧重测量）。 |
| 拖动时图标**变成正方形** | `graphicsLayer { shadowElevation }` 不设 `shape` 时，投影按**矩形图层外框**算 → 四个角冒方块阴影。设 `shape = RoundedCornerShape(12.dp)`。 |
| 两端**固定槽不联动** | 命中判定用的是非快照容器（当初为防闪烁），界面**无法对它产生反应**。加 `hoveredSlot` 快照态 → 拖到头上时放大 1.15× + 主色描边。 |
| 首个功能进「可选项」时**文案被挤走、整页跳** | 空态是一句文案（≈32dp）、有一项时是 44dp 格子行，高度不同。两者放进**同一个 `heightIn(min = CELL)` 容器**；同时去掉 `animateContentSize`（逐帧改高度，是跳动的另一半来源）。 |

**同源坑（本轮第二次踩）**：`ToneSlider` 的 `pointerInput(range)` 只在 `range` 变化时重启，
而 `onChange` 是**启动时捕获的旧 lambda** —— 切换主色调时 `remember(activeColor)` 换掉了
`hue/sat/value` 三个 state 对象，旧 lambda 仍在写**已被丢弃的旧对象**，表现为「选中主色调后滑杆拖不动」。
统一解法：`rememberUpdatedState`。**凡在 `pointerInput` 里读外部状态，一律走它。**

**门的两条教训**：① 我一度写了一版「拖动中途截图 + 断言格子位移」的门，结果**长按在 Robolectric 里
根本触发不了**（`advanceEventTime` 只推事件时间戳，长按超时走的是协程时钟），那条门是空转的 ——
**门必须能为正确的理由失败，否则不如没有**，已删。② 我一度把「`positionChange()` 恒为 0」
当成根因写进注释，但 `dragAmount` 与它**在 Compose 内部是同一个值**，那个改动等于没改；
错误的解释不能留在代码里，已删。

**取舍（当时未定）**：`LazyVerticalGrid` 无法逐排居中，保存区第二排是**按网格列左对齐**。
要居中就得退回 `FlowRow` 手写偏移动画，牺牲 `animateItem()` 的稳定性。

**同轮其它修正**：色板 × 角标**没有 clickable**（点击穿透到外层 = 选中该色，而 `onRemove` 形参
在函数体内 0 次调用；读屏却播报「从色板删除」——**播报与行为相反**）；布局模式「裁剪」与画面比例
「裁剪」**同名不同义**（布局侧改名「切片」）；`alignmentMode` 是**死设置**（MainActivity 持久化它、
还写进导出证据，界面上却没有入口 → 检查页补「对齐方式」两档）；「画面比例」误用
`ViewGroup.LayoutParams.MATCH_PARENT`(-1) 充当 `RESIZE_MODE_FIT`(0) → 适配与填充表现相同且回不到适配
（抽成具名常量 + 门锁三档互不相同）。
## 区间循环改为「录制键 + 工具栏 A/X/B」（2026-09-27）

**为什么不用原来的三枚行内旗标键**：旧形态是「旗标设起点 / 旗标设终点 / 加号入列表」，三个键
都在**控制面板里**。但打点这个动作的性质是「看着画面在正确的一刻按下」，而面板一关那些键就
没了——用户只能记住「我刚才点的是第几步」，再靠面板里的 `mm:ss → mm:ss` 文案复核。于是把它拆成
两个动作：面板只负责**开始录制**（一枚「● 录制」键，点击即关面板），打点移到**工具栏常驻可见的
A/X/B** 上。用户拍板的形态。

**为什么 X 一个键兼「确认」和「取消」**：留着两枚键（确认 + 取消）会让三键变四键、在窄屏胶囊里
挤成一排；而这两个动作**判据同源**——`LoopRecordingPolicy.canCommit(A, B)` 真就必定可确认、
假就必定无事可确认。用同一个判据同时决定「X 画打勾还是叉」与「点下去是提交还是放弃」，
不会出现「显示打勾却只是取消」这种错配。用户拍板：B 确认后 X 变打勾，点击确认后要动画离场。

**为什么需要 `EXITING` 这个中间相位**（本方案最容易被后人"简化"掉的一处）：
「点击确认后动画离场」要求三键区滑出、卡片顶部 A→当前 进度带淡出、胶囊宽度收回、脉冲描边淡出
——这四者都要在离场期间**继续读到草稿的几何值**。若点 X 当帧就清 `loopDraftStartMs/EndMs`，
进度带的宽度会先塌成 0 再淡出（视觉上是抽一下然后消失），胶囊也会因内容骤变而跳。
所以数据变更（加入列表 + 激活循环）放在**点击瞬间**（否则循环晚 260ms 生效，用户觉得点了没反应），
而**清草稿**推迟到 `delay(EXIT_MS)` 之后。两件事分开是刻意的：
`LoopRecordingWiringTest.draftIsClearedAfterExitAnimationNotOnTap` 断言顺序，
`LoopRecordingPolicyTest.exitingPhaseDistinguishesTheTwoPredicates` 断言
「会话进行中」与「可交互」在 `EXITING` 下取值相反（不可合并成一个布尔）。

**为什么两个布尔量不能合并**：`isSessionActive`（结构：三键是否留在组合里）与
`isInteractive`（可见性：点 X 当帧即 false，离场立刻开始）取值不同。合并成一个会让两种情况二选一：
要么离场动画被截断（可见性跟着交互一起关），要么离场期还能重复点（交互跟着可见性一起留）。

**打点基准是逻辑时间轴**（`logicalPositionMs`），不是某一路的 `sourcePositionMs`——
与改造前的旗标键一致，区间存的是同步集合上的时间，`LoopRange.target` 才决定作用到哪一路。

**录制的反馈靠可视元素、不靠 `panelMessage`**：确认时面板是关的，而 `panelMessage` 只在
`ControlDrawerPanel` 内渲染、且有 3.5s 自动清除——写进去用户永远看不到。反馈由
「进度带淡出 + A-B 高亮立刻出现在各条进度条上 + 胶囊恢复正常工具栏」承担。

**X 的图标过渡没用 `rotateIn`/`rotateOut`**：本仓 Compose 版本里这两个 API **不存在**
（`scaleIn`/`scaleOut` 在 `EnterExitTransitionKt`，rotate 系列已移除，写了直接编译失败）。
改用 `scaleIn/scaleOut + fadeIn/fadeOut` 交叉，已足够表达"翻面"。

**2026-09-27 真机回传后的四处修正**（都是"码在、门绿、但观感不对"的形态）：

1. **录制进度带整条看不见** —— 它被写在 `VideoPreview` **之前**，z 序在视频表面之下，被不透明
   画面完整盖住。判据单测测的是 `draftBand` 的几何（全绿），只有源码位置能暴露这个问题。
   已把它移到 `VideoPreview` 之后，并补 `LoopRecordingWiringTest.recordBandIsDrawnAboveTheVideoSurface`
   守位置。该门首版写成"band 之后的第一个 VideoPreview 在它后面"——这**恒真**，注入缺陷仍绿；
   改成"band **之前**必须已存在 VideoPreview"才有区分力（注入后实测变红）。
2. **描边退化成四段弧 + 圆角漏色** —— 原用 `drawBehind`，画在不透明 `Surface` **之下**，
   只有 `Stroke` 外溢的半像素在四个圆角外侧露出来。真机两个现象同源：横屏"工具栏有边框"、
   竖屏白底"圆角漏出主题色"。改成外层 `Box` + 描边层与外壳**同级、后绘制**（`Modifier.border`），
   描边层用 `matchParentSize()` 贴外壳。改动中一度把调用方的 `modifier` 挂到外层 Box、
   外壳只按内容自适应，导致玻璃档没铺满——`LiquidGlassToolbarTest.surfaceAlphaStaysTranslucent`
   当场抓住（玻璃门有效性的又一次实证）。
3. **启动录制重置工具栏滚动位置** —— 原先在进入录制时 `scrollTo(0)`，属于多余动作：录制态
   本就不渲染滚动区（被三键接管），位置既看不见也不会被改；回零等于把用户为够到某个功能
   刚建立的方位丢掉。已移除（只保留退出时的隐藏位复位）。
4. **X 打勾过渡突兀** —— 图标有交叉缩放，但三键的**容器色是 `if` 瞬间切换**的。已改为
   `animateColorAsState`（`RECORD_KEY_COLOR_MS = 180`，三键共用），底色先铺开、图标再翻过来。

**横屏描边形态**：横屏的 `ToolbarCapsule` 是 48dp 宽满高竖列，1dp 描边套上去形似"给整列画外框"
（用户问"是有意设计吗"）。拍板横屏不画，参数名从 `recording` 改为 `showRecordingRing`
（语义是"要不要画"而非"是否在录制"，避免横屏写 `= false` 时读成"横屏不录制"）。
门 `LoopRecordingWiringTest.recordingRingIsPortraitOnly` 守两侧调用点（反向注入实测变红）。

**2026-09-27 第二轮真机反馈（打点无反馈 + 过渡节奏）**

用户口述四条：「脉冲描边去掉」「进度带是在哪里，没有看到」「打勾和 b 的背景过渡突兀，还有打勾应该
需要比 b 的背景晚一点出现吧」「a-b 的选中的时间没有看到是选中哪哪一段，没有反馈」。

**核心问题：打点过程中时间轴上什么都没有。** 根因两条叠加：
① `ProgressTrack` 的 A-B 高亮只认 `controls.loopStartMs/EndMs`，而那是 `activeLoopRange`
（按 Repeat 激活后才非空）——**草稿 A/B 从来没进过这条进度条**；
② 录制不改变播放状态，控制层照旧 2 秒后自动隐藏，进度条连同任何区间信息一起消失。
于是用户能见到区间反馈的唯一时机是「A+B → 按 X → 区间生效 → 再手动点画面唤出控制层」，
中间全程无反馈。**修复**：把草稿接进 `ProgressTrack`（新增 `draftStartMs/draftEndMs/recording`
三个形参），录制态画 alpha 0.28 高亮 + 两端 3dp 竖线，B 未打时高亮拉到当前播放位置。

**为什么不做「录制期进度条常显」**：用户明确否掉（"2 不强制常显"）。宁可让反馈只在那 2 秒窗口
和控制层被唤出时可见，也不要霸占画面。

**顶部进度带整条删除**（用户："3 不要了"）。它的历史是：先被 `VideoPreview` 盖住（第一轮修好）、
再被判定不如画在进度条上。删除后 `LoopRecordingPolicy.draftBand` 由进度条复用，
**保持单一实现**——钳制与零宽保护只此一份（`tailMs < startMs` 退化成零宽而非负宽，
负宽喂 `fillMaxWidth(fraction)` 会抛异常）。

**过渡节奏**：底色 180→220ms，打勾图标**延后 80ms** 起（`RECORD_KEY_CHECKMARK_DELAY_MS`），
且延迟只加在「变成打勾」方向——取消/离场是用户主动要走，延迟会显得黏。

**本轮的两次自我纠错（都是门/装置问题，不是实现）**：
① 新增的源码门 `draftRangeIsWiredIntoTheBottomProgressTrack` 首版用 `substringAfter("ProgressTrack(")`
   切片，命中的是**函数签名**而非调用点，于是断言的是形参、报的是"调用点没传草稿"（实际传了）。
   改用 `lastIndexOf`。
② 新的像素门 `LoopDraftTrackRenderTest` 首版全图统计主色像素，读数出现 `idle(1244) > recording(708)`
   的反向结果——差异被**中央播放键**（Replay/Pause 图标随状态变，像素差远大于草稿细带）盖过。
   改为「录制独有的行」（idle 为 0、recording > 0 的行）判定，精确等于草稿高亮。
   诊断方式：把逐行主色分布写到文件，直接看出真实差异在哪些 y 上。

**2026-09-27 第三轮：「打勾 / B 底色过渡还是没处理好」——去网上取经，改回官方体系**

用户四次反馈同一件事，前两次我只在**自造的数值**里调（180→220ms、加 80ms 延迟），都没解决。
按项目既有做法（装置反复绿就对照公开权威实现）改为查官方规范，找到**两个真根因**，
都不是"时长不对"，而是**用错了 API 的语义**。

**根因一：`Color.Transparent` 是全透明的黑（决定性证据）**
`Color.lerp` 是**逐通道**插值（反编译 `ui-graphics` 的 `ColorKt.lerp` 确认：转 Oklab 后
red/green/blue/alpha 各走一次 `MathHelpersKt.lerp`）。而 `Color.Transparent` = (0,0,0,0)。
于是从它过渡到浅紫 `primaryContainer`，中间帧会被"拖向黑"，读起来就是**先灰一下再变紫**。
用项目测试基建跑实测（浅底合成后的眼睛所见）：

| 进度 | 起始用 `Color.Transparent` | 起始用 `primaryContainer.copy(alpha = 0f)` |
|---|---|---|
| 0.3 | (190,189,191) 中立灰 | (248,244,255) 浅紫 |
| 0.5 | (172,169,176) 暗灰 | (244,237,255) 浅紫 |
| 0.7 | (178,172,187) 灰紫 | (240,231,255) 浅紫 |

修正是**一行**：熄灭态改成同色相全透明。之前所有时长调整都动不了这个灰。

**根因二：两枚图标同时交叉重叠（官方有明确禁令）**
原本 `fadeIn(150) togetherWith fadeOut(150)` 同时跑，两枚图标在中间帧**各占一半透明度叠在一起**。
M3 官方原文（`m3.material.io/styles/motion/transitions/applying-transitions`）：
> "Fully fade out content before fading new content in. This avoids the overlap of partially
> transparent elements resulting in distracting and messy frames."

这正是用户说的"糊了一下"。官方 `AnimatedContent` 默认 spec 已经把这个处理对了：
`fadeIn(tween(220, delayMillis = 90)) + scaleIn(0.92f, 同 delay)` togetherWith `fadeOut(tween(90))`
——退出 90ms、进场延后 90ms，**旧的先全部淡出**。直接采用官方形状。
同时 `initialScale` 从我自己写的 0.55 改回官方默认 **0.92**：0.55 在 20dp 小图标上是"弹进来"，
幅度越大越像故障，图标切换需要的是几乎察觉不到的体积暗示。

**根因三：颜色用了不对的运动类别**
M3 把运动分两类：**spatial**（位置/旋转/尺寸，允许 overshoot）与 **effects**（颜色/透明度，
不允许 overshoot）。我手写 `tween(220) + FastOutSlowInEasing` 两边不分，不符合规范。
官方 token（反编译 `ExpressiveMotionTokens` 核对）：`FastEffects = damping 1.0 / stiffness 3800`、
`FastSpatial = 0.6 / 800`。`dampingRatio = 1.0` 是临界阻尼 = 完全不 overshoot，正对 Effects 的要求。
改用 `spring(dampingRatio = 1f, stiffness = 3800f)` 并注明出处。

**取不到官方 API 的坑（省后人一次编译失败）**：本项目解析到 material3 **1.4.0**（BOM 2026.08.00），
其中 `MaterialTheme.motionScheme` 访问器、`MotionSchemeKeyTokens`、`MotionScheme.Companion`
**全部标着 `internal`**，业务代码取不到（三条路都实测编译失败）。所以只能引用**数值**并注明 token 名，
等上游转公开后换回 API 调用。取值时注意 `gradle/libs.versions.toml` 写的是 1.3.1、实际解析成 1.4.0——
反编译要认**实际解析版本**（`./gradlew :app:dependencies`），否则会对着 1.3.1 的字节码下结论。

**新增三条门**（都做了反向注入验证，逐个变红）：
`recordKeyColorsNeverAnimateFromBareTransparent`（禁止裸 Transparent）、
`colorSpecUsesOfficialNonOvershootingSpring`（禁止退回 tween、禁止 damping < 1）、
`checkmarkSwapFadesOutFullyBeforeFadingIn`（退场必须在进场开始前结束 + 缩放幅度 0.92）。

**2026-09-27 第四轮：真机报障「只显示 b / 只显示 a」——把"内容"和"底色"一起淡掉了**

用户上传两张真机截图：「图一是刚录制，只显示 b。图二是选中 a 点，只显示 a，逻辑有问题」。
**根因不是布局错位**（三键位置 A 左、X 中、B 右都正确），而是我上一轮为消除"灰色中间态"
做的修改**矫枉过正**，把两件不同的事一起改掉了：

1. **内容色也被淡成了全透明**。上一轮为了不让 `Color.Transparent`（透明黑）带来的灰，
   把熄灭态一律改成 `litContainer.copy(alpha = 0f)`——**包括字母/图标的 contentColor**。
   结果未点亮的 A、X 字母完全透明、在界面上**彻底消失**。
2. **B 因为 `enabled = false` 走了 Compose 默认禁用色**（`disabledContainerColor` =
   实心 `surfaceVariant` 灰圆），反而成了三键里**唯一清楚可见**的一颗。

两个现象合起来就是用户看到的："刚录制只显示 b"（只有灰 B 显形）、
"选中 a 只显示 a"（A 点亮后 X/B 仍全透明）。

**关键教训（一句话）**：**底色可以是透明的，但内容永远必须可见**。
把两者绑在一起"一起淡"，就会做出"键消失"的界面。

**修正**：
- contentColor 两端都改回**不透明**色（点亮 `onPrimaryContainer` / 未点亮 `onSurfaceVariant`）。
- 未点亮底色改用**可见的浅底片** `surfaceContainerHighest`，不再用全透明。
  依据是本项目既有惯例 `ui/theme/ChoicePill.kt`："纯透明的话在浅色卡面上只剩文字，
  成排看像散落的文字而不是一组选项"——三键是一组选择控件，同理。
  附带好处：两端底色都不透明，彻底绕开"从透明黑出发经过灰"那一类问题。
- **B 的禁用态不做额外淡化，与 A/X 的未点亮态完全一致**。两次都错在"要让用户看出 B 不能点"
  这个念头上：先用默认禁用色 → 实心灰圆太抢眼；再改用 `DisabledAlpha = 0.38f` 淡化 →
  字母变成极淡的灰，看着像"B 没了"。症结是我把 B 的禁用当成了独立的视觉状态，
  但它**不是**：B 的可用性完全由 A 决定，A 打上后 B 立刻点亮，这是 0.3 秒内就消失的中间态，
  不配一套专属外观。"还不能点"由 `.enabled = false` 的不可点击行为本身表达。
  （`DisabledAlpha` 是给"整块区域明显不可用"的场景，如设置页整段置灰，不适用于同组控件里的一个。）
- **必须显式把禁用槽指向同一组动画值**（`disabledContainerColor = container` 等），
  否则 Compose 在 `enabled = false` 时套默认灰盖掉动画——**正是那颗灰 B 的成因**。

**实测读数（临时探针取真实像素）**：
| 键 | 修复前深色像素 | 修复后 | 修复前最暗亮度 | 修复后 |
|---|---|---|---|---|
| A | 142 | 142 | 0.28 | 0.28 |
| X | 192 | 192 | 0.28 | 0.28 |
| B | **0（不可见）** | **193** | **0.67（淡灰）** | **0.28** |

底色实测：修好后三键均为 `E6E0E9`（带紫的浅底）；注入默认禁用色时 B 变 `D9D9D9`
（**纯中性灰**，R=G=B）——正是截图里那颗格格不入的灰 B。

**新增/加固门（`LoopRecordingToolbarTest`，均为真实像素门）**：
`allThreeKeysAreVisibleBeforeAnyDraftIsMarked`（三键都必须有深色墨）、
`lightingUpADoesNotHideTheOtherTwoKeys`（守形态二）、
`disabledKeySharesTheExactSameBaseColorAsTheOthers`（守形态一）。
前两条反向注入（contentColor 退回 alpha 0）**均变红**；第三条注入（去掉禁用槽接管）变红。

**一次弱门教训（值得记）**：该门首版写成"三键**底色亮度**极差 < 0.06"，
结果**注入缺陷后仍然通过**——实测注入态 `a=0.889 x=0.889 b=0.851`，极差仅 **0.039**。
原因是浅色主题下 M3 默认的 `disabledContainerColor` 本身就淡，**亮度差不足以区分**。
改成**精确比对色值**（`b == a && b == x`）后才有区分力。
**教训：判定"两个颜色是不是同一个"时，亮度/近似阈值会让门失去区分力，必须精确比对；
且新写的门必须反向注入验证，否则可能是个恒真的假门。**
## 2026-10-02 像素检视页 v4 落地：托盘去折叠、画面内零覆盖、参数行「名称左 / 控件右」

**背景**：像素检视页 v4 的 A/B 两稿由用户逐条过稿（表头摘要 → 整条删除、
「展开全部 3 条」先移到标题右侧又退回列表下方整行），拍板后落 Kotlin。

- **托盘去掉折叠入口**：删 `trayExpanded` 状态、`InspectionTray` 的 `expanded`/`onToggleExpanded`/`summary`、
  整条表头 Row 与 `traySummary()`；`.traybody` 顶内边距从 0 改 10dp（第一行不贴卡片圆角）。理由：折叠态只剩
  一行「排列 · 目标 · 标记数」摘要，收益只是「临时多看点画面」，代价是多一条缺陷路径——同日真机报障
  「整片空白托盘 + 蓝按钮消失」正是折叠态内层 `fillMaxSize` 把画面区吃光（该缺陷随折叠能力一起消失）。
  画面区改按内容画幅定高后托盘吃余高、内容自己滚，腾空间已不需要折叠。
- **画面内零覆盖**（用户拍板）：删 `FreezeReadout`（玻璃浮层）、`FreezeBar`、`formatInspectMs`（连带
  `PreviewRenderTest.freezeBar()` 出图用例与 `import FreezeBar`）；`InspectionPage` 签名去掉
  `isVideoOverlayEnabled`/`performanceOverlayEnabled`，调 `SharedComparisonSurface` 时**硬传 false**。
  机制依据：`VideoOverlayPolicy.shouldShowDetachedBadge(false, detached, controlsVisible)` 在控件不可见时恒
  false，而检查页传 `PerVideoControls.disabled()`（`showSurfaceControls = controls.enabled && …` = false）
  ⇒ 即使该路在工作区是独立路，也不会冒出独立徽章。
- **冻结时间彻底不显示**（用户在 A/B 两案中选 A）：代价是点「加标记」时页面看不到当前毫秒；接受的依据是
  标记行本来就记位置、点一下即跳，毫秒仍完整保存在存档与导出证据里。B 案（挪到状态行右侧）被否。
- **参数行改「名称在左、控件在右」**：`TrayLabel + FlowRow` → 复用控制面板的 `SettingRow`（`private` 提为
  `internal`，本形态的唯一实现），新增页内 `ParamRow` 薄封装（40dp 行 + 上下各 4dp = 48dp）；排列与闪烁间隔走
  `ChoicePillGroup` 均分右侧，分析目标多路时在右侧换行，透明度滑杆保留「名称左 / 数值右 + 滑杆在下」。
  为什么不把 `SegSettingRow` 也搬来：它带「额外选项宽度插值」等设置页专用语义，本页不需要。
- **标记行**：`MyLocation` ◎ → 文字「跳转」（主色 `TextButton`）、`Close` ✕ → `Delete` 垃圾桶图标（图标 20dp）；
  标题「观察标记」去计数；「展开全部 N 条」改 `fillMaxWidth` 整行入口（居中 40dp）。状态行加圆点
  （就绪/进行中 `primary`、失败 `error`），与 v4 稿一致。
- **门的变化**：`pinnedBandsStayInViewportInOrderAndTrayScrolls` 的探针由冻结读数换成帧节点（读数已删）；
  `addMarkerButtonPassesFrozenPositionAndRowUsesShortTimecode` 的毫秒断言反向改成「页面上不得再有毫秒读数」；
  新增 `trayHasNoCollapseEntry`、`pictureBandCarriesNoOverlayText`（判据：本场景 `resampleNote` 为 null ⇒
  状态行不渲染，工具条之上就是画面带，于是「工具条上方无文字节点」等价于零覆盖，且不依赖被缩放打乱的帧盒精度）、
  `paramRowsKeepLabelLeftControlRight`（排列判同一行中心距；分析目标因换行改判「名称在左 + 名称中心落在控件块内」）。
- **装置坑（本轮新踩）**：`onAllNodes` 是 `SemanticsNodeInteractionsProvider` 的**成员**，写成 import 会
  `Unresolved reference`（`onAllNodesWithText` 之类才是扩展函数）。
- **读数**：全量单测 772 例 / 0 失败 / 1 跳过；检查页布局门 23 条全绿；出图重录（`inspection-auto-portrait` /
  `markers` / `320dp` / 字阶 125·150·200% 等）。反向验证：一次性注入三处缺陷（画面内加 `Text("14:32.738")`、
  托盘加回落折叠钮、`ParamRow` 退回标签在上）→ 三条目标门**全部变红**（连带两条布局门因多出的节点变红），
  改动用 `cp` 备份还原并 md5 核对（`b3d5570e8afee446256acf226fec215f`）。
- **待真机**：参数行与选项的触控舒适度、托盘去折叠后画面占比、零覆盖后是否还缺「当前位置」参照（若真机上
  觉得必须看毫秒，落点只有状态行右侧——但那会重新引入一条画面外文案）。
## 2026-10-02 像素检视页改回整页滚动（第三轮拍板）+ 修掉「两帧被裁」的真机缺陷

**用户原话**：「9:16的画面被裁切了一部分，像素检视搞成瀑布流结构」→ 澄清为「功能和视频都平铺在一个层」，
再给四条要求：**功能全部展开**、**不用内部滑动**、**滑动时整个页面都移动**、**9:16 与 16:9 对比时默认左右排列**；
随后补一句「**保留观察标记的『展开全部 N 条』**」。

- **真机缺陷根因（两处高度口径不一致）**：`CompareScreen.kt:2719-2731` 的帧盒高度 `frameHeight` 直接取
  `pairLayerHeight(...)` = **自然高度**（本组 16:9 参考 + 9:16 目标、上下排列 ≈ 865dp），不夹可用高度；
  而 `InspectionPage` 只把**画面带**夹到上限（`maxHeight − 136 − 72 ≈ 541dp`）且内容居中。于是
  `FrameInspectionImage` 的 `BoxWithConstraints` 拿到 `maxHeight` = 865dp，`pairLayerFitScale(865, 865)` 恒为 1
  —— 「摆不下就整层等比缩小」**永不触发**，865dp 的层居中塞进 541dp 的带里、上下各裁约 162dp：16:9 参考帧
  只剩约 31dp 一条（截图实测 `y≈390..500`）、9:16 目标帧只剩上段约 480dp。修法不是补夹逻辑，而是**取消画面带
  的高度上限**（整页滚动）：帧盒高度＝画面区高度 ⇒ 两个口径合一，既不需要缩小也不会裁。
- **版面改回整页滚动**：`Column(verticalScroll)`，块序 画面区 → 状态行 → 检视工具条 → 托盘 → 动作行，
  每块按内容高度占位；删掉 `PictureMinHeight`/`ActionRowHeight`/`BottomBandsMinHeight` 三个高度预算常量与
  `BoxWithConstraints`；托盘去掉自己的 `verticalScroll`（同向嵌套滚动会在无界高父容器里被 Compose 直接抛
  `Vertically scrollable component was measured with an infinity maximum height constraints`）。
  **动作行随之从「钉在屏幕底部」改为随页面滚动**（用户拍板「滑动时整个页面都移动」；旧版钉住是为了配合固定版面）。
  代价：控件可能落在首屏之外，要看画面以下的内容必须滚动——这是用户明确选的形态。
- **排列「自动」档新增画幅混搭例外**：`isMixedAspect(一帧≥1、一帧<1)` 成立时 AUTO 改**左右**（显式上下/左右
  仍然优先）。为什么按「横幅/竖幅」判而不是比值阈值：混搭的代价来自两行高度之和（横幅那行只有半宽高、竖幅那行
  接近 1.8 倍宽），一边竖一边横就必然一大一小；同为横幅（16:9 配 4:3）或同为竖幅时两行长短接近，按屏幕形状排即可。
- **门的变化**：删 `pinnedBandsStayInViewportInOrderAndTrayScrolls`（固定版面契约作废）⇒ 新增
  `wholePageScrollsAsOneFlowAndHasNoInnerScroller`（整页滚动 + 单指从画面区能滚起来，真机 2026-10-01
  「只能从屏幕边缘滑动」的回归门）；新增 `mixedAspectPairIsFullyVisibleAtNaturalHeight`（**手机窗口** +
  16:9/9:16 混搭 + 显式上下 ⇒ 两帧完整且各保持内容画幅 + 像素上各画出一个黑块）；字阶门的「主按钮在屏内」
  改成先 `performScrollTo` 再判（整页滚动后可滚到即算达标）；`letterboxedReferenceIsCroppedInsteadOfShowingBlackBars`
  由 AUTO 改**显式上下**（混搭下 AUTO 现在默认左右，否则这条与左右那条测的是同一分支）。
- **反向验证（单点注入、逐条归因，均有报错原文）**：
  ①画面区夹到上限（复现真机口径）⇒ `mixedAspectPairIsFullyVisibleAtNaturalHeight` 报
  「参考帧必须保持 16:9 内容画幅：`Rect.fromLTRB(24.0, 0.0, 756.0, 93.0)` expected 411.73 but was 92.98」
  —— 参考帧被裁成 93px 一条，正是真机形态；同源于该缺陷的另两条门也红（画面不可滚、留边帧被裁）。
  ②画面区挂 `detectDragGestures { consume() }`（2026-10-01 的缺陷形态）⇒ 目标门报「单指从画面区上滑必须滚动整页
  （实测 0px）」，只有该门与它的对照组变红。
  ③`resolvePairStacked` 的 AUTO 改回只看屏幕形状 ⇒ `PairOrientationTest.autoUsesSideBySideWhenAspectsAreMixed`
  报「竖屏 + 参考横幅/目标竖幅：应左右」，该类只有这 1 条红。
  改动用 `cp` 备份还原并 md5 逐字节核对（`InspectionPage.kt` = `72edc8d47878ec4dada9b8f0b03f71ff`）。
- **删掉一条变不红的判据**：原计划在滚动门里断言「画面与托盘位移**同幅**」（证明只有一层滚动），但它无法在不引发
  崩溃的前提下注入缺陷——同向嵌套滚动会被 Compose 直接抛异常、注入即全页崩（22 条门同时变红，分不出真假）。
  留一条变不红的断言等于假信心，故删；「只有一层滚动」由结构本身保证（页面里只有一处 `verticalScroll`）。
- **装置坑（本轮）**：`boundsInRoot` 会被**视口**裁切——整页滚动下内容尾部的节点下缘会被夹到视口底
  （实测目标帧 `bottom` 正好等于视口底 1688px），所以「两帧完整不被裁」的判据不能只看语义盒，必须配像素判据
  （两帧各画一个纯黑块，被裁成一条时黑块会消失或多出画布黑带）。
## 2026-10-02 像素检视页：去掉就绪态提示行、去掉视频外框（第四轮）

- **两条用户指令**：①「『目标帧 1280×720→1440×2560（双线性升采样，宽高比不同已留边）』这种提示去掉」；
  ②「视频的边框不要用黄色，给出替换建议」。边框四选一对比图
  （用真机截图合成：①现状 2dp 琥珀 ②1dp `outlineVariant` ③1dp `primary` ④无框），用户选 **④ 无框**。
- **去提示行**：`InspectionPage.InspectionFrameStatusLine` 改为**只在「提取中」「失败」两态渲染**，就绪态直接
  `return`（KDoc 已同步）。这一行原本承载三类信息、受众却是两类：「提取中／失败」是当场在等的操作态，必须留在画面上；
  「已留边／双线性升采样」是**事后核对证据**才需要的元信息，写进证据 PNG 头部
  （`ObservationEvidenceMetadata.resampleLine`）即可，每次都摆在冻结画面上属噪音——用户原话正是冲这条来的。
- **去外框**：`ComparisonDisplaySurface.kt`（2dp、圆角 1dp）与 `CompareScreen.kt`（2dp、圆角 16dp）两处
  `if (isInspectionTarget) Modifier.border(2.dp, MediaTokens.roiBorder, …)` 整行删除。两处连带面按顺序处理：
  同一行内的 OVERLAY alpha 判据**仍在用** `isInspectionTarget` ⇒ 参数不能连带删；`MediaTokens.roiBorder` 删后全仓
  零引用 ⇒ 一并删除（`markerDot` 是**预先存在的**死代码，不属本次范围，未动）。为什么不是「换个中性色画 1dp」：
  外框的语义是「这一格是检查目标」，而检查页只渲染目标路一格，标与不标信息量相同；低装饰方向下不画框就是最好的框。
- **门的连带修正**：`mixedAspectPairIsFullyVisibleAtNaturalHeight` 的像素判据由「任意黑块」收紧为**≥20 行的实心
  黑块**——外框去掉后，参考帧画布那 1 像素黑边不再被 2dp 边框盖住，按行聚类会多出一个 1 像素簇（该门因此误红过一次）。
  布局门 24 条重跑全绿；`tools/agents_doc_check.sh` 40 项通过（`docs/rules-ui.md` 检查页版面条已同步「状态行两态 +
  不画外框 + 遗留 token 删除」）。
- **读数**：全量单测 774 例 / 0 失败 / 1 跳过；交付包 `app/build/outputs/apk/perf/app-arm64-v8a-perf.apk`
  （54,763,183 B @2026-10-02 18:22，`assemblePerf -PtargetAbi=arm64-v8a --rerun-tasks` 全量重建 7m21s）；dex 双向核对
  命中 `isMixedAspect`/`ParamRow`/`跳转`/`展开全部`（均在 `classes3.dex`），未命中 `roiBorder`/`FreezeBar`/`BottomBandsMinHeight`。
- **计数陷阱（本轮踩到）**：`app/build/test-results/` 下还留着**废弃任务** `testQuickUnitTest/` 的结果目录，
  用 `glob('**/TEST-*.xml')` 汇总会把它的 7 条算进来（781 ≠ 774）。汇总必须限定 `testDebugUnitTest/`，
  否则读数与源码 `@Test` 数对不上。
## 2026-10-02 参考路切换入口：控制面板行改可选下拉（A）

- **用户报障**：「参考路的切换藏得太深了，需要增加更多的入口」。查证属实，且比「深」更糟：工作区唯一入口是
  **画面左上角那枚小徽章**（`CompareScreen.kt:3573` 点击 → 「选择角色」对话框 `:3608-3635`）；控制面板「参考路」
  那行只是**只读文本**，像素检视页更是连徽章都不画（该页画面内零覆盖，`isVideoOverlayEnabled` 硬传 false）。
- **拍板**：A（控制面板行变可选）采用；**B（像素检视页加一行胶囊）出图后被用户否掉** → 已整块回退（InspectorPage 行、
  专用门、rules-ui 那句一并撤）；C（工具栏加「参考」键）未定。A 选**下拉**而非胶囊：面板行宽有限、最多 6 路，
  胶囊会把行撑成两行。
- **切换语义不重写**：调 `onRoleChange(id, SourceRole.REF)` → `SourceRolePolicy.assignRole`（原参考路变「未分配」、不互换）。
  A 因此给 `ControlDrawerPanel` 加**必传**参数 `onRoleChange`（无默认值：漏传必须编译失败），`CompareScreen.kt:667` 传已有回调。
- **门与出图**：`ControlPanelLayoutTest.referenceRowOpensMenuAndSwitchesAnchor`（展开菜单 + 四项齐全 + 点「视频 3」交回
  `video-2`）；菜单渲染在 Popup 里、与面板内同名偏移行（「视频 3」）重名 ⇒ 用 `isPopup()` 祖先筛菜单项，不靠节点序号猜。
  出图 `app/build/roborazzi/panel-reference-switch.png`（下拉展开、当前参考带对勾）。
- **教训（B 期间踩到、留档）**：新增一行 UI 会让**同一文案的节点出现两次**，`onNodeWithText` 的「exactly 1 node」立刻把旧门
  打红（实测 `Expected exactly '1' node but found '2' nodes … '视频 2 · 超分'`）；加行必须同步点名该行的门，否则新行要么没门、
  要么把别行的门打红。

- **真机复验（2026-10-02，用户确认通过）**：下拉落点已贴按钮（出图与真机一致）、切换参考路生效、当前参考带对勾。
## 2026-10-02 备注编辑两处：键盘不再压整页（①）、点外部即取消（②）

- **用户报障**：①「备注会抬出一大片空白」；②「备注时不能通过点击输入框以外区域来取消」。
- **① 机制与改法**：检查页覆盖层原用 `windowInsetsPadding(WindowInsets.safeDrawing)`，而
  **`safeDrawing` = systemBars ∪ displayCutout ∪ ime**——键盘一弹，整页被从外面按键盘高度压掉。改法：覆盖层换成
  `WindowInsets.systemBars.union(WindowInsets.displayCutout)`（状态栏可见性不变），键盘避让下沉到页面**滚动内容**里
  （`InspectionPage` 根 Column 上 `verticalScroll` 之后的 `imePadding()`）——页面保持整高、输入框仍能滚到键盘上方，
  空白不再从整页里挤出来。
**证据边界**：截图上「内容止于 y≈1060、往下 720px 纯背景」与键盘内边距量级对不齐（实测键盘约 1186px），
  所以这条是按**机制**改的、并保留 `imePadding` 的避让语义；真机若仍有空白，要按新截图继续定位（不能靠一张截图定死）。
- **② 语义**：原实现刻意「点外部不提交」（KDoc：误提交一次就把备注改了），所以做成**取消**：点输入框以外的区域＝
  丢弃草稿 + `focusManager.clearFocus()` + 收键盘；提交仍只归 ✓/键盘「完成」。实现为根节点上的 `detectTapGestures`，
  只在编辑态挂（只吃点击、拖动自行取消，不抢整页滚动）。
- **装置坑（门里踩到）**：门先点「画面区」验不到取消——那里有视频表面/对比层，**点击被它吃掉**（实测红）；
  改点页面下方的空白背景才验到。这也是真实边界：点画面区不取消，点托盘/空白区取消。
- **门**：`InspectionOverlayWiringTest.inspectionOverlayPadsStatusBars`（补系统栏）、
  `InspectionOverlayWiringTest.inspectionOverlayDoesNotSwallowKeyboardHeight`（不得用 safeDrawing + 页面必须有 imePadding）、
  `InspectionPageLayoutTest.tappingOutsideNoteEditorCancelsWithoutCommitting`（点外部后 ✓ 消失且 `onUpdateMarkerNote`
  **未被调用**——取消不能变成「点一下就把备注改了」）。
- **读数**：全量 777 例 / 0 失败 / 1 跳过。
- **真机复验（2026-10-02，用户确认通过）**：键盘弹起后不再留大片空白；点输入框以外的**托盘/空白区**可取消编辑。
  画面区点击仍不取消（视频表面吃掉点击）——已知边界，非缺陷。
- **补记（真机反馈「选项出现的位置不对吧？」）**：`DropdownMenu` 锚的是**它的父布局**——原先把按钮与菜单直接放进
  「撑满剩余宽度」的 `Box`（`contentAlignment = CenterEnd`），菜单就锚到整条剩余宽度上、跑到标题那一侧
  （真机截图里菜单落在左半边）。修法：按钮外再套一层**包裹内容**的 `Box`（锚点＝按钮本身），菜单随即贴到按钮那一侧。
**门测不了弹层位置**：Popup 是独立窗口，菜单项的语义坐标不随父布局变化（实测改前改后恒为 200 余 px）——
  这种判据分不出两态、属弱装置，按规矩**不入源码门**，位置一律由出图 `panel-reference-switch.png` 复核。
## 2026-10-02 缩放平移加限位（画面不得拖出框外）

- **用户拍板**：放大后能把画面拖出框外，要加限位——放大的价值是看局部，不是把画面整幅挪走。
- **换算**：`graphicsLayer` 先按 `transformOrigin`（默认中心）缩放、再按父坐标平移 ⇒ 四个方向的可移动余量都是
  **溢出的一半** = `(scale − 1) × 边长 / 2`；未放大（scale ≤ 1）余量为 0。做成纯函数
  `VideoZoomPolicy.clampOffset(offset, boxWidth, boxHeight, scale)`，在**平移后**与**缩放变化后**各夹一次
  （捏小会让旧偏移超界；顺带把「捏回 1x」的残留偏移归零 ⇒ 自动居中）。
- **门**：纯函数门 `VideoZoomPolicyTest.clampsPanOffsetToHalfTheOverflow`（界内不动 / 越界夹回 / 1x 及以下归零，
  双向覆盖）；端到端门 `InspectionPageLayoutTest.panStopsAtTheLimitInsteadOfDraggingTheFrameOut`
  ——两帧做成**整幅纯黑**（白底黑块的假帧分不出「黑块被裁」与「黑块随画面移出」），黑像素数即「画面盖住的面积」：
  放大后连拖三次（每次 640px，累计 1920px，远超限位余量 1072px、也超过无限位时整幅拖出所需的约 1850px），
  面积不得明显减少。
- **反向验证（有报错原文）**：把 `clampOffset` 改成原样返回 ⇒ 该门报「到达平移限位后画面必须仍盖住帧盒
  （黑像素 0 不得明显少于 1887539）」= 画面被整幅拖出框外，正是修复前形态；还原后 md5 逐字节一致
  （`VideoZoomPolicy.kt` = `20a9aa1a402320e0834862c1cf672184`）。
- **读数**：全量 779 例 / 0 失败 / 1 跳过。
## 2026-10-05 玻璃复用到音量条/亮度条与弹窗通知（1甲＋2甲＋3乙）

- **用户拍板**：范围「甲＝只做设置覆盖层 + 顶层 Snackbar」（AlertDialog 6 处、工具栏编辑弹窗不做）；承载「甲＝改页内覆盖层」（不做 API 31+ 系统窗口模糊：它只有毛玻璃、没有折射，与现有两档语义接不上）；配置「乙＝每类独立键，但音量条与亮度条**共用一个设置**」⇒ 净新增两键 `slider_glass_mode` / `popup_glass_mode`。
- **阻断点（本地取证）**：`Dialog`/`AlertDialog`/`ModalBottomSheet`/`Popup` 在 Android 上都是独立窗口（本地 AAR 的 `AndroidPopup_androidKt.class` 引用 `WindowManager$LayoutParams` / `getLayoutParams`）。录制层是**窗口内绘制期**录的 `GraphicsLayer`，跨不过窗口 ⇒ 玻璃件放进去只会画出半透明表面色 + 高光（不崩，但用户看到的是「这一档没效果」）。原状：3 条滑块里 2 条在 `Popup` 内、1 条（逐路音量条）在页面录制容器**内部**，弹窗通知里只有设置覆盖层是页内元素。
- **改造**：① 工具栏音量/亮度弹层从 `Popup` 改**页内浮层**（`ToolbarSliderPopoverOverlay`：位置仍用 `ToolbarPopoverPositionProvider`、把窗口坐标换算成浮层局部坐标；外点收起＝全屏透明点击层、返回键＝`BackHandler`，与 `PopupProperties(focusable = true)` 逐项等价；开合状态提升到页面层，因为承载点不在 `WorkspaceToolbar` 里了）。② 顶层通知从 `Popup` 改页内 `Box`，宿主上提到 `MainActivity` 并画在 `SettingsScreen` **之后**（组合顺序即层级；放回页面内部会被设置页整页盖住）。③ 逐路音量条在**本格**另起小录制层（`paneGlassRecorder`，只在本格音量条打开且档位要玻璃时挂）：它在本格录制容器内部，借页面级那个 layer 会采到自己上一帧（拖影）。④ 视频区 backdrop 创建上提到 `MainActivity`（设置覆盖层与通知是 `CompareScreen` 的兄弟节点，要采样同一个层）。
- **参数按元素尺寸取**（新档位走 `GlassSpec` 参数组，`amount = 2 × band`）：滑块条外壳 40dp ⇒ band 10dp（25%，与胶囊同比例）；顶层通知 48dp ⇒ 12dp；设置覆盖层整页 ⇒ 沿用 `PanelRefractionBand 40dp`。既有两个枚举（胶囊/面板）**保持原样不动**：它们的取值已真机验证，重构只有风险。
- **已知边界（都不是缺陷）**：从项目库入口打开设置页时背后没有视频 ⇒ 整页玻璃只呈现半透明表面色；冻结帧对比层（检查页）不在格内录制子树里 ⇒ 该状态下逐路音量条退化为半透明表面色；非 SDR 走 `SurfaceView` 的老边界不变。
- **门**：`SliderGlassModeTest`（8）与 `PopupGlassModeTest`（7）逐档取参 + 几何 + 两档可见差异；`LiquidGlassToolbarTest.disabledLayerAttachesNothing` 扩成**四路**逐路反向实验；新增源码接线门 `SliderGlassWiringTest`（8 条：档位提供点、两条弹层不得回 `Popup`、两键既写又读、顶层通知必须在设置页之后、两个页面不得自己渲染宿主、设置页两行点名与段数、格内音量条必须采本格那层）；`SettingsDialogLayoutTest` 的 320dp+200% 字阶可读性判据从 2 行扩到 4 行。
- **反向验证**：折射带 10dp→20dp（= 半高）⇒ `滑块条折射带 20.0.dp 必须严格小于外壳半高 20.0.dp`；挂载判据忽略弹窗那一路 ⇒ `弹窗与提示单开玻璃时必须挂录制层`；两条都精确变红后用 `cp` 备份还原并复跑全绿。

### 2026-10-05 续：通知玻璃的两个真机缺陷与设置页整页玻璃撤回

- **症状**（用户真机截图）：① 毛玻璃/液态档下通知条圆角内出现一块**直角亮区**，外围一圈深色晕圈；默认档干净；
  ② 通知在**设置页与项目库**上仍显示视频区画面；③ 从设置页返回首页时通知位置下沉。
- **定位**：默认档不画玻璃 ⇒ 异常必在玻璃的效果层。离线渲染（`sdk=30`，无 blur/vibrancy/RenderEffect 阴影）
  是干净的 ⇒ 出图差异只在 API 31+ 才存在的那几步。对照滑块条（同一个 `glassSurface`、真机正常）找出结构差异：
  滑块条的玻璃挂在**普通 `Box`** 上；通知的玻璃挂在 **M3 `Snackbar`** 上（`containerColor = Color.Transparent`），
  而 `Snackbar` 被包在 `SnackbarHost` 的 `FadeInFadeOutWithScale`（带 scale 的 GraphicsLayer）里。
- **修法**：① 玻璃改挂外层普通 `Box`（与滑块条同构），阴影换 `SmallGlassShadow`（8dp / alpha 0.08）；
  ② 通知玻璃只在 `appDestination == COMPARE && !settingsOpen` 时启用，其余传 `glassBackdrop = null` 回落实色 ——
  根因是录制层只保留最后一帧、视频区不再绘制时不会自动清空。
- **设置页整页玻璃撤回**：`SettingsDialog.kt` 的 `Scaffold(containerColor = background)` 是不透明底，画在整页玻璃之上，
  实际只在页面缝隙漏出一条视频色带。用户 2026-10-05 选 A（撤掉），档位行改名「通知观感」；
  `PopupGlassMode.settingsSpec` 与其门一并删除。要恢复须先把设置页内层底色改透明（未做项）。
- **读数**：全量单测 861 例 / 0 失败；APK `assemblePerf --rerun-tasks` 成功，dex 双向核对
  （`SmallGlassShadow` 等新符号 HIT、旧串 MISS）。

### 2026-10-05 三度收尾：通知玻璃整条撤除

- 用户先选 A（撤设置页整页玻璃），随后追加「通知弹窗的毛玻璃和液态玻璃也去掉」⇒ **通知回到实色**，
  本轮为净回退：`PopupGlassMode`、`snackbarSpec`、`SnackbarGlassHeight`、`SmallGlassShadow`、
  `glassSurface` 的 shadow 参数、键 `popup_glass_mode`、设置页「通知观感」行、`popup_glass_mode` 的
  持久化与读回、相关门与断言全部删除；`TopLevelSnackbarHost` / `HomeScreen` 回到 HEAD 形态
  （通知重新由各页自己用 `Popup` 渲染），`toolbarGlassLayer` 判据回到三路。
- 撤除判据：**默认档干净、毛玻璃/液态才出直角亮块**——异常只在玻璃的效果层；先把玻璃挪到外层 `Box`
  并换 8dp 轻阴影仍不能消（`SmallGlassShadow` 实测无效）。与其在 48dp 的小条上反复试参数，
  按用户拍板撤掉。
- 事后清理中发现两类自己的副作用，已一并修正：① 早前用全局 `replace` 改 `SettingsSegment(... count = 3)`
  时把**诊断页**三段的 count 也改成了 5（动画段数错，已退回 3）；② 用正则删除测试里的 `glassBackdrop = null,`
  时误删了 `ToolbarCapsule` 调用的必填实参（编译失败抓到，已补回）。
- **读数**：全量单测 861 例 → 撤除后全绿；设置页外观卡 5 段回到 4 段。
## 2026-10-07 产品可选项（评估过、暂不接入）

本节的都是「技术上可行、也评估过，但当前不接入」的能力，连同**代价与再启用条件**一并记下 ——
将来若要重提，先读本节，别从零再来一遍。相关真机观察项在
`docs/plans/2026-10-05-home-refactor.md` §5 第 29 条。

### FFmpeg 软解兜底（`nextlib-media3ext`）

- **是什么**：给 Media3 用的 FFmpeg 解码扩展（对标官方 `media3-decoder-ffmpeg`）。实测 AAR 里的 native 库只有
  `libavcodec`(5.42 MB)/`libavutil`/`libswscale`/`libswresample`/`libmedia3ext`，**没有 `libavformat`**
  ⇒ 它**只做解码、不做解复用**。参考实现 `only_player` 靠它提供 `DecoderPriority` 里那个「应用解码器」。
- **它兜什么**：AOSP 自带的 codec2 软件解码器共 23 个组件（`frameworks/av/media/codec2/components`，main 分支），
  视频侧已覆盖 H.264 / HEVC / MPEG-2 / MPEG-4(H.263) / VP8 / VP9 / AV1（`aom` + `dav1d` + `gav1` 三个实现）/ `apv`
  ⇒ **常见素材（H.264/HEVC/VP9/AV1 的 MP4/MKV）它的增量 ≈ 0**。真实增量：VC-1/WMV3、MPEG-1、RealVideo、
  Theora、VP6、ProRes/DNxHD/FFV1、**AVS/AVS2/AVS3（中国标准）**、H.266/VVC；音频侧的 ac3/eac3/dts/truehd
  （这份 codec2 清单里没有，但**清单没有 ≠ 一定播不了** —— 厂商或老 OMX 组件也可能提供，未核）。
- **代价（两条都是硬的）**：① 体积 —— AAR 14.14 MB、arm64 单 ABI ≈7.5 MB（当前 perf APK 56.6 MB 单 ABI）；
  ② 许可 —— `anilbeesetti/nextlib` 仓库根 LICENSE 是 **GPL-3**，一引**覆盖整个应用**（对比页、导出、分发全在内）。
它与「滤镜只做单视频页」不同：**滤镜是功能范围可以按页切，GPL 是法律范围不能按页切**。
- **另注**：官方 `media3-decoder-ffmpeg` **不在** Google Maven 的 34 个 media3 构件里（实测 group-index）
  ⇒ 想用官方必须自建；其许可未核，若将来要走**先核许可**（LGPL 与 GPL-3 对分发的约束差别很大）。
- **再启用条件**：真机上出现「硬解与平台软解都播不了」的文件，且这类文件**在素材里经常出现**。

### 网络串流 / SMB / WebDAV / 外挂字幕音轨

- 两个参考实现都有，但与「**本机素材、不联网**」的定位冲突：manifest 至今**无 INTERNET 权限**，这条边界写在
  `AGENTS.md` §7，属产品定义的一部分，不因参考实现有就跟着有。
- 外挂字幕/音轨与网络并不耦合，单看只是「多一个入口 + 一套轨道选择 UI」；要做先定它与现有轨道模型的接口。
- **再启用条件**：明确要把素材源扩到网络、或需要外挂字幕轨时重新评估，并同步 `AGENTS.md` 的权限边界。

### 解码器黑名单（按 mime + 机型屏蔽某个厂商解码器）

- Media3 **没有**这个机制，我们也没做。此前踩过厂商硬解 DV/HEVC 偏色的坑，用 `dolbyVisionHint` 把
  `video/dolby-vision` 的解码器排到 HEVC 之前，那是**局部**解法。
- 「自动 / 仅硬解 / 仅软解」三档只让用户**手动**绕开，不会自动规避。
- **再启用条件**：真机出现「某机型播某文件偏色/花屏，切仅软解就好」的稳定复现，才值得做并按 mime + 解码器名配门。
## 2026-10-14 首页外壳：三处「跳动」的根因链（用户逐条报到）

一轮真机反馈里「切设置界面 UI 跳动」被报了两次，前两次都只修到一半。三个根因依次浮出：

1. **底栏让位时槽被整块空掉**：把设置页/全部会话页提到根层整窗后，它们会盖住 Scaffold 的
   `bottomBar` 槽，我先把槽写成了"页面开着就不画底栏" ✗ —— 槽一消失，内容区高度立刻多出一个
   底栏高，底下的 tab 内容往上跳。改为放**等高占位板**。
2. **占位板与真底栏不同高**：占位板用常量 `BottomBarHeight`（当时 **64dp**），而停靠档是 M3
   `NavigationBar`（真实 **80dp**）✗ —— 仍然差 16dp。这个错账一处引发四处：切页面跳、页面最后
   一行被压 16、换底栏观感跳、进选择态跳。修法是把常量改成 **80dp**，并加一道
   **量真实组件**的门（在 app 同尺寸窗口里量 M3 `NavigationBar` 的容器高度，断言与常量相等）——
   量真实组件比钉死数字强：M3 改规范也会红。
   （顺带一个方法论教训：我第一次量离线图得出 80、在合成测试里量出 87，差异来自**测试窗口尺寸**
   与 app 不同 —— 量之前必须先把量测环境对齐，否则读数本身就是错的。）
3. **设置页被组合了两遍**：搬家时只加了根层那份、忘了删内容区那份 ✗ —— 两份布局不同
   （一份被顶栏/底栏 inset 收着、一份铺满整屏），点「设置」时内容区那份**硬出现**、根层那份淡入，
   盖上去的瞬间位置对不上 → 跳一下。从「收藏」进最明显（整列视频卡被换掉）。修法是删掉旧那份，
   并把门从"要求内容区有那条分支"改成 **「`settingsContent(` 全文件只许 1 次」**。

教训收敛成一条：**"同一件事在两处各写一份"是这批跳动的共同形状** —— 底栏高度（常量 vs 真组件）、
页面渲染（内容区 vs 根层）。两处都补了"只许一份/必须相等"的机器门。

### 第 36 条：带内嵌封面的视频，缩略图该显示封面还是视频帧

原来的实现是 `system ?: readEmbeddedArtwork(...)`（系统缩略图优先、封面兜底），当时的理由是性能：
`loadThumbnail` 是一次 binder 调用，而内嵌封面要新建 `MediaMetadataRetriever`、打开文件、解析容器头，
列表几百行逐行付这个代价会拖垮滚动。真机拿 `testdata/cover-art-sample.mp4`（内嵌封面纯品红、
视频体是彩条测试图案）验证时，封面**能**读出来（那台机器上系统缩略图拿不到，走了兜底）✓，
但"带封面的片子显示视频帧"这件事本身是错的 —— 系统缩略图对视频就是某一帧。

用户拍板「甲」：**封面优先**。代价没有消失，改成靠三层挡（缓存 / IO 线程 / 只加载可见行）；
真机若仍卡顿，下一步是廉价探测（只对 MP4 家族扫 `covr` 原子）。老口径的门（"内嵌封面必须挂在
系统那档的回退位上"）一并改判 —— 门是跟着决策走的，决策变了门必须跟着变，否则它就成了绊脚石。

### 第 37 条：刷新到底给什么反馈（顶栏转圈 + 内容淡入）

「刷新」入口在 ⋮ 菜单里，点完菜单就关 —— 反馈放菜单里等于没有；而文件系统扫描可能跑几秒，
这段时间界面完全静止，用户会怀疑没点上。

**丙方案（用户拍板）**：刷新中顶栏出一枚转圈、扫完消失；刷新完列表内容淡入一次。

两个位置判据（都是本项目反复踩过的形状）：
1. **转圈挂标题槽，不挂动作区**。动作区是右对齐的，插一枚图标会把搜索/显示方式/⋮ 整体推走一格
   —— 那就是「UI 跳动」的另一种长相。标题是左对齐的，转圈出现在它右边，不动任何既有控件。
   （顺带：`fill = false` 的标题 weight 保证 200% 字阶下转圈不被挤出可见区。）
2. **淡入的触发键是「内容版本号」，不是「刷新结束」**。用「结束」的话，翻「隐藏文件/目录」而结果
   没变也会白闪一下；用 `videos` 的实例身份也不行 —— 探测补帧率那类局部更新同样会换列表实例。
   故宿主只在 `rows != libraryVideos` 时 `libraryContentRevision++`，界面 `LaunchedEffect` 认它。

转圈本身不进 `Motion.kt` 的「同级切换」那套：它只在减动效时跟内容淡入一样瞬切，规格两枚
（160ms / 220ms）放在 `Motion.kt`。骨架期**不**出转圈：首帧的反馈已经是骨架，两个指示器同时出不叫反馈。

教训（当场抓到一次假绿）：第一版接线门判「整函数里出现过 `libraryRefreshing = false`」，
而「未授权」那一支也有一句 —— 把成功路径那句删掉，门照样绿。改成判**位置**（收尾必须在
`libraryLoaded = true` 之后）才抓得住。这与「整文件判会被同名代码满足」是同一个坑。

### 第 38 条：帧率数据从哪来（`CAPTURE_FRAMERATE` 白拿 + 可见行懒读）

`MediaStore` 里与帧率有关的列只有 `CAPTURE_FRAMERATE`，而它**通常只有相机录像才有** ——
下载/压制片基本拿不到。要显示帧率只能读容器头 `KEY_FRAME_RATE`，那是「打开文件 + 解析轨道表」
级别的开销，几百行逐行做会把滚动拖垮。

**丙方案（用户拍板）**：查询先白拿 `CAPTURE_FRAMERATE`（API 30+ 才查，低版本查未知列会让整次
查询失败），取不到再由**可见行**懒读容器头。挡法与缩略图同一套：结果进进程级
`LibraryFrameRateCache`、读取在 `Dispatchers.IO`、`LazyColumn` 只组合可见行。

三个容易做错的地方：
1. **读不出来也要缓存**。「问过了、没有」与「还没问」必须分得开，否则每个读不出的文件每次滚回来
   都要再开一次容器（症状是「越滑越慢」，源码上看不出来）。
2. **`KEY_FRAME_RATE` 可能是 Integer 也可能是 Float**，故用 `getNumber` 而不是 `getInteger`
   —— 后者遇到 Float 抛 `ClassCastException`，会被 catch 吞成「读不出来」，白丢一个能拿到的读数。
3. **不把 23.976 抹成 24**。`24.000` 去小数写 `24fps` 是用户要的；但 23.976 是 NTSC 家族的真实值，
   补帧/超分判读要看「这片是不是整 24」，抹平就分不出来了。故只去末尾的 0：`23.98fps`。

帧率**不落盘**（不进 `LibraryVideoCodec`）：缓存播种那一瞬不显示无妨，查询回来就有；为一个查询
就能补回的字段改一次缓存格式不划算。
## 2026-10-19 倍速菜单贴边、切设置页没有平移动画

**一、倍速菜单右边缘压在屏幕边（更多菜单却没事）。** 同一个共用件、同一个算法，差别在触发位置：
M3 `DropdownMenu` 把菜单**左边缘对齐触发件**，只有当「左 + 宽 > 屏宽 − 8dp」才整体夹紧。
倍速的 `1.0x` 方块在 x≈790、菜单宽≈310，790+310 = 1080 = 屏宽，**刚好不溢出** → 不夹紧 → 贴边；
⋮ 在 x≈960、宽≈290 会溢出 → 夹紧到 730..1020，于是右边留了 60px。改法：共用件统一
`offset = DpOffset(-MenuEdgeMargin, 4.dp)`（16dp），让「刚好放得下」这一档也有边距。
不要改回 0 —— 那一档会重新贴边。

**二、切到设置页没有平移动画。** 页面级目的地（设置 / 全部会话）原先只有 `fadeIn/fadeOut`，
而 tab 之间是「滑 1/14 屏宽 + 淡」。同族两页改成同一套：进场从右滑入 + 淡入、退场原路滑出 + 淡出，
规格复用 `rememberContentShiftSpec()` / `rememberContentSwitchSpec()`（减动效 snap）。
规格必须在**组合期**取好再交给 `enter`/`exit` —— 那两个参数不是 `@Composable`。
## 2026-10-19 第二轮：菜单「按需」左移、页面退场时 tab 不再同跑

**一、菜单边距不能写死。** 上一版统一 `offset = -16dp`，等于把所有菜单都往左挪 —— 居中锚点的菜单
（解码方式）也跟着偏了，用户一眼否掉：「应该只在离屏幕低于 16dp 时才调整」。改法：共用件里放一个
**零尺寸测量点**（与触发件同层，左上角即 M3 用的锚点左边缘）+ 用 `maxIntrinsicWidth` 量菜单内容宽，
位移量交给纯函数 `menuShiftPx`：右边缘超出「屏宽 − 16dp」多少就移多少，没超就是 0。
不按 M3 的 8dp 夹紧余量算 —— 真机上那一档就是贴到屏幕边（倍速菜单），按 0 余量算才不会少移。

**二、页面退场与 tab 进场同跑 = 底下的页闪一下。** 探针逐帧取图（开设置 → 点收藏，0/30/60/90/120/180ms）：
60ms 时设置页仍半透明可见，底下的收藏页已经滑入 + 淡入（内容"透"出来），120ms 才变实。
根因是关页面与切 tab 同帧发生、两段 180ms 动效叠加。改法：切 tab 时若页面级目的地开着，记
`TabSwitchGate.snapNext`，`transitionSpec` 里**读一次即清**并走 `snap()` —— 内容直接到位（被页面盖着看不见），只留页面退场那一段；
这里连踩两坑，都靠探针逐帧解出两层透明度才定位（`settings` 1.00→0.00 的同时 `favorites` 必须恒为 1.00）：
① 第一版用 `LaunchedEffect(activeTab)` 复位 —— 那个 effect 比 `transitionSpec` **先**组合、先执行，标记还没被读到就被清掉；
② 第二版改成在 `transitionSpec` 里「读一次即清」—— `AnimatedContent` 在过渡期间**每次重组都会重算** `transitionSpec` 并采用最后一次返回值，于是第一次 true、后续两次 false，动画照旧回来。
最终口径：`TabSwitchGate.snapForTab` 记**目标 tab**（普通字段，不是 State），`transitionSpec` 只读不消耗，下一次切 tab 时被重新赋值自然失效。
## 2026-10-19 第三轮：菜单右边距改用「菜单自报位置」（方案 B）

先说被证伪的方案 A：本想抄 M3「夹紧时留多少边距」的常数，反编译 `DropdownMenuPositionProvider` 后
发现**根本没有这个常数** —— 它是在「左对齐锚点 / 右对齐锚点 / 贴窗口左 / 贴窗口右」四个候选里挑一个，
贴窗口那两条的边距硬编码为 `0`。于是：⋮ 菜单因为选了「右对齐锚点」，右边距来自控制条自身留白（≈16dp）；
倍速菜单选了「贴窗口」，右边距 0。**同一个常数没法同时满足两种行为** —— 上一版按「右边缘=屏宽」硬算，
就把本来已经有边距的 ⋮ 菜单又多推了 16dp（用户量图发现）。

最终方案：菜单**报自己的真实位置**，只补「超出 屏宽 − 16dp」的差额，并把位移上限压到 16dp 本身
（M3 保证菜单不出窗口，补满即到目标；这条上限也顺带挡住坐标误差）。三个实现坑：

1. **坐标参照系**：菜单在 Popup 里，`positionInWindow()` / `positionInRoot()` 恒从 0 起（实测 36px），
   只有 `positionOnScreen()` 才是屏幕上的真实位置（实测 592px）。
2. **每次展开只量一次**：位置里含我们自己施加的位移，边量边改会自激振荡 —— 实测 Compose 直接报
   「did not get idle after 117369 attempts」，测试卡死 60 秒。故用 `measured` 标记，展开时复位。
3. **上限不能省**：Robolectric 的 popup on-screen 坐标比真实位置大约 37px，没有上限会算出 68px 位移，
   把菜单推到 34dp 处 —— 正是用户否掉的「推太左」。加上 `coerceIn(0, edgeMarginPx)` 后量到正好 16.0dp。

门：`AppDropdownMenuShiftTest`（只补差额 / 已有边距不动 / 上限 = 16dp）+
`AppDropdownMenuPixelTest`（渲染后量判据色像素，右边缘离屏边 ≥16dp；断开接线实测 0px 变红）。
## 2026-10-20 菜单定位改为「自己算一次」（方案 B1）

前两版的「测量真实位置再补 offset」有两个死结，都是测量法的固有毛病：
① 真机上 `positionOnScreen()` 不含我们自己施加的 `offset`，按「含」去还原就把位移算两遍 → 多推 16dp；
② 第一次展开时 Popup 窗口还没被摆到终位，量到的是中间态 → **第一次与第二次位置不同**。

查官方源码后才明白 M3 为什么没有 margin 参数：它在 `DropdownMenuPositionProvider` 里按
「start 对齐父 → end 对齐父 → 贴窗口」挑一个能放下的，**贴窗口那两条边距是 0**；可插拔定位
（`DropdownMenuPopup` + `MenuAnchorPosition.Custom`）只在 androidx-main，1.4.0 与 CMP 1.12 都还没有。

所以改成自己算：`Popup` + 自定义 `PopupPositionProvider`，候选顺序照 M3、贴窗口时留 16dp。
位置在**布局前**一次算好 → 无测量、无首帧跳动、两次展开必然一致。纯函数 `menuPositionX/Y` 可单测，
另有像素门量真实渲染结果。
## 2026-10-20 菜单「边框跳动」：进场动画放错了层

现象：菜单打开瞬间边框像在跳。根因不是定位，是**动画放在了布局层**：我用
`AnimatedVisibility` 包住 `Surface`，它控制的是「内容是否参与布局」—— 首帧 `Popup` 量到的
`popupContentSize` 是 0/半成品，`calculatePosition` 就按错误尺寸算位置，下一帧真实尺寸到位后
再被重算一次 = 窗口挪一下。

M3 的做法是内容**恒定按最终尺寸布局**，进场只动画 `graphicsLayer` 的 alpha + scale。
改法照抄：`updateTransition(expandedState)` + `graphicsLayer { scaleX/scaleY/alpha/transformOrigin }`，
缩放原点按「菜单与锚点相交区域的中心」算（取自 M3 `calculateTransformOrigin`）—— 菜单在锚点下方
就朝上方那个角长，在右侧就朝左侧那个角长；取中心缩放会让边框四面一起外扩，看起来像抖。

逐帧实测（16ms 一帧）：首帧可见时 `x 532..746 / y 41..255`，之后左、下边缘向外扩到
`524..747 / 41..264` —— **右上角（锚点角）始终不动**，只有缩放本身在变，不是布局位移。
## 2026-10-20 菜单第三轮：位置收成「平移入库」、动画去掉缩放、改为裁剪展开

三件事一起改（用户拍板）：

1. **位置**：原来照抄 M3 的三档（start → end 对齐 → 贴窗口），在「同一控制条上相邻两个触发件」时
   会让两个菜单一左一右（倍速走 end 对齐、左边缘 552；⋮ 走贴窗口、左边缘 730）。改成 Floating UI
   的做法：**只平移不改对齐** —— `x = clamp(锚点左, margin, 屏宽 − margin − 菜单宽)`。两处触发件
   现在都落在 `屏宽 − 16dp`，与 M3 原来的观感一致。
2. **去掉缩放**：真机实测「关掉系统动画就不闪」→ 闪烁来自动画本身。带阴影的卡片在 scale 0.9→1
   时阴影逐帧重算，边框会闪。故只保留淡入。
3. **从上往下展开**：用 `drawWithContent` + `clipRect` 做「自上而下露出」，菜单在触发件上方时
   改为自下而上。纯绘制、不改布局尺寸 —— `Popup` 量到的尺寸恒定，位置不会被重算。

`MenuClosedScale` / `MenuTransformOrigin` / `menuTransformOrigin` 一并删除（缩放不再存在，原点无意义）。
## 2026-10-21 展开动画定为「卡片真长高」（用户选定方案 B）

上一版用 `clipRect` 裁剪露出，真机两条反馈：①感知不到在展开（120ms 太快且被淡入盖住）；
②下半部分圆角处有一道生硬阴影边 —— 因为裁剪框卡在盒子边界，把卡片溢出到外面的阴影切掉了。

方案 B：**卡片真的从 0 长高**，圆角与阴影全程跟着卡片。难点是「高度在变 = 布局尺寸在变」，
而位置依赖尺寸正是前面三轮（跳动 / 偏移 / 再跳动）的根：解法是**外层固定高度空盒子**——
先用 `SubcomposeLayout` 量一次最终高度，外层按这个高度定死把 `Popup` 撑住，内层卡片高度做动画。
窗口尺寸恒定 → `calculatePosition` 不会被每帧重算。

两个实现坑：① 测量副本必须 `clearAndSetSemantics {}`（否则语义树里出现两份菜单项）；
② `Constraints` 的 `maxHeight` 必须给上界，不然卡片内部的 `verticalScroll` 直接抛
「measured with an infinity maximum height constraints」。
时序：淡入 80ms（先亮）→ 长高 200ms 减速曲线（后长），后者才是主角。
## 2026-10-21 菜单动效做成 App 内可选项

用户从三份原型里定下方向后，把原型里 ⑤~⑧ 四种效果 × 640/920 两档做成设置项
（设置 → 外观 → 菜单动效，共 9 项含「关闭」），并拍板：**收回 = 展开 × 0.6**。

实现要点：
- `MenuMotion` 枚举（效果 + 时长 + `exitMs = enterMs * 6 / 10`）+ `MenuEffect`；
- 宿主把当前档位写进 `MenuMotionState.current`，菜单**组合期**读取（菜单每次展开都会重新组合，
  因此不需要重组订阅）；
-没用 `CompositionLocalProvider`：那要在主题外再包一层 lambda，而
  `SettingsOverlayPlacementTest` 用「前缀未闭合块数 == 4」判定「设置覆盖层没被条件包住」
  （守的是真机报过的「项目库页打不开设置」），多一层就误报；
- ⑥ 落位 / ⑦ 滑入只动 `graphicsLayer` 位移，⑧ 逐项浮现用「高度先长 + 内容延后淡入」近似
  （真正逐项需要给每个 item 挂钩子，`DropdownMenuItem` 不开放）；⑤ 两段式用 `keyframes`。
- 三个原型（`mockups/menu-expand-timing|bounce|effects.html`）当时留在仓库作选型依据；稿已删，可从提交取回。
## 2026-10-22 「动效设置不生效」「收回看不见」两条根因

1. **设置不生效**：档位原本走 `LocalMenuMotion.current`（CompositionLocal）。CompositionLocal 的
   **默认值只求值一次并缓存**，所以用户改完设置、下一次展开菜单拿到的还是旧档位。改成菜单直接读
   `MenuMotionState.current`（组合期求值，每次都新）。
2. **收回看不见**：收回时高度确实在缩，但 **alpha 用的是展开时的 80ms 淡出** —— 80ms 就淡没了，
   230ms 后才缩完，肉眼只看到"消失"。改成收回时 alpha 跟 `exitSpec`（展开 × 0.6）走同一条规格。
   逐帧实测：`416 → 416 → 408 → 317 → 消失`，中间能看到两帧在缩。
## 2026-10-22 「标准 · 420ms」入设置，替掉 4 个 920ms 档

用户把参考 App 的动效定成正式档位（命名「标准 · 420ms」），并要求**删掉 4 个 920ms 档**
（实测太拖、没有使用价值）。现在共 6 项：两段式/落位/滑入/逐项浮现 × 640ms + 标准 420ms + 关闭。

标准档规格（从录屏逐帧量出来的原样）：单段**强减速**（`CubicBezierEasing(0.16, 1, 0.3, 1)`，
前 3 帧走完约 80%）+ **慢淡入**（240/420 × 时长，边亮边长）+ 收回 **0.7×**（其余档 0.6×）。
默认档也改成它（`MenuMotion.DEFAULT = STANDARD_420`）—— 参考 App 实测最自然的一档。
## 2026-10-23 菜单「打开时闪一下」根因：动画期间仍在写测量状态

真机录屏（25fps 逐帧数内容暗像素）显示内容**周期性掉一帧再回来**：520 → **280** → 525，间隔约 280ms。
根因是 `AppDropdownMenu` 里测最终高度的那段 `SubcomposeLayout`：

```kotlin
if (h > 0 && h != fullHeightPx) fullHeightPx = h   // 动画每帧高度都在变 → 每帧都可能写状态
```

写状态 → 重组 → 再测量，形成回环；某帧量到半成品就画出空卡片。
改成**每次展开只量一次**：`LaunchedEffect(expanded)` 在展开时把 `fullHeightPx` 复位为 0，
测量处只做 `0 → 实测值` 的一次性写入，动画期间完全不写。
逐帧实测（打开，每 40ms 一帧）卡高 `0,0,0,305,366,394,407,412,415,415,415,416,416,416`，
内容暗像素 `3520→3872→3903` 后恒定 —— 不再出现掉帧。
## 2026-10-25 连续开关菜单「闪一下」：Popup 因 `currentState/targetState` 同时为 false 被销毁重建

真机判定：**单次打开不闪，连续开关才闪**。根因是存活判据写错了：

```kotlin
if (!expandedState.currentState && !expandedState.targetState) return
```

`MutableTransitionState.currentState` 只在动画**真正跑完**才翻转。所以「开→中途关」时两者同时为 false，
Popup 被当场销毁；下一帧重新组合又建一个新窗口，中间那一帧窗口是空的 —— 就是闪。
离线探针（逐帧与「空态帧」做差分）复现：关闭后 40ms 那帧整窗消失（差异像素 0），120ms 又回来。

改成自己记存活，等收回动画真的归零才销毁：

```kotlin
var keepAlive by remember { mutableStateOf(expanded) }
if (expanded) keepAlive = true
if (keepAlive && !expanded && reveal <= 0.001f) keepAlive = false
if (!keepAlive) return
```

配套两点：`fullHeightPx` / `pendingMeasure` 与动画状态**全部提到 `Popup` 外**（Popup 内容每次开合都重建，
remember 会归零 → 外层定高盒子塌成 0），且高度**绝不清零**（旧值兜底，`pendingMeasure` 只标记「要重量一次」）。
逐帧实测关闭序列从「40ms 整窗消失」变成「40ms 仍有 259px 在缩」。
## 2026-10-26 补两处预测返回：设置页根层、「全部会话」页

审计发现两处没接：

1. **设置页根层**（停在分组列表 `currentGroup == null`）—— 宿主的 `BackHandler(settingsOpen && !predictiveBackEnabled)` 在开关打开时整条让位，
   二级页那条又只认 `currentGroup != null`，于是**按返回落到系统默认（退出 App）**。这是功能性缺口。
   修法：`SettingsDialog` 新增 `onCloseSettings` 参数（无默认值 → 漏传编译失败），加根层 `PredictiveBackHandler`，
   动效 = 整页淡出 + 轻微缩小（`slideFraction` 驱动，不做水平位移，同级内容走标准过渡）。
2. **「全部会话」页**（`showAllSessions`，整页覆盖层）只有普通 `BackHandler` —— 接预测返回，动效同为淡 + 轻微缩小。

两条都按项目既有预测返回纪律写：`interruptStart` 取打断起点、`applyGestureProgress` 做进度映射、提交期间吞掉新手势
（`SettingsOverlayWiringTest` 的两条契约门正好挡这些，第一版被它们判红后改正）。

门：新增 `PredictiveBackCoverageTest`（根层处理器 + 落地复核 + 取消滑回；全部会话互斥；宿主传 `closeSettings`），
并把 `HomeShellWiringTest` 里旧的「无条件 `BackHandler(enabled = active)`」判据改成新形态。
## 2026-10-27 预测返回补成「双层」：抽出 OverlayBackBackdrop

用户指出设置页的返回不止「位移 + 圆角」：还有**下层底线补位**与**层间压暗**。核对属实，且
`foregroundScale` 恒为 1（2026-09-15 定案不缩放），我之前说的「缩到 0.9」是错的。

- 新增 `navigation/OverlayBackBackdrop.kt`：共享 `progress/fling/depth` + `begin(layer)/end()`，
  并提供 `Modifier.overlayBackBackdrop(layer)`（下层补位）与 `OverlayBackScrim(layer)`（层间压暗）。
- 层号：0 首页 tab 内容、1 设置页整窗、2 「全部会话」、3 显示范围页；宿主按 `depth > layer` 生效。
- 三页（设置页根层、全部会话、显示范围）手势开始 `begin(N)`、提交/取消补间结束 `end()`；
  `HomeScreen` 给三层各自挂补位并在层 0 / 层 1 之上各插一处压暗。
- 前景仍走 `predictivePageBack(...)`（位移 + 设备圆角裁剪，不缩放）。
门：`PredictiveBackCoverageTest.backdropParallaxAndScrimAreWiredForEveryOverlayLayer`。
## 2026-10-27 遮罩收口 0.32 + 修「下层补位不跟手/空白」

三件事一起处理（用户 2026-10-27 拍板「都用 0.32」）：

1. **遮罩分叉**：预测返回层间压暗是 `0.5`，面板吃 `Dialog` 系统默认 `0.6`（真机截图实测：
   面板底色 244、面板外 100 → 0.59）。新增 `ui/theme/Scrim.Modal = 0.32f` 作唯一真源，
   两处都引用它；面板用 `SideEffect { (view.parent as DialogWindowProvider).window?.setDimAmount(...) }`
   显式设 dim（`DialogProperties` 没有 dim 参数）。
2. **「显示范围」返回时下层不跟手**：`OverlayBackBackdrop` 上一版只存了一份进度副本，
   页面把进度写进自己的状态、从不写副本 → 下层恒读 0，停在 `−0.25 屏宽` 不动，顶层飞完才归位。
   改为 `begin(layer, progress, fling)` **持有页面自己的状态对象**。
3. **「全部会话」返回时下层空白、无压暗**：同一根因（下层被固定推走 25%，左条露窗口底色、
   压暗层跟着平移）。修复同上。

门：新增 `ScrimWiringTest`（0.32 真源 + 两处引用 + 面板显式 dim + 保留点击层 + begin 签名）；
`PredictiveBackMotionTest` 的压暗采样点按新上限等比更新。
## 2026-10-28 覆盖页预测返回收进一个容器：三页各写一套 → 一份宿主

真机装机验 d8dee4f 后四个现象仍在（视频逐帧核对）：

| 现象 | 帧上读数 |
|---|---|
| 「全部会话」滑返回：页面右移，左侧是空底、无压暗 | 露出条带 `253,249,240`（主题底色），压暗应为 ~200 级 |
| 「显示范围/管理文件夹」滑返回：底页有压暗但**不位移** | 底页 `205,200,196`；白页底边止于 y≈2030/2376，下面 346px≈112dp 是露出的底页 |
| 停在「管理文件夹」时玻璃底栏透出**历史播放**的缩略图 | 底栏采样区是 tab 内容，不是当前页 |
| 范围页上点底栏其它项：只有药丸动、界面不变 | 点击到了底栏，但 `closeSettings()` 不清 `folderScopeSheet` |

根因是一致的：**底页与前景不在同一宿主**，压暗又由另一个全局对象（`OverlayBackBackdrop` 的 depth/层号）驱动。
三处各写一套时，每一处单独看都"接线正确"（源码门全绿），但底页被 `.padding(insets)` 收窄、被父级裁剪，
页面自己的进度与压暗注册表脱钩 → 要么空白、要么只暗不动；范围页更在 `MainActivity` 根层，
它的 Surface 为给底栏让位加了 `padding(bottom)`，于是返回时移动的只是"一块停在底栏上方的圆角卡片"。

收敛方式：

- 新增 `navigation/PredictivePageBackHost`：一个 Box 里画三层（底页补位 + 进场淡出、层间压暗、前景位移/圆角），
  进度/手势/提交 450ms/取消 240ms/进场全在宿主内部；`active` 为假时只画底页，所以宿主可以常驻组合，
  底页（首页 tab、设置首页）不会重建。进度只在 `graphicsLayer` 绘制期读。
- **嵌套宿主**表达层级：`folder-scope` 宿主包住 `all-sessions` 宿主（它的底页 = Scaffold + 设置页），
  设置二级页在自己那层用宿主（底页 = 设置首页）。
- 玻璃采样层从 Scaffold 内容区上移到"包住所有页面层"的容器，底栏画在采样层之外。
- 设置首页**不再拦截**返回：它是底栏目的地之一，按返回直接回桌面（用户 2026-10-28 拍板）。
- `closeSettings()` 一并清 `folderScopeSheet`；切 tab 一并收「全部会话」。
- 退役：`OverlayBackBackdrop` / `OverlayBackScrim` / `PredictiveBackMotion.predictivePageBack` /
  `animatePredictiveBack` / `MainActivity` 的 `settingsPredictiveProgress` 一族。

门：`PredictiveBackCoverageTest`（结构：只剩宿主一份实现、设置首页不拦返回、关设置连带收范围页）+
`PredictivePageBackHostRenderTest`（像素：p=0.6 时底页必须同时被压暗与补位；取 x=5%/15%/80% 三点，
两态可区分——去掉压暗层读数回到原色、去掉补位红条带会铺到 20%）。
## 2026-10-29 返回优先级：手势被看不见的底页吃掉（真机报障第二次）

用户装机后报：「显示范围/管理文件夹」滑返回**第一次没有反应**，第二次才收掉这一页，
而且播的是「返回设置首页」的动效。

- 机制：`OnBackPressedDispatcher` 的优先级由**注册顺序**决定（后注册的优先），
  Compose 按组合顺序注册。宿主把 `PredictiveBackHandler`/`BackHandler` 写在
  `backdrop`/`content` 之前 → 嵌在底页里的设置二级页宿主反倒排到范围页之后注册。
- 现场：`设置 → 媒体库 → 显示范围` 时两个宿主同时 `active`。第一发手势落在**被范围页整页盖住的**
  媒体库二级页上：它原地播完离场动画（用户眼里就是「没反应」），提交后 `currentGroup` 归零，
  这一发返回白白用掉；第二发才轮到范围页，动效与「二级页 → 设置首页」同族，所以像"回设置首页"。
- 改法：宿主的两个处理器挪到三层 `Box` **之后**（同一文件末尾），嵌套宿主里外层写在后面 →
  屏幕最上面那一页永远优先。判定只靠顺序，没有引入任何显式优先级 API。
- 反向验证：`BackPriorityTest`（两层宿主都 active、真实派发一次返回）在改前实测
  `expected:<[scope]> but was:<[settings-subpage]>`，改后绿。
  `PredictiveBackCoverageTest` 追加源码顺序门（`content { state.animateOut() }` 必须早于两个处理器），
  防止将来有人"整理"代码把它们挪回顶部。
## 2026-10-30 返回优先级第二次：真因是「注册时刻」，不是「写在哪个位置」

上一条的改法（把处理器挪到宿主文件末尾）装机后**仍然复现**，说明判断错了。

- 字节码取证（`activity-compose 1.10.0` 的 aar，`javap` 反汇编）：
  `PredictiveBackHandlerKt` 在 `DisposableEffect(dispatcher, lifecycleOwner)` 里 `addCallback`，
  `enabled` 只由 LaunchedEffect 调 `PredictiveBackHandlerCallback.setIsEnabled`；
  `BackHandlerKt` 是 `SideEffect` 设 enabled + 同样 key 的 `DisposableEffect` 注册。
  ⇒ 两个 helper 都**只在首次组合时注册一次**，`enabled` 变化只翻开关、**不重排队列**。
  优先级仍然等于注册顺序，但决定顺序的是**这个宿主哪一刻第一次组合**，与它在层栈里的位置无关。
- 现场：`HomeScreen` 常驻 → 显示范围页宿主启动即注册（当时 `active=false`）；
  设置页整页在 `AnimatedVisibility(visible = settingsOpen)` 里 → **打开设置那一刻才组合**，
  它内部二级页宿主于是注册得比范围页更晚 = 永久最高优先级。
  所以「设置 → 媒体库 → 显示范围」时，第一发手势仍落在被整页盖住的媒体库二级页上（原地播完离场 =
  用户眼里「没反应」），第二发才轮到范围页。
- 改法：宿主内加激活代次 `activationEpoch`（`mutableIntStateOf`），只在 `active` 变真时 `++`，
  两个处理器用 `key(activationEpoch)` 包住 → **成为页面的那一刻重新登记 = 登顶**。
  `active` 变假不重建，守住「常驻组合、只翻 enabled」纪律（条件组合会在手势协程没跑完时
  `removeCallback`，7edecb2 就是这类）。嵌套深度、源码位置都不再影响优先级。
- 反向验证：`BackPriorityTest.pageThatBecameActiveLastWinsTheBackGesture` 复刻真机时间线
  （范围页宿主常驻不 active → 打开设置页组合 → 二级页 active → 范围页 active → 派发一次返回），
  改前实测红 `expected:<[scope]> but was:<[settings-subpage]>`，改后绿；
  `PredictiveBackCoverageTest` 追加「代次只在 active 分支 +1」「两条处理器必须被 `key(activationEpoch)` 包住」。
- 教训：上一轮那条「嵌套宿主里外层写在后面 → 最上面那一页永远优先」的结论是错的，已由本条取代；
  源码里处理器放末尾仍然要保留（同一拍组合时它是对的），但**它不足以修这个 bug**。
## 2026-10-31 底栏 tab 改整页横移、全部会话行尾改 ⋮、失联占位收成一份

用户三条报障（原话）：

- 「全部会话页的播放图标也统一为更多按钮。被删除的视频背景没有统一（历史记录/收藏页）。先讨论」
- 「还有底栏的tab切到动画速度主流数值是多少，现在我感觉有点快了」
- 稿页试用后追加：「tab动画还是很快啊，看看别人是怎么实现的（only_player）。影片的图标太小了。」

### 现场读数

| 事 | 改前 |
|---|---|
| tab 切换 | `slideInHorizontally(contentShift) { w -> shift * w / 14 }` + `fadeOut(180ms)` —— 位移约 **26px**（390dp 屏），屏幕主体几乎不动，读成「瞬间换完」 |
| 全部会话行尾 | 一枚 `Icon(PlayArrow)` **不可点**，重命名/删除只能长按整行弹 `ModalBottomSheet`；其它三页都是行尾 ⋮ + `AppDropdownMenu` |
| 失联占位 | 收藏 `surfaceContainerHighest` + `Icons.Default.Star` **24dp**；历史把 `Icons.Default.Movie` 的 `modifier` 直接塞成 `fillMaxSize()` → **铺满 104×64 整块**；底色差 ≤2/255（`223,227,217` vs `225,228,219`），肉眼差的是图标尺寸与文案 |
| 历史失联副标题 | `historySubtitle` 只拼「相对时间 + 体积 + 高度p」，`libraryVideo == null` 时静默少两段 → 「21 天前」与正常记录长得一样 |

### 参考实现（only_player，读的是 main 分支源码）

- 四个根 tab 就是一个 `HorizontalPager`（`beyondViewportPageCount = 0`），**不淡入**，切换是 `pagerState.animateScrollBy(整页宽度)`；时长 `100 * pageDistance + 100`、`EaseInOut` → 相邻 **200ms**。
- 它的 200ms 比我们的 180ms **还短**，却「慢得清楚」：差别在**位移量**（整屏 360px 两层一起走 vs 我们 26px + 交叉淡化）。这条否掉了「调时长」这个方向（用户已在稿页上把 180/220/240 三档都试过）。

### 决定

- tab 切换选**乙**：新页整屏滑入、旧页反向退 1/4 屏并压暗、500ms + `CubicBezierEasing(0.32f, 0f, 0.16f, 1f)`；
- 失联占位图标**44dp 影片图标居中**（36/40/44 三档里选的 44；28dp 那次反馈「太小」）；
- 全部会话行尾 ▶ → ⋮，**长按入口不保留**（用户原话「按长不保留」）。

### 落码

1. `Motion.kt`：`TabSwitchDurationMs = 500`、`TabSwitchSpec`、`TabSwitchFadeSpec`、`TabSwitchExitAlpha = 0.55f`、`TabSwitchExitFraction = 4`、`rememberTabSwitchSpec()`/`rememberTabSwitchFadeSpec()`（减动效 `snap()`）。
2. `HomeScreen` 的 tab `AnimatedContent`：`Modifier.fillMaxSize().clipToBounds()`（裁掉滑出内容区的页面）+ 新页 `shift * w` + 旧页 `-shift * w / 4` 且 `fadeOut(targetAlpha = 0.55f)`。旧页淡到 0 会露出窗口底色 = 闪白一下，所以留 0.55。
3. 新文件 `feature/home/LostMediaBadge.kt`：`LostMediaIconSize = 44.dp`，`Box(缩略图真源尺寸, shapes.small, surfaceContainerHighest)` + 居中 `Icons.Default.Movie`（`contentDescription = null`，语义由行内文案承载）。收藏页删掉私有 `LostBadge()` 与星形导入；历史页两处（文件已不在 / 这一次取不到帧）都改调它。
4. `HistoryVideoList.historyVideoMissing(video, libraryVideo)`：**媒体库 URI 且库里查不到**才算丢失。只看「查不到」会冤枉「导入…」进来的 SAF 视频（它们的 authority 是某个 provider，本来就不进媒体库列表）——这正是真机上点「导入…」播完一支再回历史会看到的样子。
5. `historySubtitle`：丢失时直接返回「找不到该文件 · 相对时间」；`HistoryRow` 丢失时不再跨进程抓帧（读也读不到）。
6. `ProjectRow`：`combinedClickable(onClick, onLongClick)` → `clickable(onClick)`；行尾 `IconButton(MoreVert) + AppDropdownMenu(重命名/删除)`；整段 `ModalBottomSheet` 删除。

### 门与反向实验（八条都实测红过，文件按 `md5sum` 还原一致）

| 实验 | 红在哪 |
|---|---|
| `AnimatedContent` 去掉 `.clipToBounds()` | `tabSwitchingMovesWholePagesAndDimsTheOldOne`：整屏位移必须裁边… |
| 位移改回 `shift * w / 14` | 同上：新页必须按**整屏宽度**进场 |
| 旧页去掉 `targetAlpha = TabSwitchExitAlpha` | 同上：旧页反向只退 1/4 屏并压暗 |
| `TabSwitchSpec` 去掉减动效 `snap()` 分支 | 同上：减动效一律 snap |
| 行尾 ⋮ 换成别的图标 | `theSessionRowOffersTheSameOverflowMenuAsOtherLists`：行尾必须是 ⋮ |
| `AppDropdownMenu(` 写成 `AppDropdownMenu (` | 同上：菜单必须走共用件 |
| `historyVideoMissing` 去掉 URI authority 门槛 | `HistorySubtitleTest.safImportsAreNotCalledMissingJustBecauseTheLibraryCannotSeeThem` |
| 收藏页 `else -> LostMediaBadge()` 换成空 `Box` | `FavoritesWiringTest.lostPlaceholderHasExactlyOneImplementation`（+ `lostRowsShowABadgeAndOfferRelocation`） |

顺带修了一处门自身的假绿：`rowsPaintTheirOwnRoundedShape` 原来对**整个文件**禁用 `clipToBounds()`，而 tab 整页横移新增的那一处是**裁页面**不是「给行假圆角」→ 反判收进逐行 `body`（原意就是「行不许用外层 clipToBounds 代替自己的圆角」），牙齿保留、误伤消除。

### 出图

`home-history-lost-390.png` / `home-history-lost-320-font200.png`（新增：一条还在 + 一条失联并列）、`home-favorites-390.png`（失联行换成 44dp 影片占位）。390 下两页占位完全一致；320dp + 200% 下副标题被截成「找不到该…」——与同一行片名被截成「已经删…」属同一类（`maxLines = 1` 的既定取舍），不额外加宽。

---
## 2026-11-01 底栏 tab 切换去掉旧页淡化（「现状改」）

真机报障（用户附 7.37s 录屏）：「这动画对吗？而且设置页的动画还不一样啊」；看完稿页后又问「现状的 tab 有叠影无法解决吗？」。

### 现场读数

| | 底栏 tab 切换 | 设置页进出 |
|---|---|---|
| 新页 | `slideInHorizontally(tabSlide) { shift * w }`（整屏） | `slideInHorizontally(pageShift) { it / 14 }`（约 77px）+ `fadeIn` |
| 旧页 | 退 1/4 + `fadeOut(targetAlpha = 0.55f)` | 同向滑出 + `fadeOut` |
| 时长 | 500ms / `.32,0,.16,1` | 位移 200ms、淡化 180ms |

两地并存源于 2026-10-31 那一轮只改了 tab，设置页从未跟随 —— 当时文档里「tab 与设置页同一套」的说法随之失效。

### 根因（拆成两半，只有一半是缺陷）

1. **缺陷**：旧页「压暗」被写成 `fadeOut(targetAlpha = 0.55f)`，即**变淡**而非变暗。切换头 250ms 里大半个屏幕是「半透明的旧页压在窗口底色上」，真机读成幽灵/发白。
2. **不是缺陷**：切换期间两层同框。隔离探针（两页纯色，逐帧量新页左边缘：120ms 98% → 240ms 47% → 360ms 12% → 540ms 0%）证明新页不透明且画在旧页之上，被覆盖处是纯新页色；"两层"只发生在没被盖住的那 1/4 条，那是纵深本意。

### 决定

用户拍板**先按「现状改」出一版**：只去掉旧页淡化，位移量、时长、曲线、退 1/4 全部不变（当时稿页的 `nowfix` 格；`mockups/motion-unified-schemes.html` 已删）。全站统一形态（方案一/二/三）留待真机看过这一版再定。

### 落码

1. `HomeScreen` 的 tab `AnimatedContent`：旧页 `slideOutHorizontally(tabSlide) { -shift * w / TabSwitchExitFraction }`，**不再 `+ fadeOut(...)`**；`val tabFade` 与两条 import（`TabSwitchExitAlpha`、`rememberTabSwitchFadeSpec`）一并删除。
2. `Motion.kt`：删 `TabSwitchFadeSpec`、`TabSwitchExitAlpha = 0.55f`、`rememberTabSwitchFadeSpec()`（本次变更导致失效的死规格）；`TabSwitchExitFraction` 的 KDoc 补「退场这一层不许再叠淡化」。
3. `docs/rules-ui.md`：底栏条目去掉淡化表述、补禁令；门名改为 `tabSwitchingMovesWholePagesWithoutFading`。

### 门与反向实验（都实测红过，文件按 `md5sum` 还原一致）

| 实验 | 红在哪 |
|---|---|
| 旧页加回 `fadeOut(tabFade)` | `tabSwitchingMovesWholePagesWithoutFading`：「旧页退场不许叠淡化：半透明旧页会透出窗口底色，真机上读成幽灵/发白」 |
| `Motion.kt` 加回 `TabSwitchExitAlpha = 0.55f` | 同上：「压暗档已随淡化一起去掉，别留在 Motion.kt 里当摆设」 |

（第一条实验同时让 `contentSwitchesUseTheSharedFadeSpecAndRespectReducedMotion` 报 `expected:<5> but was:<6>` —— 那是实验本身多调了一次 `rememberContentSwitchSpec()`，不是回归。）
## 2026-11-01 续：叠影的真根因（tab 页没有不透明底）+ 设置页并入宿主

### 现场

去掉旧页淡化后用户仍报「还是有叠影」，并追加「设置页的动画还不一样」（m04558/m04972 两段录屏）。逐帧取证（1080×2376、7.28s）拿到两条互不相干的结论：

| 现象 | 读数 | 结论 |
|---|---|---|
| 切 tab 途中整屏像两页叠着 | 1.05s 帧里，「收藏」自己的 7 行之外，每一行的**空隙**都透出上一页（历史播放）的行：`Record_2026-10-2… / 找不到该文件 · 14 小时前`、`《存在感：零》第六集… / 21 小时前 · 22.1MB · 720p` 等；1.30s 帧全部消失 | 新页（有文件夹卡）盖住旧页的缩略图，所以新页在上层 → 幽灵来自**上层新页背景透明** |
| 一次切换的可见位移约 400ms | 中部暗块 x：90.7%(0.77s) → 41%(0.93s) → 11%(1.05s) → 4.6%(1.17s) | 机制正常（500ms + 曲线尾部极慢），问题不在时长/曲线 |

### 根因

1. `HomeScreen.kt:706` 的 `AnimatedContent` content 直接是 `SaveableStateProvider(tab) { when(tab){…} }`，**三个 tab 页都没有底色**；`FavoritesTab` 里那块 `Surface(background)` 属于夹内页 `FavoritesFolderPage`，不是 tab 页本身。仓内早有同型注释：`VideoLibraryTab.kt:531`「不透明底：内容层必须盖住底下的总览」。删 `fadeOut` 只是把「变淡透出」换成「原样透出」。
2. 设置首页是**唯一**没进宿主的层级页：`AnimatedVisibility` + `slideInHorizontally(pageShift){ it / 14 }`（约 77px）+ `fadeIn/fadeOut(pageFade)` 200/180ms，底页纹丝不动；另外四页是宿主 420ms 整屏滑 + 补位 + 压暗。全仓 `it / 14` 只剩那两行。
3. 设置页自持补间的另一个后果：它挂在 `favorite-folder` 宿主的 `backdrop` 里，**打开设置前不清页面栈**时会被收藏夹/全部会话整页盖住（「只有药丸动、界面不变」同款）。

### 决定（用户拍板）

- tab 页不透明底 = **修法甲**：在 `AnimatedContent` 的**页面包装层**加一处（覆盖三个 tab），不许每页各写一遍。
- 设置首页**并入宿主**并统一 420ms 整屏滑，但**不接管返回**：它要的是与另外四页同一套动效，返回仍由系统「窗口缩回桌面」处理（用户原话「按返回直接回桌面这不是合理的设计吗」——那是的，前提是**不接管**手势；一旦挂 `PredictiveBackHandler`，预览露出的是下面的 tab 内容、提交却退出应用，预览与结果不一致）。

### 落码

1. 宿主新增 `kind: PredictivePageKind`（`Stacked` / `Destination`）：`Destination` 不登记返回处理器、进出都整屏滑（`ENTER_DURATION_MS`）、底页不淡化不压暗；`settle(...)` 新增 `interpolator` 形参（`setInterpolator(...)`，不能写成 `interpolator = ...` —— 撞 `ValueAnimator` 同名属性会报 `'val' cannot be reassigned`）。
2. `HomeScreen`：设置页从 `AnimatedVisibility` 换成 `PredictivePageBackHost(name = "settings", kind = Destination, backdrop = { Scaffold(...) }, content = { Surface(...) { settingsContent(...) } })`；tab content 包一层 `Box(Modifier.fillMaxSize().background(colorScheme.background))`；新增 `openSettings` 统一「先清页面栈再开设置」（浮条与停靠条共用）；删 `pageShift`/`pageFade`。
3. `Motion.kt` 删 `ContentShiftSpec`/`rememberContentShiftSpec()`（`ContentSwitchFadeSpec` 仍有顶栏/底栏/浏览模式四处用）。

### 门与反向实验（都实测红，文件 `cp` 还原后 `md5sum` 一致）

| 实验 | 红在哪 |
|---|---|
| 去掉 tab 包装层的 `.background(...)` | `tabContentPagesPaintAnOpaqueBackground`：「tab 页面包装层必须铺不透明底」 |
| 设置页 `kind` 改回 `Stacked` | `everyPageLevelDestinationSharesOneHostMotion`：「设置页是底栏目的地…必须声明 kind」 |
| 宿主 `val consumesBack = true`（忽略 kind） | `PredictiveBackCoverageTest`「只有压层级页登记返回」+ 像素门 `destinationKeepsTheBackdropStillAndUndimmed`「底页不许补位，实测 r=237 b=131」 |
| 往 HomeScreen 注入 `slideInHorizontally(spec) { it / 14 }` | `everyPageLevelDestinationSharesOneHostMotion`：「设置页不许再出现 `it / 14`」 |

另：`homeSettingsSlidesIn` 这张「滑入中段」截图**删了** —— 宿主的进度由 `ValueAnimator` 驱动，Robolectric 的 compose 时钟推不动它，拍到的永远是"已到位"；动效两态改由 `PredictivePageBackHostRenderTest` 直接摆进度量像素（新增 `destinationKeepsTheBackdropStillAndUndimmed`）。
## 2026-11-01 续二：底栏目的地改「两层整屏推出」，tab 与设置合并成一套

用户原话：「改成前面说的"新页整屏滑入，旧页整屏向左推出，不淡不压暗。tab 与设置完全同一套"」——指稿页的 `s1` 方案（`mockups/motion-unified-schemes.html`，稿已删）。

### 现场（改前）

| | 底栏 tab 切换 | 设置首页（`kind = Destination`） |
|---|---|---|
| 新页 | 整屏滑入 | 整屏滑入 |
| 旧页 / 底页 | 反向只退 **1/4 屏** | **完全不动**（只是被前景盖住） |
| 时长 / 曲线 | 500ms + `cubic-bezier(.32,0,.16,1)` | 420ms + `PathInterpolator(0.2,0,0,1)` |
| 淡化 / 压暗 | 无 | 无 |

两处「不淡不压暗」都到位了，差的是两件事：①旧页/底页的位移量不对称（一个 1/4、一个 0），读起来都像「换内容」而不是「换了一页」；②时长曲线两套，切换 tab 再进设置能明显感到速度不一样。

### 决定

- 一个规格管两处：`DestinationSlideDurationMs = 220` + `cubic-bezier(.4,0,.2,1)`（Material 标准缓动，落在 motion token short4/medium1 的 200~250ms 区间）。
- 位移对称：前景 `+p·宽`、底页/旧页 `−p·宽`，两层同拍整屏反向横移。
- 不淡不压暗：`fadeOut`、压暗层、`TabSwitchExitFraction` 全部不参与这条路。

为什么可以比 500ms 短：500ms 属于「旧页只退 1/4 + 新页整屏」那版 —— 两层位移量不对称，才需要拖长时间把动作看清楚。两层都走整屏之后位移量本身足够，220ms 反而不显拖沓（稿页上用户挑的 `s1` 就是这个数值）。

### 落码

1. `ui/theme/Motion.kt`：`TabSwitchDurationMs`/`TabSwitchSpec`/`TabSwitchExitFraction`/`rememberTabSwitchSpec()` → `DestinationSlideDurationMs = 220`、`DestinationSlideSpec`（`tween(220, CubicBezierEasing(0.4f, 0f, 0.2f, 1f))`）、`rememberDestinationSlideSpec()`。
2. `navigation/PredictiveBackMotion.kt`：新增 `destinationInterpolator()`（`PathInterpolator(0.4f, 0f, 0.2f, 1f)`）—— 同一套动作给 `ValueAnimator` 的那份表达。
3. `navigation/PredictivePageBackHost.kt`：Destination 的进/退场改用 `DestinationSlideDurationMs.toLong()` + `destinationInterpolator()`；底页 `graphicsLayer` 的 Destination 分支 `translationX = -p * size.width`（原来停在 0）；补位/压暗的条件收紧成 `consumesBack && …`。
4. `feature/home/HomeScreen.kt`：tab 旧页 `-shift * w / TabSwitchExitFraction` → `-shift * w`（整屏）。

### 门与反向实验（都实测红，`cp` 还原后 `md5sum` 一致）

| 实验 | 红在哪 |
|---|---|
| 底页 `translationX = -p * size.width` 改回 `0f` | 像素门 `destinationPushesTheBackdropOutWithoutDimmingOrFading`：「p=0.6 时 x=5% 应为蓝，实测 r=229 b=53」（红块没被推走） |
| tab 旧页改回 `-shift * w / 4` | `tabSwitchingMovesWholePagesWithoutFading`：「旧页必须**整屏左推**」 |
| 设置页 `kind` 改回 `Stacked` | `everyPageLevelDestinationSharesOneHostMotion`：「设置页是底栏目的地…必须声明 kind」 |

`tabSwitchingMovesWholePagesWithoutFading` 新增一条跨文件对应关系：宿主必须同时出现 `DestinationSlideDurationMs.toLong()` 与 `PredictiveBackMotion.destinationInterpolator()`，且 `PredictiveBackMotion.kt` 里那条曲线是 `(0.4f, 0f, 0.2f, 1f)` —— 两处各写一份数字就会漂移，而「tab 与设置不一样」正是漂移的结果。
## 2026-11-01 续三：底栏目的地底页横移漏了「shown」前提 → 除设置页外全空白

**现场**：装机后首页三个 tab 全白（只剩底栏），进设置页正常，关于页版本行也不动。

**根因（一处，非两处）**：`PredictivePageBackHost` 的 `Destination` 底页位移写成了无条件 `translationX = -p * size.width`。宿主闲置时 `state.progress` 停在 **1**（复位到屏外的既定值），于是设置宿主的底页 —— 也就是整个 `Scaffold`（三个 tab 的全部内容）—— 被永久推到左边一整个屏宽之外。设置页自身正常，因为它是该宿主的前景。上一版给 Destination 加"底页整屏反向左推"时，只在**进场段**（`shown = true, p = 0.6`）量过像素，闲置态没人量。

**改法**：`translationX = if (state.shown) -p * size.width else 0f`。只在过渡期间横移，过渡结束（`shown = false`）回到 0。

**为什么现有门没抓到**：像素门 `destinationPushesTheBackdropOutWithoutDimmingOrFading` 把进度摆在 0.6 且 `active = true`，从来没测过"宿主没被激活"这一态；源码门只能证明表达式在，证明不了它在闲置时算了什么。

**新门**：`inactiveDestinationLeavesTheBackdropInPlace`（`PredictivePageBackHostRenderTest`）——`active = false`、`progress = 1`，断言 x=5% 仍是红条带（r>215 b<60）、x=80% 仍是蓝（r<60 b>200）。反向实验：去掉 `state.shown` 前提 → 实测「x=5% 应是红条带（0xE5≈229），实测 r=250 b=250」＝窗口白底，与真机截图同形。

**关于页版本行**：`BuildConfig.GIT_HASH`/`GIT_TIME` 取自**最后一次 git 提交**（`app/build.gradle.kts:35-36`），不是构建时刻 —— 本批改动至今未提交，所以仍显示 `d8dee4f 10-28 18:55`。这不是缺陷，是当初刻意的设计（同一提交版本号固定）。要让它变，得提交。
## 2026-11-02 续六：页面顶栏改为「无条件在场」

**真机现场**：退出选择态仍「闪一下」（上一轮只撤了跨形态的 `Crossfade`，高度依赖还在）。
**根因**：页面顶栏原来用 `if (topBarMode == HomeTopBarMode.NORMAL)` 门控 —— 进选择态时它消失、槽里的选择栏出现；
两层的**内容区高度**都要在这一帧切换（Scaffold 先量顶栏再排内容），真机上读成一帧的下移再复位。
**改法**：页面顶栏**三种形态下都画**（去掉门控）。模态顶栏照旧画在 `Scaffold` 槽里、盖在它上面（不透明 `TopAppBar`），
于是内容区高度在所有形态下恒定，没有可跳的量。
**另一处**：收藏新建夹的 `fav:flash` 读数已加进运行日志（`token` / `rows` / `first`），用于在真机上区分
「effect 没跑」与「跑了但没画出来」—— 这是第三次「有操作但没有任何反馈」，不再凭猜。
## 2026-11-03 续八：页面顶栏必须条件渲染（「两条顶栏」是自己的回归）

**现场**：用户装机后发截图（1380×3036）：「这不对吧，不是应该替换顶栏吗」——选择态里
「已选择 1 / ✕ ⓘ⋮」在最上，下一行还是「视频 + 搜索/布局/⋮」两条顶栏并列。

**怎么来的**：上一版为了「进/退选择态时内容区高度不变」，把页面顶栏改成三种形态都无条件渲染
（去掉 `if (topBarMode == HomeTopBarMode.NORMAL)`）。假设是「模态顶栏画在槽里、盖在它上面」，
但 `Scaffold` 的 `topBar` 槽是**占位**（把内容推下去），不是覆盖层 —— 两层同时画必然上下排列，
内容还额外被顶下去一个顶栏高，于是「切进切出选择态 UI 跳动」反而更明显。

**先量后改**（离线探针，Robolectric NATIVE，`w390dp-h844dp-xhdpi`）：
- 语义量：普通态首行 `v1.top = 304`，选择态同样 `304` → **两态内容顶边相同**，不需要「无条件在场」钉高度。
- 像素量：`normal → selected` 差异行从 y=43 起（顶栏区）；退出后 `exit+32ms` 起与普通态只差底部
  y≥1528 那一段（底栏换场），顶栏与列表区在一帧内回到普通态。

**决定**：页面顶栏恢复条件渲染，槽里那份负责模态态。门 `tabTopBarSlidesWithItsPage` 追加断言
「`HomeTabTopBar(` 前必须紧邻 `if (topBarMode == HomeTopBarMode.NORMAL) {`」；反向实验把条件换成
`run {` → 该门变红（消息「两层同时画就是两条顶栏叠着」），`cp` 还原后 `md5sum` 一致。

**教训**：`Scaffold` 的 topBar/bottomBar 槽是占位而非覆盖层；「把两层同时画上去」这种改法必须先量
两态的内容顶边，不能只凭「模态应该盖在上面」的直觉。
## 2026-11-03 续十：「取消选中 / 关闭搜索会闪一下」= 退出选择那一帧整页下移 64dp

**用户报障**：「现在取消选中状态和搜索都会闪一下」（此前两版修法都没打中：11-02 撤掉跨形态 `Crossfade`、11-03 把页面顶栏改成三种形态都画——后者还引入了「两条顶栏叠着」）。

**取证**（`Record_2026-11-03-21-43-06…mp4`，6.66s / 1080×2376 / `fps=30` 抽 200 帧）：
- 逐帧扫「哪一块像素在变」：整段只有一次全屏级变化落在 **t=2.00s 那一帧**（f0060），其余变化都在顶栏或底栏条带内。
- 量文字带 y：普通态与选择态的顶栏标题都落在 y=187–243、首行缩略图都在 y=372 —— 两态**稳态位置相同**（与更早的 `SelectionShiftProbeTest` 读数一致：首行 144px / 第二行 304px 两态相同）。
- 但 f0060 那一帧所有带整体 +192px：**192px = 64dp = 一个 `TopAppBar` 高** ⇒ 那一帧内容被多顶了一个顶栏，下一帧回位。用户看到的「闪一下」就是这 33ms。
- 同一段录屏里搜索态进出（f0089 进、f0133 出）：barDark / 文字带 y 全不变 ⇒ **没有位移**。

**根因**：顶栏跨两层。普通态的顶栏画在页面里（`AnimatedContent` 的 content 内），选择/搜索态画在 `Scaffold(topBar)` 槽里。退出选择的那一帧：`topBarMode` 已变 NORMAL（页面顶栏开始画），而 `Scaffold` 的槽还报着上一帧的 64dp 高 —— 于是「槽占位 64 + 页面自画 64」= 内容被顶下 192px；下一帧槽重新测量为 0，弹回。

**决定**：顶栏整体搬进内容层，`Scaffold` 的 `topBar` 恒空。普通态顶栏无条件在页面里（随 tab 滑）；选择/搜索态画在同一内容层、**盖在**页面顶栏之上（不透明画布 + `TopStart`），只盖不占位。这样进出模态态不改变任何被测量的量。

**落码**：`HomeScreen.kt` —— `topBar = {},`；页面顶栏去掉 `if (topBarMode == HomeTopBarMode.NORMAL)` 包裹；模态顶栏移到 `AnimatedContent` 之后的 `if (topBarMode != HomeTopBarMode.NORMAL) { Box(... .background(background)) { when (topBarMode) { … } } }`；两处顶栏改传 `windowInsets = WindowInsets(0, 0, 0, 0)`（`HomeSearchTopBar` 新增该参数），因为状态栏那段已由 `Scaffold` 的 `insets` 让过。

**反向验证**（实测红，还原后 `md5sum` 一致 `cd1dd0824fe23c494105e3d50b948beb`）：把页面顶栏加回 `if (topBarMode == HomeTopBarMode.NORMAL) { … }` → 新门 `HomeShellTest.enteringAndLeavingModalTopBarsNeverMovesTheList` 在「进选择态不许把列表推下去」处变红（`HomeShellTest.kt:482`）。

**门**：`HomeShellTest.enteringAndLeavingModalTopBarsNeverMovesTheList`（普通/选择/退出/搜索四态列表首行 y 一律不动）、`HomeShellWiringTest.tabTopBarSlidesWithItsPage`（槽恒空 + 页面顶栏无条件 + 模态顶栏在 `homeTabContent` 之后 + 三处 `WindowInsets(0,0,0,0)` + 模态画布不透明）。
## 2026-11-05 底栏让开全面屏手势区 + 角落组次序与方向图标尺寸

**报障**（用户原话，m01486）：「底部控件没有给出手机全面屏手势的间距，播放列表按键放到右下第一位置，旋转图标太大了吧」——附真机截图，底栏第二排按钮的下沿离屏底约 18dp，手势条正压在这一排上。

**根因**：播放页是沉浸式，`MainActivity.kt:1275` 的 `setSystemBarsHidden(true)` 用 `WindowController.hide(WindowInsetsCompat.Type.systemBars())`；系统栏被藏起来后，Compose 的 `WindowInsets.systemBars` 底部读数就是 **0**，底栏因此只剩自己的 8dp 内边距。`navigationBarsPadding()` 同理为零，换它不解决问题。

**口径**：底部改用「即使系统栏被藏起来也占着的位置」——`systemBars ∪ systemBarsIgnoringVisibility ∪ systemGestures ∪ displayCutout` 再 `only(WindowInsetsSides.Bottom)`（`union` 逐边取最大，不会叠成两倍），横向仍只用 `systemBars ∪ displayCutout` 的 `only(Horizontal)`：`systemGestures` 的左右是返回手势区，加到横向上会把整排内容往里挤。顶栏不动（沉浸时它只靠挖孔 inset，截图里位置正常）。

**另外两项**：角落组次序按用户指定改成「播放列表 → 旋转 → 倍速」（参考实现是 `[ROTATE, PLAYLIST, PLAYBACK_SPEED]`，这里以用户为准）；方向那枚的字形缩到 20dp（`PlayerCornerRotateIconSize`）——`Icons.Outlined.ScreenRotation` 的图形几乎顶满 24dp 画布，与另两枚并排实测宽 85px vs 80/75px（3x 密度），视觉上就是大一号。

**落码**：`app/src/main/java/com/guanlan/compare/feature/player/PlayerScreen.kt`（底栏两层 `windowInsetsPadding`、`PlayerCornerControls` 换序、`PlayerControlsButton` 新增 `iconSize: Dp = PlayerControlsIconSize`、常量 `PlayerCornerRotateIconSize = 20.dp`）。

**门**：`PlayerControlsLayoutTest.theRotateGlyphIsSmallerThanItsNeighbours`（未合并树里量图标节点：旋转 20dp、另两枚 24dp）、`PlayerControlsLayoutTest.theCornerControlsSitAtTheBottomRight`（次序改为 播放列表 → 旋转 → 倍速，左缘递增）。

**反向验证**：删掉 `iconSize = PlayerCornerRotateIconSize` → 上面那枚新门实测红（1 failed），`cp` 还原后 md5 `edffa15ea5f27c4748a68d764f6d8fe2` 一致。

**踩坑**：`WindowInsets.systemBarsIgnoringVisibility` 是 `@ExperimentalLayoutApi`，而 `@OptIn(ExperimentalMaterial3Api::class)` 与 `@Composable` 分处两行，用「注解紧贴 `private fun`」的模式替换会落空——要连 `@Composable` 一起匹配，否则改了等于没改、编译错误照旧。
## 2026-11-09 「0:00 还是一闪」——形参被监听器捕获成首帧值

上一轮已经让换片回调顶住 `pendingResumeMs`、并给 `onPositionDiscontinuity` 加了抖动判据，用户升级到 `11-09 11:14` 那版后仍报「还是闪，是 00:xx 闪到 xx:xx」。

**取证**：用户给的三点回答（播放列表那一行 / 先 0:00 再跳 / 装的是 11-09 11:14）+ 一份 69 KB 运行日志。日志里 `prog:transition reason=2 … sampled=0 chosen=0` 与随后 `prog:live … => 5892 was=0` 说明：换片后进度表里那一支先是 0，一秒后才出现真实值——与"先 0:00 再跳"完全吻合。

**根因（两层）**：
1. `Player.Listener` 建在 `DisposableEffect(player)` 里，key 只有 `player`，于是 lambda 里读到的 `pendingResumeMs` 是**首帧那次组合**的值（那时还没有任何换片，恒为 0）。逻辑写得再对，走的分支永远是「目标 = 0」。
2. 500ms 轮询是第三个写入点，从来没被守卫过；`seekTo` 经 Binder 到 `PlaybackService` 才生效，落地前 `currentPosition` 就是 0。

**改法**：`positionMs` 收成**单一写入口** `applyReportedPosition(reported)`，三处都走它；判据落到纯函数 `positionAfterReport(reported, shown, pendingTarget, sinceItemChange)`；形参改经 `rememberUpdatedState` 读取，换片时写进本地 `pendingTargetMs`。顺带把「总长读不到就抹成 0」也堵掉（那是底栏 `0:12 / 0:23` 退化成 `0:12` 的来源）。

**教训**：Compose 里「形参 → 长生命周期 lambda」这条链路是最容易骗过审查的坑——代码读起来完全正确，编译、单测（如果只测纯函数）也全绿，坏的只是"捕获了哪一版值"。判断依据只有一个：`DisposableEffect`/`LaunchedEffect` 的 key 里有没有这个形参；没有就必须 `rememberUpdatedState`。门里现在钉了 `latestPendingResumeMs` 这一行，反向验证（把 `latestPendingResumeMs` 换回 `pendingResumeMs`）实测红。
## 2026-11-10 换片先闪 `0:00`：三次修改都是「读到了上一版」

**报障**：用户三连（原话）「来回切时间的数字会闪一下」→「还是闪，是 00:xx 闪到 xx:xx。先讨论」→「还是闪，不行就用日志收集看看」。第三次不再改代码，改为只加日志（`prog:pos` / `prog:pending` / `prog:shown` 三组），出一版诊断包。

**日志给出的两次实况**（OnePlus PJD110，安装 `11-10 07:02:41`）：

```
52.876 prog:pending src=seekTo index=2 ms=16374      ← 宿主打算跳到 16.374s
52.880 prog:pos src=discontinuity reported=16374 … applied=16374
52.881 prog:pos src=transition reported=0 pending=0 before=- applied=0   ← 目标读成了 0
52.917 prog:pos src=discontinuity reported=16374 … applied=16374
52.926 prog:shown idx=2 pos=0   text=0:00/0:23
52.954 prog:shown idx=2 pos=16374 text=0:16/0:23
```

```
56.478 prog:pending src=seekTo index=0 ms=0          ← 这一支本来就该从头播
56.480 prog:pos src=transition reported=16374 pending=16374   ← 读到的是**上一支**的目标
56.512 prog:shown idx=0 pos=16374 text=已看完
56.707 prog:shown idx=0 pos=66    text=0:00/0:14
```

两次都是「换片回调读到一个过期的目标值」：一次是 0，一次是上一支的 16.374s。宿主写 state 到重组合落地有 1~4ms 的窗口（日志里 `prog:pending` 与 `prog:pos` 只差 4ms），监听器建在 `DisposableEffect(player)` 里、只在重组合时才拿到新值 —— `rememberUpdatedState` 也救不了，它同样按重组合更新。

**前两次为什么没修好**：第一次只堵了 `onPositionDiscontinuity`；第二次加了宿主 `playerPendingResumeMs` 并让换片回调顶住它。两次都在改「判据」，而问题在「数据是上一版的」。这类 bug 读代码读不出来：判据正确、纯函数单测全绿、编译也过。

**改法**：换片目标改由 `resumeTargetFor(mediaItem.mediaId)` 从 `playlist.items` 里那一条自己的 `progressMs`/`durationMs` 算（过同一个 `resumePositionMs`），不依赖任何宿主时序；`playerPendingResumeMs` 状态、`pendingResumeMs` 形参、三处写入整条删除。

**门与反向验证**：`PlayerWiringTest.theCurrentRowFollowsDiscontinuitiesInsteadOfThePoll` 改为钉「用 `resumeTargetFor`」+「宿主那条链路不许回来」；把 `pendingTargetMs = resumeTargetFor(...)` 改回 `= 0L` → 该门实测红（`30 tests completed, 1 failed`），`cp` 还原后 `PlayerScreen.kt` md5 `6c3855f408e72fc7f1f8334d32a8834b`。

**教训**：跨层传「马上要用的一个值」时，不要走 Compose 状态（它至少晚一帧）；要么写进那个对象自己（这里就是队列条目），要么从事件参数里取。
## 2026-11-10 面板分层照 Material 3 落地：容器换 `surfaceContainerLow`，投影保持 0

**问题**：用户报「弹出播放列表开始时四周有阴影」，我删掉 `shadow(16.dp)` 后又反问「浮起来的层次感怎么给」。只靠自己的判断容易来回摇摆，于是先去查主流是怎么定的。

**主流读数**（都是官方页面，不是博客）：
- `m3.material.io/styles/elevation/tokens`：`Bottom sheet (modal)` 的 resting level 是 **1**，即 **1dp**；6dp 那一档是 dialog / FAB / menu 这类。规范原文一句关键：「Elevation has no shadow or value of its own by default」。
- material-components-android `docs/components/BottomSheet.md`：sheet 的 `Color` 默认 `?attr/colorSurfaceContainerLow`、`Elevation` 默认 `1dp`。
- androidx 的 `SheetBottomTokens`：`DockedContainerColor = ColorSchemeKeyTokens.SurfaceContainerLow`、`DockedModalContainerElevation = ElevationTokens.Level1`，同时把 `tonalElevation` 从 `BottomSheetDefaults.Elevation` 改成 **0.dp**（tone-based surface 之后，高度不再靠叠加色/投影表达）。
- tone-based surfaces 那篇 blog 的迁移表：`Surface at elevation +1 → Surface Container Low`。也就是说「比 surface 提一档」这件事现在由**色位**表达，不由投影。

**结论**：这类面板的层次 = 遮罩 + 容器色位；投影在这一档（1dp）本来就看不见，16dp 是我们从参考实现误搬过来的（那边没有遮罩）。所以不引入「晚出现的 4dp」之类自创档位，直接对齐规范。

**落码**（`app/src/main/java/com/guanlan/compare/feature/player/PlayerPanel.kt`）：
- `.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))` → `.background(MaterialTheme.colorScheme.surfaceContainerLow)`：色位照规范，且**不透明**（M3 的 sheet 是不透明的；96% 会让亮画面从卡片里透出来，观感发脏）。
- 投影保持没有（上一条已删 `.shadow`）。
- 1dp 描边保留：规范没要求，但亮画面 + 0.32 遮罩下这道 10% 的边能稳定住轮廓，代价接近 0。

**复核**：出图 `player-playlist-390.png` 采样卡片底 `(248,242,250)`（`surfaceContainerLow` 的暖色修补后值），卡外 x=10..20 全黑、x≥30 立即到卡片底色，**没有任何渐变暗边**；行内容、对勾、进度条不受影响。全量单测 212 类 / 1464 用例 0 失败；`tools/agents_doc_check.sh` 50 项通过。

**教训**：「照参考抄形态」和「按规范定档位」是两件事。形态可以抄，**档位（几 dp、哪个色位）要有出处**，否则会抄来一个参考实现本来不需要的补偿手段。
## 2026-11-10 面板进场改「从下往上滑 + 弹簧」：不丝滑的两个来源

**报障原话**：「弹出动画不丝滑啊」。先做了 5 个方案的可交互对比稿（`mockups/player-panel-motion.html`，未入库），用户选定 **B 弹簧**。

**两个来源，各自都够呛**：

1. **缩放中心错了。** `scaleIn(initialScale = 0.96f)` 的 `transformOrigin` 默认是 `TransformOrigin.Center`。这张卡片 `align(Alignment.BottomCenter)`、底边贴着屏幕边距——绕中心缩放意味着**底边往下跑出屏幕、上边往上抬**，看起来是「从卡片里面胀出来」，而不是「从下面升起来」。
2. **透明度与位移不在同一条时钟上。** `fadeIn()` 与 `scaleIn()` 各自带默认 spec（一个 tween、一个 spring），不保证同时结束；过渡中段整张卡处于半透明，文字边缘跟着动，就是「糊」。

**落码**：`slideInVertically(spring(0.6f, StiffnessMediumLow), { it / 13 }) + fadeIn(tween(80))`，退场 `slideOutVertically(tween(240, FastOutLinearInEasing), { it / 15 }) + fadeOut(tween(240))`，遮罩 `tween(200)`。位移量用「卡片高 / 13」「/ 15」表达，这样卡片按行数长高时位移跟着变，不用另写一套 dp。

**门**：`PlayerWiringTest.thePanelSlidesUpInsteadOfZoomingFromTheCenter` —— 这类退化编译得过、静态截图也看不出（渲染的是最终帧），只能钉源码：必须有 `slideInVertically`/`spring`，**不得出现 `scaleIn(`/`scaleOut(`**，并且 `fadeIn` 要带独立的 `tween(PlayerPanelFadeInMs)`。

**顺带的教训**：做对比稿时 `@keyframes` 的 100% 帧只写了 `transform` 没写 `opacity`，CSS 会回落到元素的**基础值**（`.panel-wrap { opacity: 0 }`），于是「弹出来一下又消失」——这条被用户当场抓到。凡是「结束态要保住」的属性，每个关键帧都得写死，不能指望回落。
## 2026-11-10 下拉菜单「影子先立起来」：整层 alpha 淡入被撤掉（新甲）

**报障链路**：用户先问「下拉菜单是不是阴影后置啊？看着不舒服」，我按静止态的颜色与投影找层次（容器 `#EBEBF3` 压在更近的 `#E5E5ED` 之上，主题 warm 处理又只留 6~12/255 的差），没能对上他的感觉；他补了一句「我是指弹出和关闭弹窗的阴影的变化」，并附了第二次录屏 —— 这才指向动画过程。

**逐帧取证**（`ffmpeg -vf "fps=30"` 抽 153 帧，对列 x=700 采样）：卡片填充 `247 → 246(f16) → 242(f17) → 239(f18) → 236(f19-20) → 235(f21+)`，只爬 12/255 却要 ~200ms；开场第 16–17 帧是「文字与一圈阴影已经在、卡片填充还接近页面色」，关闭时完全反向。也就是用户说的「阴影后置」——影子先成形，卡片后长出来。

**根因**：`graphicsLayer { alpha = alpha }` 套在**整个** Popup 内容外。填充对比度只有 12/255，淡到 0.6 就看不出来；而投影是往暗方向叠、同样的 alpha 下先被眼睛读到。再叠一层：`Surface(shadowElevation = 3dp)` 挂在高度从 0 长到全高的节点上，影的轮廓每帧按当前尺寸重算，所以 0~60% 几乎无影、落定那一帧才长满 —— 这一步是用户看到的「落定后再出投影」。

**为什么没走「卡片恒全高 + 位移 + 父级裁剪」**：影子必然与宿主同形状，裁掉半张卡影子也只剩一半；把影放到裁剪层外又变成「整张纸的影配半张纸的卡」，正是原报障。掉头改成「新甲」：去掉整层淡入，卡片第一帧即实色，影跟着卡片连续生长。

**落码**：`AppDropdownMenu.kt` 的 `graphicsLayer` 只剩位移（`DROP` 的 `translationY`、`SLIDE` 的 `translationX`）；`alpha` 动画保留，但只作 `MenuEffect.FADE` 的 `contentAlpha`（不是死代码）。门 `HomeShellWiringTest.dropdownMenusKeepAScreenEdgeMarginOnlyWhenNeeded` 加了反向断言 `!shared.contains("this.alpha = alpha")`。

**教训**：低对比度的底色上，**透明度的优先级高于亮度**——半透明最先被读出来的是「更暗的那部分」（投影），不是「和背景几乎同色的那部分」（卡片底）。这类问题在静止态截图上完全看不出来，必须逐帧采样。

**补丁（同日，用户「收起按以前的来」）**：整层淡入撤掉之后，**收回**也一并变成纯收缩——实色卡片一路缩到只剩一条 6px 的边，逐帧量到约 8 帧（≈270ms）可见；旧包带淡出时 3 帧（≈100ms）就看不到了。用户的判断是收回太拖，于是把两头拆开：`layerAlpha` 用 `transitionSpec = { if (targetState) snap() else exitSpec }` —— **展开 snap、收回淡出**。这也解释了之前那个反直觉读数：旧包「打开只用 4 帧」，其实是因为前段被淡入藏掉了，卡片的几何高度一直是 ~10 帧。教训：**单独改一条通道（透明度）会同时改变另一条通道（尺寸）的可见时长**，收与开要分开定。
## 2026-11-11 外观页标题间距与「二级页不显示底栏」

**报障链路**：用户先指「外观页面里，标题与顶栏标题之间的间距过大，而其他设置页面的子页面都是统一风格」，同一句里要「主流 App 进入子菜单（二级页面）时都不显示底部 dock 栏」，随后拍板（原话）「按你的建议来，一次到位」。

**间距的根因只有一处**：外观页每一组都包在 `AppearanceGroupCard` 里，而它给首行加 `padding(top = AppearanceGroupGap = 20dp)` —— **首组也吃**。其它五个子页的首块是卡片（外层 `SettingsSubPage` 8dp + 段内 12dp），外观页首块是组标题、没有卡片内边距，于是首行比别的页低 8dp。离线出图实测 `settings-light-*.png`：外观首块墨迹顶 194px、播放 178px（390dp/2x）；真机上顶栏标题到首组标题之间 68.7dp 空白。修法是给 `AppearanceGroupCard` 加 `firstInPage`，**只首组置 0**，组间仍是 20dp。

**底栏的根因是「没人负责藏它」**：dock 画在根层（为了不被整窗页盖住），显隐只判停靠/悬浮两档；`settingsOpen` 只决定「设置」那项是否选中。要按页面藏，必须先让 `HomeScreen` 拿到「二级页开着」这件事 —— 而设置子页状态原来是 `SettingsDialog` 内部的 `currentGroup`（`remember`），宿主拿不到。于是把 `PredictivePageBackHostState` 提升到宿主，新增 `progressForSibling()` 给兄弟层读进度，另加一个布尔量 `settingsSubPageOpen`。

**为什么「进度」与「布尔量」两个都要**：一开始只做了进度（`graphicsLayer` 的 alpha 逐帧驱动），行为门直接红 —— `aFadedOutDockDoesNotSwallowTaps` 实测「底栏已淡出、同一坐标还能点开设置」。`graphicsLayer` 的 alpha **只管画、不管命中测试**，alpha=0 的节点照样吃掉那一条的触摸，于是底栏位置变成一条看不见却能点的死区。补法是把「进度归零后离开组合」加进 `DockLayer`：被挡住时在组合期读一次进度决定留不留节点（重组只发生在这一小块、且只在页面进出那一段；画的那部分仍在 `graphicsLayer` 里读，不牵动整页）。

**行为跟着改了一处**：夹内页原来靠「切底栏项」离场，底栏藏掉之后这条通路不存在了 —— `LibraryBackNavigationTest.favoritesFolderSurvivesATabRoundTrip` 改成「夹内没有底栏 → 系统返回 → 底栏回来、列表不空白」，语义与用户拍板一致。

**门与反向验证**：`theDockHidesWithThePageThatCoversIt`、`theAppearancePageStartsWithNoGroupGap`（源码接线）、`DockFollowsFullScreenPagesTest`（像素两态 + 真实触摸，对照组用「底栏在场时点得到」）、`appearanceStartsWithTheSameBaselineAsOtherSubPages`（像素基线）。反向实验：①去掉 `if (visibility <= 0.01f) return` → 触摸门红；②首组改回吃 20dp → 基线门红（50px）。两次都 `cp` 还原。

**教训**：
- 判据要按「谁画在谁上面」来写。底栏画在页面之上，所以「页面盖住底栏」不是布局事实、而是显隐事实 —— 只调透明度就等于只改了一半（看得见的与点得到的不是同一个东西）。
- 像素门的比较对象必须同一种东西：外观首块是**文字**、别的子页首块是**卡片上沿**，两者的墨迹顶天然差 5dp（行高空隙）。第一版容差写 0 时，改好的实现也判红；把容差定成 16px 才既放过行高、又拦住 20dp 组间距（50px）。
## 2026-11-11 玻璃档位收成一个总档；悬浮胶囊瘦身到 64dp + 上下 8dp

**报障与诉求**（用户原话）：「把『默认档』『毛玻璃』『液态玻璃』这三种外观合并为一个总的下拉菜单，把现有细分选项作为该下拉菜单下的可扩展选项」「Dock 栏的上下间距太大、观感偏肥大」。随后「按你的建议来」——总档叫**玻璃质感**、覆盖默认关；Dock 取**胶囊 64dp + 外间距 8dp**（视觉带 104 → 80dp）。

**为什么四处并列会自己长回去**：四种表面（工具栏、面板、滑块条、底栏）各有自己的枚举，本来还有正当理由（面板面积是胶囊 8 倍、两处最优档未必相同）。但真实使用里 99% 的情况是「全都要同一档」，于是每个枚举各摆一枚三选一 —— 改一次风格要点四下，且四个键各自落盘，用户很难知道它们其实是四份独立状态。总档把「一起改」变成默认，把「分别调」降级成一个开关，这比再加一枚「全部应用」按钮更稳：按钮只是一次性动作，状态仍然四份；总档则是状态本身。

**迁移取底栏那一级，不取工具栏**：四处不同级时，总档必须等于其中某一处，否则打开设置页的瞬间就有一处被无声改掉。选底栏是因为它最显眼、默认档是 M3 实心（可能是用户唯一在意的那个）；其余三处靠「覆盖开」保持原值。

**五键同写**：`applyGlassLevel` 一次写 `glass_level` + 四个旧键。只写新键是个陷阱 —— 覆盖开着时下次读档走迁移分支，总档会被推回底栏那一级，用户看到「我明明改了总档」。

**Dock 的两个高度常量分工**：`BottomBarHeight`（80dp）是「与 M3 真底栏同高」的锚，占位板、选择栏、提示抬高量都引用它 —— 它曾经是 64dp，一处错账引发四处 16dp 跳动（切设置跳、最后一行被压、换档跳、进选择态跳）。所以「胶囊显得太胖」不能改它，只能另立 `CapsuleBarHeight = 64dp`：悬浮胶囊不是官方组件，没有「必须 80dp」的约束。视觉带靠 64 + 8×2 = 80 与停靠档对齐，折射带跟着变成 16dp（占胶囊 25%，与工具栏 12/48、滑块条 10/40 同一套比例）。

**门与反向验证**：`GlassLevelTest`（四路映射往返、迁移三态、未知存档回落）、`SettingsGlassWiringTest`（四处都写 + 五键落盘 + 界面组只剩一个下拉 + 段数随开关 3↔7 + 外间距 8dp/内容 6dp）、`BottomBarHeightTest.theCapsuleDockMatchesTheDockedBarAsAVisualBand`（64 且 64+16 = 80）。三条一次改坏全部实测红：胶囊改回 80dp、`uniform` 写死 `true`、删掉 `putString(GLASS_LEVEL_KEY …)`。

**连带修掉的陈旧判据**：`HomeShellWiringTest.floatingTierReservesSpaceForTheOverlayBar` 原来钉的是 `FloatingBarReserve = BottomBarHeight + 32.dp`（现已按胶囊算）；`BottomBarGlassModeTest.refractionBandStaysInsideTheCapsule` 原来用 `BottomBarHeight / 4` 判比例；`SliderGlassWiringTest` 原来钉「外观卡必须 5 段」。这三条都是「结构一变就假红」的形态 —— 判据应该钉**关系**（比例、派生来源、段数随开关变化），不要钉当时那个总数。
## 2026-11-12 设置页三种行收成一套语法（图标 + 值作副标题 + ›，菜单单选圈 200dp）

**诉求链路**：用户先要求「所有下拉菜单都统一」，给了参考 App 的截图（行 = 图标 + 标题 + **当前值作副标题** + 右侧 ›）；随后明确（原话）「我要的是当前选中名称显示在功能下面，右边是向右箭头，打开还是时单选圈」「你还要考虑设置的其他界面来设计是否统一，怎么统一」；最后拍板「图标加上，其他按你的建议来」。

**改前为什么读起来不统一**（三处并存，都能编译、都能跑）：①`玻璃质感` 四行是「标题在左、值在右（主色）」，`解码方式` / `展开效果` 是「只显示当前值」、标题靠上一行 `SettingLabel`；②箭头三种：`▾`（玻璃质感，不转）、`▾`（另两处，转 180°）、`›`（跳转行用 `KeyboardArrowRight`、设置首页用更小的 `ArrowForwardIos`）；③开关行完全没有图标。

**落码**：`SettingsRow` 做唯一骨架（图标槽 + 标题/副标题 + 右件），`SettingsLinkRow` / `SettingsPickerRow` / `SettingsSwitchRow` 三个壳；`SettingsPickerRow<T>` 把「行 + 锚点 + 菜单 + 单选圈 + 关闭」收成一份，玻璃质感 5 行、展开效果、解码方式都换过去；设置首页组行的 `ArrowForwardIos` 换同一枚 ›；手势组七行开关的图标随 `SettingsSwitchItem` 逐项带上。菜单最小宽 112 → **200dp**（「单选圈 + 液态玻璃」排不下）。

**踩到的两处坑**：①替换菜单块时把 `SettingsSegment { … }` 的闭合括号一起吃掉了，报出来的却是一串「Unresolved reference 'SettingsLinkRow'」+「Modifier 'private' is not applicable to 'local function'」——**局部函数**这个提示才是大括号错位的信号，别盯着第一个 unresolved 发呆；②行里再给一层 `padding(h16, v10)` 会让缩进变 32dp、段高回到 88dp ——段已经有一套内边距，行的职责只是「排图标/文字/右件」。

**门**：`SettingsRowGrammarTest`（骨架唯一 / 图标形参无默认值 / 尾件唯一且无 `▾` 无 `ArrowForwardIos` / 菜单单选圈 / `MinMenuWidth = 200.dp` / 行内不许再有 padding 常量）、`HomeShellWiringTest.theSettingsPagesShareOneSelectionRowGrammar`（值做副标题、无 ▾、锚点只包箭头）。三条旧判据同步改写：`SettingsGlassWiringTest` 与 `SliderGlassWiringTest` 的旧行名断言改指 `SettingsPickerRow(`、`label = "滑块条"` → `title = "滑块条"`；`HomeShellWiringTest.decoderModeIsADropdownNotASegmentedControl` 重写成行语法门（原判据钉的是 `Icons.Filled.ArrowDropDown`，而它正是这次要干掉的东西）。
## 2026-11-12 「编辑工具栏」点了没反应；顶栏玻璃补成第五处位置

**报障链路**：用户先问「「编辑工具栏」现在用不了了，需要先定位原因并修复」，同时问「Only Player 只有它的顶栏、底栏有模糊效果，能否在本应用复刻」；随后拍板（原话）「1没反应 2开启为毛玻璃，可跟液态玻璃联动 3自行判断 4做」。

**「编辑工具栏」的根因是回归，不是没接线**：`MainActivity.kt` 里 `toolbarEditorOpen` 只有声明与 `onOpenToolbarEditor = { toolbarEditorOpen = true }` 这一处写入，**全仓没有任何读取点**，而 `ToolbarEditorDialog(` 只剩声明、零调用点。`git show 108a400`（2026-10-08「设置改成首页内容区的目的地」）显示那次重构把渲染块一起删掉了，只留下回调——此后每一版都编译得过、设置页也点得到，点了只是界面毫无反应。修法是在 `HomeScreen(...)` 之后补一个 `if (toolbarEditorOpen) { ToolbarEditorDialog(initial = toolbarConfig, onConfirm = …, onDismiss = …) }`。这类「flag 有人写、没人读」的洞编译器管不到，所以补了源码门 `TopBarGlassWiringTest.theToolbarEditorIsActuallyRendered`（`if (toolbarEditorOpen) {` 与 `ToolbarEditorDialog(` 必须在，且不许退回「只置 flag」）。

**顶栏玻璃为什么不是「换个底色」**：首页 tab 内容原本是 `Column { HomeTabTopBar(); Box(weight 1f) { 页面 } }` —— 顶栏是**占位行**，页面从它下面开始。玻璃要采的是「它下面的东西」，占位行下面永远是纯背景色，所以只给顶栏加 `glassSurface` 会得到一条「有色、无模糊」的条。要让玻璃有内容可采，内容必须从顶栏底下穿过去。于是改成叠层：`Box(fillMaxSize) { 内容(挂 topBarGlassRecorder); 顶栏条 }`，顶栏条高度恒为 `TopBarGlassHeight = 64.dp`，页面自己从 `contentPadding.top` 让出这一份。

**让位为什么走 CompositionLocal**：`libraryContentPadding(bottomInset)` 有 9 个调用点、散在 5 个内部 composable 里（`VideoGridOrList`/`LibrarySkeleton`/`FolderContent`/`FolderOverview`/`ContentFrame`）。逐层加 `topInset` 形参要改十几处签名，而漏传一处的表现是「那一页内容藏进页头」——不影响编译。改成 `LocalTopBarInset`（由 `HomeScreen` 在 tab 内容外提供 `TopBarGlassHeight`，页面侧不提供则默认 0），一处提供、全局生效。

**高度恒定是硬约束**：2026-11-03 那条「页头无条件在场」（按形态增删顶栏会让内容区高度变、真机逐帧看到「退出选择那一帧整页下移 64dp、下一帧弹回」）在这里同样成立 —— 所以**默认档也不让位 0dp**，永远让出 `TopBarGlassHeight`：默认档画不透明外壳，内容照样从它下面开始。否则「切换玻璃档 = 内容区高度跳一次」。

**播放页只能 SDR 才做**：播放页的视频表面按内容分流，SDR 走 `TextureView`、非 SDR 走 `SurfaceView`；后者在独立图层、采样层读不到画面（库作者确认 issue #98）。挂上去不会崩，但会得到「半透明但没有模糊」的脏条 —— 所以播放页的采样层用 `metadata?.dynamicRange == SDR` 门控，非 SDR 直接退回 `ToolbarGlassMode.DEFAULT`（不透明外壳）。

**五处一起写**：顶栏作为「玻璃质感」总档的第五处位置，与另外四处同源（`level.toToolbarGlassMode()`），键 `top_bar_glass_mode`；「按位置覆盖」里多说一行「顶栏」，界面组段数 3 ↔ **8**。只写总档不写这一键，读档时这条会回落到总档 —— 用户看到「单独设了顶栏、重启后被打回去」。

**门**：`TopBarGlassWiringTest` 四条（内容挂录制层 / 柱体真画 `glassSurface` / `LocalTopBarInset` 让位且走 `contentPadding.top` / 播放页 SDR 门控 / 五处一起写 / 编辑工具栏真的被渲染），`SettingsGlassWiringTest` 的段数判据随 3↔8 更新。
## 2026-11-12 顶栏玻璃一开就崩：`lens()` 只吃圆角形状

**报障**：用户原话「软件打开就闪退」——装上带顶栏玻璃的那版（`489fe2c3…`，11-12 18:08）后启动即崩。

**定位过程（两次都猜错过，第三次才读到真因）**：
1. 先怀疑顶栏叠层结构：`HomeScreen` 的右括号错位确实曾让顶栏掉进 `Column`（拿 0 高、按钮落到 y=1528），但那是**上一轮**的坑、已修好，且默认档同样能跑。
2. 其次怀疑「玻璃采样层没接上」：写探针 `Robolectric.buildActivity(MainActivity).setup()`，死在 `Environment.isExternalStorageManager` 的 Robolectric 影子实现（`ArrayIndexOutOfBoundsException`），是**测试环境限制**，与真机无关。
3. 真正的证据来自把出图用例的 `topBarGlassMode` 临时改成 `LIQUID` 再跑：
   `java.lang.UnsupportedOperationException: Only RoundedRectangularShape or CornerBasedShape is supported in lens effects`
   at `com.kyant.backdrop.effects.LensKt.lens` ← `GlassSurface.glassSurface` ← `DrawBackdropNode.onAttach`。

**根因**：我给顶栏传了 `shape = RectangleShape`（顶栏是直角条）。库的 `lens()` 在**挂载阶段**就校验形状，直角直接抛异常 —— 而这条路径只在玻璃档跑，用户此前把总档设成液态玻璃，于是「一进首页即崩」。默认档不画玻璃，所以所有离线出图与单测都是绿的。

**修法**：把 `glassSurface(shape: Shape)` 收窄成 `glassSurface(shape: CornerBasedShape)`，两处顶栏改传 `RoundedCornerShape(0.dp)`（视觉上与直角的顶栏一致），滑块的 `GlassSlider` 形参同步收窄。**用类型而不是门**：这条约束编译器能守，门只能事后发现。

**留下的教训**：①「玻璃档的代码路径从来没被任何测试跑过」是这次漏网的直接原因 —— 新增档位必须至少有一条用例用非默认档挂载一次；②Robolectric 编不了本库着色器（`cannot swizzle value of type 'shader'`），所以真机能力只能在真机验，但**挂载期的参数校验**（形状/尺寸）是 JVM 层就能炸的，值得用非默认档挂一次。
## 2026-11-12 底栏隐藏后的空白、设置页叠两层页头、顶栏玻璃「看不见」

**用户报的三条**（原话）：「设置页字页面已经不再显示 docker 栏了，但是滑动做的底部空白区域仍然存在」；「选中态取消/选中 docker 栏会闪一下」；「顶栏的 ui 问题很大」；追问时补了两条：「视频库里顶栏有一大段间距，播放记录和视频之间也有」；「没有模糊」。

**底部空白**：`DockLayer` 只是把底栏那层画没了，**三处预留都没有跟着收** —— Scaffold 底栏槽里的 `Spacer(BottomBarHeight)`、`contentBottomInset`、`pageBottomInset` 都只看「停靠档/悬浮档」。于是隐藏底栏的页面滑到底仍然空 80/96dp。修法是把同一个 `dockBlocked` 传给这三处：占位槽改成 `if (!floatingBar && !dockBlocked)`，两处 inset 在 `dockBlocked` 时收 0。只收一处会让内容在推进/退出时跳一行，所以必须三处同收。

**设置页叠了两层页头**：首页页头是「叠层 + 让位」后，设置覆盖页打开时那条页头仍然画着 —— 它背后是设置页自己的 `TopAppBar`，于是同屏出现两条标题、且页头外壳的 `.clickable` 会吃掉设置标题栏的点击。修法：`val showTabTopBar = !settingsOpen`，整条页头包进 `if`，同时让 `LocalTopBarInset` 提供 `0.dp`（否则设置页内容白让 64dp）。注意 `HomeTab` 枚举里**没有** SETTINGS —— 设置是覆盖页（`settingsOpen`），不是 tab，判「有没有页头」不能用 tab 枚举。

**顶栏「没有模糊」**：静止在顶部时内容被 `contentPadding.top` 推到页头下方，页头背后是纯底色 —— 玻璃没有东西可采样，看起来就是一条「与背景同色的横条」。这也是「顶栏 ui 问题很大」的实质。用户拍板**乙 滚动感知 + B 无分隔线**：静止时页头完全透明，内容滚过 8px 才在 120ms 内淡入，滚动后只有材质差、不加线也不加阴影。滚动信号用 `NestedScrollConnection` 在 `HomeScreen` 一处收（`onPreScroll` 里按 `available.y` 累计 `topBarScrollPx`）—— 四个 tab 的列表状态都住在各页内部，逐页接线要改 6 个函数、5 个文件，且漏一处就是「某一页滚了页头不动」。

**「一大段间距」= 两层都让位**：两条提示条改成「padding 收进 `if`」之后，视频库少了 128dp 空容器；但紧接着暴露出反过来的问题 —— 固定头部**自己**让位后，列表那一层如果还按 `LocalTopBarInset` 让一次，就是「页头下 64dp 空 + 横幅 + 列表再空 64dp」。修法给 `libraryContentPadding` 加显式 `topInset`，有固定头部的页面传 `0.dp`。

**这条改造最隐蔽的坑**：面包屑（`FolderBreadcrumb`）原本靠那两块无条件占位的 64dp 被推到页头下面；占位一收，它被顶到 `y=0`，而页头外壳是 `fillMaxWidth().height(TopBarGlassHeight).clickable(...)` —— 于是「返回文件夹列表」的点击落在页头外壳上，返回根本不触发。表现是 `HomeShellTest.folderOverviewKeepsItsScrollPositionAfterVisitingAFolder` 报「锚点仍在视野里 expected 1 but was 2」，多出来的节点是一整条 `(0,0)-(780,64)px` 的面包屑。**凡是自行让位的固定头部，都必须自己补一次 `LocalTopBarInset`；漏的那条不是「多空一点」，而是「被页头吃掉点击」。**

**顶栏从「第五处位置」改成独立开关**：用户指出底栏模糊在别的 App 里是材质的一部分，而顶栏的玻璃是「内容要不要从标题后穿过」这个**行为**，所以拆成独立开关（`top_bar_glass_enabled` + `top_bar_glass_level`，空串 = 跟随总档），总档回到四处；最终档位只在 `resolveTopBarGlassMode(enabled, level, total)` 里合成，`applyGlassLevel` 不再顺手改顶栏。界面组段数随之改成 `4 + overrideRows + topBarRows`（写死段数会让圆角与段序号错位）。
## 2026-11-13 顶栏边界做成三档；设置页进场先让一帧重组

**症状**：用户装 11-13 16:40 那版后说「这两个问题没有解决吧？」，并追加「tab 切到设置页不平滑，其他页之间没问题」。逐帧量录屏：顶栏带（y=0..64dp）方差已随内容变化（模糊生效），但 y=64 处仍有 30 多级的亮度台阶。

**根因一（边界）**：「不加分隔线」与「看不出有一条边」是两件事。投影已关，剩下的台阶来自玻璃自身的表面色（整条比内容亮一档）+ 64dp 硬切。→ 新增 `TopBarEdgeStyle` 三档：`SOFT` 用 `BlendMode.DstIn` 竖向渐变把底板下沿吃掉、`TINT` 保留旧白纱硬切、`NONE` 表面色归零。

**根因二（设置页不平滑）**：设置页与 tab 的滑入规格本来就是同一套（220ms、`cubic-bezier(.4,0,.2,1)`），差别不在曲线 —— 在于**最重的那一帧组合正好落在滑入的第一帧**：设置页是一整棵非懒加载的大页面，`shown` 翻真的那一帧要把它整棵组合出来，与滑入首帧叠加就掉帧。→ 底栏目的地进场前先 `withFrameNanos { }` 让重组走完一帧（此刻进度为 1、整页在屏外，多等一帧看不见任何东西）。

**教训**：判断「两处动效不一致」先比规格再比代价 —— 规格相同仍然可能不平滑，因为一帧里同时干了组合与绘制。
## 2026-11-14 切设置「更快一点」：不是曲线，是前两帧被吃掉了；底栏/模态顶栏不再交叠

**症状**：用户装 11-14 00:30 那版后说「tab 切设置还是不一致，感觉切到设置速率更快一点」，并要求把底栏换场、选择态顶栏一起修。

**取证**：对录屏按 30fps 抽帧，用「每帧相对终帧的水平位移」量进场曲线。设置进场：`f115=142px → 64 → 26 → 8 → 1 → 0`；随后 tab 切换：`143 → 64 → 26 → 7 → 1 → 0`。**两条曲线的尾部一模一样，说明规格确实已经是同一套**（220ms + `cubic-bezier(.4,0,.2,1)`）；差别在于设置进场的**第一帧就已经在 53% 处**——前半段被吃掉了。

**根因**：设置页是一整棵非懒加载的大页面，`shown` 翻真那一帧要把它整棵组合出来，与滑入首帧叠加 → 前 2 帧丢帧，观感就是「更快、更陡」。上一版加的 `withFrameNanos { }` 只等了一帧，不够。

**修法**：宿主用 `onPlaced` 打 `placedEpoch`，进场动效等「这一代页真的排完」再启动（上限 160ms 兜底）；多了画外的一两帧，看不见。

**另两处**（用户 2026-11-13 的「底栏阴影闪一下」「选中态顶栏直接覆盖」）：底栏与选择栏是两个不同外壳，`Crossfade` 交叠 → 胶囊投影只能随 alpha 从 0 涨；改成直接换（`if (selecting)` 两处）。模态顶栏改成同一内容层里的 `AnimatedContent` 120ms 淡入淡出，仍不跨层、不占位。

**教训**：判断两处动效「不一致」，先量**位移曲线**，别只看时长常数——时长相同也可能因为丢帧而前半段被吃掉。
## 2026-11-15 设置并入内容区目的地；顶栏收成一条外壳

**症状**（用户原话）：「切到设置页面还是感觉前端快一点啊，底部tab不是统一的吗，换个思路去解决这个问题。选中态太顶部还是覆盖状态。」另有一条附带报障：视频库有两个视频没时长、一个没缩略图。

**为什么上一版没修掉**：上一版给 `PredictivePageBackHost` 加了 `kind = Destination`，指望「规格一致就等于观感一致」。实测录屏的位移曲线尾部确实逐帧相同（`142 → 64 → 26 → 8 → 1 → 0` vs `143 → 64 → 26 → 7 → 1 → 0`），差别在**第一帧**：设置页是唯一「转场第一帧才第一次组合」的目的地，整棵树（几十行卡片 + 六张二级页的入口状态）与滑入首帧抢同一帧，前两帧被吃掉，观感就成了「更快、更陡」。规格再对齐也治不了这个 —— 得让它**在隐藏时就组合过一遍**。

**改法**（三条一起）：
1. **拍平宿主链**：原先四层嵌套（folder-scope → all-sessions → favorite-folder → settings），设置的底页是收藏夹那一层 —— 摘掉设置就等于把别人的底页抽空，上一版就是在这里回退的。现在改成 `HomePageLayers(layers, base)` 按列表递归建栈，设置**不在栈里**，它变成内容区的一个目的地（`HomeDestination.SETTINGS`），与三个 tab 共用同一台 `AnimatedContent` 和同一套转场规格。拍平后 `kind = Destination` 那一整套（整屏横移分支、`destinationInterpolator()`、两副形态的判断）再无调用方，按死代码纪律一并删掉。
2. **空闲预热**：`!settingsPrewarmed && !settingsOpen` 时用 0 尺寸 `Box` 组合一次 `settingsContent`，`SideEffect { settingsPrewarmed = true }` 在本次组合提交后撤掉。选 `SideEffect` 而不是 `LaunchedEffect + withFrameNanos`：后者不保证这一帧真的组合过（可能一次都没组就撤），`SideEffect` 在提交后必定执行。**不能常驻隐藏副本** —— `SettingsVisibility.isOpen` 会恒为 true，播放页的位置轮询就从 50ms 永久降到 250ms。
3. **顶栏合成一条外壳**：浏览/选择/搜索三态原先在两层里（页面自带一条 + 外层 `AnimatedContent(label = "modalTopBar")` 覆盖一条），叠着就是用户说的「选中态把顶栏盖住」。现在页头带子里只有一条 `TopAppBar`，三态只换槽里装什么（标题槽/导航槽/动作槽）。

**取舍：设置不接管返回**。上一会话的 todo 里写过「返回键切回上一个 tab」，那是当时自己设想的行为，没有用户明确指示；而 `docs/rules-ui.md` 记着 2026-10-28 的真机报障「设置首页无法直接返回桌面」——那正是根层有一枚 `BackHandler(settingsOpen)` 吃掉了返回。设置既然已经是底栏目的地之一，与三个 tab 一致的语义就是「按返回离开首页、由系统播 back-to-home」。故不加这枚处理器，也不做「再点一次设置项回上个 tab」的 toggle；设置二级页的返回仍由 `SettingsScreen` 内部宿主接管。

**教训**：把「另一个入口」合并成「同一台容器里的一个目的地」，比把两套容器调到「参数一样」更划算 —— 前者顺手消灭了派生的死代码（两副形态、专属插值器、专属进场等待），后者只会让两套实现越调越像、却永远差那么一帧。
## 2026-11-15 顶栏模糊收成单开关；设置进出有动画；顶栏与底栏的切换有了过渡

**症状**（用户同一轮报四条，附一段 7.8s 录屏）
- 「缩略图的左上角的刷新图标按了也没有啥作用，反而我切到了历史页面缩略图就出来了」——视频库走 `loadLibraryThumbnail`（缓存 → `loadThumbnail` → 内嵌封面），历史页走 `loadVideoThumbnail`（多一档 `VideoThumbnailReader` 跨进程抓帧，并把结果写进**两边共用的内存缓存**）。所以「点刷新」重跑的是同一条必败链路，「切历史页」才把第三档补上。
- 「顶部的标题切换过于生硬了……选中态的出现也是一样」——`title` / `actions` 两个槽直接 `when (topBarMode)` 换内容，一帧到位。
- 「tab 切到/切出设置页直接变成了没有动画，而且标题还下移了很多」——两处：
  - `val snapThisSwitch = tabSwitchGate.snapForTab == targetState.tab`，而 `HomeDestination.SETTINGS.tab` 是 `null`、平时 `snapForTab` 也是 `null` → `null == null` 恒成立 → 进出设置永远走 `fadeIn(snap()) togetherWith fadeOut(snap())`（零动画）。顺带暴露第二处：`switchTab` 里先把 `showAllSessions = false` 再判 `if (wasSettings || showAllSessions)`，条件恒假，「从整窗页切回 tab 要 snap」这件事其实早就没生效。
  - `SettingsLayer` 自带 `Scaffold` + M3 `TopAppBar`（默认吃 `TopAppBarDefaults.windowInsets`），而它已经装在首页内容区里、外层 Scaffold 的 `insets` 让过一次 → 状态栏 inset 吃两次，标题比 tab 页低一条状态栏。
- 「顶栏模糊改成一个独立的开关……不再跟随总栏，也不再区分毛玻璃和液态玻璃，边界也是」——旧结构是「顶栏玻璃开关 + 档位（空串 = 跟随总档）+ 边界三档」。

**改法**
- 缩略图：删掉刷新入口，改成自动多级链（缓存 → 内嵌封面 → `loadThumbnail` → 跨进程抓帧），第三档全进程串行（`Semaphore(1)`）+ 失败 TTL 60s（过期自动重试）。用户口径「第一个方法不行就第二个，以此类推」；给用户一个「重跑一条已经跑到底的链路」的按钮没有意义。
- 顶栏：`top_bar_blur` 一个布尔（默认关），开 = `ToolbarGlassMode.FROSTED`（8dp）+ 固定软边，关 = `DEFAULT` + 不透明底；`TopBarEdgeStyle` 整文件删除，旧键 `top_bar_glass_enabled` / `top_bar_glass_level` 只在读档迁移里用（`migrateTopBarBlur`），`top_bar_edge` 不再读。
- 设置进出：`TabSwitchGate.snapForTab: HomeTab?` → `snapForDestination: HomeDestination?`（「进设置」不再和「没有标记」撞成同一个 `null`），并在清标记**之前**取 `wasOverlayOpen`。
- 设置标题：`SettingsLayer` 的 `Scaffold(contentWindowInsets = 0)` + `TopAppBar(windowInsets = 0)`。
- 过渡：标题槽 / 动作槽各包一层 `AnimatedContent`（标题淡 + 1/16 屏宽横移，动作只淡 —— 横移会让按钮在手指没松时挪位置）；悬浮底栏改成「外壳常驻、只换内容」：`GlassCapsuleBar` 只有一份，里面的 `AnimatedContent(targetState = selecting)` 在导航行与 `SelectionDockContent` 之间换，药丸靠 `pillWidthFraction = 0` 隐去。

**踩到的坑**
- 动作槽包 `AnimatedContent` 后忘了套 `Row`：`AnimatedContent` 自己是个 `Box`，几个 `IconButton` 全叠在同一位置，只有最后画的那个能点到 —— 表现是 17 个交互测试红（点搜索没反应、点没回调、⋮ 菜单打不开），其中一条还报 `AppNotIdleException: Compose did not get idle after 63197 attempts`。这个坑没有编译期信号，只有「跑交互测试」能发现。
- 「独立窗口 + `setBackgroundBlurRadius`」这条路实测走不通，已回滚：录屏里顶栏下面就是锐利的列表内容（带内边缘强度 13.4 vs 带下 7.1、带内亮度 160 vs 212），且 `AnimatedContent` 转场时新旧两页各开一个窗口 → 同帧两份标题叠着、错开约 28px。结构性问题不止是没调参：窗口不吃触摸（搜索/多选/⋮ 全丢）、不随页面滑、不进预测返回预览与无障碍树、API 31+ 而 minSdk 29。

**未做**：设置与 tab 之间那段整屏横移仍没有像素门（判据：转场中底页与前景始终相邻、中缝不露窗口白底），只能真机核。
## 2026-11-16 顶栏玻璃通到屏幕顶；四个数交给运行时调

**症状**（用户两轮报）
- 「我给你的图片中 InstallerX-Revived 的顶栏模糊是看不出顶栏上下两条分割线的，我要的就是这种效果」——用户截图上我们的顶栏有一条**上线**（状态栏下沿）和一条**下线**（带子下沿）。
- 上一轮把玻璃压成单开关后仍是「模糊半径 8dp 不够、白纱 0.55 太透、饱和度被 `vibrancy()` 提上去」，用户要求「直接做到 app 里去，我直接在 app 中实时调整参数」。

**为什么会有那两条线**
- 上线是结构性的：带子画在 `Box(Modifier.fillMaxSize().padding(insets))` 之内、外面又被 `AnimatedContent(modifier = Modifier.fillMaxSize().clipToBounds())` 裁住 → 模糊只存在于状态栏以下，状态栏那一带是**不透明底色**，两者相邻就是一条硬边。垂直亮度剖面实测 y≈152–156 处 Δ = −16.8（248 → 231），正好是状态栏下沿。模糊、白纱、渐隐三个参数都只作用在带子内部，调不掉它。
- 下线是参数问题：软边只渐隐最后 25%（16dp 于 64dp），y≈393–395 处 Δ = +20.6（232 → 253）。

**改法**
- 整页画到窗口顶：外层只 `.padding(bottom = insets.calculateBottomPadding())`，带子高 = `statusBarInset + TopBarGlassHeight`，`HomeTopBar` 用 `modifier = Modifier.padding(top = statusBarInset)` 压下来，`LocalTopBarInset` 跟着提供「状态栏 + 64dp」。同一处改动顺带把设置栈从「内容盒」放回整窗（它此前被裁在状态栏以下，是用户说的「子页面返回像应用内返回」的另一半根因）。
- 四个数改为运行时状态 `TopBarGlassTuning`（模糊 / 白纱 / 饱和度 / 底边渐隐，四键各自落盘），长按页头标题开临时面板实时调；定稿后连入口一起删。
- 压饱和不能用 `vibrancy()`（`backdrop 2.0.1` 里它**无参**，只提饱和），走 `colorFilter(ColorMatrix().setToSaturation(s))`。

**踩到的坑**：反向验证时把 `GlassSpec` 的包猜成 `feature.compare`（实际在 `ui.glass`），以及第二次注入 `topBarGlassMode.topBarSpec` 时忘了那个 import 已被删 —— 两次都是「没先读一眼现状就动手编译」，各损失半分钟。

**未做**：通栏后状态栏图标直接压在模糊层上的观感、设置↔tab 整屏横移的像素表现，只能真机核（Robolectric 的窗口 inset 恒为 0，离线图看不出差异）。
## 2026-11-16（三续）转场时长按峰值速度定；玻璃补到九维；底栏换内容改成串行

**症状**（用户三条，原话节选）
- 「毛玻璃参数补到8-9维啊，不然现在的方案和调试效果都没法看。底栏 tab 切换速度还是快了。选择态底栏出现的视频标题会闪一下。」

**判定与改法**
- **tab 还是快 = 我上一轮把曲线选反了**。改动是「300ms + 强调减速 `cubic-bezier(.05,.7,.1,1)`」，看着是加长时长，实际把 70% 位移压进头 1/4 时间：该曲线起点斜率是标准曲线的 14 倍，峰值速度从 220ms/标准的 12.4 屏/秒飙到 **46.6 屏/秒**。改回 **400ms + 标准曲线 `.4,0,.2,1`**（峰值 6.8 屏/秒）。结论：整屏位移的「快慢」只由**峰值速度**决定，比时长更能说明手感；以后调转场先算峰值，别只加毫秒。
- **玻璃四维 → 九维**：库 `backdrop 2.0.1` 能表达的就九个 —— 模糊、白纱（`surfaceAlpha`）、亮度、对比、饱和（三者同一个 `colorControls(brightness, contrast, saturation)`，反编译确认形参顺序，`0/1/1` 是恒等）、折射带宽、折射强度（`lens(band, amount)`）、内高光（`drawBackdrop` 的 `highlight` 具名参数）、内暗边（同上的 `innerShadow`）。噪点与色散库没有，明确不做。面板分「模糊与厚度 / 颜色 / 边缘」三组，每维一键落盘。
- **选择态底栏标题闪一下 = 进出同时跑**。`AnimatedContent(selecting)` 的进与出都是 180ms、同时开始：四个 tab 标签与视频 chip 挤在同一个 64dp 里同时在场、还各自反向移 4dp，画面就是叠字抖一下。改法：**串行两段**，旧内容 80ms 退完、新内容再 80ms 进（`rememberBarContentSwap()`，`BarContentSwapMs = 80`，四份规格都带 `delayMillis`）。

**踩到的坑**
- 反向验证第一版门写弱了：只断言 `tween(BarContentSwapMs, delayMillis = BarContentSwapMs)` 存在一次，而它有淡入与位移入两份 —— 把淡入那份的 `delayMillis` 删掉，门照样绿。改成计数 `== 2` 之后才红。教训：门要对着「最少的独立改动」验，删一处再跑；只断言「出现过」就能被同一模式的第二处掩盖。

**未做**：噪点与色散（库无 effect，要自写 shader）；设置↔tab 整屏横移、状态栏图标压在玻璃上的观感仍只能真机核。
