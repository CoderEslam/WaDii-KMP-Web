package com.wadii.utils

/**
 * Where the backend runs. The web client is served from the same origin as the API (the dev server proxies
 * `/api` to http://localhost:8080), so the base URL is relative. Endpoint paths live in each repository.
 */
object Constants {
    const val BASE_URL = "https://eslam.wadii-kmp.online/api"

    // Firebase web config (public client keys) for FCM push tokens (PUT /me/push-token).
    const val FIREBASE_API_KEY = "AIzaSyChi41C0aEzzjctisYpqpHvzJKN6uD0v8A"
    const val FIREBASE_AUTH_DOMAIN = "wadii-kmp.firebaseapp.com"
    const val FIREBASE_PROJECT_ID = "wadii-kmp"
    const val FIREBASE_STORAGE_BUCKET = "wadii-kmp.firebasestorage.app"
    const val FIREBASE_MESSAGING_SENDER_ID = "1041244088662"
    const val FIREBASE_APP_ID = "1:1041244088662:web:292b831dddb6727ed40ef7"
    const val FIREBASE_VAPID_KEY =
        "BCZXCUTLg2DQq9WT9AL6AZxTGq37_s8c8s8gFQSIIdojIPahkUaeXcBBrhk4252YCa5Rg0yyOS9jBn7MHO4RAHE"
}
