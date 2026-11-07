package com.wadii.domain.repo

import com.wadii.domain.model.BaseResponse
import com.wadii.domain.model.admin.AdminNotification
import com.wadii.domain.model.admin.AdminRate
import com.wadii.domain.model.admin.AdminResponse
import com.wadii.domain.model.provider.ProviderModel
import com.wadii.domain.model.providerRequests.ProviderRequestModel
import com.wadii.utils.RequestState

interface AdminRepo {

    suspend fun requests(
        response: (RequestState<BaseResponse<List<ProviderRequestModel>>>) -> Unit
    )

    suspend fun acceptRequest(
        id: Long,
        response: (RequestState<BaseResponse<ProviderModel>>) -> Unit
    )

    suspend fun rejectRequest(
        id: Long,
        reason: String? = null,
        response: (RequestState<BaseResponse<ProviderRequestModel>>) -> Unit
    )

    suspend fun responses(response: (RequestState<BaseResponse<List<AdminResponse>>>) -> Unit)

    suspend fun rates(response: (RequestState<BaseResponse<List<AdminRate>>>) -> Unit)

    suspend fun notifications(response: (RequestState<BaseResponse<List<AdminNotification>>>) -> Unit)

    suspend fun testPush(userId: Long, response: (RequestState<BaseResponse<String>>) -> Unit)

}
