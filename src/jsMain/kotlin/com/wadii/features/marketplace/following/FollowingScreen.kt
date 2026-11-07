package com.wadii.features.marketplace.following

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.MarketplaceRules
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.domain.marketplace.ToggleFollowUseCase
import com.wadii.features.marketplace.components.CARD_GRID
import com.wadii.features.marketplace.components.ProviderCard
import com.wadii.features.marketplace.providers.ProviderPublicScreen
import com.wadii.features.marketplace.providers.ProvidersScreen
import com.wadii.state.AppState
import com.wadii.ui.EmptyState
import com.wadii.ui.GhostButton
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList
import com.wadii.ui.Reveal
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Div

data class FollowingState(val providers: Paged<PublicProvider> = Paged(), val busyIds: Set<Long> = emptySet())

sealed interface FollowingEvent {
    data object LoadMore : FollowingEvent
    data object Retry : FollowingEvent
    data class Unfollow(val provider: PublicProvider) : FollowingEvent
}

class FollowingViewModel(
    private val market: MarketplaceRepository,
    private val toggleFollow: ToggleFollowUseCase
) : BaseViewModel<FollowingState, FollowingEvent>() {
    override val initialState get() = FollowingState()
    override val state: StateFlow<FollowingState> = _state.asStateFlow()

    init { load(reset = true) }

    override fun onEvent(event: FollowingEvent) {
        when (event) {
            FollowingEvent.LoadMore -> load(reset = false)
            FollowingEvent.Retry -> load(reset = !_state.value.providers.loadedOnce)
            is FollowingEvent.Unfollow -> unfollow(event.provider)
        }
    }

    private fun load(reset: Boolean) {
        val cur = _state.value.providers
        if (!reset && (cur.loading || cur.endReached)) return
        val page = if (reset) 0 else cur.nextPage
        _state.update { s -> s.copy(providers = (if (reset) Paged() else s.providers).startLoading()) }
        screenModelScope.launch {
            when (val r = market.following(page)) {
                is RequestState.Success -> _state.update { it.copy(providers = it.providers.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> _state.update { it.copy(providers = it.providers.failed(r)) }
                else -> {}
            }
        }
    }

    private fun unfollow(p: PublicProvider) {
        if (p.id in _state.value.busyIds) return
        _state.update { it.copy(busyIds = it.busyIds + p.id) }
        screenModelScope.launch {
            val r = toggleFollow(p.id, currentlyFollowing = true)
            _state.update { s ->
                val list = if (r is RequestState.Success && !r.data) {
                    s.providers.copy(items = s.providers.items.filter { it.id != p.id }, totalItems = (s.providers.totalItems - 1).coerceAtLeast(0))
                } else s.providers
                s.copy(providers = list, busyIds = s.busyIds - p.id)
            }
            when (r) {
                is RequestState.Success -> AppState.toast(tr("Unfollowed {0}", p.name))
                is RequestState.Error -> AppState.toast(r.message, isError = true)
                else -> {}
            }
            val after = _state.value.providers
            if (r is RequestState.Success && after.items.isEmpty() && after.totalItems > 0) load(reset = true)
        }
    }
}

/** Providers the caller follows, most recently followed first. */
class FollowingScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<FollowingViewModel>()
        val state by vm.state.collectAsState()

        Reveal {
            PageHeader(tr("Following"), subtitle = tr("Providers you follow. Open one to see their offers and request a quote."))
            if (state.providers.isEmpty) {
                EmptyState(Icons.HEART, tr("You don't follow anyone yet"), tr("Follow a provider from their page to keep them here."),
                    actionLabel = tr("Browse providers"), onAction = { navigator.push(ProvidersScreen()) })
            } else {
                PagedList(
                    paged = state.providers,
                    emptyIcon = Icons.HEART,
                    emptyTitle = tr("You don't follow anyone yet"),
                    onRetry = { vm.onEvent(FollowingEvent.Retry) },
                    onLoadMore = { vm.onEvent(FollowingEvent.LoadMore) },
                    containerClasses = CARD_GRID,
                    key = { it.id }
                ) { p ->
                    Div(attrs = { classes("flex", "flex-col", "gap-2") }) {
                        ProviderCard(p, MarketplaceRules.branchLine(p, null, null)) { navigator.push(ProviderPublicScreen(p.id)) }
                        Div(attrs = { classes("flex", "justify-end") }) {
                            GhostButton(tr("Unfollow"), loading = p.id in state.busyIds, icon = Icons.X) { vm.onEvent(FollowingEvent.Unfollow(p)) }
                        }
                    }
                }
            }
        }
    }
}
