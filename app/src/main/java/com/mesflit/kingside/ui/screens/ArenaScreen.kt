package com.mesflit.kingside.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mesflit.kingside.R
import com.mesflit.kingside.chess.Outcome
import com.mesflit.kingside.data.Repository
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.ui.ArenaViewModel
import com.mesflit.kingside.ui.board.ChessBoard
import com.mesflit.kingside.ui.components.EvalBar
import com.mesflit.kingside.ui.components.SectionHeader
import com.mesflit.kingside.ui.components.SliderRow
import com.mesflit.kingside.ui.components.SwitchRow
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArenaScreen(vm: ArenaViewModel, repo: Repository, settings: Settings, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val engines by repo.engines.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var a by remember { mutableStateOf(ui.engineA ?: engines.firstOrNull()?.id) }
    var b by remember { mutableStateOf(ui.engineB ?: engines.getOrNull(1)?.id ?: engines.firstOrNull()?.id) }
    var games by remember { mutableStateOf(settings.arenaGames) }
    var moveMs by remember { mutableStateOf(settings.arenaMoveTimeMs) }
    var openings by remember { mutableStateOf(ui.useOpenings) }
    LaunchedEffect(a, b, games, moveMs, openings) { vm.configure(a, b, games, moveMs, openings) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mode_arena)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (ui.results.isNotEmpty()) IconButton(onClick = { share(ctx, vm.allPgn()) }) { Icon(Icons.Rounded.Share, stringResource(R.string.share_all_pgn)) }
                },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                ScoreCard(ui.nameA.ifEmpty { "A" }, ui.nameB.ifEmpty { "B" }, ui.winsA, ui.draws, ui.winsB, ui.elo())

                if (ui.running || ui.results.isNotEmpty()) {
                    val whiteName = if (ui.liveWhiteIsA) ui.nameA else ui.nameB
                    val blackName = if (ui.liveWhiteIsA) ui.nameB else ui.nameA
                    Text(
                        stringResource(R.string.game_n, ui.liveIndex + 1, ui.totalGames) + "  ·  ♙ $whiteName  vs  ♟ $blackName",
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    if (ui.running) LinearProgressIndicator(
                        progress = { (ui.results.size.toFloat() / ui.totalGames).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    EvalBar(ui.evalCp, ui.evalMate, false, Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    ChessBoard(
                        ui.live.current, ui.live.lastMove, ui.live.plies.size, flipped = false, interactive = false,
                        settings = settings, modifier = Modifier.padding(horizontal = 8.dp), onMove = {},
                    )
                }

                if (!ui.running) {
                    SectionHeader(stringResource(R.string.engine_a))
                    EnginePicker(engines, a) { a = it }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = { val t = a; a = b; b = t }) { Icon(Icons.Rounded.SwapHoriz, null) }
                    }
                    SectionHeader(stringResource(R.string.engine_b))
                    EnginePicker(engines, b) { b = it }
                    SectionHeader(stringResource(R.string.match_settings))
                    val gameOptions = listOf(2, 4, 6, 10, 20, 50, 100)
                    SliderRow(stringResource(R.string.games), gameOptions.indexOf(games).coerceAtLeast(0).toFloat(), 0f..(gameOptions.size - 1).toFloat(), gameOptions.size - 2, games.toString()) {
                        games = gameOptions[it.roundToInt()]
                    }
                    val times = listOf(50L, 100L, 250L, 500L, 1000L, 2000L, 5000L)
                    SliderRow(stringResource(R.string.move_time), times.indexOf(moveMs).coerceAtLeast(0).toFloat(), 0f..(times.size - 1).toFloat(), times.size - 2,
                        String.format(Locale.US, "%.2fs", moveMs / 1000.0)) { moveMs = times[it.roundToInt()] }
                    SwitchRow(stringResource(R.string.use_openings), openings, subtitle = stringResource(R.string.use_openings_desc)) { openings = it }
                    Text(stringResource(R.string.arena_tip), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
                ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }

                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                    if (ui.running) OutlinedButton(onClick = { vm.stop() }) { Icon(Icons.Rounded.Stop, null); Text("  " + stringResource(R.string.stop)) }
                    else Button(onClick = { vm.start() }, enabled = a != null && b != null, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null); Text("  " + stringResource(R.string.start_match))
                    }
                }

                if (ui.results.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.results))
                    ui.results.asReversed().forEach { r ->
                        val aWon = (r.result == Outcome.WHITE_WINS && r.whiteIsA) || (r.result == Outcome.BLACK_WINS && !r.whiteIsA)
                        val sym = when { r.result == Outcome.DRAW -> "½"; aWon -> "A"; else -> "B" }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("#${r.index}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline, modifier = Modifier.width(36.dp))
                            Text(
                                (if (r.whiteIsA) "${ui.nameA} – ${ui.nameB}" else "${ui.nameB} – ${ui.nameA}") + " · " + r.opening,
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            Text(reasonText(r.reason), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = RoundedCornerShape(6.dp), color = when (sym) {
                                "A" -> MaterialTheme.colorScheme.primaryContainer; "B" -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            }) { Text(sym, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ScoreCard(nameA: String, nameB: String, wa: Int, d: Int, wb: Int, elo: Pair<Double, Double>?) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nameA, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    "${fmt(wa + d * 0.5)} – ${fmt(wb + d * 0.5)}",
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                )
                Text(nameB, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            val total = (wa + d + wb).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(10.dp)) {
                if (wa > 0) Box(Modifier.weight(wa.toFloat()).height(10.dp).padding(end = 1.dp)) { Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(3.dp), modifier = Modifier.fillMaxSize()) {} }
                if (d > 0) Box(Modifier.weight(d.toFloat()).height(10.dp).padding(horizontal = 1.dp)) { Surface(color = MaterialTheme.colorScheme.outlineVariant, shape = RoundedCornerShape(3.dp), modifier = Modifier.fillMaxSize()) {} }
                if (wb > 0) Box(Modifier.weight(wb.toFloat()).height(10.dp).padding(start = 1.dp)) { Surface(color = MaterialTheme.colorScheme.tertiary, shape = RoundedCornerShape(3.dp), modifier = Modifier.fillMaxSize()) {} }
                if (wa + d + wb == 0) Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(3.dp), modifier = Modifier.fillMaxSize()) {}
            }
            Spacer(Modifier.height(6.dp))
            Row {
                Legend(MaterialTheme.colorScheme.primary, "${stringResource(R.string.wins)} $wa")
                Spacer(Modifier.width(12.dp))
                Legend(MaterialTheme.colorScheme.outlineVariant, "${stringResource(R.string.draws)} $d")
                Spacer(Modifier.width(12.dp))
                Legend(MaterialTheme.colorScheme.tertiary, "${stringResource(R.string.losses)} $wb")
                Spacer(Modifier.weight(1f))
                Text(
                    if (elo == null) "${stringResource(R.string.elo_diff)}: —"
                    else String.format(Locale.US, "%s: %+.0f ±%.0f", stringResource(R.string.elo_diff), elo.first, elo.second),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            @Suppress("UNUSED_VARIABLE") val unused = total
        }
    }
}

@Composable
private fun Legend(c: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = c, shape = RoundedCornerShape(2.dp), modifier = Modifier.size(8.dp)) {}
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

private fun fmt(x: Double) = if (x % 1.0 == 0.0) x.toInt().toString() else String.format(Locale.US, "%.1f", x)
