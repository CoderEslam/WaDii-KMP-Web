package com.wadii.features.customer.vehicles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.i18n.tr
import com.wadii.core.timeAgo
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.Plate
import com.wadii.ui.PrimaryButton
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import com.wadii.ui.Ticket
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Customer vehicles CRUD (API_V1 §3). The first vehicle (last used) is the default in new requests. */
class VehiclesScreen : Screen {
    override val key: ScreenKey get() = "VehiclesScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<VehiclesViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("My vehicles"), subtitle = tr("Saved cars are offered first when you request a service."),
            actions = { PrimaryButton(tr("Add vehicle"), icon = Icons.PLUS) { vm.onEvent(VehiclesEvent.Add) } }) {
            StateView(state.vehicles, onRetry = { vm.onEvent(VehiclesEvent.Refresh) }) { vehicles ->
                if (vehicles.isEmpty()) {
                    EmptyState(tr("No vehicles yet"), tr("Add your car once and pick it in every request."), Icons.CAR) {
                        SecondaryButton(tr("Add vehicle"), icon = Icons.PLUS) { vm.onEvent(VehiclesEvent.Add) }
                    }
                } else TicketList {
                    vehicles.forEachIndexed { i, v ->
                        Ticket(if (i == 0) Tone.INFO else Tone.MUTED) {
                            Div(attrs = { cls("row-between") }) {
                                Div(attrs = { cls("row") }) {
                                    Plate(v.label)
                                    if (i == 0) Tag(tr("Default"), Tone.INFO)
                                    v.lastUsedAt?.let { Span(attrs = { cls("small", "muted") }) { Text(tr("Last used {0}", timeAgo(it))) } }
                                }
                                Div(attrs = { cls("row-tight") }) {
                                    QuietButton(tr("Edit"), icon = Icons.PENCIL, small = true) { vm.onEvent(VehiclesEvent.Edit(v)) }
                                    QuietButton(tr("Remove"), icon = Icons.TRASH, small = true) { vm.onEvent(VehiclesEvent.AskDelete(v)) }
                                }
                            }
                        }
                    }
                }
            }
        }

        state.form?.let { form ->
            Dialog(if (form.editingId == null) tr("Add vehicle") else tr("Edit vehicle"), onClose = { vm.onEvent(VehiclesEvent.CloseForm) }, footer = {
                SecondaryButton(tr("Cancel")) { vm.onEvent(VehiclesEvent.CloseForm) }
                Btn(tr("Save vehicle"), BtnKind.PRIMARY, loading = form.saving) { vm.onEvent(VehiclesEvent.Save) }
            }) {
                form.errors["form"]?.let { AlertBox(it, Tone.BAD) }
                TextField(tr("Make"), form.make, { vm.onEvent(VehiclesEvent.FormChanged(form.copy(make = it, errors = form.errors - "make"))) }, error = form.errors["make"], maxLength = 60, required = true)
                TextField(tr("Model"), form.model, { vm.onEvent(VehiclesEvent.FormChanged(form.copy(model = it, errors = form.errors - "model"))) }, error = form.errors["model"], maxLength = 60, required = true)
                NumberField(tr("Year"), form.year, { vm.onEvent(VehiclesEvent.FormChanged(form.copy(year = it, errors = form.errors - "year"))) }, error = form.errors["year"], integer = true, required = true)
            }
        }

        state.deleting?.let { v ->
            ConfirmDialog(tr("Remove {0}?", v.label), tr("It won't be offered in new requests. Requests you already made keep their vehicle details."),
                tr("Remove vehicle"), danger = true, busy = state.deleteBusy,
                onConfirm = { vm.onEvent(VehiclesEvent.ConfirmDelete) }, onCancel = { vm.onEvent(VehiclesEvent.AskDelete(null)) })
        }
    }
}
