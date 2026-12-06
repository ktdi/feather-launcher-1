package app.featherlauncher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reading pictures for the wallpaper pages: from files no bigger than they're shown, so a
 * camera photo doesn't fill the memory, and from the web with the same timeouts everywhere.
 */
object Pictures {
    /** [file]'s width and height, read without the picture itself; 0 by 0 when it isn't one. */
    fun size(file: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth.coerceAtLeast(0) to bounds.outHeight.coerceAtLeast(0)
    }

    /**
     * How many times smaller to read a [width] by [height] picture (a power of two, as Android
     * reads them) while it still covers [w] by [h]. A [h] of 0 only minds the width.
     */
    fun sample(width: Int, height: Int, w: Int, h: Int = 0): Int {
        var sample = 1
        while (width / (sample * 2) >= w && height / (sample * 2) >= h) sample *= 2
        return sample
    }

    /** [file]'s picture, read no bigger than needed to cover [w] by [h]; null if it can't be read. */
    fun decodeSampled(file: File, w: Int, h: Int = 0): Bitmap? = runCatching {
        if (!file.exists()) return null
        val (width, height) = size(file)
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample(width, height, w, h) })
    }.getOrNull()

    /** A connection to [url] that gives up rather than waiting forever on a bad network. */
    fun connect(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        instanceFollowRedirects = true
    }

    /** The picture at [url]; null offline. */
    fun download(url: String): Bitmap? = runCatching { connect(url).inputStream.use(BitmapFactory::decodeStream) }.getOrNull()
}
