package com.reamix.remote.ui.theme

import android.os.Build
import android.view.View
import android.view.ViewParent
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * CompositionLocal propagating whether True Fullscreen Immersive Mode is currently active
 * so all screens, Dialogs, AlertDialogs, and ModalBottomSheets stay cleanly synchronized.
 */
val LocalImmersiveMode = compositionLocalOf { true }

/**
 * Configures edge-to-edge window bounds and display cutout rendering (notch / punch-hole)
 * so there are zero black letterbox gaps in Landscape or Portrait.
 */
fun configureEdgeToEdgeCutout(window: Window) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val attrs = window.attributes
        val desiredCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (attrs.layoutInDisplayCutoutMode != desiredCutoutMode) {
            attrs.layoutInDisplayCutoutMode = desiredCutoutMode
            window.attributes = attrs
        }
    }
}

/**
 * Applies or clears Immersive Sticky Fullscreen Mode on any Android [Window]
 * (Activity window, Compose Dialog window, or Material 3 ModalBottomSheet window).
 */
fun applyImmersiveMode(window: Window, enabled: Boolean) {
    configureEdgeToEdgeCutout(window)
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (enabled) {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

private fun findDialogWindow(view: View): Window? {
    var parent: ViewParent? = view.parent
    var hops = 0
    while (parent != null && hops < 6) {
        if (parent is DialogWindowProvider) {
            return parent.window
        }
        parent = parent.parent
        hops++
    }
    return null
}

/**
 * Keeps Fullscreen Immersive Mode active inside Compose `Dialog`, `AlertDialog`, and
 * Material 3 `ModalBottomSheet` windows so opening modals or dismissing the on-screen keyboard
 * never causes the status bar or system navigation bar to remain stuck visible.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImmersiveWindowEffect(enabled: Boolean = LocalImmersiveMode.current) {
    val view = LocalView.current
    val imeVisible = WindowInsets.isImeVisible

    DisposableEffect(view, enabled) {
        val dialogWindow = findDialogWindow(view)
        if (dialogWindow != null) {
            applyImmersiveMode(dialogWindow, enabled)
            view.post { applyImmersiveMode(dialogWindow, enabled) }
        }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus && enabled) {
                findDialogWindow(view)?.let { applyImmersiveMode(it, true) }
            }
        }
        val observer = view.viewTreeObserver
        if (observer.isAlive) {
            observer.addOnWindowFocusChangeListener(focusListener)
        }
        onDispose {
            val currentObserver = view.viewTreeObserver
            if (currentObserver.isAlive) {
                currentObserver.removeOnWindowFocusChangeListener(focusListener)
            }
        }
    }

    // Re-hide system bars cleanly once the soft keyboard dismisses inside a modal
    LaunchedEffect(imeVisible, enabled) {
        if (!imeVisible && enabled) {
            findDialogWindow(view)?.let { applyImmersiveMode(it, true) }
        }
    }
}

/**
 * Adaptive edge padding for console root screens & fullscreen sheets:
 * - Immersive Mode ON: zero wasted status/nav bar padding; preserves display cutout safety + IME padding.
 * - Immersive Mode OFF: standard statusBarsPadding() + navigationBarsPadding() + IME padding.
 */
fun Modifier.consoleEdgePadding(includeIme: Boolean = true): Modifier = composed {
    val immersive = LocalImmersiveMode.current
    val base = if (immersive) {
        this.displayCutoutPadding()
    } else {
        this.statusBarsPadding().navigationBarsPadding()
    }
    if (includeIme) base.imePadding() else base
}
