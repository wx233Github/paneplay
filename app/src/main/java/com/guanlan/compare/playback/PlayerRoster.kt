package com.guanlan.compare.playback

import androidx.media3.exoplayer.ExoPlayer
import com.guanlan.compare.diagnostics.RuntimeLog

/**
 * 播放器池重建时需要的宿主能力（由 `MainActivity` 实现）。
 *
 * 把「造播放器 / 挂媒体 / 重建协调器与监听器」这些依赖宿主状态的步骤以接口注入，
 * 使 [PlayerRoster] 能独立驱动整个重建流程，而不必反向引用 `MainActivity` 的具体字段。
 */
interface PlayerRosterHost {
    /** 造一个播放器（下标即身份号，供杜比视界信令判定等用）。 */
    fun createPlayer(index: Int): ExoPlayer

    /** 给某个槽的播放器挂上当前媒体并 prepare（缺媒体时由实现自行跳过）。 */
    fun attachMedia(index: Int, player: ExoPlayer)

    /** 池形状已就绪：重建协调器映射、挂监听器、应用激活源、落盘会话。 */
    fun onRosterRebuilt()
}

/**
 * 工作区播放器池的**持有者**。
 *
 * 目标是让「播放器池」从 `MainActivity` 的散落字段收进一个类：后续 `PlaybackCoordinator`
 * 与创建/释放/挂载回调都往这里聚，`MainActivity` 只与它有量的一处交互。
 *
 * 现状（第一批）：只接管池本身的持有与整池释放；`players` 仍以同一个 `MutableList` 暴露，
 * 使既有「按下标 == 身份号」的读写与扩展函数（`MainActivityPlayers.kt`）**行为不变**，
 * 避免一次性位移几十处 `players[...]` 造成不可验证的大改。
 */
internal class PlayerRoster {

    private val _players = mutableListOf<ExoPlayer>()

    /**
     * 播放器池。对调用方保持 `MutableList` 语义（下标 == 视频身份号，中间槽不能摘除），
     * 但真正的持有者是本类 —— 后续把创建/替换/释放收敛到方法时，调用方无需再改。
     */
    val players: List<ExoPlayer> get() = _players

    /**
     * 与播放器池同寿命的同步协调器。池变化（新增/释放槽）后由调用方重建并写回这里；
     * 它和 [players] 属同一份「工作区播放运行时」，故一并由本类持有，后续可继续把
     * 创建/释放/挂载回调收进来。
     */
    lateinit var coordinator: PlaybackCoordinator

    /**
     * 由宿主在初始化时注入（`MainActivity.onCreate` 里 `playerRoster.host = this`）。
     * 必须在任何 [rebuildForSlots] 之前完成注入，否则会抛 `UninitializedPropertyAccessException`。
     */
    lateinit var host: PlayerRosterHost

    /** 整池释放并清空（Activity 销毁时调用；单个槽的释放走各自的 reattach/replace 流程）。 */
    fun releaseAll() {
        _players.forEach { player ->
            runCatching { player.release() }
                .onFailure { RuntimeLog.log("roster:release ${it.javaClass.simpleName}") }
        }
        _players.clear()
    }

    /**
     * 整池重建：先释放现有全部实例，再按 [initialCount] 新建。供「切换解码模式 / 替换单路」这类
     * 需要彻底重来的流程使用（比 [rebuildForSlots] 更彻底，不保留任何旧实例）。
     */
    fun rebuildAll(initialCount: Int, createPlayer: (index: Int) -> ExoPlayer) {
        releaseAll()
        repeat(initialCount) { _players += createPlayer(_players.size) }
    }

    /**
     * 按目标槽数重建播放器池并驱动收尾：新建槽 / 替换已释放槽 / 给缺媒体的槽挂载，
     * 纯决策交给 [PlayerRosterPlan]；随后由 [PlayerRosterHost.onRosterRebuilt] 重建协调器、
     * 挂监听器、应用激活源、落盘。整个「池怎么长 + 收尾」都收在本类，宿主只提供三个钩子。
     */
    fun rebuildForSlots(targetSize: Int) {
        val plan = PlayerRosterPlan.plan(
            currentSize = _players.size,
            targetSize = targetSize,
            releasedIndices = com.guanlan.compare.releasedPlayerSlots(_players),
            mediaItemCounts = _players.map { it.mediaItemCount },
        )
        repeat(plan.createCount) { _players += host.createPlayer(_players.size) }
        plan.replaceIndices.forEach { index -> _players[index] = host.createPlayer(index) }
        plan.attachIndices.forEach { index ->
            _players.getOrNull(index)?.let { player -> host.attachMedia(index, player) }
        }
        host.onRosterRebuilt()
    }
}
