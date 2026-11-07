package com.wadii.domain.admin

import com.wadii.core.network.Page
import com.wadii.core.session.AccountStatus
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Role
import com.wadii.domain.shared.OrderStatus
import com.wadii.utils.RequestState

/**
 * Admin console endpoints (API_REFERENCE §22) plus the count-only reads the dashboard needs from other modules'
 * admin lists (§5.4, §6.3, §9.2, §11, §14). Counts read `totalItems` of a `size=1` page; there is no stats endpoint.
 */
interface AdminRepository {
    // Accounts — SUPPORT_ADMIN (admin accounts and roles: SUPER_ADMIN)
    suspend fun users(role: Role?, query: String?, page: Int, size: Int = 20): RequestState<Page<AdminUser>>
    suspend fun user(id: Long): RequestState<AdminUser>
    suspend fun createAdmin(admin: NewAdmin): RequestState<AdminUser>
    /** Revokes the account's tokens. 409 CONFLICT when a SUPER_ADMIN drops their own SUPER_ADMIN. */
    suspend fun setAdminRoles(id: Long, roles: Set<AdminRole>): RequestState<AdminUser>
    /** 409 on the caller's own account; 403 on an admin account unless SUPER_ADMIN. */
    suspend fun setStatus(id: Long, status: AccountStatus, reason: String?): RequestState<AdminUser>

    // Audit log — SUPER / SUPPORT / FINANCE; newest first
    suspend fun auditLogs(filter: AuditFilter, page: Int, size: Int = 20): RequestState<Page<AuditEntry>>

    // Fraud flags — SUPPORT or FINANCE; newest first
    suspend fun fraudFlags(status: FraudFlagStatus, page: Int, size: Int = 20): RequestState<Page<FraudFlag>>
    suspend fun reviewFraudFlag(id: Long, status: FraudFlagStatus): RequestState<FraudFlag>

    // Dashboard counts
    suspend fun countOrders(status: OrderStatus): RequestState<Long>
    suspend fun countPayments(status: PaymentBucket): RequestState<Long>
    suspend fun countRefunds(status: RefundBucket): RequestState<Long>
    suspend fun countDisputes(status: DisputeBucket): RequestState<Long>
    suspend fun countPendingProviders(): RequestState<Long>
    suspend fun countFraudFlags(status: FraudFlagStatus): RequestState<Long>
    suspend fun countUsers(role: Role): RequestState<Long>
}
