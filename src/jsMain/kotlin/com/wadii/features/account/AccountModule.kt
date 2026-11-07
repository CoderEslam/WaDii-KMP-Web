package com.wadii.features.account

import com.wadii.data.account.AccountRepositoryImpl
import com.wadii.domain.account.AccountRepository
import com.wadii.features.account.auth.RegisterViewModel
import com.wadii.features.account.auth.SignInViewModel
import com.wadii.features.account.profile.ProfileViewModel
import org.koin.dsl.module

/** Koin bindings of the account feature (sign-in, registration, own profile). */
val accountModule = module {
    single<AccountRepository> { AccountRepositoryImpl(get()) }
    factory { SignInViewModel(get()) }
    factory { RegisterViewModel(get()) }
    factory { ProfileViewModel(get()) }
}
