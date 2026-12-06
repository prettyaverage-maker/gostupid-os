package com.gostupid.launcher.system

import android.app.role.RoleManager
import android.content.Context
import android.os.Process
import android.os.UserHandle
import java.util.concurrent.Executor
import java.util.function.Consumer

/**
 * Makes GoStupid the phone and messages app. On GoStupidOS the app is signed as part of the system,
 * so it can set the roles itself; anywhere else this quietly does nothing and the Phone screen
 * offers a button that asks you instead.
 */
object Roles {
    val wanted = listOf(RoleManager.ROLE_DIALER, RoleManager.ROLE_SMS)

    fun held(context: Context, role: String) = context.getSystemService(RoleManager::class.java).isRoleHeld(role)

    /** Asks Android to make GoStupid the phone and messaging app, and logs what it answered. */
    fun claim(context: Context) {
        val rm = context.getSystemService(RoleManager::class.java)
        wanted.forEach { role ->
            val held = runCatching { rm.isRoleHeld(role) }.getOrDefault(false)
            val available = runCatching { rm.isRoleAvailable(role) }.getOrDefault(false)
            if (held) return@forEach
            if (!available) { android.util.Log.w("GoRoles", "$role isn't available on this phone"); return@forEach }
            runCatching {
                val add = RoleManager::class.java.getMethod(
                    "addRoleHolderAsUser", String::class.java, String::class.java, Int::class.javaPrimitiveType,
                    UserHandle::class.java, Executor::class.java, Consumer::class.java,
                )
                add.invoke(rm, role, context.packageName, 0, Process.myUserHandle(), context.mainExecutor, Consumer<Boolean> { ok ->
                    android.util.Log.i("GoRoles", "Asked for $role: ${if (ok) "granted" else "refused"}")
                    if (ok && role == RoleManager.ROLE_SMS) com.gostupid.launcher.messages.SmsEvents.version++
                })
            }.onFailure { android.util.Log.w("GoRoles", "Couldn't ask for $role: ${(it.cause ?: it).javaClass.simpleName}: ${(it.cause ?: it).message}") }
        }
    }
}
