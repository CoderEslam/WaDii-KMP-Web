package com.wadii.features.admin.users

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AdminUser
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.settle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** New admin account form. */
data class NewAdminForm(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val roles: Set<AdminRole> = emptySet(),
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false
)

/** Role editor for one admin. */
data class RolesForm(
    val user: AdminUser,
    val roles: Set<AdminRole>,
    val error: String? = null,
    val saving: Boolean = false
)

data class AdminAccountsState(
    val query: String = "",
    /** All accounts loaded so far; the screen shows only admins (there is no admin list endpoint). */
    val users: Paged<AdminUser> = Paged(),
    val create: NewAdminForm? = null,
    val roles: RolesForm? = null
) {
    val admins: List<AdminUser> get() = users.items.filter { it.admin }
}

sealed interface AdminAccountsEvent {
    data class QueryChanged(val value: String) : AdminAccountsEvent
    data object Search : AdminAccountsEvent
    data object Refresh : AdminAccountsEvent
    data object More : AdminAccountsEvent
    data object OpenCreate : AdminAccountsEvent
    data class CreateChanged(val form: NewAdminForm) : AdminAccountsEvent
    data object SaveCreate : AdminAccountsEvent
    data class EditRoles(val user: AdminUser) : AdminAccountsEvent
    data class RolesChanged(val roles: Set<AdminRole>) : AdminAccountsEvent
    data object SaveRoles : AdminAccountsEvent
    data object Close : AdminAccountsEvent
}

class AdminAccountsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminAccountsState, AdminAccountsEvent>() {
    override val initialState: AdminAccountsState get() = AdminAccountsState()
    override val state: StateFlow<AdminAccountsState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminAccountsEvent) {
        when (event) {
            is AdminAccountsEvent.QueryChanged -> updateState { it.copy(query = event.value) }
            AdminAccountsEvent.Search, AdminAccountsEvent.Refresh -> load(reset = true)
            AdminAccountsEvent.More -> load(reset = false)
            AdminAccountsEvent.OpenCreate -> updateState { it.copy(create = NewAdminForm()) }
            is AdminAccountsEvent.CreateChanged -> updateState { it.copy(create = event.form) }
            AdminAccountsEvent.SaveCreate -> create()
            is AdminAccountsEvent.EditRoles -> updateState { it.copy(roles = RolesForm(event.user, event.user.adminRoles.toSet())) }
            is AdminAccountsEvent.RolesChanged -> updateState { s -> s.copy(roles = s.roles?.copy(roles = event.roles, error = null)) }
            AdminAccountsEvent.SaveRoles -> saveRoles()
            AdminAccountsEvent.Close -> updateState { it.copy(create = null, roles = null) }
        }
    }


    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.users.loading || s.users.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.users
        _state.value = s.copy(users = current.startLoading())
        val r = repo.users(s.query, null, current.nextPage, admin = true)
        if (g == generation) _state.value = _state.value.copy(users = current.after(r))
    }

    private fun create() {
        val f = _state.value.create ?: return
        val errors = buildMap {
            if (f.fullName.isBlank()) put("fullName", tr("Enter the full name."))
            if (!f.email.contains('@') || f.email.isBlank()) put("email", tr("Enter a valid email address."))
            if (f.phone.isBlank()) put("phone", tr("Enter a phone number."))
            if (f.password.length < 8) put("password", tr("Use at least 8 characters."))
            if (f.roles.isEmpty()) put("roles", tr("Pick at least one role."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(create = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(create = f.copy(saving = true, errors = emptyMap()))
            val r = repo.createAdmin(f.fullName.trim(), f.email.trim(), f.phone.trim(), f.password, f.roles.toList())
            val err = r.settle(tr("Admin account created"))
            if (err == null) { _state.value = _state.value.copy(create = null); load(reset = true) }
            else _state.value = _state.value.copy(create = f.copy(saving = false, errors = err.details.ifEmpty { mapOf("form" to err.message) }))
        }
    }

    private fun saveRoles() {
        val f = _state.value.roles ?: return
        if (f.roles.isEmpty()) { updateState { it.copy(roles = f.copy(error = tr("Pick at least one role."))) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(roles = f.copy(saving = true))
            val err = repo.setAdminRoles(f.user.id, f.roles.toList()).settle(tr("Roles updated"))
            if (err == null) { _state.value = _state.value.copy(roles = null); load(reset = true) }
            else _state.value = _state.value.copy(roles = f.copy(saving = false, error = dialogMessage(err)))
        }
    }
}
