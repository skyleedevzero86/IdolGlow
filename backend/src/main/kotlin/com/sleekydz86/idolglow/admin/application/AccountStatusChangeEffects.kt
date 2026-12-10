package com.sleekydz86.idolglow.admin.application

import com.sleekydz86.idolglow.glowcommunity.domain.CommunityCommentCounter
import com.sleekydz86.idolglow.payment.domain.BlockedAccountBilling
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import org.springframework.stereotype.Component

@Component
class AccountStatusChangeEffects(
    private val productAggregateCounter: ProductAggregateCounter,
    private val communityCommentCounter: CommunityCommentCounter,
    private val blockedAccountBilling: BlockedAccountBilling,
) {
    fun apply(
        userId: Long,
        previous: UserAccountStatus,
        next: UserAccountStatus,
    ): String {
        if (UserAccountStatus.WITHDRAWN in setOf(previous, next)) {
            productAggregateCounter.recountReviewsOfAuthor(userId)
            communityCommentCounter.recountCommentsOfAuthor(userId)
        }
        if (next !in PAUSING_STATUSES) return ""
        return " subscriptionPaused=${blockedAccountBilling.pauseAutoRenewal(userId)}"
    }

    private companion object {
        val PAUSING_STATUSES = setOf(UserAccountStatus.SUSPENDED, UserAccountStatus.REJECTED)
    }
}
