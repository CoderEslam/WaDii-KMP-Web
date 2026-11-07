package com.wadii.features.provider.promotions

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDate
import com.wadii.core.todayDate
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.CatalogService
import com.wadii.domain.provider.ProviderWorkspaceRepository
import com.wadii.domain.provider.Promotion
import com.wadii.domain.provider.PromotionDraft
import com.wadii.features.provider.FormError
import com.wadii.state.AppState
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

// ── State / events / ViewModel ─────────────────────────────────────────────────────────────────────
data class ProviderPromotionsState(
    /** Own provider id, needed for `GET /offers?providerId=`. */
    val providerId: RequestState<Long> = RequestState.Idle,
    val promotions: Paged<Promotion> = Paged(),
    val catalog: List<CatalogService> = emptyList(),
    val saving: Boolean = false,
    val error: RequestState.Error? = null
)

sealed interface ProviderPromotionsEvent {
    data object Refresh : ProviderPromotionsEvent
    data object LoadMore : ProviderPromotionsEvent
    data object ClearError : ProviderPromotionsEvent
    /** [id] null = create. */
    data class Save(val id: Long?, val draft: PromotionDraft, val onDone: () -> Unit) : ProviderPromotionsEvent
    data class Delete(val id: Long, val onDone: () -> Unit) : ProviderPromotionsEvent
}

class ProviderPromotionsViewModel(
    private val repo: ProviderWorkspaceRepository,
    private val catalogRepo: CatalogRepository
) : BaseViewModel<ProviderPromotionsState, ProviderPromotionsEvent>() {
    override val initialState get() = ProviderPromotionsState()
    override val state = _state.asStateFlow()

    init { start() }

    override fun onEvent(event: ProviderPromotionsEvent) {
        when (event) {
            ProviderPromotionsEvent.Refresh -> if (_state.value.providerId is RequestState.Success) loadPage(reset = true) else start()
            ProviderPromotionsEvent.LoadMore -> if (!_state.value.promotions.loading && !_state.value.promotions.endReached) loadPage(reset = false)
            ProviderPromotionsEvent.ClearError -> _state.update { it.copy(error = null) }
            is ProviderPromotionsEvent.Save -> mutate(if (event.id == null) tr("Promotion published.") else tr("Promotion saved."), {
                if (event.id == null) repo.createPromotion(event.draft).map { } else repo.updatePromotion(event.id, event.draft).map { }
            }, event.onDone)
            is ProviderPromotionsEvent.Delete -> mutate(tr("Promotion deleted."), { repo.deletePromotion(event.id) }, event.onDone)
        }
    }

    private fun start() = screenModelScope.launch {
        _state.update { it.copy(providerId = RequestState.Loading) }
        catalogRepo.services().getSuccessDataOrNull()?.let { c -> _state.update { it.copy(catalog = c.filter { s -> s.active }) } }
        val id = repo.me().map { it.id }
        _state.update { it.copy(providerId = id) }
        if (id is RequestState.Success) loadPage(reset = true)
    }

    private fun loadPage(reset: Boolean) {
        val id = _state.value.providerId.getSuccessDataOrNull() ?: return
        val page = if (reset) 0 else _state.value.promotions.nextPage
        _state.update { it.copy(promotions = it.promotions.startLoading()) }
        screenModelScope.launch {
            val r = repo.promotions(id, page)
            _state.update {
                when (r) {
                    is RequestState.Success -> it.copy(promotions = it.promotions.loaded(r.data, reset))
                    is RequestState.Error -> it.copy(promotions = it.promotions.failed(r))
                    else -> it
                }
            }
        }
    }

    private fun mutate(success: String, call: suspend () -> RequestState<Unit>, onDone: () -> Unit) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, error = null) }
        screenModelScope.launch {
            when (val r = call()) {
                is RequestState.Success -> {
                    _state.update { it.copy(saving = false) }
                    AppState.toast(success)
                    onDone()
                    loadPage(reset = true)
                }
                is RequestState.Error -> {
                    _state.update { it.copy(saving = false, error = r) }
                    AppState.toast(r.message, true)
                }
                else -> _state.update { it.copy(saving = false) }
            }
        }
    }
}

// ── Screen ─────────────────────────────────────────────────────────────────────────────────────────
/** Promotional offers of the signed-in provider (§20): list, create, edit, delete. */
class ProviderPromotionsScreen : Screen {
    override val key: ScreenKey = "provider-promotions"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderPromotionsViewModel>()
        val state by vm.state.collectAsState()
        var editing by remember { mutableStateOf<Promotion?>(null) }
        var creating by remember { mutableStateOf(false) }
        var deleting by remember { mutableStateOf<Promotion?>(null) }
        val today = todayDate()

        PageHeader(
            title = tr("Promotions"),
            subtitle = tr("Deals shown on your profile and in the offers feed until their end date. Customers can save them."),
            actionLabel = tr("New promotion"),
            actionIcon = Icons.PLUS,
            onAction = { vm.onEvent(ProviderPromotionsEvent.ClearError); creating = true }
        )
        StateView(state.providerId, onRetry = { vm.onEvent(ProviderPromotionsEvent.Refresh) }) {
            PagedList(
                paged = state.promotions,
                emptyIcon = Icons.TAG,
                emptyTitle = tr("No promotions yet"),
                emptyHint = tr("Create a deal such as \"10% off brake service this month\" to attract customers."),
                onRetry = { vm.onEvent(ProviderPromotionsEvent.Refresh) },
                onLoadMore = { vm.onEvent(ProviderPromotionsEvent.LoadMore) },
                containerClasses = "grid grid-cols-1 md:grid-cols-2 gap-4",
                key = { it.id }
            ) { p ->
                val ended = p.endDate != null && p.endDate < today
                Card(classes = "p-5 flex flex-col") {
                    Div(attrs = { classes("flex", "items-start", "justify-between", "gap-2") }) {
                        H3(attrs = { classes("text-base", "font-semibold", "text-heading", "break-words") }) { Text(p.title) }
                        StatusPill(if (ended) tr("Ended") else tr("Live"), if (ended) Tone.Neutral else Tone.Success)
                    }
                    P(attrs = { classes("text-sm", "text-body", "mt-2", "whitespace-pre-line", "flex-1") }) { Text(p.description) }
                    if (p.services.isNotEmpty()) Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3") }) {
                        p.services.forEach { Badge(it.name, BadgeVariant.Gray) }
                    }
                    P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) { Text(tr("Ends {0}", formatDate(p.endDate))) }
                    Div(attrs = { classes("flex", "gap-2", "mt-3") }) {
                        GhostButton(tr("Edit"), icon = Icons.PENCIL) { vm.onEvent(ProviderPromotionsEvent.ClearError); editing = p }
                        GhostButton(tr("Delete"), icon = Icons.TRASH) { deleting = p }
                    }
                }
            }
        }

        if (creating || editing != null) {
            PromotionDialog(editing, state.catalog, state.saving, state.error,
                onDismiss = { creating = false; editing = null },
                onSave = { draft -> vm.onEvent(ProviderPromotionsEvent.Save(editing?.id, draft) { creating = false; editing = null }) })
        }
        ConfirmDialog(
            open = deleting != null,
            title = tr("Delete promotion?"),
            body = tr("\"{0}\" disappears from your profile and from customers' saved offers. This can't be undone.", deleting?.title),
            confirmLabel = tr("Delete"),
            danger = true,
            busy = state.saving,
            onConfirm = { deleting?.let { p -> vm.onEvent(ProviderPromotionsEvent.Delete(p.id) { deleting = null }) } },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun PromotionDialog(
    promotion: Promotion?,
    catalog: List<CatalogService>,
    saving: Boolean,
    error: RequestState.Error?,
    onDismiss: () -> Unit,
    onSave: (PromotionDraft) -> Unit
) {
    var title by remember { mutableStateOf(promotion?.title.orEmpty()) }
    var description by remember { mutableStateOf(promotion?.description.orEmpty()) }
    var endDate by remember { mutableStateOf(promotion?.endDate.orEmpty()) }
    var services by remember { mutableStateOf(promotion?.services?.map { it.id }?.toSet() ?: emptySet()) }
    val today = todayDate()

    val titleError = when { title.isBlank() -> tr("Give the promotion a title."); title.length > 200 -> tr("At most 200 characters."); else -> null }
    val descError = when { description.isBlank() -> tr("Describe the deal."); description.length > 4000 -> tr("At most 4000 characters."); else -> null }
    val dateError = when { endDate.isBlank() -> tr("Pick the last day of the deal."); endDate < today -> tr("The end date can't be in the past."); else -> null }

    Modal(open = true, title = if (promotion == null) tr("New promotion") else tr("Edit promotion"), onDismiss = { if (!saving) onDismiss() }, variant = ModalVariant.Form, footer = {
        SecondaryButton(tr("Cancel"), disabled = saving, onClick = onDismiss)
        PrimaryButton(if (promotion == null) tr("Publish") else tr("Save"), loading = saving, disabled = titleError != null || descError != null || dateError != null) {
            onSave(PromotionDraft(title, description, endDate, services.toList()))
        }
    }) {
        InputField(tr("Title"), title, required = true, error = titleError) { title = it }
        TextArea(tr("Description"), description, rows = 4, required = true, error = descError) { description = it }
        InputField(tr("Ends on"), endDate, type = "date", required = true, error = dateError, hint = tr("The promotion is shown until the end of this day.")) { endDate = it }
        Div {
            P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text(tr("Services it applies to (optional)")) }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                catalog.forEach { s ->
                    val on = s.id in services
                    Chip(s.name, on, icon = if (on) Icons.CHECK else null) { services = if (on) services - s.id else services + s.id }
                }
            }
        }
        FormError(error)
    }
}
