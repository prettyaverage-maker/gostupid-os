package com.gostupid.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import com.gostupid.launcher.system.Handoff
import com.gostupid.launcher.together.Word

/**
 * GoStupid Launcher: a home screen over a phone that stays itself. Calls, texts, mail and the wallet
 * are the phone's own apps, one word away; notes, camera, maps and music are GoStupid's. It asks for
 * nothing to do with texts or the call log. The OS's version of this file is in src/os.
 */
object Product {
    const val NAME = "GoStupid Launcher"
    /** The phone keeps its own lock screen, phone and messaging apps, and its own switches. */
    const val WHOLE_PHONE = false

    /** The home screen, top to bottom. */
    val words = listOf(Word.Phone, Word.Messages, Word.Mail, Word.Wallet, Word.Camera, Word.Notes, Word.Maps, Word.Music)

    /** All it asks for: names for say-it, the camera, where you are for the map, and to show its alarms. */
    val permissions = listOf(
        Manifest.permission.READ_CONTACTS, Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    /** The phone's own app for a word, or null where the word is GoStupid's own tool. */
    fun handoff(context: Context, word: Word): Intent? = when (word) {
        Word.Phone -> Handoff.dialer()
        Word.Messages -> Handoff.messaging(context)
        Word.Mail -> Handoff.mail()
        Word.Wallet -> Handoff.wallet(context)
        else -> null
    }
}
