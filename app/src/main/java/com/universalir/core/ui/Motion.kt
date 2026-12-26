package com.universalir.core.ui

import android.view.View
import android.view.Window
import androidx.annotation.StyleRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.universalir.R

// All app motion lives here. Everything follows Android's "Remove animations" / animator-scale setting.

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Opening a page slides in from the end side, going back slides in from the start side (mirrored in Arabic and Hebrew). */
fun AnimatedContentTransitionScope<*>.pageEnter(forward: Boolean): EnterTransition =
    slideIntoContainer(if (forward) SlideDirection.Start else SlideDirection.End, tween(340, easing = Emphasized)) { it / 4 } +
        fadeIn(tween(220, delayMillis = 50))

fun AnimatedContentTransitionScope<*>.pageExit(forward: Boolean): ExitTransition =
    slideOutOfContainer(if (forward) SlideDirection.Start else SlideDirection.End, tween(340, easing = Emphasized)) { it / 6 } +
        fadeOut(tween(140))

/** [pageEnter] and [pageExit] for an AnimatedContent (settings categories, tabs). */
fun AnimatedContentTransitionScope<*>.pageChange(forward: Boolean): ContentTransform =
    (pageEnter(forward) togetherWith pageExit(forward)).using(null)

/** The element shrinks a little while a finger is on it and springs back. It only watches touches; put it before clip/background. */
@Composable
fun Modifier.pressBounce(pressedScale: Float = 0.96f): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(if (pressed) pressedScale else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "pressBounce")
    return this
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .pointerInput(Unit) {
            awaitEachGesture {
                try {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pressed = true
                    waitForUpOrCancellation(PointerEventPass.Initial)
                } finally {
                    pressed = false
                }
            }
        }
}

/** Sets the open/close animation of the dialog window this is called in. The system plays it even when the caller just stops showing the dialog. */
@Composable
private fun WindowMotion(@StyleRes style: Int) {
    val view = LocalView.current
    SideEffect { view.dialogWindow()?.setWindowAnimations(style) }
}

private fun View.dialogWindow(): Window? {
    var v: Any? = this
    while (v != null) {
        if (v is DialogWindowProvider) return v.window
        v = (v as? View)?.parent
    }
    return null
}

/** Material dialog that grows in and shrinks out. */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { WindowMotion(R.style.Motion_UniversalIR_Dialog); confirmButton() },
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
    )
}

/** Material bottom sheet; it slides by itself, and fades out when a choice in it closes it directly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState) {
        WindowMotion(R.style.Motion_UniversalIR_Sheet)
        content()
    }
}
