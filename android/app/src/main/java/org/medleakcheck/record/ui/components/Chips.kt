package org.medleakcheck.record.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.RiskTrend
import org.medleakcheck.record.domain.Sensitivity
import org.medleakcheck.record.ui.theme.colors

private fun riskIcon(level: RiskLevel): ImageVector = when (level) {
    RiskLevel.LOW -> Icons.Filled.CheckCircle
    RiskLevel.MODERATE -> Icons.Filled.Info
    RiskLevel.HIGH, RiskLevel.CRITICAL -> Icons.Filled.Warning
}

/** Risk level as a pill: colour + icon + text ("Low", "Moderate", "High", "Very high") - never colour alone. */
@Composable
fun RiskChip(level: RiskLevel, modifier: Modifier = Modifier, label: String = stringResource(level.labelRes)) {
    val c = level.colors()
    val description = stringResource(R.string.risk_chip_description, label)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        shape = CircleShape,
        color = c.container,
        contentColor = c.onContainer,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(riskIcon(level), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Sensitivity of a data category ("High sensitivity"): tinted like the matching risk level, always with text. */
@Composable
fun SensitivityChip(sensitivity: Int, modifier: Modifier = Modifier) {
    val band = Sensitivity.of(sensitivity)
    val c = band.level.colors()
    val text = stringResource(band.labelRes)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = text },
        shape = CircleShape,
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = c.onContainer,
        border = BorderStroke(1.dp, c.accent),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = c.accent, modifier = Modifier.size(8.dp)) {}
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Outlined warning chip: "Leaked" or "3 leaked". */
@Composable
fun LeakedChip(modifier: Modifier = Modifier, count: Int? = null) {
    val text = if (count == null) stringResource(R.string.leaked) else stringResource(R.string.leaked_count, count)
    val color = MaterialTheme.colorScheme.error
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = text },
        shape = CircleShape,
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = color,
        border = BorderStroke(1.dp, color),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Neutral pill for facts (a date, a custodian, "Required"). */
@Composable
fun InfoPill(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, emphasized: Boolean = false) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = CircleShape,
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Up / down / same indicator of a consent's risk since it was given. Icon + text. */
@Composable
fun TrendIndicator(trend: RiskTrend, modifier: Modifier = Modifier) {
    val (icon, textRes, level) = when (trend) {
        RiskTrend.UP -> Triple(AppIcons.ArrowUp, R.string.trend_up, RiskLevel.CRITICAL)
        RiskTrend.DOWN -> Triple(AppIcons.ArrowDown, R.string.trend_down, RiskLevel.LOW)
        RiskTrend.SAME -> Triple(AppIcons.Equals, R.string.trend_same, RiskLevel.MODERATE)
    }
    val c = level.colors()
    val text = stringResource(textRes)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
