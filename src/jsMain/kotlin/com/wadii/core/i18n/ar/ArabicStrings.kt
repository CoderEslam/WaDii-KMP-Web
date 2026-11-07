package com.wadii.core.i18n.ar

/**
 * Every Arabic translation, keyed by the exact English text passed to `tr(...)`. Each area keeps its own map
 * so translations live next to each other by feature; a key in several maps must translate the same.
 */
internal val arabicStrings: Map<String, String> by lazy {
    commonAr + shellAr + accountAr + marketplaceAr + ordersAr + moneyAr + providerAr + commsAr + adminAr
}
