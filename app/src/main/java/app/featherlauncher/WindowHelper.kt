package app.featherlauncher

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.Activity
import android.content.Context
import android.graphics.Point
import android.graphics.Rect
import android.util.Size
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController

data class ScreenMetrics(val width: Int, val height: Int, val barTop: Int, val barBottom: Int, val barLeft: Int = 0, val barRight: Int = 0)

object WindowHelper {
    fun setDecorFitsSystemWindows(window: Window, fits: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Api30Impl.setDecorFitsSystemWindows(window, fits)
        } else {
            @Suppress("DEPRECATION")
            val decor = window.decorView
            val flags = if (!fits) {
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            } else {
                0
            }
            decor.systemUiVisibility = (decor.systemUiVisibility and (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            ).inv()) or flags
        }
    }

    fun setLightSystemBars(window: Window, lightStatus: Boolean, lightNav: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Api30Impl.setLightSystemBars(window, lightStatus, lightNav)
        } else {
            @Suppress("DEPRECATION")
            val decor = window.decorView
            var flags = decor.systemUiVisibility
            flags = if (lightStatus) {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            } else {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            }
            flags = if (lightNav) {
                flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else {
                flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
            }
            decor.systemUiVisibility = flags
        }
    }

    fun setOnApplyInsets(view: View, callback: (bars: Rect, imeBottom: Int) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Api30Impl.setOnApplyInsets(view, callback)
        } else {
            @Suppress("DEPRECATION")
            view.setOnApplyWindowInsetsListener { _, insets ->
                @Suppress("DEPRECATION")
                val rect = Rect(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom,
                )
                @Suppress("DEPRECATION")
                val ime = insets.systemWindowInsetBottom
                callback(rect, ime)
                insets
            }
        }
        if (view.isAttachedToWindow) {
            view.requestApplyInsets()
        } else {
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    v.requestApplyInsets()
                }
                override fun onViewDetachedFromWindow(v: View) {}
            })
        }
    }

    fun getScreenMetrics(activity: Activity): ScreenMetrics {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Api30Impl.getScreenMetrics(activity)
        } else {
            @Suppress("DEPRECATION")
            val display = activity.windowManager.defaultDisplay
            val point = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(point)
            val insets = activity.window.decorView.rootWindowInsets
            val top: Int
            val bottom: Int
            val left: Int
            val right: Int
            if (insets != null) {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
            } else {
                val res = activity.resources
                val sId = res.getIdentifier("status_bar_height", "dimen", "android")
                top = if (sId > 0) res.getDimensionPixelSize(sId) else 0
                val nId = res.getIdentifier("navigation_bar_height", "dimen", "android")
                bottom = if (nId > 0) res.getDimensionPixelSize(nId) else 0
                left = 0
                right = 0
            }
            ScreenMetrics(point.x, point.y, top, bottom, left, right)
        }
    }

    @TargetApi(Build.VERSION_CODES.R)
    private object Api30Impl {
        fun setDecorFitsSystemWindows(window: Window, fits: Boolean) {
            window.setDecorFitsSystemWindows(fits)
        }

        fun setLightSystemBars(window: Window, lightStatus: Boolean, lightNav: Boolean) {
            val controller = window.insetsController ?: return
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            var appearance = 0
            if (lightStatus) appearance = appearance or WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            if (lightNav) appearance = appearance or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            controller.setSystemBarsAppearance(appearance, mask)
        }

        fun setOnApplyInsets(view: View, callback: (bars: Rect, imeBottom: Int) -> Unit) {
            view.setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                callback(Rect(bars.left, bars.top, bars.right, bars.bottom), ime.bottom)
                insets
            }
        }

        fun getScreenMetrics(activity: Activity): ScreenMetrics {
            val metrics = activity.windowManager.currentWindowMetrics
            val bars = metrics.windowInsets.getInsets(WindowInsets.Type.systemBars())
            val bounds = metrics.bounds
            return ScreenMetrics(bounds.width(), bounds.height(), bars.top, bars.bottom, bars.left, bars.right)
        }
    }
}

@TargetApi(Build.VERSION_CODES.R)
object Api30KeyboardHelper {
    fun switchToInputMethod(service: android.accessibilityservice.AccessibilityService?, id: String): Boolean =
        service?.softKeyboardController?.switchToInputMethod(id) == true
}

object PickerHelper {
    fun hasPhotoPicker(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Api30Impl.hasPhotoPicker()
        } else {
            false
        }
    }

    @TargetApi(Build.VERSION_CODES.R)
    private object Api30Impl {
        fun hasPhotoPicker(): Boolean =
            android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2
    }
}

object MediaThumbnailHelper {
    fun loadThumbnail(context: android.content.Context, uri: android.net.Uri, size: android.util.Size): android.graphics.Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { context.contentResolver.loadThumbnail(uri, size, null) }.getOrNull()
        } else {
            null
        }
    }
}

@TargetApi(Build.VERSION_CODES.Q)
object Api29UiHelper {
    fun cursor(field: android.widget.TextView, color: Int, cursorWidth: Int, cornerRadius: Float) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            field.textCursorDrawable = android.graphics.drawable.GradientDrawable().apply {
                setColor(color)
                setSize(cursorWidth, 0)
                this.cornerRadius = cornerRadius
            }
        }
        field.highlightColor = (color and 0xFFFFFF) or 0x40000000
        field.textSelectHandle?.mutate()?.let { it.setTint(color); field.setTextSelectHandle(it) }
        field.textSelectHandleLeft?.mutate()?.let { it.setTint(color); field.setTextSelectHandleLeft(it) }
        field.textSelectHandleRight?.mutate()?.let { it.setTint(color); field.setTextSelectHandleRight(it) }
    }
}
