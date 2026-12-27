package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What home can show besides the first page's own things, in the order it is shown (round 47). */
enum class HomePart { Brief, Abi, Messages, Health, Habits }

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

    private val shownParts = MutableStateFlow<Set<HomePart>?>(null)

    /** What the user chose on this device; until then what suits it. */
    fun parts(context: Context): StateFlow<Set<HomePart>?> {
        if (shownParts.value == null) shownParts.value = prefs(context).getStringSet("parts", null)
            ?.mapNotNull { n -> HomePart.entries.firstOrNull { it.name == n } }?.toSet() ?: defaultParts(isTablet(context))
        return shownParts
    }

    /** A tablet lies on the desk and is not carried around: the day and the Abitur, no steps (user, round 47). */
    internal fun defaultParts(tablet: Boolean): Set<HomePart> =
        if (tablet) setOf(HomePart.Brief, HomePart.Abi, HomePart.Messages, HomePart.Habits)
        else setOf(HomePart.Messages, HomePart.Health, HomePart.Habits)

    fun show(context: Context, part: HomePart, on: Boolean) {
        val next = parts(context).value.orEmpty().let { if (on) it + part else it - part }
        prefs(context).edit().putStringSet("parts", next.map { it.name }.toSet()).apply()
        shownParts.value = next
    }

    /** The open Fold is as wide as a tablet, but it has a hinge. */
    private fun isTablet(context: Context) = context.resources.configuration.smallestScreenWidthDp >= 600 &&
        !context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE)

    /** Warnings closed with the X. */
    fun closedWarnings(context: Context): StateFlow<Set<String>> { isNew(context); return closed }

    fun close(context: Context, key: String) {
        // The last 30 are plenty: keys carry their day.
        val next = ((closed.value - key).toList().takeLast(29) + key).toSet()
        closed.value = next
        prefs(context).edit().putString("closed_list", next.joinToString("\n")).remove("closed").apply()
    }
}
