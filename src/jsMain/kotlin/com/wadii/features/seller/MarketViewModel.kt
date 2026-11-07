package com.wadii.features.seller

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.domain.seller.ListingFilter
import com.wadii.domain.seller.SellerRepository
import com.wadii.domain.shared.Listing
import com.wadii.ui.parseMoney
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The filter bar as typed (strings); [applied] is what the list shows. */
data class MarketFilterForm(
    val q: String = "",
    val category: String = "",
    val areaId: String = "",
    val minPrice: String = "",
    val maxPrice: String = "",
    val errors: Map<String, String> = emptyMap()
)

data class MarketState(
    val form: MarketFilterForm = MarketFilterForm(),
    val applied: ListingFilter = ListingFilter(),
    val listings: Paged<Listing> = Paged()
)

sealed interface MarketEvent {
    data class FormChanged(val form: MarketFilterForm) : MarketEvent
    data object Apply : MarketEvent
    data object Clear : MarketEvent
    data object Retry : MarketEvent
    data object More : MarketEvent
}

/** Public marketplace browse (`GET /listings`, API_V1 §11). */
class MarketViewModel(private val repo: SellerRepository) : BaseViewModel<MarketState, MarketEvent>() {
    override val initialState: MarketState get() = MarketState()
    override val state: StateFlow<MarketState> = _state.asStateFlow()

    init { load(reset = true) }

    override fun onEvent(event: MarketEvent) {
        when (event) {
            is MarketEvent.FormChanged -> updateState { it.copy(form = event.form) }
            MarketEvent.Apply -> apply()
            MarketEvent.Clear -> { _state.value = _state.value.copy(form = MarketFilterForm(), applied = ListingFilter()); load(reset = true) }
            MarketEvent.Retry -> load(reset = !_state.value.listings.loadedOnce)
            MarketEvent.More -> load(reset = false)
        }
    }

    private fun apply() {
        val form = _state.value.form
        val errors = mutableMapOf<String, String>()
        val min = form.minPrice.takeIf { it.isNotBlank() }?.let { parseMoney(it) ?: run { errors["minPrice"] = tr("Enter a number."); null } }
        val max = form.maxPrice.takeIf { it.isNotBlank() }?.let { parseMoney(it) ?: run { errors["maxPrice"] = tr("Enter a number."); null } }
        if (min != null && max != null && min > max) errors["maxPrice"] = tr("The maximum must be at least the minimum.")
        if (errors.isNotEmpty()) { updateState { it.copy(form = form.copy(errors = errors)) }; return }
        val filter = ListingFilter(
            q = form.q.trim().ifBlank { null },
            category = form.category.ifBlank { null },
            areaId = form.areaId.toLongOrNull(),
            minPrice = min,
            maxPrice = max
        )
        _state.value = _state.value.copy(form = form.copy(errors = emptyMap()), applied = filter)
        load(reset = true)
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val current = _state.value.listings
        if (current.loading && !reset) return@launch
        val page = if (reset) 0 else current.nextPage
        _state.value = _state.value.copy(listings = (if (reset) Paged() else current).startLoading())
        val filter = _state.value.applied
        when (val r = repo.browse(filter, page)) {
            is RequestState.Success -> if (_state.value.applied == filter) _state.value = _state.value.copy(listings = _state.value.listings.loaded(r.data, reset))
            is RequestState.Error -> if (_state.value.applied == filter) _state.value = _state.value.copy(listings = _state.value.listings.failed(r))
            else -> {}
        }
    }
}
