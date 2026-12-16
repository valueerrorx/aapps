package solutions.xapient.loudr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import solutions.xapient.aapps.core.ui.Aapps
import solutions.xapient.aapps.core.ui.AappsIcon
import solutions.xapient.aapps.core.ui.AappsIconButton
import solutions.xapient.aapps.core.ui.AappsIcons
import solutions.xapient.aapps.core.ui.AappsPillButton
import solutions.xapient.aapps.core.ui.AappsScaffold
import solutions.xapient.aapps.core.ui.Haptics
import solutions.xapient.aapps.core.ui.Busy
import solutions.xapient.aapps.core.ui.KeepScreenOn
import solutions.xapient.aapps.core.ui.Res as CoreRes
import solutions.xapient.aapps.core.ui.aapps_settings
import solutions.xapient.loudr.Settings
import solutions.xapient.loudr.domain.Calibration
import solutions.xapient.loudr.domain.Example
import solutions.xapient.loudr.domain.Reading
import solutions.xapient.loudr.domain.formatDb
import solutions.xapient.loudr.res.Res
import solutions.xapient.loudr.res.footnote
import solutions.xapient.loudr.res.footnote_cal
import solutions.xapient.loudr.res.history
import solutions.xapient.loudr.res.level
import solutions.xapient.loudr.res.level_none
import solutions.xapient.loudr.res.level_over
import solutions.xapient.loudr.res.level_state
import solutions.xapient.loudr.res.mic_allow
import solutions.xapient.loudr.res.mic_allow_short
import solutions.xapient.loudr.res.mic_ask_text
import solutions.xapient.loudr.res.mic_ask_title
import solutions.xapient.loudr.res.mic_blocked_title
import solutions.xapient.loudr.res.mic_failed_text
import solutions.xapient.loudr.res.mic_failed_title
import solutions.xapient.loudr.res.mic_retry
import solutions.xapient.loudr.res.mic_settings
import solutions.xapient.loudr.res.mic_settings_short
import solutions.xapient.loudr.res.mic_silenced_text
import solutions.xapient.loudr.res.mic_silenced_title
import solutions.xapient.loudr.res.pause
import solutions.xapient.loudr.res.reset
import solutions.xapient.loudr.res.resume
import solutions.xapient.loudr.res.status_live
import solutions.xapient.loudr.res.status_paused

enum class MicState { READY, ASK, BLOCKED, FAILED, SILENCED }

// Darunter gilt der Raum als ruhig: Bewertung darf kommen
private const val QUIET_DB = 50f

// Messer: Bogen als Hero, darunter Werte und Verlauf, eine Hauptaktion
@Composable
fun MeterScreen(
    reading: () -> Reading,
    mic: MicState,
    measuring: Boolean,
    settings: Settings,
    haptics: Haptics?,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onMic: () -> Unit,
    onSettings: () -> Unit,
    animate: Boolean = true,
) {
    val ready = mic == MicState.READY
    val live = ready && measuring
    // Bildzeit nur waehrend der Messung; pausiert kein einziges Bild
    val frame = remember { mutableLongStateOf(0L) }
    val version = remember { mutableIntStateOf(0) }
    LaunchedEffect(live, animate) {
        if (live && animate) while (true) withFrameNanos { frame.longValue = it }
    }
    val source by rememberUpdatedState(reading)
    // Busy nur bei Pegel ueber Ruhe (ohne Kalibrier-Offset), 1x pro Sekunde geprueft
    var loud by remember { mutableStateOf(true) }
    LaunchedEffect(live) {
        while (live) {
            loud = !(source().slow < QUIET_DB)
            delay(1_000)
        }
    }
    if (live && loud) Busy()
    if (live && settings.keepOn) KeepScreenOn()
    val display = remember { MeterDisplay { source() } }
    val update = { display.at(frame.longValue, version.intValue, settings.weighting, live, animate) }
    val landscape = LocalWindowInfo.current.containerSize.let { it.width > it.height }

    // Vorlesen: Zusammenfassung hoechstens einmal pro Sekunde, nicht je Bild
    var spoken by remember { mutableStateOf("") }
    LaunchedEffect(live, ready, settings) {
        while (true) {
            spoken = if (ready) describe(reading(), settings) else ""
            if (!live) break
            delay(1_000)
        }
    }

    val gauge: @Composable (Modifier) -> Unit = { m ->
        val desc = stringResource(Res.string.level)
        Gauge(
            display, update, settings.weighting, settings.offset, live, empty = !ready,
            modifier = m.semantics {
                contentDescription = desc
                stateDescription = spoken
                liveRegion = LiveRegionMode.Polite
            },
        ) {
            if (!ready) AappsIcon(LoudrIcons.Mic, null, Aapps.colors.fgMuted, size = 56.dp)
        }
    }
    val top: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ready) Status(live)
            Spacer(Modifier.weight(1f))
            AappsIconButton(AappsIcons.Gear, stringResource(CoreRes.string.aapps_settings), onSettings)
        }
    }
    val bottom: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AappsIconButton(LoudrIcons.Reset, stringResource(Res.string.reset), {
                haptics?.press()
                onReset()
                version.intValue++
            })
            Spacer(Modifier.weight(1f))
            MainAction(mic, live, haptics, onToggle, onMic)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(48.dp))
        }
    }
    val chart: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            BasicText(
                stringResource(Res.string.history).uppercase(),
                Modifier.padding(bottom = 6.dp),
                style = Aapps.type.label.copy(color = Aapps.colors.fgMuted, fontSize = cappedSp(12f, 16f)),
            )
            HistoryChart(display, update, settings.offset, live, Modifier.fillMaxWidth().weight(1f))
        }
    }
    val stats: @Composable (Modifier) -> Unit = { m -> Stats(display, update, settings.weighting, settings.offset, m) }

    AappsScaffold {
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(0.46f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    top()
                    Column(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (ready) {
                            stats(Modifier.fillMaxWidth())
                            Spacer(Modifier.height(16.dp))
                            chart(Modifier.fillMaxWidth().weight(1f).heightIn(max = 130.dp))
                            Spacer(Modifier.height(10.dp))
                            Footnote(settings.offset)
                        } else {
                            // Erklaerung und Aktion als Gruppe, Knopf ueber die ganze Spalte
                            Prompt(mic)
                            Spacer(Modifier.height(16.dp))
                            MainAction(mic, live, haptics, onToggle, onMic, fill = true)
                        }
                    }
                    Spacer(Modifier.height(if (ready) 12.dp else 16.dp))
                    if (ready) bottom()
                }
                gauge(Modifier.weight(0.54f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                top()
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // Bogen hoechstens gut die halbe Hoehe; der Verlauf nimmt, was bleibt
                    val gaugeMax = maxHeight * 0.55f
                    // Bogen und Werte als Gruppe mittig: kein Leerraum zwischen Hero und Ablesewert
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (ready) {
                            gauge(Modifier.padding(horizontal = 8.dp).heightIn(max = gaugeMax).aspectRatio(GAUGE_ASPECT))
                            stats(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                            Spacer(Modifier.height(24.dp))
                            chart(Modifier.fillMaxWidth().padding(horizontal = 24.dp).weight(1f).heightIn(max = 200.dp))
                            Spacer(Modifier.height(10.dp))
                            Footnote(settings.offset)
                        } else {
                            // ohne Mikrofon: kleinerer Bogen, Erklaerung und Aktion direkt darunter
                            gauge(Modifier.fillMaxWidth(0.75f).heightIn(max = gaugeMax).aspectRatio(GAUGE_ASPECT))
                            Prompt(mic)
                            Spacer(Modifier.height(16.dp))
                            Box(Modifier.padding(horizontal = 24.dp)) { MainAction(mic, live, haptics, onToggle, onMic) }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (ready) bottom()
            }
        }
    }
}

@Composable
private fun Status(live: Boolean) {
    val c = Aapps.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(if (live) c.accent else c.fgMuted, CircleShape))
        Spacer(Modifier.width(10.dp))
        BasicText(
            stringResource(if (live) Res.string.status_live else Res.string.status_paused).uppercase(),
            style = Aapps.type.label.copy(color = c.fgMuted),
            maxLines = 1,
        )
    }
}

@Composable
private fun MainAction(
    mic: MicState,
    live: Boolean,
    haptics: Haptics?,
    onToggle: () -> Unit,
    onMic: () -> Unit,
    fill: Boolean = false,
) {
    // grosse Schrift: Kurztext, damit die Pille einzeilig bleibt
    val short = LocalDensity.current.fontScale > 1.3f
    val (text, icon) = when (mic) {
        // nichts zu tun: das System schaltet frei
        MicState.SILENCED -> return
        MicState.READY -> if (live) Res.string.pause to LoudrIcons.Pause else Res.string.resume to LoudrIcons.Play
        MicState.ASK -> (if (short) Res.string.mic_allow_short else Res.string.mic_allow) to LoudrIcons.Mic
        MicState.BLOCKED -> (if (short) Res.string.mic_settings_short else Res.string.mic_settings) to LoudrIcons.Mic
        MicState.FAILED -> Res.string.mic_retry to LoudrIcons.Reset
    }
    AappsPillButton(
        stringResource(text),
        {
            haptics?.press()
            if (mic == MicState.READY) onToggle() else onMic()
        },
        if (fill) Modifier.fillMaxWidth() else Modifier.widthIn(min = 176.dp),
        icon = icon,
        active = !(mic == MicState.READY && live),
    )
}

@Composable
private fun Prompt(mic: MicState) {
    val c = Aapps.colors
    val (title, text) = when (mic) {
        MicState.BLOCKED -> Res.string.mic_blocked_title to blockedText
        MicState.FAILED -> Res.string.mic_failed_title to Res.string.mic_failed_text
        MicState.SILENCED -> Res.string.mic_silenced_title to Res.string.mic_silenced_text
        else -> Res.string.mic_ask_title to Res.string.mic_ask_text
    }
    Column(Modifier.padding(horizontal = 32.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(stringResource(title), style = Aapps.type.title.copy(color = c.fg, textAlign = TextAlign.Center))
        Spacer(Modifier.height(8.dp))
        BasicText(stringResource(text), style = Aapps.type.body.copy(color = c.fgMuted, textAlign = TextAlign.Center))
    }
}

@Composable
private fun Footnote(offset: Float) {
    val text = if (offset == 0f) {
        stringResource(Res.string.footnote)
    } else {
        stringResource(Res.string.footnote_cal, Calibration.label(offset, decimalSeparator()))
    }
    BasicText(
        text,
        Modifier.padding(horizontal = 24.dp),
        // waechst mit der Schrift nur bis 16 sp: der Hinweis bleibt eine Nebenzeile
        style = Aapps.type.body.copy(
            color = Aapps.colors.fgMuted,
            fontSize = cappedSp(12.6f, 16f),
            lineHeight = 1.3.em,
            textAlign = TextAlign.Center,
        ),
    )
}

private suspend fun describe(r: Reading, s: Settings): String {
    val level = Calibration.apply(r.level(s.weighting), s.offset)
    val ex = Example.of(level) ?: return getString(Res.string.level_none)
    if (r.overload) return getString(Res.string.level_over, formatDb(level))
    return getString(Res.string.level_state, formatDb(level), getString(exampleRes(ex)))
}

// Hinweis bei gesperrtem Mikrofon: Android App-Info > Berechtigungen, iOS Einstellungen-App
internal expect val blockedText: StringResource
