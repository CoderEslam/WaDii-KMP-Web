package com.wadii.data.account

import com.wadii.core.UploadFile
import com.wadii.core.network.ApiClient
import com.wadii.core.session.SessionUser
import com.wadii.domain.account.AccountRepository
import com.wadii.domain.account.AuthResult
import com.wadii.domain.account.ProfileUpdate
import com.wadii.domain.account.ProviderApplication
import com.wadii.domain.account.Registration
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── DTOs (backend identity/dto, provider/dto ApplyRequest) ─────────────────────────────────────────
@Serializable
data class RegisterRequestDto(
    @SerialName("firstName") val firstName: String,
    @SerialName("lastName") val lastName: String? = null,
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
    @SerialName("phone") val phone: String? = null,
    @SerialName("cityId") val cityId: Long,
    @SerialName("userType") val userType: Int,
    @SerialName("providerName") val providerName: String? = null,
    @SerialName("fcmToken") val fcmToken: String? = null
)

@Serializable
data class LoginRequestDto(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
    @SerialName("fcmToken") val fcmToken: String? = null
)

/** `AuthResponse`: the user object is the same `UserView` the session stores. */
@Serializable
data class AuthResponseDto(
    @SerialName("token") val token: String,
    @SerialName("tokenType") val tokenType: String? = null,
    @SerialName("expiresIn") val expiresIn: Long? = null,
    @SerialName("user") val user: SessionUser,
    @SerialName("providerId") val providerId: Long? = null
)

@Serializable
data class UpdateProfileRequestDto(
    @SerialName("firstName") val firstName: String? = null,
    @SerialName("lastName") val lastName: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("cityId") val cityId: Long? = null,
    @SerialName("fcmToken") val fcmToken: String? = null
)

@Serializable
data class ChangePasswordRequestDto(@SerialName("currentPassword") val currentPassword: String, @SerialName("newPassword") val newPassword: String)

@Serializable
data class ApplyRequestDto(@SerialName("name") val name: String, @SerialName("description") val description: String? = null)

/** Only what the account screen shows from `ProviderOwnView`; the provider feature owns the full view. */
@Serializable
data class AppliedProviderDto(
    @SerialName("id") val id: Long,
    @SerialName("name") val name: String = "",
    @SerialName("verificationStatus") val verificationStatus: String? = null
)

private fun AuthResponseDto.toDomain() = AuthResult(token, user, providerId)

/** `/api/v1/auth` (§2), `/api/v1/users/me` (§3), `POST /api/v1/providers/apply` (§5.2). */
class AccountRepositoryImpl(private val api: ApiClient) : AccountRepository {

    override suspend fun signIn(email: String, password: String, fcmToken: String?): RequestState<AuthResult> =
        api.post<LoginRequestDto, AuthResponseDto>("/auth/login", LoginRequestDto(email.trim(), password, fcmToken)).map { it.toDomain() }

    override suspend fun register(r: Registration, fcmToken: String?): RequestState<AuthResult> =
        api.post<RegisterRequestDto, AuthResponseDto>(
            "/auth/register",
            RegisterRequestDto(
                firstName = r.firstName.trim(),
                lastName = r.lastName.trim().ifBlank { null },
                email = r.email.trim(),
                password = r.password,
                phone = r.phone.trim().ifBlank { null },
                cityId = r.cityId,
                userType = if (r.asProvider) 1 else 0,
                providerName = if (r.asProvider) r.providerName.trim() else null,
                fcmToken = fcmToken
            )
        ).map { it.toDomain() }

    override suspend fun me(): RequestState<SessionUser> = api.get("/users/me")

    override suspend fun updateProfile(u: ProfileUpdate): RequestState<SessionUser> =
        api.patch<UpdateProfileRequestDto, SessionUser>("/users/me", UpdateProfileRequestDto(u.firstName, u.lastName, u.phone, u.cityId, u.fcmToken))

    override suspend fun uploadImage(file: UploadFile): RequestState<SessionUser> = api.upload("/users/me/image", file)

    override suspend fun uploadBackground(file: UploadFile): RequestState<SessionUser> = api.upload("/users/me/background-image", file)

    override suspend fun changePassword(current: String, new: String): RequestState<Unit> =
        api.post<ChangePasswordRequestDto, Unit>("/auth/change-password", ChangePasswordRequestDto(current, new))

    override suspend fun logoutEverywhere(): RequestState<Unit> = api.post("/auth/logout-all")

    override suspend fun applyAsProvider(name: String, description: String?): RequestState<ProviderApplication> =
        api.post<ApplyRequestDto, AppliedProviderDto>("/providers/apply", ApplyRequestDto(name.trim(), description?.trim()?.ifBlank { null }))
            .map { ProviderApplication(it.id, it.name, it.verificationStatus) }
}
