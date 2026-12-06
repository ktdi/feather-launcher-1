package app.featherlauncher

import android.view.KeyEvent

/** The keypad, read the same way everywhere. */
object Keys {
    /** OK: the middle of the arrows, or Enter. */
    fun isOk(code: Int) = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER

    /**
     * Moving or sizing something with the arrows: each arrow pressed is a [step] (one column or
     * row, -1 or 1), OK or Menu let go puts it down ([done]), Back let go puts it back ([undo]).
     * Every other key is swallowed meanwhile; returns true.
     */
    fun move(event: KeyEvent, step: (dx: Int, dy: Int) -> Unit, done: () -> Unit, undo: () -> Unit = done): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP && !event.isCanceled
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) step(-1, 0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) step(1, 0)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) step(0, -1)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) step(0, 1)
            KeyEvent.KEYCODE_MENU -> if (up) done()
            KeyEvent.KEYCODE_BACK -> if (up) undo()
            else -> if (isOk(event.keyCode) && up) done()
        }
        return true
    }
}
