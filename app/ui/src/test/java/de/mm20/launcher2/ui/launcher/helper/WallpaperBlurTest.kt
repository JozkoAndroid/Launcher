package de.mm20.launcher2.ui.launcher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperBlurTest {
    @Test
    fun aSwipeChangesTheBlurOnlyAFewTimes() {
        val radii = (0..200).map { blurStep(96f, it / 200f) }
        assertEquals(0, radii.first())
        assertEquals(96, radii.last())
        assertEquals(radii.sorted(), radii)
        assertTrue(radii.zipWithNext().count { (a, b) -> a != b } <= BlurSteps)
    }

    @Test
    fun overshootStaysInRange() {
        assertEquals(96, blurStep(96f, 1.2f))
        assertEquals(0, blurStep(96f, -0.1f))
    }
}
