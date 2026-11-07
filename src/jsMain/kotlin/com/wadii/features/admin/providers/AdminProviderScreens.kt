package com.wadii.features.admin.providers

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class AdminApplicationsScreen : Screen {
    override val key: ScreenKey get() = "AdminApplicationsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Provider applications"))
}

data class AdminApplicationScreen(val providerId: Long) : Screen {
    override val key: ScreenKey get() = "AdminApplicationScreen-$providerId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Application"))
}

class AdminProvidersScreen : Screen {
    override val key: ScreenKey get() = "AdminProvidersScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Providers"))
}
