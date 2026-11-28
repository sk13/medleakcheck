package org.medleakcheck.record.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.medleakcheck.record.data.api.normalizeServerUrl
import org.medleakcheck.record.data.model.AuthToken

/** The signed-in person. The token is a stateless HMAC token, so it stays valid across backend restarts. */
data class Session(val token: String, val patientId: String, val name: String, val firstName: String)

const val DEFAULT_SERVER_URL = "http://10.0.2.2:8000"

/**
 * Persists server URL, token and patient id in SharedPreferences (demo only: a real app would keep the
 * token in the Android Keystore / EncryptedSharedPreferences).
 */
class SessionStore(private val prefs: SharedPreferences) {
    private val _serverUrl = MutableStateFlow(prefs.getString(KEY_URL, null) ?: DEFAULT_SERVER_URL)
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _session = MutableStateFlow(load())
    val session: StateFlow<Session?> = _session.asStateFlow()

    fun setServerUrl(url: String) {
        val clean = normalizeServerUrl(url).ifEmpty { DEFAULT_SERVER_URL }
        prefs.edit().putString(KEY_URL, clean).apply()
        _serverUrl.value = clean
    }

    private val _expired = MutableStateFlow(false)

    /** True after the server rejected the token (HTTP 401): the login screen explains why the user was signed out. */
    val sessionExpired: StateFlow<Boolean> = _expired.asStateFlow()

    fun signIn(auth: AuthToken) {
        _expired.value = false
        val s = Session(auth.token, auth.patient.id, auth.patient.name, auth.patient.firstName.ifBlank { auth.patient.name })
        prefs.edit()
            .putString(KEY_TOKEN, s.token).putString(KEY_PATIENT, s.patientId)
            .putString(KEY_NAME, s.name).putString(KEY_FIRST, s.firstName)
            .apply()
        _session.value = s
    }

    /** [expired] = signed out because of an HTTP 401 rather than by the user. */
    fun signOut(expired: Boolean = false) {
        if (_session.value == null) return
        _expired.value = expired
        prefs.edit().remove(KEY_TOKEN).remove(KEY_PATIENT).remove(KEY_NAME).remove(KEY_FIRST).apply()
        _session.value = null
    }

    private fun load(): Session? {
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        val id = prefs.getString(KEY_PATIENT, null) ?: return null
        val name = prefs.getString(KEY_NAME, null) ?: id
        return Session(token, id, name, prefs.getString(KEY_FIRST, null) ?: name)
    }

    private companion object {
        const val KEY_URL = "server_url"
        const val KEY_TOKEN = "token"
        const val KEY_PATIENT = "patient_id"
        const val KEY_NAME = "patient_name"
        const val KEY_FIRST = "patient_first_name"
    }
}
