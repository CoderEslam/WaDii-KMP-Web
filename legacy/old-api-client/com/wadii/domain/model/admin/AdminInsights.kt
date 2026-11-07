package com.wadii.domain.model.admin

import com.wadii.domain.model.notification.UserNotification
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Admin-only oversight rows (APP_GUIDE §4.6). Only the fields the dashboard reads are declared; the client
 * ignores unknown keys, so the full server objects decode into these.
 */

/** The provider as nested inside a Response or a Rate. */
@Serializable
data class InsightProvider(
    @SerialName("id") val id: Long = 0,
    @SerialName("name") val name: String = "",
    @SerialName("rate") val rate: Double = 0.0
)

/** One row of `GET /responses/show-all`. `state` is PENDING | ACCEPTED | DECLINED | CANCELED. */
@Serializable
data class AdminResponse(
    @SerialName("id") val id: Long = 0,
    @SerialName("responsesState") val state: String = "",
    @SerialName("totalPrice") val totalPrice: Double = 0.0,
    @SerialName("createdAt") val createdAt: String = "",
    @SerialName("provider") val provider: InsightProvider = InsightProvider()
)

/** One row of `GET /rate/show-all`. The server does not serialize a date or the order. */
@Serializable
data class AdminRate(
    @SerialName("id") val id: Long = 0,
    @SerialName("rate") val rate: Double = 0.0,
    @SerialName("comment") val comment: String = "",
    @SerialName("provider") val provider: InsightProvider = InsightProvider()
)

/** Who a notification in `GET /notifications/show-all` went to. */
@Serializable
data class InsightUser(
    @SerialName("id") val id: Long = 0,
    @SerialName("firstName") val firstName: String = "",
    @SerialName("lastName") val lastName: String = "",
    @SerialName("role") val role: String = ""
) {
    val fullName: String get() = "$firstName $lastName".trim()
}

/** One row of `GET /notifications/show-all`: every event the order and approval flows wrote, for every user. */
@Serializable
data class AdminNotification(
    @SerialName("id") val id: Long = 0,
    @SerialName("title") val title: String = "",
    @SerialName("body") val body: String = "",
    @SerialName("type") val type: String? = null,
    @SerialName("isRead") val isRead: Boolean = false,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("createdAt") val createdAt: String = "",
    @SerialName("user") val user: InsightUser? = null
) {
    fun asInbox() = UserNotification(id, title, body, type, isRead, orderId, createdAt)
}
