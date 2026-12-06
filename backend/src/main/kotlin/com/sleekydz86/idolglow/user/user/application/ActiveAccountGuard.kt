package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.user.auth.application.assertLoginAllowed
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import org.springframework.stereotype.Component

@Component
class ActiveAccountGuard(
    private val userRepository: UserRepository,
) {
    fun assertActive(userId: Long) {
        val user =
            userRepository.findById(userId)
                ?: throw CustomException(AuthExceptionType.USER_NOT_FOUND)
        user.assertLoginAllowed()
    }
}
