package com.mesflit.kingside.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.mesflit.kingside.R
import androidx.compose.ui.unit.sp
import com.mesflit.kingside.data.BoardTheme
import com.mesflit.kingside.data.Settings
import com.mesflit.kingside.data.ThemeMode

private val Brand = Color(0xFF3E7D4F)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6B40), onPrimary = Color.White,
    primaryContainer = Color(0xFFB2F1BD), onPrimaryContainer = Color(0xFF00210B),
    secondary = Color(0xFF516351), secondaryContainer = Color(0xFFD4E8D1),
    tertiary = Color(0xFF7A5A2E), tertiaryContainer = Color(0xFFFFDDB3),
    background = Color(0xFFF7FBF3), surface = Color(0xFFF7FBF3),
    surfaceContainer = Color(0xFFEBEFE7), surfaceContainerHigh = Color(0xFFE5EAE1),
    surfaceContainerLow = Color(0xFFF1F5ED), surfaceContainerHighest = Color(0xFFE0E4DC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF96D5A2), onPrimary = Color(0xFF003918),
    primaryContainer = Color(0xFF15522A), onPrimaryContainer = Color(0xFFB2F1BD),
    secondary = Color(0xFFB8CCB6), secondaryContainer = Color(0xFF3A4B3A),
    tertiary = Color(0xFFEFBF8B), tertiaryContainer = Color(0xFF5F4219),
    background = Color(0xFF101510), surface = Color(0xFF101510),
    surfaceContainer = Color(0xFF1C211C), surfaceContainerHigh = Color(0xFF262B26),
    surfaceContainerLow = Color(0xFF181D18), surfaceContainerHighest = Color(0xFF313631),
)

@Composable
fun isDark(settings: Settings): Boolean = when (settings.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun KingsideTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = isDark(settings)
    val ctx = LocalContext.current
    var scheme: ColorScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkColors
        else -> LightColors
    }
    if (dark && settings.amoled) {
        scheme = scheme.copy(
            background = Color.Black, surface = Color.Black,
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF111111), surfaceContainerHigh = Color(0xFF181818),
            surfaceContainerHighest = Color(0xFF202020),
        )
    }
    val base = Typography()
    val typo = base.copy(
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
    MaterialTheme(colorScheme = scheme, typography = typo, content = content)
}

data class BoardColors(
    val light: Color, val dark: Color,
    val lastMove: Color, val selected: Color, val check: Color,
    val dot: Color, val arrow: Color, val hintArrow: Color,
)

fun boardColors(theme: BoardTheme, scheme: ColorScheme): BoardColors {
    val (l, d) = when (theme) {
        BoardTheme.GREEN -> Color(0xFFEBECD0) to Color(0xFF739552)
        BoardTheme.WOOD -> Color(0xFFF0D9B5) to Color(0xFFB58863)
        BoardTheme.BLUE -> Color(0xFFDEE3E6) to Color(0xFF8CA2AD)
        BoardTheme.GREY -> Color(0xFFE0E0E0) to Color(0xFF9E9E9E)
        BoardTheme.PURPLE -> Color(0xFFEFEAF7) to Color(0xFF8877B7)
        BoardTheme.CORAL -> Color(0xFFF6E3D6) to Color(0xFFD08A6E)
        BoardTheme.DYNAMIC -> scheme.primaryContainer to scheme.primary.copy(alpha = 0.85f).compositeOver(scheme.surface)
    }
    return BoardColors(
        light = l, dark = d,
        lastMove = Color(0xFFF5F682).copy(alpha = 0.55f),
        selected = Color(0xFFF5F682).copy(alpha = 0.75f),
        check = Color(0xFFE53935),
        dot = Color.Black.copy(alpha = 0.18f),
        arrow = Color(0xFF15781B).copy(alpha = 0.75f),
        hintArrow = Color(0xFF1E88E5).copy(alpha = 0.8f),
    )
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

val MonoDigits = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFeatureSettings = "tnum")
@Suppress("unused") private val unused = Brand

/** Bundled chess glyph font (Noto Sans Symbols 2 subset, OFL) so pieces look identical on every device. */
val ChessFont = FontFamily(Font(R.font.chess_pieces))
