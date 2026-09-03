package com.example.videocompare.playback

enum class SourceRole(val label: String) {
    REF("参考"),
    UPSCALE("超分"),
    INTERPOLATED("补帧"),
}

object SourceRolePolicy {
    fun defaults(count: Int): List<SourceRole> = List(count.coerceIn(0, 4)) { index ->
        when (index) {
            0 -> SourceRole.REF
            1 -> SourceRole.UPSCALE
            else -> SourceRole.INTERPOLATED
        }
    }

    fun normalize(roles: List<SourceRole>, count: Int): List<SourceRole> {
        val normalized = defaults(count).toMutableList()
        roles.take(normalized.size).forEachIndexed { index, role -> normalized[index] = role }
        val referenceIndex = normalized.indexOfFirst { it == SourceRole.REF }
        if (referenceIndex < 0 && normalized.isNotEmpty()) normalized[0] = SourceRole.REF
        normalized.indices.forEach { index ->
            if (index != normalized.indexOfFirst { it == SourceRole.REF } && normalized[index] == SourceRole.REF) {
                normalized[index] = SourceRole.UPSCALE
            }
        }
        return normalized
    }

    fun assignRole(roles: List<SourceRole>, index: Int, role: SourceRole): List<SourceRole> {
        if (index !in roles.indices) return roles
        val updated = roles.toMutableList()
        if (role == SourceRole.REF) {
            updated.indices.forEach { other ->
                if (other != index && updated[other] == SourceRole.REF) updated[other] = SourceRole.UPSCALE
            }
        }
        updated[index] = role
        if (updated.none { it == SourceRole.REF }) {
            val replacement = updated.indices.firstOrNull { it != index }
            if (replacement != null) updated[replacement] = SourceRole.REF
        }
        return updated
    }
}
