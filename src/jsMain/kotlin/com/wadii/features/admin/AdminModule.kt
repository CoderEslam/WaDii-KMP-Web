package com.wadii.features.admin

import com.wadii.data.admin.AdminRepositoryImpl
import com.wadii.domain.admin.AdminRepository
import com.wadii.features.admin.audit.AdminAuditViewModel
import com.wadii.features.admin.catalog.AdminCategoriesViewModel
import com.wadii.features.admin.config.AdminConfigViewModel
import com.wadii.features.admin.content.AdminListingsViewModel
import com.wadii.features.admin.content.AdminRatingsViewModel
import com.wadii.features.admin.finance.AdminLedgerViewModel
import com.wadii.features.admin.finance.AdminSubscriptionsViewModel
import com.wadii.features.admin.operations.AdminOrdersViewModel
import com.wadii.features.admin.operations.AdminRequestsViewModel
import com.wadii.features.admin.overview.AdminOverviewViewModel
import com.wadii.features.admin.providers.AdminApplicationViewModel
import com.wadii.features.admin.providers.AdminApplicationsViewModel
import com.wadii.features.admin.providers.AdminProvidersViewModel
import com.wadii.features.admin.trust.AdminDisputesViewModel
import com.wadii.features.admin.trust.AdminFraudViewModel
import com.wadii.features.admin.trust.AdminWarrantyClaimsViewModel
import com.wadii.features.admin.users.AdminAccountsViewModel
import com.wadii.features.admin.users.AdminUsersViewModel
import org.koin.dsl.module

/** Koin bindings of the admin console: repositories (single) and ViewModels (factory). */
val adminModule = module {
    single<AdminRepository> { AdminRepositoryImpl(get()) }

    factory { AdminOverviewViewModel(get()) }
    factory { AdminUsersViewModel(get()) }
    factory { AdminAccountsViewModel(get()) }
    factory { AdminApplicationsViewModel(get()) }
    factory { (providerId: Long) -> AdminApplicationViewModel(providerId, get()) }
    factory { AdminProvidersViewModel(get()) }
    factory { AdminCategoriesViewModel(get(), get()) }
    factory { AdminConfigViewModel(get()) }
    factory { AdminRequestsViewModel(get()) }
    factory { AdminOrdersViewModel(get()) }
    factory { AdminDisputesViewModel(get()) }
    factory { AdminWarrantyClaimsViewModel(get()) }
    factory { AdminFraudViewModel(get()) }
    factory { AdminSubscriptionsViewModel(get()) }
    factory { AdminLedgerViewModel(get()) }
    factory { AdminListingsViewModel(get()) }
    factory { AdminRatingsViewModel(get()) }
    factory { AdminAuditViewModel(get()) }
}
