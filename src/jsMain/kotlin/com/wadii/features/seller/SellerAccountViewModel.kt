package com.wadii.features.seller

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.seller.SellerAccount
import com.wadii.domain.seller.SellerRepository
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.PaymentMethod
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SellerAccountState(
    val account: RequestState<SellerAccount> = RequestState.Idle,
    val reporting: ReportPaidForm? = null
)

sealed interface SellerAccountEvent {
    data object Appear : SellerAccountEvent
    data object Refresh : SellerAccountEvent
    data class ReportPaid(val entry: LedgerEntry) : SellerAccountEvent
    data class ReportChanged(val form: ReportPaidForm) : SellerAccountEvent
    data object SubmitReport : SellerAccountEvent
    data object CloseReport : SellerAccountEvent
}

/** Quota and seller fees (`GET /me/seller`), report a fee as paid (`POST /me/ledger/{id}/report-paid`). */
class SellerAccountViewModel(private val repo: SellerRepository) : BaseViewModel<SellerAccountState, SellerAccountEvent>() {
    override val initialState: SellerAccountState get() = SellerAccountState()
    override val state: StateFlow<SellerAccountState> = _state.asStateFlow()

    override fun onEvent(event: SellerAccountEvent) {
        when (event) {
            SellerAccountEvent.Appear, SellerAccountEvent.Refresh -> load()
            is SellerAccountEvent.ReportPaid -> updateState { it.copy(reporting = ReportPaidForm(event.entry.id, event.entry.amount)) }
            is SellerAccountEvent.ReportChanged -> updateState { it.copy(reporting = event.form) }
            SellerAccountEvent.SubmitReport -> submitReport()
            SellerAccountEvent.CloseReport -> updateState { it.copy(reporting = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        if (_state.value.account !is RequestState.Success) updateState { it.copy(account = RequestState.Loading) }
        val r = repo.account()
        if (r is RequestState.Error && _state.value.account is RequestState.Success) { AppState.toast(r.message, isError = true); return@launch }
        updateState { it.copy(account = r) }
    }

    private fun submitReport() {
        val form = _state.value.reporting ?: return
        val method = PaymentMethod.selectable.firstOrNull { it.name == form.method }
        if (method == null) { updateState { it.copy(reporting = form.copy(error = tr("Choose how you paid."))) }; return }
        screenModelScope.launch {
            updateState { it.copy(reporting = form.copy(busy = true, error = null)) }
            when (val r = repo.reportFeePaid(form.entryId, method, form.reference.trim())) {
                is RequestState.Success -> {
                    AppState.toast(tr("Reported as paid"))
                    updateState { it.copy(reporting = null) }
                }
                is RequestState.Error -> {
                    AppState.toast(r.message, isError = true)
                    updateState { it.copy(reporting = null) }
                }
                else -> {}
            }
            load()
        }
    }
}
