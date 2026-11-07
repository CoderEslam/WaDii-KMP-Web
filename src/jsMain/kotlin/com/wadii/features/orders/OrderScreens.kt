package com.wadii.features.orders

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

data class OrdersScreen(val asProvider: Boolean = false) : Screen {
    override val key: ScreenKey get() = "OrdersScreen-$asProvider"

    @Composable
    override fun Content() = NotBuiltYet(tr("Orders"))
}

data class OrderDetailScreen(val orderId: Long) : Screen {
    override val key: ScreenKey get() = "OrderDetailScreen-$orderId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Order"))
}
