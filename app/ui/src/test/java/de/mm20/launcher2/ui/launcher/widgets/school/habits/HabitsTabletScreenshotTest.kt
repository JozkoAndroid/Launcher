package de.mm20.launcher2.ui.launcher.widgets.school.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/** Round 38: the open view on a tablet (two columns). */
class HabitsTabletScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        // Galaxy Tab-like landscape: 1280 x 800 dp.
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 2560, screenHeight = 1600, xdpi = 320, ydpi = 320, density = com.android.resources.Density.create(320), orientation = com.android.resources.ScreenOrientation.LANDSCAPE, locale = "sk"),
        theme = "android:Theme.Material.NoActionBar",
        maxPercentDifference = 0.1,
    )

    // Thursday 21 January 2027, three weeks into the year.
    private val today = LocalDate.parse("2027-01-21")

    private fun days(from: String, to: String, every: Int = 1, skip: Set<String> = emptySet()): Set<LocalDate> {
        val out = mutableSetOf<LocalDate>()
        var d = LocalDate.parse(from)
        while (!d.isAfter(LocalDate.parse(to))) { if (d.toString() !in skip) out += d; d = d.plusDays(every.toLong()) }
        return out
    }

    private val sample = listOf(
        Habit("r", "Čítanie", "book", DayOfWeek.entries.toSet(), "20 strán", 25, LocalDate.parse("2026-12-01"),
            days("2026-12-01", "2027-01-21", skip = setOf("2026-12-09", "2026-12-14", "2026-12-15", "2026-12-24", "2027-01-07", "2027-01-08"))),
        Habit("g", "Cvičenie", "fitness", setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), "30 min", null, LocalDate.parse("2027-01-01"),
            setOf("2027-01-01", "2027-01-04", "2027-01-06", "2027-01-11", "2027-01-13", "2027-01-15", "2027-01-18", "2027-01-20").map(LocalDate::parse).toSet()),
        Habit("l", "Nemčina slovíčka", "language", DayOfWeek.entries.toSet(), "15 min", null, LocalDate.parse("2027-01-10"),
            days("2027-01-10", "2027-01-20")),
        Habit("s", "Spánok do 23:00", "sleep", setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY), "", null, LocalDate.parse("2027-01-01"),
            days("2027-01-03", "2027-01-20", every = 2)),
    )

    @Composable
    private fun Frame(dark: Boolean, list: List<Habit>, content: @Composable () -> Unit) {
        HabitStore.preview(list)
        DayStore.preview(emptyMap())
        val scheme = if (dark) darkColorScheme(primary = Color(0xFFA9C7FF), surface = Color(0xFF15171B), surfaceContainer = Color(0xFF1E2126), onSurface = Color(0xFFF2F2F4))
        else lightColorScheme(primary = Color(0xFF3F5F90), surface = Color(0xFFF7F7F9), surfaceContainer = Color(0xFFEDEEF1), onSurface = Color(0xFF16181C))
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalInspectionMode provides true,
                LocalHabitDay provides today,
                androidx.activity.compose.LocalActivityResultRegistryOwner provides object : androidx.activity.result.ActivityResultRegistryOwner {
                    override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                        override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {}
                    }
                },
            ) {
                Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF0E1013) else Color(0xFFDADCE2))) { content() }
            }
        }
    }

    @Test
    fun expanded_tablet() = paparazzi.snapshot {
        Frame(true, sample) {
            Box(Modifier.fillMaxSize().padding(horizontal = 120.dp, vertical = 12.dp).background(MaterialTheme.colorScheme.surfaceContainer)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    ExpandedContent(onClose = {}, onEdit = {}, onAdd = {}, calm = true)
                }
            }
        }
    }
}
