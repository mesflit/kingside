package com.mesflit.kingside.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mesflit.kingside.R
import com.mesflit.kingside.data.Repository
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.data.TimeControl
import com.mesflit.kingside.engine.EngineConfig
import com.mesflit.kingside.engine.EngineKind
import com.mesflit.kingside.ui.GameSetup
import com.mesflit.kingside.ui.Mode
import com.mesflit.kingside.ui.PlayerSide
import com.mesflit.kingside.ui.components.SectionHeader
import com.mesflit.kingside.ui.components.Segmented
import com.mesflit.kingside.ui.components.SliderRow
import com.mesflit.kingside.ui.components.SwitchRow
import kotlin.math.roundToInt

private enum class ColorChoice { WHITE, RANDOM, BLACK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(repo: Repository, settings: Settings, mode: Mode, onBack: () -> Unit, onStart: (GameSetup) -> Unit) {
    val engines by repo.engines.collectAsStateWithLifecycle()
    var engineId by rememberSaveable { mutableStateOf(settings.lastEngineId.takeIf { id -> engines.any { it.id == id } } ?: engines.first().id) }
    val engine = engines.firstOrNull { it.id == engineId } ?: engines.first()
    var color by rememberSaveable { mutableStateOf(ColorChoice.WHITE) }
    var tc by remember { mutableStateOf(settings.lastTimeControl) }
    val defaultWhite = stringResource(R.string.white)
    val defaultBlack = stringResource(R.string.black)
    var p1 by rememberSaveable { mutableStateOf("") }
    var p2 by rememberSaveable { mutableStateOf("") }
    val you = stringResource(R.string.you)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (mode == Mode.VS_AI) R.string.mode_vs_ai else R.string.mode_local)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
                Button(
                    onClick = {
                        repo.updateSettings { it.copy(lastTimeControl = tc, lastEngineId = engineId) }
                        val setup = if (mode == Mode.VS_AI) {
                            val humanWhite = when (color) {
                                ColorChoice.WHITE -> true; ColorChoice.BLACK -> false; ColorChoice.RANDOM -> Math.random() < 0.5
                            }
                            val ai = PlayerSide(false, engine.id, "${engine.name} · ${engine.strengthLabel()}")
                            val human = PlayerSide(true, null, you)
                            GameSetup(Mode.VS_AI, if (humanWhite) human else ai, if (humanWhite) ai else human, tc)
                        } else GameSetup(
                            Mode.LOCAL, PlayerSide(true, null, p1.ifBlank { defaultWhite }), PlayerSide(true, null, p2.ifBlank { defaultBlack }), tc,
                        )
                        onStart(setup)
                    },
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Text("  " + stringResource(R.string.start))
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (mode == Mode.VS_AI) {
                    SectionHeader(stringResource(R.string.opponent))
                    EnginePicker(engines, engineId) { engineId = it }
                    StrengthEditor(engine) { repo.saveEngine(it) }
                    SectionHeader(stringResource(R.string.play_as))
                    Segmented(
                        ColorChoice.entries, color,
                        label = { stringResource(when (it) { ColorChoice.WHITE -> R.string.white; ColorChoice.RANDOM -> R.string.random; ColorChoice.BLACK -> R.string.black }) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) { color = it }
                } else {
                    SectionHeader(stringResource(R.string.players))
                    OutlinedTextField(p1, { p1 = it }, label = { Text(defaultWhite) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(p2, { p2 = it }, label = { Text(defaultBlack) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    Spacer(Modifier.height(4.dp))
                    SwitchRow(stringResource(R.string.auto_flip), settings.autoFlipLocal) { v -> repo.updateSettings { it.copy(autoFlipLocal = v) } }
                    SwitchRow(stringResource(R.string.face_to_face), settings.faceToFace, subtitle = stringResource(R.string.face_to_face_desc)) { v ->
                        repo.updateSettings { it.copy(faceToFace = v) }
                    }
                }
                SectionHeader(stringResource(R.string.time_control))
                TimeControlPicker(tc) { tc = it }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnginePicker(engines: List<EngineConfig>, selected: String?, onSelect: (String) -> Unit) {
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        engines.forEach { e ->
            FilterChip(
                selected = e.id == selected, onClick = { onSelect(e.id) },
                label = { Text(e.name) },
                leadingIcon = {
                    Text(fontFamily = com.mesflit.kingside.ui.theme.ChessFont, text = when (e.kind) { EngineKind.UCI_BUNDLED -> "♛"; EngineKind.LITE -> "♞"; EngineKind.UCI_NETWORK -> "⇄" })
                },
            )
        }
    }
}

/** Compact strength editor for an engine; persisted immediately. */
@Composable
fun StrengthEditor(engine: EngineConfig, onChange: (EngineConfig) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            val supportsElo = engine.kind != EngineKind.LITE
            if (supportsElo) {
                SwitchRow(stringResource(R.string.limit_elo), engine.limitElo) { onChange(engine.copy(limitElo = it)) }
            }
            if (supportsElo && engine.limitElo) {
                SliderRow(stringResource(R.string.elo), engine.elo.toFloat(), 1320f..3190f, 0, engine.elo.toString()) {
                    onChange(engine.copy(elo = (it / 10).roundToInt() * 10))
                }
            } else {
                SliderRow(stringResource(R.string.skill_level), engine.skill.toFloat(), 0f..20f, 19, "${engine.skill} / 20 · ${levelName(engine.skill)}") {
                    onChange(engine.copy(skill = it.roundToInt()))
                }
            }
            val times = listOf(100L, 250L, 500L, 1000L, 2000L, 5000L)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.move_time), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.move_time_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    times.forEach { t ->
                        FilterChip(selected = engine.moveTimeMs == t, onClick = { onChange(engine.copy(moveTimeMs = t)) },
                            label = { Text(if (t < 1000) "${t / 1000.0}s" else "${t / 1000}s") })
                    }
                }
            }
        }
    }
}

@Composable
fun levelName(skill: Int): String = stringResource(
    when {
        skill <= 3 -> R.string.level_beginner
        skill <= 7 -> R.string.level_casual
        skill <= 11 -> R.string.level_intermediate
        skill <= 15 -> R.string.level_advanced
        skill <= 18 -> R.string.level_expert
        else -> R.string.level_master
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeControlPicker(tc: TimeControl, onChange: (TimeControl) -> Unit) {
    var custom by remember { mutableStateOf(tc !in TimeControl.PRESETS) }
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TimeControl.PRESETS.forEach { p ->
            FilterChip(
                selected = !custom && p == tc, onClick = { custom = false; onChange(p) },
                label = { Text(if (p.unlimited) stringResource(R.string.unlimited) else p.label()) },
            )
        }
        FilterChip(selected = custom, onClick = { custom = true; if (tc.unlimited) onChange(TimeControl(10.0, 0)) }, label = { Text(stringResource(R.string.custom)) })
    }
    if (custom) {
        val mins = listOf(0.25, 0.5, 1.0, 2.0, 3.0, 5.0, 7.0, 10.0, 15.0, 20.0, 25.0, 30.0, 45.0, 60.0, 90.0, 120.0, 180.0)
        val idx = mins.indexOfFirst { it >= tc.baseMin }.coerceAtLeast(0)
        SliderRow(stringResource(R.string.minutes), idx.toFloat(), 0f..(mins.size - 1).toFloat(), mins.size - 2, TimeControl(mins[idx], 0).label().substringBefore("+")) {
            onChange(tc.copy(baseMin = mins[it.roundToInt()]))
        }
        SliderRow(stringResource(R.string.increment), tc.incSec.toFloat(), 0f..60f, 59, "${tc.incSec}s") {
            onChange(tc.copy(incSec = it.roundToInt()))
        }
    }
}
