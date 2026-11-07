package com.wadii.features.seller

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import com.wadii.core.i18n.tr
import com.wadii.features.shell.NotBuiltYet

// STUB: placeholder created by the shell so navigation compiles. Replace with the real screen.

class MarketScreen : Screen {
    override val key: ScreenKey get() = "MarketScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Used items"))
}

data class ListingDetailScreen(val listingId: Long) : Screen {
    override val key: ScreenKey get() = "ListingDetailScreen-$listingId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Listing"))
}

class MyListingsScreen : Screen {
    override val key: ScreenKey get() = "MyListingsScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("My listings"))
}

data class ListingEditorScreen(val listingId: Long? = null) : Screen {
    override val key: ScreenKey get() = "ListingEditorScreen-$listingId"

    @Composable
    override fun Content() = NotBuiltYet(tr("Listing"))
}

class SellerAccountScreen : Screen {
    override val key: ScreenKey get() = "SellerAccountScreen"

    @Composable
    override fun Content() = NotBuiltYet(tr("Seller account"))
}
