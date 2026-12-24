package com.example.fitnessgo.ui.progress

import androidx.compose.animation.core.animate
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/** fraction: 1f = full month, 0f = one week. */
@Stable
class CalendarCollapseState {
    var fraction by mutableFloatStateOf(1f)
    var rangePx: Float = 1f

    private var startedAtTop: Boolean? = null

    private fun move(dy: Float): Float {
        val newFraction = (fraction + dy / rangePx).coerceIn(0f, 1f)
        val used = (newFraction - fraction) * rangePx
        fraction = newFraction
        return used
    }

    fun connection(list: LazyListState) = object : NestedScrollConnection {

        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (startedAtTop == null) startedAtTop = !list.canScrollBackward
            return if (available.y < 0f && fraction > 0f) Offset(0f, move(available.y)) else Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val canExpand = available.y > 0f && fraction < 1f &&
                    startedAtTop == true && source == NestedScrollSource.UserInput
            return if (canExpand) Offset(0f, move(available.y)) else Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            startedAtTop = null
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (fraction > 0f && fraction < 1f) {
                animate(fraction, if (fraction > 0.5f) 1f else 0f) { value, _ -> fraction = value }
            }
            return Velocity.Zero
        }
    }
}