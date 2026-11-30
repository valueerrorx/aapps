package solutions.xapient.thinkr

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import solutions.xapient.aapps.core.store.StoreAccess
import solutions.xapient.aapps.core.store.StoreState
import solutions.xapient.aapps.core.ui.AappsTheme
import solutions.xapient.aapps.core.ui.StoreScreen
import solutions.xapient.aapps.core.ui.decimalSeparator
import solutions.xapient.thinkr.domain.Daily
import solutions.xapient.thinkr.domain.Difficulty
import solutions.xapient.thinkr.domain.echo.EchoGame
import solutions.xapient.thinkr.domain.echo.EchoState
import solutions.xapient.thinkr.domain.ferry.FerryGame
import solutions.xapient.thinkr.domain.ferry.FerryState
import solutions.xapient.thinkr.domain.mosaic.MosaicGame
import solutions.xapient.thinkr.domain.mosaic.MosaicInput
import solutions.xapient.thinkr.domain.mosaic.MosaicState
import solutions.xapient.thinkr.domain.pendulum.PendulumGame
import solutions.xapient.thinkr.domain.pendulum.PendulumState
import solutions.xapient.thinkr.domain.slalom.SlalomGame
import solutions.xapient.thinkr.domain.slalom.SlalomRules
import solutions.xapient.thinkr.domain.slalom.SlalomState
import solutions.xapient.thinkr.domain.stars.StarsGame
import solutions.xapient.thinkr.domain.stars.StarsState
import solutions.xapient.thinkr.domain.switches.Pilot
import solutions.xapient.thinkr.domain.switches.SwitchesGame
import solutions.xapient.thinkr.ui.GameItem
import solutions.xapient.thinkr.ui.GamesScreen
import solutions.xapient.thinkr.ui.HomeScreen
import solutions.xapient.thinkr.ui.LevelItem
import solutions.xapient.thinkr.ui.Phase
import solutions.xapient.thinkr.ui.ResultScreen
import solutions.xapient.thinkr.ui.ResultView
import solutions.xapient.thinkr.ui.ThinkrAbout
import solutions.xapient.thinkr.ui.ThinkrAccent
import solutions.xapient.thinkr.ui.ThinkrSettings

// Feste Zustaende fuer App-Store-Screenshots, wie die Roborazzi-Tests auf Android
internal enum class Scene {
    HOME, SWITCHES, STARS, SLALOM, ECHO, MOSAIC, FERRY, PENDULUM, RESULT, GAMES, SETTINGS, ABOUT, OFFER, THANKS;

    companion object {
        fun of(name: String?): Scene? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

// Mittwoch; Serie ueber Montag und Dienstag
private const val TODAY = 20261125
private val WEEK = listOf(true, true, false, false, false, false, false)
private val LEVELS = listOf(6, 3, 4, 5, 2, 7, 4, 3, 5, 4, 3, 5)
private val BESTS = listOf(4280, 1840, 2310, 3650, 0, 2120, 3380, 1460, 5210, 2640, 1980, 3120)

@Composable
internal fun SceneContent(scene: Scene, versionName: String) {
    AppsTheme {
        when (scene) {
            Scene.HOME -> Home()
            Scene.SWITCHES -> Games.Switches.Frozen(Pilot.play(SwitchesGame.start(17, 6, Difficulty.NORMAL), 31_200, wrong = setOf(6)), Phase.PLAYING)
            Scene.STARS -> Games.Stars.Frozen(starsRecall(), Phase.PLAYING)
            Scene.SLALOM -> Games.Slalom.Frozen(slalomBanking(4, 3, 9_000), Phase.PLAYING)
            Scene.ECHO -> Games.Echo.Frozen(echoPlay(), Phase.PLAYING)
            Scene.MOSAIC -> Games.Mosaic.Frozen(mosaicLaid(4, 3), Phase.PLAYING)
            Scene.FERRY -> Games.Ferry.Frozen(ferrySailed(4, 3), Phase.PLAYING)
            Scene.PENDULUM -> Games.Pendulum.Frozen(pendulumAnswered(4, 3, 6), Phase.PLAYING)
            Scene.RESULT -> ResultScreen(
                ResultView(Games.Echo.name, Games.Echo.icon, 4280, 6, 5, 88, 4280, newBest = true, dailyComplete = false, hasNext = false),
                null, {}, {}, {}, animate = false,
            )
            Scene.GAMES -> GamesScreen(
                Games.all.mapIndexed { i, def ->
                    val daily = def.id in Daily.pick(TODAY, Games.ids)
                    GameItem(def.id, stringResource(def.name), def.icon, LEVELS[i], BESTS[i], daily = daily, doneToday = daily && i == 0)
                },
                onPlay = {}, onBack = {},
            )
            Scene.SETTINGS -> ThinkrSettings(
                difficulty = Difficulty.NORMAL, onDifficulty = {}, safeColors = false, onSafeColors = {}, haptics = true, onHaptics = {}, sound = false, onSound = {},
                levels = Games.all.mapIndexed { i, def -> LevelItem(def.id, stringResource(def.name), LEVELS[i]) },
                onReset = {}, onAbout = {}, onBack = {},
            )
            Scene.ABOUT -> ThinkrAbout(versionName) {}
            Scene.OFFER -> Store(StoreAccess.OFFER)
            Scene.THANKS -> Store(StoreAccess.EXPIRED)
        }
    }
}

@Composable
private fun AppsTheme(content: @Composable () -> Unit) = AappsTheme(ThinkrAccent) { content() }

// Lernpfad mit der echten Tagesauswahl; done = wie viele davon schon erledigt
@Composable
private fun Home(done: Int = 0) {
    val pick = Daily.pick(TODAY, Games.ids)
    HomeScreen(
        today = TODAY,
        games = Games.all.mapIndexed { i, def ->
            val daily = def.id in pick
            GameItem(def.id, stringResource(def.name), def.icon, LEVELS[i], 0, daily, daily && pick.indexOf(def.id) < done)
        },
        streak = 4,
        week = WEEK,
        haptics = null, onPlay = {}, onGames = {}, onSettings = {},
    )
}

// 1-back mitten im Spiel: 3 richtig, 1 falsch, 10 richtig = Multiplikator 3
private fun echoPlay(): EchoState {
    var s = EchoGame.start(11, 4, Difficulty.NORMAL)
    s = EchoGame.tick(s, s.dueAt)
    repeat(14) { i ->
        val truth = s.deck.matches[s.index]
        s = EchoGame.input(s, if (i != 3) truth else !truth, s.shownAt + 700)
    }
    return EchoGame.tick(s, s.shownAt + 450)
}

// Abfragen: zwei gefunden, ein Fehler
private fun starsRecall(): StarsState {
    var s = StarsGame.start(5, 4, Difficulty.NORMAL)
    repeat(2) {
        s = StarsGame.tick(s, s.recallAt)
        var t = s.round.now
        for (c in s.pass.stars) s = StarsGame.input(s, c, ++t)
        s = StarsGame.tick(s, s.nextAt)
    }
    s = StarsGame.tick(s, s.recallAt)
    val empty = (0 until s.pass.side * s.pass.side).first { it !in s.pass.stars }
    s = StarsGame.input(s, s.pass.stars[0], s.round.now + 400)
    s = StarsGame.input(s, empty, s.round.now + 500)
    s = StarsGame.input(s, s.pass.stars[2], s.round.now + 450)
    return StarsGame.tick(s, s.round.now + 300)
}

// fahren wie ein guter Spieler, dann kurz nach einem Spurwechsel: Gleiter neigt sich
private fun slalomBanking(seed: Long, level: Int, until: Long): SlalomState {
    var s = SlalomGame.start(seed, level, Difficulty.NORMAL)
    var t = 0L
    while (t < until) {
        t += 16
        s = SlalomGame.tick(s, t)
        val row = s.rows.firstOrNull { it.z > s.z } ?: continue
        if (s.lane != row.safe && t - s.laneAt > SlalomRules.LANE_MS * 2) s = SlalomGame.input(s, if (row.safe > s.lane) 1 else -1, t)
    }
    val dir = if (s.lane == 0) 1 else -1
    return SlalomGame.tick(SlalomGame.input(s, dir, s.round.now), s.round.now + 90)
}

// wie MosaicScreenshotTest: alle echten Teile bis auf left richtig gedreht abgelegt
private fun mosaicLaid(seed: Long, level: Int, left: Int = 1): MosaicState {
    var s = MosaicGame.start(seed, level, Difficulty.NORMAL)
    var t = 400L
    val real = s.sheet.mosaic.pieces.indices.filter { !s.sheet.mosaic.pieces[it].decoy }
    for (i in real.dropLast(left)) {
        repeat(4) { if (s.sheet.mosaic.pieces[i].cells != s.sheet.mosaic.pieces[i].goal) s = MosaicGame.input(s, MosaicInput.Turn(i), t) }
        s = MosaicGame.input(s, MosaicInput.Drop(i, s.sheet.mosaic.pieces[i].home!!), t)
        t += 900
    }
    return MosaicGame.tick(s, t)
}

// wie FerryScreenshotTest: optimale Route zur Haelfte abgefahren
private fun ferrySailed(seed: Long, level: Int, part: Double = 0.5): FerryState {
    var s = FerryGame.start(seed, level, Difficulty.NORMAL)
    val route = s.trip.harbor.route()
    var t = 400L
    for (v in route.take((route.size * part).toInt())) {
        s = FerryGame.input(s, v, t)
        t += 700
    }
    return FerryGame.tick(s, t)
}

// wie PendulumScreenshotTest: n Karten richtig, naechste Karte kurz nach dem Erscheinen
private fun pendulumAnswered(seed: Long, level: Int, n: Int): PendulumState {
    var s = PendulumGame.start(seed, level, Difficulty.NORMAL)
    repeat(n) { s = PendulumGame.input(s, s.truth, s.shownAt + 600) }
    return PendulumGame.tick(s, s.shownAt + 300)
}

@Composable
private fun Store(access: StoreAccess) {
    // Preis wie StoreKit ihn liefern wuerde, passend zur Sprache
    val price = if (decimalSeparator() == ',') "1,49 €" else "€1.49"
    StoreScreen(APP_NAME, StoreState(access, price = price, trialAvailable = true), {}, {}, {})
}
