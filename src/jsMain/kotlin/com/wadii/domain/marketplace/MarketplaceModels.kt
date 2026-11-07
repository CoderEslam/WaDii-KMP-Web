package com.wadii.domain.marketplace

import com.wadii.core.network.Page
import com.wadii.domain.shared.NamedRef
import com.wadii.utils.RequestState

/** `WorkingHoursView` (§5.1): one opening window of a branch; [dayOfWeek] is ISO, 1 = Monday .. 7 = Sunday. */
data class WorkingHours(val dayOfWeek: Int, val opensAt: String, val closesAt: String)

/** `BranchView` (§5.1). Public profiles only carry active branches. */
data class Branch(
    val id: Long,
    val name: String,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val phone: String?,
    val active: Boolean,
    val workingHours: List<WorkingHours>
) {
    val hasSchedule: Boolean get() = workingHours.isNotEmpty()
}

/** `ProviderPublicView` (§5.1): what any signed-in user may see of a provider. [image] keys are public files. */
data class PublicProvider(
    val id: Long,
    val name: String,
    val description: String,
    val image: String?,
    val backgroundImage: String?,
    val verified: Boolean,
    val ratingAvg: Double,
    val ratingCount: Int,
    val followersCount: Int,
    /** Server-computed `isEligibleForOrders()`: active, verified and accepting orders. */
    val acceptingOrders: Boolean,
    val services: List<NamedRef>,
    val branches: List<Branch>,
    val links: List<String>
) {
    val initials: String get() = name.split(" ").filter { it.isNotBlank() }.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
}

/** `OfferView` (§20): a provider's promotional offer. [endDate] is a calendar day (`yyyy-MM-dd`), last valid day. */
data class PromoOffer(
    val id: Long,
    val providerId: Long?,
    val providerName: String,
    val title: String,
    val description: String,
    val endDate: String?,
    val services: List<NamedRef>,
    val saved: Boolean
)

interface MarketplaceRepository {
    /** ACTIVE + VERIFIED providers, best rated first. */
    suspend fun providers(serviceId: Long?, query: String?, page: Int, size: Int = 20): RequestState<Page<PublicProvider>>
    /** 404 PROVIDER_NOT_FOUND for unknown or banned providers. */
    suspend fun provider(id: Long): RequestState<PublicProvider>
    /** 409 ALREADY_FOLLOWING; 422 on your own profile. */
    suspend fun follow(providerId: Long): RequestState<Unit>
    /** 404 when not following. */
    suspend fun unfollow(providerId: Long): RequestState<Unit>
    suspend fun following(page: Int, size: Int = 20): RequestState<Page<PublicProvider>>
    /**
     * Whether the caller follows [providerId]. The public view has no such flag, so this walks the caller's
     * following list (largest page size) until found.
     */
    suspend fun isFollowing(providerId: Long): RequestState<Boolean>

    /** Without [providerId]: offers not yet ended. With [providerId]: all of that provider's offers (ended ones too). */
    suspend fun offers(serviceId: Long?, providerId: Long?, page: Int, size: Int = 20): RequestState<Page<PromoOffer>>
    /** 409 OFFER_ALREADY_SAVED. */
    suspend fun saveOffer(offerId: Long): RequestState<Unit>
    /** 404 when not saved. */
    suspend fun unsaveOffer(offerId: Long): RequestState<Unit>
    suspend fun savedOffers(page: Int, size: Int = 20): RequestState<Page<PromoOffer>>
}
