package solutions.xapient.thinkr.domain.pendulum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.Timeout
import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.Round
import solutions.xapient.thinkr.domain.echo.Glyph

class PendulumGameTest {
    // haengt ein Generator, scheitert der Test statt den Build zu blockieren
    @get:org.junit.Rule val timeout: Timeout = Timeout.seconds(30)

    private val g = PendulumGame

    // richtig (bzw. falsch) nach `after` ms auf jede Karte
    private fun playAll(s0: PendulumState, right: Boolean, after: Long = 100): PendulumState {
        var s = s0
        var guard = 0
        while (!s.round.isOver) {
            check(++guard < 2_000) { "Runde endet nicht" }
            s = g.input(s, if (right) s.truth else !s.truth, s.shownAt + after)
            if (!s.round.isOver && s.shownAt + after >= s.round.durationMs) s = g.tick(s, s.round.durationMs)
        }
        return s
    }

    @Test fun startsOnLevelDeadline() {
        val s = g.start(1, 5, Difficulty.NORMAL)
        assertEquals(5, s.level)
        assertEquals(5, s.startLevel)
        assertEquals(2, s.rules.size)
        assertEquals(PendulumRules.deadline(1, 5).toLong(), s.deadlineMs)
        assertTrue(s.field in 0..1)
        val t = g.start(1, 12, Difficulty.NORMAL)
        assertEquals(4, t.rules.size)
        assertEquals(12, t.level)
    }

    @Test fun fourFieldsFromLevelTen() {
        for (l in 1..20) assertEquals(if (l >= PendulumRules.FOUR) 4 else 2, PendulumRules.fields(PendulumRules.modeStart(l)))
    }

    @Test fun warmupStaysInsideMode() {
        assertEquals(1, g.startLevel(1))
        assertEquals(3, g.startLevel(5))
        assertEquals(7, g.startLevel(9))
        assertEquals(10, g.startLevel(11))
        assertEquals(18, g.startLevel(20))
        assertEquals(18, g.startLevel(99))
    }

    @Test fun rulesJudgeCards() {
        assertTrue(Rule.EVEN.test(PendulumCard(Glyph.STAR, 2)))
        assertFalse(Rule.EVEN.test(PendulumCard(Glyph.STAR, 3)))
        assertTrue(Rule.ROUND.test(PendulumCard(Glyph.CIRCLE, 1)))
        assertFalse(Rule.ROUND.test(PendulumCard(Glyph.TRIANGLE, 1)))
        assertTrue(Rule.MANY.test(PendulumCard(Glyph.CIRCLE, 3)))
        assertFalse(Rule.MANY.test(PendulumCard(Glyph.CIRCLE, 2)))
        assertTrue(Rule.POINTED.test(PendulumCard(Glyph.DIAMOND, 1)))
        assertFalse(Rule.POINTED.test(PendulumCard(Glyph.RING, 1)))
    }

    @Test fun truthFollowsActiveField() {
        val s = g.start(3, 12, Difficulty.NORMAL)
        for (f in 0 until 4) assertEquals(s.rules[f].test(s.card), s.copy(field = f).truth)
    }

    @Test fun switchesGetMoreFrequent() {
        for (l in 1 until 20) assertTrue(PendulumRules.switchChance(l + 1) > PendulumRules.switchChance(l))
        assertEquals(0.2, PendulumRules.switchChance(1), 1e-9)
        assertEquals(0.6, PendulumRules.switchChance(20), 1e-9)
    }

    @Test fun fieldSwitchesAndVisitsAllFields() {
        var s = g.start(4, 15, Difficulty.NORMAL)
        val seen = mutableSetOf(s.field)
        var switches = 0
        repeat(60) {
            val before = s.field
            s = g.input(s, s.truth, s.shownAt + 100)
            if (s.field != before) switches++
            seen += s.field
        }
        assertEquals(setOf(0, 1, 2, 3), seen)
        assertTrue("switches $switches", switches in 15..45)
    }

    @Test fun fastCorrectAnswerScoresWithBonus() {
        val s = g.start(7, 1, Difficulty.NORMAL)
        val t = g.input(s, s.truth, 100)
        assertEquals(PendulumRules.POINTS + PendulumRules.FAST_BONUS, t.round.score)
        assertEquals(1, t.index)
        assertEquals(100 + PendulumRules.GAP_MS, t.shownAt)
        assertEquals(true, t.last!!.correct)
    }

    @Test fun slowCorrectAnswerScoresWithoutBonus() {
        val s = g.start(7, 1, Difficulty.NORMAL)
        assertEquals(PendulumRules.POINTS, g.input(s, s.truth, s.deadlineMs / 2 + 1).round.score)
    }

    @Test fun wrongAnswerCountsAndSlowsDown() {
        val s = g.start(7, 1, Difficulty.NORMAL)
        val t = g.input(s, !s.truth, 100)
        assertEquals(1, t.round.wrong)
        assertEquals(0, t.round.score)
        assertEquals(s.stair.value * 1.12, t.stair.value, 1e-6)
    }

    @Test fun inputDuringGapIsIgnored() {
        val s = g.start(7, 1, Difficulty.NORMAL)
        val t = g.input(s, s.truth, 100)
        val u = g.input(t, true, t.shownAt - 1)
        assertEquals(t.index, u.index)
        assertEquals(t.round.answered, u.round.answered)
    }

    @Test fun deadlineExpiryIsAMiss() {
        val s = g.start(7, 1, Difficulty.NORMAL)
        assertEquals(0, g.tick(s, s.dueAt - 1).index)
        val t = g.tick(s, s.dueAt)
        assertEquals(1, t.round.wrong)
        assertEquals(1, t.index)
        assertNull(t.last!!.said)
        assertEquals(s.dueAt + PendulumRules.GAP_MS, t.shownAt)
    }

    @Test fun longFrameCatchesUpSeveralExpiries() {
        val s = g.start(7, 5, Difficulty.NORMAL)
        val v = s.stair.value
        val span = v.toLong() + (v * 1.12).toLong() + (v * 1.12 * 1.12).toLong() + 2 * PendulumRules.GAP_MS
        val t = g.tick(s, span + 10)
        assertEquals(3, t.round.wrong)
        assertEquals(3, t.index)
    }

    @Test fun difficultyScalesTimeNotLevel() {
        val n = g.start(7, 4, Difficulty.NORMAL)
        val e = g.start(7, 4, Difficulty.EASY)
        val h = g.start(7, 4, Difficulty.HARD)
        assertEquals((n.stair.value * 1.5).toLong(), e.deadlineMs)
        assertEquals((n.stair.value * Difficulty.HARD.pace).toLong(), h.deadlineMs)
        assertEquals(4, e.level)
        assertEquals(4, h.level)
    }

    @Test fun threeCorrectInARowShortenDeadline() {
        var s = g.start(7, 1, Difficulty.NORMAL)
        val before = s.stair.value
        repeat(3) { s = g.input(s, s.truth, s.shownAt + 100) }
        assertEquals(before * 0.92, s.stair.value, 1e-6)
    }

    @Test fun roundEndsAfterSixtySecondsAndIgnoresLateInput() {
        val over = g.tick(g.start(7, 1, Difficulty.NORMAL), 61_000)
        assertTrue(over.round.isOver)
        assertEquals(Round.DURATION_MS, over.round.now)
        assertEquals(over.round, g.input(over, true, 61_500).round)
    }

    @Test fun idleRoundSameWithFramesOrOneJump() {
        val s = g.start(3, 1, Difficulty.NORMAL)
        val jump = g.tick(s, 200_000)
        var frames = s
        var t = 0L
        while (t < 70_000) { t += 16; frames = g.tick(frames, t) }
        assertEquals(jump, frames)
        assertTrue(jump.round.isOver)
        assertTrue(jump.last!!.at < Round.DURATION_MS)
        assertTrue("wrong ${jump.round.wrong}", jump.round.wrong in 10..30)
        assertEquals(0, jump.round.correct)
    }

    @Test fun perfectPlayClimbsOneModeAtMost() {
        val s = playAll(g.start(5, 1, Difficulty.NORMAL), right = true)
        assertEquals(PendulumRules.FOUR, s.level)
        assertEquals(100, s.round.accuracy)
        assertEquals(1, s.startLevel)
    }

    @Test fun hopelessPlayDropsOneModeAtMost() {
        val s = playAll(g.start(5, 12, Difficulty.NORMAL), right = false)
        assertEquals(PendulumRules.FOUR - 1, s.level)
        assertEquals(0, s.round.score)
    }

    @Test fun deadlinesShrinkWithinMode() {
        for (start in listOf(1, PendulumRules.FOUR)) {
            for (l in start until PendulumRules.modeEnd(start)) assertTrue(PendulumRules.deadline(start, l + 1) < PendulumRules.deadline(start, l))
        }
        assertTrue(PendulumRules.deadline(10, 10) > PendulumRules.deadline(1, 9))
        assertTrue(PendulumRules.deadline(10, 20) < PendulumRules.deadline(1, 1) / 2)
    }

    @Test fun sameSeedSamePlay() {
        assertEquals(playAll(g.start(9, 3, Difficulty.NORMAL), true, 333), playAll(g.start(9, 3, Difficulty.NORMAL), true, 333))
    }
}
