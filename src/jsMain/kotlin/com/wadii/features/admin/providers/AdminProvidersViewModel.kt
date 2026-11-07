package com.wadii.features.admin.providers

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.domain.admin.AdminProvider
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.ProviderStatus
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.settle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ProviderAction { SUSPEND, REACTIVATE }

data class AdminProvidersState(
    val query: String = "",
    val status: ProviderStatus? = null,
    val providers: Paged<AdminProvider> = Paged(),
    val prompt: Prompt<ProviderAction>? = null
)

sealed interface AdminProvidersEvent {
    data class QueryChanged(val value: String) : AdminProvidersEvent
    data class StatusChanged(val status: ProviderStatus?) : AdminProvidersEvent
    data object Search : AdminProvidersEvent
    data object ClearFilters : AdminProvidersEvent
    data object Refresh : AdminProvidersEvent
    data object More : AdminProvidersEvent
    data class Ask(val action: ProviderAction, val provider: AdminProvider) : AdminProvidersEvent
    data class PromptText(val text: String) : AdminProvidersEvent
    data object Confirm : AdminProvidersEvent
    data object Dismiss : AdminProvidersEvent
}

class AdminProvidersViewModel(private val repo: AdminRepository) : BaseViewModel<AdminProvidersState, AdminProvidersEvent>() {
    override val initialState: AdminProvidersState get() = AdminProvidersState()
    override val state: StateFlow<AdminProvidersState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminProvidersEvent) {
        when (event) {
            is AdminProvidersEvent.QueryChanged -> updateState { it.copy(query = event.value) }
            is AdminProvidersEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminProvidersEvent.Search, AdminProvidersEvent.Refresh -> load(reset = true)
            AdminProvidersEvent.ClearFilters -> { _state.value = _state.value.copy(query = "", status = null); load(reset = true) }
            AdminProvidersEvent.More -> load(reset = false)
            is AdminProvidersEvent.Ask -> updateState { it.copy(prompt = Prompt(event.action, event.provider.providerId, event.provider.businessName)) }
            is AdminProvidersEvent.PromptText -> updateState { s -> s.copy(prompt = s.prompt?.copy(text = event.text, error = null)) }
            AdminProvidersEvent.Confirm -> confirm()
            AdminProvidersEvent.Dismiss -> updateState { it.copy(prompt = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.providers.loading || s.providers.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.providers
        _state.value = s.copy(providers = current.startLoading())
        val r = repo.providers(s.query, s.status?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(providers = current.after(r))
    }

    private fun confirm() {
        val p = _state.value.prompt ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(prompt = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(prompt = p.copy(busy = true))
            val (r, done) = when (p.action) {
                ProviderAction.SUSPEND -> repo.suspendProvider(p.id, p.text.trim()) to tr("Provider suspended")
                ProviderAction.REACTIVATE -> repo.reactivateProvider(p.id, p.text.trim()) to tr("Provider reactivated")
            }
            val err = r.settle(done)
            if (err == null) { _state.value = _state.value.copy(prompt = null); load(reset = true) }
            else _state.value = _state.value.copy(prompt = p.copy(busy = false, error = dialogMessage(err)))
        }
    }
}
