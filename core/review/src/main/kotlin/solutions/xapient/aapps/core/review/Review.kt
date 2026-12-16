package solutions.xapient.aapps.core.review

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.ReviewManagerFactory

// Native Bewertung: ab dem 3. Start, danach jeden 3. Start, nur in ruhigen Momenten
object Review {
    const val GAP = 3
    private const val PREFS = "aapps_review"
    private const val FIRST_DELAY = 5_000L
    private const val POLL = 3_000L

    // > 0 solange eine Runde oder Messung laeuft (nur Main-Thread)
    var busy = 0

    // Im Test durch FakeReviewManager ersetzbar
    var factory: (Context) -> ReviewManager = { ReviewManagerFactory.create(it) }

    // Robolectric fragt nie automatisch
    var auto = Build.FINGERPRINT != "robolectric"

    private var counted = false

    fun due(starts: Int, next: Int) = starts >= next

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun due(c: Context) = prefs(c).let { due(it.getInt("starts", 0), it.getInt("next", GAP)) }

    // Zaehlt den Start einmal pro Prozess und fragt spaeter im ruhigen Moment; liefert Abbruch
    fun schedule(activity: Activity, calm: ((Boolean) -> Unit) -> Unit = { it(true) }): () -> Unit {
        val p = prefs(activity)
        if (!counted) {
            counted = true
            p.edit().putInt("starts", p.getInt("starts", 0) + 1).apply()
        }
        if (!auto || !due(activity)) return {}
        val h = Handler(Looper.getMainLooper())
        var stopped = false
        fun gone() = stopped || activity.isFinishing || activity.isDestroyed || !due(activity)
        lateinit var tick: Runnable
        tick = Runnable {
            if (gone()) return@Runnable
            if (busy > 0 || !activity.hasWindowFocus()) {
                h.postDelayed(tick, POLL)
                return@Runnable
            }
            runCatching {
                calm { ok ->
                    if (gone()) return@calm
                    if (ok && busy == 0) ask(activity) else h.postDelayed(tick, POLL)
                }
            }.onFailure { h.postDelayed(tick, POLL) }
        }
        h.postDelayed(tick, FIRST_DELAY)
        return {
            stopped = true
            h.removeCallbacks(tick)
        }
    }

    // Naechste Frage vormerken, dann API; Fehler still schlucken
    fun ask(activity: Activity) {
        val p = prefs(activity)
        p.edit().putInt("next", p.getInt("starts", 0) + GAP).apply()
        runCatching {
            val m = factory(activity)
            m.requestReviewFlow().addOnCompleteListener { t ->
                if (t.isSuccessful && !activity.isFinishing && !activity.isDestroyed) {
                    runCatching { m.launchReviewFlow(activity, t.result) }
                }
            }
        }
    }

    internal fun reset() {
        counted = false
        busy = 0
        factory = { ReviewManagerFactory.create(it) }
    }
}
