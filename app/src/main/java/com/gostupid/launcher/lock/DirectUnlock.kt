package com.gostupid.launcher.lock

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.hardware.fingerprint.FingerprintManager
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.trust.TrustAgentService
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

private const val TAG = "DirectUnlock"

/**
 * Lets a fingerprint read on GoStupid's lock screen unlock the phone, with no Android prompt.
 *
 * How it stays safe:
 *  - The fingerprint is matched by the phone's secure sensor; GoStupid only hears "yes" or "no".
 *  - Android only accepts the unlock when it would accept a fingerprint anyway. After a reboot, or
 *    when it wants the PIN again, the unlock is refused and GoStupid falls back to Android's prompt.
 *  - The trust is "renewable": Android drops it every time the phone locks, so it can never keep
 *    the phone open. [checkLocked] verifies that, and switches the whole thing off if it's ever wrong.
 */
object DirectUnlock {
    private const val PREFS = "layout"
    private val main = Handler(Looper.getMainLooper())
    private var cancel: CancellationSignal? = null
    private var screenOffAt = 0L

    /** The user's switch (Settings → Layout). */
    var enabled by mutableStateOf(true)
        private set
    /** Set if the lock check ever found the phone left open; direct unlock stays off after that. */
    var unsafe by mutableStateOf(false)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("direct_unlock", true)
        unsafe = p.getBoolean("direct_unlock_unsafe", false)
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        if (value) unsafe = false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("direct_unlock", value).putBoolean("direct_unlock_unsafe", unsafe).apply()
        if (value) setup(context) else { stopListening(); GoTrustAgent.instance?.release() }
    }

    val active get() = enabled && !unsafe

    /** The last thing that happened, shown in Settings so problems can be reported without a computer. */
    var last by mutableStateOf("Not tried yet")
        private set
    fun note(what: String) { last = what; Log.i(TAG, what) }

    /** Plain-words state of each part direct unlock needs. */
    fun status(context: Context): String {
        load(context)
        val fm = context.getSystemService(FingerprintManager::class.java)
        val enrolled = runCatching { fm != null && fm.isHardwareDetected && fm.hasEnrolledFingerprints() }.getOrDefault(false)
        val listed = runCatching { enabledAgents(context).contains(ComponentName(context, GoTrustAgent::class.java)) }.getOrNull()
        val agent = GoTrustAgent.instance
        return listOf(
            if (enrolled) "fingerprint ok" else "no fingerprint enrolled",
            when (listed) { true -> "service allowed"; false -> "service not allowed"; null -> "can't read system list" },
            when { agent == null -> "service not started"; agent.canRenew -> "service running"; else -> "service running, but this Android can't renew trust" },
            "last: $last",
            permissions(context).replace("=yes", " ✓").replace("=NO", " ✗").replace("_", " ").lowercase(),
        ).joinToString(" · ")
    }

    private fun lockUtils(context: Context): Any = Class.forName("com.android.internal.widget.LockPatternUtils").getConstructor(Context::class.java).newInstance(context)
    private val userId get() = android.os.Process.myUserHandle().hashCode()

    @Suppress("UNCHECKED_CAST")
    private fun enabledAgents(context: Context): Collection<ComponentName> =
        lockUtils(context).let { it.javaClass.getMethod("getEnabledTrustAgents", Int::class.javaPrimitiveType).invoke(it, userId) as? Collection<ComponentName> } ?: emptyList()

    /** True when everything is in place: switched on, Android has started our agent, a fingerprint is enrolled. */
    fun ready(context: Context): Boolean {
        load(context)
        if (!active || GoTrustAgent.instance == null) return false
        val fm = context.getSystemService(FingerprintManager::class.java) ?: return false
        return runCatching { fm.isHardwareDetected && fm.hasEnrolledFingerprints() }.getOrDefault(false)
    }

    /**
     * Tells Android that GoStupid may act as a trust agent. This is a system setting only a
     * system-signed app can write; anywhere else it fails quietly and direct unlock stays unavailable.
     */
    fun setup(context: Context) {
        load(context)
        if (!active) return
        if (GoTrustAgent.instance != null) return
        runCatching {
            val me = ComponentName(context, GoTrustAgent::class.java)
            val utils = lockUtils(context)
            val current = enabledAgents(context)
            if (me !in current) {
                utils.javaClass.getMethod("setEnabledTrustAgents", Collection::class.java, Int::class.javaPrimitiveType).invoke(utils, current + me, userId)
                note("Asked Android to allow the unlock service")
            }
            // Nudge Android to (re)start its trust agents, in case it hasn't picked ours up yet.
            runCatching {
                val tm = context.getSystemService("trust")
                tm?.javaClass?.getMethod("reportEnabledTrustAgentsChanged", Int::class.javaPrimitiveType)?.invoke(tm, userId)
            }
        }.onFailure {
            val why = it.cause ?: it
            Log.w(TAG, "Direct route refused: ${why.javaClass.simpleName}: ${why.message}; permissions: ${permissions(context)}")
            reinitialise(context)
        }
    }

    private val NEEDED = listOf("PROVIDE_TRUST_AGENT", "ACCESS_KEYGUARD_SECURE_STORAGE", "USE_BIOMETRIC_INTERNAL", "WRITE_SECURE_SETTINGS", "USE_BIOMETRIC")

    /** Which of the system permissions this phone has actually granted, e.g. "PROVIDE_TRUST_AGENT=yes". */
    fun permissions(context: Context) = NEEDED.joinToString(" ") { p ->
        "$p=" + if (context.checkSelfPermission("android.permission.$p") == android.content.pm.PackageManager.PERMISSION_GRANTED) "yes" else "NO"
    }

    /**
     * The second route. When Android sets up trust agents for the first time it switches on every
     * one that is part of the system, which GoStupid is on GoStupidOS. Clearing its "already set
     * up" marker makes it do that again at the next restart. Done once; after that we just wait.
     */
    private fun reinitialise(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean("trust_reinit_asked", false)) { note("Waiting for a restart so Android starts the unlock service"); return }
        runCatching {
            Settings.Secure.putInt(context.contentResolver, "trust_agents_initialized", 0)
            prefs.edit().putBoolean("trust_reinit_asked", true).apply()
            note("Asked Android to set up unlock services again: restart the phone once")
        }.onFailure { note("Couldn't ask Android to set up unlock services: ${it.javaClass.simpleName}: ${it.message}") }
    }

    /** Listens for a finger on the sensor. One result per call: start again after each. */
    fun listen(context: Context, onMatch: () -> Unit, onMiss: () -> Unit, onStopped: () -> Unit) {
        stopListening()
        val fm = context.getSystemService(FingerprintManager::class.java) ?: return onStopped()
        val signal = CancellationSignal().also { cancel = it }
        runCatching {
            fm.authenticate(null, signal, 0, object : FingerprintManager.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: FingerprintManager.AuthenticationResult?) { cancel = null; onMatch() }
                override fun onAuthenticationFailed() = onMiss()
                override fun onAuthenticationError(code: Int, message: CharSequence?) {
                    if (cancel === signal) cancel = null
                    if (code != FingerprintManager.FINGERPRINT_ERROR_CANCELED) { note("Reader stopped: $message ($code)"); onStopped() }
                }
            }, null)
        }.onFailure { note("Couldn't start the reader: ${it.javaClass.simpleName}"); cancel = null; onStopped() }
    }

    fun stopListening() {
        runCatching { cancel?.cancel() }
        cancel = null
    }

    /** A fingerprint matched: ask Android to unlock. False if there's no agent to ask through. */
    fun unlock(): Boolean = GoTrustAgent.instance?.unlock() ?: false

    fun onScreenOff(context: Context) {
        stopListening()
        screenOffAt = SystemClock.elapsedRealtime()
        val wait = lockDelay(context) + 3_000
        main.postDelayed({ checkLocked(context, wait) }, wait)
    }

    fun onScreenOn(context: Context) = checkLocked(context, lockDelay(context) + 3_000)

    private fun lockDelay(context: Context) =
        runCatching { Settings.Secure.getLong(context.contentResolver, "lock_screen_lock_after_timeout", 5_000) }.getOrDefault(5_000).coerceIn(0, 30 * 60_000)

    /**
     * The safety check. Once the screen has been off longer than the lock delay, a phone with a PIN
     * must be locked. If it isn't while our trust is in play, our trust is keeping it open: take it
     * back and switch direct unlock off for good.
     */
    private fun checkLocked(context: Context, wait: Long) {
        if (!active || screenOffAt == 0L || GoTrustAgent.instance == null) return
        if (SystemClock.elapsedRealtime() - screenOffAt < wait) return
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        // Only judge a phone that hasn't been unlocked since the screen went off.
        if (!LockState.locked || LockState.leaving) return
        if (keyguard.isDeviceSecure && !keyguard.isDeviceLocked) {
            Log.e(TAG, "Phone was left unlocked after the screen went off; turning direct unlock off")
            GoTrustAgent.instance?.release()
            unsafe = true
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("direct_unlock_unsafe", true).apply()
        }
    }
}

/**
 * Android binds this (and only Android can). While the phone is unlocked it holds "renewable"
 * trust, which Android downgrades the moment the phone locks. A matching fingerprint on GoStupid's
 * lock renews it, and that renewal is what unlocks the phone.
 */
class GoTrustAgent : TrustAgentService() {
    companion object {
        @Volatile var instance: GoTrustAgent? = null
            private set

        private fun flag(name: String): Int? = runCatching { TrustAgentService::class.java.getField(name).getInt(null) }.getOrNull()
    }

    // Read from the phone's own Android, never assumed. Without the renewable flag we never grant
    // trust at all: plain trust would keep the phone open.
    private val renewable = flag("FLAG_GRANT_TRUST_TEMPORARY_AND_RENEWABLE")
    val canRenew get() = renewable != null
    private val byUser = flag("FLAG_GRANT_TRUST_INITIATED_BY_USER") ?: 0
    private val dismiss = flag("FLAG_GRANT_TRUST_DISMISS_KEYGUARD") ?: 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        DirectUnlock.note("Android started the unlock service (renewable trust: ${renewable != null})")
        runCatching { setManagingTrust(true) }
        if (!getSystemService(KeyguardManager::class.java).isDeviceLocked) hold()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** The phone was just unlocked (by PIN, fingerprint, or us): hold renewable trust until it locks again. */
    override fun onDeviceUnlocked() = hold()

    private fun hold() {
        val r = renewable ?: return
        if (!DirectUnlock.active) return
        runCatching { grantTrust("GoStupid", 0, r) }.onFailure { Log.w(TAG, "Couldn't hold trust", it) }
    }

    fun unlock(): Boolean {
        val r = renewable ?: return false
        if (!DirectUnlock.active) return false
        return runCatching { grantTrust("Fingerprint", 0, r or byUser or dismiss); true }
            .onFailure { Log.w(TAG, "Couldn't renew trust", it) }.getOrDefault(false)
    }

    fun release() { runCatching { revokeTrust() } }
}
