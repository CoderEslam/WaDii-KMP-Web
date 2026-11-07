package com.wadii.features.marketplace.home

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.session.Session
import com.wadii.domain.marketplace.MarketplaceRules
import com.wadii.domain.shared.Advertisement
import com.wadii.features.marketplace.components.CARD_GRID
import com.wadii.features.marketplace.components.OfferCard
import com.wadii.features.marketplace.components.ProviderCard
import com.wadii.features.marketplace.following.FollowingScreen
import com.wadii.features.marketplace.offers.PromotionsScreen
import com.wadii.features.marketplace.offers.SavedOffersScreen
import com.wadii.features.marketplace.providers.ProviderPublicScreen
import com.wadii.features.marketplace.providers.ProvidersScreen
import com.wadii.features.orders.create.CreateOrderScreen
import com.wadii.features.orders.list.MyOrdersScreen
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.EmptyState
import com.wadii.ui.ErrorPanel
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.Reveal
import com.wadii.ui.SectionTitle
import com.wadii.ui.WheelScene
import com.wadii.ui.classNames
import com.wadii.utils.RequestState
import kotlinx.browser.window
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H1
import org.jetbrains.compose.web.dom.Img
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Customer landing (USER, and PROVIDER acting as a customer). */
class HomeScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<HomeViewModel>()
        val state by vm.state.collectAsState()
        val canOrder = MarketplaceRules.canOrder()
        val firstName = Session.user?.firstName?.trim()?.ifBlank { null }

        Div(attrs = { classes("space-y-10") }) {
            // ── The plate: the one loud moment ────────────────────────────────────────────────
            Div(attrs = { classes("plate", "p-7", "md:p-10") }) {
                listOf("top" to "inset-inline-start", "top" to "inset-inline-end", "bottom" to "inset-inline-start", "bottom" to "inset-inline-end").forEach { (v, h) ->
                    Span(attrs = { classes("plate-dot"); style { property(v, "18px"); property(h, "18px") } }) {}
                }
                // Decorative wheel, desktop only.
                Div(attrs = { classes("hidden", "lg:block", "absolute", "top-0", "bottom-0", "end-0", "w-[44%]"); attr("aria-hidden", "true") }) {
                    WheelScene("absolute inset-0", sparks = false)
                }
                Reveal(classes = "relative max-w-2xl lg:max-w-[55%]", stagger = 0.09) {
                    P(attrs = { classes("muted", "text-sm", "font-medium") }) { Text(if (firstName != null) tr("Hi {0}", firstName) else tr("Hi there")) }
                    H1(attrs = { classes("text-4xl", "md:text-6xl", "font-display", "font-bold", "leading-none", "mt-2") }) {
                        Text(tr("What does your car need?"))
                    }
                    P(attrs = { classes("mt-4", "text-base", "md:text-lg", "max-w-xl", "muted") }) {
                        Text(
                            if (canOrder) tr("Post one request. Verified providers who cover the job reply with a price, and you choose.")
                            else tr("Browse verified providers, their ratings, policies and current offers.")
                        )
                    }
                    Div(attrs = { classes("mt-6", "flex", "flex-wrap", "gap-3") }) {
                        if (canOrder) PlateButton(tr("Start a request"), Icons.PLUS, primary = true) { navigator.push(CreateOrderScreen()) }
                        PlateButton(tr("Browse providers"), Icons.SEARCH, primary = !canOrder) { navigator.push(ProvidersScreen()) }
                    }
                }
            }

            // ── Shortcuts ─────────────────────────────────────────────────────────────────────
            Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-3", "gap-3") }) {
                if (canOrder) Shortcut(Icons.PACKAGE, tr("My orders"), tr("Offers, payments and progress")) { navigator.push(MyOrdersScreen()) }
                Shortcut(Icons.BOOKMARK, tr("Saved offers"), tr("Promotions you kept")) { navigator.push(SavedOffersScreen()) }
                Shortcut(Icons.HEART, tr("Following"), tr("Providers you follow")) { navigator.push(FollowingScreen()) }
            }

            // ── Categories ────────────────────────────────────────────────────────────────────
            val services = (state.services as? RequestState.Success)?.data.orEmpty()
            if (services.isNotEmpty()) {
                Div {
                    SectionTitle(tr("Browse by service"), Icons.LAYERS)
                    Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                        services.forEach { s -> Chip(s.name, active = false) { navigator.push(ProvidersScreen(serviceId = s.id)) } }
                    }
                }
            }

            // ── Live ads ──────────────────────────────────────────────────────────────────────
            val ads = (state.ads as? RequestState.Success)?.data.orEmpty()
            if (ads.isNotEmpty()) {
                Div {
                    SectionTitle(tr("Featured"), Icons.MEGAPHONE)
                    Div(attrs = { classes("flex", "gap-4", "overflow-x-auto", "pb-2", "snap-x") }) {
                        ads.forEach { ad -> AdTile(ad) { vm.onEvent(HomeEvent.AdClicked(ad)) } }
                    }
                }
            }

            // ── Top providers ─────────────────────────────────────────────────────────────────
            Div {
                SectionTitle(tr("Top rated providers"), Icons.STORE) {
                    GhostButton(tr("See all"), icon = Icons.ARROW_RIGHT) { navigator.push(ProvidersScreen()) }
                }
                when (val p = state.providers) {
                    is RequestState.Success ->
                        if (p.data.isEmpty()) EmptyState(
                            Icons.STORE, tr("No verified providers yet"),
                            if (canOrder) tr("Post a request anyway: providers who join later can still answer it.") else tr("Check back soon."),
                            actionLabel = if (canOrder) tr("Start a request") else null,
                            onAction = if (canOrder) ({ navigator.push(CreateOrderScreen()) }) else null
                        ) else Div(attrs = { classes(*classNames(CARD_GRID)) }) {
                            p.data.forEach { pr -> ProviderCard(pr, MarketplaceRules.branchLine(pr, null, null)) { navigator.push(ProviderPublicScreen(pr.id)) } }
                        }
                    is RequestState.Error -> ErrorPanel(p) { vm.onEvent(HomeEvent.RetryProviders) }
                    else -> LoadingSkeletons(2, "h-36")
                }
            }

            // ── Offers ────────────────────────────────────────────────────────────────────────
            Div {
                SectionTitle(tr("Current offers"), Icons.TAG) {
                    GhostButton(tr("See all"), icon = Icons.ARROW_RIGHT) { navigator.push(PromotionsScreen()) }
                }
                when (val o = state.offers) {
                    is RequestState.Success ->
                        if (o.data.isEmpty()) EmptyState(Icons.TAG, tr("No offers right now"), tr("Providers publish promotions here. Browse providers in the meantime."),
                            actionLabel = tr("Browse providers"), onAction = { navigator.push(ProvidersScreen()) })
                        else Div(attrs = { classes(*classNames(CARD_GRID)) }) {
                            o.data.forEach { offer ->
                                OfferCard(
                                    offer, busy = offer.id in state.savingOfferIds,
                                    onToggleSave = { vm.onEvent(HomeEvent.ToggleSave(offer)) },
                                    onOpenProvider = offer.providerId?.let { id -> { navigator.push(ProviderPublicScreen(id)) } }
                                )
                            }
                        }
                    is RequestState.Error -> ErrorPanel(o) { vm.onEvent(HomeEvent.RetryOffers) }
                    else -> LoadingSkeletons(2, "h-32")
                }
            }
        }
    }
}

@Composable
private fun PlateButton(label: String, icon: String, primary: Boolean, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames(
            "inline-flex", "items-center", "gap-2", "px-5", "min-h-12", "rounded-neu-default", "font-semibold", "text-sm", "transition-all",
            if (primary) "shadow-neu-md" else null
        ))
        style {
            property("cursor", "pointer")
            // The plate is always yellow, in both themes, so these colours are fixed on purpose.
            if (primary) { property("background", "#0B1220"); property("color", "#FFFFFF"); property("border", "1px solid #0B1220") }
            else { property("background", "transparent"); property("color", "#0B1220"); property("border", "2px solid rgba(11,18,32,.82)") }
        }
        attr("type", "button")
        onClick { onClick() }
    }) {
        Icon(icon, 18)
        Text(label)
    }
}

@Composable
private fun Shortcut(icon: String, title: String, hint: String, onClick: () -> Unit) {
    Button(attrs = {
        classes("text-start", "w-full", "bg-surface", "border", "border-default", "rounded-neu-base", "p-4", "flex", "items-center", "gap-3",
            "hover:shadow-neu-md", "transition-all", "min-h-11")
        attr("type", "button")
        style { property("cursor", "pointer") }
        onClick { onClick() }
    }) {
        Span(attrs = {
            classes("inline-flex", "items-center", "justify-center", "rounded-neu-default", "bg-brand-softer", "text-fg-brand-strong", "flex-shrink-0")
            style { property("width", "40px"); property("height", "40px") }
        }) { Icon(icon, 20) }
        Span(attrs = { classes("min-w-0", "flex-1") }) {
            P(attrs = { classes("font-semibold", "text-heading", "text-sm") }) { Text(title) }
            P(attrs = { classes("text-xs", "text-body-subtle", "truncate") }) { Text(hint) }
        }
        Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
    }
}

/** An admin-entered ad. Only plain http(s) targets open, in a new tab without opener access. */
@Composable
private fun AdTile(ad: Advertisement, onClicked: () -> Unit) {
    val target = MarketplaceRules.safeLink(ad.targetUrl)
    val image = MarketplaceRules.safeLink(ad.imageUrl)
    Div(attrs = {
        classes("snap-start", "flex-shrink-0", "w-72", "max-w-[85vw]")
        if (target != null) {
            style { property("cursor", "pointer") }
            attr("role", "link"); attr("tabindex", "0"); attr("aria-label", tr("{0} (opens in a new tab)", ad.title))
            val open = {
                onClicked()
                window.open(target, "_blank", "noopener,noreferrer")
            }
            onClick { open() }
            onKeyDown { if (it.key == "Enter") open() }
        }
    }) {
        Card(classes = "overflow-hidden h-full" + if (target != null) " hover:shadow-neu-md transition-all" else "") {
            if (image != null) Img(src = image, alt = "", attrs = { classes("w-full", "h-36", "object-cover") })
            Div(attrs = { classes("p-4") }) {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) {
                    Text(ad.advertiserName?.ifBlank { null } ?: tr("Sponsored"))
                    if (target != null) Icon(Icons.EXTERNAL, 12)
                }
                P(attrs = { classes("font-semibold", "mt-1", "text-heading") }) { Text(ad.title) }
                if (ad.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "line-clamp-3") }) { Text(ad.description) }
            }
        }
    }
}
