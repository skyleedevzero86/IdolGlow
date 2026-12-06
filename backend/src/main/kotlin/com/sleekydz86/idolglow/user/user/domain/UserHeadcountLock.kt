package com.sleekydz86.idolglow.user.user.domain

import com.sleekydz86.idolglow.user.user.domain.vo.UserRole

interface UserHeadcountLock {
    fun lockIdsByRoleAndAccountStatus(
        role: UserRole,
        accountStatus: UserAccountStatus,
    ): List<Long>
}
