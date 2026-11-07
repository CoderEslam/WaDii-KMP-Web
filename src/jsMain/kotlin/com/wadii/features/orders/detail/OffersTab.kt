package com.wadii.features.orders.detail

import com.wadii.core.i18n.trCount
import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.expiryLabel
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.isPast
import com.wadii.core.network.ApiConfig
import com.wadii.domain.orders.Offer
import com.wadii.domain.orders.OfferSort
import com.wadii.domain.orders.OfferStatus
import com.wadii.domain.orders.Order
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.ui.*
import org.jetbrains.compose.web.dom.*

/** Offers on the order (customer, read-only for admins): sort chips, cards with the server's price breakdown. */
@Composable
internal fun OffersTab(order: Order, s: OrderDetailState, now: Double, on: (OrderDetailEvent) -> Unit) {
    val customer = order.relation == OrderRelation.CUSTOMER
    Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2", "mb-4"); attr("role", "group"); attr("aria-label", tr("Sort offers")) }) {
        Span(attrs = { classes("text-sm", "text-body-subtle", "me-1") }) { Text(tr("Sort by")) }
        OfferSort.entries.forEach { sort -> Chip(sort.label, active = s.offerSort == sort) { on(OrderDetailEvent.SortOffers(sort)) } }
    }
    if (customer && order.status.isOpenForOffers) {
        P(attrs = { classes("text-sm", "text-body", "mb-4") }) {
            Text(tr("Pending offers are listed first. Accepting one declines the others automatically and opens payment for its price. Declined, expired and withdrawn offers stay here as history."))
        }
    }
    PagedList(
        paged = s.offers,
        emptyIcon = Icons.INBOX,
        emptyTitle = when {
            order.status == OrderStatus.MATCHING || order.status == OrderStatus.CREATED -> tr("No offers yet: we're still finding providers for this order.")
            order.status.isOpenForOffers -> tr("No offers yet. Invited providers can send one until the deadline.")
            else -> tr("This order received no offers.")
        },
        emptyHint = if (order.status.isOpenForOffers) tr("You'll get a notification when an offer arrives.") else null,
        onRetry = { on(OrderDetailEvent.Refresh) },
        onLoadMore = { on(OrderDetailEvent.MoreOffers) },
        containerClasses = "grid grid-cols-1 xl:grid-cols-2 gap-4",
        key = { it.id }
    ) { offer -> OfferCard(order, offer, now, customer, s.busy, on) }
}

@Composable
private fun OfferCard(order: Order, offer: Offer, now: Double, customer: Boolean, busy: Boolean, on: (OrderDetailEvent) -> Unit) {
    val expired = offer.status == OfferStatus.PENDING && isPast(offer.expiresAt, now)
    val live = offer.status == OfferStatus.PENDING && !expired
    val accepted = offer.status == OfferStatus.ACCEPTED
    val cardClasses = when {
        accepted -> "p-4 md:p-5 border-success-subtle"
        live -> "p-4 md:p-5"
        else -> "p-4 md:p-5 opacity-80"
    }
    Card(classes = cardClasses) {
        // Provider + status
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("flex", "items-center", "gap-3", "min-w-0") }) {
                Avatar(ApiConfig.publicFile(offer.provider.image), initials = offer.provider.name.take(2).uppercase(), size = AvatarSize.LG, shape = AvatarShape.RoundedSquare)
                Div(attrs = { classes("min-w-0") }) {
                    P(attrs = { classes("font-semibold", "text-heading", "inline-flex", "items-center", "gap-1", "break-words") }) {
                        Text(offer.provider.name)
                        if (offer.provider.verified) Icon(Icons.BADGE_CHECK, 15, "text-fg-brand", label = tr("Verified provider"))
                    }
                    P(attrs = { classes("text-xs", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) {
                        Icon(Icons.STAR, 12, "text-fg-warning")
                        Text(if (offer.provider.ratingCount > 0) "${oneDecimal(offer.provider.ratingAvg)} (${trCount(offer.provider.ratingCount, "{0} rating", "{0} ratings")})" else tr("No ratings yet"))
                        if (offer.provider.verified) Text(" · " + tr("Verified"))
                    }
                }
            }
            StatusPill(if (expired) tr("Expired") else offer.status.label, if (expired) OfferStatus.EXPIRED.tone else offer.status.tone)
        }

        // Price
        Div(attrs = { classes("mt-4", "flex", "items-baseline", "justify-between", "gap-3") }) {
            Span(attrs = { classes("text-sm", "text-body") }) { Text(tr("Total price")) }
            Span(attrs = { classes("font-display", "text-2xl", "font-bold", "text-heading", "tnum") }) { Text(formatMoney(offer.price, offer.currency)) }
        }
        Div(attrs = { classes("mt-1", "border-t", "border-default", "pt-2") }) {
            offer.laborCost?.let { KeyValue(tr("Labor"), formatMoney(it, offer.currency)) }
            offer.partsCost?.let { KeyValue(tr("Parts"), formatMoney(it, offer.currency)) }
            offer.discount?.takeIf { it > 0.0 }?.let { KeyValue(tr("Discount"), "-" + formatMoney(it, offer.currency), tone = Tone.Success) }
            if (offer.partPrices.isNotEmpty()) {
                var open by remember(offer.id) { mutableStateOf(false) }
                Button(attrs = {
                    classes("text-sm", "text-fg-brand", "py-1", "inline-flex", "items-center", "gap-1", "bg-transparent")
                    attr("type", "button")
                    attr("aria-expanded", open.toString())
                    onClick { open = !open }
                }) {
                    Icon(if (open) Icons.CHEVRON_UP else Icons.CHEVRON_DOWN, 14)
                    Text(tr("Price per part ({0})", offer.partPrices.size))
                }
                if (open) Div(attrs = { classes("ps-3") }) { offer.partPrices.forEach { KeyValue(it.name, formatMoney(it.price, offer.currency)) } }
            }
        }

        // Facts
        Div(attrs = { classes("mt-3", "grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
            offer.estimatedDurationMinutes?.let { InfoRow(tr("Estimated time"), durationLabel(it), Icons.TIMER) }
            offer.branch?.let { b ->
                InfoRow(tr("Branch"), listOfNotNull(b.name, b.address, b.distanceKm?.let { tr("{0} km away", formatKm(it)) }).joinToString(" · "), Icons.MAP_PIN)
            }
            offer.proposedAppointmentAt?.let { InfoRow(tr("Proposed appointment"), formatDateTime(it), Icons.CALENDAR) }
            when {
                live -> InfoRow(tr("Offer validity"), expiryLabel(offer.expiresAt, now).ifBlank { tr("No expiry given") }, Icons.HOURGLASS)
                offer.statusChangedAt != null -> InfoRow(
                    if (expired) tr("Expired on") else when (offer.status) {
                        OfferStatus.ACCEPTED -> tr("Accepted on")
                        OfferStatus.DECLINED -> tr("Declined on")
                        OfferStatus.EXPIRED -> tr("Expired on")
                        OfferStatus.CANCELED -> tr("Withdrawn on")
                        else -> tr("Updated on")
                    }, formatDateTime(if (expired) offer.expiresAt else offer.statusChangedAt), Icons.CLOCK)
            }
        }
        if (offer.description.isNotBlank()) {
            P(attrs = { classes("mt-3", "text-sm", "text-heading", "whitespace-pre-line", "break-words") }) { Text(offer.description) }
        }

        // Actions (customer only, server decides on submit)
        if (customer && offer.status == OfferStatus.PENDING) {
            val canAccept = live && order.status.acceptsOffers
            Div(attrs = { classes("mt-4", "flex", "flex-wrap", "gap-2", "justify-end") }) {
                GhostButton(tr("Decline"), disabled = busy || !order.status.acceptsOffers) { on(OrderDetailEvent.Open(OrderDialog.Decline(offer))) }
                SuccessButton(tr("Accept offer"), icon = Icons.CHECK, disabled = busy || !canAccept) { on(OrderDetailEvent.Open(OrderDialog.Accept(offer))) }
            }
            if (expired) P(attrs = { classes("mt-2", "text-xs", "text-body-subtle", "text-end") }) { Text(tr("This offer expired and can't be accepted.")) }
        }
    }
}

internal fun oneDecimal(v: Double): String {
    val r = kotlin.math.round(v * 10) / 10
    return if (r == kotlin.math.floor(r)) "${r.toInt()}.0" else r.toString()
}

internal fun durationLabel(minutes: Int): String {
    val d = minutes / (60 * 24)
    val h = (minutes % (60 * 24)) / 60
    val m = minutes % 60
    return listOfNotNull(d.takeIf { it > 0 }?.let { tr("{0} d", it) }, h.takeIf { it > 0 }?.let { tr("{0} h", it) }, m.takeIf { it > 0 }?.let { tr("{0} min", it) })
        .joinToString(" ").ifBlank { tr("{0} min", 0) }
}
