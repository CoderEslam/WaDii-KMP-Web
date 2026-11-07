package com.wadii.features.account.profile

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.session.Session
import com.wadii.core.session.SessionUser
import com.wadii.domain.account.AccountRepository
import com.wadii.features.account.auth.validateAccount
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileState(
    val me: RequestState<SessionUser> = RequestState.Idle,
    val fullName: String = "",
    val phone: String = "",
    val profileErrors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val passwordErrors: Map<String, String> = emptyMap(),
    val changingPassword: Boolean = false,
    val confirmLogoutAll: Boolean = false,
    val loggingOut: Boolean = false
)

sealed interface ProfileEvent {
    data object Refresh : ProfileEvent
    data class FullName(val value: String) : ProfileEvent
    data class Phone(val value: String) : ProfileEvent
    data object SaveProfile : ProfileEvent
    data class CurrentPassword(val value: String) : ProfileEvent
    data class NewPassword(val value: String) : ProfileEvent
    data class ConfirmPassword(val value: String) : ProfileEvent
    data object ChangePassword : ProfileEvent
    data class AskLogoutAll(val show: Boolean) : ProfileEvent
    data object LogoutAll : ProfileEvent
    data object SignOut : ProfileEvent
}

class ProfileViewModel(private val repo: AccountRepository) : BaseViewModel<ProfileState, ProfileEvent>() {
    override val initialState: ProfileState get() = ProfileState()
    override val state: StateFlow<ProfileState> = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: ProfileEvent) {
        when (event) {
            ProfileEvent.Refresh -> load()
            is ProfileEvent.FullName -> updateState { it.copy(fullName = event.value, profileErrors = it.profileErrors - "fullName") }
            is ProfileEvent.Phone -> updateState { it.copy(phone = event.value, profileErrors = it.profileErrors - "phone") }
            ProfileEvent.SaveProfile -> saveProfile()
            is ProfileEvent.CurrentPassword -> updateState { it.copy(currentPassword = event.value, passwordErrors = it.passwordErrors - "currentPassword") }
            is ProfileEvent.NewPassword -> updateState { it.copy(newPassword = event.value, passwordErrors = it.passwordErrors - "newPassword") }
            is ProfileEvent.ConfirmPassword -> updateState { it.copy(confirmPassword = event.value, passwordErrors = it.passwordErrors - "confirmPassword") }
            ProfileEvent.ChangePassword -> changePassword()
            is ProfileEvent.AskLogoutAll -> updateState { it.copy(confirmLogoutAll = event.show) }
            ProfileEvent.LogoutAll -> logoutAll()
            ProfileEvent.SignOut -> Session.end()
        }
    }

    private fun load() = screenModelScope.launch {
        updateState { it.copy(me = RequestState.Loading) }
        val r = repo.me()
        if (r is RequestState.Success) Session.updateUser(r.data)
        updateState { s ->
            val u = r.getSuccessDataOrNull()
            s.copy(me = r, fullName = u?.fullName ?: s.fullName, phone = u?.phone ?: s.phone)
        }
    }

    private fun saveProfile() {
        val s = _state.value
        val me = s.me.getSuccessDataOrNull() ?: return
        val errors = validateAccount(s.fullName, me.email, s.phone, null)
        if (errors.isNotEmpty()) { updateState { it.copy(profileErrors = errors) }; return }
        screenModelScope.launch {
            updateState { it.copy(saving = true) }
            when (val r = repo.updateProfile(s.fullName.trim().takeIf { it != me.fullName }, s.phone.trim().takeIf { it != me.phone })) {
                is RequestState.Success -> {
                    Session.updateUser(r.data)
                    AppState.toast(tr("Profile saved"))
                    updateState { it.copy(saving = false, me = r) }
                }
                is RequestState.Error -> {
                    AppState.toast(r.message, isError = true)
                    updateState { it.copy(saving = false, profileErrors = r.details + if (r.apiCode == "PHONE_ALREADY_USED") mapOf("phone" to r.message) else emptyMap()) }
                }
                else -> {}
            }
        }
    }

    private fun changePassword() {
        val s = _state.value
        val errors = buildMap {
            if (s.currentPassword.isBlank()) put("currentPassword", tr("Enter your current password."))
            if (s.newPassword.length < 8) put("newPassword", tr("Use at least 8 characters."))
            if (s.confirmPassword != s.newPassword) put("confirmPassword", tr("The two passwords don't match."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(passwordErrors = errors) }; return }
        screenModelScope.launch {
            updateState { it.copy(changingPassword = true) }
            when (val r = repo.changePassword(s.currentPassword, s.newPassword)) {
                is RequestState.Success -> {
                    // Every old token is revoked; continue with the new one.
                    Session.start(r.data.token, r.data.user)
                    AppState.toast(tr("Password changed. Other devices were signed out."))
                    updateState { it.copy(changingPassword = false, currentPassword = "", newPassword = "", confirmPassword = "") }
                }
                is RequestState.Error -> {
                    val fieldErrors = if (r.apiCode == "INVALID_CREDENTIALS") mapOf("currentPassword" to tr("That isn't your current password.")) else r.details
                    if (fieldErrors.isEmpty()) AppState.toast(r.message, isError = true)
                    updateState { it.copy(changingPassword = false, passwordErrors = fieldErrors) }
                }
                else -> {}
            }
        }
    }

    private fun logoutAll() = screenModelScope.launch {
        updateState { it.copy(loggingOut = true) }
        when (val r = repo.logoutAll()) {
            is RequestState.Success -> Session.end(tr("You signed out on every device."))
            is RequestState.Error -> {
                AppState.toast(r.message, isError = true)
                updateState { it.copy(loggingOut = false, confirmLogoutAll = false) }
            }
            else -> {}
        }
    }
}
