package com.wadii.features.account.auth

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.i18n.tr
import com.wadii.core.session.Session
import com.wadii.domain.account.AccountRepository
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ── Sign in ────────────────────────────────────────────────────────────────────────────────────────

data class SignInState(
    val email: String = "",
    val password: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val submit: RequestState<Unit> = RequestState.Idle
)

sealed interface SignInEvent {
    data class Email(val value: String) : SignInEvent
    data class Password(val value: String) : SignInEvent
    data object Submit : SignInEvent
}

class SignInViewModel(private val repo: AccountRepository) : BaseViewModel<SignInState, SignInEvent>() {
    override val initialState: SignInState get() = SignInState()
    override val state: StateFlow<SignInState> = _state.asStateFlow()

    override fun onEvent(event: SignInEvent) {
        when (event) {
            is SignInEvent.Email -> updateState { it.copy(email = event.value, fieldErrors = it.fieldErrors - "email") }
            is SignInEvent.Password -> updateState { it.copy(password = event.value, fieldErrors = it.fieldErrors - "password") }
            SignInEvent.Submit -> submit()
        }
    }

    private fun submit() {
        val s = _state.value
        val errors = buildMap {
            if (!s.email.contains('@')) put("email", tr("Enter the email you registered with."))
            if (s.password.isBlank()) put("password", tr("Enter your password."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(fieldErrors = errors) }; return }
        screenModelScope.launch {
            updateState { it.copy(submit = RequestState.Loading) }
            when (val r = repo.login(s.email.trim(), s.password)) {
                is RequestState.Success -> {
                    Session.start(r.data.token, r.data.user)
                    updateState { it.copy(submit = RequestState.Success(Unit)) }
                }
                is RequestState.Error -> updateState { it.copy(submit = r, fieldErrors = r.details) }
                else -> {}
            }
        }
    }
}

// ── Register ───────────────────────────────────────────────────────────────────────────────────────

data class RegisterState(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val submit: RequestState<Unit> = RequestState.Idle
)

sealed interface RegisterEvent {
    data class FullName(val value: String) : RegisterEvent
    data class Email(val value: String) : RegisterEvent
    data class Phone(val value: String) : RegisterEvent
    data class Password(val value: String) : RegisterEvent
    data object Submit : RegisterEvent
}

class RegisterViewModel(private val repo: AccountRepository) : BaseViewModel<RegisterState, RegisterEvent>() {
    override val initialState: RegisterState get() = RegisterState()
    override val state: StateFlow<RegisterState> = _state.asStateFlow()

    override fun onEvent(event: RegisterEvent) {
        when (event) {
            is RegisterEvent.FullName -> updateState { it.copy(fullName = event.value, fieldErrors = it.fieldErrors - "fullName") }
            is RegisterEvent.Email -> updateState { it.copy(email = event.value, fieldErrors = it.fieldErrors - "email") }
            is RegisterEvent.Phone -> updateState { it.copy(phone = event.value, fieldErrors = it.fieldErrors - "phone") }
            is RegisterEvent.Password -> updateState { it.copy(password = event.value, fieldErrors = it.fieldErrors - "password") }
            RegisterEvent.Submit -> submit()
        }
    }

    private fun submit() {
        val s = _state.value
        val errors = validateAccount(s.fullName, s.email, s.phone, s.password)
        if (errors.isNotEmpty()) { updateState { it.copy(fieldErrors = errors) }; return }
        screenModelScope.launch {
            updateState { it.copy(submit = RequestState.Loading) }
            when (val r = repo.register(s.fullName.trim(), s.email.trim(), s.phone.trim(), s.password)) {
                is RequestState.Success -> {
                    Session.start(r.data.token, r.data.user)
                    updateState { it.copy(submit = RequestState.Success(Unit)) }
                }
                is RequestState.Error -> {
                    val fieldErrors = r.details + when (r.apiCode) {
                        "EMAIL_ALREADY_USED" -> mapOf("email" to r.message)
                        "PHONE_ALREADY_USED" -> mapOf("phone" to r.message)
                        else -> emptyMap()
                    }
                    updateState { it.copy(submit = r, fieldErrors = fieldErrors) }
                }
                else -> {}
            }
        }
    }
}

/** Client-side checks mirroring the server's (the server re-validates). Egyptian mobile numbers: 01xxxxxxxxx. */
fun validateAccount(fullName: String, email: String, phone: String, password: String?): Map<String, String> = buildMap {
    if (fullName.trim().length < 2) put("fullName", tr("Enter your full name."))
    if (!Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())) put("email", tr("Enter a valid email address."))
    if (!Regex("^01[0125][0-9]{8}$").matches(phone.trim())) put("phone", tr("Enter an Egyptian mobile number, e.g. 01001234567."))
    if (password != null && password.length < 8) put("password", tr("Use at least 8 characters."))
}
