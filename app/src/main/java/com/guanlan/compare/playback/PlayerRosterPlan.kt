package com.guanlan.compare.playback

/**
 * 播放器槽位重建的**纯决策**。
 *
 * `MainActivity.rebuildPlayersForSlots()` 里混着三段下标算术：新建几个、替换哪些已释放的槽、
 * 哪些槽要挂媒体。它们只依赖「现有数量 / 目标数量 / 已释放下标 / 各播放器的 mediaItemCount」，
 * 与播放器实例本身无关，故收成纯函数以便直测，避免这段易错逻辑继续和 UI 装配纠缠。
 *
 * 约定：数组下标即视频身份号（全仓依赖 `index == 身份号` 的对齐，不能摘除中间槽），
 * 所以这里只产出下标，不创建/释放任何实例。
 */
internal data class PlayerSlotPlan(
    /** 需要新建的播放器个数（追加到尾部）。 */
    val createCount: Int,
    /** 需要换新实例的已释放槽下标（升序去重）。 */
    val replaceIndices: List<Int>,
    /** 需要挂载媒体的槽下标（升序）：新建槽、被替换槽、以及原本 mediaItemCount==0 的槽。 */
    val attachIndices: List<Int>,
)

internal object PlayerRosterPlan {

    /**
     * @param currentSize 现有播放器数
     * @param targetSize 目标槽数（= 已选视频数）
     * @param releasedIndices 当前已 `release()`、需换新实例的下标（见 [releasedPlayerSlots]）
     * @param mediaItemCounts 现有每个播放器的 `mediaItemCount`（已释放的实例仍保留旧值，属预期）
     */
    fun plan(
        currentSize: Int,
        targetSize: Int,
        releasedIndices: List<Int>,
        mediaItemCounts: List<Int>,
    ): PlayerSlotPlan {
        val createCount = (targetSize - currentSize).coerceAtLeast(0)
        val replace = releasedIndices.filter { it in 0 until currentSize }.distinct().sorted()
        // 新建槽（currentSize until targetSize）与被替换槽的实例都是全新的、mediaItemCount==0；
        // 其余槽沿用现有 mediaItemCount，为 0 才需要挂载（避免对已就绪的槽重复 prepare）。
        val attach = (0 until targetSize).filter { index ->
            index >= currentSize ||
                index in replace ||
                (mediaItemCounts.getOrNull(index) ?: 0) == 0
        }
        return PlayerSlotPlan(createCount = createCount, replaceIndices = replace, attachIndices = attach)
    }
}
