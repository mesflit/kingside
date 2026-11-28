package com.mesflit.kingside.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mesflit.kingside.KingsideApp
import com.mesflit.kingside.chess.EndReason
import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.chess.Move
import com.mesflit.kingside.chess.Outcome
import com.mesflit.kingside.chess.P
import com.mesflit.kingside.chess.Position
import com.mesflit.kingside.data.TimeControl
import com.mesflit.kingside.engine.ChessEngine
import com.mesflit.kingside.engine.EngineConfig
import com.mesflit.kingside.engine.EngineInfo
import com.mesflit.kingside.engine.EngineKind
import com.mesflit.kingside.engine.SearchLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Mode { VS_AI, LOCAL, ANALYSIS }

data class PlayerSide(val human: Boolean, val engineId: String? = null, val name: String)

data class GameSetup(
    val mode: Mode,
    val white: PlayerSide,
    val black: PlayerSide,
    val tc: TimeControl,
    val startFen: String = Position.START_FEN,
)

data class PvLine(val scoreCp: Int?, val mate: Int?, val san: String, val firstMove: Move?)

data class GameUi(
    val setup: GameSetup? = null,
    val game: Game = Game(),
    val viewPly: Int = 0,          // ply index currently displayed
    val whiteMs: Long = 0,
    val blackMs: Long = 0,
    val thinking: Boolean = false,
    val evalCp: Int? = null,       // white POV
    val evalMate: Int? = null,     // white POV
    val evalDepth: Int = 0,
    val lines: List<PvLine> = emptyList(),
    val hint: Move? = null,
    val flipped: Boolean = false,
    val engineError: String? = null,
    val analyzing: Boolean = false,
    val lastEvent: Long = 0,
) {
    val live get() = viewPly == game.plies.size
    val shownPosition: Position get() = game.positions[viewPly.coerceIn(0, game.positions.size - 1)]
    val shownLastMove: Move? get() = if (viewPly == 0) null else game.plies[viewPly - 1].move
    fun sideFor(color: Int) = if (color == P.WHITE) setup?.white else setup?.black
    val humanToMove: Boolean get() = setup?.let { s -> (if (game.current.side == P.WHITE) s.white else s.black).human } ?: true
}

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as KingsideApp).repo
    private val _ui = MutableStateFlow(GameUi())
    val ui: StateFlow<GameUi> = _ui

    private val engines = HashMap<String, ChessEngine>() // by engine id
    private var analyzer: ChessEngine? = null
    private var analyzerId: String? = null
    private var engineJob: Job? = null
    private var analysisJob: Job? = null
    private var clockJob: Job? = null
    private var lowTimeBeeped = false

    var onSound: ((Sound.Kind) -> Unit)? = null

    fun start(setup: GameSetup) {
        stopAll()
        val g = Game.fromFen(setup.startFen) ?: Game()
        val flip = setup.mode == Mode.VS_AI && !setup.white.human && setup.black.human
        _ui.value = GameUi(
            setup = setup, game = g, viewPly = 0,
            whiteMs = setup.tc.baseMs, blackMs = setup.tc.baseMs, flipped = flip,
        )
        viewModelScope.launch {
            for (side in listOf(setup.white, setup.black)) {
                val id = side.engineId ?: continue
                if (side.human || engines.containsKey(id)) continue
                val cfg = repo.engine(id) ?: continue
                val e = repo.createEngine(cfg)
                val err = e.start()
                if (err != null) { _ui.update { it.copy(engineError = "${cfg.name}: $err") }; continue }
                e.newGame()
                engines[id] = e
            }
            afterPositionChange(playedNow = false)
        }
        if (!setup.tc.unlimited) startClock()
    }

    fun loadForAnalysis(game: Game) {
        val setup = GameSetup(Mode.ANALYSIS, PlayerSide(true, name = "White"), PlayerSide(true, name = "Black"), TimeControl())
        stopAll()
        _ui.value = GameUi(setup = setup, game = game.copy(result = game.result), viewPly = game.plies.size)
        afterPositionChange(false)
    }

    private fun analysisEngineConfig(): EngineConfig? {
        val s = repo.settings.value
        val list = repo.engines.value
        val sf = list.firstOrNull { it.id == "stockfish" } ?: list.firstOrNull { it.kind == EngineKind.UCI_BUNDLED }
        return (sf ?: list.firstOrNull { it.kind == EngineKind.LITE })?.copy(
            skill = 20, limitElo = false, threads = s.analysisThreads, hashMb = s.analysisHashMb,
        )
    }

    private suspend fun ensureAnalyzer(): ChessEngine? {
        analyzer?.let { return it }
        val cfg = analysisEngineConfig() ?: return null
        val e = repo.createEngine(cfg)
        if (e.start() != null) return null
        analyzer = e; analyzerId = cfg.id
        return e
    }

    // ---------- moves ----------

    fun userMove(m: Move) {
        val u = _ui.value
        val setup = u.setup ?: return
        if (setup.mode == Mode.ANALYSIS && !u.live) {
            // branch: truncate history at view ply and continue from there
            val truncated = u.game.undo(u.game.plies.size - u.viewPly)
            val g = truncated.play(m) ?: return
            commit(g)
            return
        }
        if (!u.live || !u.humanToMove) return
        val g = u.game.play(m) ?: return
        commit(g)
    }

    private fun commit(g: Game) {
        val u = _ui.value
        val mover = u.game.current.side
        val tc = u.setup?.tc ?: TimeControl()
        var wMs = u.whiteMs; var bMs = u.blackMs
        if (!tc.unlimited && u.game.plies.isNotEmpty()) {
            if (mover == P.WHITE) wMs += tc.incSec * 1000L else bMs += tc.incSec * 1000L
        }
        val ply = g.plies.last()
        var flipped = u.flipped
        val s = repo.settings.value
        if (u.setup?.mode == Mode.LOCAL && s.autoFlipLocal && !s.faceToFace) flipped = g.current.side == P.BLACK
        _ui.value = u.copy(game = g, viewPly = g.plies.size, whiteMs = wMs, blackMs = bMs, hint = null, flipped = flipped, lastEvent = System.nanoTime())
        // sound
        val kind = when {
            g.result.isOver -> Sound.Kind.END
            g.current.inCheck() -> Sound.Kind.CHECK
            ply.san.startsWith("O-O") -> Sound.Kind.CASTLE
            ply.captured != 0 -> Sound.Kind.CAPTURE
            else -> Sound.Kind.MOVE
        }
        onSound?.invoke(kind)
        afterPositionChange(playedNow = true)
    }

    private fun afterPositionChange(playedNow: Boolean) {
        val u = _ui.value
        val setup = u.setup ?: return
        if (u.game.result.isOver) {
            clockJob?.cancel()
            runEval()
            return
        }
        if (setup.mode == Mode.ANALYSIS) { runAnalysis(); return }
        runEval()
        val side = if (u.game.current.side == P.WHITE) setup.white else setup.black
        if (!side.human) requestEngineMove(side)
    }

    private fun requestEngineMove(side: PlayerSide) {
        engineJob?.cancel()
        engineJob = viewModelScope.launch {
            val id = side.engineId ?: return@launch
            var e = engines[id]
            var tries = 0
            while (e == null && tries < 50) { delay(100); e = engines[id]; tries++ }
            if (e == null) return@launch
            val cfg = repo.engine(id)
            val u = _ui.value
            val tc = u.setup!!.tc
            val limits = if (tc.unlimited) SearchLimits(
                moveTimeMs = cfg?.moveTimeMs ?: 1000, depth = cfg?.depth?.takeIf { it > 0 },
            ) else SearchLimits(
                wtime = u.whiteMs, btime = u.blackMs, winc = tc.incSec * 1000L, binc = tc.incSec * 1000L,
                depth = cfg?.depth?.takeIf { it > 0 },
            )
            _ui.update { it.copy(thinking = true) }
            val startPly = u.game.plies.size
            val minDelay = if (tc.unlimited) 250L else 0L
            val t0 = System.currentTimeMillis()
            val res = e.search(u.game.startFen, u.game.uciMoves, limits)
            val spent = System.currentTimeMillis() - t0
            if (spent < minDelay) delay(minDelay - spent)
            val cur = _ui.value
            _ui.update { it.copy(thinking = false) }
            if (!isActive || cur.game.plies.size != startPly || cur.game.result.isOver) return@launch
            val bm = res.bestMove ?: return@launch
            val g = cur.game.playUci(bm) ?: return@launch
            commit(g)
        }
    }

    // ---------- evaluation / analysis ----------

    private fun runEval() {
        val s = repo.settings.value
        val u = _ui.value
        if (!s.showEvalBar && u.setup?.mode != Mode.ANALYSIS) return
        analysisJob?.cancel()
        analyzer?.stop()
        analysisJob = viewModelScope.launch {
            val e = ensureAnalyzer() ?: return@launch
            val pos = _ui.value.shownPosition
            val gameAtView = _ui.value.game.let { it.undo(it.plies.size - _ui.value.viewPly) }
            if (pos.legalMoves().isEmpty()) {
                val mated = pos.inCheck()
                _ui.update { it.copy(evalCp = if (!mated) 0 else if (pos.side == P.WHITE) -99_999 else 99_999, evalMate = null) }
                return@launch
            }
            delay(60)
            val res = e.search(gameAtView.startFen, gameAtView.uciMoves, SearchLimits(moveTimeMs = 600)) { info -> applyInfo(info, pos) }
            res.info?.let { applyInfo(it, pos) }
        }
    }

    private fun runAnalysis() {
        val s = repo.settings.value
        analysisJob?.cancel()
        analyzer?.stop()
        _ui.update { it.copy(lines = emptyList(), analyzing = true) }
        analysisJob = viewModelScope.launch {
            val e = ensureAnalyzer() ?: run { _ui.update { it.copy(analyzing = false) }; return@launch }
            val u = _ui.value
            val pos = u.shownPosition
            if (pos.legalMoves().isEmpty()) { _ui.update { it.copy(analyzing = false, lines = emptyList()) }; return@launch }
            val gameAtView = u.game.undo(u.game.plies.size - u.viewPly)
            val lines = HashMap<Int, PvLine>()
            delay(80)
            e.search(gameAtView.startFen, gameAtView.uciMoves, SearchLimits(moveTimeMs = 30_000, multiPv = s.multiPv)) { info ->
                if (info.multipv == 1) applyInfo(info, pos)
                lines[info.multipv] = toLine(info, pos)
                val sorted = lines.toSortedMap().values.toList().take(s.multiPv)
                _ui.update { it.copy(lines = sorted) }
            }
            _ui.update { it.copy(analyzing = false) }
        }
    }

    private fun toLine(info: EngineInfo, pos: Position): PvLine {
        var p = pos
        val sans = ArrayList<String>()
        var first: Move? = null
        var moveNo = pos.fullmove
        for ((i, u) in info.pv.take(10).withIndex()) {
            val m = Move.fromUci(u) ?: break
            val legal = p.legalMoves()
            val mm = legal.firstOrNull { it.from == m.from && it.to == m.to && (it.promo == m.promo || (m.promo == 0 && it.promo == P.QUEEN)) } ?: break
            if (first == null) first = mm
            val prefix = if (p.side == P.WHITE) "$moveNo. " else if (i == 0) "$moveNo… " else ""
            sans += prefix + p.san(mm, legal)
            if (p.side == P.BLACK) moveNo++
            p = p.play(mm)
        }
        val sign = pos.side
        return PvLine(info.scoreCp?.let { it * sign }, info.mate?.let { it * sign }, sans.joinToString(" "), first)
    }

    private fun applyInfo(info: EngineInfo, pos: Position) {
        if (_ui.value.shownPosition !== pos) return
        val sign = pos.side
        _ui.update {
            it.copy(
                evalCp = info.scoreCp?.let { c -> c * sign }, evalMate = info.mate?.let { m -> m * sign },
                evalDepth = info.depth,
            )
        }
    }

    fun hint() {
        val u = _ui.value
        if (!u.live || !u.humanToMove || u.game.result.isOver) return
        analysisJob?.cancel()
        analyzer?.stop()
        analysisJob = viewModelScope.launch {
            val e = ensureAnalyzer() ?: return@launch
            val g = _ui.value.game
            val res = e.search(g.startFen, g.uciMoves, SearchLimits(moveTimeMs = 1200))
            val m = res.bestMove?.let { Move.fromUci(it) } ?: return@launch
            if (_ui.value.game.plies.size == g.plies.size) _ui.update { it.copy(hint = m) }
        }
    }

    // ---------- clock ----------

    private fun startClock() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            var last = System.currentTimeMillis()
            while (isActive) {
                delay(100)
                val now = System.currentTimeMillis()
                val dt = now - last
                last = now
                val u = _ui.value
                if (u.game.result.isOver || u.game.plies.isEmpty()) continue
                val side = u.game.current.side
                if (side == P.WHITE) {
                    val left = (u.whiteMs - dt).coerceAtLeast(0)
                    _ui.update { it.copy(whiteMs = left) }
                    if (left == 0L) flag(P.WHITE)
                    lowTime(left, u.sideFor(P.WHITE)?.human == true)
                } else {
                    val left = (u.blackMs - dt).coerceAtLeast(0)
                    _ui.update { it.copy(blackMs = left) }
                    if (left == 0L) flag(P.BLACK)
                    lowTime(left, u.sideFor(P.BLACK)?.human == true)
                }
            }
        }
    }

    private fun lowTime(ms: Long, human: Boolean) {
        if (!human || !repo.settings.value.lowTimeWarning) return
        if (ms in 1..10_000 && !lowTimeBeeped) { lowTimeBeeped = true; onSound?.invoke(Sound.Kind.LOW_TIME) }
        if (ms > 12_000) lowTimeBeeped = false
    }

    private fun flag(color: Int) {
        val g = _ui.value.game
        if (g.result.isOver) return
        val winner = -color
        val ended = if (g.hasMatingMaterial(winner)) g.end(if (winner == P.WHITE) Outcome.WHITE_WINS else Outcome.BLACK_WINS, EndReason.TIMEOUT)
        else g.end(Outcome.DRAW, EndReason.TIMEOUT)
        finish(ended)
    }

    private fun finish(g: Game) {
        engineJob?.cancel()
        engines.values.forEach { it.stop() }
        clockJob?.cancel()
        _ui.update { it.copy(game = g, thinking = false, lastEvent = System.nanoTime()) }
        onSound?.invoke(Sound.Kind.END)
    }

    // ---------- actions ----------

    fun resign() {
        val u = _ui.value
        if (u.game.result.isOver) return
        val setup = u.setup ?: return
        val loser = when {
            setup.mode == Mode.LOCAL -> u.game.current.side
            setup.white.human && !setup.black.human -> P.WHITE
            setup.black.human && !setup.white.human -> P.BLACK
            else -> u.game.current.side
        }
        finish(u.game.end(if (loser == P.WHITE) Outcome.BLACK_WINS else Outcome.WHITE_WINS, EndReason.RESIGNATION))
    }

    /** Returns true if the draw was accepted. */
    fun offerDraw(): Boolean {
        val u = _ui.value
        if (u.game.result.isOver) return false
        val setup = u.setup ?: return false
        val accept = if (setup.mode == Mode.LOCAL) true else {
            // engine accepts if eval is near zero from its perspective and enough moves were played
            val cp = u.evalCp ?: 0
            u.evalMate == null && kotlin.math.abs(cp) < 40 && u.game.plies.size >= 40
        }
        if (accept) finish(u.game.end(Outcome.DRAW, EndReason.AGREEMENT))
        return accept
    }

    fun takeback() {
        val u = _ui.value
        val setup = u.setup ?: return
        if (u.game.plies.isEmpty()) return
        engineJob?.cancel()
        engines.values.forEach { it.stop() }
        var n = 1
        if (setup.mode == Mode.VS_AI) {
            // go back to the human's last turn
            val humanColor = if (setup.white.human) P.WHITE else P.BLACK
            n = if (u.game.current.side == humanColor) 2 else 1
            if (n > u.game.plies.size) n = u.game.plies.size
        }
        val g = u.game.undo(n)
        _ui.value = u.copy(game = g, viewPly = g.plies.size, thinking = false, hint = null, lastEvent = System.nanoTime())
        if (!setup.tc.unlimited && (clockJob == null || clockJob?.isActive == false)) startClock()
        afterPositionChange(false)
    }

    fun flip() = _ui.update { it.copy(flipped = !it.flipped) }

    fun goTo(ply: Int) {
        val u = _ui.value
        val p = ply.coerceIn(0, u.game.plies.size)
        if (p == u.viewPly) return
        _ui.value = u.copy(viewPly = p, hint = null)
        if (u.setup?.mode == Mode.ANALYSIS) runAnalysis() else runEval()
    }

    fun clearError() = _ui.update { it.copy(engineError = null) }

    fun pgn(): String {
        val u = _ui.value
        return u.game.toPgn(u.setup?.white?.name ?: "White", u.setup?.black?.name ?: "Black",
            event = if (u.setup?.mode == Mode.ANALYSIS) "Analysis" else "Casual game")
    }

    fun fen(): String = _ui.value.shownPosition.fen()

    private fun stopAll() {
        engineJob?.cancel(); analysisJob?.cancel(); clockJob?.cancel()
        engines.values.forEach { it.stop() }
        analyzer?.stop()
        val toClose = engines.values.toList()
        engines.clear()
        viewModelScope.launch(Dispatchers.IO) { toClose.forEach { it.close() } }
    }

    fun leave() {
        stopAll()
        analyzer?.let { a -> viewModelScope.launch(Dispatchers.IO) { a.close() } }
        analyzer = null
    }

    override fun onCleared() {
        engines.values.forEach { it.close() }
        analyzer?.close()
    }

    suspend fun closeQuietly() = withContext(Dispatchers.IO) { leave() }
}
