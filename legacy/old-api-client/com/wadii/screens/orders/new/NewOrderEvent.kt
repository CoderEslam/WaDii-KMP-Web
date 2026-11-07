package com.wadii.screens.orders.new

sealed class NewOrderEvent {
    object Load : NewOrderEvent()
    data class SetCarMake(val name: String) : NewOrderEvent()
    data class SetCar(val value: String) : NewOrderEvent()
    data class SetDate(val value: String) : NewOrderEvent()
    data class SetComment(val value: String) : NewOrderEvent()
    data class ToggleService(val id: Long) : NewOrderEvent()
    data class SetSparePart(val index: Int, val value: String) : NewOrderEvent()
    object AddSparePart : NewOrderEvent()
    data class RemoveSparePart(val index: Int) : NewOrderEvent()
    data class UseSuggestion(val name: String) : NewOrderEvent()
    /** Attach the browser's location so sellers can see roughly where the car is (optional lat/long on the order). */
    data class SetShareLocation(val share: Boolean) : NewOrderEvent()
    object Submit : NewOrderEvent()
}
