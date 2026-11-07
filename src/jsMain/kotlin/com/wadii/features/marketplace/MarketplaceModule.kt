package com.wadii.features.marketplace

import com.wadii.data.marketplace.MarketplaceRepositoryImpl
import com.wadii.domain.marketplace.MarketplaceRepository
import com.wadii.domain.marketplace.ToggleFollowUseCase
import com.wadii.domain.marketplace.ToggleSaveOfferUseCase
import com.wadii.features.marketplace.following.FollowingViewModel
import com.wadii.features.marketplace.home.HomeViewModel
import com.wadii.features.marketplace.offers.PromotionsViewModel
import com.wadii.features.marketplace.offers.SavedOffersViewModel
import com.wadii.features.marketplace.providers.ProviderPublicViewModel
import com.wadii.features.marketplace.providers.ProvidersArgs
import com.wadii.features.marketplace.providers.ProvidersViewModel
import org.koin.dsl.module

/** Koin bindings of the marketplace feature (repositories, use cases, ViewModels). Registered in core/di/Modules.kt. */
val marketplaceModule = module {
    single<MarketplaceRepository> { MarketplaceRepositoryImpl(get()) }
    factory { com.wadii.features.marketplace.policies.PlatformPoliciesViewModel(get()) }
    factory { ToggleSaveOfferUseCase(get()) }
    factory { ToggleFollowUseCase(get()) }

    factory { HomeViewModel(get(), get(), get(), get()) }
    factory { (args: ProvidersArgs) -> ProvidersViewModel(args, get(), get()) }
    factory { (providerId: Long) -> ProviderPublicViewModel(providerId, get(), get(), get(), get(), get()) }
    factory { PromotionsViewModel(get(), get(), get()) }
    factory { SavedOffersViewModel(get(), get()) }
    factory { FollowingViewModel(get(), get()) }
}
