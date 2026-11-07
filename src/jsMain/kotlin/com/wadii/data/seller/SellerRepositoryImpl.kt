package com.wadii.data.seller

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.data.shared.DisputeDto
import com.wadii.data.shared.LedgerEntryDto
import com.wadii.data.shared.ListingDto
import com.wadii.data.shared.ReportPaidBody
import com.wadii.data.shared.toDomain
import com.wadii.domain.seller.ListingFilter
import com.wadii.domain.seller.ListingInput
import com.wadii.domain.seller.SellerAccount
import com.wadii.domain.seller.SellerRepository
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.domain.shared.PaymentMethod
import com.wadii.utils.RequestState

class SellerRepositoryImpl(private val api: ApiClient) : SellerRepository {
    override suspend fun browse(filter: ListingFilter, page: Int): RequestState<Page<Listing>> =
        api.get<PageDto<ListingDto>>(
            "/listings",
            mapOf(
                "category" to filter.category, "areaId" to filter.areaId, "q" to filter.q,
                "minPrice" to filter.minPrice, "maxPrice" to filter.maxPrice, "page" to page, "size" to 20
            )
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun listing(id: Long): RequestState<Listing> =
        api.get<ListingDto>("/listings/$id").map { it.toDomain() }

    override suspend fun myListings(status: ListingStatus?, page: Int): RequestState<Page<Listing>> =
        api.get<PageDto<ListingDto>>("/me/listings", mapOf("status" to status?.name, "page" to page, "size" to 20))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun account(): RequestState<SellerAccount> =
        api.get<SellerAccountDto>("/me/seller").map { it.toDomain() }

    override suspend fun create(input: ListingInput): RequestState<Listing> =
        api.post<ListingInputBody, ListingDto>("/listings", input.toBody()).map { it.toDomain() }

    override suspend fun update(id: Long, input: ListingInput): RequestState<Listing> =
        api.put<ListingInputBody, ListingDto>("/listings/$id", input.toBody()).map { it.toDomain() }

    override suspend fun submit(id: Long): RequestState<Unit> = api.post("/listings/$id/submit")

    override suspend fun markSold(id: Long): RequestState<Unit> = api.post("/listings/$id/mark-sold")

    override suspend fun close(id: Long): RequestState<Unit> = api.post("/listings/$id/close")

    override suspend fun reportFeePaid(entryId: Long, method: PaymentMethod, reference: String?): RequestState<LedgerEntry> =
        api.post<ReportPaidBody, LedgerEntryDto>("/me/ledger/$entryId/report-paid", ReportPaidBody(method.name, reference?.takeIf { it.isNotBlank() }))
            .map { it.toDomain() }

    override suspend fun reportListing(listingId: Long, description: String): RequestState<Long> =
        api.post<ListingDisputeBody, DisputeDto>("/disputes", ListingDisputeBody(listingId = listingId, description = description))
            .map { it.id }
}
