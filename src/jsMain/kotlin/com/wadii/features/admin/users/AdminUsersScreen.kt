package com.wadii.features.admin.users

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDate
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AccountStatus
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.label
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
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
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

/** Every account (API_V1 §14 Users) with suspend / ban / reactivate. Support role. */
class AdminUsersScreen : Screen {
    override val key: ScreenKey get() = "AdminUsersScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)) { NeedRole(tr("Users"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminUsersViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Users"), subtitle = tr("Search accounts and restrict the ones that break the rules. Every action needs a reason.")) {
            FilterBar(onSubmit = { vm.onEvent(AdminUsersEvent.Search) }) {
                TextField(tr("Name, email or phone"), state.query, { vm.onEvent(AdminUsersEvent.QueryChanged(it)) }, type = "search")
                SelectField(tr("Status"), state.status?.name.orEmpty(), AccountStatus.selectable.map { it.name to it.label },
                    { vm.onEvent(AdminUsersEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, AccountStatus.UNKNOWN) })) },
                    emptyLabel = tr("Any status"))
                SearchButton()
            }
            PagedView(state.users, onRetry = { vm.onEvent(AdminUsersEvent.Refresh) }, onMore = { vm.onEvent(AdminUsersEvent.More) },
                empty = { NoRows(tr("No accounts match"), tr("Try another name, email or phone number."), onClear = { vm.onEvent(AdminUsersEvent.ClearFilters) }) }
            ) { users ->
                Muted(tr("{0} accounts", state.users.totalItems))
                AdminTable(listOf(Col(tr("Account")), Col(tr("Name")), Col(tr("Email")), Col(tr("Phone")), Col(tr("Status")), Col(tr("Role")), Col(tr("Joined")), Col(tr("Actions"))), tr("Users")) {
                    users.forEach { u -> UserRow(u) { action -> vm.onEvent(AdminUsersEvent.Ask(action, u)) } }
                }
            }
        }

        state.prompt?.let { p ->
            val (title, body, confirm) = when (p.action) {
                UserAction.SUSPEND -> Triple(tr("Suspend {0}?", p.subject), tr("They are signed out and can't use WaDii until an admin reactivates the account."), tr("Suspend account"))
                UserAction.BAN -> Triple(tr("Ban {0}?", p.subject), tr("A ban is for serious or repeated abuse. They are signed out and can't sign in again."), tr("Ban account"))
                UserAction.REACTIVATE -> Triple(tr("Reactivate {0}?", p.subject), tr("They can sign in and use WaDii again."), tr("Reactivate account"))
            }
            ReasonDialog(title, body, tr("Reason"), confirm, p.text, p.error, p.busy, danger = p.action != UserAction.REACTIVATE,
                onText = { vm.onEvent(AdminUsersEvent.PromptText(it)) }, onConfirm = { vm.onEvent(AdminUsersEvent.Confirm) },
                onCancel = { vm.onEvent(AdminUsersEvent.Dismiss) })
        }
    }
}

@Composable
private fun UserRow(u: AdminUser, onAction: (UserAction) -> Unit) {
    Tr {
        TextCell(ref(u.id), muted = true)
        Td(attrs = { cls("strong") }) { Text(u.fullName) }
        TextCell(u.email)
        TextCell(u.phone)
        Td { Tag(u.status.label, u.status.tone) }
        Td {
            Div(attrs = { cls("row-tight") }) {
                when {
                    u.admin -> Tag(u.adminRoles.joinToString(", ") { it.label }.ifBlank { tr("Admin") }, Tone.INFO)
                    u.applicationStatus != null -> Tag(tr("Provider: {0}", u.applicationStatus.label), u.applicationStatus.tone)
                    else -> Muted(tr("Customer"))
                }
            }
        }
        TextCell(formatDate(u.createdAt), muted = true)
        ActionsCell {
            when (u.status) {
                AccountStatus.ACTIVE -> {
                    Btn(tr("Suspend"), BtnKind.SECONDARY, small = true) { onAction(UserAction.SUSPEND) }
                    Btn(tr("Ban"), BtnKind.DANGER, small = true) { onAction(UserAction.BAN) }
                }
                AccountStatus.SUSPENDED -> {
                    Btn(tr("Reactivate"), BtnKind.SECONDARY, small = true) { onAction(UserAction.REACTIVATE) }
                    Btn(tr("Ban"), BtnKind.DANGER, small = true) { onAction(UserAction.BAN) }
                }
                AccountStatus.BANNED -> Btn(tr("Reactivate"), BtnKind.SECONDARY, small = true) { onAction(UserAction.REACTIVATE) }
                AccountStatus.UNKNOWN -> Muted("—")
            }
        }
    }
}
