package com.wadii.data.admin

import com.wadii.core.session.AccountStatus
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Role
import com.wadii.domain.admin.ActorRole
import com.wadii.domain.admin.AdminUser
import com.wadii.domain.admin.AuditAction
import com.wadii.domain.admin.AuditEntry
import com.wadii.domain.admin.FraudFlag
import com.wadii.domain.admin.FraudFlagStatus
import com.wadii.domain.admin.FraudFlagType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Backend `identity/dto/UserView`. */
@Serializable
data class AdminUserViewDto(
    @SerialName("id") val id: Long,
    @SerialName("email") val email: String = "",
    @SerialName("firstName") val firstName: String? = null,
    @SerialName("lastName") val lastName: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("image") val image: String? = null,
    @SerialName("backgroundImage") val backgroundImage: String? = null,
    @SerialName("cityId") val cityId: Long? = null,
    @SerialName("cityName") val cityName: String? = null,
    @SerialName("role") val role: String? = null,
    @SerialName("userType") val userType: Int = 0,
    @SerialName("status") val status: String? = null,
    @SerialName("adminRoles") val adminRoles: List<String> = emptyList(),
    @SerialName("createdAt") val createdAt: String? = null
)

/** Backend `identity/dto/CreateAdminRequest`. */
@Serializable
data class CreateAdminRequestDto(
    @SerialName("firstName") val firstName: String,
    @SerialName("lastName") val lastName: String? = null,
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
    @SerialName("adminRoles") val adminRoles: List<String>
)

/** Backend `AdminUserController.AdminRolesRequest`. */
@Serializable
data class AdminRolesRequestDto(@SerialName("adminRoles") val adminRoles: List<String>)

/** Backend `AdminUserController.StatusRequest`. */
@Serializable
data class AccountStatusRequestDto(@SerialName("status") val status: String, @SerialName("reason") val reason: String? = null)

/** Backend `AdminAuditController.AuditLogView`. */
@Serializable
data class AuditLogViewDto(
    @SerialName("id") val id: Long,
    @SerialName("actorUserId") val actorUserId: Long? = null,
    @SerialName("actorRole") val actorRole: String? = null,
    @SerialName("action") val action: String? = null,
    @SerialName("entityType") val entityType: String? = null,
    @SerialName("entityId") val entityId: Long? = null,
    @SerialName("details") val details: String? = null,
    @SerialName("ipAddress") val ipAddress: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

/** Backend `AdminAuditController.FraudFlagView`. */
@Serializable
data class FraudFlagViewDto(
    @SerialName("id") val id: Long,
    @SerialName("subjectUserId") val subjectUserId: Long? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("entityType") val entityType: String? = null,
    @SerialName("entityId") val entityId: Long? = null,
    @SerialName("details") val details: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("reviewedBy") val reviewedBy: Long? = null,
    @SerialName("reviewedAt") val reviewedAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

fun AdminUserViewDto.toDomain() = AdminUser(
    id = id,
    email = email,
    firstName = firstName.orEmpty(),
    lastName = lastName.orEmpty(),
    phone = phone,
    image = image,
    cityName = cityName,
    role = Role.of(role),
    status = AccountStatus.of(status),
    adminRoles = adminRoles.mapNotNull { AdminRole.of(it) }.toSet(),
    createdAt = createdAt
)

fun AuditLogViewDto.toDomain() = AuditEntry(
    id = id,
    actorUserId = actorUserId,
    actorRole = ActorRole.of(actorRole),
    action = AuditAction.of(action),
    actionWire = action.orEmpty(),
    entityType = entityType,
    entityId = entityId,
    details = details?.takeIf { it.isNotBlank() },
    ipAddress = ipAddress?.takeIf { it.isNotBlank() },
    createdAt = createdAt
)

fun FraudFlagViewDto.toDomain() = FraudFlag(
    id = id,
    subjectUserId = subjectUserId,
    type = FraudFlagType.of(type),
    entityType = entityType,
    entityId = entityId,
    details = details?.takeIf { it.isNotBlank() },
    status = FraudFlagStatus.of(status),
    reviewedBy = reviewedBy,
    reviewedAt = reviewedAt,
    createdAt = createdAt
)
