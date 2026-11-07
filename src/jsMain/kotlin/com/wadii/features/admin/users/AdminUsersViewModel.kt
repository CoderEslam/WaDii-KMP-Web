package com.wadii.features.admin.users

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.domain.admin.AccountStatus
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminUser
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.settle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class UserAction { SUSPEND, BAN, REACTIVATE }

data class AdminUsersState(
    val query: String = "",
    val status: AccountStatus? = null,
    val users: Paged<AdminUser> = Paged(),
    val prompt: Prompt<UserAction>? = null
)

sealed interface AdminUsersEvent {
    data class QueryChanged(val value: String) : AdminUsersEvent
    data class StatusChanged(val status: AccountStatus?) : AdminUsersEvent
    data object Search : AdminUsersEvent
    data object ClearFilters : AdminUsersEvent
    data object Refresh : AdminUsersEvent
    data object More : AdminUsersEvent
    data class Ask(val action: UserAction, val user: AdminUser) : AdminUsersEvent
    data class PromptText(val text: String) : AdminUsersEvent
    data object Confirm : AdminUsersEvent
    data object Dismiss : AdminUsersEvent
}

class AdminUsersViewModel(private val repo: AdminRepository) : BaseViewModel<AdminUsersState, AdminUsersEvent>() {
    override val initialState: AdminUsersState get() = AdminUsersState()
    override val state: StateFlow<AdminUsersState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminUsersEvent) {
        when (event) {
            is AdminUsersEvent.QueryChanged -> updateState { it.copy(query = event.value) }
            is AdminUsersEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminUsersEvent.Search, AdminUsersEvent.Refresh -> load(reset = true)
            AdminUsersEvent.ClearFilters -> { _state.value = _state.value.copy(query = "", status = null); load(reset = true) }
            AdminUsersEvent.More -> load(reset = false)
            is AdminUsersEvent.Ask -> updateState { it.copy(prompt = Prompt(event.action, event.user.id, event.user.fullName)) }
            is AdminUsersEvent.PromptText -> updateState { s -> s.copy(prompt = s.prompt?.copy(text = event.text, error = null)) }
            AdminUsersEvent.Confirm -> confirm()
            AdminUsersEvent.Dismiss -> updateState { it.copy(prompt = null) }
        }
    }


    /** [reset] reloads from page 0 (filters changed or after an action); otherwise appends the next page. */
    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.users.loading || s.users.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.users
        _state.value = s.copy(users = current.startLoading())
        val r = repo.users(s.query, s.status?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(users = current.after(r))
    }

    private fun confirm() {
        val p = _state.value.prompt ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(prompt = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(prompt = p.copy(busy = true))
            val reason = p.text.trim()
            val (r, done) = when (p.action) {
                UserAction.SUSPEND -> repo.suspendUser(p.id, reason) to tr("Account suspended")
                UserAction.BAN -> repo.banUser(p.id, reason) to tr("Account banned")
                UserAction.REACTIVATE -> repo.reactivateUser(p.id, reason) to tr("Account reactivated")
            }
            val err = r.settle(done)
            if (err == null) { _state.value = _state.value.copy(prompt = null); load(reset = true) }
            else _state.value = _state.value.copy(prompt = p.copy(busy = false, error = dialogMessage(err)))
        }
    }
}
