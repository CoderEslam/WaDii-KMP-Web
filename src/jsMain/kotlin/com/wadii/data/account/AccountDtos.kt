package com.wadii.data.account

import com.wadii.core.session.SessionUser
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** API_V1 §1. `Me` is [SessionUser] itself: it is exactly what the session persists. */

@Serializable
data class RegisterBody(
    @SerialName("fullName") val fullName: String,
    @SerialName("email") val email: String,
    @SerialName("phone") val phone: String,
    @SerialName("password") val password: String
)

@Serializable
data class LoginBody(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String
)

@Serializable
data class AuthResponseDto(
    @SerialName("token") val token: String = "",
    @SerialName("expiresInSeconds") val expiresInSeconds: Long = 0,
    @SerialName("user") val user: SessionUser = SessionUser()
)

@Serializable
data class ProfilePatchBody(
    @SerialName("fullName") val fullName: String? = null,
    @SerialName("phone") val phone: String? = null
)

@Serializable
data class PasswordBody(
    @SerialName("currentPassword") val currentPassword: String,
    @SerialName("newPassword") val newPassword: String
)

@Serializable
data class PushTokenBody(@SerialName("token") val token: String)
