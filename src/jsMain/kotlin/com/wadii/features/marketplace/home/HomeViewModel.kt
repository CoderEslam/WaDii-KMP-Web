package com.wadii.features.marketplace.home

import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.PromoOffer
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.domain.marketplace.ToggleSaveOfferUseCase
import com.wadii.domain.shared.AdsRepository
import com.wadii.domain.shared.Advertisement
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeState(
    val services: RequestState<List<CatalogService>> = RequestState.Idle,
    val ads: RequestState<List<Advertisement>> = RequestState.Idle,
    val providers: RequestState<List<PublicProvider>> = RequestState.Idle,
    val offers: RequestState<List<PromoOffer>> = RequestState.Idle,
    val savingOfferIds: Set<Long> = emptySet()
)

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    data object RetryProviders : HomeEvent
    data object RetryOffers : HomeEvent
    data class ToggleSave(val offer: PromoOffer) : HomeEvent
    /** The screen opens the link itself (inside the click, so it isn't blocked); this only counts the click. */
    data class AdClicked(val ad: Advertisement) : HomeEvent
}

class HomeViewModel(
    private val catalog: CatalogRepository,
    private val market: MarketplaceRepository,
    private val ads: AdsRepository,
    private val toggleSave: ToggleSaveOfferUseCase
) : BaseViewModel<HomeState, HomeEvent>() {
    override val initialState get() = HomeState()
    override val state: StateFlow<HomeState> = _state.asStateFlow()

    /** Ads already counted during this visit of the home screen. */
    private val impressed = mutableSetOf<Long>()

    init { refresh() }

    override fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.Refresh -> refresh()
            HomeEvent.RetryProviders -> loadProviders()
            HomeEvent.RetryOffers -> loadOffers()
            is HomeEvent.ToggleSave -> save(event.offer)
            is HomeEvent.AdClicked -> screenModelScope.launch { ads.trackClick(event.ad.id) }
        }
    }

    private fun refresh() {
        loadServices(); loadAds(); loadProviders(); loadOffers()
    }

    private fun loadServices() = screenModelScope.launch {
        _state.update { it.copy(services = RequestState.Loading) }
        val r = catalog.services()
        _state.update { it.copy(services = r) }
    }

    private fun loadAds() = screenModelScope.launch {
        _state.update { it.copy(ads = RequestState.Loading) }
        val r = ads.live(0, 6).map { p -> p.items }
        _state.update { it.copy(ads = r) }
        // Count each ad once per visit, now that it is on screen. Failures are not the user's concern.
        if (r is RequestState.Success) r.data.filter { impressed.add(it.id) }.forEach { ad -> launch { ads.trackImpression(ad.id) } }
    }

    private fun loadProviders() = screenModelScope.launch {
        _state.update { it.copy(providers = RequestState.Loading) }
        val r = market.providers(null, null, 0, 6).map { it.items }
        _state.update { it.copy(providers = r) }
    }

    private fun loadOffers() = screenModelScope.launch {
        _state.update { it.copy(offers = RequestState.Loading) }
        val r = market.offers(null, null, 0, 6).map { it.items }
        _state.update { it.copy(offers = r) }
    }

    private fun save(offer: PromoOffer) {
        if (offer.id in _state.value.savingOfferIds) return
        _state.update { it.copy(savingOfferIds = it.savingOfferIds + offer.id) }
        screenModelScope.launch {
            val r = toggleSave(offer.id, offer.saved)
            _state.update { s ->
                val offers = if (r is RequestState.Success) s.offers.map { l -> l.map { o -> if (o.id == offer.id) o.copy(saved = r.data) else o } } else s.offers
                s.copy(offers = offers, savingOfferIds = s.savingOfferIds - offer.id)
            }
            when (r) {
                is RequestState.Success -> AppState.toast(if (r.data) tr("Offer saved") else tr("Removed from saved offers"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
        }
    }
}
