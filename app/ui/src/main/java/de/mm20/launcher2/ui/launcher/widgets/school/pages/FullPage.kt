package de.mm20.launcher2.ui.launcher.widgets.school.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolFonts
import de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens
import de.mm20.launcher2.ui.launcher.widgets.school.habits.reducedMotion
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * What a full page (round 42) does to the launcher under it: the launcher fades out, so the page stands on
 * the wallpaper itself and not on a flat colour. Every open page holds its own part; it is given back when
 * the page leaves the composition, whatever happened to its animation, so the launcher never stays hidden.
 */
object PageVeil {
    private val pages = androidx.compose.runtime.mutableStateMapOf<Any, Float>()
    /** 0 = the launcher as usual, 1 = hidden behind a page. Read in draw lambdas only. */
    val value: Float get() = pages.values.maxOrNull() ?: 0f
    internal fun set(page: Any, v: Float) { pages[page] = v.coerceIn(0f, 1f) }
    internal fun release(page: Any) { pages.remove(page) }

    /** The home button or gesture: open pages close, as an app would. */
    val home = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The screen went off: the next look at the phone starts on home, except for pages that say otherwise. */
    val sleep = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}

fun Modifier.underPages(): Modifier = graphicsLayer { alpha = 1f - PageVeil.value }

/** The widest a page's text column gets. */
internal val PageWidth = 640.dp

/**
 * One thing over the whole screen: a dialog window, so back closes it and it never holds the home screen's
 * gestures. With [origin] it grows out of that place (the habit block). [stay] = it is still there after the
 * screen was off. [content] gets a way to close.
 */
@Composable
internal fun FullPage(onClose: () -> Unit, origin: Rect? = null, stay: Boolean = false, content: @Composable (close: () -> Unit) -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val calm = reducedMotion()
    val closed by rememberUpdatedState(onClose)
    val me = remember { Any() }
    var leaving by remember { mutableStateOf(false) }
    fun close() {
        if (leaving) return
        leaving = true
        scope.launch {
            // Always closes, also when the animation is interrupted: an invisible window left open would
            // catch every touch.
            try {
                progress.animateTo(0f, if (calm) tween(0) else tween(200, easing = SchoolTokens.EnterEasing))
            } finally {
                closed()
            }
        }
    }
    LaunchedEffect(Unit) { progress.animateTo(1f, if (calm) tween(0) else spring(dampingRatio = 0.9f, stiffness = 340f)) }
    LaunchedEffect(Unit) { snapshotFlow { progress.value }.collect { PageVeil.set(me, it) } }
    LaunchedEffect(Unit) { PageVeil.home.collect { close() } }
    // At once: there are no frames to animate with while the screen is off.
    LaunchedEffect(stay) { if (!stay) PageVeil.sleep.collect { closed() } }
    DisposableEffect(Unit) { onDispose { PageVeil.release(me) } }

    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val lightPage = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                w.setDimAmount(0f)
                @Suppress("DEPRECATION")
                w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
                androidx.core.view.WindowInsetsControllerCompat(w, view).run {
                    isAppearanceLightStatusBars = lightPage
                    isAppearanceLightNavigationBars = lightPage
                }
            }
        }
        var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
            PageSurface(Modifier.graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) })
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        alpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)
                        if (origin != null && size.width > 0) {
                            transformOrigin = TransformOrigin(origin.center.x / size.width, origin.center.y / size.height)
                            val s = 0.7f + 0.3f * p
                            scaleX = s; scaleY = s
                        } else translationY = (1f - p) * 36.dp.toPx()
                    }
                ) { content(::close) }
            }
        }
    }
}

/** The same shade as behind "Môj deň": the wallpaper stays visible, the text readable on any of them. */
@Composable
internal fun PageSurface(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.76f)))

/**
 * A page's frame: a small line, a serif title, X; the middle scrolls; [bottom] (the one filled button and
 * what belongs to it) keeps its place above the navigation bar.
 */
@Composable
internal fun PageFrame(
    small: String?,
    /** Null = the page draws its own hero. */
    title: String?,
    onClose: () -> Unit,
    titleSize: Int = 44,
    action: (@Composable () -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = PageWidth + 48.dp).fillMaxSize().padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(top = top + 20.dp)) {
                    Column(Modifier.weight(1f).padding(top = 8.dp)) {
                        small?.let { Quiet(it) }
                        if (title != null) Text(
                            title,
                            style = SchoolFonts.serifDisplay(titleSize(title, if (title.length > 26) titleSize - 14 else if (title.length > 14) titleSize - 8 else titleSize, beside = 40)),
                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    action?.invoke()
                    RoundButton(R.drawable.close_24px, stringResource(R.string.close), Modifier.offset(x = 12.dp), onClose)
                }
                content()
                Spacer(Modifier.height(24.dp))
            }
            if (bottom != null) Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = nav + 20.dp), horizontalAlignment = Alignment.CenterHorizontally) { bottom() }
            else Spacer(Modifier.height(nav))
        }
    }
}

/** [wanted], or smaller when the longest word would not fit in one line: German words must not break off a letter. */
@Composable
internal fun titleSize(title: String, wanted: Int, beside: Int = 0): Int {
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val width = minOf(conf.screenWidthDp - 48, PageWidth.value.toInt()) - beside
    val longest = title.split(' ', '-').maxOf { it.length }.coerceAtLeast(1)
    // A serif letter is a little over half its size wide.
    return minOf(wanted, (width / (0.56f * longest * conf.fontScale)).toInt()).coerceAtLeast(20)
}

@Composable
internal fun RoundButton(icon: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null) }
}

/** The page's one filled button, as wide as the text. */
@Composable
internal fun WideInk(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val on = MaterialTheme.colorScheme.surface
    Box(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(CircleShape).background(ink.copy(alpha = if (enabled) 1f else 0.3f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleMedium.merge(SchoolTokens.Tabular).copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = on.copy(alpha = 1f), textAlign = TextAlign.Center) }
}

/** The second choice under the filled button. */
@Composable
internal fun QuietInk(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 52.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1) }
}

@Composable
internal fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyLarge.merge(SchoolTokens.Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

@Composable
internal fun PageLine() = Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)))

/** One dot per minute; for more than an hour one per five minutes, so it still fits. */
@Composable
internal fun MinuteDots(minutes: Int, gone: Float) = if (minutes <= 60) Dots(minutes, gone) else Dots((minutes + 4) / 5, gone / 5f)

/** One dot per minute or per step, [done] of them (a part counts) in [color]; the launcher's motif for time. */
@Composable
internal fun Dots(count: Int, done: Float, modifier: Modifier = Modifier, perRow: Int = 15, color: Color = MaterialTheme.colorScheme.primary) {
    val rest = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
    val rows = (count + perRow - 1) / perRow
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height((rows * 24).dp)) {
        val r = 6.dp.toPx()
        val step = (size.width - 2 * r) / (perRow - 1)
        val line = 24.dp.toPx()
        for (i in 0 until count) {
            val c = androidx.compose.ui.geometry.Offset(r + (i % perRow) * step, line / 2 + (i / perRow) * line)
            val part = (done - i).coerceIn(0f, 1f)
            drawCircle(rest, r, c)
            if (part > 0f) drawCircle(color, r, c, alpha = part)
        }
    }
}
