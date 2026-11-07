package com.wadii.domain.account

import com.wadii.core.session.SessionUser
import com.wadii.utils.RequestState

/** A signed-in result: the JWT and the account (`AuthResponse`, API_V1 §1). */
data class AuthResult(val token: String, val expiresInSeconds: Long, val user: SessionUser)

interface AccountRepository {
    suspend fun register(fullName: String, email: String, phone: String, password: String): RequestState<AuthResult>
    suspend fun login(email: String, password: String): RequestState<AuthResult>
    suspend fun me(): RequestState<SessionUser>
    suspend fun updateProfile(fullName: String?, phone: String?): RequestState<SessionUser>
    /** Revokes every old token and returns a fresh session. */
    suspend fun changePassword(current: String, new: String): RequestState<AuthResult>
    suspend fun logoutAll(): RequestState<Unit>
    suspend fun registerPushToken(token: String): RequestState<Unit>
}
