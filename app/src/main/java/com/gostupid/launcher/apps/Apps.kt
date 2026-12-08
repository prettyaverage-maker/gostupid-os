package com.gostupid.launcher.apps

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gostupid.launcher.Product
import com.gostupid.launcher.together.Word
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Another app on the phone. [size] is the app itself, not what it has stored; [opened] is when you last opened it from GoStupid. */
data class AppInfo(val label: String, val packageName: String, val installed: Long = 0, val size: Long = 0, val opened: Long = 0)

/** The order the app list is in. Tapping the word moves to the next. */
enum class Sort(val word: String) {
    Name("A–Z"), Recent("RECENT"), Newest("NEWEST"), Size("SIZE");
    fun next() = entries[(ordinal + 1) % entries.size]
}

/**
 * The app list as shown: hidden apps left out (or only them, for the hidden page), narrowed to what's
 * typed, in the chosen order. A typed word matches the start of any word of the name first, then anywhere.
 */
fun arrange(apps: List<AppInfo>, sort: Sort, query: String = "", hidden: Set<String> = emptySet(), onlyHidden: Boolean = false): List<AppInfo> {
    val q = query.trim().lowercase()
    val shown = apps.filter { (it.packageName in hidden) == onlyHidden }
    val sorted = when (sort) {
        Sort.Name -> shown.sortedBy { it.label.lowercase() }
        Sort.Recent -> shown.sortedWith(compareByDescending<AppInfo> { it.opened }.thenBy { it.label.lowercase() })
        Sort.Newest -> shown.sortedWith(compareByDescending<AppInfo> { it.installed }.thenBy { it.label.lowercase() })
        Sort.Size -> shown.sortedWith(compareByDescending<AppInfo> { it.size }.thenBy { it.label.lowercase() })
    }
    if (q.isEmpty()) return sorted
    val (starts, rest) = sorted.filter { q in it.label.lowercase() }.partition { a -> a.label.lowercase().split(' ', '-', '.').any { it.startsWith(q) } }
    return starts + rest
}

/** What the list says beside an app, for the order it's in: nothing for A–Z, since the name says it. */
fun beside(app: AppInfo, sort: Sort, now: Long = System.currentTimeMillis()): String = when (sort) {
    Sort.Name -> ""
    Sort.Recent -> if (app.opened <= 0) "" else ago(now - app.opened)
    Sort.Newest -> if (app.installed <= 0) "" else SimpleDateFormat(if (now - app.installed > 300L * 86_400_000) "MMM yyyy" else "d MMM", Locale.getDefault()).format(Date(app.installed))
    Sort.Size -> megabytes(app.size)
}

fun megabytes(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1e9)
    bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
    else -> "<1 MB"
}

private fun ago(ms: Long): String = when {
    ms < 3_600_000 -> "${(ms / 60_000).coerceAtLeast(1)}m"
    ms < 86_400_000 -> "${ms / 3_600_000}h"
    else -> "${ms / 86_400_000}d"
}

/**
 * What GoStupid remembers about the other apps: which are hidden, which sit on the home screen, the
 * order the list is in, and when each was last opened from here. All of it stays on the phone.
 */
object AppShelf {
    /** The home screen holds this many names at most, so each stays big enough to press. */
    const val HOME_MAX = 12

    /** Bumped on every change, so the home screen and the list redraw. */
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("apps", Context.MODE_PRIVATE)
    private fun list(context: Context, key: String) = prefs(context).getString(key, "").orEmpty().split('\n').filter { it.isNotBlank() }
    private fun save(context: Context, key: String, values: Collection<String>) {
        prefs(context).edit().putString(key, values.joinToString("\n")).apply(); version++
    }

    fun hidden(context: Context): Set<String> = list(context, "hidden").toSet()

    /** Hiding an app also takes it off the home screen. It stays installed and can be shown again. */
    fun setHidden(context: Context, packageName: String, hide: Boolean) {
        if (hide) save(context, "home", homeApps(context) - packageName)
        save(context, "hidden", if (hide) hidden(context) + packageName else hidden(context) - packageName)
    }

    fun sort(context: Context): Sort = runCatching { Sort.valueOf(prefs(context).getString("sort", null) ?: "Name") }.getOrDefault(Sort.Name)
    fun setSort(context: Context, sort: Sort) { prefs(context).edit().putString("sort", sort.name).apply(); version++ }

    /** GoStupid's own tools on the home screen: the product's, less any you've taken off. */
    fun homeWords(context: Context): List<Word> = list(context, "off").toSet().let { off -> Product.words.filterNot { it.name in off } }

    /** Other apps on the home screen, in the order you added them. */
    fun homeApps(context: Context): List<String> = list(context, "home")

    private fun room(context: Context) = homeWords(context).size + homeApps(context).size < HOME_MAX

    /** Puts a tool on the home screen or takes it off. False if the home screen is full. */
    fun setWordOnHome(context: Context, word: Word, on: Boolean): Boolean {
        val off = list(context, "off").toSet()
        if (on && word.name in off && !room(context)) return false
        save(context, "off", if (on) off - word.name else off + word.name)
        return true
    }

    /** Puts an app on the home screen or takes it off. False if the home screen is full. */
    fun setAppOnHome(context: Context, packageName: String, on: Boolean): Boolean {
        val home = homeApps(context)
        if (on && packageName !in home && !room(context)) return false
        save(context, "home", if (on) (home - packageName) + packageName else home - packageName)
        return true
    }

    private fun opened(context: Context): Map<String, Long> =
        prefs(context).getStringSet("opened", emptySet()).orEmpty().mapNotNull { e -> e.substringAfterLast(':').toLongOrNull()?.let { e.substringBeforeLast(':') to it } }.toMap()

    /** Every other app with a launcher icon, hidden ones included. */
    fun load(context: Context): List<AppInfo> = runCatching {
        val pm = context.packageManager
        val opened = opened(context)
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { r ->
                val name = r.activityInfo.packageName
                val app = r.activityInfo.applicationInfo
                val files = listOfNotNull(app?.sourceDir) + app?.splitSourceDirs.orEmpty()
                AppInfo(
                    label = r.loadLabel(pm).toString(), packageName = name,
                    installed = runCatching { pm.getPackageInfo(name, 0).firstInstallTime }.getOrDefault(0),
                    size = files.sumOf { runCatching { File(it).length() }.getOrDefault(0) },
                    opened = opened[name] ?: 0,
                )
            }
    }.getOrDefault(emptyList())

    /** Opens an app and remembers when. False if the phone has nothing to open for it. */
    fun launch(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        if (runCatching { context.startActivity(intent) }.isFailure) return false
        prefs(context).edit().putStringSet("opened", (opened(context) + (packageName to System.currentTimeMillis())).map { "${it.key}:${it.value}" }.toSet()).apply()
        return true
    }

    /** Android's own page for an app: permissions, storage, force stop. */
    fun info(context: Context, packageName: String) = runCatching {
        context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    /** Asks Android to uninstall an app. Android asks you to confirm; GoStupid can't remove anything by itself. */
    fun uninstall(context: Context, packageName: String) = runCatching {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
