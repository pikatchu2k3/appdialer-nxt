package de.minipc.appdialer.nxt.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackDark = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF10243F),
    surface = Color(0xFF101216),
)

/**
 * v0.13: Farbthemen fuer die ganze App (Karte, Kacheln, Einstellungen). STANDARD = bisheriges Verhalten
 * (Material You bzw. Grundfarben). Alle anderen ersetzen Material You. Gespeichert wird der Name.
 */
enum class Palette(
    val primaryDark: Long, val surfaceDark: Long, val variantDark: Long,
    val primaryLight: Long, val surfaceLight: Long, val variantLight: Long,
    val secondary: Long,
) {
    STANDARD(0, 0, 0, 0, 0, 0, 0),
    OZEAN(0xFF7CC8F8, 0xFF0B1A26, 0xFF1D3446, 0xFF00639B, 0xFFF4F9FD, 0xFFD6E6F2, 0xFF4FD8C4),
    WALD(0xFF8ED7A0, 0xFF0F1B14, 0xFF213528, 0xFF1F6C3A, 0xFFF4FAF3, 0xFFD8E8D9, 0xFFC8D88A),
    SONNENUNTERGANG(0xFFFFB38A, 0xFF1E1013, 0xFF3A2228, 0xFFA8461F, 0xFFFFF6F2, 0xFFF5DDD3, 0xFFFF8FA8),
    LAVENDEL(0xFFCDB8FF, 0xFF16121F, 0xFF2E2742, 0xFF6A4FB5, 0xFFFAF7FF, 0xFFE6DEF6, 0xFFF0B8E6),
    ROSE(0xFFFFB1C8, 0xFF1D1115, 0xFF3A262D, 0xFFA43B63, 0xFFFFF7F8, 0xFFF6DCE3, 0xFFFFC08A),
    NEON(0xFF4DF3FF, 0xFF07070F, 0xFF1A1A33, 0xFF006A73, 0xFFF5FEFF, 0xFFD5EEF0, 0xFFFF6AD5),
    GRAPHIT(0xFFC9CDD2, 0xFF121314, 0xFF2A2C2F, 0xFF44474C, 0xFFF7F7F8, 0xFFE1E2E5, 0xFF9EA7B3),
}

fun paletteFor(name: String?): Palette = Palette.entries.find { it.name == name } ?: Palette.STANDARD

private fun Palette.scheme(dark: Boolean): ColorScheme {
    val p = Color(if (dark) primaryDark else primaryLight)
    val surface = Color(if (dark) surfaceDark else surfaceLight)
    val variant = Color(if (dark) variantDark else variantLight)
    val on = if (dark) Color(0xFFE8E8EC) else Color(0xFF1B1B1F)
    val onVariant = if (dark) Color(0xFFC4C6CC) else Color(0xFF44474E)
    val onP = if (dark) Color(0xFF0A0A0F) else Color.White
    val container = if (dark) p.copy(alpha = 0.28f).compositeOver(surface) else p.copy(alpha = 0.16f).compositeOver(surface)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p, onPrimary = onP, primaryContainer = container, onPrimaryContainer = on,
        secondary = Color(secondary), onSecondary = onP,
        secondaryContainer = Color(secondary).copy(alpha = if (dark) 0.3f else 0.22f).compositeOver(surface),
        onSecondaryContainer = on,
        tertiary = Color(secondary),
        background = surface, onBackground = on, surface = surface, onSurface = on,
        surfaceVariant = variant, onSurfaceVariant = onVariant, surfaceTint = p,
        outline = onVariant.copy(alpha = 0.6f).compositeOver(surface),
    )
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

@Composable
fun AppDialerNXTTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    amoled: Boolean = false,
    palette: Palette = Palette.STANDARD,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        palette != Palette.STANDARD -> palette.scheme(darkTheme)
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> FallbackDark
        else -> lightColorScheme()
    }.let { if (darkTheme && amoled) it.copy(background = Color.Black, surface = Color.Black) else it }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
