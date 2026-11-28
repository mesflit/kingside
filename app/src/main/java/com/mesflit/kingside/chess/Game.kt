package com.mesflit.kingside.chess

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Outcome { ONGOING, WHITE_WINS, BLACK_WINS, DRAW }

enum class EndReason {
    NONE, CHECKMATE, RESIGNATION, TIMEOUT, STALEMATE, REPETITION, FIFTY_MOVES,
    INSUFFICIENT_MATERIAL, AGREEMENT, ADJUDICATION, ABANDONED
}

data class GameResult(val outcome: Outcome = Outcome.ONGOING, val reason: EndReason = EndReason.NONE) {
    val isOver get() = outcome != Outcome.ONGOING
    fun pgnTag() = when (outcome) {
        Outcome.WHITE_WINS -> "1-0"; Outcome.BLACK_WINS -> "0-1"; Outcome.DRAW -> "1/2-1/2"; else -> "*"
    }
}

data class PlyRecord(val move: Move, val san: String, val captured: Int, val fenAfter: String)

/** Immutable game record. */
data class Game(
    val startFen: String = Position.START_FEN,
    val positions: List<Position> = listOf(Position.fromFen(startFen) ?: Position.start()),
    val plies: List<PlyRecord> = emptyList(),
    val result: GameResult = GameResult(),
    val tags: Map<String, String> = emptyMap(),
) {
    val current: Position get() = positions.last()
    val lastMove: Move? get() = plies.lastOrNull()?.move
    val uciMoves: List<String> get() = plies.map { it.move.uci() }

    fun play(m: Move): Game? {
        if (result.isOver) return null
        val pos = current
        val legal = pos.legalMoves()
        if (!legal.contains(m)) return null
        val san = pos.san(m, legal)
        val captured = if (pos.board[m.to] != 0) pos.board[m.to]
        else if (P.type(pos.board[m.from]) == P.PAWN && m.to == pos.ep) -pos.side else 0
        val next = pos.play(m)
        val g = copy(positions = positions + next, plies = plies + PlyRecord(m, san, captured, next.fen()))
        return g.copy(result = g.detectResult())
    }

    fun playUci(uci: String): Game? = Move.fromUci(uci)?.let { mv ->
        // engines may send promotion without suffix; default to queen
        val pos = current
        val fixed = if (mv.promo == 0 && P.type(pos.board[mv.from]) == P.PAWN && (rankOf(mv.to) == 0 || rankOf(mv.to) == 7))
            mv.copy(promo = P.QUEEN) else mv
        play(fixed)
    }

    fun playSan(san: String): Game? = current.parseSan(san)?.let { play(it) }

    fun undo(n: Int = 1): Game {
        val k = n.coerceAtMost(plies.size)
        if (k == 0) return copy(result = GameResult())
        return copy(positions = positions.dropLast(k), plies = plies.dropLast(k), result = GameResult())
    }

    fun end(outcome: Outcome, reason: EndReason) = copy(result = GameResult(outcome, reason))

    fun repetitionCount(): Int {
        val key = current.repetitionKey()
        return positions.count { it.repetitionKey() == key }
    }

    private fun detectResult(): GameResult {
        val pos = current
        val legal = pos.legalMoves()
        if (legal.isEmpty()) {
            return if (pos.inCheck()) GameResult(if (pos.side == P.WHITE) Outcome.BLACK_WINS else Outcome.WHITE_WINS, EndReason.CHECKMATE)
            else GameResult(Outcome.DRAW, EndReason.STALEMATE)
        }
        if (pos.insufficientMaterial()) return GameResult(Outcome.DRAW, EndReason.INSUFFICIENT_MATERIAL)
        if (pos.halfmove >= 100) return GameResult(Outcome.DRAW, EndReason.FIFTY_MOVES)
        if (repetitionCount() >= 3) return GameResult(Outcome.DRAW, EndReason.REPETITION)
        return GameResult()
    }

    /** True if [color] has mating material (used for timeout adjudication). */
    fun hasMatingMaterial(color: Int): Boolean {
        val b = current.board
        var minors = 0
        for (p in b) {
            if (P.color(p) != color) continue
            when (P.type(p)) {
                P.PAWN, P.ROOK, P.QUEEN -> return true
                P.KNIGHT, P.BISHOP -> minors++
            }
        }
        return minors >= 2
    }

    fun toPgn(white: String, black: String, event: String = "Casual game"): String {
        val date = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
        val sb = StringBuilder()
        val allTags = linkedMapOf(
            "Event" to event, "Site" to "Kingside (Android)", "Date" to date, "Round" to "-",
            "White" to white, "Black" to black, "Result" to result.pgnTag(),
        )
        allTags.putAll(tags)
        if (startFen != Position.START_FEN) { allTags["SetUp"] = "1"; allTags["FEN"] = startFen }
        if (result.reason != EndReason.NONE) allTags["Termination"] = result.reason.name.lowercase().replace('_', ' ')
        allTags.forEach { (k, v) -> sb.append("[$k \"${v.replace("\"", "'")}\"]\n") }
        sb.append('\n')
        val first = positions.first()
        var moveNo = first.fullmove
        var white = first.side == P.WHITE
        val line = StringBuilder()
        if (!white && plies.isNotEmpty()) line.append("$moveNo... ")
        for (p in plies) {
            if (white) line.append("$moveNo. ")
            line.append(p.san).append(' ')
            if (!white) moveNo++
            white = !white
        }
        line.append(result.pgnTag())
        // wrap at 80 chars
        var col = 0
        for (word in line.split(' ')) {
            if (col + word.length > 79) { sb.append('\n'); col = 0 }
            else if (col > 0) { sb.append(' '); col++ }
            sb.append(word); col += word.length
        }
        sb.append('\n')
        return sb.toString()
    }

    companion object {
        fun fromFen(fen: String): Game? = Position.fromFen(fen)?.let { Game(startFen = it.fen(), positions = listOf(it)) }

        /** Parses the first game of a PGN text. Returns null if it can't be read. */
        fun fromPgn(pgn: String): Game? {
            val tags = LinkedHashMap<String, String>()
            Regex("\\[(\\w+)\\s+\"([^\"]*)\"\\]").findAll(pgn).forEach { tags[it.groupValues[1]] = it.groupValues[2] }
            val startFen = tags["FEN"] ?: Position.START_FEN
            var g = fromFen(startFen) ?: return null
            var body = pgn.replace(Regex("\\[[^\\]]*\\]"), " ")
            body = body.replace(Regex("\\{[^}]*\\}"), " ").replace(Regex(";[^\n]*"), " ")
            // strip variations (nested)
            var prev: String
            do { prev = body; body = body.replace(Regex("\\([^()]*\\)"), " ") } while (body != prev)
            body = body.replace(Regex("\\$\\d+"), " ")
            val tokens = body.split(Regex("\\s+")).filter { it.isNotBlank() }
            for (raw in tokens) {
                val t = raw.replace(Regex("^\\d+\\.+"), "")
                if (t.isEmpty()) continue
                if (t in setOf("1-0", "0-1", "1/2-1/2", "*")) break
                g = g.playSan(t) ?: return if (g.plies.isEmpty()) null else g
            }
            return g
        }
    }
}
