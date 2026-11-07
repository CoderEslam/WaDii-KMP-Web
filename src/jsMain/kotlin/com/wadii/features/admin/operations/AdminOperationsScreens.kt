package com.wadii.features.admin.operations

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class AdminRequestsScreen : Screen {
    override val key: ScreenKey get() = "AdminRequestsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Requests"))
}

class AdminOrdersScreen : Screen {
    override val key: ScreenKey get() = "AdminOrdersScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Orders"))
}
