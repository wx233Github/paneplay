package com.guanlan.compare.playback

import androidx.media3.exoplayer.ExoPlayer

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
    val players: MutableList<ExoPlayer> get() = _players

    /**
     * 与播放器池同寿命的同步协调器。池变化（新增/释放槽）后由调用方重建并写回这里；
     * 它和 [players] 属同一份「工作区播放运行时」，故一并由本类持有，后续可继续把
     * 创建/释放/挂载回调收进来。
     */
    lateinit var coordinator: PlaybackCoordinator

    /** 整池释放并清空（Activity 销毁时调用；单个槽的释放走各自的 reattach/replace 流程）。 */
    fun releaseAll() {
        _players.forEach { runCatching { it.release() } }
        _players.clear()
    }
}
