package com.mesflit.kingside.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mesflit.kingside.KingsideApp
import com.mesflit.kingside.chess.EndReason
import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.chess.Outcome
import com.mesflit.kingside.chess.P
import com.mesflit.kingside.engine.ChessEngine
import com.mesflit.kingside.engine.SearchLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sqrt

data class ArenaGame(val index: Int, val whiteIsA: Boolean, val opening: String, val result: Outcome, val reason: EndReason, val plies: Int, val pgn: String)

data class ArenaUi(
    val running: Boolean = false,
    val engineA: String? = null,
    val engineB: String? = null,
    val nameA: String = "",
    val nameB: String = "",
    val totalGames: Int = 10,
    val moveTimeMs: Long = 500,
    val useOpenings: Boolean = true,
    val live: Game = Game(),
    val liveWhiteIsA: Boolean = true,
    val liveIndex: Int = 0,
    val results: List<ArenaGame> = emptyList(),
    val evalCp: Int? = null,
    val evalMate: Int? = null,
    val error: String? = null,
) {
    val winsA get() = results.count { (it.result == Outcome.WHITE_WINS && it.whiteIsA) || (it.result == Outcome.BLACK_WINS && !it.whiteIsA) }
    val winsB get() = results.count { (it.result == Outcome.WHITE_WINS && !it.whiteIsA) || (it.result == Outcome.BLACK_WINS && it.whiteIsA) }
    val draws get() = results.count { it.result == Outcome.DRAW }
    val scoreA get() = winsA + draws * 0.5

    /** Elo difference A - B and ±95% error bar, or null if undefined. */
    fun elo(): Pair<Double, Double>? {
        val n = results.size
        if (n == 0) return null
        val s = scoreA / n
        if (s <= 0.0 || s >= 1.0) return null
        val diff = -400 * log10(1 / s - 1)
        val w = winsA.toDouble() / n; val d = draws.toDouble() / n; val l = winsB.toDouble() / n
        val variance = (w * (1 - s) * (1 - s) + d * (0.5 - s) * (0.5 - s) + l * (0 - s) * (0 - s)) / n
        val sd = sqrt(variance)
        val dEloDs = 400 / (ln(10.0) * s * (1 - s))
        return diff to 1.96 * sd * dEloDs
    }
}

/** A small, balanced opening book (UCI moves) so arena games don't repeat. */
val OPENINGS: List<Pair<String, String>> = listOf(
    "Italian" to "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5",
    "Ruy Lopez" to "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6",
    "Sicilian Najdorf" to "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6",
    "Sicilian Dragon" to "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 g7g6",
    "French" to "e2e4 e7e6 d2d4 d7d5 b1c3 g8f6",
    "Caro-Kann" to "e2e4 c7c6 d2d4 d7d5 e4e5 c8f5",
    "Scandinavian" to "e2e4 d7d5 e4d5 d8d5 b1c3 d5a5",
    "Pirc" to "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6",
    "Queen's Gambit Declined" to "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6",
    "Slav" to "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6",
    "King's Indian" to "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6",
    "Nimzo-Indian" to "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4",
    "Grünfeld" to "d2d4 g8f6 c2c4 g7g6 b1c3 d7d5",
    "London" to "d2d4 d7d5 c1f4 g8f6 e2e3 e7e6",
    "English" to "c2c4 e7e5 b1c3 g8f6 g2g3 d7d5",
    "Réti" to "g1f3 d7d5 c2c4 e7e6 g2g3 g8f6",
    "Dutch" to "d2d4 f7f5 g2g3 g8f6 f1g2 e7e6",
    "Petroff" to "e2e4 e7e5 g1f3 g8f6 f3e5 d7d6",
    "Scotch" to "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4",
    "Catalan" to "d2d4 g8f6 c2c4 e7e6 g2g3 d7d5 f1g2",
)

class ArenaViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as KingsideApp).repo
    private val _ui = MutableStateFlow(ArenaUi())
    val ui: StateFlow<ArenaUi> = _ui
    private var job: Job? = null
    private var a: ChessEngine? = null
    private var b: ChessEngine? = null
    var onSound: ((Sound.Kind) -> Unit)? = null

    fun configure(engineA: String?, engineB: String?, games: Int, moveTimeMs: Long, openings: Boolean) {
        if (_ui.value.running) return
        _ui.update {
            it.copy(
                engineA = engineA, engineB = engineB, totalGames = games, moveTimeMs = moveTimeMs, useOpenings = openings,
                nameA = engineA?.let { id -> repo.engine(id)?.name } ?: "", nameB = engineB?.let { id -> repo.engine(id)?.name } ?: "",
            )
        }
    }

    fun start() {
        val u = _ui.value
        val idA = u.engineA ?: return
        val idB = u.engineB ?: return
        val cfgA = repo.engine(idA) ?: return
        val cfgB = repo.engine(idB) ?: return
        repo.updateSettings { it.copy(arenaGames = u.totalGames, arenaMoveTimeMs = u.moveTimeMs) }
        _ui.update { it.copy(running = true, results = emptyList(), error = null, live = Game(), liveIndex = 0, nameA = cfgA.name, nameB = cfgB.name) }
        job = viewModelScope.launch {
            val ea = repo.createEngine(cfgA)
            val eb = repo.createEngine(cfgB)
            a = ea; b = eb
            ea.start()?.let { err -> fail("${cfgA.name}: $err"); return@launch }
            eb.start()?.let { err -> fail("${cfgB.name}: $err"); return@launch }
            val openings = OPENINGS.shuffled()
            for (i in 0 until u.totalGames) {
                if (!isActive) break
                val whiteIsA = i % 2 == 0
                // same opening for each pair of games (colors swapped) for fairness
                val op = if (u.useOpenings) openings[(i / 2) % openings.size] else ("Start" to "")
                var g = Game()
                op.second.split(' ').filter { it.isNotBlank() }.forEach { mv -> g = g.playUci(mv) ?: g }
                _ui.update { it.copy(live = g, liveWhiteIsA = whiteIsA, liveIndex = i, evalCp = null, evalMate = null) }
                ea.newGame(); eb.newGame()
                while (isActive && !g.result.isOver) {
                    val whiteToMove = g.current.side == P.WHITE
                    val engine = if (whiteToMove == whiteIsA) ea else eb
                    val res = engine.search(g.startFen, g.uciMoves, SearchLimits(moveTimeMs = u.moveTimeMs))
                    if (!isActive) break
                    val bm = res.bestMove
                    val next = bm?.let { g.playUci(it) }
                    if (next == null) {
                        // illegal / no move from engine -> loss for it
                        g = g.end(if (whiteToMove) Outcome.BLACK_WINS else Outcome.WHITE_WINS, EndReason.ADJUDICATION)
                        break
                    }
                    g = next
                    val sign = if (whiteToMove) 1 else -1
                    res.info?.let { inf -> _ui.update { it.copy(evalCp = inf.scoreCp?.let { c -> c * sign }, evalMate = inf.mate?.let { m -> m * sign }) } }
                    _ui.update { it.copy(live = g) }
                    // adjudicate extremely long games as a draw
                    if (g.plies.size >= 400) g = g.end(Outcome.DRAW, EndReason.ADJUDICATION)
                }
                if (!isActive) break
                val pgn = g.toPgn(if (whiteIsA) cfgA.name else cfgB.name, if (whiteIsA) cfgB.name else cfgA.name, event = "Kingside Arena")
                val rec = ArenaGame(i + 1, whiteIsA, op.first, g.result.outcome, g.result.reason, g.plies.size, pgn)
                _ui.update { it.copy(live = g, results = it.results + rec) }
                onSound?.invoke(Sound.Kind.END)
            }
            _ui.update { it.copy(running = false) }
            closeEngines()
        }
    }

    private fun fail(msg: String) {
        _ui.update { it.copy(running = false, error = msg) }
        closeEngines()
    }

    fun stop() {
        job?.cancel()
        a?.stop(); b?.stop()
        _ui.update { it.copy(running = false) }
        closeEngines()
    }

    private fun closeEngines() {
        val ea = a; val eb = b
        a = null; b = null
        viewModelScope.launch { withContext(Dispatchers.IO) { ea?.close(); eb?.close() } }
    }

    fun allPgn(): String = _ui.value.results.joinToString("\n") { it.pgn }

    override fun onCleared() { a?.close(); b?.close() }
}
