package com.mesflit.kingside.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

interface UciTransport {
    fun open(): BufferedReader
    fun write(line: String)
    fun close()
}

class ProcessTransport(private val path: String) : UciTransport {
    private var process: Process? = null
    private var out: OutputStream? = null

    override fun open(): BufferedReader {
        val f = File(path)
        if (!f.exists()) error("Engine binary not found: $path")
        val p = ProcessBuilder(path).redirectErrorStream(true).directory(f.parentFile).start()
        process = p
        out = p.outputStream
        return BufferedReader(InputStreamReader(p.inputStream))
    }

    override fun write(line: String) {
        val o = out ?: return
        try { synchronized(o) { o.write((line + "\n").toByteArray()); o.flush() } } catch (_: Exception) {}
    }

    override fun close() {
        try { write("quit") } catch (_: Exception) {}
        try { Thread.sleep(50) } catch (_: Exception) {}
        process?.destroy()
        process = null
    }
}

class SocketTransport(private val host: String, private val port: Int) : UciTransport {
    private var socket: Socket? = null
    private var out: OutputStream? = null

    override fun open(): BufferedReader {
        val s = Socket()
        s.connect(InetSocketAddress(host, port), 5000)
        s.tcpNoDelay = true
        socket = s
        out = s.getOutputStream()
        return BufferedReader(InputStreamReader(s.getInputStream()))
    }

    override fun write(line: String) {
        val o = out ?: return
        try { synchronized(o) { o.write((line + "\n").toByteArray()); o.flush() } } catch (_: Exception) {}
    }

    override fun close() {
        try { write("quit") } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        socket = null
    }
}

class UciEngine(
    private val config: EngineConfig,
    private val transport: UciTransport,
) : ChessEngine {
    private val lines = Channel<String>(Channel.UNLIMITED)
    private val mutex = Mutex()
    private val options = HashMap<String, String>() // lowercase name -> original name
    private var idName: String? = null
    @Volatile private var alive = false
    @Volatile private var pendingBestMove = false
    private var currentMultiPv = 1

    override val displayName: String get() = config.name

    val reportedName: String? get() = idName
    val optionNames: Collection<String> get() = options.values

    override suspend fun start(): String? = withContext(Dispatchers.IO) {
        try {
            val reader = transport.open()
            alive = true
            Thread({
                try {
                    while (true) {
                        val l = reader.readLine() ?: break
                        lines.trySend(l)
                    }
                } catch (_: Exception) {
                } finally {
                    alive = false
                    lines.trySend("__eof__")
                }
            }, "uci-${config.id}").apply { isDaemon = true }.start()

            transport.write("uci")
            val ok = withTimeoutOrNull(10_000) {
                while (true) {
                    val l = lines.receive()
                    if (l == "__eof__") return@withTimeoutOrNull false
                    when {
                        l.startsWith("id name ") -> idName = l.removePrefix("id name ").trim()
                        l.startsWith("option name ") -> {
                            val name = l.removePrefix("option name ").substringBefore(" type ").trim()
                            options[name.lowercase()] = name
                        }
                        l.trim() == "uciok" -> return@withTimeoutOrNull true
                    }
                }
                @Suppress("UNREACHABLE_CODE") false
            } ?: false
            if (!ok) { transport.close(); return@withContext "Engine did not answer the UCI handshake" }
            applyOptions()
            if (!isReady()) return@withContext "Engine did not become ready"
            null
        } catch (e: Exception) {
            alive = false
            e.message ?: e.javaClass.simpleName
        }
    }

    private fun setOption(name: String, value: String) {
        val real = options[name.lowercase()] ?: return
        transport.write("setoption name $real value $value")
    }

    private fun applyOptions() {
        val cores = Runtime.getRuntime().availableProcessors()
        setOption("Threads", config.threads.coerceIn(1, cores).toString())
        setOption("Hash", config.hashMb.coerceIn(1, 1024).toString())
        if (config.limitElo && options.containsKey("uci_limitstrength")) {
            setOption("UCI_LimitStrength", "true")
            setOption("UCI_Elo", config.elo.toString())
        } else {
            setOption("UCI_LimitStrength", "false")
            setOption("Skill Level", config.skill.coerceIn(0, 20).toString())
        }
        config.extraOptions.forEach { (k, v) ->
            val real = options[k.lowercase()] ?: k
            if (v.isEmpty()) transport.write("setoption name $real") else transport.write("setoption name $real value $v")
        }
    }


    private suspend fun isReady(): Boolean {
        transport.write("isready")
        return withTimeoutOrNull(15_000) {
            while (true) {
                val l = lines.receive()
                if (l == "__eof__") return@withTimeoutOrNull false
                if (l.trim() == "readyok") return@withTimeoutOrNull true
            }
            @Suppress("UNREACHABLE_CODE") false
        } ?: false
    }

    override suspend fun newGame() {
        mutex.withLock {
            transport.write("ucinewgame")
            isReady()
        }
    }

    override suspend fun search(
        startFen: String,
        moves: List<String>,
        limits: SearchLimits,
        onInfo: (EngineInfo) -> Unit,
    ): SearchResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!alive) return@withContext SearchResult(null, null)
            if (pendingBestMove) {
                // a previous search was cancelled: wait for its bestmove so it is not mistaken for ours
                transport.write("stop")
                withTimeoutOrNull(3000) {
                    while (true) { val l = lines.receive(); if (l.startsWith("bestmove") || l == "__eof__") break }
                }
                pendingBestMove = false
            }
            while (true) { val r = lines.tryReceive(); if (r.isFailure) break }
            val mpv = limits.multiPv ?: 1
            if (mpv != currentMultiPv && options.containsKey("multipv")) { setOption("MultiPV", mpv.toString()); currentMultiPv = mpv }
            val pos = if (startFen == com.mesflit.kingside.chess.Position.START_FEN) "position startpos" else "position fen $startFen"
            transport.write(if (moves.isEmpty()) pos else "$pos moves ${moves.joinToString(" ")}")
            transport.write(buildGo(limits))
            pendingBestMove = true
            var last: EngineInfo? = null
            while (true) {
                val l = lines.receive()
                if (l == "__eof__") { pendingBestMove = false; return@withContext SearchResult(null, last) }
                if (l.startsWith("info ") && l.contains(" pv ")) {
                    val info = parseInfo(l) ?: continue
                    if (info.multipv == 1) last = info
                    onInfo(info)
                } else if (l.startsWith("bestmove")) {
                    pendingBestMove = false
                    val parts = l.split(" ")
                    val bm = parts.getOrNull(1)?.takeIf { it != "(none)" && it != "0000" }
                    return@withContext SearchResult(bm, last)
                }
            }
            @Suppress("UNREACHABLE_CODE") SearchResult(null, last)
        }
    }

    private fun buildGo(l: SearchLimits): String = buildString {
        append("go")
        if (l.infinite) { append(" infinite"); return@buildString }
        l.wtime?.let { append(" wtime $it") }
        l.btime?.let { append(" btime $it") }
        l.winc?.let { append(" winc $it") }
        l.binc?.let { append(" binc $it") }
        l.depth?.let { if (it > 0) append(" depth $it") }
        l.nodes?.let { append(" nodes $it") }
        l.moveTimeMs?.let { append(" movetime $it") }
        if (length == 2) append(" movetime 1000")
    }

    override fun stop() { transport.write("stop") }

    override fun close() {
        alive = false
        transport.close()
    }

    companion object {
        fun parseInfo(line: String): EngineInfo? {
            val t = line.split(' ')
            var depth = 0; var mpv = 1; var cp: Int? = null; var mate: Int? = null
            var nodes = 0L; var nps = 0L; var pv = emptyList<String>()
            var i = 1
            while (i < t.size) {
                when (t[i]) {
                    "depth" -> { depth = t.getOrNull(i + 1)?.toIntOrNull() ?: 0; i++ }
                    "multipv" -> { mpv = t.getOrNull(i + 1)?.toIntOrNull() ?: 1; i++ }
                    "nodes" -> { nodes = t.getOrNull(i + 1)?.toLongOrNull() ?: 0; i++ }
                    "nps" -> { nps = t.getOrNull(i + 1)?.toLongOrNull() ?: 0; i++ }
                    "score" -> {
                        when (t.getOrNull(i + 1)) {
                            "cp" -> cp = t.getOrNull(i + 2)?.toIntOrNull()
                            "mate" -> mate = t.getOrNull(i + 2)?.toIntOrNull()
                        }
                        i += 2
                    }
                    "pv" -> { pv = t.subList(i + 1, t.size).filter { it.isNotBlank() }; i = t.size }
                }
                i++
            }
            if (pv.isEmpty()) return null
            return EngineInfo(depth, mpv, cp, mate, pv, nodes, nps)
        }
    }
}
