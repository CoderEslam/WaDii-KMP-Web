package com.wadii.pages.admin.dashboard

sealed class AdminDashboardEvent {
    /** Reload every oversight list. */
    data object Refresh : AdminDashboardEvent()
}
