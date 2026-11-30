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
import solutions.xapient.thinkr.domain.pendulum.PendulumGame
import solutions.xapient.thinkr.domain.pendulum.PendulumState
import solutions.xapient.thinkr.ui.Phase
import solutions.xapient.thinkr.ui.ThinkrAccent

// Pendulum-Zustaende laut SPEC.md; record: :apps:thinkr:recordRoborazziDebug
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PendulumScreenshotTest {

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

    // n Karten richtig beantworten, dann die naechste Karte kurz nach dem Erscheinen zeigen
    private fun answered(seed: Long, level: Int, n: Int): PendulumState {
        var s = PendulumGame.start(seed, level, Difficulty.NORMAL)
        repeat(n) { s = PendulumGame.input(s, s.truth, s.shownAt + 600) }
        return PendulumGame.tick(s, s.shownAt + 300)
    }

    @Composable private fun Play(s: PendulumState) = Games.Pendulum.Frozen(s, Phase.PLAYING)

    @Test fun pendulum_play() = shot("pendulum_play") { Play(answered(4, 3, 6)) }
    @Test fun pendulum_play_de() = shot("pendulum_play_de", "+de") { Play(answered(4, 3, 6)) }
    @Test fun pendulum_play_land() = shot("pendulum_play_land", "+land") { Play(answered(4, 3, 6)) }
    @Test fun pendulum_play_font200() = shot("pendulum_play_font200", fontScale = 2f) { Play(answered(4, 3, 6)) }
    @Test fun pendulum_play_360dp() = shot("pendulum_play_360dp", "w360dp-h740dp-normal-long-notround-any-xhdpi-keyshidden-nonav") { Play(answered(4, 3, 6)) }
    @Test fun pendulum_tablet() = shot("pendulum_tablet", RobolectricDeviceQualifiers.MediumTablet) { Play(answered(7, 14, 9)) }
    @Test fun pendulum_hard() = shot("pendulum_hard") { Play(answered(7, 14, 9)) }
    @Test fun pendulum_countdown() = shot("pendulum_countdown") { Games.Pendulum.Frozen(PendulumGame.start(4, 3, Difficulty.NORMAL), Phase.COUNTDOWN, count = 3) }
    @Test fun pendulum_countdown_de_font200() = shot("pendulum_countdown_de_font200", "+de", fontScale = 2f) {
        Games.Pendulum.Frozen(PendulumGame.start(4, 3, Difficulty.NORMAL), Phase.COUNTDOWN, count = 2)
    }
    @Test fun pendulum_paused() = shot("pendulum_paused") { Games.Pendulum.Frozen(answered(4, 3, 6), Phase.PAUSED) }

    // Anleitung vor der Runde
    private fun intro() = PendulumGame.start(4, 3, Difficulty.NORMAL)
    @Test fun pendulum_intro() = shot("pendulum_intro") { Games.Pendulum.Frozen(intro(), Phase.INTRO) }
    @Test fun pendulum_intro_de() = shot("pendulum_intro_de", "+de") { Games.Pendulum.Frozen(intro(), Phase.INTRO) }
    @Test fun pendulum_intro_de_land() = shot("pendulum_intro_de_land", "+de-land") { Games.Pendulum.Frozen(intro(), Phase.INTRO) }
    @Test fun pendulum_intro_de_font200() = shot("pendulum_intro_de_font200", "+de", fontScale = 2f) { Games.Pendulum.Frozen(intro(), Phase.INTRO) }
}
