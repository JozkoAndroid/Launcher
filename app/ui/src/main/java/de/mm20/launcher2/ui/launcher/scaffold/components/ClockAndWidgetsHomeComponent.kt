package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import de.mm20.launcher2.ui.launcher.widgets.school.pillLeaving
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import de.mm20.launcher2.ui.launcher.helper.detectLongPressPassive
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import de.mm20.launcher2.ui.theme.transparency.transparency
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.ui.ClockWidgetSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.ktx.toDp
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.widgets.WidgetColumn
import de.mm20.launcher2.ui.launcher.widgets.clock.ClockWidget
import de.mm20.launcher2.ui.launcher.widgets.school.home.AppsHandle
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeMenu
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeScreen
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeSheet
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeSheetHost
import de.mm20.launcher2.ui.launcher.widgets.school.home.HomeStore
import de.mm20.launcher2.ui.launcher.widgets.school.home.rememberHomeSheets
import de.mm20.launcher2.ui.launcher.widgets.school.home.SchoolPage
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

internal object ClockAndWidgetsHomeComponent : ScaffoldComponent() {
    private var editMode by mutableStateOf(false)
    private val scrollState = ScrollState(0)

    override val isAtTop: State<Boolean?> = derivedStateOf {
        !scrollState.canScrollBackward
    }

    /** The new home: swiping up on the dock or the handle opens the apps, however far the page is scrolled. */
    private var newHomeShown by mutableStateOf(false)

    override val isAtBottom: State<Boolean?> = derivedStateOf {
        newHomeShown || !scrollState.canScrollForward || scrollState.value == 0
    }

    override val drawBackground: Boolean = false

    // In note widget
    override val hasIme: Boolean = true

    override val showSearchBar: Boolean = false

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState
    ) {
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current

        val clockWidgetSettings: ClockWidgetSettings = koinInject()
        val fillHeight by clockWidgetSettings.fillHeight.collectAsState(null)

        // Round 40: the new home, or the blocks (a switch in the school settings).
        val context = androidx.compose.ui.platform.LocalContext.current
        val newHome by remember { HomeStore.isNew(context) }.collectAsState()

        if (fillHeight == null || newHome == null) return
        val isNew = newHome == true
        var menu by remember { mutableStateOf(false) }
        val sheets = rememberHomeSheets()
        // The new home has no edit mode: switched on from the edit bar's settings, it must not stay locked.
        LaunchedEffect(isNew) { newHomeShown = isNew; if (isNew) editMode = false }
        // Round 46: home scrolls on purpose now. The swipe that scrolled must not also open the apps (or what a
        // swipe down opens) when it reaches the end; the next one does.
        val endsHere = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                var scrolled = false
                override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (consumed.y != 0f) scrolled = true
                    return if (scrolled) available.copy(x = 0f) else Offset.Zero
                }
            }
        }
        // The home button at home goes back to the first page.
        LaunchedEffect(isNew) {
            if (isNew) de.mm20.launcher2.ui.launcher.widgets.school.pages.PageVeil.home.collect { launch { scrollState.animateScrollTo(0) } }
        }
        // The floating column's height (handle, dock, focus pill), so the page ends above it.
        var barPx by remember { mutableIntStateOf(0) }
        val go: (SchoolPage) -> Unit = { page -> scope.launch { state.open(page, context) } }

        val topPadding by animateDpAsState(if (editMode) 80.dp else 0.dp)
        val previousScroll = remember { mutableIntStateOf(scrollState.value) }

        // Fork: read the scroll position in a snapshotFlow, not in composition, so the heavy home column
        // does not recompose on every scrolled pixel.
        val editModeNow by androidx.compose.runtime.rememberUpdatedState(editMode)
        LaunchedEffect(state) {
            androidx.compose.runtime.snapshotFlow { scrollState.value }.collect { v ->
                val delta = v - previousScroll.intValue
                previousScroll.intValue = v
                if (!editModeNow) state.onComponentScroll(delta.toFloat())
            }
        }
        val atTop by remember { androidx.compose.runtime.derivedStateOf { scrollState.value == 0 } }

        val homeColumn: @Composable (Modifier) -> Unit = { columnModifier ->
            Column(
                modifier = columnModifier
                    // Fork: long press on the home screen edits the blocks, as in most launchers.
                    .pointerInput(editMode, isNew) {
                        if (!editMode) detectLongPressPassive {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (isNew) menu = true else editMode = true
                        }
                    }
                    // Round 40: the page ends above the handle, so on a low screen nothing scrolls under its text.
                    .then(if (isNew) Modifier.padding(bottom = barPx.toDp()) else Modifier)
                    .then(
                        if (!isNew) Modifier else Modifier
                            .pointerInput(Unit) {
                                awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); endsHere.scrolled = false }
                            }
                            .nestedScroll(endsHere)
                            // While scrolled, the text fades out above the handle instead of being cut.
                            .graphicsLayer { compositingStrategy = if (scrollState.value > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
                            .drawWithContent {
                                drawContent()
                                if (scrollState.value > 0 && scrollState.canScrollForward) {
                                    val h = 32.dp.toPx()
                                    drawRect(
                                        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - h, endY = size.height),
                                        topLeft = Offset(0f, size.height - h), size = Size(size.width, h), blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                    )
                    .verticalScroll(scrollState, enabled = !state.isDragged)
                    .padding(horizontal = 8.dp)
                    .padding(top = topPadding)
                    .padding(if (isNew) PaddingValues(top = insets.calculateTopPadding()) else insets),
            ) {
                if (isNew) {
                    HomeScreen(
                        minHeight = state.size.height.toDp() - insets.calculateTopPadding() - barPx.toDp(),
                        // Nothing may come up by itself over another page, a swipe or a scrolled home.
                        isFree = { !state.isSettledOnSecondaryPage && !state.isDragged && state.currentProgress == 0f && scrollState.value == 0 && !menu && sheets.open == null },
                        onPage = go,
                    )
                    return@Column
                }
                val bottomPadding by animateDpAsState(
                    if (fillHeight == true && atTop) insets.calculateBottomPadding()
                    else 0.dp
                )

                ClockWidget(
                    modifier = Modifier
                        .fillMaxWidth()
                        then if (fillHeight == true) {
                            Modifier
                                .padding(bottom = bottomPadding)
                                .height(state.size.height.toDp() - insets.calculateTopPadding() - insets.calculateBottomPadding())
                    } else Modifier,
                    editMode = editMode,
                    fillScreenHeight = fillHeight == true,
                )
                WidgetColumn(
                    modifier = Modifier
                        .padding(top = 16.dp),
                    editMode = editMode,
                    onEditModeChange = {
                        editMode = it
                    },
                    parentId = WidgetScreenTarget.Default.id.toString(),
                )
                // Room for the floating dock, so the last block can scroll above it.
                if (!editMode) androidx.compose.foundation.layout.Spacer(Modifier.height(de.mm20.launcher2.ui.launcher.widgets.school.barHeight() + 44.dp))
            }
        }

        // Fork: one home screen on every size; wide screens get a two-column dashboard (see WidgetColumn).
        // Round 7: a dock of 4 apps (7 on wide screens) and the assistant floats at the bottom.
        // Round 9: coming back from an app, the home rises in (scale 0.94 -> 1, fade), 260ms ease-out.
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        val enter = remember { androidx.compose.animation.core.Animatable(1f) }
        LaunchedEffect(lifecycle) {
            lifecycle.currentStateFlow.collect { st ->
                when (st) {
                    // Coming back always starts at "what now?", not where the page was left.
                    androidx.lifecycle.Lifecycle.State.CREATED -> {
                        enter.snapTo(0f)
                        // On its own: a finger on the page cancels it, and that must not end this loop (home would stay dim).
                        if (newHomeShown) launch { scrollState.scrollTo(0) }
                    }
                    androidx.lifecycle.Lifecycle.State.STARTED, androidx.lifecycle.Lifecycle.State.RESUMED ->
                        if (enter.value < 1f) enter.animateTo(1f, androidx.compose.animation.core.tween(260, easing = de.mm20.launcher2.ui.launcher.widgets.school.SchoolTokens.EnterEasing))
                    else -> {}
                }
            }
        }
        androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
            // The new home writes straight on the wallpaper: a soft shade keeps the text readable on a busy one.
            // It fades with the swipe, so no edge slides across the screen.
            if (isNew) {
                val light = de.mm20.launcher2.ui.launcher.widgets.school.schoolContentColor().luminance() > 0.5f
                val shade = if (light) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White
                val brush = remember(shade) {
                    androidx.compose.ui.graphics.Brush.verticalGradient(0f to shade.copy(alpha = 0.22f), 0.35f to shade.copy(alpha = 0.30f), 1f to shade.copy(alpha = 0.46f))
                }
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize().drawBehind { drawRect(brush, alpha = (1f - state.currentProgress).coerceIn(0f, 1f)) }
                )
            }
            homeColumn(
                Modifier.fillMaxSize().graphicsLayer {
                    val v = enter.value
                    if (v < 1f) {
                        scaleX = 0.94f + 0.06f * v
                        scaleY = 0.94f + 0.06f * v
                        alpha = 0.3f + 0.7f * v
                    }
                }
            )
            AnimatedVisibility(
                !editMode,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(), exit = fadeOut(),
            ) {
                val travel = de.mm20.launcher2.ui.launcher.widgets.school.pillTravelPx()
                androidx.compose.foundation.layout.Column(
                    // The dock leaves on the same curve the search pill arrives on (round 14).
                    Modifier.onSizeChanged { barPx = it.height }.pillLeaving(travel) { state.currentProgress }
                        .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars)
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    de.mm20.launcher2.ui.launcher.widgets.school.FocusLine { sheets.open = HomeSheet.Focus() }
                    if (isNew) AppsHandle { go(SchoolPage.Apps) }
                    de.mm20.launcher2.ui.launcher.widgets.school.FloatingDock()
                }
            }
        }
        if (menu) HomeMenu(onParts = { sheets.open = HomeSheet.Parts }, onDismiss = { menu = false })
        HomeSheetHost(sheets)
        // Round 37: the scaffold's gesture lock follows edit mode, also after the launcher is recreated, and is
        // released when this page leaves the screen (a lock left behind froze every gesture until a restart).
        val lockOwner = "home"
        LaunchedEffect(editMode, state) {
            if (editMode) state.lockForEdit(lockOwner) else state.unlockForEdit(lockOwner)
        }
        DisposableEffect(state) {
            onDispose { state.releaseEditLock(lockOwner) }
        }
        if (editMode) {
            BackHandler {
                editMode = false
            }
        }
        AnimatedVisibility(
            editMode,
            modifier = Modifier.zIndex(10f),
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.menu_edit_widgets)) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            editMode = false
                                    }
                    ) {
                        Icon(
                            painterResource(R.drawable.arrow_back_24px),
                            stringResource(R.string.action_done)
                        )
                    }
                },
                // Settings from the home screen too (the search pill with its menu is not shown on home).
                actions = {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    IconButton(onClick = {
                        ctx.startActivity(android.content.Intent(ctx, de.mm20.launcher2.ui.settings.SettingsActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) {
                        Icon(painterResource(R.drawable.settings_24px), stringResource(R.string.settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
        scrollState.scrollTo(0)
    }
}
