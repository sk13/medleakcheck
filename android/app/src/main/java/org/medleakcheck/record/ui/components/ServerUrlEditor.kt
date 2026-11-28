package org.medleakcheck.record.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.data.api.isValidServerUrl

/** Text field + save button for the backend address (login screen and settings sheet). */
@Composable
fun ServerUrlEditor(current: String, onSave: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable(current) { mutableStateOf(current) }
    val valid = isValidServerUrl(text)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.server_url)) },
            supportingText = {
                Text(
                    if (valid) stringResource(R.string.server_url_hint) else stringResource(R.string.server_url_invalid),
                    color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            },
            isError = !valid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { onSave(text) }, enabled = valid && text.trim() != current) {
            Text(stringResource(R.string.save_and_reload))
        }
    }
}
