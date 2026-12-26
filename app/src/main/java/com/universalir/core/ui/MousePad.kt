package com.universalir.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.universalir.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** A laptop-style touch surface: one finger moves, a tap clicks, two fingers scroll, a long press is the right button. */
@Composable
fun MousePad(onMove: (Float, Float) -> Unit, onClick: () -> Unit, onScroll: (Float) -> Unit, modifier: Modifier = Modifier, onRightClick: (() -> Unit)? = null) {
    val feedback = rememberFeedback()
    val move by rememberUpdatedState(onMove)
    val click by rememberUpdatedState(onClick)
    val scroll by rememberUpdatedState(onScroll)
    val right by rememberUpdatedState(onRightClick)
    val label = stringResource(R.string.mouse_pad)
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier.fillMaxWidth().height(280.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .semantics { contentDescription = label; onClick { click(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var travelled = 0f
                    var fingers = 1
                    var upAt = down.uptimeMillis
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        upAt = event.changes.first().uptimeMillis
                        if (pressed.isEmpty()) break
                        fingers = maxOf(fingers, pressed.size)
                        val d = pressed.fold(Offset.Zero) { a, c -> a + c.positionChange() } / pressed.size.toFloat()
                        travelled += abs(d.x) + abs(d.y)
                        if (travelled > viewConfiguration.touchSlop) {
                            if (pressed.size >= 2) scroll(d.y / density) else if (fingers == 1) move(d.x / density, d.y / density)
                        }
                        event.changes.forEach { it.consume() }
                    }
                    if (travelled <= viewConfiguration.touchSlop) {
                        feedback.click()
                        val long = upAt - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                        if ((long || fingers > 1) && right != null) right?.invoke() else click()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(AppIcons.Mouse, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(if (onRightClick != null) R.string.mouse_hint_right else R.string.mouse_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        }
    }
}

/**
 * Collects finger movement and sends it at most every 16 ms, always the sum so far: a slow connection gets fewer, longer moves
 * instead of a queue that lags behind the finger. Slow movement is precise, fast movement is accelerated.
 */
class PointerStream(private val scope: CoroutineScope, private val send: suspend (dx: Int, dy: Int, scroll: Int) -> Unit) {
    private var x = 0f
    private var y = 0f
    private var s = 0f
    private var job: Job? = null

    fun move(dx: Float, dy: Float) {
        val speed = (1f + (abs(dx) + abs(dy)) / 6f).coerceAtMost(3.5f)
        x += dx * speed; y += dy * speed
        flush()
    }

    /** [dy] in dp; one wheel step per 16 dp. Moving the fingers up scrolls down, like on a touch screen. */
    fun scroll(dy: Float) { s += dy / 16f; flush() }

    private fun flush() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (true) {
                val dx = x.roundToInt(); val dy = y.roundToInt(); val ds = s.toInt()
                if (dx == 0 && dy == 0 && ds == 0) break
                x -= dx; y -= dy; s -= ds
                send(dx, dy, ds)
                delay(16)
            }
        }
    }
}
