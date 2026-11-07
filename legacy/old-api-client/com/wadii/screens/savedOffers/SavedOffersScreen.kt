package com.wadii.screens.savedOffers

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.model.offers.saved.SavedOffer
import com.wadii.screens.home.HomeScreen
import com.wadii.screens.providerDetail.ProviderDetailScreen
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.utils.isExpired
import org.jetbrains.compose.web.dom.*

class SavedOffersScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<SavedOffersViewModel>()
        val state by model.state.collectAsState()

        Div(attrs = { classes("space-y-6") }) {
            PageHeader("Saved deals", subtitle = "Promotions you bookmarked. Expired ones are marked so you know.")

            when {
                state.isLoading -> LoadingSkeletons(3, "h-36")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                state.offers.isEmpty() -> EmptyState(
                    Icons.BOOKMARK, "No saved deals yet", "Tap the bookmark on any deal to keep it here.",
                    actionLabel = "Browse deals"
                ) { navigator.replaceAll(HomeScreen()) }
                else -> {
                    Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4", "stagger") }) {
                        state.offers.forEach { offer ->
                            SavedOfferCard(
                                offer = offer,
                                onRemove = { model.onEvent(SavedOffersEvent.Remove(offer)) },
                                onProviderClick = { offer.offer.provider.takeIf { it.id != 0L }?.let { navigator.push(ProviderDetailScreen(it.id)) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedOfferCard(offer: SavedOffer, onRemove: () -> Unit, onProviderClick: () -> Unit) {
    val expired = isExpired(offer.offer.endDate)
    Card(classes = if (expired) "p-5 opacity-70" else "p-5") {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("flex-1", "min-w-0") }) {
                Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                    P(attrs = { classes("font-semibold", "text-heading", "text-base") }) { Text(offer.offer.title) }
                    if (expired) Badge("Expired", variant = BadgeVariant.Gray, pill = true)
                }
                if (offer.offer.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-1") }) { Text(offer.offer.description) }
                offer.offer.provider.services.takeIf { it.isNotEmpty() }?.let { svcs ->
                    Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3") }) {
                        svcs.take(3).forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                    }
                }
            }
            IconButton(Icons.X, "Remove from saved", danger = true) { onRemove() }
        }
        Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2", "mt-4", "pt-3", "border-t", "border-default", "text-xs", "text-body-subtle") }) {
            Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 13); Text("Until ${offer.offer.endDate.take(10)}") }
            offer.offer.provider.takeIf { it.id != 0L }?.let {
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "inline-flex", "items-center", "gap-1", "min-h-8")
                    attr("type", "button")
                    style { property("background", "none"); property("border", "none"); property("cursor", "pointer") }
                    onClick { onProviderClick() }
                }) { Text(it.name); Icon(Icons.CHEVRON_RIGHT, 12) }
            }
        }
    }
}
