package com.wadii.core.i18n.ar

/**
 * Every Arabic translation, keyed by the exact English text passed to `tr(...)`. Each area keeps its own map
 * (one file per feature owner); a key present in several maps must translate the same.
 */
internal val arabicStrings: Map<String, String> by lazy {
    commonAr + shellAr + accountAr + customerAr + ordersAr + providerAr + sellerAr + commsAr + adminAr
}
