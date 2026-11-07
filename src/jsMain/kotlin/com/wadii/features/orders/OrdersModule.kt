package com.wadii.features.orders

import com.wadii.data.orders.OrdersRepositoryImpl
import com.wadii.domain.orders.OrdersRepository
import com.wadii.features.orders.create.CreateOrderViewModel
import com.wadii.features.orders.detail.OrderDetailViewModel
import com.wadii.features.orders.list.OrdersListViewModel
import org.koin.dsl.module

/** Koin bindings of the orders feature (repositories, use cases, ViewModels). Registered in core/di/Modules.kt. */
val ordersModule = module {
    single<OrdersRepository> { OrdersRepositoryImpl(get()) }
    factory { (admin: Boolean) -> OrdersListViewModel(admin, get()) }
    factory { com.wadii.features.orders.list.ReceivedOffersViewModel(get()) }
    factory { (providerId: Long?, serviceIds: List<Long>) -> CreateOrderViewModel(providerId, serviceIds, get(), get()) }
    factory { (orderId: Long) -> OrderDetailViewModel(orderId, get(), get(), get(), get(), get(), get()) }
}
