package org.medleakcheck.record.ui.screens.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.UiText
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.RiskGauge
import org.medleakcheck.record.ui.components.crowdText

/**
 * Sticky risk summary at the top of steps 1 and 3: compact gauge + chip + crowd sentence of the *current* selection.
 * A thin progress bar shows that the server is re-evaluating; the old numbers stay (dimmed) meanwhile.
 */
@Composable
fun LiveRiskSummary(
    evaluation: RiskEvaluation?,
    evaluating: Boolean,
    error: UiText?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp, shadowElevation = 2.dp) {
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (evaluating) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                when {
                    evaluation != null -> {
                        val level = RiskLevel.fromApi(evaluation.current.level)
                        RiskGauge(
                            evaluation.current.overall, level, size = 116.dp, strokeWidth = 11.dp,
                            scoreStyle = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.alpha(if (evaluating) 0.5f else 1f),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.live_risk_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            RiskChip(level)
                            Text(crowdText(evaluation.current.crowdSize), style = MaterialTheme.typography.bodySmall)
                            if (error != null) {
                                Text(error.asString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                            }
                        }
                    }
                    error != null -> Column(Modifier.padding(vertical = 8.dp)) {
                        Text(error.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                    }
                    else -> Text(stringResource(R.string.live_risk_calculating), modifier = Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
