package com.wadii.features.marketplace.providers

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Koin parameters of [ProvidersViewModel] (a holder, because `parametersOf` and null values don't mix well). */
data class ProvidersArgs(val query: String, val serviceId: Long?)

data class ProvidersState(
    val query: String = "",
    val serviceId: Long? = null,
    val services: RequestState<List<CatalogService>> = RequestState.Idle,
    val providers: Paged<PublicProvider> = Paged(),
    /** The caller's position, only after they asked to sort addresses by distance. */
    val lat: Double? = null,
    val lon: Double? = null,
    val locating: Boolean = false,
    val locationError: String? = null
)

sealed interface ProvidersEvent {
    data class SetQuery(val query: String) : ProvidersEvent
    data class SelectService(val serviceId: Long?) : ProvidersEvent
    data object LoadMore : ProvidersEvent
    data object Retry : ProvidersEvent
    data object Locating : ProvidersEvent
    data class Located(val lat: Double, val lon: Double) : ProvidersEvent
    data class LocationFailed(val message: String) : ProvidersEvent
}

class ProvidersViewModel(
    args: ProvidersArgs,
    private val market: MarketplaceRepository,
    private val catalog: CatalogRepository
) : BaseViewModel<ProvidersState, ProvidersEvent>() {
    override val initialState get() = ProvidersState()
    override val state: StateFlow<ProvidersState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        _state.update { it.copy(query = args.query, serviceId = args.serviceId) }
        screenModelScope.launch {
            _state.update { it.copy(services = RequestState.Loading) }
            val r = catalog.services()
            _state.update { it.copy(services = r) }
        }
        load(reset = true)
    }

    override fun onEvent(event: ProvidersEvent) {
        when (event) {
            is ProvidersEvent.SetQuery -> {
                _state.update { it.copy(query = event.query) }
                searchJob?.cancel()
                searchJob = screenModelScope.launch { delay(350); load(reset = true) }
            }
            is ProvidersEvent.SelectService -> {
                _state.update { it.copy(serviceId = event.serviceId) }
                load(reset = true)
            }
            ProvidersEvent.LoadMore -> load(reset = false)
            ProvidersEvent.Retry -> load(reset = !_state.value.providers.loadedOnce)
            ProvidersEvent.Locating -> _state.update { it.copy(locating = true, locationError = null) }
            is ProvidersEvent.Located -> _state.update { it.copy(lat = event.lat, lon = event.lon, locating = false, locationError = null) }
            is ProvidersEvent.LocationFailed -> _state.update { it.copy(locating = false, locationError = event.message) }
        }
    }

    private fun load(reset: Boolean) {
        val current = _state.value
        if (!reset && (current.providers.loading || current.providers.endReached)) return
        loadJob?.cancel()
        val page = if (reset) 0 else current.providers.nextPage
        _state.update { s -> s.copy(providers = (if (reset) Paged() else s.providers).startLoading()) }
        loadJob = screenModelScope.launch {
            val s = _state.value
            when (val r = market.providers(s.serviceId, s.query, page)) {
                is RequestState.Success -> _state.update { it.copy(providers = it.providers.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> _state.update { it.copy(providers = it.providers.failed(r)) }
                else -> {}
            }
        }
    }
}
