package com.wadii.features.admin.providers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.ProviderStatus
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.ClickRow
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.OpenCell
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.SearchButton
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.ref
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Muted
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.SelectField
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import org.jetbrains.compose.web.dom.Td

/** Every provider (API_V1 §14 Providers) with suspend / reactivate. Support role. */
class AdminProvidersScreen : Screen {
    override val key: ScreenKey get() = "AdminProvidersScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Providers"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminProvidersViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Providers"), subtitle = tr("A suspended provider stops receiving requests. Orders already accepted keep running.")) {
            FilterBar(onSubmit = { vm.onEvent(AdminProvidersEvent.Search) }) {
                TextField(tr("Business name or phone"), state.query, { vm.onEvent(AdminProvidersEvent.QueryChanged(it)) }, type = "search")
                SelectField(tr("Status"), state.status?.name.orEmpty(), listOf(ProviderStatus.ACTIVE, ProviderStatus.SUSPENDED).map { it.name to it.label },
                    { vm.onEvent(AdminProvidersEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, ProviderStatus.UNKNOWN) })) },
                    emptyLabel = tr("Any status"))
                SearchButton()
            }
            PagedView(state.providers, onRetry = { vm.onEvent(AdminProvidersEvent.Refresh) }, onMore = { vm.onEvent(AdminProvidersEvent.More) },
                empty = { NoRows(tr("No providers match"), tr("Try another name or clear the filters."), onClear = { vm.onEvent(AdminProvidersEvent.ClearFilters) }) }
            ) { providers ->
                Muted(tr("{0} providers", state.providers.totalItems))
                AdminTable(listOf(Col(tr("Business")), Col(tr("Provider")), Col(tr("Area")), Col(tr("Application")), Col(tr("Status")), Col(tr("Rating"), numeric = true),
                    Col(tr("Completed orders"), numeric = true), Col(tr("Joined")), Col(tr("Actions"))), tr("Providers")) {
                    providers.forEach { p ->
                        val open = { navigator.push(AdminApplicationScreen(p.providerId)) }
                        ClickRow(open) {
                            OpenCell(p.businessName.ifBlank { tr("Unnamed business") }, tr("Open provider {0}", p.businessName), open)
                            TextCell(ref(p.providerId), muted = true)
                            TextCell(Catalog.areaName(p.areaId))
                            Td { Tag(p.applicationStatus.label, p.applicationStatus.tone) }
                            Td { Tag(p.providerStatus.label, p.providerStatus.tone) }
                            NumCell(p.ratingAverage?.let { avg -> "★ ${kotlin.math.round(avg * 10) / 10}" + (p.ratingCount?.let { c -> " ($c)" } ?: "") } ?: "—")
                            NumCell(p.completedOrders?.toString() ?: "—")
                            TextCell(formatDate(p.createdAt), muted = true)
                            ActionsCell {
                                when (p.providerStatus) {
                                    ProviderStatus.ACTIVE -> Btn(tr("Suspend"), BtnKind.DANGER, small = true) { vm.onEvent(AdminProvidersEvent.Ask(ProviderAction.SUSPEND, p)) }
                                    ProviderStatus.SUSPENDED -> Btn(tr("Reactivate"), BtnKind.SECONDARY, small = true) { vm.onEvent(AdminProvidersEvent.Ask(ProviderAction.REACTIVATE, p)) }
                                    ProviderStatus.UNKNOWN -> Muted("—")
                                }
                            }
                        }
                    }
                }
            }
        }

        state.prompt?.let { p ->
            val suspend = p.action == ProviderAction.SUSPEND
            ReasonDialog(
                if (suspend) tr("Suspend {0}?", p.subject) else tr("Reactivate {0}?", p.subject),
                if (suspend) tr("The provider stops receiving new requests and can't send offers. Accepted orders stay as they are.")
                else tr("The provider receives requests and can send offers again."),
                tr("Reason"), if (suspend) tr("Suspend provider") else tr("Reactivate provider"), p.text, p.error, p.busy, danger = suspend,
                onText = { vm.onEvent(AdminProvidersEvent.PromptText(it)) }, onConfirm = { vm.onEvent(AdminProvidersEvent.Confirm) },
                onCancel = { vm.onEvent(AdminProvidersEvent.Dismiss) })
        }
    }
}
