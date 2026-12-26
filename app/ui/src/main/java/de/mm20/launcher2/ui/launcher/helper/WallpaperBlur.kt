package de.mm20.launcher2.ui.launcher.helper

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun WallpaperBlur(blurRadius: () -> Int) {
    if (!isAtLeastApiLevel(31)) return
    val context = LocalContext.current
    val window = (context as Activity).window
    // Fork: the window flag changes only when blur turns on or off (assigning window.attributes on every
    // frame of a swipe caused jank). Round 39: the radius is read outside composition and set only when its
    // step changes; it used to recompose and go to the window server on every frame of a swipe.
    val current by rememberUpdatedState(blurRadius)
    LaunchedEffect(window) {
        var on: Boolean? = null
        snapshotFlow { current() }.distinctUntilChanged().collect { radius ->
            if (on != radius > 0) {
                on = radius > 0
                val a = window.attributes
                a.flags = if (radius > 0) a.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                else a.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                window.attributes = a
            }
            window.setBackgroundBlurRadius(radius)
        }
    }
}

/** A swipe's blur in [BlurSteps] steps instead of one per frame: the eye sees the same, the phone does less. */
internal fun blurStep(max: Float, progress: Float): Int =
    (max * kotlin.math.ceil(progress.coerceIn(0f, 1f) * BlurSteps) / BlurSteps).toInt()

internal const val BlurSteps = 6
