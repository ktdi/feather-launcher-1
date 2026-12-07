package app.featherlauncher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.ext.SdkExtensions
import android.provider.MediaStore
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

    /**
     * The system's photo picker, for choosing [many] photos or one. It needs no permission and
     * shows only what's chosen to the app, for when Feather may not read the phone's photos.
     * Android 11 and 12 get it from a system update; phones without it use the file picker,
     * which works the same way.
     */
    fun picker(many: Boolean): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2) {
            Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*").apply {
                if (many) putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MediaStore.getPickImagesMaxLimit())
            }
        } else {
            Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many)
        }

    /** A connection to [url] that gives up rather than waiting forever on a bad network. */
    fun connect(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        instanceFollowRedirects = true
    }

    /** The picture at [url]; null offline. */
    fun download(url: String): Bitmap? = runCatching { connect(url).inputStream.use(BitmapFactory::decodeStream) }.getOrNull()
}
