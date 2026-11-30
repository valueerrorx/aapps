package solutions.xapient.thinkr.screenshots

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import solutions.xapient.aapps.core.ui.AappsTheme
import solutions.xapient.thinkr.Games
import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.ferry.FerryGame
import solutions.xapient.thinkr.domain.ferry.FerryState
import solutions.xapient.thinkr.ui.Phase
import solutions.xapient.thinkr.ui.ThinkrAccent

// Ferry-Zustaende laut SPEC.md; record: :apps:thinkr:recordRoborazziDebug
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7)
class FerryScreenshotTest {

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
    )

    private fun shot(name: String, qualifiers: String? = null, fontScale: Float = 1f, content: @Composable () -> Unit) {
        if (qualifiers != null) RuntimeEnvironment.setQualifiers(qualifiers)
        if (fontScale != 1f) RuntimeEnvironment.setFontScale(fontScale)
        captureRoboImage("screenshots/$name.png", options) {
            AappsTheme(ThinkrAccent) { content() }
        }
    }

    // optimale Route zur Haelfte abfahren: Fahrgaeste an Bord, Ziele offen
    private fun sailed(seed: Long, level: Int, part: Double = 0.5): FerryState {
        var s = FerryGame.start(seed, level, Difficulty.NORMAL)
        val route = s.trip.harbor.route()
        var t = 400L
        for (v in route.take((route.size * part).toInt())) {
            s = FerryGame.input(s, v, t)
            t += 700
        }
        return FerryGame.tick(s, t)
    }

    @Composable private fun Play(s: FerryState) = Games.Ferry.Frozen(s, Phase.PLAYING)

    @Test fun ferry_play() = shot("ferry_play") { Play(sailed(4, 3)) }
    @Test fun ferry_play_de() = shot("ferry_play_de", "+de") { Play(sailed(4, 3)) }
    @Test fun ferry_play_land() = shot("ferry_play_land", "+land") { Play(sailed(4, 3)) }
    @Test fun ferry_play_font200() = shot("ferry_play_font200", fontScale = 2f) { Play(sailed(4, 3)) }
    @Test fun ferry_play_360dp() = shot("ferry_play_360dp", "w360dp-h740dp-normal-long-notround-any-xhdpi-keyshidden-nonav") { Play(sailed(4, 3)) }
    @Test fun ferry_tablet() = shot("ferry_tablet", RobolectricDeviceQualifiers.MediumTablet) { Play(sailed(9, 18, 0.4)) }
    @Test fun ferry_hard() = shot("ferry_hard") { Play(sailed(9, 18, 0.4)) }
    @Test fun ferry_countdown() = shot("ferry_countdown") { Games.Ferry.Frozen(FerryGame.start(4, 3, Difficulty.NORMAL), Phase.COUNTDOWN, count = 3) }
    @Test fun ferry_countdown_de_font200() = shot("ferry_countdown_de_font200", "+de", fontScale = 2f) {
        Games.Ferry.Frozen(FerryGame.start(4, 3, Difficulty.NORMAL), Phase.COUNTDOWN, count = 2)
    }
    @Test fun ferry_paused() = shot("ferry_paused") { Games.Ferry.Frozen(sailed(4, 3), Phase.PAUSED) }
    @Test fun ferry_intro_de() = shot("ferry_intro_de", "+de") { Games.Ferry.Frozen(FerryGame.start(4, 3, Difficulty.NORMAL), Phase.INTRO) }
}
