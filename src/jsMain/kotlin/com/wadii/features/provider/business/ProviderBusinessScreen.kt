package com.wadii.features.provider.business

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ProviderApplication
import com.wadii.features.provider.application.ProviderApplicationScreen
import com.wadii.features.provider.components.CategoryChecklist
import com.wadii.features.provider.components.selectableCategories
import com.wadii.ui.AlertBox
import com.wadii.ui.CheckField
import com.wadii.ui.ErrorBox
import com.wadii.ui.IconButton
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Business profile (API_V1 §5): accepting orders, contact, services, vehicle support and the versioned policy. */
class ProviderBusinessScreen : Screen {
    override val key: ScreenKey get() = "ProviderBusinessScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderBusinessViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Business profile"), subtitle = tr("What customers see about your workshop, and the terms you work by.")) {
            val profile = state.profile
            if (profile is RequestState.Error && profile.apiCode == "PROVIDER_NOT_ACTIVE") {
                NotActive(profile.message) { navigator.push(ProviderApplicationScreen()) }
                return@Page
            }
            StateView(profile, onRetry = { vm.onEvent(ProviderBusinessEvent.Refresh) }) { p ->
                ProfileSection(state, p, vm::onEvent)
                ServicesSection(state, p, vm::onEvent)
            }
            SupportSection(state, vm::onEvent)
            PolicySection(state, vm::onEvent)
        }
    }
}

@Composable
private fun NotActive(message: String, onOpenApplication: () -> Unit) {
    AlertBox(tr("Business settings open once WaDii has verified your application and your provider account is active."), Tone.WARN, title = message) {
        Div { SecondaryButton(tr("View application"), icon = Icons.BADGE_CHECK, small = true, onClick = onOpenApplication) }
    }
}

@Composable
private fun ProfileSection(state: ProviderBusinessState, p: ProviderApplication, onEvent: (ProviderBusinessEvent) -> Unit) {
    Sheet(p.businessName, actions = {
        Tag(p.applicationStatus.label, p.applicationStatus.tone)
        Tag(p.providerStatus.label, p.providerStatus.tone)
    }) {
        Div(attrs = { cls("stack") }) {
            Div(attrs = { cls("stack-sm") }) {
                CheckField(tr("Accepting new orders"), p.acceptingOrders, { if (!state.togglingAccepting) onEvent(ProviderBusinessEvent.AcceptingOrders(it)) },
                    hint = if (p.acceptingOrders) tr("You receive new requests that match your services.") else tr("Paused: you won't be invited to new requests. Orders you already have continue."),
                    enabled = !state.togglingAccepting)
                Tag(if (p.acceptingOrders) tr("Accepting orders") else tr("Paused"), if (p.acceptingOrders) Tone.OK else Tone.WARN)
            }
            KeyValues(listOf(tr("Governorate") to Catalog.areaName(p.areaId), tr("Workshop address") to p.address))
            state.profileErrors["form"]?.let { AlertBox(it, Tone.BAD) }
            TextAreaField(tr("Description"), state.description, { onEvent(ProviderBusinessEvent.Description(it)) }, rows = 3, maxLength = 2000,
                error = state.profileErrors["description"], hint = tr("Customers see this on your provider card."))
            TextField(tr("Business phone"), state.phone, { onEvent(ProviderBusinessEvent.Phone(it)) }, type = "tel", error = state.profileErrors["phone"],
                required = true, autocomplete = "tel")
            Div(attrs = { cls("form-actions") }) {
                SecondaryButton(tr("Save profile"), loading = state.savingProfile) { onEvent(ProviderBusinessEvent.SaveProfile) }
            }
        }
    }
}

@Composable
private fun ServicesSection(state: ProviderBusinessState, p: ProviderApplication, onEvent: (ProviderBusinessEvent) -> Unit) {
    Sheet(tr("Services")) {
        Div(attrs = { cls("stack") }) {
            Muted(tr("You're invited only to requests in these categories."))
            CategoryChecklist(tr("Services you offer"), selectableCategories(p.categories), state.services, state.servicesError) { id, on ->
                onEvent(ProviderBusinessEvent.ToggleService(id, on))
            }
            Div(attrs = { cls("form-actions") }) {
                SecondaryButton(tr("Save services"), loading = state.savingServices) { onEvent(ProviderBusinessEvent.SaveServices) }
            }
        }
    }
}

@Composable
private fun SupportSection(state: ProviderBusinessState, onEvent: (ProviderBusinessEvent) -> Unit) {
    Sheet(tr("Vehicles you work on")) {
        when (val s = state.support) {
            is RequestState.Idle, is RequestState.Loading -> Skeleton(rows = 2, blocks = false)
            is RequestState.Error -> ErrorBox(s.message) { onEvent(ProviderBusinessEvent.Refresh) }
            is RequestState.Success -> Div(attrs = { cls("stack") }) {
                val rows = state.supportRows
                if (rows.isEmpty()) AlertBox(tr("No limits set: you support all vehicles. Add rows only if you work on specific makes or years."), Tone.INFO)
                else Muted(tr("You're invited only for these vehicles. Remove every row to support all vehicles."))
                rows.forEachIndexed { i, row ->
                    fun set(r: SupportRow) = onEvent(ProviderBusinessEvent.SupportRows(rows.mapIndexed { j, old -> if (j == i) r else old }))
                    Div(attrs = { cls("row", "row-top") }) {
                        Div(attrs = { cls("grow") }) { TextField(tr("Make"), row.make, { set(row.copy(make = it)) }, maxLength = 60, required = true) }
                        Div(attrs = { cls("grow") }) { TextField(tr("Model (optional)"), row.model, { set(row.copy(model = it)) }, maxLength = 60) }
                        Div(attrs = { style { property("width", "110px") } }) { NumberField(tr("From year"), row.yearFrom, { set(row.copy(yearFrom = it)) }, integer = true) }
                        Div(attrs = { style { property("width", "110px") } }) { NumberField(tr("To year"), row.yearTo, { set(row.copy(yearTo = it)) }, integer = true) }
                        IconButton(Icons.TRASH, tr("Remove row {0}", i + 1)) { onEvent(ProviderBusinessEvent.SupportRows(rows.filterIndexed { j, _ -> j != i })) }
                    }
                }
                state.supportError?.let { Span(attrs = { cls("small", "t-bad"); attr("role", "alert") }) { Text(it) } }
                Div(attrs = { cls("row-between") }) {
                    QuietButton(tr("Add vehicle"), icon = Icons.PLUS, small = true) { onEvent(ProviderBusinessEvent.SupportRows(rows + SupportRow())) }
                    SecondaryButton(tr("Save vehicle support"), loading = state.savingSupport) { onEvent(ProviderBusinessEvent.SaveSupport) }
                }
            }
        }
    }
}

@Composable
private fun PolicySection(state: ProviderBusinessState, onEvent: (ProviderBusinessEvent) -> Unit) {
    Sheet(tr("Policy")) {
        when (val s = state.policy) {
            is RequestState.Idle, is RequestState.Loading -> Skeleton(rows = 3, blocks = false)
            is RequestState.Error -> ErrorBox(s.message) { onEvent(ProviderBusinessEvent.Refresh) }
            is RequestState.Success -> Div(attrs = { cls("stack") }) {
                val current = s.data
                if (current == null) AlertBox(tr("You haven't published a policy yet. Customers see it before they accept your offer."), Tone.WARN)
                else Muted(tr("Current version {0}, saved {1}.", current.version, formatDateTime(current.createdAt)))
                Muted(tr("Saving creates a new version. Orders keep the version that applied when they were accepted."))
                val f = state.policyForm
                val change: (PolicyForm) -> Unit = { onEvent(ProviderBusinessEvent.PolicyChanged(it)) }
                TextAreaField(tr("Cancellation terms"), f.cancellationTerms, { change(f.copy(cancellationTerms = it, errors = f.errors - "cancellationTerms")) },
                    error = f.errors["cancellationTerms"], required = true, rows = 3, maxLength = 4000)
                TextAreaField(tr("No-show terms"), f.noShowTerms, { change(f.copy(noShowTerms = it, errors = f.errors - "noShowTerms")) },
                    error = f.errors["noShowTerms"], required = true, rows = 3, maxLength = 4000)
                TextAreaField(tr("Service conditions"), f.serviceConditions, { change(f.copy(serviceConditions = it, errors = f.errors - "serviceConditions")) },
                    error = f.errors["serviceConditions"], required = true, rows = 3, maxLength = 4000)
                TextAreaField(tr("Return terms"), f.returnTerms, { change(f.copy(returnTerms = it, errors = f.errors - "returnTerms")) },
                    error = f.errors["returnTerms"], required = true, rows = 3, maxLength = 4000)
                Div(attrs = { cls("form-actions") }) {
                    SecondaryButton(tr("Save as new version"), loading = state.savingPolicy) { onEvent(ProviderBusinessEvent.SavePolicy) }
                }
            }
        }
    }
}
