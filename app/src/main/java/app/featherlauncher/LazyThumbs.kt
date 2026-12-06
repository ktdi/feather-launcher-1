package app.featherlauncher

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import java.util.concurrent.Executors

/**
 * The pictures of a page's tiles (the wallpaper gallery, Photo Shuffle's albums and photos),
 * read only as their tiles come within a screen of what's showing, across and down, and kept
 * once read, up to [cacheBytes]. Each picture is read once, however many tiles want it.
 */
class LazyThumbs(private val root: View, cacheBytes: Int) {
    private val cache = object : LruCache<String, Bitmap>(cacheBytes) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /**
     * Many at once, so the first rows fill in quickly and nothing waits behind them; behind
     * what's on screen, so scrolling stays smooth while they do.
     */
    private val io = Executors.newFixedThreadPool(8) { work ->
        Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); work.run() }
    }
    private val main = Handler(Looper.getMainLooper())

    private class Tile(val view: ImageView, val key: String, val read: () -> Bitmap?)
    /** Tiles not near the screen yet; their pictures are read as they come near ([loadNearby]). */
    private val unloaded = ArrayList<Tile>()
    /** Tiles waiting for their pictures, by key. */
    private val waiting = HashMap<String, MutableList<ImageView>>()
    private val spot = IntArray(2)

    init {
        root.viewTreeObserver.addOnScrollChangedListener { loadNearby() }
        root.viewTreeObserver.addOnGlobalLayoutListener { loadNearby() }
    }

    /** The picture kept for [key], if it's been read. */
    operator fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    /**
     * Shows [key]'s picture on [tile]: at once if it's been read, otherwise once the tile comes
     * near the screen, read by [read] in the background.
     */
    fun show(tile: ImageView, key: String, read: () -> Bitmap?) {
        cache.get(key)?.let { return tile.setImageBitmap(it) }
        unloaded += Tile(tile, key, read)
    }

    /** Forgets the tiles still waiting to come near, as the page is drawn again without them. */
    fun clear() = unloaded.clear()

    /** Stops reading, as the page closes. */
    fun close() {
        io.shutdownNow()
    }

    /** Reads the pictures of tiles within a screen of what's showing, across and down. */
    private fun loadNearby() {
        val w = root.width
        val h = root.height
        if (w == 0 || unloaded.isEmpty() || io.isShutdown) return
        val each = unloaded.iterator()
        while (each.hasNext()) {
            val tile = each.next()
            val view = tile.view
            if (!view.isAttachedToWindow || view.width == 0) continue
            view.getLocationInWindow(spot)
            if (spot[0] + view.width < -w || spot[0] > 2 * w || spot[1] + view.height < -h || spot[1] > 2 * h) continue
            each.remove()
            load(tile)
        }
    }

    private fun load(tile: Tile) {
        val key = tile.key
        cache.get(key)?.let { return tile.view.setImageBitmap(it) }
        waiting[key]?.let { it += tile.view; return }
        waiting[key] = mutableListOf(tile.view)
        io.execute {
            val bitmap = runCatching(tile.read).getOrNull()
            main.post {
                if (bitmap != null) cache.put(key, bitmap)
                waiting.remove(key)?.forEach { if (bitmap != null) it.setImageBitmap(bitmap) }
            }
        }
    }
}
