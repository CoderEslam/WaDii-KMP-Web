package com.wadii.features.customer.providers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.i18n.tr
import com.wadii.core.i18n.trCount
import com.wadii.core.session.AppMode
import com.wadii.core.session.AppModeState
import com.wadii.core.timeAgo
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.providers.PublicProvider
import com.wadii.domain.shared.Rating
import com.wadii.features.customer.requests.CreateRequestScreen
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.PrimaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.Stars
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** Public provider card (API_V1 §5): profile, branches and visible ratings; customers can request from it directly. */
data class PublicProviderScreen(val providerId: Long) : Screen {
    override val key: ScreenKey get() = "PublicProviderScreen-$providerId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<PublicProviderViewModel> { parametersOf(providerId) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val provider = state.provider.getSuccessDataOrNull()

        Page(provider?.businessName ?: tr("Provider"), back = true, actions = {
            if (provider != null && AppModeState.mode == AppMode.CUSTOMER) {
                PrimaryButton(tr("Request from this provider"), icon = Icons.SEND) {
                    navigator.push(CreateRequestScreen(providerId = provider.id, providerName = provider.businessName))
                }
            }
        }) {
            StateView(state.provider, onRetry = { vm.onEvent(PublicProviderEvent.Refresh) }) { p ->
                ProviderCard(p)
                Sheet(tr("Branches")) {
                    if (p.branches.isEmpty()) P(attrs = { cls("muted") }) { Text(tr("No branches listed yet.")) }
                    else TicketList {
                        p.branches.forEach { b ->
                            Ticket(Tone.INFO) {
                                Div(attrs = { cls("stack-sm") }) {
                                    Span(attrs = { cls("ticket-title") }) { Text(b.name) }
                                    Span(attrs = { cls("small", "muted", "row-tight") }) {
                                        Icon(Icons.MAP_PIN, 14)
                                        Text(listOf(b.address, Catalog.areaName(b.areaId)).filter { it.isNotBlank() }.joinToString(" · "))
                                    }
                                    b.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                                        A(href = "tel:$phone", attrs = { cls("small", "row-tight"); attr("aria-label", tr("Call {0}", b.name)) }) {
                                            Icon(Icons.PHONE, 14); Span(attrs = { cls("num") }) { Text(phone) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Sheet(tr("Ratings")) {
                    PagedView(state.ratings, onRetry = { vm.onEvent(PublicProviderEvent.RetryRatings) }, onMore = { vm.onEvent(PublicProviderEvent.MoreRatings) },
                        empty = { EmptyState(tr("No ratings yet"), tr("Ratings appear here after customers finish an order."), Icons.STAR) }) { ratings ->
                        TicketList { ratings.forEach { RatingRow(it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderCard(p: PublicProvider) {
    Sheet {
        Div(attrs = { cls("stack") }) {
            Div(attrs = { cls("row") }) {
                Stars(p.ratingAverage, p.ratingCount)
                Span(attrs = { cls("small", "muted") }) { Text(trCount(p.completedOrders, "{0} completed order", "{0} completed orders")) }
            }
            p.description?.takeIf { it.isNotBlank() }?.let { P(attrs = { cls("prose") }) { Text(it) } }
            if (p.categories.isNotEmpty()) {
                Div(attrs = { cls("row-tight"); attr("role", "list"); attr("aria-label", tr("Services")) }) {
                    p.categories.forEach { c -> Span(attrs = { attr("role", "listitem") }) { Tag(c.name, Tone.INFO) } }
                }
            }
            KeyValues(listOf(
                tr("Area") to Catalog.areaName(p.areaId),
                tr("Member since") to formatDate(p.memberSince)
            ))
        }
    }
}

@Composable
private fun RatingRow(r: Rating) {
    val tone = when {
        r.stars >= 4 -> Tone.OK
        r.stars <= 2 -> Tone.BAD
        else -> Tone.WARN
    }
    Ticket(tone) {
        Div(attrs = { cls("stack-sm") }) {
            Div(attrs = { cls("row-between") }) {
                Span(attrs = { cls("row-tight"); attr("aria-label", tr("{0} of 5", r.stars)) }) {
                    Span(attrs = { cls("stars"); attr("aria-hidden", "true") }) { Text("★".repeat(r.stars.coerceIn(0, 5))) }
                    Span(attrs = { cls("strong", "num"); attr("aria-hidden", "true") }) { Text(r.stars.toString()) }
                }
                Span(attrs = { cls("tiny", "muted") }) { Text(timeAgo(r.createdAt)) }
            }
            r.comment?.takeIf { it.isNotBlank() }?.let { P(attrs = { cls("prose") }) { Text(it) } }
            if (r.customerName.isNotBlank()) Span(attrs = { cls("small", "muted") }) { Text(r.customerName) }
        }
    }
}
