package com.example.videocompare.selection

object VideoSelection {
    val acceptedMimeTypes: Array<String> = arrayOf("*/*")
    fun canStartComparison(videoCount: Int): Boolean = videoCount >= 2

    fun <T> limitForComparison(videos: List<T>): List<T> = videos.take(4)
}
