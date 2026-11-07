package com.wadii.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Envelope of every `/api/v1` JSON response (API_REFERENCE §1.1, backend `common/api/ApiResponse`).
 * Null fields are omitted by the server, so everything except `success` and `statusCode` is optional.
 */
@Serializable
data class ApiEnvelope<T>(
    @SerialName("success") val success: Boolean = false,
    @SerialName("code") val code: String? = null,
    @SerialName("message") val message: String? = null,
    @SerialName("data") val data: T? = null,
    @SerialName("statusCode") val statusCode: Int = 0,
    @SerialName("details") val details: Map<String, String>? = null,
    @SerialName("timestamp") val timestamp: String? = null
)

/** Paged list payload (§1.4, backend `PageResponse`). Pages start at 0. */
@Serializable
data class PageDto<T>(
    @SerialName("items") val items: List<T> = emptyList(),
    @SerialName("page") val page: Int = 0,
    @SerialName("size") val size: Int = 20,
    @SerialName("totalItems") val totalItems: Long = 0,
    @SerialName("totalPages") val totalPages: Int = 0
)

/** A page already mapped to domain models. */
data class Page<T>(
    val items: List<T>,
    val page: Int,
    val size: Int,
    val totalItems: Long,
    val totalPages: Int
) {
    val isLast: Boolean get() = page + 1 >= totalPages

    companion object {
        fun <T> empty(): Page<T> = Page(emptyList(), 0, 20, 0, 0)
    }
}

fun <D, T> PageDto<D>.map(mapper: (D) -> T): Page<T> = Page(items.map(mapper), page, size, totalItems, totalPages)

/** Body for endpoints that take no JSON but are POSTs; keeps call sites explicit. */
@Serializable
class EmptyBody
