package com.wadii.screens.orders.list

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.model.order.CancelReason
import com.wadii.domain.model.order.OrderModel
import com.wadii.screens.orders.OrderProgress
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.StageBadge
import com.wadii.screens.orders.acceptedResponse
import com.wadii.screens.orders.canCancel
import com.wadii.screens.orders.canDelete
import com.wadii.screens.orders.canEdit
import com.wadii.screens.orders.detail.OrderDetailScreen
import com.wadii.screens.orders.edit.EditOrderScreen
import com.wadii.screens.orders.isPending
import com.wadii.screens.orders.newestFirst
import com.wadii.screens.orders.new.NewOrderScreen
import com.wadii.screens.orders.stage
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.DangerButton
import com.wadii.ui.EmptyState
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.Modal
import com.wadii.ui.ModalVariant
import com.wadii.ui.PageHeader
import com.wadii.ui.RadioGroup
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Spinner
import com.wadii.utils.formatPrice
import org.jetbrains.compose.web.dom.*

private enum class OrdersFilter(val label: String, val stages: Set<OrderStage>?) {
    All("All", null),
    Open("Awaiting proposals", setOf(OrderStage.Waiting, OrderStage.HasProposals)),
    Active("In progress", setOf(OrderStage.Accepted, OrderStage.InProgress)),
    Done("Completed", setOf(OrderStage.Completed)),
    Cancelled("Cancelled", setOf(OrderStage.Cancelled))
}

class OrdersScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<OrdersViewModel>()
        val state by model.state.collectAsState()
        var filter by remember { mutableStateOf(OrdersFilter.All) }

        Div(attrs = { classes("space-y-6") }) {
            PageHeader("My orders", "New request", actionIcon = Icons.PLUS, subtitle = "Every request you posted and where it stands.") {
                navigator.push(NewOrderScreen())
            }

            when {
                state.isLoading -> LoadingSkeletons(4, "h-36")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                state.orders.isEmpty() -> EmptyState(
                    Icons.PACKAGE, "No orders yet",
                    "Tell sellers which part or service you need and they'll send you prices.",
                    actionLabel = "Create your first request"
                ) { navigator.push(NewOrderScreen()) }
                else -> {
                    val all = state.orders.newestFirst()
                    val needsAttention = all.count { it.stage() == OrderStage.HasProposals }
                    if (needsAttention > 0) {
                        Alert(
                            variant = AlertVariant.Brand,
                            heading = if (needsAttention == 1) "One order has proposals waiting" else "$needsAttention orders have proposals waiting",
                            body = "Open them to compare prices and accept a seller."
                        )
                    }
                    Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                        OrdersFilter.entries.forEach { f ->
                            val stages = f.stages
                            val n = if (stages == null) all.size else all.count { it.stage() in stages }
                            if (f == OrdersFilter.All || n > 0) Chip(f.label, active = f == filter, count = n) { filter = f }
                        }
                    }
                    val stages = filter.stages
                    val visible = if (stages == null) all else all.filter { it.stage() in stages }
                    if (visible.isEmpty()) {
                        EmptyState(Icons.FILTER, "Nothing in this view", "Pick another filter.")
                    } else {
                        Div(attrs = { classes("space-y-3", "stagger") }) {
                            visible.forEach { order -> OrderRow(order, model, navigator) }
                        }
                    }
                }
            }
        }

        Modal(
            open = state.deletingOrder != null,
            title = "Delete order #${state.deletingOrder?.id ?: 0}?",
            onDismiss = { model.onEvent(OrdersEvent.DismissDelete) },
            variant = ModalVariant.Form,
            footer = {
                SecondaryButton("Keep it", disabled = state.isDeleting) { model.onEvent(OrdersEvent.DismissDelete) }
                DangerButton("Delete", loading = state.isDeleting, icon = Icons.TRASH, onClick = { model.onEvent(OrdersEvent.ConfirmDelete) })
            }
        ) {
            P(attrs = { classes("text-sm", "text-body") }) { Text("This removes the request for good. It can't be undone.") }
        }

        Modal(
            open = state.cancelingOrder != null,
            title = "Cancel order #${state.cancelingOrder?.id ?: 0}?",
            onDismiss = { model.onEvent(OrdersEvent.DismissCancelDialog) },
            variant = ModalVariant.Form,
            footer = {
                SecondaryButton("Keep order", disabled = state.isCancelling) { model.onEvent(OrdersEvent.DismissCancelDialog) }
                DangerButton("Cancel order", loading = state.isCancelling, disabled = state.selectedReasonId == null, onClick = { model.onEvent(OrdersEvent.ConfirmCancel) })
            }
        ) {
            when {
                state.loadingCancelReasons -> Div(attrs = { classes("flex", "justify-center", "py-4") }) { Spinner() }
                state.cancelReasons.isEmpty() -> P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("No cancellation reasons are set up yet.") }
                else -> {
                    P(attrs = { classes("text-sm", "text-body", "mb-3") }) { Text("Sellers who replied will be told. Why are you cancelling?") }
                    RadioGroup(
                        name = "cancel-reason",
                        options = state.cancelReasons,
                        selected = state.cancelReasons.find { it.id == state.selectedReasonId } ?: CancelReason(),
                        itemLabel = { it.reason }
                    ) { model.onEvent(OrdersEvent.SelectCancelReason(it.id)) }
                }
            }
        }
    }
}

@Composable
private fun OrderRow(order: OrderModel, model: OrdersViewModel, navigator: cafe.adriel.voyager.navigator.Navigator) {
    val stage = order.stage()
    val pendingProposals = order.responses.count { it.isPending }
    val winner = order.acceptedResponse
    Div(attrs = {
        style { property("cursor", "pointer") }
        onClick { navigator.push(OrderDetailScreen(order.id)) }
    }) {
        Card(classes = "p-5 hover:shadow-neu-md transition-all") {
            Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                Div(attrs = { classes("min-w-0") }) {
                    Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                        Span(attrs = { classes("font-display", "font-semibold", "text-body-subtle", "tnum") }) { Text("#${order.id}") }
                        P(attrs = { classes("font-semibold", "text-heading", "text-base", "truncate") }) { Text(order.carModelYear) }
                    }
                    if (order.comment.isNotBlank()) P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "line-clamp-2") }) { Text(order.comment) }
                    order.services.takeIf { it.isNotEmpty() }?.let { svcs ->
                        Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-2") }) {
                            svcs.forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                        }
                    }
                }
                Div(attrs = { classes("text-right", "flex-shrink-0", "space-y-1.5") }) {
                    StageBadge(stage)
                    P(attrs = { classes("text-xs", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 12); Text(order.date.take(10)) }
                }
            }

            Div(attrs = { classes("mt-4") }) { OrderProgress(stage) }

            // What matters now: proposals to compare, or the seller you're working with.
            when {
                stage == OrderStage.HasProposals && pendingProposals > 0 ->
                    P(attrs = { classes("mt-3", "text-sm", "font-medium", "text-fg-brand", "inline-flex", "items-center", "gap-1.5") }) {
                        Icon(Icons.RECEIPT, 14); Text(if (pendingProposals == 1) "1 proposal to review" else "$pendingProposals proposals to review")
                    }
                winner != null ->
                    P(attrs = { classes("mt-3", "text-sm", "text-body", "inline-flex", "items-center", "gap-1.5") }) {
                        Icon(Icons.HANDSHAKE, 14, "text-fg-success")
                        Text(winner.provider.name.ifBlank { "Seller" } + if (winner.totalPrice > 0) " · ${formatPrice(winner.totalPrice)}" else "")
                    }
            }

            if (order.canEdit || order.canCancel || order.canDelete) {
                Div(attrs = {
                    classes("flex", "flex-wrap", "items-center", "gap-1", "mt-4", "pt-3", "border-t", "border-default")
                    onClick { it.stopPropagation() }
                }) {
                    // Edit only before the first proposal, cancel until work starts, delete for unanswered or cancelled orders.
                    if (order.canEdit) GhostButton("Edit", icon = Icons.PENCIL) { navigator.push(EditOrderScreen(order.id)) }
                    if (order.canCancel) GhostButton("Cancel order", icon = Icons.X_CIRCLE) { model.onEvent(OrdersEvent.OpenCancelDialog(order)) }
                    if (order.canDelete) GhostButton("Delete", icon = Icons.TRASH) { model.onEvent(OrdersEvent.AskDelete(order)) }
                }
            }
        }
    }
}
