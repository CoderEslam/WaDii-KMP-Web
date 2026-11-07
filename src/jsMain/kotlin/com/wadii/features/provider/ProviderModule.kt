package com.wadii.features.provider

import com.wadii.data.provider.AdminProvidersRepositoryImpl
import com.wadii.data.provider.ProviderOffersRepositoryImpl
import com.wadii.data.provider.ProviderWorkspaceRepositoryImpl
import com.wadii.domain.provider.AdminProvidersRepository
import com.wadii.domain.provider.ProviderOffersRepository
import com.wadii.domain.provider.ProviderWorkspaceRepository
import com.wadii.features.provider.admin.AdminProviderDetailViewModel
import com.wadii.features.provider.admin.AdminProvidersViewModel
import com.wadii.features.provider.orders.ProviderOrdersViewModel
import com.wadii.features.provider.policies.ProviderPoliciesViewModel
import com.wadii.features.provider.profile.ProviderBusinessViewModel
import com.wadii.features.provider.promotions.ProviderPromotionsViewModel
import com.wadii.features.provider.workspace.ProviderHomeViewModel
import org.koin.dsl.module

/** Koin bindings of the provider feature (repositories, use cases, ViewModels). Registered in core/di/Modules.kt. */
val providerModule = module {
    single<ProviderWorkspaceRepository> { ProviderWorkspaceRepositoryImpl(get()) }
    single<ProviderOffersRepository> { ProviderOffersRepositoryImpl(get()) }
    single<AdminProvidersRepository> { AdminProvidersRepositoryImpl(get()) }

    factory { ProviderHomeViewModel(get()) }
    factory { ProviderOrdersViewModel(get()) }
    factory { com.wadii.features.provider.orders.SentOffersViewModel(get()) }
    factory { ProviderBusinessViewModel(get(), get()) }
    factory { ProviderPoliciesViewModel(get()) }
    factory { ProviderPromotionsViewModel(get(), get()) }
    factory { AdminProvidersViewModel(get()) }
    factory { (id: Long) -> AdminProviderDetailViewModel(id, get()) }
}
