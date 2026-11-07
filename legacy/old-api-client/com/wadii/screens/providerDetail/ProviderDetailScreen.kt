package com.wadii.screens.providerDetail

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.data.api.to1dp
import com.wadii.screens.orders.new.NewOrderScreen
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarShape
import com.wadii.ui.AvatarSize
import com.wadii.ui.BackButton
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.LoadingScreen
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SectionTitle
import com.wadii.utils.Constants
import com.wadii.utils.isExpired
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

class ProviderDetailScreen(val providerId: Long) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<ProviderDetailViewModel> { parametersOf(providerId) }
        val state by model.state.collectAsState()

        Div(attrs = { classes("max-w-3xl", "mx-auto", "space-y-6") }) {
            BackButton("Back") { navigator.pop() }

            when {
                state.isLoading -> LoadingScreen()
                state.error.isNotEmpty() -> Alert(variant = AlertVariant.Danger, body = state.error)

                state.provider.id != 0L -> {
                    val provider = state.provider
                    val following = state.following
                    val me = AppState.user
                    val isMyShop = me?.id == provider.user.id
                    // A direct order goes only to this seller and must stick to the services they offer.
                    val canQuote = !isMyShop && provider.active && provider.acceptingOrders && me?.role != "ADMIN"
                    val cover = provider.user.backgroundImage?.takeIf { it.isNotBlank() && it != "download.jpeg" }?.let { "${Constants.BASE_URL_USER_IMAGES}/$it" }

                    // ── Header ───────────────────────────────────────────────────
                    Card(classes = "overflow-hidden") {
                        Div(attrs = {
                            classes("h-28", "md:h-36", "bg-surface-secondary")
                            if (cover != null) style {
                                property("background-image", "url('$cover')"); property("background-size", "cover"); property("background-position", "center")
                            }
                        }) {}
                        Div(attrs = { classes("px-6", "pb-6") }) {
                            Div(attrs = { classes("flex", "items-end", "justify-between", "gap-3", "-mt-9", "mb-4") }) {
                                Avatar(
                                    imageUrl = provider.user.image?.takeIf { it.isNotBlank() }?.let { "${Constants.BASE_URL_USER_IMAGES}/$it" },
                                    initials = provider.name.firstOrNull()?.toString()?.uppercase() ?: "?",
                                    size = AvatarSize.XXL,
                                    shape = AvatarShape.RoundedSquare,
                                    bordered = true
                                )
                                if (!isMyShop) {
                                    if (following) SecondaryButton("Following", icon = Icons.CHECK) { model.onEvent(ProviderDetailEvent.ToggleFollow(providerId)) }
                                    else SecondaryButton("Follow", icon = Icons.HEART) { model.onEvent(ProviderDetailEvent.ToggleFollow(providerId)) }
                                }
                            }
                            H1(attrs = { classes("text-3xl", "text-heading") }) { Text(provider.name) }
                            Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-x-4", "gap-y-1", "mt-2", "text-sm", "text-body") }) {
                                Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) {
                                    Icon(Icons.STAR, 14, "text-fg-warning")
                                    Text(if (provider.rate > 0) "${provider.rate.to1dp()} rating" else "No ratings yet")
                                }
                                Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.USERS, 14); Text("${provider.followersCount} followers") }
                                provider.user.city.takeIf { it.name.isNotBlank() }?.let {
                                    Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.MAP_PIN, 14); Text(it.name) }
                                }
                            }
                            if (!provider.active || !provider.acceptingOrders) {
                                Div(attrs = { classes("mt-3") }) { Badge("Not taking new orders right now", variant = BadgeVariant.Warning, pill = true, icon = Icons.PAUSE) }
                            }
                            if (provider.services.isNotEmpty()) {
                                Div(attrs = { classes("flex", "flex-wrap", "gap-1.5", "mt-4") }) {
                                    provider.services.forEach { s -> Badge(s.name, variant = BadgeVariant.Brand, pill = true) }
                                }
                            }
                            if (canQuote) {
                                Div(attrs = { classes("mt-5") }) {
                                    PrimaryButton("Ask ${provider.name} for a quote", icon = Icons.RECEIPT, fullWidth = true) {
                                        navigator.push(NewOrderScreen(provider.id, provider.name, provider.services.map { it.id }))
                                    }
                                    P(attrs = { classes("text-xs", "text-body-subtle", "mt-2", "text-center") }) { Text("Only this seller sees the request.") }
                                }
                            }
                        }
                    }

                    // ── Branches ─────────────────────────────────────────────────
                    if (provider.branches.isNotEmpty()) {
                        Div {
                            SectionTitle("Branches and opening hours", Icons.BUILDING)
                            Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) {
                                provider.branches.forEach { b ->
                                    Card(classes = "p-5") {
                                        P(attrs = { classes("font-semibold", "text-heading") }) { Text(b.name) }
                                        if (b.address.isNotBlank()) P(attrs = { classes("text-sm", "text-body-subtle", "mt-0.5", "inline-flex", "items-start", "gap-1.5") }) { Icon(Icons.MAP_PIN, 14, "mt-0.5"); Text(b.address) }
                                        if (b.workTimes.isNotEmpty()) {
                                            Div(attrs = { classes("mt-3", "space-y-1") }) {
                                                b.workTimes.forEach { wt ->
                                                    Div(attrs = { classes("flex", "justify-between", "text-xs", "text-body") }) {
                                                        Span { Text(wt.day) }
                                                        Span(attrs = { classes("font-medium", "text-heading", "tnum") }) { Text("${wt.startTime} – ${wt.closeTime}") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Deals ────────────────────────────────────────────────────
                    val liveOffers = provider.offers.filter { !isExpired(it.endDate) }
                    if (liveOffers.isNotEmpty()) {
                        Div {
                            SectionTitle("Current deals", Icons.TAG)
                            Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) {
                                liveOffers.forEach { offer ->
                                    Card(classes = "p-5 border-brand-subtle") {
                                        Div(attrs = { classes("flex", "justify-between", "items-start", "gap-2") }) {
                                            P(attrs = { classes("font-semibold", "text-heading") }) { Text(offer.title) }
                                            Span(attrs = { classes("text-xs", "text-body-subtle", "shrink-0", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 12); Text("Until ${offer.endDate.take(10)}") }
                                        }
                                        if (offer.description.isNotEmpty()) P(attrs = { classes("text-sm", "text-body", "mt-1") }) { Text(offer.description) }
                                        if (offer.services.isNotEmpty()) {
                                            Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-2") }) {
                                                offer.services.forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Links ────────────────────────────────────────────────────
                    if (provider.links.isNotEmpty()) {
                        Div {
                            SectionTitle("Links", Icons.LINK)
                            Card(classes = "p-5") {
                                Div(attrs = { classes("flex", "flex-col", "gap-2") }) {
                                    provider.links.forEach { link ->
                                        A(href = link.link, attrs = {
                                            classes("inline-flex", "items-center", "gap-2", "text-fg-brand", "hover:underline", "text-sm", "break-all", "min-h-8")
                                            attr("target", "_blank")
                                            attr("rel", "noopener noreferrer")
                                        }) { Icon(Icons.EXTERNAL, 14); Text(link.link) }
                                    }
                                }
                            }
                        }
                    }

                    // ── Reviews ──────────────────────────────────────────────────
                    Div {
                        SectionTitle(if (provider.rates.isEmpty()) "Reviews" else "Reviews (${provider.rates.size})", Icons.STAR)
                        if (provider.rates.isEmpty()) {
                            Card(classes = "p-5") { P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("No reviews yet. Ratings come from completed orders.") } }
                        } else {
                            Card(classes = "p-5") {
                                Div(attrs = { classes("space-y-4") }) {
                                    provider.rates.forEach { rateItem ->
                                        Div(attrs = { classes("border-b", "border-light", "pb-3", "last:border-0", "last:pb-0") }) {
                                            Div(attrs = { classes("flex", "items-center", "gap-0.5") }) {
                                                val filled = rateItem.rate.toInt()
                                                repeat(5) { i -> Icon(Icons.STAR, 14, if (i < filled) "text-fg-warning" else "text-fg-disabled") }
                                                Span(attrs = { classes("text-xs", "text-body-subtle", "ml-1.5", "tnum") }) { Text(rateItem.rate.to1dp()) }
                                            }
                                            if (rateItem.comment.isNotEmpty()) P(attrs = { classes("text-sm", "text-body", "mt-1.5") }) { Text(rateItem.comment) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
