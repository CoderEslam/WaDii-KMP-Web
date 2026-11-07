package com.wadii.pages.provider.dashboard

import com.wadii.domain.model.order.OrderModel
import com.wadii.domain.model.provider.ProviderModel


data class ProviderDashboardState(
    val provider: ProviderModel? = null,
    val orders: List<OrderModel> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    /** True while the availability switch is being saved. */
    val savingAvailability: Boolean = false,
    /** GET /providers/{id}/followers: only the owner (or an admin) may read this. */
    val followers: List<com.wadii.domain.model.follow.Followers> = emptyList()
)
