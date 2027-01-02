package de.mm20.launcher2.ui.launcher.widgets.school.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import de.mm20.launcher2.schoolbrief.AbiForecast
import de.mm20.launcher2.schoolbrief.AbiState
import de.mm20.launcher2.schoolbrief.BriefLogic
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.ui.launcher.widgets.school.day.DayFrame
import de.mm20.launcher2.ui.launcher.widgets.school.habits.ExpandedContent
import de.mm20.launcher2.ui.launcher.widgets.school.habits.HabitStore
import de.mm20.launcher2.ui.launcher.widgets.school.habits.LocalHabitDay
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeFrame
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import org.junit.Rule
import org.junit.Test

/** The full pages of round 42 on a simulated wallpaper, invented data. */
internal object PagesFrame {
    @Composable
    fun Page(light: Boolean = false, content: @Composable () -> Unit) = HomeFrame.Theme(light) {
        PageSurface()
        CompositionLocalProvider(
            LocalHabitDay provides HomeFrame.day,
            androidx.activity.compose.LocalActivityResultRegistryOwner provides object : androidx.activity.result.ActivityResultRegistryOwner {
                override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                    override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {}
                }
            },
        ) { Box(Modifier.padding(top = 32.dp)) { content() } }
    }

    private val row = TaskRow(HomeFrame.feed.tasks.first { it.kind == SchoolTask.Test }, HomeFrame.day.plusDays(3), false)
    val forecast = AbiForecast(654, 900, 441 to 600, 213 to 300, true, at = HomeFrame.day.atTime(14, 20).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())

    @Composable fun Habits(light: Boolean = false) = Page(light) {
        HabitStore.preview(DayFrame.habits + HomeFrame.habits.last())
        de.mm20.launcher2.ui.launcher.widgets.school.habits.DayStore.preview(emptyMap())
        ExpandedContent({}, {}, {}, calm = true, chosen = "r")
    }
    /** The days of an invented year up to the fixed today. */
    val log = run {
        val r = java.util.Random(4)
        val from = java.time.LocalDate.parse("2026-01-01")
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= HomeFrame.day }.mapNotNull { d ->
            val n = Math.round(3.3 + r.nextGaussian()).toInt().coerceIn(1, 5)
            if (r.nextInt(14) == 0 && d != HomeFrame.day) null
            else d to de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry(
                n, listOf(if (n > 3) "friends" else "school"),
                when (d.toString()) { "2026-11-07" -> "Výlet do hôr, prvý sneh"; "2026-11-03" -> "Dlhý deň, ale referát je za mnou"; else -> "" },
            )
        }.toMap()
    }
    @Composable fun Days(year: Boolean, habit: String? = null, light: Boolean = false) = Page(light) {
        val r = java.util.Random(9)
        HabitStore.preview((DayFrame.habits + HomeFrame.habits.last()).map { h -> if (h.id != "r") h else h.copy(created = java.time.LocalDate.parse("2026-01-01"), done = log.keys.filter { r.nextInt(3) > 0 }.toSet()) })
        de.mm20.launcher2.ui.launcher.widgets.school.habits.DayStore.preview(log)
        ExpandedContent({}, {}, {}, calm = true, chosen = habit ?: de.mm20.launcher2.ui.launcher.widgets.school.habits.DayTile, wholeYear = year)
    }
    @Composable fun Ask(entry: de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry?, light: Boolean = false) = Page(light) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            androidx.compose.material3.Surface(Modifier.widthIn(max = 640.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow) {
                Box(Modifier.padding(top = 24.dp)) { de.mm20.launcher2.ui.launcher.widgets.school.habits.DaySheetContent(HomeFrame.day, HomeFrame.day, entry, DayFrame.habits, next = "Zavrieť deň" to {}) }
            }
        }
    }
    @Composable fun Focus(running: Boolean, light: Boolean = false) = Page(light) {
        FocusContent("Učenie: Physik", if (running) 20 else 30, if (running) 12 * 60_000L + 34_000 else null, false, 40, canBlock = running, notify = true)
    }
    @Composable fun OwnLength() = Page(false) {
        FocusContent("Učenie: Physik", 47, null, false, 40, canBlock = true, notify = true)
        androidx.compose.material3.Surface(Modifier.padding(24.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)) {
            Box(Modifier.padding(24.dp)) { de.mm20.launcher2.ui.launcher.widgets.school.LengthContent(47) {} }
        }
    }
    @Composable fun Now(light: Boolean = false) = Page(light) { NowContent(Suggestion.Work(row, 3), 25, 40, HomeFrame.day, true) }
    @Composable fun Close(light: Boolean = false, entry: de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry? = null) = Page(light) {
        val now = HomeFrame.day.atTime(21, 10)
        CloseContent(CloseRules.list(HomeFrame.feed, DayFrame.habits, now, HomeFrame.day.plusDays(1).atTime(6, 45)), now, emptySet(), emptyList(), entry)
    }
    /** Invented: one half-year under 5 points, two that can rise. */
    val next = de.mm20.launcher2.schoolbrief.AbiNext(
        listOf(Triple("Chemie", 4, listOf(Triple(0..6, 4, 654), Triple(7..11, 5, 656), Triple(12..15, 6, 658))),
            Triple("Physik", 7, listOf(Triple(0..2, 4, 650), Triple(3..8, 7, 654), Triple(9..15, 8, 657))),
            Triple("Mathematik", 10, listOf(Triple(0..4, 9, 653), Triple(5..10, 10, 654), Triple(11..15, 11, 655))),
            Triple("Deutsch", 11, listOf(Triple(0..11, 11, 654), Triple(12..15, 12, 655)))).map { (name, now, rows) ->
            de.mm20.launcher2.schoolbrief.AbiNext.Subject(name, "11.I", now, listOf(de.mm20.launcher2.schoolbrief.AbiNext.Kind("Klausur", rows.map { (r, t, e) -> de.mm20.launcher2.schoolbrief.AbiNext.Row(r.first, r.last, t, e, 2.0) })))
        }, 654, "2026-11-10T12:00:00Z",
    )
    /** The forecast with its goals, for home. */
    val abi get() = AbiState.Loaded(forecast.copy(next = next))
    @Composable fun Abi(state: AbiState = AbiState.Loaded(forecast), light: Boolean = false) = Page(light) { AbiContent(state, HomeFrame.day) }
    @Composable fun Meeting(docs: List<Doc>, light: Boolean = false) = Page(light) {
        val d = BriefLogic.visibleTasks(
            listOf(
                SchoolTask("m1", SchoolTask.Appointment, "Stretnutie výboru", due = HomeFrame.day.plusDays(1).toString(), time = "10:00"),
                SchoolTask("m2", SchoolTask.Appointment, "Zubár", due = HomeFrame.day.plusDays(4).toString(), time = "15:30"),
            ), HomeFrame.day,
        )
        MeetingContent(d[0], d.drop(1), docs, HomeFrame.day)
    }
    val docs = listOf(
        Doc("1", "Program stretnutia", "https://drive.example.org/d/1", true), Doc("2", "Úlohy výboru", "https://drive.example.org/d/2"),
        Doc("3", "Návrhy, ktoré treba prečítať pred hlasovaním", "https://drive.example.org/d/3"),
    )
}

class PagesScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 990, screenHeight = 2546, xdpi = 440, ydpi = 440, density = Density.create(440), locale = "sk"),
        theme = "android:Theme.Material.NoActionBar", maxPercentDifference = 0.1,
    )

    @Test fun habits() = paparazzi.snapshot { PagesFrame.Habits() }
    @Test fun close_answered() = paparazzi.snapshot { PagesFrame.Close(entry = de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry(4, listOf("friends"), "Výlet do hôr")) }
    @Test fun day_month() = paparazzi.snapshot { PagesFrame.Days(false) }
    @Test fun day_year() = paparazzi.snapshot { PagesFrame.Days(true) }
    @Test fun day_year_habit_bright() = paparazzi.snapshot { PagesFrame.Days(true, "r", light = true) }
    @Test fun day_ask() = paparazzi.snapshot { PagesFrame.Ask(null) }
    @Test fun day_ask_answered() = paparazzi.snapshot { PagesFrame.Ask(de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry(4, listOf("friends"), "Výlet do hôr")) }
    @Test fun focus_setup() = paparazzi.snapshot { PagesFrame.Focus(false) }
    @Test fun focus_running_bright() = paparazzi.snapshot { PagesFrame.Focus(true, light = true) }
    @Test fun focus_ownLength() = paparazzi.snapshot { PagesFrame.OwnLength() }
    @Test fun now() = paparazzi.snapshot { PagesFrame.Now() }
    @Test fun close() = paparazzi.snapshot { PagesFrame.Close() }
    @Test fun abi() = paparazzi.snapshot { PagesFrame.Abi() }
    @Test fun abi_goals() = paparazzi.snapshot { PagesFrame.Page { androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) { AbiGoals(PagesFrame.next, HomeFrame.day, first = "Physik") } } }
    @Test fun abi_noLink_bright() = paparazzi.snapshot { PagesFrame.Abi(AbiState.NoLink, light = true) }
    @Test fun meeting() = paparazzi.snapshot { PagesFrame.Meeting(PagesFrame.docs) }
    @Test fun mine() = paparazzi.snapshot { PagesFrame.Page { Box(Modifier.padding(horizontal = 8.dp)) { MineHeaderContent(HomeFrame.feed, HomeFrame.day) {} } } }
}

/** The Fold's inner screen, the narrower of the two wide ones. */
class PagesFoldScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1550, screenHeight = 1860, xdpi = 320, ydpi = 320, density = Density.create(320), locale = "sk"),
        theme = "android:Theme.Material.NoActionBar", maxPercentDifference = 0.1,
    )

    @Test fun habits() = paparazzi.snapshot { PagesFrame.Habits() }
    @Test fun day_year() = paparazzi.snapshot { PagesFrame.Days(true) }
    @Test fun close() = paparazzi.snapshot { PagesFrame.Close() }
}

class PagesTabletScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 2560, screenHeight = 1600, xdpi = 320, ydpi = 320, density = Density.create(320), locale = "sk",
            orientation = com.android.resources.ScreenOrientation.LANDSCAPE,
        ),
        theme = "android:Theme.Material.NoActionBar", maxPercentDifference = 0.1,
    )

    @Test fun habits() = paparazzi.snapshot { PagesFrame.Habits() }
    @Test fun day_year() = paparazzi.snapshot { PagesFrame.Days(true) }
    @Test fun day_month() = paparazzi.snapshot { PagesFrame.Days(false) }
    @Test fun day_ask() = paparazzi.snapshot { PagesFrame.Ask(de.mm20.launcher2.ui.launcher.widgets.school.habits.DayEntry(4, listOf("friends"))) }
    @Test fun focus() = paparazzi.snapshot { PagesFrame.Focus(true) }
    @Test fun now() = paparazzi.snapshot { PagesFrame.Now() }
    @Test fun abi() = paparazzi.snapshot { PagesFrame.Abi() }
    @Test fun meeting() = paparazzi.snapshot { PagesFrame.Meeting(PagesFrame.docs) }
}
