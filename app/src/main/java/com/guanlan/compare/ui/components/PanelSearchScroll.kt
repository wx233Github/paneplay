package com.guanlan.compare.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 跟随手指收拢搜索框，但不消费列表的位移或松手速度。 */
internal class PanelSearchScroll(
    initiallyOpen: Boolean,
    private val heightPx: Float,
    private val scope: CoroutineScope,
) : NestedScrollConnection {
    var fraction by mutableFloatStateOf(if (initiallyOpen) 1f else 0f)
        private set

    private var dragChanged = false
    private var settling: Job? = null
    private var opening = false

    /** 展开或关闭搜索框；返回时动画已结束，可以请求焦点。 */
    suspend fun setOpen(open: Boolean) {
        settling?.cancel()
        dragChanged = false
        opening = open
        try {
            animateTo(if (open) 1f else 0f)
        } finally {
            opening = false
        }
    }

    private suspend fun animateTo(target: Float) {
        if (fraction == target) return
        Animatable(fraction).animateTo(target, tween(180)) { fraction = value }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!opening && source == NestedScrollSource.UserInput && available.y < 0f && fraction > 0f) {
            settling?.cancel()
            fraction = (fraction + available.y / heightPx).coerceAtLeast(0f)
            dragChanged = true
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!opening && dragChanged) {
            dragChanged = false
            // 独立完成吸附，不在列表启动惯性前等待动画。
            settling = scope.launch { animateTo(0f) }
        }
        return Velocity.Zero
    }
}
