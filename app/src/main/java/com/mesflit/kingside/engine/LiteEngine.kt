package com.mesflit.kingside.engine

import com.mesflit.kingside.chess.Move
import com.mesflit.kingside.chess.P
import com.mesflit.kingside.chess.Position
import com.mesflit.kingside.chess.fileOf
import com.mesflit.kingside.chess.rankOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

/**
 * Kingside Lite – a small built-in alpha-beta engine written in Kotlin.
 * Works on every device (incl. x86 emulators) and offers human-like weak levels.
 */
class LiteEngine(private val config: EngineConfig) : ChessEngine {
    @Volatile private var current: LiteSearch? = null
    override val displayName get() = config.name

    override suspend fun start(): String? = null
    override suspend fun newGame() {}

    override suspend fun search(
        startFen: String,
        moves: List<String>,
        limits: SearchLimits,
        onInfo: (EngineInfo) -> Unit,
    ): SearchResult = withContext(Dispatchers.Default) {
        var pos = Position.fromFen(startFen) ?: Position.start()
        val history = ArrayList<String>()
        history += pos.repetitionKey()
        for (u in moves) {
            val m = Move.fromUci(u) ?: break
            pos = pos.play(m)
            history += pos.repetitionKey()
        }
        val skill = config.skill.coerceIn(0, 20)
        val maxDepth = when {
            limits.depth != null && limits.depth > 0 -> limits.depth
            config.depth > 0 -> config.depth
            else -> 1 + skill / 3 + (if (skill >= 18) 2 else 0)
        }
        val time = limits.moveTimeMs ?: run {
            val left = if (pos.side == P.WHITE) limits.wtime else limits.btime
            val inc = if (pos.side == P.WHITE) limits.winc else limits.binc
            if (left != null) (left / 30 + (inc ?: 0) * 3 / 4).coerceAtLeast(50) else config.moveTimeMs
        }
        val s = LiteSearch(pos, history, config.style)
        current = s
        val r = s.search(maxDepth, if (limits.infinite) 3_600_000 else time) { onInfo(it) }
        current = null
        var best = r.best
        // weaken: choose among near-best root moves with noise
        if (skill < 20 && r.rootScores.size > 1 && r.mate == null) {
            val noise = (20 - skill) * 18
            val rnd = Random(System.nanoTime())
            best = r.rootScores.maxByOrNull { it.second + rnd.nextInt(-noise, noise + 1) }?.first ?: best
            if (skill <= 2 && rnd.nextInt(100) < 25) best = r.rootScores.random(rnd).first
        }
        if (config.style == LiteStyle.CHAOTIC && r.rootScores.size > 2 && r.mate == null) {
            val top = r.rootScores.sortedByDescending { it.second }.take(3)
            if (top[0].second - top.last().second < 60) best = top.random().first
        }
        SearchResult(best?.uci(), r.info)
    }

    override fun stop() { current?.stopped = true }
    override fun close() { stop() }
}

class LiteResult(
    val best: Move?,
    val scoreCp: Int,
    val mate: Int?,
    val info: EngineInfo?,
    val rootScores: List<Pair<Move, Int>>,
)

class LiteSearch(
    private val root: Position,
    history: List<String>,
    private val style: LiteStyle = LiteStyle.BALANCED,
) {
    @Volatile var stopped = false
    private var nodes = 0L
    private var deadline = 0L
    private val hist = ArrayList(history)
    private val killers = Array(64) { arrayOfNulls<Move>(2) }
    private val historyTable = Array(64) { IntArray(64) }

    companion object {
        const val MATE = 100_000
        val VAL = intArrayOf(0, 100, 320, 330, 500, 900, 0)

        // Piece-square tables from white's perspective, a1 = index 0
        private val PST_P = intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0,
            5, 10, 10, -20, -20, 10, 10, 5,
            5, -5, -10, 0, 0, -10, -5, 5,
            0, 0, 0, 20, 20, 0, 0, 0,
            5, 5, 10, 25, 25, 10, 5, 5,
            10, 10, 20, 30, 30, 20, 10, 10,
            50, 50, 50, 50, 50, 50, 50, 50,
            0, 0, 0, 0, 0, 0, 0, 0,
        )
        private val PST_N = intArrayOf(
            -50, -40, -30, -30, -30, -30, -40, -50,
            -40, -20, 0, 5, 5, 0, -20, -40,
            -30, 5, 10, 15, 15, 10, 5, -30,
            -30, 0, 15, 20, 20, 15, 0, -30,
            -30, 5, 15, 20, 20, 15, 5, -30,
            -30, 0, 10, 15, 15, 10, 0, -30,
            -40, -20, 0, 0, 0, 0, -20, -40,
            -50, -40, -30, -30, -30, -30, -40, -50,
        )
        private val PST_B = intArrayOf(
            -20, -10, -10, -10, -10, -10, -10, -20,
            -10, 5, 0, 0, 0, 0, 5, -10,
            -10, 10, 10, 10, 10, 10, 10, -10,
            -10, 0, 10, 10, 10, 10, 0, -10,
            -10, 5, 5, 10, 10, 5, 5, -10,
            -10, 0, 5, 10, 10, 5, 0, -10,
            -10, 0, 0, 0, 0, 0, 0, -10,
            -20, -10, -10, -10, -10, -10, -10, -20,
        )
        private val PST_R = intArrayOf(
            0, 0, 0, 5, 5, 0, 0, 0,
            -5, 0, 0, 0, 0, 0, 0, -5,
            -5, 0, 0, 0, 0, 0, 0, -5,
            -5, 0, 0, 0, 0, 0, 0, -5,
            -5, 0, 0, 0, 0, 0, 0, -5,
            -5, 0, 0, 0, 0, 0, 0, -5,
            5, 10, 10, 10, 10, 10, 10, 5,
            0, 0, 0, 0, 0, 0, 0, 0,
        )
        private val PST_Q = intArrayOf(
            -20, -10, -10, -5, -5, -10, -10, -20,
            -10, 0, 5, 0, 0, 0, 0, -10,
            -10, 5, 5, 5, 5, 5, 0, -10,
            0, 0, 5, 5, 5, 5, 0, -5,
            -5, 0, 5, 5, 5, 5, 0, -5,
            -10, 0, 5, 5, 5, 5, 0, -10,
            -10, 0, 0, 0, 0, 0, 0, -10,
            -20, -10, -10, -5, -5, -10, -10, -20,
        )
        private val PST_K_MID = intArrayOf(
            20, 30, 10, 0, 0, 10, 30, 20,
            20, 20, 0, 0, 0, 0, 20, 20,
            -10, -20, -20, -20, -20, -20, -20, -10,
            -20, -30, -30, -40, -40, -30, -30, -20,
            -30, -40, -40, -50, -50, -40, -40, -30,
            -30, -40, -40, -50, -50, -40, -40, -30,
            -30, -40, -40, -50, -50, -40, -40, -30,
            -30, -40, -40, -50, -50, -40, -40, -30,
        )
        private val PST_K_END = intArrayOf(
            -50, -30, -30, -30, -30, -30, -30, -50,
            -30, -30, 0, 0, 0, 0, -30, -30,
            -30, -10, 20, 30, 30, 20, -10, -30,
            -30, -10, 30, 40, 40, 30, -10, -30,
            -30, -10, 30, 40, 40, 30, -10, -30,
            -30, -10, 20, 30, 30, 20, -10, -30,
            -30, -20, -10, 0, 0, -10, -20, -30,
            -50, -40, -30, -20, -20, -30, -40, -50,
        )
    }

    fun evaluate(p: Position): Int {
        var score = 0
        var phase = 0
        var wb = 0; var bb = 0
        val b = p.board
        val wk = p.kingSq(1); val bk = p.kingSq(-1)
        for (s in 0 until 64) {
            val pc = b[s]
            if (pc == 0) continue
            val t = abs(pc)
            val idx = if (pc > 0) s else (s xor 56)
            var v = VAL[t]
            v += when (t) {
                1 -> PST_P[idx]; 2 -> PST_N[idx]; 3 -> PST_B[idx]; 4 -> PST_R[idx]; 5 -> PST_Q[idx]; else -> 0
            }
            when (t) { 2, 3 -> phase += 1; 4 -> phase += 2; 5 -> phase += 4 }
            if (t == 3) { if (pc > 0) wb++ else bb++ }
            if (style == LiteStyle.AGGRESSIVE && t in 2..5) {
                val ek = if (pc > 0) bk else wk
                val d = abs(fileOf(s) - fileOf(ek)) + abs(rankOf(s) - rankOf(ek))
                v += (14 - d) * 3
            }
            score += if (pc > 0) v else -v
        }
        // King tables blended by phase
        val ph = phase.coerceAtMost(24)
        val wkm = PST_K_MID[wk]; val wke = PST_K_END[wk]
        val bkm = PST_K_MID[bk xor 56]; val bke = PST_K_END[bk xor 56]
        score += ((wkm - bkm) * ph + (wke - bke) * (24 - ph)) / 24
        if (wb >= 2) score += 30
        if (bb >= 2) score -= 30
        if (style == LiteStyle.SOLID) {
            // pawn shield bonus
            score += shield(b, wk, 1) - shield(b, bk, -1)
        }
        return score * p.side
    }

    private fun shield(b: IntArray, k: Int, c: Int): Int {
        var n = 0
        val r = rankOf(k) + c
        if (r !in 0..7) return 0
        for (df in -1..1) {
            val f = fileOf(k) + df
            if (f in 0..7 && b[r * 8 + f] == c) n += 12
        }
        return n
    }

    private fun mvvLva(p: Position, m: Move): Int {
        val victim = abs(p.board[m.to]).let { if (it == 0 && m.to == p.ep) 1 else it }
        val attacker = abs(p.board[m.from])
        return victim * 10 - attacker
    }

    private fun order(p: Position, moves: MutableList<Move>, ply: Int, pvMove: Move?) {
        val k = killers[ply.coerceAtMost(63)]
        moves.sortByDescending { m ->
            when {
                m == pvMove -> 1_000_000
                p.isCapture(m) -> 100_000 + mvvLva(p, m)
                m.promo != 0 -> 90_000 + m.promo
                m == k[0] -> 80_000
                m == k[1] -> 79_000
                else -> historyTable[m.from][m.to]
            }
        }
    }

    private fun timeUp(): Boolean {
        if (stopped) return true
        if ((nodes and 1023L) == 0L && System.currentTimeMillis() > deadline) stopped = true
        return stopped
    }

    private fun quiesce(p: Position, alphaIn: Int, beta: Int, ply: Int): Int {
        nodes++
        var alpha = alphaIn
        val stand = evaluate(p)
        if (stand >= beta) return beta
        if (stand > alpha) alpha = stand
        if (ply > 40) return stand
        val moves = p.pseudoMoves(capturesOnly = true)
        moves.sortByDescending { mvvLva(p, it) }
        for (m in moves) {
            if (timeUp()) return 0
            val n = p.play(m)
            if (n.isAttacked(n.kingSq(p.side), -p.side)) continue
            val sc = -quiesce(n, -beta, -alpha, ply + 1)
            if (sc >= beta) return beta
            if (sc > alpha) alpha = sc
        }
        return alpha
    }

    private fun negamax(p: Position, depthIn: Int, alphaIn: Int, beta: Int, ply: Int): Int {
        if (timeUp()) return 0
        var alpha = alphaIn
        val inCheck = p.inCheck()
        val depth = if (inCheck) depthIn + 1 else depthIn
        if (ply > 0) {
            if (p.halfmove >= 100 || p.insufficientMaterial()) return 0
            val key = p.repetitionKey()
            var reps = 0
            for (i in hist.size - 2 downTo maxOf(0, hist.size - 1 - p.halfmove)) if (hist[i] == key) { reps++; break }
            if (reps > 0) return 0
        }
        if (depth <= 0) return quiesce(p, alpha, beta, ply)
        nodes++
        val moves = p.pseudoMoves()
        order(p, moves, ply, null)
        var legal = 0
        var best = -MATE
        for (m in moves) {
            val n = p.play(m)
            if (n.isAttacked(n.kingSq(p.side), -p.side)) continue
            legal++
            hist += n.repetitionKey()
            val sc = -negamax(n, depth - 1, -beta, -alpha, ply + 1)
            hist.removeAt(hist.size - 1)
            if (stopped) return 0
            if (sc > best) best = sc
            if (sc > alpha) {
                alpha = sc
                if (alpha >= beta) {
                    if (!p.isCapture(m)) {
                        val k = killers[ply.coerceAtMost(63)]
                        if (k[0] != m) { k[1] = k[0]; k[0] = m }
                        historyTable[m.from][m.to] += depth * depth
                    }
                    break
                }
            }
        }
        if (legal == 0) return if (inCheck) -MATE + ply else 0
        return best
    }

    fun search(maxDepth: Int, timeMs: Long, onInfo: (EngineInfo) -> Unit): LiteResult {
        val start = System.currentTimeMillis()
        deadline = start + timeMs.coerceAtLeast(10)
        val rootMoves = root.legalMoves().toMutableList()
        if (rootMoves.isEmpty()) return LiteResult(null, 0, null, null, emptyList())
        var best: Move = rootMoves.first()
        var bestScore = 0
        var info: EngineInfo? = null
        var scores: List<Pair<Move, Int>> = rootMoves.map { it to 0 }
        for (d in 1..maxDepth.coerceIn(1, 30)) {
            order(root, rootMoves, 0, best)
            var alpha = -MATE - 1
            val iterScores = ArrayList<Pair<Move, Int>>()
            var iterBest: Move? = null
            var iterBestScore = -MATE - 1
            for (m in rootMoves) {
                val n = root.play(m)
                hist += n.repetitionKey()
                // full window for all root moves so we get usable scores for weakening
                val sc = -negamax(n, d - 1, -MATE - 1, MATE + 1, 1)
                hist.removeAt(hist.size - 1)
                if (stopped) break
                iterScores += m to sc
                if (sc > iterBestScore) { iterBestScore = sc; iterBest = m }
                if (sc > alpha) alpha = sc
            }
            if (stopped && iterBest == null) break
            if (iterBest != null && (!stopped || iterScores.size == rootMoves.size)) {
                best = iterBest; bestScore = iterBestScore
                scores = iterScores
                val mate = mateIn(bestScore)
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1)
                info = EngineInfo(
                    depth = d, scoreCp = if (mate == null) bestScore else null, mate = mate,
                    pv = listOf(best.uci()), nodes = nodes, nps = nodes * 1000 / elapsed,
                )
                onInfo(info)
                if (mate != null && mate > 0) break
            } else if (iterBest != null && stopped) {
                // partial iteration: keep previous best unless new best is clearly better
                if (iterBestScore > bestScore + 50) best = iterBest
            }
            if (stopped) break
            if (System.currentTimeMillis() - start > timeMs / 2) break
        }
        return LiteResult(best, bestScore, mateIn(bestScore), info, scores)
    }

    private fun mateIn(score: Int): Int? = when {
        score > MATE - 200 -> (MATE - score + 1) / 2
        score < -MATE + 200 -> -(MATE + score + 1) / 2
        else -> null
    }
}
