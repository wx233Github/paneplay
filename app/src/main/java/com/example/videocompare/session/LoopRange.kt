package com.example.videocompare.session

/** 一组 A-B 循环区间；激活态（哪组在循环）属界面状态，不持久化，重进会话默认不循环 */
data class LoopRange(
    val startMs: Long,
    val endMs: Long,
    /** 循环目标：null=整体（同步集合）；某路 sourceId=仅该路循环重定位 */
    val target: String? = null,
    /** 循环备注 */
    val note: String = "",
)
