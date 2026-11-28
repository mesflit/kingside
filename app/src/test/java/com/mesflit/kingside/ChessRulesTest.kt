package com.mesflit.kingside

import com.mesflit.kingside.chess.EndReason
import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.chess.Position
import com.mesflit.kingside.engine.LiteSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesTest {
    private fun perft(p: Position, d: Int): Long {
        if (d == 0) return 1
        val moves = p.legalMoves()
        if (d == 1) return moves.size.toLong()
        var n = 0L
        for (m in moves) n += perft(p.play(m), d - 1)
        return n
    }

    @Test fun perftStart() {
        val p = Position.start()
        assertEquals(20L, perft(p, 1))
        assertEquals(400L, perft(p, 2))
        assertEquals(8902L, perft(p, 3))
        assertEquals(197281L, perft(p, 4))
    }

    @Test fun perftKiwipete() {
        val p = Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")!!
        assertEquals(48L, perft(p, 1))
        assertEquals(2039L, perft(p, 2))
        assertEquals(97862L, perft(p, 3))
    }

    @Test fun perftPos3() {
        val p = Position.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1")!!
        assertEquals(14L, perft(p, 1))
        assertEquals(191L, perft(p, 2))
        assertEquals(2812L, perft(p, 3))
        assertEquals(43238L, perft(p, 4))
    }

    @Test fun perftPos4() {
        val p = Position.fromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1")!!
        assertEquals(6L, perft(p, 1))
        assertEquals(264L, perft(p, 2))
        assertEquals(9467L, perft(p, 3))
    }

    @Test fun perftPos5() {
        val p = Position.fromFen("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8")!!
        assertEquals(44L, perft(p, 1))
        assertEquals(1486L, perft(p, 2))
        assertEquals(62379L, perft(p, 3))
    }

    @Test fun scholarsMate() {
        var g = Game()
        for (s in listOf("e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "Qxf7#")) g = g.playSan(s)!!
        assertEquals(EndReason.CHECKMATE, g.result.reason)
        assertEquals("Qxf7#", g.plies.last().san)
    }

    @Test fun pgnRoundTrip() {
        var g = Game()
        for (s in listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6")) g = g.playSan(s)!!
        val pgn = g.toPgn("A", "B")
        val back = Game.fromPgn(pgn)
        assertNotNull(back)
        assertEquals(g.current.fen(), back!!.current.fen())
    }

    @Test fun liteEngineFindsMate() {
        val p = Position.fromFen("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1")!!
        val r = LiteSearch(p, emptyList()).search(maxDepth = 3, timeMs = 3000) { }
        assertEquals("a1a8", r.best?.uci())
        assertTrue(r.mate != null && r.mate!! > 0)
    }
}
