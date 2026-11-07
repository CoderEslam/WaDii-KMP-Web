package com.wadii.features.provider.profile

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.provider.*
import com.wadii.features.provider.*
import com.wadii.ui.*
import org.jetbrains.compose.web.dom.*

/** Business profile of the signed-in provider (§5.3): profile, services, branches, payouts, links, documents. */
class ProviderBusinessScreen : Screen {
    override val key: ScreenKey = "provider-business"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderBusinessViewModel>()
        val state by vm.state.collectAsState()
        val tabs = BusinessTab.entries
        val on = vm::onEvent

        PageHeader(
            title = tr("Business profile"),
            subtitle = tr("What customers see, where you work, and how you get paid."),
            trailing = { GhostButton(tr("Refresh"), icon = Icons.REFRESH) { on(ProviderBusinessEvent.Refresh) } }
        )
        Div(attrs = { classes("mb-5", "overflow-x-auto") }) {
            Tabs(tabs.map { it.label }, tabs.indexOf(state.tab), { on(ProviderBusinessEvent.SelectTab(tabs[it])) }, icons = tabs.map { it.icon })
        }
        StateView(state.profile, onRetry = { on(ProviderBusinessEvent.Refresh) }) { profile ->
            when (state.tab) {
                BusinessTab.PROFILE -> ProfileTab(profile, state, on)
                BusinessTab.SERVICES -> ServicesTab(profile, state, on)
                BusinessTab.BRANCHES -> BranchesTab(profile, state, on)
                BusinessTab.PAYMENTS -> PaymentsTab(state, on)
                BusinessTab.LINKS -> LinksTab(profile, state, on)
                BusinessTab.DOCUMENTS -> DocumentsTab(profile, state, on)
            }
        }
    }
}

// ── Profile ────────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun ProfileTab(profile: ProviderProfile, state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    var name by remember(profile) { mutableStateOf(profile.name) }
    var description by remember(profile) { mutableStateOf(profile.description) }
    var radius by remember(profile) { mutableStateOf(amountText(profile.serviceRadiusKm)) }
    val radiusValue = parseAmount(radius)
    val radiusError = when {
        radiusValue == null -> null
        radiusValue.isNaN() -> tr("Enter a number.")
        radiusValue < 1 || radiusValue > 500 -> tr("Between 1 and 500 km.")
        else -> null
    }
    val nameError = if (name.isBlank()) tr("Your business needs a name.") else if (name.length > 150) tr("At most 150 characters.") else null

    Card(classes = "p-5") {
        Div(attrs = { classes("flex", "flex-col", "gap-4", "max-w-2xl") }) {
            InputField(tr("Business name"), name, required = true, error = nameError) { name = it }
            TextArea(tr("Description"), description, rows = 5, hint = tr("What you do, brands you know, anything that helps customers pick you. Up to 2000 characters."),
                error = if (description.length > 2000) tr("At most 2000 characters.") else null) { description = it }
            InputField(tr("Service radius (km)"), radius, type = "number", error = radiusError,
                hint = tr("You are invited to orders within this distance of one of your branches.")) { radius = it }
            FormError(state.error)
            Div {
                PrimaryButton(tr("Save profile"), loading = state.saving, disabled = nameError != null || radiusError != null || description.length > 2000) {
                    on(ProviderBusinessEvent.SaveProfile(name, description, radiusValue))
                }
            }
        }
    }
    Card(classes = "p-5 mt-4") {
        SectionTitle(tr("Account"))
        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mb-3") }) {
            StatusPill(profile.status.label, profile.status.tone)
            StatusPill(profile.verificationStatus.label, profile.verificationStatus.tone)
        }
        KeyValue(tr("Rating"), if (profile.ratingCount == 0) tr("No ratings yet") else tr("{0} from {1}", trimNumber(profile.ratingAvg), profile.ratingCount))
        KeyValue(tr("Followers"), profile.followersCount.toString())
        profile.verifiedAt?.let { KeyValue(tr("Verified"), com.wadii.core.formatDate(it)) }
        profile.statusReason?.let { KeyValue(tr("Note from support"), it) }
    }
}

// ── Services ───────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun ServicesTab(profile: ProviderProfile, state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    StateView(state.catalog, onRetry = { on(ProviderBusinessEvent.Refresh) }) { catalog ->
        val activeIds = catalog.filter { it.active }.map { it.id }.toSet()
        var selected by remember(profile, catalog) { mutableStateOf(profile.services.map { it.id }.filter { it in activeIds }.toSet()) }
        val dropped = profile.services.filter { it.id !in activeIds }
        Card(classes = "p-5") {
            P(attrs = { classes("text-sm", "text-body", "mb-4") }) {
                Text(tr("Pick every kind of work you do. You are only invited to orders for these services."))
            }
            if (dropped.isNotEmpty()) Div(attrs = { classes("mb-4") }) {
                Alert(AlertVariant.Warning, tr("No longer offered on WaDii and removed when you save: {0}.", dropped.joinToString(", ") { it.name }))
            }
            if (catalog.none { it.active }) EmptyState(Icons.WRENCH, tr("No services in the catalog yet"), tr("Ask support to add the services you offer."))
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                catalog.filter { it.active }.forEach { s: CatalogService ->
                    val on2 = s.id in selected
                    Chip(s.name, on2, icon = if (on2) Icons.CHECK else null) { selected = if (on2) selected - s.id else selected + s.id }
                }
            }
            FormError(state.error)
            Div(attrs = { classes("mt-5", "flex", "items-center", "gap-3") }) {
                PrimaryButton(tr("Save services"), loading = state.saving) { on(ProviderBusinessEvent.SaveServices(selected.toList())) }
                Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("{0} selected", selected.size)) }
            }
        }
    }
}

// ── Branches ───────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun BranchesTab(profile: ProviderProfile, state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    var editing by remember { mutableStateOf<Branch?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deactivating by remember { mutableStateOf<Branch?>(null) }

    SectionTitle(tr("Branches"), Icons.BUILDING, trailing = {
        SecondaryButton(tr("Add branch"), icon = Icons.PLUS) { on(ProviderBusinessEvent.ClearError); adding = true }
    })
    if (profile.branches.isEmpty()) {
        EmptyState(Icons.BUILDING, tr("No branches yet"), tr("Add the workshop where customers bring their car, with its location and opening hours."))
    }
    Div(attrs = { classes("space-y-3") }) {
        profile.branches.sortedByDescending { it.active }.forEach { b ->
            Card(classes = "p-4") {
                Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3") }) {
                    Div(attrs = { classes("min-w-0") }) {
                        P(attrs = { classes("font-semibold", "text-heading") }) { Text(b.name) }
                        if (b.address.isNotBlank()) P(attrs = { classes("text-sm", "text-body") }) { Text(b.address) }
                        P(attrs = { classes("text-xs", "text-body-subtle", "mt-1") }) {
                            Text(listOfNotNull(b.phone.ifBlank { null }, if (b.hasLocation) tr("Location set") else tr("No map location")).joinToString(" · "))
                        }
                    }
                    Div(attrs = { classes("flex", "items-center", "gap-2") }) {
                        StatusPill(if (b.active) tr("Active") else tr("Inactive"), if (b.active) Tone.Success else Tone.Neutral)
                        GhostButton(tr("Edit"), icon = Icons.PENCIL) { on(ProviderBusinessEvent.ClearError); editing = b }
                        if (b.active) GhostButton(tr("Deactivate"), icon = Icons.POWER) { deactivating = b }
                    }
                }
                Div(attrs = { classes("mt-3") }) { BranchHours(b) }
            }
        }
    }

    if (adding || editing != null) {
        BranchDialog(
            branch = editing,
            saving = state.saving,
            error = state.error,
            onDismiss = { adding = false; editing = null },
            onSave = { draft -> on(ProviderBusinessEvent.SaveBranch(editing?.id, draft) { adding = false; editing = null }) }
        )
    }
    ConfirmDialog(
        open = deactivating != null,
        title = tr("Deactivate branch?"),
        body = tr("\"{0}\" stops receiving new orders and can't be picked for offers. Past orders keep it. You can turn it back on by editing it.", deactivating?.name),
        confirmLabel = tr("Deactivate"),
        danger = true,
        busy = state.saving,
        onConfirm = { deactivating?.let { b -> on(ProviderBusinessEvent.DeactivateBranch(b.id) { deactivating = null }) } },
        onDismiss = { deactivating = null }
    )
}

// ── Payment accounts ───────────────────────────────────────────────────────────────────────────────
@Composable
private fun PaymentsTab(state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    P(attrs = { classes("text-sm", "text-body", "mb-4") }) {
        Text(tr("Customers paying with Vodafone Cash or InstaPay send money to these accounts and upload a proof."))
    }
    StateView(state.accounts, onRetry = { on(ProviderBusinessEvent.Refresh) }) { accounts ->
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-4") }) {
            ReceivingMethod.supported.forEach { method ->
                PaymentAccountCard(method, accounts.firstOrNull { it.method == method }, state, on)
            }
        }
    }
}

@Composable
private fun PaymentAccountCard(method: ReceivingMethod, account: PaymentAccount?, state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    var editing by remember(account) { mutableStateOf(false) }
    var name by remember(account, editing) { mutableStateOf(account?.accountName.orEmpty()) }
    var identifier by remember(account, editing) { mutableStateOf(account?.accountIdentifier.orEmpty()) }
    var instructions by remember(account, editing) { mutableStateOf(account?.instructions.orEmpty()) }
    var confirmOff by remember { mutableStateOf(false) }

    Card(classes = "p-5") {
        Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2", "mb-3") }) {
            H3(attrs = { classes("text-base", "font-semibold", "text-heading") }) { Text(method.label) }
            when {
                account == null -> StatusPill(tr("Not set up"), Tone.Neutral)
                account.active -> StatusPill(tr("Active"), Tone.Success)
                else -> StatusPill(tr("Turned off"), Tone.Neutral)
            }
        }
        if (editing) {
            Div(attrs = { classes("flex", "flex-col", "gap-3") }) {
                InputField(tr("Account name"), name, required = true, error = if (name.length > 150) tr("At most 150 characters.") else null) { name = it }
                InputField(method.identifierLabel, identifier, required = true, error = if (identifier.length > 150) tr("At most 150 characters.") else null) { identifier = it }
                TextArea(tr("Instructions for customers"), instructions, rows = 2, hint = tr("Optional, up to 500 characters."),
                    error = if (instructions.length > 500) tr("At most 500 characters.") else null) { instructions = it }
                FormError(state.error)
                Div(attrs = { classes("flex", "gap-2") }) {
                    SecondaryButton(tr("Save"), loading = state.saving,
                        disabled = name.isBlank() || identifier.isBlank() || name.length > 150 || identifier.length > 150 || instructions.length > 500) {
                        on(ProviderBusinessEvent.SavePaymentAccount(method, name, identifier, instructions) { editing = false })
                    }
                    GhostButton(tr("Cancel")) { editing = false }
                }
            }
        } else {
            if (account != null) {
                KeyValue(tr("Name"), account.accountName)
                KeyValue(method.identifierLabel, account.accountIdentifier)
                if (account.instructions.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-2") }) { Text(account.instructions) }
            } else {
                P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Customers can't pay you with {0} until you add an account.", method.label)) }
            }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-4") }) {
                SecondaryButton(if (account == null) tr("Add account") else if (account.active) tr("Edit") else tr("Edit and turn on"), icon = Icons.PENCIL) {
                    on(ProviderBusinessEvent.ClearError); editing = true
                }
                if (account?.active == true) GhostButton(tr("Turn off"), icon = Icons.POWER) { confirmOff = true }
            }
        }
    }
    ConfirmDialog(
        open = confirmOff,
        title = tr("Turn off {0}?", method.label),
        body = tr("Customers won't be able to pay you with {0} until you save the account again.", method.label),
        confirmLabel = tr("Turn off"),
        danger = true,
        busy = state.saving,
        onConfirm = { on(ProviderBusinessEvent.DeactivatePaymentAccount(method) { confirmOff = false }) },
        onDismiss = { confirmOff = false }
    )
}

// ── Links ──────────────────────────────────────────────────────────────────────────────────────────
private const val MAX_LINKS = 10

@Composable
private fun LinksTab(profile: ProviderProfile, state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    var links by remember(profile) { mutableStateOf(profile.links.ifEmpty { listOf("") }) }
    fun problem(url: String): String? = when {
        url.isBlank() -> null
        !(url.startsWith("https://") || url.startsWith("http://")) -> tr("Start with https:// or http://")
        url.length > 500 -> tr("At most 500 characters.")
        else -> null
    }
    val cleaned = links.map { it.trim() }.filter { it.isNotEmpty() }
    val invalid = links.any { problem(it.trim()) != null }

    Card(classes = "p-5") {
        P(attrs = { classes("text-sm", "text-body", "mb-4") }) { Text(tr("Website, Facebook page, Google Maps listing... up to {0} links shown on your public profile.", MAX_LINKS)) }
        Div(attrs = { classes("flex", "flex-col", "gap-3", "max-w-2xl") }) {
            links.forEachIndexed { i, url ->
                Div(attrs = { classes("flex", "items-start", "gap-2") }) {
                    Div(attrs = { classes("flex-1") }) {
                        InputField("", url, placeholder = "https://", type = "url", leadingIcon = Icons.LINK, error = problem(url.trim())) { v ->
                            links = links.toMutableList().also { it[i] = v }
                        }
                    }
                    IconButton(Icons.TRASH, tr("Remove link"), danger = true) { links = links.filterIndexed { j, _ -> j != i }.ifEmpty { listOf("") } }
                }
            }
            if (links.size < MAX_LINKS) Div { GhostButton(tr("Add link"), icon = Icons.PLUS) { links = links + "" } }
            FormError(state.error)
            Div { PrimaryButton(tr("Save links"), loading = state.saving, disabled = invalid) { on(ProviderBusinessEvent.SaveLinks(cleaned)) } }
        }
    }
}

// ── Documents ──────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun DocumentsTab(profile: ProviderProfile, state: ProviderBusinessState, on: (ProviderBusinessEvent) -> Unit) {
    var type by remember { mutableStateOf(DocumentType.NATIONAL_ID_FRONT) }
    verificationMessage(profile)?.let { (variant, text) -> Div(attrs = { classes("mb-4") }) { Alert(variant, text) } }
    Card(classes = "p-5") {
        SectionTitle(tr("Upload a document"), Icons.UPLOAD)
        Div(attrs = { classes("flex", "flex-col", "sm:flex-row", "sm:items-end", "gap-4") }) {
            Div(attrs = { classes("sm:w-72") }) {
                SelectField(tr("Document type"), DocumentType.uploadable, type, { it.label }) { type = it }
            }
            FilePickerButton(tr("Choose file"), ProviderBusinessViewModel.DOCUMENT_ACCEPT, state.upload) { file ->
                on(ProviderBusinessEvent.UploadDocument(type, file))
            }
        }
        P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) { Text(tr("JPG, PNG, WebP or PDF, up to 10 MB. Only you and WaDii support can open these files.")) }
    }
    Div(attrs = { classes("mt-5") }) {
        SectionTitle(tr("Uploaded documents"), Icons.FILE)
        StateView(state.documents, onRetry = { on(ProviderBusinessEvent.Refresh) }) { docs ->
            if (docs.isEmpty()) EmptyState(Icons.FILE, tr("No documents yet"), tr("Upload both sides of your national ID and your tax card to get verified."))
            else Card(classes = "px-5") { docs.sortedByDescending { it.uploadedAt }.forEach { DocumentRow(it) } }
        }
    }
}
