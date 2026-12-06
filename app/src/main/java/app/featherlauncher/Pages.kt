package app.featherlauncher

import android.app.Activity
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** What every full-screen Feather page (Settings, Wallpaper, Photo Shuffle, onboarding...) sets up the same way. */
object Pages {
    /**
     * Draws [activity] under the status and navigation bars (each page pads itself by the bars'
     * insets), and sends Back to [back]: newer Android sends it here instead of as a key press.
     */
    fun setUp(activity: Activity, back: () -> Unit) {
        @Suppress("DEPRECATION")
        activity.window.setDecorFitsSystemWindows(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        }
    }

    /** Dark status and navigation bar icons on a light page, light ones on a [dark] page. */
    fun barIcons(activity: Activity, dark: Boolean) {
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        activity.window.insetsController?.setSystemBarsAppearance(if (dark) 0 else light, light)
    }

    /**
     * Back pressed as a key (older Android, and phones with keys): [back] once it's let go. True
     * for Back, whether pressed or let go, so nothing else sees it; false for any other key.
     */
    fun backKey(event: KeyEvent, back: () -> Unit): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
        if (event.action == KeyEvent.ACTION_UP) back()
        return true
    }
}

/**
 * A page with a top bar over content that scrolls (Wallpaper, Photo Shuffle), in the app's
 * colors, drawn again by [build] whenever the system bars' insets change.
 */
abstract class ScrollingPage : Activity() {
    protected lateinit var palette: Palette
    protected lateinit var prefs: Prefs
    protected lateinit var root: FrameLayout
    protected lateinit var overlays: Overlays
    /** The system bars' insets, which the page is padded by. */
    protected var insets = Rect()
    /** The page's scrolling part; null before it's first drawn, or to draw the next one from the top. */
    protected var scroll: ScrollView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Pages.setUp(this) { back() }
        prefs = Prefs(this)
        palette = Palette.feather(this, prefs.themeMode)
        root = FrameLayout(this).apply { setBackgroundColor(palette.surface) }
        overlays = Overlays(root) { palette }
        setContentView(root)
        Pages.barIcons(this, palette.dark)
        root.setOnApplyWindowInsetsListener { _, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsets.Type.systemBars())
            val next = Rect(bars.left, bars.top, bars.right, bars.bottom)
            if (next != insets) {
                insets = next
                overlays.insets = insets
                build()
            }
            windowInsets
        }
        // The insets usually come first and build the page; built here only if they didn't, so it's built once.
        root.post { if (scroll == null) build() }
    }

    /** Draws the whole page again, as it is now. */
    protected abstract fun build()

    /** Back: closes what's open over the page, or the page itself. */
    protected abstract fun back()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        LastInput.key(event)
        return Pages.backKey(event) { back() } || super.dispatchKeyEvent(event)
    }

    /**
     * Replaces what's showing with [header] over content [fill]ed in, padded clear of the
     * navigation bar, in a [scroll] that stays where the page was scrolled to.
     */
    protected fun showScrolling(header: View, fill: (LinearLayout) -> Unit) {
        val p = palette
        val scrollY = scroll?.scrollY ?: 0
        root.removeAllViews()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(header)
        val tint = Ui.scrollTint(header, p.surface, p.surfaceScrolled)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(Ui.SPACE_S), 0, insets.bottom + dp(Ui.SPACE_XL))
        }
        fill(content)
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(content)
            setOnScrollChangeListener { _, _, y, _, _ -> tint(y > 0) }
            post { scrollTo(0, scrollY) }
        }
        page.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
