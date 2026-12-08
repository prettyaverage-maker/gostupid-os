package com.gostupid.launcher.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony

/**
 * The phone's own apps, for the things the launcher doesn't do itself. GoStupid only opens them: it
 * never reads their contents, and needs no permission to do this.
 */
object Handoff {
    /** Wallet apps, likeliest first. Whichever is installed is the one opened. */
    private val WALLETS = listOf(
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.samsung.android.spay",               // Samsung Wallet
        "com.google.android.apps.nbu.paisa.user", // Google Pay (India and others)
    )

    private fun fresh(intent: Intent) = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The phone's dialler, on its keypad. */
    fun dialer(): Intent = fresh(Intent(Intent.ACTION_DIAL))

    /** The dialler with a number filled in. You press call: nothing is rung for you. */
    fun dial(number: String): Intent = fresh(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    /** The phone's messaging app. */
    fun messaging(context: Context): Intent {
        val app = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        return app?.let { context.packageManager.getLaunchIntentForPackage(it) }?.let(::fresh)
            ?: fresh(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING))
    }

    /** A text to someone, written and waiting in the phone's messaging app. You press send. */
    fun text(number: String, body: String): Intent =
        fresh(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", body))

    /** The phone's mail app. */
    fun mail(): Intent = fresh(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL))

    /** The wallet app on this phone, or null if there isn't one. */
    fun wallet(context: Context): Intent? =
        WALLETS.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }?.let(::fresh)

    /** Opens it. False if the phone has nothing that answers. */
    fun open(context: Context, intent: Intent?): Boolean =
        intent != null && runCatching { context.startActivity(intent); true }.getOrDefault(false)
}
