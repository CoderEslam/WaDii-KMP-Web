package com.wadii.data.admin

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.core.session.AdminRole
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.DisputeDto
import com.wadii.data.shared.LedgerEntryDto
import com.wadii.data.shared.ListingDto
import com.wadii.data.shared.NoteBody
import com.wadii.data.shared.OrderSummaryDto
import com.wadii.data.shared.ProviderApplicationDto
import com.wadii.data.shared.RatingDto
import com.wadii.data.shared.ReasonBody
import com.wadii.data.shared.RequestSummaryDto
import com.wadii.data.shared.WarrantyClaimDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.admin.AdminProvider
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminSubscription
import com.wadii.domain.admin.AdminSummary
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.AuditEntry
import com.wadii.domain.admin.ConfigHistory
import com.wadii.domain.admin.ConfigKey
import com.wadii.domain.admin.ConfigVersion
import com.wadii.domain.admin.FraudFlag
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

class AdminRepositoryImpl(private val api: ApiClient) : AdminRepository {

    private fun paged(page: Int, vararg filters: Pair<String, Any?>): Map<String, Any?> =
        mapOf("page" to page, "size" to PAGE_SIZE) + filters.map { (k, v) -> k to (if (v is String && v.isBlank()) null else v) }

    // Reports
    override suspend fun summary(from: String?, to: String?): RequestState<AdminSummary> =
        api.get<SummaryDto>("/admin/reports/summary", mapOf("from" to from?.ifBlank { null }, "to" to to?.ifBlank { null })).map { it.toDomain() }

    // Users & admin accounts
    override suspend fun users(q: String?, status: String?, page: Int, admin: Boolean?): RequestState<Page<AdminUser>> =
        api.get<PageDto<AdminUserDto>>("/admin/users", paged(page, "q" to q?.trim(), "status" to status, "admin" to admin)).map { p -> p.map { it.toDomain() } }

    override suspend fun suspendUser(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/users/$id/suspend", ReasonBody(reason))
    override suspend fun banUser(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/users/$id/ban", ReasonBody(reason))
    override suspend fun reactivateUser(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/users/$id/reactivate", ReasonBody(reason))

    override suspend fun createAdmin(fullName: String, email: String, phone: String, password: String, roles: List<AdminRole>): RequestState<Unit> =
        api.post<CreateAdminBody, Unit>("/admin/admins", CreateAdminBody(fullName, email, phone, password, roles.map { it.name }))

    override suspend fun setAdminRoles(id: Long, roles: List<AdminRole>): RequestState<Unit> =
        api.put<RolesBody, Unit>("/admin/admins/$id/roles", RolesBody(roles.map { it.name }))

    // Provider applications & providers
    override suspend fun applications(status: String?, page: Int): RequestState<Page<ProviderApplication>> =
        api.get<PageDto<ProviderApplicationDto>>("/admin/provider-applications", paged(page, "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun application(providerId: Long): RequestState<ProviderApplication> =
        api.get<ProviderApplicationDto>("/admin/provider-applications/$providerId").map { it.toDomain() }

    override suspend fun startReview(providerId: Long): RequestState<Unit> = api.post<Unit>("/admin/provider-applications/$providerId/start-review")
    override suspend fun approve(providerId: Long): RequestState<Unit> = api.post<Unit>("/admin/provider-applications/$providerId/approve")
    override suspend fun reject(providerId: Long, reason: String): RequestState<Unit> =
        api.post<ReasonBody, Unit>("/admin/provider-applications/$providerId/reject", ReasonBody(reason))

    override suspend fun providers(q: String?, status: String?, page: Int): RequestState<Page<AdminProvider>> =
        api.get<PageDto<AdminProviderDto>>("/admin/providers", paged(page, "q" to q?.trim(), "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun suspendProvider(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/providers/$id/suspend", ReasonBody(reason))
    override suspend fun reactivateProvider(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/providers/$id/reactivate", ReasonBody(reason))

    // Catalog & config
    override suspend fun categories(): RequestState<List<Category>> =
        api.get<List<CategoryDto>>("/admin/categories").map { list -> list.map { it.toDomain() }.sortedBy { it.sortOrder } }

    override suspend fun updateCategory(id: Long, nameEn: String, nameAr: String, vehicleRequired: Boolean, active: Boolean, sortOrder: Int): RequestState<Unit> =
        api.put<CategoryBody, Unit>("/admin/categories/$id", CategoryBody(nameEn, nameAr, vehicleRequired, active, sortOrder))

    override suspend fun config(key: ConfigKey): RequestState<ConfigHistory> =
        api.get<ConfigHistoryDto>("/admin/config/${key.name}").map { it.toDomain() }

    override suspend fun publishConfig(key: ConfigKey, payload: JsonObject, effectiveFrom: String?, reason: String): RequestState<ConfigVersion> =
        api.post<ConfigBody, ConfigVersionDto>("/admin/config/${key.name}", ConfigBody(payload, effectiveFrom, reason)).map { it.toDomain() }

    // Operations
    override suspend fun requests(status: String?, page: Int): RequestState<Page<RequestSummary>> =
        api.get<PageDto<RequestSummaryDto>>("/admin/requests", paged(page, "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun orders(status: String?, cashStatus: String?, providerId: Long?, categoryId: Long?, page: Int): RequestState<Page<OrderSummary>> =
        api.get<PageDto<OrderSummaryDto>>(
            "/admin/orders", paged(page, "status" to status, "cashStatus" to cashStatus, "providerId" to providerId, "categoryId" to categoryId)
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun cancelOrder(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/orders/$id/cancel", ReasonBody(reason))

    // Trust
    override suspend fun disputes(status: String?, type: String?, page: Int): RequestState<Page<Dispute>> =
        api.get<PageDto<DisputeDto>>("/admin/disputes", paged(page, "status" to status, "type" to type)).map { p -> p.map { it.toDomain() } }

    override suspend fun dispute(id: Long): RequestState<Dispute> = api.get<DisputeDto>("/admin/disputes/$id").map { it.toDomain() }
    override suspend fun assignDispute(id: Long): RequestState<Unit> = api.post<Unit>("/admin/disputes/$id/assign")
    override suspend fun resolveDispute(id: Long, outcome: String, note: String, finalAmount: Double?): RequestState<Unit> =
        api.post<ResolveDisputeBody, Unit>("/admin/disputes/$id/resolve", ResolveDisputeBody(outcome, note, finalAmount))
    override suspend fun rejectDispute(id: Long, note: String): RequestState<Unit> = api.post<NoteBody, Unit>("/admin/disputes/$id/reject", NoteBody(note))

    override suspend fun warrantyClaims(status: String?, page: Int): RequestState<Page<WarrantyClaim>> =
        api.get<PageDto<WarrantyClaimDto>>("/admin/warranty-claims", paged(page, "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun fraudFlags(status: String?, page: Int): RequestState<Page<FraudFlag>> =
        api.get<PageDto<FraudFlagDto>>("/admin/fraud-flags", paged(page, "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun dismissFlag(id: Long, note: String): RequestState<Unit> = api.post<NoteBody, Unit>("/admin/fraud-flags/$id/dismiss", NoteBody(note))
    override suspend fun actionFlag(id: Long, note: String): RequestState<Unit> = api.post<NoteBody, Unit>("/admin/fraud-flags/$id/action", NoteBody(note))
    override suspend fun createFlag(subjectUserId: Long, note: String): RequestState<Unit> =
        api.post<SubjectFlagBody, Unit>("/admin/fraud-flags", SubjectFlagBody(subjectUserId, note))

    // Finance
    override suspend fun subscriptions(status: String?, page: Int): RequestState<Page<AdminSubscription>> =
        api.get<PageDto<AdminSubscriptionDto>>("/admin/subscriptions", paged(page, "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun recordPayment(providerId: Long, amount: Double, paidOn: String, method: PaymentMethod, reference: String?): RequestState<Unit> =
        api.post<PaymentBody, Unit>("/admin/subscriptions/$providerId/payments", PaymentBody(amount, paidOn, method.name, reference?.ifBlank { null }))

    override suspend fun exempt(providerId: Long, months: Int?, until: String?, reason: String): RequestState<Unit> =
        api.post<ExemptionBody, Unit>("/admin/subscriptions/$providerId/exemptions", ExemptionBody(months, until?.ifBlank { null }, reason))

    override suspend fun ledger(type: String?, status: String?, providerId: Long?, page: Int): RequestState<Page<LedgerEntry>> =
        api.get<PageDto<LedgerEntryDto>>("/admin/ledger", paged(page, "type" to type, "status" to status, "providerId" to providerId)).map { p -> p.map { it.toDomain() } }

    override suspend fun settle(id: Long, method: PaymentMethod, reference: String?, note: String?): RequestState<Unit> =
        api.post<SettleBody, Unit>("/admin/ledger/$id/settle", SettleBody(method.name, reference?.ifBlank { null }, note?.ifBlank { null }))

    override suspend fun waive(id: Long, note: String): RequestState<Unit> = api.post<NoteBody, Unit>("/admin/ledger/$id/waive", NoteBody(note))

    override suspend fun adjust(payerUserId: Long, providerId: Long?, amount: Double, note: String): RequestState<Unit> =
        api.post<AdjustmentBody, Unit>("/admin/ledger/adjustments", AdjustmentBody(payerUserId, providerId, amount, note))

    // Content
    override suspend fun listings(status: String?, page: Int): RequestState<Page<Listing>> =
        api.get<PageDto<ListingDto>>("/admin/listings", paged(page, "status" to status)).map { p -> p.map { it.toDomain() } }

    override suspend fun approveListing(id: Long): RequestState<Unit> = api.post<Unit>("/admin/listings/$id/approve")
    override suspend fun rejectListing(id: Long, reason: String): RequestState<Unit> = api.post<ReasonBody, Unit>("/admin/listings/$id/reject", ReasonBody(reason))

    override suspend fun ratings(page: Int): RequestState<Page<Rating>> =
        api.get<PageDto<RatingDto>>("/admin/ratings", paged(page)).map { p -> p.map { it.toDomain() } }

    override suspend fun hideRating(id: Long): RequestState<Unit> = api.post<Unit>("/admin/ratings/$id/hide")
    override suspend fun unhideRating(id: Long): RequestState<Unit> = api.post<Unit>("/admin/ratings/$id/unhide")

    // Audit
    override suspend fun audit(entityType: String?, entityId: Long?, page: Int): RequestState<Page<AuditEntry>> =
        api.get<PageDto<AuditEntryDto>>("/admin/audit", paged(page, "entityType" to entityType?.trim(), "entityId" to entityId)).map { p -> p.map { it.toDomain() } }

    companion object { const val PAGE_SIZE = 20 }
}
