package org.medleakcheck.record.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.api.isValidBasicUsername
import org.medleakcheck.record.data.api.isValidServerUrl

/**
 * Backend address plus optional HTTP Basic credentials (login screen and settings sheet). The credentials are only needed when the
 * server, or the reverse proxy in front of it, protects the whole site with Basic auth; an empty user name means "none".
 */
@Composable
fun ServerUrlEditor(
    current: String,
    currentAuth: BasicAuth?,
    onSave: (String, BasicAuth?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable(current) { mutableStateOf(current) }
    var user by rememberSaveable(currentAuth?.username) { mutableStateOf(currentAuth?.username.orEmpty()) }
    // not rememberSaveable: a password must not end up in the saved instance state
    var password by remember(currentAuth?.password) { mutableStateOf(currentAuth?.password.orEmpty()) }
    val valid = isValidServerUrl(text)
    val userValid = isValidBasicUsername(user)
    val newAuth = user.trim().takeIf { it.isNotEmpty() }?.let { BasicAuth(it, password) }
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.server_login), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text(stringResource(R.string.server_login_username)) },
            supportingText = {
                Text(
                    if (userValid) stringResource(R.string.server_login_hint) else stringResource(R.string.server_login_username_invalid),
                    color = if (userValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            },
            isError = !userValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.server_login_password)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = user.isNotBlank(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onSave(text, newAuth) },
            enabled = valid && userValid && (text.trim() != current || newAuth != currentAuth),
        ) {
            Text(stringResource(R.string.save_and_reload))
        }
    }
}
