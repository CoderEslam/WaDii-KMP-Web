package com.wadii.data.marketplace

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.PromoOffer
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.utils.RequestState

class MarketplaceRepositoryImpl(private val api: ApiClient) : MarketplaceRepository {

    override suspend fun providers(serviceId: Long?, query: String?, page: Int, size: Int): RequestState<Page<PublicProvider>> =
        api.get<PageDto<ProviderPublicViewDto>>(
            "/providers",
            mapOf("serviceId" to serviceId, "q" to query?.trim()?.takeIf { it.isNotEmpty() }, "page" to page, "size" to size)
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun provider(id: Long): RequestState<PublicProvider> =
        api.get<ProviderPublicViewDto>("/providers/$id").map { it.toDomain() }

    override suspend fun follow(providerId: Long): RequestState<Unit> = api.post("/providers/$providerId/follow")

    override suspend fun unfollow(providerId: Long): RequestState<Unit> = api.delete("/providers/$providerId/follow")

    override suspend fun following(page: Int, size: Int): RequestState<Page<PublicProvider>> =
        api.get<PageDto<ProviderPublicViewDto>>("/users/me/following", mapOf("page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun isFollowing(providerId: Long): RequestState<Boolean> {
        var page = 0
        while (page < MAX_SCAN_PAGES) {
            when (val r = api.get<PageDto<ProviderPublicViewDto>>("/users/me/following", mapOf("page" to page, "size" to 100))) {
                is RequestState.Success -> {
                    if (r.data.items.any { it.id == providerId }) return RequestState.Success(true)
                    if (page + 1 >= r.data.totalPages) return RequestState.Success(false)
                }
                is RequestState.Error -> return r
                else -> return RequestState.Success(false)
            }
            page++
        }
        return RequestState.Success(false)
    }

    override suspend fun offers(serviceId: Long?, providerId: Long?, page: Int, size: Int): RequestState<Page<PromoOffer>> =
        api.get<PageDto<OfferViewDto>>("/offers", mapOf("serviceId" to serviceId, "providerId" to providerId, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun saveOffer(offerId: Long): RequestState<Unit> = api.post("/offers/$offerId/save")

    override suspend fun unsaveOffer(offerId: Long): RequestState<Unit> = api.delete("/offers/$offerId/save")

    override suspend fun savedOffers(page: Int, size: Int): RequestState<Page<PromoOffer>> =
        api.get<PageDto<OfferViewDto>>("/users/me/saved-offers", mapOf("page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    private companion object {
        /** 10 x 100 follows; beyond that the toggle starts as "Follow" and a 409 corrects it. */
        const val MAX_SCAN_PAGES = 10
    }
}
