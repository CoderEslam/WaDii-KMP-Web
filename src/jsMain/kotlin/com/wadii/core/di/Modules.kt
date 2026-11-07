package com.wadii.core.di

import com.wadii.core.network.ApiClient
import com.wadii.core.network.createApiHttpClient
import com.wadii.data.catalog.CatalogRepositoryImpl
import com.wadii.data.catalog.FilesRepositoryImpl
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.FilesRepository
import com.wadii.features.account.accountModule
import com.wadii.features.admin.adminModule
import com.wadii.features.comms.commsModule
import com.wadii.features.customer.customerModule
import com.wadii.features.orders.ordersModule
import com.wadii.features.provider.providerModule
import com.wadii.features.seller.sellerModule
import org.koin.core.context.startKoin
import org.koin.core.error.KoinApplicationAlreadyStartedException
import org.koin.dsl.module

/** Shared infrastructure: the `/api/v1` client, reference data and file uploads. */
val coreModule = module {
    single { ApiClient(createApiHttpClient()) }
    single<CatalogRepository> { CatalogRepositoryImpl(get()) }
    single<FilesRepository> { FilesRepositoryImpl(get()) }
}

fun initializeKoin() {
    try {
        startKoin { modules(appModules) }
    } catch (e: KoinApplicationAlreadyStartedException) {
        println(e.message)
    }
}

/** Every module of the app. Each feature area owns one module file. */
val appModules = listOf(
    coreModule,
    accountModule,
    customerModule,
    ordersModule,
    providerModule,
    sellerModule,
    commsModule,
    adminModule
)
