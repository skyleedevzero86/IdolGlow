package com.sleekydz86.idolglow.user.user.infrastructure

import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatusReader
import org.springframework.stereotype.Component

@Component
class JpaUserAccountStatusReader(
    private val userJpaRepository: UserJpaRepository,
) : UserAccountStatusReader {
    override fun findByUserId(userId: Long): UserAccountStatus? = userJpaRepository.findAccountStatusById(userId)
}
