package org.medleakcheck.record.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.BuildConfig
import org.medleakcheck.record.R
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.ui.components.ServerUrlEditor

/** Settings: backend address (emulator vs. phone on the LAN), who is signed in, sign out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    serverUrl: String,
    basicAuth: BasicAuth?,
    patientName: String?,
    onSaveServer: (String, BasicAuth?) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleLarge)
            if (patientName != null) {
                Text(stringResource(R.string.signed_in_as, patientName), style = MaterialTheme.typography.bodyLarge)
            }
            ServerUrlEditor(serverUrl, basicAuth, onSave = { url, auth -> onSaveServer(url, auth); onDismiss() })
            HorizontalDivider()
            OutlinedButton(onClick = { onSignOut(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sign_out)) }
            Text(stringResource(R.string.disclaimer_synthetic), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
