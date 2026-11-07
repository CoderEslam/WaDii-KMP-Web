package com.wadii.core.network

import com.wadii.core.UploadFile
import com.wadii.core.i18n.I18n
import com.wadii.core.session.Session
import com.wadii.utils.RequestState
import com.wadii.utils.StatusCode
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.util.date.GMTDate
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.w3c.dom.url.URL
import org.w3c.fetch.RequestInit

/** The one JSON configuration for the `/api/v1` client. */
val apiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
}

fun createApiHttpClient(): HttpClient = HttpClient(Js) {
    expectSuccess = false
    install(HttpTimeout) {
        requestTimeoutMillis = 30_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 30_000
    }
    install(DefaultRequest) {
        Session.token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        header(HttpHeaders.AcceptLanguage, I18n.language.code)
    }
}

/**
 * Every `/api/v1` call goes through here (API_REFERENCE §1). It:
 * - sends the JWT (the only identity the server trusts),
 * - treats any 2xx as success and unwraps `data` from the envelope,
 * - turns failures into a [RequestState.Error] with a user-facing message, the business `code` and field `details`,
 * - ends the session on 401 / suspended account, so every screen falls back to sign-in instead of looping.
 *
 * Repositories call it; ViewModels never build URLs.
 */
class ApiClient(@PublishedApi internal val http: HttpClient) {

    suspend inline fun <reified T> get(path: String, query: Map<String, Any?> = emptyMap()): RequestState<T> =
        call { get(ApiConfig.url(path)) { params(query) } }

    suspend inline fun <reified B, reified T> post(path: String, body: B, query: Map<String, Any?> = emptyMap()): RequestState<T> =
        call { post(ApiConfig.url(path)) { params(query); contentType(ContentType.Application.Json); setBody(apiJson.encodeToString(kotlinx.serialization.serializer<B>(), body)) } }

    /** POST without a body (actions such as `/accept`, `/start`). */
    suspend inline fun <reified T> post(path: String, query: Map<String, Any?> = emptyMap()): RequestState<T> =
        call { post(ApiConfig.url(path)) { params(query) } }

    suspend inline fun <reified B, reified T> put(path: String, body: B, query: Map<String, Any?> = emptyMap()): RequestState<T> =
        call { put(ApiConfig.url(path)) { params(query); contentType(ContentType.Application.Json); setBody(apiJson.encodeToString(kotlinx.serialization.serializer<B>(), body)) } }

    suspend inline fun <reified T> put(path: String, query: Map<String, Any?> = emptyMap()): RequestState<T> =
        call { put(ApiConfig.url(path)) { params(query) } }

    suspend inline fun <reified B, reified T> patch(path: String, body: B): RequestState<T> =
        call { patch(ApiConfig.url(path)) { contentType(ContentType.Application.Json); setBody(apiJson.encodeToString(kotlinx.serialization.serializer<B>(), body)) } }

    suspend inline fun <reified T> delete(path: String, query: Map<String, Any?> = emptyMap()): RequestState<T> =
        call { delete(ApiConfig.url(path)) { params(query) } }

    /**
     * Multipart upload (§1.8): the file goes in part `file` with its real MIME type and extension (the server checks
     * extension, declared type and magic bytes against each other); [fields] are extra text parts, nulls skipped.
     */
    suspend inline fun <reified T> upload(
        path: String,
        file: UploadFile?,
        fields: Map<String, String?> = emptyMap(),
        query: Map<String, Any?> = emptyMap()
    ): RequestState<T> = call {
        post(ApiConfig.url(path)) {
            params(query)
            setBody(MultiPartFormDataContent(formData {
                fields.forEach { (k, v) -> if (v != null) append(k, v) }
                if (file != null) {
                    append("file", file.bytes, Headers.build {
                        append(HttpHeaders.ContentType, file.type)
                        append(HttpHeaders.ContentDisposition, "filename=\"upload_${GMTDate().timestamp}.${file.extension}\"")
                    })
                }
            }))
        }
    }

    /**
     * Private files (proofs, documents, evidence, attachments, chat media) are only served to authorized callers
     * with the Bearer token, so a plain `<img src>` can't load them. Returns a short-lived object URL, or null.
     */
    suspend fun privateFileUrl(path: String): String? = try {
        val headers = js("({})")
        Session.token?.let { headers["Authorization"] = "Bearer $it" }
        val response = window.fetch(ApiConfig.url(path), RequestInit(headers = headers)).await()
        if (response.ok) URL.createObjectURL(response.blob().await()) else null
    } catch (e: Throwable) {
        null
    }

    @PublishedApi
    internal fun HttpRequestBuilder.params(query: Map<String, Any?>) {
        query.forEach { (k, v) ->
            when (v) {
                null -> {}
                is Collection<*> -> if (v.isNotEmpty()) parameter(k, v.joinToString(","))
                else -> parameter(k, v.toString())
            }
        }
    }

    @PublishedApi
    internal suspend inline fun <reified T> call(crossinline request: suspend HttpClient.() -> HttpResponse): RequestState<T> {
        val response = try {
            http.request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return RequestState.Error(ErrorCodes.messageFor(ErrorCodes.NETWORK, null, 0), StatusCode.Unknown, ErrorCodes.NETWORK)
        }
        val text = try { response.bodyAsText() } catch (e: Throwable) { "" }
        val status = response.status.value
        if (status !in 200..299) return failure(status, text)
        if (T::class == Unit::class) return RequestState.Success(Unit as T)
        return try {
            val envelope = apiJson.decodeFromString<ApiEnvelope<T>>(text)
            val data = envelope.data
                ?: return RequestState.Error(ErrorCodes.messageFor(ErrorCodes.PARSE, envelope.message, status), statusOf(status), ErrorCodes.PARSE)
            RequestState.Success(data)
        } catch (e: Throwable) {
            console.error("WaDii: could not decode ${response.call.request.url}", e)
            RequestState.Error(ErrorCodes.messageFor(ErrorCodes.PARSE, null, status), statusOf(status), ErrorCodes.PARSE)
        }
    }

    @PublishedApi
    internal fun failure(status: Int, text: String): RequestState.Error {
        val envelope = try { apiJson.decodeFromString<ApiEnvelope<JsonElement>>(text) } catch (e: Throwable) { null }
        val code = envelope?.code
        val message = ErrorCodes.messageFor(code, envelope?.message, status)
        // INVALID_CREDENTIALS answers a password check (sign-in, change password), not a bad token, so the session stands.
        if (Session.token != null && code != ErrorCodes.INVALID_CREDENTIALS && (status == 401 || code in ErrorCodes.sessionEnded)) {
            Session.end(message)
        }
        return RequestState.Error(message, statusOf(status), code, envelope?.details.orEmpty())
    }

    @PublishedApi
    internal fun statusOf(status: Int): StatusCode = StatusCode.entries.firstOrNull { it.code == status } ?: StatusCode.Unknown
}
