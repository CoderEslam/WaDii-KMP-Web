package com.wadii.features.admin.operations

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
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.OrderSummary
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.ClickRow
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.OpenCell
import com.wadii.features.admin.common.Prompt
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.SearchButton
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.after
import com.wadii.features.admin.common.dialogMessage
import com.wadii.features.admin.common.reasonError
import com.wadii.features.admin.common.settle
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import com.wadii.ui.parseIntOrNull
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Td

data class AdminOrdersState(
    val status: OrderStatus? = null,
    val cashStatus: CashStatus? = null,
    val providerId: String = "",
    val categoryId: Long? = null,
    val orders: Paged<OrderSummary> = Paged(),
    val cancel: Prompt<Unit>? = null
)

sealed interface AdminOrdersEvent {
    data class StatusChanged(val status: OrderStatus?) : AdminOrdersEvent
    data class CashChanged(val cash: CashStatus?) : AdminOrdersEvent
    data class ProviderChanged(val value: String) : AdminOrdersEvent
    data class CategoryChanged(val id: Long?) : AdminOrdersEvent
    data object Search : AdminOrdersEvent
    data object ClearFilters : AdminOrdersEvent
    data object Refresh : AdminOrdersEvent
    data object More : AdminOrdersEvent
    data class AskCancel(val order: OrderSummary) : AdminOrdersEvent
    data class ReasonChanged(val text: String) : AdminOrdersEvent
    data object ConfirmCancel : AdminOrdersEvent
    data object Dismiss : AdminOrdersEvent
}

class AdminOrdersViewModel(private val repo: AdminRepository) : BaseViewModel<AdminOrdersState, AdminOrdersEvent>() {
    override val initialState: AdminOrdersState get() = AdminOrdersState()
    override val state: StateFlow<AdminOrdersState> = _state.asStateFlow()

    private var generation = 0

    init { load(reset = true) }

    override fun onEvent(event: AdminOrdersEvent) {
        when (event) {
            is AdminOrdersEvent.StatusChanged -> { _state.value = _state.value.copy(status = event.status); load(reset = true) }
            is AdminOrdersEvent.CashChanged -> { _state.value = _state.value.copy(cashStatus = event.cash); load(reset = true) }
            is AdminOrdersEvent.CategoryChanged -> { _state.value = _state.value.copy(categoryId = event.id); load(reset = true) }
            is AdminOrdersEvent.ProviderChanged -> updateState { it.copy(providerId = event.value) }
            AdminOrdersEvent.Search, AdminOrdersEvent.Refresh -> load(reset = true)
            AdminOrdersEvent.ClearFilters -> { _state.value = _state.value.copy(status = null, cashStatus = null, providerId = "", categoryId = null); load(reset = true) }
            AdminOrdersEvent.More -> load(reset = false)
            is AdminOrdersEvent.AskCancel -> updateState { it.copy(cancel = Prompt(Unit, event.order.id, "#${event.order.id}")) }
            is AdminOrdersEvent.ReasonChanged -> updateState { s -> s.copy(cancel = s.cancel?.copy(text = event.text, error = null)) }
            AdminOrdersEvent.ConfirmCancel -> cancel()
            AdminOrdersEvent.Dismiss -> updateState { it.copy(cancel = null) }
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val s = _state.value
        if (!reset && (s.orders.loading || s.orders.endReached)) return@launch
        val g = if (reset) ++generation else generation
        val current = if (reset) Paged() else s.orders
        _state.value = s.copy(orders = current.startLoading())
        val r = repo.orders(s.status?.name, s.cashStatus?.name, parseIntOrNull(s.providerId)?.toLong(), s.categoryId, current.nextPage)
        if (g == generation) _state.value = _state.value.copy(orders = current.after(r))
    }

    private fun cancel() {
        val p = _state.value.cancel ?: return
        reasonError(p.text)?.let { e -> updateState { it.copy(cancel = p.copy(error = e)) }; return }
        screenModelScope.launch {
            _state.value = _state.value.copy(cancel = p.copy(busy = true))
            val err = repo.cancelOrder(p.id, p.text.trim()).settle(tr("Order canceled"))
            if (err == null) { _state.value = _state.value.copy(cancel = null); load(reset = true) }
            else _state.value = _state.value.copy(cancel = p.copy(busy = false, error = dialogMessage(err)))
        }
    }
}

/** Every service order (API_V1 §14 Orders) with the four filters and an admin cancel. Support role. */
class AdminOrdersScreen : Screen {
    override val key: ScreenKey get() = "AdminOrdersScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Orders"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminOrdersViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Orders"), subtitle = tr("Accepted service orders. Cash status is what the parties reported; WaDii does not verify cash.")) {
            FilterBar(onSubmit = { vm.onEvent(AdminOrdersEvent.Search) }) {
                SelectField(tr("Status"), state.status?.name.orEmpty(), OrderStatus.entries.filter { it != OrderStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminOrdersEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, OrderStatus.UNKNOWN) })) }, emptyLabel = tr("Any status"))
                SelectField(tr("Cash"), state.cashStatus?.name.orEmpty(), CashStatus.entries.filter { it != CashStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminOrdersEvent.CashChanged(it.ifBlank { null }?.let { v -> wireEnum(v, CashStatus.UNKNOWN) })) }, emptyLabel = tr("Any cash status"))
                SelectField(tr("Service"), state.categoryId?.toString().orEmpty(), Catalog.categories.map { it.id.toString() to it.name },
                    { vm.onEvent(AdminOrdersEvent.CategoryChanged(it.toLongOrNull())) }, emptyLabel = tr("Any service"))
                NumberField(tr("Provider ID"), state.providerId, { vm.onEvent(AdminOrdersEvent.ProviderChanged(it)) }, integer = true)
                SearchButton()
            }
            PagedView(state.orders, onRetry = { vm.onEvent(AdminOrdersEvent.Refresh) }, onMore = { vm.onEvent(AdminOrdersEvent.More) },
                empty = { NoRows(tr("No orders match"), tr("Change or clear the filters."), onClear = { vm.onEvent(AdminOrdersEvent.ClearFilters) }) }
            ) { rows ->
                Muted(tr("{0} orders", state.orders.totalItems))
                AdminTable(listOf(Col(tr("Order")), Col(tr("Service")), Col(tr("Status")), Col(tr("Cash (reported)")), Col(tr("Party")),
                    Col(tr("Customer total"), numeric = true), Col(tr("Appointment")), Col(tr("Created")), Col(tr("Actions"))), tr("Orders")) {
                    rows.forEach { o ->
                        val open = { navigator.push(OrderDetailScreen(o.id)) }
                        ClickRow(open) {
                            OpenCell("#${o.id}", tr("Open order {0}", o.id), open)
                            TextCell(o.category?.name)
                            Td { Tag(o.status.label, o.status.tone) }
                            Td { Tag(o.cashStatus.label, o.cashStatus.tone) }
                            TextCell(o.counterpartName)
                            NumCell(formatMoney(o.customerTotal))
                            TextCell(formatDateTime(o.appointmentStart), muted = true)
                            TextCell(formatDateTime(o.createdAt), muted = true)
                            ActionsCell {
                                if (o.status in cancelable) Btn(tr("Cancel order"), BtnKind.DANGER, small = true) { vm.onEvent(AdminOrdersEvent.AskCancel(o)) }
                                else Muted("—")
                            }
                        }
                    }
                }
            }
        }

        state.cancel?.let { p ->
            ReasonDialog(tr("Cancel order {0}?", p.subject),
                tr("Both parties are told the order was canceled by WaDii, with this reason. This can't be undone."),
                tr("Reason both parties will see"), tr("Cancel order"), p.text, p.error, p.busy, danger = true,
                onText = { vm.onEvent(AdminOrdersEvent.ReasonChanged(it)) }, onConfirm = { vm.onEvent(AdminOrdersEvent.ConfirmCancel) },
                onCancel = { vm.onEvent(AdminOrdersEvent.Dismiss) })
        }
    }

    private companion object {
        /** Orders still running; the server re-checks (ORDER_INVALID_STATE re-fetches). */
        val cancelable = setOf(OrderStatus.ACCEPTED, OrderStatus.IN_PROGRESS, OrderStatus.PROVIDER_MARKED_COMPLETED,
            OrderStatus.INTERRUPTION_REQUESTED, OrderStatus.INTERRUPTION_STATEMENT_SUBMITTED, OrderStatus.DISPUTED)
    }
}
