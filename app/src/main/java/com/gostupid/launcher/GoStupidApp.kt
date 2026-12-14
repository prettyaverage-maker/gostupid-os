package com.gostupid.launcher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.gostupid.launcher.lock.LockState
import com.gostupid.launcher.system.Sound

class GoStupidApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Product.WHOLE_PHONE) com.gostupid.launcher.lock.DirectUnlock.setup(this)
        // Ask to be the phone and messaging app straight away, not only when the home screen opens.
        if (Product.WHOLE_PHONE) runCatching { com.gostupid.launcher.system.Roles.claim(this) }
        // GoStupid's keyboard is the phone's keyboard unless it's been switched off in Settings.
        if (Product.WHOLE_PHONE && com.gostupid.launcher.keyboard.KeyboardSetup.wanted(this)) com.gostupid.launcher.keyboard.KeyboardSetup.apply(this, true)
        // One pick-up per unlock, for "This week" on home. GoStupidOS counts its own lock stepping aside;
        // the launcher has no lock, so it counts Android saying the phone was unlocked (further down).
        if (Product.WHOLE_PHONE) LockState.onUnlock = { com.gostupid.launcher.system.Pickups.note(this) }
        // Screen-off is only delivered to receivers registered at runtime, so the app process holds this one.
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                com.gostupid.launcher.sayit.SayModel.release()
                // The launcher leaves locking to the phone.
                if (!Product.WHOLE_PHONE) return
                if (Sound.inCall(context)) return
                LockState.lock()
                com.gostupid.launcher.sayit.SayModel.release()
                com.gostupid.launcher.lock.DirectUnlock.onScreenOff(context)
                com.gostupid.launcher.lock.LiftToWake.arm(context)
                // Device owners may start activities from the background, so the lock screen is ready on wake.
                runCatching {
                    context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        // Android's own lock is the real one. Once you've unlocked it (the PIN after boot, or a fingerprint),
        // GoStupid's lock steps aside too, so you never unlock twice.
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                LockState.release()
                if (!Product.WHOLE_PHONE) com.gostupid.launcher.system.Pickups.note(context)
            }
        }, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                com.gostupid.launcher.lock.DirectUnlock.onScreenOn(context)
                com.gostupid.launcher.lock.LiftToWake.disarm(context)
                LockState.wakes++
            }
        }, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}
