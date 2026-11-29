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
import solutions.xapient.thinkr.domain.mosaic.MosaicGame
import solutions.xapient.thinkr.domain.mosaic.MosaicInput
import solutions.xapient.thinkr.domain.mosaic.MosaicState
import solutions.xapient.thinkr.ui.Phase
import solutions.xapient.thinkr.ui.ThinkrAccent

// Mosaic-Zustaende laut SPEC.md; record: :apps:thinkr:recordRoborazziDebug
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7)
class MosaicScreenshotTest {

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

    // alle echten Teile bis auf left an ihren Platz legen (vorher richtig drehen)
    private fun laid(seed: Long, level: Int, left: Int = 1): MosaicState {
        var s = MosaicGame.start(seed, level, Difficulty.NORMAL)
        var t = 400L
        val real = s.sheet.mosaic.pieces.indices.filter { !s.sheet.mosaic.pieces[it].decoy }
        for (i in real.dropLast(left)) {
            repeat(4) { if (s.sheet.mosaic.pieces[i].cells != s.sheet.mosaic.pieces[i].goal) s = MosaicGame.input(s, MosaicInput.Turn(i), t) }
            s = MosaicGame.input(s, MosaicInput.Drop(i, s.sheet.mosaic.pieces[i].home!!), t)
            t += 900
        }
        return MosaicGame.tick(s, t)
    }

    @Composable private fun Play(s: MosaicState) = Games.Mosaic.Frozen(s, Phase.PLAYING)

    @Test fun mosaic_play() = shot("mosaic_play") { Play(laid(4, 3)) }
    @Test fun mosaic_play_de() = shot("mosaic_play_de", "+de") { Play(laid(4, 3)) }
    @Test fun mosaic_play_land() = shot("mosaic_play_land", "+land") { Play(laid(4, 3)) }
    @Test fun mosaic_play_font200() = shot("mosaic_play_font200", fontScale = 2f) { Play(laid(4, 3)) }
    @Test fun mosaic_play_360dp() = shot("mosaic_play_360dp", "w360dp-h740dp-normal-long-notround-any-xhdpi-keyshidden-nonav") { Play(laid(4, 3)) }
    @Test fun mosaic_tablet() = shot("mosaic_tablet", RobolectricDeviceQualifiers.MediumTablet) { Play(laid(9, 18, 3)) }
    @Test fun mosaic_hard() = shot("mosaic_hard") { Play(laid(9, 18, 3)) }
    @Test fun mosaic_countdown() = shot("mosaic_countdown") { Games.Mosaic.Frozen(MosaicGame.start(4, 3, Difficulty.NORMAL), Phase.COUNTDOWN, count = 3) }
    @Test fun mosaic_countdown_de_font200() = shot("mosaic_countdown_de_font200", "+de", fontScale = 2f) {
        Games.Mosaic.Frozen(MosaicGame.start(4, 3, Difficulty.NORMAL), Phase.COUNTDOWN, count = 2)
    }
    @Test fun mosaic_paused() = shot("mosaic_paused") { Games.Mosaic.Frozen(laid(4, 3), Phase.PAUSED) }
    @Test fun mosaic_intro_de() = shot("mosaic_intro_de", "+de") { Games.Mosaic.Frozen(MosaicGame.start(4, 3, Difficulty.NORMAL), Phase.INTRO) }
}
