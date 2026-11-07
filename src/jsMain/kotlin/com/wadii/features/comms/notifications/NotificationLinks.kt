package com.wadii.features.comms.notifications

import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import com.wadii.domain.comms.AppNotification
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.NotificationTarget
import com.wadii.features.comms.Comms
import com.wadii.features.comms.chat.ConversationScreen
import com.wadii.features.money.disputes.DisputeDetailScreen
import com.wadii.features.money.payments.PaymentDetailScreen
import com.wadii.features.money.refunds.RefundDetailScreen
import com.wadii.features.orders.orderScreen
import com.wadii.features.provider.workspace.ProviderHomeScreen
import com.wadii.utils.RequestState

/**
 * Where a notification leads (deep link). The backend fills `orderId` for order-related types. It sends no `data`
 * today, so payment, refund and dispute notifications land on the order; the `paymentId` / `refundId` / `disputeId`
 * links start working if it ever does. A target that no longer exists shows its own error screen.
 */
fun notificationDestination(n: AppNotification): Screen? {
    val order: Screen? = n.orderId?.let { orderScreen(it) }
    return when (n.type.target) {
        NotificationTarget.ORDER, NotificationTarget.CHAT, NotificationTarget.NONE -> order
        NotificationTarget.PAYMENT -> n.extraId("paymentId")?.let { PaymentDetailScreen(it) } ?: order
        NotificationTarget.REFUND -> n.extraId("refundId")?.let { RefundDetailScreen(it) } ?: order
        NotificationTarget.DISPUTE -> n.extraId("disputeId")?.let { DisputeDetailScreen(it) } ?: order
        NotificationTarget.PROVIDER -> ProviderHomeScreen()
    }
}

/** True when tapping the notification goes somewhere. */
fun hasDestination(n: AppNotification): Boolean = n.type.target == NotificationTarget.PROVIDER || n.orderId != null ||
    listOf("paymentId", "refundId", "disputeId").any { n.extraId(it) != null }

/** Navigates to the notification's target. A chat notification opens the order's conversation when it exists. */
suspend fun openNotificationTarget(n: AppNotification, navigator: Navigator, chat: ChatRepository) {
    if (n.type.target == NotificationTarget.CHAT && n.orderId != null) {
        val r = chat.forOrder(n.orderId)
        if (r is RequestState.Success) {
            Comms.remember(r.data)
            navigator.push(ConversationScreen(r.data.id))
            return
        }
    }
    notificationDestination(n)?.let { navigator.push(it) }
}
