package com.wadii.core.session

/**
 * What the UI may offer. This is the one place that turns role + admin permissions into capabilities
 * (APP_GUIDE_BY_ROLE §3 table). It only decides what to show: the server re-checks everything and the UI must
 * still handle a 403. Never compare `role == "ADMIN"` in screens; ask [PermissionManager.can].
 */
enum class Permission {
    // customer side (USER and PROVIDER; admins cannot place orders)
    PLACE_ORDERS,
    APPLY_AS_PROVIDER,
    VIEW_RECEIVED_OFFERS,

    // provider workspace
    MANAGE_PROVIDER_PROFILE,
    RESPOND_TO_ORDERS,

    // admin
    MANAGE_ADMINS,
    MANAGE_USERS,
    MANAGE_PROVIDERS,
    VIEW_ALL_ORDERS,
    CANCEL_ANY_ORDER,
    HANDLE_SUPPORT_DISPUTES,
    HANDLE_FINANCE_DISPUTES,
    VIEW_PAYMENTS,
    MANAGE_REFUNDS,
    MANAGE_CATALOG,
    MANAGE_ADS,
    MODERATE_RATINGS,
    VIEW_AUDIT_LOGS,
    REVIEW_FRAUD_FLAGS,
    VIEW_ADMIN_DASHBOARD
}

object PermissionManager {

    private fun adminGrants(roles: Set<AdminRole>): Set<Permission> {
        val effective = if (AdminRole.SUPER_ADMIN in roles) AdminRole.entries.toSet() else roles
        val p = mutableSetOf(Permission.VIEW_ADMIN_DASHBOARD)
        if (AdminRole.SUPER_ADMIN in effective) p += Permission.MANAGE_ADMINS
        if (AdminRole.SUPPORT_ADMIN in effective) p += listOf(
            Permission.MANAGE_USERS, Permission.MANAGE_PROVIDERS, Permission.VIEW_ALL_ORDERS, Permission.CANCEL_ANY_ORDER,
            Permission.HANDLE_SUPPORT_DISPUTES, Permission.MODERATE_RATINGS, Permission.VIEW_AUDIT_LOGS,
            Permission.REVIEW_FRAUD_FLAGS
        )
        if (AdminRole.CONTENT_ADMIN in effective) p += listOf(Permission.MANAGE_CATALOG, Permission.MANAGE_ADS, Permission.MODERATE_RATINGS)
        if (AdminRole.FINANCE_ADMIN in effective) p += listOf(
            Permission.VIEW_PAYMENTS, Permission.MANAGE_REFUNDS, Permission.HANDLE_FINANCE_DISPUTES,
            Permission.VIEW_AUDIT_LOGS, Permission.REVIEW_FRAUD_FLAGS
        )
        return p
    }

    fun permissionsOf(role: Role, adminRoles: Set<AdminRole>): Set<Permission> = when (role) {
        Role.USER -> setOf(Permission.PLACE_ORDERS, Permission.APPLY_AS_PROVIDER, Permission.VIEW_RECEIVED_OFFERS)
        Role.PROVIDER -> setOf(Permission.PLACE_ORDERS, Permission.MANAGE_PROVIDER_PROFILE, Permission.RESPOND_TO_ORDERS)
        Role.ADMIN -> adminGrants(adminRoles)
        Role.UNKNOWN -> emptySet()
    }

    /** Capabilities of the current session. */
    val current: Set<Permission> get() = permissionsOf(Session.role, Session.adminRoles)

    fun can(permission: Permission): Boolean = permission in current

    /**
     * Finance-only admins read an order's money but get 403 on the order itself. Each 403 is audited and counts toward a
     * fraud flag, so callers ask this first rather than trying and failing.
     */
    fun canOpenOrders(): Boolean = !can(Permission.VIEW_PAYMENTS) || can(Permission.VIEW_ALL_ORDERS)
    fun canAny(vararg permissions: Permission): Boolean = permissions.any { it in current }
}
