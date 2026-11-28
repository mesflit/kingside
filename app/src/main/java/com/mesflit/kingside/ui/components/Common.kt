package com.mesflit.kingside.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mesflit.kingside.chess.P
import com.mesflit.kingside.chess.PlyRecord
import com.mesflit.kingside.data.Notation
import com.mesflit.kingside.ui.theme.ChessFont
import com.mesflit.kingside.ui.theme.MonoDigits
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp

fun formatEval(cp: Int?, mate: Int?): String = when {
    mate != null -> if (mate > 0) "M$mate" else "-M${-mate}"
    cp != null && abs(cp) >= 99_999 -> "#"
    cp != null -> String.format(Locale.US, "%+.1f", cp / 100.0)
    else -> "…"
}

/** Horizontal evaluation bar. White's share starts from the left (from the right when flipped). */
@Composable
fun EvalBar(cp: Int?, mate: Int?, flipped: Boolean, modifier: Modifier = Modifier) {
    val whiteShare = when {
        mate != null -> if (mate > 0) 1f else 0f
        cp != null -> (1f / (1f + exp(-cp / 250f)))
        else -> 0.5f
    }
    val anim by animateFloatAsState(whiteShare, tween(400), label = "eval")
    val whiteStart = !flipped
    val whiteAhead = (mate ?: 0) > 0 || (mate == null && (cp ?: 0) >= 0)
    Box(modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3A3A3A))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(anim).background(Color(0xFFF2F2F2))
                .align(if (whiteStart) Alignment.CenterStart else Alignment.CenterEnd)
        )
        Text(
            formatEval(cp, mate), fontSize = 10.sp, fontWeight = FontWeight.Bold,
            color = if (whiteAhead) Color(0xFF202020) else Color(0xFFF2F2F2),
            modifier = Modifier.align(if (whiteAhead == whiteStart) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 6.dp),
        )
    }
}

fun pieceGlyph(type: Int, white: Boolean): String =
    (if (white) " ♙♘♗♖♕♔" else " ♟♞♝♜♛♚")[type].toString()

fun displaySan(san: String, notation: Notation, white: Boolean): String {
    if (notation == Notation.SAN || san.isEmpty()) return san
    val c = san[0]
    val t = "PNBRQK".indexOf(c)
    if (t <= 0 || san.startsWith("O-")) return san
    return pieceGlyph(t + 1, true) + san.substring(1)
}

/** Material captured by [color] (i.e. opponent pieces it took) and material balance. */
fun capturedBy(plies: List<PlyRecord>, color: Int): List<Int> =
    plies.mapNotNull { if (it.captured != 0 && P.color(it.captured) == -color) P.type(it.captured) else null }.sortedDescending()

@Composable
fun PlayerStrip(
    name: String,
    subtitle: String?,
    isWhite: Boolean,
    clockMs: Long?,
    active: Boolean,
    thinking: Boolean,
    captured: List<Int>,
    materialDiff: Int,
    showTenths: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                .background(if (isWhite) Color(0xFFF4F4F4) else Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center,
        ) {
            Text(pieceGlyph(P.KING, isWhite), fontSize = 20.sp, fontFamily = ChessFont,
                color = if (isWhite) Color(0xFF222222) else Color(0xFFEEEEEE))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (thinking) {
                    Spacer(Modifier.width(6.dp))
                    ThinkingDots()
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (captured.isNotEmpty()) {
                    Text(captured.joinToString("") { pieceGlyph(it, !isWhite) }, fontSize = 15.sp, fontFamily = ChessFont, letterSpacing = (-2).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (materialDiff > 0) Text(" +$materialDiff", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (captured.isEmpty() && subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (clockMs != null) ClockChip(clockMs, active, showTenths)
    }
}

@Composable
fun ThinkingDots() {
    val t = rememberInfinite()
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0..2) {
            val a = ((t + i * 0.33f) % 1f).let { if (it < 0.5f) it * 2 else (1 - it) * 2 }
            Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f + 0.7f * a)))
        }
    }
}

@Composable
private fun rememberInfinite(): Float {
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "dots")
    val v by tr.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1000, easing = androidx.compose.animation.core.LinearEasing)), label = "d")
    return v
}

fun formatClock(ms: Long, tenths: Boolean): String {
    val total = ms / 1000
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    return when {
        h > 0 -> String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        tenths && ms < 10_000 -> String.format(Locale.US, "%d:%02d.%d", m, s, (ms % 1000) / 100)
        else -> String.format(Locale.US, "%d:%02d", m, s)
    }
}

@Composable
fun ClockChip(ms: Long, active: Boolean, tenths: Boolean) {
    val low = ms < 20_000
    val bg by animateColorAsState(
        when {
            active && low -> MaterialTheme.colorScheme.errorContainer
            active -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        }, label = "clockBg",
    )
    val fg = when {
        active && low -> MaterialTheme.colorScheme.onErrorContainer
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(10.dp)) {
        Text(formatClock(ms, tenths), style = MonoDigits, color = fg, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
    }
}

@Composable
fun MoveList(
    plies: List<PlyRecord>,
    startWhite: Boolean,
    startMoveNo: Int,
    viewPly: Int,
    notation: Notation,
    state: LazyListState,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(viewPly, plies.size) {
        if (plies.isNotEmpty()) state.animateScrollToItem((viewPly - 1).coerceAtLeast(0))
    }
    LazyRow(
        modifier.fillMaxWidth().height(34.dp),
        state = state,
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(plies) { i, p ->
            val white = if (startWhite) i % 2 == 0 else i % 2 == 1
            val moveNo = startMoveNo + (i + if (startWhite) 0 else 1) / 2
            val sel = i + 1 == viewPly
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (white || i == 0) Text(
                    if (white) "$moveNo." else "$moveNo…",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = 4.dp, end = 2.dp),
                )
                Text(
                    displaySan(p.san, notation, white),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = ChessFont),
                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onSelect(i + 1) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

// ------------- settings / form widgets -------------

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp))
}

@Composable
fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange, enabled = enabled)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipRow(title: String?, options: List<T>, selected: T, label: @Composable (T) -> String, icon: ImageVector? = null, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) }) }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: @Composable (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(
                selected = o == selected, onClick = { onSelect(o) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label(o), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, valueLabel: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value, onChange, valueRange = range, steps = steps)
    }
}

@Composable
fun ScrollRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

fun materialOf(types: List<Int>) = types.sumOf { intArrayOf(0, 1, 3, 3, 5, 9, 0)[it] }
@Suppress("unused") private fun unusedAbs() = abs(0)
