package com.wadii.features.provider

import com.wadii.data.provider.ProviderBusinessRepositoryImpl
import com.wadii.data.provider.ProviderFinanceRepositoryImpl
import com.wadii.data.provider.ProviderWorkRepositoryImpl
import com.wadii.domain.provider.ProviderBusinessRepository
import com.wadii.domain.provider.ProviderFinanceRepository
import com.wadii.domain.provider.ProviderWorkRepository
import com.wadii.features.provider.application.ProviderApplicationViewModel
import com.wadii.features.provider.branches.ProviderBranchesViewModel
import com.wadii.features.provider.business.ProviderBusinessViewModel
import com.wadii.features.provider.finance.ProviderFinanceViewModel
import com.wadii.features.provider.dashboard.ProviderDashboardViewModel
import com.wadii.features.provider.inbox.ProviderInboxViewModel
import com.wadii.features.provider.inbox.ProviderRequestViewModel
import com.wadii.features.provider.offers.ProviderOffersViewModel
import org.koin.dsl.module

/** Koin bindings of provider mode: repositories (single) and ViewModels (factory). */
val providerModule = module {
    single<ProviderBusinessRepository> { ProviderBusinessRepositoryImpl(get()) }
    single<ProviderWorkRepository> { ProviderWorkRepositoryImpl(get()) }
    single<ProviderFinanceRepository> { ProviderFinanceRepositoryImpl(get()) }

    factory { ProviderApplicationViewModel(get(), get()) }
    factory { ProviderDashboardViewModel(get()) }
    factory { ProviderInboxViewModel(get()) }
    factory { (requestId: Long) -> ProviderRequestViewModel(requestId, get(), get()) }
    factory { ProviderOffersViewModel(get()) }
    factory { ProviderBusinessViewModel(get()) }
    factory { ProviderBranchesViewModel(get()) }
    factory { ProviderFinanceViewModel(get()) }
}
