package org.medleakcheck.record.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import org.medleakcheck.record.R
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.gaugeFraction
import org.medleakcheck.record.ui.theme.LocalAnimationsEnabled
import org.medleakcheck.record.ui.theme.colors

/**
 * Semicircle gauge 0-100: animated arc in the colour of [level], tick marks at the level thresholds
 * (25 / 50 / 75), the score as a number in the middle. Announced to screen readers as "score of 100, level".
 */
@Composable
fun RiskGauge(
    score: Int,
    level: RiskLevel,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    strokeWidth: Dp = 18.dp,
    scoreStyle: TextStyle = MaterialTheme.typography.displayMedium,
    showScale: Boolean = true,
) {
    val target = gaugeFraction(score)
    // Previews, screenshot tests and "animations off" in the system settings show the final state immediately.
    val animate = LocalAnimationsEnabled.current && !LocalInspectionMode.current
    val progress = remember { Animatable(if (animate) 0f else target) }
    LaunchedEffect(target, animate) {
        if (animate) progress.animateTo(target, tween(durationMillis = 900, easing = FastOutSlowInEasing)) else progress.snapTo(target)
    }

    val accent = level.colors().accent
    val track = MaterialTheme.colorScheme.surfaceVariant
    val tick = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val description = stringResource(R.string.gauge_description, score, stringResource(level.labelRes))

    Box(
        modifier = modifier
            .size(width = size, height = size / 2 + strokeWidth / 2)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(Modifier.size(width = size, height = size / 2 + strokeWidth / 2)) {
            val sw = strokeWidth.toPx()
            val diameter = this.size.width - sw
            val topLeft = Offset(sw / 2, sw / 2)
            val arcSize = Size(diameter, diameter)
            drawArc(track, 180f, 180f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            if (progress.value > 0f) {
                drawArc(accent, 180f, 180f * progress.value, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            }
            if (showScale) {
                val center = Offset(this.size.width / 2, sw / 2 + diameter / 2)
                val radius = diameter / 2
                for (threshold in listOf(25, 50, 75)) {
                    val angle = Math.toRadians(180.0 + 180.0 * threshold / 100.0)
                    val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    drawLine(tick, center + dir * (radius - sw / 2 - 3.dp.toPx()), center + dir * (radius - sw / 2 - 8.dp.toPx()), strokeWidth = 2.dp.toPx())
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score.toString(), style = scoreStyle, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(R.string.gauge_scale), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
