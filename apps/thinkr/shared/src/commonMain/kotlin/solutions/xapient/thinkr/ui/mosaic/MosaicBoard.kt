package solutions.xapient.thinkr.ui.mosaic

import solutions.xapient.thinkr.res.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import solutions.xapient.thinkr.domain.mosaic.Mosaic
import solutions.xapient.thinkr.domain.mosaic.MosaicInput
import solutions.xapient.thinkr.domain.mosaic.MosaicState
import solutions.xapient.thinkr.domain.mosaic.P
import solutions.xapient.thinkr.domain.mosaic.Piece
import solutions.xapient.thinkr.ui.CountOverlay
import solutions.xapient.thinkr.ui.drawGlass
import solutions.xapient.thinkr.ui.switches.SwitchPalette
import solutions.xapient.thinkr.ui.switches.drawMark
import kotlin.math.ceil
import kotlin.math.roundToInt

// Aufteilung in Pixeln: Raster oben, Ablage mit einem Fach je Teil darunter
private class Layout(size: Size, m: Mosaic) {
    val n = m.pieces.size
    val cols = if (n <= 4) n else ceil(n / 2.0).toInt()
    val rows = ceil(n / cols.toDouble()).toInt()
    private val extent = m.pieces.maxOf { maxOf(it.w, it.h) }
    val slot = minOf(size.width / cols, size.height * 0.36f / rows)
    val tray = slot / (extent + 1)
    private val gap = slot * 0.15f
    val cell = minOf(size.width / m.side, (size.height - rows * slot - gap) / m.side)
    val grid = Offset((size.width - cell * m.side) / 2, 0f)
    private val trayTop = cell * m.side + gap
    private val trayLeft = (size.width - cols * slot) / 2

    fun slotRect(i: Int): Rect {
        val o = Offset(trayLeft + (i % cols) * slot, trayTop + (i / cols) * slot)
        return Rect(o, Size(slot, slot))
    }

    // Teil zentriert im Fach, in Ablagegroesse
    fun trayOrigin(i: Int, p: Piece): Offset = slotRect(i).center - Offset(p.w * tray / 2, p.h * tray / 2)

    fun cellAt(o: Offset): P = P(((o.x - grid.x) / cell).toInt(), ((o.y - grid.y) / cell).toInt())

    fun onGrid(o: Offset, side: Int): Boolean = o.x >= grid.x && o.y >= grid.y && o.x < grid.x + cell * side && o.y < grid.y + cell * side
}

// gezogenes Teil: Finger und Abstand zur linken oberen Ecke in Rastergroesse
private data class Grab(val piece: Int, val finger: Offset, val off: Offset)

// Mosaik-Brett: Silhouette mit Raster, darunter die Teile; ziehen zum Ablegen, tippen zum Drehen
@Composable
fun MosaicBoard(s: MosaicState, live: Boolean, count: Int, onInput: (MosaicInput) -> Unit) {
    val c = Aapps.colors
    val send by rememberUpdatedState(onInput)
    val m = s.sheet.mosaic
    val now by rememberUpdatedState(m)
    var grab by remember(s.sheet.no) { mutableStateOf<Grab?>(null) }
    val left = m.pieces.count { it.at == null && !it.decoy }
    val desc = stringResource(Res.string.mosaic_board, m.shape.size, m.covered.size, m.pieces.count { it.at == null })
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
            if (count == 0) BasicText("${m.covered.size} / ${m.shape.size}", style = Aapps.type.number.copy(color = if (s.sheet.done) c.accent else c.fg))
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = 20.dp), contentAlignment = Alignment.Center) {
            val w = min(maxWidth, 560.dp)
            val h = min(maxHeight, w * 1.7f)
            Box(Modifier.size(w, h)) {
                Canvas(
                    Modifier
                        .size(w, h)
                        .semantics { contentDescription = desc }
                        .pointerInput(live, s.sheet.no) {
                            if (!live) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val mo = now
                                val lay = Layout(Size(size.width.toFloat(), size.height.toFloat()), mo)
                                val i = hit(lay, mo, down.position) ?: return@awaitEachGesture
                                val p = mo.pieces[i]
                                // liegendes Teil haelt seinen Griff, aus der Ablage kommt es mittig ueber den Finger
                                val off = p.at?.let { down.position - (lay.grid + Offset(it.x * lay.cell, it.y * lay.cell)) }
                                    ?: Offset(p.w * lay.cell / 2, p.h * lay.cell / 2 + lay.cell * 0.6f)
                                var moved = false
                                var pos = down.position
                                while (true) {
                                    val e = awaitPointerEvent()
                                    val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                    pos = ch.position
                                    if (!ch.pressed) break
                                    if (!moved && (pos - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (moved) {
                                        grab = Grab(i, pos, off)
                                        ch.consume()
                                    }
                                }
                                grab = null
                                if (!moved) {
                                    send(if (p.at == null) MosaicInput.Turn(i) else MosaicInput.Lift(i))
                                    return@awaitEachGesture
                                }
                                val tl = pos - off
                                val mid = tl + Offset(p.w * lay.cell / 2, p.h * lay.cell / 2)
                                when {
                                    lay.onGrid(mid, mo.side) -> send(
                                        MosaicInput.Drop(i, P(((tl.x - lay.grid.x) / lay.cell).roundToInt(), ((tl.y - lay.grid.y) / lay.cell).roundToInt())),
                                    )
                                    p.at != null -> send(MosaicInput.Lift(i))
                                }
                            }
                        },
                ) {
                    drawMosaic(s, grab, left, c)
                }
                if (count > 0) CountOverlay(stringResource(Res.string.mosaic_prompt), count)
            }
        }
    }
}

// Teil unter dem Finger: zuerst liegende auf dem Raster, dann Faecher der Ablage
private fun hit(lay: Layout, m: Mosaic, o: Offset): Int? {
    if (lay.onGrid(o, m.side)) {
        val cell = lay.cellAt(o)
        m.pieces.indexOfFirst { cell in it.placed() }.takeIf { it >= 0 }?.let { return it }
    }
    return m.pieces.indices.firstOrNull { m.pieces[it].at == null && lay.slotRect(it).contains(o) }
}

private fun DrawScope.drawCells(p: Piece, origin: Offset, unit: Float, color: Color, alpha: Float) {
    val inset = unit * 0.06f
    val cr = CornerRadius(unit * 0.16f)
    for (q in p.cells) {
        drawRoundRect(
            color.copy(alpha = alpha),
            origin + Offset(q.x * unit + inset, q.y * unit + inset),
            Size(unit - 2 * inset, unit - 2 * inset),
            cr,
        )
    }
    // Zeichen im ersten Feld: Farbe nie allein
    val f = p.cells.first()
    drawMark(SwitchPalette[p.tint].mark, origin + Offset((f.x + 0.5f) * unit, (f.y + 0.5f) * unit), unit * 0.2f, Color.Black.copy(alpha = 0.45f * alpha))
}

private fun DrawScope.drawMosaic(s: MosaicState, grab: Grab?, left: Int, c: AappsColors) {
    val m = s.sheet.mosaic
    val lay = Layout(size, m)
    val cell = lay.cell
    fun at(q: P) = lay.grid + Offset(q.x * cell, q.y * cell)

    // Silhouette
    if (s.sheet.done) drawGlow(c.accent, lay.grid + Offset(cell * m.side / 2, cell * m.side / 2), cell * m.side * 0.6f, 0.2f)
    val inset = cell * 0.04f
    for (q in m.shape) {
        drawRoundRect(c.surface, at(q) + Offset(inset, inset), Size(cell - 2 * inset, cell - 2 * inset), CornerRadius(cell * 0.14f))
        drawRoundRect(c.line, at(q) + Offset(inset, inset), Size(cell - 2 * inset, cell - 2 * inset), CornerRadius(cell * 0.14f), style = Stroke(1.dp.toPx()))
    }

    // Vorschau: wohin das gezogene Teil einrasten wuerde
    if (grab != null) {
        val p = m.pieces[grab.piece]
        val tl = grab.finger - grab.off
        val a = P(((tl.x - lay.grid.x) / cell).roundToInt(), ((tl.y - lay.grid.y) / cell).roundToInt())
        val fits = m.place(grab.piece, a) != null
        if (fits) drawCells(p, at(a), cell, SwitchPalette[p.tint].color, 0.25f)
    }

    // liegende Teile
    m.pieces.forEachIndexed { i, p ->
        val a = p.at ?: return@forEachIndexed
        if (grab?.piece == i) return@forEachIndexed
        drawCells(p, at(a), cell, SwitchPalette[p.tint].color, if (s.sheet.done) 1f else 0.9f)
    }

    // Ablage; leere Faecher bleiben als Umriss
    m.pieces.forEachIndexed { i, p ->
        val r = lay.slotRect(i)
        val pad = lay.slot * 0.06f
        drawGlass(r.topLeft + Offset(pad, pad), Size(r.width - 2 * pad, r.height - 2 * pad), lay.slot * 0.14f, if (m.turns && p.at == null) c.accent.copy(alpha = 0.35f) else c.line, fill = c.surface)
        if (p.at == null && grab?.piece != i) drawCells(p, lay.trayOrigin(i, p), lay.tray, SwitchPalette[p.tint].color, if (left == 0) 0.4f else 0.9f)
    }

    // gezogenes Teil in Rastergroesse ueber allem
    if (grab != null) {
        val p = m.pieces[grab.piece]
        drawCells(p, grab.finger - grab.off, cell, SwitchPalette[p.tint].color, 0.95f)
    }
}
