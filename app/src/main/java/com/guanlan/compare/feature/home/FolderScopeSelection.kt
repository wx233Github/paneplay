package com.guanlan.compare.feature.home

/**
 * 范围页勾选框的视觉状态。
 *
 * 与 [LibraryScope.matches] 同源：白名单是**前缀语义**（勾了父目录，其下所有子目录都在范围内），
 * 所以一行的勾选状态必须能区分「自己勾了」「自己被上级捎带勾上」「子孙里有一部分勾了」。
 */
internal enum class FolderScopeCheckState {
    /** 自己没勾，上级和子孙也都没勾。 */
    OFF,

    /** 自己在勾选集合里。 */
    ON,

    /** 自己被上级目录捎带包含 —— 半选且**不可单独改**（要先取消上级）。 */
    INHERITED,

    /** 子女里有一部分被勾了 —— 半选，点一下等于「勾上整个这一层」。 */
    PARTIAL,
}

/**
 * 范围页「勾选集合」的纯函数运算。
 *
 * 抽出来的原因（用户 2026-10-30 报障）：界面原先用**双向前缀匹配**画勾选框（我或我的子孙在集合里
 * 就显示成已勾），点击却只看「我自己在不在集合里」。于是勾了 `A/B` 之后点父目录 `A`，它只会把 `A`
 * 加进集合（画面几乎无变化），父目录永远取消不了。这里让**显示判据与点击判据共用同一份前缀语义**。
 */
internal object FolderScopeSelection {

    /**
     * 当前该目录的勾选状态。
     *
     * @param path 目录绝对路径（[FolderTreeNode.path]）
     * @param selected 已勾选的目录集合（只存显式勾过的路径，不含被上级捎带的）
     * @param allPaths 树里全部目录路径（判断「子孙里有没有被勾的」）
     */
    fun stateOf(
        path: String,
        selected: Set<String>,
        allPaths: Collection<String>,
    ): FolderScopeCheckState = when {
        path in selected -> FolderScopeCheckState.ON
        // 上级已勾 → 自己被包含，不能单独改
        selected.any { it != path && LibraryScope.matches(path, it) } -> FolderScopeCheckState.INHERITED
        // 子孙里有勾 → 这一层只被部分覆盖
        allPaths.any { it != path && LibraryScope.matches(it, path) && it in selected } ->
            FolderScopeCheckState.PARTIAL
        else -> FolderScopeCheckState.OFF
    }

    /** 该行是否允许用户点（[FolderScopeCheckState.INHERITED] 不行，只能先取消上级）。 */
    fun isToggleable(state: FolderScopeCheckState): Boolean = state != FolderScopeCheckState.INHERITED

    /**
     * 切换勾选。**父目录的第一下就能清掉整棵子树**（原来不能）。
     *
     * - 上级已勾 → 原样返回（该行本来就不可单独改，界面会给提示）；
     * - 子树里**任何一个**目录已在集合里（自己是 `ON`、或子孙被勾过）→ 清掉自己与全部子孙；
     * - 否则 → 勾上自己，并清掉子孙的冗余条目（勾父已含子，子条目留着只会让计数虚高）。
     *
     * @param allPaths 树里全部目录路径（用来求子树；叶子节点传进来就只有它自己）
     */
    fun toggle(path: String, selected: Set<String>, allPaths: Collection<String>): Set<String> {
        if (selected.any { it != path && LibraryScope.matches(path, it) }) return selected
        val subtree = allPaths.filterTo(HashSet()) { LibraryScope.matches(it, path) }
        val alreadyPicked = subtree.any { it in selected }
        return if (alreadyPicked) selected - subtree else (selected - subtree) + path
    }
}
