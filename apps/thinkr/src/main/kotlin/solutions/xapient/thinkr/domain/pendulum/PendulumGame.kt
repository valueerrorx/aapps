package solutions.xapient.thinkr.domain.pendulum

import solutions.xapient.thinkr.domain.Bands
import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.MiniGame
import solutions.xapient.thinkr.domain.Play
import solutions.xapient.thinkr.domain.Round
import solutions.xapient.thinkr.domain.Staircase
import solutions.xapient.thinkr.domain.echo.Glyph
import kotlin.random.Random

// Regel je Feld: gerade Punktzahl, runde Form, mehr als zwei Punkte, spitze Form
enum class Rule {
    EVEN, ROUND, MANY, POINTED;

    fun test(c: PendulumCard): Boolean = when (this) {
        EVEN -> c.dots % 2 == 0
        ROUND -> c.glyph == Glyph.CIRCLE || c.glyph == Glyph.RING || c.glyph == Glyph.WAVE
        MANY -> c.dots > 2
        POINTED -> c.glyph == Glyph.TRIANGLE || c.glyph == Glyph.DIAMOND || c.glyph == Glyph.STAR
    }
}

data class PendulumCard(val glyph: Glyph, val dots: Int)

// Stapel: Karten plus je Karte ein Wurf fuer den Feldwechsel und ein Zielfeld
data class PendulumDeck(val cards: List<PendulumCard>, val rolls: List<Double>, val picks: List<Int>)

object PendulumRules {
    const val MAX_LEVEL = 20
    const val FOUR = 10
    const val STEP = 0.9
    const val GAP_MS = 120L
    const val POINTS = 50
    const val FAST_BONUS = 15
    const val DECK = 400

    // Spielart: zwei Felder (1–9), vier Felder (10–20)
    val bands = Bands(listOf(1, FOUR), listOf(2600.0, 3000.0), MAX_LEVEL, STEP)

    fun modeStart(level: Int): Int = bands.modeStart(level)

    fun modeEnd(start: Int): Int = bands.modeEnd(start)

    fun fields(start: Int): Int = if (start >= FOUR) 4 else 2

    // Felder oben/unten bzw. links oben, rechts oben, links unten, rechts unten
    fun rules(start: Int): List<Rule> = if (fields(start) == 4) listOf(Rule.EVEN, Rule.ROUND, Rule.MANY, Rule.POINTED) else listOf(Rule.EVEN, Rule.ROUND)

    // Wechselwahrscheinlichkeit: Stufe 1 selten, Stufe 20 meistens
    fun switchChance(level: Int): Double = 0.2 + 0.4 * (level.coerceIn(1, MAX_LEVEL) - 1) / (MAX_LEVEL - 1)

    fun deadline(start: Int, level: Int): Double = bands.deadline(start, level)

    fun levelOf(start: Int, ms: Double): Int = bands.levelOf(start, ms)

    fun stairFor(start: Int, level: Int): Staircase = bands.stairFor(start, level)

    fun deal(rnd: Random, n: Int): PendulumDeck = PendulumDeck(
        List(n) { PendulumCard(Glyph.entries[rnd.nextInt(Glyph.entries.size)], 1 + rnd.nextInt(4)) },
        List(n) { rnd.nextDouble() },
        List(n) { rnd.nextInt(3) },
    )
}

// said = null: Frist abgelaufen
data class PendulumAnswer(val index: Int, val field: Int, val said: Boolean?, val correct: Boolean, val at: Long, val points: Int)

data class PendulumState(
    override val round: Round,
    override val startLevel: Int,
    val modeStart: Int,
    val deck: PendulumDeck,
    val index: Int,
    val field: Int,
    val shownAt: Long,
    val stair: Staircase,
    val difficulty: Difficulty,
    val last: PendulumAnswer? = null,
) : Play {
    override val level: Int get() = PendulumRules.levelOf(modeStart, stair.value)
    val rules: List<Rule> get() = PendulumRules.rules(modeStart)
    val card: PendulumCard get() = deck.cards[index]
    val truth: Boolean get() = rules[this.field].test(card)
    val deadlineMs: Long get() = (stair.value * difficulty.pace).toLong()
    val dueAt: Long get() = shownAt + deadlineMs
}

// Pendel: Karte erscheint in einem Feld, dessen Regel gilt; Eingabe true = Regel erfuellt
object PendulumGame : MiniGame<PendulumState, Boolean> {
    override fun startLevel(saved: Int): Int = PendulumRules.bands.warmUp(saved)

    override fun start(seed: Long, level: Int, difficulty: Difficulty): PendulumState {
        val l = level.coerceIn(1, PendulumRules.MAX_LEVEL)
        val m = PendulumRules.modeStart(l)
        val deck = PendulumRules.deal(Random(seed), PendulumRules.DECK)
        return PendulumState(Round(), l, m, deck, 0, deck.picks[0] % PendulumRules.fields(m), 0, PendulumRules.stairFor(m, l), difficulty)
    }

    // naechste Karte; Feld wechselt je nach Stufe
    private fun next(x: PendulumState, shownAt: Long): PendulumState {
        val i = x.index + 1
        val n = x.rules.size
        val field = if (x.deck.rolls[i] < PendulumRules.switchChance(x.level)) (x.field + 1 + x.deck.picks[i] % (n - 1)) % n else x.field
        return x.copy(index = i, field = field, shownAt = shownAt)
    }

    override fun tick(s: PendulumState, t: Long): PendulumState {
        var x = s.copy(round = s.round.at(t))
        while (x.dueAt <= t && x.dueAt < x.round.durationMs && x.index < x.deck.cards.lastIndex) {
            val due = x.dueAt
            x = next(
                x.copy(round = x.round.miss(), stair = x.stair.miss(), last = PendulumAnswer(x.index, x.field, null, false, due, 0)),
                due + PendulumRules.GAP_MS,
            )
        }
        if (x.index >= x.deck.cards.lastIndex) x = x.copy(round = x.round.at(x.round.durationMs))
        return x
    }

    override fun input(s: PendulumState, input: Boolean, t: Long): PendulumState {
        val x = tick(s, t)
        if (x.round.isOver || t < x.shownAt) return x
        val correct = input == x.truth
        val fast = (t - x.shownAt) * 2 < x.deadlineMs
        val round = if (correct) x.round.hit(PendulumRules.POINTS + (if (fast) PendulumRules.FAST_BONUS else 0)) else x.round.miss()
        return next(
            x.copy(
                round = round,
                stair = if (correct) x.stair.hit() else x.stair.miss(),
                last = PendulumAnswer(x.index, x.field, input, correct, t, round.score - x.round.score),
            ),
            t + PendulumRules.GAP_MS,
        )
    }
}
