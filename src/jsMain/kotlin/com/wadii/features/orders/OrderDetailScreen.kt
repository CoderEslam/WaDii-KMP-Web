package com.wadii.features.orders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.session.AppMode
import com.wadii.core.session.AppModeState
import com.wadii.domain.orders.OrderAction
import com.wadii.domain.orders.OrderDetail
import com.wadii.domain.orders.OrderEvent
import com.wadii.domain.orders.OrderRole
import com.wadii.domain.orders.PolicySnapshot
import com.wadii.domain.orders.ChargeStatus
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.CommissionMode
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.PartyRole
import com.wadii.features.comms.chat.ConversationKind
import com.wadii.features.comms.chat.StartChatButton
import com.wadii.features.disputes.DisputeDetailScreen
import com.wadii.features.warranty.WarrantiesScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.CashStrip
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PartsTable
import com.wadii.ui.Plate
import com.wadii.ui.PriceBreakdown
import com.wadii.ui.PrimaryButton
import com.wadii.ui.PrivateGallery
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.Timeline
import com.wadii.ui.Tone
import com.wadii.ui.Track
import com.wadii.ui.WarrantyBlock
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Li
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Ul
import org.koin.core.parameter.parametersOf

/** Actions shown in the "What you can do now" bar (cash, charge and rating actions live in their own sections). */
private val flowActions = listOf(
    OrderAction.START, OrderAction.MARK_COMPLETED, OrderAction.CONFIRM_COMPLETION, OrderAction.SUBMIT_INTERRUPTION_STATEMENT,
    OrderAction.ACCEPT_INTERRUPTION, OrderAction.RESCHEDULE, OrderAction.REQUEST_INTERRUPTION, OrderAction.COMPLAIN,
    OrderAction.DISPUTE_INTERRUPTION, OrderAction.REPORT_NO_SHOW, OrderAction.CANCEL
)
private val primaryCandidates = setOf(
    OrderAction.START, OrderAction.MARK_COMPLETED, OrderAction.CONFIRM_COMPLETION, OrderAction.SUBMIT_INTERRUPTION_STATEMENT, OrderAction.ACCEPT_INTERRUPTION
)
private val dangerActions = setOf(OrderAction.CANCEL, OrderAction.COMPLAIN, OrderAction.DISPUTE_INTERRUPTION, OrderAction.REPORT_NO_SHOW)

/** One order seen by its customer, its provider or an admin (read-only). API_V1 §8. */
data class OrderDetailScreen(val orderId: Long) : Screen {
    override val key: ScreenKey get() = "OrderDetailScreen-$orderId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<OrderDetailViewModel> { parametersOf(orderId) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(state.openDispute) {
            state.openDispute?.let { id ->
                vm.onEvent(OrderDetailEvent.DisputeShown)
                navigator.push(DisputeDetailScreen(id))
            }
        }

        val order = state.order.getSuccessDataOrNull()
        val readOnly = order == null || order.myRole == OrderRole.ADMIN || order.myRole == OrderRole.UNKNOWN || AppModeState.mode == AppMode.ADMIN
        // Only what the server allows; an admin (or admin mode) never acts as a party.
        val actions = if (readOnly || order == null) emptyList() else order.actions

        Page(
            order?.category?.name ?: tr("Order #{0}", orderId),
            subtitle = order?.itemDescription,
            back = true,
            actions = if (order != null && !readOnly) {
                { StartChatButton(ConversationKind.ORDER, orderId, if (order.myRole == OrderRole.PROVIDER) tr("Message the customer") else tr("Message the provider"), small = true) }
            } else null
        ) {
            StateView(state.order, onRetry = { vm.onEvent(OrderDetailEvent.Refresh) }, loading = { Skeleton(5, blocks = true) }) { o ->
                Div(attrs = { cls("stack-lg") }) {
                    HeaderSection(o, readOnly)
                    ProgressSection(o, actions, vm)
                    CashSection(o, actions, vm)
                    o.interruption?.let { InterruptionSection(o) }
                    o.openDisputeId?.let { id ->
                        AlertBox(tr("WaDii is reviewing a dispute on this order. Add evidence or follow its outcome there."), Tone.WARN, title = tr("Open dispute")) {
                            Div { SecondaryButton(tr("Open dispute"), icon = Icons.SCALE, small = true) { navigator.push(DisputeDetailScreen(id)) } }
                        }
                    }
                    PartiesSection(o)
                    MoneySection(o)
                    ChargesSection(o, actions, readOnly, vm)
                    WarrantySection(o, readOnly, navigator)
                    RatingSection(o, actions, vm)
                    o.policySnapshot?.let { PolicySection(it) }
                    EventsSection(state.events) { vm.onEvent(OrderDetailEvent.Refresh) }
                }
            }
        }

        if (order != null) {
            state.form?.let { OrderActionDialog(order, it, state.busy, vm) }
            state.decision?.let { ChargeDecisionDialog(it, state.busy, vm) }
        }
    }
}

// ── Sections ───────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun HeaderSection(o: OrderDetail, readOnly: Boolean) {
    Div(attrs = { cls("stack-sm") }) {
        Div(attrs = { cls("row-tight") }) {
            Tag(o.status.label, o.status.tone)
            if (o.myRole != OrderRole.UNKNOWN) Tag(o.myRole.label, if (o.myRole == OrderRole.ADMIN) Tone.MUTED else Tone.INFO)
        }
        KeyValues(
            listOf(
                tr("Order") to "#${o.id}",
                tr("Invoice number") to o.invoiceNumber,
                tr("Booked on") to o.createdAt?.let { formatDateTime(it) }
            )
        )
        if (readOnly && o.myRole == OrderRole.ADMIN) Muted(tr("You're viewing this order as an admin. Actions belong to the customer and the provider."))
    }
}

/** Accepted → In progress → Marked completed → Completed, broken on dispute / cancel / stop. */
@Composable
private fun ProgressSection(o: OrderDetail, actions: List<OrderAction>, vm: OrderDetailViewModel) {
    val broken = o.status in setOf(
        OrderStatus.DISPUTED, OrderStatus.CANCELED, OrderStatus.INTERRUPTION_REQUESTED,
        OrderStatus.INTERRUPTION_STATEMENT_SUBMITTED, OrderStatus.INTERRUPTED
    )
    val current = when (o.status) {
        OrderStatus.ACCEPTED, OrderStatus.CANCELED -> 0
        OrderStatus.IN_PROGRESS, OrderStatus.INTERRUPTION_REQUESTED, OrderStatus.INTERRUPTION_STATEMENT_SUBMITTED, OrderStatus.INTERRUPTED -> 1
        OrderStatus.PROVIDER_MARKED_COMPLETED -> 2
        OrderStatus.COMPLETED -> 4
        else -> when {
            o.providerCompletedAt != null -> 2
            o.startedAt != null -> 1
            else -> 0
        }
    }
    Sheet(tr("Service")) {
        Div(attrs = { cls("stack") }) {
            Track(listOf(tr("Accepted"), tr("In progress"), tr("Marked completed"), tr("Completed")), current, broken)
            if (broken) Div(attrs = { cls("row-tight") }) {
                Tag(o.status.label, o.status.tone)
                Span(attrs = { cls("small") }) { Text(statusNote(o.status)) }
            }
            o.cancellation?.let { c ->
                AlertBox(c.kind.label, Tone.MUTED, title = tr("Order canceled")) {
                    KeyValues(listOf(tr("Reason") to c.reason, tr("Canceled at") to o.canceledAt?.let { formatDateTime(it) }))
                }
            }
            KeyValues(
                listOf(
                    tr("Started") to o.startedAt?.let { formatDateTime(it) },
                    tr("Marked completed") to o.providerCompletedAt?.let { formatDateTime(it) },
                    tr("Completed") to o.completedAt?.let { formatDateTime(it) }
                )
            )
            val shown = flowActions.filter { it in actions }
            if (shown.isNotEmpty()) {
                val primary = shown.firstOrNull { it in primaryCandidates }
                Div(attrs = { cls("stack-sm") }) {
                    Span(attrs = { cls("strong", "small") }) { Text(tr("What you can do now")) }
                    Div(attrs = { cls("row") }) {
                        shown.forEach { a ->
                            val kind = when {
                                a == primary -> BtnKind.PRIMARY
                                a in dangerActions -> BtnKind.DANGER
                                else -> BtnKind.SECONDARY
                            }
                            Btn(a.label, kind, icon = actionIcon(a)) { vm.onEvent(OrderDetailEvent.Open(a)) }
                        }
                    }
                    primary?.let { Muted(actionHint(it, o)) }
                }
            }
        }
    }
}

@Composable
private fun CashSection(o: OrderDetail, actions: List<OrderAction>, vm: OrderDetailViewModel) {
    CashStrip(o.cashStatus, o.amountDue, o.cashReportedAmount, o.cashReportedAt, o.cashConfirmedAt) {
        if (o.cashStatus == CashStatus.PARTIAL) Muted(tr("The provider reported collecting only part of the amount due."))
        val cash = listOf(OrderAction.REPORT_CASH, OrderAction.CONFIRM_CASH, OrderAction.DISPUTE_CASH).filter { it in actions }
        if (cash.isNotEmpty()) Div(attrs = { cls("row") }) {
            cash.forEach { a ->
                Btn(a.label, if (a == OrderAction.DISPUTE_CASH) BtnKind.DANGER else BtnKind.SECONDARY, icon = actionIcon(a), small = true) {
                    vm.onEvent(OrderDetailEvent.Open(a))
                }
            }
        }
    }
}

@Composable
private fun InterruptionSection(o: OrderDetail) {
    val i = o.interruption ?: return
    Sheet(tr("Stopping the work early")) {
        Div(attrs = { cls("stack") }) {
            i.outcome?.let { Div(attrs = { cls("row-tight") }) { Tag(it.label, it.tone) } }
            KeyValues(
                listOf(
                    tr("Requested at") to i.requestedAt?.let { formatDateTime(it) },
                    tr("Reason") to i.reason,
                    tr("Work done") to i.workDone,
                    tr("Labour cost") to i.laborCost?.let { formatMoney(it) },
                    tr("Parts cost") to i.partsCost?.let { formatMoney(it) },
                    tr("Proposed amount") to i.proposedAmount?.let { formatMoney(it) },
                    tr("Statement submitted") to i.statementAt?.let { formatDateTime(it) },
                    tr("Final amount") to i.finalAmount?.let { formatMoney(it) }
                )
            )
            if (i.statementAt == null) Muted(tr("Waiting for the provider's statement of the work done."))
            PrivateGallery(i.evidenceKeys, tr("Evidence photo"))
        }
    }
}

@Composable
private fun PartiesSection(o: OrderDetail) {
    Sheet(tr("Who and where")) {
        Div(attrs = { cls("stack") }) {
            o.vehicle?.let { Div(attrs = { cls("row-tight") }) { Plate(it.label) } }
            Facts(
                listOf(
                    Fact(tr("Customer"), o.customer?.fullName),
                    Fact(tr("Customer phone"), o.customer?.phone, o.customer?.phone?.let { "tel:$it" }),
                    Fact(tr("Provider"), o.provider?.businessName),
                    Fact(tr("Provider phone"), o.provider?.phone, o.provider?.phone?.let { "tel:$it" }),
                    Fact(tr("Branch"), o.branch?.name),
                    Fact(tr("Address"), o.branch?.address),
                    Fact(tr("Branch phone"), o.branch?.phone, o.branch?.phone?.let { "tel:$it" }),
                    Fact(
                        tr("Map"),
                        if (o.branch?.latitude != null && o.branch.longitude != null) tr("Open in maps") else null,
                        o.branch?.let { b -> if (b.latitude != null && b.longitude != null) "https://www.google.com/maps/search/?api=1&query=${b.latitude},${b.longitude}" else null },
                        external = true
                    ),
                    Fact(tr("Appointment"), o.appointmentStart?.let { s -> listOfNotNull(formatDateTime(s), o.appointmentEnd?.let { formatDateTime(it) }).joinToString(" – ") })
                )
            )
        }
    }
}

@Composable
private fun MoneySection(o: OrderDetail) {
    Sheet(tr("Price")) {
        Div(attrs = { cls("stack") }) {
            PriceBreakdown(o.pricing, forProvider = o.myRole == OrderRole.PROVIDER)
            PartsTable(o.parts)
            KeyValues(
                listOf(
                    tr("Approved extra charges") to (if (o.approvedChargesTotal != 0.0) formatMoney(o.approvedChargesTotal) else null),
                    tr("Amount due") to formatMoney(o.amountDue)
                )
            )
        }
    }
}

@Composable
private fun ChargesSection(o: OrderDetail, actions: List<OrderAction>, readOnly: Boolean, vm: OrderDetailViewModel) {
    val canPropose = OrderAction.PROPOSE_CHARGE in actions
    if (o.charges.isEmpty() && !canPropose) return
    Sheet(tr("Extra charges"), actions = if (canPropose) {
        { SecondaryButton(OrderAction.PROPOSE_CHARGE.label, icon = Icons.PLUS, small = true) { vm.onEvent(OrderDetailEvent.Open(OrderAction.PROPOSE_CHARGE)) } }
    } else null) {
        if (o.charges.isEmpty()) {
            Muted(tr("No extra charges. If the job needs more work than offered, propose a charge and the customer approves or rejects it."))
        } else TicketList {
            o.charges.forEach { c ->
                Ticket(c.status.tone) {
                    TicketHead(
                        c.description,
                        tag = { Tag(c.status.label, c.status.tone) },
                        meta = listOf(formatMoney(c.amount), c.createdAt?.let { tr("Proposed {0}", formatDateTime(it)) }.orEmpty(), c.decidedAt?.let { tr("Decided {0}", formatDateTime(it)) }.orEmpty())
                    )
                    if (!readOnly && o.myRole == OrderRole.CUSTOMER && c.status == ChargeStatus.PENDING) Div(attrs = { cls("row-tight") }) {
                        SecondaryButton(tr("Approve charge"), icon = Icons.CHECK, small = true) { vm.onEvent(OrderDetailEvent.AskCharge(ChargeDecision(c, true))) }
                        Btn(tr("Reject charge"), BtnKind.DANGER, icon = Icons.X, small = true) { vm.onEvent(OrderDetailEvent.AskCharge(ChargeDecision(c, false))) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WarrantySection(o: OrderDetail, readOnly: Boolean, navigator: Navigator) {
    Sheet(tr("Warranty")) {
        Div(attrs = { cls("stack-sm") }) {
            WarrantyBlock(o.warranty)
            o.warrantyEndsAt?.let { Muted(tr("Covered until {0}", formatDate(it))) }
            if (o.warranty.provided && o.warrantyEndsAt == null && o.status != OrderStatus.COMPLETED) {
                Muted(tr("The warranty starts when the customer confirms the work is completed."))
            }
            if (!readOnly && o.warrantyId != null) Div {
                SecondaryButton(tr("Warranty and claims"), icon = Icons.SHIELD_CHECK, small = true) {
                    navigator.push(WarrantiesScreen(asProvider = o.myRole == OrderRole.PROVIDER))
                }
            }
        }
    }
}

@Composable
private fun RatingSection(o: OrderDetail, actions: List<OrderAction>, vm: OrderDetailViewModel) {
    val canRate = OrderAction.RATE in actions
    val rating = o.rating
    if (rating == null && !canRate) return
    Sheet(tr("Rating")) {
        Div(attrs = { cls("stack-sm") }) {
            if (rating != null) {
                Span(attrs = { cls("row-tight"); attr("aria-label", tr("Rated {0} out of 5", rating.stars)) }) {
                    Span(attrs = { cls("stars"); attr("aria-hidden", "true") }) { Text("★".repeat(rating.stars.coerceIn(0, 5))) }
                    Span(attrs = { cls("muted"); attr("aria-hidden", "true") }) { Text("☆".repeat((5 - rating.stars).coerceIn(0, 5))) }
                }
                rating.comment?.takeIf { it.isNotBlank() }?.let { P(attrs = { cls("prose") }) { Text(it) } }
                Muted(listOfNotNull(rating.customerName.takeIf { it.isNotBlank() }, rating.createdAt?.let { formatDate(it) }).joinToString(" · "))
                if (rating.hidden) Tag(tr("Hidden by WaDii"), Tone.MUTED)
            } else {
                Muted(tr("How did it go? Your rating helps other customers choose."))
            }
            if (canRate) Div { PrimaryButton(OrderAction.RATE.label, icon = Icons.STAR) { vm.onEvent(OrderDetailEvent.Open(OrderAction.RATE)) } }
        }
    }
}

@Composable
private fun PolicySection(p: PolicySnapshot) {
    var open by remember { mutableStateOf(false) }
    Sheet(tr("Terms agreed at booking"), actions = {
        Button(attrs = {
            cls("btn", "btn-quiet", "btn-small"); attr("type", "button"); attr("aria-expanded", open.toString())
            onClick { open = !open }
        }) {
            Icon(if (open) Icons.CHEVRON_UP else Icons.CHEVRON_DOWN, 16)
            Text(if (open) tr("Hide terms") else tr("Show terms"))
        }
    }) {
        if (!open) {
            Muted(tr("Cancellation, no-show, service and return terms, plus WaDii's rules, frozen when the offer was accepted."))
        } else Div(attrs = { cls("stack") }) {
            KeyValues(
                listOf(
                    tr("Provider policy version") to p.providerPolicyVersion,
                    tr("Cancellation") to p.cancellationTerms,
                    tr("No-show") to p.noShowTerms,
                    tr("Service conditions") to p.serviceConditions,
                    tr("Returns") to p.returnTerms
                )
            )
            p.warranty?.let { WarrantyBlock(it) }
            if (p.platformRules.isNotEmpty()) Div(attrs = { cls("stack-sm") }) {
                Span(attrs = { cls("strong", "small") }) { Text(tr("WaDii rules")) }
                Ul(attrs = { cls("prose", "small") }) { p.platformRules.forEach { Li { Text(it) } } }
            }
            p.commission?.let { c ->
                Div(attrs = { cls("stack-sm") }) {
                    Span(attrs = { cls("strong", "small") }) { Text(tr("WaDii commission")) }
                    KeyValues(
                        listOf(
                            tr("Mode") to commissionModeLabel(c.mode),
                            tr("Rate") to when (c.mode) {
                                CommissionMode.PERCENT -> "${c.value}%"
                                CommissionMode.FIXED -> formatMoney(c.value)
                                else -> null
                            },
                            tr("Paid by") to c.payer.label,
                            tr("Calculated on") to c.base?.let { formatMoney(it) },
                            tr("Commission amount") to formatMoney(c.amount)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun EventsSection(events: RequestState<List<OrderEvent>>, onRetry: () -> Unit) {
    Sheet(tr("History")) {
        StateView(events, onRetry = onRetry, loading = { Skeleton(3, blocks = false) }) { list ->
            if (list.isEmpty()) Muted(tr("Nothing has happened on this order yet."))
            else Timeline(list.sortedByDescending { it.createdAt.orEmpty() }.map { e ->
                eventLabel(e.type) to listOfNotNull(
                    e.actorRole.takeIf { it != PartyRole.UNKNOWN }?.label,
                    e.note?.takeIf { it.isNotBlank() },
                    e.createdAt?.let { formatDateTime(it) }
                ).joinToString(" · ")
            })
        }
    }
}

// ── Small helpers ──────────────────────────────────────────────────────────────────────────────────

private data class Fact(val label: String, val value: String?, val href: String? = null, val external: Boolean = false)

/** Like [KeyValues] (same `.kv` grid) but a value may be a link (tel:, maps). Blank values are skipped. */
@Composable
private fun Facts(rows: List<Fact>) {
    val shown = rows.filter { !it.value.isNullOrBlank() }
    if (shown.isEmpty()) return
    Div(attrs = { cls("kv") }) {
        shown.forEach { f ->
            Span(attrs = { cls("kv-k") }) { Text(f.label) }
            Span(attrs = { cls("kv-v") }) {
                if (f.href != null) A(href = f.href, attrs = { if (f.external) { attr("target", "_blank"); attr("rel", "noopener") } }) { Text(f.value!!) }
                else Text(f.value!!)
            }
        }
    }
}

private fun statusNote(s: OrderStatus): String = when (s) {
    OrderStatus.DISPUTED -> tr("A dispute is open. WaDii reviews it and decides the outcome.")
    OrderStatus.CANCELED -> tr("This order was canceled before the work started.")
    OrderStatus.INTERRUPTION_REQUESTED -> tr("The customer asked to stop the work. The provider now submits a statement of the work done.")
    OrderStatus.INTERRUPTION_STATEMENT_SUBMITTED -> tr("The provider submitted a statement of the work done. The customer accepts it or disputes it.")
    OrderStatus.INTERRUPTED -> tr("The work stopped early. The amount due covers the work that was done.")
    else -> ""
}

private fun actionIcon(a: OrderAction): String? = when (a) {
    OrderAction.START -> Icons.PLAY
    OrderAction.MARK_COMPLETED, OrderAction.CONFIRM_COMPLETION -> Icons.CHECK_CIRCLE
    OrderAction.RESCHEDULE -> Icons.CALENDAR
    OrderAction.CANCEL -> Icons.X_CIRCLE
    OrderAction.COMPLAIN, OrderAction.DISPUTE_INTERRUPTION, OrderAction.DISPUTE_CASH -> Icons.FLAG
    OrderAction.REPORT_NO_SHOW -> Icons.CLOCK
    OrderAction.REQUEST_INTERRUPTION -> Icons.PAUSE
    OrderAction.SUBMIT_INTERRUPTION_STATEMENT -> Icons.CLIPBOARD
    OrderAction.ACCEPT_INTERRUPTION -> Icons.CHECK
    OrderAction.REPORT_CASH, OrderAction.CONFIRM_CASH -> Icons.BANKNOTE
    else -> null
}

private fun actionHint(a: OrderAction, o: OrderDetail): String = when (a) {
    OrderAction.START -> tr("Start when the car is with you and work begins.")
    OrderAction.MARK_COMPLETED -> tr("When the work is done, mark it completed. The customer then checks it and confirms.")
    OrderAction.CONFIRM_COMPLETION -> tr("Check the work first. Confirming completes the order, starts the warranty and lets you rate.")
    OrderAction.SUBMIT_INTERRUPTION_STATEMENT -> tr("The customer asked to stop. Submit what you did and the amount for it.")
    OrderAction.ACCEPT_INTERRUPTION -> tr("The provider proposed {0} for the work done.", formatMoney(o.interruption?.proposedAmount))
    else -> ""
}

private fun commissionModeLabel(m: CommissionMode): String = when (m) {
    CommissionMode.NONE -> tr("No commission")
    CommissionMode.FIXED -> tr("Fixed amount")
    CommissionMode.PERCENT -> tr("Percentage")
    CommissionMode.UNKNOWN -> tr("Unknown")
}

/** Order event types (backend `OrderTimeline`) in words; an unknown type is humanised. */
private fun eventLabel(type: String): String = when (type) {
    "ACCEPTED" -> tr("Offer accepted, order created")
    "STARTED" -> tr("Work started")
    "PROVIDER_MARKED_COMPLETED" -> tr("Marked as completed")
    "COMPLETED" -> tr("Completion confirmed")
    "RESCHEDULED" -> tr("Appointment rescheduled")
    "COMPLAINT" -> tr("Problem reported")
    "INTERRUPTION_REQUESTED" -> tr("Stop requested")
    "INTERRUPTION_STATEMENT" -> tr("Stop statement submitted")
    "INTERRUPTED" -> tr("Stopped early")
    "INTERRUPTION_DISPUTED" -> tr("Statement disputed")
    "CASH_REPORTED" -> tr("Cash reported as collected")
    "CASH_CONFIRMED" -> tr("Cash payment confirmed")
    "CASH_DISPUTED" -> tr("Cash disputed")
    "CASH_CONFIRMED_BY_SUPPORT" -> tr("Cash report upheld by WaDii support")
    "CASH_REPORT_REJECTED_BY_SUPPORT" -> tr("Cash report rejected by WaDii support")
    "CHARGE_PROPOSED" -> tr("Extra charge proposed")
    "CHARGE_APPROVED" -> tr("Charge approved")
    "CHARGE_REJECTED" -> tr("Charge rejected")
    "DISPUTE_CLOSED" -> tr("Dispute closed")
    "REOPENED" -> tr("Order reopened")
    "CANCELED" -> tr("Order canceled")
    "RATED" -> tr("Service rated")
    else -> type.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}
