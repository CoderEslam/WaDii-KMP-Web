package com.wadii.features.admin.trust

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
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.domain.shared.WarrantyClaimStatus
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.ref
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.ui.Muted
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.PrivateGallery
import com.wadii.ui.QuietButton
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import com.wadii.ui.cls
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

data class AdminWarrantyClaimsState(
    val status: WarrantyClaimStatus? = null,
    val claims: Paged<WarrantyClaim> = Paged()
)

sealed interface AdminWarrantyClaimsEvent {
    data class StatusChanged(val status: WarrantyClaimStatus?) : AdminWarrantyClaimsEvent
    data object Refresh : AdminWarrantyClaimsEvent
    data object More : AdminWarrantyClaimsEvent
}

class AdminWarrantyClaimsViewModel(private val repo: AdminRepository) : BaseViewModel<AdminWarrantyClaimsState, AdminWarrantyClaimsEvent>() {
    override val initialState: AdminWarrantyClaimsState get() = AdminWarrantyClaimsState()
    override val state: StateFlow<AdminWarrantyClaimsState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminWarrantyClaimsEvent) {
        when (event) {
            is AdminWarrantyClaimsEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            AdminWarrantyClaimsEvent.Refresh -> load(reset = true)
            AdminWarrantyClaimsEvent.More -> load(reset = false)
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.claims.loading || s.claims.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.claims
        _state.value = s.copy(claims = current.startLoading())
        val r = repo.warrantyClaims(s.status?.name, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(claims = current.after(r))
    }
}

/** Warranty claims, read-only (API_V1 §14 Warranty claims). Escalated claims become disputes. Support role. */
class AdminWarrantyClaimsScreen : Screen {
    override val key: ScreenKey get() = "AdminWarrantyClaimsScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Warranty claims"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminWarrantyClaimsViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Warranty claims"), subtitle = tr("Claims customers made under a provider's warranty. Escalated claims are handled as disputes.")) {
            FilterBar {
                SelectField(tr("Status"), state.status?.name.orEmpty(), WarrantyClaimStatus.entries.filter { it != WarrantyClaimStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminWarrantyClaimsEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, WarrantyClaimStatus.UNKNOWN) })) }, emptyLabel = tr("Any status"))
            }
            PagedView(state.claims, onRetry = { vm.onEvent(AdminWarrantyClaimsEvent.Refresh) }, onMore = { vm.onEvent(AdminWarrantyClaimsEvent.More) },
                empty = { NoRows(tr("No warranty claims here"), tr("Nothing matches this status."), onClear = { vm.onEvent(AdminWarrantyClaimsEvent.StatusChanged(null)) }) }
            ) { rows ->
                Muted(tr("{0} claims", state.claims.totalItems))
                AdminTable(listOf(Col(tr("Claim")), Col(tr("Order")), Col(tr("Status")), Col(tr("Description")), Col(tr("Provider note")), Col(tr("Evidence")), Col(tr("Created")), Col(tr("Answered"))), tr("Warranty claims")) {
                    rows.forEach { c ->
                        Tr {
                            TextCell(ref(c.id), muted = true)
                            Td {
                                val orderId = c.orderId
                                if (orderId == null) Text("—")
                                else QuietButton(tr("Order {0}", ref(orderId)), small = true) { navigator.push(OrderDetailScreen(orderId)) }
                            }
                            Td { Tag(c.status.label, c.status.tone) }
                            Td(attrs = { cls("prose") }) { Text(c.description) }
                            TextCell(c.providerNote)
                            Td { if (c.evidenceKeys.isEmpty()) Text("—") else PrivateGallery(c.evidenceKeys, tr("Claim evidence")) }
                            TextCell(formatDateTime(c.createdAt), muted = true)
                            TextCell(c.respondedAt?.let { formatDateTime(it) }, muted = true)
                        }
                    }
                }
            }
        }
    }
}
