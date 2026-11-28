package org.medleakcheck.record.ui.screens.research

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.screens.main.StudyRisk

/**
 * Personalised risk of a study's minimum request: a small placeholder while loading, the [RiskChip] when
 * known, a tappable "unavailable" pill on error.
 */
@Composable
fun StudyRiskChip(risk: StudyRisk?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val evaluation = risk?.resource?.data
    when {
        evaluation != null -> Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RiskChip(RiskLevel.fromApi(evaluation.current.level))
            if (risk.resource.loading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        }
        risk?.resource?.error != null -> Surface(onClick = onRetry, modifier = modifier, shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
            Text(stringResource(R.string.risk_unavailable_retry), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
        else -> Surface(modifier = modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.risk_checking), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
