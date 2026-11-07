package com.wadii.features.admin.config

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.isPast
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.ConfigHistory
import com.wadii.domain.admin.ConfigKey
import com.wadii.domain.admin.ConfigVersion
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.JsonBlock
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.ref
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.CheckField
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.QuietButton
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

/**
 * Versioned marketplace configuration (API_V1 §14 Config). Each save publishes a new version; old versions are never
 * edited, only superseded. Super admin edits every key; finance edits COMMISSION, SUBSCRIPTION and SELLER.
 */
class AdminConfigScreen : Screen {
    override val key: ScreenKey get() = "AdminConfigScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPER_ADMIN, AdminRole.FINANCE_ADMIN)) { NeedRole(tr("Configuration"), AdminRole.FINANCE_ADMIN); return }
        val vm = koinScreenModel<AdminConfigViewModel>()
        val state by vm.state.collectAsState()
        val key = state.key ?: return

        Page(tr("Configuration"), subtitle = tr("Each save publishes a new version. Versions are never edited, only replaced by a newer one.")) {
            Tabs(state.keys.map { it.name to it.label }, key.name) { vm.onEvent(AdminConfigEvent.KeyChanged(wireEnum(it, key))) }
            if (!Session.hasAdminRole(AdminRole.SUPER_ADMIN)) Muted(tr("Marketplace settings need the Super admin role."))
            Muted(key.description)
            StateView(state.config, onRetry = { vm.onEvent(AdminConfigEvent.Refresh) }, loading = { Skeleton(4, blocks = false) }) { history ->
                Div(attrs = { cls("stack-lg") }) {
                    CurrentVersion(history)
                    EditorSheet(key, state.editor, history.current != null, vm::onEvent)
                    HistorySheet(history, state.expanded) { vm.onEvent(AdminConfigEvent.TogglePayload(it)) }
                }
            }
        }
    }
}

@Composable
private fun CurrentVersion(history: ConfigHistory) {
    val c = history.current
    if (c == null) { AlertBox(tr("No version is published for this key yet. The server uses its built-in defaults."), Tone.WARN); return }
    AlertBox("", Tone.INFO, title = tr("Version {0} is in effect since {1}", ref(c.id), formatDateTime(c.effectiveFrom ?: c.createdAt))) {
        c.reason?.let { Muted(tr("Reason: {0}", it)) }
    }
}

@Composable
private fun EditorSheet(key: ConfigKey, e: ConfigEditor, hasCurrent: Boolean, onEvent: (AdminConfigEvent) -> Unit) {
    Sheet(tr("Publish a new version"), actions = {
        QuietButton(if (e.rawMode) tr("Use the form") else tr("Advanced: raw JSON"), icon = Icons.PENCIL, small = true) { onEvent(AdminConfigEvent.RawMode(!e.rawMode)) }
    }) {
        Div(attrs = { cls("stack") }) {
            if (key.financial) AlertBox(tr("Fees apply to orders and listings created after the new version takes effect. Past ledger entries keep the version they were made with."), Tone.WARN)
            if (e.rawMode) {
                TextAreaField(tr("Payload (JSON object)"), e.raw, { onEvent(AdminConfigEvent.RawChanged(it)) }, error = e.rawError, rows = 12,
                    hint = if (hasCurrent) tr("Starts from the current version. Keep every key the server expects.") else tr("Write the whole payload as a JSON object."))
            } else if (e.fields.isEmpty()) {
                Muted(tr("The current payload has no fields. Use raw JSON to write one."))
            } else Div(attrs = { cls("grid-2") }) {
                e.fields.forEach { f -> PayloadInput(f) { onEvent(AdminConfigEvent.FieldChanged(f.name, it)) } }
            }
            Div(attrs = { cls("grid-2") }) {
                TextField(tr("Takes effect"), e.effectiveFrom, { onEvent(AdminConfigEvent.EffectiveFromChanged(it)) }, type = "datetime-local",
                    hint = tr("Leave empty to apply it now."))
                TextField(tr("Reason"), e.reason, { onEvent(AdminConfigEvent.ReasonChanged(it)) }, error = e.reasonError, required = true, maxLength = 500,
                    hint = tr("Saved with the version and in the audit log."))
            }
            e.formError?.let { AlertBox(it, Tone.BAD, title = tr("The server refused this version")) }
            Div(attrs = { cls("form-actions") }) {
                Btn(tr("Discard changes"), BtnKind.SECONDARY, enabled = !e.saving) { onEvent(AdminConfigEvent.Discard) }
                Btn(tr("Publish version"), BtnKind.PRIMARY, loading = e.saving) { onEvent(AdminConfigEvent.Publish) }
            }
        }
    }
}

/** `responseDeadlineHours` → "Response deadline hours". */
private fun words(name: String): String =
    name.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }

@Composable
private fun PayloadInput(f: PayloadField, onChange: (String) -> Unit) {
    val label = words(f.name)
    when (f.kind) {
        FieldKind.NUMBER -> NumberField(label, f.value, onChange, hint = f.name, error = f.error)
        FieldKind.BOOLEAN -> CheckField(label, f.value == "true", { onChange(it.toString()) }, hint = f.name)
        FieldKind.CHOICE -> SelectField(label, f.value, f.options.map { it to choiceLabel(it) }, onChange, hint = f.name,
            emptyLabel = if (f.value !in f.options) tr("Pick one") else null)
        FieldKind.TEXT -> TextField(label, f.value, onChange, hint = f.name, error = f.error)
        FieldKind.JSON -> TextAreaField(label, f.value, onChange, hint = f.name, error = f.error, rows = 5)
    }
}

private fun choiceLabel(code: String): String = tr(
    when (code) {
        "NONE" -> "None"; "FIXED" -> "Fixed amount"; "PERCENT" -> "Percentage"
        "CUSTOMER" -> "Customer pays"; "PROVIDER" -> "Provider pays"
        "ON_PUBLISH" -> "When the listing is published"; "ON_SOLD" -> "When the item is sold"
        else -> code
    }
)

@Composable
private fun HistorySheet(history: ConfigHistory, expanded: Set<Long>, onToggle: (Long) -> Unit) {
    val versions = (listOfNotNull(history.current) + history.history).distinctBy { it.id }.sortedByDescending { it.id }
    Sheet(tr("Version history"), flush = versions.isNotEmpty()) {
        if (versions.isEmpty()) { Muted(tr("No versions yet.")); return@Sheet }
        AdminTable(listOf(Col(tr("Version")), Col(tr("Takes effect")), Col(tr("Reason")), Col(tr("Created by")), Col(tr("Created")), Col(tr("Payload"))), tr("Version history")) {
            versions.forEach { v -> VersionRow(v, v.id == history.current?.id, v.id in expanded) { onToggle(v.id) } }
        }
    }
}

@Composable
private fun VersionRow(v: ConfigVersion, current: Boolean, open: Boolean, onToggle: () -> Unit) {
    Tr {
        Td {
            Div(attrs = { cls("row-tight") }) {
                Text(ref(v.id))
                when {
                    current -> Tag(tr("In effect"), Tone.OK)
                    v.effectiveFrom != null && !isPast(v.effectiveFrom) -> Tag(tr("Scheduled"), Tone.INFO)
                    else -> Tag(tr("Replaced"), Tone.MUTED)
                }
            }
        }
        TextCell(formatDateTime(v.effectiveFrom))
        TextCell(v.reason)
        TextCell(ref(v.createdByUserId), muted = true)
        TextCell(formatDateTime(v.createdAt), muted = true)
        Td {
            org.jetbrains.compose.web.dom.Button(attrs = {
                cls("btn", "btn-quiet", "btn-small"); attr("type", "button"); attr("aria-expanded", open.toString())
                onClick { onToggle() }
            }) { Text(if (open) tr("Hide payload") else tr("View payload")) }
        }
    }
    if (open) Tr { Td(attrs = { attr("colspan", "6") }) { JsonBlock(v.payload) } }
}
