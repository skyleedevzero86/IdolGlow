package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus

fun User.assertLoginAllowed() {
    accountStatus.loginBlockReason()?.let { throw CustomException(it) }
}

fun UserAccountStatus.loginBlockReason(): AuthExceptionType? =
    when (this) {
        UserAccountStatus.WITHDRAWN -> AuthExceptionType.ACCOUNT_WITHDRAWN
        UserAccountStatus.SUSPENDED -> AuthExceptionType.ACCOUNT_SUSPENDED
        UserAccountStatus.REJECTED -> AuthExceptionType.ACCOUNT_REJECTED
        UserAccountStatus.PENDING, UserAccountStatus.APPROVED -> null
    }
