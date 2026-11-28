package org.medleakcheck.record.ui.screens.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.domain.ConsentSelections
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.LabeledText
import org.medleakcheck.record.ui.components.LeakedChip
import org.medleakcheck.record.ui.components.SectionHeader

/** Step 3: what exactly will be shared, the study's conditions, and the explicit "I understand" confirmations. */
@Composable
fun Step3Decide(
    state: ConsentFlowState,
    actions: ConsentFlowActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val study = state.study.data ?: return
    val shared = ConsentSelections.enabledItems(study, state.choices)
    val level = state.level
    LazyColumn(modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.step3_intro, study.displayName), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item {
            AppCard {
                SectionHeader(stringResource(R.string.summary_shared))
                shared.forEachIndexed { i, (item, levelId) ->
                    if (i > 0) HorizontalDivider()
                    val info = state.itemInfo[item.category]
                    val levelLabel = item.allowedLevels.firstOrNull { it.id == levelId }?.label ?: levelId
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.label, style = MaterialTheme.typography.titleSmall)
                            Text(levelLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (info != null && info.level == levelId && info.preview.isNotBlank()) {
                                Text(stringResource(R.string.will_share, info.preview), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (info?.leaked == true && info.hasData) LeakedChip()
                    }
                }
            }
        }
        item { ConditionsCard(study) }
        item {
            AppCard {
                SectionHeader(stringResource(R.string.ack_title))
                state.evaluation?.let { Text(it.summary, style = MaterialTheme.typography.bodyMedium) }
                CheckRow(stringResource(R.string.ack_understand), state.understood, actions.onSetUnderstood)
                if (level.needsStrongConfirmation) {
                    CheckRow(
                        stringResource(R.string.ack_understand_strong, stringResource(level.labelRes).lowercase()),
                        state.understoodStrong,
                        actions.onSetUnderstoodStrong,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConditionsCard(study: Study) {
    AppCard {
        SectionHeader(stringResource(R.string.conditions_title))
        LabeledText(stringResource(R.string.study_retention), pluralStringResource(R.plurals.years, study.retentionYears, study.retentionYears))
        LabeledText(stringResource(R.string.conditions_withdrawal), stringResource(R.string.conditions_withdrawal_text))
        LabeledText(stringResource(R.string.study_third_party), study.thirdPartySharing ?: stringResource(R.string.study_no_third_party))
        LabeledText(stringResource(R.string.study_pseudonymisation), study.pseudonymisation)
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
