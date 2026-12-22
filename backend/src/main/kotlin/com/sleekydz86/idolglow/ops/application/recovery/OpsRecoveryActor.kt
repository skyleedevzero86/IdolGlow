package com.sleekydz86.idolglow.ops.application.recovery

import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component

@Component
class OpsRecoveryActor(
    private val userRepository: UserRepository,
) {
    fun isAllowed(userId: Long): Boolean = roleOf(userId) != null

    fun <T> runAs(
        userId: Long,
        block: () -> T,
    ): T {
        val role = roleOf(userId) ?: throw IllegalStateException("복구를 실행할 권한이 없는 관리자입니다. userId=$userId")
        val previous = SecurityContextHolder.getContext()
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication =
            UsernamePasswordAuthenticationToken(
                userId.toString(),
                null,
                listOf(SimpleGrantedAuthority("ROLE_${role.name}")),
            )
        SecurityContextHolder.setContext(context)
        return try {
            block()
        } finally {
            SecurityContextHolder.setContext(previous)
        }
    }

    private fun roleOf(userId: Long): UserRole? =
        userRepository
            .findById(userId)
            ?.takeIf { it.accountStatus == UserAccountStatus.APPROVED && it.role in EXECUTORS }
            ?.role

    companion object {
        private val EXECUTORS: Set<UserRole> = setOf(UserRole.OPERATOR, UserRole.ADMIN)
    }
}
