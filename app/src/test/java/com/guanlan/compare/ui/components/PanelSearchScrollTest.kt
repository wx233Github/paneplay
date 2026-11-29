package com.guanlan.compare.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelSearchScrollTest {
    @Test
    fun shortSwipeCollapsesHeaderWithoutTakingListDeltaOrVelocity() = runBlocking {
        val scope = CoroutineScope(Job())
        scope.coroutineContext[Job]?.cancel()
        val search = PanelSearchScroll(true, 100f, scope)
        assertEquals(Offset.Zero, search.onPreScroll(Offset(0f, -20f), NestedScrollSource.UserInput))
        assertEquals(0.8f, search.fraction, 0.001f)
        assertEquals(Velocity.Zero, search.onPreFling(Velocity(0f, -4000f)))
        assertEquals(Offset.Zero, search.onPreScroll(Offset(0f, -50f), NestedScrollSource.SideEffect))
        assertEquals(0.8f, search.fraction, 0.001f)
    }
}
