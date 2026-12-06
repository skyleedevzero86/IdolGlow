package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.UserExceptionType
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.glowcommunity.domain.CommunityCommentCounter
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class UserWithdrawalService(
    private val userRepository: UserRepository,
    private val userWithdrawalGuard: UserWithdrawalGuard,
    private val productAggregateCounter: ProductAggregateCounter,
    private val communityCommentCounter: CommunityCommentCounter,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun withdraw(userId: Long) {
        val user =
            userRepository.findById(userId)
                ?: throw CustomException(AuthExceptionType.USER_NOT_FOUND)
        if (user.accountStatus == UserAccountStatus.WITHDRAWN) {
            return
        }
        if (!user.accountStatus.canMoveTo(UserAccountStatus.WITHDRAWN)) {
            throw CustomException(UserExceptionType.ACCOUNT_STATUS_TRANSITION_NOT_ALLOWED)
        }
        userWithdrawalGuard.assertCanWithdraw(user)
        user.moveAccountStatus(UserAccountStatus.WITHDRAWN)
        userRepository.save(user)
        productAggregateCounter.recountReviewsOfAuthor(userId)
        communityCommentCounter.recountCommentsOfAuthor(userId)
        log.info("회원이 탈퇴했습니다. userId={}", userId)
    }
}
