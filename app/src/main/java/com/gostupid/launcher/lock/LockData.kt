package com.gostupid.launcher.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Whether GoStupid's lock screen is showing. Set when the screen turns off, cleared on unlock. */
object LockState {
    var locked by mutableStateOf(false)
    /** Camera opened from the lock screen: usable without unlocking, but the photo roll stays hidden. */
    var camera by mutableStateOf(false)
    /** Bumped on every unlock so the home screen can play its arrival animation. */
    var unlocks by mutableStateOf(0)

    /** The lock screen is playing its way out (letters into the camera); it calls [unlocked] and [left]. */
    var leaving by mutableStateOf(false)
    /** Bumped when the screen turns on or GoStupid comes back, so the lock can ask Android to listen for a fingerprint. */
    var wakes by mutableStateOf(0)

    /** Told of every unlock. The app sets it once, to count pick-ups. */
    var onUnlock: (() -> Unit)? = null

    fun unlocked() {
        if (locked) { unlocks++; onUnlock?.invoke() }
        locked = false
        camera = false
    }

    /** Android's lock has been unlocked: step aside, with the exit animation when there is one. */
    fun release() {
        if (!locked || leaving) return
        if (!camera) leaving = true else unlocked()
    }

    fun left() { leaving = false }

    fun lock() {
        locked = true
        leaving = false
        camera = false
    }
}
