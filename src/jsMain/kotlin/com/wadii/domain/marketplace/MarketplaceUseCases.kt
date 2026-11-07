package com.wadii.domain.marketplace

import com.wadii.core.network.ErrorCodes
import com.wadii.utils.RequestState

/**
 * Save / unsave a promotional offer. Returns the saved state the server now holds: a 409 OFFER_ALREADY_SAVED means
 * it was already saved, a 404 on unsave means it was already gone, so both resolve to the real state.
 */
class ToggleSaveOfferUseCase(private val repo: MarketplaceRepository) {
    suspend operator fun invoke(offerId: Long, currentlySaved: Boolean): RequestState<Boolean> =
        if (currentlySaved) {
            when (val r = repo.unsaveOffer(offerId)) {
                is RequestState.Success -> RequestState.Success(false)
                is RequestState.Error -> if (r.code.code == 404 && r.apiCode == ErrorCodes.NOT_FOUND) RequestState.Success(false) else r
                else -> RequestState.Success(true)
            }
        } else {
            when (val r = repo.saveOffer(offerId)) {
                is RequestState.Success -> RequestState.Success(true)
                is RequestState.Error -> if (r.apiCode == "OFFER_ALREADY_SAVED") RequestState.Success(true) else r
                else -> RequestState.Success(false)
            }
        }
}

/** Follow / unfollow. Same reconciliation: 409 ALREADY_FOLLOWING = following; 404 on unfollow = not following. */
class ToggleFollowUseCase(private val repo: MarketplaceRepository) {
    suspend operator fun invoke(providerId: Long, currentlyFollowing: Boolean): RequestState<Boolean> =
        if (currentlyFollowing) {
            when (val r = repo.unfollow(providerId)) {
                is RequestState.Success -> RequestState.Success(false)
                is RequestState.Error -> if (r.apiCode == ErrorCodes.NOT_FOUND) RequestState.Success(false) else r
                else -> RequestState.Success(true)
            }
        } else {
            when (val r = repo.follow(providerId)) {
                is RequestState.Success -> RequestState.Success(true)
                is RequestState.Error -> if (r.apiCode == "ALREADY_FOLLOWING") RequestState.Success(true) else r
                else -> RequestState.Success(false)
            }
        }
}
