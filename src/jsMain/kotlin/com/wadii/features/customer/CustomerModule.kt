package com.wadii.features.customer

import com.wadii.data.vehicles.VehiclesRepositoryImpl
import com.wadii.domain.vehicles.VehiclesRepository
import com.wadii.features.customer.vehicles.VehiclesViewModel
import org.koin.dsl.module

/** Koin bindings of customer mode (vehicles, requests, public provider card). */
val customerModule = module {
    single<VehiclesRepository> { VehiclesRepositoryImpl(get()) }
    factory { VehiclesViewModel(get()) }
}
