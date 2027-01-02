package de.mm20.launcher2.ui.launcher.widgets.school.home

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import de.mm20.launcher2.ui.launcher.widgets.school.pages.PagesFrame
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

private fun wide(w: Int, h: Int, o: com.android.resources.ScreenOrientation) = Paparazzi(
    deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = w, screenHeight = h, xdpi = 320, ydpi = 320, density = Density.create(320), orientation = o, locale = "sk"),
    theme = "android:Theme.Material.NoActionBar",
    maxPercentDifference = 0.1,
)

/** The tablet (1280 x 800dp). */
class HomeTabletScreenshotTest {
    @get:Rule
    val paparazzi = wide(2560, 1600, com.android.resources.ScreenOrientation.LANDSCAPE)

    @Test
    fun more() = paparazzi.snapshot { HomeFrame.More(LocalDateTime.parse("2026-11-10T16:20"), parts = HomeStore.defaultParts(true) - HomePart.Brief, abi = PagesFrame.abi) }

    @Test
    fun tablet() = paparazzi.snapshot { HomeFrame.Home(LocalDateTime.parse("2026-11-10T16:20"), dock = 7, brief = true) }
}

/** The tablet held upright (800 x 1280dp). */
class HomeUprightScreenshotTest {
    @get:Rule
    val paparazzi = wide(1600, 2560, com.android.resources.ScreenOrientation.PORTRAIT)

    @Test
    fun upright() = paparazzi.snapshot { HomeFrame.Home(LocalDateTime.parse("2026-11-10T20:20"), dock = 7, brief = true) }
}

/** The Fold, open (about 775 x 930dp). */
class HomeFoldScreenshotTest {
    @get:Rule
    val paparazzi = wide(1550, 1860, com.android.resources.ScreenOrientation.PORTRAIT)

    @Test
    fun more() = paparazzi.snapshot { HomeFrame.More(LocalDateTime.parse("2026-11-10T16:20")) }

    @Test
    fun more_days() = paparazzi.snapshot { HomeFrame.More(LocalDateTime.parse("2026-11-10T16:20"), log = PagesFrame.log) }

    @Test
    fun fold() = paparazzi.snapshot { HomeFrame.Home(LocalDateTime.parse("2026-11-10T16:20"), dock = 7) }
}
