package solutions.xapient.thinkr.ui.pendulum

import solutions.xapient.thinkr.res.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import solutions.xapient.aapps.core.ui.Aapps
import solutions.xapient.aapps.core.ui.Springs
import solutions.xapient.aapps.core.ui.drawGlow
import solutions.xapient.thinkr.domain.pendulum.PendulumState
import solutions.xapient.thinkr.domain.pendulum.Rule
import solutions.xapient.thinkr.ui.Amber
import solutions.xapient.thinkr.ui.AnswerButton
import solutions.xapient.thinkr.ui.drawGlass
import solutions.xapient.thinkr.ui.drawGlyph
import solutions.xapient.thinkr.ui.echo.glyphName

// Pendel-Brett: Felder mit Regelzeichen, Karte im aktiven Feld, Nein/Ja darunter bzw. seitlich
@Composable
fun PendulumBoard(s: PendulumState, live: Boolean, count: Int, onAnswer: (Boolean) -> Unit) {
    val landscape = LocalWindowInfo.current.containerSize.let { it.width > it.height }
    val canAnswer = live && count == 0

    // neue Karte springt ins Feld
    val key = if (count > 0) -1 else s.index
    val enter = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (key < 0) return@LaunchedEffect
        enter.snapTo(0f)
        enter.animateTo(1f, Springs.bouncy())
    }

    val flash = remember { Animatable(0f) }
    LaunchedEffect(s.last) {
        val a = s.last ?: return@LaunchedEffect
        if (a.said == null) return@LaunchedEffect
        flash.snapTo(1f)
        flash.animateTo(0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow))
    }
    val last = s.last
    val flashYes = if (last?.said == true) flash.value else 0f
    val flashNo = if (last?.said == false) flash.value else 0f
    val flashColor = if (last?.correct == true) Aapps.colors.accent else Amber

    val stage: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m, contentAlignment = Alignment.Center) {
            val side = min(min(maxWidth * 0.86f, (maxHeight - 110.dp) / 1.2f), 340.dp)
            Stage(s, side, key, count, live, enter)
        }
    }

    if (landscape) {
        Row(
            Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnswerButton(false, canAnswer, flashNo, flashColor, { onAnswer(false) }, Modifier.width(148.dp).fillMaxHeight(0.62f))
            stage(Modifier.weight(1f).fillMaxHeight())
            AnswerButton(true, canAnswer, flashYes, flashColor, { onAnswer(true) }, Modifier.width(148.dp).fillMaxHeight(0.62f))
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            stage(Modifier.weight(1f).fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnswerButton(false, canAnswer, flashNo, flashColor, { onAnswer(false) }, Modifier.weight(1f).heightIn(min = 88.dp))
                AnswerButton(true, canAnswer, flashYes, flashColor, { onAnswer(true) }, Modifier.weight(1f).heightIn(min = 88.dp))
            }
        }
    }
}

// Feld i als Rechteck: zwei Felder uebereinander oder vier im Quadrat
private fun zone(i: Int, n: Int, size: Size): Rect =
    if (n == 2) Rect(Offset(0f, i * size.height / 2), Size(size.width, size.height / 2))
    else Rect(Offset((i % 2) * size.width / 2, (i / 2) * size.height / 2), Size(size.width / 2, size.height / 2))

@Composable
private fun Stage(s: PendulumState, side: Dp, key: Int, count: Int, live: Boolean, enter: Animatable<Float, *>) {
    val c = Aapps.colors
    val rules = s.rules
    val desc = if (key >= 0) stringResource(Res.string.pendulum_board, glyphName(s.card.glyph), s.card.dots, s.field + 1, rules.size) else ""
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = side * 1.3f).heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
            // im Spiel steht die gerade gueltige Regel als Frage oben
            val text = if (count > 0) stringResource(Res.string.pendulum_prompt) else if (key >= 0) stringResource(ruleText(rules[s.field])) else ""
            BasicText(
                text,
                style = Aapps.type.title.copy(color = if (count > 0) c.fg else c.accent, textAlign = TextAlign.Center),
                maxLines = 2,
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.width(side).height(side * 1.2f).semantics { contentDescription = desc }) {
                val gap = 6.dp.toPx()
                rules.forEachIndexed { i, rule ->
                    val z = zone(i, rules.size, size).deflate(gap / 2)
                    val active = key >= 0 && i == s.field
                    drawGlass(z.topLeft, z.size, 18.dp.toPx(), if (active) c.accent.copy(alpha = 0.7f) else c.line, fill = c.surface)
                    val mark = minOf(z.width, z.height) * 0.16f
                    drawRule(rule, Offset(z.left + gap + mark, z.top + gap + mark), mark, if (active) c.accent else c.fgFaint)
                }
                if (key >= 0) {
                    val z = zone(s.field, rules.size, size)
                    val t = enter.value
                    val card = minOf(z.width, z.height) * 0.62f * (0.86f + 0.14f * t)
                    val o = Offset(z.center.x - card / 2, z.center.y - card / 2 + (1f - t) * card * 0.2f)
                    val a = t.coerceIn(0f, 1f)
                    drawGlow(c.accent, z.center, card * 0.9f, 0.14f * a)
                    drawGlass(o, Size(card, card), card * 0.16f, c.accent.copy(alpha = 0.42f * a))
                    drawGlyph(s.card.glyph, Offset(o.x + card / 2, o.y + card * 0.42f), card * 0.46f, alpha = a)
                    val r = card * 0.045f
                    val step = r * 3.2f
                    val x0 = o.x + card / 2 - (s.card.dots - 1) * step / 2
                    repeat(s.card.dots) { drawCircle(c.fg.copy(alpha = a), r, Offset(x0 + it * step, o.y + card * 0.82f)) }
                }
            }
            if (key < 0 && count > 0) BasicText(
                count.toString(),
                style = Aapps.type.display.copy(color = c.accent, fontSize = Aapps.type.display.fontSize * 0.8f),
            )
        }
        Spacer(Modifier.height(18.dp))
        DeadlineLine(s, live && key >= 0, side)
    }
}

private fun ruleText(rule: Rule): StringResource = when (rule) {
    Rule.EVEN -> Res.string.pendulum_rule_even
    Rule.ROUND -> Res.string.pendulum_rule_round
    Rule.MANY -> Res.string.pendulum_rule_many
    Rule.POINTED -> Res.string.pendulum_rule_pointed
}

// Regelzeichen: 2x2 Punkte = gerade Anzahl, Punktreihe mit Plus = mehr als zwei, Kreis = rund, Dreieck = spitz
private fun DrawScope.drawRule(rule: Rule, c: Offset, r: Float, color: Color) {
    val w = 1.6.dp.toPx()
    when (rule) {
        Rule.EVEN -> for (dx in listOf(-1, 1)) for (dy in listOf(-1, 1)) drawCircle(color, r * 0.22f, Offset(c.x + dx * r * 0.42f, c.y + dy * r * 0.42f))
        Rule.MANY -> {
            for (k in -1..1) drawCircle(color, r * 0.2f, Offset(c.x + k * r * 0.55f - r * 0.2f, c.y))
            val px = c.x + r * 0.95f
            drawLine(color, Offset(px - r * 0.22f, c.y), Offset(px + r * 0.22f, c.y), w, StrokeCap.Round)
            drawLine(color, Offset(px, c.y - r * 0.22f), Offset(px, c.y + r * 0.22f), w, StrokeCap.Round)
        }
        Rule.ROUND -> drawCircle(color, r * 0.62f, c, style = Stroke(w))
        Rule.POINTED -> {
            val p = Path().apply {
                moveTo(c.x, c.y - r * 0.68f)
                lineTo(c.x + r * 0.62f, c.y + r * 0.48f)
                lineTo(c.x - r * 0.62f, c.y + r * 0.48f)
                close()
            }
            drawPath(p, color, style = Stroke(w))
        }
    }
}

// Frist als schrumpfende Linie, knapp wird sie Bernstein
@Composable
private fun DeadlineLine(s: PendulumState, visible: Boolean, side: Dp) {
    val c = Aapps.colors
    val show = visible && !s.round.isOver
    val f = if (show) ((s.dueAt - s.round.now).toFloat() / s.deadlineMs).coerceIn(0f, 1f) else 0f
    val alpha by animateFloatAsState(if (show) 1f else 0f, Springs.gentle(), label = "deadline")
    Canvas(Modifier.width(side * 0.8f).height(6.dp).graphicsLayer { this.alpha = alpha }) {
        val y = size.height / 2
        val w = size.width * f
        val x0 = (size.width - w) / 2
        drawLine(c.line, Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
        if (w > 0f) drawLine(if (f < 0.3f) Amber else c.accent, Offset(x0, y), Offset(x0 + w, y), 3.dp.toPx(), StrokeCap.Round)
    }
}
