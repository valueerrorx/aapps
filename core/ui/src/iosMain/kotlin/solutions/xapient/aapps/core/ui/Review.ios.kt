package solutions.xapient.aapps.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.delay
import platform.Foundation.NSUserDefaults
import platform.StoreKit.SKStoreReviewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationState
import platform.UIKit.UIWindowScene

// Native Bewertung wie auf Android: ab dem 3. Start, danach hoechstens jeden 3. Start, nur in Ruhe
object Review {
    private const val GAP = 3
    private const val FIRST_DELAY = 5_000L
    private const val POLL = 3_000L
    private const val STARTS = "aapps_review_starts"
    private const val NEXT = "aapps_review_next"

    // > 0 waehrend einer Runde oder Messung (Busy)
    var busy = 0
    private var counted = false
    private val d get() = NSUserDefaults.standardUserDefaults

    private fun next() = if (d.objectForKey(NEXT) != null) d.integerForKey(NEXT) else GAP.toLong()

    // laeuft, solange die App freigeschaltet sichtbar ist; Abbruch beendet das Warten
    suspend fun run(calm: () -> Boolean = { true }) {
        // Screenshot-Tests (-aappsScene) bleiben ohne Dialog
        if (d.objectForKey("aappsScene") != null) return
        if (!counted) {
            counted = true
            d.setInteger(d.integerForKey(STARTS) + 1, STARTS)
        }
        if (d.integerForKey(STARTS) < next()) return
        delay(FIRST_DELAY)
        while (true) {
            val scene = activeScene()
            if (scene != null && busy == 0 && calm()) {
                ask(scene)
                return
            }
            delay(POLL)
        }
    }

    private fun ask(scene: UIWindowScene) {
        d.setInteger(d.integerForKey(STARTS) + GAP, NEXT)
        // Apple entscheidet selbst, ob der Dialog erscheint
        runCatching { SKStoreReviewController.requestReviewInScene(scene) }
    }

    private fun activeScene(): UIWindowScene? = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .firstOrNull { it.activationState == UISceneActivationState.UISceneActivationStateForegroundActive }
}

@Composable
actual fun Busy() {
    DisposableEffect(Unit) {
        Review.busy++
        onDispose { Review.busy-- }
    }
}
