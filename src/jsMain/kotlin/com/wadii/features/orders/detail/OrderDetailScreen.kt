package com.wadii.features.orders.detail

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.expiryLabel
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.rememberNow
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.orders.Order
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import com.wadii.features.comms.chat.OrderChatButton
import com.wadii.features.money.order.OrderAftercareSection
import com.wadii.features.money.order.OrderDisputesSection
import com.wadii.features.money.order.OrderMoneySection
import com.wadii.features.orders.components.OrderSection
import com.wadii.features.provider.offer.ProviderOfferPanel
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

/** Sections of the order screen. Which ones show depends on the caller's relation and the order status. */
enum class OrderTab(private val en: String, val icon: String) {
    OVERVIEW("Overview", Icons.CLIPBOARD),
    OFFERS("Offers", Icons.TAG),
    YOUR_OFFER("Your offer", Icons.TAG),
    APPOINTMENT("Appointment", Icons.CALENDAR),
    PAYMENTS("Payments", Icons.WALLET),
    DISPUTES("Disputes", Icons.SCALE),
    AFTERCARE("Warranty & returns", Icons.SHIELD_CHECK),
    POLICIES("Policies", Icons.FILE),
    TIMELINE("Timeline", Icons.HISTORY),
    ATTACHMENTS("Attachments", Icons.IMAGE);
    val label: String get() = tr(en)
}

internal val Order.isAccepted: Boolean get() = acceptedResponseId != null || acceptedAt != null

internal fun tabsFor(order: Order): List<OrderTab> = buildList {
    add(OrderTab.OVERVIEW)
    when (order.relation) {
        OrderRelation.CUSTOMER, OrderRelation.ADMIN -> add(OrderTab.OFFERS)
        OrderRelation.TARGETED_PROVIDER, OrderRelation.ACCEPTED_PROVIDER -> add(OrderTab.YOUR_OFFER)
        OrderRelation.UNKNOWN -> {}
    }
    val party = order.relation != OrderRelation.TARGETED_PROVIDER
    if (order.isAccepted && party) {
        add(OrderTab.APPOINTMENT)
        add(OrderTab.PAYMENTS)
        add(OrderTab.DISPUTES)
    }
    if (order.status == OrderStatus.COMPLETED && party) add(OrderTab.AFTERCARE)
    if (order.isAccepted) add(OrderTab.POLICIES)
    if (party) add(OrderTab.TIMELINE)
    add(OrderTab.ATTACHMENTS)
}

/** The order hub: status, offers, appointment, money, disputes, policies, timeline and files of one order. */
class OrderDetailScreen(val orderId: Long) : Screen {
    override val key: ScreenKey = "OrderDetail-$orderId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<OrderDetailViewModel> { parametersOf(orderId) }
        val s by vm.state.collectAsState()
        val now = rememberNow(15_000)
        val on: (OrderDetailEvent) -> Unit = vm::onEvent
        var tab by remember { mutableStateOf(OrderTab.OVERVIEW) }

        when (val o = s.order) {
            is RequestState.Success -> {
                val order = o.data
                val tabs = tabsFor(order)
                if (tab !in tabs) tab = OrderTab.OVERVIEW
                Reveal {
                    PageHeader(
                        title = tr("Order #{0}", order.id),
                        subtitle = order.carLabel.ifBlank { null },
                        trailing = {
                            StatusPill(order.status.label, order.status.tone)
                            IconButton(Icons.REFRESH, tr("Reload order")) { on(OrderDetailEvent.Refresh) }
                        }
                    )
                }
                StatusBanner(order, s, now) { tab = it }
                Div(attrs = { classes("mb-5", "overflow-x-auto", "-mx-4", "px-4", "md:mx-0", "md:px-0") }) {
                    Tabs(tabs.map { it.label }, tabs.indexOf(tab), { tab = tabs[it] }, icons = tabs.map { it.icon })
                }
                val ref = order.toRef()
                when (tab) {
                    OrderTab.OVERVIEW -> OverviewTab(order, s, now, on) { tab = it }
                    OrderTab.OFFERS -> OffersTab(order, s, now, on)
                    OrderTab.YOUR_OFFER -> OrderSection(tr("Your offer"), Icons.TAG) { ProviderOfferPanel(order = ref, onChanged = { on(OrderDetailEvent.Refresh) }) }
                    OrderTab.APPOINTMENT -> AppointmentTab(order, s, now, on)
                    OrderTab.PAYMENTS -> OrderMoneySection(ref) { on(OrderDetailEvent.Refresh) }
                    OrderTab.DISPUTES -> OrderDisputesSection(ref) { on(OrderDetailEvent.Refresh) }
                    OrderTab.AFTERCARE -> OrderAftercareSection(ref) { on(OrderDetailEvent.Refresh) }
                    OrderTab.POLICIES -> PoliciesTab(s, on)
                    OrderTab.TIMELINE -> TimelineTab(s, on)
                    OrderTab.ATTACHMENTS -> AttachmentsTab(order, s, on)
                }
                OrderDialogs(order, s, now, on)
            }
            is RequestState.Error -> {
                PageHeader(tr("Order #{0}", orderId))
                ErrorPanel(o) { on(OrderDetailEvent.Refresh) }
            }
            else -> {
                PageHeader(tr("Order #{0}", orderId))
                LoadingSkeletons(4, "h-28")
            }
        }
    }
}

/** One line on what happens next, from the server status and the caller's relation. */
@Composable
private fun StatusBanner(order: Order, s: OrderDetailState, now: Double, goTo: (OrderTab) -> Unit) {
    val customer = order.relation == OrderRelation.CUSTOMER
    val deadline = expiryLabel(order.responseDeadline, now, "Offers close in {0}")
    // The deadline is its own sentence ("Offers close in 3h."), empty once there is none.
    val closes = deadline.takeIf { it.isNotBlank() }?.let { "$it." }.orEmpty()
    val (variant, text) = when (order.status) {
        OrderStatus.CREATED, OrderStatus.MATCHING -> AlertVariant.Warning to
            tr("We're still looking for providers who offer every service you picked. We keep trying until the deadline. {0}", closes)
        OrderStatus.QUOTING -> AlertVariant.Brand to
            (if (order.relation == OrderRelation.TARGETED_PROVIDER) tr("You're invited to quote on this order. {0}", closes)
            else tr("Providers were invited and can send offers. {0}", closes))
        OrderStatus.RESPONSES_AVAILABLE -> AlertVariant.Brand to
            (if (customer) tr("You have offers. Compare them and accept the one you want. {0}", closes) else tr("Offers are in. {0}", closes))
        OrderStatus.ACCEPTED -> AlertVariant.Brand to when (order.relation) {
            OrderRelation.CUSTOMER -> tr("Offer accepted. Pay what's due and agree on the appointment; the provider starts once everything is paid.")
            OrderRelation.ACCEPTED_PROVIDER -> tr("You won this order. Agree on the appointment; you can start once the customer has paid everything due.")
            else -> tr("An offer was accepted. Waiting for payment and the appointment.")
        }
        OrderStatus.IN_PROGRESS -> if (order.providerMarkedDone) AlertVariant.Warning to when (order.relation) {
            OrderRelation.CUSTOMER -> tr("The provider marked the work as done. Check your car and confirm completion.")
            OrderRelation.ACCEPTED_PROVIDER -> tr("You marked the work as done. Waiting for the customer to confirm.")
            else -> tr("The provider marked the work as done; waiting for the customer.")
        } else AlertVariant.Brand to tr("Work is in progress.")
        OrderStatus.COMPLETED -> AlertVariant.Success to
            (order.completedAt?.let { tr("Completed on {0}.", formatDateTime(it)) } ?: tr("Completed."))
        OrderStatus.CANCELED -> AlertVariant.Danger to
            (order.canceledAt?.let { tr("Canceled on {0}. Nothing more can change on this order.", formatDateTime(it)) }
                ?: tr("Canceled. Nothing more can change on this order."))
        OrderStatus.EXPIRED -> AlertVariant.Warning to
            (order.expiredAt?.let { tr("Expired on {0}: no offer was accepted before the deadline. Nothing was charged.", formatDateTime(it)) }
                ?: tr("Expired: no offer was accepted before the deadline. Nothing was charged."))
        OrderStatus.UNKNOWN -> AlertVariant.Warning to tr("This order has a status this app doesn't know yet. Reload, or update the app.")
    }
    Div(attrs = { classes("mb-5") }) { Alert(variant, text.trim()) }
}

@Composable
private fun OverviewTab(order: Order, s: OrderDetailState, now: Double, on: (OrderDetailEvent) -> Unit, goTo: (OrderTab) -> Unit) {
    Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-5", "items-start") }) {
        Div(attrs = { classes("lg:col-span-2", "flex", "flex-col", "gap-5") }) {
            ActionsCard(order, s, now, on, goTo)
            if (order.status == OrderStatus.CANCELED) CancellationCard(s)
            if (order.status == OrderStatus.COMPLETED) RatingCard(order, s, on)
            DetailsCard(order)
        }
        Div(attrs = { classes("flex", "flex-col", "gap-5") }) {
            PeopleCard(order, s)
            DatesCard(order, now)
        }
    }
}

@Composable
private fun DetailsCard(order: Order) {
    OrderSection(tr("What's needed"), Icons.WRENCH) {
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4") }) {
            InfoRow(tr("Car"), order.carLabel.ifBlank { tr("Not described") }, Icons.CAR)
            InfoRow(tr("Preferred day"), order.requestedDate?.let { formatDate(it) } ?: tr("Not set"), Icons.CALENDAR)
            InfoRow(tr("Address"), order.address ?: tr("Not given"), Icons.MAP_PIN)
            if (order.latitude != null && order.longitude != null) InfoRow(tr("Location"), tr("Shared, used to find nearby providers"), Icons.NAVIGATION)
        }
        Div(attrs = { classes("mt-4") }) {
            P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text(tr("Services")) }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                if (order.services.isEmpty()) Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("None")) }
                order.services.forEach { Badge(it.name, BadgeVariant.Brand, pill = true) }
            }
        }
        if (order.spareParts.isNotEmpty()) {
            Div(attrs = { classes("mt-4") }) {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text(tr("Spare parts")) }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) { order.spareParts.forEach { Badge(it.name, BadgeVariant.Alternative, pill = true) } }
            }
        }
        order.comment?.let {
            Div(attrs = { classes("mt-4") }) {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text(tr("Notes")) }
                P(attrs = { classes("text-sm", "text-heading", "whitespace-pre-line", "break-words") }) { Text(it) }
            }
        }
    }
}

@Composable
private fun PeopleCard(order: Order, s: OrderDetailState) {
    OrderSection(if (order.relation == OrderRelation.CUSTOMER) tr("Your provider") else tr("People"), Icons.USERS) {
        Div(attrs = { classes("flex", "flex-col", "gap-4") }) {
            // Customer identity is only sent to the customer, the accepted provider and admins.
            if (order.relation != OrderRelation.CUSTOMER) {
                val c = order.customer
                if (c != null) {
                    Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                        Avatar(com.wadii.core.network.ApiConfig.publicFile(c.image), initials = c.fullName.split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString(""))
                        Div {
                            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Customer")) }
                            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(c.fullName.ifBlank { tr("Customer") }) }
                            c.phone?.takeIf { it.isNotBlank() }?.let { P(attrs = { classes("text-sm", "text-body", "tnum") }) { Text(it) } }
                        }
                    }
                } else {
                    P(attrs = { classes("text-sm", "text-body") }) { Text(tr("The customer's identity is shared only after they accept your offer.")) }
                }
            }
            if (order.relation == OrderRelation.TARGETED_PROVIDER) {
                order.myTargetStatus?.let { Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2") }) {
                    Span(attrs = { classes("text-sm", "text-body") }) { Text(tr("Your invitation")) }
                    StatusPill(it.label, it.tone)
                } }
                order.myDistanceKm?.let { KeyValue(tr("Distance from your nearest branch"), tr("{0} km", formatKm(it))) }
            }
            when (val a = s.acceptedOffer) {
                is RequestState.Success -> {
                    val offer = a.data
                    Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                        Avatar(com.wadii.core.network.ApiConfig.publicFile(offer.provider.image), initials = offer.provider.name.take(2).uppercase())
                        Div(attrs = { classes("min-w-0") }) {
                            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Accepted provider")) }
                            P(attrs = { classes("text-sm", "font-semibold", "text-heading", "inline-flex", "items-center", "gap-1") }) {
                                Text(offer.provider.name)
                                if (offer.provider.verified) Icon(Icons.BADGE_CHECK, 14, "text-fg-brand", label = tr("Verified"))
                            }
                            offer.branch?.let { P(attrs = { classes("text-xs", "text-body") }) { Text(listOfNotNull(it.name, it.address).joinToString(" · ")) } }
                        }
                    }
                    KeyValue(tr("Accepted price"), com.wadii.core.formatMoney(offer.price, offer.currency), strong = true)
                }
                is RequestState.Loading -> LoadingSkeletons(1, "h-12")
                else -> if (order.relation == OrderRelation.CUSTOMER && !order.isAccepted) {
                    P(attrs = { classes("text-sm", "text-body") }) { Text(tr("No provider yet. Accept an offer to choose one.")) }
                }
            }
            if (order.isAccepted && (order.relation == OrderRelation.CUSTOMER || order.relation == OrderRelation.ACCEPTED_PROVIDER || order.relation == OrderRelation.ADMIN)) {
                OrderChatButton(order.id)
            }
        }
    }
}

internal fun formatKm(km: Double): String = ((kotlin.math.round(km * 10)) / 10).toString()

@Composable
private fun DatesCard(order: Order, now: Double) {
    OrderSection(tr("Dates"), Icons.CLOCK) {
        order.createdAt?.let { KeyValue(tr("Created"), formatDateTime(it)) }
        if (order.status.isOpenForOffers || order.status == OrderStatus.CREATED) {
            order.responseDeadline?.let {
                KeyValue(tr("Offer deadline"), formatDateTime(it))
                P(attrs = { classes("text-xs", "text-fg-warning", "text-end", "-mt-1") }) { Text(expiryLabel(it, now, "Closes in {0}")) }
            }
        }
        order.acceptedAt?.let { KeyValue(tr("Offer accepted"), formatDateTime(it)) }
        order.startedAt?.let { KeyValue(tr("Work started"), formatDateTime(it)) }
        order.providerCompletedAt?.let { KeyValue(tr("Marked done"), formatDateTime(it)) }
        order.completedAt?.let { KeyValue(tr("Completed"), formatDateTime(it)) }
        order.canceledAt?.let { KeyValue(tr("Canceled"), formatDateTime(it)) }
        order.expiredAt?.let { KeyValue(tr("Expired"), formatDateTime(it)) }
    }
}

/** Relation- and status-driven actions. The server re-checks every one. */
@Composable
private fun ActionsCard(order: Order, s: OrderDetailState, now: Double, on: (OrderDetailEvent) -> Unit, goTo: (OrderTab) -> Unit) {
    val st = order.status
    val buttons = mutableListOf<@Composable () -> Unit>()
    var primaryUsed = false
    fun primary(label: String, icon: String, onClick: () -> Unit) {
        if (!primaryUsed) { primaryUsed = true; buttons += { PrimaryButton(label, icon = icon, onClick = onClick) } }
        else buttons += { SecondaryButton(label, icon = icon, onClick = onClick) }
    }
    when (order.relation) {
        OrderRelation.CUSTOMER -> {
            if (st == OrderStatus.IN_PROGRESS && order.providerMarkedDone) primary(tr("Confirm completion"), Icons.CHECK_CIRCLE) { on(OrderDetailEvent.Open(OrderDialog.ConfirmCompletion)) }
            if (st == OrderStatus.RESPONSES_AVAILABLE) primary(tr("Compare offers"), Icons.TAG) { goTo(OrderTab.OFFERS) }
            if (st == OrderStatus.ACCEPTED) primary(tr("Pay now"), Icons.WALLET) { goTo(OrderTab.PAYMENTS) }
            val noOffersYet = s.offers.loadedOnce && s.offers.totalItems == 0L
            if ((st == OrderStatus.CREATED || st.isOpenForOffers) && st != OrderStatus.RESPONSES_AVAILABLE && noOffersYet) {
                buttons += { SecondaryButton(tr("Edit order"), icon = Icons.PENCIL) { on(OrderDetailEvent.Open(OrderDialog.Edit)) } }
            }
            if (!st.isTerminal && st != OrderStatus.IN_PROGRESS && st != OrderStatus.UNKNOWN) {
                buttons += { DangerButton(tr("Cancel order"), icon = Icons.X_CIRCLE) { on(OrderDetailEvent.Open(OrderDialog.Cancel)) } }
            }
        }
        OrderRelation.ACCEPTED_PROVIDER -> {
            if (st == OrderStatus.ACCEPTED) primary(tr("Start work"), Icons.PLAY) { on(OrderDetailEvent.Open(OrderDialog.Start)) }
            if (st == OrderStatus.IN_PROGRESS && !order.providerMarkedDone) primary(tr("Mark as done"), Icons.CHECK_CIRCLE) { on(OrderDetailEvent.Open(OrderDialog.MarkDone)) }
            if (st == OrderStatus.ACCEPTED) buttons += { DangerButton(tr("Cancel order"), icon = Icons.X_CIRCLE) { on(OrderDetailEvent.Open(OrderDialog.Cancel)) } }
        }
        OrderRelation.TARGETED_PROVIDER -> {
            if (st.isOpenForOffers) primary(tr("Open your offer"), Icons.TAG) { goTo(OrderTab.YOUR_OFFER) }
        }
        OrderRelation.ADMIN -> {
            if (!st.isTerminal && st != OrderStatus.UNKNOWN && PermissionManager.can(Permission.CANCEL_ANY_ORDER)) {
                buttons += { DangerButton(tr("Cancel order"), icon = Icons.X_CIRCLE) { on(OrderDetailEvent.Open(OrderDialog.Cancel)) } }
            }
        }
        OrderRelation.UNKNOWN -> {}
    }
    if (buttons.isEmpty()) return
    OrderSection(tr("Next steps"), Icons.ZAP) {
        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) { buttons.forEach { it() } }
        if (order.relation == OrderRelation.ACCEPTED_PROVIDER && st == OrderStatus.ACCEPTED) {
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) {
                Text(tr("You can start only after the customer has paid everything due (pay before service). Canceling now refunds the customer in full."))
            }
        }
        if (order.relation == OrderRelation.CUSTOMER && st == OrderStatus.IN_PROGRESS) {
            P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) {
                Text(tr("Work has started, so the order can't be canceled. If something is wrong, open a dispute from the Disputes tab."))

            }
        }
    }
}
