package com.example.videocompare.session

/** 一组 A-B 循环区间；激活态（哪组在循环）属界面状态，不持久化，重进会话默认不循环 */
data class LoopRange(val startMs: Long, val endMs: Long)
