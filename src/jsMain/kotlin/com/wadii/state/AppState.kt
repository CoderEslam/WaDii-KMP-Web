package com.wadii.state

import androidx.compose.runtime.*
import kotlinx.browser.localStorage

enum class ToastVariant { Success, Warning, Error }

/**
 * App-wide UI state that is not part of any feature: the toast and the theme.
 * The signed-in account lives in [com.wadii.core.session.Session].
 */
object AppState {
    var toastMessage by mutableStateOf<String?>(null)
    var toastVariant by mutableStateOf(ToastVariant.Success)

    var darkMode by mutableStateOf(localStorage.getItem("darkMode") == "true")

    fun toggleDarkMode() {
        darkMode = !darkMode
        localStorage.setItem("darkMode", darkMode.toString())
    }

    fun toast(msg: String, isError: Boolean = false) {
        toast(msg, if (isError) ToastVariant.Error else ToastVariant.Success)
    }

    fun toast(msg: String, variant: ToastVariant) {
        toastMessage = msg
        toastVariant = variant
    }

    fun clearToast() {
        toastMessage = null
    }
}
