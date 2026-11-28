package com.mesflit.kingside.engine

import kotlinx.serialization.Serializable

data class SearchLimits(
    val moveTimeMs: Long? = null,
    val depth: Int? = null,
    val nodes: Long? = null,
    val wtime: Long? = null,
    val btime: Long? = null,
    val winc: Long? = null,
    val binc: Long? = null,
    val infinite: Boolean = false,
    val multiPv: Int? = null,
)

/** Score is from the side-to-move's point of view. */
data class EngineInfo(
    val depth: Int = 0,
    val multipv: Int = 1,
    val scoreCp: Int? = null,
    val mate: Int? = null,
    val pv: List<String> = emptyList(),
    val nodes: Long = 0,
    val nps: Long = 0,
)

data class SearchResult(val bestMove: String?, val info: EngineInfo?)

interface ChessEngine {
    val displayName: String
    /** Starts the engine. Returns an error message, or null on success. */
    suspend fun start(): String?
    suspend fun newGame()
    suspend fun search(
        startFen: String,
        moves: List<String>,
        limits: SearchLimits,
        onInfo: (EngineInfo) -> Unit = {},
    ): SearchResult
    fun stop()
    fun close()
}

@Serializable
enum class EngineKind { LITE, UCI_BUNDLED, UCI_NETWORK }

@Serializable
enum class LiteStyle { BALANCED, AGGRESSIVE, SOLID, CHAOTIC }

@Serializable
data class EngineConfig(
    val id: String,
    val name: String,
    val kind: EngineKind,
    /** File name inside nativeLibraryDir, e.g. libengine_stockfish.so */
    val libName: String? = null,
    val host: String = "",
    val port: Int = 0,
    /** 0..20, maps to "Skill Level" for UCI engines that support it. */
    val skill: Int = 20,
    val limitElo: Boolean = false,
    val elo: Int = 1500,
    val threads: Int = 1,
    val hashMb: Int = 64,
    val moveTimeMs: Long = 1000,
    /** 0 = no depth limit */
    val depth: Int = 0,
    val style: LiteStyle = LiteStyle.BALANCED,
    /** Extra UCI options: "Name" -> "value" */
    val extraOptions: Map<String, String> = emptyMap(),
    val builtIn: Boolean = false,
) {
    fun strengthLabel(): String = when {
        limitElo -> "Elo $elo"
        else -> "Lv ${skill}"
    }
}
