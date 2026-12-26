package de.mm20.launcher2.ui.launcher.widgets.school.day

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.PlanStep
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.schoolbrief.TaskRow
import de.mm20.launcher2.schoolbrief.TodayData
import de.mm20.launcher2.schoolbrief.Todo
import de.mm20.launcher2.ui.launcher.widgets.school.ChatPart
import de.mm20.launcher2.ui.launcher.widgets.school.DayBarMode
import de.mm20.launcher2.ui.launcher.widgets.school.DayContent
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeFrame
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

/** "Môj deň" as one line (round 41), invented data. */
internal object DayFrame {
    val steps = listOf(
        PlanStep(0, "Nach Hause kommen und kurz entspannen", 15, "", true),
        PlanStep(1, "Für den Ethik-Leistungsnachweis lernen", 25, "Ethik", false),
        PlanStep(2, "Zwei Werbeplakate als Dummy entwerfen", 35, "Wirtschaft", false),
    )
    val todos = listOf(Todo("a", "Venček info", false, pending = true), Todo("b", "Vrátiť knihu do knižnice", true))
    private fun habit(id: String, name: String, goal: String, today: Boolean) = Habit(
        id, name, goal = goal, created = HomeFrame.day.minusDays(20),
        done = (1L..6L).map { HomeFrame.day.minusDays(it) }.toSet() + if (today) setOf(HomeFrame.day) else emptySet(),
    )
    val habits = listOf(habit("r", "Čítanie", "20 strán", true), habit("g", "Cvičenie", "30 min", false))

    @Composable
    fun Page(
        now: String, light: Boolean = false, feed: Feed = HomeFrame.feed, steps: List<PlanStep> = this.steps, todos: List<Todo> = this.todos,
        habits: List<Habit> = this.habits, mode: DayBarMode = DayBarMode.Task, kept: List<TaskRow> = emptyList(), stay: Set<String> = emptySet(),
    ) = HomeFrame.Theme(light) {
        val t = LocalDateTime.parse(now)
        // The scaffold's scrim behind a page.
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)))
        CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides object : androidx.activity.result.ActivityResultRegistryOwner {
                override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                    override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {}
                }
            },
        ) {
            DayContent(
                line = DayRules.line(feed, TodayData("2026-11-10", steps, todos), habits, t, kept, stay), now = t,
                mode = mode, onMode = {}, canBlock = false, onAdd = {},
                chat = { part, m -> if (part == ChatPart.Bar) Box(m.height(56.dp).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh)) },
                conversation = {
                    item { Text("Opýtaj sa", modifier = Modifier.padding(top = 20.dp)) }
                    items(3) { Text("Správa ${it + 1}", modifier = Modifier.padding(vertical = 8.dp)) }
                },
                topAction = { m -> Box(m.size(48.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)) },
            )
        }
    }
}

class DayScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 990, screenHeight = 2546, xdpi = 440, ydpi = 440, density = Density.create(440), locale = "sk"),
        theme = "android:Theme.Material.NoActionBar",
        maxPercentDifference = 0.1,
    )

    @Test
    fun afternoon() = paparazzi.snapshot { DayFrame.Page("2026-11-10T16:20") }

    @Test
    fun lesson_focusBar() = paparazzi.snapshot { DayFrame.Page("2026-11-10T09:10", mode = DayBarMode.Focus) }

    @Test
    fun bright_planStep_ticked() = paparazzi.snapshot {
        val t = HomeFrame.feed.tasks.first { it.id == "s1" }
        DayFrame.Page("2026-11-10T18:20", light = true, feed = HomeFrame.feed.copy(tasks = emptyList<SchoolTask>()), kept = listOf(TaskRow(t, HomeFrame.day.minusDays(1), true)), stay = setOf("ws1"))
    }

    @Test
    fun evening_done_ask() = paparazzi.snapshot {
        DayFrame.Page("2026-11-10T20:20", feed = HomeFrame.feed.copy(tasks = emptyList<SchoolTask>()), steps = DayFrame.steps.map { it.copy(done = true) }, todos = emptyList(), habits = DayFrame.habits.take(1), mode = DayBarMode.Ask)
    }
}

class DayTabletScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 2560, screenHeight = 1600, xdpi = 320, ydpi = 320, density = Density.create(320), locale = "sk",
            orientation = com.android.resources.ScreenOrientation.LANDSCAPE,
        ),
        theme = "android:Theme.Material.NoActionBar",
        maxPercentDifference = 0.1,
    )

    @Test
    fun tablet() = paparazzi.snapshot { DayFrame.Page("2026-11-10T16:20") }
}
