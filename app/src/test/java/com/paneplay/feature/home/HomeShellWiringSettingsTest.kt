package com.paneplay.feature.home


import com.paneplay.functionBody
import com.paneplay.stripComments
import com.paneplay.ui.theme.destinationSwitchDurationMs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet


/**
 * 设置页、面板、菜单、关于与版本行。
 *
 * 判据与原 `HomeShellWiringTest` 完全一致（拆分说明见 `docs/plans/2026-12-01-test-gate-inventory.md`）。
 */
class HomeShellWiringSettingsTest : HomeShellWiringSupport() {
    /**
     * 全部会话页的行尾入口与其它三个列表页**同形**：⋮ + 共用下拉菜单，不再长按开底部弹层。
     *
     * 用户 2026-10-31 拍板「播放图标也统一为更多按钮、长按不保留」。改前的 ▶ 是纯装饰、点了没反应，
     * 重命名/删除只能靠长按 —— 同一件事在四个列表页里有两种手势、两种观感。
     */
    @Test
    fun theSessionRowOffersTheSameOverflowMenuAsOtherLists() {
        val code = stripComments(home)
        val row = code.substringAfter("private fun ProjectRow(").substringBefore("private fun ProjectThumbnail(")
        assertTrue(
            "行尾必须是 ⋮（原来是一枚点了没反应的 ▶）",
            row.hasSnippet("Icons.Default.MoreVert") && row.hasSnippet("\"更多操作\""),
        )
        assertTrue(
            "菜单必须走共用件 AppDropdownMenu（裸 DropdownMenu 由 allDropdownMenusGoThroughTheSharedComponent 挡）",
            row.hasSnippet("AppDropdownMenu(expanded = menuExpanded"),
        )
        assertTrue(
            "重命名与删除两条都要在菜单里",
            row.hasSnippet("\"重命名\"") && row.hasSnippet("\"删除\""),
        )
        assertFalse("长按开菜单的入口不保留（用户 2026-10-31 拍板）", row.hasSnippet("onLongClick"))
        assertFalse(
            "同一件事不能有两套入口/两套观感：底部弹层那份要撤掉",
            code.hasSnippet("ModalBottomSheet("),
        )
        assertFalse("播放图标已撤（它不是入口）", code.hasSnippet("Icons.Default.PlayArrow"))
    }

    /**
     * ⑪ 设置入口搬到底栏：**第 4 项是动作、不是 tab**，顶栏齿轮撤除。
     *
     * 为什么用源码扫描：这几件编译器都管不到 —— 忘了撤齿轮只会多一个重复入口；
     * 把设置写成可选中项，会在「进程被杀后恢复」时多出一种非法状态（设置是覆盖层不是页面）。
     */
    @Test
    fun settingsLivesInTheBottomBarAsAFourthActionItemNotATab() {
        val code = stripComments(home)
        assertEquals(
            "设置图标只能出现在两种底栏各一处（顶栏齿轮必须已撤）",
            2,
            Regex("Icons\\.Default\\.Settings").findAll(code).count(),
        )
        assertTrue(
            "停靠档要加第 4 项（`NavigationBarItem` + 「设置」label）",
            code.hasSnippet("label = { Text(\"设置\", maxLines = 1) }"),
        )
        assertTrue(
            "胶囊档必须走与 tab 同一个项实现（`CapsuleBarItem`），另写一个就会有两套样式",
            code.hasSnippet("icon = Icons.Default.Settings") && code.hasSnippet("CapsuleBarItem("),
        )
        assertFalse(
            "设置项不得参与选中态（它是动作不是目的地，选中它等于让「设置」变成一个页面）",
            code.hasSnippet("selected = tab == activeTab,") && code.hasSnippet("onClick = onOpenSettings,") &&
                Regex("CapsuleBarItem\\([^)]*selected = tab == activeTab[^)]*onClick = onOpenSettings").containsMatchIn(code),
        )
    }

    /**
     * 设置改成「底栏目的地」的呈现（用户 2026-10：要像其它底栏项一样转过去，而不是独立界面）。
     *
     * 三件编译器管不到的事：① 覆盖层要给底栏**让出一个栏高**（不然整页把底栏盖死，
     * 看起来还是"独立界面"）；② 第 4 项要显示选中态；③ 点其它 tab 要**先关设置**，
     * 否则页面换在覆盖层底下、用户看不到任何变化。
     */
    @Test
    fun settingsPresentsAsABottomBarDestination() {
        val code = stripComments(home)
        val activity = stripComments(
            File("src/main/java/com/paneplay/MainActivity.kt").readText(),
        )
        assertTrue(
            "设置页要作为**内容区的目的地**渲染（不是顶层覆盖层）：覆盖层要么盖住底栏、" +
                "要么让出栏高后从缝里透出首页内容（真机图一）。实测 settingsContent 出现 " +
                Regex("settingsContent").findAll(code).count() + " 处",
            // 两处，且各有各的理由：① `HomeDestination.SETTINGS` 分支里那份是**真正的**设置页，
            // 它现在与三个 tab 平级、走同一台 `AnimatedContent`；② 那份 0 尺寸的是空闲预热副本
            // （组合一帧即撤，见 `settingsPrewarmed`）—— 它不许再有整窗尺寸，否则又成了「两份设置页」。
            (code.split("settingsContent(").size - 1) == 2 &&
                code.hasSnippet("HomeDestination.SETTINGS -> Surface(") &&
                code.hasSnippet("Box(Modifier.size(0.dp)) { settingsContent(") &&
                activity.hasSnippet("settingsContent = {"),
        )
        assertTrue(
            "底栏第 4 项要按**目的地**显示选中态（两档底栏各一处）：设置也是一个目的地，不是布尔开关叠出来的层",
            Regex("selected = destination == HomeDestination.SETTINGS").findAll(code).count() == 2,
        )
        assertTrue(
            "点设置项就打开设置（已经在设置里则什么都不做）——两档底栏 + 药丸拖动三个出口走同一句",
            Regex("if \\(!settingsOpen\\) openSettings\\(\\)").findAll(code).count() == 3 &&
                code.hasSnippet("if (wasSettings) onCloseSettings()"),
        )
        assertTrue(
            "首页设置页不再有「关闭设置」的 ×（退出走底栏 tab 或系统返回）",
            !stripComments(
                File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
            ).hasSnippet("关闭设置"),
        )
    }

    /** 显示方式面板：内部间距照参考、且「显示内容」不再用带描边的 `FilterChip`。 */
    @Test
    fun displayPanelMatchesTheReferenceSpacingAndHasNoOutlinedChips() {
        val panel = stripComments(
            File("src/main/java/com/paneplay/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue(
            "内部间距：节间 14dp（spacedBy 6 + top 8）、标题→选项 10dp（照参考 SectionSpacing=14dp）",
            panel.hasSnippet("Column(Modifier.padding(top = 8.dp))") &&
                panel.hasSnippet("modifier = Modifier.fillMaxWidth().padding(top = 10.dp),"),
        )
        assertTrue(
            "「显示内容」不许用 M3 FilterChip（未选中默认带描边），要自绘实心块",
            !panel.hasSnippet("FilterChip(") && panel.hasSnippet("private fun DisplayFieldChip("),
        )
    }

    /** **面板内容铺到卡片边**：卡片只有外边距 16dp，内容区不许再叠水平内边距。 */
    @Test
    fun panelContentGoesEdgeToEdgeInsideTheCard() {
        val panel = stripComments(
            File("src/main/java/com/paneplay/ui/glass/BottomPanel.kt").readText(),
        )
        assertTrue(
            "内容区不许再叠水平内边距（叠了每边 = 16 外边距 + 内边距，内容被收窄；" +
                "参考 AppDialog 只有外边距）",
            !panel.hasSnippet("padding(horizontal = 20.dp)"),
        )
    }

    /** 面板更紧凑的两处**只作用于显示方式面板**：共用件的默认值不能被改。 */
    @Test
    fun compactPanelSpacingIsScopedToTheDisplaySheet() {
        val pill = stripComments(
            File("src/main/java/com/paneplay/ui/theme/ChoicePill.kt").readText(),
        )
        assertTrue(
            "共用件 ChoiceBlockGroup 的默认槽高必须保持 44dp（改它会连带其它页面）",
            pill.hasSnippet("itemMinHeight: Dp = 44.dp,") &&
                pill.hasSnippet(".heightIn(min = itemMinHeight)"),
        )
        val sheet = stripComments(
            File("src/main/java/com/paneplay/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue(
            "只有显示方式面板传 40dp + 小节标题用 titleSmall（14sp，照参考的 subtitle）",
            sheet.hasSnippet("itemMinHeight = 40.dp,") &&
                sheet.hasSnippet("style = MaterialTheme.typography.titleSmall,"),
        )
    }

    /** **设置页不吃窗口 inset**：宿主首页 Scaffold 的内容区已经吃过一次（否则标题整体下移一个状态栏）。 */
    @Test
    fun settingsPageTakesNoWindowInsets() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页是**根层整窗页**：窗口 inset 必须由它自己吃（不许再归零 —— 归零是「宿主已吃过」的修法，" +
                "那时它被收在内容区里、表面只到状态栏下沿/导航栏上沿，预测返回带不动那两条）",
            !settings.hasSnippet("contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),") &&
                !settings.hasSnippet("windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),"),
        )
    }

    /** **面板没有拖拽把手**（那是底部弹层时代的遗留，本面板是居中卡片、点外/返回关闭）。 */
    @Test
    fun panelsHaveNoDragHandle() {
        val panel = stripComments(
            File("src/main/java/com/paneplay/ui/glass/BottomPanel.kt").readText(),
        )
        assertTrue(
            "面板里不许再有 32×4dp 的「把手」",
            !panel.hasSnippet("size(width = 32.dp, height = 4.dp)"),
        )
        assertTrue("标题必须可空（视频信息面板不显示标题）", panel.hasSnippet("title: String?,"))
    }

    /** 「显示内容」标签**自适应换行**：不写死每行几个。 */
    @Test
    fun displayFieldChipsWrapAdaptively() {
        val sheet = stripComments(
            File("src/main/java/com/paneplay/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue("不许写死 maxItemsInEachRow（按标签实际宽度自适应）", !sheet.hasSnippet("maxItemsInEachRow"))
    }

    /** **设置页滚动内容也要给悬浮底栏留预留**（否则滑到底最后一条被胶囊压住）。 */
    @Test
    fun settingsContentReservesTheFloatingBar() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页滚动容器必须 .padding(bottom = contentBottomInset)",
            settings.hasSnippet(".padding(bottom = contentBottomInset)"),
        )
        val activity = stripComments(File("src/main/java/com/paneplay/MainActivity.kt").readText())
        assertTrue(
            "宿主必须按底栏档传真实的预留量（玻璃档 = FloatingBarReserve，停靠档 = BottomBarHeight）",
            activity.hasSnippet("} else if (bottomBarStyle.isGlass) {") &&
                activity.hasSnippet("FloatingBarReserve") &&
                activity.hasSnippet("com.paneplay.ui.glass.BottomBarHeight"),
        )
        assertTrue(
            "二级页把底栏藏起来时这份预留必须收成 0（否则子页滑到底还空一整条栏高）",
            activity.hasSnippet("contentBottomInset = if (settingsSubPageOpen) {"),
        )
    }

    /** 显示方式面板**自适应高度**：内容装得下就贴着内容收，不写死高度。 */
    @Test
    fun displayPanelWrapsItsContent() {
        val sheet = stripComments(
            File("src/main/java/com/paneplay/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue(
            "不许再传 fixedHeight（写死高度会出现「内容全显示完了、下面空白还能滚」）",
            !sheet.hasSnippet("fixedHeight =") && sheet.hasSnippet("maxHeight ="),
        )
        val panel = stripComments(
            File("src/main/java/com/paneplay/ui/glass/BottomPanel.kt").readText(),
        )
        assertTrue(
            "BottomPanel 的自适应档要能收上限（heightIn(max = maxHeight ?: …)）",
            panel.hasSnippet("Modifier.heightIn(max = maxHeight ?: 560.dp)"),
        )
        assertTrue(
            "内容区的滚动视口**不许写死高度**（写死会把面板传进来的上限架空 → 内容被截在视口外）",
            !panel.hasSnippet("Modifier.heightIn(max = 480.dp)") &&
                panel.hasSnippet("Modifier.heightIn(max = maxHeight ?: 480.dp)"),
        )
        assertTrue(
            "内容超出时必须给**底部渐隐**提示可滚（判据 canScrollForward）",
            panel.hasSnippet("scrollState.canScrollForward") &&
                panel.hasSnippet("Brush.verticalGradient"),
        )
    }

    /**
     * 全仓下拉菜单**只走共用件**：观感（16dp 圆角 + 宽度策略）只写一处。
     *
     * 为什么必须有：8 处各写一遍时改观感要改 8 遍 —— 2026-10-18 之前解码方式正是漏了锚点那一条，
     * 其余 7 处各写各的、没人保证一致。
     */
    @Test
    fun allDropdownMenusGoThroughTheSharedComponent() {
        val offenders = File("src/main/java/com/paneplay")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "AppDropdownMenu.kt" }
            .filter { file ->
                Regex("(^|[^A-Za-z])DropdownMenu\\(").containsMatchIn(stripComments(file.readText()))
            }
            .map { it.name }
            .toList()
        assertTrue(
            "裸 `DropdownMenu(` 只允许出现在共用件里，实测这些文件还在自己建：$offenders",
            offenders.isEmpty(),
        )
        val shared = stripComments(
            File("src/main/java/com/paneplay/ui/AppDropdownMenu.kt").readText(),
        )
        assertTrue(
            "共用件必须钉住圆角与宽度策略（16dp 圆角 + 随内容自适应 + 窄屏上限）",
            shared.hasSnippet("shape = MaterialTheme.shapes.large") &&
                shared.hasSnippet("widthIn(min = MinMenuWidth, max = maxWidth)"),
        )
    }

    /**
     * 下拉菜单的右边距：**只在会贴边时才左移**（用户 2026-10-19 拍板）。
     *
     * 根因：M3 把菜单左边缘对齐触发件、只有溢出才夹紧 —— 「刚好放得下」那一档会右边缘压屏幕边
     * （倍速菜单贴边，而同一套的 ⋮ 菜单因溢出被夹紧反而有边距）。位移量是纯函数 `menuShiftPx`，
     * 两态由 `AppDropdownMenuShiftTest` 机器判；这里只钉「接线」：量锚点 + 量内容宽 + 用位移量。
     * 反向验证：把 `offset` 改回固定 `-MenuEdgeMargin`（恒移）实测变红。
     */
    @Test
    fun dropdownMenusKeepAScreenEdgeMarginOnlyWhenNeeded() {
        val shared = stripComments(
            File("src/main/java/com/paneplay/ui/AppDropdownMenu.kt").readText(),
        )
        assertTrue(
            "菜单必须走**自定义定位器**：位置在布局前算好，不做「先画出来再测量补偿」" +
                "（那种做法会有首帧跳动与「第一次≠第二次」）",
            shared.hasSnippet("Popup(") &&
                shared.hasSnippet("popupPositionProvider = remember(edgeMarginPx, gapPx)") &&
                shared.hasSnippet(": PopupPositionProvider"),
        )
        assertTrue(
            "两侧都必须留 16dp（M3 贴窗口那档是 0，正是「菜单贴边」的来源）",
            shared.hasSnippet("startAligned.coerceIn(margin, upper)") &&
                shared.hasSnippet("internal val MenuEdgeMargin = 16.dp"),
        )
        assertTrue(
            "候选顺序必须与 M3 一致：start 对齐 → end 对齐 → 贴窗口（只是贴窗口时留边距）",
            shared.hasSnippet("val startAligned =") && !shared.hasSnippet("val endAligned ="),
        )
        assertTrue(
            " 不得退回「测量菜单位置再补位移」：那套已证伪（真机多推 16dp、两次位置不同）",
            !shared.hasSnippet("positionOnScreen") && !shared.hasSnippet("menuShiftPx"),
        )
        assertTrue(
            "进场动画只能改**绘制层**（graphicsLayer 的位移）：用 AnimatedVisibility 之类" +
                "会改变「是否参与布局」，首帧 Popup 量到的尺寸就不是最终尺寸 → 位置被重算一次" +
                "（真机 2026-10-20 报「边框跳动」）",
            !shared.hasSnippet("AnimatedVisibility") &&
                shared.hasSnippet("updateTransition(expandedState") &&
                shared.hasSnippet("translationY = -shiftPx"),
        )
        assertTrue(
            "不许给整层再加**展开方向**的 alpha 淡入（用户 2026-11-10 拍板「新甲」）：容器底与页面底只差 " +
                "12/255，整层淡到 0.6 时卡片本体看不见、投影却先被读到 —— 观感就是「影子先立起来、卡片后" +
                "长出来」，落定那一下影子还会突然变实。卡片必须第一帧就是实色",
            !shared.hasSnippet("this.alpha = alpha"),
        )
        assertTrue(
            "整层 alpha 只能来自「展开 snap、收回 exitSpec」那条动画（用户 2026-11-11：「收起按以前的来」）。" +
                "展开若也走 fadeSpec，报障会原样回来；收回若不给淡出，就会变成盯着一条越缩越细的实心卡片",
            shared.hasSnippet("this.alpha = layerAlpha") &&
                shared.hasSnippet("if (targetState) snap() else exitSpec"),
        )
        assertTrue(
            " 不得再动**缩放**：带阴影的卡片缩放时阴影逐帧重算，边框会闪" +
                "（真机 2026-10-20 实测：关掉系统动画就不闪）",
            !shared.hasSnippet("scaleX =") && !shared.hasSnippet("MenuClosedScale"),
        )
        assertTrue(
            "展开必须是**卡片真长高**（用户选定方案 B）：外层定高盒子把 Popup 撑住、内层卡片高度做动画，" +
                "这样圆角与阴影全程跟着卡片，而窗口尺寸恒定、定位不会被每帧重算",
            shared.hasSnippet("SubcomposeLayout") &&
                shared.hasSnippet("fullHeightPx * reveal") &&
                shared.hasSnippet("internal class MenuPlacement") &&
                !shared.hasSnippet("clipRect("),
        )
    }

    /**
     * 「关于」里必须显示**内部版本号**（短提交 + 提交时间）。
     *
     * 排障时「你装的是哪个包」只能靠这个答 —— 之前靠包文件时间戳推断，来回确认三轮都没落地
     * （用户明确要求加这一行）。字段必须由构建脚本注入，不是手写死字符串。
     */
    @Test
    fun aboutShowsTheInternalBuildId() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "版本行必须拼上 BuildConfig 里的内部版本号",
            settings.hasSnippet("BuildConfig.GIT_HASH") && settings.hasSnippet("BuildConfig.GIT_TIME"),
        )
        val gradle = File("build.gradle.kts").readText()
        assertTrue(
            "内部版本号必须由构建脚本注入（手写死字符串就失去「区分包」的意义）",
            gradle.hasSnippet("buildConfigField(\"String\", \"GIT_HASH\"") &&
                gradle.hasSnippet("buildConfigField(\"String\", \"GIT_TIME\""),
        )
        // 构建时刻：提交号随提交固定，只认它的话「未提交的两次出包」版本行完全相同 ——
        // 当初加内部版本号就是为了分清装的是哪个包（旧会话 session-ca92f34f 的起因），
        // 所以必须另有一段构建时刻，并出现在版本行上。
        assertTrue(
            "构建时刻必须由**执行阶段**的 generateBuildStamp 写进字符串资源，且时区固定 Asia/Shanghai（用户 2026-12-01）；" +
                "不许放回 buildConfigField（配置缓存会把它冻在配置阶段，" +
                "2026-11-16 实测 04:57 出的包写着 03:14）",
            gradle.hasSnippet("tasks.register(\"generateBuildStamp\")") &&
                gradle.hasSnippet("outputs.upToDateWhen { false }") &&
                gradle.hasSnippet("providers.gradleProperty(\"buildStamp\")") &&
                gradle.hasSnippet("LocalDateTime.now(ZoneId.of(\"Asia/Shanghai\"))") &&
                gradle.hasSnippet("res.srcDir(File(layout.buildDirectory.get().asFile, \"generated/buildStampRes\"))") &&
                !gradle.hasSnippet("buildConfigField(\"String\", \"BUILD_STAMP\""),
        )
        assertTrue(
            "版本行必须把构建时刻拼上去（读 R.string.build_stamp，否则关于页仍看不出装的是哪一个包）",
            settings.hasSnippet("stringResource(R.string.build_stamp)") && settings.hasSnippet("stampSuffix"),
        )
    }

    /**
     * 菜单动效档位：设置页可切、宿主下发、全仓 8 处菜单都跟着变。
     *
     * 判据落在这三件编译器管不到的事上：① 宿主真的把档位 provide 给 `LocalMenuMotion`
     * （否则设置改了但菜单不跟着变）；② 设置页那行真的把选择回调出去并写进 prefs；
     * ③ 退场时长 = 展开 × 0.6（用户拍板 3A，防止 920ms 展开配 920ms 收回）。
     */
    @Test
    fun menuMotionIsASettingThatReachesEveryMenu() {
        val main = stripComments(File("src/main/java/com/paneplay/MainActivity.kt").readText())
        val menu = stripComments(
            File("src/main/java/com/paneplay/ui/AppDropdownMenu.kt").readText(),
        )
        assertTrue(
            "菜单必须**直接读** MenuMotionState.current：CompositionLocal 的默认值只求值一次并缓存，" +
                "改了设置菜单拿到的还是旧档位（真机 2026-10-22 报「切换没用」）",
            menu.hasSnippet("val motion = MenuMotionState.current") &&
                !menu.hasSnippet("LocalMenuMotion.current"),
        )
        assertTrue(
            "高度必须**每次展开只量一次**：动画期间不得写状态（真机 2026-10-23 录屏实测" +
                "「内容每约 280ms 掉一帧」＝写状态→重组→再测量打转，画出空卡片）；" +
                "且**绝不清零**（清零那一帧 Popup 窗口塌成 0 高，连续开关必闪）",
            menu.hasSnippet("if (pendingMeasure && h > 0)") &&
                menu.hasSnippet("LaunchedEffect(expanded) { if (expanded) pendingMeasure = true }") &&
                // 写入必须包在 pendingMeasure 里（每次展开最多一次），且绝不清零
                menu.hasSnippet("pendingMeasure = false") &&
                !menu.hasSnippet("fullHeightPx = 0"),
        )
        assertTrue(
            "Popup 不能靠 `currentState/targetState` 决定存活：中途打断时两者同时为 false，" +
                "Popup 会被当场销毁又重建（窗口空白一帧）。必须自己记 keepAlive，等收回动画归零才销毁",
            menu.hasSnippet("var keepAlive by remember { mutableStateOf(expanded) }") &&
                menu.hasSnippet("reveal <= 0.001f") &&
                !menu.hasSnippet("if (!expandedState.currentState && !expandedState.targetState) return"),
        )
        assertTrue(
            "收回时 alpha 不得抢跑：必须跟缩回同一条规格，否则 80ms 就淡没了、看不到高度在缩",
            menu.hasSnippet("if (targetState) fadeSpec else exitSpec"),
        )
        assertTrue(
            "宿主必须把档位下发到菜单侧（8 处调用点才不用各自传参）。" +
                "走 MenuMotionState 而不是 CompositionLocalProvider：后者要在主题外再包一层 lambda，" +
                "会撞 SettingsOverlayPlacementTest 的「前缀未闭合块数」判据（那枚门守的是真机报过的" +
                "「项目库页打不开设置」）",
            main.hasSnippet("MenuMotionState.current = menuMotion") &&
                main.hasSnippet("MenuMotionState.current = chosen"),
        )
        assertTrue(
            "改档必须落盘（否则重启就回落默认）",
            main.hasSnippet("MenuMotion.PREF_KEY") && main.hasSnippet("putString("),
        )
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页必须能用（那一行存在且有单选圈）",
            settings.hasSnippet("菜单动效") &&
                settings.hasSnippet("com.paneplay.ui.MenuMotion.entries") &&
                settings.hasSnippet("onSelect = onMenuMotionChange"),
        )
        val motion = stripComments(
            File("src/main/java/com/paneplay/ui/MenuMotion.kt").readText(),
        )
        assertTrue(
            "收回：标准档 0.7×（参考 App 实测），其余 0.6×（用户拍板 3A）",
            motion.hasSnippet("(enterMs * 7) / 10") && motion.hasSnippet("(enterMs * 6) / 10"),
        )
        assertTrue(
            "档位必须覆盖 4 效果 × 640ms + 标准 420ms + 关闭，且**不再有 920ms**（被 420 替掉）",
            listOf("两段式 · 640ms", "落位 · 640ms", "滑入 · 640ms", "逐项浮现 · 640ms",
                "标准 · 420ms", "关闭（瞬开）").all { motion.contains(it) } &&
                !motion.hasSnippet("920"),
        )
        assertTrue(
            "默认档必须是标准 420ms（参考 App 的原样）",
            motion.hasSnippet("val DEFAULT = STANDARD_420"),
        )
    }

    /** 「返回预测」独立成卡：不再混在播放器手势那一串开关里（用户 2026-10-18 拍板）。 */
    @Test
    fun predictiveBackLivesInItsOwnCard() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertFalse(
            "「返回预测」不得再作为 Triple 混进手势开关列表",
            settings.hasSnippet("Triple(\"返回预测\""),
        )
        assertTrue(
            "它必须单独渲染成一行只含自己的段（四角全圆的小卡）",
            settings.hasSnippet("\"返回预测\",") &&
                settings.indexOf("\"返回预测\",") > settings.indexOf("SettingsSegment(index = 0, count = 1) {"),
        )
    }

    @Test
    fun versionValueGetsItsOwnLine() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "版本行必须是上下两行的专用版式（VersionRow），不再借用 DiagnosticRow",
            settings.hasSnippet("private fun VersionRow(") && settings.hasSnippet("VersionRow()"),
        )
        assertFalse(
            "版本不许再和标签挤同一行（DiagnosticRow(label = \"版本\") 就是重叠的形态）",
            settings.hasSnippet("DiagnosticRow(label = \"版本\")"),
        )
    }
}
