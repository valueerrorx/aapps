package solutions.xapient.tunr.audio

import android.util.Log
import solutions.xapient.tunr.domain.Frame
import solutions.xapient.tunr.domain.Reading
import java.util.Locale

// Diagnose pro Analyse; an mit: adb shell setprop log.tag.tunr VERBOSE
object FrameLog {
    private const val TAG = "tunr"

    fun write(f: Frame, r: Reading) {
        if (!Log.isLoggable(TAG, Log.VERBOSE)) return
        Log.v(TAG, String.format(Locale.ROOT, "hz=%.1f db=%.1f cl=%.2f | act=%b str=%d tgt=%d cents=%.1f",
            f.hz, f.rmsDb, f.clarity, r.active, r.string, r.target, r.cents))
    }
}
