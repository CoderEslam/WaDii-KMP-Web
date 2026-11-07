package com.wadii.features.seller

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.seller.SellerRepository
import com.wadii.domain.shared.Listing
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** "Report this listing" form (opens a LISTING dispute). */
data class ReportListingForm(val description: String = "", val error: String? = null, val busy: Boolean = false)

data class ListingDetailState(
    val listing: RequestState<Listing> = RequestState.Idle,
    val asking: ListingAction? = null,
    val busy: Boolean = false,
    val report: ReportListingForm? = null,
    /** One-shot: dispute opened, the screen navigates to it and calls [ListingDetailEvent.DisputeShown]. */
    val openedDisputeId: Long? = null
)

sealed interface ListingDetailEvent {
    /** The screen (re)appeared: first load, or a quiet refresh after coming back from the editor. */
    data object Appear : ListingDetailEvent
    data object Refresh : ListingDetailEvent
    data class Ask(val action: ListingAction?) : ListingDetailEvent
    data object Confirm : ListingDetailEvent
    data object OpenReport : ListingDetailEvent
    data class ReportChanged(val form: ReportListingForm) : ListingDetailEvent
    data object SendReport : ListingDetailEvent
    data object CloseReport : ListingDetailEvent
    data object DisputeShown : ListingDetailEvent
}

/** One listing (`GET /listings/{id}`) with owner actions and "report this listing" (API_V1 §10, §11). */
class ListingDetailViewModel(private val listingId: Long, private val repo: SellerRepository) :
    BaseViewModel<ListingDetailState, ListingDetailEvent>() {
    override val initialState: ListingDetailState get() = ListingDetailState()
    override val state: StateFlow<ListingDetailState> = _state.asStateFlow()

    private var loadedOnce = false

    private fun appear() { if (loadedOnce) refresh(silent = true) else { loadedOnce = true; refresh(silent = false) } }

    override fun onEvent(event: ListingDetailEvent) {
        when (event) {
            ListingDetailEvent.Appear -> appear()
            ListingDetailEvent.Refresh -> refresh(silent = false)
            is ListingDetailEvent.Ask -> updateState { it.copy(asking = event.action) }
            ListingDetailEvent.Confirm -> runAction()
            ListingDetailEvent.OpenReport -> updateState { it.copy(report = ReportListingForm()) }
            is ListingDetailEvent.ReportChanged -> updateState { it.copy(report = event.form) }
            ListingDetailEvent.SendReport -> sendReport()
            ListingDetailEvent.CloseReport -> updateState { it.copy(report = null) }
            ListingDetailEvent.DisputeShown -> updateState { it.copy(openedDisputeId = null) }
        }
    }

    private fun refresh(silent: Boolean) = screenModelScope.launch {
        if (!silent || _state.value.listing !is RequestState.Success) updateState { it.copy(listing = RequestState.Loading) }
        val r = repo.listing(listingId)
        if (silent && r is RequestState.Error && _state.value.listing is RequestState.Success) return@launch
        updateState { it.copy(listing = r) }
    }

    private fun runAction() {
        val action = _state.value.asking ?: return
        screenModelScope.launch {
            updateState { it.copy(busy = true) }
            val r = when (action) {
                ListingAction.SUBMIT -> repo.submit(listingId)
                ListingAction.MARK_SOLD -> repo.markSold(listingId)
                ListingAction.CLOSE -> repo.close(listingId)
            }
            when (r) {
                is RequestState.Success -> AppState.toast(action.doneToast)
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            updateState { it.copy(asking = null, busy = false) }
            refresh(silent = true)
        }
    }

    private fun sendReport() {
        val form = _state.value.report ?: return
        val text = form.description.trim()
        if (text.length < 10) {
            updateState { it.copy(report = form.copy(error = tr("Tell WaDii what's wrong in a sentence or two."))) }
            return
        }
        screenModelScope.launch {
            updateState { it.copy(report = form.copy(busy = true, error = null)) }
            when (val r = repo.reportListing(listingId, text)) {
                is RequestState.Success -> {
                    AppState.toast(tr("Report sent"))
                    updateState { it.copy(report = null, openedDisputeId = r.data) }
                }
                is RequestState.Error -> updateState { it.copy(report = form.copy(busy = false, error = r.details["description"] ?: r.message)) }
                else -> {}
            }
        }
    }
}
