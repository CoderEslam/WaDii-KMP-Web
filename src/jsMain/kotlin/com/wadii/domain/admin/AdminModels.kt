package com.wadii.domain.admin

import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.domain.shared.ProviderStatus
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.ui.Tone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/*
 * Admin console models (API_V1 §14). Shapes the contract leaves open (providers, fraud flags, audit entries) are
 * decoded tolerantly in data/admin and arrive here with nullable fields.
 */

/** Display name of an admin sub-role. */
val AdminRole.label: String
    get() = tr(
        when (this) {
            AdminRole.SUPER_ADMIN -> "Super admin"
            AdminRole.SUPPORT_ADMIN -> "Support"
            AdminRole.FINANCE_ADMIN -> "Finance"
            AdminRole.CONTENT_ADMIN -> "Content"
        }
    )

// ── Users (§14 Users, §1 Me.status) ────────────────────────────────────────────────────────────────
enum class AccountStatus(private val en: String, val tone: Tone) {
    ACTIVE("Active", Tone.OK), SUSPENDED("Suspended", Tone.WARN), BANNED("Banned", Tone.BAD), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
    companion object { val selectable = listOf(ACTIVE, SUSPENDED, BANNED) }
}

data class AdminUser(
    val id: Long,
    val fullName: String,
    val email: String,
    val phone: String?,
    val status: AccountStatus,
    val admin: Boolean,
    val adminRoles: List<AdminRole>,
    val providerId: Long?,
    val applicationStatus: ApplicationStatus?,
    val createdAt: String?
)

// ── Providers (§14 Providers; item shape not specified by the contract) ────────────────────────────
data class AdminProvider(
    val providerId: Long,
    val businessName: String,
    val phone: String?,
    val areaId: Long?,
    val applicationStatus: ApplicationStatus,
    val providerStatus: ProviderStatus,
    val ratingAverage: Double?,
    val ratingCount: Int?,
    val completedOrders: Int?,
    val createdAt: String?
)

// ── Config (§14 Config) ────────────────────────────────────────────────────────────────────────────
enum class ConfigKey(private val en: String, private val about: String, val financial: Boolean) {
    MARKETPLACE("Marketplace", "Response deadlines, offer validity and no-show grace.", false),
    COMMISSION("Commission", "How much WaDii takes per completed order and who pays it.", true),
    SUBSCRIPTION("Subscription", "Monthly provider subscription price, reminders and grace period.", true),
    SELLER("Seller", "Used-item listing limits, duration and seller fees.", true);
    val label: String get() = tr(en)
    val description: String get() = tr(about)
}

data class ConfigVersion(
    val id: Long,
    val key: String,
    val payload: JsonObject,
    val effectiveFrom: String?,
    val createdByUserId: Long?,
    val reason: String?,
    val createdAt: String?
)

data class ConfigHistory(val current: ConfigVersion?, val history: List<ConfigVersion>)

// ── Reports (§14 Reports) ──────────────────────────────────────────────────────────────────────────
data class SummaryRequests(val total: Long, val byStatus: Map<String, Double>)
data class SummaryOrders(val total: Long, val byStatus: Map<String, Double>, val byCategory: Map<String, Double>)
data class SummaryUsers(val total: Long, val newInRange: Long, val providersVerified: Long, val pendingApplications: Long)
data class SummaryFinance(
    val commissionAccrued: Double, val commissionSettled: Double,
    val subscriptionDue: Double, val subscriptionSettled: Double,
    val sellerFeesDue: Double, val sellerFeesSettled: Double,
    val overdueProviders: Long
)
data class SummaryTrust(val openDisputes: Long, val openFraudFlags: Long, val openWarrantyClaims: Long, val cancellations: Long, val noShows: Long)

data class AdminSummary(
    val from: String?,
    val to: String?,
    val requests: SummaryRequests,
    val orders: SummaryOrders,
    val users: SummaryUsers,
    val finance: SummaryFinance,
    val trust: SummaryTrust
)

// ── Subscriptions (§14 Subscriptions) ──────────────────────────────────────────────────────────────
data class AdminSubscription(val providerId: Long, val businessName: String, val subscription: ProviderSubscription)

// ── Fraud flags (§14 Fraud; item shape not specified by the contract) ──────────────────────────────
enum class FraudFlagStatus(private val en: String, val tone: Tone) {
    OPEN("Open", Tone.WARN), DISMISSED("Dismissed", Tone.MUTED), ACTIONED("Action taken", Tone.BAD), UNKNOWN("Unknown", Tone.MUTED);
    val label: String get() = tr(en)
    companion object { val selectable = listOf(OPEN, DISMISSED, ACTIONED) }
}

enum class FraudFlagType(private val en: String) {
    PROVIDER_CANCELLATIONS("Provider cancellations"), CUSTOMER_CANCELLATIONS("Customer cancellations"),
    EXCESSIVE_DISPUTES("Too many disputes"), CASH_CONFLICT("Cash conflict"), DUPLICATE_LISTING("Duplicate listing"),
    MANUAL("Raised by an admin"), UNKNOWN("Unknown");
    val label: String get() = tr(en)
}

data class FraudFlag(
    val id: Long,
    val type: FraudFlagType,
    val subjectUserId: Long?,
    val note: String?,
    val status: FraudFlagStatus,
    val reviewNote: String?,
    val reviewedAt: String?,
    val createdAt: String?
)

// ── Audit (§14 Audit; item shape not specified by the contract) ────────────────────────────────────
data class AuditEntry(
    val id: Long,
    val actorUserId: Long?,
    val action: String,
    val entityType: String?,
    val entityId: Long?,
    val details: JsonElement?,
    val ip: String?,
    val createdAt: String?
)
