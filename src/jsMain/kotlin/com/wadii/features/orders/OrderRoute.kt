package com.wadii.features.orders

import cafe.adriel.voyager.core.screen.Screen
import com.wadii.core.session.PermissionManager
import com.wadii.features.money.order.FinanceOrderScreen
import com.wadii.features.orders.detail.OrderDetailScreen

/**
 * The screen for an order link that an admin can follow. Finance admins may read an order's money but not the order
 * itself (the backend answers `GET /orders/{id}` with 403), so they get the finance view instead of a dead end.
 */
fun orderScreen(orderId: Long): Screen =
    if (PermissionManager.canOpenOrders()) OrderDetailScreen(orderId) else FinanceOrderScreen(orderId)
