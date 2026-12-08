package com.gostupid.launcher

import android.content.Context
import android.content.Intent
import com.gostupid.launcher.system.Privilege
import com.gostupid.launcher.together.Word

/**
 * GoStupidOS: GoStupid is the whole phone. Its own lock screen, phone and messages; nothing else on
 * the home screen. The launcher's version of this file is in src/launcher.
 */
object Product {
    const val NAME = "GoStupidOS"
    /** GoStupid is the phone: it locks it, rings and texts with it, and switches its radios. */
    const val WHOLE_PHONE = true
    /** Calls and texts go through GoStupid's own Phone and Messages. */
    const val OWN_CALLS = true
    const val OWN_TEXTS = true

    /** The home screen, top to bottom. */
    val words = listOf(Word.Phone, Word.Messages, Word.Camera, Word.Notes, Word.Maps, Word.Music)

    /** What an install that isn't the system's has to be allowed by hand (on GoStupidOS these are granted for it). */
    val permissions = Privilege.everything

    /** Every word here is GoStupid's own tool and opens in place. */
    @Suppress("UNUSED_PARAMETER")
    fun handoff(context: Context, word: Word): Intent? = null
}
