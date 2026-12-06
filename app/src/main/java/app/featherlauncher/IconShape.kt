package app.featherlauncher

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** How icons are drawn: as the app made them, dark (iOS-style), or one color in the accent. */
enum class IconLook { NORMAL, DARK, TINTED }

/**
 * [corner]: about how round an icon's corners are, as a share of its size. Everything on the
 * home screen with corners takes them from it (see [AppIconView.corner]).
 */
enum class IconShape(val label: String, val corner: Float) {
    SQUIRCLE("Squircle", 0.28f),
    ROUNDED("Rounded", 0.26f),
    CIRCLE("Circle", 0.5f),
    SQUARE("Square", 0.12f);

    fun path(size: Float): Path = Path().apply {
        when (this@IconShape) {
            SQUIRCLE -> {
                // Superellipse: smoother corners than a rounded rectangle.
                val r = size / 2
                val n = 4.0
                for (i in 0..120) {
                    val t = 2 * Math.PI * i / 120
                    val c = cos(t)
                    val s = sin(t)
                    val x = r + r * sign(c) * abs(c).pow(2 / n)
                    val y = r + r * sign(s) * abs(s).pow(2 / n)
                    if (i == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat())
                }
                close()
            }
            ROUNDED -> addRoundRect(0f, 0f, size, size, size * 0.26f, size * 0.26f, Path.Direction.CW)
            CIRCLE -> addCircle(size / 2, size / 2, size / 2, Path.Direction.CW)
            SQUARE -> addRoundRect(0f, 0f, size, size, size * 0.12f, size * 0.12f, Path.Direction.CW)
        }
    }

    /**
     * Draws an app icon into this shape, so every icon on the phone has the same outline.
     * [look] DARK puts the icon's symbol on a deep charcoal plate; TINTED draws the symbol in
     * [tint] on that plate.
     */
    fun render(drawable: Drawable, size: Int, look: IconLook = IconLook.NORMAL, tint: Int = 0, monochrome: Drawable? = null): Bitmap {
        // Dark and tinted icons are cut out at twice the size and scaled down, for smooth edges.
        if (look != IconLook.NORMAL) {
            val big = renderAt(drawable, size * 2, look, tint, monochrome)
            return Bitmap.createScaledBitmap(big, size, size, true).also { if (it !== big) big.recycle() }
        }
        return renderAt(drawable, size, look, tint, monochrome)
    }

    private fun renderAt(drawable: Drawable, size: Int, look: IconLook, tint: Int, monochrome: Drawable?): Bitmap {
        val layers = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(layers)
        val legacyWithOwnShape: Boolean
        if (drawable is AdaptiveIconDrawable) {
            // Adaptive layers are 108dp with the visible 72dp in the middle.
            val inset = size / 4
            if (look == IconLook.NORMAL) {
                drawable.background?.run { setBounds(-inset, -inset, size + inset, size + inset); draw(canvas) }
                drawable.foreground?.run { setBounds(-inset, -inset, size + inset, size + inset); draw(canvas) }
            } else {
                IconLooks.drawAdaptive(canvas, drawable, size, inset, look, tint, monochrome)
            }
            legacyWithOwnShape = false
        } else {
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            legacyWithOwnShape = showsThrough(layers)
        }
        // An old-style full picture: its plate is lifted out the same way as for adaptive icons.
        if (look != IconLook.NORMAL && drawable !is AdaptiveIconDrawable && !legacyWithOwnShape) IconLooks.darkenWhole(layers)

        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(out)
        val path = path(size.toFloat())
        if (legacyWithOwnShape) {
            // Old-style icon with its own outline: put it on a tile of our shape (white, or charcoal when dark).
            outCanvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (look == IconLook.NORMAL) Color.WHITE else IconLooks.PLATE_TOP
            })
            val pad = (size * 0.16f).toInt()
            drawable.setBounds(pad, pad, size - pad, size - pad)
            drawable.draw(outCanvas)
        } else {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            outCanvas.drawPath(path, paint)
        }
        layers.recycle()
        return out
    }

    /**
     * Whether any of [icon]'s see-through parts would show once it's cut to this shape. An old-style
     * icon whose own outline is cut away by ours (a full square, or rounded corners that fit
     * within ours) has a background and is cut out like any other; one that would leave gaps (a
     * logo, a round icon in a squircle, a picture with a margin) has its own shape.
     */
    private fun showsThrough(icon: Bitmap): Boolean {
        val size = icon.width
        val mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(mask).drawPath(path(size.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG))
        val inside = IntArray(size * size).also { mask.getPixels(it, 0, size, 0, 0, size, size) }
        mask.recycle()
        val pixels = IntArray(size * size).also { icon.getPixels(it, 0, size, 0, 0, size, size) }
        // How much of the shape is see-through, in whole pixels, leaving out the shape's own soft
        // edge. Where the icon's outline and ours meet (a round icon in the circle), its soft edge
        // leaves a ring about a pixel wide, so up to about that much is allowed.
        var clear = 0f
        for (i in pixels.indices) {
            if (Color.alpha(inside[i]) < 255) continue
            clear += (255 - Color.alpha(pixels[i])) / 255f
        }
        return clear > size * 2f
    }
}

/**
 * A folder's icon, [size] px: [fill] in this shape with up to four of its apps' [icons] small
 * inside, two by two. The same on the home screen and in previews of it.
 */
fun IconShape.folder(size: Int, fill: Int, icons: List<android.graphics.Bitmap?>): android.graphics.Bitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawPath(path(size.toFloat()), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill })
    val pad = size * 0.17f
    val gap = size * 0.07f
    val mini = folderMini(size)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    icons.take(4).forEachIndexed { i, icon ->
        if (icon == null) return@forEachIndexed
        val x = pad + (i % 2) * (mini + gap)
        val y = pad + (i / 2) * (mini + gap)
        canvas.drawBitmap(icon, null, android.graphics.RectF(x, y, x + mini, y + mini), paint)
    }
    return bitmap
}

/** How big each app is drawn inside a folder's icon of [size] px. */
fun folderMini(size: Int) = (size - 2 * size * 0.17f - size * 0.07f) / 2
