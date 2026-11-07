package com.wadii.domain.admin

import com.wadii.core.session.AccountStatus
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Role
import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.ui.Tone

// ── Accounts (§22, backend identity/dto/UserView) ──────────────────────────────────────────────────

/** Display data for the shared session enums ([Role], [AccountStatus], [AdminRole]); the admin console reuses them. */
val Role.label: String
    get() = when (this) {
        Role.USER -> tr("Customer")
        Role.PROVIDER -> tr("Provider")
        Role.ADMIN -> tr("Admin")
        Role.UNKNOWN -> tr("Unknown")
    }

val Role.tone: Tone
    get() = when (this) {
        Role.USER -> Tone.Neutral
        Role.PROVIDER -> Tone.Info
        Role.ADMIN -> Tone.Brand
        Role.UNKNOWN -> Tone.Neutral
    }

val AccountStatus.label: String
    get() = when (this) {
        AccountStatus.ACTIVE -> tr("Active")
        AccountStatus.SUSPENDED -> tr("Suspended")
        AccountStatus.BANNED -> tr("Banned")
        AccountStatus.UNKNOWN -> tr("Unknown")
    }

val AccountStatus.tone: Tone
    get() = when (this) {
        AccountStatus.ACTIVE -> Tone.Success
        AccountStatus.SUSPENDED -> Tone.Warning
        AccountStatus.BANNED -> Tone.Danger
        AccountStatus.UNKNOWN -> Tone.Neutral
    }

val AdminRole.label: String
    get() = when (this) {
        AdminRole.SUPER_ADMIN -> tr("Super admin")
        AdminRole.SUPPORT_ADMIN -> tr("Support")
        AdminRole.CONTENT_ADMIN -> tr("Content")
        AdminRole.FINANCE_ADMIN -> tr("Finance")
    }

/** What each admin permission grants (APP_GUIDE §3), shown next to the role pickers. */
val AdminRole.grants: String
    get() = when (this) {
        AdminRole.SUPER_ADMIN -> tr("Everything, plus admin accounts and roles")
        AdminRole.SUPPORT_ADMIN -> tr("Users, providers, orders, non-financial disputes, fraud flags, audit log")
        AdminRole.CONTENT_ADMIN -> tr("Catalog, advertisements, rating moderation")
        AdminRole.FINANCE_ADMIN -> tr("Payments, refunds, payment disputes, fraud flags, audit log")
    }

/** An account as admins see it (`UserView`). */
data class AdminUser(
    val id: Long,
    val email: String,
    val firstName: String,
    val lastName: String,
    val phone: String?,
    val image: String?,
    val cityName: String?,
    val role: Role,
    val status: AccountStatus,
    val adminRoles: Set<AdminRole>,
    val createdAt: String?
) {
    val fullName: String get() = "$firstName $lastName".trim().ifBlank { email }
    val initials: String get() = listOf(firstName, lastName).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { email.take(1).uppercase() }
    val isAdmin: Boolean get() = role == Role.ADMIN
}

/** `POST /admin/users/admins` body (password 12..72 characters). */
data class NewAdmin(
    val firstName: String,
    val lastName: String?,
    val email: String,
    val password: String,
    val adminRoles: Set<AdminRole>
)

// ── Audit log (§22, backend audit/AdminAuditController.AuditLogView) ───────────────────────────────

/** Who performed an action (`ActorRole`). */
enum class ActorRole(private val en: String, val tone: Tone) {
    CUSTOMER("Customer", Tone.Neutral),
    PROVIDER("Provider", Tone.Info),
    ADMIN("Admin", Tone.Brand),
    SYSTEM("System", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** Audited actions (backend `audit/AuditAction`). The wire name is also the filter value. */
enum class AuditAction(val tone: Tone = Tone.Neutral) {
    LOGIN, LOGIN_FAILED(Tone.Warning), REGISTER, ROLE_CHANGE(Tone.Brand), ACCOUNT_STATUS_CHANGE(Tone.Warning),
    AUTHORIZATION_FAILURE(Tone.Danger),
    PROVIDER_APPROVED(Tone.Success), PROVIDER_REJECTED(Tone.Danger), PROVIDER_SUSPENDED(Tone.Warning), PROVIDER_REACTIVATED(Tone.Success),
    POLICY_VERSION_CREATED,
    ORDER_CREATED(Tone.Info), ORDER_CANCELED(Tone.Danger), ORDER_EXPIRED, ORDER_STARTED(Tone.Info), ORDER_COMPLETED(Tone.Success),
    RESPONSE_CREATED(Tone.Info), RESPONSE_UPDATED, RESPONSE_WITHDRAWN, RESPONSE_ACCEPTED(Tone.Success), RESPONSE_DECLINED, RESPONSE_EXPIRED,
    APPOINTMENT_CHANGED, NO_SHOW_REPORTED(Tone.Warning),
    PAYMENT_CREATED, PAYMENT_METHOD_SELECTED, PAYMENT_PROOF_UPLOADED(Tone.Info), PAYMENT_PROOF_REVIEWED, PAYMENT_CONFIRMED(Tone.Success),
    PAYMENT_REJECTED(Tone.Danger), PAYMENT_DISPUTED(Tone.Warning), PAYMENT_CANCELED, PAYMENT_EXPIRED, PAYMENT_REFUNDED,
    ADDITIONAL_CHARGE_REQUESTED, ADDITIONAL_CHARGE_DECIDED,
    REFUND_CREATED(Tone.Warning), REFUND_DECIDED, REFUND_COMPLETED(Tone.Success),
    DISPUTE_OPENED(Tone.Warning), DISPUTE_UPDATED, DISPUTE_RESOLVED(Tone.Success),
    INVOICE_ISSUED, FRAUD_FLAG_RAISED(Tone.Danger), ADMIN_ACTION(Tone.Brand),
    UNKNOWN;

    /** `PAYMENT_PROOF_UPLOADED` -> `Payment proof uploaded` (the English key; Arabic lives in AdminAr). */
    val label: String get() = tr(if (this == UNKNOWN) "Other action" else humanize(name))

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val filterable = entries.filter { it != UNKNOWN }
    }
}

data class AuditEntry(
    val id: Long,
    val actorUserId: Long?,
    val actorRole: ActorRole,
    val action: AuditAction,
    /** The raw wire value, kept so a new server action still reads as something. */
    val actionWire: String,
    val entityType: String?,
    val entityId: Long?,
    val details: String?,
    val ipAddress: String?,
    val createdAt: String?
) {
    /** A new server action has no Arabic yet: it is shown humanized in English. */
    val actionLabel: String get() = if (action == AuditAction.UNKNOWN) humanize(actionWire) else action.label
    val entityLabel: String? get() = when {
        entityType.isNullOrBlank() && entityId == null -> null
        entityId == null -> entityTypeLabel(entityType!!)
        else -> "${entityType?.let { entityTypeLabel(it) }.orEmpty()} #$entityId".trim()
    }
}

/** `PAYMENT_PROOF_UPLOADED` -> `Payment proof uploaded`. */
private fun humanize(wire: String): String = wire.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Known audited record types (`ORDER`) read as translated nouns; unknown ones fall back to the humanized wire name. */
fun entityTypeLabel(wire: String): String = when (wire.uppercase()) {
    "USER" -> tr("User")
    "PROVIDER" -> tr("Provider")
    "PROVIDER_POLICY" -> tr("Provider policy")
    "ORDER" -> tr("Order")
    "RESPONSE" -> tr("Offer")
    "APPOINTMENT" -> tr("Appointment")
    "PAYMENT" -> tr("Payment")
    "ADDITIONAL_CHARGE" -> tr("Additional charge")
    "REFUND" -> tr("Refund")
    "DISPUTE" -> tr("Dispute")
    "INVOICE" -> tr("Invoice")
    "ADVERTISEMENT" -> tr("Advertisement")
    "CATEGORY" -> tr("Category")
    "SERVICE" -> tr("Service")
    else -> humanize(wire)
}

/** Filters of `GET /admin/audit-logs`. Blank values are not sent. */
data class AuditFilter(
    val action: AuditAction? = null,
    val entityType: String = "",
    val entityId: String = "",
    val actorUserId: String = ""
) {
    val isEmpty: Boolean get() = action == null && entityType.isBlank() && entityId.isBlank() && actorUserId.isBlank()
}

// ── Fraud flags (§22, backend audit/FraudFlag*) ────────────────────────────────────────────────────

enum class FraudFlagStatus(private val en: String, val tone: Tone) {
    OPEN("Open", Tone.Danger), REVIEWED("Reviewed", Tone.Success), DISMISSED("Dismissed", Tone.Neutral), UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val listable = listOf(OPEN, REVIEWED, DISMISSED)
    }
}

enum class FraudFlagType(private val en: String, private val explainsEn: String) {
    REPEATED_PAYMENT_PROOFS("Repeated payment proofs", "Three or more proofs were uploaded for one payment."),
    DUPLICATE_TRANSACTION_REFERENCE("Reused transaction reference", "The same transfer reference appears on another payment."),
    SUSPICIOUS_REFUNDS("Suspicious refunds", "Three or more refund requests by one customer in 30 days."),
    EXCESSIVE_DISPUTES("Too many disputes", "More disputes in 30 days than the platform limit."),
    FAST_PAYMENT_CONFIRMATION("Very fast payment confirmation", "A payment was confirmed unusually quickly after the proof."),
    EXCESSIVE_PROVIDER_CANCELLATIONS("Provider cancels often", "A provider cancels accepted orders far more than usual."),
    REPEATED_AUTHORIZATION_FAILURES("Repeated access denials", "20 or more forbidden requests within an hour."),
    ABNORMAL_ACCOUNT_BEHAVIOR("Unusual account behaviour", "Activity that doesn't match the account's normal pattern."),
    UNKNOWN("Other signal", "A signal this version of the console doesn't describe yet.");

    val label: String get() = tr(en)
    val explains: String get() = tr(explainsEn)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class FraudFlag(
    val id: Long,
    val subjectUserId: Long?,
    val type: FraudFlagType,
    val entityType: String?,
    val entityId: Long?,
    val details: String?,
    val status: FraudFlagStatus,
    val reviewedBy: Long?,
    val reviewedAt: String?,
    val createdAt: String?
)
