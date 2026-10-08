package com.guanlan.compare.session

import com.guanlan.compare.media.library.LibraryVideo
import java.util.Base64

/** 收藏项的种类。参考实现有 6 种（含远程），我们不联网，只留这两种。 */
enum class FavoriteKind {
    /** 用户自己建的收藏夹（容器）。 */
    FOLDER,

    /** 收藏的一个视频。 */
    VIDEO,
}

/**
 * 一条收藏。
 *
 * 只存**六个字段**：目标身份、容器关系、显示名与加入时间。
 * URI / 体积 / 日期 / 时长一律**不落盘** —— 渲染时按 [targetKey] 从视频库里取现成的
 * （`LibraryVideo` 的字段全来自一次 MediaStore 游标）。
 *
 * 这样做的直接好处：参考实现那套 `updateLocalVideoTarget(oldUri, newUri, …)` 事后补救
 * 在我们这里**设计上就不存在** —— 系统重扫换了 URI，只要路径没变就还能对上。
 *
 * ponytail: 不做「收藏库里的文件夹」（参考实现有 `LOCAL_FOLDER`）—— 我们的选择态目前只选视频，
 * 加它要在文件夹行上另开长按入口并接跨页导航；要做时再加一种 [FavoriteKind]。
 */
data class FavoriteItem(
    val id: Long,
    /** 所属收藏夹；null = 收藏夹根级。 */
    val parentId: Long? = null,
    val kind: FavoriteKind,
    /**
     * 目标身份：视频用 [favoriteKeyOf]，收藏夹留空（它自身就是容器，没有外部目标）。
     * 同一个 [targetKey] 的视频只会存在一条（[FavoriteLibrary.add] 幂等）。
     */
    val targetKey: String = "",
    val title: String,
    val addedAtMs: Long,
)

/**
 * 视频的收藏身份。**唯一实现** —— 加入收藏与判定失联必须走同一个函数，
 * 否则两边口径一偏，整个收藏列表会集体误判成「找不到」。
 *
 * 取绝对路径（`_data`）而不是 MediaStore URI：URI 里的 `_ID` 系统重扫后会变，路径不会。
 * 取不到路径的行回落 URI，仍自洽（两边都用这个函数算）。
 */
fun favoriteKeyOf(video: LibraryVideo): String = video.filePath ?: video.uri.toString()

/**
 * 收藏的纯逻辑（不碰 `SharedPreferences`），门 `FavoriteLibraryTest` 直接判。
 *
 * 与 `RecentVideoLibrary` 的取向不同：收藏是**用户显式标记的资料**，**不设上限、不截断**
 * （最近播放是入口，截断到 30 条；拿它当参考会把用户的收藏悄悄吃掉）。
 */
object FavoriteLibrary {
    /** 这个视频是否已被收藏。 */
    fun isFavorite(items: List<FavoriteItem>, targetKey: String): Boolean =
        items.any { it.kind == FavoriteKind.VIDEO && it.targetKey == targetKey }

    /**
     * 下一个可用 id。
     *
     * 不设独立计数器：直接从现有最大值推。删除后允许复用 id 是安全的 —— [remove] 会把
     * 子孙一并删除，不会留下指向旧 id 的 `parentId`；[move] 也拒绝不存在的目标夹（见其 KDoc）。
     */
    fun nextId(items: List<FavoriteItem>): Long = (items.maxOfOrNull { it.id } ?: 0L) + 1L

    /** 加入收藏；同一 [FavoriteItem.targetKey] 的视频已存在时**原样返回**（幂等，不产生重复行）。 */
    fun add(items: List<FavoriteItem>, item: FavoriteItem): List<FavoriteItem> =
        if (item.kind == FavoriteKind.VIDEO && isFavorite(items, item.targetKey)) items else items + item

    /** 某个容器下的直接子项：收藏夹在前、视频在后，各自按加入时间倒序（新加的在上）。 */
    fun children(items: List<FavoriteItem>, parentId: Long?): List<FavoriteItem> =
        items.filter { it.parentId == parentId }
            .sortedWith(compareBy({ it.kind != FavoriteKind.FOLDER }, { -it.addedAtMs }))

    /** 这些收藏夹的全部子孙 id（不含自身）。 */
    fun descendantIds(items: List<FavoriteItem>, rootIds: Set<Long>): Set<Long> {
        val found = mutableSetOf<Long>()
        var frontier = rootIds
        while (frontier.isNotEmpty()) {
            val next = items.filter { it.parentId in frontier }.map { it.id }.toSet() - found
            found += next
            frontier = next
        }
        return found
    }

    /** 删除这些 id **及其全部子孙**：收藏夹被删时里面的东西不能变成孤儿。 */
    fun remove(items: List<FavoriteItem>, ids: Set<Long>): List<FavoriteItem> {
        val doomed = ids + descendantIds(items, ids)
        return items.filterNot { it.id in doomed }
    }

    /**
     * 移动到 [parentId] 下（null = 移到根级）。
     *
     * 三处拒绝，都返回**原列表**（不是抛异常，也不是部分移动）：
     * ① 目标不是已存在的收藏夹；② 目标是被移动项自身；③ 目标是被移动项的子孙。
     * ②③ 会让那棵子树从树上脱落、在界面上再也点不到 —— 所以宁可不动。
     */
    fun move(items: List<FavoriteItem>, ids: Set<Long>, parentId: Long?): List<FavoriteItem> {
        if (parentId != null) {
            val target = items.firstOrNull { it.id == parentId && it.kind == FavoriteKind.FOLDER }
                ?: return items
            if (target.id in ids || target.id in descendantIds(items, ids)) return items
        }
        return items.map { if (it.id in ids) it.copy(parentId = parentId) else it }
    }

    /**
     * 面包屑：从根到 [id] 的祖先链（不含自身）。
     *
     * `guard` 是给坏存档兜底的：`parentId` 万一成环，这里必须能停下来而不是死循环。
     */
    fun ancestors(items: List<FavoriteItem>, id: Long): List<FavoriteItem> {
        val byId = items.associateBy { it.id }
        val chain = mutableListOf<FavoriteItem>()
        var current = byId[id]?.parentId
        var guard = 0
        while (current != null && guard++ < items.size) {
            val node = byId[current] ?: break
            chain += node
            current = node.parentId
        }
        return chain.reversed()
    }

    /** 目标已不在库里的视频收藏 id（失联）。[knownKeys] 由调用方用 [favoriteKeyOf] 算同一套键。 */
    fun lostVideoIds(items: List<FavoriteItem>, knownKeys: Set<String>): Set<Long> =
        items.filter { it.kind == FavoriteKind.VIDEO && it.targetKey !in knownKeys }.map { it.id }.toSet()
}

/**
 * 单条收藏的编解码。
 *
 * 形态照 [RecentVideoCodec]：`|` 分隔 + 字符串字段 Base64。
 * **追加式演进**：新字段一律追加末尾、读取侧按 `getOrNull` 兜底，中间插字段会让已存记录整体错位。
 */
object FavoriteCodec {
    fun encode(item: FavoriteItem): String = listOf(
        item.id.toString(),
        // 根级 parentId 存 -1（不用空串：`split` 后空串与「字段缺失」难区分）
        (item.parentId ?: -1L).toString(),
        item.kind.name,
        item.title.encodeField(),
        item.targetKey.encodeField(),
        item.addedAtMs.toString(),
    ).joinToString("|")

    /** 坏数据返回 null 由调用方丢弃（与 `RecentVideoStore.loadAll` 同一处理）。 */
    fun decode(raw: String): FavoriteItem? {
        val parts = raw.split("|")
        if (parts.size < 6) return null
        return runCatching {
            FavoriteItem(
                id = parts[0].toLong(),
                parentId = parts[1].toLong().takeIf { it >= 0L },
                kind = FavoriteKind.valueOf(parts[2]),
                title = parts[3].decodeField(),
                targetKey = parts[4].decodeField(),
                addedAtMs = parts[5].toLong(),
            )
        }.getOrNull()
    }

    private fun String.encodeField(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray())
    private fun String.decodeField(): String = String(Base64.getUrlDecoder().decode(this))
}
