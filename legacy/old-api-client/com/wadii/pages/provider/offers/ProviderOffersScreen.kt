package com.wadii.pages.provider.offers

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.domain.model.offers.OfferResponse
import com.wadii.domain.model.service.Service
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.Modal
import com.wadii.ui.ModalVariant
import com.wadii.ui.PageHeader
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.TextArea
import com.wadii.utils.RequestValidators
import com.wadii.utils.isExpired
import org.jetbrains.compose.web.dom.*

class ProviderOffersScreen : Screen {
    @Composable
    override fun Content() {
        val model = koinScreenModel<ProviderOffersViewModel>()
        val state by model.state.collectAsState()
        val myProviderId = AppState.user?.provider?.id

        Div(attrs = { classes("space-y-6") }) {
            PageHeader("My deals", "New deal", actionIcon = Icons.PLUS, subtitle = "Promotions buyers see on your shop page and on the home screen.") {
                model.onEvent(ProviderOffersEvent.ShowModal(null))
            }

            when {
                state.isLoading && state.offers.isEmpty() -> LoadingSkeletons(3, "h-36")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                else -> {
                    // /offers/show-all returns every seller's deals; a seller only manages their own.
                    val mine = state.offers.filter { myProviderId == null || it.provider.id == myProviderId }
                    if (mine.isEmpty()) {
                        EmptyState(Icons.TAG, "No deals yet", "A deal with an end date and the services it covers. Buyers can save it and follow you.", actionLabel = "Create your first deal") {
                            model.onEvent(ProviderOffersEvent.ShowModal(null))
                        }
                    } else {
                        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4", "stagger") }) {
                            mine.forEach { offer ->
                                val expired = isExpired(offer.endDate)
                                Card(classes = if (expired) "p-5 opacity-75" else "p-5") {
                                    Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                                        Div(attrs = { classes("flex-1", "min-w-0") }) {
                                            Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                                                P(attrs = { classes("font-semibold", "text-heading", "text-base") }) { Text(offer.title) }
                                                if (expired) Badge("Expired", variant = BadgeVariant.Gray, pill = true) else Badge("Live", variant = BadgeVariant.Success, pill = true)
                                            }
                                            P(attrs = { classes("text-sm", "text-body", "mt-1") }) { Text(offer.description) }
                                            if (offer.services.isNotEmpty()) {
                                                Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3") }) {
                                                    offer.services.forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                                                }
                                            }
                                            P(attrs = { classes("text-xs", "text-body-subtle", "mt-3", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 12); Text("Until ${offer.endDate.take(10)}") }
                                        }
                                        Div(attrs = { classes("flex", "gap-1", "flex-shrink-0") }) {
                                            IconButton(Icons.PENCIL, "Edit deal") { model.onEvent(ProviderOffersEvent.ShowModal(offer)) }
                                            IconButton(Icons.TRASH, "Delete deal", danger = true) { model.onEvent(ProviderOffersEvent.Delete(offer.id.toLong())) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Modal(
                        open = state.showModal,
                        title = if (state.editOffer != null) "Edit deal" else "New deal",
                        variant = ModalVariant.Form,
                        onDismiss = { model.onEvent(ProviderOffersEvent.CloseModal) }
                    ) {
                        OfferModalContent(
                            offer = state.editOffer,
                            services = state.services,
                            saving = state.saving,
                            onClose = { model.onEvent(ProviderOffersEvent.CloseModal) },
                            onSave = { title, desc, endDate, selectedServices ->
                                model.onEvent(ProviderOffersEvent.Save(state.editOffer, title, desc, endDate, selectedServices))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfferModalContent(
    offer: OfferResponse?,
    services: List<Service>,
    saving: Boolean,
    onClose: () -> Unit,
    onSave: (String, String, String, Set<Long>) -> Unit
) {
    var title by remember(offer?.id) { mutableStateOf(offer?.title ?: "") }
    var description by remember(offer?.id) { mutableStateOf(offer?.description ?: "") }
    var endDate by remember(offer?.id) { mutableStateOf(offer?.endDate?.take(10) ?: "") }
    // Editing keeps the deal's own services; a new deal starts with the seller's full list selected.
    var selectedServices by remember(offer?.id) {
        mutableStateOf(
            offer?.services?.map { it.id }?.toSet()?.takeIf { it.isNotEmpty() }
                ?: services.map { it.id }.toSet()
        )
    }
    var errors by remember(offer?.id) { mutableStateOf<Map<String, String>>(emptyMap()) }

    InputField("Title", title, "10% off brake service", required = true, error = errors["title"]) { title = it; errors = errors - "title" }
    TextArea("Description", description, "What the buyer gets and any conditions.", rows = 3, required = true, error = errors["description"]) { description = it; errors = errors - "description" }
    InputField("Ends on", endDate, type = "date", required = true, leadingIcon = Icons.CALENDAR, error = errors["endDate"], hint = "The deal disappears for buyers after this day.") { endDate = it; errors = errors - "endDate" }
    if (services.isNotEmpty()) {
        Div {
            P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text("Applies to") }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                services.forEach { s ->
                    val sel = s.id in selectedServices
                    Chip(s.name, active = sel, icon = if (sel) Icons.CHECK else null) {
                        selectedServices = if (sel) selectedServices - s.id else selectedServices + s.id
                    }
                }
            }
        }
    }
    Div(attrs = { classes("flex", "gap-2", "pt-2") }) {
        SecondaryButton("Cancel", fullWidth = true) { onClose() }
        PrimaryButton(if (offer != null) "Save changes" else "Publish deal", loading = saving, fullWidth = true) {
            // Show every problem next to its field; the view model re-checks before sending.
            val found = RequestValidators.offer(title, description, endDate, AppState.user?.provider?.id ?: 0L, offer?.id)
            errors = found
            if (found.isNotEmpty()) return@PrimaryButton
            onSave(title, description, endDate, selectedServices)
        }
    }
}
