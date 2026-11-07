package com.wadii.features.marketplace.offers

import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.PromoOffer
import com.wadii.domain.marketplace.ToggleSaveOfferUseCase
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ── Current offers ─────────────────────────────────────────────────────────────────────────────────
data class PromotionsState(
    val serviceId: Long? = null,
    val services: RequestState<List<CatalogService>> = RequestState.Idle,
    val offers: Paged<PromoOffer> = Paged(),
    val savingOfferIds: Set<Long> = emptySet()
)

sealed interface PromotionsEvent {
    data class SelectService(val serviceId: Long?) : PromotionsEvent
    data object LoadMore : PromotionsEvent
    data object Retry : PromotionsEvent
    data class ToggleSave(val offer: PromoOffer) : PromotionsEvent
}

class PromotionsViewModel(
    private val market: MarketplaceRepository,
    private val catalog: CatalogRepository,
    private val toggleSave: ToggleSaveOfferUseCase
) : BaseViewModel<PromotionsState, PromotionsEvent>() {
    override val initialState get() = PromotionsState()
    override val state: StateFlow<PromotionsState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        screenModelScope.launch {
            _state.update { it.copy(services = RequestState.Loading) }
            val r = catalog.services()
            _state.update { it.copy(services = r) }
        }
        load(reset = true)
    }

    override fun onEvent(event: PromotionsEvent) {
        when (event) {
            is PromotionsEvent.SelectService -> { _state.update { it.copy(serviceId = event.serviceId) }; load(reset = true) }
            PromotionsEvent.LoadMore -> load(reset = false)
            PromotionsEvent.Retry -> load(reset = !_state.value.offers.loadedOnce)
            is PromotionsEvent.ToggleSave -> save(event.offer)
        }
    }

    private fun load(reset: Boolean) {
        val cur = _state.value.offers
        if (!reset && (cur.loading || cur.endReached)) return
        loadJob?.cancel()
        val page = if (reset) 0 else cur.nextPage
        _state.update { s -> s.copy(offers = (if (reset) Paged() else s.offers).startLoading()) }
        loadJob = screenModelScope.launch {
            when (val r = market.offers(_state.value.serviceId, null, page)) {
                is RequestState.Success -> _state.update { it.copy(offers = it.offers.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> _state.update { it.copy(offers = it.offers.failed(r)) }
                else -> {}
            }
        }
    }

    private fun save(offer: PromoOffer) {
        if (offer.id in _state.value.savingOfferIds) return
        _state.update { it.copy(savingOfferIds = it.savingOfferIds + offer.id) }
        screenModelScope.launch {
            val r = toggleSave(offer.id, offer.saved)
            _state.update { s ->
                s.copy(
                    offers = if (r is RequestState.Success) s.offers.replace(offer.copy(saved = r.data)) { a, b -> a.id == b.id } else s.offers,
                    savingOfferIds = s.savingOfferIds - offer.id
                )
            }
            toastResult(r)
        }
    }
}

// ── Saved offers ───────────────────────────────────────────────────────────────────────────────────
data class SavedOffersState(val offers: Paged<PromoOffer> = Paged(), val removingIds: Set<Long> = emptySet())

sealed interface SavedOffersEvent {
    data object LoadMore : SavedOffersEvent
    data object Retry : SavedOffersEvent
    data object Refresh : SavedOffersEvent
    data class Remove(val offer: PromoOffer) : SavedOffersEvent
}

class SavedOffersViewModel(
    private val market: MarketplaceRepository,
    private val toggleSave: ToggleSaveOfferUseCase
) : BaseViewModel<SavedOffersState, SavedOffersEvent>() {
    override val initialState get() = SavedOffersState()
    override val state: StateFlow<SavedOffersState> = _state.asStateFlow()

    init { load(reset = true) }

    override fun onEvent(event: SavedOffersEvent) {
        when (event) {
            SavedOffersEvent.LoadMore -> load(reset = false)
            SavedOffersEvent.Retry -> load(reset = !_state.value.offers.loadedOnce)
            SavedOffersEvent.Refresh -> load(reset = true)
            is SavedOffersEvent.Remove -> remove(event.offer)
        }
    }

    private fun load(reset: Boolean) {
        val cur = _state.value.offers
        if (!reset && (cur.loading || cur.endReached)) return
        val page = if (reset) 0 else cur.nextPage
        _state.update { s -> s.copy(offers = (if (reset) Paged() else s.offers).startLoading()) }
        screenModelScope.launch {
            when (val r = market.savedOffers(page)) {
                is RequestState.Success -> _state.update { it.copy(offers = it.offers.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> _state.update { it.copy(offers = it.offers.failed(r)) }
                else -> {}
            }
        }
    }

    private fun remove(offer: PromoOffer) {
        if (offer.id in _state.value.removingIds) return
        _state.update { it.copy(removingIds = it.removingIds + offer.id) }
        screenModelScope.launch {
            val r = toggleSave(offer.id, currentlySaved = true)
            _state.update { s ->
                val offers = if (r is RequestState.Success && !r.data) {
                    s.offers.copy(items = s.offers.items.filter { it.id != offer.id }, totalItems = (s.offers.totalItems - 1).coerceAtLeast(0))
                } else s.offers
                s.copy(offers = offers, removingIds = s.removingIds - offer.id)
            }
            toastResult(r)
            // Keep paging consistent after removals: re-read from the server once the visible list runs dry.
            val after = _state.value.offers
            if (r is RequestState.Success && after.items.isEmpty() && after.totalItems > 0) load(reset = true)
        }
    }
}

private fun toastResult(r: RequestState<Boolean>) {
    when (r) {
        is RequestState.Success -> AppState.toast(if (r.data) tr("Offer saved") else tr("Removed from saved offers"))
        is RequestState.Error -> AppState.toast(r.message, isError = true)
        else -> {}
    }
}
