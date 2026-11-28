package com.mesflit.kingside.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mesflit.kingside.R
import com.mesflit.kingside.chess.EndReason
import com.mesflit.kingside.chess.Game
import com.mesflit.kingside.chess.Outcome
import com.mesflit.kingside.chess.P
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.ui.GameUi
import com.mesflit.kingside.ui.GameViewModel
import com.mesflit.kingside.ui.Mode
import com.mesflit.kingside.ui.board.Arrow
import com.mesflit.kingside.ui.board.ChessBoard
import com.mesflit.kingside.ui.components.EvalBar
import com.mesflit.kingside.ui.components.MoveList
import com.mesflit.kingside.ui.components.PlayerStrip
import com.mesflit.kingside.ui.components.capturedBy
import com.mesflit.kingside.ui.components.formatEval
import com.mesflit.kingside.ui.components.materialOf
import com.mesflit.kingside.ui.theme.boardColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    vm: GameViewModel,
    settings: Settings,
    onBack: () -> Unit,
    onNewGame: (Mode) -> Unit,
    onAnalyze: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val setup = ui.setup
    val mode = setup?.mode ?: Mode.ANALYSIS
    var menu by remember { mutableStateOf(false) }
    var confirmResign by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var dismissedEvent by remember { mutableLongStateOf(-1L) }
    val over = ui.game.result.isOver
    val showResult = over && mode != Mode.ANALYSIS && dismissedEvent != ui.lastEvent

    BackHandler { onBack() }

    LaunchedEffect(ui.engineError) {
        ui.engineError?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.clearError() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(when (mode) { Mode.VS_AI -> R.string.mode_vs_ai; Mode.LOCAL -> R.string.mode_local; Mode.ANALYSIS -> R.string.mode_analysis }),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { vm.flip() }) { Icon(Icons.Rounded.SwapVert, stringResource(R.string.flip)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
                        DropdownMenu(menu, { menu = false }) {
                            MenuItem(Icons.Rounded.Share, stringResource(R.string.share_pgn)) { menu = false; share(ctx, vm.pgn()) }
                            MenuItem(Icons.Rounded.ContentCopy, stringResource(R.string.copy_pgn)) { menu = false; copy(ctx, vm.pgn()) }
                            MenuItem(Icons.Rounded.ContentCopy, stringResource(R.string.copy_fen)) { menu = false; copy(ctx, vm.fen()) }
                            if (mode == Mode.ANALYSIS) {
                                MenuItem(Icons.Rounded.UploadFile, stringResource(R.string.import_pgn)) { menu = false; showImport = true }
                                MenuItem(Icons.Rounded.Refresh, stringResource(R.string.reset_board)) { menu = false; onNewGame(Mode.ANALYSIS) }
                            } else {
                                MenuItem(Icons.Rounded.Troubleshoot, stringResource(R.string.analyze)) { menu = false; vm.loadForAnalysis(ui.game); onAnalyze() }
                                MenuItem(Icons.Rounded.Refresh, stringResource(R.string.new_game)) { menu = false; onNewGame(mode) }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { pad ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(pad)) {
            val landscape = maxWidth > maxHeight * 1.15f
            val boxH = maxHeight
            if (landscape) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxHeight().widthIn(max = boxH).padding(4.dp), verticalArrangement = Arrangement.Center) {
                        BoardArea(vm, ui, settings, mode, withStrips = false)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Panel(vm, ui, settings, mode, landscape = true, onResign = { confirmResign = true })
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    BoardArea(vm, ui, settings, mode, withStrips = true)
                    Panel(vm, ui, settings, mode, landscape = false, onResign = { confirmResign = true })
                }
            }
        }
    }

    if (confirmResign) {
        AlertDialog(
            onDismissRequest = { confirmResign = false },
            title = { Text(stringResource(R.string.confirm_resign)) },
            confirmButton = { TextButton({ confirmResign = false; vm.resign() }) { Text(stringResource(R.string.resign)) } },
            dismissButton = { TextButton({ confirmResign = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (showResult) {
        val r = ui.game.result
        AlertDialog(
            onDismissRequest = { dismissedEvent = ui.lastEvent },
            title = {
                Text(stringResource(when (r.outcome) {
                    Outcome.WHITE_WINS -> R.string.result_white_wins; Outcome.BLACK_WINS -> R.string.result_black_wins; else -> R.string.result_draw
                }), fontWeight = FontWeight.Bold)
            },
            text = { Text(reasonText(r.reason) + "  ·  " + r.pgnTag()) },
            confirmButton = { TextButton({ dismissedEvent = ui.lastEvent; setup?.let { vm.start(it) } }) { Text(stringResource(R.string.rematch)) } },
            dismissButton = {
                Row {
                    TextButton({ dismissedEvent = ui.lastEvent; vm.loadForAnalysis(ui.game); onAnalyze() }) { Text(stringResource(R.string.analyze)) }
                    TextButton({ dismissedEvent = ui.lastEvent }) { Text(stringResource(R.string.close)) }
                }
            },
        )
    }

    if (showImport) ImportDialog(onDismiss = { showImport = false }) { g -> showImport = false; vm.loadForAnalysis(g) }
}

@Composable
private fun BoardArea(vm: GameViewModel, ui: GameUi, settings: Settings, mode: Mode, withStrips: Boolean) {
    val flipped = ui.flipped
    val topColor = if (flipped) P.WHITE else P.BLACK
    val bottomColor = -topColor
    val colors = boardColors(settings.boardTheme, MaterialTheme.colorScheme)
    if (settings.showEvalBar || mode == Mode.ANALYSIS) {
        EvalBar(ui.evalCp, ui.evalMate, flipped, Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
    if (withStrips) Strip(ui, settings, topColor, rotated = mode == Mode.LOCAL && settings.faceToFace)
    val arrows = buildList {
        ui.hint?.let { add(Arrow(it.from, it.to, colors.hintArrow)) }
        if (mode == Mode.ANALYSIS && settings.showBestArrow) {
            ui.lines.drop(1).take(2).forEach { l -> l.firstMove?.let { add(Arrow(it.from, it.to, colors.arrow.copy(alpha = 0.35f), 0.12f)) } }
            ui.lines.firstOrNull()?.firstMove?.let { add(Arrow(it.from, it.to, colors.arrow)) }
        }
    }
    val interactive = when (mode) {
        Mode.ANALYSIS -> true
        else -> ui.live && ui.humanToMove && !ui.game.result.isOver
    }
    ChessBoard(
        position = ui.shownPosition, lastMove = ui.shownLastMove, plyKey = ui.viewPly,
        flipped = flipped, interactive = interactive, settings = settings, arrows = arrows,
        onMove = vm::userMove,
    )
    if (withStrips) Strip(ui, settings, bottomColor, rotated = false)
}

@Composable
private fun Strip(ui: GameUi, settings: Settings, color: Int, rotated: Boolean) {
    val side = ui.sideFor(color)
    val tc = ui.setup?.tc
    val plies = ui.game.plies.take(ui.viewPly)
    val mine = capturedBy(plies, color)
    val theirs = capturedBy(plies, -color)
    val diff = materialOf(mine) - materialOf(theirs)
    val toMove = ui.game.current.side == color && !ui.game.result.isOver
    PlayerStrip(
        name = side?.name ?: stringResource(if (color == P.WHITE) R.string.white else R.string.black),
        subtitle = null,
        isWhite = color == P.WHITE,
        clockMs = if (tc == null || tc.unlimited) null else if (color == P.WHITE) ui.whiteMs else ui.blackMs,
        active = toMove && ui.game.plies.isNotEmpty(),
        thinking = toMove && ui.thinking && side?.human == false,
        captured = if (settings.showCaptured) mine else emptyList(),
        materialDiff = if (settings.showCaptured) diff else 0,
        showTenths = settings.showClockTenths,
        modifier = if (rotated) Modifier.rotate(180f) else Modifier,
    )
}

@Composable
private fun ColumnScope.Panel(vm: GameViewModel, ui: GameUi, settings: Settings, mode: Mode, landscape: Boolean, onResign: () -> Unit) {
    val listState = rememberLazyListState()
    if (landscape) {
        val flipped = ui.flipped
        Strip(ui, settings, if (flipped) P.WHITE else P.BLACK, rotated = false)
        Strip(ui, settings, if (flipped) P.BLACK else P.WHITE, rotated = false)
    }
    val first = ui.game.positions.first()
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        MoveList(
            ui.game.plies, first.side == P.WHITE, first.fullmove, ui.viewPly, settings.notation, listState,
            onSelect = { vm.goTo(it) },
        )
    }
    if (mode == Mode.ANALYSIS) {
        AnalysisLines(ui, Modifier.weight(1f))
    } else {
        Spacer(Modifier.weight(1f))
        if (ui.game.result.isOver) {
            Text(
                stringResource(when (ui.game.result.outcome) {
                    Outcome.WHITE_WINS -> R.string.result_white_wins; Outcome.BLACK_WINS -> R.string.result_black_wins; else -> R.string.result_draw
                }) + " · " + reasonText(ui.game.result.reason),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().padding(8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
    HorizontalDivider()
    ActionBar(vm, ui, settings, mode, onResign)
}

@Composable
private fun AnalysisLines(ui: GameUi, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(stringResource(R.string.analysis_lines), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (ui.evalDepth > 0) Text("${stringResource(R.string.depth)} ${ui.evalDepth}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
        }
        if (ui.analyzing && ui.lines.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth().padding(4.dp))
        ui.lines.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                val white = (l.mate ?: 0) > 0 || (l.mate == null && (l.scoreCp ?: 0) >= 0)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (white) Color(0xFFF2F2F2) else Color(0xFF333333),
                    modifier = Modifier.width(54.dp),
                ) {
                    Text(formatEval(l.scoreCp, l.mate), color = if (white) Color(0xFF222222) else Color(0xFFF2F2F2),
                        fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                Spacer(Modifier.width(8.dp))
                Text(l.san, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        if (ui.shownPosition.legalMoves().isEmpty()) {
            Text(stringResource(if (ui.shownPosition.inCheck()) R.string.reason_checkmate_full else R.string.reason_stalemate),
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun ActionBar(vm: GameViewModel, ui: GameUi, settings: Settings, mode: Mode, onResign: () -> Unit) {
    val ctx = LocalContext.current
    val declined = stringResource(R.string.draw_declined)
    val over = ui.game.result.isOver
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mode == Mode.ANALYSIS) {
            BarButton(Icons.Rounded.SkipPrevious, stringResource(R.string.first)) { vm.goTo(0) }
            BarButton(Icons.Rounded.ChevronLeft, stringResource(R.string.back)) { vm.goTo(ui.viewPly - 1) }
            BarButton(Icons.Rounded.ChevronRight, stringResource(R.string.forward)) { vm.goTo(ui.viewPly + 1) }
            BarButton(Icons.Rounded.SkipNext, stringResource(R.string.last)) { vm.goTo(ui.game.plies.size) }
        } else {
            if (settings.allowTakebacks || mode == Mode.LOCAL)
                BarButton(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo), enabled = !over && ui.game.plies.isNotEmpty()) { vm.takeback() }
            if (settings.allowHints && mode == Mode.VS_AI)
                BarButton(Icons.Rounded.Lightbulb, stringResource(R.string.hint), enabled = !over && ui.humanToMove && ui.live) { vm.hint() }
            BarButton(Icons.Rounded.ChevronLeft, stringResource(R.string.back), enabled = ui.viewPly > 0) { vm.goTo(ui.viewPly - 1) }
            BarButton(Icons.Rounded.ChevronRight, stringResource(R.string.forward), enabled = !ui.live) { vm.goTo(ui.viewPly + 1) }
            BarButton(Icons.Rounded.Handshake, stringResource(R.string.offer_draw), enabled = !over) {
                if (!vm.offerDraw()) Toast.makeText(ctx, declined, Toast.LENGTH_SHORT).show()
            }
            BarButton(Icons.Rounded.Flag, stringResource(R.string.resign), enabled = !over) { onResign() }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp).heightIn(min = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        Icon(icon, label, tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun MenuItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@Composable
fun reasonText(r: EndReason): String = stringResource(
    when (r) {
        EndReason.CHECKMATE -> R.string.reason_checkmate
        EndReason.RESIGNATION -> R.string.reason_resignation
        EndReason.TIMEOUT -> R.string.reason_timeout
        EndReason.STALEMATE -> R.string.reason_stalemate
        EndReason.REPETITION -> R.string.reason_repetition
        EndReason.FIFTY_MOVES -> R.string.reason_fifty
        EndReason.INSUFFICIENT_MATERIAL -> R.string.reason_insufficient
        EndReason.AGREEMENT -> R.string.reason_agreement
        EndReason.ADJUDICATION -> R.string.reason_adjudication
        else -> R.string.game_over
    }
)

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onGame: (Game) -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_pgn)) },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it; error = false }, placeholder = { Text(stringResource(R.string.paste_hint)) },
                    isError = error, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                if (error) Text(stringResource(R.string.invalid_input), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                FilledTonalButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    text = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: text
                }) { Text(stringResource(R.string.paste)) }
            }
        },
        confirmButton = {
            TextButton({
                val t = text.trim()
                val g = Game.fromFen(t) ?: Game.fromPgn(t)
                if (g == null) error = true else onGame(g)
            }) { Text(stringResource(R.string.import_btn)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

fun share(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(i, null))
}

fun copy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Kingside", text))
    Toast.makeText(ctx, ctx.getString(R.string.copied), Toast.LENGTH_SHORT).show()
}
