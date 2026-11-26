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

/** Admin sub-roles (API_V1 §1 `Me.adminRoles`). SUPER_ADMIN may do everything. */
enum class AdminRole { SUPER_ADMIN, SUPPORT_ADMIN, FINANCE_ADMIN, CONTENT_ADMIN;
    companion object { fun of(wire: String?) = entries.firstOrNull { it.name == wire } }
}

/** `Me.capabilities.provider` (§1). Omitted when the user never started a provider application. */
@Serializable
data class ProviderCapability(
    @SerialName("providerId") val providerId: Long = 0,
    @SerialName("applicationStatus") val applicationStatus: String? = null,
    @SerialName("providerStatus") val providerStatus: String? = null,
    @SerialName("canOperate") val canOperate: Boolean = false
)

@Serializable
data class Capabilities(
    @SerialName("customer") val customer: Boolean = true,
    @SerialName("seller") val seller: Boolean = true,
    @SerialName("provider") val provider: ProviderCapability? = null
)

/** `Me` of API_V1 §1: the signed-in account. Persisted so a reload keeps the session. */
@Serializable
data class SessionUser(
    @SerialName("id") val id: Long = 0,
    @SerialName("fullName") val fullName: String = "",
    @SerialName("email") val email: String = "",
    @SerialName("phone") val phone: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("admin") val admin: Boolean = false,
    @SerialName("adminRoles") val adminRoles: List<String> = emptyList(),
    @SerialName("capabilities") val capabilities: Capabilities = Capabilities(),
    @SerialName("createdAt") val createdAt: String? = null
) {
    val initials: String
        get() = fullName.split(" ").filter { it.isNotBlank() }.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
    val canOperateAsProvider: Boolean get() = capabilities.provider?.canOperate == true
}

/**
 * The signed-in session: JWT + account. The JWT is the only identity the server trusts; [user] is for display and
 * routing. A 401 (or a suspended account) from any call ends it inside `ApiClient`.
 */
object Session {
    private const val KEY = "wadii.session.v2"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class Stored(val token: String, val user: SessionUser)

    var token by mutableStateOf<String?>(null)
        private set
    var user by mutableStateOf<SessionUser?>(null, neverEqualPolicy())
        private set

    /** Set when the server ended the session (401 / suspended), so the sign-in screen can explain why. */
    var endedReason by mutableStateOf<String?>(null)

    val isSignedIn: Boolean get() = token != null && user != null
    val adminRoles: Set<AdminRole> get() = user?.adminRoles.orEmpty().mapNotNull { AdminRole.of(it) }.toSet()
    val isAdmin: Boolean get() = user?.admin == true

    /** True when the admin holds any of [roles]; SUPER_ADMIN holds them all. */
    fun hasAdminRole(vararg roles: AdminRole): Boolean {
        val mine = adminRoles
        return isAdmin && (AdminRole.SUPER_ADMIN in mine || roles.any { it in mine })
    }

    init {
        runCatching {
            localStorage.getItem(KEY)?.let { raw ->
                val s = json.decodeFromString<Stored>(raw)
                token = s.token; user = s.user
            }
        }.onFailure {
            removeStoredSession()
        }
        // Earlier clients stored sessions for the removed API; they are not valid against this contract.
        runCatching {
            localStorage.removeItem("wadii.session.v1")
            localStorage.removeItem("token")
            localStorage.removeItem("user")
        }
    }

    fun start(token: String, user: SessionUser) {
        this.token = token
        this.user = user
        endedReason = null
        persist()
        AppModeState.reconcile(user)
    }

    /** Refresh the account after `GET /me` or a profile edit. */
    fun updateUser(user: SessionUser) {
        this.user = user
        persist()
        AppModeState.reconcile(user)
    }

    /** Local sign-out. Server-side revocation of every token is `POST /auth/logout-all`. */
    fun end(reason: String? = null) {
        token = null
        user = null
        endedReason = reason
        removeStoredSession()
    }

    private fun persist() {
        val t = token ?: return
        val u = user ?: return
        val stored = json.encodeToString(Stored(t, u))
        runCatching { localStorage.setItem(KEY, stored) }
    }

    private fun removeStoredSession() {
        runCatching { localStorage.removeItem(KEY) }
    }
}
