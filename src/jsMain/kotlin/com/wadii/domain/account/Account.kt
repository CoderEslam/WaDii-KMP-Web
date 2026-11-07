package com.wadii.domain.account

import com.wadii.core.UploadFile
import com.wadii.core.session.SessionUser
import com.wadii.utils.RequestState

/** Result of sign-in / registration: the JWT, the account and, for providers, the provider profile id. */
data class AuthResult(val token: String, val user: SessionUser, val providerId: Long?)

/** Public registration (§2). Admins never register here (403 ADMIN_REGISTRATION_FORBIDDEN). */
data class Registration(
    val firstName: String,
    val lastName: String,
    val email: String,
    val password: String,
    val phone: String,
    val cityId: Long,
    /** userType 1: also creates a provider profile with verification PENDING. */
    val asProvider: Boolean,
    val providerName: String
)

/** Partial profile update; null fields stay unchanged. */
data class ProfileUpdate(
    val firstName: String? = null,
    val lastName: String? = null,
    val phone: String? = null,
    val cityId: Long? = null,
    val fcmToken: String? = null
)

data class ProviderApplication(val providerId: Long, val name: String, val verificationStatus: String?)

interface AccountRepository {
    suspend fun signIn(email: String, password: String, fcmToken: String?): RequestState<AuthResult>
    suspend fun register(r: Registration, fcmToken: String?): RequestState<AuthResult>
    suspend fun me(): RequestState<SessionUser>
    suspend fun updateProfile(u: ProfileUpdate): RequestState<SessionUser>
    suspend fun uploadImage(file: UploadFile): RequestState<SessionUser>
    suspend fun uploadBackground(file: UploadFile): RequestState<SessionUser>
    /** Revokes every token, this one included: the caller must sign in again. */
    suspend fun changePassword(current: String, new: String): RequestState<Unit>
    /** Revokes every token and clears the FCM token. */
    suspend fun logoutEverywhere(): RequestState<Unit>
    /** USER only. Switches the role to PROVIDER (verification PENDING) and revokes the current token. */
    suspend fun applyAsProvider(name: String, description: String?): RequestState<ProviderApplication>
}
