package solutions.xapient.tunr

import solutions.xapient.tunr.domain.Frame
import solutions.xapient.tunr.domain.Instrument
import solutions.xapient.tunr.domain.Notes
import solutions.xapient.tunr.domain.PitchDetector
import solutions.xapient.tunr.domain.PitchTracker
import solutions.xapient.tunr.domain.SlidingWindow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// Kurzer Lauf auf allen Plattformen (auch iOS); die ausfuehrlichen Tests liegen im Android-Modul
class SharedPitchTest {
    @Test
    fun detectsA4ThroughWindow() {
        val rate = 48_000
        val det = PitchDetector(rate)
        val hop = rate / 40
        val win = SlidingWindow(det.size, hop)
        val pcm = ShortArray(hop)
        var t = 0L
        repeat(det.size / hop + 2) {
            for (i in 0 until hop) pcm[i] = (0.3 * 32767 * sin(2 * PI * 440.0 * t++ / rate)).toInt().toShort()
            win.push(pcm)
        }
        val p = assertNotNull(det.detect(win.data))
        assertTrue(abs(p.hz - 440f) < 1f, "erkannt ${p.hz}")
        assertTrue(p.clarity > 0.9f, "clarity ${p.clarity}")
    }

    @Test
    fun noteMath() {
        assertTrue(abs(Notes.hz(69, 440f) - 440f) < 0.01f)
    }

    // Bestaetigung, Stoerfilter und unklare Werte wie im Android-Modul
    @Test
    fun trackerConfirmsAndFilters() {
        fun hz(midi: Int) = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
        val t = PitchTracker(instrument = Instrument.GUITAR)
        assertFalse(t.push(Frame(hz(45), -30f)).active)
        repeat(8) { t.push(Frame(hz(45), -30f)) }
        assertTrue(t.reading.active)
        assertEquals(1, t.reading.string)
        // kurze Stoerung und unklare Werte aendern die Saite nicht
        repeat(2) { t.push(Frame(hz(52), -30f)) }
        repeat(6) { t.push(Frame(hz(50), -30f, clarity = 0.5f)) }
        assertEquals(1, t.reading.string)
        // echter Wechsel nach CONFIRM Analysen
        repeat(PitchTracker.CONFIRM) { t.push(Frame(hz(50), -30f)) }
        assertEquals(2, t.reading.string)
    }
}
