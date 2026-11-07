package com.wadii.data.admin

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.core.session.AccountStatus
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Role
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.AuditEntry
import com.wadii.domain.admin.AuditFilter
import com.wadii.domain.admin.DisputeBucket
import com.wadii.domain.admin.FraudFlag
import com.wadii.domain.admin.FraudFlagStatus
import com.wadii.domain.admin.NewAdmin
import com.wadii.domain.admin.PaymentBucket
import com.wadii.domain.admin.RefundBucket
import com.wadii.domain.shared.OrderStatus
import com.wadii.utils.RequestState
import kotlinx.serialization.json.JsonElement

/** `/api/v1/admin/users`, `/admin/audit-logs`, `/admin/fraud-flags` and the count-only admin list reads. */
class AdminRepositoryImpl(private val api: ApiClient) : AdminRepository {

    override suspend fun users(role: Role?, query: String?, page: Int, size: Int): RequestState<Page<AdminUser>> =
        api.get<PageDto<AdminUserViewDto>>(
            "/admin/users",
            mapOf("role" to role?.takeIf { it != Role.UNKNOWN }?.name, "q" to query?.trim()?.takeIf { it.isNotEmpty() }, "page" to page, "size" to size)
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun user(id: Long): RequestState<AdminUser> =
        api.get<AdminUserViewDto>("/admin/users/$id").map { it.toDomain() }

    override suspend fun createAdmin(admin: NewAdmin): RequestState<AdminUser> =
        api.post<CreateAdminRequestDto, AdminUserViewDto>(
            "/admin/users/admins",
            CreateAdminRequestDto(
                firstName = admin.firstName.trim(),
                lastName = admin.lastName?.trim()?.takeIf { it.isNotEmpty() },
                email = admin.email.trim(),
                password = admin.password,
                adminRoles = admin.adminRoles.map { it.name }
            )
        ).map { it.toDomain() }

    override suspend fun setAdminRoles(id: Long, roles: Set<AdminRole>): RequestState<AdminUser> =
        api.put<AdminRolesRequestDto, AdminUserViewDto>("/admin/users/$id/admin-roles", AdminRolesRequestDto(roles.map { it.name }))
            .map { it.toDomain() }

    override suspend fun setStatus(id: Long, status: AccountStatus, reason: String?): RequestState<AdminUser> =
        api.put<AccountStatusRequestDto, AdminUserViewDto>(
            "/admin/users/$id/status",
            AccountStatusRequestDto(status.name, reason?.trim()?.takeIf { it.isNotEmpty() })
        ).map { it.toDomain() }

    override suspend fun auditLogs(filter: AuditFilter, page: Int, size: Int): RequestState<Page<AuditEntry>> =
        api.get<PageDto<AuditLogViewDto>>(
            "/admin/audit-logs",
            mapOf(
                "action" to filter.action?.name,
                "entityType" to filter.entityType.trim().takeIf { it.isNotEmpty() }?.uppercase(),
                "entityId" to filter.entityId.trim().toLongOrNull(),
                "actorUserId" to filter.actorUserId.trim().toLongOrNull(),
                "page" to page,
                "size" to size
            )
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun fraudFlags(status: FraudFlagStatus, page: Int, size: Int): RequestState<Page<FraudFlag>> =
        api.get<PageDto<FraudFlagViewDto>>("/admin/fraud-flags", mapOf("status" to status.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun reviewFraudFlag(id: Long, status: FraudFlagStatus): RequestState<FraudFlag> =
        api.post<FraudFlagViewDto>("/admin/fraud-flags/$id/review", mapOf("status" to status.name)).map { it.toDomain() }

    // ── Counts: `totalItems` of a one-row page. The rows themselves are never decoded. ────────────────
    private suspend fun count(path: String, query: Map<String, Any?>): RequestState<Long> =
        api.get<PageDto<JsonElement>>(path, query + mapOf("page" to 0, "size" to 1)).map { it.totalItems }

    override suspend fun countOrders(status: OrderStatus) = count("/admin/orders", mapOf("status" to status.name))
    override suspend fun countPayments(status: PaymentBucket) = count("/admin/payments", mapOf("status" to status.name))
    override suspend fun countRefunds(status: RefundBucket) = count("/admin/refunds", mapOf("status" to status.name))
    override suspend fun countDisputes(status: DisputeBucket) = count("/admin/disputes", mapOf("status" to status.name))
    override suspend fun countPendingProviders() = count("/admin/providers", mapOf("verificationStatus" to "PENDING"))
    override suspend fun countFraudFlags(status: FraudFlagStatus) = count("/admin/fraud-flags", mapOf("status" to status.name))
    override suspend fun countUsers(role: Role) = count("/admin/users", mapOf("role" to role.name))
}
