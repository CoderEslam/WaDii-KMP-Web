package com.wadii.features.marketplace.offers

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.features.marketplace.components.CARD_GRID
import com.wadii.features.marketplace.components.OfferCard
import com.wadii.features.marketplace.providers.ProviderPublicScreen
import com.wadii.ui.Chip
import com.wadii.ui.GhostButton
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList
import com.wadii.ui.Reveal
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div

/** Current promotional offers of verified providers, soonest-ending first. */
class PromotionsScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<PromotionsViewModel>()
        val state by vm.state.collectAsState()
        val services = (state.services as? RequestState.Success)?.data.orEmpty()

        Reveal {
            PageHeader(
                tr("Offers"),
                subtitle = tr("Promotions from providers, ending soonest first. Save the ones you want to come back to."),
                trailing = { GhostButton(tr("Saved offers"), icon = Icons.BOOKMARK) { navigator.push(SavedOffersScreen()) } }
            )
            if (services.isNotEmpty()) {
                Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mb-6"); attr("role", "group"); attr("aria-label", tr("Filter by service")) }) {
                    Chip(tr("All services"), active = state.serviceId == null) { vm.onEvent(PromotionsEvent.SelectService(null)) }
                    services.forEach { s ->
                        Chip(s.name, active = state.serviceId == s.id) {
                            vm.onEvent(PromotionsEvent.SelectService(if (state.serviceId == s.id) null else s.id))
                        }
                    }
                }
            }
            PagedList(
                paged = state.offers,
                emptyIcon = Icons.TAG,
                emptyTitle = if (state.serviceId != null) tr("No offers for this service") else tr("No offers right now"),
                emptyHint = if (state.serviceId != null) tr("Pick another service, or show all offers.") else tr("Providers publish promotions here. Check back soon."),
                onRetry = { vm.onEvent(PromotionsEvent.Retry) },
                onLoadMore = { vm.onEvent(PromotionsEvent.LoadMore) },
                containerClasses = CARD_GRID,
                key = { it.id }
            ) { offer ->
                OfferCard(
                    offer, busy = offer.id in state.savingOfferIds,
                    onToggleSave = { vm.onEvent(PromotionsEvent.ToggleSave(offer)) },
                    onOpenProvider = offer.providerId?.let { id -> { navigator.push(ProviderPublicScreen(id)) } }
                )
            }
        }
    }
}
