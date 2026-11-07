package com.wadii.screens.home

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinNavigatorScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.isNotNullOrEmptyString
import com.wadii.data.api.to1dp
import com.wadii.domain.model.offers.OfferResponse
import com.wadii.domain.model.provider.ProviderModel
import com.wadii.domain.model.service.Service
import com.wadii.domain.usecase.MarketplaceUseCase
import com.wadii.screens.orders.new.NewOrderScreen
import com.wadii.screens.providerDetail.ProviderDetailScreen
import com.wadii.screens.search.SearchScreen
import com.wadii.state.AppState
import com.wadii.ui.Avatar
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.Modal
import com.wadii.ui.ModalVariant
import com.wadii.ui.Reveal
import com.wadii.ui.SectionTitle
import com.wadii.ui.WheelScene
import com.wadii.ui.classNames
import com.wadii.utils.Constants
import com.wadii.utils.Validation
import com.wadii.utils.isExpired
import kotlinx.browser.window
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.mp.KoinPlatform

private external fun encodeURIComponent(str: String): String

class HomeScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val homeViewModel = navigator.koinNavigatorScreenModel<HomeViewModel>()
        val state by homeViewModel.state.collectAsState()
        val user = AppState.user

        // Count each ad once per visit it is on screen (POST /advertisements/track-impression/{id}).
        val scope = rememberCoroutineScope()
        val marketplace = remember { KoinPlatform.getKoin().get<MarketplaceUseCase>() }
        LaunchedEffect(state.ads.map { it.id }) {
            state.ads.forEach { ad -> marketplace.trackAdImpression(ad.id) { } }
        }

        Div(attrs = { classes("space-y-10") }) {
            // ── The plate: one loud moment, everything else stays quiet ────────────
            Div(attrs = { classes("plate", "p-7", "md:p-10") }) {
                Span(attrs = { classes("plate-dot"); style { property("top", "18px"); property("left", "18px") } }) {}
                Span(attrs = { classes("plate-dot"); style { property("top", "18px"); property("right", "18px") } }) {}
                Span(attrs = { classes("plate-dot"); style { property("bottom", "18px"); property("left", "18px") } }) {}
                Span(attrs = { classes("plate-dot"); style { property("bottom", "18px"); property("right", "18px") } }) {}
                // The garage in one object: a wheel rolls in behind the copy (desktop only, decorative).
                Div(attrs = { classes("hidden", "lg:block", "absolute", "top-0", "bottom-0", "right-0", "w-[44%]") }) {
                    WheelScene("absolute inset-0", sparks = false)
                }
                Reveal(classes = "relative max-w-2xl lg:max-w-[55%]", stagger = 0.09) {
                    P(attrs = { classes("muted", "text-sm", "font-medium") }) { Text("Hi ${user?.firstName?.ifBlank { null } ?: "there"}") }
                    H1(attrs = { classes("text-4xl", "md:text-6xl", "font-display", "font-bold", "leading-none", "mt-2") }) {
                        Text("What does your car need?")
                    }
                    P(attrs = { classes("mt-4", "text-base", "md:text-lg", "max-w-xl", "muted") }) {
                        Text("Post one request. Every seller that covers the job gets it and replies with a price. You choose.")
                    }
                    Div(attrs = { classes("mt-6", "flex", "flex-wrap", "gap-3") }) {
                        PlateButton("Start a request", Icons.PLUS, primary = true) { navigator.push(NewOrderScreen()) }
                        PlateButton("Browse sellers", Icons.SEARCH, primary = false) { navigator.replaceAll(SearchScreen()) }
                    }
                }
            }

            // ── Categories ─────────────────────────────────────────────────────────
            if (state.services.isNotEmpty()) {
                Div {
                    SectionTitle("Browse by category", Icons.LAYERS)
                    Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                        val any = state.selectedService.name.isNotNullOrEmptyString()
                        Chip("All", active = !any) { if (any) homeViewModel.onEvent(HomeEvent.SelectService(Service())) }
                        state.services.forEach { service ->
                            Chip(service.name, active = state.selectedService.id == service.id) {
                                homeViewModel.onEvent(HomeEvent.SelectService(if (state.selectedService.id == service.id) Service() else service))
                            }
                        }
                    }
                }
            }

            // ── Featured (admin ads, only while live) ─────────────────────────────
            if (state.ads.isNotEmpty()) {
                Div {
                    SectionTitle("Featured", Icons.MEGAPHONE)
                    Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-3", "gap-4", "stagger") }) {
                        state.ads.sortedByDescending { it.priority }.forEach { ad ->
                            Div(attrs = {
                                style { property("cursor", "pointer") }
                                attr("role", "link")
                                // Ads are admin-entered free text; never open anything but a plain http(s) link.
                                onClick {
                                    scope.launch { marketplace.trackAdClick(ad.id) { } }
                                    ad.targetUrl.takeIf { it.isNotBlank() && Validation.url(it) == null }?.let { window.open(it, "_blank", "noopener,noreferrer") }
                                }
                            }) {
                                Card(classes = "overflow-hidden hover:shadow-neu-md transition-all h-full") {
                                    if (ad.imageUrl.isNotBlank()) {
                                        Img(src = ad.imageUrl, alt = ad.title, attrs = { classes("w-full", "h-36", "object-cover") })
                                    }
                                    Div(attrs = { classes("p-4") }) {
                                        P(attrs = { classes("text-xs", "font-medium", "text-body-subtle") }) { Text(ad.advertiserName.ifBlank { "Sponsored" }) }
                                        P(attrs = { classes("font-semibold", "mt-1", "text-heading") }) { Text(ad.title) }
                                        if (ad.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) { Text(ad.description) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Sellers ───────────────────────────────────────────────────────────
            Div {
                SectionTitle(if (state.selectedService.name.isNotNullOrEmptyString()) "Sellers for ${state.selectedService.name}" else "Sellers near you", Icons.STORE)
                if (state.isLoading && state.filteredProviders.isEmpty()) {
                    LoadingSkeletons(3, "h-32")
                } else if (state.filteredProviders.isEmpty()) {
                    EmptyState(
                        Icons.STORE,
                        if (state.selectedService.name.isNotNullOrEmptyString()) "No sellers cover this category yet" else "No sellers yet",
                        "Post a request anyway: sellers that join later can still answer it."
                    )
                } else {
                    Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "xl:grid-cols-3", "gap-4", "stagger") }) {
                        state.filteredProviders.forEach { ProviderCard(navigator, it) }
                    }
                }
            }

            // ── Deals ─────────────────────────────────────────────────────────────
            Div {
                SectionTitle("Latest deals", Icons.TAG)
                // Expired deals are hidden: buyers should never see a deal they can no longer use.
                val visible = state.offers.filter { !isExpired(it.endDate) }
                if (visible.isEmpty()) {
                    EmptyState(
                        Icons.TAG,
                        if (state.selectedService.name.isNotNullOrEmptyString()) "No deals in this category" else "No deals right now",
                        "Sellers publish promotions here. Save the ones you like to find them later."
                    )
                } else {
                    Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "xl:grid-cols-3", "gap-4", "stagger") }) {
                        visible.forEach { offer ->
                            OfferCard(navigator = navigator, offer = offer, onSaveToggle = { homeViewModel.onEvent(HomeEvent.ToggleSaveOffer(offer)) })
                        }
                    }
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
fun ProviderCard(navigator: Navigator, provider: ProviderModel) {
    var showCallDialog by remember { mutableStateOf(false) }
    var showAddressDialog by remember { mutableStateOf(false) }
    val canQuote = provider.active && provider.acceptingOrders && provider.user.id != AppState.user?.id

    Div(attrs = {
        classes("h-full")
        style { property("cursor", "pointer") }
        onClick { navigator.push(ProviderDetailScreen(provider.id)) }
    }) {
        Card(classes = "p-5 hover:shadow-neu-md transition-all h-full flex flex-col") {
            Div(attrs = { classes("flex", "items-start", "gap-4", "flex-1") }) {
                Avatar(
                    imageUrl = provider.user.image?.takeIf { it.isNotBlank() }?.let { "${Constants.BASE_URL_USER_IMAGES}/$it" },
                    initials = provider.name.take(1).uppercase(),
                    size = com.wadii.ui.AvatarSize.LG,
                    shape = com.wadii.ui.AvatarShape.RoundedSquare
                )
                Div(attrs = { classes("flex-1", "min-w-0") }) {
                    P(attrs = { classes("font-semibold", "text-heading", "truncate", "text-base") }) { Text(provider.name) }
                    Div(attrs = { classes("flex", "items-center", "gap-3", "mt-1", "text-sm", "text-body-subtle") }) {
                        // No ratings yet is "New", not a discouraging 0.0.
                        if (provider.rate > 0.0) Span(attrs = { classes("inline-flex", "items-center", "gap-1", "text-heading", "font-medium") }) {
                            Icon(Icons.STAR, 14, "text-fg-warning"); Text(provider.rate.to1dp())
                        } else Badge("New", variant = BadgeVariant.Success, pill = true)
                        Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.USERS, 14); Text("${provider.followersCount}") }
                        if (!canQuote && provider.user.id != AppState.user?.id) Badge("Paused", variant = BadgeVariant.Gray, pill = true)
                    }
                    provider.services.takeIf { it.isNotEmpty() }?.let { svcs ->
                        Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-2.5", "items-center") }) {
                            svcs.take(3).forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                            if (svcs.size > 3) Span(attrs = { classes("text-xs", "text-body-subtle") }) { Text("+${svcs.size - 3}") }
                        }
                    }
                }
            }

            Div(attrs = {
                classes("flex", "items-center", "gap-1", "mt-4", "pt-3", "border-t", "border-default")
                onClick { it.stopPropagation() }
            }) {
                // Chat only exists after the customer accepts a response, so the shortcut here is a direct quote request.
                if (canQuote) {
                    ProviderQuickAction(Icons.RECEIPT, "Get a quote") {
                        navigator.push(NewOrderScreen(provider.id, provider.name, provider.services.map { it.id }))
                    }
                }
                ProviderQuickAction(Icons.PHONE, "Call") { showCallDialog = true }
                ProviderQuickAction(Icons.MAP_PIN, "Branches") { showAddressDialog = true }
            }
        }
    }

    Modal(
        open = showCallDialog,
        title = provider.name,
        onDismiss = { showCallDialog = false },
        variant = ModalVariant.PopUp,
        icon = Icons.PHONE
    ) {
        val phone = provider.user.phone
        if (phone.isNotEmpty()) {
            A(href = "tel:$phone", attrs = { classes("text-xl", "font-display", "font-semibold", "text-fg-brand", "hover:underline", "tnum") }) { Text(phone) }
        } else {
            P(attrs = { classes("text-body-subtle") }) { Text("This seller hasn't added a phone number.") }
        }
    }

    Modal(
        open = showAddressDialog,
        title = "${provider.name}: branches",
        onDismiss = { showAddressDialog = false }
    ) {
        if (provider.branches.isEmpty()) {
            P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("This seller hasn't added a branch yet.") }
        } else {
            Div(attrs = { classes("space-y-4") }) {
                provider.branches.forEach { b ->
                    Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                        Div {
                            P(attrs = { classes("font-medium", "text-heading") }) { Text(b.name) }
                            P(attrs = { classes("text-sm", "text-body-subtle", "mt-0.5") }) { Text(b.address) }
                        }
                        Button(attrs = {
                            classes("text-xs", "text-fg-brand", "font-semibold", "hover:underline", "flex-shrink-0", "whitespace-nowrap", "inline-flex", "items-center", "gap-1", "min-h-10")
                            attr("type", "button")
                            style { property("background", "none"); property("border", "none"); property("cursor", "pointer") }
                            onClick { window.open("https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(b.address)}", "_blank", "noopener,noreferrer") }
                        }) { Text("Open in Maps"); Icon(Icons.EXTERNAL, 12) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderQuickAction(icon: String, label: String, onClick: () -> Unit) {
    Button(attrs = {
        classes(
            "flex-1", "inline-flex", "items-center", "justify-center", "gap-1.5",
            "px-2", "min-h-10", "rounded-neu-default", "bg-transparent", "text-body",
            "text-xs", "font-semibold", "hover:bg-surface-secondary", "hover:text-heading", "transition-all"
        )
        attr("type", "button")
        style { property("border", "none"); property("cursor", "pointer") }
        onClick { onClick() }
    }) {
        Icon(icon, 15)
        Span { Text(label) }
    }
}

@Composable
fun OfferCard(
    navigator: Navigator,
    offer: OfferResponse,
    onSaveToggle: ((Boolean) -> Unit)? = null
) {
    Card(classes = "p-5 flex flex-col h-full") {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("flex-1", "min-w-0") }) {
                P(attrs = { classes("font-semibold", "text-heading", "text-base") }) { Text(offer.title) }
                if (offer.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-1") }) { Text(offer.description) }
            }
            if (onSaveToggle != null) {
                Button(attrs = {
                    classes(*classNames(
                        "icon-btn", "flex-shrink-0",
                        if (offer.saved) "text-fg-brand bg-brand-softer" else null
                    ))
                    attr("type", "button")
                    attr("aria-pressed", offer.saved.toString())
                    attr("aria-label", if (offer.saved) "Remove from saved deals" else "Save this deal")
                    onClick { onSaveToggle(offer.saved) }
                }) { Icon(Icons.BOOKMARK, 18, strokeWidth = if (offer.saved) 2.6 else 2.0) }
            }
        }
        if (offer.services.isNotEmpty()) {
            Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3") }) {
                offer.services.take(3).forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
            }
        }
        Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2", "mt-4", "pt-3", "border-t", "border-default", "text-xs", "text-body-subtle") }) {
            Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 13); Text("Until ${offer.endDate.take(10)}") }
            offer.provider.takeIf { it.id != 0L }?.let { p ->
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "inline-flex", "items-center", "gap-1", "min-h-8")
                    attr("type", "button")
                    style { property("background", "none"); property("border", "none"); property("cursor", "pointer") }
                    onClick { navigator.push(ProviderDetailScreen(p.id)) }
                }) { Text(p.name); Icon(Icons.CHEVRON_RIGHT, 12) }
            }
        }
    }
}
