package org.medleakcheck.record.ui.screens.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.model.Persona
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.UiText
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.AppIcons
import org.medleakcheck.record.ui.components.ErrorView
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.PinDialog
import org.medleakcheck.record.ui.components.ServerUrlEditor
import org.medleakcheck.record.ui.components.WarningBanner

@Composable
fun LoginScreen(vm: LoginViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val serverUrl by vm.serverUrl.collectAsStateWithLifecycle()
    val basicAuth by vm.basicAuth.collectAsStateWithLifecycle()
    val expired by vm.sessionExpired.collectAsStateWithLifecycle()
    LoginContent(
        state = state,
        serverUrl = serverUrl,
        sessionExpired = expired,
        basicAuth = basicAuth,
        onSaveServer = vm::setServer,
        onRetry = vm::loadPersonas,
        onSignIn = vm::signIn,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginContent(
    state: LoginUiState,
    serverUrl: String,
    onSaveServer: (String, BasicAuth?) -> Unit,
    onRetry: () -> Unit,
    onSignIn: (Persona) -> Unit,
    sessionExpired: Boolean = false,
    basicAuth: BasicAuth? = null,
) {
    var pinFor by rememberSaveable { mutableStateOf<String?>(null) }
    var showServer by rememberSaveable { mutableStateOf(false) }
    // the server asks for a username and password: open the place where they are entered
    LaunchedEffect(state.serverLoginRequired) { if (state.serverLoginRequired) showServer = true }
    val personas = state.personas.data.orEmpty()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp))
                        }
                    }
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 12.dp))
                    Text(
                        stringResource(R.string.login_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (sessionExpired) item { WarningBanner(text = stringResource(R.string.error_session_expired), level = RiskLevel.HIGH) }
            item {
                AppCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.server_url), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(serverUrl, style = MaterialTheme.typography.bodyMedium)
                            if (basicAuth != null) {
                                Text(
                                    stringResource(R.string.server_login_as, basicAuth.username),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TextButton(onClick = { showServer = !showServer }) {
                            Text(stringResource(if (showServer) R.string.close else R.string.change))
                        }
                    }
                    if (showServer) ServerUrlEditor(serverUrl, basicAuth, onSave = { url, auth -> onSaveServer(url, auth); showServer = false })
                }
            }
            item { Text(stringResource(R.string.login_choose_person), style = MaterialTheme.typography.titleMedium) }
            state.signInError?.let { err -> item { ErrorLine(err) } }
            when {
                state.personas.isInitialLoading -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                state.personas.isInitialError -> item {
                    ErrorView(state.personas.error!!.asString(), onRetry, Modifier.fillMaxWidth())
                }
                else -> items(personas, key = { it.id }) { persona ->
                    PersonaCard(persona, signingIn = state.signingInId == persona.id, enabled = state.signingInId == null) { pinFor = persona.id }
                }
            }
            item {
                Text(
                    stringResource(R.string.disclaimer_synthetic),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
    }

    pinFor?.let { id ->
        val persona = personas.firstOrNull { it.id == id }
        if (persona == null) {
            pinFor = null
        } else {
            PinDialog(
                title = stringResource(R.string.pin_title, persona.name),
                message = stringResource(R.string.pin_login_message),
                confirmLabel = stringResource(R.string.sign_in),
                onConfirm = { pinFor = null; onSignIn(persona) },
                onDismiss = { pinFor = null },
            )
        }
    }
}

@Composable
private fun ErrorLine(text: UiText) {
    Text(text.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonaCard(persona: Persona, signingIn: Boolean, enabled: Boolean, onClick: () -> Unit) {
    AppCard(onClick = if (enabled) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(persona.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.persona_age_city, persona.age, persona.city),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (signingIn) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        Text(persona.blurb, style = MaterialTheme.typography.bodyMedium)
        if (persona.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                persona.tags.forEach { InfoPill(it) }
            }
        }
    }
}
