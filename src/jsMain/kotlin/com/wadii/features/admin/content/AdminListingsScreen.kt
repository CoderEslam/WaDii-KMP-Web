package com.wadii.features.admin.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.Listing
import com.wadii.domain.shared.ListingStatus
import com.wadii.domain.shared.ListingVocabulary
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.ClickRow
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.OpenCell
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.settle
import com.wadii.features.seller.ListingDetailScreen
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Muted
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.PublicImage
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text

enum class ListingAction { APPROVE, REJECT }

data class AdminListingsState(
    val status: ListingStatus = ListingStatus.PENDING_REVIEW,
    val listings: Paged<Listing> = Paged(),
    /** Listing ids with an approve call in flight. */
    val approving: Set<Long> = emptySet(),
    val reject: Prompt<ListingAction>? = null
)

sealed interface AdminListingsEvent {
    data class StatusChanged(val status: ListingStatus) : AdminListingsEvent
    data object Refresh : AdminListingsEvent
    data object More : AdminListingsEvent
    data class Approve(val listing: Listing) : AdminListingsEvent
    data class AskReject(val listing: Listing) : AdminListingsEvent
    data class RejectText(val text: String) : AdminListingsEvent
    data object ConfirmReject : AdminListingsEvent
    data object Dismiss : AdminListingsEvent
}

class AdminListingsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminListingsState, AdminListingsEvent>() {
    override val initialState: AdminListingsState get() = AdminListingsState()
    override val state: StateFlow<AdminListingsState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminListingsEvent) {
        when (event) {
            is AdminListingsEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminListingsEvent.Refresh -> load(reset = true)
            AdminListingsEvent.More -> load(reset = false)
            is AdminListingsEvent.Approve -> approve(event.listing)
            is AdminListingsEvent.AskReject -> updateState { it.copy(reject = Prompt(ListingAction.REJECT, event.listing.id, event.listing.title)) }
            is AdminListingsEvent.RejectText -> updateState { s -> s.copy(reject = s.reject?.copy(text = event.text, error = null)) }
            AdminListingsEvent.ConfirmReject -> reject()
            AdminListingsEvent.Dismiss -> updateState { it.copy(reject = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.listings.loading || s.listings.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.listings
        _state.value = s.copy(listings = current.startLoading())
        val r = repo.listings(s.status.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(listings = current.after(r))
    }

    private fun approve(listing: Listing) {
        if (listing.id in _state.value.approving) return
        screenModelScope.launch {
            _state.value = _state.value.copy(approving = _state.value.approving + listing.id)
            val err = repo.approveListing(listing.id).settle(tr("Listing approved"))
            if (err != null) com.wadii.state.AppState.toast(err.message, isError = true)
            _state.value = _state.value.copy(approving = _state.value.approving - listing.id)
            load(reset = true)
        }
    }

    private fun reject() {
        val p = _state.value.reject ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(reject = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(reject = p.copy(busy = true))
            val err = repo.rejectListing(p.id, p.text.trim()).settle(tr("Listing rejected"))
            if (err == null) { _state.value = _state.value.copy(reject = null); load(reset = true) }
            else _state.value = _state.value.copy(reject = p.copy(busy = false, error = dialogMessage(err)))
        }
    }
}

/** Used-item listing moderation (API_V1 §14 Listings), waiting-for-review first. Content role. */
class AdminListingsScreen : Screen {
    override val key: ScreenKey get() = "AdminListingsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.CONTENT_ADMIN)) { NeedRole(tr("Listing moderation"), AdminRole.CONTENT_ADMIN); return }
        val vm = koinScreenModel<AdminListingsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Listing moderation"), subtitle = tr("Approve listings that follow the rules. A rejection reason is shown to the seller.")) {
            Tabs(tabs.map { it.name to it.label }, state.status.name) { vm.onEvent(AdminListingsEvent.StatusChanged(wireEnum(it, ListingStatus.PENDING_REVIEW))) }
            PagedView(state.listings, onRetry = { vm.onEvent(AdminListingsEvent.Refresh) }, onMore = { vm.onEvent(AdminListingsEvent.More) },
                empty = { NoRows(if (state.status == ListingStatus.PENDING_REVIEW) tr("Nothing to review") else tr("No listings here"),
                    if (state.status == ListingStatus.PENDING_REVIEW) tr("New listings appear here when sellers publish them.") else tr("Pick another tab to see other listings.")) }
            ) { rows ->
                Muted(tr("{0} listings", state.listings.totalItems))
                AdminTable(listOf(Col(tr("Photo")), Col(tr("Title")), Col(tr("Seller")), Col(tr("Category")), Col(tr("Condition")), Col(tr("Price"), numeric = true),
                    Col(tr("Area")), Col(tr("Status")), Col(tr("Created")), Col(tr("Actions"))), tr("Listings")) {
                    rows.forEach { l ->
                        val open = { navigator.push(ListingDetailScreen(l.id)) }
                        ClickRow(open) {
                            Td { l.photoKeys.firstOrNull()?.let { PublicImage(it, l.title) } ?: Text("—") }
                            OpenCell(l.title.ifBlank { "#${l.id}" }, tr("Open listing {0}", l.title), open)
                            TextCell(l.sellerName)
                            TextCell(ListingVocabulary.category(l.category))
                            TextCell(ListingVocabulary.condition(l.condition))
                            NumCell(formatMoney(l.price))
                            TextCell(Catalog.areaName(l.areaId).ifBlank { l.locationText.orEmpty() })
                            Td { Tag(l.status.label, l.status.tone) }
                            TextCell(formatDateTime(l.createdAt), muted = true)
                            ActionsCell {
                                if (l.status == ListingStatus.PENDING_REVIEW) {
                                    Btn(tr("Approve"), BtnKind.OK, small = true, loading = l.id in state.approving) { vm.onEvent(AdminListingsEvent.Approve(l)) }
                                    Btn(tr("Reject"), BtnKind.DANGER, small = true) { vm.onEvent(AdminListingsEvent.AskReject(l)) }
                                } else Muted("—")
                            }
                        }
                    }
                }
            }
        }

        state.reject?.let { p ->
            ReasonDialog(tr("Reject {0}?", p.subject), tr("The listing is not published. The seller sees your reason and can fix the listing."),
                tr("Reason the seller will see"), tr("Reject listing"), p.text, p.error, p.busy, danger = true,
                onText = { vm.onEvent(AdminListingsEvent.RejectText(it)) }, onConfirm = { vm.onEvent(AdminListingsEvent.ConfirmReject) },
                onCancel = { vm.onEvent(AdminListingsEvent.Dismiss) })
        }
    }

    private companion object {
        val tabs = listOf(ListingStatus.PENDING_REVIEW, ListingStatus.ACTIVE, ListingStatus.REJECTED, ListingStatus.SOLD, ListingStatus.EXPIRED, ListingStatus.CLOSED)
    }
}
