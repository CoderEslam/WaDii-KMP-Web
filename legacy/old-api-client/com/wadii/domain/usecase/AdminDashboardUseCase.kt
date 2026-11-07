package com.wadii.domain.usecase

import com.wadii.domain.model.BaseResponse
import com.wadii.domain.model.admin.AdminNotification
import com.wadii.domain.model.admin.AdminRate
import com.wadii.domain.model.admin.AdminResponse
import com.wadii.domain.model.provider.ProviderModel
import com.wadii.domain.model.providerRequests.ProviderRequestModel
import com.wadii.domain.repo.AdminRepo
import com.wadii.utils.RequestState

class AdminDashboardUseCase(private val adminRepo: AdminRepo) {

    suspend fun requests(response: (RequestState<BaseResponse<List<ProviderRequestModel>>>) -> Unit) =
        adminRepo.requests(response)

    suspend fun acceptRequest(
        id: Long,
        response: (RequestState<BaseResponse<ProviderModel>>) -> Unit
    ) = adminRepo.acceptRequest(id, response)

    suspend fun rejectRequest(
        id: Long,
        reason: String? = null,
        response: (RequestState<BaseResponse<ProviderRequestModel>>) -> Unit
    ) = adminRepo.rejectRequest(id, reason, response)

    suspend fun responses(response: (RequestState<BaseResponse<List<AdminResponse>>>) -> Unit) =
        adminRepo.responses(response)

    suspend fun rates(response: (RequestState<BaseResponse<List<AdminRate>>>) -> Unit) =
        adminRepo.rates(response)

    suspend fun notifications(response: (RequestState<BaseResponse<List<AdminNotification>>>) -> Unit) =
        adminRepo.notifications(response)

    suspend fun testPush(userId: Long, response: (RequestState<BaseResponse<String>>) -> Unit) =
        adminRepo.testPush(userId, response)

}