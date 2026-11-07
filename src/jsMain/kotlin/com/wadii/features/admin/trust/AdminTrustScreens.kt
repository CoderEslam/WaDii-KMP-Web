package com.wadii.features.admin.trust

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class AdminDisputesScreen : Screen {
    override val key: ScreenKey get() = "AdminDisputesScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Disputes"))
}

class AdminWarrantyClaimsScreen : Screen {
    override val key: ScreenKey get() = "AdminWarrantyClaimsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Warranty claims"))
}

class AdminFraudScreen : Screen {
    override val key: ScreenKey get() = "AdminFraudScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Fraud flags"))
}
