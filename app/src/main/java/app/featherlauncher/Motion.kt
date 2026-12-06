package app.featherlauncher

import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator

/** How things move, the same everywhere. */
object Motion {
    /** Settling into a new place (an icon sliding aside, a folder opening or closing): quick, then slowing down. */
    val settle = DecelerateInterpolator(2f)
    /** Panels sliding in and out: the app list, the pages screen. */
    val panel = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
}
