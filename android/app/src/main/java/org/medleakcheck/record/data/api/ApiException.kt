package org.medleakcheck.record.data.api

/** Everything that can go wrong when talking to the backend, as one exception type the UI can map to a message. */
class ApiException(
    val kind: Kind,
    val httpCode: Int,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    enum class Kind {
        /** 401: token missing/invalid -> the app signs out. */
        UNAUTHORIZED,

        /** 401 challenging for HTTP Basic: the server / its reverse proxy wants (other) credentials. The session stays untouched. */
        BASIC_AUTH,

        /** 404 */
        NOT_FOUND,

        /** 409: e.g. consent already given. */
        CONFLICT,

        /** 422: the server rejected the payload (e.g. missing required category). */
        UNPROCESSABLE,

        /** Any other non-2xx answer. */
        SERVER,

        /** No connection / timeout / invalid URL. */
        NETWORK,

        /** The answer could not be decoded. */
        PARSE,
    }
}
