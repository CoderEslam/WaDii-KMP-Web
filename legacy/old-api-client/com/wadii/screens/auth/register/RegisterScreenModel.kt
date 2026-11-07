package com.wadii.screens.auth.register

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.data.firebase.FcmService
import com.wadii.domain.model.auth.register.RegisterRequest
import com.wadii.domain.usecase.AuthUseCase
import com.wadii.domain.usecase.CountryUseCase
import com.wadii.domain.usecase.ProviderUseCase
import com.wadii.state.AppState
import com.wadii.utils.RequestValidators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RegisterViewModel(
    private val authUseCase: AuthUseCase,
    private val countryUseCase: CountryUseCase,
    private val providerUseCase: ProviderUseCase
) : BaseViewModel<RegisterState, RegisterEvent>() {

    override val initialState: RegisterState
        get() = RegisterState()

    override val state: StateFlow<RegisterState> = _state
        .onStart { loadCountries() }
        .stateIn(screenModelScope, SharingStarted.WhileSubscribed(5000), initialState)

    override fun onEvent(event: RegisterEvent) {
        when (event) {
            is RegisterEvent.SetFirstName -> updateState { it.copy(firstName = event.value, errors = it.errors - "firstName") }
            is RegisterEvent.SetLastName -> updateState { it.copy(lastName = event.value, errors = it.errors - "lastName") }
            is RegisterEvent.SetEmail -> updateState { it.copy(email = event.value, errors = it.errors - "email") }
            is RegisterEvent.SetPassword -> updateState { it.copy(password = event.value, errors = it.errors - "password") }
            is RegisterEvent.SetPhone -> updateState { it.copy(phone = event.value, errors = it.errors - "phone") }
            is RegisterEvent.SetUserType -> updateState { it.copy(userType = event.type, errors = it.errors - "providerName") }
            is RegisterEvent.SetProviderName -> updateState { it.copy(providerName = event.value, errors = it.errors - "providerName") }
            is RegisterEvent.SelectCountry -> loadProvinces(event.id)
            is RegisterEvent.SelectProvince -> loadCities(event.id)
            is RegisterEvent.SelectCity -> updateState { it.copy(selectedCity = event.id, errors = it.errors - "city") }
            RegisterEvent.Submit -> submit()
        }
    }

    private suspend fun loadCountries() {
        countryUseCase.getCountryList { response ->
            response.handelState(
                onSuccess = { data -> updateState { it.copy(countries = data.data ?: emptyList()) } }
            )
        }
    }

    private fun loadProvinces(countryId: Long) {
        updateState {
            it.copy(selectedCountry = countryId, provinces = emptyList(), cities = emptyList(), selectedProvince = 0, selectedCity = 0)
        }
        screenModelScope.launch {
            countryUseCase.getProvinceByCountryId(countryId) { response ->
                response.handelState(onSuccess = { data -> updateState { it.copy(provinces = data.data ?: emptyList()) } })
            }
        }
    }

    private fun loadCities(provinceId: Long) {
        updateState { it.copy(selectedProvince = provinceId, cities = emptyList(), selectedCity = 0) }
        screenModelScope.launch {
            countryUseCase.getCitiesByProvinceId(provinceId) { response ->
                response.handelState(onSuccess = { data -> updateState { it.copy(cities = data.data ?: emptyList()) } })
            }
        }
    }

    /**
     * POST /auth/register with userType 0 (buyer) or 1 (seller + providerName). The register response never carries the
     * provider profile, so for sellers we fetch GET /providers/me before entering the app: the seller screens need
     * `user.provider.id` to tell the seller's own proposals apart.
     */
    private fun submit() = screenModelScope.launch {
        val s = _state.value
        if (s.loading) return@launch
        val isSeller = s.userType == 1
        val errors = RequestValidators.register(
            firstName = s.firstName, lastName = s.lastName, email = s.email, password = s.password, phone = s.phone,
            cityId = s.selectedCity, providerName = s.providerName, isProvider = isSeller
        )
        updateState { it.copy(errors = errors) }
        if (errors.isNotEmpty()) {
            AppState.toast("Please fix the highlighted fields", true)
            return@launch
        }
        updateState { it.copy(loading = true) }
        val fcmToken = FcmService.fetchToken() ?: ""
        authUseCase.register(
            RegisterRequest(
                email = s.email.trim(),
                password = s.password,
                fcmToken = fcmToken,
                firstName = s.firstName.trim(),
                lastName = s.lastName.trim(),
                phone = s.phone.trim(),
                cityId = s.selectedCity,
                userType = s.userType,
                providerName = if (isSeller) s.providerName.trim() else null
            )
        ) { response ->
            response.handelState(
                onLoading = {},
                onSuccess = { data ->
                    val user = data.data
                    val token = user.token
                    if (token.isBlank()) {
                        AppState.toast("Registration failed.", true)
                        updateState { it.copy(loading = false) }
                        return@handelState
                    }
                    if (isSeller) {
                        // Save the token first so /providers/me is authenticated, then attach the shop.
                        AppState.token = token
                        screenModelScope.launch {
                            providerUseCase.providerMe { r ->
                                r.handelState(
                                    onSuccess = { p -> AppState.saveUser(user.copy(provider = p.data.toLoginUser().provider), token) },
                                    onError = { _, _ -> AppState.saveUser(user, token) }
                                )
                                if (r !is com.wadii.utils.RequestState.Loading) {
                                    AppState.toast("Welcome, ${user.firstName}! Your shop is ready for its first order.")
                                    updateState { it.copy(loading = false) }
                                }
                            }
                        }
                    } else {
                        AppState.saveUser(user, token)
                        AppState.toast("Account created. Welcome, ${user.firstName}!")
                        updateState { it.copy(loading = false) }
                    }
                },
                onError = { error, _ ->
                    AppState.toast(error.ifBlank { "Registration failed. Please try again." }, true)
                    updateState { it.copy(loading = false) }
                }
            )
        }
    }
}
