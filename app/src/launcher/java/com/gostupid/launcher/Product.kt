package com.gostupid.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import com.gostupid.launcher.system.Handoff
import com.gostupid.launcher.together.Word

/**
 * GoStupid Launcher: GoStupid's own screens on a Google Android phone that otherwise stays itself.
 * Phone, messages, calendar, notes, camera, maps and music are GoStupid's; mail and the wallet are the
 * phone's own apps, one word away (tap-to-pay only works inside the wallet app). The phone keeps its own
 * lock screen and switches. The OS's version of this file is in src/os.
 */
object Product {
    const val NAME = "GoStupid Launcher"
    /** The phone keeps its own lock screen and its own switches. */
    const val WHOLE_PHONE = false
    /**
     * Calls and texts go through GoStupid's own Phone and Messages (the user's choice, 2026-12-08). Set
     * either to false and that word opens the phone's own app instead, with numbers and words handed over.
     */
    const val OWN_CALLS = true
    const val OWN_TEXTS = true

    /** The home screen, top to bottom. */
    val words = listOf(Word.Phone, Word.Messages, Word.Calendar, Word.Mail, Word.Wallet, Word.Camera, Word.Notes, Word.Maps, Word.Music)

    /**
     * What it asks for. The calling and texting ones are also granted by Android when GoStupid is made
     * the phone's calling and messaging app, which Phone and Messages offer the first time they open.
     */
    val permissions = listOf(
        Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CALENDAR,
        Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG,
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS, Manifest.permission.ANSWER_PHONE_CALLS,
        Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS,
    )

    /** The phone's own app for a word, or null where the word is GoStupid's own tool. */
    fun handoff(context: Context, word: Word): Intent? = when (word) {
        Word.Phone -> if (OWN_CALLS) null else Handoff.dialer()
        Word.Messages -> if (OWN_TEXTS) null else Handoff.messaging(context)
        Word.Mail -> Handoff.mail()
        Word.Wallet -> Handoff.wallet(context)
        else -> null
    }
}
