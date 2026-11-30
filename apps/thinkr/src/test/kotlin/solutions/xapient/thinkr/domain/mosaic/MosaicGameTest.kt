package solutions.xapient.thinkr.domain.mosaic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import solutions.xapient.thinkr.domain.Difficulty
import kotlin.random.Random

class MosaicGameTest {
    // haengt ein Generator, scheitert der Test statt den Build zu blockieren
    @get:Rule val timeout: Timeout = Timeout.seconds(30)

    private val g = MosaicGame

    // legt alle echten Teile richtig gedreht an ihren Platz, je Eingabe 50 ms
    private fun solve(s0: MosaicState): MosaicState {
        var s = s0
        var t = s.sheet.startAt
        s.sheet.mosaic.pieces.forEachIndexed { i, p ->
            if (p.decoy) return@forEachIndexed
            var turns = 0
            while (s.sheet.mosaic.pieces[i].cells != p.goal) {
                t += 50
                s = g.input(s, MosaicInput.Turn(i), t)
                assertTrue("Teil dreht sich nicht in Zielform", ++turns <= 3)
            }
            t += 50
            s = g.input(s, MosaicInput.Drop(i, p.home!!), t)
        }
        return s
    }

    private fun connected(cells: List<P>): Boolean {
        val set = cells.toSet()
        val seen = mutableSetOf(cells.first())
        val todo = ArrayDeque(listOf(cells.first()))
        while (todo.isNotEmpty()) {
            val c = todo.removeFirst()
            for (n in listOf(P(c.x - 1, c.y), P(c.x + 1, c.y), P(c.x, c.y - 1), P(c.x, c.y + 1))) {
                if (n in set && seen.add(n)) todo.add(n)
            }
        }
        return seen.size == set.size
    }

    @Test fun levelCurve() {
        assertEquals(3, MosaicRules.pieces(1))
        assertEquals(7, MosaicRules.pieces(20))
        assertFalse(MosaicRules.turns(1))
        assertTrue(MosaicRules.turns(20))
        assertEquals(0, MosaicRules.decoys(1))
        assertTrue(MosaicRules.decoys(20) > 0)
        assertTrue(MosaicRules.side(20) > MosaicRules.side(1))
        for (l in 1 until 20) {
            assertTrue(MosaicRules.pieces(l + 1) >= MosaicRules.pieces(l))
            assertTrue(MosaicRules.cells(l + 1) >= MosaicRules.cells(l))
            assertTrue(MosaicRules.decoys(l + 1) >= MosaicRules.decoys(l))
            assertTrue(MosaicRules.side(l + 1) >= MosaicRules.side(l))
        }
    }

    @Test fun difficultyShiftsShape() {
        assertEquals(1, MosaicRules.shape(3, Difficulty.EASY))
        assertEquals(10, MosaicRules.shape(10, Difficulty.NORMAL))
        assertEquals(11, MosaicRules.shape(10, Difficulty.HARD))
        assertEquals(20, MosaicRules.shape(20, Difficulty.HARD))
    }

    @Test fun nextLevel() {
        assertEquals(6, MosaicRules.next(5, 0))
        assertEquals(5, MosaicRules.next(5, 2))
        assertEquals(4, MosaicRules.next(5, 3))
        assertEquals(1, MosaicRules.next(1, 9))
        assertEquals(20, MosaicRules.next(20, 0))
    }

    @Test fun fourTurnsAreIdentity() {
        val l = listOf(P(0, 0), P(0, 1), P(0, 2), P(1, 2)).norm()
        assertEquals(l, l.turn().turn().turn().turn())
        assertTrue(l != l.turn())
    }

    @Test fun piecesTileTheSilhouette() {
        for (l in 1..20) repeat(30) { k ->
            val m = Mosaics.build(Random(l * 100L + k), l)
            val real = m.pieces.filter { !it.decoy }
            assertEquals(MosaicRules.pieces(l), real.size)
            assertEquals(MosaicRules.decoys(l), m.pieces.count { it.decoy })
            val cells = real.flatMap { p -> val h = p.home!!; p.goal.map { P(it.x + h.x, it.y + h.y) } }
            assertEquals("Teile ueberlappen", cells.size, cells.toSet().size)
            assertEquals(m.shape, cells.toSet())
            assertTrue(m.shape.all { it.x in 0 until m.side && it.y in 0 until m.side })
            for (p in m.pieces) assertTrue("Teil zerfaellt", connected(p.cells))
            if (!m.turns) for (p in real) assertEquals(p.goal, p.cells)
        }
    }

    @Test fun everySheetSolvable() {
        for (d in Difficulty.entries) for (l in listOf(1, 6, 12, 20)) repeat(10) { seed ->
            val s = solve(g.start(seed.toLong(), l, d))
            assertTrue(s.sheet.done)
            assertEquals(1, s.round.correct)
            assertEquals(MosaicRules.POINTS * MosaicRules.pieces(s.sheet.level.let { MosaicRules.shape(it, d) }), s.round.score)
        }
    }

    @Test fun wrongDropIsMissAndReturnsPiece() {
        var s = g.start(7, 1, Difficulty.NORMAL)
        val m = s.sheet.mosaic
        s = g.input(s, MosaicInput.Drop(0, P(m.side + 3, m.side + 3)), 100)
        assertEquals(1, s.round.wrong)
        assertEquals(1, s.sheet.misses)
        assertNull(s.sheet.mosaic.pieces[0].at)
    }

    @Test fun noOverlap() {
        var s = g.start(3, 1, Difficulty.NORMAL)
        val p = s.sheet.mosaic.pieces
        val i = p.indexOfFirst { !it.decoy }
        val j = p.indices.first { it != i }
        s = g.input(s, MosaicInput.Drop(i, p[i].home!!), 50)
        assertEquals(0, s.round.wrong)
        // erstes Feld von Teil j auf ein belegtes Feld legen
        val hit = s.sheet.mosaic.pieces[i].placed().first()
        val at = P(hit.x - p[j].cells[0].x, hit.y - p[j].cells[0].y)
        s = g.input(s, MosaicInput.Drop(j, at), 80)
        assertEquals(1, s.round.wrong)
        assertNull(s.sheet.mosaic.pieces[j].at)
        val lifted = g.input(s, MosaicInput.Lift(i), 100)
        assertNull(lifted.sheet.mosaic.pieces[i].at)
    }

    @Test fun liftKeepsOthers() {
        var s = g.start(3, 1, Difficulty.NORMAL)
        val p = s.sheet.mosaic.pieces
        s = g.input(s, MosaicInput.Drop(0, p[0].home!!), 50)
        val lifted = g.input(s, MosaicInput.Lift(0), 100)
        assertNull(lifted.sheet.mosaic.pieces[0].at)
    }

    @Test fun noTurnOnLowLevels() {
        val s = g.start(1, 1, Difficulty.NORMAL)
        val t = g.input(s, MosaicInput.Turn(0), 50)
        assertEquals(s.sheet.mosaic, t.sheet.mosaic)
    }

    @Test fun cleanSheetRaisesLevelAndNextFollows() {
        var s = solve(g.start(5, 4, Difficulty.NORMAL))
        assertEquals(5, s.stage)
        assertEquals(1, s.perfects)
        s = g.tick(s, s.nextAt)
        assertEquals(1, s.sheet.no)
        assertEquals(5, s.sheet.level)
        assertFalse(s.sheet.done)
    }

    @Test fun startLevelFromSaved() {
        assertEquals(1, g.startLevel(1))
        assertEquals(8, g.startLevel(10))
        assertEquals(18, g.startLevel(99))
    }

    @Test fun deterministic() {
        assertEquals(g.start(42, 9, Difficulty.HARD), g.start(42, 9, Difficulty.HARD))
    }

    @Test fun noInputAfterRound() {
        val s = g.start(1, 1, Difficulty.NORMAL)
        val p = s.sheet.mosaic.pieces[0]
        val t = g.input(s, MosaicInput.Drop(0, p.home!!), MosaicRules.ROUND_MS + 1)
        assertNull(t.sheet.mosaic.pieces[0].at)
    }
}
