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

    fun claim(context: Context) {
        val rm = context.getSystemService(RoleManager::class.java)
        wanted.filter { !rm.isRoleHeld(it) && rm.isRoleAvailable(it) }.forEach { role ->
            runCatching {
                val add = RoleManager::class.java.getMethod(
                    "addRoleHolderAsUser", String::class.java, String::class.java, Int::class.javaPrimitiveType,
                    UserHandle::class.java, Executor::class.java, Consumer::class.java,
                )
                add.invoke(rm, role, context.packageName, 0, Process.myUserHandle(), context.mainExecutor, Consumer<Boolean> { })
            }
        }
    }
}
