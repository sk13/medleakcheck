package org.medleakcheck.record.ui.screens.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.domain.RecordGrouping
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.EmptyView
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.LabeledText
import org.medleakcheck.record.ui.components.LeakedChip
import org.medleakcheck.record.ui.components.ResourceContent
import org.medleakcheck.record.ui.components.ScreenScaffold
import org.medleakcheck.record.ui.components.WarningBanner
import org.medleakcheck.record.ui.screens.main.MainViewModel

/** Records of one category; tap a record for the detail bottom sheet. */
@Composable
fun CategoryScreen(vm: MainViewModel, category: String, onBack: () -> Unit) {
    val records by vm.records.collectAsStateWithLifecycle()
    CategoryContent(records, category, onBack, vm::retryRecords)
}

@Composable
fun CategoryContent(records: Resource<List<RecordItem>>, category: String, onBack: () -> Unit, onRetry: () -> Unit) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val inCategory = records.data?.let { RecordGrouping.inCategory(it, category) }.orEmpty()
    val title = inCategory.firstOrNull()?.categoryLabel ?: stringResource(R.string.record)

    ScreenScaffold(title = title, onBack = onBack) { padding ->
        ResourceContent(records, onRetry, Modifier.fillMaxSize().padding(padding)) {
            if (inCategory.isEmpty()) {
                EmptyView(stringResource(R.string.category_empty))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(inCategory, key = { it.id }) { record -> RecordRow(record) { selectedId = record.id } }
                }
            }
        }
    }

    inCategory.firstOrNull { it.id == selectedId }?.let { record ->
        RecordDetailSheet(record, onDismiss = { selectedId = null })
    }
}

@Composable
private fun RecordRow(record: RecordItem, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(record.title, style = MaterialTheme.typography.titleSmall)
                if (!record.value.isNullOrBlank()) Text(record.value, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.record_date_source, formatDate(record.date), record.sourceName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (record.leaked) LeakedChip()
        }
    }
}

/** Detail of one record: title, value, detail, date, custodian, meta - and a prominent warning if it leaked. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordDetailSheet(record: RecordItem, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(record.title, style = MaterialTheme.typography.titleLarge)
            if (record.leaked) {
                record.leakedIn.forEach { ref ->
                    WarningBanner(
                        title = stringResource(R.string.record_leak_warning_title),
                        text = stringResource(R.string.record_leak_warning, ref.title, formatDate(ref.date)),
                    )
                }
                if (record.leakedIn.isEmpty()) WarningBanner(text = stringResource(R.string.record_leak_warning_unknown))
            }
            if (!record.value.isNullOrBlank()) {
                Text(record.value, style = MaterialTheme.typography.headlineSmall)
            }
            if (!record.detail.isNullOrBlank()) {
                Text(record.detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
            LabeledText(stringResource(R.string.record_date), formatDate(record.date))
            LabeledText(stringResource(R.string.record_custodian), record.sourceName)
            LabeledText(stringResource(R.string.record_category), record.categoryLabel)
            val meta = record.metaText()
            if (meta.isNotEmpty()) {
                Text(stringResource(R.string.record_meta), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    meta.forEach { (k, v) -> InfoPill("$k: $v") }
                }
            }
            LabeledText(stringResource(R.string.record_id), record.id)
        }
    }
}
