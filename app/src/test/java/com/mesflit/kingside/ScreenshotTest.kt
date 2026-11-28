package com.mesflit.kingside

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.data.BoardTheme
import com.mesflit.kingside.data.PieceStyle
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.data.ThemeMode
import com.mesflit.kingside.ui.board.Arrow
import com.mesflit.kingside.ui.board.ChessBoard
import com.mesflit.kingside.ui.components.EvalBar
import com.mesflit.kingside.ui.components.MoveList
import com.mesflit.kingside.ui.components.PlayerStrip
import com.mesflit.kingside.ui.screens.HomeScreen
import com.mesflit.kingside.ui.theme.KingsideTheme
import com.mesflit.kingside.data.Notation
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun game(): Game {
        var g = Game()
        listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6", "Be3", "e5", "Nb3", "Be6", "f3", "Be7", "Qd2", "O-O", "O-O-O", "Nbd7", "g4", "b5", "g5", "Nh5")
            .forEach { g = g.playSan(it)!! }
        return g
    }

    @Composable
    private fun GameMock(s: Settings) {
        val g = game()
        KingsideTheme(s) {
            Surface(Modifier.fillMaxSize()) {
                Column {
                    EvalBar(45, null, false)
                    PlayerStrip("Stockfish 17.1 · Elo 1800", null, false, 182_000, false, true, listOf(1), 0, true)
                    ChessBoard(g.current, g.lastMove, g.plies.size, false, true, s, arrows = listOf(Arrow(46, 54, Color(0xFF1E88E5).copy(alpha = 0.8f)))) {}
                    PlayerStrip("You", null, true, 9_400, true, false, listOf(1, 1), 1, true)
                    MoveList(g.plies, true, 1, g.plies.size, Notation.FIGURINE, rememberLazyListState(), {})
                }
            }
        }
    }

    @Test fun gameLight() { rule.setContent { GameMock(Settings(themeMode = ThemeMode.LIGHT, dynamicColor = false)) }; rule.onRoot().captureRoboImage("/root/shots/game_light.png") }
    @Test fun gameDarkWood() { rule.setContent { GameMock(Settings(themeMode = ThemeMode.DARK, dynamicColor = false, boardTheme = BoardTheme.WOOD)) }; rule.onRoot().captureRoboImage("/root/shots/game_dark_wood.png") }
    @Test fun gameLetters() { rule.setContent { GameMock(Settings(themeMode = ThemeMode.DARK, dynamicColor = false, boardTheme = BoardTheme.BLUE, pieceStyle = PieceStyle.LETTERS)) }; rule.onRoot().captureRoboImage("/root/shots/game_letters.png") }
    @Test fun home() {
        rule.setContent { val s = Settings(themeMode = ThemeMode.LIGHT, dynamicColor = false); KingsideTheme(s) { Surface { HomeScreen(s) {} } } }
        rule.onRoot().captureRoboImage("/root/shots/home.png")
    }
}
