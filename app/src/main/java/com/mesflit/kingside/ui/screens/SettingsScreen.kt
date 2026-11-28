package com.mesflit.kingside.ui.screens

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.mesflit.kingside.BuildConfigLite
import com.mesflit.kingside.R
import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.data.AnimSpeed
import com.mesflit.kingside.data.BoardTheme
import com.mesflit.kingside.data.CoordStyle
import com.mesflit.kingside.data.MoveInput
import com.mesflit.kingside.data.Notation
import com.mesflit.kingside.data.PieceStyle
import com.mesflit.kingside.data.Repository
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.data.ThemeMode
import com.mesflit.kingside.ui.board.MiniBoard
import com.mesflit.kingside.ui.components.ChipRow
import com.mesflit.kingside.ui.components.SectionHeader
import com.mesflit.kingside.ui.components.Segmented
import com.mesflit.kingside.ui.components.SliderRow
import com.mesflit.kingside.ui.components.SwitchRow
import kotlin.math.roundToInt

private val LANGS = listOf("" to null, "en" to "English", "tr" to "Türkçe", "es" to "Español", "de" to "Deutsch", "ru" to "Русский")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(repo: Repository, settings: Settings, onBack: () -> Unit) {
    fun up(f: (Settings) -> Settings) = repo.updateSettings(f)
    val preview = remember {
        var g = Game(); listOf("d4", "d5", "c4", "e6", "Nc3", "Nf6", "Bg5", "Be7").forEach { g = g.playSan(it) ?: g }; g.current
    }
    var lang by remember { mutableStateOf(AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                // ---- Appearance
                SectionHeader(stringResource(R.string.appearance))
                Segmented(ThemeMode.entries, settings.themeMode, label = {
                    stringResource(when (it) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark })
                }, modifier = Modifier.padding(horizontal = 16.dp)) { v -> up { it.copy(themeMode = v) } }
                Spacer(Modifier.height(4.dp))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    SwitchRow(stringResource(R.string.dynamic_color), settings.dynamicColor, icon = Icons.Rounded.Palette) { v -> up { it.copy(dynamicColor = v) } }
                SwitchRow(stringResource(R.string.amoled), settings.amoled, icon = Icons.Rounded.DarkMode) { v -> up { it.copy(amoled = v) } }
                ChipRow(stringResource(R.string.language), LANGS.map { it.first }, lang, icon = Icons.Rounded.Language, label = { code ->
                    LANGS.first { it.first == code }.second ?: stringResource(R.string.lang_system)
                }) { code ->
                    lang = code
                    AppCompatDelegate.setApplicationLocales(if (code.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(code))
                }

                // ---- Board
                SectionHeader(stringResource(R.string.board))
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    MiniBoard(preview, settings, Modifier.size(120.dp))
                    Column(Modifier.weight(1f)) {
                        ChipRow(stringResource(R.string.board_theme), BoardTheme.entries, settings.boardTheme, label = { boardThemeName(it) }) { v -> up { it.copy(boardTheme = v) } }
                    }
                }
                ChipRow(stringResource(R.string.piece_style), PieceStyle.entries, settings.pieceStyle, label = {
                    stringResource(when (it) { PieceStyle.CLASSIC -> R.string.piece_classic; PieceStyle.OUTLINE -> R.string.piece_outline; PieceStyle.LETTERS -> R.string.piece_letters })
                }) { v -> up { it.copy(pieceStyle = v) } }
                ChipRow(stringResource(R.string.coordinates), CoordStyle.entries, settings.coordinates, icon = Icons.Rounded.GridOn, label = {
                    stringResource(when (it) { CoordStyle.NONE -> R.string.coord_none; CoordStyle.INSIDE -> R.string.coord_inside; CoordStyle.OUTSIDE -> R.string.coord_outside })
                }) { v -> up { it.copy(coordinates = v) } }
                ChipRow(stringResource(R.string.animation), AnimSpeed.entries, settings.animation, icon = Icons.Rounded.Animation, label = {
                    stringResource(when (it) { AnimSpeed.OFF -> R.string.anim_off; AnimSpeed.FAST -> R.string.anim_fast; AnimSpeed.NORMAL -> R.string.anim_normal; AnimSpeed.SLOW -> R.string.anim_slow })
                }) { v -> up { it.copy(animation = v) } }
                SwitchRow(stringResource(R.string.show_legal), settings.showLegalMoves) { v -> up { it.copy(showLegalMoves = v) } }
                SwitchRow(stringResource(R.string.highlight_last), settings.highlightLastMove) { v -> up { it.copy(highlightLastMove = v) } }
                SwitchRow(stringResource(R.string.highlight_check), settings.highlightCheck) { v -> up { it.copy(highlightCheck = v) } }

                // ---- Gameplay
                SectionHeader(stringResource(R.string.gameplay))
                ChipRow(stringResource(R.string.move_input), MoveInput.entries, settings.moveInput, icon = Icons.Rounded.TouchApp, label = {
                    stringResource(when (it) { MoveInput.BOTH -> R.string.input_both; MoveInput.TAP -> R.string.input_tap; MoveInput.DRAG -> R.string.input_drag })
                }) { v -> up { it.copy(moveInput = v) } }
                ChipRow(stringResource(R.string.notation), Notation.entries, settings.notation, label = {
                    stringResource(if (it == Notation.SAN) R.string.notation_san else R.string.notation_fig)
                }) { v -> up { it.copy(notation = v) } }
                SwitchRow(stringResource(R.string.auto_queen), settings.autoQueen) { v -> up { it.copy(autoQueen = v) } }
                SwitchRow(stringResource(R.string.allow_takebacks), settings.allowTakebacks) { v -> up { it.copy(allowTakebacks = v) } }
                SwitchRow(stringResource(R.string.allow_hints), settings.allowHints) { v -> up { it.copy(allowHints = v) } }
                SwitchRow(stringResource(R.string.show_captured), settings.showCaptured) { v -> up { it.copy(showCaptured = v) } }
                SwitchRow(stringResource(R.string.show_eval), settings.showEvalBar, subtitle = stringResource(R.string.show_eval_desc)) { v -> up { it.copy(showEvalBar = v) } }
                SwitchRow(stringResource(R.string.auto_flip), settings.autoFlipLocal) { v -> up { it.copy(autoFlipLocal = v) } }
                SwitchRow(stringResource(R.string.face_to_face), settings.faceToFace, subtitle = stringResource(R.string.face_to_face_desc)) { v -> up { it.copy(faceToFace = v) } }

                // ---- Clock
                SectionHeader(stringResource(R.string.clock))
                SwitchRow(stringResource(R.string.tenths), settings.showClockTenths, icon = Icons.Rounded.Timer) { v -> up { it.copy(showClockTenths = v) } }
                SwitchRow(stringResource(R.string.low_time), settings.lowTimeWarning) { v -> up { it.copy(lowTimeWarning = v) } }

                // ---- Sound
                SectionHeader(stringResource(R.string.sound_haptics))
                SwitchRow(stringResource(R.string.sound), settings.sound, icon = Icons.Rounded.VolumeUp) { v -> up { it.copy(sound = v) } }
                SwitchRow(stringResource(R.string.haptics), settings.haptics, icon = Icons.Rounded.Vibration) { v -> up { it.copy(haptics = v) } }
                SwitchRow(stringResource(R.string.screen_on), settings.keepScreenOn, icon = Icons.Rounded.LightMode) { v -> up { it.copy(keepScreenOn = v) } }

                // ---- Analysis
                SectionHeader(stringResource(R.string.analysis_section))
                SwitchRow(stringResource(R.string.best_arrow), settings.showBestArrow, icon = Icons.Rounded.AutoAwesome) { v -> up { it.copy(showBestArrow = v) } }
                SliderRow(stringResource(R.string.multipv), settings.multiPv.toFloat(), 1f..5f, 3, settings.multiPv.toString()) { v -> up { it.copy(multiPv = v.roundToInt()) } }
                val cores = Runtime.getRuntime().availableProcessors()
                SliderRow(stringResource(R.string.analysis_threads), settings.analysisThreads.toFloat(), 1f..cores.toFloat(), (cores - 2).coerceAtLeast(0), settings.analysisThreads.toString()) { v ->
                    up { it.copy(analysisThreads = v.roundToInt()) }
                }

                // ---- About
                SectionHeader(stringResource(R.string.about))
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Brightness4, null, tint = MaterialTheme.colorScheme.primary)
                    Text("  Kingside ${BuildConfigLite.VERSION} · com.mesflit.kingside", style = MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp))
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun boardThemeName(t: BoardTheme) = stringResource(
    when (t) {
        BoardTheme.GREEN -> R.string.board_green; BoardTheme.WOOD -> R.string.board_wood; BoardTheme.BLUE -> R.string.board_blue
        BoardTheme.GREY -> R.string.board_grey; BoardTheme.PURPLE -> R.string.board_purple; BoardTheme.CORAL -> R.string.board_coral
        BoardTheme.DYNAMIC -> R.string.board_dynamic
    }
)
