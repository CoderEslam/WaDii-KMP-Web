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
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList
import com.wadii.ui.Reveal

/** Offers the caller saved, newest first. Ended offers stay listed (marked) until removed. */
class SavedOffersScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<SavedOffersViewModel>()
        val state by vm.state.collectAsState()

        Reveal {
            PageHeader(tr("Saved offers"), subtitle = tr("Promotions you kept. Tap the bookmark to remove one."))
            if (state.offers.isEmpty) {
                EmptyState(Icons.BOOKMARK, tr("No saved offers"), tr("Save a promotion with its bookmark to find it here."),
                    actionLabel = tr("Browse offers"), onAction = { navigator.push(PromotionsScreen()) })
            } else {
                PagedList(
                    paged = state.offers,
                    emptyIcon = Icons.BOOKMARK,
                    emptyTitle = tr("No saved offers"),
                    onRetry = { vm.onEvent(SavedOffersEvent.Retry) },
                    onLoadMore = { vm.onEvent(SavedOffersEvent.LoadMore) },
                    containerClasses = CARD_GRID,
                    key = { it.id }
                ) { offer ->
                    OfferCard(
                        offer, busy = offer.id in state.removingIds,
                        onToggleSave = { vm.onEvent(SavedOffersEvent.Remove(offer)) },
                        onOpenProvider = offer.providerId?.let { id -> { navigator.push(ProviderPublicScreen(id)) } }
                    )
                }
            }
        }
    }
}
