package com.wadii.features.admin

import com.wadii.core.session.Session
import com.wadii.data.admin.AdminRepositoryImpl
import com.wadii.domain.admin.AdminRepository
import com.wadii.domain.admin.AuditFilter
import com.wadii.domain.admin.LoadAdminDashboard
import com.wadii.features.admin.ads.AdminAdsViewModel
import com.wadii.features.admin.audit.AuditLogViewModel
import com.wadii.features.admin.catalog.AdminCatalogViewModel
import com.wadii.features.admin.dashboard.AdminDashboardViewModel
import com.wadii.features.admin.fraud.FraudFlagsViewModel
import com.wadii.features.admin.users.AdminUsersViewModel
import org.koin.dsl.module

/** Koin bindings of the admin feature (repositories, use cases, ViewModels). Registered in core/di/Modules.kt. */
val adminModule = module {
    single<AdminRepository> { AdminRepositoryImpl(get()) }
    factory { LoadAdminDashboard(get(), get()) }

    factory { AdminDashboardViewModel(get()) }
    factory { AdminUsersViewModel(get()) { Session.user?.id } }
    factory { (filter: AuditFilter) -> AuditLogViewModel(get(), filter) }
    factory { FraudFlagsViewModel(get()) }
    factory { AdminAdsViewModel(get()) }
    factory { AdminCatalogViewModel(get()) }
}
