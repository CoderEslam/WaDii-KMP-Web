package com.wadii.features.seller

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ListingVocabulary
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.TextField
import com.wadii.ui.cls
import org.jetbrains.compose.web.attributes.onSubmit
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Form

/** Public browse of ACTIVE used-item listings with filters (API_V1 §11 `GET /listings`). */
class MarketScreen : Screen {
    override val key: ScreenKey get() = "MarketScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<MarketViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val form = state.form
        fun change(f: MarketFilterForm) = vm.onEvent(MarketEvent.FormChanged(f))

        Page(tr("Used items"), subtitle = tr("Parts and accessories sold by people near you. You deal with the seller directly."),
            actions = { SecondaryButton(tr("Sell an item"), icon = Icons.PLUS) { navigator.push(ListingEditorScreen()) } }) {
            Form(attrs = {
                cls("filters"); attr("role", "search"); attr("aria-label", tr("Filter listings"))
                onSubmit { it.preventDefault(); vm.onEvent(MarketEvent.Apply) }
            }) {
                TextField(tr("Search"), form.q, { change(form.copy(q = it)) }, type = "search", placeholder = tr("e.g. battery 70A"), maxLength = 120)
                SelectField(tr("Category"), form.category, Catalog.config.listingCategories.map { it to ListingVocabulary.category(it) },
                    { change(form.copy(category = it)) }, emptyLabel = tr("All categories"))
                SelectField(tr("Area"), form.areaId, Catalog.areas.map { it.id.toString() to it.name },
                    { change(form.copy(areaId = it)) }, emptyLabel = tr("All areas"))
                NumberField(tr("Min price (EGP)"), form.minPrice, { change(form.copy(minPrice = it, errors = form.errors - "minPrice")) }, error = form.errors["minPrice"])
                NumberField(tr("Max price (EGP)"), form.maxPrice, { change(form.copy(maxPrice = it, errors = form.errors - "maxPrice")) }, error = form.errors["maxPrice"])
                Div(attrs = { cls("row-tight") }) {
                    Btn(tr("Apply filters"), BtnKind.PRIMARY, icon = Icons.FILTER, submit = true)
                    if (!state.applied.isEmpty) QuietButton(tr("Clear filters")) { vm.onEvent(MarketEvent.Clear) }
                }
            }

            PagedView(state.listings, onRetry = { vm.onEvent(MarketEvent.Retry) }, onMore = { vm.onEvent(MarketEvent.More) },
                empty = {
                    if (state.applied.isEmpty) EmptyState(tr("No items for sale yet"), tr("Be the first: list a part or accessory you no longer need."), Icons.TAG) {
                        SecondaryButton(tr("Sell an item"), icon = Icons.PLUS) { navigator.push(ListingEditorScreen()) }
                    } else EmptyState(tr("Nothing matches these filters"), tr("Try a wider price range, another area or fewer words."), Icons.SEARCH) {
                        SecondaryButton(tr("Clear filters")) { vm.onEvent(MarketEvent.Clear) }
                    }
                }) { items ->
                Div(attrs = { cls("listing-grid") }) {
                    items.forEach { l -> ListingCard(l) { navigator.push(ListingDetailScreen(l.id)) } }
                }
            }
        }
    }
}
