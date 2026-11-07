package com.wadii.features.admin.finance

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class AdminSubscriptionsScreen : Screen {
    override val key: ScreenKey get() = "AdminSubscriptionsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Subscriptions"))
}

class AdminLedgerScreen : Screen {
    override val key: ScreenKey get() = "AdminLedgerScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Ledger"))
}
