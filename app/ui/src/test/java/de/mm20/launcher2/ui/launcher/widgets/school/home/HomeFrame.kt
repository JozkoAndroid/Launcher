package de.mm20.launcher2.ui.launcher.widgets.school.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.preferences.MeasurementSystem
import de.mm20.launcher2.schoolbrief.Feed
import de.mm20.launcher2.schoolbrief.Recording
import de.mm20.launcher2.schoolbrief.SampleFeed
import de.mm20.launcher2.ui.launcher.widgets.clock.parts.DateWeatherLine
import de.mm20.launcher2.ui.launcher.widgets.clock.parts.WeatherLine
import de.mm20.launcher2.ui.launcher.widgets.school.DockContent
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextCard
import de.mm20.launcher2.ui.launcher.widgets.school.context.ContextSettings
import de.mm20.launcher2.ui.launcher.widgets.school.habits.Habit
import de.mm20.launcher2.ui.locals.LocalPreferDarkContentOverWallpaper
import de.mm20.launcher2.ui.theme.transparency.LocalTransparencyScheme
import de.mm20.launcher2.ui.theme.transparency.TransparencyScheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** The whole new home on a simulated wallpaper, invented data, for the phone and tablet pictures. */
internal object HomeFrame {
    val day: LocalDate = LocalDate.parse("2026-11-10")
    val feed: Feed = SampleFeed.create(day, OffsetDateTime.parse("2026-11-10T09:10:00+01:00"))
    private fun habit(id: String, name: String, icon: String, done: Boolean) =
        Habit(id, name, icon, DayOfWeek.entries.toSet(), "", null, LocalDate.parse("2026-11-01"), if (done) setOf(day) else emptySet())
    val habits = listOf(habit("g", "Cvičenie", "fitness", true), habit("r", "Čítanie", "book", false), habit("s", "Spánok", "sleep", false))
    private val dark = Brush.verticalGradient(listOf(Color(0xFF24344A), Color(0xFF5A4C55), Color(0xFF2A3042), Color(0xFF0F141E)))
    private val bright = Brush.linearGradient(listOf(Color(0xFFF2D9A6), Color(0xFF9EC9E8), Color(0xFFF4F1EA)))
    private val colors = listOf(Color(0xFF3B7DDD), Color(0xFF34A853), Color(0xFFE8710A), Color(0xFF9334E6), Color(0xFFD93025), Color(0xFF12B5CB), Color(0xFFF9AB00))

    @Composable
    fun Theme(light: Boolean = false, content: @Composable () -> Unit) {
        val scheme = if (light) lightColorScheme(primary = Color(0xFF3F5F90), inversePrimary = Color(0xFFA9C7FF), surfaceContainer = Color(0xFFEDEEF1), surfaceContainerHigh = Color(0xFFE6E8EC))
        else darkColorScheme(primary = Color(0xFFA9C7FF), inversePrimary = Color(0xFF3F5F90), surface = Color(0xFF15171B), surfaceContainer = Color(0xFF1E2126), surfaceContainerHigh = Color(0xFF262A31))
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(
                LocalTransparencyScheme provides TransparencyScheme(background = 0.85f, surface = 0f, elevatedSurface = 1f),
                LocalPreferDarkContentOverWallpaper provides light,
                LocalContentColor provides scheme.onSurface,
                androidx.compose.ui.platform.LocalInspectionMode provides true,
            ) { Box(Modifier.fillMaxSize().background(if (light) bright else dark)) { content() } }
        }
    }

    @Composable
    fun Home(
        now: LocalDateTime, light: Boolean = false, warning: ContextCard? = null, recording: Recording? = null,
        feed: Feed = this.feed, habits: List<Habit> = this.habits, music: ContextCard.Music? = null, dock: Int = 4, brief: Boolean = false, ask: java.time.LocalDate? = null,
    ) = Theme(light) {
        val shade = if (light) Color.White else Color.Black
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to shade.copy(alpha = 0.22f), 0.35f to shade.copy(alpha = 0.30f), 1f to shade.copy(alpha = 0.46f))))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val top = 32.dp
            val page = maxHeight
            val below = 24.dp + 12.dp + (if (maxWidth >= 600.dp) 76.dp else 64.dp) + 48.dp
            Column(Modifier.padding(horizontal = 8.dp).padding(top = top)) {
                HomeContent(
                    minHeight = page - top - below, feed = feed, now = now, recording = recording, habits = habits,
                    warning = warning?.let { it to "k" }, settings = ContextSettings(), music = music,
                    dateLine = {
                        DateWeatherLine(
                            now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), WeatherLine(281f, 285f, 277f, ""),
                            MeasurementSystem.Metric, {}, {},
                        )
                    },
                    folders = {
                        Row(Modifier.fillMaxWidth()) {
                            for (n in listOf("Škola", "Médiá", "Cesty", "Nástroje")) FolderCell(n, LocalContentColor.current, {}, null) {
                                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                                    for (r in 0..1) Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                                        for (c in 0..1) Box(Modifier.size(22.dp).background(colors[(r * 2 + c + n.length) % 7], CircleShape))
                                    }
                                }
                            }
                        }
                    },
                    status = {}, actions = HomeActions(), brief = brief, ask = ask,
                )
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppsHandle {}
                DockContent(dock, icon = { i, s -> Box(Modifier.size(s).background(colors[i % 7], CircleShape)) }, label = { "App $it" }, onApp = { _, _ -> }, onEdit = {}, onAssistant = {})
            }
        }
    }

    /** Below the first page (round 46): invented messages, steps and ticks. */
    @Composable
    fun More(now: LocalDateTime, log: de.mm20.launcher2.ui.launcher.widgets.school.habits.DayLog = emptyMap(), light: Boolean = false, parts: Set<HomePart> = HomeStore.defaultParts(false), abi: de.mm20.launcher2.schoolbrief.AbiState? = null, health: HomeHealth? = Health, problem: String? = null) = Theme(light) {
        val shade = if (light) Color.White else Color.Black
        Box(Modifier.fillMaxSize().background(shade.copy(alpha = 0.30f)))
        fun chat(title: String, from: String, text: String, at: String, unread: Int) =
            de.mm20.launcher2.schoolbrief.ChatLine(title, from, text, LocalDateTime.parse(at), unread)
        fun days(vararg ago: Long) = ago.map { day.minusDays(it) }.toSet()
        Column(Modifier.padding(horizontal = 8.dp).padding(top = 32.dp)) {
            HomeMore(
                parts = parts, feed = feed, abi = abi,
                chats = listOf(
                    chat("Trieda", "Anna", "Berieme zajtra na fyziku aj zošit?", "2026-11-10T15:42", 2),
                    chat("Ben", "Ben", "Dobre, vidíme sa o piatej", "2026-11-09T19:05", 0),
                ),
                health = health,
                habits = listOf(
                    habits[1].copy(done = days(1, 2, 3, 4, 5)),
                    habits[0].copy(days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY), done = days(0, 1, 5)),
                ),
                habitProblem = problem, now = now, onChats = {}, onHealth = {}, onHabits = {}, onBrief = {}, onAbi = {}, onEdit = {}, log = log,
            )
        }
    }
    val Health = HomeHealth(6_240, 10_000, listOf(8_120, 11_300, 4_900, null, 9_700, 7_050), 460, 3)
}
