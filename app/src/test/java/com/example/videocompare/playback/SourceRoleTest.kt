package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceRoleTest {
    @Test
    fun assigningNonReferenceRoleKeepsExactlyOneReference() {
        val roles = SourceRolePolicy.assignRole(
            listOf(SourceRole.REF, SourceRole.UPSCALE, SourceRole.INTERPOLATED),
            index = 0,
            role = SourceRole.INTERPOLATED,
        )

        assertEquals(SourceRole.REF, roles[1])
        assertEquals(1, roles.count { it == SourceRole.REF })
    }

    @Test
    fun assigningReferenceRoleDemotesThePreviousReference() {
        val roles = SourceRolePolicy.assignRole(
            listOf(SourceRole.REF, SourceRole.UPSCALE),
            index = 1,
            role = SourceRole.REF,
        )

        assertEquals(listOf(SourceRole.UPSCALE, SourceRole.REF), roles)
    }

    @Test
    fun defaultsAssignReferenceThenProcessingRoles() {
        assertEquals(
            listOf(SourceRole.REF, SourceRole.UPSCALE, SourceRole.INTERPOLATED, SourceRole.INTERPOLATED),
            SourceRolePolicy.defaults(4),
        )
    }

    @Test
    fun defaultsLimitToSupportedRouteCount() {
        assertEquals(0, SourceRolePolicy.defaults(0).size)
        assertEquals(4, SourceRolePolicy.defaults(8).size)
    }
}
