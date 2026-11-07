package com.wadii.utils

/**
 * Where the backend runs. Endpoint paths live in each feature's repository (relative to `/api/v1`,
 * see core/network/ApiConfig.kt); do not add URL constants here.
 */
object Constants {
//    const val IP = "localhost"
//    const val PORT = ":8080"
//    const val BASE_URL = "http://$IP$PORT"

    const val IP = "eslam.wadii-kmp.online/api"
    const val PORT = ""
    const val BASE_URL = "https://$IP$PORT"

    // Firebase web config (public client keys) for FCM push tokens.
    const val FIREBASE_API_KEY = "AIzaSyChi41C0aEzzjctisYpqpHvzJKN6uD0v8A"
    const val FIREBASE_AUTH_DOMAIN = "wadii-kmp.firebaseapp.com"
    const val FIREBASE_PROJECT_ID = "wadii-kmp"
    const val FIREBASE_STORAGE_BUCKET = "wadii-kmp.firebasestorage.app"
    const val FIREBASE_MESSAGING_SENDER_ID = "1041244088662"
    const val FIREBASE_APP_ID = "1:1041244088662:web:292b831dddb6727ed40ef7"
    const val FIREBASE_VAPID_KEY =
        "BCZXCUTLg2DQq9WT9AL6AZxTGq37_s8c8s8gFQSIIdojIPahkUaeXcBBrhk4252YCa5Rg0yyOS9jBn7MHO4RAHE"
}
