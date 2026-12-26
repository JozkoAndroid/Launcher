package de.mm20.launcher2.ui.launcher.scaffold

import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.drawBehind
import android.app.WallpaperManager
import android.view.animation.PathInterpolator
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.draggable2D
import androidx.compose.foundation.gestures.rememberDraggable2DState
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.waterfall
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import de.mm20.launcher2.ui.launcher.widgets.school.pillAt
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.searchactions.actions.SearchAction
import de.mm20.launcher2.ui.component.SearchBarLevel
import de.mm20.launcher2.ui.ktx.toPixels
import de.mm20.launcher2.ui.launcher.SharedLauncherActivity
import de.mm20.launcher2.ui.launcher.helper.WallpaperBlur
import de.mm20.launcher2.ui.launcher.widgets.school.pages.PageVeil
import de.mm20.launcher2.ui.launcher.widgets.school.pages.underPages
import de.mm20.launcher2.ui.launcher.helper.blurStep
import de.mm20.launcher2.ui.launcher.scaffold.animation.Offset3D
import de.mm20.launcher2.ui.launcher.scaffold.animation.PushScaffoldAnimationController
import de.mm20.launcher2.ui.launcher.scaffold.animation.RubberbandScaffoldAnimationController
import de.mm20.launcher2.ui.launcher.scaffold.animation.ScaffoldAnimationController
import de.mm20.launcher2.ui.launcher.scaffold.animation.ZoomInScaffoldAnimationController
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.scaffold.components.SearchComponent
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.filters.KeyboardFilterBar
import de.mm20.launcher2.ui.launcher.searchbar.LauncherSearchBar
import de.mm20.launcher2.ui.theme.transparency.transparency
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.pow
import kotlin.math.roundToInt

enum class ScaffoldAnimation {
    Rubberband,
    Push,
    ZoomIn,
}

internal data class ScaffoldGesture(
    val component: ScaffoldComponent,
    val animation: ScaffoldAnimation,
)

enum class SearchBarPosition {
    Top,
    Bottom,
}

internal data class ScaffoldConfiguration(
    /**
     * The main component
     */
    val homeComponent: ScaffoldComponent,
    /**
     * Search component that is activated when the search bar is tapped.
     */
    val searchComponent: SearchComponent,
    val swipeUp: ScaffoldGesture? = null,
    val swipeDown: ScaffoldGesture? = null,
    val swipeLeft: ScaffoldGesture? = null,
    val swipeRight: ScaffoldGesture? = null,
    val doubleTap: ScaffoldGesture? = null,
    val longPress: ScaffoldGesture? = null,
    val homeButton: ScaffoldGesture? = null,
    /**
     * Position of the search bar
     */
    val searchBarPosition: SearchBarPosition = SearchBarPosition.Top,
    val searchBarStyle: SearchBarStyle = SearchBarStyle.Hidden,
    /**
     * If true, the search bar does not scroll out of view
     */
    val fixedSearchBar: Boolean = false,
    /**
     * The color that is used as background for secondary pages.
     */
    val backgroundColor: Color,
    /**
     * Wallpaper blur radius. 0 to disable.
     */
    val wallpaperBlurRadius: Dp = 32.dp,
    /**
     * Show the navigation bar
     */
    val showNavBar: Boolean = true,
    val darkNavBarIcons: Boolean = false,
    /**
     * Show the status bar
     */
    val showStatusBar: Boolean = true,
    val darkStatusBarIcons: Boolean = false,
    /**
     * Finishes the activity when back is pressed while on home component.
     * Used for assistant mode.
     */
    val finishOnBack: Boolean = false,
    val darkSearchBar: Boolean = false,
) {
    val searchBarTap = ScaffoldGesture(
        component = searchComponent,
        animation = ScaffoldAnimation.ZoomIn,
    )

    /**
     * Returns true if the given config prevents the user from accessing search or settings,
     * so that the user is locked out and the launcher is soft-bricked
     */
    fun isUseless(): Boolean {
        return searchBarStyle == SearchBarStyle.Hidden &&
                listOfNotNull(
                    swipeUp,
                    swipeDown,
                    swipeLeft,
                    swipeRight,
                    doubleTap,
                    longPress,
                    homeButton,
                ).none { it.component.showSearchBar }
    }
}

private operator fun ScaffoldConfiguration.get(gesture: Gesture): ScaffoldGesture? {
    return when (gesture) {
        Gesture.SwipeUp -> swipeUp
        Gesture.SwipeDown -> swipeDown
        Gesture.SwipeLeft -> swipeLeft
        Gesture.SwipeRight -> swipeRight
        Gesture.DoubleTap -> doubleTap
        Gesture.LongPress -> longPress
        Gesture.HomeButton -> homeButton
        Gesture.TapSearchBar -> searchBarTap
    }
}

enum class Gesture(val orientation: Orientation?) {
    SwipeUp(Orientation.Vertical),
    SwipeDown(Orientation.Vertical),
    SwipeLeft(Orientation.Horizontal),
    SwipeRight(Orientation.Horizontal),
    DoubleTap(null),
    LongPress(null),
    TapSearchBar(null),
    HomeButton(null),
}

internal class LauncherScaffoldState(
    private val config: ScaffoldConfiguration,
    val size: Size,
    private val touchSlop: Float,
    /**
     * The threshold (in px) where a rubberband gesture is considered to be over the threshold
     * (releasing it would snap to the next page)
     */
    private val rubberbandThreshold: Float,
    /**
     * The minimum velocity (in px/s) where a fling will snap to the next page, regardless of the
     * current offset.
     */
    private val velocityThreshold: Float,
    private val maxSearchBarOffset: Float,
    private val onHapticFeedback: (HapticFeedbackType) -> Unit,
    initialGesture: Gesture? = null,
    initialIsLocked: Boolean = false,
    initialIsSearchBarHidden: Boolean = false,
) {
    private val rubberbandAnimationController = RubberbandScaffoldAnimationController(
        rubberbandThreshold = rubberbandThreshold,
        velocityThreshold = velocityThreshold,
    )
    private val pushAnimationController = PushScaffoldAnimationController(
        velocityThreshold = velocityThreshold,
    )

    private fun getAnimationController(animation: ScaffoldAnimation?): ScaffoldAnimationController? {
        return when (animation) {
            ScaffoldAnimation.Rubberband -> rubberbandAnimationController
            ScaffoldAnimation.Push -> pushAnimationController
            ScaffoldAnimation.ZoomIn -> ZoomInScaffoldAnimationController
            null -> null
        }
    }

    private fun getAnimationController(gesture: Gesture?): ScaffoldAnimationController? {
        val animation = gesture?.let { config[it]?.animation }
        return getAnimationController(animation)
    }

    private val initialOffset3D: Offset3D = initialGesture?.let { gesture ->
        getAnimationController(config[gesture]?.animation)?.initialOffset(gesture, size)
    } ?: Offset3D.Zero

    private val currentPage: ScaffoldPage
        get() = if (isSettledOnSecondaryPage) ScaffoldPage.Secondary else ScaffoldPage.Home

    private var currentOffset3D by mutableStateOf(initialOffset3D)

    private fun isOverThreshold(animation: ScaffoldAnimation, offset: Offset3D): Boolean {
        return when (animation) {
            ScaffoldAnimation.Rubberband -> {
                offset.x.absoluteValue > rubberbandThreshold || offset.y.absoluteValue > rubberbandThreshold
            }

            ScaffoldAnimation.Push -> {
                offset.x.absoluteValue > size.width * 0.5f || offset.y.absoluteValue > size.height * 0.5f
            }

            ScaffoldAnimation.ZoomIn -> false
        }
    }

    val currentOffset: Offset
        get() = currentOffset3D.toOffset2D()
    val currentZOffset: Float
        get() = currentOffset3D.z
    var currentGesture by mutableStateOf<Gesture?>(initialGesture)
        private set

    /**
     * True if the search is animating to open after tapping the search bar or performing a tap gesture.
     */
    private var isOpeningSearch by mutableStateOf(false)
    val currentSearchBarOffset by derivedStateOf {
        val base = when {
            currentComponent?.showSearchBar == false -> homePageSearchBarOffset
            else -> homePageSearchBarOffset * (1 - currentProgress) + secondaryPageSearchBarOffset * currentProgress
        }
        base + if (currentAnimation == ScaffoldAnimation.Rubberband && !isOpeningSearch) currentOffset.y else 0f
    }
    private var homePageSearchBarOffset by mutableFloatStateOf(0f)
    private var secondaryPageSearchBarOffset by mutableFloatStateOf(0f)

    var isSearchBarFocused by mutableStateOf(config.homeComponent is SearchComponent)

    val statusBarScrim by derivedStateOf {
        !isAtTop
    }

    val navBarScrim by derivedStateOf {
        !isAtBottom
    }

    val darkStatusBarIcons by derivedStateOf {
        val isLightBackground = config.backgroundColor.luminance() > 0.5f
        when {
            statusBarScrim -> isLightBackground
            currentProgress < 0.5f && !config.homeComponent.drawBackground -> {
                config.darkStatusBarIcons
            }

            currentProgress >= 0.5f && currentComponent?.drawBackground == false -> {
                config.darkStatusBarIcons
            }

            else -> {
                isLightBackground
            }
        }
    }
    val darkNavBarIcons by derivedStateOf {
        val isLightBackground = config.backgroundColor.luminance() > 0.5f
        when {
            navBarScrim -> isLightBackground
            currentProgress < 0.5f && !config.homeComponent.drawBackground -> {
                config.darkNavBarIcons
            }

            currentProgress >= 0.5f && currentComponent?.drawBackground == false -> {
                config.darkNavBarIcons
            }

            else -> {
                isLightBackground
            }
        }
    }

    val isAtTop by derivedStateOf {
        val component = if (!isSettledOnSecondaryPage) null else currentComponent
        (component?.isAtTop?.value ?: config.homeComponent.isAtTop.value) != false
    }

    val isAtBottom by derivedStateOf {
        val component = if (!isSettledOnSecondaryPage) null else currentComponent
        (component?.isAtBottom?.value ?: config.homeComponent.isAtBottom.value) != false
    }

    val searchBarLevel by derivedStateOf {
        val component = currentComponent

        val homeLevel = if (config.searchBarPosition == SearchBarPosition.Top) {
            when (config.homeComponent.isAtTop.value) {
                true if config.homeComponent.drawBackground -> SearchBarLevel.Active
                true -> SearchBarLevel.Resting
                false -> SearchBarLevel.Raised
                null -> null
            }
        } else {
            when (config.homeComponent.isAtBottom.value) {
                true if config.homeComponent.drawBackground -> SearchBarLevel.Active
                true -> SearchBarLevel.Resting
                false -> SearchBarLevel.Raised
                null -> null
            }
        }

        val secondaryLevel = if (config.searchBarPosition == SearchBarPosition.Top) {
            when (component?.isAtTop?.value) {
                true if (component.drawBackground) -> SearchBarLevel.Active
                true -> SearchBarLevel.Resting
                false -> SearchBarLevel.Raised
                null -> null
            }
        } else {
            when (component?.isAtBottom?.value) {
                true if (component.drawBackground) -> SearchBarLevel.Active
                true -> SearchBarLevel.Resting
                false -> SearchBarLevel.Raised
                null -> null
            }
        }

        when (currentProgress) {
            0f -> homeLevel ?: SearchBarLevel.Active
            1f -> secondaryLevel ?: homeLevel ?: SearchBarLevel.Active
            else if homeLevel != null && secondaryLevel != null -> maxOf(homeLevel, secondaryLevel)
            else if homeLevel != null -> homeLevel
            else -> SearchBarLevel.Active
        }
    }

    /**
     * True if any page is open, false if on home page.
     */
    var isSettledOnSecondaryPage by mutableStateOf(initialGesture != null)
        private set

    /**
     * 0..1 current progress
     * 0: home page
     * 1: any other page
     */
    val currentProgress by derivedStateOf {
        val dir = currentGesture ?: return@derivedStateOf 0f
        val controller = getAnimationController(dir) ?: return@derivedStateOf 0f
        controller.calculateProgress(
            direction = dir,
            offset = currentOffset3D,
            currentPage = currentPage,
            size = size,
        )
    }

    val currentAnimation by derivedStateOf {
        val dir = currentGesture ?: return@derivedStateOf null
        config[dir]?.animation
    }

    val currentComponent by derivedStateOf {
        val dir = currentGesture ?: return@derivedStateOf null
        config[dir]?.component
    }

    private val offsetAnimatable =
        Animatable(Offset3D.Zero, Offset3D.VectorConverter)

    /** Bumped by every direct jump; an animation started before it may no longer write the offset. */
    private var offsetGeneration = 0

    /** Sets the offset at once and retires any animation still running. */
    private fun jumpTo(offset: Offset3D) {
        offsetGeneration++
        currentOffset3D = offset
    }

    private suspend fun animateOffset3DTo(
        target: Offset3D,
        initialVelocity: Offset3D = Offset3D.Zero,
        // Fork: stop at half a pixel instead of 0.01px, so a page does not creep the last pixels for long
        // after the swipe (device test: the page "sticks there for a second" when swiping back).
        animationSpec: AnimationSpec<Offset3D> = spring(visibilityThreshold = Offset3D(0.5f, 0.5f, 0.002f)),
    ) {
        // Only a jump (reset, page switch) retires this animation; animations still queue one after another.
        val gen = offsetGeneration
        offsetAnimatable.snapTo(currentOffset3D)
        offsetAnimatable.animateTo(
            target,
            animationSpec = animationSpec,
            initialVelocity = initialVelocity,
        ) {
            // Fork (round 37): transitions run NonCancellable, so one still running after reset() or a page
            // switch kept writing its old target (device: the launcher ignored every swipe until restart).
            if (gen == offsetGeneration) currentOffset3D = this.value
        }
    }

    private val searchBarAnimatable =
        Animatable(0f, Float.VectorConverter)

    var isDragged by mutableStateOf(false)
        private set

    suspend fun onDragStarted() {
        healStuckState()
        if (isLocked || currentZOffset > 0f) return
        isDragged = true
        offsetAnimatable.stop()
    }


    /** Distance dragged back toward the page search came from (round 13). */
    private var backPull = 0f

    /** Search opened from a side page: dragging it away does not move it; on release it slides back. */
    private fun returningFromSearch() = returnGesture != null && currentComponent is SearchComponent && isSettledOnSecondaryPage

    /** How far [d] goes against the search page's opening direction (positive = toward closing). */
    private fun againstOpening(d: Offset): Float {
        val g = currentGesture ?: return 0f
        val t = getAnimationController(g)?.calculateTargetOffset(g, ScaffoldPage.Secondary, size) ?: return 0f
        return if (g.orientation == Orientation.Vertical) -d.y * kotlin.math.sign(t.y) else -d.x * kotlin.math.sign(t.x)
    }

    fun onDrag(offset: Offset) {
        if (isLocked || currentZOffset > 0f) return
        if (returningFromSearch()) {
            backPull = (backPull + againstOpening(offset)).coerceAtLeast(0f)
            return
        }
        if (currentGesture == null || (!isSettledOnSecondaryPage && currentOffset.x.absoluteValue <= touchSlop && currentOffset.y.absoluteValue <= touchSlop)) {
            currentGesture = getSwipeDirection(config, offset)
        }

        val direction = currentGesture ?: return

        val gesture = config[direction] ?: return
        val controller = getAnimationController(gesture.animation) ?: return
        val wasOverThreshold = isOverThreshold(gesture.animation, currentOffset3D)

        val targetOffset = controller.calculateOffset(
            direction = direction,
            currentOffset = currentOffset3D,
            delta = Offset3D.from2D(offset),
            currentPage = currentPage,
            size = size,
            isAtTop = isAtTop,
            isAtBottom = isAtBottom,
        )
        currentOffset3D = targetOffset

        val isOverThreshold = isOverThreshold(gesture.animation, currentOffset3D)
        if (wasOverThreshold != isOverThreshold) {
            onHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }

    private fun getSwipeDirection(config: ScaffoldConfiguration, offset: Offset): Gesture? {
        when {
            (offset.x >= 0 && offset.y >= 0) -> {
                return if (offset.x > offset.y && config.swipeRight != null) {
                    Gesture.SwipeRight
                } else if (offset.x < offset.y && config.swipeDown != null && isAtTop) {
                    Gesture.SwipeDown
                } else {
                    null
                }
            }

            (offset.x < 0 && offset.y < 0) -> {
                return if (offset.x < offset.y && config.swipeLeft != null) {
                    Gesture.SwipeLeft
                } else if (offset.x > offset.y && config.swipeUp != null && isAtBottom) {
                    Gesture.SwipeUp
                } else {
                    null
                }
            }

            (offset.x >= 0 && offset.y < 0) -> {
                return if (offset.x > -offset.y && config.swipeRight != null) {
                    Gesture.SwipeRight
                } else if (offset.x < -offset.y && config.swipeUp != null && isAtBottom) {
                    Gesture.SwipeUp
                } else {
                    null
                }
            }

            (offset.x < 0 && offset.y >= 0) -> {
                return if (offset.x < -offset.y && config.swipeLeft != null) {
                    Gesture.SwipeLeft
                } else if (offset.x > -offset.y && config.swipeDown != null && isAtTop) {
                    Gesture.SwipeDown
                } else {
                    null
                }
            }
        }
        return null
    }

    /**
     * Called when the drag gesture is stopped.
     * This will perform the fling animation and snap to the next page if needed.
     * @param velocity The velocity at the end of the drag gesture.
     * @param disallowPageChange If true, the page will not change even if the velocity is over the threshold.
     */
    suspend fun onDragStopped(velocity: Velocity, disallowPageChange: Boolean = false) {
        isDragged = false
        if (isLocked || currentZOffset > 0f) return
        if (returningFromSearch()) {
            // One clean slide straight back to that page; home never shows in between (device test).
            val go = backPull > size.minDimension * 0.12f || againstOpening(Offset(velocity.x, velocity.y)) > velocityThreshold
            backPull = 0f
            if (go) switchBack()
            return
        }
        val velocity = when {
            !isAtTop && !isAtBottom -> velocity.copy(y = 0f)
            !isAtTop -> velocity.copy(y = velocity.y.coerceAtMost(0f))
            !isAtBottom -> velocity.copy(y = velocity.y.coerceAtLeast(0f))
            else -> velocity
        }
        if (currentGesture == null) {
            currentOffset3D = Offset3D.Zero
        }
        val direction = currentGesture ?: return
        val wasPageOpen = isSettledOnSecondaryPage

        val gesture = config[direction] ?: return

        val controller = getAnimationController(gesture.animation) ?: return
        val currentOffset3DValue = currentOffset3D
        val wasOverThreshold = isOverThreshold(gesture.animation, currentOffset3DValue)

        val targetPage = if (disallowPageChange) {
            currentPage
        } else {
            controller.calculateTargetPage(
                direction = direction,
                offset = currentOffset3DValue,
                velocity = velocity,
                currentPage = currentPage,
                size = size,
            )
        }
        isSettledOnSecondaryPage = targetPage == ScaffoldPage.Secondary

        val targetOffset = controller.calculateTargetOffset(
            direction = direction,
            targetPage = targetPage,
            size = size,
        )

        if (gesture.animation == ScaffoldAnimation.Push) {
            val isOverThreshold = isOverThreshold(gesture.animation, targetOffset)
            if (wasOverThreshold != isOverThreshold) {
                onHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            }
        }

        val didPageChange = isSettledOnSecondaryPage != wasPageOpen
        if (didPageChange && gesture.animation == ScaffoldAnimation.Rubberband) {
            onHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }


        // Search opened from a side page and dragged away: back to that page, not home.
        if (didPageChange && !isSettledOnSecondaryPage && gesture.component is SearchComponent && returnGesture != null) {
            switchBack()
            return
        }

        val settleTarget = currentOffset3D.copy(x = targetOffset.x, y = targetOffset.y)
        if (didPageChange) {
            transitionToPage(
                targetPage = if (isSettledOnSecondaryPage) ScaffoldPage.Secondary else ScaffoldPage.Home,
                component = gesture.component,
            ) {
                animateOffset3DTo(
                    target = settleTarget,
                    initialVelocity = Offset3D(velocity.x, velocity.y, 0f),
                )
            }
        } else {
            animateOffset3DTo(
                target = settleTarget,
                initialVelocity = Offset3D(velocity.x, velocity.y, 0f),
            )
        }

        if (!isSettledOnSecondaryPage) currentGesture = null
    }

    suspend fun onDoubleTap() {
        performTapGesture(Gesture.DoubleTap)
    }

    suspend fun onLongPress() {
        performTapGesture(Gesture.LongPress)
    }

    suspend fun onHomeButtonPress() {
        returnGesture = null
        performTapGesture(Gesture.HomeButton)

    }

    suspend fun onSearchBarTap() {
        if (currentComponent is SearchComponent) return
        openSearch()
    }

    /**
     * Called by components to notify the scaffold that a child component has been scrolled vertically.
     * Used to update the search bar position and visibility.
     * Note that we aren't interested in horizontal scroll events.
     *
     * @param delta The y delta of the scroll event, in pixels.
     */
    fun onComponentScroll(delta: Float) {
        if (isSearchBarHidden || config.fixedSearchBar) return
        if (isSettledOnSecondaryPage) {
            secondaryPageSearchBarOffset = if (config.searchBarPosition == SearchBarPosition.Top) {
                (secondaryPageSearchBarOffset - delta).coerceIn(-maxSearchBarOffset, 0f)
            } else {
                (secondaryPageSearchBarOffset + delta).coerceIn(0f, maxSearchBarOffset)
            }
        } else {
            homePageSearchBarOffset = if (config.searchBarPosition == SearchBarPosition.Top) {
                (homePageSearchBarOffset - delta).coerceIn(-maxSearchBarOffset, 0f)
            } else {
                (homePageSearchBarOffset + delta).coerceIn(0f, maxSearchBarOffset)
            }
        }
    }

    fun setProgress(progress: Float) {
        val gesture = currentGesture ?: return
        val anim = currentAnimation ?: return

        when (gesture) {
            Gesture.TapSearchBar, Gesture.DoubleTap, Gesture.LongPress -> {
                currentOffset3D = Offset3D(z = progress)
            }

            else -> {
                val x = when (gesture) {
                    Gesture.SwipeLeft -> -1f
                    Gesture.SwipeRight -> 1f
                    else -> 0f
                }
                val y = when (gesture) {
                    Gesture.SwipeUp -> -1f
                    Gesture.SwipeDown -> 1f
                    else -> 0f
                }

                currentOffset3D = if (anim == ScaffoldAnimation.Push) {
                    Offset3D(
                        x * size.width * progress,
                        y * size.height * progress
                    )
                } else {
                    Offset3D(
                        x * rubberbandThreshold * (1f - progress),
                        y * rubberbandThreshold * (1f - progress)
                    )
                }

            }
        }
    }

    private val backInterpolation = PathInterpolator(0f, 0f, 0f, 1f)

    private companion object {
        /** A back swipe that sent no progress for this long is over, whatever its callback said. */
        const val StaleBackLockMs = 3000L
    }
    fun onPredictiveBack(progress: Float) {
        if (!isSettledOnSecondaryPage) return
        // Search opened from a side page: the system back swipe must not drag it toward home (round 14);
        // on release it slides straight back to that page.
        if (returningFromSearch()) return
        val controller = getAnimationController(currentAnimation) ?: return

        val progress = backInterpolation.getInterpolation(progress)

        val p = controller.calculatePredictiveBackProgress(progress)

        setProgress(p)
    }

    suspend fun onPredictiveBackCancel() {
        val gesture = currentGesture ?: return
        val anim = currentAnimation ?: return

        if (gesture.orientation == null) {
            animateOffset3DTo(
                currentOffset3D.copy(z = 1f),
                animationSpec = tween(100),
            )
        } else {
            val targetOffset = if (anim == ScaffoldAnimation.Rubberband) {
                Offset.Zero
            } else {
                when (gesture) {
                    Gesture.SwipeLeft -> Offset(-size.width, 0f)
                    Gesture.SwipeRight -> Offset(size.width, 0f)
                    Gesture.SwipeUp -> Offset(0f, -size.height)
                    Gesture.SwipeDown -> Offset(0f, size.height)
                    else -> Offset.Zero
                }
            }

            animateOffset3DTo(currentOffset3D.copy(x = targetOffset.x, y = targetOffset.y))
        }
    }

    /**
     * End the predictive back gesture and return to the home page.
     */
    suspend fun onPredictiveBackEnd() {
        // Fork (device test: going back "takes a second"): short tween instead of a slow-settling spring.
        navigateBack(fast = true)
    }

    suspend fun navigateBack(fast: Boolean = false) {
        if (currentComponent is SearchComponent && switchBack()) return
        val gesture = currentGesture ?: run { healStuckState(); return }
        val component = currentComponent ?: return

        unlock()
        isSettledOnSecondaryPage = false

        transitionToPage(ScaffoldPage.Home, component) {
            if (gesture.orientation == null) {
                animateOffset3DTo(
                    Offset3D.Zero,
                    animationSpec = tween(100),
                )
            } else {
                animateOffset3DTo(
                    Offset3D.Zero,
                    animationSpec = if (fast) tween(150) else spring(),
                )
            }
        }
    }

    private suspend fun performTapGesture(gesture: Gesture) {
        val component = config[gesture]?.component ?: return

        if (component.hapticFeedback) onHapticFeedback(HapticFeedbackType.LongPress)

        if (component is SearchComponent && gesture != Gesture.TapSearchBar) {
            openSearch()
            return
        }
        currentGesture = gesture

        currentOffset3D = currentOffset3D.copy(z = 0f)
        transitionToPage(ScaffoldPage.Secondary, component) {
            animateOffset3DTo(
                Offset3D(z = 1f),
                animationSpec = tween(300),
            )
            isSettledOnSecondaryPage = true
        }
    }

    private suspend fun transitionToPage(
        targetPage: ScaffoldPage,
        component: ScaffoldComponent,
        animate: suspend () -> Unit,
    ) = withContext(NonCancellable) {
        when (targetPage) {
            ScaffoldPage.Secondary -> {
                config.homeComponent.onPreDismiss(this@LauncherScaffoldState)
                component.onPreActivate(this@LauncherScaffoldState)
            }

            ScaffoldPage.Home -> {
                component.onPreDismiss(this@LauncherScaffoldState)
                config.homeComponent.onPreActivate(this@LauncherScaffoldState)
            }
        }

        animate()

        when (targetPage) {
            ScaffoldPage.Secondary -> {
                component.onActivate(this@LauncherScaffoldState)
                config.homeComponent.onDismiss(this@LauncherScaffoldState)
                homePageSearchBarOffset = 0f
            }

            ScaffoldPage.Home -> {
                config.homeComponent.onActivate(this@LauncherScaffoldState)
                component.onDismiss(this@LauncherScaffoldState)
                currentGesture = null
                secondaryPageSearchBarOffset = 0f
            }
        }
    }

    private suspend fun openSearch() {
        val from = currentComponent
        if (from != null && from !is SearchComponent) {
            // Fork (device test: from the side panel, tapping the search bar first slid home, then opened search):
            // switch straight from the settled side page to search.
            if (config.homeComponent !is SearchComponent && isSettledOnSecondaryPage) {
                switchToSearch(from)
                return
            }
            navigateBack(fast = true)
        }

        if (config.homeComponent is SearchComponent) {
            return
        }

        // If there is any swipe gesture that is a SearchComponent, this takes precedence over the tap
        // This allows to close the search with a reversed swipe
        val gestures =
            listOf(Gesture.SwipeDown, Gesture.SwipeUp, Gesture.SwipeLeft, Gesture.SwipeRight)
        val gesture = gestures.find { config[it]?.component is SearchComponent }

        if (gesture == null) {
            performTapGesture(Gesture.TapSearchBar)
            return
        }
        isOpeningSearch = true
        navigateToPage(gesture)
        isOpeningSearch = false
    }

    /** The side page search was opened from; dragging search away or Back returns there (round 12). */
    private var returnGesture: Gesture? = null

    private suspend fun switchToSearch(from: ScaffoldComponent) {
        val g = listOf(Gesture.SwipeDown, Gesture.SwipeUp, Gesture.SwipeLeft, Gesture.SwipeRight)
            .find { config[it]?.component is SearchComponent } ?: Gesture.TapSearchBar
        // Round 16 (device test: swiping search away went home, not back to the page it came from): the
        // way back is known before the switch animates. Set after it, a touch or the opening fling's tail
        // during those 220 ms interrupted the animation and the line never ran.
        returnGesture = currentGesture
        switchTo(g, from)
    }

    /** Leaves search for the side page it came from; false if it was opened from home. */
    suspend fun leaveSearch(): Boolean = currentComponent is SearchComponent && switchBack()

    /** Search was opened from a side page: slide back to that page instead of going home. */
    private suspend fun switchBack(): Boolean {
        val g = returnGesture ?: return false
        val from = currentComponent ?: return false
        returnGesture = null
        isSettledOnSecondaryPage = true
        switchTo(g, from)
        return true
    }

    /** Swaps one settled side page for another; the new one settles its last 15% with a short ease-out. */
    private suspend fun switchTo(g: Gesture, from: ScaffoldComponent) = withContext(NonCancellable) {
        val to = config[g]?.component ?: return@withContext
        val target = getAnimationController(g)?.calculateTargetOffset(g, ScaffoldPage.Secondary, size) ?: Offset3D(z = 1f)
        from.onPreDismiss(this@LauncherScaffoldState)
        to.onPreActivate(this@LauncherScaffoldState)
        offsetAnimatable.stop()
        currentGesture = g
        jumpTo(Offset3D(target.x * 0.85f, target.y * 0.85f, target.z))
        secondaryPageSearchBarOffset = 0f
        from.onDismiss(this@LauncherScaffoldState)
        try {
            animateOffset3DTo(target, animationSpec = tween(220, easing = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)))
        } finally {
            // Interrupted by a drag or fling (they take the offset over): the page is still the active one.
            to.onActivate(this@LauncherScaffoldState)
        }
    }

    /** The gesture that leads to a page [matches], if one is set up. */
    fun gestureTo(matches: (ScaffoldComponent) -> Boolean): Gesture? =
        listOf(Gesture.SwipeUp, Gesture.SwipeRight, Gesture.SwipeLeft, Gesture.SwipeDown, Gesture.DoubleTap, Gesture.LongPress)
            .find { g -> config[g]?.component?.let(matches) == true }

    /**
     * Round 40: opens a page from a button (the handle above the dock, a function above the apps) the way
     * its swipe does, from home or straight from another page. False when no gesture leads there.
     */
    suspend fun openPage(matches: (ScaffoldComponent) -> Boolean): Boolean {
        val g = gestureTo(matches) ?: return false
        val from = currentComponent
        if (from != null && isSettledOnSecondaryPage) {
            if (from === config[g]?.component) return true
            returnGesture = null
            switchTo(g, from)
        } else if (g.orientation == null) {
            performTapGesture(g)
        } else {
            navigateToPage(g)
        }
        return true
    }

    suspend fun navigateToPage(gesture: Gesture) {
        currentGesture = gesture
        val anim = config[gesture]?.animation ?: return
        val component = config[gesture]!!.component

        transitionToPage(ScaffoldPage.Secondary, component) {
            if (anim == ScaffoldAnimation.Rubberband) {
                val targetOffset = when (gesture) {
                    Gesture.SwipeLeft -> Offset(-rubberbandThreshold, 0f)
                    Gesture.SwipeRight -> Offset(rubberbandThreshold, 0f)
                    Gesture.SwipeUp -> Offset(0f, -rubberbandThreshold)
                    Gesture.SwipeDown -> Offset(0f, rubberbandThreshold)
                    else -> Offset.Zero
                }

                animateOffset3DTo(currentOffset3D.copy(x = targetOffset.x, y = targetOffset.y))
                isSettledOnSecondaryPage = true
                animateOffset3DTo(currentOffset3D.copy(x = 0f, y = 0f))
            } else {
                val targetOffset = when (gesture) {
                    Gesture.SwipeLeft -> Offset(-size.width, 0f)
                    Gesture.SwipeRight -> Offset(size.width, 0f)
                    Gesture.SwipeUp -> Offset(0f, -size.height)
                    Gesture.SwipeDown -> Offset(0f, size.height)
                    else -> Offset.Zero
                }
                animateOffset3DTo(currentOffset3D.copy(x = targetOffset.x, y = targetOffset.y))
                isSettledOnSecondaryPage = true
            }
        }
    }

    suspend fun reset() {
        returnGesture = null
        isSearchBarFocused = false
        jumpTo(Offset3D.Zero)
        unlock()
        isSettledOnSecondaryPage = false

        currentComponent?.let {
            transitionToPage(ScaffoldPage.Home, it) {
                // No extra animation required on reset.
            }
        }
    }

    /*
     * Fork (round 37, device: "sometimes I cannot swipe or open anything until I restart the phone"): the
     * lock was one saved flag. Restored after Android recreated the launcher in the middle of a back swipe,
     * or left set by an edit mode that was gone, it ignored every gesture, and home, screen off and
     * returning all skipped their reset while it was set. Now each holder is known: an edit mode
     * (released when its component leaves) or a running back swipe (released at its end, and treated as
     * stale after [StaleBackLockMs] without progress). Nothing of it is saved.
     */
    private val editLocks = androidx.compose.runtime.mutableStateListOf<String>()
    private var backLocked by mutableStateOf(false)
    private var backLockedAt = 0L

    /** If true, all gestures are ignored. */
    val isLocked: Boolean get() = editLocks.isNotEmpty() || backLocked

    /** A component is in edit mode (long press on the blocks). */
    val isEditing: Boolean get() = editLocks.isNotEmpty()

    var isSearchBarHidden by mutableStateOf(initialIsSearchBarHidden)
        private set

    /** Edit mode of [owner] started: gestures off, search bar out of the way. */
    suspend fun lockForEdit(owner: String) {
        if (owner in editLocks) return
        editLocks += owner
        hideSearchBarForLock()
    }

    /** Edit mode of [owner] ended. */
    suspend fun unlockForEdit(owner: String) {
        if (!editLocks.remove(owner)) return
        if (!isLocked && isSearchBarHidden) {
            isSearchBarHidden = false
            resetSearchBarOffset()
        }
    }

    /** [owner] left the screen (disposed) while it may still hold a lock: release without animation. */
    fun releaseEditLock(owner: String) {
        if (!editLocks.remove(owner)) return
        if (!isLocked && isSearchBarHidden) {
            isSearchBarHidden = false
            homePageSearchBarOffset = 0f
            secondaryPageSearchBarOffset = 0f
        }
    }

    /** A predictive back swipe started (and while it moves: [onBackLockProgress]). */
    fun beginBackLock() {
        backLocked = true
        backLockedAt = System.currentTimeMillis()
    }

    fun onBackLockProgress() {
        backLockedAt = System.currentTimeMillis()
    }

    fun endBackLock() {
        backLocked = false
    }

    /**
     * Clears what nobody holds any more: a back lock without progress for [StaleBackLockMs], and an offset
     * left on home by an interrupted transition (no page, no animation, yet not at rest), which made every
     * drag return early. Called when a drag starts, on home, on screen off and on return. True if it healed.
     */
    fun healStuckState(): Boolean {
        var healed = false
        if (backLocked && System.currentTimeMillis() - backLockedAt > StaleBackLockMs) {
            backLocked = false
            healed = true
        }
        if (!isLocked && currentGesture == null && !isDragged && !offsetAnimatable.isRunning && currentOffset3D != Offset3D.Zero) {
            jumpTo(Offset3D.Zero)
            isSettledOnSecondaryPage = false
            healed = true
        }
        if (healed && isSearchBarHidden && !isLocked) {
            isSearchBarHidden = false
            homePageSearchBarOffset = 0f
            secondaryPageSearchBarOffset = 0f
        }
        return healed
    }

    private suspend fun hideSearchBarForLock() {
        isSearchBarHidden = true
        searchBarAnimatable.snapTo(currentSearchBarOffset)
        searchBarAnimatable.animateTo(
            if (config.searchBarPosition == SearchBarPosition.Bottom) maxSearchBarOffset else -maxSearchBarOffset,
            tween(500)
        ) {
            if (isSettledOnSecondaryPage) {
                secondaryPageSearchBarOffset = this.value
            } else {
                homePageSearchBarOffset = this.value
            }
        }
    }

    /** Ends a back lock (navigation finished); an edit lock stays until its edit mode ends. */
    suspend fun unlock() {
        backLocked = false
        if (!isLocked && isSearchBarHidden) {
            isSearchBarHidden = false
            resetSearchBarOffset()
        }
    }

    suspend fun resetSearchBarOffset() {
        searchBarAnimatable.snapTo(currentSearchBarOffset)
        searchBarAnimatable.animateTo(
            0f,
            tween(500)
        ) {
            if (isSettledOnSecondaryPage) {
                secondaryPageSearchBarOffset = this.value
            } else {
                homePageSearchBarOffset = this.value
            }
        }
    }
}

@Composable
internal fun LauncherScaffold(
    modifier: Modifier,
    config: ScaffoldConfiguration,
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalActivity.current as AppCompatActivity
    val view = LocalView.current
    val hasPages = activity is de.mm20.launcher2.ui.launcher.LauncherActivity

    val wallpaperManager = remember(activity) { WallpaperManager.getInstance(activity) }

    val density = LocalDensity.current
    val systemBarInsets = WindowInsets.displayCutout
        .union(WindowInsets.waterfall)
        .let { if (config.showStatusBar) it.union(WindowInsets.statusBars) else it }
        .let { if (config.showNavBar) it.union(WindowInsets.navigationBars) else it }

    val searchVM = viewModel<SearchVM>()
    val searchActions = searchVM.searchActionResults
    val highlightedResult by searchVM.bestMatch
    val filters by searchVM.filters
    val filterBar by searchVM.filterBar.collectAsState(false)
    val filterBarItems by searchVM.filterBarItems.collectAsState(emptyList())
    val launchOnEnter by searchVM.launchOnEnter.collectAsState(false)

    val hazeState = rememberHazeState()

    BoxWithConstraints(
        // Fork (round 42): fades out under a full page, which then stands on the wallpaper. Not in the assistant's
        // window, which is another activity over the launcher.
        modifier = if (hasPages) modifier.underPages() else modifier,
    ) {
        val width = this.maxWidth
        val height = this.maxHeight
        val widthPx = width.toPixels()
        val heightPx = height.toPixels()

        val touchSlop = LocalViewConfiguration.current.touchSlop
        val minFlingVelocity = 125.dp.toPixels()
        val rubberbandThreshold = 64.dp.toPixels()
        val maxSearchBarOffset = (
                if (config.searchBarPosition == SearchBarPosition.Top) systemBarInsets.getTop(
                    density
                )
                else systemBarInsets.getBottom(density)
                ) + 128.dp.toPixels()

        val hapticFeedback = LocalHapticFeedback.current

        val state =
            rememberSaveable(
                widthPx, heightPx, touchSlop, rubberbandThreshold, minFlingVelocity, config,
                saver = listSaver(
                    save = {
                        listOf(
                            it.currentGesture,
                            // Round 37: hidden only by an edit mode, which hides it again when it re-locks.
                            false,
                            // Round 37: the lock is never restored (see editLocks); kept for the list's shape.
                            false,
                        )
                    },
                    restore = {
                        LauncherScaffoldState(
                            config = config,
                            size = Size(widthPx, heightPx),
                            touchSlop = touchSlop,
                            rubberbandThreshold = rubberbandThreshold,
                            velocityThreshold = minFlingVelocity,
                            maxSearchBarOffset = maxSearchBarOffset,
                            onHapticFeedback = {
                                hapticFeedback.performHapticFeedback(it)
                            },
                            initialGesture = it[0] as Gesture?,
                            initialIsSearchBarHidden = it[1] as Boolean,
                            initialIsLocked = it[2] as Boolean,
                        )
                    }
                )
            ) {
                LauncherScaffoldState(
                    config = config,
                    size = Size(widthPx, heightPx),
                    touchSlop = touchSlop,
                    rubberbandThreshold = rubberbandThreshold,
                    velocityThreshold = minFlingVelocity,
                    maxSearchBarOffset = maxSearchBarOffset,
                    onHapticFeedback = {
                        hapticFeedback.performHapticFeedback(it)
                    }
                )
            }

        LaunchedEffect(state.isAtTop, state.isAtBottom) {
            if (state.currentProgress > 0f && state.currentProgress < 1f) {
                return@LaunchedEffect
            }
            when (state.currentComponent?.reverseScrolling) {
                true -> if (state.isAtBottom) state.resetSearchBarOffset()
                false -> if (state.isAtTop) state.resetSearchBarOffset()
                else -> {}
            }
        }

        val barH = de.mm20.launcher2.ui.launcher.widgets.school.barHeight()
        val searchBarHeight by animateDpAsState(
            if (state.isSearchBarHidden) 0.dp
            // Fork: the pill (64/76dp) plus its 12dp margin; search actions add a row below.
            else if (searchActions.isEmpty()) barH + 12.dp
            else barH + 60.dp
        )

        // Fork: progress read through derivedStateOf so a swipe does not recompose the scaffold every frame.
        val searchSettled by remember(state, config) {
            derivedStateOf {
                state.currentProgress == 1f && state.currentComponent is SearchComponent ||
                    state.currentProgress == 0f && config.homeComponent is SearchComponent
            }
        }
        val isFilterBarVisible = searchSettled && filterBar && WindowInsets.isImeVisible


        val imeCurrent = WindowInsets.ime.getBottom(LocalDensity.current).toFloat()
        val imeSource = WindowInsets.imeAnimationSource.getBottom(LocalDensity.current).toFloat()
        val imeTarget = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current).toFloat()
        val imeProgress = (imeCurrent /
                (imeSource - imeTarget).absoluteValue.coerceAtLeast(imeCurrent))
            .coerceIn(0f, 1f)

        val filterBarHeight by animateDpAsState(if (isFilterBarVisible) imeProgress * 50.dp else 0.dp)

        LaunchedEffect(state) {
            config.homeComponent.onPreActivate(state)
            config.homeComponent.onActivate(state)

            val activity = (activity as? SharedLauncherActivity) ?: return@LaunchedEffect

            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    state.healStuckState()
                    if (activity.pauseTime > 0L && System.currentTimeMillis() - activity.pauseTime < 50L && activity.isNewIntent) {
                        if (!state.isLocked) {
                            if (state.currentProgress > 0f) {
                                state.onPredictiveBackEnd()
                            } else {
                                state.onHomeButtonPress()
                            }
                        } else {
                            activity.onBackPressedDispatcher.onBackPressed()
                        }
                    } else if (activity.pauseTime > 0L && System.currentTimeMillis() - activity.pauseTime > 5000L) {
                        if (!state.isEditing) {
                            if (state.currentComponent?.survivesPause != true) {
                                state.reset()
                            }
                            searchVM.reset()
                        }
                    }
                    awaitCancellation()
                } finally {
                    activity.pauseTime = System.currentTimeMillis()
                    activity.pauseOnHome = !state.isSettledOnSecondaryPage
                }
            }
        }


        // Fork (device test: returning from an app was not smooth): when the launcher goes to the background
        // from the app list, go home right then, while nothing is visible, instead of jumping from the list to
        // home after the user is back.
        LaunchedEffect(state) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    awaitCancellation()
                } finally {
                    if (!state.isLocked && state.currentComponent is SearchComponent && config.homeComponent !is SearchComponent) {
                        withContext(NonCancellable) {
                            // Back to the page search came from (round 14), else home.
                            if (!state.leaveSearch()) state.reset()
                            searchVM.reset()
                        }
                    }
                }
            }
        }

        // Fork (round 12): screen off means the next screen on starts on home, from any page.
        val appContext = LocalContext.current.applicationContext
        DisposableEffect(state, appContext) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                    state.healStuckState()
                    PageVeil.sleep.tryEmit(Unit)
                    if (state.isEditing) return
                    scope.launch {
                        state.reset()
                        searchVM.reset()
                    }
                }
            }
            androidx.core.content.ContextCompat.registerReceiver(
                appContext, receiver, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            onDispose { runCatching { appContext.unregisterReceiver(receiver) } }
        }

        LaunchedEffect(
            config, activity, view,
            state.darkStatusBarIcons,
            state.darkNavBarIcons,
        ) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val insetsController = WindowInsetsControllerCompat(activity.window, view)
                insetsController.isAppearanceLightStatusBars = state.darkStatusBarIcons
                insetsController.isAppearanceLightNavigationBars = state.darkNavBarIcons
                if (config.showStatusBar) {
                    insetsController.show(WindowInsetsCompat.Type.statusBars())
                } else {
                    insetsController.hide(WindowInsetsCompat.Type.statusBars())
                }
                if (config.showNavBar) {
                    insetsController.show(WindowInsetsCompat.Type.navigationBars())
                } else {
                    insetsController.hide(WindowInsetsCompat.Type.navigationBars())
                }
            }
        }

        if (config.wallpaperBlurRadius > 0.dp) {
            val maxRadius = config.wallpaperBlurRadius.toPixels()
            WallpaperBlur { blurStep(maxRadius, if (hasPages) maxOf(state.currentProgress, PageVeil.value) else state.currentProgress) }
        }

        val awayFromHome by remember(state) { derivedStateOf { state.currentProgress > 0f } }
        if (!config.finishOnBack || awayFromHome) {
            PredictiveBackHandler {
                try {
                    state.beginBackLock()
                    it.collect {
                        state.onBackLockProgress()
                        state.onPredictiveBack(it.progress)
                    }
                    scope.launch { state.onPredictiveBackEnd() }
                } catch (_: CancellationException) {
                    scope.launch { state.onPredictiveBackCancel() }
                } finally {
                    state.endBackLock()
                }
            }
        }

        val nestedScrollConnection = remember(state) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero

                    if (state.currentProgress != 0f && state.currentProgress != 1f) {
                        state.onDrag(available)
                        return available
                    }

                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (source == NestedScrollSource.UserInput) {
                        state.onDrag(available)
                        return available
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    // Fork: while a page transition is moving, the flick belongs to it, not to a child (the
                    // panel's pager used to swallow it, so going back needed half the screen).
                    if (state.currentProgress != 0f && state.currentProgress != 1f) {
                        state.onDragStopped(available)
                        return available
                    }
                    return super.onPreFling(available)
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity
                ): Velocity {

                    if (state.currentProgress > 0f && !state.isSettledOnSecondaryPage) {
                        state.onDragStopped(available)
                        return available
                    } else if (state.currentProgress < 1f && state.isSettledOnSecondaryPage) {
                        state.onDragStopped(available)
                        return available
                    } else {
                        state.onDragStopped(available, disallowPageChange = true)
                        return available
                    }
                }
            }
        }

        var draggableOrientation by remember {
            mutableStateOf(state.currentGesture?.orientation)
        }

        LaunchedEffect(state.isSettledOnSecondaryPage, state.currentGesture) {
            if (!state.isSettledOnSecondaryPage) {
                draggableOrientation = null
            } else {
                draggableOrientation = state.currentGesture?.orientation
            }
        }


        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .nestedScroll(nestedScrollConnection)
                .draggable2D(
                    state = rememberDraggable2DState {
                        state.onDrag(it)
                    },
                    enabled = draggableOrientation == null,
                    onDragStarted = {
                        scope.launch {
                            state.onDragStarted()
                        }
                    },
                    onDragStopped = { velocity ->
                        scope.launch {
                            state.onDragStopped(velocity)
                        }
                    }
                )
                .draggable(
                    state = rememberDraggableState {
                        state.onDrag(Offset(0f, it))
                    },
                    orientation = Orientation.Vertical,
                    enabled = draggableOrientation == Orientation.Vertical,
                    onDragStarted = {
                        scope.launch {
                            state.onDragStarted()
                        }
                    },
                    onDragStopped = { velocity ->
                        scope.launch {
                            state.onDragStopped(Velocity(0f, velocity))
                        }
                    },
                )
                .draggable(
                    state = rememberDraggableState {
                        state.onDrag(Offset(it, 0f))
                    },
                    orientation = Orientation.Horizontal,
                    enabled = draggableOrientation == Orientation.Horizontal,
                    onDragStarted = {
                        scope.launch {
                            state.onDragStarted()
                        }
                    },
                    onDragStopped = { velocity ->
                        scope.launch {
                            state.onDragStopped(Velocity(velocity, 0f))
                        }
                    }
                )
        ) {
            val searchBarInsets = WindowInsets(
                top = if (config.searchBarPosition == SearchBarPosition.Top) searchBarHeight + 8.dp else 8.dp,
                bottom = if (config.searchBarPosition == SearchBarPosition.Bottom) searchBarHeight + 8.dp else 8.dp
            )

            val filterBarInsets = WindowInsets(
                bottom = filterBarHeight
            )

            val systemGestureBottomInset =
                WindowInsets.systemGestures.getBottom(LocalDensity.current)

            CompositionLocalProvider(
                LocalScaffoldPage provides ScaffoldPage.Home,
            ) {
                config.homeComponent.Component(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(
                            wallpaperManager,
                            config.doubleTap,
                            config.longPress,
                            systemGestureBottomInset,
                        ) {
                            detectTapGestures(
                                onDoubleTap = config.doubleTap?.let {
                                    { scope.launch { state.onDoubleTap() } }
                                },
                                onLongPress = config.longPress?.let {
                                    { offset ->
                                        if (offset.y < (size.height - systemGestureBottomInset).toFloat()) {
                                            scope.launch { state.onLongPress() }
                                        }
                                    }
                                },
                                onTap = {
                                    wallpaperManager.sendWallpaperCommand(
                                        view.windowToken,
                                        WallpaperManager.COMMAND_TAP,
                                        it.x.toInt(),
                                        it.y.toInt(),
                                        0,
                                        null
                                    )
                                }
                            )
                        }
                        .homePageAnimation(
                            state,
                            if (config.homeComponent.drawBackground) {
                                config.backgroundColor.copy(alpha = MaterialTheme.transparency.background)
                            } else {
                                Color.Transparent
                            }
                        ),
                    insets = systemBarInsets
                        .let { if (config.homeComponent.hasIme) it.union(WindowInsets.ime) else it }
                        .let {
                            if (config.searchBarStyle == SearchBarStyle.Hidden) it else it.add(
                                searchBarInsets
                            )
                        }
                        .asPaddingValues(),
                    state
                )
            }

            SecondaryPage(
                state = state,
                config = config,
                modifier = Modifier
                    .fillMaxSize(),
                insets = systemBarInsets
                    .let { if (state.currentComponent?.hasIme == true) it.union(WindowInsets.ime) else it }
                    .add(searchBarInsets).add(filterBarInsets)
                    .asPaddingValues(),
            )

            // Fork (round 19, device test: tapping just below the search bar in the app list opened the app
            // under it): on the open search page, the bar's whole strip down to the screen edge belongs to
            // the bar. Taps there focus the search; drags still go to the page (swipe down closes it).
            if (config.searchBarPosition == SearchBarPosition.Bottom && state.currentComponent is SearchComponent &&
                state.isSettledOnSecondaryPage && !WindowInsets.isImeVisible
            ) {
                val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(nav + de.mm20.launcher2.ui.launcher.widgets.school.barHeight() + 24.dp)
                        .pointerInput(Unit) {
                            detectTapGestures {
                                // Off for a frame, then on: the flag can still read "focused" after the
                                // keyboard was closed, and setting it again would change nothing.
                                scope.launch {
                                    state.isSearchBarFocused = false
                                    androidx.compose.runtime.withFrameNanos { }
                                    state.isSearchBarFocused = true
                                }
                            }
                        }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .searchBarAnimation(
                        state,
                        config,
                        systemBarInsets
                            .union(WindowInsets.ime)
                            .add(filterBarInsets)
                            .asPaddingValues()
                    )
            ) {
                LauncherSearchBar(
                    modifier = Modifier
                        .widthIn(max = 916.dp)
                        .align(
                            if (config.searchBarPosition == SearchBarPosition.Top) Alignment.TopCenter
                            else Alignment.BottomCenter
                        ),
                    searchBarOffset = { state.currentSearchBarOffset.roundToInt() },
                    style = config.searchBarStyle,
                    focused = state.isSearchBarFocused,
                    actions = searchActions,
                    level = { state.searchBarLevel },
                    bottomSearchBar = config.searchBarPosition == SearchBarPosition.Bottom,
                    onFocusChange = {
                        if (it) {
                            scope.launch { state.onSearchBarTap() }
                        }
                        state.isSearchBarFocused = it
                    },
                    onKeyboardActionGo = if (launchOnEnter) {
                        { searchVM.launchBestMatchOrAction(activity) }
                    } else null,
                    highlightedAction = highlightedResult as? SearchAction,
                    darkColors = config.darkSearchBar,
                    isSearchOpen = state.currentComponent is SearchComponent && state.isSettledOnSecondaryPage ||
                            config.homeComponent is SearchComponent && !state.isSettledOnSecondaryPage,
                )
            }
            if (isFilterBarVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(y = (1f - imeProgress) * 50.dp)
                        .alpha(imeProgress),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    KeyboardFilterBar(
                        filters = filters,
                        onFiltersChange = { searchVM.setFilters(it) },
                        items = filterBarItems
                    )
                }
            }
        }


        AnimatedVisibility(
            state.statusBarScrim,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeBlur(
                        input = HazeInput.Backdrop(hazeState),
                        style = HazeBlurStyle {
                            blurEnabled(isAtLeastApiLevel(33))
                            blurRadius(4.dp)
                        }
                    )
                    .background(
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = MaterialTheme.transparency.background),
                    )
                    .statusBarsPadding()
            )
        }
        AnimatedVisibility(
            state.navBarScrim,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeBlur(
                        input = HazeInput.Backdrop(hazeState),
                        style = HazeBlurStyle {
                            blurRadius(4.dp)
                        }
                    )
                    .background(
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = MaterialTheme.transparency.background)
                    )
                    .navigationBarsPadding()
            )
        }
    }
}

@Composable
private fun SecondaryPage(
    state: LauncherScaffoldState,
    config: ScaffoldConfiguration,
    modifier: Modifier = Modifier,
    insets: PaddingValues,
) {

    val components = remember(config) {
        setOfNotNull(
            config.swipeUp?.component,
            config.swipeDown?.component,
            config.swipeLeft?.component,
            config.swipeRight?.component,
            config.doubleTap?.component,
            config.longPress?.component,
            config.homeButton?.component,
            config.searchComponent,
        )
    }

    val composables = remember(config) {
        components.associateWith {
            movableContentOf<Modifier, PaddingValues, LauncherScaffoldState> { modifier, insets, state ->
                it.Component(
                    modifier = modifier,
                    insets = insets,
                    state = state
                )
            }
        }
    }

    val component = state.currentComponent

    if (component != null) {

        val mod = modifier
            .fillMaxSize()
            .secondaryPageAnimation(
                state,
                config.backgroundColor.copy(alpha = MaterialTheme.transparency.background),
            )
        val composable = composables[component]

        CompositionLocalProvider(
            LocalScaffoldPage provides ScaffoldPage.Secondary
        ) {
            composable?.invoke(mod, insets, state)
        }
    }

    // Keep other components alive, but out of the viewport
    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(x = state.size.width.toInt(), y = 0) }
    ) {
        for ((k, v) in composables) {
            if (k == component) continue
            v.invoke(modifier, insets, state)
        }
    }
}

private fun Modifier.homePageAnimation(
    state: LauncherScaffoldState,
    backgroundColor: Color,
): Modifier {
    val dir = state.currentGesture ?: return this.background(backgroundColor)
    val component = state.currentComponent ?: return this.background(backgroundColor)

    if (state.currentAnimation == ScaffoldAnimation.Rubberband) {
        return this then component.homePageModifier(
            state,
            Modifier
                .background(backgroundColor)
                .graphicsLayer {
                    translationX =
                        if (dir.orientation == Orientation.Horizontal) state.currentOffset.x else 0f
                    translationY =
                        if (dir.orientation == Orientation.Vertical) state.currentOffset.y else 0f
                    if (!state.isSettledOnSecondaryPage) {
                        alpha = (1f - state.currentProgress).coerceAtMost(1f)
                        scaleX = 1f - (state.currentProgress * 0.03f)
                        scaleY = 1f - (state.currentProgress * 0.03f)
                    } else {
                        alpha = ((1f - state.currentProgress) * 2f - 1f).coerceAtLeast(0f)
                    }
                }
        )
    }

    if (state.currentAnimation == ScaffoldAnimation.ZoomIn) {
        return this then Modifier
            .graphicsLayer {
                scaleX = 1f - (state.currentProgress * 0.03f)
                scaleY = 1f - (state.currentProgress * 0.03f)
                alpha = (1f - state.currentProgress).coerceIn(0f, 1f)
            }
            .background(backgroundColor)
    }

    return this then component.homePageModifier(
        state,
        Modifier
            .background(backgroundColor)
            .absoluteOffset {
                IntOffset(
                    x = if (dir.orientation == Orientation.Horizontal) state.currentOffset.x.toInt() else 0,
                    y = if (dir.orientation == Orientation.Vertical) state.currentOffset.y.toInt() else 0
                )
            })
}

/**
 * Fork: the swipe progress is read only in draw and layout lambdas (background alpha, offsets, corner
 * shape), never during composition, so the side pages are not recomposed on every frame of a swipe.
 */
private fun Modifier.secondaryPageAnimation(
    state: LauncherScaffoldState,
    backgroundColor: Color,
): Modifier {
    state.currentGesture ?: return this
    val component = state.currentComponent ?: return this
    val drawBg = component.drawBackground
    val background = Modifier.drawBehind {
        if (drawBg) drawRect(backgroundColor.copy(alpha = backgroundColor.alpha * state.currentProgress))
    }

    if (state.currentAnimation == ScaffoldAnimation.Rubberband) {
        return this then background
            .graphicsLayer {
                val dir = state.currentGesture
                translationX =
                    if (dir?.orientation == Orientation.Horizontal) state.currentOffset.x else 0f
                translationY =
                    if (dir?.orientation == Orientation.Vertical) state.currentOffset.y else 0f
                if (state.isSettledOnSecondaryPage) {
                    alpha = (state.currentProgress).coerceAtMost(1f)
                    scaleX = 1f - ((1f - state.currentProgress) * 0.03f)
                    scaleY = 1f - ((1f - state.currentProgress) * 0.03f)
                } else {
                    alpha = (state.currentProgress * 2f - 1f).coerceAtLeast(0f)
                }
            }

    }
    if (state.currentAnimation == ScaffoldAnimation.ZoomIn) {
        return this then background
            .graphicsLayer {
                scaleX = 1f - ((1f - state.currentProgress) * 0.03f)
                scaleY = 1f - ((1f - state.currentProgress) * 0.03f)
                alpha = (state.currentProgress).coerceAtMost(1f)
            }
    }

    return this then Modifier
        .absoluteOffset {
            when (state.currentGesture) {
                Gesture.SwipeUp -> IntOffset(0, state.size.height.toInt())
                Gesture.SwipeDown -> IntOffset(0, -state.size.height.toInt())
                Gesture.SwipeLeft -> IntOffset(state.size.width.toInt(), 0)
                Gesture.SwipeRight -> IntOffset(-state.size.width.toInt(), 0)
                else -> IntOffset(state.size.width.toInt(), 0)
            }
        }
        .absoluteOffset {
            IntOffset(
                x = if (state.currentGesture?.orientation == Orientation.Horizontal) state.currentOffset.x.toInt() else 0,
                y = if (state.currentGesture?.orientation == Orientation.Vertical) state.currentOffset.y.toInt() else 0
            )
        }
        .composed {
            val base = MaterialTheme.shapes.extraLarge
            Modifier
                .graphicsLayer {
                    val progress = state.currentProgress
                    shape = if (progress < 0.95f) {
                        base
                    } else {
                        val p = 1f - ((progress - 0.95f) * 20f).coerceIn(0f, 1f)
                        val shapeSize = state.size
                        if (base is CutCornerShape) {
                            CutCornerShape(
                                topStart = base.topStart.toPx(shapeSize, this) * p,
                                topEnd = base.topEnd.toPx(shapeSize, this) * p,
                                bottomEnd = base.bottomEnd.toPx(shapeSize, this) * p,
                                bottomStart = base.bottomStart.toPx(shapeSize, this) * p,
                            )
                        } else {
                            RoundedCornerShape(
                                topStart = base.topStart.toPx(shapeSize, this) * p,
                                topEnd = base.topEnd.toPx(shapeSize, this) * p,
                                bottomEnd = base.bottomEnd.toPx(shapeSize, this) * p,
                                bottomStart = base.bottomStart.toPx(shapeSize, this) * p,
                            )
                        }
                    }
                    clip = true
                }
                .then(background)
        }
}

private fun Modifier.searchBarAnimation(
    state: LauncherScaffoldState,
    config: ScaffoldConfiguration,
    insets: PaddingValues,
): Modifier {
    val offsetFactor = if (config.searchBarPosition == SearchBarPosition.Top) -1f else 1f

    val component = state.currentComponent

    val systemBarInset =
        if (config.searchBarPosition == SearchBarPosition.Top) insets.calculateTopPadding() else insets.calculateBottomPadding()
    val hidden = config.searchBarStyle == SearchBarStyle.Hidden

    // Fork: progress read in the offset lambda (layout phase), not in composition.
    val modifier =
        if (component?.showSearchBar == false && hidden) {
            // Fork (round 15, device test): invisible was not enough. The pill still took taps on pages
            // without it, right over their own bottom bar: tapping the "Môj deň" chat field opened search,
            // its mic opened the search bar's voice action (a settings prompt). Off screen it gets none.
            Modifier
                .alpha(0f)
                .offset { IntOffset(0, state.size.height.toInt()) }
        } else if (!hidden) {
            Modifier
        } else {
            // Fork (round 15): the shared pill motion (rise, grow, soft landing), like the dock and the bars.
            Modifier.graphicsLayer {
                val progress = if (state.currentAnimation == ScaffoldAnimation.Rubberband) {
                    (state.currentProgress * 2f).coerceAtMost(1f)
                } else {
                    state.currentProgress
                }
                pillAt((128.dp + systemBarInset).toPx(), progress)
                translationY *= offsetFactor
            }
        }

    return this then (component?.searchBarModifier(state, modifier)
        ?: modifier) then Modifier.padding(insets)
}