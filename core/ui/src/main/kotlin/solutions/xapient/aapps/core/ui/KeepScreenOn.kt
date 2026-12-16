package solutions.xapient.aapps.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import solutions.xapient.aapps.core.review.Review

// Bildschirm bleibt an, solange dieses Composable sichtbar ist
@Composable
fun KeepScreenOn() {
    Busy()
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

// Laufende Runde oder Messung: solange sichtbar, kein Bewertungsdialog
@Composable
fun Busy() {
    DisposableEffect(Unit) {
        Review.busy++
        onDispose { Review.busy-- }
    }
}
