package com.wadii.features.orders

import com.wadii.data.disputes.DisputesRepositoryImpl
import com.wadii.data.orders.OrdersRepositoryImpl
import com.wadii.data.warranty.WarrantyRepositoryImpl
import com.wadii.domain.disputes.DisputesRepository
import com.wadii.domain.orders.OrdersRepository
import com.wadii.domain.warranty.WarrantyRepository
import com.wadii.features.disputes.DisputeDetailViewModel
import com.wadii.features.disputes.DisputesViewModel
import com.wadii.features.warranty.WarrantiesViewModel
import org.koin.dsl.module

/** Koin bindings of orders, warranty and disputes: repositories (single) and ViewModels (factory). */
val ordersModule = module {
    single<OrdersRepository> { OrdersRepositoryImpl(get()) }
    single<WarrantyRepository> { WarrantyRepositoryImpl(get()) }
    single<DisputesRepository> { DisputesRepositoryImpl(get()) }

    factory { (asProvider: Boolean) -> OrdersViewModel(asProvider, get()) }
    factory { (orderId: Long) -> OrderDetailViewModel(orderId, get()) }
    factory { (asProvider: Boolean) -> WarrantiesViewModel(asProvider, get()) }
    factory { DisputesViewModel(get()) }
    factory { (disputeId: Long) -> DisputeDetailViewModel(disputeId, get()) }
}
