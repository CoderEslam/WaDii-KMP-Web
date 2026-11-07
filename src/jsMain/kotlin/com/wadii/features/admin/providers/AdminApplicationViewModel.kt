package com.wadii.features.admin.providers

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.ProviderApplication
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.settle
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ApplicationAction { START_REVIEW, APPROVE, REJECT }

data class AdminApplicationState(
    val application: RequestState<ProviderApplication> = RequestState.Idle,
    /** START_REVIEW / APPROVE confirmations and the REJECT reason all use the prompt; only REJECT shows its text. */
    val prompt: Prompt<ApplicationAction>? = null
)

sealed interface AdminApplicationEvent {
    data object Refresh : AdminApplicationEvent
    data class Ask(val action: ApplicationAction) : AdminApplicationEvent
    data class PromptText(val text: String) : AdminApplicationEvent
    data object Confirm : AdminApplicationEvent
    data object Dismiss : AdminApplicationEvent
}

class AdminApplicationViewModel(private val providerId: Long, private val repo: AdminRepository) :
    BaseViewModel<AdminApplicationState, AdminApplicationEvent>() {
    override val initialState: AdminApplicationState get() = AdminApplicationState()
    override val state: StateFlow<AdminApplicationState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: AdminApplicationEvent) {
        when (event) {
            AdminApplicationEvent.Refresh -> load()
            is AdminApplicationEvent.Ask -> updateState { it.copy(prompt = Prompt(event.action, providerId)) }
            is AdminApplicationEvent.PromptText -> updateState { s -> s.copy(prompt = s.prompt?.copy(text = event.text, error = null)) }
            AdminApplicationEvent.Confirm -> confirm()
            AdminApplicationEvent.Dismiss -> updateState { it.copy(prompt = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(application = RequestState.Loading) }
        val r = repo.application(providerId)
        updateState { it.copy(application = r) }
    }

    private fun confirm() {
        val p = _state.value.prompt ?: return
        if (p.action == ApplicationAction.REJECT) reasonError(p.text)?.let { e -> updateState { it.copy(prompt = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(prompt = p.copy(busy = true))
            val (r, done) = when (p.action) {
                ApplicationAction.START_REVIEW -> repo.startReview(providerId) to tr("Review started")
                ApplicationAction.APPROVE -> repo.approve(providerId) to tr("Application approved")
                ApplicationAction.REJECT -> repo.reject(providerId, p.text.trim()) to tr("Application rejected")
            }
            val err = r.settle(done)
            if (err == null) { _state.value = _state.value.copy(prompt = null); load() }
            else _state.value = _state.value.copy(prompt = p.copy(busy = false, error = dialogMessage(err)))
        }
    }
}
