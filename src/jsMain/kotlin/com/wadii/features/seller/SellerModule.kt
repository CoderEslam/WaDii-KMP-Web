package com.wadii.features.seller

import com.wadii.data.seller.SellerRepositoryImpl
import com.wadii.domain.seller.SellerRepository
import org.koin.dsl.module

/** Koin bindings of the used-item marketplace: repositories (single) and ViewModels (factory). */
val sellerModule = module {
    single<SellerRepository> { SellerRepositoryImpl(get()) }
    factory { MarketViewModel(get()) }
    factory { (listingId: Long) -> ListingDetailViewModel(listingId, get()) }
    factory { MyListingsViewModel(get()) }
    factory { (listingId: Long?) -> ListingEditorViewModel(listingId, get()) }
    factory { SellerAccountViewModel(get()) }
}
