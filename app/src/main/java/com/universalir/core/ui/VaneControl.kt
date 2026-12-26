package com.universalir.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.universalir.R
import com.universalir.ir.protocol.ac.VanePosition
import kotlin.math.cos
import kotlin.math.sin

/**
 * Air direction of an air conditioner, shared by the infrared and Wi-Fi AC screens: a side view of the unit with its
 * blade, up / down keys when the unit takes fixed positions ([positions]), and swing / stop when it can swing.
 */
@Composable
fun VaneControl(
    position: VanePosition?,
    swinging: Boolean,
    positions: List<VanePosition>,
    color: Color,
    onPosition: (VanePosition) -> Unit,
    onSwing: (() -> Unit)?,
    onStop: (() -> Unit)?,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VanePicture(position, swinging, color)
                Spacer(Modifier.width(14.dp))
                Text(
                    stringResource(when {
                        swinging -> R.string.ac_vane_swing
                        position != null -> vaneName(position)
                        else -> R.string.ac_vane_still
                    }),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (positions.isNotEmpty()) {
                    RemoteButton(AppIcons.Up, stringResource(R.string.ac_vane_up), size = 56.dp, onClick = { nextVane(position, positions, up = true)?.let(onPosition) })
                    Spacer(Modifier.width(10.dp))
                    RemoteButton(AppIcons.Down, stringResource(R.string.ac_vane_down), size = 56.dp, onClick = { nextVane(position, positions, up = false)?.let(onPosition) })
                }
            }
            if (onSwing != null || onStop != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onSwing != null) FilterChip(swinging, onSwing, label = { Text(stringResource(R.string.ac_vane_swing)) },
                        leadingIcon = { Icon(AppIcons.Swing, null, Modifier.size(18.dp)) })
                    if (onStop != null) FilterChip(!swinging && position == null, onStop, label = { Text(stringResource(R.string.ac_vane_stop)) },
                        leadingIcon = { Icon(AppIcons.Stop, null, Modifier.size(18.dp)) })
                }
            }
        }
    }
}

/** The position one step up or down; from an unknown position it starts around the middle. Null at the end of the travel. */
fun nextVane(current: VanePosition?, positions: List<VanePosition>, up: Boolean): VanePosition? {
    if (positions.isEmpty()) return null
    val i = positions.indexOf(current)
    if (i < 0) return positions[((positions.size - 1) / 2 + if (up) -1 else 1).coerceIn(positions.indices)]
    return positions.getOrNull(if (up) i - 1 else i + 1)
}

fun vaneName(v: VanePosition): Int = when (v) {
    VanePosition.HIGHEST -> R.string.ac_vane_highest
    VanePosition.HIGH -> R.string.ac_vane_high
    VanePosition.MIDDLE -> R.string.ac_vane_middle
    VanePosition.LOW -> R.string.ac_vane_low
    VanePosition.LOWEST -> R.string.ac_vane_lowest
}

/** Side view: the unit on the wall, its blade at the chosen angle and the air leaving along it. */
@Composable
private fun VanePicture(position: VanePosition?, swinging: Boolean, color: Color) {
    val still by animateFloatAsState(12f + 15f * (position ?: VanePosition.MIDDLE).ordinal, tween(350), label = "vane")
    val angle = if (swinging) {
        val move by rememberInfiniteTransition(label = "vaneSwing")
            .animateFloat(12f, 72f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "vaneAngle")
        move
    } else still
    val body = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(84.dp, 72.dp)) {
        drawRoundRect(body.copy(alpha = 0.35f), size = Size(size.width * 0.46f, size.height * 0.42f), cornerRadius = CornerRadius(8.dp.toPx()))
        val from = Offset(size.width * 0.34f, size.height * 0.46f)
        val rad = Math.toRadians(angle.toDouble())
        val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
        val unit = size.width
        drawLine(color, from, from + dir * (unit * 0.2f), 5.dp.toPx(), StrokeCap.Round)
        for (i in 0..2) drawLine(color.copy(alpha = 0.55f - 0.17f * i), from + dir * (unit * (0.29f + 0.12f * i)), from + dir * (unit * (0.35f + 0.12f * i)),
            3.dp.toPx(), StrokeCap.Round)
    }
}
