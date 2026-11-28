package org.medleakcheck.record.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.ui.screens.login.LoginViewModel

/**
 * Simulated identity confirmation: a 4-digit PIN (any four digits are accepted; the value is never stored or
 * sent) or the "fingerprint" button. Used for sign-in and to confirm giving consent.
 */
@Composable
fun PinDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    allowFingerprint: Boolean = false,
) {
    var pin by rememberSaveable { mutableStateOf("") }
    val valid = LoginViewModel.isValidPin(pin)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { v -> pin = v.filter { it in '0'..'9' }.take(4) },
                    label = { Text(stringResource(R.string.pin_label)) },
                    supportingText = { Text(stringResource(R.string.pin_hint)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 64.dp),
                )
                if (allowFingerprint) {
                    TextButton(onClick = onConfirm) { Text(stringResource(R.string.use_fingerprint)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = valid) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
