package solutions.xapient.thinkr

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import solutions.xapient.aapps.core.ui.AappsTheme
import solutions.xapient.aapps.core.ui.Busy
import solutions.xapient.aapps.core.ui.KeepScreenOn
import solutions.xapient.aapps.core.ui.rememberHaptics
import solutions.xapient.thinkr.domain.Daily
import solutions.xapient.thinkr.domain.Days
import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.GameId
import solutions.xapient.thinkr.domain.Play
import solutions.xapient.thinkr.domain.RoundResult
import solutions.xapient.thinkr.domain.Streak
import solutions.xapient.thinkr.ui.GameItem
import solutions.xapient.thinkr.ui.GamesScreen
import solutions.xapient.thinkr.ui.HomeScreen
import solutions.xapient.thinkr.ui.LevelItem
import solutions.xapient.thinkr.ui.ResultScreen
import solutions.xapient.thinkr.ui.ResultView
import solutions.xapient.thinkr.ui.ThinkrAbout
import solutions.xapient.thinkr.ui.ThinkrAccent
import solutions.xapient.thinkr.ui.ThinkrSettings
import java.time.LocalDate
import kotlin.random.Random

private enum class Screen { HOME, GAMES, PLAY, RESULT, SETTINGS, ABOUT }

private const val INTRO_PLAYS = 3

// Laufende Runde: gilt fuer den Tag, an dem sie begann; daily = aus dem Tagestraining gestartet
private data class Session(
    val id: GameId,
    val daily: Boolean,
    val seed: Long,
    val level: Int,
    val difficulty: Difficulty,
    val safeColors: Boolean,
    val day: Int,
    val back: Screen,
    val intro: Boolean,
)

@Composable
fun ThinkrApp(clock: () -> LocalDate = LocalDate::now) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var journal by remember { mutableStateOf(prefs.journal) }
    var hapticsOn by remember { mutableStateOf(prefs.haptics) }
    var soundOn by remember { mutableStateOf(prefs.sound) }
    var difficulty by remember { mutableStateOf(prefs.difficulty) }
    var safeColors by remember { mutableStateOf(prefs.safeColors) }
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    // Tageswechsel erst beim naechsten Oeffnen, nie mitten im Spiel
    var today by remember { mutableIntStateOf(Days.of(clock())) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { today = Days.of(clock()) }

    var session by remember { mutableStateOf<Session?>(null) }
    var result by remember { mutableStateOf<ResultView?>(null) }

    val daily = remember(today) { Daily.pick(today, Games.ids) }
    val done = journal.doneToday(today, daily)
    // Ein laufendes Spiel wird nicht gespeichert: nach Prozess-Tod zurueck nach Heute
    val shown = if ((screen == Screen.PLAY && session == null) || (screen == Screen.RESULT && result == null)) Screen.HOME else screen

    val tones = remember(soundOn) { if (soundOn) TonePlayer(context) else null }
    DisposableEffect(tones) { onDispose { tones?.release() } }

    fun start(id: GameId, fromDaily: Boolean, back: Screen) {
        val def = Games.of(id) ?: return
        val saved = journal.progress(id, difficulty).level
        // Anleitung in den ersten Runden eines Spiels und in der ersten Runde jeder Stufe
        val intro = Difficulty.entries.sumOf { journal.progress(id, it).plays } < INTRO_PLAYS ||
            journal.progress(id, difficulty).plays == 0
        session = Session(id, fromDaily, Random.nextLong(), def.startLevel(saved), difficulty, safeColors, today, back, intro)
        screen = Screen.PLAY
    }

    fun finish(s: Session, play: Play) {
        val def = Games.of(s.id) ?: return
        val r = play.round
        val res = RoundResult(s.day, s.id, r.score, play.level, r.accuracy, r.now, s.difficulty)
        val before = journal.progress(s.id, s.difficulty)
        val dailyIds = Daily.pick(s.day, Games.ids)
        val wasDone = s.day in journal.dailyDone
        val next = journal.record(res, dailyIds)
        journal = next
        prefs.journal = next
        val open = dailyIds.filterNot { it in next.doneToday(s.day, dailyIds) }
        result = ResultView(
            name = def.name,
            icon = def.icon,
            score = res.score,
            level = res.level,
            prevLevel = before.level,
            accuracy = res.accuracy,
            best = next.progress(s.id, s.difficulty).best,
            newBest = before.plays > 0 && res.score > before.best,
            dailyComplete = !wasDone && s.day in next.dailyDone,
            hasNext = s.daily && s.day == today && open.isNotEmpty(),
            tally = def.tally,
            hits = r.correct,
            total = r.answered,
        )
        screen = Screen.RESULT
    }

    fun back() {
        screen = session?.back ?: Screen.HOME
    }

    AappsTheme(ThinkrAccent) {
        val haptics = rememberHaptics(hapticsOn)
        // Start (Pfad) und Spiele-Menue zeigen dieselben Eintraege
        val gameItems = Games.all.map {
            val p = journal.progress(it.id, difficulty)
            GameItem(it.id, stringResource(it.name), it.icon, p.level, p.best, it.id in daily, it.id in done)
        }
        when (shown) {
            Screen.HOME -> HomeScreen(
                today = today,
                games = gameItems,
                streak = Streak.count(journal.dailyDone, today),
                week = Streak.week(journal.dailyDone, today),
                haptics = haptics,
                onPlay = { start(it, it in daily, Screen.HOME) },
                onGames = { screen = Screen.GAMES },
                onSettings = { screen = Screen.SETTINGS },
            )
            Screen.GAMES -> {
                BackHandler { screen = Screen.HOME }
                GamesScreen(
                    items = gameItems,
                    onPlay = { haptics.press(); start(it, it in daily, Screen.GAMES) },
                    onBack = { screen = Screen.HOME },
                )
            }
            Screen.PLAY -> {
                val s = session ?: return@AappsTheme
                val def = Games.of(s.id) ?: return@AappsTheme
                Busy()
                KeepScreenOn()
                // neue Runde = neuer Zustand im Host
                key(s) {
                    def.Host(
                        seed = s.seed, level = s.level, difficulty = s.difficulty,
                        haptics = haptics, tones = tones,
                        onFinish = { finish(s, it) },
                        onQuit = { back() },
                        safeColors = s.safeColors,
                        intro = s.intro,
                    )
                }
            }
            Screen.RESULT -> {
                val r = result ?: return@AappsTheme
                val s = session ?: return@AappsTheme
                BackHandler { back() }
                ResultScreen(
                    r = r,
                    haptics = haptics,
                    onNext = {
                        val open = daily.firstOrNull { it !in journal.doneToday(today, daily) }
                        if (open != null) start(open, true, s.back) else back()
                    },
                    onAgain = { start(s.id, s.daily, s.back) },
                    onDone = { back() },
                )
            }
            Screen.SETTINGS -> {
                BackHandler { screen = Screen.HOME }
                ThinkrSettings(
                    difficulty = difficulty,
                    onDifficulty = { difficulty = it; prefs.difficulty = it },
                    safeColors = safeColors,
                    onSafeColors = { safeColors = it; prefs.safeColors = it },
                    haptics = hapticsOn,
                    onHaptics = { hapticsOn = it; prefs.haptics = it },
                    sound = soundOn,
                    onSound = { soundOn = it; prefs.sound = it },
                    levels = Games.all.map { LevelItem(it.id, stringResource(it.name), journal.progress(it.id, difficulty).level) },
                    onReset = { id ->
                        val j = journal.resetLevel(id)
                        journal = j
                        prefs.journal = j
                        haptics.press()
                    },
                    onAbout = { screen = Screen.ABOUT },
                    onBack = { screen = Screen.HOME },
                )
            }
            Screen.ABOUT -> {
                BackHandler { screen = Screen.SETTINGS }
                ThinkrAbout(BuildConfig.VERSION_NAME) { screen = Screen.SETTINGS }
            }
        }
    }
}
