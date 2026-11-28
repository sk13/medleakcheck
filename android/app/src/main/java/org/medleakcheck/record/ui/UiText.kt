package org.medleakcheck.record.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.medleakcheck.record.R
import org.medleakcheck.record.data.api.ApiException

/** Text that is either a string resource or text coming from the server (e.g. a 422 `detail`). */
sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Raw(val text: String) : UiText

    fun asString(context: Context): String = when (this) {
        is Res -> context.getString(id, *args.toTypedArray())
        is Raw -> text
    }

    @Composable
    fun asString(): String = when (this) {
        is Res -> stringResource(id, *args.toTypedArray())
        is Raw -> text
    }
}

/** Maps any failure of a repository call to something the user can read. */
fun errorText(t: Throwable): UiText = when (t) {
    is ApiException -> when (t.kind) {
        ApiException.Kind.NETWORK -> UiText.Res(R.string.error_network)
        ApiException.Kind.UNAUTHORIZED -> UiText.Res(R.string.error_session_expired)
        ApiException.Kind.BASIC_AUTH -> UiText.Res(R.string.error_server_login)
        ApiException.Kind.PARSE -> UiText.Res(R.string.error_unexpected)
        ApiException.Kind.NOT_FOUND, ApiException.Kind.CONFLICT, ApiException.Kind.UNPROCESSABLE, ApiException.Kind.SERVER ->
            UiText.Raw(t.message)
    }
    else -> UiText.Res(R.string.error_unexpected)
}

/** Load state of one piece of data. Stale data is kept while refreshing so screens do not flicker. */
data class Resource<out T>(val data: T? = null, val loading: Boolean = false, val error: UiText? = null) {
    val isInitialLoading: Boolean get() = data == null && error == null
    val isInitialError: Boolean get() = data == null && error != null
}
