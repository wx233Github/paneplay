package com.example.videocompare.ui.theme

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
    private val main get() = File("src/main/java/com/example/videocompare/MainActivity.kt").readText()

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
        val src = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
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
            "src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt",
            "src/main/java/com/example/videocompare/MainActivity.kt",
            "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt",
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
            "CompareScreen.kt" to "src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt",
            "SettingsDialog.kt" to "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt",
        )
        pages.forEach { (name, path) ->
            val src = File(path).readText()
            transformPrimitives.forEach { prim ->
                assertTrue("$name 必须使用共享原语 $prim（各写一份就会出现观感差异）", src.contains(prim))
            }
        }
        // 插值曲线：两处**补间动画**（页面级 + 设置页）都必须从真源取
        listOf(
            "MainActivity.kt" to "src/main/java/com/example/videocompare/MainActivity.kt",
            "SettingsDialog.kt" to "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt",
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
        pages.values.plus("src/main/java/com/example/videocompare/MainActivity.kt").forEach { path ->
            val src = File(path).readText()
            assertTrue(
                "$path 不得自己写 PathInterpolator（曲线只能来自 PredictiveBackMotion）",
                !src.contains("PathInterpolator(0.05f") && !src.contains("PathInterpolator(0.2f"),
            )
        }
    }

    /** 新手势起跳点：四处都必须把 progress 也清掉，不只是 fling。 */
    @Test
    fun newGestureResetsProgressNotJustFling() {
        listOf(
            "src/main/java/com/example/videocompare/MainActivity.kt",
            "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt",
        ).forEach { path ->
            val src = File(path).readText()
            assertTrue(
                "$path 的新手势起跳必须同时清 progress 与 fling（只清 fling 时残留进度会让视口突跳）",
                Regex(
                    "floatValue = 0f\\s*\\n\\s*(?:[a-zA-Z.]*\\.)?(?:settingsPredictive|sub|predictive)Progress\\.floatValue = 0f",
                ).containsMatchIn(src) ||
                    Regex(
                        "(settingsPredictive|sub|predictive)Progress\\.floatValue = 0f\\s*\\n\\s*(?:[a-zA-Z.]*\\.)?(?:settingsPredictive|sub|predictive)Fling\\.floatValue = 0f",
                    ).containsMatchIn(src),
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
        val src = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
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
            "src/main/java/com/example/videocompare/MainActivity.kt" to "predictiveFlipOn",
            "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt" to "subActive",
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
        val src = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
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
        val main = File("src/main/java/com/example/videocompare/MainActivity.kt").readText()
        val dlg = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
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
        val main = File("src/main/java/com/example/videocompare/MainActivity.kt").readText()
        val dlg = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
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
        val dlg = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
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
    fun committedBackCannotBeUndoneByLaterGesture() {
        listOf(
            "MainActivity.kt" to File("src/main/java/com/example/videocompare/MainActivity.kt").readText(),
            "SettingsDialog.kt" to File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText(),
        ).forEach { (name, full) ->
            // ⚠ 先剥注释：本仓库的注释里大量引用这些标识符（说明为什么必须这么写），
            // 不剥的话门会被自己的说明文字喂饱 —— 这个假阳性在本文件已经踩过两次。
            val src = full.lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
                .joinToString("\n")
            val flags = Regex("CommitInFlight").findAll(src).count()
            assertTrue("$name 必须声明并判断「提交中」标志（实际 $flags 处，至少 4 处）", flags >= 4)
            // 关键：catch(CancellationException) 分支里必须**先判**标志，而不是无条件 settle(0f)。
            // 按「catch 关键字 → 其后 200 字符」切片判，且要求这段里出现标志名。
            val catches = Regex("catch \\(e?:? ?[^)]*CancellationException[^)]*\\)").findAll(src)
            assertTrue("$name 应至少有一处捕获 CancellationException", catches.count() >= 1)
            catches.forEach { m ->
                val body = src.substring(m.range.last, minOf(src.length, m.range.last + 260))
                assertTrue(
                    "$name 的 CancellationException 分支必须先判「提交中」标志（不该无条件 settle(0f)）",
                    body.contains("CommitInFlight"),
                )
            }
        }
    }

    /**
     * **入场进度不得在组合期读**（否则动画每帧重组整个 CompareScreen）。
     *
     * 真机日志实测进入播放页时 `frame ui=98fps p99=33 max=107 slow=24/246`，
     * hot 栈落在 `CompareScreenKt.VideoPane`/`CompareScreen` —— 与本文件设计铁律
     * 「逐帧进度只在 graphicsLayer 绘制期读，不参与组合」直接冲突。
     * 组合期只允许读布尔量 `entryActive`。
     *
     * 反向实验：把 `|| entryActive` 改回 `|| entryProgress.value > 0f` 时本门变红。
     */
    @Test
    fun entryProgressIsNotReadDuringComposition() {
        val full = File("src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt").readText()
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
