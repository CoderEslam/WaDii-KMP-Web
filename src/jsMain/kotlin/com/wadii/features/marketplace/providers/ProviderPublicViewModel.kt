package com.wadii.features.marketplace.providers

import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.MarketplaceRules
import com.wadii.domain.marketplace.PromoOffer
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.domain.marketplace.ToggleFollowUseCase
import com.wadii.domain.marketplace.ToggleSaveOfferUseCase
import com.wadii.domain.shared.PoliciesRepository
import com.wadii.domain.shared.Policy
import com.wadii.domain.shared.Rating
import com.wadii.domain.shared.RatingsRepository
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProviderPublicState(
    val provider: RequestState<PublicProvider> = RequestState.Idle,
    /** Null until known (the public view carries no follow flag; see repository). */
    val following: Boolean? = null,
    val followBusy: Boolean = false,
    val policies: RequestState<List<Policy>> = RequestState.Idle,
    val ratings: Paged<Rating> = Paged(),
    val offers: Paged<PromoOffer> = Paged(),
    val savingOfferIds: Set<Long> = emptySet()
)

sealed interface ProviderPublicEvent {
    data object Retry : ProviderPublicEvent
    data object ToggleFollow : ProviderPublicEvent
    data object RetryPolicies : ProviderPublicEvent
    data object MoreRatings : ProviderPublicEvent
    data object MoreOffers : ProviderPublicEvent
    data class ToggleSave(val offer: PromoOffer) : ProviderPublicEvent
    data class DeleteRating(val id: Long) : ProviderPublicEvent
}

class ProviderPublicViewModel(
    private val providerId: Long,
    private val market: MarketplaceRepository,
    private val ratingsRepo: RatingsRepository,
    private val policiesRepo: PoliciesRepository,
    private val toggleFollow: ToggleFollowUseCase,
    private val toggleSave: ToggleSaveOfferUseCase
) : BaseViewModel<ProviderPublicState, ProviderPublicEvent>() {
    override val initialState get() = ProviderPublicState()
    override val state: StateFlow<ProviderPublicState> = _state.asStateFlow()

    private val own = MarketplaceRules.isOwnProfile(providerId)

    init { loadAll() }

    override fun onEvent(event: ProviderPublicEvent) {
        when (event) {
            ProviderPublicEvent.Retry -> loadAll()
            ProviderPublicEvent.ToggleFollow -> follow()
            ProviderPublicEvent.RetryPolicies -> loadPolicies()
            ProviderPublicEvent.MoreRatings -> loadRatings(reset = false)
            ProviderPublicEvent.MoreOffers -> loadOffers(reset = false)
            is ProviderPublicEvent.ToggleSave -> save(event.offer)
            is ProviderPublicEvent.DeleteRating -> deleteRating(event.id)
        }
    }

    private fun loadAll() {
        loadProvider(quiet = false)
        loadPolicies()
        loadRatings(reset = true)
        loadOffers(reset = true)
        if (!own && MarketplaceRules.canOrder()) screenModelScope.launch {
            val r = market.isFollowing(providerId)
            if (r is RequestState.Success) _state.update { it.copy(following = r.data) }
        }
    }

    /** [quiet]: keep showing the current profile while re-reading it (after follow / unfollow). */
    private fun loadProvider(quiet: Boolean) = screenModelScope.launch {
        if (!quiet) _state.update { it.copy(provider = RequestState.Loading) }
        val r = market.provider(providerId)
        if (quiet && r !is RequestState.Success) return@launch
        _state.update { it.copy(provider = r) }
    }

    private fun loadPolicies() = screenModelScope.launch {
        _state.update { it.copy(policies = RequestState.Loading) }
        val r = policiesRepo.providerPolicies(providerId)
        _state.update { it.copy(policies = r) }
    }

    private fun deleteRating(id: Long) = screenModelScope.launch {
        when (val r = ratingsRepo.delete(id)) {
            is RequestState.Success -> {
                AppState.toast(tr("Review removed."))
                loadRatings(reset = true)
                loadProvider(quiet = true)
            }
            is RequestState.Error -> AppState.toast(r.message, true)
            else -> {}
        }
    }

    private fun loadRatings(reset: Boolean) {
        val cur = _state.value.ratings
        if (!reset && (cur.loading || cur.endReached)) return
        val page = if (reset) 0 else cur.nextPage
        _state.update { s -> s.copy(ratings = (if (reset) Paged() else s.ratings).startLoading()) }
        screenModelScope.launch {
            when (val r = ratingsRepo.providerRatings(providerId, page, 10)) {
                is RequestState.Success -> _state.update { it.copy(ratings = it.ratings.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> _state.update { it.copy(ratings = it.ratings.failed(r)) }
                else -> {}
            }
        }
    }

    private fun loadOffers(reset: Boolean) {
        val cur = _state.value.offers
        if (!reset && (cur.loading || cur.endReached)) return
        val page = if (reset) 0 else cur.nextPage
        _state.update { s -> s.copy(offers = (if (reset) Paged() else s.offers).startLoading()) }
        screenModelScope.launch {
            when (val r = market.offers(null, providerId, page, 6)) {
                is RequestState.Success -> _state.update { it.copy(offers = it.offers.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> _state.update { it.copy(offers = it.offers.failed(r)) }
                else -> {}
            }
        }
    }

    private fun follow() {
        val s = _state.value
        if (own || s.followBusy) return
        val wasFollowing = s.following == true
        _state.update { it.copy(followBusy = true) }
        screenModelScope.launch {
            val r = toggleFollow(providerId, wasFollowing)
            when (r) {
                is RequestState.Success -> {
                    val changed = r.data != wasFollowing
                    // Count moves only after the server confirmed, then the profile is re-read for the real number.
                    _state.update { st ->
                        st.copy(
                            following = r.data, followBusy = false,
                            provider = if (changed) st.provider.map { p -> p.copy(followersCount = (p.followersCount + if (r.data) 1 else -1).coerceAtLeast(0)) } else st.provider
                        )
                    }
                    AppState.toast(if (r.data) tr("You follow this provider") else tr("Unfollowed"))
                    loadProvider(quiet = true)
                }
                is RequestState.Error -> {
                    _state.update { it.copy(followBusy = false) }
                    AppState.toast(r.message, isError = true)
                }
                else -> _state.update { it.copy(followBusy = false) }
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
            when (r) {
                is RequestState.Success -> AppState.toast(if (r.data) tr("Offer saved") else tr("Removed from saved offers"))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
        }
    }
}
