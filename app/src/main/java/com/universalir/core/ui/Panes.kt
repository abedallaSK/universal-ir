package com.universalir.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/** Where the window is split by a fold or by the gap of a dual-screen phone, in window pixels. */
data class Hinge(val left: Int, val top: Int, val right: Int, val bottom: Int, val vertical: Boolean)

/** The fold to keep content away from: only while it separates the window (dual screen, or half opened). Null on ordinary phones. */
val LocalHinge = staticCompositionLocalOf<Hinge?> { null }

/** Width from which two panes fit side by side: unfolded foldables, tablets and phones in landscape. */
val TWO_PANE_MIN = 700.dp

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Follows folding and unfolding for everything below. */
@Composable
fun ProvideHinge(content: @Composable () -> Unit) {
    val activity = LocalContext.current.activity()
    val hinge by produceState<Hinge?>(null, activity) {
        if (activity == null) return@produceState
        // Devices without the window extensions simply report no folds.
        runCatching {
            WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                value = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating }?.let { f ->
                    Hinge(f.bounds.left, f.bounds.top, f.bounds.right, f.bounds.bottom, f.orientation == FoldingFeature.Orientation.VERTICAL)
                }
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }
    CompositionLocalProvider(LocalHinge provides hinge, content = content)
}

/**
 * Two panes when there is room, split exactly at the hinge when there is one: side by side on wide windows and dual
 * screens, one above the other on a half-opened phone standing on a table. Otherwise [single].
 */
@Composable
fun TwoPane(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    firstWeight: Float = 0.42f,
    /** False: split only where there is a hinge, not on every wide window. */
    splitWide: Boolean = true,
    single: @Composable () -> Unit,
) {
    val hinge = LocalHinge.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        fun px(v: Int) = with(density) { v.coerceAtLeast(0).toDp() }
        when {
            hinge != null && hinge.vertical && hinge.left - origin.x > width * 0.25f && hinge.right - origin.x < width * 0.75f -> {
                val left = px(hinge.left - origin.x.toInt())
                val right = px(width - (hinge.right - origin.x.toInt()))
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(if (rtl) right else left).fillMaxHeight()) { first() }
                    Spacer(Modifier.width(px(hinge.right - hinge.left)))
                    Box(Modifier.width(if (rtl) left else right).fillMaxHeight()) { second() }
                }
            }
            hinge != null && !hinge.vertical && hinge.top - origin.y > height * 0.25f && hinge.bottom - origin.y < height * 0.75f ->
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.height(px(hinge.top - origin.y.toInt())).fillMaxWidth()) { first() }
                    Spacer(Modifier.height(px(hinge.bottom - hinge.top)))
                    Box(Modifier.weight(1f).fillMaxWidth()) { second() }
                }
            splitWide && maxWidth >= TWO_PANE_MIN -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(firstWeight).fillMaxHeight()) { first() }
                Box(Modifier.weight(1f - firstWeight).fillMaxHeight()) { second() }
            }
            else -> single()
        }
    }
}

/** How much bigger text is than the design size: the phone's text size times the app's. Layouts use it to give text more room. */
@Composable
fun textGrowth(): Float = LocalDensity.current.fontScale * LocalAppSettings.current.textScale / 100f
