package com.wadii.screens.search

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.screens.home.OfferCard
import com.wadii.screens.home.ProviderCard
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SectionTitle
import com.wadii.utils.isExpired
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.dom.*

class SearchScreen(private val initialQuery: String = "") : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<SearchViewModel>()
        val state by model.state.collectAsState()

        // Opened from the top-bar search box: run the query straight away.
        LaunchedEffect(initialQuery) {
            if (initialQuery.isNotBlank()) {
                model.onEvent(SearchEvent.SetQuery(initialQuery))
                model.onEvent(SearchEvent.Search)
            }
        }

        Div(attrs = { classes("space-y-8") }) {
            PageHeader("Search", subtitle = "Sellers, deals, categories and branches, in one place.")

            Form(attrs = {
                classes("flex", "gap-2")
                attr("role", "search")
                addEventListener("submit") { it.preventDefault(); model.onEvent(SearchEvent.Search) }
            }) {
                Div(attrs = { classes("flex-1", "relative") }) {
                    Span(attrs = { classes("absolute", "left-4", "top-1/2", "-translate-y-1/2", "text-body-subtle", "pointer-events-none", "inline-flex") }) { Icon(Icons.SEARCH, 18) }
                    Input(type = InputType.Text, attrs = {
                        classes(
                            "w-full", "pl-11", "pr-4", "h-12", "border", "border-default-medium", "rounded-neu-default",
                            "bg-surface", "text-base", "text-heading", "placeholder:text-fg-disabled",
                            "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand"
                        )
                        attr("placeholder", "Try “brake pads”, “oil change” or a shop name")
                        attr("aria-label", "Search")
                        attr("autofocus", "true")
                        value(state.query)
                        onInput { model.onEvent(SearchEvent.SetQuery(it.value)) }
                    })
                }
                PrimaryButton("Search", loading = state.searching) { model.onEvent(SearchEvent.Search) }
            }

            val r = state.results
            if (r == null) {
                if (!state.searching) EmptyState(Icons.SEARCH, "Find a seller or a deal", "Search matches shop names, categories, deal titles and branch addresses.")
            } else {
                val liveOffers = r.offers.filter { !isExpired(it.endDate) }
                val total = r.providers.size + liveOffers.size + r.services.size + r.branches.size
                if (total == 0) {
                    EmptyState(Icons.SEARCH, "No results for “${state.query}”", "Check the spelling or try a broader word, like the category instead of the part.")
                }
                if (r.providers.isNotEmpty()) {
                    Div {
                        SectionTitle("Sellers (${r.providers.size})", Icons.STORE)
                        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4", "stagger") }) {
                            r.providers.forEach { ProviderCard(navigator, it) }
                        }
                    }
                }
                if (liveOffers.isNotEmpty()) {
                    Div {
                        SectionTitle("Deals (${liveOffers.size})", Icons.TAG)
                        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4", "stagger") }) {
                            liveOffers.forEach { OfferCard(navigator = navigator, offer = it) }
                        }
                    }
                }
                if (r.services.isNotEmpty()) {
                    Div {
                        SectionTitle("Categories", Icons.LAYERS)
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                            r.services.forEach { svc -> Badge(svc.name, variant = BadgeVariant.Brand, large = true, pill = true) }
                        }
                    }
                }
                if (r.branches.isNotEmpty()) {
                    Div {
                        SectionTitle("Branches (${r.branches.size})", Icons.BUILDING)
                        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4", "stagger") }) {
                            r.branches.forEach { b ->
                                Card(classes = "p-4") {
                                    P(attrs = { classes("font-semibold", "text-heading") }) { Text(b.name) }
                                    P(attrs = { classes("text-sm", "text-body-subtle", "inline-flex", "items-start", "gap-1.5", "mt-0.5") }) { Icon(Icons.MAP_PIN, 14, "mt-0.5"); Text(b.address) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
