package com.wadii.features.admin.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.features.admin.common.ActionsCell
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.TextCell
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.CheckField
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Tr

/** Service categories, active and inactive (API_V1 §14 Categories). Super admin only. */
class AdminCategoriesScreen : Screen {
    override val key: ScreenKey get() = "AdminCategoriesScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPER_ADMIN)) { NeedRole(tr("Categories"), AdminRole.SUPER_ADMIN); return }
        val vm = koinScreenModel<AdminCategoriesViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Categories"), subtitle = tr("Names, order and availability of the services customers can request. Codes are fixed.")) {
            StateView(state.categories, onRetry = { vm.onEvent(AdminCategoriesEvent.Refresh) }) { categories ->
                if (categories.isEmpty()) Sheet { EmptyState(tr("No categories"), tr("Categories come with the server set-up. Ask an engineer to seed them."), Icons.LAYERS) }
                else AdminTable(listOf(Col(tr("Order"), numeric = true), Col(tr("Code")), Col(tr("English name")), Col(tr("Arabic name")),
                    Col(tr("Vehicle")), Col(tr("Status")), Col(tr("Actions"))), tr("Categories")) {
                    categories.forEach { c ->
                        Tr {
                            NumCell(c.sortOrder.toString())
                            TextCell(c.code, muted = true)
                            TextCell(c.nameEn)
                            Td(attrs = { attr("lang", "ar"); attr("dir", "rtl") }) { org.jetbrains.compose.web.dom.Text(c.nameAr) }
                            TextCell(if (c.vehicleRequired) tr("Required") else tr("Not needed"))
                            Td { if (c.active) Tag(tr("Active"), Tone.OK) else Tag(tr("Hidden"), Tone.MUTED) }
                            ActionsCell { Btn(tr("Edit"), BtnKind.SECONDARY, icon = Icons.PENCIL, small = true) { vm.onEvent(AdminCategoriesEvent.Edit(c)) } }
                        }
                    }
                }
            }
        }

        state.form?.let { f ->
            Dialog(tr("Edit {0}", f.category.code), onClose = { vm.onEvent(AdminCategoriesEvent.Close) }, footer = {
                SecondaryButton(tr("Cancel"), enabled = !f.saving) { vm.onEvent(AdminCategoriesEvent.Close) }
                Btn(tr("Save category"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(AdminCategoriesEvent.Save) }
            }) {
                f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
                Div(attrs = { cls("grid-2") }) {
                    TextField(tr("English name"), f.nameEn, { vm.onEvent(AdminCategoriesEvent.FormChanged(f.copy(nameEn = it, errors = f.errors - "nameEn"))) }, error = f.errors["nameEn"], required = true, maxLength = 80)
                    TextField(tr("Arabic name"), f.nameAr, { vm.onEvent(AdminCategoriesEvent.FormChanged(f.copy(nameAr = it, errors = f.errors - "nameAr"))) }, error = f.errors["nameAr"], required = true, maxLength = 80)
                }
                NumberField(tr("Sort order"), f.sortOrder, { vm.onEvent(AdminCategoriesEvent.FormChanged(f.copy(sortOrder = it, errors = f.errors - "sortOrder"))) },
                    error = f.errors["sortOrder"], integer = true, required = true, hint = tr("Lower numbers come first."))
                CheckField(tr("Vehicle required"), f.vehicleRequired, { vm.onEvent(AdminCategoriesEvent.FormChanged(f.copy(vehicleRequired = it))) },
                    hint = tr("Customers must pick a car when they request this service."))
                CheckField(tr("Active"), f.active, { vm.onEvent(AdminCategoriesEvent.FormChanged(f.copy(active = it))) },
                    hint = tr("Hidden categories can't be requested and are not offered to providers. Existing orders keep them."))
            }
        }
    }
}
