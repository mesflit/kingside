package com.mesflit.kingside.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mesflit.kingside.R
import com.mesflit.kingside.chess.Position
import com.mesflit.kingside.data.Repository
import com.mesflit.kingside.engine.EngineConfig
import com.mesflit.kingside.engine.EngineKind
import com.mesflit.kingside.engine.LiteStyle
import com.mesflit.kingside.engine.SearchLimits
import com.mesflit.kingside.engine.UciEngine
import com.mesflit.kingside.ui.components.ChipRow
import com.mesflit.kingside.ui.components.SectionHeader
import com.mesflit.kingside.ui.components.SliderRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnginesScreen(repo: Repository, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val engines by repo.engines.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.engines)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { onEdit("new") }, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text(stringResource(R.string.add_network_engine)) })
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                engines.forEach { e ->
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clickable { onEdit(e.id) }) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(42.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(when (e.kind) { EngineKind.UCI_BUNDLED -> "♛"; EngineKind.LITE -> "♞"; EngineKind.UCI_NETWORK -> "⇄" },
                                        style = MaterialTheme.typography.titleLarge, fontFamily = com.mesflit.kingside.ui.theme.ChessFont, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.titleMedium)
                                Text(kindLabel(e) + " · " + e.strengthLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp)) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.engines_info), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                Spacer(Modifier.height(88.dp))
            }
        }
    }
}

@Composable
private fun kindLabel(e: EngineConfig) = stringResource(
    when (e.kind) { EngineKind.LITE -> R.string.kind_lite; EngineKind.UCI_BUNDLED -> R.string.kind_bundled; EngineKind.UCI_NETWORK -> R.string.kind_network }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineEditScreen(repo: Repository, id: String, onBack: () -> Unit) {
    val engines by repo.engines.collectAsStateWithLifecycle()
    val existing = engines.firstOrNull { it.id == id }
    var cfg by remember(existing?.id) {
        mutableStateOf(existing ?: EngineConfig(id = "net_" + UUID.randomUUID().toString().take(8), name = "", kind = EngineKind.UCI_NETWORK, port = 4000))
    }
    var extra by remember(existing?.id) { mutableStateOf(cfg.extraOptions.entries.joinToString("\n") { "${it.key}=${it.value}" }) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val okFmt = stringResource(R.string.engine_ok)
    val failFmt = stringResource(R.string.engine_fail)
    val cores = Runtime.getRuntime().availableProcessors()

    fun parsedExtra(): Map<String, String> = extra.lines().mapNotNull { l ->
        val t = l.trim(); if (t.isEmpty()) null else t.substringBefore('=').trim() to t.substringAfter('=', "").trim()
    }.toMap()

    fun persist(c: EngineConfig) { cfg = c; if (existing != null) repo.saveEngine(c) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) stringResource(R.string.add_network_engine) else cfg.name) },
                navigationIcon = { IconButton(onClick = { if (existing != null) repo.saveEngine(cfg.copy(extraOptions = parsedExtra())); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (existing?.builtIn == true) IconButton(onClick = { repo.resetEngine(cfg.id); onBack() }) { Icon(Icons.Rounded.Restore, stringResource(R.string.reset)) }
                    if (existing != null && !existing.builtIn) IconButton(onClick = { repo.deleteEngine(cfg.id); onBack() }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (cfg.kind == EngineKind.UCI_NETWORK || !cfg.builtIn) {
                    OutlinedTextField(cfg.name, { persist(cfg.copy(name = it)) }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                }
                if (cfg.kind == EngineKind.UCI_NETWORK) {
                    Text(stringResource(R.string.network_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    Row(Modifier.padding(horizontal = 16.dp)) {
                        OutlinedTextField(cfg.host, { persist(cfg.copy(host = it.trim())) }, label = { Text(stringResource(R.string.host)) }, singleLine = true,
                            modifier = Modifier.weight(2f))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(if (cfg.port == 0) "" else cfg.port.toString(), { persist(cfg.copy(port = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0)) },
                            label = { Text(stringResource(R.string.port)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f))
                    }
                }
                SectionHeader(stringResource(R.string.strength))
                StrengthEditor(cfg) { persist(it) }
                if (cfg.kind == EngineKind.LITE) {
                    ChipRow(stringResource(R.string.style), LiteStyle.entries, cfg.style, label = {
                        stringResource(when (it) { LiteStyle.BALANCED -> R.string.style_balanced; LiteStyle.AGGRESSIVE -> R.string.style_aggressive; LiteStyle.SOLID -> R.string.style_solid; LiteStyle.CHAOTIC -> R.string.style_chaotic })
                    }) { persist(cfg.copy(style = it)) }
                }
                SliderRow(stringResource(R.string.depth_limit), cfg.depth.toFloat(), 0f..30f, 29, if (cfg.depth == 0) stringResource(R.string.none) else cfg.depth.toString()) {
                    persist(cfg.copy(depth = it.roundToInt()))
                }
                if (cfg.kind != EngineKind.LITE) {
                    SectionHeader(stringResource(R.string.performance))
                    SliderRow(stringResource(R.string.threads), cfg.threads.toFloat(), 1f..cores.toFloat(), (cores - 2).coerceAtLeast(0), cfg.threads.toString()) {
                        persist(cfg.copy(threads = it.roundToInt()))
                    }
                    val hashes = listOf(16, 32, 64, 128, 256, 512)
                    SliderRow(stringResource(R.string.hash), hashes.indexOf(cfg.hashMb).coerceAtLeast(0).toFloat(), 0f..(hashes.size - 1).toFloat(), hashes.size - 2, "${cfg.hashMb} MB") {
                        persist(cfg.copy(hashMb = hashes[it.roundToInt()]))
                    }
                    SectionHeader(stringResource(R.string.extra_options))
                    OutlinedTextField(extra, { extra = it }, placeholder = { Text(stringResource(R.string.extra_options_hint)) }, minLines = 3,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                }
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = !testing, onClick = {
                        testing = true; testResult = null
                        val c = cfg.copy(extraOptions = parsedExtra())
                        scope.launch {
                            val e = repo.createEngine(c)
                            val err = e.start()
                            testResult = if (err != null) String.format(failFmt, err) else {
                                val r = e.search(Position.START_FEN, emptyList(), SearchLimits(moveTimeMs = 500))
                                val name = (e as? UciEngine)?.reportedName ?: c.name
                                val opts = (e as? UciEngine)?.optionNames?.size ?: 0
                                String.format(okFmt, "$name · bestmove ${r.bestMove} · d${r.info?.depth ?: 0} · ${opts} options")
                            }
                            withContext(Dispatchers.IO) { e.close() }
                            testing = false
                        }
                    }) { Text(stringResource(R.string.test_engine)) }
                    if (existing == null) Button(
                        enabled = cfg.name.isNotBlank() && cfg.host.isNotBlank() && cfg.port > 0,
                        onClick = { repo.saveEngine(cfg.copy(extraOptions = parsedExtra())); onBack() },
                    ) { Text(stringResource(R.string.save)) }
                }
                testResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
