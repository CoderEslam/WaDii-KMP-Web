package com.wadii.features.provider.policies

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.BaseViewModel
import com.wadii.core.formatDateTime
import com.wadii.domain.shared.*
import com.wadii.features.provider.FormError
import com.wadii.features.provider.amountText
import com.wadii.features.provider.parseAmount
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

// ── State / events / ViewModel ─────────────────────────────────────────────────────────────────────
data class ProviderPoliciesState(
    val mine: RequestState<List<Policy>> = RequestState.Idle,
    val platform: RequestState<List<Policy>> = RequestState.Idle,
    val history: Map<PolicyType, RequestState<List<Policy>>> = emptyMap(),
    val publishing: Boolean = false,
    val publishError: RequestState.Error? = null
)

sealed interface ProviderPoliciesEvent {
    data object Refresh : ProviderPoliciesEvent
    data class LoadHistory(val type: PolicyType) : ProviderPoliciesEvent
    data class Publish(val type: PolicyType, val draft: PolicyDraft, val onDone: () -> Unit) : ProviderPoliciesEvent
    data object ClearError : ProviderPoliciesEvent
}

class ProviderPoliciesViewModel(private val repo: PoliciesRepository) : BaseViewModel<ProviderPoliciesState, ProviderPoliciesEvent>() {
    override val initialState get() = ProviderPoliciesState()
    override val state = _state.asStateFlow()

    init { load() }

    override fun onEvent(event: ProviderPoliciesEvent) {
        when (event) {
            ProviderPoliciesEvent.Refresh -> load()
            is ProviderPoliciesEvent.LoadHistory -> loadHistory(event.type)
            is ProviderPoliciesEvent.Publish -> publish(event)
            ProviderPoliciesEvent.ClearError -> _state.update { it.copy(publishError = null) }
        }
    }

    private fun load() = screenModelScope.launch {
        _state.update { it.copy(mine = RequestState.Loading, platform = RequestState.Loading, history = emptyMap()) }
        val mine = async { repo.myPolicies() }
        val platform = async { repo.platform() }
        val m = mine.await(); val p = platform.await()
        _state.update { it.copy(mine = m, platform = p) }
    }

    private fun loadHistory(type: PolicyType) = screenModelScope.launch {
        _state.update { it.copy(history = it.history + (type to RequestState.Loading)) }
        val r = repo.myVersions(type).map { l -> l.sortedByDescending { it.versionNo ?: 0 } }
        _state.update { it.copy(history = it.history + (type to r)) }
    }

    private fun publish(e: ProviderPoliciesEvent.Publish) {
        if (_state.value.publishing) return
        _state.update { it.copy(publishing = true, publishError = null) }
        screenModelScope.launch {
            when (val r = repo.publish(e.type, e.draft)) {
                is RequestState.Success -> {
                    _state.update { it.copy(publishing = false) }
                    AppState.toast(r.data.versionNo?.let { tr("{0} policy version {1} published.", e.type.label, it) } ?: tr("{0} policy published.", e.type.label))
                    e.onDone()
                    load()
                    loadHistory(e.type)
                }
                is RequestState.Error -> _state.update { it.copy(publishing = false, publishError = r) }
                else -> _state.update { it.copy(publishing = false) }
            }
        }
    }
}

/** Which numbers each policy type uses (§13). */
private val PolicyType.usesPeriod get() = this == PolicyType.RETURN || this == PolicyType.REFUND || this == PolicyType.WARRANTY
private val PolicyType.usesFee get() = this == PolicyType.CANCELLATION || this == PolicyType.NO_SHOW
private val PolicyType.usesFreeHours get() = this == PolicyType.CANCELLATION
private val PolicyType.periodLabel get() = if (this == PolicyType.WARRANTY) tr("Warranty length (days)") else tr("Window (days)")

// ── Screen ─────────────────────────────────────────────────────────────────────────────────────────
/** Provider policies (§13): current effective terms per type, publish a new version, version history. */
class ProviderPoliciesScreen : Screen {
    override val key: ScreenKey = "provider-policies"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderPoliciesViewModel>()
        val state by vm.state.collectAsState()
        var publishing by remember { mutableStateOf<Policy?>(null) }
        var expanded by remember { mutableStateOf<PolicyType?>(null) }

        PageHeader(
            title = tr("Policies"),
            subtitle = tr("Your terms are snapshotted into every order when the customer accepts your offer. Versions are never overwritten."),
            trailing = { GhostButton(tr("Refresh"), icon = Icons.REFRESH) { vm.onEvent(ProviderPoliciesEvent.Refresh) } }
        )
        StateView(state.mine, onRetry = { vm.onEvent(ProviderPoliciesEvent.Refresh) }) { mine ->
            val platform = state.platform.getSuccessDataOrNull().orEmpty()
            Div(attrs = { classes("space-y-4") }) {
                PolicyType.editable.forEach { type ->
                    val current = mine.firstOrNull { it.type == type }
                    val default = platform.firstOrNull { it.type == type }
                    PolicyCard(
                        type, current, default,
                        expanded = expanded == type,
                        history = state.history[type],
                        onToggleHistory = {
                            if (expanded == type) expanded = null
                            else { expanded = type; vm.onEvent(ProviderPoliciesEvent.LoadHistory(type)) }
                        },
                        onPublish = { vm.onEvent(ProviderPoliciesEvent.ClearError); publishing = current ?: default ?: Policy(type, PolicySource.UNKNOWN, null, null, "", null, null, null) }
                    )
                }
            }
        }
        publishing?.let { base ->
            PublishDialog(base, state.platform.getSuccessDataOrNull()?.firstOrNull { it.type == base.type }, state.publishing, state.publishError,
                onDismiss = { publishing = null },
                onPublish = { draft -> vm.onEvent(ProviderPoliciesEvent.Publish(base.type, draft) { publishing = null }) })
        }
    }
}

@Composable
private fun PolicyCard(
    type: PolicyType,
    current: Policy?,
    platformDefault: Policy?,
    expanded: Boolean,
    history: RequestState<List<Policy>>?,
    onToggleHistory: () -> Unit,
    onPublish: () -> Unit
) {
    Card(classes = "p-5") {
        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0") }) {
                H3(attrs = { classes("text-base", "font-semibold", "text-heading") }) { Text(tr("{0} policy", type.label)) }
                P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(type.describes) }
            }
            when (current?.source) {
                PolicySource.PROVIDER -> StatusPill(current.versionNo?.let { tr("Your version {0}", it) } ?: tr("Your version"), Tone.Brand)
                PolicySource.PLATFORM -> StatusPill(tr("Platform default"), Tone.Neutral)
                else -> StatusPill(tr("Not set"), Tone.Neutral)
            }
        }
        if (current != null) {
            if (current.numbers.isNotBlank()) P(attrs = { classes("text-sm", "font-semibold", "text-heading", "mt-3") }) { Text(current.numbers) }
            P(attrs = { classes("text-sm", "text-body", "mt-2", "whitespace-pre-line") }) { Text(current.terms.ifBlank { tr("No terms text.") }) }
        }
        if (current?.source == PolicySource.PROVIDER && platformDefault != null) {
            Div(attrs = { classes("mt-3", "p-3", "rounded-neu-default", "bg-surface-secondary") }) {
                P(attrs = { classes("text-xs", "font-medium", "text-body-subtle") }) { Text(tr("Platform default, for comparison")) }
                if (platformDefault.numbers.isNotBlank()) P(attrs = { classes("text-sm", "text-heading", "mt-1") }) { Text(platformDefault.numbers) }
                P(attrs = { classes("text-sm", "text-body", "mt-1", "whitespace-pre-line") }) { Text(platformDefault.terms) }
            }
        }
        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mt-4") }) {
            SecondaryButton(tr("Publish new version"), icon = Icons.PLUS, onClick = onPublish)
            GhostButton(if (expanded) tr("Hide history") else tr("Version history"), icon = Icons.HISTORY, onClick = onToggleHistory)
        }
        if (expanded) Div(attrs = { classes("mt-4", "border-t", "border-default", "pt-4") }) {
            StateView(history ?: RequestState.Loading, skeleton = { LoadingSkeletons(2, "h-16") }) { versions ->
                if (versions.isEmpty()) P(attrs = { classes("text-sm", "text-body-subtle") }) {
                    Text(tr("You haven't published a {0} policy. The platform default applies.", type.label.lowercase()))
                } else Div(attrs = { classes("space-y-3") }) {
                    versions.forEach { v ->
                        Div(attrs = { classes("border-s-2", "border-default", "ps-3") }) {
                            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) {
                                Text(if (v.versionId != null && v.versionId == current?.versionId) tr("Version {0} (current)", v.versionNo ?: "?") else tr("Version {0}", v.versionNo ?: "?"))
                            }
                            if (v.numbers.isNotBlank()) P(attrs = { classes("text-sm", "text-heading") }) { Text(v.numbers) }
                            P(attrs = { classes("text-sm", "text-body", "whitespace-pre-line") }) { Text(v.terms) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PublishDialog(
    base: Policy,
    platformDefault: Policy?,
    busy: Boolean,
    error: RequestState.Error?,
    onDismiss: () -> Unit,
    onPublish: (PolicyDraft) -> Unit
) {
    val type = base.type
    var terms by remember { mutableStateOf(base.terms) }
    var period by remember { mutableStateOf(base.periodDays?.toString().orEmpty()) }
    var fee by remember { mutableStateOf(amountText(base.feePercent)) }
    var freeHours by remember { mutableStateOf(base.freeCancellationHours?.toString().orEmpty()) }

    val periodV = period.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    val feeV = parseAmount(fee)
    val hoursV = freeHours.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    val periodError = if (period.isNotBlank() && (periodV == null || periodV < 0)) tr("Whole days, 0 or more.") else null
    val feeError = if (feeV != null && (feeV.isNaN() || feeV < 0 || feeV > 100)) tr("Between 0 and 100.") else null
    val hoursError = if (freeHours.isNotBlank() && (hoursV == null || hoursV < 0)) tr("Whole hours, 0 or more.") else null
    val termsError = when {
        terms.isBlank() -> tr("Write the terms customers agree to.")
        terms.length > 10_000 -> tr("At most 10,000 characters.")
        else -> null
    }
    val valid = termsError == null && periodError == null && feeError == null && hoursError == null

    Modal(open = true, title = tr("New {0} policy version", type.label.lowercase()), onDismiss = { if (!busy) onDismiss() }, variant = ModalVariant.Form, footer = {
        SecondaryButton(tr("Cancel"), disabled = busy, onClick = onDismiss)
        PrimaryButton(tr("Publish"), loading = busy, disabled = !valid) {
            onPublish(PolicyDraft(
                terms = terms.trim(),
                periodDays = if (type.usesPeriod) periodV else null,
                feePercent = if (type.usesFee) feeV else null,
                freeCancellationHours = if (type.usesFreeHours) hoursV else null
            ))
        }
    }) {
        P(attrs = { classes("text-sm", "text-body") }) {
            Text(tr("Publishing creates a new version for future orders. Orders already accepted keep the version they were accepted with."))
        }
        if (type.usesPeriod) InputField(type.periodLabel, period, type = "number", error = periodError,
            hint = platformDefault?.periodDays?.let { tr("Platform default: {0} days. Shorter than the platform minimum is rejected.", it) }) { period = it }
        if (type.usesFee) InputField(tr("Fee (%)"), fee, type = "number", error = feeError,
            hint = platformDefault?.feePercent?.let { tr("Platform maximum applies (see the platform rules). Default: {0}%.", amountText(it)) }
                ?: tr("Platform maximum applies (see the platform rules).")) { fee = it }
        if (type.usesFreeHours) InputField(tr("Free cancellation until (hours before the appointment)"), freeHours, type = "number", error = hoursError,
            hint = platformDefault?.freeCancellationHours?.let { tr("Platform default: {0} hours.", it) }) { freeHours = it }
        TextArea(tr("Terms"), terms, rows = 8, required = true, error = termsError) { terms = it }
        if (error != null) {
            if (error.apiCode == "POLICY_VIOLATES_PLATFORM_RULES") Alert(AlertVariant.Danger,
                tr("This version is weaker than the platform rules allow (cancellation and no-show fees are capped; warranty and return / refund windows have a minimum). Adjust the numbers and try again."),
                heading = tr("Not allowed"))
            else FormError(error)
        }
    }
}
