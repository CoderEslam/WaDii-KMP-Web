package com.wadii.features.provider.branches

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.provider.Branch
import com.wadii.features.provider.components.dayLabel
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.CheckField
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.PrimaryButton
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import com.wadii.ui.Ticket
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Table
import org.jetbrains.compose.web.dom.Tbody
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Th
import org.jetbrains.compose.web.dom.Thead
import org.jetbrains.compose.web.dom.Tr

/** Branches, capacity and weekly working hours (API_V1 §5). Appointments must fall inside these hours and slots. */
class ProviderBranchesScreen : Screen {
    override val key: ScreenKey get() = "ProviderBranchesScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderBranchesViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Branches and hours"), subtitle = tr("Where you work, when you're open and how many bookings fit in each time slot."),
            actions = { PrimaryButton(tr("Add branch"), icon = Icons.PLUS) { vm.onEvent(ProviderBranchesEvent.Add) } }) {
            StateView(state.branches, onRetry = { vm.onEvent(ProviderBranchesEvent.Refresh) }) { branches ->
                if (branches.isEmpty()) {
                    EmptyState(tr("No branches yet"), tr("Add the place where you do the work. Every offer is tied to a branch, and customers book its time slots."), Icons.MAP_PIN) {
                        SecondaryButton(tr("Add branch"), icon = Icons.PLUS) { vm.onEvent(ProviderBranchesEvent.Add) }
                    }
                } else TicketList { branches.forEach { BranchRow(it, vm::onEvent) } }
            }
        }

        state.form?.let { BranchDialog(it, vm::onEvent) }
        state.hours?.let { HoursDialog(it, vm::onEvent) }
    }
}

@Composable
private fun BranchRow(b: Branch, onEvent: (ProviderBranchesEvent) -> Unit) {
    Ticket(if (b.active) Tone.OK else Tone.MUTED) {
        Div(attrs = { cls("stack") }) {
            Div(attrs = { cls("row-between") }) {
                Span(attrs = { cls("ticket-title") }) { Text(b.name) }
                Tag(if (b.active) tr("Active") else tr("Inactive"), if (b.active) Tone.OK else Tone.MUTED)
            }
            KeyValues(listOf(
                tr("Governorate") to Catalog.areaName(b.areaId),
                tr("Address") to b.address,
                tr("Phone") to b.phone,
                tr("Service radius") to b.serviceRadiusKm?.let { tr("{0} km", it) },
                tr("Capacity") to tr("Up to {0} bookings in each {1}-minute slot", b.maxBookingsPerSlot, b.slotMinutes)
            ))
            if (b.hours.isEmpty()) AlertBox(tr("No working hours yet. Customers can't book this branch until you add them."), Tone.WARN)
            else HoursTable(b)
            Div(attrs = { cls("row-tight") }) {
                SecondaryButton(tr("Edit hours"), icon = Icons.CLOCK, small = true) { onEvent(ProviderBranchesEvent.EditHours(b)) }
                QuietButton(tr("Edit branch"), icon = Icons.PENCIL, small = true) { onEvent(ProviderBranchesEvent.Edit(b)) }
            }
        }
    }
}

@Composable
private fun HoursTable(b: Branch) {
    val byDay = b.hours.associateBy { it.dayOfWeek }
    Div(attrs = { cls("table-wrap") }) {
        Table(attrs = { cls("table") }) {
            Thead { Tr { Th { Text(tr("Day")) }; Th(attrs = { cls("n") }) { Text(tr("Hours")) } } }
            Tbody {
                (1..7).forEach { d ->
                    val h = byDay[d]
                    Tr {
                        Td { Text(dayLabel(d)) }
                        Td(attrs = { cls("n") }) { if (h != null) Text("${h.opensAt}–${h.closesAt}") else Span(attrs = { cls("muted") }) { Text(tr("Closed")) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun BranchDialog(f: BranchForm, onEvent: (ProviderBranchesEvent) -> Unit) {
    val change: (BranchForm) -> Unit = { onEvent(ProviderBranchesEvent.FormChanged(it)) }
    Dialog(if (f.editingId == null) tr("Add branch") else tr("Edit branch"), onClose = { onEvent(ProviderBranchesEvent.CloseForm) }, wide = true, footer = {
        SecondaryButton(tr("Cancel")) { onEvent(ProviderBranchesEvent.CloseForm) }
        Btn(tr("Save branch"), BtnKind.PRIMARY, loading = f.saving) { onEvent(ProviderBranchesEvent.Save) }
    }) {
        f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
        TextField(tr("Branch name"), f.name, { change(f.copy(name = it, errors = f.errors - "name")) }, error = f.errors["name"], required = true, maxLength = 120)
        Div(attrs = { cls("grid-2") }) {
            SelectField(tr("Governorate"), f.areaId, Catalog.areas.map { it.id.toString() to it.name }, { change(f.copy(areaId = it, errors = f.errors - "areaId")) },
                error = f.errors["areaId"], required = true, emptyLabel = tr("Pick a governorate"))
            TextField(tr("Phone"), f.phone, { change(f.copy(phone = it, errors = f.errors - "phone")) }, type = "tel", error = f.errors["phone"], required = true)
        }
        TextField(tr("Address"), f.address, { change(f.copy(address = it, errors = f.errors - "address")) }, error = f.errors["address"], required = true, maxLength = 255)
        Div(attrs = { cls("grid-2") }) {
            TextField(tr("Latitude (optional)"), f.latitude, { change(f.copy(latitude = it, errors = f.errors - "latitude" - "longitude")) },
                inputMode = "decimal", error = f.errors["latitude"], placeholder = "30.0444")
            TextField(tr("Longitude (optional)"), f.longitude, { change(f.copy(longitude = it, errors = f.errors - "latitude" - "longitude")) },
                inputMode = "decimal", error = f.errors["longitude"], placeholder = "31.2357")
        }
        Muted(tr("With a location, customers see the distance to you. Enter both or neither."))
        NumberField(tr("Service radius in km (optional)"), f.serviceRadiusKm, { change(f.copy(serviceRadiusKm = it, errors = f.errors - "serviceRadiusKm")) },
            error = f.errors["serviceRadiusKm"], integer = true, hint = tr("1 to 200 km. How far from this branch you take requests."))
        Div(attrs = { cls("grid-2") }) {
            NumberField(tr("Slot length (minutes)"), f.slotMinutes, { change(f.copy(slotMinutes = it, errors = f.errors - "slotMinutes")) },
                error = f.errors["slotMinutes"], required = true, integer = true, hint = tr("15 to 480."))
            NumberField(tr("Bookings per slot"), f.maxBookingsPerSlot, { change(f.copy(maxBookingsPerSlot = it, errors = f.errors - "maxBookingsPerSlot")) },
                error = f.errors["maxBookingsPerSlot"], required = true, integer = true, hint = tr("1 to 50. E.g. the number of bays."))
        }
        val slot = f.slotMinutes.toIntOrNull()
        val max = f.maxBookingsPerSlot.toIntOrNull()
        if (slot != null && max != null) Muted(tr("Customers can book up to {0} jobs starting in each {1}-minute slot.", max, slot))
        CheckField(tr("Branch is active"), f.active, { change(f.copy(active = it)) }, hint = tr("Inactive branches can't be picked for new offers."))
    }
}

@Composable
private fun HoursDialog(f: HoursForm, onEvent: (ProviderBranchesEvent) -> Unit) {
    Dialog(tr("Working hours: {0}", f.branchName), onClose = { onEvent(ProviderBranchesEvent.CloseHours) }, wide = true, footer = {
        SecondaryButton(tr("Cancel")) { onEvent(ProviderBranchesEvent.CloseHours) }
        Btn(tr("Save hours"), BtnKind.PRIMARY, loading = f.saving) { onEvent(ProviderBranchesEvent.SaveHours) }
    }) {
        Muted(tr("Times are Cairo time. Days left closed can't be booked."))
        f.days.forEach { d ->
            fun set(row: DayRow) =
                onEvent(ProviderBranchesEvent.HoursChanged(f.copy(days = f.days.map { if (it.dayOfWeek == d.dayOfWeek) row else it }, errors = f.errors - d.dayOfWeek)))
            Div(attrs = { cls("stack-sm") }) {
                Div(attrs = { cls("row", "row-top") }) {
                    Div(attrs = { style { property("min-width", "140px") } }) {
                        CheckField(dayLabel(d.dayOfWeek), d.open, { set(d.copy(open = it)) }, hint = if (d.open) tr("Open") else tr("Closed"))
                    }
                    if (d.open) {
                        Div(attrs = { cls("grow") }) { TextField(tr("{0}: opens", dayLabel(d.dayOfWeek)), d.opensAt, { set(d.copy(opensAt = it)) }, type = "time") }
                        Div(attrs = { cls("grow") }) { TextField(tr("{0}: closes", dayLabel(d.dayOfWeek)), d.closesAt, { set(d.copy(closesAt = it)) }, type = "time") }
                    }
                }
                f.errors[d.dayOfWeek]?.let { Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(it) } }
            }
        }
    }
}
