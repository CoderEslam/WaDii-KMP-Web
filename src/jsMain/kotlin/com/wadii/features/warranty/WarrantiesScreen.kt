package com.wadii.features.warranty

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

data class WarrantiesScreen(val asProvider: Boolean = false) : Screen {
    override val key: ScreenKey get() = "WarrantiesScreen-$asProvider"

    @Composable
    override fun Content() = NotBuiltYet(tr("Warranty"))
}
