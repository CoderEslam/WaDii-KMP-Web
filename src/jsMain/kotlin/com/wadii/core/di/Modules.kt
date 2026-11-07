package com.wadii.core.di

import com.wadii.core.network.ApiClient
import com.wadii.core.network.createApiHttpClient
import com.wadii.data.catalog.CatalogRepositoryImpl
import com.wadii.data.shared.AdsRepositoryImpl
import com.wadii.data.shared.PoliciesRepositoryImpl
import com.wadii.data.shared.RatingsRepositoryImpl
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.shared.AdsRepository
import com.wadii.domain.shared.PoliciesRepository
import com.wadii.domain.shared.RatingsRepository
import com.wadii.features.account.accountModule
import com.wadii.features.admin.adminModule
import com.wadii.features.comms.commsModule
import com.wadii.features.marketplace.marketplaceModule
import com.wadii.features.money.moneyModule
import com.wadii.features.orders.ordersModule
import com.wadii.features.provider.providerModule
import org.koin.core.context.startKoin
import org.koin.core.error.KoinApplicationAlreadyStartedException
import org.koin.dsl.module

/** Shared infrastructure: the `/api/v1` client and the repositories several features read. */
val coreModule = module {
    single { ApiClient(createApiHttpClient()) }
    single<CatalogRepository> { CatalogRepositoryImpl(get()) }
    single<AdsRepository> { AdsRepositoryImpl(get()) }
    single<RatingsRepository> { RatingsRepositoryImpl(get()) }
    single<PoliciesRepository> { PoliciesRepositoryImpl(get()) }
}

fun initializeKoin() {
    try {
        startKoin { modules(apiV1Modules) }
    } catch (e: KoinApplicationAlreadyStartedException) {
        println(e.message)
    }
}

/** Every module of the `/api/v1` client. Each feature owns its own module file. */
val apiV1Modules = listOf(
    coreModule,
    accountModule,
    marketplaceModule,
    ordersModule,
    moneyModule,
    providerModule,
    commsModule,
    adminModule
)
