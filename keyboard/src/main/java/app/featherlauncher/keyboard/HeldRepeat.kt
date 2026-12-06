package app.featherlauncher.keyboard

import android.os.Handler
import android.os.Looper
import android.view.ViewConfiguration

/**
 * Something done again and again while a key is held: delete, on the keys, in the emoji and with
 * Back on a phone with number keys. They all start after the same hold and go at the same
 * pace, so holding feels the same everywhere. [action] says whether to keep going.
 */
class HeldRepeat(private val action: () -> Boolean) {
    private val handler = Handler(Looper.getMainLooper())
    private val next = object : Runnable {
        override fun run() {
            if (action()) handler.postDelayed(this, REPEAT_MS)
        }
    }

    /** Starts repeating once the key has been held [holdMs] (the press itself did the first one). */
    fun start() {
        stop()
        handler.postDelayed(next, holdMs())
    }

    fun stop() = handler.removeCallbacks(next)

    companion object {
        /** How often it's done again while held. */
        const val REPEAT_MS = 50L

        /**
         * How long a key is held before it counts as held: the phone's own touch-and-hold delay,
         * which people who need longer can change in Accessibility settings.
         */
        fun holdMs() = ViewConfiguration.getLongPressTimeout().toLong()
    }
}
