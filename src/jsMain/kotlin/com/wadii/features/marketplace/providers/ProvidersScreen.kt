package com.wadii.features.marketplace.providers

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.marketplace.MarketplaceRules
import com.wadii.features.marketplace.components.CARD_GRID
import com.wadii.features.marketplace.components.ProviderCard
import com.wadii.features.orders.create.CreateOrderScreen
import com.wadii.ui.Chip
import com.wadii.ui.GhostButton
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList
import com.wadii.ui.Reveal
import com.wadii.utils.RequestState
import kotlinx.browser.window
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** Verified providers (ACTIVE + VERIFIED, best rated first), searchable by name and filterable by service. */
class ProvidersScreen(val initialQuery: String = "", val serviceId: Long? = null) : Screen {
    override val key: ScreenKey = "Providers-$initialQuery-$serviceId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<ProvidersViewModel> { parametersOf(ProvidersArgs(initialQuery, serviceId)) }
        val state by vm.state.collectAsState()
        val services = (state.services as? RequestState.Success)?.data.orEmpty()

        Reveal {
            PageHeader(
                tr("Providers"),
                subtitle = tr("Verified providers, best rated first. Open one to see branches, policies and reviews."),
                trailing = {
                    GhostButton(
                        when { state.lat != null -> tr("Distances on"); state.locating -> tr("Locating"); else -> tr("Use my location") },
                        loading = state.locating, icon = Icons.NAVIGATION, disabled = state.lat != null
                    ) {
                        vm.onEvent(ProvidersEvent.Locating)
                        locate(
                            onOk = { lat, lon -> vm.onEvent(ProvidersEvent.Located(lat, lon)) },
                            onFail = { vm.onEvent(ProvidersEvent.LocationFailed(it)) }
                        )
                    }
                }
            )
            Div(attrs = { classes("space-y-4", "mb-6") }) {
                InputField(
                    label = "", value = state.query, placeholder = tr("Search providers by name"), type = "search",
                    leadingIcon = Icons.SEARCH
                ) { vm.onEvent(ProvidersEvent.SetQuery(it)) }
                state.locationError?.let { P(attrs = { classes("text-sm", "text-fg-danger") }) { Text(it) } }
                if (services.isNotEmpty()) {
                    Div(attrs = { classes("flex", "flex-wrap", "gap-2"); attr("role", "group"); attr("aria-label", tr("Filter by service")) }) {
                        Chip(tr("All services"), active = state.serviceId == null) { vm.onEvent(ProvidersEvent.SelectService(null)) }
                        services.forEach { s ->
                            Chip(s.name, active = state.serviceId == s.id) {
                                vm.onEvent(ProvidersEvent.SelectService(if (state.serviceId == s.id) null else s.id))
                            }
                        }
                    }
                }
            }
            val filtered = state.query.isNotBlank() || state.serviceId != null
            PagedList(
                paged = state.providers,
                emptyIcon = Icons.STORE,
                emptyTitle = if (filtered) tr("No provider matches") else tr("No verified providers yet"),
                emptyHint = if (filtered) tr("Try another name or service. You can also post a request and let providers come to you.")
                else tr("Post a request anyway: providers who join later can still answer it."),
                onRetry = { vm.onEvent(ProvidersEvent.Retry) },
                onLoadMore = { vm.onEvent(ProvidersEvent.LoadMore) },
                containerClasses = CARD_GRID,
                key = { it.id }
            ) { p ->
                ProviderCard(p, MarketplaceRules.branchLine(p, state.lat, state.lon)) { navigator.push(ProviderPublicScreen(p.id)) }
            }
            if (state.providers.isEmpty && MarketplaceRules.canOrder()) {
                Div(attrs = { classes("mt-4", "flex", "justify-center") }) {
                    GhostButton(tr("Start a request"), icon = Icons.PLUS) { navigator.push(CreateOrderScreen()) }
                }
            }
        }
    }
}

/** One-off browser position, used only to show the nearest branch on each card. Nothing is sent to the server. */
private fun locate(onOk: (Double, Double) -> Unit, onFail: (String) -> Unit) {
    val geo = window.navigator.asDynamic().geolocation
    if (geo == null || geo == undefined) {
        onFail(tr("This browser can't share a location."))
        return
    }
    val options: dynamic = js("({})")
    options.enableHighAccuracy = false
    options.timeout = 10000
    options.maximumAge = 300000
    geo.getCurrentPosition(
        { pos: dynamic -> onOk((pos.coords.latitude as Number).toDouble(), (pos.coords.longitude as Number).toDouble()) },
        { err: dynamic ->
            onFail(if ((err.code as? Int) == 1) tr("Location permission was denied.") else tr("Couldn't get your location. Try again."))
        },
        options
    )
}
