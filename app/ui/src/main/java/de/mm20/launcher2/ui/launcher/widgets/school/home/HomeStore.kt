package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The home screen's own few settings (round 40), one state for home and the settings screen. */
object HomeStore {
    private const val Prefs = "school_home"
    private val newHome = MutableStateFlow<Boolean?>(null)
    private val closed = MutableStateFlow<Set<String>>(emptySet()) // in the order they were closed

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    /** True = the new home (one page, the moment first); false = the blocks of rounds 1 to 39. */
    @Synchronized
    fun isNew(context: Context): StateFlow<Boolean?> {
        if (newHome.value == null) {
            newHome.value = prefs(context).getBoolean("new_home", false)
            // Until round 42 an unordered set, which could drop a key that still counted.
            closed.value = prefs(context).getString("closed_list", null)?.split('\n')?.toSet() ?: prefs(context).getStringSet("closed", null).orEmpty().toSet()
        }
        return newHome
    }

    fun setNew(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("new_home", on).apply()
        newHome.value = on
    }

    /** Home asks for the health permissions once; later they are in the settings. */
    fun healthAsked(context: Context) = prefs(context).getBoolean("health_asked", false)
    fun setHealthAsked(context: Context) = prefs(context).edit().putBoolean("health_asked", true).apply()

    /** Warnings closed with the X. */
    fun closedWarnings(context: Context): StateFlow<Set<String>> { isNew(context); return closed }

    fun close(context: Context, key: String) {
        // The last 30 are plenty: keys carry their day.
        val next = ((closed.value - key).toList().takeLast(29) + key).toSet()
        closed.value = next
        prefs(context).edit().putString("closed_list", next.joinToString("\n")).remove("closed").apply()
    }
}
