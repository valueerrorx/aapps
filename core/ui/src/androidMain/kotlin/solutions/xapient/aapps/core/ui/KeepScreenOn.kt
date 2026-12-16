package solutions.xapient.aapps.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import solutions.xapient.aapps.core.review.Review

@Composable
actual fun KeepScreenOn() {
    Busy()
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
actual fun Busy() {
    DisposableEffect(Unit) {
        Review.busy++
        onDispose { Review.busy-- }
    }
}
