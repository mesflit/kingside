package com.mesflit.kingside.ui.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mesflit.kingside.chess.Move
import com.mesflit.kingside.chess.P
import com.mesflit.kingside.chess.Position
import com.mesflit.kingside.chess.fileOf
import com.mesflit.kingside.chess.rankOf
import com.mesflit.kingside.chess.sq
import com.mesflit.kingside.data.CoordStyle
import com.mesflit.kingside.data.MoveInput
import com.mesflit.kingside.data.PieceStyle
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.ui.theme.ChessFont
import com.mesflit.kingside.ui.theme.boardColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class Arrow(val from: Int, val to: Int, val color: Color, val width: Float = 0.18f)

private val FILLED = arrayOf("", "♟", "♞", "♝", "♜", "♛", "♚")
private val HOLLOW = arrayOf("", "♙", "♘", "♗", "♖", "♕", "♔")

@Composable
fun ChessBoard(
    position: Position,
    lastMove: Move?,
    plyKey: Int,
    flipped: Boolean,
    interactive: Boolean,
    settings: Settings,
    modifier: Modifier = Modifier,
    arrows: List<Arrow> = emptyList(),
    /** When false, pieces of [position.side] cannot be moved (e.g. engine's turn). */
    onMove: (Move) -> Unit,
) {
    val colors = boardColors(settings.boardTheme, MaterialTheme.colorScheme)
    val measurer = rememberTextMeasurer(cacheSize = 64)
    var selected by remember { mutableIntStateOf(-1) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var pendingPromo by remember { mutableStateOf<List<Move>?>(null) }
    var lastDragged by remember { mutableStateOf(false) }
    val anim = remember { Animatable(1f) }
    var prevPly by remember { mutableIntStateOf(plyKey) }
    val legal = remember(position) { position.legalMoves() }
    val curPos by rememberUpdatedState(position)
    val curLegal by rememberUpdatedState(legal)
    val curInteractive by rememberUpdatedState(interactive)
    val curFlipped by rememberUpdatedState(flipped)
    val curSettings by rememberUpdatedState(settings)

    LaunchedEffect(position) {
        selected = -1
        pendingPromo = null
        val ms = settings.animation.ms
        if (plyKey == prevPly + 1 && lastMove != null && ms > 0 && !lastDragged) {
            anim.snapTo(0f)
            anim.animateTo(1f, tween(ms, easing = FastOutSlowInEasing))
        } else anim.snapTo(1f)
        lastDragged = false
        prevPly = plyKey
    }

    fun tryMove(from: Int, to: Int, dragged: Boolean): Boolean {
        val cands = curLegal.filter { it.from == from && it.to == to }
        if (cands.isEmpty()) return false
        lastDragged = dragged
        if (cands.size > 1) {
            if (curSettings.autoQueen) onMove(cands.first { it.promo == P.QUEEN })
            else pendingPromo = cands
        } else onMove(cands.first())
        selected = -1
        return true
    }

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f)) {
        val density = LocalDensity.current
        val outside = settings.coordinates == CoordStyle.OUTSIDE
        val totalPx = with(density) { maxWidth.toPx() }
        val inset = if (outside) totalPx * 0.045f else 0f
        val boardPx = totalPx - inset
        val cell = boardPx / 8f

        fun squareAt(o: Offset): Int {
            val x = o.x - inset; val y = o.y
            if (x < 0 || y < 0 || x >= boardPx || y >= boardPx) return -1
            val c = (x / cell).toInt().coerceIn(0, 7)
            val r = (y / cell).toInt().coerceIn(0, 7)
            return if (curFlipped) sq(7 - c, r) else sq(c, 7 - r)
        }
        fun topLeft(s: Int): Offset {
            val c = if (flipped) 7 - fileOf(s) else fileOf(s)
            val r = if (flipped) rankOf(s) else 7 - rankOf(s)
            return Offset(inset + c * cell, r * cell)
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        if (!curInteractive || pendingPromo != null || curSettings.moveInput == MoveInput.DRAG) return@detectTapGestures
                        val s = squareAt(o)
                        if (s < 0) { selected = -1; return@detectTapGestures }
                        val p = curPos.board[s]
                        if (selected >= 0 && selected != s && tryMove(selected, s, false)) return@detectTapGestures
                        selected = if (p != 0 && P.color(p) == curPos.side && selected != s) s else -1
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { o ->
                            if (!curInteractive || curSettings.moveInput == MoveInput.TAP || pendingPromo != null) return@detectDragGestures
                            val s = squareAt(o)
                            if (s >= 0 && curPos.board[s] != 0 && P.color(curPos.board[s]) == curPos.side) {
                                dragFrom = s; dragPos = o; selected = s
                            }
                        },
                        onDrag = { ch, d -> if (dragFrom >= 0) { ch.consume(); dragPos += d } },
                        onDragEnd = {
                            if (dragFrom >= 0) {
                                val to = squareAt(dragPos)
                                val from = dragFrom
                                dragFrom = -1
                                if (to >= 0 && to != from) { if (!tryMove(from, to, true)) selected = -1 }
                            }
                        },
                        onDragCancel = { dragFrom = -1 },
                    )
                }
        ) {
            // squares
            for (r in 0..7) for (c in 0..7) {
                val s = if (flipped) sq(7 - c, r) else sq(c, 7 - r)
                val light = (fileOf(s) + rankOf(s)) % 2 == 1
                drawRect(if (light) colors.light else colors.dark, Offset(inset + c * cell, r * cell), Size(cell + 0.5f, cell + 0.5f))
            }
            // last move
            if (settings.highlightLastMove && lastMove != null) {
                for (s in intArrayOf(lastMove.from, lastMove.to)) drawRect(colors.lastMove, topLeft(s), Size(cell, cell))
            }
            if (selected >= 0) drawRect(colors.selected, topLeft(selected), Size(cell, cell))
            // check
            if (settings.highlightCheck && position.inCheck()) {
                val k = position.kingSq(position.side)
                val tl = topLeft(k)
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(colors.check, colors.check.copy(alpha = 0.5f), Color.Transparent),
                        center = tl + Offset(cell / 2, cell / 2), radius = cell * 0.62f,
                    ),
                    radius = cell * 0.62f, center = tl + Offset(cell / 2, cell / 2),
                )
            }
            // coordinates
            drawCoords(measurer, settings.coordinates, flipped, inset, cell, colors.light, colors.dark)

            // pieces
            val animMove = if (anim.value < 1f) lastMove else null
            for (s in 0 until 64) {
                val p = position.board[s]
                if (p == 0 || s == dragFrom) continue
                var tl = topLeft(s)
                if (animMove != null && s == animMove.to) {
                    val a = topLeft(animMove.from)
                    tl = a + (tl - a) * anim.value
                }
                drawPiece(measurer, p, tl, cell, settings.pieceStyle)
            }
            // legal move hints
            if (settings.showLegalMoves && selected >= 0 && interactive) {
                for (m in legal) if (m.from == selected) {
                    val tl = topLeft(m.to)
                    val center = tl + Offset(cell / 2, cell / 2)
                    if (position.board[m.to] != 0) drawCircle(colors.dot, cell * 0.46f, center, style = Stroke(cell * 0.09f))
                    else drawCircle(colors.dot, cell * 0.16f, center)
                }
            }
            // arrows
            for (a in arrows) drawArrow(a, topLeft(a.from) + Offset(cell / 2, cell / 2), topLeft(a.to) + Offset(cell / 2, cell / 2), cell)
            // dragged piece on top, slightly enlarged
            if (dragFrom >= 0) {
                val p = position.board[dragFrom]
                val hover = squareAt(dragPos)
                if (hover >= 0) drawRect(Color.White.copy(alpha = 0.25f), topLeft(hover), Size(cell, cell))
                val big = cell * 1.35f
                drawPiece(measurer, p, dragPos - Offset(big / 2, big * 0.8f), big, settings.pieceStyle)
            }
        }

        // promotion picker overlay
        pendingPromo?.let { cands ->
            val to = cands.first().to
            val tl = topLeft(to)
            val color = position.side
            val towardsTop = (color == P.WHITE) != flipped
            val cellDp = with(density) { cell.toDp() }
            val x = with(density) { tl.x.toDp() }
            val startY = if (towardsTop) 0f else boardPx - 4 * cell
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable { pendingPromo = null })
            Surface(
                shape = RoundedCornerShape(8.dp), tonalElevation = 6.dp, shadowElevation = 8.dp,
                modifier = Modifier.offset { IntOffset(with(density) { x.roundToPx() }, startY.roundToInt()) },
            ) {
                Column {
                    val order = if (towardsTop) listOf(P.QUEEN, P.KNIGHT, P.ROOK, P.BISHOP) else listOf(P.BISHOP, P.ROOK, P.KNIGHT, P.QUEEN)
                    for (t in order) {
                        Box(
                            Modifier.size(cellDp).clickable {
                                pendingPromo = null
                                onMove(cands.first { it.promo == t })
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.fillMaxSize()) { drawPiece(measurer, t * color, Offset.Zero, size.width, settings.pieceStyle) }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCoords(
    m: TextMeasurer, style: CoordStyle, flipped: Boolean, inset: Float, cell: Float, light: Color, dark: Color,
) {
    if (style == CoordStyle.NONE) return
    val fs = (cell * 0.2f).coerceAtLeast(8f)
    val ts = TextStyle(fontSize = (fs / density).sp, fontWeight = FontWeight.Bold)
    for (i in 0..7) {
        val file = if (flipped) 7 - i else i
        val rank = if (flipped) i else 7 - i
        val fileCh = ('a' + file).toString()
        val rankCh = ('1' + rank).toString()
        if (style == CoordStyle.INSIDE) {
            // file letters on bottom row, rank numbers on left column
            val bottomSq = if (flipped) sq(7 - i, 7) else sq(i, 0)
            val bottomLight = (fileOf(bottomSq) + rankOf(bottomSq)) % 2 == 1
            val fl = m.measure(fileCh, ts.copy(color = if (bottomLight) dark else light))
            drawText(fl, topLeft = Offset(inset + (i + 1) * cell - fl.size.width - cell * 0.05f, 8 * cell - fl.size.height))
            val leftSq = if (flipped) sq(7, rank) else sq(0, rank)
            val leftLight = (fileOf(leftSq) + rankOf(leftSq)) % 2 == 1
            val rl = m.measure(rankCh, ts.copy(color = if (leftLight) dark else light))
            drawText(rl, topLeft = Offset(inset + cell * 0.05f, i * cell + cell * 0.02f))
        } else {
            val c = Color.Gray
            val fl = m.measure(fileCh, ts.copy(color = c))
            // outside: files drawn inside bottom edge area reduced; ranks in the left inset strip
            drawText(fl, topLeft = Offset(inset + i * cell + cell / 2 - fl.size.width / 2, 8 * cell - fl.size.height - 1f))
            val rl = m.measure(rankCh, ts.copy(color = c))
            drawText(rl, topLeft = Offset(inset / 2 - rl.size.width / 2, i * cell + cell / 2 - rl.size.height / 2))
        }
    }
}

fun DrawScope.drawPiece(m: TextMeasurer, piece: Int, topLeft: Offset, cell: Float, style: PieceStyle) {
    val t = P.type(piece)
    val white = piece > 0
    if (style == PieceStyle.LETTERS) {
        val center = topLeft + Offset(cell / 2, cell / 2)
        drawCircle(if (white) Color(0xFFFAFAFA) else Color(0xFF2A2A2A), cell * 0.4f, center)
        drawCircle(if (white) Color(0xFF2A2A2A) else Color(0xFFDDDDDD), cell * 0.4f, center, style = Stroke(cell * 0.04f))
        val l = m.measure(P.letter(t).toString(), TextStyle(
            fontSize = (cell * 0.42f / density).sp, fontWeight = FontWeight.Black,
            color = if (white) Color(0xFF2A2A2A) else Color(0xFFF2F2F2),
        ))
        drawText(l, topLeft = center - Offset(l.size.width / 2f, l.size.height / 2f))
        return
    }
    val fs = (cell * 0.80f / density).sp
    fun lay(glyph: String, color: Color, stroke: Float = 0f) = m.measure(
        glyph,
        TextStyle(fontSize = fs, fontFamily = ChessFont, color = color, drawStyle = if (stroke > 0f) Stroke(stroke) else androidx.compose.ui.graphics.drawscope.Fill),
    )
    val ref = lay(FILLED[t], Color.Black)
    val off = topLeft + Offset((cell - ref.size.width) / 2f, (cell - ref.size.height) / 2f + cell * 0.02f)
    val shadow = Offset(cell * 0.015f, cell * 0.03f)
    when (style) {
        PieceStyle.CLASSIC -> {
            if (white) {
                drawText(lay(FILLED[t], Color(0x2E000000)), topLeft = off + shadow)
                drawText(lay(FILLED[t], Color.White), topLeft = off)
                drawText(lay(HOLLOW[t], Color(0xFF1C1C1C)), topLeft = off)
            } else {
                drawText(lay(FILLED[t], Color(0x38000000)), topLeft = off + shadow)
                drawText(lay(FILLED[t], Color(0xFF111111), cell * 0.035f), topLeft = off)
                drawText(lay(FILLED[t], Color(0xFF2B2926)), topLeft = off)
            }
        }
        PieceStyle.OUTLINE -> {
            if (white) drawText(lay(HOLLOW[t], Color(0xFF1C1C1C)), topLeft = off)
            else drawText(lay(FILLED[t], Color(0xFF1C1C1C)), topLeft = off)
        }
        else -> {}
    }
}

private fun DrawScope.drawArrow(a: Arrow, from: Offset, to: Offset, cell: Float) {
    val w = cell * a.width
    val ang = atan2(to.y - from.y, to.x - from.x)
    val head = cell * 0.42f
    val end = to - Offset(cos(ang) * head * 0.8f, sin(ang) * head * 0.8f)
    drawLine(a.color, from, end, strokeWidth = w, cap = StrokeCap.Round)
    val path = Path().apply {
        moveTo(to.x, to.y)
        lineTo(to.x - cos(ang - 0.5f) * head, to.y - sin(ang - 0.5f) * head)
        lineTo(to.x - cos(ang + 0.5f) * head, to.y - sin(ang + 0.5f) * head)
        close()
    }
    drawPath(path, a.color)
}

/** Small static board for previews (arena list, setup). */
@Composable
fun MiniBoard(position: Position, settings: Settings, modifier: Modifier = Modifier, flipped: Boolean = false) {
    val colors = boardColors(settings.boardTheme, MaterialTheme.colorScheme)
    val measurer = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp))) {
        val cell = size.width / 8
        for (r in 0..7) for (c in 0..7) {
            val s = if (flipped) sq(7 - c, r) else sq(c, 7 - r)
            drawRect(if ((fileOf(s) + rankOf(s)) % 2 == 1) colors.light else colors.dark, Offset(c * cell, r * cell), Size(cell + 0.5f, cell + 0.5f))
            val p = position.board[s]
            if (p != 0) drawPiece(measurer, p, Offset(c * cell, r * cell), cell, settings.pieceStyle)
        }
    }
}

@Suppress("unused") private fun unusedCorner() = CornerRadius.Zero
