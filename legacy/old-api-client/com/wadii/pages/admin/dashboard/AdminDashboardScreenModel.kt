package com.wadii.pages.admin.dashboard

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.domain.model.BaseResponse
import com.wadii.domain.usecase.AdminDashboardUseCase
import com.wadii.domain.usecase.AdsUseCase
import com.wadii.domain.usecase.MarketplaceUseCase
import com.wadii.domain.usecase.OrderUseCase
import com.wadii.domain.usecase.ProviderUseCase
import com.wadii.utils.RequestState
import com.wadii.viewmodel.ServicesUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Admin overview. Every number comes from an admin-readable list endpoint (APP_GUIDE §4.6 "Oversight"):
 * provider-requests, orders, users, providers, ads by status, services, responses, rates and the
 * notification log. Each list loads on its own, so one failure only blanks the charts that need it.
 */
class AdminDashboardScreenModel(
    private val adminDashboardUseCase: AdminDashboardUseCase,
    private val adsUseCase: AdsUseCase,
    private val servicesUseCase: ServicesUseCase,
    private val orderUseCase: OrderUseCase,
    private val marketplaceUseCase: MarketplaceUseCase,
    private val providerUseCase: ProviderUseCase
) : BaseViewModel<AdminState, AdminDashboardEvent>() {

    override val initialState: AdminState
        get() = AdminState()

    override val state: StateFlow<AdminState> = _state
        .onStart { loadAll() }
        .stateIn(
            screenModelScope,
            SharingStarted.WhileSubscribed(5000),
            AdminState()
        )

    override fun onEvent(event: AdminDashboardEvent) {
        when (event) {
            AdminDashboardEvent.Refresh -> loadAll()
        }
    }

    private val adStatuses = listOf("ACTIVE", "INACTIVE", "EXPIRED")

    private fun loadAll() {
        updateState { it.copy(isLoading = true, pending = 8 + adStatuses.size, failed = emptySet(), generation = it.generation + 1) }
        screenModelScope.launch { adminDashboardUseCase.requests { it.collect("Seller applications") { s, d -> s.copy(requests = d) } } }
        screenModelScope.launch { servicesUseCase.getServiceList { it.collect("Categories") { s, d -> s.copy(services = d) } } }
        screenModelScope.launch { orderUseCase.showAll { it.collect("Orders") { s, d -> s.copy(orders = d) } } }
        screenModelScope.launch { marketplaceUseCase.getAllUsers { it.collect("Users") { s, d -> s.copy(users = d) } } }
        screenModelScope.launch { providerUseCase.providersList { it.collect("Sellers") { s, d -> s.copy(providers = d) } } }
        screenModelScope.launch { adminDashboardUseCase.responses { it.collect("Proposals") { s, d -> s.copy(responses = d) } } }
        screenModelScope.launch { adminDashboardUseCase.rates { it.collect("Ratings") { s, d -> s.copy(rates = d) } } }
        screenModelScope.launch { adminDashboardUseCase.notifications { it.collect("Activity log") { s, d -> s.copy(notifications = d) } } }
        // show-all returns only live ads; the three status lists together are every campaign.
        updateState { it.copy(ads = emptyList()) }
        adStatuses.forEach { status ->
            screenModelScope.launch {
                adsUseCase.adsByStatus(status) { it.collect("Ads") { s, d -> s.copy(ads = (s.ads + d).distinctBy { ad -> ad.id }) } }
            }
        }
    }

    /** Folds one list's result into the state and counts it off [AdminState.pending]. */
    private fun <T : Any> RequestState<BaseResponse<T>>.collect(name: String, apply: (AdminState, T) -> AdminState) {
        handelState(
            onSuccess = { body -> updateState { s -> apply(s, body.data).done() } },
            onError = { _, _ -> updateState { s -> s.copy(failed = s.failed + name).done() } }
        )
    }

    private fun AdminState.done(): AdminState {
        val left = (pending - 1).coerceAtLeast(0)
        return copy(pending = left, isLoading = left > 0)
    }
}
