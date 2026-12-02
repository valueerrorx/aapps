package solutions.xapient.tunr.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import solutions.xapient.aapps.core.ui.Aapps
import solutions.xapient.aapps.core.ui.AappsIcon
import solutions.xapient.aapps.core.ui.AappsIconButton
import solutions.xapient.aapps.core.ui.AappsIcons
import solutions.xapient.aapps.core.ui.AappsPillButton
import solutions.xapient.aapps.core.ui.AappsScaffold
import solutions.xapient.aapps.core.ui.Haptics
import solutions.xapient.aapps.core.ui.Res as CoreRes
import solutions.xapient.aapps.core.ui.Springs
import solutions.xapient.aapps.core.ui.aapps_settings
import solutions.xapient.aapps.core.ui.glow
import solutions.xapient.tunr.domain.Instrument
import solutions.xapient.tunr.domain.Notation
import solutions.xapient.tunr.domain.Notes
import solutions.xapient.tunr.domain.Settings
import solutions.xapient.tunr.res.Res
import solutions.xapient.tunr.res.a4_label
import solutions.xapient.tunr.res.mic_allow
import solutions.xapient.tunr.res.mic_ask_text
import solutions.xapient.tunr.res.mic_error_text
import solutions.xapient.tunr.res.mic_off
import solutions.xapient.tunr.res.mic_retry
import solutions.xapient.tunr.res.mic_silent
import solutions.xapient.tunr.res.play_tone
import solutions.xapient.tunr.res.status_flat
import solutions.xapient.tunr.res.status_in_tune
import solutions.xapient.tunr.res.status_sharp
import solutions.xapient.tunr.res.string_auto
import solutions.xapient.tunr.res.string_desc
import solutions.xapient.tunr.res.string_done
import solutions.xapient.tunr.res.string_locked

// Mikrofon-Lage aus Sicht der Oberflaeche
enum class MicUi { ON, ASK, BLOCKED, ERROR }

@Composable
fun TunerScreen(
    state: TunerState,
    settings: Settings,
    mic: MicUi,
    locked: Int,
    haptics: Haptics?,
    onLock: (Int) -> Unit,
    onInstrument: () -> Unit,
    onSettings: () -> Unit,
    onMicAction: () -> Unit,
    animate: Boolean = true,
    onPlay: (Int) -> Unit = {},
) {
    if (animate) {
        // Bildschleife nur, solange sich etwas bewegt; sonst wartet sie auf neue Werte
        LaunchedEffect(state) {
            var last = 0L
            while (true) {
                if (state.motion.isSettled) {
                    last = 0L
                    val v = state.version
                    snapshotFlow { state.version }.first { it != v }
                }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 1f / 60f else (now - last) / 1e9f
                    last = now
                    state.motion.step(dt)
                    state.frame++
                }
            }
        }
    }
    // Haptik nur bei neuem Einrasten, nicht beim Zurueckkehren
    val locks = state.coarse.locks
    var locksHandled by remember { mutableIntStateOf(locks) }
    LaunchedEffect(locks) {
        if (locks > locksHandled) haptics?.confirm()
        locksHandled = locks
    }

    // Saite 1,5 s durchgehend gestimmt = abgehakt; neu bei Instrument- oder A4-Wechsel
    val done = remember(settings.instrument, settings.a4) { mutableStateListOf<Int>() }
    val holding = if (animate && state.coarse.heard && state.coarse.inTune) state.coarse.string else -1
    // Key auf "abgehakt", damit Zuruecksetzen per Antippen den Timer neu startet
    val holdingDone = holding in done
    LaunchedEffect(holding, done, holdingDone) {
        if (holding >= 0 && !holdingDone) {
            delay(DONE_MS)
            done += holding
        }
    }

    val landscape = LocalWindowInfo.current.containerSize.let { it.width > it.height }
    val hint = when {
        mic != MicUi.ON -> stringResource(Res.string.mic_off)
        state.micSilent -> stringResource(Res.string.mic_silent)
        else -> null
    }
    val dial: @Composable (Modifier) -> Unit = { m -> TunerDial(state, settings.notation, hint, m) }
    // Platz fuer die Saiten immer reserviert, damit Ring und Zustand beim Moduswechsel nicht springen
    val strings: @Composable () -> Unit = {
        Box(Modifier.height(StringSlot), contentAlignment = Alignment.TopCenter) {
            if (!settings.instrument.chromatic) StringRow(settings.instrument, settings.notation, state.coarse, state.tone, locked, done, haptics, onLock) { i ->
                // Antippen = neu stimmen: Haken der Saite weg
                done.remove(i)
                onPlay(i)
            }
        }
    }
    val top: @Composable (Modifier) -> Unit = { m ->
        Row(m.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                stringResource(Res.string.a4_label, settings.a4).uppercase(),
                Modifier.padding(start = 12.dp).weight(1f),
                style = Aapps.type.label.copy(color = Aapps.colors.fgMuted),
                maxLines = 1,
            )
            AappsIconButton(AappsIcons.Gear, stringResource(CoreRes.string.aapps_settings), onSettings)
        }
    }
    val action: @Composable () -> Unit = {
        if (mic == MicUi.ON) {
            AappsPillButton(instrumentLabel(settings.instrument), onInstrument, Modifier.widthIn(min = 176.dp), icon = TunrIcons.Fork)
        } else {
            MicPrompt(mic, onMicAction)
        }
    }
    AappsScaffold {
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(0.44f).fillMaxHeight().padding(start = 12.dp, end = 8.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    top(Modifier.fillMaxWidth())
                    Spacer(Modifier.weight(1f))
                    StatusLine(state.coarse)
                    Spacer(Modifier.height(16.dp))
                    strings()
                    Spacer(Modifier.height(24.dp))
                    action()
                    Spacer(Modifier.weight(1f))
                }
                dial(Modifier.weight(0.56f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                top(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp))
                // Zustand, Hero und Saiten als Gruppe, optisch etwas ueber der Mitte
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = UpperBias,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    StatusLine(state.coarse, Modifier.padding(horizontal = 16.dp))
                    dial(Modifier.weight(1f, fill = false).fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true))
                    Spacer(Modifier.height(8.dp))
                    strings()
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.padding(bottom = 16.dp)) { action() }
            }
        }
    }
}

// Leuchten des Referenztons: kritisch gedaempft, klingt in ~3 s aus wie die Saite
private val ToneDecay = spring<Float>(dampingRatio = 1f, stiffness = 4f, visibilityThreshold = 0.005f)

// so lange muss eine Saite gestimmt bleiben, bis sie abgehakt ist
private const val DONE_MS = 1500L

// Hoehe der Saitenreihe: Kreis 52 + Abstand 5 + Punkt 5
private val StringSlot = 62.dp

// freier Platz 30 % oben, 70 % unten
private object UpperBias : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var y = ((totalSize - sizes.sum()) * 0.3f).roundToInt().coerceAtLeast(0)
        sizes.forEachIndexed { i, s ->
            outPositions[i] = y
            y += s
        }
    }
}

// Grosse Zustandszeile: gestimmt mit Haken, sonst zu tief/zu hoch; nicht nur ueber Farbe. Ohne Ton leer, Hoehe bleibt.
@Composable
private fun StatusLine(coarse: Coarse, modifier: Modifier = Modifier) {
    val text = when {
        !coarse.active -> ""
        coarse.inTune -> stringResource(Res.string.status_in_tune)
        coarse.dir < 0 -> stringResource(Res.string.status_flat)
        else -> stringResource(Res.string.status_sharp)
    }
    val color = if (coarse.inTune) TunrGreen else stateColor(coarse.cents5.toFloat())
    // Schrift waechst mit, aber hoechstens 1,5-fach
    val grow = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val size = with(LocalDensity.current) { (26.dp * grow).toSp() }
    Row(
        // Ansage steckt schon im Hero (stateDescription)
        // feste Mindesthoehe, damit der Haken die Zeile nicht hoeher macht
        modifier.heightIn(min = 28.dp * grow).clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text.uppercase(),
            style = Aapps.type.headline.copy(color = color, fontSize = size, letterSpacing = 0.06.em),
            maxLines = 1,
        )
        if (coarse.active && coarse.inTune) {
            Spacer(Modifier.width(10.dp))
            AappsIcon(AappsIcons.Check, null, TunrGreen, size = 28.dp * grow)
        }
    }
}

// Saiten des Instruments: naechste hervorgehoben, gestimmt gruen gefuellt; Tippen spielt den Ton und haelt fest
@Composable
private fun StringRow(
    instrument: Instrument,
    notation: Notation,
    coarse: Coarse,
    tone: ToneMark,
    locked: Int,
    done: List<Int>,
    haptics: Haptics?,
    onLock: (Int) -> Unit,
    onPlay: (Int) -> Unit,
) {
    val c = Aapps.colors
    val held = stringResource(Res.string.string_locked)
    val auto = stringResource(Res.string.string_auto)
    val doneWord = stringResource(Res.string.string_done)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
        instrument.strings.forEachIndexed { i, midi ->
            val name = Notes.name(midi, notation)
            val current = coarse.heard && coarse.string == i
            val tuned = current && coarse.inTune
            val isLocked = locked == i
            val fill by animateColorAsState(
                when {
                    tuned -> c.accent
                    current -> c.surfaceHigh
                    else -> c.surface
                },
                Springs.gentle(), label = "stringFill",
            )
            val ink by animateColorAsState(
                when {
                    tuned -> c.onAccent
                    current || isLocked -> c.fg
                    else -> c.fgMuted
                },
                Springs.gentle(), label = "stringInk",
            )
            // Referenzton: leuchtet beim Anschlag auf und klingt mit dem Ton ab
            val lit = remember { Animatable(if (tone.string == i && tone.pose >= 0f) tone.pose else 0f) }
            LaunchedEffect(tone) {
                when {
                    tone.string != i -> lit.animateTo(0f, Springs.gentle())
                    tone.pose >= 0f -> lit.snapTo(tone.pose)
                    else -> {
                        lit.snapTo(1f)
                        lit.animateTo(0f, ToneDecay)
                    }
                }
            }
            val glowLevel = lit.value
            val edge = lerp(
                when {
                    isLocked -> c.accent
                    current -> c.fgMuted
                    else -> c.line
                },
                c.accent, glowLevel,
            )
            val desc = stringResource(Res.string.string_desc, i + 1, name.toString())
            val playLabel = stringResource(Res.string.play_tone, name.toString())
            val isDone = i in done
            // Haken springt beim Abhaken sanft auf
            val badge by animateFloatAsState(if (isDone) 1f else 0f, Springs.gentle(), label = "stringDone")
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    Box(
                        Modifier
                            .size(52.dp)
                            .glow(c.accent, 44.dp, maxOf(if (tuned) 0.4f else 0f, 0.45f * glowLevel))
                            .background(lerp(fill, c.accent, 0.14f * glowLevel), CircleShape)
                            .border(if (isLocked) 2.dp else 1.dp, edge, CircleShape)
                            .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = playLabel) {
                                haptics?.press()
                                onPlay(i)
                                onLock(if (isLocked) -1 else i)
                            }
                            .semantics {
                                contentDescription = desc
                                stateDescription = (if (isLocked) held else auto) + if (isDone) ", $doneWord" else ""
                            }
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            buildAnnotatedString {
                                append(name.letter)
                                withStyle(SpanStyle(fontSize = 0.62.em)) { append(name.octave.toString()) }
                            },
                            style = Aapps.type.number.copy(color = ink, fontSize = 20.sp, textAlign = TextAlign.Center),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 20.sp, stepSize = 0.5.sp),
                        )
                    }
                    // abgehakt: kleiner gruener Haken rechts oben am Kreis
                    if (badge > 0.01f) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(4.dp, (-4).dp)
                                .graphicsLayer { scaleX = badge; scaleY = badge; alpha = badge.coerceIn(0f, 1f) }
                                .size(18.dp)
                                .background(TunrGreen, CircleShape)
                                .border(1.5.dp, Bg, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            AappsIcon(AappsIcons.Check, null, Bg, size = 12.dp)
                        }
                    }
                }
                // Punkt unter der festgehaltenen Saite
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(5.dp).background(if (isLocked) c.accent else Color.Transparent, CircleShape))
            }
        }
    }
}

// Ohne Mikrofon: Erklaerung und genau eine Aktion
@Composable
private fun MicPrompt(mic: MicUi, onAction: () -> Unit) {
    val c = Aapps.colors
    val (text, button) = when (mic) {
        MicUi.BLOCKED -> blockedText to blockedAction
        MicUi.ERROR -> Res.string.mic_error_text to Res.string.mic_retry
        else -> Res.string.mic_ask_text to Res.string.mic_allow
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 28.dp)) {
        BasicText(
            stringResource(text),
            style = Aapps.type.body.copy(color = c.fgMuted, textAlign = TextAlign.Center),
        )
        Spacer(Modifier.height(14.dp))
        AappsPillButton(stringResource(button), onAction, Modifier.widthIn(min = 176.dp), icon = TunrIcons.Mic, active = true)
    }
}

// Hinweis bei gesperrtem Mikrofon: Android App-Infos, iOS Einstellungen-App
internal expect val blockedText: StringResource
internal expect val blockedAction: StringResource
