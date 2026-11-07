package com.wadii.domain.model.provider

import com.wadii.core.UploadFile

/** POST /provider-requests/request (multipart). The applicant is always the caller; `userId` is ignored by the server. */
data class ProviderRequest(
    val name: String = "",
    val userId: Long = -1,
    val frontIdImage: UploadFile? = null,
    val backIdImage: UploadFile? = null,
    val taxCardFront: UploadFile? = null,
    val taxCardBack: UploadFile? = null,
    val address: String = "",
    val phoneNumber: String = "",
    val serviceIds: List<Long> = emptyList(),
    val links: List<String> = emptyList()
)
