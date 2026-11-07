package com.wadii.features.admin.trust

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.FraudFlag
import com.wadii.domain.admin.FraudFlagStatus
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.ref
import com.wadii.features.admin.common.settle
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.Icons
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.PrimaryButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.Tone
import com.wadii.ui.parseIntOrNull
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Tr

enum class FlagAction { DISMISS, ACTION }

data class NewFlagForm(val subjectUserId: String = "", val note: String = "", val errors: Map<String, String> = emptyMap(), val saving: Boolean = false)

data class AdminFraudState(
    val status: FraudFlagStatus? = FraudFlagStatus.OPEN,
    val flags: Paged<FraudFlag> = Paged(),
    val prompt: Prompt<FlagAction>? = null,
    val create: NewFlagForm? = null
)

sealed interface AdminFraudEvent {
    data class StatusChanged(val status: FraudFlagStatus?) : AdminFraudEvent
    data object Refresh : AdminFraudEvent
    data object More : AdminFraudEvent
    data class Ask(val action: FlagAction, val flag: FraudFlag) : AdminFraudEvent
    data class PromptText(val text: String) : AdminFraudEvent
    data object Confirm : AdminFraudEvent
    data object OpenCreate : AdminFraudEvent
    data class CreateChanged(val form: NewFlagForm) : AdminFraudEvent
    data object SaveCreate : AdminFraudEvent
    data object Dismiss : AdminFraudEvent
}

class AdminFraudViewModel(private val repo: AdminRepository) : BaseViewModel<AdminFraudState, AdminFraudEvent>() {
    override val initialState: AdminFraudState get() = AdminFraudState()
    override val state: StateFlow<AdminFraudState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminFraudEvent) {
        when (event) {
            is AdminFraudEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminFraudEvent.Refresh -> load(reset = true)
            AdminFraudEvent.More -> load(reset = false)
            is AdminFraudEvent.Ask -> updateState { it.copy(prompt = Prompt(event.action, event.flag.id, ref(event.flag.id))) }
            is AdminFraudEvent.PromptText -> updateState { s -> s.copy(prompt = s.prompt?.copy(text = event.text, error = null)) }
            AdminFraudEvent.Confirm -> confirm()
            AdminFraudEvent.OpenCreate -> updateState { it.copy(create = NewFlagForm()) }
            is AdminFraudEvent.CreateChanged -> updateState { it.copy(create = event.form) }
            AdminFraudEvent.SaveCreate -> create()
            AdminFraudEvent.Dismiss -> updateState { it.copy(prompt = null, create = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.flags.loading || s.flags.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.flags
        _state.value = s.copy(flags = current.startLoading())
        val r = repo.fraudFlags(s.status?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(flags = current.after(r))
    }

    private fun confirm() {
        val p = _state.value.prompt ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(prompt = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(prompt = p.copy(busy = true))
            val (r, done) = when (p.action) {
                FlagAction.DISMISS -> repo.dismissFlag(p.id, p.text.trim()) to tr("Flag dismissed")
                FlagAction.ACTION -> repo.actionFlag(p.id, p.text.trim()) to tr("Flag marked as actioned")
            }
            val err = r.settle(done)
            if (err == null) { _state.value = _state.value.copy(prompt = null); load(reset = true) }
            else _state.value = _state.value.copy(prompt = p.copy(busy = false, error = dialogMessage(err)))
        }
    }

    private fun create() {
        val f = _state.value.create ?: return
        val subject = parseIntOrNull(f.subjectUserId)?.toLong()
        val errors = buildMap {
            if (subject == null || subject <= 0) put("subjectUserId", tr("Enter the user's ID number."))
            reasonError(f.note)?.let { put("note", it) }
        }
        if (errors.isNotEmpty()) { updateState { it.copy(create = f.copy(errors = errors)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(create = f.copy(saving = true, errors = emptyMap()))
            val err = repo.createFlag(subject!!, f.note.trim()).settle(tr("Flag raised"))
            if (err == null) { _state.value = _state.value.copy(create = null); load(reset = true) }
            else _state.value = _state.value.copy(create = f.copy(saving = false, errors = err.details.ifEmpty { mapOf("form" to err.message) }))
        }
    }
}

/** Fraud flags raised by the system's rules or by admins (API_V1 §14 Fraud). Support role. */
class AdminFraudScreen : Screen {
    override val key: ScreenKey get() = "AdminFraudScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Fraud flags"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminFraudViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Fraud flags"), subtitle = tr("Patterns worth a look. Dismiss a flag that is harmless, or mark it as actioned after you restricted the account."),
            actions = { PrimaryButton(tr("Raise a flag"), icon = Icons.FLAG) { vm.onEvent(AdminFraudEvent.OpenCreate) } }) {
            FilterBar {
                SelectField(tr("Status"), state.status?.name.orEmpty(), FraudFlagStatus.selectable.map { it.name to it.label },
                    { vm.onEvent(AdminFraudEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, FraudFlagStatus.UNKNOWN) })) }, emptyLabel = tr("Any status"))
            }
            PagedView(state.flags, onRetry = { vm.onEvent(AdminFraudEvent.Refresh) }, onMore = { vm.onEvent(AdminFraudEvent.More) },
                empty = { NoRows(tr("No fraud flags here"), tr("Nothing matches this status."), onClear = { vm.onEvent(AdminFraudEvent.StatusChanged(null)) }) }
            ) { rows ->
                Muted(tr("{0} flags", state.flags.totalItems))
                AdminTable(listOf(Col(tr("Flag")), Col(tr("Reason")), Col(tr("User")), Col(tr("Details")), Col(tr("Status")), Col(tr("Review note")), Col(tr("Raised")), Col(tr("Actions"))), tr("Fraud flags")) {
                    rows.forEach { f ->
                        Tr {
                            TextCell(ref(f.id), muted = true)
                            TextCell(f.type.label)
                            TextCell(ref(f.subjectUserId))
                            TextCell(f.note)
                            Td { Tag(f.status.label, f.status.tone) }
                            TextCell(f.reviewNote, muted = true)
                            TextCell(formatDateTime(f.createdAt), muted = true)
                            ActionsCell {
                                if (f.status == FraudFlagStatus.OPEN) {
                                    Btn(tr("Dismiss"), BtnKind.SECONDARY, small = true) { vm.onEvent(AdminFraudEvent.Ask(FlagAction.DISMISS, f)) }
                                    Btn(tr("Mark actioned"), BtnKind.DANGER, small = true) { vm.onEvent(AdminFraudEvent.Ask(FlagAction.ACTION, f)) }
                                } else Muted("—")
                            }
                        }
                    }
                }
            }
        }

        state.prompt?.let { p ->
            val dismiss = p.action == FlagAction.DISMISS
            ReasonDialog(
                if (dismiss) tr("Dismiss flag {0}?", p.subject) else tr("Mark flag {0} as actioned?", p.subject),
                if (dismiss) tr("Use this when the pattern has an innocent explanation. The flag is closed.")
                else tr("Use this after you restricted the account or took another step. Marking it does not restrict anyone by itself."),
                tr("Note"), if (dismiss) tr("Dismiss flag") else tr("Mark actioned"), p.text, p.error, p.busy, danger = !dismiss,
                onText = { vm.onEvent(AdminFraudEvent.PromptText(it)) }, onConfirm = { vm.onEvent(AdminFraudEvent.Confirm) },
                onCancel = { vm.onEvent(AdminFraudEvent.Dismiss) })
        }

        state.create?.let { f ->
            Dialog(tr("Raise a flag"), onClose = { vm.onEvent(AdminFraudEvent.Dismiss) }, footer = {
                SecondaryButton(tr("Cancel"), enabled = !f.saving) { vm.onEvent(AdminFraudEvent.Dismiss) }
                Btn(tr("Raise flag"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(AdminFraudEvent.SaveCreate) }
            }) {
                f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
                NumberField(tr("User ID"), f.subjectUserId, { vm.onEvent(AdminFraudEvent.CreateChanged(f.copy(subjectUserId = it, errors = f.errors - "subjectUserId"))) },
                    error = f.errors["subjectUserId"], integer = true, required = true, hint = tr("The account number shown in the Users list."))
                TextAreaField(tr("What you noticed"), f.note, { vm.onEvent(AdminFraudEvent.CreateChanged(f.copy(note = it, errors = f.errors - "note"))) },
                    error = f.errors["note"], required = true, rows = 4, maxLength = 1000)
            }
        }
    }
}
