package com.wadii.domain.seller

import com.wadii.core.network.Page
import com.wadii.domain.shared.ContactMethod
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.domain.shared.PaymentMethod
import com.wadii.utils.RequestState

/** Filters of the public marketplace (`GET /listings`, API_V1 §11). Null = no filter. */
data class ListingFilter(
    val q: String? = null,
    val category: String? = null,
    val areaId: Long? = null,
    val minPrice: Double? = null,
    val maxPrice: Double? = null
) {
    val isEmpty: Boolean get() = q == null && category == null && areaId == null && minPrice == null && maxPrice == null
}

/** `ListingInput` of §11: title 3..120, description ≤ 4000, price > 0, photoKeys ≤ 8. */
data class ListingInput(
    val title: String,
    val category: String,
    val condition: String,
    val description: String,
    val price: Double,
    val areaId: Long,
    val locationText: String?,
    val contactMethod: ContactMethod,
    val photoKeys: List<String>
)

/** `GET /me/seller`: quota (ACTIVE + PENDING_REVIEW count against [maxActiveListings]) and seller fees. */
data class SellerAccount(
    val activeListings: Int,
    val maxActiveListings: Int,
    val feesDue: Double,
    val fees: List<LedgerEntry>
) {
    val remaining: Int get() = (maxActiveListings - activeListings).coerceAtLeast(0)
}

interface SellerRepository {
    /** Public browse, ACTIVE listings only. */
    suspend fun browse(filter: ListingFilter, page: Int): RequestState<Page<Listing>>
    suspend fun listing(id: Long): RequestState<Listing>
    suspend fun myListings(status: ListingStatus?, page: Int): RequestState<Page<Listing>>
    suspend fun account(): RequestState<SellerAccount>
    /** Creates a DRAFT. */
    suspend fun create(input: ListingInput): RequestState<Listing>
    /** DRAFT / REJECTED only. */
    suspend fun update(id: Long, input: ListingInput): RequestState<Listing>
    /** DRAFT/REJECTED → PENDING_REVIEW (or ACTIVE). `LISTING_LIMIT_REACHED` when the quota is full. */
    suspend fun submit(id: Long): RequestState<Unit>
    suspend fun markSold(id: Long): RequestState<Unit>
    suspend fun close(id: Long): RequestState<Unit>
    /** `POST /me/ledger/{id}/report-paid`: the seller says a fee was paid; WaDii settles it later. */
    suspend fun reportFeePaid(entryId: Long, method: PaymentMethod, reference: String?): RequestState<LedgerEntry>
    /** Opens a LISTING dispute (`POST /disputes`); returns the dispute id. */
    suspend fun reportListing(listingId: Long, description: String): RequestState<Long>
}
