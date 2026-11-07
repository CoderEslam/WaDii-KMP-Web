package com.wadii.features.customer

import com.wadii.data.providers.ProvidersRepositoryImpl
import com.wadii.data.requests.RequestsRepositoryImpl
import com.wadii.data.vehicles.VehiclesRepositoryImpl
import com.wadii.domain.providers.ProvidersRepository
import com.wadii.domain.requests.RequestsRepository
import com.wadii.domain.vehicles.VehiclesRepository
import com.wadii.features.customer.providers.PublicProviderViewModel
import com.wadii.features.customer.requests.CreateRequestArgs
import com.wadii.features.customer.requests.CreateRequestViewModel
import com.wadii.features.customer.requests.RequestDetailViewModel
import com.wadii.features.customer.requests.RequestsViewModel
import com.wadii.features.customer.vehicles.VehiclesViewModel
import org.koin.dsl.module

/** Koin bindings of customer mode (vehicles, requests, public provider card). */
val customerModule = module {
    single<VehiclesRepository> { VehiclesRepositoryImpl(get()) }
    single<RequestsRepository> { RequestsRepositoryImpl(get()) }
    single<ProvidersRepository> { ProvidersRepositoryImpl(get()) }

    factory { VehiclesViewModel(get()) }
    factory { RequestsViewModel(get()) }
    factory { (args: CreateRequestArgs) -> CreateRequestViewModel(args, get(), get(), get()) }
    factory { (requestId: Long) -> RequestDetailViewModel(requestId, get()) }
    factory { (providerId: Long) -> PublicProviderViewModel(providerId, get()) }
}
