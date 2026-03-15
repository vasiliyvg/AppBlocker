package com.example.appblocker.data

import android.content.Context
import androidx.core.content.edit

/**
 * Persists the set of package names the user has chosen to block.
 * Backed by SharedPreferences; a StringSet allows O(1) look-ups.
 */
class BlockedAppsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns an immutable snapshot of the blocked-package set. */
    fun getBlockedApps(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet()

    /** Adds [packageName] to the blocked set. */
    fun blockApp(packageName: String) {
        save(getBlockedApps().toMutableSet().apply { add(packageName) })
    }

    /** Removes [packageName] from the blocked set. */
    fun unblockApp(packageName: String) {
        save(getBlockedApps().toMutableSet().apply { remove(packageName) })
    }

    /** Returns true if [packageName] is currently blocked. */
    fun isBlocked(packageName: String): Boolean = packageName in getBlockedApps()

    /** Replaces the entire blocked set — useful for bulk updates and tests. */
    fun setBlockedApps(packages: Set<String>) = save(packages)

    // ── Internal ─────────────────────────────────────────────────────────────

    private fun save(packages: Set<String>) {
        prefs.edit { putStringSet(KEY_BLOCKED, packages) }
    }

    companion object {
        private const val PREFS_NAME  = "blocked_apps_prefs"
        private const val KEY_BLOCKED = "blocked_packages"
    }
}
