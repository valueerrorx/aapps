package solutions.xapient.tunr

import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog
import solutions.xapient.tunr.audio.FrameLog
import solutions.xapient.tunr.domain.Frame
import solutions.xapient.tunr.domain.Reading
import solutions.xapient.tunr.ui.TunerState

@RunWith(RobolectricTestRunner::class)
class FrameLogTest {
    // jede Analyse geht mit Ergebnis an trace
    @Test fun stateTracesEveryFrame() {
        val seen = mutableListOf<Pair<Frame, Reading>>()
        val s = TunerState().also { it.trace = { f, r -> seen += f to r } }
        val f = Frame(110f, -30f)
        repeat(3) { s.push(f) }
        assertEquals(3, seen.size)
        assertEquals(f, seen.last().first)
        assertEquals(s.reading, seen.last().second)
    }

    // nur mit log.tag.tunr VERBOSE
    @Test fun logsOnlyWhenEnabled() {
        ShadowLog.clear()
        FrameLog.write(Frame(110f, -30f), Reading())
        assertTrue(ShadowLog.getLogsForTag("tunr").isEmpty())
        ShadowLog.setLoggable("tunr", Log.VERBOSE)
        FrameLog.write(Frame(110f, -30.04f, clarity = 0.97f), Reading())
        val line = ShadowLog.getLogsForTag("tunr").single().msg
        assertTrue(line, line.startsWith("hz=110.0 db=-30.0 cl=0.97"))
    }
}
