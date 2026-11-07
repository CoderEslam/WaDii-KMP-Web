package com.wadii.data.repo

import com.wadii.data.api.ApiService
import com.wadii.domain.model.BaseResponse
import com.wadii.domain.model.admin.AdminNotification
import com.wadii.domain.model.admin.AdminRate
import com.wadii.domain.model.admin.AdminResponse
import com.wadii.domain.model.provider.ProviderModel
import com.wadii.domain.model.providerRequests.ProviderRequestModel
import com.wadii.domain.repo.AdminRepo
import com.wadii.utils.RequestState

class AdminRepoImpl(private val apiService: ApiService) : AdminRepo {
    override suspend fun requests(response: (RequestState<BaseResponse<List<ProviderRequestModel>>>) -> Unit) =
        apiService.requests(response)

    override suspend fun acceptRequest(
        id: Long,
        response: (RequestState<BaseResponse<ProviderModel>>) -> Unit
    ) = apiService.acceptRequest(id, response)

    override suspend fun rejectRequest(
        id: Long,
        reason: String?,
        response: (RequestState<BaseResponse<ProviderRequestModel>>) -> Unit
    ) = apiService.rejectRequest(id, reason, response)

    override suspend fun responses(response: (RequestState<BaseResponse<List<AdminResponse>>>) -> Unit) =
        apiService.adminResponses(response)

    override suspend fun rates(response: (RequestState<BaseResponse<List<AdminRate>>>) -> Unit) =
        apiService.adminRates(response)

    override suspend fun notifications(response: (RequestState<BaseResponse<List<AdminNotification>>>) -> Unit) =
        apiService.adminNotifications(response)

    override suspend fun testPush(userId: Long, response: (RequestState<BaseResponse<String>>) -> Unit) =
        apiService.testPush(userId, response)
}
