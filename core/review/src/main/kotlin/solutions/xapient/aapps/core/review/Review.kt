package solutions.xapient.aapps.core.review

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.ReviewManagerFactory

// Native Bewertung: ab dem 3. Start, danach jeden 3. Start, nur in ruhigen Momenten
object Review {
    const val GAP = 3
    private const val PREFS = "aapps_review"
    private const val FIRST_DELAY = 5_000L
    private const val POLL = 3_000L
    private const val CALM = 5_000L

    // > 0 solange eine Runde oder Messung laeuft (nur Main-Thread)
    var busy = 0
        set(v) {
            field = v
            if (v == 0) idleAt = SystemClock.uptimeMillis()
        }

    // Ende der letzten Runde; ruhig erst nach CALM ohne Busy
    private var idleAt = 0L

    private fun idle() = busy == 0 && SystemClock.uptimeMillis() - idleAt >= CALM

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
        val app = activity.application
        val h = Handler(Looper.getMainLooper())
        var stopped = false
        var started = true
        fun gone() = stopped || activity.isFinishing || activity.isDestroyed || !due(activity)
        lateinit var tick: Runnable
        lateinit var life: Application.ActivityLifecycleCallbacks
        fun stop() {
            stopped = true
            h.removeCallbacks(tick)
            app.unregisterActivityLifecycleCallbacks(life)
        }
        tick = Runnable {
            if (gone()) return@Runnable stop()
            if (!started) return@Runnable
            // naechster Poll unabhaengig von der calm-Antwort
            h.postDelayed(tick, POLL)
            if (!idle() || !activity.hasWindowFocus()) return@Runnable
            runCatching {
                calm { ok ->
                    if (!gone() && started && ok && idle()) {
                        stop()
                        ask(activity)
                    }
                }
            }
        }
        // Im Hintergrund kein Poll (z. B. sleepr spielt die ganze Nacht)
        life = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) {
                if (a !== activity || stopped) return
                started = true
                h.removeCallbacks(tick)
                h.postDelayed(tick, FIRST_DELAY)
            }
            override fun onActivityStopped(a: Activity) {
                if (a !== activity) return
                started = false
                h.removeCallbacks(tick)
            }
            override fun onActivityDestroyed(a: Activity) {
                if (a === activity) stop()
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        }
        app.registerActivityLifecycleCallbacks(life)
        h.postDelayed(tick, FIRST_DELAY)
        return ::stop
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
