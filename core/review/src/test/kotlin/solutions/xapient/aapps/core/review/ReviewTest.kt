package solutions.xapient.aapps.core.review

import android.app.Activity
import android.content.Context
import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewInfo
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.testing.FakeReviewManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReviewTest {

    // Zeichnet den Aufruf von launchReviewFlow auf
    private class Spy(c: Context) : ReviewManager {
        val fake = FakeReviewManager(c)
        var launched = false
        override fun requestReviewFlow(): Task<ReviewInfo> = fake.requestReviewFlow()
        override fun launchReviewFlow(a: Activity, i: ReviewInfo): Task<Void> {
            launched = true
            return fake.launchReviewFlow(a, i)
        }
    }

    private lateinit var activity: Activity

    private fun prefs() = activity.getSharedPreferences("aapps_review", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        Review.reset()
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        prefs().edit().clear().commit()
    }

    @After
    fun tearDown() = Review.reset()

    @Test
    fun dueFromThirdStartThenEveryThird() {
        assertFalse(Review.due(1, Review.GAP))
        assertFalse(Review.due(2, Review.GAP))
        assertTrue(Review.due(3, Review.GAP))
        assertFalse(Review.due(5, 6))
        assertTrue(Review.due(6, 6))
    }

    @Test
    fun countsOncePerProcessAndNeverAsksInRobolectric() {
        var asked = false
        Review.factory = { asked = true; Spy(it) }
        Review.schedule(activity)
        Review.schedule(activity)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, prefs().getInt("starts", 0))
        assertFalse(asked)
    }

    @Test
    fun askLaunchesFlowAndSchedulesNext() {
        prefs().edit().putInt("starts", 3).commit()
        val spy = Spy(activity)
        Review.factory = { spy }
        Review.ask(activity)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(spy.launched)
        assertEquals(6, prefs().getInt("next", 0))
    }

    @Test
    fun brokenManagerIsSwallowed() {
        prefs().edit().putInt("starts", 3).commit()
        Review.factory = { error("kein Play Store") }
        Review.ask(activity)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(6, prefs().getInt("next", 0))
    }
}
