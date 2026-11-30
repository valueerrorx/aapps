package solutions.xapient.thinkr.domain.mosaic

import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.MiniGame
import solutions.xapient.thinkr.domain.Play
import solutions.xapient.thinkr.domain.Round
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

// Stufenkurve und Zeiten an einer Stelle
object MosaicRules {
    const val MAX_LEVEL = 20
    const val ROUND_MS = 60_000L
    const val POINTS = 15
    const val TINTS = 10
    const val REVEAL_MS = 700L

    // Stufe 1: 3 Teile zu je 3 Feldern, nicht drehen; Stufe 20: 7 Teile zu je 5, drehen, 2 Taeuschteile
    fun pieces(level: Int): Int = 3 + (lv(level) - 1) * 4 / 19

    fun cells(level: Int): Int = 3 + (lv(level) - 1) * 2 / 19

    fun turns(level: Int): Boolean = lv(level) >= 6

    fun decoys(level: Int): Int = when {
        lv(level) >= 17 -> 2
        lv(level) >= 12 -> 1
        else -> 0
    }

    // Kantenlaenge des Rasters, Silhouette fuellt etwa zwei Drittel
    fun side(level: Int): Int = ceil(sqrt(pieces(level) * cells(level) * 1.5)).toInt()

    // Tempo verschiebt die Bauart: leicht 2 Stufen leichter, schwer 1 schwerer
    fun shift(d: Difficulty): Int = ((d.pace - 1.0) * 4).roundToInt()

    fun shape(level: Int, d: Difficulty): Int = (level - shift(d)).coerceIn(1, MAX_LEVEL)

    // ohne Fehlgriff +1, bis zwei gleich, sonst -1
    fun next(level: Int, misses: Int): Int = when {
        misses == 0 -> level + 1
        misses <= 2 -> level
        else -> level - 1
    }.coerceIn(1, MAX_LEVEL)

    private fun lv(level: Int) = level.coerceIn(1, MAX_LEVEL)
}

data class P(val x: Int, val y: Int)

// auf Ursprung schieben, feste Reihenfolge fuer Vergleiche
fun List<P>.norm(): List<P> {
    val mx = minOf { it.x }
    val my = minOf { it.y }
    return map { P(it.x - mx, it.y - my) }.sortedWith(compareBy({ it.y }, { it.x }))
}

// Vierteldrehung im Uhrzeigersinn (y zeigt nach unten)
fun List<P>.turn(): List<P> = map { P(-it.y, it.x) }.norm()

private fun P.around() = listOf(P(x - 1, y), P(x + 1, y), P(x, y - 1), P(x, y + 1))

// Teil: Felder in aktueller Lage, at = Ankerfeld auf dem Raster (null = in der Ablage); home null = Taeuschteil
data class Piece(val cells: List<P>, val tint: Int, val home: P?, val goal: List<P>, val at: P? = null) {
    val decoy: Boolean get() = home == null
    val w: Int get() = cells.maxOf { it.x } + 1
    val h: Int get() = cells.maxOf { it.y } + 1
    fun placed(): List<P> = at?.let { a -> cells.map { P(it.x + a.x, it.y + a.y) } } ?: emptyList()
}

data class Mosaic(val side: Int, val shape: Set<P>, val pieces: List<Piece>, val turns: Boolean) {
    val covered: Set<P> get() = pieces.flatMap { it.placed() }.toSet()
    val done: Boolean get() = covered.size == shape.size

    // Teil i an Anker at legen; null, wenn es nicht ganz in die freie Silhouette passt
    fun place(i: Int, at: P): Mosaic? {
        val others = pieces.filterIndexed { j, _ -> j != i }.flatMap { it.placed() }.toSet()
        val cells = pieces[i].cells.map { P(it.x + at.x, it.y + at.y) }
        if (cells.any { it !in shape || it in others }) return null
        return copy(pieces = pieces.mapIndexed { j, p -> if (j == i) p.copy(at = at) else p })
    }

    fun lift(i: Int): Mosaic = copy(pieces = pieces.mapIndexed { j, p -> if (j == i) p.copy(at = null) else p })

    fun turn(i: Int): Mosaic = copy(pieces = pieces.mapIndexed { j, p -> if (j == i) p.copy(cells = p.cells.turn()) else p })
}

object Mosaics {
    // Silhouette wachsen lassen und in zusammenhaengende Teile schneiden; so ist sie immer loesbar
    fun build(rnd: Random, level: Int): Mosaic {
        val k = MosaicRules.pieces(level)
        val m = MosaicRules.cells(level)
        val side = MosaicRules.side(level)
        // hoechstens 60 Versuche ohne Einzelfeld und Riesen, danach genuegt zusammenhaengend
        var shape = blob(rnd, side, k * m)
        var parts = cut(rnd, shape, k)
        var tries = 1
        while (parts.any { it.size < 2 || it.size > m + 2 } && tries++ < 60) {
            shape = blob(rnd, side, k * m)
            parts = cut(rnd, shape, k)
        }
        val tints = (0 until MosaicRules.TINTS).shuffled(rnd)
        val turns = MosaicRules.turns(level)
        val real = parts.mapIndexed { i, cells ->
            val goal = cells.norm()
            val home = P(cells.minOf { it.x }, cells.minOf { it.y })
            var shown = goal
            if (turns) repeat(rnd.nextInt(4)) { shown = shown.turn() }
            Piece(shown, tints[i], home, goal)
        }
        val fakes = List(MosaicRules.decoys(level)) { j ->
            val cells = blob(rnd, m, m).toList().norm()
            var shown = cells
            if (turns) repeat(rnd.nextInt(4)) { shown = shown.turn() }
            Piece(shown, tints[k + j], null, cells)
        }
        return Mosaic(side, shape, (real + fakes).shuffled(rnd), turns)
    }

    // kompakter Fleck aus n Feldern im Quadrat side x side; Felder mit vielen Nachbarn bevorzugt
    fun blob(rnd: Random, side: Int, n: Int): Set<P> {
        val inside = { p: P -> p.x in 0 until side && p.y in 0 until side }
        val out = linkedSetOf(P(side / 2, side / 2))
        while (out.size < n) {
            val edge = out.flatMap { it.around() }.filter { inside(it) && it !in out }.distinct()
            val weights = edge.map { e -> e.around().count { it in out }.let { it * it } }
            var pick = rnd.nextInt(weights.sum())
            val i = weights.indices.first { pick -= weights[it]; pick < 0 }
            out.add(edge[i])
        }
        return out
    }

    // k Keime, dann waechst immer das kleinste Teil, das noch freie Nachbarn hat
    fun cut(rnd: Random, shape: Set<P>, k: Int): List<List<P>> {
        val owner = HashMap<P, Int>()
        val parts = List(k) { mutableListOf<P>() }
        shape.shuffled(rnd).take(k).forEachIndexed { i, p ->
            owner[p] = i
            parts[i].add(p)
        }
        while (owner.size < shape.size) {
            val grow = parts.indices
                .map { i -> i to parts[i].flatMap { it.around() }.filter { it in shape && it !in owner }.distinct() }
                .filter { it.second.isNotEmpty() }
                .minBy { parts[it.first].size + rnd.nextDouble() * 0.5 }
            val c = grow.second[rnd.nextInt(grow.second.size)]
            owner[c] = grow.first
            parts[grow.first].add(c)
        }
        return parts
    }
}

// Ein Blatt: eine Silhouette; endAt < 0 = laeuft
data class Sheet(
    val no: Int,
    val level: Int,
    val mosaic: Mosaic,
    val startAt: Long,
    val misses: Int = 0,
    val endAt: Long = -1,
) {
    val done: Boolean get() = endAt >= 0
}

sealed interface MosaicInput {
    // Teil mit Anker auf dem Raster ablegen
    data class Drop(val piece: Int, val at: P) : MosaicInput

    // in der Ablage drehen
    data class Turn(val piece: Int) : MosaicInput

    // zurueck in die Ablage
    data class Lift(val piece: Int) : MosaicInput
}

data class MosaicState(
    override val round: Round,
    override val startLevel: Int,
    val seed: Long,
    val difficulty: Difficulty,
    val stage: Int,
    val sheet: Sheet,
    val perfects: Int = 0,
    val drops: Int = 0,
) : Play {
    override val level: Int get() = stage
    override val cheers: Int get() = perfects
    override val steps: Int get() = drops
    val nextAt: Long get() = sheet.endAt + MosaicRules.REVEAL_MS
}

// Mosaik: Silhouette mit den passenden Teilen fuellen; Punkte je fertigem Mosaik
object MosaicGame : MiniGame<MosaicState, MosaicInput> {
    override fun startLevel(saved: Int): Int = (saved.coerceIn(1, MosaicRules.MAX_LEVEL) - 2).coerceAtLeast(1)

    override fun start(seed: Long, level: Int, difficulty: Difficulty): MosaicState {
        val l = level.coerceIn(1, MosaicRules.MAX_LEVEL)
        return MosaicState(Round(durationMs = MosaicRules.ROUND_MS), l, seed, difficulty, l, newSheet(seed, 0, l, 0, difficulty))
    }

    fun newSheet(seed: Long, no: Int, level: Int, at: Long, difficulty: Difficulty): Sheet =
        Sheet(no, level, Mosaics.build(Random(seed * 1_000_003L + no * 7_919L + 29), MosaicRules.shape(level, difficulty)), at)

    override fun tick(s: MosaicState, t: Long): MosaicState {
        var x = s.copy(round = s.round.at(t))
        while (x.sheet.done && x.nextAt <= t && x.nextAt < x.round.durationMs) {
            x = x.copy(sheet = newSheet(x.seed, x.sheet.no + 1, x.stage, x.nextAt, x.difficulty))
        }
        return x
    }

    override fun input(s: MosaicState, input: MosaicInput, t: Long): MosaicState {
        val x = tick(s, t)
        val sh = x.sheet
        val m = sh.mosaic
        if (x.round.isOver || sh.done || t < sh.startAt) return x
        return when (input) {
            is MosaicInput.Turn ->
                if (m.turns && input.piece in m.pieces.indices && m.pieces[input.piece].at == null) x.copy(sheet = sh.copy(mosaic = m.turn(input.piece))) else x
            is MosaicInput.Lift ->
                if (input.piece in m.pieces.indices) x.copy(sheet = sh.copy(mosaic = m.lift(input.piece))) else x
            is MosaicInput.Drop -> {
                if (input.piece !in m.pieces.indices) return x
                val placed = m.place(input.piece, input.at)
                // passt nicht: Teil springt zurueck, zaehlt als Fehlgriff
                if (placed == null) return x.copy(round = x.round.miss(), sheet = sh.copy(mosaic = m.lift(input.piece), misses = sh.misses + 1), drops = x.drops + 1)
                if (!placed.done) return x.copy(sheet = sh.copy(mosaic = placed), drops = x.drops + 1)
                val real = placed.pieces.count { !it.decoy }
                x.copy(
                    round = x.round.hit(MosaicRules.POINTS * real),
                    sheet = sh.copy(mosaic = placed, endAt = t),
                    stage = MosaicRules.next(sh.level, sh.misses),
                    perfects = x.perfects + if (sh.misses == 0) 1 else 0,
                    drops = x.drops + 1,
                )
            }
        }
    }
}
