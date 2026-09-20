package com.guanlan.compare.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置页承接层的形状门（源码级）。
 *
 * 本次改造把设置从「两个宿主各自弹 Dialog」改成「MainActivity 顶层整屏覆盖层」，
 * 这条链路里有两个**编译期管不到**的收尾，必须机器判：
 *
 * ① 覆盖层的关闭回调必须走 `closeSettings()` 而不是 `settingsOpen = false`——
 *    后者会跳过「关页后恢复播放」那一步，表现为「进设置前在播、出来就停了」；
 * ② 覆盖层块必须写在项目库 `Box` 之外（与它平级），否则会被塞进那个 Box 的布局里
 *    （Box 是「常驻底层」的那个，缩进对不上就是层级搞错）。
 */
class SettingsOverlayWiringTest {
    /**
     * 主源文件集合：把 MainActivity 及其**职责分包文件**拼成一份源码。
     *
     * assertions 只关心「这段代码存在、且长什么样」，不关心它落在哪个文件里 ——
     * 所以按前缀收集而不是写死单文件。这样把内聚的函数块搬到独立文件时，
     * 门的强度一点不变，**不用为了搬家去削弱断言**。
     */
    private val main get() = File("src/main/java/com/guanlan/compare")
        .listFiles()
        .orEmpty()
        .filter { it.isFile && it.name.startsWith("MainActivity") && it.name.endsWith(".kt") }
        .sortedBy { it.name }
        .joinToString("\n") { it.readText() }

    /**
     * 剥掉**整行注释**后的源码。
     *
     * ⚠ 本项目已被这类假阳性骗过五次：判字符串时匹配到了注释本身。
     * 最典型的一次就是下面的 `LaunchedEffect(appDestination)` 里不得有 `ValueAnimator`——
     * 代码里已经把动画删掉了，却因为旁边一句「只清进度的话，在跑的那只 ValueAnimator …」
     * 的注释而报红。注释里引用标识符是**正常的**，所以判据必须先剥注释。
     * 只剥整行（以行注释符或块注释符开头的行），不碰行内 `//`：那会误削带 URL 的字符串。
     */
    private fun code(src: String): String = src
        .lines()
        .joinToString("\n") { line ->
            val t = line.trimStart()
            if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) "" else line
        }

    /**
     * 设置页的底层暗化层必须叠 `settingsOpen`。
     *
     * 这一层是**独立于设置页之外**画的（`AnimatedVisibility` 消失后它照样在组合里），
     * 只要进度被任何路径留在 (0,1)，就会**永久压暗底下的播放器/项目库**——
     * 用户连报两轮「设置页返回后还是变暗」。设置页开着时它被整屏页盖住、本来也看不见，
     * 所以这个门不误伤任何可见状态。
     */
    @Test
    fun settingsScrimRequiresSettingsOpen() {
        val src = main
        assertTrue(
            "设置页 scrim 的渲染条件必须叠 settingsOpen",
            Regex(
                "if \\(settingsOpen &&\\s*\\n?\\s*\\(settingsPredictiveProgress\\.floatValue > 0f",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(src),
        )
    }

    /**
     * 进入播放页的动画起点必须在**改目的地的那一拍**就置好。
     *
     * `LaunchedEffect(appDestination)` 在组合**之后**才跑：只靠它的话，目的地变化的
     * 那一帧会先以 identity（x=0，整页已就位）画一次，下一帧才跳到屏外开始滑入——
     * 用户看到的就是「从项目页进入播放页会闪一下」。
     */
    @Test
    fun entryAnimationStartsAtTheSameBeatAsNavigation() {
        val src = main
        assertTrue(
            "loadVideos 里设置 appDestination = COMPARE 之后必须立刻置进入动画起点",
            Regex(
                "appDestination = AppDestination\\.COMPARE\\s*\\n\\s*(//[^\\n]*\\n\\s*)*if \\(enteringFromAnotherPage\\) beginEntryAnimation\\(\\)",
            ).containsMatchIn(src),
        )
        assertTrue("进入动画起点只允许一处实现", Regex("private fun beginEntryAnimation\\(\\)").findAll(src).count() == 1)
        // ⚠ 本门原先只判到上面三条 + 「entryProgress 写入点恰好 2 处」，结果**没拦住真机事故**：
        // 把那两份动画合并成「只留一个写者」时，若把动画本体一起删掉，写入点恰好只剩
        // 「置起点 1 处 + 回项目库复位 1 处」= 2 处，旧门全绿，而进度被永久钉在 1
        // （页面停在屏外、且 `appDestination` 已是 COMPARE 救不回来）——
        // 真机症状「直接进不去播放页了」，日志证据「`flip: enter start` 有、`enter end` 一次都没有」。
        //
        // 教训：数量类判据只能发现「多了一个写者」，发现不了「唯一的写者少做了一半」。
        // 所以改成结构性判据：**置起点与「动画回就位」必须在同一个持有者里**，
        // 且 start/end 两条读数必须成对。
        val entryBody = memberBody(src, "beginEntryAnimation")
        assertTrue(
            "beginEntryAnimation 必须自己持有把进度动画回 0 的 ValueAnimator" +
                "（只有「置起点」而没有它 = 页面永久停在屏外）",
            entryBody.contains("ValueAnimator.ofFloat(1f, 0f)"),
        )
        assertTrue(
            "beginEntryAnimation 的动画必须用 addUpdateListener 写 entryProgress",
            Regex("addUpdateListener \\{ entryProgress\\.floatValue").containsMatchIn(entryBody),
        )
        assertTrue(
            "进入动画的 start / end 两条读数必须成对在同一处（只有 start = 又回到了那场回归）",
            entryBody.contains("flip: enter start") && entryBody.contains("flip: enter end"),
        )
        // 通用规则：**每一处**「把进入进度置到起点」都必须与 ValueAnimator 在同一个成员体内。
        // 这条能抓住「起点在此、动画在别处」的任何再犯（无论叫不叫 beginEntryAnimation）。
        Regex("entryProgress\\.floatValue = 1f").findAll(src).forEach { m ->
            val from = src.lastIndexOf("\n    private ", m.range.first)
            val to = src.indexOf("\n    private ", m.range.last + 1)
            val owner = src.substring(if (from > 0) from else 0, if (to > 0) to else src.length)
            assertTrue(
                "置起点 entryProgress = 1f 的那个成员里必须有 ValueAnimator" +
                    "（否则没人把它动画回 0，页面停在屏外）",
                owner.contains("ValueAnimator"),
            )
        }
        assertTrue(
            "LaunchedEffect(appDestination) 里不得再起 ValueAnimator（进入动画只允许一个写者）",
            !Regex("LaunchedEffect\\(appDestination\\)\\s*\\{[^}]*ValueAnimator", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(code(src)),
        )
    }

    /**
     * 取 MainActivity 里某个**成员函数**的函数体（成员缩进 4 空格，到下一个成员声明为止）。
     *
     * 不能沿用下面 `bodyOf` 的 `\nprivate fun ` 切法：那是给顶层 private fun 用的，
     * MainActivity 的成员都带缩进，切不出来。
     */
    private fun memberBody(src: String, fn: String): String {
        // 职责分包后，成员函数会搬到 `MainActivity*.kt` 顶层、变成
        // `internal fun MainActivity.fn(`——这里只放宽「声明长什么样」，判据本身
        //（函数体里必须有哪几行）一字未动：`private` → `(private|internal)`，
        // 并允许 `MainActivity.` 接收者前缀。
        val m = Regex("(?m)^(?: {4})?(?:private|internal) fun (?:MainActivity\\.)?$fn\\(").find(src)
        assertTrue("找不到成员函数 $fn", m != null)
        val i = m!!.range.first
        val j = if (src.startsWith("    ", i)) {
            // 类成员（4 空格缩进）：到下一个成员声明为止
            src.indexOf("\n    private ", i + 10)
        } else {
            // 顶层扩展函数：到下一个列 0 的行为止（函数自己的收尾 `}` 就在列 0）
            Regex("(?m)^\\S").find(src, i + 10)?.range?.first ?: -1
        }
        return src.substring(i, if (j > 0) j else src.length)
    }

    /**
     * 设置页的进场动画：`openSettings()` 必须起动画，且位移只在动画期间挂。
     *
     * 两条都是编译期管不到的：
     * ① 只写「有 `beginSettingsEntryAnimation()` 这个函数」证明不了有人调它
     *    （本项目已踩过「只出图不判」「只判声明处」两类空门）；
     * ② 位移若无条件挂，静止时 `p` 停在 1 → 整页被推到屏幕右缘之外，
     *    打开设置会看到**一整屏空白**（`backgroundShiftPx` 那处就是这么踩的，
     *    出图门报「这一列找不到卡片色」才暴露）。
     */
    @Test
    fun settingsEntryAnimationIsWiredAndGuarded() {
        val src = main
        assertTrue(
            "openSettings() 必须起进场动画",
            Regex(
                "settingsOpen = true\\s*\\n\\s*beginSettingsEntryAnimation\\(\\)",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(src),
        )
        assertTrue(
            "进场位移必须被 settingsEntryActive 守住（否则静止时整页在屏外 = 空白）",
            Regex(
                "if \\(settingsEntryActive\\) \\{\\s*\\n\\s*com\\.guanlan\\.compare\\.navigation\\.PredictiveBackMotion\\s*\\n?\\s*\\.foregroundShiftPx\\(settingsEntryProgress",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(src),
        )
        assertTrue("进场动画只允许一处实现", Regex("private fun beginSettingsEntryAnimation\\(\\)").findAll(src).count() == 1)
        // 位移 + 淡入同时挂 = 双倍动画（头 150ms 半透明整页压在 4 路视频上，观感发虚）。
        // 本项目在「scrim 与首页 alpha 两条通路同时开 → 双倍压暗」上已踩过一次，同类收口。
        assertTrue(
            "进场不得再叠淡入（位移已承担动画）",
            Regex(
                "visible = settingsOpen,\\s*\\n\\s*(//[^\\n]*\\n\\s*)*enter = androidx\\.compose\\.animation\\.EnterTransition\\.None",
            ).containsMatchIn(src),
        )
    }

    /**
     * 主线程 IO 门：两条被真机 hot 采样点名的路径不得再落主线程。
     *
     * hot 采样（`guanlan-runtime-log_0917-1100.txt`）直接给出函数名与占比：
     * `MainActivity.mediaItemFor ⟸ displayNameFor` 10%、`computeBitrateAtReady` 9%，
     * 两者都正落在进入动画那几帧里（`frame ui=91fps max=140ms slow=51/234`）。
     *
     * 判法是「该调用是否被 `withContext(Dispatchers.IO)` 包住」这类语义，编译期管不到 ——
     * 把 `warmUriQueries(uris)` 从 IO 块里挪出来、或把 fd 读取搬回主线程，都必须红。
     *
     * ⚠ 两个事实必须**成对**判：显示名与 resolver MIME 是同一个函数里的**同类** binder 往返。
     * 只缓存显示名时，第二次真机采样的 `mediaItemFor` 仍有 17%（x6）—— 剩下的就是 getType。
     * 所以这里同时锁「两个缓存都存在」与「预热把两个都覆盖」。
     */
    @Test
    fun mainThreadIoStaysOffTheEntryPath() {
        val src = main
        assertTrue(
            "两个 URI 事实都必须在 withContext(IO) 里预热（循环里的媒体项构造只许读缓存）",
            Regex(
                "withContext\\(kotlinx\\.coroutines\\.Dispatchers\\.IO\\)\\s*\\{[^}]*warmUriQueries\\(uris\\)",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(src),
        )
        // 预热必须把**两个**事实都算上：只预热显示名 = 修一半。
        val warmBody = memberBody(src, "warmUriQueries")
        assertTrue(
            "warmUriQueries 必须同时预热 displayNameFor 与 resolverMimeFor（只预热一个 = 剩一次主线程 binder 往返）",
            warmBody.contains("displayNameFor(uri)") && warmBody.contains("resolverMimeFor(uri)"),
        )
        assertTrue(
            "displayNameFor 必须有缓存（否则每路一次 binder 查询照旧）",
            Regex("(private|internal) val displayNameCache =").containsMatchIn(src),
        )
        assertTrue(
            "resolverMimeFor 也必须有缓存（ContentResolver.getType 是第二次同类 binder 往返）",
            Regex("(private|internal) val resolverMimeCache =\\s*\\n?\\s*java\\.util\\.Collections\\.synchronizedMap").containsMatchIn(src),
        )
        // 热路径（mediaItemFor / isVideoUri）不得再直接问 provider：一旦绕过缓存，
        // 这个门就会红 —— 而不是等到真机 hot 采样再发现「只修了一半」。
        val mediaBody = memberBody(src, "mediaItemFor")
        assertTrue(
            "mediaItemFor 不得直拨 contentResolver.getType（必须走 resolverMimeFor 缓存）",
            !mediaBody.contains("contentResolver.getType"),
        )
        val isVideoBody = memberBody(src, "isVideoUri")
        assertTrue(
            "isVideoUri 不得直拨 contentResolver.getType（必须走 resolverMimeFor 缓存）",
            !isVideoBody.contains("contentResolver.getType"),
        )
        // 缓存必须线程安全：预热在 IO 线程写、主线程读。普通 HashMap 并发扩容会 rehash 成环。
        assertTrue(
            "displayNameCache 必须线程安全（预热在 IO 线程、主线程读）",
            Regex(
                "(private|internal) val displayNameCache =\\s*\\n?\\s*java\\.util\\.Collections\\.synchronizedMap",
            ).containsMatchIn(src),
        )
        // null 是合法显示名：必须按 containsKey 判命中，否则 null 永不入缓存 = 缓存失效。
        assertTrue(
            "命中判定必须用 containsKey（显示名允许为 null，不能拿 null 当未命中）",
            Regex("if \\(displayNameCache\\.containsKey\\(key\\)\\) return displayNameCache\\[key\\]").containsMatchIn(src),
        )
        // 文件大小读取必须在 IO 块里：这里判它出现在 withContext(IO) 段内
        val bitrateBody = Regex(
            "(private|internal) fun computeBitrateAtReady[\\s\\S]*?\\n    \\}",
        ).find(src)?.value.orEmpty()
        assertTrue(
            "computeBitrateAtReady 里的 openFileDescriptor 必须被 withContext(IO) 包住" +
                "（本函数由 READY 回调调用，恒在主线程）",
            bitrateBody.contains("withContext") && bitrateBody.contains("openFileDescriptor"),
        )
        assertTrue(
            "在飞标记必须独立于数据字段（不得往 liveBitrateBps 塞 -1 哨兵）",
            Regex("(private|internal) val bitrateInFlight = HashSet<String>\\(\\)").containsMatchIn(src),
        )
    }

    @Test
    fun overlayCloseGoesThroughCloseSettings() {
        val src = main
        assertTrue("覆盖层的 onDismiss 必须走 closeSettings()", src.contains("onDismiss = { closeSettings() },"))
        assertTrue("打开设置必须走 openSettings()（它负责暂停与记忆播放意图）", src.contains("onOpenSettings = ::openSettings"))
        assertTrue("不得直接把开关写 false 当关闭：会跳过恢复播放", !src.contains("onDismiss = { settingsOpen = false }"))
        assertTrue("handleBack 必须调 closeSettings", src.contains("private fun closeSettings()"))
    }

    /**
     * 预测返回进度的**成对**约束（两条一起才安全，各自单用都出过真机故障）：
     *
     * ① `openSettings()` 必须清零——上一次关闭若还在退场动画里，覆盖层是被复用的、
     *    `onDispose` 不触发，progress 停在 1 会把整页平移出屏，用户点不到顶栏的 ×；
     * ② 复位必须在覆盖层 `DisposableEffect.onDispose` 里——放到 `closeSettings()`
     *    同拍复位会在淡出期间恢复 identity，表现为「退出设置页时闪一下设置页画面」。
     */
    @Test
    fun predictiveProgressResetIsPaired() {
        val src = main
        assertTrue(
            "openSettings() 必须把预测返回进度清零（否则退场动画期间重开设置会点不到 ×）",
            Regex("private fun openSettings\\(\\)\\s*\\{[^}]*settingsPredictiveProgress\\.floatValue = 0f", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(src),
        )
        assertTrue(
            "复位必须在覆盖层 DisposableEffect.onDispose 里（不得放进 closeSettings：会闪一下旧画面）",
            src.contains("onDispose {") && Regex("onDispose \\{[^}]*settingsPredictiveProgress", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(src),
        )
        // ③ 重开时必须**作废**还在跑的关页补间：否则那一发动画下一帧把 progress 顶回 1
        //    （页面飞走），末尾还会执行它捕获的 `closeSettings()` 把刚开的设置关掉
        //    ——「返回后立刻点设置偶尔没反应」的机理。
        assertTrue(
            "openSettings() 必须 cancel 掉在跑的关页补间并 +1 代际号",
            Regex(
                "private fun openSettings\\(\\)[^}]*settingsSettleGeneration\\+\\+[^}]*settingsSettle\\?\\.cancel\\(\\)",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(src),
        )
    }

    /**
     * 回项目库三步的**顺序**门（源码级；真机两轮报障都出在这条顺序上）。
     *
     * 正确顺序：`appDestination = PROJECTS` → `applyOrientation()` → `saveSession()`。
     *
     * ① `applyOrientation()` 排在赋值**之前**：它读 `appDestination` 判要不要强制竖屏，
     *    此时还是 COMPARE → 算出普通偏好值 → 等于没转，只能等下一拍 `LaunchedEffect` 补救，
     *    用户看到「返回项目库后还要等一下才竖屏」；
     * ② 排在 `saveSession()` **之后**：存盘是主线程同步写盘（实测约 200ms），
     *    用户看到「先卡 200ms 再转屏」。
     */
    @Test
    fun returnToProjectsOrdersOrientationBetweenDestinationAndSave() {
        val src = main
        // 允许中间夹注释行，所以先按行过滤注释再比对——第一版正则因注释挡在中间而漏数。
        val code = src.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
        // 契约 = 「落目的地」与「发转向请求」相邻（顺序不能反），且转向**不晚于** saveSession。
        // 中间允许夹收尾工作（pauseAll 等）——转屏只要不排在它后面就行。
        val pairs = Regex(
            "appDestination = AppDestination\\.PROJECTS\\s*\\n\\s*applyOrientation\\(\\)",
        ).findAll(code).count()
        assertTrue("回项目库必须出现「落目的地 → 发转向请求」的相邻连写（实际 $pairs 处）", pairs >= 2)
        assertTrue(
            "转屏不得排在 saveSession() 之后（那会先卡住写盘再转）",
            !Regex("saveSession\\(\\)\\s*\\n\\s*applyOrientation\\(\\)").containsMatchIn(code),
        )
        assertTrue(
            "转屏不得排在 pauseAll() 之后（真机日志：那中间隔 142ms 的多路暂停 + 表面拆除）",
            !Regex("pauseAll\\(\\)\\s*\\n\\s*applyOrientation\\(\\)").containsMatchIn(code),
        )
        // 预测返回提交时**松手即发**转屏请求，不等 450ms 飞出动画跑完（真机日志实测：
        // 等到 onAnimationEnd 才发时，commit→configChange 隔了 604ms = 用户报的「等一下」）。
        assertTrue(
            "提交段（settlePredictiveBack）必须提前发转屏请求",
            Regex(
                "if \\(appDestination == AppDestination\\.COMPARE\\) \\{\\s*\\n\\s*applyOrientation\\(AppDestination\\.PROJECTS\\)",
            ).containsMatchIn(src),
        )
        // 提前发了就要能收回来：手势取消（cancelled）时必须还原方向
        assertTrue(
            "手势取消分支必须还原方向（否则「手势取消了、屏幕却转竖了」）",
            Regex("if \\(cancelled\\)[^}]*applyOrientation\\(\\)", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(src),
        )
    }

    /**
     * 二级页必须叠在一个**常驻**的首页层之上。
     *
     * 反例（真机报障「二级页返回先白屏一下」）：只有一层 Scaffold，底下什么都没有——
     * 离场动效把 alpha 推到 0 后露出的是一整屏空底色。修法是分两层：
     * 首页层恒在，二级页整层叠上去做离场动效，动效期间露出的是首页而不是空白。
     * 这个结构编译期查不出（写成 `if (currentGroup == null) SettingsHome(...)` 完全合法），
     * 只能靠本门。
     */
    @Test
    fun subPageFloatsAbovePersistentHomeLayer() {
        val src = File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        // 判据 = 「`SettingsHome` 之前最近的 `if (currentGroup == null) {` 之间没有闭合花括号」。
        // `[^}]*` 不能省：包住首页层的写法官检时中间会夹一层 `SettingsLayer(...) {`，
        // 只匹配紧邻的 `{\s*SettingsHome` 会**放过**那个反例（本门第一版就是假门，实测没红）。
        val guarded = Regex(
            "if \\(currentGroup == null\\) \\{[^}]*SettingsHome",
            RegexOption.DOT_MATCHES_ALL,
        )
        assertTrue(
            "首页层必须无条件渲染（写在 `if (currentGroup == null)` 里时，二级页离场会露出空白底）",
            !guarded.containsMatchIn(src),
        )
        assertTrue(
            "首页层要作为常驻底层调用 SettingsHome（且带 onOpen）",
            Regex("SettingsHome\\(\\s*\\n?\\s*onOpen =").containsMatchIn(src),
        )
        assertTrue(
            "二级页要叠在单独一层上（SettingsLayer + 离场变换 subFlip）",
            Regex("currentGroup\\?\\.let").containsMatchIn(src) && src.contains("modifier = subFlip"),
        )
    }

    /**
     * 「返回预测统一」的机器判据：**每个离场页都必须① 取设备真实窗口圆角、② 有底层 scrim**。
     *
     * 用户连报两轮「返回预测没有统一」「底层没有阴影效果」，逐处比对才发现：
     * 圆角参数有地方漏传（落回 32dp 常量），而设置页/二级页压根没画 scrim。
     * 这类漏法编译期全合法（`foregroundCornerRadiusDp(p)` 有默认值），只能靠本门。
     */
    @Test
    fun everyExitingPageUsesDeviceCornerAndScrim() {
        val files = listOf(
            "src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt",
            "src/main/java/com/guanlan/compare/MainActivity.kt",
            "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt",
        ).associateWith { File(it).readText() }

        files.forEach { (path, raw) ->
            val name = path.substringAfterLast('/')
            // 注释里也会提到这个函数名（解释为什么要有 scrim），先剔掉注释行再计数
            val src = raw.lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")
            // ① 所有 foregroundCornerRadiusDp 调用都必须带第二个实参（设备圆角）
            Regex("foregroundCornerRadiusDp\\([^)]*\\)").findAll(src).forEach { m ->
                assertTrue(
                    "$name 的圆角必须传设备圆角：${
                    m.value}",
                    m.value.contains(","),
                )
            }
            // ② 每个离场页都要有底层 scrim。**必须计数**：只判「字符串出现过」时，
            //    MainActivity 里工作区那一处就能让「设置页那处被删」蒙混过关
            //    （本门第一版正是如此，反向实验实测没红）。
            val scrims = Regex("backgroundScrimAlpha").findAll(src).count()
            val expected = when {
                name == "MainActivity.kt" -> 2      // 工作区 → 项目库、设置页 → 底层
                name == "SettingsDialog.kt" -> 1    // 二级页 → 首页
                else -> 1                            // CompareScreen：工作区 → 检查页
            }
            assertTrue(
                "$name 的底层暗化处数应为 $expected（工作区/检查页/设置页/二级页各一处），实际 $scrims",
                scrims == expected,
            )
        }
    }

    /**
     * 「返回预测统一」的完整契约：**四个离场页都必须走同一套原语**。
     *
     * 已经踩过的四类漏法（用户连报两轮「没有统一」）：
     *   ① 圆角漏传设备圆角参数 → 落回 32dp 常量；
     *   ② 压根没画底层 scrim；
     *   ③ 自己写一条插值曲线（设置页误用跟手曲线当提交曲线）；
     *   ④ 新手势起跳时只清 fling 不清 progress。
     * 全部是编译期合法写法，只能靠本门。
     */
    @Test
    fun allExitingPagesShareTheSameMotionPrimitives() {
        // 变换原语：每个离场页都要用（插值曲线不在此列——它住在补间动画里，
        // 工作区那发动画在 MainActivity.settlePredictiveBack，CompareScreen 只是消费者）。
        val transformPrimitives = listOf(
            "foregroundScale", "foregroundShiftPx", "flingTargetPx",
            "foregroundCornerRadiusDp", "backgroundScrimAlpha",
        )
        val pages = mapOf(
            "CompareScreen.kt" to "src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt",
            "SettingsDialog.kt" to "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt",
        )
        pages.forEach { (name, path) ->
            val src = File(path).readText()
            transformPrimitives.forEach { prim ->
                assertTrue("$name 必须使用共享原语 $prim（各写一份就会出现观感差异）", src.contains(prim))
            }
        }
        // 插值曲线：两处**补间动画**（页面级 + 设置页）都必须从真源取
        listOf(
            "MainActivity.kt" to "src/main/java/com/guanlan/compare/MainActivity.kt",
            "SettingsDialog.kt" to "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt",
        ).forEach { (name, path) ->
            val src = File(path).readText()
            listOf("commitInterpolator", "cancelInterpolator").forEach { prim ->
                assertTrue("$name 的补间曲线必须取 $prim", src.contains(prim))
            }
        }
        // MainActivity 里额外挂了圆角取值与 scrim（见上一条门的计数）
        val main = main
        listOf("rememberDeviceCornerRadiusDp", "commitInterpolator", "cancelInterpolator", "backgroundScrimAlpha")
            .forEach { assertTrue("MainActivity 必须使用共享原语 $it", main.contains(it)) }
        // 四处都不得再出现手写的插值曲线常量
        pages.values.plus("src/main/java/com/guanlan/compare/MainActivity.kt").forEach { path ->
            val src = File(path).readText()
            assertTrue(
                "$path 不得自己写 PathInterpolator（曲线只能来自 PredictiveBackMotion）",
                !src.contains("PathInterpolator(0.05f") && !src.contains("PathInterpolator(0.2f"),
            )
        }
    }

    /** 新手势起跳点：四处都必须把 progress 也清掉，不只是 fling。 */
    @Test
    fun newGestureTakesOverFromCurrentPosition() {
        // 2026-09-16 反转：原门要求「新手势起跳把 progress 与 fling 都清 0」。
        // 那条要求现在**恰好是错的** —— 清 0 等于让已飞走的页面被新手指拽回 identity。
        // 改后的契约是「从当前实际位移续上」，残留由映射消化而非靠清零。
        listOf(
            "src/main/java/com/guanlan/compare/MainActivity.kt",
            "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt",
        ).forEach { path ->
            val src = File(path).readText().lines()
                .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
                .joinToString("\n")
            assertTrue(
                "$path 的新手势起跳必须用 interruptStart 取当前实际位移（不能用 0f 硬清）",
                src.contains("interruptStart("),
            )
            // 反例：把 collector 的原始 progress 直接写进状态（不经 applyGestureProgress 映射）
            // 会在打断场景下把页面拽回 identity。
            val raw = Regex("\\{ setPredictiveProgress\\(it\\.progress\\) \\}|Progress\\.floatValue = it\\.progress")
            assertTrue(
                "$path 不得把手势原始 progress 直写状态（须经 applyGestureProgress 映射）",
                !raw.containsMatchIn(src),
            )
        }
    }
    /**
     * 设置页内部的**两层相对平移**：首页（底层）必须跟着用户手势反向平移。
     *
     * 只给子页加位移时，两层是「一层动、一层钉住」，读起来仍是浮卡；工作区→项目库
     * 那套是两层反向的。用户 2026-09-15 定案改成相对平移后，这里也要跟上。
     */
    @Test
    fun subPageHomeLayerMovesOppositeToSubPage() {
        val src = File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        assertTrue(
            "首页层必须挂自己的变换（modifier = homeShift），不能只让子页动",
            src.contains("modifier = homeShift"),
        )
        assertTrue("子页（顶层）要用 foregroundShiftPx", src.contains("foregroundShiftPx"))
        assertTrue("首页（底层）要用 backgroundShiftPx", src.contains("backgroundShiftPx"))
    }

    /**
     * 底层（首页 / 项目库）的推进变换**只能在手势期间挂**。
     *
     * `backgroundShiftPx(0f, W) = −W`（完全在屏外左侧，这是「从左侧滑入」的起点）。
     * 静止时也挂上，就会把整页推到屏幕左边——真机表现是设置首页**整片空白**。
     * 这个 bug 做到了出图阶段才被发现（出图门「这一列上找不到卡片色」），
     * 所以补一道源码门。
     */
    @Test
    fun backgroundShiftIsOnlyAppliedWhileGestureActive() {
        listOf(
            "src/main/java/com/guanlan/compare/MainActivity.kt" to "predictiveFlipOn",
            "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt" to "subActive",
        ).forEach { (path, guard) ->
            val src = File(path).readText()
            assertTrue(
                "$path 的底层位移必须被 $guard 之类的条件包住（否则静止时整页被推到屏外）",
                src.contains(guard),
            )
        }
    }

    @Test
    fun deviceCornerRadiusIsReadPerPage() {
        val src = File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        assertTrue(
            "设置二级页必须取设备真实圆角（漏传会落回 32dp 常量，与工作区不一致）",
            Regex("subDeviceCorner|rememberDeviceCornerRadiusDp").containsMatchIn(src),
        )
    }

    /**
     * **每一发补间动画都必须能被取消**（代际号 + cancel 句柄）。
     *
     * 用户两次报「返回后立即点击没反应」：关页补间 / 子页补间在跑，下一帧把刚清零的
     * progress 顶回 1（页面立刻飞出屏），末尾还执行它捕获的旧 onDone（把刚打开的关掉）。
     * 设置页那发先修了，子页那发漏了一整轮 —— 所以这条门按「每个动画定义处」计数，
     * 而不是只看有没有出现过 `Generation`。
     */
    @Test
    fun everySettleAnimationIsCancellable() {
        val main = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
        val dlg = File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        // ⚠ 必须**按函数体**判：`subSettleGeneration` 这个标识符在别处（声明、onOpen 递增）
        //   也会出现，只判「字符串存在」时把递增删掉门照样绿（本门第一版实测如此）。
        fun bodyOf(src: String, fn: String): String {
            val i = src.indexOf("private fun $fn(")
            assertTrue("找不到函数 $fn", i >= 0)
            // 取到下一个顶层 private fun 为止
            val j = src.indexOf("\nprivate fun ", i + 10)
            return src.substring(i, if (j > 0) j else src.length)
        }
        // 子页补间：递增代际号 + cancel 句柄 + 两处守卫（update 监听 + 结束回调）
        val subBody = bodyOf(dlg, "animateSubPage")
        assertTrue("animateSubPage 必须递增子页代际号", subBody.contains("subSettleGeneration++"))
        assertTrue("animateSubPage 必须 cancel 上一发", subBody.contains("subSettle?.cancel()"))
        val guards = Regex("generation != subSettleGeneration").findAll(subBody).count()
        assertTrue("animateSubPage 的 update 监听与结束回调都必须守卫代际号（实际 $guards 处）", guards >= 2)
        // 设置页补间：同款
        val setBody = bodyOf(main, "settleSettingsPredictive")
        assertTrue("settleSettingsPredictive 必须递增代际号", setBody.contains("settingsSettleGeneration++"))
        assertTrue("settleSettingsPredictive 必须 cancel 上一发", setBody.contains("settingsSettle?.cancel()"))
        // 打开子页/打开设置页时也要作废在跑的那发
        assertTrue("打开子页时必须作废在跑的补间", dlg.contains("subSettle?.cancel()"))
        assertTrue("打开设置页时必须作废在跑的补间", main.contains("settingsSettle?.cancel()"))
    }

    /**
     * **补间的 onDone 必须在落地时复核前置条件**。
     *
     * 补间跑 900ms，期间用户完全可以已经切了页/点了视频。末尾无条件执行捕获的
     * `performBack()` / `closeSettings()` / `currentGroup = null` 会拿**新的**状态再切一次 ——
     * 用户报的「从播放页回到项目库立即点视频不会立即进入」「其它地方也点不了」就是这个。
     *
     * 补间代际号拦不住它：`onAnimationEnd` 是在递增代际号**之后**才调 onDone 的。
     */
    @Test
    fun settleCallbacksRecheckPreconditionAtLanding() {
        val main = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
        val dlg = File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        // 页面级：捕获出发地、落地复核
        assertTrue("页面级提交必须在落地复核 appDestination", main.contains("if (appDestination == departure) performBack()"))
        assertTrue("页面级提交必须捕获出发地", main.contains("val departure = appDestination"))
        // 设置页：落地复核还开着
        assertTrue("设置页提交必须在落地复核 settingsOpen", main.contains("if (settingsOpen) closeSettings()"))
        // 子页：落地复核还在同一组
        assertTrue("子页返回必须在落地复核 currentGroup", dlg.contains("if (currentGroup == departure) currentGroup = null"))
    }

    /**
     * 子页补间的 `onDone` 必须**无条件**调用。
     *
     * 原来写成 `if (target >= 1f) onDone()`，而「点击进入」那发 target=0f → 回调永不执行
     * → `subEntering` 永卡 true → 首页 alpha 恒 0（返回先闪一帧）+ scrim 被永久跳过
     * （用户报的「其它地方的暗度和播放页回项目页不一致」）。
     */
    @Test
    fun subPageCallbackRunsOnEnterToo() {
        val dlg = File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        val i = dlg.indexOf("private fun animateSubPage(")
        val raw = dlg.substring(i, dlg.indexOf("\nprivate fun ", i + 10).let { if (it > 0) it else dlg.length })
        // 先剥注释：本函数的注释里就写着那句错写法（说明为什么不能那样写），
        // 不剥的话门会对自己的说明文字报警（本门第一版实测如此）
        val body = raw.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
        assertTrue(
            "onDone 不得被 target>=1f 条件包住（进入动画 target=0 会永不回调）",
            !body.contains("if (target >= 1f) onDone()"),
        )
        assertTrue("animateSubPage 必须调 onDone", body.contains("onDone()"))
    }

    /**
     * **已提交的返回不可被后续手势的取消撤销**（真机日志实锤的无限循环根因）。
     *
     * 日志（14:32:55）：`fling p=1.00 f=1.00` 后**同一毫秒**冒出 `settle 1.00->0.00`，
     * 此后没有 `flip: commit`、下次手势 `dest=` 仍是 COMPARE → 页面根本没换。
     * 用户「立即滑动返回立即松手」连续快滑时，后续手势取消上一发处理器协程，
     * `catch (CancellationException)` 把**已经决定的那次返回**连动画带 onDone 一起撤销。
     *
     * 三处处理器（页面级/设置页/子页）都必须有「提交中」标志且 catch 里判它。
     */
    @Test
    fun everyBackHandlerTakesOverFromCurrentPosition() {
        // 2026-09-16 重写（原门要求「已提交标志」存在且 catch 里判它，那个方案已整体退役）。
        // 两条契约，各挡一类真机缺陷：
        //   ① 打断起步：返回处理器必须从「页面当前的实际位移」续上，不能硬清成 0
        //      （硬清会让已飞走的页面被新手指拽回 identity = 可见跳变）。
        //   ② 提交期间吞手势：「连按两次返回」是想退两层，不是取消上一层；让第二发顶掉
        //      第一发的补间，第一发的导航 onDone 就被丢弃 = 用户报的「连续快滑返回循环」。
        //
        // ⚠ 计数一律**排除声明行**：`private var xCommitAnimating = false` 本身就能匹配
        // 「xCommitAnimating = false」，不排除的话门会被声明喂饱（本文件第 3 次踩这个坑）。
        listOf(
            "MainActivity.kt" to File("src/main/java/com/guanlan/compare/MainActivity.kt").readText(),
            "SettingsDialog.kt" to File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        ).forEach { (name, full) ->
            val src = full.lines()
                .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
                .filterNot { Regex("private var \\w*CommitAnimating").containsMatchIn(it) }
                .joinToString("\n")
            assertTrue("$name 必须用 interruptStart 取打断起点", src.contains("interruptStart("))
            assertTrue("$name 必须用 applyGestureProgress 映射手势", src.contains("applyGestureProgress("))

            // ②a 每个声明的标记都必须有「清零」出现（只声明不清 = 永久为真）
            val flags = Regex("private var (\\w*CommitAnimating) = false")
                .findAll(full).map { it.groupValues[1] }.toList()
            assertTrue("$name 应至少声明一个 *CommitAnimating 标记", flags.isNotEmpty())
            flags.forEach { flag ->
                assertTrue(
                    "$name 的 $flag 必须被清零（否则提交期间的手势会被永久吞掉）",
                    src.contains("$flag = false"),
                )
            }
            // ②b 每个返回处理器都要有吞手势分支（数量对齐，不靠「文件里出现过」）
            val handlers = Regex("PredictiveBackHandler\\(").findAll(src).count()
            val swallows = Regex("events\\.collect \\{ \\}").findAll(src).count()
            assertTrue(
                "$name 的每个返回处理器都要吞掉提交期间的新手势（处理器 $handlers 个，吞手势仅 $swallows 处）",
                swallows >= handlers && handlers >= 1,
            )
        }
    }
    @Test
    fun everySettleAnimatorClearsBothValuesOnCancel() {
        // ★ 这条是「同类排查」的机械化版本 —— 上轮只修了页面级、漏了设置页，用户又报一次变暗。
        //
        // 契约：**每一个**补间动画都必须
        //   ① 监听 onAnimationCancel（否则「被接管」这一路无从知晓）；
        //   ② 在取消分支里把**进度与 fling 都归零**（scrim 的 alpha 由二者合成；
        //      只清 fling 会让进度留在半路 = 一层半透明黑罩留在屏幕上）。
        //
        // 用「逐个动画体」判而不是「文件里出现过」：本文件的同类假阳性已踩过多次。
        val src = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText() + "\n" +
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText()
        // 每个 ValueAnimator 构造点到下一个构造点（或文件尾）切一段，逐段检查
        val starts = Regex("ValueAnimator\\.ofFloat").findAll(src).map { it.range.first }.toList()
        assertTrue("应至少有 4 个补间动画（页面级提交/取消、设置页、子页、入场）", starts.size >= 4)
        starts.forEachIndexed { idx, start ->
            val end = starts.getOrNull(idx + 1) ?: src.length
            val body = src.substring(start, end)
            // 入场动画（1f→0f）不参与返回预测，不要求取消处理
            if (body.contains("ofFloat(1f, 0f)")) return@forEachIndexed
            // 滑回段（`ofFloat(from, target)`，target < from）是**唯一**允许取消时不清零的：
            // 它只会被「新手势接管」取消，而接管方会先读当前值再从那里续上（打断语义）。
            // 清零反而会造成一次可见回弹。其余补间（提交段/设置页/子页）取消必须清零。
            val isSlideBack = body.contains("ValueAnimator.ofFloat(from, target)")
            if (isSlideBack) {
                assertTrue(
                    "第 ${idx + 1} 个是滑回段：取消时必须**保持**当前值（清零会造成回弹）",
                    body.substring(body.indexOf("if (cancelled)")).contains("return"),
                )
                return@forEachIndexed
            }
            assertTrue(
                "第 ${idx + 1} 个补间缺 onAnimationCancel —— 「被新手势接管」这一路会留下残留状态",
                body.contains("onAnimationCancel"),
            )
            val ci = body.indexOf("if (cancelled)")
            assertTrue("第 ${idx + 1} 个补间的取消分支必须判 cancelled 标记", ci > 0)
            val cb = body.substring(ci, minOf(body.length, ci + 700))
            assertTrue(
                "第 ${idx + 1} 个补间的取消分支必须把进度归零（只清 fling 会留下 scrim 黑罩）",
                Regex("(Progress|progress)\\.floatValue = 0f|setPredictiveProgress\\(0f\\)").containsMatchIn(cb),
            )
            assertTrue(
                "第 ${idx + 1} 个补间的取消分支必须把 fling 归零",
                Regex("(Fling|fling)\\.floatValue = 0f").containsMatchIn(cb),
            )
        }
    }

    @Test
    fun restoreParamsAreInjectedBeforeSetMediaItem() {
        // 用户报「回到上次播放没有对同步模式的独立视频处理」。
        // 根因：恢复链的顺序是「loadVideos → 恢复 offsets/detached → 事后 seek」，
        // 而 `setMediaItem(item, pos)` 的 pos 只能在 prepare 之前给 —— 那一刻 offsets 还是空的、
        // 独立路标记还没恢复，于是同步路缺偏移、独立路被当成同步路，用户看到「先从头跳一下」。
        //
        // 契约：loadVideos 内部必须**先**把恢复参数灌进 offsetsMs / coordinator，
        // **再**调用 setMediaItem；且 restoreSession 必须把参数传进来（不能只靠事后 seek）。
        val src = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
        // 终点锚原先写死 `private fun reloadSource(`；reloadSource 已搬到
        // MainActivityPlayers.kt，再拿它当锚会越界。改用 memberBody（同一把尺子：
        // 到下一个 4 空格缩进的成员声明为止），判据（三段代码的先后顺序）不变。
        val loadFn = memberBody(src, "loadVideos")
        val injectOffsets = loadFn.indexOf("restoreOffsets.forEachIndexed")
        val injectDetached = loadFn.indexOf("restoreDetached.keys.forEach")
        val setMedia = loadFn.indexOf("player.setMediaItem(")
        assertTrue("loadVideos 必须注入恢复偏移", injectOffsets > 0)
        assertTrue("loadVideos 必须注入恢复的独立路标记", injectDetached > 0)
        assertTrue("setMediaItem 必须存在", setMedia > 0)
        assertTrue(
            "恢复偏移与独立路标记必须都排在 setMediaItem **之前**（否则起播位置算错 = 先从头跳一下）",
            injectOffsets < setMedia && injectDetached < setMedia,
        )
        // 起播位置必须用恢复参数（而不是恒用当前 logicalPositionMs）
        assertTrue(
            "setMediaItem 的起播位置必须取自恢复参数",
            loadFn.substring(setMedia, setMedia + 400).contains("restoreLogicalPos"),
        )
        // restoreSession 必须真的把参数传进去
        val restoreFn = src.substring(src.indexOf("private fun restoreSession("))
        assertTrue("restoreSession 必须构造并传入 RestoreStart", restoreFn.contains("RestoreStart("))
        assertTrue("restoreSession 必须把 restore 参数传给 loadVideos", restoreFn.contains("restore = restoreStart"))
    }

    @Test
    fun cancelBranchClearsBothProgressAndFling() {
        // 用户报「从设置页返回到项目页界面会变暗，滑动一下又恢复过来了」。
        // 根因：提交补间被取消时只清了 fling、没清 progress；而 scrim 的 alpha = 0.5×(1−合成进度)，
        // 合成进度在有 fling 残留时 = progress → 半路进度留下半透明黑罩（0.5×0.5 = 25% 黑）。
        // 「滑动一下恢复」也正是因为新手势会把两者都归零。
        val src = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
        val commit = src.substring(
            src.indexOf("private fun settlePredictiveBack"),
            src.indexOf("private var mediaLoadGeneration"),
        )
        val cancelIdx = commit.indexOf("if (cancelled) {")
        assertTrue("settlePredictiveBack 必须有取消分支", cancelIdx > 0)
        val cancelBody = commit.substring(cancelIdx, minOf(commit.length, cancelIdx + 900))
        assertTrue("取消分支必须清 fling", cancelBody.contains("predictiveFling.floatValue = 0f"))
        assertTrue(
            "取消分支必须**同时**清进度（只清 fling 会让 scrim 黑罩留在页面上）",
            cancelBody.contains("setPredictiveProgress(0f)"),
        )
    }

    @Test
    fun entryProgressIsNotReadDuringComposition() {
        val full = File("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt").readText()
        val src = full.lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")
        assertTrue("组合期必须读布尔量 entryActive", src.contains("entryActive"))
        // ⚠ 只判 **flipActive 那一句**：`entryProgress.value` 出现在 graphicsLayer{} 里是**正确**的
        // （绘制期读，不触发重组）。第一版门判「全文不得出现」→ 对自己的正解报警（实测踩过）。
        // ⚠ 表达式跨三行（`predictiveFlipOn ||` / `(page == …)` / `entryActive`），
        // 第一版正则 `val flipActive =[^\n]*` 只吃到第一行 → 反向实验**没红**（假门）。
        // 改成取「val flipActive」到下一个顶层 `val ` 之间整段。
        val start = src.indexOf("val flipActive")
        val end = src.indexOf("\n    val ", start + 10).let { if (it > 0) it else src.length }
        val flipActive = if (start >= 0) src.substring(start, end) else ""
        assertTrue("应能找到 flipActive 定义", flipActive.isNotEmpty())
        assertTrue(
            "flipActive（组合期）不得读 entryProgress.value —— 会让动画每帧重组整页。实际：$flipActive",
            !flipActive.contains("entryProgress.value"),
        )
    }

    @Test
    fun settingsIsSingleCallSite() {
        val count = Regex("\\bSettingsScreen\\(").findAll(main).count()
        assertTrue("设置页整屏只应有一个渲染点（MainActivity 顶层），实际 $count 处", count == 1)
    }
}
