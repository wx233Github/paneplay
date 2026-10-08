package com.guanlan.compare.feature.home

/** 视频库页里系统返回该做什么。 */
internal enum class LibraryBackAction { EXIT_FOLDER, NONE }

/**
 * 系统返回在视频库页的分派（纯函数：优先级表逐条可判，不必靠真机试）。
 *
 * 两条判据：
 * ① **文件夹下钻态**下返回 = 退回文件夹总览，**不是退出 App**（真机报障：在文件夹里按返回直接回了桌面）；
 * ② **搜索态优先**：搜索框还开着时返回先清词关框（那枚 `BackHandler` 在 `HomeScreen`）。
 *    两条同时成立时这里必须让位，否则「在文件夹里搜东西 → 返回」会一步退回总览、
 *    把搜索词留在框里（框还开着、列表却已经不按它过滤了）。
 */
internal fun libraryBackAction(
    openedFolderPath: String?,
    searchActive: Boolean,
): LibraryBackAction = if (openedFolderPath != null && !searchActive) {
    LibraryBackAction.EXIT_FOLDER
} else {
    LibraryBackAction.NONE
}
