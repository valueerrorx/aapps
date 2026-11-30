package solutions.xapient.thinkr.ui.ferry

import solutions.xapient.thinkr.res.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import solutions.xapient.aapps.core.ui.Aapps
import solutions.xapient.aapps.core.ui.AappsColors
import solutions.xapient.aapps.core.ui.drawGlow
import solutions.xapient.thinkr.domain.ferry.FerryState
import solutions.xapient.thinkr.domain.ferry.Harbor
import solutions.xapient.thinkr.ui.Amber
import solutions.xapient.thinkr.ui.CountOverlay
import solutions.xapient.thinkr.ui.Motion
import solutions.xapient.thinkr.ui.drawGlass
import solutions.xapient.thinkr.ui.switches.SwitchPalette
import solutions.xapient.thinkr.ui.switches.drawMark

// Rasterlage eines Anlegers in Zelleneinheiten (Mitte)
private fun Harbor.spot(v: Int) = Offset(cells[v] % cols + 0.5f, cells[v] / cols + 0.5f)

// Faehren-Brett: Wasserwege, Anleger mit Zielzeichen, wartende Fahrgaeste, die Faehre mit ihrer Ladung
@Composable
fun FerryBoard(s: FerryState, live: Boolean, count: Int, onPier: (Int) -> Unit) {
    val c = Aapps.colors
    val tap by rememberUpdatedState(onPier)
    val p = s.trip
    val h = p.harbor
    val desc = stringResource(Res.string.ferry_board, h.size, p.status.count { it == 0 }, p.aboard.size, p.left)
    // Faehre gleitet zum neuen Anleger, neue Fahrt setzt sie sofort an den Start
    val boat = remember(p.no) { Animatable(h.spot(p.pos), Offset.VectorConverter) }
    LaunchedEffect(p.no, p.pos) {
        val to = h.spot(p.pos)
        if (Motion.reduced) boat.snapTo(to) else boat.animateTo(to, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        StatusLine(s, count > 0, Modifier.fillMaxWidth().heightIn(min = 56.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = 20.dp), contentAlignment = Alignment.Center) {
            val cell = min(min(maxWidth / h.cols, maxHeight / h.rows), 120.dp)
            Box(Modifier.size(cell * h.cols, cell * h.rows)) {
                Canvas(
                    Modifier
                        .size(cell * h.cols, cell * h.rows)
                        .semantics { contentDescription = desc }
                        .pointerInput(live, p.no) {
                            if (!live) return@pointerInput
                            // naechster Anleger unter dem Finger, hoechstens gut eine halbe Zelle entfernt
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val px = size.width.toFloat() / h.cols
                                val at = Offset(down.position.x / px, down.position.y / px)
                                val v = (0 until h.size).minBy { (h.spot(it) - at).getDistanceSquared() }
                                if ((h.spot(v) - at).getDistance() < 0.6f) tap(v)
                            }
                        },
                ) {
                    drawHarbor(s, boat.value, live && count == 0, c)
                }
                if (count > 0) CountOverlay(stringResource(Res.string.ferry_prompt), count)
            }
        }
    }
}

// Ueber dem Hafen: Zuege bis zum Limit, rechts die Plaetze an Bord
@Composable
private fun StatusLine(s: FerryState, counting: Boolean, modifier: Modifier) {
    val c = Aapps.colors
    val p = s.trip
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!counting) {
            BasicText(
                "${p.moves} / ${p.limit}",
                style = Aapps.type.number.copy(color = if (p.left <= 1 && !p.solved) Amber else c.fg),
            )
            Row(Modifier.align(Alignment.CenterEnd)) {
                repeat(p.harbor.capacity) { i ->
                    if (i > 0) Spacer(Modifier.width(6.dp))
                    val r = p.aboard.getOrNull(i)
                    Canvas(Modifier.size(16.dp)) {
                        val rad = size.minDimension / 2
                        if (r == null) drawCircle(c.line, rad * 0.8f, center, style = Stroke(1.5.dp.toPx()))
                        else drawMark(SwitchPalette[r.mark].mark, center, rad, SwitchPalette[r.mark].color)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawHarbor(s: FerryState, boat: Offset, active: Boolean, c: AappsColors) {
    val p = s.trip
    val h = p.harbor
    val cell = size.width / h.cols
    fun at(v: Int) = h.spot(v) * cell
    val pier = cell * 0.3f
    val near = if (active && !p.done) h.near(p.pos).toSet() else emptySet()

    // Wasserwege
    for ((a, b) in h.links) {
        drawLine(c.accent.copy(alpha = 0.10f), at(a), at(b), cell * 0.22f, StrokeCap.Round)
        drawLine(c.line, at(a), at(b), 1.5.dp.toPx(), StrokeCap.Round)
    }

    // Anleger; erreichbare leuchten leicht
    for (v in 0 until h.size) {
        val o = at(v)
        val stroke = when {
            p.done && !p.solved -> Amber.copy(alpha = 0.6f)
            v in near -> c.accent.copy(alpha = 0.75f)
            else -> c.line
        }
        drawGlass(Offset(o.x - pier, o.y - pier), Size(pier * 2, pier * 2), pier, stroke, fill = c.surface)
    }

    // Ziele: blasses Zeichen in der Mitte, angekommen voll mit Schein
    h.riders.forEachIndexed { i, r ->
        val t = SwitchPalette[r.mark]
        val o = at(r.to)
        if (p.status[i] == 2) {
            drawGlow(t.color, o, pier * 1.4f, 0.22f)
            drawMark(t.mark, o, pier * 0.52f, t.color)
        } else {
            drawMark(t.mark, o, pier * 0.52f, t.color.copy(alpha = 0.22f))
        }
    }

    // Wartende: volles Zeichen oben rechts am Anleger
    h.riders.forEachIndexed { i, r ->
        if (p.status[i] != 0) return@forEachIndexed
        val t = SwitchPalette[r.mark]
        val o = at(r.from) + Offset(pier * 0.78f, -pier * 0.78f)
        drawCircle(c.surface, pier * 0.44f, o)
        drawMark(t.mark, o, pier * 0.34f, t.color)
    }

    // Faehre: Rumpf unter der Anlegermitte, Ladung darauf
    val b = boat * cell + Offset(0f, pier * 0.95f)
    val w = cell * 0.64f
    val hgt = cell * 0.24f
    drawGlow(c.accent, b, w * 0.8f, 0.18f)
    drawGlass(Offset(b.x - w / 2, b.y - hgt / 2), Size(w, hgt), hgt / 2, c.accent.copy(alpha = 0.8f), fill = c.surface)
    val load = p.aboard
    val step = w / (h.capacity + 0.5f)
    val x0 = b.x - step * (h.capacity - 1) / 2
    for (k in 0 until h.capacity) {
        val o = Offset(x0 + k * step, b.y)
        val r = load.getOrNull(k)
        if (r == null) drawCircle(c.fgFaint.copy(alpha = 0.5f), hgt * 0.1f, o)
        else drawMark(SwitchPalette[r.mark].mark, o, hgt * 0.34f, SwitchPalette[r.mark].color)
    }
}
