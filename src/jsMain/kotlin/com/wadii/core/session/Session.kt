package com.wadii.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import kotlinx.browser.localStorage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Account type (API_REFERENCE §1.6). Unknown wire values become [UNKNOWN] so the app never crashes on a new role. */
enum class Role { USER, PROVIDER, ADMIN, UNKNOWN;
    companion object { fun of(wire: String?) = entries.firstOrNull { it.name == wire } ?: UNKNOWN }
}

/** Admin permissions (§1.6). SUPER_ADMIN implies the other three. */
enum class AdminRole { SUPER_ADMIN, SUPPORT_ADMIN, CONTENT_ADMIN, FINANCE_ADMIN;
    companion object { fun of(wire: String?) = entries.firstOrNull { it.name == wire } }
}

/** Account status (§22). */
enum class AccountStatus { ACTIVE, SUSPENDED, BANNED, UNKNOWN;
    companion object { fun of(wire: String?) = entries.firstOrNull { it.name == wire } ?: UNKNOWN }
}

/** `UserView` of the backend (§2): the signed-in account. Persisted so a reload keeps the session. */
@Serializable
data class SessionUser(
    @SerialName("id") val id: Long = 0,
    @SerialName("email") val email: String = "",
    @SerialName("firstName") val firstName: String = "",
    @SerialName("lastName") val lastName: String = "",
    @SerialName("phone") val phone: String? = null,
    @SerialName("image") val image: String? = null,
    @SerialName("backgroundImage") val backgroundImage: String? = null,
    @SerialName("cityId") val cityId: Long? = null,
    @SerialName("cityName") val cityName: String? = null,
    @SerialName("role") val role: String = "USER",
    @SerialName("userType") val userType: Int = 0,
    @SerialName("status") val status: String? = null,
    @SerialName("adminRoles") val adminRoles: List<String> = emptyList(),
    @SerialName("createdAt") val createdAt: String? = null
) {
    val fullName: String get() = "$firstName $lastName".trim()
    val initials: String get() = listOf(firstName, lastName).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
}

/**
 * The signed-in session: JWT, the account and (for providers) the provider profile id returned by login.
 * The JWT is the only identity the server trusts (§1.5); [user] and [providerId] are for display and routing only.
 */
object Session {
    private const val KEY = "wadii.session.v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class Stored(val token: String, val user: SessionUser, val providerId: Long? = null)

    var token by mutableStateOf<String?>(null)
        private set
    var user by mutableStateOf<SessionUser?>(null, neverEqualPolicy())
        private set
    var providerId by mutableStateOf<Long?>(null)
        private set

    /** Set when the server ended the session (401 / suspended), so the sign-in screen can explain why. */
    var endedReason by mutableStateOf<String?>(null)

    val isSignedIn: Boolean get() = token != null && user != null
    val role: Role get() = Role.of(user?.role)
    val adminRoles: Set<AdminRole> get() = user?.adminRoles.orEmpty().mapNotNull { AdminRole.of(it) }.toSet()

    init {
        try {
            localStorage.getItem(KEY)?.let { raw ->
                val s = json.decodeFromString<Stored>(raw)
                token = s.token; user = s.user; providerId = s.providerId
            }
        } catch (_: Throwable) {
            localStorage.removeItem(KEY)
        }
        // The pre-/api/v1 client stored these; they are not valid against the new backend.
        localStorage.removeItem("token")
        localStorage.removeItem("user")
    }

    fun start(token: String, user: SessionUser, providerId: Long?) {
        this.token = token
        this.user = user
        this.providerId = providerId
        endedReason = null
        persist()
    }

    /** Refresh the account after `/users/me` or a profile edit. */
    fun updateUser(user: SessionUser) {
        this.user = user
        persist()
    }

    fun updateProviderId(id: Long?) {
        providerId = id
        persist()
    }

    /** Local sign-out. Server-side revocation is `POST /auth/logout-all`. */
    fun end(reason: String? = null) {
        token = null
        user = null
        providerId = null
        endedReason = reason
        localStorage.removeItem(KEY)
    }

    private fun persist() {
        val t = token ?: return
        val u = user ?: return
        localStorage.setItem(KEY, json.encodeToString(Stored(t, u, providerId)))
    }
}
