package de.mm20.launcher2.ui.launcher.widgets.school.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import de.mm20.launcher2.schoolbrief.Recording
import de.mm20.launcher2.schoolbrief.SchoolTask
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.ContextItem
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

/** Round 40: the new home on the Fold's cover screen (360 x 926dp), in the situations of a day. */
class HomeScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 990, screenHeight = 2546, xdpi = 440, ydpi = 440, density = Density.create(440), locale = "sk"),
        theme = "android:Theme.Material.NoActionBar",
        maxPercentDifference = 0.1,
    )
    private fun at(t: String) = LocalDateTime.parse(t)

    @Test
    fun afternoon() = paparazzi.snapshot { HomeFrame.Home(at("2026-11-10T16:20")) }

    @Test
    fun lessonRecorded_instagram() = paparazzi.snapshot {
        HomeFrame.Home(at("2026-11-10T09:10"), warning = ContextCard.Instagram(45), recording = Recording("Physik", false, 1834))
    }

    @Test
    fun bright_longTitle_music() = paparazzi.snapshot {
        HomeFrame.Home(
            at("2026-11-10T17:20"), light = true, warning = ContextCard.MobileData(2_900_000_000, 3_500_000_000, HomeFrame.day.plusDays(8)),
            feed = HomeFrame.feed.copy(tasks = HomeFrame.feed.tasks.filter { it.id == "s1" }), music = ContextCard.Music("Bohemian Rhapsody", "Queen", true),
        )
    }

    @Test
    fun evening_nothing() = paparazzi.snapshot {
        HomeFrame.Home(at("2026-11-10T21:40"), feed = HomeFrame.feed.copy(tasks = emptyList<SchoolTask>()), habits = emptyList())
    }

    @Test
    fun evening_messages() = paparazzi.snapshot { HomeFrame.Home(at("2026-11-10T19:20"), warning = ContextCard.Chats(2)) }

    @Test
    fun more() = paparazzi.snapshot { HomeFrame.More(at("2026-11-10T16:20")) }

    /** Steps not allowed yet, Schoolhelp refuses the habits. */
    @Test
    fun more_bright_missing() = paparazzi.snapshot {
        HomeFrame.More(at("2026-11-10T16:20"), light = true, health = HomeHealth(null, 0, onAllow = {}), problem = "Schoolhelp: 403")
    }

    /** Homework is the moment, and the day can still be closed. */
    @Test
    fun evening_close() = paparazzi.snapshot { HomeFrame.Home(at("2026-11-10T20:20"), warning = ContextCard.Chats(2)) }

    /** "Zavrieť deň" carries the evening's question. */
    @Test
    fun evening_ask() = paparazzi.snapshot { HomeFrame.Home(at("2026-11-10T20:20"), warning = ContextCard.Chats(2), ask = HomeFrame.day) }

    /** Forgotten last night: the same line asks in the morning. */
    @Test
    fun morning_ask() = paparazzi.snapshot { HomeFrame.Home(at("2026-11-10T06:50"), ask = HomeFrame.day.minusDays(1)) }

    /** Everything switched on, no link to Abi-Stand yet. */
    @Test
    fun more_all() = paparazzi.snapshot {
        HomeFrame.More(at("2026-11-10T16:20"), parts = HomePart.entries.toSet() - HomePart.Messages - HomePart.Brief, log = de.mm20.launcher2.ui.launcher.widgets.school.pages.PagesFrame.log, abi = de.mm20.launcher2.schoolbrief.AbiState.NoLink)
    }

    @Test
    fun parts() = paparazzi.snapshot {
        HomeFrame.Theme { androidx.compose.material3.Surface(Modifier.padding(top = 200.dp)) { Box(Modifier.padding(top = 24.dp)) { PartsContent(HomeStore.defaultParts(false)) { _, _ -> } } } }
    }

    @Test
    fun functions() = paparazzi.snapshot {
        HomeFrame.Theme {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 40.dp)) {
                FunctionsContent(
                    SchoolFunctions,
                    listOf(
                        ContextItem("test", "", value = "3 dni", label = "do testu: Bio"), ContextItem("data", "", value = "1,3 GB", short = "Mobilné dáta"),
                        ContextItem("lunch", "", value = "Menu Z2", label = "Obed"), ContextItem("nameday", "", value = "Bohumír", label = "Meniny"),
                        ContextItem("steps", "", value = "3 120", short = "Kroky"), ContextItem("instagram", "", value = "12 min", short = "Instagram"),
                    ),
                    onAll = {},
                ) {}
            }
        }
    }
}
