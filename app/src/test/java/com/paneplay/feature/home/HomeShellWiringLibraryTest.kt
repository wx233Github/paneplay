package com.paneplay.feature.home

import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 视频库：持久化、查询、缩略图、行点击判定、刷新与高亮。
 *
 * 判据与原 `HomeShellWiringTest` 完全一致（拆分说明见 `docs/plans/2026-12-01-test-gate-inventory.md`）。
 */
class HomeShellWiringLibraryTest : HomeShellWiringSupport() {
    @Test
    fun librarySettingsArePersistedAndReadBack() {
        for (writer in listOf("setViewMode", "setContentMode", "setSort", "setIndexHidden", "setIgnoreNoMedia")) {
            assertTrue("视频库设置必须落盘（缺 $writer）", main.contains(writer))
        }
        for (reader in listOf("prefs.viewMode()", "prefs.contentMode()", "prefs.sort()", "prefs.indexHidden()", "prefs.ignoreNoMedia()")) {
            assertTrue("视频库设置必须读回（缺 $reader）", main.contains(reader))
        }
        assertTrue(
            "底栏档位必须读回存档（只写不读等于每次启动都回默认档）",
            main.hasSnippet("BottomBarStyle.fromStoredValue("),
        )
        assertTrue(
            "两个隐藏目录开关改档位后都必须重新查库（只改开关不重查会出现「开关开着、列表没变」）",
            main.hasSnippet("persistLibraryIndexHidden(value)") &&
                main.hasSnippet("persistLibraryIgnoreNoMedia(value)") &&
                main.hasSnippet("refreshLibrary()"),
        )
    }

    @Test
    fun libraryListGoesThroughTheSharedQueryObject() {
        assertTrue(
            "列表排序必须走 `VideoLibraryQuery.sort`（各处自己写比较器会与纯函数门判的口径漂移）",
            library.hasSnippet("VideoLibraryQuery.sort("),
        )
        assertTrue(
            "文件夹模式必须走 `VideoLibraryQuery.groupByFolder`（同一条理由）",
            library.hasSnippet("VideoLibraryQuery.groupByFolder("),
        )
        assertTrue(
            "视频库缩略图必须走系统 `loadThumbnail` 那一份（几百条行走跨进程抓帧会把列表拖死）",
            library.hasSnippet("loadLibraryThumbnail("),
        )
    }

    @Test
    fun thumbnailAttributionUsesUnifiedCache() {
        assertTrue(
            "缩略图缓存已统一为 LibraryThumbnailCache 一份，内存归因只报它；旧的 " +
                "feature.home.ThumbnailCache 已删除，不得再出现。" +
                "实测：$export",
            export.hasSnippet("media.library.LibraryThumbnailCache.byteCount()") &&
                !export.hasSnippet("feature.home.ThumbnailCache.byteCount()"),
        )
    }

    /**
     * 「所有文件访问」这条链路的**接线**门（阶段 12，用户明确要求照参考实现申请重权限）。
     *
     * 编译管不住的六态，每条都对应一个「用户看不出为什么没生效」的症状：
     * ① 声明了权限但没人查 → 扫描恒不跑，列表一行不多（最像「开关坏了」）；
     * ② 扫描不按权限门控 → 没授权时白等几秒只拿到空目录；
     * ③ 结果不与 MediaStore 合流 → 同一文件出现两次；
     * ④ 查询回到主线程 → 几万次 stat 直接 ANR；
     * ⑤ 只在冷启动查一次 → 用户去系统设置给完权限回来，界面毫无变化；
     * ⑥ 界面没有「去授权」出口 → 开关仍然看起来是坏的。
     */
    @Test
    fun allFilesAccessIsDeclaredCheckedAndOfferedToTheUser() {
        assertTrue(
            "manifest 必须声明 MANAGE_EXTERNAL_STORAGE：没有它，API 30+ 上遍历卷根只会得到空目录",
            manifest.hasSnippet("android.permission.MANAGE_EXTERNAL_STORAGE"),
        )
        assertTrue(
            "这是受限权限：必须写 tools:ignore=\"ScopedStorage\" 并留下引入缘由（否则后人会当它是顺手加的）",
            manifest.hasSnippet("tools:ignore=\"ScopedStorage\"") &&
                manifest.hasSnippet("所有文件访问"),
        )
        assertTrue(
            "扫描必须权限门控（没授权就别跑）",
            query.hasSnippet("if (AllFilesAccess.isGranted(context))"),
        )
        assertTrue(
            "「隐藏文件/目录」开关必须**传进扫描**：不传就永远只扫可见目录，开关形同虚设",
            query.hasSnippet("VolumeScanner.scan(context, ignoreNoMedia, indexHidden)"),
        )
        assertTrue(
            "扫描结果必须与 MediaStore 行合流去重（直接相加会让同一文件出现两次）",
            query.hasSnippet("mergeFilesystem(merged, scanned)"),
        )
        assertTrue(
            "查询必须离开主线程：一次全量遍历是几万次 stat，在点击回调里同步跑就是 ANR",
            functionBody(main, "refreshLibrary").hasSnippet("withContext(Dispatchers.IO)"),
        )
        assertTrue(
            "异步结果必须核对代际：期间用户可能又点了刷新、或翻了「隐藏文件/目录」开关",
            functionBody(main, "refreshLibrary").hasSnippet("if (generation != libraryQueryGeneration"),
        )
        assertTrue(
            "授权在系统设置里给、没有 onActivityResult：必须在 onResume 重查并重扫，" +
                "否则用户会看到「给了权限但列表没变化」",
            // 必须判**函数体内的调用**：只判 `main.hasSnippet("syncAllFilesAccess()")` 会被
            // 那句 `private fun syncAllFilesAccess() {` 的定义本身命中 —— 「定义了却没人调用」
            // 正好是这条要防的那一态（反向实验证实过：摘掉 onResume 里的调用，旧写法照样绿）。
            functionBody(main, "onResume").hasSnippet("syncAllFilesAccess()") &&
                main.hasSnippet("private fun syncAllFilesAccess()"),
        )
        // 2026-12-13 用户改口径：这一行由「未授权才出现的入口」改成**常显开关**（方案甲）——
        // 以前授权后整行消失，用户看不到自己授没授、也没法撤销。
        // 三条判据缺一不可：① 媒体库组里真有一行开关；② 开关状态接的是真实授权态（不是写死）；
        // ③ 状态变化真的回调宿主（开/关都只是把用户送到系统设置，Android 没有应用自撤销的 API）。
        val settingsCode = stripComments(File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText())
        assertTrue(
            "设置 → 媒体库组必须有「所有文件访问」开关行",
            settingsCode.hasSnippet("SettingsSwitchRow(") &&
                settingsCode.hasSnippet("\"所有文件访问\""),
        )
        assertTrue(
            "开关必须接真实授权态（写死 true/false 会让用户看到假的开关）",
            settingsCode.hasSnippet("checked = allFilesAccess"),
        )
        assertTrue(
            "开关变化必须回调宿主，且只在状态真的要变时跳转",
            settingsCode.hasSnippet("onChange = { want -> if (want != allFilesAccess) onRequestAllFilesAccess() }"),
        )
        assertTrue(
            "这一行必须常显：不得再挂回「未授权才出现」的分支（授权后消失正是本次要修的问题）",
            !settingsCode.hasSnippet("if (showAllFiles)"),
        )
        assertTrue(
            "宿主必须把回调接上（否则点了没反应）",
            main.hasSnippet("onRequestAllFilesAccess = ::requestAllFilesAccess"),
        )
    }

    /**
     * 冷启动播种（真机报障「进 App 先闪一下空态」的修法）必须**整条接上**：
     * ① 在冷启动路径上读缓存（不是定义了没人调）；② 查询成功后才写回；③ 手上没有数据时
     * `loading` 才为真；④ 界面真的据它分支。
     *
     * 只判 ①② 会漏掉最要命的那一态：宿主给了 `loading`、界面却没用它 —— 编译照样过，
     * 而用户看到的还是空态闪一下。
     */
    @Test
    fun coldStartSeedsTheLibraryFromCacheAndTheSkeletonIsActuallyWired() {
        assertTrue(
            "冷启动必须真的读缓存播种（判 onCreate 体内的调用：只 contains 会被别处的定义命中）",
            functionBody(main, "onCreate").hasSnippet("libraryVideoCache.load()"),
        )
        assertTrue(
            "查询成功才写回缓存（写在失败/被取代的分支里会把坏结果固化）",
            functionBody(main, "refreshLibrary").hasSnippet("libraryVideoCache.save(rows)"),
        )
        assertTrue(
            "只在「一条都没有、且还没成功加载过」时亮骨架：缓存播种出列表之后再闪骨架是倒退；" +
                "把列表删空（乐观移除后库里真的空了）也不算首屏，同样不该再闪骨架",
            functionBody(main, "refreshLibrary")
                .hasSnippet("if (libraryVideos.isEmpty() && !libraryLoaded) libraryLoading = true"),
        )
        assertTrue("状态要过边界", main.hasSnippet("loading = libraryLoading,"))
        assertTrue(
            "界面必须真的据 loading 分支：宿主给了、界面没用 = 空态照旧闪（本条就是防这一态）",
            library.hasSnippet("state.loading && state.videos.isEmpty()"),
        )
    }

    /**
     * 「点一下视频行干什么」的判定**只能有一份实现**（真机回归 32）。
     *
     * 树形那条路曾经自己写了一份 `onClick = { onOpenVideo(row.video) }`、漏了 `selecting`，
     * 表现是「已长按选中一个，再点第二个视频就直接播了」。源码扫描在这里是合适的判据：
     * 编译器管不到「谁复制了这份判定」，只有扫描能钉住「两个渲染器都走共用函数」。
     */
    @Test
    fun theRowClickVerdictHasExactlyOneImplementation() {
        assertTrue(
            "列表/网格必须走共用判定 libraryRowClick",
            stripComments(library).hasSnippet("libraryRowClick(selecting,"),
        )
        assertTrue(
            "树形必须走共用判定 libraryRowClick",
            stripComments(tree).hasSnippet("libraryRowClick(selecting,"),
        )
        assertFalse(
            "树形不得再自己写 onClick = { onOpenVideo(...) } —— 那份实现漏了 selecting，32 就是这么坏的",
            stripComments(tree).hasSnippet("onClick = { onOpenVideo("),
        )
    }

    /**
     * 历史页「上次播放的那一条」用**主题强调色**（用户要求）—— 颜色机器判不出（语义树不含文字颜色），
     * 所以这里钉两件事：哪一条走纯函数 `lastPlayedUri`、以及片名颜色必须按 `highlighted` 分支。
     */
    @Test
    fun theLastPlayedRowIsTintedOnTheVideoPage() {
        val history = stripComments(
            File("src/main/java/com/paneplay/feature/home/HistoryVideoList.kt").readText(),
        )
        val library = stripComments(
            File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
        )
        assertTrue(
            "「上次播放」必须走纯函数 lastPlayedUri（写 first() 会在排序口径变化时指错人）",
            history.hasSnippet("fun lastPlayedUri("),
        )
        assertTrue(
            "强调色标在**视频页**那一条上（2026-10 用户纠正：不是历史页）",
            library.hasSnippet("highlighted = video.uri.toString() == lastPlayedUri") &&
                stripComments(home).hasSnippet("lastPlayedUri = lastPlayedUri(recentVideos)") &&
                library.hasSnippet("MaterialTheme.colorScheme.primary"),
        )
        assertFalse("历史页不再标强调色（判据已搬到视频页）", history.hasSnippet("highlighted"))
    }

    /**
     * **设置页的选择行只有一种形态**（用户 2026-11-12 拍板，原话：
     * 「我要的是当前选中名称显示在功能下面，右边是向右箭头，打开还是时单选圈」）。
     *
     * 挡的是三件各自都编译得过的事：值被放回右端（320dp × 200% 下会把标题挤成省略号）、
     * 右件退回 `▾`（有的转 180°、有的不转，看起来像坏了一半）、选中标记换成对勾（两套语义并存）。
     */
    @Test
    fun theSettingsPagesShareOneSelectionRowGrammar() {
        val settings = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "选择行必须走共用件（否则锚点/圆角/进场动效又会有第二份实现）",
            settings.hasSnippet("private fun <T> SettingsPickerRow(") &&
                settings.hasSnippet("AppDropdownMenu(") &&
                settings.hasSnippet("DropdownMenuItem("),
        )
        assertTrue(
            "当前值必须做副标题（值不回右端）",
            settings.hasSnippet("subtitle = optionLabel(selected)"),
        )
        assertTrue(
            "右件只剩 › 一种（不许再出现 ▾ 图标）",
            settings.hasSnippet("Icons.AutoMirrored.Filled.KeyboardArrowRight") &&
                !settings.hasSnippet("Icons.Filled.ArrowDropDown("),
        )
        assertTrue(
            "菜单里的选中一律单选圈",
            settings.hasSnippet("RadioButton(selected = isSelected, onClick = null)"),
        )
        assertTrue(
            "解码方式仍必须显示当前值、且不许退回分段选择器",
            settings.hasSnippet("options = DecoderMode.entries") &&
                !settings.hasSnippet("ChoiceBlock(mode.label, selected = mode == decoderMode"),
        )
        assertTrue(
            "菜单锚点只包箭头：放进整行会从行的左边缘弹出（用户 2026-10-18 报障）",
            !settings.hasSnippet("Box(Modifier.fillMaxWidth())") &&
                settings.hasSnippet("Box {\n            SettingsRowChevron()"),
        )
    }

    /**
     * 刷新反馈的**接线**：转圈跟着「正在重查」、新增行高亮跟着「内容版本号 + 新增 URI」。
     *
     * 这些都是编译器管不到的：`libraryRefreshing` 置真了却没收、版本号在刷新结束时无条件 +1
     * （内容没变也亮）、高亮挂在 `state.videos` 的实例身份上（探测补帧率也会触发）、
     * 或者「刷新又把整层透明度拉下去」——那正是用户两次报的「闪一下」（方案 D 已撤掉）。
     * 判据落在**行为函数**上：转圈两态与「不推走图标」由 `HomeShellTest` 量，这里只管线接没接。
     */
    @Test
    fun refreshFeedbackIsWiredToTheHostState() {
        val tab = stripComments(library)
        assertTrue(
            "整层淡入那条链必须彻底消失（方案 D：反馈只落在新增行上）",
            !tab.hasSnippet("contentAlpha"),
        )
        assertTrue(
            "层间透明度只剩骨架交接那一档，且只在**离开骨架**时淡（`fromSkeleton` 门控）",
            tab.hasSnippet("if (fromSkeleton) handoffAlpha.animateTo(1f, handoffFadeSpec)"),
        )
        // 高亮**不再靠动画**（2026-11-02 第三次报障后改）：一次性闪光要求用户恰好在那一秒看屏幕，
        // 真机上三次都被读成「有新增却看不见」。现在是「新增行静态着色，直到用户自己滚动列表」。
        val flashMotion = stripComments(
            File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText(),
        )
        assertTrue(
            "新增行必须静态着色（不是一次性闪光）：看不看得见不能取决于用户是不是正好盯着屏幕",
            tab.hasSnippet("newRowFlashAlpha = { NewRowFlashHoldProgress }") &&
                flashMotion.hasSnippet("internal const val NewRowFlashHoldProgress = 0.5f") &&
                !tab.hasSnippet("rowFlash.animateTo("),
        )
        assertTrue(
            "该不该亮必须走纯函数 `shouldFlashNewRows`（待播集合非空 + 屏上能找到行）",
            tab.hasSnippet("if (!shouldFlashNewRows(addedUris, firstNew)) return@LaunchedEffect"),
        )
        // 消费点：用户滚动（两档列表各一条，漏一条就会有一档永远亮着）+ 3 秒兜底 + 按下即收
        // （后两条由 `newRowHighlightIsDismissedByAnyActionOrTimeout` 单独钉）。
        val consumeMarker = "if (currentAddedUris.value.isNotEmpty()) callbacks.onNewRowsShown()"
        assertTrue(
            "用户滚动列表时必须消费掉待播集合（否则着色永远留着、宿主那份也永远清不掉）",
            Regex(Regex.escape(consumeMarker)).findAll(tab).count() >= 2,
        )
        assertTrue(
            "两档列表都要接上消费（只写一档的话切到另一档就不清）",
            tab.hasSnippet("overviewListState.firstVisibleItemScrollOffset") &&
                tab.hasSnippet("overviewGridState.firstVisibleItemScrollOffset"),
        )
        assertTrue(
            "高亮要真的画到行与格上（漏传就是「参数写了、屏幕上什么都没有」）",
            tab.hasSnippet("flash = if (video.uri.toString() in newUris) newRowFlashAlpha else null") &&
                tab.hasSnippet("Modifier.newRowFlash(MaterialTheme.colorScheme.primary, flash)"),
        )
        assertTrue(
            "触发键是**待播的新增集合本身**：宿主只在真有新增时覆盖、只有这一层消费后清空，空重查抹不掉",
            tab.hasSnippet("LaunchedEffect(addedUris)"),
        )

        // 必须判在 refreshLibrary 的**函数体**里：`libraryRefreshing = false` 在「未授权」
        // 那一支也有一份，整文件判会被它满足 —— 实测把成功路径那句删掉，整文件断言照样绿。
        val refresh = functionBody(stripComments(main), "refreshLibrary")
        assertTrue(
            "刷新开始要亮转圈（列表已在屏上、且这次是真·用户刷新时）：" +
                "删除/撤销后的静默对账传 showIndicator = false，不该在「已经删完了」之后再亮一次转圈",
            refresh.hasSnippet("libraryRefreshing = showIndicator && libraryVideos.isNotEmpty()"),
        )
        assertTrue(
            "刷新结束要收转圈（漏了就是一直转）",
            refresh.hasSnippet("libraryRefreshing = false"),
        )
        assertTrue(
            "待播的新增只能被「真有新增」的重查覆盖：按每次查询覆盖时，紧跟其后的空重查会在列表页" +
                "第一次组合之前把它抹掉，冷启动于是永远不亮（真机 2026-11-02 两次报障）",
            refresh.hasSnippet("if (diff.added.isNotEmpty()) libraryAddedUris = diff.added"),
        )
        assertTrue(
            "清空待播集合只能由界面消费触发",
            stripComments(main).hasSnippet("onNewRowsShown = {") &&
                stripComments(main).hasSnippet("libraryAddedUris = emptySet()"),
        )
        // `libraryRefreshing = false` 在「未授权」那一支也有一份，`contains` 判不出
        // 「成功路径忘了收」这一态（实测：删掉成功路径那句，整函数断言照样绿）。
        // 故判**位置**：取最后一处（成功路径那句在 `libraryLoaded = true` 之后），
        // 删掉它之后 `lastIndexOf` 落到未授权那处、位置比 `libraryLoaded = true` 靠前 → 红。
        assertTrue(
            "转圈必须在**成功路径**上收（只写在未授权分支 = 刷新完一直转）",
            refresh.lastIndexOf("libraryRefreshing = false") > refresh.indexOf("libraryLoaded = true"),
        )
        assertTrue(
            "版本号只在内容**真的变了**时 +1（无条件 +1 = 内容没变也亮一次）",
            refresh.hasSnippet("if (diff.changed) libraryContentRevision++"),
        )
        assertTrue(
            "新增 URI 必须由宿主算好下发（界面拿不到「上一次的列表」，两处各算必然漂）",
            refresh.hasSnippet("val diff = diffLibraryRows(previous, rows)") &&
                refresh.hasSnippet("libraryAddedUris = diff.added"),
        )
        assertTrue(
            "新增 URI 必须**早于**版本号自增（版本号是界面的触发键，自增那一刻就该读到这份集合）",
            refresh.indexOf("libraryAddedUris = diff.added") < refresh.indexOf("if (diff.changed) libraryContentRevision++"),
        )
    }

    /** 帧率显示项：懒读必须挂在**行**上（只对可见行）、结果必须进缓存。 */
    @Test
    fun frameRateIsProbedLazilyPerVisibleRowThroughTheCache() {
        val tab = stripComments(library)
        assertTrue(
            "帧率懒读必须在行里触发（LazyColumn 只组合可见行 = 只对可见行付这份代价）",
            tab.hasSnippet("loadLibraryFrameRate(context, video.uri, video.filePath)"),
        )
        assertTrue(
            "只在用户开了「帧率」显示项时才读（否则每行都白开一次容器）",
            tab.hasSnippet("val wantsFrameRate = LibraryDisplayField.FRAME_RATE in fields"),
        )
        assertTrue(
            "查询必须白拿 CAPTURE_FRAMERATE（能拿到就不用开容器）",
            stripComments(query).hasSnippet("add(MediaStore.MediaColumns.CAPTURE_FRAMERATE)"),
        )
    }

    /**
     * 转圈**最短可见 500ms** 的接线。
     *
     * 两态（快查询要补、慢查询不补）由 `RefreshMotionTest` 量；这里只判「宿主真的用了它，
     * 且延迟后复核代际」—— 少了复核，期间又发起一次刷新时，旧的那次会把新的转圈关掉。
     */
    @Test
    fun refreshIndicatorHoldsForAMinimumVisibleDuration() {
        val body = functionBody(stripComments(main), "refreshLibrary")
        assertTrue(
            "必须按「已用时长」补足最短可见时长，而不是恒 delay(500)（慢库上白等半秒）",
            body.hasSnippet("refreshIndicatorRemainingMs("),
        )
        assertTrue(
            "补足时长必须真的延迟，且延迟后**复核代际**再关转圈",
            body.hasSnippet("if (holdMs > 0) delay(holdMs)") &&
                body.hasSnippet("if (generation == libraryQueryGeneration) libraryRefreshing = false"),
        )
    }

    /** 视频行增删要有动画：新增那一行自己淡入，而不是整块换掉（用户 2026-10-18 报「硬插入」）。 */
    @Test
    fun videoRowsAnimateTheirInsertion() {
        val code = stripComments(library)
        assertTrue(
            "列表与网格的 item 都要挂 `animateItem`（只挂一处的话另一种视图下新增行仍是硬插入）",
            Regex("Modifier\\.animateItem\\(\\)").findAll(code).count() >= 2,
        )
        assertTrue(
            "减动效时不挂（常驻位移动画会让首帧测量与增删多跑一段）",
            code.hasSnippet("val reducedMotion = rememberReducedMotion()") &&
                code.hasSnippet("if (reducedMotion) Modifier else Modifier.animateItem()"),
        )
    }

    /**
     * **刷新只能走下拉**（2026-11-02 用户拍板）：⋮ 菜单里不再有「刷新」，顶栏不再有转圈。
     *
     * 两处都删干净才算数：只删菜单、留着转圈，用户会看到「自动重查时顶栏在转」而不知道该下拉；
     * 只删转圈、留着菜单，则同一件事有两个入口。
     */
    @Test
    fun refreshingOnlyHappensByPullingDown() {
        val library = stripComments(
            File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
        )
        assertFalse(
            "⋮ 菜单里不许再有「刷新」（下拉才是唯一入口）",
            library.hasSnippet("Text(\"刷新\")"),
        )
        assertTrue(
            "库页内容必须包在 PullToRefreshBox 里，且指示器只在**手势**触发时亮",
            library.hasSnippet("PullToRefreshBox(") &&
                library.hasSnippet("isRefreshing = gestureRefresh && state.refreshing") &&
                library.hasSnippet("gestureRefresh = true"),
        )
        assertFalse(
            "顶栏不许再画刷新转圈（与下拉指示器会同时转，读起来像两件事）",
            home.hasSnippet("refreshing = activeTab == HomeTab.VIDEOS") ||
                home.hasSnippet("\"正在刷新\""),
        )
    }

    /**
     * **版本号必须上下两行**（2026-11-02 用户报「版本号文字重叠了」）。
     *
     * 值与标签同处一行时，不带权重的等宽长串会先按自身宽度量走，把 `weight(1f)` 的标签
     * 挤成只剩一个字、值再自己折行。改成上下两行后两者互不争宽。
     */

    /**
     * **着色最多留 3 秒、有别的操作就收**（2026-11-03 用户拍板）。
     *
     * 改前只认「用户滚动」：打开后什么都不做就一直泛着底色，读起来像选中态。
     * 两页（视频库 / 收藏）必须**同一套**收起口径：按下即收（不等动作做完）+ 3 秒兜底。
     */
    @Test
    fun newRowHighlightIsDismissedByAnyActionOrTimeout() {
        val library = stripComments(
            File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
        )
        val favorites = stripComments(
            File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText(),
        )
        val motion = stripComments(
            File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText(),
        )
        assertTrue(
            "3 秒收起必须是共享常量（两页各写一个数字迟早漂移）",
            motion.hasSnippet("internal const val NewRowHighlightTimeoutMs = 3_000L"),
        )
        listOf("VideoLibraryTab.kt" to library, "FavoritesTab.kt" to favorites).forEach { (name, code) ->
            assertTrue(
                "$name 的着色必须 3 秒后自动收起（delay(NewRowHighlightTimeoutMs)）",
                code.hasSnippet("delay(NewRowHighlightTimeoutMs)"),
            )
            assertTrue(
                "$name 的着色必须「有别的操作就收」：按下即收，用 Initial 段只观察不消费",
                code.hasSnippet("PointerEventPass.Initial") &&
                    code.hasSnippet("event.type == PointerEventType.Press"),
            )
        }
    }
}
