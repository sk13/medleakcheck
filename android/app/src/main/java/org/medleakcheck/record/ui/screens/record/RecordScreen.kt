package org.medleakcheck.record.ui.screens.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.domain.CategorySummary
import org.medleakcheck.record.domain.RecordGrouping
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.EmptyView
import org.medleakcheck.record.ui.components.LeakedChip
import org.medleakcheck.record.ui.components.ResourceContent
import org.medleakcheck.record.ui.screens.main.MainViewModel

/** Display name of a record group (`group` field of the API). */
@Composable
fun groupLabel(group: String): String = when (group) {
    "identity" -> stringResource(R.string.group_identity)
    "demographic" -> stringResource(R.string.group_demographic)
    "clinical" -> stringResource(R.string.group_clinical)
    "administrative" -> stringResource(R.string.group_administrative)
    "sensitive" -> stringResource(R.string.group_sensitive)
    "wearable" -> stringResource(R.string.group_wearable)
    else -> group.replaceFirstChar { it.uppercase() }
}

/** Record tab: categories grouped by `group`, each with record count and a "leaked" badge. */
@Composable
fun RecordScreen(vm: MainViewModel, onCategory: (String) -> Unit) {
    val records by vm.records.collectAsStateWithLifecycle()
    RecordContent(records, onCategory, vm::retryRecords)
}

@Composable
fun RecordContent(
    records: Resource<List<RecordItem>>,
    onCategory: (String) -> Unit,
    onRetry: () -> Unit,
) {
    ResourceContent(records, onRetry, Modifier.fillMaxSize()) { list ->
        if (list.isEmpty()) {
            EmptyView(stringResource(R.string.record_empty))
            return@ResourceContent
        }
        val groups = RecordGrouping.group(list)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                val leaked = RecordGrouping.leakedCount(list)
                Text(
                    pluralStringResource(R.plurals.record_summary, list.size, list.size, leaked),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            groups.forEach { group ->
                item(key = "h-${group.group}") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(groupLabel(group.group), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (group.leakedCount > 0) LeakedChip(count = group.leakedCount)
                    }
                }
                items(group.categories, key = { "c-${it.category}" }) { cat -> CategoryRow(cat, onClick = { onCategory(cat.category) }) }
            }
        }
    }
}

@Composable
private fun CategoryRow(cat: CategorySummary, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(cat.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    pluralStringResource(R.plurals.records_count, cat.count, cat.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (cat.leakedCount > 0) LeakedChip(count = cat.leakedCount, modifier = Modifier.padding(end = 8.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
