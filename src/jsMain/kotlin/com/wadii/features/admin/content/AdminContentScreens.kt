package com.wadii.features.admin.content

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class AdminListingsScreen : Screen {
    override val key: ScreenKey get() = "AdminListingsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Listing moderation"))
}

class AdminRatingsScreen : Screen {
    override val key: ScreenKey get() = "AdminRatingsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Ratings"))
}
