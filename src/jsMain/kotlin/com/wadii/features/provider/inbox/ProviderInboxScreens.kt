package com.wadii.features.provider.inbox

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class ProviderInboxScreen : Screen {
    override val key: ScreenKey get() = "ProviderInboxScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Request inbox"))
}

data class ProviderRequestScreen(val requestId: Long) : Screen {
    override val key: ScreenKey get() = "ProviderRequestScreen-$requestId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Request"))
}
