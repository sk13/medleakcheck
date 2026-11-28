package org.medleakcheck.record.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Brand: teal (health / shield). Neutral surfaces are slightly green-tinted.
val LightColors = lightColorScheme(
    primary = Color(0xFF00695C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDEDE8),
    onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A635F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E2),
    onSecondaryContainer = Color(0xFF05201C),
    tertiary = Color(0xFF456179),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCBE5FF),
    onTertiaryContainer = Color(0xFF001E31),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6FAF9),
    onBackground = Color(0xFF171D1C),
    surface = Color(0xFFF6FAF9),
    onSurface = Color(0xFF171D1C),
    surfaceVariant = Color(0xFFDAE5E2),
    onSurfaceVariant = Color(0xFF3F4947),
    outline = Color(0xFF6F7977),
    outlineVariant = Color(0xFFBEC9C6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F3),
    surfaceContainer = Color(0xFFEAF0EE),
    surfaceContainerHigh = Color(0xFFE4EAE8),
    surfaceContainerHighest = Color(0xFFDFE4E2),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD6C9),
    onPrimary = Color(0xFF00372F),
    primaryContainer = Color(0xFF005047),
    onPrimaryContainer = Color(0xFFB2F1E6),
    secondary = Color(0xFFB1CCC6),
    onSecondary = Color(0xFF1C3531),
    secondaryContainer = Color(0xFF324B47),
    onSecondaryContainer = Color(0xFFCCE8E2),
    tertiary = Color(0xFFADCAE6),
    onTertiary = Color(0xFF133349),
    tertiaryContainer = Color(0xFF2C4A61),
    onTertiaryContainer = Color(0xFFCBE5FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1514),
    onBackground = Color(0xFFDDE4E2),
    surface = Color(0xFF0E1514),
    onSurface = Color(0xFFDDE4E2),
    surfaceVariant = Color(0xFF3F4947),
    onSurfaceVariant = Color(0xFFBEC9C6),
    outline = Color(0xFF899390),
    outlineVariant = Color(0xFF3F4947),
    surfaceContainerLowest = Color(0xFF090F0E),
    surfaceContainerLow = Color(0xFF161D1C),
    surfaceContainer = Color(0xFF1A2120),
    surfaceContainerHigh = Color(0xFF242B2A),
    surfaceContainerHighest = Color(0xFF2F3635),
)

/** Semantic colours of one risk level: pill container / content, and a stronger accent for gauges and charts. */
data class RiskColors(val container: Color, val onContainer: Color, val accent: Color)

internal val LightRiskColors = mapOf(
    "low" to RiskColors(Color(0xFFCDEBD0), Color(0xFF14501A), Color(0xFF2E7D32)),
    "moderate" to RiskColors(Color(0xFFFFE9A8), Color(0xFF5A4200), Color(0xFFF2A100)),
    "high" to RiskColors(Color(0xFFFFD9BC), Color(0xFF6E2F00), Color(0xFFEF6C00)),
    "critical" to RiskColors(Color(0xFFFFCDD2), Color(0xFF8A0E1C), Color(0xFFC62828)),
)

internal val DarkRiskColors = mapOf(
    "low" to RiskColors(Color(0xFF1B3A1F), Color(0xFFA9DDAC), Color(0xFF66BB6A)),
    "moderate" to RiskColors(Color(0xFF4A3B00), Color(0xFFFFDB78), Color(0xFFFFCA28)),
    "high" to RiskColors(Color(0xFF55290A), Color(0xFFFFB98A), Color(0xFFFFA040)),
    "critical" to RiskColors(Color(0xFF5E1A22), Color(0xFFFFB4AB), Color(0xFFEF5350)),
)
