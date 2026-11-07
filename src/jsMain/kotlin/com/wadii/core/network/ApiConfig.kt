package com.wadii.core.network

import com.wadii.utils.Constants

/** Where the backend lives. Everything is under `/api/v1` (API_V1 §0); paths in repositories are relative to it. */
object ApiConfig {
    const val API = "${Constants.BASE_URL}/api/v1"

    /** Public files (listing photos): `GET /files/public/{key}` needs no token, so a plain `<img src>` works. */
    fun publicFile(key: String?): String? = key?.takeIf { it.isNotBlank() }?.let { "$API/files/public/$it" }

    /** Private files: fetch with the bearer token via `ApiClient.privateFileUrl(privateFilePath(key))`. */
    fun privateFilePath(key: String): String = "/files/$key"

    fun url(path: String): String = if (path.startsWith("http")) path else API + path
}
