package app.featherlauncher.keyboard

import android.content.Context
import android.graphics.Paint
import android.view.View

/** [n] dp in pixels, for this screen. */
internal fun Context.dp(n: Float): Float = n * resources.displayMetrics.density

internal fun View.dp(n: Float): Float = context.dp(n)

/** Where to draw text with this paint so it sits centered on [centerY]. */
internal fun Paint.baseline(centerY: Float): Float = centerY - (descent() + ascent()) / 2

/** A smooth line [width] pixels wide with round ends and corners, for icons and the swipe trail. */
internal fun strokePaint(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}
