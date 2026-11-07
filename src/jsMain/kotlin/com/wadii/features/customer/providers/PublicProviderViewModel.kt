package com.wadii.features.customer.providers

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.providers.ProvidersRepository
import com.wadii.domain.providers.PublicProvider
import com.wadii.domain.shared.Rating
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PublicProviderState(
    val provider: RequestState<PublicProvider> = RequestState.Idle,
    val ratings: Paged<Rating> = Paged()
)

sealed interface PublicProviderEvent {
    data object Refresh : PublicProviderEvent
    data object RetryRatings : PublicProviderEvent
    data object MoreRatings : PublicProviderEvent
}

class PublicProviderViewModel(private val providerId: Long, private val repo: ProvidersRepository) :
    BaseViewModel<PublicProviderState, PublicProviderEvent>() {
    override val initialState: PublicProviderState get() = PublicProviderState()
    override val state: StateFlow<PublicProviderState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: PublicProviderEvent) {
        when (event) {
            PublicProviderEvent.Refresh -> load()
            PublicProviderEvent.RetryRatings -> loadRatings(reset = true)
            PublicProviderEvent.MoreRatings -> loadRatings(reset = false)
        }
    }

    private fun load() {
        screenModelScope.launch {
            updateState { it.copy(provider = RequestState.Loading) }
            val r = repo.get(providerId)
            updateState { it.copy(provider = r) }
        }
        loadRatings(reset = true)
    }

    private fun loadRatings(reset: Boolean) {
        val current = _state.value.ratings
        if (current.loading || (!reset && current.endReached)) return
        val page = if (reset) 0 else current.nextPage
        screenModelScope.launch {
            updateState { it.copy(ratings = it.ratings.startLoading()) }
            when (val r = repo.ratings(providerId, page)) {
                is RequestState.Success -> updateState { it.copy(ratings = it.ratings.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> updateState { it.copy(ratings = it.ratings.failed(r)) }
                else -> {}
            }
        }
    }
}
