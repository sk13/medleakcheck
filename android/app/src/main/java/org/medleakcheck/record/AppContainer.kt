package org.medleakcheck.record

import android.content.Context
import org.medleakcheck.record.data.RecordRepository
import org.medleakcheck.record.data.RemoteRecordRepository
import org.medleakcheck.record.data.SessionStore
import org.medleakcheck.record.data.api.ApiClient

/** Hand-rolled dependency container (the app is small; no DI framework needed). */
class AppContainer(context: Context) {
    val sessionStore = SessionStore(context.getSharedPreferences("medleakcheck_record", Context.MODE_PRIVATE))
    private val api = ApiClient(
        baseUrl = { sessionStore.serverUrl.value },
        token = { sessionStore.session.value?.token },
        // Any 401 (expired / unknown token) means: back to the login screen.
        onUnauthorized = { sessionStore.signOut(expired = true) },
    )
    val repository: RecordRepository = RemoteRecordRepository(api)
}
