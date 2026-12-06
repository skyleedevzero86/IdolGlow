package com.sleekydz86.idolglow.user.user.infrastructure

import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserHeadcountLock
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.springframework.stereotype.Repository

@Repository
class UserHeadcountLockImpl(
    private val userJpaRepository: UserJpaRepository,
) : UserHeadcountLock {
    override fun lockIdsByRoleAndAccountStatus(
        role: UserRole,
        accountStatus: UserAccountStatus,
    ): List<Long> = userJpaRepository.lockIdsByRoleAndAccountStatus(role, accountStatus)
}
