package com.wadii.features.admin.users

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class AdminUsersScreen : Screen {
    override val key: ScreenKey get() = "AdminUsersScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Users"))
}

class AdminAccountsScreen : Screen {
    override val key: ScreenKey get() = "AdminAccountsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Admin accounts"))
}
