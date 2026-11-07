package com.wadii.features.money

import com.wadii.data.money.AftercareRepositoryImpl
import com.wadii.data.money.DisputesRepositoryImpl
import com.wadii.data.money.PaymentsRepositoryImpl
import com.wadii.domain.money.AftercareRepository
import com.wadii.domain.money.DisputesRepository
import com.wadii.domain.money.PaymentsRepository
import com.wadii.features.money.admin.AdminDisputesViewModel
import com.wadii.features.money.admin.AdminPaymentsViewModel
import com.wadii.features.money.admin.AdminRefundsViewModel
import com.wadii.features.money.disputes.DisputeDetailViewModel
import com.wadii.features.money.disputes.MyDisputesViewModel
import com.wadii.features.money.order.FinanceOrderViewModel
import com.wadii.features.money.payments.MyPaymentsViewModel
import com.wadii.features.money.payments.PaymentDetailViewModel
import com.wadii.features.money.refunds.RefundDetailViewModel
import org.koin.dsl.module

/** Koin bindings of the money feature (repositories, ViewModels). Registered in core/di/Modules.kt. */
val moneyModule = module {
    single<PaymentsRepository> { PaymentsRepositoryImpl(get()) }
    single<DisputesRepository> { DisputesRepositoryImpl(get()) }
    single<AftercareRepository> { AftercareRepositoryImpl(get()) }

    factory { MyPaymentsViewModel(get()) }
    factory { (id: Long) -> FinanceOrderViewModel(id, get(), get()) }
    factory { (id: Long) -> PaymentDetailViewModel(id, get(), get()) }
    factory { (id: Long) -> RefundDetailViewModel(id, get()) }
    factory { MyDisputesViewModel(get()) }
    factory { (id: Long) -> DisputeDetailViewModel(id, get(), get(), get()) }
    factory { AdminPaymentsViewModel(get()) }
    factory { AdminRefundsViewModel(get()) }
    factory { AdminDisputesViewModel(get()) }
}
