package com.wadii.pages.provider.respond

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.model.order.OrderModel
import com.wadii.pages.provider.orders.ProviderOrdersScreen
import com.wadii.pages.shared.chat.ChatScreen
import com.wadii.screens.orders.OrderProgress
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.StageBadge
import com.wadii.screens.orders.canStart
import com.wadii.screens.orders.chatUnlocked
import com.wadii.screens.orders.isAccepted
import com.wadii.screens.orders.isDeclined
import com.wadii.screens.orders.isOpen
import com.wadii.screens.orders.isPending
import com.wadii.screens.orders.isWithdrawn
import com.wadii.screens.orders.stage
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.BackButton
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.DangerButton
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InfoRow
import com.wadii.ui.LoadingScreen
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SuccessButton
import com.wadii.ui.TextArea
import com.wadii.utils.formatPrice
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.dom.*
import org.koin.core.parameter.parametersOf

class RespondToOrderScreen(val orderId: Int) : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<RespondToOrderViewModel> { parametersOf(orderId) }
        val state by model.state.collectAsState()

        if (state.submitted) {
            LaunchedEffect(Unit) { navigator.replaceAll(ProviderOrdersScreen()) }
            return
        }

        Div(attrs = { classes("max-w-3xl", "mx-auto", "space-y-6") }) {
            BackButton("Back to orders") { navigator.pop() }

            when {
                state.isLoading -> LoadingScreen()

                state.order.id != 0 -> {
                    val o = state.order
                    val stage = o.stage()
                    val myProviderId = AppState.user?.provider?.id
                    val mine = o.responses.firstOrNull { it.provider.id == myProviderId } ?: o.responses.firstOrNull()

                    if (state.error.isNotBlank()) Alert(variant = AlertVariant.Danger, body = state.error)

                    OrderSummary(o, stage)

                    when {
                        // The customer picked this provider: the job is theirs.
                        mine != null && mine.isAccepted -> WonCard(o, state, model, navigator)

                        // A pending answer on an open order can still be changed or withdrawn.
                        mine != null && mine.isPending && o.isOpen ->
                            if (state.editing) {
                                ResponseForm(o, state, model, orderId, title = "Edit your proposal", submitLabel = "Save changes", onCancel = { model.onEvent(RespondToOrderEvent.CancelEdit) })
                            } else {
                                MyResponseCard(mine, state, model)
                            }

                        // Answered, but the customer chose someone else, declined it, or it was withdrawn.
                        mine != null -> Alert(
                            variant = if (mine.isDeclined || mine.isWithdrawn) AlertVariant.Warning else AlertVariant.Brand,
                            heading = when {
                                mine.isDeclined -> "The buyer chose someone else"
                                mine.isWithdrawn -> "You withdrew this proposal"
                                else -> "This proposal is no longer active"
                            },
                            body = when {
                                mine.isDeclined -> "Your proposal was declined. You can't answer this order again."
                                mine.isWithdrawn -> "A withdrawn proposal can't be re-sent."
                                else -> "The order is ${stage.label.lowercase()}."
                            }
                        )

                        // Not answered yet and still open: the form.
                        o.isOpen -> ResponseForm(o, state, model, orderId, title = "Send your proposal", submitLabel = "Send proposal", onCancel = null)

                        else -> Alert(
                            variant = AlertVariant.Warning,
                            body = if (stage == OrderStage.Cancelled) "The buyer cancelled this order." else "This order is no longer open for proposals."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderSummary(o: OrderModel, stage: OrderStage) {
    Card(classes = "p-6") {
        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3") }) {
            Div {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "tnum") }) { Text("Order #${o.id}") }
                H1(attrs = { classes("text-2xl", "md:text-3xl", "text-heading", "mt-1") }) { Text(o.carModelYear) }
            }
            StageBadge(stage)
        }
        Div(attrs = { classes("mt-5") }) { OrderProgress(stage) }
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-4", "mt-6") }) {
            InfoRow("Buyer", "${o.user.firstName} ${o.user.lastName}".trim().ifBlank { "Buyer" }, Icons.USER)
            if (o.latitude != null && o.longitude != null) InfoRow("Location", "Shared by the buyer (see link below)", Icons.MAP_PIN)
            if (o.date.isNotBlank()) InfoRow("Needed by", o.date.take(10), Icons.CALENDAR)
            if (o.comment.isNotBlank()) InfoRow("What they need", o.comment, Icons.FILE)
            o.user.city?.takeIf { it.name.isNotBlank() }?.let { InfoRow("Area", it.name, Icons.MAP_PIN) }
            if (o.providerId != null) InfoRow("Routing", "Sent to you directly", Icons.ZAP)
        }
        if (o.latitude != null && o.longitude != null) {
            A(href = "https://www.google.com/maps/search/?api=1&query=${o.latitude},${o.longitude}", attrs = {
                classes("inline-flex", "items-center", "gap-1.5", "mt-4", "text-sm", "font-medium", "text-fg-brand", "hover:underline", "min-h-8")
                attr("target", "_blank"); attr("rel", "noopener noreferrer")
            }) { Icon(Icons.MAP_PIN, 14); Text("Open the buyer's location in Maps"); Icon(Icons.EXTERNAL, 12) }
        }
        o.services.takeIf { it.isNotEmpty() }?.let { svcs ->
            Div(attrs = { classes("mt-5") }) {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text("Services") }
                Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) { svcs.forEach { s -> Badge(s.name, variant = BadgeVariant.Brand, pill = true) } }
            }
        }
        o.spareParts.takeIf { it.isNotEmpty() }?.let { parts ->
            Div(attrs = { classes("mt-5") }) {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle", "mb-1.5") }) { Text("Parts to price") }
                Ul(attrs = { classes("space-y-1") }) {
                    parts.forEach { sp -> Li(attrs = { classes("text-sm", "text-heading", "inline-flex", "items-center", "gap-2", "w-full") }) { Icon(Icons.COG, 14, "text-body-subtle"); Text(sp.sparePartName) } }
                }
            }
        }
    }
}

/** The pending answer, with edit and withdraw. */
@Composable
private fun MyResponseCard(mine: OrderModel.OrderResponse, state: RespondToOrderState, model: RespondToOrderViewModel) {
    Card(classes = "p-6") {
        Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "mb-3") }) {
            H2(attrs = { classes("text-lg", "text-heading") }) { Text("Your proposal") }
            Badge("Waiting for the buyer", variant = BadgeVariant.Warning, pill = true, icon = Icons.HOURGLASS)
        }
        P(attrs = { classes("text-sm", "text-body") }) { Text(mine.comment) }
        if (mine.sparePartsPrices.isNotEmpty()) {
            Div(attrs = { classes("mt-4", "space-y-1.5") }) {
                mine.sparePartsPrices.forEach { price ->
                    Div(attrs = { classes("flex", "justify-between", "text-sm") }) {
                        Span(attrs = { classes("text-body") }) { Text(price.sparePart.sparePartName) }
                        Span(attrs = { classes("font-medium", "text-heading", "tnum") }) { Text(formatPrice(price.price)) }
                    }
                }
                Div(attrs = { classes("flex", "justify-between", "pt-2", "border-t", "border-default") }) {
                    Span(attrs = { classes("font-semibold", "text-heading") }) { Text("Total") }
                    Span(attrs = { classes("font-display", "font-bold", "text-xl", "text-heading", "tnum") }) { Text(formatPrice(mine.totalPrice)) }
                }
            }
        }
        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-5") }) {
            SecondaryButton("Edit", icon = Icons.PENCIL, disabled = state.busy) { model.onEvent(RespondToOrderEvent.StartEdit) }
            DangerButton("Withdraw", loading = state.busy, disabled = state.busy) { model.onEvent(RespondToOrderEvent.Withdraw) }
        }
        P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) { Text("Withdrawing is final: you can't answer this order again afterwards.") }
    }
}

/** The customer chose this provider: chat with them and run the job. */
@Composable
private fun WonCard(
    o: OrderModel,
    state: RespondToOrderState,
    model: RespondToOrderViewModel,
    navigator: cafe.adriel.voyager.navigator.Navigator
) {
    val stage = o.stage()
    Card(classes = "p-6 border-success-subtle") {
        Div(attrs = { classes("flex", "items-start", "gap-4") }) {
            Div(attrs = {
                classes("inline-flex", "items-center", "justify-center", "rounded-full", "bg-success-soft", "text-fg-success", "flex-shrink-0")
                style { property("width", "44px"); property("height", "44px") }
            }) { Icon(if (stage == OrderStage.Completed) Icons.FLAG else if (stage == OrderStage.InProgress) Icons.WRENCH else Icons.TROPHY, 22) }
            Div(attrs = { classes("flex-1", "space-y-3") }) {
                H2(attrs = { classes("text-lg", "text-heading") }) {
                    Text(
                        when (stage) {
                            OrderStage.Accepted -> "You got the job"
                            OrderStage.InProgress -> "Job in progress"
                            OrderStage.Completed -> "Job completed"
                            else -> "Your proposal"
                        }
                    )
                }
                P(attrs = { classes("text-sm", "text-body-subtle") }) {
                    Text(
                        when (stage) {
                            OrderStage.Accepted -> "The buyer accepted your proposal. Agree the details in chat, then start the job."
                            OrderStage.InProgress -> "The buyer marks the order completed when the job is done."
                            OrderStage.Completed -> "The buyer closed this order and can now rate your work."
                            else -> "This order is no longer active."
                        }
                    )
                }
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                    if (o.chatUnlocked) {
                        SecondaryButton("Chat with ${o.user.firstName.ifBlank { "buyer" }}", icon = Icons.CHAT) { navigator.push(ChatScreen(o.customerChatContact())) }
                    }
                    if (o.canStart) {
                        PrimaryButton("Start the job", loading = state.busy, disabled = state.busy, icon = Icons.PLAY) {
                            model.onEvent(RespondToOrderEvent.StartJob)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResponseForm(
    o: OrderModel,
    state: RespondToOrderState,
    model: RespondToOrderViewModel,
    orderId: Int,
    title: String,
    submitLabel: String,
    onCancel: (() -> Unit)?
) {
    val total = state.prices.sumOf { it.second.toDoubleOrNull() ?: 0.0 }
    Card(classes = "p-6") {
        H2(attrs = { classes("text-lg", "text-heading", "mb-1") }) { Text(title) }
        P(attrs = { classes("text-sm", "text-body-subtle", "mb-5") }) { Text("The buyer compares proposals side by side, so be specific about availability and timing.") }
        Form(attrs = {
            classes("space-y-5")
            addEventListener("submit") { it.preventDefault(); model.onEvent(RespondToOrderEvent.Submit(orderId)) }
        }) {
            TextArea(
                "Your message to the buyer",
                state.comment,
                "Example: parts in stock, can do it tomorrow morning, 1-year warranty.",
                4,
                required = true,
                error = state.fieldErrors["comment"]
            ) { model.onEvent(RespondToOrderEvent.SetComment(it)) }
            if (state.prices.isNotEmpty()) {
                Div {
                    P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text("Price per part") }
                    state.fieldErrors.entries.firstOrNull { it.key.startsWith("price") }?.let { e ->
                        P(attrs = { classes("field-error", "mb-2"); attr("role", "alert") }) { Text(e.value) }
                    }
                    Div(attrs = { classes("space-y-2") }) {
                        o.spareParts.forEachIndexed { i, sp ->
                            Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                                Span(attrs = { classes("flex-1", "text-sm", "text-heading") }) { Text(sp.sparePartName) }
                                Div(attrs = { classes("relative"); style { property("width", "160px") } }) {
                                    Span(attrs = {
                                        classes("absolute", "left-3", "top-1/2", "-translate-y-1/2", "text-body-subtle", "text-xs", "font-semibold", "pointer-events-none")
                                    }) { Text("EGP") }
                                    Input(type = InputType.Text, attrs = {
                                        classes(
                                            "w-full", "pl-12", "pr-3", "py-2", "min-h-11", "border", "border-default-medium", "rounded-neu-default",
                                            "bg-surface", "text-sm", "text-heading", "tnum",
                                            "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand"
                                        )
                                        if (state.fieldErrors["price$i"] != null) attr("aria-invalid", "true")
                                        attr("aria-label", "Price for ${sp.sparePartName}")
                                        attr("placeholder", "0.00")
                                        attr("type", "number"); attr("min", "0"); attr("step", "0.01"); attr("inputmode", "decimal")
                                        value(state.prices.getOrNull(i)?.second ?: "")
                                        onInput { model.onEvent(RespondToOrderEvent.SetPrice(i, it.value)) }
                                    })
                                }
                            }
                        }
                    }
                    Div(attrs = { classes("flex", "justify-between", "items-center", "mt-3", "pt-3", "border-t", "border-default") }) {
                        Span(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text("Total the buyer sees") }
                        Span(attrs = { classes("font-display", "font-bold", "text-xl", "text-heading", "tnum") }) { Text(formatPrice(total)) }
                    }
                }
            }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                Div(attrs = { classes("flex-1", "min-w-48") }) {
                    PrimaryButton(submitLabel, loading = state.submitting, fullWidth = true, icon = Icons.SEND) {
                        model.onEvent(RespondToOrderEvent.Submit(orderId))
                    }
                }
                onCancel?.let { GhostButton("Cancel", disabled = state.submitting) { it() } }
            }
        }
    }
}
