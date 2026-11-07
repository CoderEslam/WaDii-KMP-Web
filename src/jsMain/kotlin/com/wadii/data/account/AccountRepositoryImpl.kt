package com.wadii.data.account

import com.wadii.core.network.ApiClient
import com.wadii.core.session.SessionUser
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.account.AuthResult
import com.wadii.utils.RequestState

class AccountRepositoryImpl(private val api: ApiClient) : AccountRepository {

    override suspend fun register(fullName: String, email: String, phone: String, password: String): RequestState<AuthResult> =
        api.post<RegisterBody, AuthResponseDto>("/auth/register", RegisterBody(fullName, email, phone, password)).map { it.toDomain() }

    override suspend fun login(email: String, password: String): RequestState<AuthResult> =
        api.post<LoginBody, AuthResponseDto>("/auth/login", LoginBody(email, password)).map { it.toDomain() }

    override suspend fun me(): RequestState<SessionUser> = api.get("/me")

    override suspend fun updateProfile(fullName: String?, phone: String?): RequestState<SessionUser> =
        api.patch<ProfilePatchBody, SessionUser>("/me", ProfilePatchBody(fullName, phone))

    override suspend fun changePassword(current: String, new: String): RequestState<AuthResult> =
        api.post<PasswordBody, AuthResponseDto>("/me/password", PasswordBody(current, new)).map { it.toDomain() }

    override suspend fun logoutAll(): RequestState<Unit> = api.post("/auth/logout-all")

    override suspend fun registerPushToken(token: String): RequestState<Unit> =
        api.put<PushTokenBody, Unit>("/me/push-token", PushTokenBody(token))

    private fun AuthResponseDto.toDomain() = AuthResult(token, expiresInSeconds, user)
}
