package com.mesflit.kingside.data

import kotlinx.serialization.Serializable

@Serializable enum class ThemeMode { SYSTEM, LIGHT, DARK }
@Serializable enum class BoardTheme { GREEN, WOOD, BLUE, GREY, PURPLE, CORAL, DYNAMIC }
@Serializable enum class PieceStyle { CLASSIC, OUTLINE, LETTERS }
@Serializable enum class AnimSpeed(val ms: Int) { OFF(0), FAST(120), NORMAL(220), SLOW(380) }
@Serializable enum class Notation { SAN, FIGURINE }
@Serializable enum class MoveInput { BOTH, TAP, DRAG }
@Serializable enum class CoordStyle { NONE, INSIDE, OUTSIDE }

@Serializable
data class TimeControl(val baseMin: Double = 0.0, val incSec: Int = 0) {
    val unlimited get() = baseMin <= 0.0
    val baseMs get() = (baseMin * 60_000).toLong()
    fun label(): String = if (unlimited) "∞" else {
        val m = if (baseMin < 1) "${(baseMin * 60).toInt()}s" else if (baseMin % 1.0 == 0.0) "${baseMin.toInt()}" else "$baseMin"
        "$m+$incSec"
    }

    companion object {
        val PRESETS = listOf(
            TimeControl(0.0, 0),
            TimeControl(1.0, 0), TimeControl(2.0, 1), TimeControl(3.0, 0), TimeControl(3.0, 2),
            TimeControl(5.0, 0), TimeControl(5.0, 3), TimeControl(10.0, 0), TimeControl(10.0, 5),
            TimeControl(15.0, 10), TimeControl(30.0, 0), TimeControl(60.0, 30),
        )
    }
}

@Serializable
data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val amoled: Boolean = false,
    val boardTheme: BoardTheme = BoardTheme.GREEN,
    val pieceStyle: PieceStyle = PieceStyle.CLASSIC,
    val coordinates: CoordStyle = CoordStyle.INSIDE,
    val showLegalMoves: Boolean = true,
    val highlightLastMove: Boolean = true,
    val highlightCheck: Boolean = true,
    val animation: AnimSpeed = AnimSpeed.NORMAL,
    val moveInput: MoveInput = MoveInput.BOTH,
    val autoQueen: Boolean = false,
    val confirmMove: Boolean = false,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val notation: Notation = Notation.FIGURINE,
    val showEvalBar: Boolean = true,
    val showCaptured: Boolean = true,
    val showClockTenths: Boolean = true,
    val lowTimeWarning: Boolean = true,
    val allowTakebacks: Boolean = true,
    val allowHints: Boolean = true,
    val autoFlipLocal: Boolean = false,
    val faceToFace: Boolean = false,
    val keepScreenOn: Boolean = true,
    val showBestArrow: Boolean = true,
    val multiPv: Int = 3,
    val analysisThreads: Int = 2,
    val analysisHashMb: Int = 64,
    val lastTimeControl: TimeControl = TimeControl(10.0, 0),
    val lastEngineId: String = "stockfish",
    val arenaMoveTimeMs: Long = 500,
    val arenaGames: Int = 10,
)
