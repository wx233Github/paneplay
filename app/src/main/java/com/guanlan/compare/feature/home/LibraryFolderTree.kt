package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryFolderPath
import com.guanlan.compare.media.library.LibraryVideo

/**
 * 目录树的一个节点。
 *
 * @param path 卷根相对路径（`""` 代表根）。与 `LibraryVideo.folderPath` 同一坐标系，
 *   所以「排除某目录」只要按前缀比对路径，不需要另建一套 id。
 * @param name 显示名（根用 [LibraryFolderPath.ROOT_NAME]）。
 * @param depth 缩进层级（根的直接子节点 = 0）。
 * @param totalCount 本节点**含子孙**的视频数。
 * @param directCount 只算落在本层的视频数。
 * @param videos 落在**本层**的视频（展开时列在子目录之后）。
 */
internal data class FolderTreeNode(
    val path: String,
    val name: String,
    val depth: Int,
    val totalCount: Int,
    val directCount: Int,
    val videos: List<LibraryVideo>,
    val children: List<FolderTreeNode>,
)

/** 树展开后的一行。文件夹行与视频行混在同一个列表里，故用一个密封类型而不是两个列表。 */
internal sealed interface TreeRow {
    val depth: Int

    data class Folder(
        val node: FolderTreeNode,
        val expanded: Boolean,
        override val depth: Int,
    ) : TreeRow

    data class Video(
        val video: LibraryVideo,
        override val depth: Int,
    ) : TreeRow
}

/**
 * 从视频的 `folderPath` **现算**目录树。
 *
 * ## 为什么不落盘树、也不引 Room
 * 路径串自带全部层级信息（`A/B` 的父就是 `A`）。落盘一棵树要多一套失效逻辑（目录被删/改名/换设备），
 * 而每次查询后重建是纯内存操作 —— 几千条的库也就是一次分组 + 一次建树。
 * （参考实现建在它已持久化的 Room `directory` 表上，那是因为它另有「扫描目录」功能要复用那张表。）
 *
 * 无视频的中间层级**照样建出来**：`A/B/c.mp4` 会生成根 → `A` → `A/B` 三级，
 * 否则 `A` 会带着 `directCount = 0` 消失、树断成两截。
 */
internal object LibraryFolderTree {

    fun build(videos: List<LibraryVideo>): List<FolderTreeNode> {
        val root = MutableNode("")
        for (video in videos) {
            var cursor = root
            for (segment in video.folderPath.split('/').filter { it.isNotEmpty() }) {
                cursor = cursor.children.getOrPut(segment) { MutableNode(segment) }
            }
            cursor.videos += video
        }
        return root.children.values
            .sortedBy { it.name.lowercase() }
            .map { it.freeze(depth = 0, parentPath = "") }
    }

    /**
     * 按展开态把树压成可见行序列。
     *
     * 展开的文件夹先列**子文件夹**、再列**本级视频** —— 视频没有可展开的东西，放最后才不会把
     * 下一层目录挤到看不见的地方。视频行的缩进比它所属目录**深一级**。
     */
    fun visibleRows(nodes: List<FolderTreeNode>, expanded: Set<String>): List<TreeRow> = buildList {
        fun walk(node: FolderTreeNode) {
            val isExpanded = node.path in expanded
            add(TreeRow.Folder(node, isExpanded, node.depth))
            if (!isExpanded) return
            node.children.forEach { walk(it) }
            node.videos.forEach { add(TreeRow.Video(it, node.depth + 1)) }
        }
        nodes.forEach { walk(it) }
    }

    /** 树里所有节点的路径（供「展开全部/折叠全部」与门使用）。 */
    fun allPaths(nodes: List<FolderTreeNode>): List<String> = buildList {
        fun walk(node: FolderTreeNode) {
            add(node.path)
            node.children.forEach { walk(it) }
        }
        nodes.forEach { walk(it) }
    }

    private class MutableNode(val name: String) {
        val children = linkedMapOf<String, MutableNode>()
        val videos = mutableListOf<LibraryVideo>()

        /** 冻结成不可变节点；`parentPath` 用来拼出本节点的完整相对路径。 */
        fun freeze(depth: Int, parentPath: String): FolderTreeNode {
            val path = if (parentPath.isEmpty()) name else "$parentPath/$name"
            val frozenChildren = children.values
                .sortedBy { it.name.lowercase() }
                .map { it.freeze(depth + 1, path) }
            val total = videos.size + frozenChildren.sumOf { it.totalCount }
            return FolderTreeNode(
                path = path,
                name = name.ifEmpty { LibraryFolderPath.ROOT_NAME },
                depth = depth,
                totalCount = total,
                directCount = videos.size,
                videos = videos.toList(),
                children = frozenChildren,
            )
        }
    }
}
