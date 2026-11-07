package com.wadii.screens.orders.detail

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.data.api.to1dp
import com.wadii.domain.model.order.OrderModel
import com.wadii.pages.shared.chat.ChatScreen
import com.wadii.screens.orders.OrderProgress
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.StageBadge
import com.wadii.screens.orders.acceptedResponse
import com.wadii.screens.orders.canComplete
import com.wadii.screens.orders.chatUnlocked
import com.wadii.screens.orders.isAccepted
import com.wadii.screens.orders.isDeclined
import com.wadii.screens.orders.isMine
import com.wadii.screens.orders.isOpen
import com.wadii.screens.orders.isPending
import com.wadii.screens.orders.isWithdrawn
import com.wadii.screens.orders.stage
import com.wadii.screens.providerDetail.ProviderDetailScreen
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarShape
import com.wadii.ui.BackButton
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.DangerButton
import com.wadii.ui.EmptyState
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InfoRow
import com.wadii.ui.LoadingScreen
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SectionTitle
import com.wadii.ui.StarPicker
import com.wadii.ui.SuccessButton
import com.wadii.ui.TextArea
import com.wadii.ui.classNames
import com.wadii.utils.formatPrice
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

class OrderDetailScreen(val orderId: Int) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<OrderDetailViewModel> { parametersOf(orderId) }
        val state by model.state.collectAsState()

        Div(attrs = { classes("max-w-3xl", "mx-auto", "space-y-6") }) {
            BackButton("Back") { navigator.pop() }
            when {
                state.isLoading -> LoadingScreen()
                state.error != null && state.order == null -> Alert(variant = AlertVariant.Danger, body = state.error!!)

                state.order != null -> {
                    val o = state.order!!
                    val stage = o.stage()
                    // Only the owner can accept, decline, complete or rate; admins read.
                    val owner = o.isMine

                    Card(classes = "p-6") {
                        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3") }) {
                            Div {
                                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "tnum") }) { Text("Order #${o.id} · ${o.date.take(10)}") }
                                H1(attrs = { classes("text-2xl", "md:text-3xl", "text-heading", "mt-1") }) { Text(o.carModelYear) }
                            }
                            StageBadge(stage)
                        }
                        Div(attrs = { classes("mt-5") }) { OrderProgress(stage) }
                        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4", "mt-6") }) {
                            if (!owner) InfoRow("Customer", "${o.user.firstName} ${o.user.lastName}".trim().ifBlank { o.user.email }, Icons.USER)
                            if (o.comment.isNotBlank()) InfoRow("Description", o.comment, Icons.FILE)
                            if (o.providerId != null) InfoRow("Sent to", "One chosen seller", Icons.STORE)
                        }
                        if (o.latitude != null && o.longitude != null) {
                            A(href = "https://www.google.com/maps/search/?api=1&query=${o.latitude},${o.longitude}", attrs = {
                                classes("inline-flex", "items-center", "gap-1.5", "mt-4", "text-sm", "font-medium", "text-fg-brand", "hover:underline", "min-h-8")
                                attr("target", "_blank"); attr("rel", "noopener noreferrer")
                            }) { Icon(Icons.MAP_PIN, 14); Text("Location shared. Open in Maps"); Icon(Icons.EXTERNAL, 12) }
                        }
                        o.services.takeIf { it.isNotEmpty() }?.let { svcs ->
                            Div(attrs = { classes("mt-5") }) {
                                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text("Services") }
                                Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) {
                                    svcs.forEach { s -> Badge(s.name, variant = BadgeVariant.Brand, pill = true) }
                                }
                            }
                        }
                        o.spareParts.takeIf { it.isNotEmpty() }?.let { parts ->
                            Div(attrs = { classes("mt-5") }) {
                                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text("Spare parts requested") }
                                Ul(attrs = { classes("space-y-1") }) {
                                    parts.forEach { sp ->
                                        Li(attrs = { classes("text-sm", "text-heading", "inline-flex", "items-center", "gap-2", "w-full") }) { Icon(Icons.COG, 14, "text-body-subtle"); Text(sp.sparePartName) }
                                    }
                                }
                            }
                        }
                    }

                    state.error?.let { Alert(variant = AlertVariant.Danger, body = it) }

                    if (owner) NextStepCard(o, stage, model, state)

                    SectionTitle(
                        if (o.responses.isEmpty()) "Proposals" else "Proposals (${o.responses.size})",
                        Icons.RECEIPT
                    )
                    if (o.responses.isEmpty()) {
                        EmptyState(
                            Icons.HOURGLASS,
                            if (stage == OrderStage.Cancelled) "This order was cancelled" else "No proposals yet",
                            if (stage == OrderStage.Cancelled) "Sellers can no longer reply to it." else "Matching sellers have been notified. You'll get a notification when one replies."
                        )
                    } else {
                        Div(attrs = { classes("space-y-3", "stagger") }) {
                            // The winner first, then the rest in the order they came in.
                            o.responses.sortedByDescending { it.isAccepted }.forEach { resp ->
                                ResponseCard(
                                    resp = resp,
                                    order = o,
                                    model = model,
                                    deciding = state.decidingResponseId == resp.id.toLong(),
                                    canDecide = owner && o.isOpen && resp.isPending && state.decidingResponseId == null
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The one thing the customer can do now: wait, finish the job, or rate it. */
@Composable
private fun NextStepCard(o: OrderModel, stage: OrderStage, model: OrderDetailViewModel, state: OrderDetailState) {
    when {
        stage == OrderStage.Waiting -> Alert(
            variant = AlertVariant.Brand,
            heading = "Sent to matching sellers",
            body = "You can still edit the request until the first proposal arrives."
        )

        stage == OrderStage.HasProposals -> Alert(
            variant = AlertVariant.Brand,
            heading = "Compare and choose",
            body = "Accept the proposal you like. The others are declined automatically and you can then chat with your seller."
        )

        o.canComplete -> Card(classes = "p-5 border-success-subtle") {
            Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-center", "gap-4") }) {
                Div(attrs = { classes("flex-1") }) {
                    H2(attrs = { classes("text-lg", "text-heading", "inline-flex", "items-center", "gap-2") }) {
                        Icon(if (stage == OrderStage.InProgress) Icons.WRENCH else Icons.HANDSHAKE, 18, "text-fg-success")
                        Text(if (stage == OrderStage.InProgress) "The seller is working on it" else "You have a deal")
                    }
                    P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) {
                        Text("Agree the details in chat. When the job is done, mark it completed to unlock your rating.")
                    }
                }
                SuccessButton("Mark as completed", loading = state.completing, disabled = state.completing, icon = Icons.CHECK) {
                    model.onEvent(OrderDetailEvent.Complete)
                }
            }
        }

        stage == OrderStage.Completed -> Card(classes = "p-6") {
            if (state.rated) {
                Div(attrs = { classes("text-center", "space-y-1", "py-2") }) {
                    Div(attrs = { classes("mx-auto", "mb-2", "inline-flex", "items-center", "justify-center", "rounded-full", "bg-success-soft", "text-fg-success"); style { property("width", "48px"); property("height", "48px") } }) { Icon(Icons.CHECK_CIRCLE, 24) }
                    P(attrs = { classes("font-semibold", "text-heading") }) { Text("Thanks for your rating") }
                    P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("It helps other buyers choose well.") }
                }
            } else {
                val seller = o.acceptedResponse?.provider?.name?.ifBlank { null } ?: "the seller"
                H2(attrs = { classes("text-lg", "text-heading", "mb-1") }) { Text("How was $seller?") }
                P(attrs = { classes("text-sm", "text-body-subtle", "mb-4") }) { Text("You can rate each completed order once.") }
                StarPicker(state.stars, state.ratingErrors["rate"]) { model.onEvent(OrderDetailEvent.SetRating(it)) }
                Div(attrs = { classes("space-y-4", "mt-3") }) {
                    TextArea(
                        "Your review (optional)", state.ratingComment, "What was it like to work with this seller?", 3,
                        error = state.ratingErrors["comment"]
                    ) { model.onEvent(OrderDetailEvent.SetRatingComment(it)) }
                    PrimaryButton("Submit rating", loading = state.ratingSubmitting, fullWidth = true, icon = Icons.STAR) {
                        model.onEvent(OrderDetailEvent.SubmitRating)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResponseCard(
    resp: OrderModel.OrderResponse,
    order: OrderModel,
    model: OrderDetailViewModel,
    deciding: Boolean,
    canDecide: Boolean
) {
    val navigator = LocalNavigator.currentOrThrow
    var expanded by remember(resp.id) { mutableStateOf(resp.isAccepted) }
    val provider = resp.provider
    val user = provider.user
    val accepted = resp.isAccepted

    Card(classes = if (accepted) "p-5 border-success-subtle" else if (resp.isDeclined || resp.isWithdrawn) "p-5 opacity-75" else "p-5") {
        Div(attrs = { classes("flex", "items-start", "gap-4") }) {
            Avatar(
                imageUrl = user.image?.takeIf { it.isNotBlank() }?.let { "${com.wadii.utils.Constants.BASE_URL_USER_IMAGES}/$it" },
                initials = provider.name.take(1).uppercase().ifBlank { "S" },
                size = com.wadii.ui.AvatarSize.LG,
                shape = AvatarShape.RoundedSquare
            )
            Div(attrs = { classes("flex-1", "min-w-0") }) {
                Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                    Div(attrs = { classes("min-w-0") }) {
                        Button(attrs = {
                            classes("font-semibold", "text-heading", "text-base", "hover:underline", "bg-transparent", "border-0", "p-0", "cursor-pointer", "text-left")
                            attr("type", "button")
                            onClick { navigator.push(ProviderDetailScreen(provider.id)) }
                        }) { Text(provider.name.ifBlank { "Seller" }) }
                        Div(attrs = { classes("flex", "items-center", "gap-3", "text-xs", "text-body-subtle", "mt-0.5") }) {
                            Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) {
                                Icon(Icons.STAR, 12, "text-fg-warning"); Text(if (provider.rate > 0) provider.rate.to1dp() else "New")
                            }
                            Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) { Icon(Icons.USERS, 12); Text("${provider.followersCount}") }
                        }
                    }
                    when {
                        accepted -> Badge("Accepted", variant = BadgeVariant.Success, pill = true, icon = Icons.CHECK)
                        resp.isDeclined -> Badge("Declined", variant = BadgeVariant.Gray, pill = true)
                        resp.isWithdrawn -> Badge("Withdrawn", variant = BadgeVariant.Gray, pill = true)
                        else -> Badge("New", variant = BadgeVariant.Brand, pill = true)
                    }
                }
                P(attrs = { classes("text-sm", "text-body", "mt-3") }) { Text(resp.comment) }
                if (resp.totalPrice > 0) {
                    P(attrs = { classes("mt-3", "font-display", "font-bold", "text-2xl", "text-heading", "tnum") }) { Text(formatPrice(resp.totalPrice)) }
                } else if (resp.sparePartsPrices.isEmpty()) {
                    P(attrs = { classes("mt-3", "text-xs", "text-body-subtle") }) { Text("No price given. Ask in chat once accepted.") }
                }
            }
        }

        // Accept or decline lives right on the proposal. Chat opens only with the seller you accepted:
        // the server refuses messages between users without an accepted order.
        Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2", "mt-4") }) {
            if (canDecide) {
                PrimaryButton("Accept proposal", loading = deciding, disabled = deciding, icon = Icons.CHECK) {
                    model.onEvent(OrderDetailEvent.AcceptResponse(resp.id.toLong(), order.id))
                }
                DangerButton("Decline", disabled = deciding) {
                    model.onEvent(OrderDetailEvent.DeclineResponse(resp.id.toLong(), order.id))
                }
            }
            if (accepted && order.chatUnlocked && order.isMine) {
                SuccessButton("Chat with seller", icon = Icons.CHAT) { navigator.push(ChatScreen(provider.toChatContent())) }
            }
            if (resp.sparePartsPrices.isNotEmpty() || accepted) {
                GhostButton(if (expanded) "Hide details" else "Price breakdown", icon = if (expanded) Icons.CHEVRON_UP else Icons.CHEVRON_DOWN) { expanded = !expanded }
            }
        }
        if (expanded) {
            Div(attrs = { classes("mt-4", "pt-4", "border-t", "border-default", "space-y-4") }) {
                resp.sparePartsPrices.takeIf { it.isNotEmpty() }?.let { prices ->
                    Div(attrs = { classes("space-y-1.5") }) {
                        prices.forEach { price ->
                            Div(attrs = { classes("flex", "justify-between", "text-sm", "gap-3") }) {
                                Span(attrs = { classes("text-body") }) { Text(price.sparePart.sparePartName) }
                                Span(attrs = { classes("font-medium", "text-heading", "tnum") }) { Text(formatPrice(price.price)) }
                            }
                        }
                        Div(attrs = { classes("flex", "justify-between", "text-sm", "pt-2", "border-t", "border-default") }) {
                            Span(attrs = { classes("font-semibold", "text-heading") }) { Text("Total") }
                            Span(attrs = { classes("font-semibold", "text-heading", "tnum") }) { Text(formatPrice(resp.totalPrice)) }
                        }
                    }
                }
                // Contact details are only for the seller you picked; before that, chat is closed anyway.
                if (accepted) {
                    Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
                        if (user.phone.isNotBlank()) InfoRow("Phone", user.phone, Icons.PHONE)
                        if (user.email.isNotBlank()) InfoRow("Email", user.email, Icons.MAIL)
                        user.city.takeIf { it.name.isNotBlank() }?.let { city -> InfoRow("Based in", "${city.name}, ${city.province.name}", Icons.MAP_PIN) }
                    }
                }
            }
        }
    }
}
