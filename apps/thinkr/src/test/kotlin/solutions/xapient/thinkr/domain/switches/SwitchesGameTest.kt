package solutions.xapient.thinkr.domain.switches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.Round

// Perfekter Spieler: stellt jede Weiche fuer die Perle, die als naechste dort ankommt; Perlen in wrong lenkt er absichtlich falsch
object Pilot {
    fun steer(s: SwitchesState, t: Long, wrong: Set<Int> = emptySet()): SwitchesState {
        var x = SwitchesGame.tick(s, t)
        val want = HashMap<Int, Pair<Double, Boolean>>()
        for (b in x.beads) {
            val node = x.net.nodes[x.net.edges[b.edge].to]
            if (node.kind != Kind.SWITCH) continue
            val left = x.net.edges[b.edge].track.length - x.progress(b)
            val goal = if (b.id in wrong) (b.target + 1) % x.net.gateCount else b.target
            val need = x.net.route(goal)[node.slot] ?: continue
            val cur = want[node.slot]
            if (cur == null || left < cur.first) want[node.slot] = left to need
        }
        for ((slot, w) in want) if (x.on[slot] != w.second) x = SwitchesGame.input(x, slot, t)
        return x
    }

    fun play(s: SwitchesState, until: Long, step: Long = 16, wrong: Set<Int> = emptySet()): SwitchesState {
        var x = s
        var t = x.round.now
        while (t < until) {
            t = minOf(t + step, until)
            x = steer(x, t, wrong)
        }
        return x
    }
}

class SwitchesGameTest {
    private fun idle(s: SwitchesState, until: Long, step: Long): SwitchesState {
        var x = s
        var t = x.round.now
        while (t < until) {
            t = minOf(t + step, until)
            x = SwitchesGame.tick(x, t)
        }
        return x
    }

    @Test fun startByLevel() {
        for (l in 1..SwitchesRules.MAX_LEVEL) {
            val s = SwitchesGame.start(l * 13L, l, Difficulty.NORMAL)
            assertEquals(SwitchesRules.gates(l), s.net.gateCount)
            assertEquals((0 until s.net.gateCount).toSet(), s.colors.toSet())
            assertEquals(s.net.switches.size, s.on.size)
            assertEquals(SwitchesRules.DURATION_MS, s.round.durationMs)
        }
        assertEquals(3, SwitchesRules.gates(1))
        assertEquals(4, SwitchesRules.gates(3))
        assertEquals(7, SwitchesRules.gates(8))
        assertEquals(10, SwitchesRules.gates(12))
    }

    @Test fun deterministicPerSeed() {
        val a = idle(SwitchesGame.start(7, 5, Difficulty.NORMAL), 20_000, 16)
        val b = idle(SwitchesGame.start(7, 5, Difficulty.NORMAL), 20_000, 16)
        assertEquals(a.net.nodes, b.net.nodes)
        assertEquals(a.copy(net = b.net), b)
        val c = SwitchesGame.start(8, 5, Difficulty.NORMAL)
        assertTrue(c.colors != a.colors || c.on != a.on || c.net.nodes != a.net.nodes)
    }

    // Ergebnis haengt nicht an der Bildrate
    @Test fun frameRateIndependent() {
        val s = SwitchesGame.start(3, 6, Difficulty.NORMAL)
        val fine = idle(s, 30_000, 8)
        val coarse = idle(s, 30_000, 97)
        assertEquals(fine.round, coarse.round)
        assertEquals(fine.beads, coarse.beads)
        assertEquals(fine.nextId, coarse.nextId)
    }

    @Test fun firstBeadLeavesPortalAndRollsEvenly() {
        var s = SwitchesGame.start(1, 1, Difficulty.NORMAL)
        s = SwitchesGame.tick(s, 500)
        assertTrue(s.beads.isEmpty())
        s = SwitchesGame.tick(s, 1_600)
        val b = s.beads.single()
        assertEquals(s.net.portalEdge, b.edge)
        assertEquals(SwitchesRules.FIRST_MS, b.enteredAt, 1e-9)
        assertEquals(1.0 * SwitchesRules.speed(1), s.progress(b), 1e-6)
    }

    // Fairness: von der Abfahrt bis zur ersten Weiche bleibt Zeit zum Schauen und Stellen, in jedem Netz jeder Stufe
    @Test fun timeToFirstSwitch() {
        for (level in 1..SwitchesRules.MAX_LEVEL) {
            val speed = SwitchesGame.start(0, level, Difficulty.NORMAL).speed
            val min = if (level == 1) 2_500.0 else 1_800.0
            NetBook.plans.getValue(SwitchesRules.gates(level)).forEachIndexed { i, rows ->
                for (v in 0 until NetBook.VARIANTS) {
                    val net = Net.parse(rows, v)
                    val ms = net.edges[net.portalEdge].track.length / speed
                    assertTrue("Stufe $level Netz $i/v$v: $ms ms", ms >= min)
                }
            }
        }
    }

    // Nur eine Perle: alle Weichen auf das Tor gate stellen und ankommen lassen
    private fun lone(seed: Long, gate: (Bead) -> Int): Pair<SwitchesState, Bead> {
        var s = SwitchesGame.tick(SwitchesGame.start(seed, 2, Difficulty.NORMAL), 700).let { it.copy(nextAt = 1e12) }
        val first = s.beads.single()
        for ((slot, on) in s.net.route(gate(first))) if (s.on[slot] != on) s = SwitchesGame.input(s, slot, 700)
        return SwitchesGame.tick(s, s.exitAtGate(first).toLong() + 1) to first
    }

    @Test fun rightGateScores() {
        val (s, first) = lone(21) { it.target }
        val a = s.arrivals.single()
        assertEquals(first.id, a.id)
        assertTrue(a.correct)
        assertEquals(first.target, a.gate)
        assertEquals(1, s.round.correct)
        assertEquals(SwitchesRules.POINTS, s.round.score)
        assertTrue(s.beads.isEmpty())
    }

    @Test fun wrongGateIsMissAndLoosensPace() {
        val start = SwitchesGame.start(21, 2, Difficulty.NORMAL)
        val (s, first) = lone(21) { b -> (0 until 4).first { it != b.target } }
        val a = s.arrivals.single()
        assertFalse(a.correct)
        assertNotEquals(first.target, a.gate)
        assertEquals(1, s.round.wrong)
        assertEquals(0, s.round.score)
        assertEquals(start.stair.value * 1.15, s.stair.value, 1e-6)
    }

    // Ein perfekter Spieler bringt jede Perle heim, der Takt wird dabei dichter
    @Test fun perfectPlayIsPossibleAndSpeedsUp() {
        for (level in listOf(1, 4, 8, 12)) {
            val start = SwitchesGame.start(level * 101L, level, Difficulty.NORMAL)
            val end = Pilot.play(start, SwitchesRules.DURATION_MS)
            assertTrue(end.round.isOver)
            assertEquals("Stufe $level", 0, end.round.wrong)
            assertTrue("Stufe $level: ${end.round.correct}", end.round.correct >= 15)
            assertTrue(end.stair.value < start.stair.value)
            assertEquals(minOf(level + 1, SwitchesRules.MAX_LEVEL), end.level)
        }
    }

    @Test fun inputFlipsOnlyValidSwitch() {
        var s = SwitchesGame.tick(SwitchesGame.start(4, 3, Difficulty.NORMAL), 1_000)
        val before = s.on
        s = SwitchesGame.input(s, 0, 1_200)
        assertNotEquals(before[0], s.on[0])
        assertEquals(1_200.0, s.flippedAt[0], 1e-9)
        assertEquals(before.drop(1), s.on.drop(1))
        assertEquals(s.on, SwitchesGame.input(s, 99, 1_300).on)
        assertEquals(s.on, SwitchesGame.input(s, -1, 1_300).on)
    }

    @Test fun overIgnoresInputAndStopsSpawning() {
        var s = idle(SwitchesGame.start(9, 5, Difficulty.NORMAL), SwitchesRules.DURATION_MS + 5_000, 50)
        assertTrue(s.round.isOver)
        assertEquals(SwitchesRules.DURATION_MS, s.round.now)
        assertEquals(s.on, SwitchesGame.input(s, 0, SwitchesRules.DURATION_MS + 6_000).on)
        val last = s.lastSpawnAt
        assertTrue(last < SwitchesRules.DURATION_MS - SwitchesRules.SPAWN_STOP_MS)
        // Zeit laeuft nie rueckwaerts
        s = SwitchesGame.tick(s, 10)
        assertEquals(SwitchesRules.DURATION_MS, s.round.now)
    }

    @Test fun targetsVaryWithoutLongRuns() {
        val all = HashMap<Int, Int>()
        var x = SwitchesGame.start(5, 8, Difficulty.NORMAL)
        var prev = -1
        var run = 0
        var t = 0L
        while (t < 80_000) {
            t += 40
            x = SwitchesGame.tick(x, t)
            for (b in x.beads) if (b.id !in all) {
                all[b.id] = b.target
                run = if (b.target == prev) run + 1 else 1
                prev = b.target
                assertTrue(run <= SwitchesRules.MAX_RUN)
            }
        }
        assertTrue(x.nextId > 15)
        assertTrue(all.values.toSet().size >= x.net.gateCount / 2)
    }

    @Test fun easyIsSlower() {
        val a = SwitchesGame.start(2, 4, Difficulty.NORMAL)
        val b = SwitchesGame.start(2, 4, Difficulty.EASY)
        assertEquals(a.speed / Difficulty.EASY.pace, b.speed, 1e-12)
        assertEquals(a.intervalMs * Difficulty.EASY.pace, b.intervalMs, 1e-9)
    }

    @Test fun levelAfterRound() {
        fun r(c: Int, w: Int) = Round(correct = c, wrong = w)
        assertEquals(5, SwitchesRules.nextLevel(4, r(27, 3)))
        assertEquals(4, SwitchesRules.nextLevel(4, r(26, 4)))
        assertEquals(4, SwitchesRules.nextLevel(4, r(7, 3)))
        assertEquals(3, SwitchesRules.nextLevel(4, r(6, 4)))
        assertEquals(4, SwitchesRules.nextLevel(4, r(3, 2)))
        assertEquals(1, SwitchesRules.nextLevel(1, r(0, 10)))
        assertEquals(SwitchesRules.MAX_LEVEL, SwitchesRules.nextLevel(SwitchesRules.MAX_LEVEL, r(30, 0)))
        assertEquals(7, SwitchesGame.startLevel(7))
        assertEquals(1, SwitchesGame.startLevel(0))
        assertEquals(SwitchesRules.MAX_LEVEL, SwitchesGame.startLevel(99))
    }

    // Zeitpunkt, an dem die Perle bei unveraenderten Weichen ihr Tor erreicht
    private fun SwitchesState.exitAtGate(b: Bead): Double {
        var at = exitAt(b)
        var e = b.edge
        while (true) {
            val n = net.edges[e].to
            if (net.nodes[n].kind == Kind.GATE) return at
            e = net.next(n, on[net.nodes[n].slot])
            at += net.edges[e].track.length / speed
        }
    }
}
