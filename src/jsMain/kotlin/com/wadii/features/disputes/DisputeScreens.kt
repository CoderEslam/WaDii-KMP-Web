package com.wadii.features.disputes

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class DisputesScreen : Screen {
    override val key: ScreenKey get() = "DisputesScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Disputes"))
}

data class DisputeDetailScreen(val disputeId: Long) : Screen {
    override val key: ScreenKey get() = "DisputeDetailScreen-$disputeId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Dispute"))
}
