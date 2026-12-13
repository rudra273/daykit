package com.daykit.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import java.util.WeakHashMap

/**
 * Hides other apps' overlay windows while the calling composable is on screen,
 * so a malicious "display over other apps" window can't draw a fake keypad over
 * a credential prompt and capture the PIN or password.
 *
 * Call it from every surface that takes the master credential or backup password.
 * Protects BOTH the hosting Dialog/ModalBottomSheet window (via [DialogWindowProvider])
 * and the underlying Activity window, ref-counted per window so nested dialogs
 * never prematurely switch the protection off.
 */
@Composable
fun HideOverlayWindows() {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    val activityWindow = LocalContext.current.findActivity()?.window
    val windows = listOfNotNull(dialogWindow, activityWindow).distinct()
    if (windows.isEmpty()) return
    DisposableEffect(windows) {
        windows.forEach(OverlayHider::acquire)
        onDispose { windows.forEach(OverlayHider::release) }
    }
}

private object OverlayHider {
    private val holders = WeakHashMap<Window, Int>()

    fun acquire(window: Window) {
        val count = holders[window] ?: 0
        if (count == 0) window.setHideOverlayWindows(true)
        holders[window] = count + 1
    }

    fun release(window: Window) {
        val count = (holders[window] ?: return) - 1
        if (count <= 0) {
            holders.remove(window)
            window.setHideOverlayWindows(false)
        } else {
            holders[window] = count
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SensitiveScreen(keys: SensitiveKeyManager) {
    HideOverlayWindows()
    val window = LocalContext.current.findActivity()?.window ?: return
    DisposableEffect(keys, window) {
        keys.sensitiveScreens++
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { keys.sensitiveScreens-- }
    }
}
