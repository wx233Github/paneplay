package com.guanlan.compare.ui.theme

import com.guanlan.compare.stripWholeLineComments
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 取色三项的**接线门**（源码级）。
 *
 * 为什么必须有这一道：`VideoCompareTheme` 的三个取色参数都**带默认值**
 * （`ColorStyle.DEFAULT` / `ColorSpecVersion.DEFAULT` / `dynamicColor = false`），
 * 这是必要的（几十处测试与出图都只传 `toneSeed`）。但默认值的代价是
 * **漏传不会编译失败**——`MainActivity` 忘了把 `colorStyle` 传进去，界面照样渲染、单测照样绿，
 * 只有真机点「色彩风格」时发现「点了没反应」。
 *
 * 危害链：`SettingsScreen` 的 `onColorStyleChange` 一路回调到 MainActivity 改了状态，
 * 但 `setContent` 里的 `VideoCompareTheme` 没接这个状态 → 状态变了、界面不变。
 * 这正是「手势开关点不动」同一类缺陷（见 `GestureSettingsWiringTest` 的类注释）。
 */
class ColorWiringTest {

    private fun read(path: String) = File(path).readText()

    /** 剥掉**整行注释**，防「注释里提到参数名」造成假绿（本项目已因此被骗过多次）。 */


    /** 取一段以 `open` 开头（含）的括号块，按深度配对返回。 */
    private fun blockAt(src: String, openIndex: Int): String {
        require(src[openIndex] == '(') { "下标处不是 '(': ${src[openIndex]}" }
        var depth = 0
        val sb = StringBuilder()
        for (i in openIndex until src.length) {
            depth += if (src[i] == '(') 1 else if (src[i] == ')') -1 else 0
            sb.append(src[i])
            if (depth == 0) break
        }
        return sb.toString()
    }

    /** 取 `name(` 的实参块（从 `(` 起算）。 */
    private fun callBlock(src: String, name: String): String {
        val at = src.indexOf(name)
        assertTrue("源码里找不到 $name 的调用", at >= 0)
        return blockAt(src, src.indexOf('(', at))
    }

    /**
     * ① `MainActivity` 的 `setContent` 里，`VideoCompareTheme` 必须把三个取色参数
     * **全部显式传入**——漏一个就是「设置页改了但界面不变」。
     */
    @Test
    fun themeCallPassesAllThreeColorParams() {
        val src = stripWholeLineComments(read("src/main/java/com/guanlan/compare/MainActivity.kt"))
        val block = callBlock(src, "VideoCompareTheme(")
        listOf("colorStyle", "colorSpecVersion", "dynamicColor").forEach { param ->
            assertTrue(
                "VideoCompareTheme 调用必须显式传 $param —— 它有默认值，漏传不会编译失败，" +
                    "表现为「设置页改了但界面不变」。实参块：$block",
                Regex("\\b$param\\s*=").containsMatchIn(block),
            )
        }
    }

    /**
     * ② `SettingsScreen` 的三组「值 + 回调」必须**成对**传入 MainActivity 的调用点：
     * 只传值不传回调 = 控件点了不改状态；只传回调不传值 = 界面永远显示默认档。
     */
    @Test
    fun settingsScreenCallPassesValueAndCallbackPairs() {
        val src = stripWholeLineComments(read("src/main/java/com/guanlan/compare/MainActivity.kt"))
        val block = callBlock(src, "SettingsScreen(")
        listOf(
            "dynamicColor" to "onDynamicColorChange",
            "colorStyle" to "onColorStyleChange",
            "colorSpecVersion" to "onColorSpecVersionChange",
        ).forEach { (value, callback) ->
            assertTrue("SettingsScreen 调用漏传 $value", Regex("\\b$value\\s*=").containsMatchIn(block))
            assertTrue(
                "SettingsScreen 调用漏传 $callback —— 只有值没有回调时，控件点了不改变任何状态",
                Regex("\\b$callback\\s*=").containsMatchIn(block),
            )
        }
    }

    /**
     * ③ `SettingsScreen` / `SettingsSubPage` **不得**给这六个参数默认空实现。
     *
     * 一旦有默认值，漏传就从「编译失败」退化成「静默显示默认档」，门也就失去意义。
     * 这条覆盖的是「别人后来为了图方便补上默认值」这一态。
     */
    @Test
    fun settingsScreenHasNoDefaultImplForColorParams() {
        val src = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt"))
        listOf(
            "onDynamicColorChange: (Boolean) -> Unit = {}",
            "onColorStyleChange: (ColorStyle) -> Unit = {}",
            "onColorSpecVersionChange: (ColorSpecVersion) -> Unit = {}",
            "colorStyle: ColorStyle = ColorStyle.DEFAULT",
            "colorSpecVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT",
            "dynamicColor: Boolean = false",
        ).forEach { forbidden ->
            assertTrue(
                "SettingsDialog.kt 不得出现「$forbidden」—— 取色参数漏传必须在编译期暴露，不得静默兜底",
                !src.contains(forbidden),
            )
        }
    }

    /**
     * ④ 莫奈取色必须**真的走到取色函数**，而不是只把开关状态存下来。
     *
     * 判据落在 `VideoCompareTheme` 里出现 `rememberMonetSeedColor` 且有 `LocalContext`
     * ——只存布尔不取壁纸色，「莫奈取色」就成了没有效果的开关。
     */
    @Test
    fun themeActuallyReadsMonetSeed() {
        val src = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/Theme.kt"))
        assertTrue(
            "VideoCompareTheme 必须调用 rememberMonetSeedColor 真正取壁纸色",
            src.contains("rememberMonetSeedColor("),
        )
        assertTrue("取壁纸色需要 Context，必须读 LocalContext", src.contains("LocalContext.current"))
    }

    /**
     * ⑤ API < 31 必须有兜底：`minSdk = 29`，Monet 由 API 31 引入。
     * 取不到壁纸色时🚫 不得让开关「打开却毫无变化」——必须回落所选色调。
     */
    @Test
    fun monetHasFallbackBelowApi31() {
        val monet = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/MonetColor.kt"))
        assertTrue(
            "monetSupported() 必须按 SDK 版本判定（Monet 由 API 31 引入，本项目 minSdk = 29）",
            monet.contains("Build.VERSION.SDK_INT") && monet.contains("Build.VERSION_CODES.S"),
        )
        assertTrue(
            "取不到壁纸色时必须返回 null（不得抛异常、不得编造颜色）",
            Regex("if\\s*\\(!monetSupported\\(\\)\\)\\s*\\{\\s*null\\s*\\}").containsMatchIn(monet),
        )

        val theme = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/Theme.kt"))
        assertTrue(
            "取不到壁纸色时必须回落所选色调（effectiveMonet 判空），" +
                "否则 API 29/30 上开关打开却毫无变化",
            theme.contains("effectiveMonet") && theme.contains("monetSeed != null"),
        )
    }

    /**
     * ⑥ 莫奈开启时**色调置灰**（2-a / 本轮 Q3=B：保持置灰、不隐藏），
     * 而**色彩风格与色彩空间都必须继续生效**。
     *
     * ⚠ 色彩风格**刻意不再**随莫奈置灰（2026-09-25 修正）：壁纸色只是换个种子，
     * 风格算法照样套得上——曾一度把它回落默认，用户实测「开启莫奈取色时色彩风格用不了」，
     * 那是多余限制。这条判据就是防止它被改回去。
     */
    @Test
    fun monetDisablesToneOnlyAndKeepsStyleAndSpec() {
        val theme = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/Theme.kt"))
        assertTrue(
            "莫奈开启时色彩风格必须继续用用户所选（不得回落 Default）",
            Regex("style\\s*=\\s*colorStyle").containsMatchIn(theme),
        )
        assertTrue(
            "莫奈开启时色彩空间必须继续用用户所选（3-b）",
            Regex("specVersion\\s*=\\s*colorSpecVersion").containsMatchIn(theme),
        )
        assertTrue(
            "🚫 不得再出现「莫奈下风格回落默认」的写法",
            !Regex("if\\s*\\(effectiveMonet\\)\\s*ColorStyle\\.DEFAULT").containsMatchIn(theme),
        )

        val dialog = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt"))
        assertTrue(
            "色调段必须按「莫奈开启」置灰：enabled = !dynamicOn",
            dialog.contains("enabled = !dynamicOn"),
        )
        // 色彩风格段必须是 enabled = true（莫奈下仍可用）。
        // ⚠ 色彩空间段改用 ChoiceBlockGroup（两格并排分段，照 FolkPatch 的
        //   ColorStandardSelector），该组件**没有 enabled 参数**——它天然恒可用，
        //   故这里只锁「风格不置灰」这一条，不再数 enabled = true 的处数。
        assertTrue(
            "色彩风格段必须 enabled = true（莫奈下仍可用）",
            Regex("enabled = true").containsMatchIn(dialog),
        )
        assertTrue(
            "色彩风格必须走横排可滚动胶囊 ChoiceScrollRow（照 FolkPatch 的 ColorStylePicker）",
            dialog.contains("ChoiceScrollRow("),
        )
        assertTrue(
            "色彩空间必须走两格并排分段 ChoiceBlockGroup（照 FolkPatch 的 ColorStandardSelector）",
            Regex("ChoiceBlockGroup[\\s\\S]{0,400}ColorSpecVersion\\.entries").containsMatchIn(dialog),
        )
        // 🚫 不得回退成纵向列表：9 个风格排成 9 行会把设置页撑得很长，且失去「一眼扫完」的意义
        assertTrue(
            "🚫 色彩风格不得回退成纵向的 ChoiceOptionList",
            !Regex("ChoiceOptionList[\\s\\S]{0,300}ColorStyle\\.entries").containsMatchIn(dialog),
        )
    }

    /**
     * ⑦ 置灰必须**真的封掉交互**，不能只降透明度。
     *
     * `Modifier.alpha` 不拦触摸：只加 alpha 的话，置灰区域照样能点、滑杆照样能拖。
     * 实测过的坑：自绘滑杆走 `pointerInput`，alpha 对它毫无作用。
     *
     * ⚠ 判据必须落在 **`clickable(...)` 的实参块里**，不能只搜 `enabled = enabled`：
     * 文件里同时有「向上转发给子组件的 `enabled = enabled`」（`ToneDot(enabled = enabled)`），
     * 只搜后者时把 `clickable` 里的 `enabled` 删掉照样绿 —— 已用反向实验证实。
     */
    private fun clickableBlocks(src: String): List<String> =
        Regex("clickable\\s*\\(").findAll(src).map { blockAt(src, it.range.last) }.toList()

    @Test
    fun disabledStateBlocksInteractionNotJustAlpha() {
        val swatch = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/PaletteSwatch.kt"))
        assertTrue(
            "色点的 clickable 必须传 enabled（alpha 不拦触摸）",
            clickableBlocks(swatch).any { Regex("\\benabled\\s*=").containsMatchIn(it) },
        )

        val section = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/ToneSection.kt"))
        assertTrue(
            "「自定义色调」行的 clickable 必须传 enabled（不能只加 alpha）",
            clickableBlocks(section).any { Regex("\\benabled\\s*=").containsMatchIn(it) },
        )
        assertTrue(
            "置灰时必须强制收起自定义面板：展开区里的自绘滑杆走 pointerInput，alpha 挡不住拖动",
            section.contains("panelExpanded = expanded && enabled"),
        )
    }

    /**
     * ⑧ 换色调/开莫奈/切风格时必须有**颜色过渡**，且时长与参考实现一致。
     *
     * 危害：直接用生成结果会让整屏几十个色位**瞬间跳变**，观感生硬（用户本轮明确要求跟进）。
     * 判据落在「调用了 `animateColorScheme`」且「时长取常量而非字面量」：
     * 后者保证改时长只有一处（`ColorTransitionDurationMs`），不会出现两个地方各写一个数。
     *
     * ⚠ 为什么门必须存在：`animateColorScheme` 一旦被删回 `val colors = rawColors`，
     * 界面照样能跑、所有色值门照样绿——只是过渡没了。这是「功能静默降级」的典型形态。
     */
    @Test
    fun themeAnimatesColorSchemeTransition() {
        val theme = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/Theme.kt"))
        assertTrue(
            "VideoCompareTheme 必须调用 animateColorScheme 做颜色过渡（否则换色瞬间跳变）",
            theme.contains("animateColorScheme("),
        )
        assertTrue(
            "过渡必须引用常量 ColorTransitionDurationMs（🚫 不要在这里写字面量时长）",
            theme.contains("durationMillis = ColorTransitionDurationMs"),
        )
        assertTrue(
            "时长常量必须存在且为 420（对齐参考实现 NeriPlayer 的 ThemeColorTransitionDurationMs）",
            Regex("ColorTransitionDurationMs\\s*=\\s*420").containsMatchIn(theme),
        )
    }

    /**
     * ⑨ 色阶生成**必须缓存**，色点主色也必须**批量缓存**——否则真机持续掉帧。
     *
     * 这是 2026-09-25 真机报障（「和色调有关的操作之后滑动屏幕一直掉帧」「动画烂完了」）
     * 的根因，机理是一条**自我维持的死循环**：
     * `ColorScheme` **没有覆写 `equals`**（javap 实测 equals/hashCode 均为 0 个），
     * 而 `animateColorScheme` 内部走 `updateTransition` + 48 次 `getTargetState`——
     * `updateTransition` **正是靠 `equals` 判断「目标值有没有变」**。
     * 于是不缓存时：每次重组都造一个新实例 → 判定「目标又变了」→ 重启动画 → 触发重组
     * → 又造新实例 …… 动画**永远收敛不了**，UI 线程被无限重组占满。
     *
     * ⚠ 这条门极其重要：删掉 `remember` 后**所有功能与色值门照样全绿**
     * （颜色是对的，只是卡），只有真机手感能发现。必须机器守住。
     */
    @Test
    fun colorGenerationIsCachedToAvoidRecompositionLoop() {
        val theme = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/Theme.kt"))
        assertTrue(
            "colorSchemeFor 必须包在 remember(...) 里——ColorScheme 无 equals，" +
                "每帧新建实例会让 animateColorScheme 的 transition 永不收敛（真机持续掉帧）",
            Regex("remember\\s*\\([^)]*\\)\\s*\\{\\s*colorSchemeFor\\s*\\(").containsMatchIn(theme),
        )
        val swatch = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/PaletteSwatch.kt"))
        assertTrue(
            "色点主色必须一次性批量算并 remember——每次 primaryColor 都是完整色阶生成（实测 ~0.8ms），" +
                "8 个色点现算 = 6.2ms/帧（60fps 预算仅 16.7ms）",
            Regex("remember\\s*\\([^)]*\\)\\s*\\{[\\s\\S]{0,200}?associateWith").containsMatchIn(swatch),
        )
        assertTrue(
            "🚫 色点不得在每帧重组里逐个现算 primaryColor",
            !Regex("ToneDot\\([\\s\\S]{0,200}?tone\\.primaryColor\\(").containsMatchIn(swatch),
        )
        val section = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/ToneSection.kt"))
        assertTrue(
            "ToneSection 的实时主色也必须 remember 缓存",
            Regex("remember\\s*\\([^)]*\\)\\s*\\{[\\s\\S]{0,200}?primaryColor\\(").containsMatchIn(section),
        )
    }

    /**
     * ⑩ **跨明暗档必须走 snap**（接线门）。
     *
     * ⚠ 为什么必须有这一条：`ColorLinkageTest.crossTierColorChangeSnapsInsteadOfGradient`
     * 只测 `crossesLightnessTier` 这个**纯函数**、`naiveGradientAcrossTiersWouldBreakContrast`
     * 只测插值数学——两者都**证不了** `Theme.kt` 真的拿它去分支。
     * 反向实验证实：把 `animationSpec` 里那个 `if` 整段删掉、退回无条件 `tween`，
     * 上述两条纯函数门**照样全绿**（实测过）。只有本门能抓到「没接线」。
     */
    @Test
    fun animationSpecBranchesOnLightnessTier() {
        val theme = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/Theme.kt"))
        assertTrue(
            "animationSpec 必须按 crossesLightnessTier 分支：跨档用 snap()、同档才 tween()",
            Regex("crossesLightnessTier\\s*\\(\\s*initialState\\s*,\\s*targetState\\s*\\)[\\s\\S]{0,220}?snap\\(\\)")
                .containsMatchIn(theme),
        )
        assertTrue(
            "动画时长常量必须存在且为 420",
            Regex("ColorTransitionDurationMs\\s*=\\s*420").containsMatchIn(theme),
        )
        // 🚫 不得退回「animationSpec 无条件 tween」——那正是「切浅/深色整屏糊成灰」的旧缺陷
        assertTrue(
            "🚫 animationSpec 不得无条件 tween（跨档会糊成一团灰）",
            !Regex("animationSpec\\s*=\\s*\\{[^}]*tween\\(durationMillis = ColorTransitionDurationMs[^}]*\\}\\s*,\\s*label")
                .containsMatchIn(theme),
        )
    }

    /**
     * ⑪ **主题揭示动画必须真的接线**（接线门）。
     *
     * ⚠ 为什么必须有：`ThemeRevealTest` 只测 `revealRadiusToFarthestCorner` 这个**纯函数**，
     * **证不了**它被用在绘制里、更证不了宿主真的挂了抓帧与反向圆。
     * （同类教训已发生过一次：跨档 snap 的纯函数门抓不到「没接线」。）
     *
     * 这条门锁三件事，缺一即揭示动画静默失效（界面照样能跑、颜色也对）：
     *   ① `ThemeReveal.kt` 里必须用**反向圆** `ClipOp.Difference` 盖旧帧——
     *      换成 `Intersect` 会把圆外也画成新主题，等于没有揭示；
     *   ② 必须用 `layer.record` 抓帧（不是把内容组合两份——那会让视频表面重绑）；
     *   ③ `MainActivity` 必须把揭示宿主挂到设置页的 `Surface` 上，并把
     *      `LocalThemeRevealTrigger` 提供给设置页——只加组件不接线等于没做。
     */
    @Test
    fun themeRevealIsWiredIntoTheSettingsOverlay() {
        val reveal = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/ThemeReveal.kt"))
        assertTrue(
            "揭示必须用反向圆（ClipOp.Difference）盖旧帧：圆内露新、圆外仍旧。" +
                "🚫 不得用 Intersect（那等于没揭示）",
            reveal.contains("ClipOp.Difference"),
        )
        assertTrue(
            "揭示必须靠 layer.record 抓帧，不得把内容组合两份（两份会让视频表面重绑 = 黑帧）",
            reveal.contains("layer.record"),
        )
        assertTrue(
            "揭示必须绘制抓到的图层（drawLayer）",
            reveal.contains("drawLayer("),
        )
        // ⚠ 这两条锁的是真机「没有揭示动画」的根因（2026-09-25），🚫 不要删。
        // `GraphicsLayer` 存的是**绘制指令**不是像素，主题一变图层内容跟着变，
        // 「圆外」露出的就是新主题 → 旧帧与新帧同色，看上去只是瞬间切换。
        // 权威实现 ThemeAnimator 的 ThemeAnimationNode 同样先 toImageBitmap() 物化。
        assertTrue(
            "冻结帧必须物化成不可变位图（layer.toImageBitmap()）——" +
                "🚫 不能直接留 GraphicsLayer 引用当快照，那是活图层、会跟着主题一起变" +
                "（真机症状：完全没有揭示动画）",
            reveal.contains("toImageBitmap()"),
        )
        assertTrue(
            "圆外必须画**物化后的快照**（drawImage(snapshot)），而不是活图层",
            Regex("drawImage\\s*\\(\\s*snapshot\\s*\\)").containsMatchIn(reveal),
        )

        // ⚠⚠ 下面两条锁的是真机「先闪一下新底色再出动画」的根因（2026-09-25），🚫 不要删。
        // 机制：`toImageBitmap()` 是 suspend，点击后要**等一拍**才拿到快照。这一拍里
        // `themeMode` 早已变成新档——若此时再 `record`，录进去的就是**新主题**，
        // 全屏铺开 = 那一闪。ThemeAnimator 用 `RecordStatus` 两阶段协议避免它；
        // 本项目靠「揭示期间停止录制、图层自然保留旧帧」达到同一效果。
        val recordCalls = Regex("layer\\.record\\s*\\{").findAll(reveal).count()
        assertTrue(
            "揭示期**不得**再录制：`layer.record` 在全文件只能出现 1 次（空闲分支）。" +
                "实测出现 $recordCalls 次——多出来的那次会在「快照还没抓到」的那一帧" +
                "把**新主题**录进图层，真机表现为「先闪一下新底色再出动画」",
            recordCalls == 1,
        )
        assertTrue(
            "快照状态必须按 `reveal` 重建（`remember\\(reveal\\)`）：否则第二次揭示会沿用" +
                "上一次的快照（浅→深存的浅色快照会在深→浅首帧盖满圆外）→ 同样闪一下",
            Regex("remember\\s*\\(\\s*reveal\\s*\\)\\s*\\{\\s*androidx\\.compose\\.runtime\\.mutableStateOf<ImageBitmap").containsMatchIn(reveal),
        )
        assertTrue(
            "揭示进度必须在组合期就归零（remember(reveal)），否则首帧会闪满屏新主题",
            Regex("remember\\s*\\(\\s*reveal\\s*\\)").containsMatchIn(reveal),
        )

        val activity = stripWholeLineComments(read("src/main/java/com/guanlan/compare/MainActivity.kt"))
        assertTrue(
            "设置页的内容必须挂上揭示修饰符（只写组件不接线 = 动画永不触发）",
            Regex("themeRevealEffect\\s*\\(").containsMatchIn(activity),
        )
        assertTrue(
            "必须向设置页提供 LocalThemeRevealTrigger（胶囊靠它上报点击位置）",
            activity.contains("LocalThemeRevealTrigger provides"),
        )

        val dialog = stripWholeLineComments(read("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt"))
        assertTrue(
            "深浅色胶囊必须真的取用 trigger 并在点击时上报位置",
            Regex("LocalThemeRevealTrigger\\.current").containsMatchIn(dialog),
        )
        assertTrue(
            "上报的位置必须换算到组合根坐标（positionInRoot），否则圆心会偏到左上角",
            dialog.contains("positionInRoot"),
        )
    }
}
