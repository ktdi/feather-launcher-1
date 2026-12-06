package app.featherlauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView

/**
 * Picking something up, the same everywhere a thing can be held and moved: icons and widgets on
 * the home screen, apps in the app list, category tabs. As on iPhone:
 * - held, it lifts, a little bigger;
 * - held still a moment longer, or let go, its menu opens, with it still lifted above the dim;
 * - moved first, it's dragged instead, still lifted, and no menu opens.
 *
 * One [PickUp] follows one hold at a time; each screen that has things to pick up has one. It
 * owns the touch from the hold until it's let go: the [Drag] it's armed with only says what a
 * drag does there (home screen, app list, category tabs).
 */
class PickUp(private val root: View) {
    private var held: View? = null
    private var menu: Runnable? = null

    /** What moving the held thing does, on one screen. */
    interface Drag {
        /** Moved far enough: it's dragged from here (its picture takes over, lifted). */
        fun start(x: Float, y: Float)
        fun move(x: Float, y: Float)
        /** Let go while dragging. */
        fun drop()
        /** The touch was taken away while dragging: it goes back. */
        fun cancel()
        /** The touch is over, dragged or not. */
        fun ended() {}
    }

    private var drag: Drag? = null
    private var downX = 0f
    private var downY = 0f
    /** It's being dragged (not just held). */
    var dragging = false
        private set
    /** A touch that holds something is going on: it may still turn into a drag. */
    val isArmed get() = drag != null
    private val slop = android.view.ViewConfiguration.get(root.context).scaledTouchSlop * 1.5f

    /** The touch that pressed at ([x], [y]) drags with [drag] once it moves. */
    fun arm(drag: Drag, x: Float, y: Float) {
        this.drag = drag
        downX = x
        downY = y
        dragging = false
    }

    /** Handed over mid-touch from another screen: it's dragged from the next move. */
    fun armMoving(drag: Drag) = arm(drag, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)

    /** Handed over to another screen: this one lets go of the touch, with nothing put back. */
    fun handOver() {
        drag = null
        dragging = false
    }

    /** Every touch event while it's armed, at ([x], [y]) in the drag's own coordinates. True while it owns the touch. */
    fun handle(ev: android.view.MotionEvent, x: Float, y: Float): Boolean {
        val d = drag ?: return false
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!dragging && kotlin.math.hypot(x - downX, y - downY) > slop) {
                    cancel()
                    dragging = true
                    d.start(x, y)
                }
                // start may have handed it over.
                if (dragging && drag === d) d.move(x, y)
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                val was = dragging
                drag = null
                dragging = false
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP) { if (was) d.drop() else letGo() }
                else { if (was) d.cancel() else cancel(animate = true) }
                d.ended()
                return was
            }
        }
        return dragging
    }

    /** Something is held, its menu not open yet. */
    val isHolding get() = menu != null

    /**
     * Lifts [view] (what's seen of it, [shown]) and opens [openMenu] if it's held still or let go.
     * The menu shows it lifted above its dim ([Overlays.showMenu]'s lifted).
     */
    fun hold(view: View, shown: View = lifted(view), openMenu: () -> Unit) {
        cancel()
        lift(shown, true)
        held = shown
        val run = Runnable {
            menu = null
            held = null
            openMenu()
            // The menu shows a lifted copy above its dim; the thing itself goes back down beneath it, unseen.
            putDown(shown, animate = false)
        }
        menu = run
        root.postDelayed(run, MENU_AFTER_MS)
    }

    /** Let go without moving: its menu, now. */
    fun letGo() {
        val run = menu ?: return
        root.removeCallbacks(run)
        run.run()
    }

    /** It's being dragged (its picture takes over) or the touch was taken away: no menu. */
    fun cancel(animate: Boolean = false) {
        menu?.let(root::removeCallbacks)
        menu = null
        held?.let { putDown(it, animate) }
        held = null
    }

    companion object {
        /** How long something is held still after it lifts before its menu opens (ms). */
        const val MENU_AFTER_MS = 350L
        /** How much an icon grows when it's lifted. */
        private const val ICON_LIFT = 1.12f
        /** How far a lifted widget's edges move out (dp), the same as an icon's, about. */
        private const val WIDGET_LIFT_DP = 8

        /** What's seen of [view] when it's lifted: an app's or folder's icon without its name; a widget or tab whole. */
        fun lifted(view: View): View = when (view) {
            is AppIconView -> view.iconView
            // An app in the app list: its icon, beside or above its name.
            is ViewGroup -> (0 until view.childCount).map(view::getChildAt).firstOrNull { it is AppIcon } ?: view
            else -> view
        }

        /** How big [view] is lifted: an icon by a share of its size, anything bigger by about as much as an icon's edges move. */
        fun scale(view: View) = scale(view.context, view.width, view.height)

        /** The same for something [width] by [height] px. */
        fun scale(context: android.content.Context, width: Int, height: Int): Float {
            val size = maxOf(width, height).takeIf { it > 0 } ?: return ICON_LIFT
            val widget = 1f + 2 * Ui.dp(context, WIDGET_LIFT_DP) / size.toFloat()
            return minOf(ICON_LIFT, widget)
        }

        /** Lifts [view] (the part that's seen, [lifted]) or puts it back. */
        fun lift(view: View, up: Boolean) {
            (view as? AppIcon)?.lifted = up
            val s = if (up) scale(view) else 1f
            view.animate().scaleX(s).scaleY(s).setDuration(if (up) 140 else 120).start()
        }

        private fun putDown(view: View, animate: Boolean) {
            if (animate) return lift(view, false)
            (view as? AppIcon)?.lifted = false
            view.animate().cancel()
            view.scaleX = 1f
            view.scaleY = 1f
        }

        /** Room (px) left around a picture for what hangs off the thing's edge, like a notification badge. */
        fun margin(context: android.content.Context) = Ui.dp(context, 8)

        /**
         * [view] as a picture, at its own size with [margin] around it, as it's seen: without the
         * keypad highlight, and a widget cut to its rounded corners (drawn off screen, it isn't).
         */
        fun picture(view: View): Bitmap {
            val m = margin(view.context)
            val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1) + 2 * m, view.height.coerceAtLeast(1) + 2 * m, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap).apply { translate(m.toFloat(), m.toFloat()) }
            // A Feather widget's background is its card; others' is just the keypad highlight.
            if (view is CardWidget || view is ClockWidget || view is AnalogClockWidget) {
                view.draw(canvas)
                return bitmap
            }
            val background = view.background
            // Putting a background back resets the padding to the background's own; the view's stays.
            val padding = intArrayOf(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)
            view.background = null
            if (view is WidgetView && view.corner > 0) {
                canvas.clipPath(android.graphics.Path().apply {
                    addRoundRect(android.graphics.RectF(view.cornerBox), view.corner, view.corner, android.graphics.Path.Direction.CW)
                })
            }
            view.draw(canvas)
            view.background = background
            view.setPadding(padding[0], padding[1], padding[2], padding[3])
            return bitmap
        }

        /** What's seen of [view] floating over [root], over where it is ([at], root coordinates, its own size), at [scale]. */
        fun floating(root: ViewGroup, view: View, at: Rect, scale: Float): ImageView {
            val m = margin(view.context)
            return floating(root, picture(view), Rect(at).apply { inset(-m, -m) }, scale)
        }

        /**
         * What's dragged: [bitmap] over everything in [root], where [origin] (root coordinates)
         * is, lifted as it was held.
         */
        fun floating(root: ViewGroup, bitmap: Bitmap, origin: Rect, scale: Float): ImageView =
            ImageView(root.context).apply {
                setImageBitmap(bitmap)
                elevation = Ui.dp(root.context, 12).toFloat()
                x = origin.left.toFloat()
                y = origin.top.toFloat()
                scaleX = scale
                scaleY = scale
                root.addView(this, android.widget.FrameLayout.LayoutParams(origin.width(), origin.height()))
            }
    }
}
