package me.magnum.melonds.ui.emulator.input

import android.view.KeyEvent
import android.view.MotionEvent

interface INativeInputListener {
    fun onKeyEvent(keyEvent: KeyEvent): Boolean
    fun onMotionEvent(motionEvent: MotionEvent): Boolean

    /**
     * Releases all inputs that are currently held. Called when input events stop being delivered to this listener.
     */
    fun releaseAllInputs()
}