package com.wadii.features.admin.users

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.core.network.ErrorCodes
import com.wadii.core.session.AccountStatus
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Role
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.NewAdmin

import com.wadii.features.admin.common.AdminViewModel
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What sits on top of the account detail. */
sealed interface UsersDialog {
    data class Status(val user: AdminUser, val status: AccountStatus) : UsersDialog
    data class Roles(val user: AdminUser) : UsersDialog
    data object NewAdmin : UsersDialog
}

data class AdminUsersState(
    val role: Role? = null,
    val query: String = "",
    val users: Paged<AdminUser> = Paged(),
    /** Open account (GET /admin/users/{id}), or null. */
    val detail: RequestState<AdminUser>? = null,
    val dialog: UsersDialog? = null,
    val busy: Boolean = false,
    /** Field errors (server `details` or local checks) of the open dialog. */
    val errors: Map<String, String> = emptyMap(),
    /** Non-field failure of the open dialog. */
    val failure: String? = null
)

sealed interface AdminUsersEvent {
    data class SetRole(val role: Role?) : AdminUsersEvent
    data class SetQuery(val query: String) : AdminUsersEvent
    data object Retry : AdminUsersEvent
    data object LoadMore : AdminUsersEvent
    data class Open(val id: Long) : AdminUsersEvent
    data object CloseDetail : AdminUsersEvent
    data class ShowDialog(val dialog: UsersDialog) : AdminUsersEvent
    data object CloseDialog : AdminUsersEvent
    data class ChangeStatus(val reason: String) : AdminUsersEvent
    data class SaveRoles(val roles: Set<AdminRole>) : AdminUsersEvent
    data class CreateAdmin(val admin: NewAdmin) : AdminUsersEvent
}

/** `/admin/users` (§22): search, account detail, status changes, admin creation and admin roles. */
class AdminUsersViewModel(private val repo: AdminRepository, private val myId: () -> Long?) :
    AdminViewModel<AdminUsersState, AdminUsersEvent>() {
    override val initialState get() = AdminUsersState()
    override val state: StateFlow<AdminUsersState> = _state.asStateFlow()

    private var listJob: Job? = null

    init { load(reset = true) }

    override fun onEvent(event: AdminUsersEvent) {
        when (event) {
            is AdminUsersEvent.SetRole -> { set { it.copy(role = event.role) }; load(reset = true) }
            is AdminUsersEvent.SetQuery -> { set { it.copy(query = event.query) }; load(reset = true, debounce = true) }
            AdminUsersEvent.Retry -> load(reset = current.users.items.isEmpty())
            AdminUsersEvent.LoadMore -> if (!current.users.loading && !current.users.endReached) load(reset = false)
            is AdminUsersEvent.Open -> open(event.id)
            AdminUsersEvent.CloseDetail -> set { it.copy(detail = null, dialog = null) }
            is AdminUsersEvent.ShowDialog -> set { it.copy(dialog = event.dialog, errors = emptyMap(), failure = null) }
            AdminUsersEvent.CloseDialog -> if (!current.busy) set { it.copy(dialog = null, errors = emptyMap(), failure = null) }
            is AdminUsersEvent.ChangeStatus -> changeStatus(event.reason)
            is AdminUsersEvent.SaveRoles -> saveRoles(event.roles)
            is AdminUsersEvent.CreateAdmin -> createAdmin(event.admin)
        }
    }

    private fun load(reset: Boolean, debounce: Boolean = false) {
        listJob?.cancel()
        listJob = screenModelScope.launch {
            if (debounce) delay(350)
            val s = current
            set { it.copy(users = (if (reset) Paged() else it.users).startLoading()) }
            val page = if (reset) 0 else s.users.nextPage
            when (val r = repo.users(s.role, s.query, page)) {
                is RequestState.Success -> set { it.copy(users = it.users.loaded(r.data, reset)) }
                is RequestState.Error -> set { it.copy(users = it.users.failed(r)) }
                else -> {}
            }
        }
    }

    private fun open(id: Long) = screenModelScope.launch {
        set { it.copy(detail = RequestState.Loading, dialog = null) }
        val r = repo.user(id)
        set { it.copy(detail = r) }
    }

    /** Apply a fresh server copy to the open detail and the list row. */
    private fun applied(user: AdminUser, message: String) {
        set {
            it.copy(
                busy = false, dialog = null, errors = emptyMap(), failure = null,
                detail = if ((it.detail as? RequestState.Success)?.data?.id == user.id) RequestState.Success(user) else it.detail,
                users = it.users.replace(user) { a, b -> a.id == b.id }
            )
        }
        AppState.toast(message)
    }

    private fun failed(r: RequestState.Error, refetchId: Long?) {
        set { it.copy(busy = false, failure = r.message, errors = r.details) }
        // The account changed under us (or we were refused): show the latest server copy behind the dialog.
        if (refetchId != null && (r.apiCode == ErrorCodes.CONFLICT || r.apiCode in ErrorCodes.staleState)) {
            screenModelScope.launch {
                val fresh = repo.user(refetchId)
                if (fresh is RequestState.Success) set { it.copy(detail = fresh, users = it.users.replace(fresh.data) { a, b -> a.id == b.id }) }
            }
        }
    }

    private fun changeStatus(reason: String) = screenModelScope.launch {
        val d = current.dialog as? UsersDialog.Status ?: return@launch
        if (current.busy) return@launch
        set { it.copy(busy = true, failure = null, errors = emptyMap()) }
        when (val r = repo.setStatus(d.user.id, d.status, reason)) {
            is RequestState.Success -> applied(r.data, when (r.data.status) {
                AccountStatus.ACTIVE -> tr("{0} is now active.", r.data.fullName)
                AccountStatus.SUSPENDED -> tr("{0} is now suspended.", r.data.fullName)
                AccountStatus.BANNED -> tr("{0} is now banned.", r.data.fullName)
                AccountStatus.UNKNOWN -> tr("{0} was updated.", r.data.fullName)
            })
            is RequestState.Error -> failed(r, d.user.id)
            else -> {}
        }
    }

    private fun saveRoles(roles: Set<AdminRole>) = screenModelScope.launch {
        val d = current.dialog as? UsersDialog.Roles ?: return@launch
        if (current.busy) return@launch
        if (roles.isEmpty()) { set { it.copy(errors = mapOf("adminRoles" to tr("Pick at least one permission."))) }; return@launch }
        if (d.user.id == myId() && AdminRole.SUPER_ADMIN in d.user.adminRoles && AdminRole.SUPER_ADMIN !in roles) {
            set { it.copy(errors = mapOf("adminRoles" to tr("You can't remove your own super admin permission."))) }
            return@launch
        }
        set { it.copy(busy = true, failure = null, errors = emptyMap()) }
        when (val r = repo.setAdminRoles(d.user.id, roles)) {
            is RequestState.Success -> applied(r.data, tr("Permissions updated. {0} has to sign in again.", r.data.fullName))
            is RequestState.Error -> failed(r, d.user.id)
            else -> {}
        }
    }

    private fun createAdmin(admin: NewAdmin) = screenModelScope.launch {
        if (current.busy) return@launch
        val errors = buildMap {
            if (admin.firstName.isBlank()) put("firstName", tr("Enter a first name."))
            if (!admin.email.trim().matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))) put("email", tr("Enter a valid email address."))
            if (admin.password.length < 12) put("password", tr("Use at least {0} characters.", 12))
            else if (admin.password.length > 72) put("password", tr("Use at most {0} characters.", 72))
            if (admin.adminRoles.isEmpty()) put("adminRoles", tr("Pick at least one permission."))
        }
        if (errors.isNotEmpty()) { set { it.copy(errors = errors) }; return@launch }
        set { it.copy(busy = true, failure = null, errors = emptyMap()) }
        when (val r = repo.createAdmin(admin)) {
            is RequestState.Success -> {
                set { it.copy(busy = false, dialog = null) }
                AppState.toast(tr("Admin account created for {0}.", r.data.email))
                load(reset = true)
            }
            is RequestState.Error -> {
                val fieldErrors = if (r.apiCode == ErrorCodes.EMAIL_ALREADY_USED) r.details + ("email" to r.message) else r.details
                set { it.copy(busy = false, errors = fieldErrors, failure = r.message.takeIf { fieldErrors.isEmpty() }) }
            }
            else -> {}
        }
    }
}
