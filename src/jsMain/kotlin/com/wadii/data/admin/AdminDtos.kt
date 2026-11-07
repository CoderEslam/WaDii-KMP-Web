package com.wadii.data.admin

import com.wadii.data.shared.ProviderSubscriptionDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/*
 * Wire shapes of API_V1 §14 with the contract's field names. Where the contract does not specify an item shape
 * (providers, fraud flags, audit entries) every field is optional and a few likely aliases are accepted.
 */

@Serializable
data class AdminUserDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("fullName") val fullName: String = "",
    @SerialName("email") val email: String = "",
    @SerialName("phone") val phone: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("admin") val admin: Boolean = false,
    @SerialName("adminRoles") val adminRoles: List<String> = emptyList(),
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("applicationStatus") val applicationStatus: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

/** `GET /admin/providers` item. Not specified by the contract: decoded tolerantly. */
@Serializable
data class AdminProviderDto(
    @SerialName("id") val id: Long? = null,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("businessName") val businessName: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("areaId") val areaId: Long? = null,
    @SerialName("applicationStatus") val applicationStatus: String? = null,
    @SerialName("providerStatus") val providerStatus: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("ratingAverage") val ratingAverage: Double? = null,
    @SerialName("ratingCount") val ratingCount: Int? = null,
    @SerialName("completedOrders") val completedOrders: Int? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class ConfigVersionDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("key") val key: String = "",
    @SerialName("payload") val payload: JsonObject = JsonObject(emptyMap()),
    @SerialName("effectiveFrom") val effectiveFrom: String? = null,
    @SerialName("createdByUserId") val createdByUserId: Long? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class ConfigHistoryDto(
    @SerialName("current") val current: ConfigVersionDto? = null,
    @SerialName("history") val history: List<ConfigVersionDto> = emptyList()
)

@Serializable
data class SummaryRequestsDto(
    @SerialName("total") val total: Long = 0,
    @SerialName("byStatus") val byStatus: Map<String, Double> = emptyMap()
)

@Serializable
data class SummaryOrdersDto(
    @SerialName("total") val total: Long = 0,
    @SerialName("byStatus") val byStatus: Map<String, Double> = emptyMap(),
    @SerialName("byCategory") val byCategory: Map<String, Double> = emptyMap()
)

@Serializable
data class SummaryUsersDto(
    @SerialName("total") val total: Long = 0,
    @SerialName("newInRange") val newInRange: Long = 0,
    @SerialName("providersVerified") val providersVerified: Long = 0,
    @SerialName("pendingApplications") val pendingApplications: Long = 0
)

@Serializable
data class SummaryFinanceDto(
    @SerialName("commissionAccrued") val commissionAccrued: Double = 0.0,
    @SerialName("commissionSettled") val commissionSettled: Double = 0.0,
    @SerialName("subscriptionDue") val subscriptionDue: Double = 0.0,
    @SerialName("subscriptionSettled") val subscriptionSettled: Double = 0.0,
    @SerialName("sellerFeesDue") val sellerFeesDue: Double = 0.0,
    @SerialName("sellerFeesSettled") val sellerFeesSettled: Double = 0.0,
    @SerialName("overdueProviders") val overdueProviders: Long = 0
)

@Serializable
data class SummaryTrustDto(
    @SerialName("openDisputes") val openDisputes: Long = 0,
    @SerialName("openFraudFlags") val openFraudFlags: Long = 0,
    @SerialName("openWarrantyClaims") val openWarrantyClaims: Long = 0,
    @SerialName("cancellations") val cancellations: Long = 0,
    @SerialName("noShows") val noShows: Long = 0
)

@Serializable
data class SummaryDto(
    @SerialName("from") val from: String? = null,
    @SerialName("to") val to: String? = null,
    @SerialName("requests") val requests: SummaryRequestsDto = SummaryRequestsDto(),
    @SerialName("orders") val orders: SummaryOrdersDto = SummaryOrdersDto(),
    @SerialName("users") val users: SummaryUsersDto = SummaryUsersDto(),
    @SerialName("finance") val finance: SummaryFinanceDto = SummaryFinanceDto(),
    @SerialName("trust") val trust: SummaryTrustDto = SummaryTrustDto()
)

/** `{providerId, businessName, …ProviderSubscription}`: the subscription fields are flattened into the row. */
@Serializable
data class AdminSubscriptionDto(
    @SerialName("providerId") val providerId: Long = 0,
    @SerialName("businessName") val businessName: String = "",
    @SerialName("status") val status: String? = null,
    @SerialName("monthlyPrice") val monthlyPrice: Double = 0.0,
    @SerialName("currentPeriodStart") val currentPeriodStart: String? = null,
    @SerialName("nextDueDate") val nextDueDate: String? = null,
    @SerialName("graceEndsOn") val graceEndsOn: String? = null,
    @SerialName("exemptUntil") val exemptUntil: String? = null,
    @SerialName("lastPaidAt") val lastPaidAt: String? = null
) {
    fun subscription() = ProviderSubscriptionDto(status, monthlyPrice, currentPeriodStart, nextDueDate, graceEndsOn, exemptUntil, lastPaidAt)
}

/** `GET /admin/fraud-flags` item. Not specified by the contract: decoded tolerantly. */
@Serializable
data class FraudFlagDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String? = null,
    @SerialName("source") val source: String? = null,
    @SerialName("subjectUserId") val subjectUserId: Long? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("details") val details: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("reviewNote") val reviewNote: String? = null,
    @SerialName("reviewedAt") val reviewedAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

/** `GET /admin/audit` item. Not specified by the contract: decoded tolerantly. */
@Serializable
data class AuditEntryDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("actorUserId") val actorUserId: Long? = null,
    @SerialName("actorId") val actorId: Long? = null,
    @SerialName("action") val action: String? = null,
    @SerialName("entityType") val entityType: String? = null,
    @SerialName("entityId") val entityId: Long? = null,
    @SerialName("details") val details: JsonElement? = null,
    @SerialName("payload") val payload: JsonElement? = null,
    @SerialName("ip") val ip: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

// ── Bodies ─────────────────────────────────────────────────────────────────────────────────────────

@Serializable
data class CreateAdminBody(
    @SerialName("fullName") val fullName: String,
    @SerialName("email") val email: String,
    @SerialName("phone") val phone: String,
    @SerialName("password") val password: String,
    @SerialName("roles") val roles: List<String>
)

@Serializable
data class RolesBody(@SerialName("roles") val roles: List<String>)

@Serializable
data class CategoryBody(
    @SerialName("nameEn") val nameEn: String,
    @SerialName("nameAr") val nameAr: String,
    @SerialName("vehicleRequired") val vehicleRequired: Boolean,
    @SerialName("active") val active: Boolean,
    @SerialName("sortOrder") val sortOrder: Int
)

@Serializable
data class ConfigBody(
    @SerialName("payload") val payload: JsonObject,
    @SerialName("effectiveFrom") val effectiveFrom: String? = null,
    @SerialName("reason") val reason: String
)

@Serializable
data class ResolveDisputeBody(
    @SerialName("outcome") val outcome: String,
    @SerialName("note") val note: String,
    @SerialName("finalAmount") val finalAmount: Double? = null
)

@Serializable
data class SubjectFlagBody(@SerialName("subjectUserId") val subjectUserId: Long, @SerialName("note") val note: String)

@Serializable
data class PaymentBody(
    @SerialName("amount") val amount: Double,
    @SerialName("paidOn") val paidOn: String,
    @SerialName("method") val method: String,
    @SerialName("reference") val reference: String? = null
)

@Serializable
data class ExemptionBody(
    @SerialName("months") val months: Int? = null,
    @SerialName("until") val until: String? = null,
    @SerialName("reason") val reason: String
)

@Serializable
data class SettleBody(
    @SerialName("method") val method: String,
    @SerialName("reference") val reference: String? = null,
    @SerialName("note") val note: String? = null
)

@Serializable
data class AdjustmentBody(
    @SerialName("payerUserId") val payerUserId: Long,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("amount") val amount: Double,
    @SerialName("note") val note: String
)
