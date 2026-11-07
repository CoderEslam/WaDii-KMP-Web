package com.wadii.features.customer.requests

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class RequestsScreen : Screen {
    override val key: ScreenKey get() = "RequestsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("My requests"))
}

data class CreateRequestScreen(val providerId: Long? = null, val providerName: String? = null, val editRequestId: Long? = null) : Screen {
    override val key: ScreenKey get() = "CreateRequestScreen-$providerId-$providerName-$editRequestId"

    @Composable
    override fun Content() = NotBuiltYet(tr("New request"))
}

data class RequestDetailScreen(val requestId: Long) : Screen {
    override val key: ScreenKey get() = "RequestDetailScreen-$requestId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Request"))
}
