package solutions.xapient.thinkr.domain.ferry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import solutions.xapient.thinkr.domain.Difficulty
import kotlin.random.Random

class FerryGameTest {
    // haengt ein Generator, scheitert der Test statt den Build zu blockieren
    @get:Rule val timeout: Timeout = Timeout.seconds(30)

    private val g = FerryGame

    // spielt die kuerzeste Route der aktuellen Fahrt, je Zug 50 ms
    private fun playOptimal(s0: FerryState): FerryState {
        var s = s0
        var t = s.trip.startAt
        for (v in s.trip.harbor.route()) {
            t += 50
            s = g.input(s, v, t)
        }
        return s
    }

    // gibt es eine Route mit hoechstens depth Zuegen?
    private fun solvable(h: Harbor, v: Int, st: List<Int>, depth: Int): Boolean {
        if (st.all { it == 2 }) return true
        if (depth == 0) return false
        return h.near(v).any { solvable(h, it, h.arrive(it, st), depth - 1) }
    }

    @Test fun levelCurve() {
        assertEquals(2, FerryRules.riders(1))
        assertEquals(7, FerryRules.riders(20))
        assertEquals(6, FerryRules.nodes(1))
        assertTrue(FerryRules.nodes(20) >= 20)
        assertEquals(4, FerryRules.capacity(1))
        assertEquals(3, FerryRules.capacity(20))
        assertEquals(3, FerryRules.spare(1))
        assertEquals(0, FerryRules.spare(20))
        for (l in 1 until 20) {
            assertTrue(FerryRules.riders(l + 1) >= FerryRules.riders(l))
            assertTrue(FerryRules.nodes(l + 1) >= FerryRules.nodes(l))
            assertTrue(FerryRules.spare(l + 1) <= FerryRules.spare(l))
            assertTrue(FerryRules.capacity(l + 1) <= FerryRules.capacity(l))
        }
    }

    @Test fun harborsAreWellFormedAndSolvable() {
        for (l in 1..20) for (seed in 0L until 6) {
            val h = Harbors.build(Random(seed * 31 + l), l)
            assertEquals(FerryRules.nodes(l), h.size)
            assertEquals(FerryRules.riders(l), h.riders.size)
            assertEquals(h.cells.size, h.cells.toSet().size)
            // Wege nur zwischen Nachbarzellen
            for ((a, b) in h.links) {
                val d = kotlin.math.abs(h.cells[a] % h.cols - h.cells[b] % h.cols) + kotlin.math.abs(h.cells[a] / h.cols - h.cells[b] / h.cols)
                assertEquals(1, d)
            }
            // zusammenhaengend
            val seen = mutableSetOf(h.start)
            val todo = ArrayDeque(listOf(h.start))
            while (todo.isNotEmpty()) h.near(todo.removeFirst()).forEach { if (seen.add(it)) todo.add(it) }
            assertEquals(h.size, seen.size)
            // je Anleger hoechstens ein Fahrgast und ein Ziel, nie am Start
            assertEquals(h.riders.size, h.riders.map { it.from }.toSet().size)
            assertEquals(h.riders.size, h.riders.map { it.to }.toSet().size)
            assertEquals(h.riders.size, h.riders.map { it.mark }.toSet().size)
            assertFalse(h.riders.any { it.from == it.to || it.from == h.start })
            // Route loest das Raetsel
            val route = h.route()
            assertTrue(route.isNotEmpty())
            var v = h.start
            var st = h.arrive(v, List(h.riders.size) { 0 })
            for (w in route) {
                assertTrue(w in h.near(v))
                v = w
                st = h.arrive(w, st)
            }
            assertTrue(st.all { it == 2 })
        }
    }

    @Test fun routeIsShortest() {
        for (l in 1..6) for (seed in 0L until 4) {
            val h = Harbors.build(Random(seed * 17 + l), l)
            val n = h.route().size
            assertFalse(solvable(h, h.start, h.arrive(h.start, List(h.riders.size) { 0 }), n - 1))
        }
    }

    @Test fun capacityLimitsBoarding() {
        val h = Harbor(3, 1, listOf(0, 1, 2), listOf(0 to 1, 1 to 2), 0, List(4) { Rider(1, 2, it) }.mapIndexed { i, r -> r.copy(to = if (i == 0) 2 else 0) }, 3)
        val st = h.arrive(1, List(4) { 0 })
        assertEquals(3, st.count { it == 1 })
        assertEquals(1, st.count { it == 0 })
    }

    @Test fun startUsesLevelCurve() {
        val s = g.start(3, 1, Difficulty.NORMAL)
        assertEquals(FerryRules.ROUND_MS, s.round.durationMs)
        assertEquals(1, s.level)
        assertEquals(s.trip.optimum + FerryRules.spare(1), s.trip.limit)
        assertEquals(s.trip.harbor.start, s.trip.pos)
        val e = g.start(3, 1, Difficulty.EASY)
        val h = g.start(3, 20, Difficulty.HARD)
        assertEquals(e.trip.optimum + 5, e.trip.limit)
        assertEquals(h.trip.optimum, h.trip.limit)
    }

    @Test fun optimalRouteClimbsAndScoresBonus() {
        val s = g.start(5, 4, Difficulty.NORMAL)
        val k = s.trip.harbor.riders.size
        val t = playOptimal(s)
        assertTrue(t.trip.optimal)
        assertEquals(5, t.stage)
        assertEquals(1, t.optimals)
        assertEquals(1, t.round.correct)
        assertEquals((FerryRules.POINTS + FerryRules.OPTIMAL_BONUS) * k, t.round.score)
        assertEquals(s.trip.optimum, t.hops)
    }

    @Test fun nonAdjacentInputIsIgnored() {
        val s = g.start(5, 4, Difficulty.NORMAL)
        val far = (0 until s.trip.harbor.size).first { it != s.trip.pos && it !in s.trip.harbor.near(s.trip.pos) }
        assertEquals(s, g.input(s, far, 10).copy(round = s.round))
    }

    @Test fun runningOutOfMovesDropsLevel() {
        var s = g.start(7, 6, Difficulty.NORMAL)
        // hin und her am Start, bis die Zuege aus sind
        val a = s.trip.harbor.start
        val b = s.trip.harbor.near(a).first()
        var t = 0L
        while (!s.trip.done) {
            check(t < 60_000) { "Fahrt endet nicht" }
            t += 50
            s = g.input(s, if (s.trip.pos == a) b else a, t)
        }
        if (!s.trip.solved) {
            assertEquals(5, s.stage)
            assertEquals(1, s.round.wrong)
            assertEquals(0, s.round.score)
            assertEquals(s.trip.limit, s.trip.moves)
        }
    }

    @Test fun nextTripFollowsAfterReveal() {
        val s = playOptimal(g.start(5, 4, Difficulty.NORMAL))
        val end = s.trip.endAt
        assertEquals(0, g.tick(s, end + FerryRules.REVEAL_OK_MS - 1).trip.no)
        val t = g.tick(s, end + FerryRules.REVEAL_OK_MS)
        assertEquals(1, t.trip.no)
        assertEquals(5, t.trip.level)
        assertFalse(t.trip.done)
        // waehrend der Aufloesung zaehlt kein Zug
        assertEquals(s.hops, g.input(s, s.trip.harbor.near(s.trip.pos).first(), end + 10).hops)
    }

    @Test fun perfectRoundClimbs() {
        var s = g.start(9, 1, Difficulty.NORMAL)
        var guard = 0
        while (!s.round.isOver) {
            check(++guard < 500) { "Runde endet nicht" }
            s = playOptimal(s)
            s = g.tick(s, s.nextAt)
        }
        assertTrue("level ${s.level}", s.level > 5)
        assertEquals(100, s.round.accuracy)
    }

    @Test fun roundEndsAfterNinetySeconds() {
        val over = g.tick(g.start(1, 1, Difficulty.NORMAL), 100_000)
        assertTrue(over.round.isOver)
        assertEquals(over, g.input(over, over.trip.harbor.near(over.trip.pos).first(), 100_500))
    }

    @Test fun sameSeedSameTrip() {
        assertEquals(g.start(11, 9, Difficulty.NORMAL), g.start(11, 9, Difficulty.NORMAL))
    }
}
