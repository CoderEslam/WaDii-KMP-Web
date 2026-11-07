package com.wadii.features.admin.catalog

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.session.Permission
import com.wadii.core.i18n.tr
import com.wadii.core.session.PermissionManager
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.catalog.ReasonAppliesTo
import com.wadii.domain.shared.NamedRef
import com.wadii.features.admin.common.NoAccess
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*

/** Reference data (§4): services, locations, car types, spare-part suggestions and cancellation reasons. */
class AdminCatalogScreen : Screen {
    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.MANAGE_CATALOG)) {
            PageHeader(tr("Catalog"))
            NoAccess(tr("the catalog"), tr("Content and super admins"))
            return
        }
        val vm = koinScreenModel<AdminCatalogViewModel>()
        val state by vm.state.collectAsState()
        val tabs = CatalogTab.entries
        val on: (AdminCatalogEvent) -> Unit = { vm.onEvent(it) }

        PageHeader(tr("Catalog"), subtitle = tr("The lists everyone picks from. Changes apply to new orders and profiles right away."))

        Reveal(classes = "space-y-5") {
            Div(attrs = { classes("overflow-x-auto", "-mx-4", "px-4") }) {
                Tabs(tabs.map { it.label }, tabs.indexOf(state.tab), { on(AdminCatalogEvent.Tab(tabs[it])) })
            }
            Div {
                when (state.tab) {
                    CatalogTab.SERVICES -> ServicesTab(state, on)
                    CatalogTab.LOCATIONS -> LocationsTab(state, on)
                    CatalogTab.CAR_TYPES -> SimpleListTab(
                        state.carTypes, tr("Car types"), tr("Customers pick one when they order."), tr("New car type"), tr("e.g. {0}", tr("Hyundai")),
                        CatalogAction.CAR_TYPE, state, Icons.CAR, { on(AdminCatalogEvent.Reload) }
                    ) { on(AdminCatalogEvent.AddCarType(it)) }
                    CatalogTab.SPARE_PARTS -> SimpleListTab(
                        state.spareParts, tr("Spare-part suggestions"), tr("Suggested while customers type parts; they can still write their own."),
                        tr("New suggestion"), tr("e.g. {0}", tr("Brake pads")), CatalogAction.SPARE_PART, state, Icons.WRENCH, { on(AdminCatalogEvent.Reload) }
                    ) { on(AdminCatalogEvent.AddSparePart(it)) }
                    CatalogTab.REASONS -> ReasonsTab(state, on)
                }
            }
        }

        state.editing?.let { ServiceEditor(it, state, on) }
    }
}

/** One-line add form that clears itself after a successful save. */
@Composable
private fun AddForm(label: String, placeholder: String, action: CatalogAction, state: AdminCatalogState, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(state.saved) { if (state.lastSaved == action) text = "" }
    Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-start", "gap-2") }) {
        Div(attrs = { classes("flex-1") }) {
            InputField(label, text, placeholder = placeholder, error = state.errors[action]) { text = it }
        }
        Div(attrs = { classes("sm:pt-7") }) {
            SecondaryButton(tr("Add"), icon = Icons.PLUS, loading = state.busy == action, disabled = state.busy != null && state.busy != action) { onAdd(text) }
        }
    }
}

@Composable
private fun <T> ListBody(r: RequestState<List<T>>, emptyIcon: String, emptyText: String, onRetry: () -> Unit, row: @Composable (T) -> Unit) {
    StateView(r, onRetry = onRetry, skeleton = { LoadingSkeletons(3, "h-12") }) { items ->
        if (items.isEmpty()) EmptyState(emptyIcon, emptyText)
        else Ul(attrs = { classes("divide-y", "divide-default") }) { items.forEach { Li(attrs = { classes("py-2.5") }) { row(it) } } }
    }
}

@Composable
private fun SimpleListTab(
    list: RequestState<List<NamedRef>>, title: String, hint: String, addLabel: String, placeholder: String,
    action: CatalogAction, state: AdminCatalogState, icon: String, onRetry: () -> Unit, onAdd: (String) -> Unit
) {
    Card(classes = "p-4 md:p-5 space-y-4") {
        SectionTitle(title, icon) {
            (list as? RequestState.Success)?.let { Badge("${it.data.size}", BadgeVariant.Gray, pill = true) }
        }
        P(attrs = { classes("text-sm", "text-body-subtle", "-mt-2") }) { Text(hint) }
        AddForm(addLabel, placeholder, action, state, onAdd)
        StateView(list, onRetry = onRetry, skeleton = { LoadingSkeletons(2, "h-10") }) { items ->
            if (items.isEmpty()) EmptyState(icon, tr("Nothing here yet"), tr("Add the first one above."))
            else Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                items.sortedBy { it.name.lowercase() }.forEach { Badge(it.name, BadgeVariant.Alternative, large = true) }
            }
        }
        P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("Entries can't be renamed or removed here, so check the spelling before adding.")) }
    }
}

// ── Services ───────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun ServicesTab(state: AdminCatalogState, on: (AdminCatalogEvent) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    LaunchedEffect(state.saved) { if (state.lastSaved == CatalogAction.SERVICE) { name = ""; description = ""; active = true } }
    Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-5") }) {
        Div(attrs = { classes("lg:col-span-2") }) {
            Card(classes = "p-4 md:p-5") {
                SectionTitle(tr("Services"), Icons.WRENCH)
                P(attrs = { classes("text-sm", "text-body-subtle", "-mt-2", "mb-2") }) {
                    Text(tr("Inactive services are hidden from customers and providers but stay on past orders. Services are never deleted."))
                }
                Div(attrs = { classes("mb-3") }) {
                    Toggle("catalog-show-inactive", state.showInactive, { on(AdminCatalogEvent.ShowInactive(it)) }, label = tr("Show inactive services"))
                }
                ListBody(state.services, Icons.WRENCH, tr("No services yet"), { on(AdminCatalogEvent.Reload) }) { s -> ServiceRow(s, state, on) }
            }
        }
        Card(classes = "p-4 md:p-5 space-y-4 h-fit") {
            SectionTitle(tr("Add a service"), Icons.PLUS)
            InputField(tr("Name"), name, required = true, error = state.errors[CatalogAction.SERVICE]) { name = it }
            TextArea(tr("Description"), description, rows = 3, placeholder = tr("What the job covers")) { description = it }
            Toggle("svc-new-active", active, { active = it }, label = tr("Active: customers can pick it"))
            PrimaryButton(tr("Add service"), loading = state.busy == CatalogAction.SERVICE, fullWidth = true) {
                on(AdminCatalogEvent.AddService(name, description, active))
            }
        }
    }
}

@Composable
private fun ServiceRow(s: CatalogService, state: AdminCatalogState, on: (AdminCatalogEvent) -> Unit) {
    Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-center", "gap-2", "sm:gap-4") }) {
        Div(attrs = { classes("min-w-0", "flex-1") }) {
            Div(attrs = { classes("flex", "items-center", "gap-2") }) {
                P(attrs = { classes("font-medium", if (s.active) "text-heading" else "text-body-subtle") }) { Text(s.name) }
                if (!s.active) StatusPill(tr("Inactive"), Tone.Neutral)
            }
            if (s.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body-subtle", "line-clamp-2") }) { Text(s.description) }
        }
        Div(attrs = { classes("flex", "items-center", "gap-3", "flex-shrink-0") }) {
            Toggle("svc-${s.id}", s.active, { on(AdminCatalogEvent.ToggleService(s)) }, disabled = state.busy != null, label = if (s.active) tr("Active") else tr("Off"))
            GhostButton(tr("Edit"), icon = Icons.PENCIL) { on(AdminCatalogEvent.EditService(s)) }
        }
    }
}

@Composable
private fun ServiceEditor(s: CatalogService, state: AdminCatalogState, on: (AdminCatalogEvent) -> Unit) {
    var name by remember(s) { mutableStateOf(s.name) }
    var description by remember(s) { mutableStateOf(s.description) }
    var active by remember(s) { mutableStateOf(s.active) }
    val busy = state.busy == CatalogAction.SERVICE_EDIT
    Modal(
        open = true, title = tr("Edit service"), variant = ModalVariant.Form,
        onDismiss = { if (!busy) on(AdminCatalogEvent.EditService(null)) },
        footer = {
            SecondaryButton(tr("Cancel"), disabled = busy) { on(AdminCatalogEvent.EditService(null)) }
            PrimaryButton(tr("Save"), loading = busy) { on(AdminCatalogEvent.SaveService(s, name, description, active)) }
        }
    ) {
        InputField(tr("Name"), name, required = true, error = state.errors[CatalogAction.SERVICE_EDIT]) { name = it }
        TextArea(tr("Description"), description, rows = 4) { description = it }
        Toggle("svc-edit-active", active, { active = it }, label = if (active) tr("Active: customers can pick it") else tr("Inactive: hidden from customers"))
    }
}

// ── Locations ──────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun LocationsTab(state: AdminCatalogState, on: (AdminCatalogEvent) -> Unit) {
    Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-3", "gap-4") }) {
        LocationColumn(tr("Countries"), Icons.GLOBE, state.countries, state.country?.id, tr("No countries yet"), { on(AdminCatalogEvent.Reload) },
            onPick = { on(AdminCatalogEvent.PickCountry(it)) }) {
            AddForm(tr("New country"), tr("e.g. {0}", tr("Egypt")), CatalogAction.COUNTRY, state) { on(AdminCatalogEvent.AddCountry(it)) }
        }
        val c = state.country
        if (c == null) Card(classes = "p-5") { P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Pick a country to see its provinces.")) } }
        else LocationColumn(tr("Provinces of {0}", c.name), Icons.MAP_PIN, state.provinces, state.province?.id, tr("No provinces yet"), { on(AdminCatalogEvent.PickCountry(c)) },
            onPick = { on(AdminCatalogEvent.PickProvince(it)) }) {
            AddForm(tr("New province"), tr("e.g. {0}", tr("Giza")), CatalogAction.PROVINCE, state) { on(AdminCatalogEvent.AddProvince(it)) }
        }
        val p = state.province
        if (p == null) Card(classes = "p-5") { P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Pick a province to see its cities.")) } }
        else LocationColumn(tr("Cities of {0}", p.name), Icons.BUILDING, state.cities, null, tr("No cities yet"), { on(AdminCatalogEvent.PickProvince(p)) }, onPick = null) {
            AddForm(tr("New city"), tr("e.g. {0}", tr("Dokki")), CatalogAction.CITY, state) { on(AdminCatalogEvent.AddCity(it)) }
        }
    }
}

@Composable
private fun LocationColumn(
    title: String, icon: String, list: RequestState<List<NamedRef>>, selectedId: Long?, emptyText: String,
    onRetry: () -> Unit, onPick: ((NamedRef) -> Unit)?, add: @Composable () -> Unit
) {
    Card(classes = "p-4 space-y-3") {
        SectionTitle(title, icon)
        add()
        StateView(list, onRetry = onRetry, skeleton = { LoadingSkeletons(3, "h-10") }) { items ->
            if (items.isEmpty()) P(attrs = { classes("text-sm", "text-body-subtle", "py-3") }) { Text(emptyText) }
            else Div(attrs = { classes("max-h-[420px]", "overflow-y-auto", "space-y-1", "-mx-1", "px-1") }) {
                items.sortedBy { it.name.lowercase() }.forEach { item ->
                    val selected = item.id == selectedId
                    if (onPick == null) {
                        P(attrs = { classes("px-3", "py-2", "text-sm", "text-heading") }) { Text(item.name) }
                    } else Button(attrs = {
                        classes(*classNames("w-full text-start px-3 py-2 rounded-neu-default text-sm flex items-center justify-between gap-2 transition-colors",
                            if (selected) "bg-brand-softer text-fg-brand-strong font-semibold" else "text-heading hover:bg-surface-secondary"))
                        attr("type", "button"); attr("aria-pressed", selected.toString())
                        style { property("border", "none"); property("cursor", "pointer") }
                        onClick { onPick(item) }
                    }) {
                        Span(attrs = { classes("truncate") }) { Text(item.name) }
                        Icon(Icons.CHEVRON_RIGHT, 14)
                    }
                }
            }
        }
    }
}

// ── Cancellation reasons ───────────────────────────────────────────────────────────────────────────
@Composable
private fun ReasonsTab(state: AdminCatalogState, on: (AdminCatalogEvent) -> Unit) {
    var text by remember { mutableStateOf("") }
    var appliesTo by remember { mutableStateOf(ReasonAppliesTo.ANY) }
    var active by remember { mutableStateOf(true) }
    LaunchedEffect(state.saved) { if (state.lastSaved == CatalogAction.REASON) text = "" }
    val choices = ReasonAppliesTo.entries.filter { it != ReasonAppliesTo.UNKNOWN }
    Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-5") }) {
        Div(attrs = { classes("lg:col-span-2") }) {
            Card(classes = "p-4 md:p-5") {
                SectionTitle(tr("Cancellation reasons"), Icons.X_CIRCLE)
                P(attrs = { classes("text-sm", "text-body-subtle", "-mt-2", "mb-2") }) { Text(tr("Offered when an order is canceled. Each one is shown to customers, providers or both.")) }
                ListBody(state.reasons, Icons.X_CIRCLE, tr("No reasons yet"), { on(AdminCatalogEvent.Reload) }) { r ->
                    Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3") }) {
                        P(attrs = { classes("text-sm", "text-heading") }) { Text(r.text) }
                        StatusPill(r.appliesTo.label, when (r.appliesTo) { ReasonAppliesTo.CUSTOMER -> Tone.Info; ReasonAppliesTo.PROVIDER -> Tone.Brand; else -> Tone.Neutral })
                    }
                }
            }
        }
        Card(classes = "p-4 md:p-5 space-y-4 h-fit") {
            SectionTitle(tr("Add a reason"), Icons.PLUS)
            InputField(tr("Reason"), text, required = true, placeholder = tr("e.g. {0}", tr("Found a better price")), error = state.errors[CatalogAction.REASON]) { text = it }
            SelectField(tr("Who can choose it"), choices, appliesTo, { it.label }) { appliesTo = it }
            Toggle("reason-new-active", active, { active = it }, label = tr("Active: people can choose it"))
            PrimaryButton(tr("Add reason"), loading = state.busy == CatalogAction.REASON, fullWidth = true) { on(AdminCatalogEvent.AddReason(text, appliesTo, active)) }
        }
    }
}
