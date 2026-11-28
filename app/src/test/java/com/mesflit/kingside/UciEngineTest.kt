package com.mesflit.kingside

import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.chess.Position
import com.mesflit.kingside.engine.EngineConfig
import com.mesflit.kingside.engine.EngineKind
import com.mesflit.kingside.engine.LiteEngine
import com.mesflit.kingside.engine.ProcessTransport
import com.mesflit.kingside.engine.SearchLimits
import com.mesflit.kingside.engine.UciEngine
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class UciEngineTest {
    private val sf = System.getenv("SF_PATH") ?: ""

    @Test fun stockfishHandshakeAndSearch() = runBlocking {
        assumeTrue(File(sf).exists())
        val cfg = EngineConfig("sf", "SF", EngineKind.UCI_BUNDLED, skill = 20)
        val e = UciEngine(cfg, ProcessTransport(sf))
        val err = e.start()
        assertTrue("start error: $err", err == null)
        println("id: ${e.reportedName}, options: ${e.optionNames.size}")
        val r = e.search(Position.START_FEN, listOf("e2e4", "e7e5"), SearchLimits(moveTimeMs = 300))
        println("bestmove ${r.bestMove} info ${r.info}")
        assertNotNull(r.bestMove)
        // multipv + cancellation: start a long search, cancel it, then make sure the next result is ours
        var lines = 0
        val job = launch { e.search(Position.START_FEN, emptyList(), SearchLimits(moveTimeMs = 10_000, multiPv = 3)) { if (it.multipv > 1) lines++ } }
        delay(400); e.stop(); job.cancel()
        val fen = "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"
        val r2 = e.search(fen, emptyList(), SearchLimits(moveTimeMs = 300))
        println("mate-in-1 bestmove ${r2.bestMove} mate ${r2.info?.mate} (multipv lines seen: $lines)")
        assertTrue(r2.bestMove == "a1a8")
        e.close()
    }

    @Test fun arenaStyleGameLiteVsStockfish() = runBlocking {
        assumeTrue(File(sf).exists())
        val sfE = UciEngine(EngineConfig("sf", "SF", EngineKind.UCI_BUNDLED, limitElo = true, elo = 1400), ProcessTransport(sf))
        assertTrue(sfE.start() == null)
        val lite = LiteEngine(EngineConfig("lite", "Lite", EngineKind.LITE, skill = 20))
        var g = Game()
        while (!g.result.isOver && g.plies.size < 300) {
            val eng = if (g.plies.size % 2 == 0) lite else sfE
            val r = eng.search(g.startFen, g.uciMoves, SearchLimits(moveTimeMs = 60))
            g = g.playUci(r.bestMove ?: break) ?: error("illegal move ${r.bestMove}")
        }
        println("Lite(w) vs SF1400: ${g.result} after ${g.plies.size} plies")
        println(g.toPgn("Lite", "SF1400").take(400))
        sfE.close()
    }
}
