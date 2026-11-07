package com.wadii.data.admin

import com.wadii.core.session.AdminRole
import com.wadii.core.wireEnum
import com.wadii.data.shared.toDomain
import com.wadii.domain.admin.AccountStatus
import com.wadii.domain.admin.AdminProvider
import com.wadii.domain.admin.AdminSubscription
import com.wadii.domain.admin.AdminSummary
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.AuditEntry
import com.wadii.domain.admin.ConfigHistory
import com.wadii.domain.admin.ConfigVersion
import com.wadii.domain.admin.FraudFlag
import com.wadii.domain.admin.FraudFlagStatus
import com.wadii.domain.admin.FraudFlagType
import com.wadii.domain.admin.SummaryFinance
import com.wadii.domain.admin.SummaryOrders
import com.wadii.domain.admin.SummaryRequests
import com.wadii.domain.admin.SummaryTrust
import com.wadii.domain.admin.SummaryUsers
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.domain.shared.ProviderStatus
import kotlinx.serialization.json.JsonNull

fun AdminUserDto.toDomain() = AdminUser(
    id, fullName, email, phone, wireEnum(status, AccountStatus.UNKNOWN), admin, adminRoles.mapNotNull { AdminRole.of(it) },
    providerId, applicationStatus?.let { wireEnum(it, ApplicationStatus.UNKNOWN) }, createdAt
)

fun AdminProviderDto.toDomain() = AdminProvider(
    providerId ?: id ?: 0, businessName.orEmpty(), phone, areaId,
    wireEnum(applicationStatus, ApplicationStatus.UNKNOWN), wireEnum(providerStatus ?: status, ProviderStatus.UNKNOWN),
    ratingAverage, ratingCount, completedOrders, createdAt
)

fun ConfigVersionDto.toDomain() = ConfigVersion(id, key, payload, effectiveFrom, createdByUserId, reason, createdAt)

fun ConfigHistoryDto.toDomain() = ConfigHistory(current?.toDomain(), history.map { it.toDomain() })

fun SummaryDto.toDomain() = AdminSummary(
    from, to,
    SummaryRequests(requests.total, requests.byStatus),
    SummaryOrders(orders.total, orders.byStatus, orders.byCategory),
    SummaryUsers(users.total, users.newInRange, users.providersVerified, users.pendingApplications),
    SummaryFinance(
        finance.commissionAccrued, finance.commissionSettled, finance.subscriptionDue, finance.subscriptionSettled,
        finance.sellerFeesDue, finance.sellerFeesSettled, finance.overdueProviders
    ),
    SummaryTrust(trust.openDisputes, trust.openFraudFlags, trust.openWarrantyClaims, trust.cancellations, trust.noShows)
)

fun AdminSubscriptionDto.toDomain() = AdminSubscription(providerId, businessName, subscription().toDomain())

fun FraudFlagDto.toDomain() = FraudFlag(
    id, wireEnum(type ?: source, FraudFlagType.UNKNOWN), subjectUserId, note ?: reason ?: details,
    wireEnum(status, FraudFlagStatus.UNKNOWN), reviewNote, reviewedAt, createdAt
)

fun AuditEntryDto.toDomain() = AuditEntry(
    id, actorUserId ?: actorId, action.orEmpty(), entityType, entityId,
    (details ?: payload)?.takeIf { it != JsonNull }, ip, createdAt
)
