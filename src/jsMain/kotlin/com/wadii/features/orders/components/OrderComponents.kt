package com.wadii.features.orders.components

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import com.wadii.core.expiryLabel
import com.wadii.core.formatDate
import com.wadii.core.timeAgo
import com.wadii.domain.orders.Order
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.ui.*
import org.jetbrains.compose.web.dom.*

/** One status filter chip of the order lists. Empty [statuses] = every order. [label] is the English key (drawn with `tr`). */
data class StatusFilter(val label: String, val statuses: Set<OrderStatus>) {
    companion object {
        val all = listOf(
            StatusFilter("All", emptySet()),
            StatusFilter("Open", setOf(OrderStatus.CREATED, OrderStatus.MATCHING, OrderStatus.QUOTING, OrderStatus.RESPONSES_AVAILABLE)),
            StatusFilter("Accepted", setOf(OrderStatus.ACCEPTED)),
            StatusFilter("In progress", setOf(OrderStatus.IN_PROGRESS)),
            StatusFilter("Completed", setOf(OrderStatus.COMPLETED)),
            StatusFilter("Canceled", setOf(OrderStatus.CANCELED)),
            StatusFilter("Expired", setOf(OrderStatus.EXPIRED))
        )
    }
}

@Composable
fun StatusFilterChips(selected: StatusFilter, onSelect: (StatusFilter) -> Unit) {
    Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mb-5"); attr("role", "group"); attr("aria-label", tr("Filter by status")) }) {
        StatusFilter.all.forEach { f -> Chip(tr(f.label), active = f == selected) { onSelect(f) } }
    }
}

/** What the person looking at a list row should know next, from server status only. */
fun Order.nextStepHint(now: Double): String? {
    val customerSide = relation == OrderRelation.CUSTOMER
    val closes = expiryLabel(responseDeadline, now, "Offers close in {0}")
    return when (status) {
        OrderStatus.CREATED, OrderStatus.MATCHING -> tr("Looking for providers who offer every service. {0}", closes)
        OrderStatus.QUOTING -> tr("Providers invited, waiting for offers. {0}", closes)
        OrderStatus.RESPONSES_AVAILABLE -> if (customerSide) tr("Offers received. Compare and accept one. {0}", closes) else tr("Offers received.")
        OrderStatus.ACCEPTED -> if (customerSide) tr("Offer accepted. Pay and agree on the appointment.") else tr("Offer accepted.")
        OrderStatus.IN_PROGRESS -> if (providerMarkedDone) (if (customerSide) tr("The provider marked the work done. Please confirm.") else tr("Waiting for the customer to confirm.")) else tr("Work in progress.")
        OrderStatus.COMPLETED -> if (customerSide) tr("Completed. You can rate the provider.") else tr("Completed.")
        else -> null
    }?.trim()
}

/** A row of the order lists (customer and admin). */
@Composable
fun OrderRowCard(order: Order, now: Double, onOpen: () -> Unit) {
    Button(attrs = {
        classes(*classNames("w-full text-start bg-surface border border-default rounded-neu-base shadow-neu-xs p-4 hover:shadow-neu-md transition-shadow card-lift"))
        attr("type", "button")
        attr("aria-label", tr("Open order #{0}", order.id))
        onClick { onOpen() }
    }) {
        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0", "flex", "items-start", "gap-3") }) {
                IconShape(Icons.CAR, IconShapeSize.MD, IconShapeVariant.Gray, IconShapeShape.RoundedSquare)
                Div(attrs = { classes("min-w-0") }) {
                    P(attrs = { classes("text-xs", "text-body-subtle", "tnum") }) { Text(tr("Order #{0}", order.id)) }
                    P(attrs = { classes("font-semibold", "text-heading", "break-words") }) { Text(order.carLabel.ifBlank { tr("Car not described") }) }
                    if (order.services.isNotEmpty()) {
                        P(attrs = { classes("text-sm", "text-body", "mt-0.5", "break-words") }) { Text(order.services.joinToString(", ") { it.name }) }
                    }
                }
            }
            StatusPill(order.status.label, order.status.tone)
        }
        Div(attrs = { classes("mt-3", "flex", "flex-wrap", "items-center", "justify-between", "gap-2", "text-xs", "text-body-subtle") }) {
            Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) {
                Icon(Icons.CALENDAR, 14)
                Text(order.requestedDate?.let { tr("For {0}", formatDate(it)) } ?: tr("No date"))
            }
            order.lastChangeAt?.let { Span { Text(tr("Updated {0}", timeAgo(it, now))) } }
        }
        order.nextStepHint(now)?.let {
            P(attrs = { classes("mt-2", "text-sm", "text-body") }) { Text(it) }
        }
    }
}

/** A titled block of the order screen. */
@Composable
fun OrderSection(title: String, icon: String? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Card(classes = "p-4 md:p-5") {
        SectionTitle(title, icon, trailing)
        content()
    }
}

/** Server field errors (`RequestState.Error.details`) under a form, for fields the form doesn't show itself. */
@Composable
fun FieldDetails(details: Map<String, String>, shownFields: Set<String>) {
    val rest = details.filterKeys { it !in shownFields }
    if (rest.isEmpty()) return
    Ul(attrs = { classes("text-sm", "text-fg-danger", "list-disc", "ps-5", "space-y-1") }) {
        rest.forEach { (k, v) -> Li { Text("$k: $v") } }
    }
}
