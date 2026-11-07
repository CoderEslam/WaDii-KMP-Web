package com.wadii.features.customer.providers

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

data class PublicProviderScreen(val providerId: Long) : Screen {
    override val key: ScreenKey get() = "PublicProviderScreen-$providerId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Provider"))
}
