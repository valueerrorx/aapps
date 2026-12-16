package solutions.xapient.aapps.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlin.coroutines.resume
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDefaults
import platform.StoreKit.SKStoreReviewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UISceneActivationState
import platform.UIKit.UIWindowScene

// Native Bewertung wie auf Android: ab dem 3. Start, danach hoechstens jeden 3. Start, nur in Ruhe
object Review {
    private const val GAP = 3
    private const val FIRST_DELAY = 5_000L
    private const val POLL = 3_000L
    private const val CALM = 5_000L
    private const val STARTS = "aapps_review_starts"
    private const val NEXT = "aapps_review_next"

    // > 0 waehrend einer Runde oder Messung (Busy)
    var busy = 0
        set(v) {
            field = v
            if (v == 0) idleAt = TimeSource.Monotonic.markNow()
        }

    // Ende der letzten Runde; ruhig erst nach CALM ohne Busy
    private var idleAt: TimeSource.Monotonic.ValueTimeMark? = null

    private fun idle() = busy == 0 && (idleAt?.elapsedNow()?.inWholeMilliseconds ?: CALM) >= CALM
    private var counted = false
    private val d get() = NSUserDefaults.standardUserDefaults

    private fun next() = if (d.objectForKey(NEXT) != null) d.integerForKey(NEXT) else GAP.toLong()

    // laeuft, solange die App freigeschaltet sichtbar ist; Abbruch beendet das Warten
    suspend fun run() {
        // Screenshot-Tests (-aappsScene) bleiben ohne Dialog
        if (d.objectForKey("aappsScene") != null) return
        if (!counted) {
            counted = true
            d.setInteger(d.integerForKey(STARTS) + 1, STARTS)
        }
        if (d.integerForKey(STARTS) < next()) return
        delay(FIRST_DELAY)
        while (true) {
            // Im Hintergrund kein Poll (z. B. sleepr spielt die ganze Nacht)
            if (inBackground()) {
                awaitActive()
                delay(FIRST_DELAY)
                continue
            }
            val scene = activeScene()
            if (scene != null && idle()) {
                ask(scene)
                return
            }
            delay(POLL)
        }
    }

    private fun inBackground() =
        UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateBackground

    private suspend fun awaitActive() = suspendCancellableCoroutine { cont ->
        val center = NSNotificationCenter.defaultCenter
        var observer: Any? = null
        observer = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ ->
            observer?.let { center.removeObserver(it) }
            observer = null
            if (cont.isActive) cont.resume(Unit)
        }
        cont.invokeOnCancellation { observer?.let { center.removeObserver(it) } }
        // zwischen Pruefung und Anmeldung aktiv geworden
        if (!inBackground() && cont.isActive) {
            observer?.let { center.removeObserver(it) }
            observer = null
            cont.resume(Unit)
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
