package hu.selmec.notak.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

private const val WHEEL_STEP_PX = 60f

/** Calls [onScroll] with the vertical wheel delta (positive = down) and consumes the event. */
fun Modifier.onWheel(onScroll: (Float) -> Unit): Modifier = composed {
    val currentOnScroll by rememberUpdatedState(onScroll)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Scroll) continue
                val delta = event.changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
                if (delta != 0f) {
                    currentOnScroll(delta)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
}

/** A plain mouse wheel only scrolls vertically, which would leave horizontal chip rows stuck. */
fun Modifier.scrollRowWithWheel(state: LazyListState): Modifier = composed {
    val scope = rememberCoroutineScope()
    onWheel { delta -> scope.launch { state.scrollBy(delta * WHEEL_STEP_PX) } }
}
