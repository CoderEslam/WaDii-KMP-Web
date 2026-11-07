package com.wadii.data.seller

import com.wadii.data.shared.LedgerEntryDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.seller.ListingInput
import com.wadii.domain.seller.SellerAccount
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `ListingInput` of API_V1 §11 (body of `POST /listings` and `PUT /listings/{id}`). */
@Serializable
data class ListingInputBody(
    @SerialName("title") val title: String,
    @SerialName("category") val category: String,
    @SerialName("condition") val condition: String,
    @SerialName("description") val description: String,
    @SerialName("price") val price: Double,
    @SerialName("areaId") val areaId: Long,
    @SerialName("locationText") val locationText: String? = null,
    @SerialName("contactMethod") val contactMethod: String,
    @SerialName("photoKeys") val photoKeys: List<String> = emptyList()
)

/** `GET /me/seller`. */
@Serializable
data class SellerAccountDto(
    @SerialName("activeListings") val activeListings: Int = 0,
    @SerialName("maxActiveListings") val maxActiveListings: Int = 0,
    @SerialName("feesDue") val feesDue: Double = 0.0,
    @SerialName("fees") val fees: List<LedgerEntryDto> = emptyList()
)

/** `POST /disputes` with `type = LISTING` (§10). */
@Serializable
data class ListingDisputeBody(
    @SerialName("type") val type: String = "LISTING",
    @SerialName("listingId") val listingId: Long,
    @SerialName("description") val description: String
)

fun ListingInput.toBody() = ListingInputBody(
    title, category, condition, description, price, areaId, locationText?.takeIf { it.isNotBlank() }, contactMethod.name, photoKeys
)

fun SellerAccountDto.toDomain() = SellerAccount(activeListings, maxActiveListings, feesDue, fees.map { it.toDomain() })
