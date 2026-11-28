package org.medleakcheck.record.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.medleakcheck.record.data.RecordRepository
import org.medleakcheck.record.data.SessionStore
import org.medleakcheck.record.data.api.ApiException
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.model.Persona
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.UiText
import org.medleakcheck.record.ui.errorText

data class LoginUiState(
    val personas: Resource<List<Persona>> = Resource(loading = true),
    /** Persona currently being signed in (after the PIN dialog). */
    val signingInId: String? = null,
    val signInError: UiText? = null,
    /** The server (or its reverse proxy) asked for HTTP Basic credentials that are missing or wrong: the login screen opens the server settings. */
    val serverLoginRequired: Boolean = false,
)

/** Simulated health-ID login: pick a persona, confirm with a 4-digit PIN (any PIN, demo hint 1234). */
class LoginViewModel(
    private val repo: RecordRepository,
    private val sessionStore: SessionStore,
) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()
    val serverUrl = sessionStore.serverUrl
    val basicAuth = sessionStore.basicAuth
    val sessionExpired = sessionStore.sessionExpired

    init {
        loadPersonas()
    }

    fun loadPersonas() {
        _state.update { it.copy(personas = Resource(it.personas.data, loading = true), signInError = null) }
        viewModelScope.launch {
            try {
                val personas = repo.personas()
                _state.update { it.copy(personas = Resource(personas), serverLoginRequired = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val basic = e is ApiException && e.kind == ApiException.Kind.BASIC_AUTH
                _state.update { it.copy(personas = Resource(error = errorText(e)), serverLoginRequired = basic) }
            }
        }
    }

    fun setServer(url: String, basicAuth: BasicAuth?) {
        sessionStore.setServer(url, basicAuth)
        loadPersonas()
    }

    fun signIn(persona: Persona) {
        if (_state.value.signingInId != null) return
        _state.update { it.copy(signingInId = persona.id, signInError = null) }
        viewModelScope.launch {
            try {
                val auth = repo.demoLogin(persona.id)
                sessionStore.signIn(auth) // the root navigation reacts to the session
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(signInError = errorText(e)) }
            } finally {
                _state.update { it.copy(signingInId = null) }
            }
        }
    }

    companion object {
        /** The simulated PIN: exactly four digits. The value is never sent anywhere. */
        fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it in '0'..'9' }
    }
}
