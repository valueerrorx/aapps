package solutions.xapient.bundlr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import solutions.xapient.aapps.core.review.Review

// Schluessel-App: kein eigener Kauf, keine Testphase
class MainActivity : ComponentActivity() {
    private var stopReview: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dunkle Basis: helle Symbole auf transparenten Leisten
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent { BundleApp() }
        stopReview = Review.schedule(this)
    }

    override fun onDestroy() {
        stopReview()
        super.onDestroy()
    }
}
