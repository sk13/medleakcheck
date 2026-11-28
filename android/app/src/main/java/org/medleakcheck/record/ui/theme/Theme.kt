package org.medleakcheck.record.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import org.medleakcheck.record.domain.RiskLevel

private val LocalDarkTheme = compositionLocalOf { false }

/** False when the user turned animations off in the system settings (and in screenshot tests). */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

@Composable
private fun systemAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        try {
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        } catch (_: Exception) {
            true
        }
    }
}

/** Light + dark Material 3 theme with a fixed teal palette (no dynamic colour: risk colours must stay predictable). */
@Composable
fun MedLeakCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    animationsEnabled: Boolean = systemAnimationsEnabled(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme, LocalAnimationsEnabled provides animationsEnabled) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = MedLeakCheckTypography,
            content = content,
        )
    }
}

@Composable
@ReadOnlyComposable
fun RiskLevel.colors(): RiskColors {
    val map = if (LocalDarkTheme.current) DarkRiskColors else LightRiskColors
    return map.getValue(apiId)
}
