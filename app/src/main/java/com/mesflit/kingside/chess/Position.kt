package com.mesflit.kingside.chess

import kotlin.math.abs

/**
 * Piece encoding: positive = white, negative = black.
 * 1 pawn, 2 knight, 3 bishop, 4 rook, 5 queen, 6 king. 0 = empty.
 * Squares: 0 = a1 ... 7 = h1, 56 = a8 ... 63 = h8.
 */
object P {
    const val EMPTY = 0
    const val PAWN = 1
    const val KNIGHT = 2
    const val BISHOP = 3
    const val ROOK = 4
    const val QUEEN = 5
    const val KING = 6
    const val WHITE = 1
    const val BLACK = -1

    fun type(p: Int) = abs(p)
    fun color(p: Int) = if (p > 0) WHITE else if (p < 0) BLACK else 0
    fun letter(type: Int) = " PNBRQK"[type]
}

fun sq(file: Int, rank: Int) = rank * 8 + file
fun fileOf(s: Int) = s and 7
fun rankOf(s: Int) = s shr 3
fun sqName(s: Int) = "${'a' + fileOf(s)}${'1' + rankOf(s)}"
fun parseSq(str: String): Int {
    if (str.length != 2) return -1
    val f = str[0] - 'a'; val r = str[1] - '1'
    return if (f in 0..7 && r in 0..7) sq(f, r) else -1
}

data class Move(val from: Int, val to: Int, val promo: Int = 0) {
    fun uci(): String = sqName(from) + sqName(to) + (if (promo != 0) "nbrq"[promo - 2].toString() else "")

    companion object {
        fun fromUci(s: String): Move? {
            if (s.length < 4) return null
            val f = parseSq(s.substring(0, 2)); val t = parseSq(s.substring(2, 4))
            if (f < 0 || t < 0) return null
            val promo = if (s.length >= 5) when (s[4].lowercaseChar()) {
                'n' -> P.KNIGHT; 'b' -> P.BISHOP; 'r' -> P.ROOK; 'q' -> P.QUEEN; else -> 0
            } else 0
            return Move(f, t, promo)
        }
    }
}

class Position(
    val board: IntArray,
    val side: Int,
    val castling: Int, // 1=K 2=Q 4=k 8=q
    val ep: Int,       // en-passant target square or -1
    val halfmove: Int,
    val fullmove: Int,
) {
    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        private val KN = arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        private val KG = arrayOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1)
        private val DIAG = arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val ORTH = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

        // Precomputed knight/king targets
        val KNIGHT_T: Array<IntArray> = Array(64) { s -> jumps(s, KN) }
        val KING_T: Array<IntArray> = Array(64) { s -> jumps(s, KG) }
        // Rays for sliders: [square][dir] -> squares in order
        val DIAG_RAYS: Array<Array<IntArray>> = Array(64) { s -> Array(4) { d -> ray(s, DIAG[d]) } }
        val ORTH_RAYS: Array<Array<IntArray>> = Array(64) { s -> Array(4) { d -> ray(s, ORTH[d]) } }

        private fun jumps(s: Int, d: Array<Pair<Int, Int>>): IntArray {
            val out = ArrayList<Int>()
            for ((df, dr) in d) {
                val f = fileOf(s) + df; val r = rankOf(s) + dr
                if (f in 0..7 && r in 0..7) out += sq(f, r)
            }
            return out.toIntArray()
        }

        private fun ray(s: Int, d: Pair<Int, Int>): IntArray {
            val out = ArrayList<Int>()
            var f = fileOf(s) + d.first; var r = rankOf(s) + d.second
            while (f in 0..7 && r in 0..7) { out += sq(f, r); f += d.first; r += d.second }
            return out.toIntArray()
        }

        fun start() = fromFen(START_FEN)!!

        fun fromFen(fen: String): Position? = try {
            val parts = fen.trim().split(Regex("\\s+"))
            val b = IntArray(64)
            val rows = parts[0].split('/')
            require(rows.size == 8)
            for ((i, row) in rows.withIndex()) {
                val rank = 7 - i
                var file = 0
                for (c in row) {
                    if (c.isDigit()) file += c - '0'
                    else {
                        val t = when (c.lowercaseChar()) {
                            'p' -> 1; 'n' -> 2; 'b' -> 3; 'r' -> 4; 'q' -> 5; 'k' -> 6
                            else -> error("bad piece")
                        }
                        require(file < 8)
                        b[sq(file, rank)] = if (c.isUpperCase()) t else -t
                        file++
                    }
                }
                require(file == 8)
            }
            val side = if (parts.getOrElse(1) { "w" } == "b") P.BLACK else P.WHITE
            var c = 0
            parts.getOrElse(2) { "-" }.forEach {
                when (it) { 'K' -> c = c or 1; 'Q' -> c = c or 2; 'k' -> c = c or 4; 'q' -> c = c or 8 }
            }
            // sanitize castling rights
            if (b[4] != 6) c = c and 3.inv()
            if (b[7] != 4) c = c and 1.inv()
            if (b[0] != 4) c = c and 2.inv()
            if (b[60] != -6) c = c and 12.inv()
            if (b[63] != -4) c = c and 4.inv()
            if (b[56] != -4) c = c and 8.inv()
            val ep = parts.getOrElse(3) { "-" }.let { if (it == "-") -1 else parseSq(it) }
            val hm = parts.getOrElse(4) { "0" }.toIntOrNull() ?: 0
            val fm = parts.getOrElse(5) { "1" }.toIntOrNull() ?: 1
            require(b.count { it == 6 } == 1 && b.count { it == -6 } == 1)
            val p = Position(b, side, c, ep, hm, fm.coerceAtLeast(1))
            // side not to move must not be in check
            require(!p.isAttacked(p.kingSq(-side), side))
            p
        } catch (e: Exception) { null }
    }

    fun kingSq(color: Int): Int {
        val k = 6 * color
        for (i in 0 until 64) if (board[i] == k) return i
        return -1
    }

    /** Is square [s] attacked by pieces of color [by]? */
    fun isAttacked(s: Int, by: Int): Boolean {
        if (s < 0) return false
        // pawns
        val pr = rankOf(s) - by
        if (pr in 0..7) {
            val f = fileOf(s)
            if (f > 0 && board[sq(f - 1, pr)] == by) return true
            if (f < 7 && board[sq(f + 1, pr)] == by) return true
        }
        for (t in KNIGHT_T[s]) if (board[t] == 2 * by) return true
        for (t in KING_T[s]) if (board[t] == 6 * by) return true
        for (ray in DIAG_RAYS[s]) for (t in ray) {
            val p = board[t]
            if (p != 0) { if (p == 3 * by || p == 5 * by) return true; break }
        }
        for (ray in ORTH_RAYS[s]) for (t in ray) {
            val p = board[t]
            if (p != 0) { if (p == 4 * by || p == 5 * by) return true; break }
        }
        return false
    }

    fun inCheck(): Boolean = isAttacked(kingSq(side), -side)

    fun pseudoMoves(capturesOnly: Boolean = false): ArrayList<Move> {
        val out = ArrayList<Move>(48)
        val us = side
        for (s in 0 until 64) {
            val p = board[s]
            if (p == 0 || P.color(p) != us) continue
            when (P.type(p)) {
                P.PAWN -> {
                    val dir = 8 * us
                    val startRank = if (us == 1) 1 else 6
                    val promoRank = if (us == 1) 7 else 0
                    val one = s + dir
                    if (one in 0..63 && board[one] == 0) {
                        if (rankOf(one) == promoRank) {
                            for (pp in intArrayOf(5, 4, 3, 2)) out += Move(s, one, pp)
                        } else if (!capturesOnly) {
                            out += Move(s, one)
                            val two = s + 2 * dir
                            if (rankOf(s) == startRank && board[two] == 0) out += Move(s, two)
                        }
                    }
                    for (df in intArrayOf(-1, 1)) {
                        val f = fileOf(s) + df
                        if (f !in 0..7) continue
                        val t = one + df
                        if (t !in 0..63) continue
                        val tp = board[t]
                        if ((tp != 0 && P.color(tp) == -us) || t == ep) {
                            if (rankOf(t) == promoRank) for (pp in intArrayOf(5, 4, 3, 2)) out += Move(s, t, pp)
                            else out += Move(s, t)
                        }
                    }
                }
                P.KNIGHT -> for (t in KNIGHT_T[s]) addIf(out, s, t, capturesOnly)
                P.KING -> {
                    for (t in KING_T[s]) addIf(out, s, t, capturesOnly)
                    if (!capturesOnly) castleMoves(out, s)
                }
                P.BISHOP -> slide(out, s, DIAG_RAYS[s], capturesOnly)
                P.ROOK -> slide(out, s, ORTH_RAYS[s], capturesOnly)
                P.QUEEN -> { slide(out, s, DIAG_RAYS[s], capturesOnly); slide(out, s, ORTH_RAYS[s], capturesOnly) }
            }
        }
        return out
    }

    private fun addIf(out: ArrayList<Move>, s: Int, t: Int, capturesOnly: Boolean) {
        val tp = board[t]
        if (tp == 0) { if (!capturesOnly) out += Move(s, t) }
        else if (P.color(tp) != side) out += Move(s, t)
    }

    private fun slide(out: ArrayList<Move>, s: Int, rays: Array<IntArray>, capturesOnly: Boolean) {
        for (ray in rays) for (t in ray) {
            val tp = board[t]
            if (tp == 0) { if (!capturesOnly) out += Move(s, t) }
            else { if (P.color(tp) != side) out += Move(s, t); break }
        }
    }

    private fun castleMoves(out: ArrayList<Move>, s: Int) {
        if (side == 1 && s == 4) {
            if (castling and 1 != 0 && board[5] == 0 && board[6] == 0 && board[7] == 4 &&
                !isAttacked(4, -1) && !isAttacked(5, -1) && !isAttacked(6, -1)) out += Move(4, 6)
            if (castling and 2 != 0 && board[3] == 0 && board[2] == 0 && board[1] == 0 && board[0] == 4 &&
                !isAttacked(4, -1) && !isAttacked(3, -1) && !isAttacked(2, -1)) out += Move(4, 2)
        } else if (side == -1 && s == 60) {
            if (castling and 4 != 0 && board[61] == 0 && board[62] == 0 && board[63] == -4 &&
                !isAttacked(60, 1) && !isAttacked(61, 1) && !isAttacked(62, 1)) out += Move(60, 62)
            if (castling and 8 != 0 && board[59] == 0 && board[58] == 0 && board[57] == 0 && board[56] == -4 &&
                !isAttacked(60, 1) && !isAttacked(59, 1) && !isAttacked(58, 1)) out += Move(60, 58)
        }
    }

    fun legalMoves(): List<Move> = pseudoMoves().filter { play(it).let { n -> !n.isAttacked(n.kingSq(side), -side) } }

    fun isLegal(m: Move): Boolean = legalMoves().contains(m)

    fun isCapture(m: Move): Boolean = board[m.to] != 0 || (P.type(board[m.from]) == P.PAWN && m.to == ep)

    /** Plays a (pseudo-)legal move and returns the new position. */
    fun play(m: Move): Position {
        val b = board.copyOf()
        val p = b[m.from]
        val type = P.type(p)
        val captured = b[m.to]
        var newEp = -1
        b[m.to] = if (m.promo != 0) m.promo * side else p
        b[m.from] = 0
        if (type == P.PAWN) {
            if (m.to == ep && captured == 0) b[m.to - 8 * side] = 0
            if (abs(m.to - m.from) == 16) {
                val epSq = (m.from + m.to) / 2
                // Only record ep square if an enemy pawn could actually capture (keeps FEN/repetition clean)
                val f = fileOf(m.to)
                val enemyPawn = -side
                if ((f > 0 && b[m.to - 1] == enemyPawn) || (f < 7 && b[m.to + 1] == enemyPawn)) newEp = epSq
            }
        } else if (type == P.KING && abs(m.to - m.from) == 2) {
            when (m.to) {
                6 -> { b[5] = b[7]; b[7] = 0 }
                2 -> { b[3] = b[0]; b[0] = 0 }
                62 -> { b[61] = b[63]; b[63] = 0 }
                58 -> { b[59] = b[56]; b[56] = 0 }
            }
        }
        var c = castling
        if (c != 0) {
            for (s in intArrayOf(m.from, m.to)) when (s) {
                4 -> c = c and 3.inv()
                7 -> c = c and 1.inv()
                0 -> c = c and 2.inv()
                60 -> c = c and 12.inv()
                63 -> c = c and 4.inv()
                56 -> c = c and 8.inv()
            }
        }
        val hm = if (type == P.PAWN || captured != 0) 0 else halfmove + 1
        val fm = if (side == P.BLACK) fullmove + 1 else fullmove
        return Position(b, -side, c, newEp, hm, fm)
    }

    fun fen(withCounters: Boolean = true): String {
        val sb = StringBuilder()
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0..7) {
                val p = board[sq(f, r)]
                if (p == 0) { empty++; continue }
                if (empty > 0) { sb.append(empty); empty = 0 }
                val l = P.letter(P.type(p))
                sb.append(if (p > 0) l else l.lowercaseChar())
            }
            if (empty > 0) sb.append(empty)
            if (r > 0) sb.append('/')
        }
        sb.append(if (side == 1) " w " else " b ")
        val cs = buildString {
            if (castling and 1 != 0) append('K'); if (castling and 2 != 0) append('Q')
            if (castling and 4 != 0) append('k'); if (castling and 8 != 0) append('q')
        }
        sb.append(cs.ifEmpty { "-" }).append(' ')
        sb.append(if (ep >= 0) sqName(ep) else "-")
        if (withCounters) sb.append(' ').append(halfmove).append(' ').append(fullmove)
        return sb.toString()
    }

    /** Key used for repetition detection. */
    fun repetitionKey(): String = fen(false)

    fun san(m: Move, legal: List<Move> = legalMoves()): String {
        val p = board[m.from]
        val type = P.type(p)
        val sb = StringBuilder()
        if (type == P.KING && abs(m.to - m.from) == 2) {
            sb.append(if (fileOf(m.to) == 6) "O-O" else "O-O-O")
        } else {
            val cap = isCapture(m)
            if (type == P.PAWN) {
                if (cap) sb.append('a' + fileOf(m.from)).append('x')
                sb.append(sqName(m.to))
                if (m.promo != 0) sb.append('=').append(P.letter(m.promo))
            } else {
                sb.append(P.letter(type))
                val others = legal.filter { it.to == m.to && it.from != m.from && board[it.from] == p }
                if (others.isNotEmpty()) {
                    val sameFile = others.any { fileOf(it.from) == fileOf(m.from) }
                    val sameRank = others.any { rankOf(it.from) == rankOf(m.from) }
                    if (!sameFile) sb.append('a' + fileOf(m.from))
                    else if (!sameRank) sb.append('1' + rankOf(m.from))
                    else sb.append(sqName(m.from))
                }
                if (cap) sb.append('x')
                sb.append(sqName(m.to))
            }
        }
        val next = play(m)
        if (next.inCheck()) sb.append(if (next.legalMoves().isEmpty()) '#' else '+')
        return sb.toString()
    }

    fun parseSan(sanIn: String): Move? {
        val legal = legalMoves()
        val clean = sanIn.trim().replace(Regex("[+#!?]"), "").replace("0-0-0", "O-O-O").replace("0-0", "O-O")
        Move.fromUci(clean)?.let { if (legal.contains(it)) return it }
        for (m in legal) {
            if (san(m, legal).replace(Regex("[+#]"), "") == clean) return m
        }
        // lenient: promotion without '='
        val alt = clean.replace(Regex("([a-h][18])([NBRQ])$"), "$1=$2")
        if (alt != clean) for (m in legal) if (san(m, legal).replace(Regex("[+#]"), "") == alt) return m
        return null
    }

    fun insufficientMaterial(): Boolean {
        var minors = 0
        val bishopsColor = HashSet<Int>()
        var knights = 0
        for (s in 0 until 64) {
            val t = P.type(board[s])
            when (t) {
                0, P.KING -> {}
                P.PAWN, P.ROOK, P.QUEEN -> return false
                P.KNIGHT -> { minors++; knights++ }
                P.BISHOP -> { minors++; bishopsColor += (fileOf(s) + rankOf(s)) % 2 }
            }
        }
        if (minors <= 1) return true
        if (knights == 0 && bishopsColor.size == 1) return true
        return false
    }

    fun piece(s: Int) = board[s]
}
