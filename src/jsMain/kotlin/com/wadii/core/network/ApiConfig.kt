package com.wadii.core.network

import com.wadii.utils.Constants

/** Where the backend lives (API_REFERENCE header). Everything new is under `/api/v1`. */
object ApiConfig {
    const val ROOT = Constants.BASE_URL
    const val API = "$ROOT/api/v1"

    /** Plain STOMP-over-WebSocket endpoint (§18). The browser client uses it rather than SockJS on `/ws`. */
    val STOMP_URL: String = ROOT.replaceFirst("http", "ws") + "/ws-native"

    /** Public images (avatars, backgrounds) by stored key (§1.8). Null / blank keys have no image. */
    fun publicFile(key: String?): String? = key?.takeIf { it.isNotBlank() }?.let { "$API/files/public/$it" }

    fun url(path: String): String = if (path.startsWith("http")) path else API + path
}
