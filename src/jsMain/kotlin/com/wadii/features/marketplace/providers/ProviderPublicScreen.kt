package com.wadii.features.marketplace.providers

import com.wadii.core.i18n.trCount
import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.GhostButton
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.network.ApiConfig
import com.wadii.core.timeAgo
import com.wadii.domain.marketplace.Branch
import com.wadii.domain.marketplace.MarketplaceRules
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.domain.shared.Policy
import com.wadii.domain.shared.PolicySource
import com.wadii.features.marketplace.components.CARD_GRID
import com.wadii.features.marketplace.components.OfferCard
import com.wadii.features.marketplace.components.RatingLine
import com.wadii.features.marketplace.components.Stars
import com.wadii.features.marketplace.components.VerifiedMark
import com.wadii.features.orders.create.CreateOrderScreen
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarShape
import com.wadii.ui.AvatarSize
import com.wadii.ui.BackButton
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.EmptyState
import com.wadii.ui.ErrorPanel
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PagedList
import com.wadii.ui.PrimaryButton
import com.wadii.ui.Reveal
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SectionTitle
import com.wadii.ui.StateView
import com.wadii.ui.StatusPill
import com.wadii.ui.Tone
import com.wadii.ui.classNames
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H1
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** A provider's public page: profile, branches and hours, policies, offers and reviews. */
class ProviderPublicScreen(val providerId: Long) : Screen {
    override val key: ScreenKey = "ProviderPublic-$providerId"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<ProviderPublicViewModel> { parametersOf(providerId) }
        val state by vm.state.collectAsState()
        var ratingToDelete by remember { mutableStateOf<Long?>(null) }

        ConfirmDialog(
            open = ratingToDelete != null,
            title = tr("Delete this review?"),
            body = tr("It's removed from the provider's page and their average is recalculated."),
            confirmLabel = tr("Delete review"), danger = true,
            onConfirm = { ratingToDelete?.let { vm.onEvent(ProviderPublicEvent.DeleteRating(it)) }; ratingToDelete = null },
            onDismiss = { ratingToDelete = null }
        )
        Div(attrs = { classes("mb-4") }) { BackButton(tr("Back")) { navigator.pop() } }

        StateView(state.provider, onRetry = { vm.onEvent(ProviderPublicEvent.Retry) }, skeleton = { LoadingSkeletons(4, "h-40") }) { p ->
            val own = MarketplaceRules.isOwnProfile(p.id)
            Reveal(classes = "space-y-8") {
                Header(p, own, state.following, state.followBusy,
                    onFollow = { vm.onEvent(ProviderPublicEvent.ToggleFollow) },
                    onQuote = { navigator.push(CreateOrderScreen(providerId = p.id, providerName = p.name)) })

                if (p.description.isNotBlank() || p.services.isNotEmpty()) {
                    Div {
                        SectionTitle(tr("About"), Icons.INFO)
                        Card(classes = "p-5 space-y-4") {
                            if (p.description.isNotBlank()) P(attrs = { classes("text-body", "whitespace-pre-line", "break-words") }) { Text(p.description) }
                            if (p.services.isNotEmpty()) {
                                Div {
                                    P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-2") }) { Text(tr("Services")) }
                                    Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) {
                                        p.services.forEach { Badge(it.name, variant = BadgeVariant.Alternative, pill = true) }
                                    }
                                }
                            }
                            val links = p.links.mapNotNull { MarketplaceRules.safeLink(it) }
                            if (links.isNotEmpty()) {
                                Div {
                                    P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-2") }) { Text(tr("Links")) }
                                    Div(attrs = { classes("flex", "flex-col", "gap-1.5") }) {
                                        links.forEach { url ->
                                            A(href = url, attrs = {
                                                attr("target", "_blank"); attr("rel", "noopener noreferrer")
                                                classes("inline-flex", "items-center", "gap-1.5", "text-fg-brand", "font-medium", "text-sm", "break-all", "hover:underline")
                                            }) { Icon(Icons.LINK, 14); Text(url.removePrefix("https://").removePrefix("http://")) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Div {
                    SectionTitle(tr("Branches"), Icons.MAP_PIN)
                    if (p.branches.isEmpty()) {
                        EmptyState(Icons.MAP_PIN, tr("No branch listed"), tr("Ask about the location in the order chat once you accept an offer."))
                    } else {
                        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) { p.branches.forEach { BranchCard(it) } }
                    }
                }

                Div {
                    SectionTitle(tr("Policies"), Icons.SHIELD)
                    P(attrs = { classes("text-sm", "text-body-subtle", "mb-3") }) {
                        Text(tr("These terms apply to orders with this provider. The version in force when you accept an offer is kept with the order."))
                    }
                    StateView(state.policies, onRetry = { vm.onEvent(ProviderPublicEvent.RetryPolicies) }, skeleton = { LoadingSkeletons(2, "h-20") }) { list ->
                        if (list.isEmpty()) EmptyState(Icons.SHIELD, tr("No policies published"), tr("Platform rules still apply to every order."))
                        else Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-3") }) { list.forEach { PolicyCard(it) } }
                    }
                }

                Div {
                    SectionTitle(tr("Offers"), Icons.TAG)
                    PagedList(
                        paged = state.offers, emptyIcon = Icons.TAG, emptyTitle = tr("No offers from this provider"),
                        emptyHint = if (own) tr("Publish promotions from your business workspace.") else tr("Follow this provider to find them again when they publish one."),
                        onRetry = { vm.onEvent(ProviderPublicEvent.MoreOffers) }, onLoadMore = { vm.onEvent(ProviderPublicEvent.MoreOffers) },
                        containerClasses = CARD_GRID, key = { it.id }
                    ) { offer ->
                        // An ended offer can't be used, so it can't be saved either (unsaving stays possible).
                        val canToggle = !own && MarketplaceRules.canOrder() && (offer.saved || !MarketplaceRules.ended(offer))
                        OfferCard(offer, busy = offer.id in state.savingOfferIds,
                            onToggleSave = if (canToggle) ({ vm.onEvent(ProviderPublicEvent.ToggleSave(offer)) }) else null,
                            onOpenProvider = null)
                    }
                }

                Div {
                    SectionTitle(tr("Reviews"), Icons.STAR) { RatingLine(p.ratingAvg, p.ratingCount) }
                    PagedList(
                        paged = state.ratings, emptyIcon = Icons.STAR, emptyTitle = tr("No reviews yet"),
                        emptyHint = tr("Customers can review a provider after a completed order."),
                        onRetry = { vm.onEvent(ProviderPublicEvent.MoreRatings) }, onLoadMore = { vm.onEvent(ProviderPublicEvent.MoreRatings) },
                        key = { it.id }
                    ) { r ->
                        Card(classes = "p-4") {
                            Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3") }) {
                                Stars(r.score)
                                Div(attrs = { classes("flex", "items-center", "gap-2") }) {
                                    Span(attrs = { classes("text-xs", "text-body-subtle") }) { Text(timeAgo(r.createdAt)) }
                                    if (PermissionManager.can(Permission.MODERATE_RATINGS)) GhostButton(tr("Delete"), icon = Icons.TRASH) { ratingToDelete = r.id }
                                }
                            }
                            if (r.comment.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-2", "whitespace-pre-line", "break-words") }) { Text(r.comment) }
                            if (r.updatedAt != null && r.updatedAt != r.createdAt) P(attrs = { classes("text-xs", "text-body-subtle", "mt-1") }) { Text(tr("Edited")) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    p: PublicProvider,
    own: Boolean,
    following: Boolean?,
    followBusy: Boolean,
    onFollow: () -> Unit,
    onQuote: () -> Unit
) {
    Card(classes = "overflow-hidden") {
        val bg = ApiConfig.publicFile(p.backgroundImage)
        Div(attrs = {
            classes("h-32", "md:h-44", "bg-brand-softer")
            if (bg != null) style {
                property("background-image", "url(\"${bg.replace("\"", "%22")}\")")
                property("background-size", "cover"); property("background-position", "center")
            }
            attr("aria-hidden", "true")
        })
        Div(attrs = { classes("px-5", "pb-5", "md:px-7") }) {
            Div(attrs = { classes("flex", "flex-wrap", "items-end", "justify-between", "gap-4") }) {
                Div(attrs = { classes("flex", "items-end", "gap-4", "min-w-0") }) {
                    Div(attrs = { classes("-mt-8") }) { Avatar(ApiConfig.publicFile(p.image), p.initials, AvatarSize.XXL, AvatarShape.RoundedSquare, bordered = true) }
                    Div(attrs = { classes("min-w-0", "pt-3") }) {
                        H1(attrs = { classes("text-2xl", "md:text-3xl", "text-heading", "break-words") }) { Text(p.name) }
                    }
                }
                Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2", "pt-3") }) {
                    if (!own && MarketplaceRules.canOrder()) {
                        val isFollowing = following == true
                        SecondaryButton(
                            if (isFollowing) tr("Following") else tr("Follow"),
                            loading = followBusy, icon = if (isFollowing) Icons.CHECK else Icons.HEART
                        ) { onFollow() }
                    }
                    if (MarketplaceRules.canRequestQuote(p)) PrimaryButton(tr("Request a quote from {0}", p.name), icon = Icons.RECEIPT) { onQuote() }
                }
            }
            Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-3", "mt-3", "text-sm", "text-body-subtle") }) {
                if (p.verified) VerifiedMark()
                RatingLine(p.ratingAvg, p.ratingCount)
                Span(attrs = { classes("inline-flex", "items-center", "gap-1", "tnum") }) {
                    Icon(Icons.USERS, 14); Text(trCount(p.followersCount, "{0} follower", "{0} followers"))
                }
                if (p.acceptingOrders) StatusPill(tr("Taking orders"), Tone.Success) else StatusPill(tr("Not taking orders"), Tone.Neutral)
            }
            when {
                own -> Div(attrs = { classes("mt-4") }) { Alert(AlertVariant.Brand, tr("This is how customers see your profile. You can't follow or order from yourself.")) }
                !p.acceptingOrders && MarketplaceRules.canOrder() -> Div(attrs = { classes("mt-4") }) {
                    Alert(AlertVariant.Warning, tr("This provider isn't taking orders right now. You can still follow them or post a general request."))
                }
            }
        }
    }
}

@Composable
private fun BranchCard(b: Branch) {
    Card(classes = "p-5") {
        P(attrs = { classes("font-semibold", "text-heading") }) { Text(b.name.ifBlank { tr("Branch") }) }
        if (b.address.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-1", "break-words") }) { Text(b.address) }
        Div(attrs = { classes("flex", "flex-wrap", "gap-x-4", "gap-y-1", "mt-2", "text-sm") }) {
            b.phone?.let { phone ->
                A(href = "tel:${phone.filter { it.isDigit() || it == '+' }}", attrs = { classes("inline-flex", "items-center", "gap-1", "text-fg-brand", "font-medium", "min-h-8") }) {
                    Icon(Icons.PHONE, 14); Text(phone)
                }
            }
            if (b.latitude != null && b.longitude != null) {
                A(href = "https://www.google.com/maps/search/?api=1&query=${b.latitude},${b.longitude}", attrs = {
                    attr("target", "_blank"); attr("rel", "noopener noreferrer")
                    classes("inline-flex", "items-center", "gap-1", "text-fg-brand", "font-medium", "min-h-8")
                }) { Icon(Icons.EXTERNAL, 14); Text(tr("Open in maps")) }
            }
        }
        Div(attrs = { classes("mt-3", "pt-3", "border-t", "border-default") }) {
            val week = MarketplaceRules.weekly(b)
            if (week.isEmpty()) {
                P(attrs = { classes("text-sm", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.CLOCK, 14); Text(tr("Schedule unknown")) }
            } else {
                Div(attrs = { classes("space-y-0.5") }) {
                    week.forEach { (day, hours) ->
                        Div(attrs = { classes("flex", "justify-between", "gap-3", "text-sm") }) {
                            Span(attrs = { classes("text-body") }) { Text(day) }
                            Span(attrs = { classes(*classNames("tnum", if (hours == null) "text-body-subtle" else "text-heading")) }) { Text(hours ?: tr("Closed")) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PolicyCard(policy: Policy) {
    Card(classes = "p-4") {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0") }) {
                P(attrs = { classes("font-semibold", "text-heading") }) { Text(policy.type.label) }
                if (policy.type.describes.isNotBlank()) P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(policy.type.describes) }
            }
            when (policy.source) {
                PolicySource.PROVIDER -> Badge(policy.versionNo?.let { tr("Provider policy v{0}", it) } ?: tr("Provider policy"), variant = BadgeVariant.Brand, pill = true)
                PolicySource.PLATFORM -> Badge(tr("Platform default"), variant = BadgeVariant.Gray, pill = true)
                PolicySource.UNKNOWN -> {}
            }
        }
        val numbers = policy.numbers
        if (numbers.isNotBlank()) P(attrs = { classes("text-sm", "font-medium", "text-heading", "mt-2") }) { Text(numbers.replaceFirstChar { it.uppercase() }) }
        if (policy.terms.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-1", "whitespace-pre-line", "break-words") }) { Text(policy.terms) }
    }
}
