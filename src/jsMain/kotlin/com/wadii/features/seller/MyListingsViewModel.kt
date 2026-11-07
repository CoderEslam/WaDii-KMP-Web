package com.wadii.features.seller

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.seller.SellerAccount
import com.wadii.domain.seller.SellerRepository
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MyListingsState(
    val status: ListingStatus? = null,
    val listings: Paged<Listing> = Paged(),
    val account: RequestState<SellerAccount> = RequestState.Idle,
    val asking: Pair<Listing, ListingAction>? = null,
    val busy: Boolean = false
)

sealed interface MyListingsEvent {
    /** The screen (re)appeared: first load, or a refresh after coming back from the editor / detail. */
    data object Appear : MyListingsEvent
    data object Refresh : MyListingsEvent
    data object More : MyListingsEvent
    data class Status(val status: ListingStatus?) : MyListingsEvent
    data class Ask(val listing: Listing, val action: ListingAction) : MyListingsEvent
    data object CancelAsk : MyListingsEvent
    data object Confirm : MyListingsEvent
}

/** The seller's own listings (`GET /me/listings`) with the quota from `GET /me/seller` (API_V1 §11). */
class MyListingsViewModel(private val repo: SellerRepository) : BaseViewModel<MyListingsState, MyListingsEvent>() {
    override val initialState: MyListingsState get() = MyListingsState()
    override val state: StateFlow<MyListingsState> = _state.asStateFlow()

    override fun onEvent(event: MyListingsEvent) {
        when (event) {
            MyListingsEvent.Appear, MyListingsEvent.Refresh -> { load(reset = true); loadAccount() }
            MyListingsEvent.More -> load(reset = false)
            is MyListingsEvent.Status -> { _state.value = _state.value.copy(status = event.status, listings = Paged()); load(reset = true) }
            is MyListingsEvent.Ask -> updateState { it.copy(asking = event.listing to event.action) }
            MyListingsEvent.CancelAsk -> updateState { it.copy(asking = null) }
            MyListingsEvent.Confirm -> runAction()
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val current = _state.value.listings
        if (current.loading && !reset) return@launch
        val page = if (reset) 0 else current.nextPage
        // A refresh keeps the rows on screen until the new page arrives.
        _state.value = _state.value.copy(listings = current.startLoading())
        val status = _state.value.status
        val r = repo.myListings(status, page)
        if (_state.value.status != status) return@launch
        when (r) {
            is RequestState.Success -> _state.value = _state.value.copy(listings = _state.value.listings.loaded(r.data, reset))
            is RequestState.Error -> _state.value = _state.value.copy(listings = _state.value.listings.failed(r))
            else -> {}
        }
    }

    private fun loadAccount() = screenModelScope.launch {
        if (_state.value.account !is RequestState.Success) updateState { it.copy(account = RequestState.Loading) }
        val r = repo.account()
        updateState { it.copy(account = r) }
    }

    private fun runAction() {
        val (listing, action) = _state.value.asking ?: return
        screenModelScope.launch {
            updateState { it.copy(busy = true) }
            val r = when (action) {
                ListingAction.SUBMIT -> repo.submit(listing.id)
                ListingAction.MARK_SOLD -> repo.markSold(listing.id)
                ListingAction.CLOSE -> repo.close(listing.id)
            }
            when (r) {
                is RequestState.Success -> AppState.toast(action.doneToast)
                // LISTING_LIMIT_REACHED already says "close or mark one sold first"; every outcome re-fetches below.
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(asking = null, busy = false) }
            load(reset = true)
            loadAccount()
        }
    }
}
