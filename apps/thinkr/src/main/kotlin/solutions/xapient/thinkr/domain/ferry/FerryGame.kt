package solutions.xapient.thinkr.domain.ferry

import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.MiniGame
import solutions.xapient.thinkr.domain.Play
import solutions.xapient.thinkr.domain.Round
import kotlin.math.roundToInt
import kotlin.random.Random

// Stufenkurve und Zeiten an einer Stelle
object FerryRules {
    const val MAX_LEVEL = 20
    const val ROUND_MS = 90_000L
    const val POINTS = 20
    const val OPTIMAL_BONUS = 10
    const val MARKS = 10
    const val EXTRA_LINK = 0.3
    const val REVEAL_OK_MS = 900L
    const val REVEAL_BAD_MS = 1_300L

    // Stufe 1: 2 Fahrgaeste, 6 Anleger, Platz 4, 3 Zuege Reserve; Stufe 20: 7, 21, Platz 3, keine Reserve
    fun riders(level: Int): Int = 2 + (lv(level) - 1) * 5 / 19

    fun nodes(level: Int): Int = 6 + (lv(level) - 1) * 15 / 19

    fun capacity(level: Int): Int = if (lv(level) < 11) 4 else 3

    fun spare(level: Int): Int = 3 - (lv(level) - 1) * 3 / 19

    // Tempo als Reserve: leicht +2, normal 0, schwer -1 (nie unter 0)
    fun extra(d: Difficulty): Int = ((d.pace - 1.0) * 4).roundToInt()

    // Raster hochkant, etwa anderthalb Zellen je Anleger
    fun cols(n: Int): Int = when {
        n <= 8 -> 3
        n <= 14 -> 4
        else -> 5
    }

    fun rows(n: Int): Int = (n * 3 / 2 + cols(n) - 1) / cols(n)

    // optimal +1, geloest gleich, Zuege aus -1
    fun next(level: Int, solved: Boolean, optimal: Boolean): Int = when {
        optimal -> level + 1
        solved -> level
        else -> level - 1
    }.coerceIn(1, MAX_LEVEL)

    private fun lv(level: Int) = level.coerceIn(1, MAX_LEVEL)
}

// Fahrgast: wartet an from, will zum Anleger to; mark = Zeichen (Form + Farbe) fuer Fahrgast und Ziel
data class Rider(val from: Int, val to: Int, val mark: Int)

// Hafen: Anleger auf Rasterzellen, Wege nur zwischen Nachbarzellen (keine Kreuzungen)
data class Harbor(
    val cols: Int,
    val rows: Int,
    val cells: List<Int>,
    val links: List<Pair<Int, Int>>,
    val start: Int,
    val riders: List<Rider>,
    val capacity: Int,
) {
    val size: Int get() = cells.size

    fun near(v: Int): List<Int> = links.mapNotNull { (a, b) -> if (a == v) b else if (b == v) a else null }

    // Ankunft in v: Angekommene steigen aus, dann Wartende ein, solange Platz ist (0 wartet, 1 an Bord, 2 angekommen)
    fun arrive(v: Int, status: List<Int>): List<Int> {
        val out = status.mapIndexed { i, st -> if (st == 1 && riders[i].to == v) 2 else st }.toMutableList()
        var aboard = out.count { it == 1 }
        for (i in out.indices) {
            if (out[i] == 0 && riders[i].from == v && aboard < capacity) {
                out[i] = 1
                aboard++
            }
        }
        return out
    }

    // kuerzeste Route ab Start (Breitensuche ueber Lage + Fahrgaststand), ohne den Start selbst
    fun route(): List<Int> {
        val first = arrive(start, List(riders.size) { 0 })
        val key = { v: Int, st: List<Int> -> st.fold(0) { k, x -> k * 3 + x } * size + v }
        val from = HashMap<Int, Int>()
        val queue = ArrayDeque<Pair<Int, List<Int>>>()
        val k0 = key(start, first)
        from[k0] = -1
        queue.add(start to first)
        while (queue.isNotEmpty()) {
            val (v, st) = queue.removeFirst()
            val k = key(v, st)
            if (st.all { it == 2 }) {
                val path = ArrayList<Int>()
                var c = k
                while (c != k0) {
                    path.add(c % size)
                    c = from.getValue(c)
                }
                return path.reversed()
            }
            for (w in near(v)) {
                val nst = arrive(w, st)
                val nk = key(w, nst)
                if (nk !in from) {
                    from[nk] = k
                    queue.add(w to nst)
                }
            }
        }
        return emptyList()
    }
}

object Harbors {
    // zusammenhaengender Fleck im Raster; jede neue Zelle haengt an einer Nachbarzelle, dazu einige Querwege
    fun build(rnd: Random, level: Int): Harbor {
        val n = FerryRules.nodes(level)
        val cols = FerryRules.cols(n)
        val rows = FerryRules.rows(n)
        fun around(c: Int): List<Int> = buildList {
            val x = c % cols
            val y = c / cols
            if (x > 0) add(c - 1)
            if (x < cols - 1) add(c + 1)
            if (y > 0) add(c - cols)
            if (y < rows - 1) add(c + cols)
        }
        val cells = mutableListOf(rnd.nextInt(cols * rows))
        val links = mutableListOf<Pair<Int, Int>>()
        while (cells.size < n) {
            val edge = cells.indices.flatMap { i -> around(cells[i]).filter { it !in cells }.map { i to it } }
            val (i, c) = edge[rnd.nextInt(edge.size)]
            cells.add(c)
            links.add(i to cells.lastIndex)
        }
        for (a in cells.indices) for (b in a + 1 until n) {
            if (cells[b] in around(cells[a]) && (a to b) !in links && (b to a) !in links && rnd.nextDouble() < FerryRules.EXTRA_LINK) links.add(a to b)
        }
        val k = FerryRules.riders(level)
        val order = (0 until n).shuffled(rnd)
        val start = order[0]
        val origins = order.subList(1, k + 1)
        // Ziele zufaellig, hoechstens 50 Versuche; danach um eins verschoben (nie gleich Herkunft)
        var targets = (0 until n).shuffled(rnd).take(k)
        var tries = 0
        while (targets.indices.any { targets[it] == origins[it] } && ++tries < 50) targets = (0 until n).shuffled(rnd).take(k)
        if (targets.indices.any { targets[it] == origins[it] }) targets = List(k) { origins[(it + 1) % k] }
        val marks = (0 until FerryRules.MARKS).shuffled(rnd)
        val riders = List(k) { Rider(origins[it], targets[it], marks[it]) }
        return Harbor(cols, rows, cells, links, start, riders, FerryRules.capacity(level))
    }
}

// Eine Fahrt: ein Hafenraetsel mit Zuglimit; endAt < 0 = laeuft
data class Trip(
    val no: Int,
    val level: Int,
    val harbor: Harbor,
    val optimum: Int,
    val limit: Int,
    val startAt: Long,
    val pos: Int,
    val status: List<Int>,
    val moves: Int = 0,
    val endAt: Long = -1,
) {
    val done: Boolean get() = endAt >= 0
    val solved: Boolean get() = status.all { it == 2 }
    val optimal: Boolean get() = solved && moves == optimum
    val left: Int get() = limit - moves
    val aboard: List<Rider> get() = harbor.riders.filterIndexed { i, _ -> status[i] == 1 }
}

data class FerryState(
    override val round: Round,
    override val startLevel: Int,
    val seed: Long,
    val difficulty: Difficulty,
    val stage: Int,
    val trip: Trip,
    val optimals: Int = 0,
    val hops: Int = 0,
) : Play {
    override val level: Int get() = stage
    override val cheers: Int get() = optimals
    override val steps: Int get() = hops
    val nextAt: Long get() = trip.endAt + if (trip.solved) FerryRules.REVEAL_OK_MS else FerryRules.REVEAL_BAD_MS
}

// Faehre: alle Fahrgaeste mit moeglichst wenigen Zuegen an ihr Ziel bringen; Eingabe = Nachbar-Anleger
object FerryGame : MiniGame<FerryState, Int> {
    override fun startLevel(saved: Int): Int = (saved.coerceIn(1, FerryRules.MAX_LEVEL) - 2).coerceAtLeast(1)

    override fun start(seed: Long, level: Int, difficulty: Difficulty): FerryState {
        val l = level.coerceIn(1, FerryRules.MAX_LEVEL)
        return FerryState(Round(durationMs = FerryRules.ROUND_MS), l, seed, difficulty, l, newTrip(seed, 0, l, 0, difficulty))
    }

    fun newTrip(seed: Long, no: Int, level: Int, at: Long, difficulty: Difficulty): Trip {
        val h = Harbors.build(Random(seed * 1_000_003L + no * 7_919L + 13), level)
        val optimum = h.route().size
        val limit = optimum + (FerryRules.spare(level) + FerryRules.extra(difficulty)).coerceAtLeast(0)
        return Trip(no, level, h, optimum, limit, at, h.start, h.arrive(h.start, List(h.riders.size) { 0 }))
    }

    override fun tick(s: FerryState, t: Long): FerryState {
        var x = s.copy(round = s.round.at(t))
        while (x.trip.done && x.nextAt <= t && x.nextAt < x.round.durationMs) {
            x = x.copy(trip = newTrip(x.seed, x.trip.no + 1, x.stage, x.nextAt, x.difficulty))
        }
        return x
    }

    override fun input(s: FerryState, input: Int, t: Long): FerryState {
        val x = tick(s, t)
        val p = x.trip
        if (x.round.isOver || p.done || t < p.startAt || input !in p.harbor.near(p.pos)) return x
        var trip = p.copy(pos = input, status = p.harbor.arrive(input, p.status), moves = p.moves + 1)
        var round = x.round
        var stage = x.stage
        var optimals = x.optimals
        if (trip.solved || trip.left <= 0) {
            trip = trip.copy(endAt = t)
            stage = FerryRules.next(p.level, trip.solved, trip.optimal)
            if (trip.solved) {
                round = round.hit(FerryRules.POINTS * p.harbor.riders.size)
                if (trip.optimal) {
                    round = round.bonus(FerryRules.OPTIMAL_BONUS * p.harbor.riders.size)
                    optimals++
                }
            } else {
                round = round.miss()
            }
        }
        return x.copy(round = round, trip = trip, stage = stage, optimals = optimals, hops = x.hops + 1)
    }
}
