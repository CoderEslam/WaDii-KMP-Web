package com.wadii.features.account.auth

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.session.Session
import com.wadii.data.firebase.FcmService
import com.wadii.domain.account.AccountRepository
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.PrimaryButton
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

data class SignInState(
    val email: String = "",
    val password: String = "",
    val errors: Map<String, String> = emptyMap(),
    val loading: Boolean = false,
    val failure: String? = null
)

sealed interface SignInEvent {
    data class SetEmail(val v: String) : SignInEvent
    data class SetPassword(val v: String) : SignInEvent
    data object Submit : SignInEvent
}

/** `POST /auth/login` (§2). Unknown email and wrong password give the same 401 INVALID_CREDENTIALS. */
class SignInViewModel(private val account: AccountRepository) : BaseViewModel<SignInState, SignInEvent>() {
    override val initialState get() = SignInState()
    override val state: StateFlow<SignInState> = _state.asStateFlow()

    override fun onEvent(event: SignInEvent) {
        when (event) {
            is SignInEvent.SetEmail -> updateState { it.copy(email = event.v, errors = it.errors - "email", failure = null) }
            is SignInEvent.SetPassword -> updateState { it.copy(password = event.v, errors = it.errors - "password", failure = null) }
            SignInEvent.Submit -> submit()
        }
    }

    private fun submit() = screenModelScope.launch {
        val s = _state.value
        if (s.loading) return@launch
        val errors = buildMap {
            if (!s.email.contains("@")) put("email", tr("Enter the email you signed up with."))
            if (s.password.isBlank()) put("password", tr("Enter your password."))
        }
        if (errors.isNotEmpty()) { updateState { it.copy(errors = errors) }; return@launch }
        updateState { it.copy(loading = true, failure = null) }
        // Push is optional: a missing or refused FCM token never blocks sign-in.
        val fcm = FcmService.fetchToken()
        when (val r = account.signIn(s.email, s.password, fcm)) {
            is RequestState.Success -> {
                Session.start(r.data.token, r.data.user, r.data.providerId)
                updateState { it.copy(loading = false, password = "") }
            }
            is RequestState.Error -> updateState { it.copy(loading = false, failure = r.message, errors = r.details) }
            else -> {}
        }
    }
}

class SignInScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<SignInViewModel>()
        val s by vm.state.collectAsState()

        AuthShell(title = tr("Sign in"), lead = tr("Welcome back. Your orders, offers and messages are waiting.")) {
            Session.endedReason?.let { reason ->
                Div(attrs = { classes("mb-5") }) { Alert(AlertVariant.Warning, reason, onDismiss = { Session.endedReason = null }) }
            }
            s.failure?.let { Div(attrs = { classes("mb-5") }) { Alert(AlertVariant.Danger, it) } }
            Form(attrs = {
                classes("space-y-5")
                addEventListener("submit") { it.preventDefault(); vm.onEvent(SignInEvent.Submit) }
            }) {
                InputField(tr("Email"), s.email, "you@example.com", "email", true, leadingIcon = Icons.MAIL, error = s.errors["email"]) { vm.onEvent(SignInEvent.SetEmail(it)) }
                InputField(tr("Password"), s.password, tr("Your password"), "password", true, leadingIcon = Icons.LOCK, error = s.errors["password"]) { vm.onEvent(SignInEvent.SetPassword(it)) }
                PrimaryButton(tr("Sign in"), loading = s.loading, fullWidth = true, icon = Icons.LOGIN) { vm.onEvent(SignInEvent.Submit) }
            }
            P(attrs = { classes("mt-6", "text-center", "text-sm", "text-body-subtle") }) {
                Text(tr("New to WaDii?") + " ")
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "bg-transparent", "border-0", "p-0", "cursor-pointer")
                    attr("type", "button")
                    onClick { navigator.push(RegisterScreen()) }
                }) { Text(tr("Create an account")) }
            }
        }
    }
}
