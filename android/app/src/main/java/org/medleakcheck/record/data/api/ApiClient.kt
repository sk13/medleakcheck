package org.medleakcheck.record.data.api

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** The one Json configuration for the whole app (also used by the unit tests to decode the sample files). */
@OptIn(ExperimentalSerializationApi::class)
val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    namingStrategy = JsonNamingStrategy.SnakeCase
    isLenient = true
}

/**
 * Thin OkHttp wrapper: builds the URL from the configurable server address, adds the bearer token,
 * maps HTTP errors to [ApiException] and signs the user out on 401. Cancelling the calling coroutine
 * cancels the HTTP call (used to drop stale live-risk evaluations).
 */
class ApiClient(
    private val baseUrl: () -> String,
    private val token: () -> String?,
    private val onUnauthorized: () -> Unit,
    private val http: OkHttpClient = defaultHttpClient(),
) {
    suspend inline fun <reified T> get(path: String, auth: Boolean = true): T =
        decode(execute("GET", path, null, auth))

    suspend inline fun <reified Req, reified Res> post(path: String, body: Req, auth: Boolean = true): Res =
        decode(execute("POST", path, ApiJson.encodeToString(body), auth))

    suspend inline fun <reified Res> postEmpty(path: String, auth: Boolean = true): Res =
        decode(execute("POST", path, "{}", auth))

    suspend fun postNoContent(path: String) {
        execute("POST", path, "{}", true)
    }

    inline fun <reified T> decode(text: String): T = try {
        ApiJson.decodeFromString<T>(text)
    } catch (e: SerializationException) {
        throw ApiException(ApiException.Kind.PARSE, 0, "Unexpected answer from the server: ${e.message}", e)
    } catch (e: IllegalArgumentException) {
        throw ApiException(ApiException.Kind.PARSE, 0, "Unexpected answer from the server: ${e.message}", e)
    }

    /** Runs the request on [Dispatchers.IO] and returns the raw body text of a 2xx answer. */
    suspend fun execute(method: String, path: String, jsonBody: String?, auth: Boolean): String =
        withContext(Dispatchers.IO) {
            val url = (normalizeServerUrl(baseUrl()) + path).toHttpUrlOrNull()
                ?: throw ApiException(ApiException.Kind.NETWORK, 0, "Invalid server address: ${baseUrl()}")
            val builder = Request.Builder().url(url).header("Accept", "application/json")
            if (auth) token()?.let { builder.header("Authorization", "Bearer $it") }
            builder.method(method, jsonBody?.toRequestBody(JSON_MEDIA))
            val response = await(http.newCall(builder.build()))
            response.use { r ->
                val text = r.body?.string().orEmpty()
                if (r.isSuccessful) return@withContext text
                val detail = parseErrorDetail(text)
                val kind = when (r.code) {
                    401 -> ApiException.Kind.UNAUTHORIZED
                    404 -> ApiException.Kind.NOT_FOUND
                    409 -> ApiException.Kind.CONFLICT
                    422 -> ApiException.Kind.UNPROCESSABLE
                    else -> ApiException.Kind.SERVER
                }
                if (kind == ApiException.Kind.UNAUTHORIZED && auth) onUnauthorized()
                throw ApiException(kind, r.code, detail ?: "HTTP ${r.code}")
            }
        }

    private suspend fun await(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(ApiException(ApiException.Kind.NETWORK, 0, e.message ?: e.javaClass.simpleName, e))
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Normalises what the user typed into the server field: trims, adds `http://` when the scheme is missing and
 * removes trailing slashes. Returns the cleaned string (validity is checked when the request is built).
 */
fun normalizeServerUrl(input: String): String {
    var s = input.trim()
    if (s.isEmpty()) return s
    if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) s = "http://$s"
    return s.trimEnd('/')
}

/** True if [normalizeServerUrl] yields something OkHttp can use as a base URL. */
fun isValidServerUrl(input: String): Boolean = normalizeServerUrl(input).let { it.isNotEmpty() && it.toHttpUrlOrNull() != null }

/**
 * FastAPI errors look like `{"detail": "text"}` or `{"detail": [{"loc": [...], "msg": "text", ...}]}`.
 * Returns a readable message, or null if nothing useful is in the body.
 */
fun parseErrorDetail(body: String?): String? {
    if (body.isNullOrBlank()) return null
    return try {
        val root = ApiJson.parseToJsonElement(body)
        val detail = (root as? JsonObject)?.get("detail") ?: return null
        when (detail) {
            is JsonPrimitive -> detail.contentOrNull
            is JsonArray -> detail.mapNotNull { (it as? JsonObject)?.get("msg")?.let { m -> (m as? JsonPrimitive)?.contentOrNull } }
                .joinToString("; ").ifBlank { null }
            else -> null
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
