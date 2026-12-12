package com.paneplay.feature.home

import android.content.SharedPreferences
import com.paneplay.media.library.VideoSort

/**
 * 视频库的排列方式（**布局**）。缺省**列表**（用户口径：默认以列表显示，样式照视频列表截图）。
 *
 * 按枚举 `name` 存。**文件夹与视频各一个键**（见 [LibraryUiPreferences]）：参考实现的快捷设置里
 * 布局就是两套（文件夹一套、视频一套），合成一个键会让「文件夹想用网格、视频想用列表」表达不出来。
 */

/**
 * 实际生效的布局 —— **树形目录下强制列表**。
 *
 * 树形行里带缩进与展开箭头，网格铺不下这个层级。**不改用户存下来的偏好**：
 * 切回平铺/文件夹时他原来的网格选择还在（所以这是「生效值」而不是「落盘值」）。
 */
internal fun resolvedViewMode(
    contentMode: LibraryContentMode,
    viewMode: LibraryViewMode,
): LibraryViewMode =
    if (contentMode == LibraryContentMode.FOLDER_TREE) LibraryViewMode.LIST else viewMode

enum class LibraryViewMode(
    val label: String
) {
    LIST("列表"),
    GRID("网格"),
    ;

    companion object {
        val DEFAULT = LIST

        fun fromStoredValue(raw: String?): LibraryViewMode = entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * 列表行**副标题的排版**（2026-12-13 用户要求两版并存、真机实测后再定稿）。
 *
 * 两版都把分隔符 `·` 去掉了（折行后点号像正文续行），差别在**怎么分段**：
 * - [GROUPED]（方案 E）：固定两行 —— 第一行技术参数（分辨率 帧率）、第二行文件信息
 *   （大小 日期 路径）；
 * - [ICON]（方案 H）：一项一枚小图标（无底色无边框），靠图标分段，项多时自动换行。
 *
 * **这是临时选项**：定稿后删掉另一档与本枚举（连同「显示方式」面板里的那一行）。
 */
enum class LibrarySubtitleStyle(
    val label: String
) {
    GROUPED("分组"),
    ICON("图标"),
    ;

    companion object {
        val DEFAULT = GROUPED

        fun fromStoredValue(raw: String?): LibrarySubtitleStyle =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * 视频库的内容组织方式（**浏览模式**）。缺省**视频**（进首页即可看到全部视频）。
 *
 * 与 [LibraryViewMode] **正交**：一个是「怎么分组」，一个是「排成列表还是网格」，
 * 文件夹内部照样能切列表/网格，故不合并成一个枚举（合并会让两态互相覆盖）。
 *
 * 三档沿用参考实现（Only Player）的命名：**视频 / 文件夹 / 树形目录**（用户 2026-11-17 要求对齐；
 * 此前为避开与底栏「视频」tab 重名而叫「平铺」，现按用户口径改回「视频」）。
 */
enum class LibraryContentMode(
    val label: String
) {
    FLAT("视频"),
    FOLDER("文件夹"),
    FOLDER_TREE("树形目录"),
    ;

    companion object {
        val DEFAULT = FLAT

        /** 缺省/未知值一律回落默认（改枚举名会让老设置静默回落，这是既有纪律）。 */
        fun fromStoredValue(raw: String?): LibraryContentMode =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * 列表行/网格格里**显示哪几项**（参考实现 `MediaDisplayFields` 的 7 个 + 我们补的 [DATE] 与 [FRAME_RATE]）。
 *
 * 为什么补 [DATE]：参考实现的 7 个里没有日期，而日期是本库的**现行默认排序**、也是行内副标题的
 * 一半（「大小 · 日期」）。不补的话「缺省＝与既有观感一致」就做不到，升级上来列表会少一截信息。
 *
 * 为什么补 [FRAME_RATE]：判断「补帧/超分后是不是真的变流畅」时帧率是第一读数，
 * 而系统索引里没有它（见 [FRAME_RATE] 的 KDoc），只能按需懒读 —— 故默认关，开了才付这份代价。
 */
enum class LibraryDisplayField(
    val label: String
) {
    THUMBNAIL("缩略图"),
    DURATION("视频时长"),
    SIZE("文件大小"),
    DATE("日期"),
    EXTENSION("扩展名"),
    PATH("文件夹路径"),
    RESOLUTION("分辨率"),
    PROGRESS("播放进度"),

    /**
     * 帧率。**系统索引里通常没有**，见 [com.paneplay.media.library.LibraryVideo.frameRate]：
     * 查询白拿 `CAPTURE_FRAMERATE`，取不到再由可见行懒读容器头（结果进进程级缓存）。
     */
    FRAME_RATE("帧率"),
    ;

    companion object {
        /**
         * 缺省集合 = **与既有行观感完全一致**：缩略图 + 时长角标 + 「大小 · 日期」副标题，
         * 其余四项默认关（新信息按需开，升级上来不改变现有列表长相）。
         */
        val DEFAULT: Set<LibraryDisplayField> = setOf(THUMBNAIL, DURATION, SIZE, DATE)

        /**
         * 解码存储值。
         *
         * `null`（键不存在）与空串**语义不同**：前者回落 [DEFAULT]，后者是「用户把开关全关了」。
         * 这个区分由调用方的 `contains` 判定，故本函数对空串回 `emptySet()`。
         * 不认识的项直接丢弃（改枚举名不会让整份设置回落，只会少一项）。
         */
        fun decode(raw: String?): Set<LibraryDisplayField>? = raw?.let { csv ->
            if (csv.isBlank()) {
                emptySet()
            } else {
                csv.split(',').mapNotNull { name -> entries.firstOrNull { it.name == name } }.toSet()
            }
        }

        /** 按枚举声明顺序编码，保证同集合写出同字符串（便于比对与测试）。 */
        fun encode(fields: Set<LibraryDisplayField>): String =
            entries.filter { it in fields }.joinToString(",") { it.name }
    }
}

/**
 * 视频库的视图设置。
 *
 * **不新建 prefs 文件**：设置一律住 `MainActivity.getPreferences(MODE_PRIVATE)`，与
 * `toolbar_glass_mode` / `panel_glass_mode` / `slider_glass_mode` / `screen_orientation` / `bottom_bar_style` 同源。
 * 独立文件只留给**数据**（`comparison_sessions` / `recent_videos` / `favorites`）—— 设置分家会让
 * 「清空某类数据」与「重置设置」的边界变得说不清。
 *
 * 全部按枚举 `name` 或布尔存，未知值回落缺省（改键名/枚举名会让老设置静默回落，这是既有纪律）。
 */
class LibraryUiPreferences(
    private val preferences: SharedPreferences
) {
    /** 视频的布局。 */
    fun viewMode(): LibraryViewMode =
        LibraryViewMode.fromStoredValue(preferences.getString(KEY_VIEW_MODE, null))

    fun setViewMode(mode: LibraryViewMode) {
        preferences.edit().putString(KEY_VIEW_MODE, mode.name).apply()
    }

    /** 文件夹的布局（与视频那套独立，见 [LibraryViewMode] 的 KDoc）。 */
    fun folderViewMode(): LibraryViewMode =
        LibraryViewMode.fromStoredValue(preferences.getString(KEY_FOLDER_VIEW_MODE, null))

    fun setFolderViewMode(mode: LibraryViewMode) {
        preferences.edit().putString(KEY_FOLDER_VIEW_MODE, mode.name).apply()
    }

    fun contentMode(): LibraryContentMode =
        LibraryContentMode.fromStoredValue(preferences.getString(KEY_CONTENT_MODE, null))

    fun setContentMode(mode: LibraryContentMode) {
        preferences.edit().putString(KEY_CONTENT_MODE, mode.name).apply()
    }

    /** 排序 = 字段 × 方向。两个键各自缺失时各回落各的默认。 */
    fun sort(): VideoSort = VideoSort.fromStored(
        field = preferences.getString(KEY_SORT_FIELD, null),
        ascending = if (preferences.contains(KEY_SORT_ASCENDING)) {
            preferences.getBoolean(KEY_SORT_ASCENDING, false)
        } else {
            null
        },
    )

    fun setSort(sort: VideoSort) {
        preferences.edit()
            .putString(KEY_SORT_FIELD, sort.field.name)
            .putBoolean(KEY_SORT_ASCENDING, sort.ascending)
            .apply()
    }

    /**
     * 行内显示项。
     *
     * 键**不存在** → [LibraryDisplayField.DEFAULT]；键存在（哪怕是空串）→ 按存储值解析，
     * 于是「全关」是可表达的（`contains` 而不是 `getString(...) == null`）。
     */
    fun displayFields(): Set<LibraryDisplayField> =
        if (preferences.contains(KEY_DISPLAY_FIELDS)) {
            LibraryDisplayField.decode(preferences.getString(KEY_DISPLAY_FIELDS, null)).orEmpty()
        } else {
            LibraryDisplayField.DEFAULT
        }

    fun setDisplayFields(fields: Set<LibraryDisplayField>) {
        preferences.edit().putString(KEY_DISPLAY_FIELDS, LibraryDisplayField.encode(fields)).apply()
    }

    /**
     * 副标题排版（[LibrarySubtitleStyle]）。
     *
     * **临时键**：两版并存只为真机实测对比，定稿后连同枚举与设置里那一行一起删。
     * 未知值回落 [LibrarySubtitleStyle.DEFAULT]（改枚举名的既有纪律）。
     */
    fun subtitleStyle(): LibrarySubtitleStyle =
        LibrarySubtitleStyle.fromStoredValue(preferences.getString(KEY_SUBTITLE_STYLE, null))

    fun setSubtitleStyle(style: LibrarySubtitleStyle) {
        preferences.edit().putString(KEY_SUBTITLE_STYLE, style.name).apply()
    }

    /**
     * 「显示范围」：**只**显示这些目录（含子孙）。空集合 = 不限制（默认）。
     *
     * 语义是**过滤**而不是"不扫描"：主源是系统 MediaStore，我们控制不了它的索引范围
     * （见 [LibraryScope] 的 KDoc）。界面文案必须与此一致。
     */
    fun scopeIncluded(): Set<String> =
        LibraryScope.decode(preferences.getString(KEY_SCOPE_INCLUDED, null))

    fun setScopeIncluded(paths: Set<String>) {
        preferences.edit().putString(KEY_SCOPE_INCLUDED, LibraryScope.encode(paths)).apply()
    }

    /** 「管理文件夹」：**排除**这些目录（含子孙）。空集合 = 不排除。 */
    fun scopeExcluded(): Set<String> =
        LibraryScope.decode(preferences.getString(KEY_SCOPE_EXCLUDED, null))

    fun setScopeExcluded(paths: Set<String>) {
        preferences.edit().putString(KEY_SCOPE_EXCLUDED, LibraryScope.encode(paths)).apply()
    }

    /**
     * 是否**索引隐藏项**（`.` 开头的目录与文件）。**缺省 true = 默认显示**。
     *
     * 2026-11-17 用户反转了这条语义：界面上的开关现在叫「隐藏文件/目录」，**打开 = 隐藏**
     * （`checked = !indexHidden`）。数据层保留「是否索引」这一正向含义，界面层负责取反 ——
     * 查询与扫描全程按「要不要包含」判，不必在每一处都做一次反义推理。
     *
     * 为 false 时列表只剩系统媒体库视图里的可见项，零额外查询开销；为 true 时追加查
     * `MediaStore.Files` 的隐藏行，并让文件系统扫描下钻点目录（见 `VideoLibraryQuery`）。
     *
     * 键名带 `_v2`：旧键存的是**反义**（true = 显示隐藏），直接复用会让「之前打开过显示隐藏的用户」
     * 在新语义下变成「打开 = 隐藏」，与本次反转相悖。换键 = 所有用户统一落到新缺省。
     */
    fun indexHidden(): Boolean = preferences.getBoolean(KEY_INDEX_HIDDEN, true)

    fun setIndexHidden(value: Boolean) {
        preferences.edit().putBoolean(KEY_INDEX_HIDDEN, value).apply()
    }

    /**
     * 「忽略 .nomedia 目录」开关。**缺省关 = 不忽略**（对齐 only_player 的
     * `shouldIgnoreNoMediaFiles = false`）。
     *
     * 与 [indexHidden] 是两个独立轴，不合并：合并后用户没法表达「只忽略 .nomedia、
     * 但仍不索引点目录」这一档。
     */
    fun ignoreNoMedia(): Boolean = preferences.getBoolean(KEY_IGNORE_NOMEDIA, false)

    fun setIgnoreNoMedia(value: Boolean) {
        preferences.edit().putBoolean(KEY_IGNORE_NOMEDIA, value).apply()
    }

    companion object {
        const val KEY_VIEW_MODE = "library_view_mode"
        const val KEY_FOLDER_VIEW_MODE = "library_folder_view_mode"
        const val KEY_CONTENT_MODE = "library_content_mode"

        /**
         * 2026-10-07 由单一键 `library_sort`（存 6 档枚举名）拆成「字段 + 方向」两键。
         * 旧键已删：老存档读不到 → 回落「日期 + 降序」，**与旧默认 `DATE_DESC` 等价，观感不变**。
         */
        const val KEY_SORT_FIELD = "library_sort_field"
        const val KEY_SORT_ASCENDING = "library_sort_ascending"

        /** 行内显示项（`LibraryDisplayField` 名字的逗号串；键不存在 = 默认集合）。 */
        const val KEY_DISPLAY_FIELDS = "library_display_fields"

        /** 副标题排版（临时键，见 [LibrarySubtitleStyle]；定稿后删）。 */
        const val KEY_SUBTITLE_STYLE = "library_subtitle_style"

        /** 目录白名单（「显示范围」）与黑名单（「管理文件夹」）：换行分隔的目录路径集合。 */
        const val KEY_SCOPE_INCLUDED = "library_scope_included"
        const val KEY_SCOPE_EXCLUDED = "library_scope_excluded"

        /**
         * 2026-11-17 语义反转（显式显示隐藏 → 默认显示、开关表示隐藏）后**换键**：
         * 旧键 `library_index_hidden` 存的是反义值，复用会让老存档的表现与开关标签相反。
         * 换键的代价是「老用户的选择回到新缺省」，这正是这次语义变更想要的结果。
         */
        const val KEY_INDEX_HIDDEN = "library_index_hidden_v2"

        /**
         * 2026-10-07 由单一键 `library_include_hidden` 拆成隐藏目录两条。
         * 旧键已删：老存档读不到 → 两个开关都回落「关」（默认值），这是拆分的既定代价。
         */
        const val KEY_IGNORE_NOMEDIA = "library_ignore_nomedia"
    }
}
