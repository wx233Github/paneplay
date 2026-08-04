package com.example.videocompare.analysis

object AnalysisTarget {
    fun resolve(referenceSource: String, requested: String?, available: List<String>): String? {
        val candidates = available.filter { it != referenceSource }
        return requested?.takeIf { it in candidates } ?: candidates.firstOrNull()
    }
}
