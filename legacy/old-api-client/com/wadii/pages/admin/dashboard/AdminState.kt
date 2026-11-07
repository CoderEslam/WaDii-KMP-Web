package com.wadii.pages.admin.dashboard

import com.wadii.domain.model.admin.AdminNotification
import com.wadii.domain.model.admin.AdminRate
import com.wadii.domain.model.admin.AdminResponse
import com.wadii.domain.model.ads.Ads
import com.wadii.domain.model.auth.login.User
import com.wadii.domain.model.order.OrderModel
import com.wadii.domain.model.provider.ProviderModel
import com.wadii.domain.model.providerRequests.ProviderRequestModel
import com.wadii.domain.model.service.Service

data class AdminState(
    val isLoading: Boolean = false,
    val requests: List<ProviderRequestModel> = emptyList(),
    val services: List<Service> = emptyList(),
    /** Every ad in every status (ACTIVE, INACTIVE, EXPIRED), so performance covers past campaigns too. */
    val ads: List<Ads> = emptyList(),
    val orders: List<OrderModel> = emptyList(),
    val users: List<User> = emptyList(),
    val providers: List<ProviderModel> = emptyList(),
    /** GET /responses/show-all: every proposal with its state, total and createdAt. */
    val responses: List<AdminResponse> = emptyList(),
    /** GET /rate/show-all. */
    val rates: List<AdminRate> = emptyList(),
    /** GET /notifications/show-all: the event log of the order and approval flows. */
    val notifications: List<AdminNotification> = emptyList(),
    /** How many of the oversight lists are still loading. */
    val pending: Int = 0,
    /** Which lists failed, by name, so the warning says what is missing. */
    val failed: Set<String> = emptySet(),
    /** Bumped on every refresh so charts re-run their entrance. */
    val generation: Int = 0
)
