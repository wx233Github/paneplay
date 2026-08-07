package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceRoleTest {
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
