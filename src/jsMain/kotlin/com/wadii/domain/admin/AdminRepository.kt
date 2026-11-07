package com.wadii.domain.admin

import com.wadii.core.network.Page
import com.wadii.core.session.AdminRole
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.OrderSummary
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.ProviderApplication
import com.wadii.domain.shared.Rating
import com.wadii.domain.shared.RequestSummary
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.utils.RequestState
import kotlinx.serialization.json.JsonObject

/**
 * Admin console endpoints (API_V1 §14, all under `/admin/...`). Lists are paged (`?page=&size=`); filters that are
 * null or blank are not sent. Wire enum filters are passed as their wire names.
 */
interface AdminRepository {
    // Reports
    suspend fun summary(from: String?, to: String?): RequestState<AdminSummary>

    // Users & admin accounts
    suspend fun users(q: String?, status: String?, page: Int, admin: Boolean? = null): RequestState<Page<AdminUser>>
    suspend fun suspendUser(id: Long, reason: String): RequestState<Unit>
    suspend fun banUser(id: Long, reason: String): RequestState<Unit>
    suspend fun reactivateUser(id: Long, reason: String): RequestState<Unit>
    suspend fun createAdmin(fullName: String, email: String, phone: String, password: String, roles: List<AdminRole>): RequestState<Unit>
    suspend fun setAdminRoles(id: Long, roles: List<AdminRole>): RequestState<Unit>

    // Provider applications & providers
    suspend fun applications(status: String?, page: Int): RequestState<Page<ProviderApplication>>
    suspend fun application(providerId: Long): RequestState<ProviderApplication>
    suspend fun startReview(providerId: Long): RequestState<Unit>
    suspend fun approve(providerId: Long): RequestState<Unit>
    suspend fun reject(providerId: Long, reason: String): RequestState<Unit>
    suspend fun providers(q: String?, status: String?, page: Int): RequestState<Page<AdminProvider>>
    suspend fun suspendProvider(id: Long, reason: String): RequestState<Unit>
    suspend fun reactivateProvider(id: Long, reason: String): RequestState<Unit>

    // Catalog & config
    suspend fun categories(): RequestState<List<Category>>
    suspend fun updateCategory(id: Long, nameEn: String, nameAr: String, vehicleRequired: Boolean, active: Boolean, sortOrder: Int): RequestState<Unit>
    suspend fun config(key: ConfigKey): RequestState<ConfigHistory>
    suspend fun publishConfig(key: ConfigKey, payload: JsonObject, effectiveFrom: String?, reason: String): RequestState<ConfigVersion>

    // Operations
    suspend fun requests(status: String?, page: Int): RequestState<Page<RequestSummary>>
    suspend fun orders(status: String?, cashStatus: String?, providerId: Long?, categoryId: Long?, page: Int): RequestState<Page<OrderSummary>>
    suspend fun cancelOrder(id: Long, reason: String): RequestState<Unit>

    // Trust
    suspend fun disputes(status: String?, type: String?, page: Int): RequestState<Page<Dispute>>
    /** `GET /disputes/{id}` (§10, admins may read every dispute). */
    suspend fun dispute(id: Long): RequestState<Dispute>
    suspend fun assignDispute(id: Long): RequestState<Unit>
    suspend fun resolveDispute(id: Long, outcome: String, note: String, finalAmount: Double?): RequestState<Unit>
    suspend fun rejectDispute(id: Long, note: String): RequestState<Unit>
    suspend fun warrantyClaims(status: String?, page: Int): RequestState<Page<WarrantyClaim>>
    suspend fun fraudFlags(status: String?, page: Int): RequestState<Page<FraudFlag>>
    suspend fun dismissFlag(id: Long, note: String): RequestState<Unit>
    suspend fun actionFlag(id: Long, note: String): RequestState<Unit>
    suspend fun createFlag(subjectUserId: Long, note: String): RequestState<Unit>

    // Finance
    suspend fun subscriptions(status: String?, page: Int): RequestState<Page<AdminSubscription>>
    suspend fun recordPayment(providerId: Long, amount: Double, paidOn: String, method: PaymentMethod, reference: String?): RequestState<Unit>
    suspend fun exempt(providerId: Long, months: Int?, until: String?, reason: String): RequestState<Unit>
    suspend fun ledger(type: String?, status: String?, providerId: Long?, page: Int): RequestState<Page<LedgerEntry>>
    suspend fun settle(id: Long, method: PaymentMethod, reference: String?, note: String?): RequestState<Unit>
    suspend fun waive(id: Long, note: String): RequestState<Unit>
    suspend fun adjust(payerUserId: Long, providerId: Long?, amount: Double, note: String): RequestState<Unit>

    // Content
    suspend fun listings(status: String?, page: Int): RequestState<Page<Listing>>
    suspend fun approveListing(id: Long): RequestState<Unit>
    suspend fun rejectListing(id: Long, reason: String): RequestState<Unit>
    suspend fun ratings(page: Int): RequestState<Page<Rating>>
    suspend fun hideRating(id: Long): RequestState<Unit>
    suspend fun unhideRating(id: Long): RequestState<Unit>

    // Audit
    suspend fun audit(entityType: String?, entityId: Long?, page: Int): RequestState<Page<AuditEntry>>
}
