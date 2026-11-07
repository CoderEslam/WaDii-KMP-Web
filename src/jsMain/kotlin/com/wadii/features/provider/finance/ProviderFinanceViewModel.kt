package com.wadii.features.provider.finance

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.provider.ProviderFinanceRepository
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.LedgerStatus
import com.wadii.domain.shared.LedgerType
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReportPaidForm(
    val entry: LedgerEntry,
    val method: PaymentMethod = PaymentMethod.CASH,
    val reference: String = "",
    val error: String? = null,
    val saving: Boolean = false
)

data class ProviderFinanceState(
    val subscription: RequestState<ProviderSubscription> = RequestState.Idle,
    val type: LedgerType? = null,
    val status: LedgerStatus? = null,
    val ledger: Paged<LedgerEntry> = Paged(),
    val report: ReportPaidForm? = null
)

sealed interface ProviderFinanceEvent {
    data object Refresh : ProviderFinanceEvent
    data object More : ProviderFinanceEvent
    data class Filter(val type: LedgerType?, val status: LedgerStatus?) : ProviderFinanceEvent
    data class AskReport(val entry: LedgerEntry?) : ProviderFinanceEvent
    data class ReportChanged(val form: ReportPaidForm) : ProviderFinanceEvent
    data object ConfirmReport : ProviderFinanceEvent
}

class ProviderFinanceViewModel(private val repo: ProviderFinanceRepository) : BaseViewModel<ProviderFinanceState, ProviderFinanceEvent>() {
    override val initialState: ProviderFinanceState get() = ProviderFinanceState()
    override val state: StateFlow<ProviderFinanceState> = _state.asStateFlow()

    init {
        loadSubscription()
        loadLedger(null, null, reset = true)
    }

    override fun onEvent(event: ProviderFinanceEvent) {
        when (event) {
            ProviderFinanceEvent.Refresh -> { loadSubscription(); loadLedger(_state.value.type, _state.value.status, reset = true) }
            ProviderFinanceEvent.More -> if (!_state.value.ledger.loading) loadLedger(_state.value.type, _state.value.status, reset = false)
            is ProviderFinanceEvent.Filter -> loadLedger(event.type, event.status, reset = true)
            is ProviderFinanceEvent.AskReport -> updateState { it.copy(report = event.entry?.let { e -> ReportPaidForm(e) }) }
            is ProviderFinanceEvent.ReportChanged -> updateState { it.copy(report = event.form) }
            ProviderFinanceEvent.ConfirmReport -> report()
        }
    }

    private fun loadSubscription() = screenModelScope.launch {
        if (_state.value.subscription !is RequestState.Success) updateState { it.copy(subscription = RequestState.Loading) }
        val r = repo.subscription()
        updateState { it.copy(subscription = r) }
    }

    private fun loadLedger(type: LedgerType?, status: LedgerStatus?, reset: Boolean) = screenModelScope.launch {
        val current = _state.value.ledger
        val page = if (reset) 0 else current.nextPage
        _state.value = _state.value.copy(type = type, status = status, ledger = if (reset) Paged<LedgerEntry>().startLoading() else current.startLoading())
        val r = repo.ledger(type, status, page)
        if (_state.value.type != type || _state.value.status != status) return@launch
        updateState { s ->
            when (r) {
                is RequestState.Success -> s.copy(ledger = s.ledger.loaded(r.data, reset = page == 0))
                is RequestState.Error -> s.copy(ledger = s.ledger.failed(r))
                else -> s
            }
        }
    }

    private fun report() {
        val form = _state.value.report ?: return
        if (form.reference.length > 120) { updateState { it.copy(report = form.copy(error = tr("Keep the reference under 120 characters."))) }; return }
        screenModelScope.launch {
            updateState { it.copy(report = form.copy(saving = true, error = null)) }
            when (val r = repo.reportPaid(form.entry.id, form.method, form.reference.trim())) {
                is RequestState.Success -> {
                    AppState.toast(tr("Payment reported"))
                    updateState { it.copy(report = null) }
                    loadLedger(_state.value.type, _state.value.status, reset = true)
                    loadSubscription()
                }
                is RequestState.Error -> {
                    if (r.apiCode in ErrorCodes.staleState) {
                        AppState.toast(r.message, isError = true)
                        updateState { it.copy(report = null) }
                        loadLedger(_state.value.type, _state.value.status, reset = true)
                    } else updateState { it.copy(report = form.copy(saving = false, error = r.message)) }
                }
                else -> {}
            }
        }
    }
}
