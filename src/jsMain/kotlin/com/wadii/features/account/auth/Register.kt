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
import com.wadii.domain.account.Registration
import com.wadii.features.account.CityPicker
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

data class RegisterState(
    val asProvider: Boolean = false,
    val providerName: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val cityId: Long? = null,
    val errors: Map<String, String> = emptyMap(),
    val loading: Boolean = false,
    val failure: String? = null
)

sealed interface RegisterEvent {
    data class AsProvider(val v: Boolean) : RegisterEvent
    data class Field(val name: String, val value: String) : RegisterEvent
    data class City(val id: Long?) : RegisterEvent
    data object Submit : RegisterEvent
}

/**
 * `POST /auth/register` (§2): userType 0 (customer) or 1 (provider + `providerName`, verification PENDING).
 * The user is signed in immediately with the returned JWT.
 */
class RegisterViewModel(private val account: AccountRepository) : BaseViewModel<RegisterState, RegisterEvent>() {
    override val initialState get() = RegisterState()
    override val state: StateFlow<RegisterState> = _state.asStateFlow()

    override fun onEvent(event: RegisterEvent) {
        when (event) {
            is RegisterEvent.AsProvider -> updateState { it.copy(asProvider = event.v) }
            is RegisterEvent.City -> updateState { it.copy(cityId = event.id, errors = it.errors - "cityId") }
            is RegisterEvent.Field -> updateState {
                val e = it.errors - event.name
                when (event.name) {
                    "providerName" -> it.copy(providerName = event.value, errors = e)
                    "firstName" -> it.copy(firstName = event.value, errors = e)
                    "lastName" -> it.copy(lastName = event.value, errors = e)
                    "email" -> it.copy(email = event.value, errors = e)
                    "phone" -> it.copy(phone = event.value, errors = e)
                    "password" -> it.copy(password = event.value, errors = e)
                    else -> it
                }
            }
            RegisterEvent.Submit -> submit()
        }
    }

    private fun validate(s: RegisterState): Map<String, String> = buildMap {
        if (s.asProvider && s.providerName.isBlank()) put("providerName", tr("Enter your workshop or shop name."))
        if (s.firstName.isBlank()) put("firstName", tr("Enter your first name."))
        if (!Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(s.email.trim())) put("email", tr("Enter a valid email address."))
        if (s.password.length < 8) put("password", tr("Use at least 8 characters."))
        if (s.password.length > 72) put("password", tr("Use at most 72 characters."))
        if (s.phone.isNotBlank() && !Regex("^\\+?[0-9 ]{7,20}$").matches(s.phone.trim())) put("phone", tr("Enter a valid phone number."))
        if (s.cityId == null) put("cityId", tr("Choose your city."))
    }

    private fun submit() = screenModelScope.launch {
        val s = _state.value
        if (s.loading) return@launch
        val errors = validate(s)
        if (errors.isNotEmpty()) { updateState { it.copy(errors = errors, failure = tr("Some fields need fixing.")) }; return@launch }
        updateState { it.copy(loading = true, failure = null) }
        val fcm = FcmService.fetchToken()
        val r = account.register(
            Registration(s.firstName, s.lastName, s.email, s.password, s.phone, s.cityId!!, s.asProvider, s.providerName), fcm
        )
        when (r) {
            is RequestState.Success -> Session.start(r.data.token, r.data.user, r.data.providerId)
            is RequestState.Error -> updateState { it.copy(loading = false, failure = r.message, errors = r.details) }
            else -> {}
        }
    }
}

class RegisterScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<RegisterViewModel>()
        val s by vm.state.collectAsState()
        fun set(name: String) = { v: String -> vm.onEvent(RegisterEvent.Field(name, v)) }

        AuthShell(
            title = tr("Create your account"),
            lead = tr("Get priced offers for your car, or join as a workshop and receive orders near you.")
        ) {
            s.failure?.let { Div(attrs = { classes("mb-5") }) { Alert(AlertVariant.Danger, it) } }
            Form(attrs = {
                classes("space-y-5")
                addEventListener("submit") { it.preventDefault(); vm.onEvent(RegisterEvent.Submit) }
            }) {
                Div(attrs = { classes("grid", "grid-cols-2", "gap-2"); attr("role", "radiogroup"); attr("aria-label", tr("Account type")) }) {
                    AccountTypeOption(Icons.CAR, tr("I need car work"), tr("Customer account"), !s.asProvider) { vm.onEvent(RegisterEvent.AsProvider(false)) }
                    AccountTypeOption(Icons.WRENCH, tr("I run a workshop"), tr("Provider account"), s.asProvider) { vm.onEvent(RegisterEvent.AsProvider(true)) }
                }
                if (s.asProvider) {
                    InputField(tr("Workshop name"), s.providerName, tr("Fast Motors"), required = true, leadingIcon = Icons.STORE,
                        error = s.errors["providerName"], hint = tr("New workshops are verified by our team before they receive orders."),
                        onInput = set("providerName"))
                }
                Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
                    InputField(tr("First name"), s.firstName, tr("Mona"), required = true, error = s.errors["firstName"], onInput = set("firstName"))
                    InputField(tr("Last name"), s.lastName, tr("Ali"), error = s.errors["lastName"], onInput = set("lastName"))
                }
                InputField(tr("Email"), s.email, "you@example.com", "email", true, leadingIcon = Icons.MAIL, error = s.errors["email"], onInput = set("email"))
                InputField(tr("Phone"), s.phone, "+20 100 123 4567", "tel", leadingIcon = Icons.PHONE, error = s.errors["phone"], onInput = set("phone"))
                InputField(tr("Password"), s.password, tr("At least 8 characters"), "password", true, leadingIcon = Icons.LOCK,
                    error = s.errors["password"], onInput = set("password"))
                Div {
                    P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text(tr("Where are you?")) }
                    CityPicker(error = s.errors["cityId"]) { vm.onEvent(RegisterEvent.City(it)) }
                }
                PrimaryButton(if (s.asProvider) tr("Create provider account") else tr("Create account"), loading = s.loading, fullWidth = true) {
                    vm.onEvent(RegisterEvent.Submit)
                }
            }
            P(attrs = { classes("mt-6", "text-center", "text-sm", "text-body-subtle") }) {
                Text(tr("Already have an account?") + " ")
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "bg-transparent", "border-0", "p-0", "cursor-pointer")
                    attr("type", "button")
                    onClick { navigator.pop() }
                }) { Text(tr("Sign in")) }
            }
        }
    }
}

@Composable
private fun AccountTypeOption(icon: String, title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames(
            "flex", "flex-col", "items-start", "gap-2", "p-3", "rounded-neu-default", "border", "text-start", "transition-all", "min-h-11",
            if (selected) "border-brand bg-brand-softer" else "border-default-medium bg-surface hover:border-default-strong"
        ))
        attr("type", "button"); attr("role", "radio"); attr("aria-checked", selected.toString())
        onClick { onClick() }
    }) {
        Icon(icon, 20, if (selected) "text-fg-brand" else "text-body-subtle")
        Div {
            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(title) }
            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(subtitle) }
        }
    }
}
