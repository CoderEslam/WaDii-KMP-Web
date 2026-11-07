package com.wadii.features.provider.admin

import com.wadii.core.i18n.trCount
import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDate
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.provider.AdminProvidersRepository
import com.wadii.domain.provider.ProviderProfile
import com.wadii.domain.provider.ProviderStatus
import com.wadii.domain.provider.VerificationStatus
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

// ── State / events / ViewModel ─────────────────────────────────────────────────────────────────────
data class AdminProvidersState(
    /** Starts on the review queue. */
    val verification: VerificationStatus? = VerificationStatus.PENDING,
    val status: ProviderStatus? = null,
    val providers: Paged<ProviderProfile> = Paged()
)

sealed interface AdminProvidersEvent {
    data class Filter(val verification: VerificationStatus?, val status: ProviderStatus?) : AdminProvidersEvent
    data object LoadMore : AdminProvidersEvent
    data object Refresh : AdminProvidersEvent
}

class AdminProvidersViewModel(private val repo: AdminProvidersRepository) : BaseViewModel<AdminProvidersState, AdminProvidersEvent>() {
    override val initialState get() = AdminProvidersState()
    override val state = _state.asStateFlow()
    private var generation = 0

    init { if (PermissionManager.can(Permission.MANAGE_PROVIDERS)) load(reset = true) }

    override fun onEvent(event: AdminProvidersEvent) {
        when (event) {
            is AdminProvidersEvent.Filter -> {
                _state.update { AdminProvidersState(event.verification, event.status) }
                load(reset = true)
            }
            AdminProvidersEvent.LoadMore -> if (!_state.value.providers.loading && !_state.value.providers.endReached) load(reset = false)
            AdminProvidersEvent.Refresh -> load(reset = true)
        }
    }

    private fun load(reset: Boolean) {
        val gen = ++generation
        val s = _state.value
        val page = if (reset) 0 else s.providers.nextPage
        _state.update { it.copy(providers = it.providers.startLoading()) }
        screenModelScope.launch {
            val r = repo.list(s.verification, s.status, page)
            if (gen != generation) return@launch
            _state.update {
                when (r) {
                    is RequestState.Success -> it.copy(providers = it.providers.loaded(r.data, reset))
                    is RequestState.Error -> it.copy(providers = it.providers.failed(r))
                    else -> it
                }
            }
        }
    }
}

// ── Screen ─────────────────────────────────────────────────────────────────────────────────────────
/** SUPPORT_ADMIN: providers by verification and account status (§5.4). Rows open [AdminProviderDetailScreen]. */
class AdminProvidersScreen : Screen {
    override val key: ScreenKey = "admin-providers"

    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.MANAGE_PROVIDERS)) {
            EmptyState(Icons.LOCK, tr("Support admins only"), tr("Provider verification and suspensions are handled by support admins."))
            return
        }
        val vm = koinScreenModel<AdminProvidersViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        PageHeader(
            title = tr("Providers"),
            subtitle = tr("Review documents, verify or reject applications, and suspend providers who break the rules."),
            trailing = { GhostButton(tr("Refresh"), icon = Icons.REFRESH) { vm.onEvent(AdminProvidersEvent.Refresh) } }
        )
        Div(attrs = { classes("space-y-3", "mb-5") }) {
            Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2") }) {
                Span(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "w-24") }) { Text(tr("Verification")) }
                Chip(tr("Any"), state.verification == null) { vm.onEvent(AdminProvidersEvent.Filter(null, state.status)) }
                VerificationStatus.known.forEach { v ->
                    Chip(v.label, state.verification == v) { vm.onEvent(AdminProvidersEvent.Filter(v, state.status)) }
                }
            }
            Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2") }) {
                Span(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "w-24") }) { Text(tr("Account")) }
                Chip(tr("Any"), state.status == null) { vm.onEvent(AdminProvidersEvent.Filter(state.verification, null)) }
                ProviderStatus.known.forEach { s ->
                    Chip(s.label, state.status == s) { vm.onEvent(AdminProvidersEvent.Filter(state.verification, s)) }
                }
            }
        }
        PagedList(
            paged = state.providers,
            emptyIcon = Icons.STORE,
            emptyTitle = tr("No providers match"),
            emptyHint = if (state.verification == VerificationStatus.PENDING) tr("Nobody is waiting for verification.") else tr("Try another filter."),
            onRetry = { vm.onEvent(AdminProvidersEvent.Refresh) },
            onLoadMore = { vm.onEvent(AdminProvidersEvent.LoadMore) },
            key = { it.id }
        ) { p ->
            Div(attrs = {
                classes("bg-surface", "border", "border-default", "rounded-neu-base", "p-4", "cursor-pointer", "hover:shadow-neu-md", "transition-all",
                    "flex", "flex-wrap", "items-center", "justify-between", "gap-3")
                attr("role", "button"); attr("tabindex", "0")
                onClick { navigator.push(AdminProviderDetailScreen(p.id)) }
                onKeyDown { if (it.key == "Enter") navigator.push(AdminProviderDetailScreen(p.id)) }
            }) {
                Div(attrs = { classes("min-w-0") }) {
                    P(attrs = { classes("font-semibold", "text-heading") }) { Text(p.name) }
                    P(attrs = { classes("text-xs", "text-body-subtle", "mt-0.5") }) {
                        Text(listOfNotNull(
                            "#${p.id}",
                            p.createdAt?.let { tr("joined {0}", formatDate(it)) },
                            trCount(p.activeBranches.size, "{0} branch", "{0} branches"),
                            trCount(p.services.size, "{0} service", "{0} services")
                        ).joinToString(" · "))
                    }
                    p.statusReason?.let { P(attrs = { classes("text-xs", "text-body", "mt-1") }) { Text(tr("Note: {0}", it)) } }
                }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                    StatusPill(p.verificationStatus.label, p.verificationStatus.tone)
                    StatusPill(p.status.label, p.status.tone)
                }
            }
        }
    }
}
