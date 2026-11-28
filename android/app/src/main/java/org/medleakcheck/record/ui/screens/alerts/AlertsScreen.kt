package org.medleakcheck.record.ui.screens.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.domain.Alerts
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.EmptyView
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.ResourceContent
import org.medleakcheck.record.ui.components.ScreenScaffold
import org.medleakcheck.record.ui.screens.main.MainViewModel

@Composable
fun AlertsScreen(vm: MainViewModel, onBack: () -> Unit, onAlert: (AlertItem) -> Unit) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    AlertsContent(alerts, onBack, onAlert, onMarkAllRead = vm::markAllAlertsRead, onRetry = vm::retryAlerts)
}

@Composable
fun AlertsContent(
    alerts: Resource<List<AlertItem>>,
    onBack: () -> Unit,
    onAlert: (AlertItem) -> Unit,
    onMarkAllRead: () -> Unit,
    onRetry: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.alerts),
        onBack = onBack,
        actions = {
            TextButton(onClick = onMarkAllRead, enabled = Alerts.unreadCount(alerts.data) > 0) { Text(stringResource(R.string.mark_all_read)) }
        },
    ) { padding ->
        ResourceContent(alerts, onRetry, Modifier.fillMaxSize().padding(padding)) { list ->
            if (list.isEmpty()) {
                EmptyView(stringResource(R.string.alerts_empty))
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { alert -> AlertCard(alert, onClick = { onAlert(alert) }) }
                }
            }
        }
    }
}

@Composable
private fun AlertCard(alert: AlertItem, onClick: () -> Unit) {
    AppCard(
        onClick = onClick,
        containerColor = if (alert.read) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(alert.title, style = MaterialTheme.typography.titleSmall)
                if (alert.body.isNotBlank()) Text(alert.body, style = MaterialTheme.typography.bodyMedium)
                Text(formatDate(alert.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!alert.read) InfoPill(stringResource(R.string.alert_new), emphasized = true)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
