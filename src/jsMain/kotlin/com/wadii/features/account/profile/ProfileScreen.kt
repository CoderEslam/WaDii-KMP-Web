package com.wadii.features.account.profile

import org.jetbrains.compose.web.attributes.onSubmit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.i18n.AppLanguage
import com.wadii.core.i18n.I18n
import com.wadii.core.i18n.tr
import com.wadii.core.session.Session
import com.wadii.domain.shared.ApplicationStatus
import com.wadii.features.provider.application.ProviderApplicationScreen
import com.wadii.features.shell.ModeSwitcher
import com.wadii.features.shell.switchMode
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.DangerButton
import com.wadii.ui.KeyValues
import com.wadii.ui.Page
import com.wadii.ui.Segmented
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import com.wadii.ui.cls
import com.wadii.core.wireEnum
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Form
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text

/** Account: details, modes, language, password, sessions (API_V1 §1). */
class ProfileScreen : Screen {
    override val key: ScreenKey get() = "ProfileScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProfileViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Account")) {
            StateView(state.me, onRetry = { vm.onEvent(ProfileEvent.Refresh) }) { me ->
                Div(attrs = { cls("grid-2") }) {
                    Sheet(tr("Your details")) {
                        Form(attrs = { cls("stack"); onSubmit { it.preventDefault(); vm.onEvent(ProfileEvent.SaveProfile) } }) {
                            TextField(tr("Full name"), state.fullName, { vm.onEvent(ProfileEvent.FullName(it)) }, autocomplete = "name", error = state.profileErrors["fullName"])
                            TextField(tr("Mobile number"), state.phone, { vm.onEvent(ProfileEvent.Phone(it)) }, type = "tel", inputMode = "tel", error = state.profileErrors["phone"])
                            KeyValues(listOf(tr("Email") to me.email, tr("Member since") to formatDate(me.createdAt)))
                            Div(attrs = { cls("form-actions") }) { Btn(tr("Save details"), BtnKind.PRIMARY, loading = state.saving, submit = true) }
                        }
                    }

                    Sheet(tr("Modes")) {
                        Div(attrs = { cls("stack") }) {
                            ModeSwitcher { navigator.switchMode(it) }
                            val provider = me.capabilities.provider
                            if (!me.canOperateAsProvider && !me.admin) {
                                Div(attrs = { cls("row-between") }) {
                                    Div(attrs = { cls("stack-sm") }) {
                                        Text(tr("Provider application"))
                                        if (provider != null) {
                                            val st = wireEnum(provider.applicationStatus, ApplicationStatus.UNKNOWN)
                                            Div { Tag(st.label, st.tone) }
                                        } else P(attrs = { cls("small", "muted") }) { Text(tr("Run a workshop or service? Apply to receive requests.")) }
                                    }
                                    SecondaryButton(if (provider == null) tr("Offer your services") else tr("Open application")) { navigator.push(ProviderApplicationScreen()) }
                                }
                            }
                        }
                    }

                    Sheet(tr("Language")) {
                        Segmented(tr("Language"), AppLanguage.entries.map { it.code to it.nativeName }, I18n.language.code) { code ->
                            AppLanguage.entries.firstOrNull { it.code == code }?.let { I18n.select(it) }
                        }
                    }

                    Sheet(tr("Password")) {
                        Form(attrs = { cls("stack"); onSubmit { it.preventDefault(); vm.onEvent(ProfileEvent.ChangePassword) } }) {
                            TextField(tr("Current password"), state.currentPassword, { vm.onEvent(ProfileEvent.CurrentPassword(it)) }, type = "password", autocomplete = "current-password", error = state.passwordErrors["currentPassword"])
                            TextField(tr("New password"), state.newPassword, { vm.onEvent(ProfileEvent.NewPassword(it)) }, type = "password", autocomplete = "new-password", hint = tr("At least 8 characters"), error = state.passwordErrors["newPassword"])
                            TextField(tr("Repeat new password"), state.confirmPassword, { vm.onEvent(ProfileEvent.ConfirmPassword(it)) }, type = "password", autocomplete = "new-password", error = state.passwordErrors["confirmPassword"])
                            P(attrs = { cls("small", "muted") }) { Text(tr("Changing your password signs you out on every other device.")) }
                            Div(attrs = { cls("form-actions") }) { Btn(tr("Change password"), BtnKind.SECONDARY, loading = state.changingPassword, submit = true) }
                        }
                    }

                    Sheet(tr("Sessions")) {
                        Div(attrs = { cls("row") }) {
                            SecondaryButton(tr("Sign out")) { vm.onEvent(ProfileEvent.SignOut) }
                            DangerButton(tr("Sign out everywhere")) { vm.onEvent(ProfileEvent.AskLogoutAll(true)) }
                        }
                    }
                }
            }
        }

        if (state.confirmLogoutAll) ConfirmDialog(
            title = tr("Sign out everywhere?"),
            body = tr("Every device signed in to {0}, including this one, will be signed out.", Session.user?.email ?: ""),
            confirmLabel = tr("Sign out everywhere"), danger = true, busy = state.loggingOut,
            onConfirm = { vm.onEvent(ProfileEvent.LogoutAll) }, onCancel = { vm.onEvent(ProfileEvent.AskLogoutAll(false)) }
        )
    }
}
