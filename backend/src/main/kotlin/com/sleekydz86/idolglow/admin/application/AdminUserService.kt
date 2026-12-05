package com.sleekydz86.idolglow.admin.application

import com.sleekydz86.idolglow.admin.application.dto.AdminUserPageResult
import com.sleekydz86.idolglow.admin.application.dto.AdminUserSummaryResult
import com.sleekydz86.idolglow.admin.application.mapper.AdminUserResultMapper
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import com.sleekydz86.idolglow.productpackage.product.domain.ProductAggregateCounter
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.user.application.UserWithdrawalGuard
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class AdminUserService(
    private val userRepository: UserRepository,
    private val userOAuthRepository: UserOAuthRepository,
    private val adminAuditService: AdminAuditService,
    private val userWithdrawalGuard: UserWithdrawalGuard,
    private val productAggregateCounter: ProductAggregateCounter,
) {
    fun findUsers(
        keyword: String?,
        role: UserRole?,
        accountStatus: UserAccountStatus?,
        page: Int,
        size: Int,
    ): AdminUserPageResult {
        val resolvedSize = size.coerceIn(1, 20)
        var pageIndex0 = page.coerceAtLeast(1) - 1
        var result =
            userRepository.findAllByAdminSearch(
                keyword = keyword,
                role = role,
                accountStatus = accountStatus,
                page = pageIndex0,
                size = resolvedSize,
            )
        val totalPages = maxOf(1, result.totalPages)
        if (result.totalElements > 0 && pageIndex0 >= totalPages) {
            pageIndex0 = totalPages - 1
            result =
                userRepository.findAllByAdminSearch(
                    keyword = keyword,
                    role = role,
                    accountStatus = accountStatus,
                    page = pageIndex0,
                    size = resolvedSize,
                )
        }
        val pageReturned = if (result.totalElements == 0L) 1 else pageIndex0 + 1

        return AdminUserPageResult(
            users =
                result.items.map { user ->
                    AdminUserResultMapper.toSummary(user, userOAuthRepository.findAllByUserId(user.id))
                },
            page = pageReturned,
            size = resolvedSize,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
            hasNext = result.hasNext,
            totalUsers = userRepository.count(),
            adminCount = userRepository.countByRole(UserRole.ADMIN),
            suspendedCount = userRepository.countByAccountStatus(UserAccountStatus.SUSPENDED),
            withdrawnCount = userRepository.countByAccountStatus(UserAccountStatus.WITHDRAWN),
        )
    }

    @Transactional
    fun updateUserRole(
        userId: Long,
        role: UserRole,
    ): AdminUserSummaryResult {
        val user = findUser(userId)
        user.changeRole(role)
        val saved = userRepository.save(user)
        adminAuditService.log("USER_ROLE_UPDATE", "USER", saved.id, "role=${saved.role.name}")
        return AdminUserResultMapper.toSummary(saved, userOAuthRepository.findAllByUserId(saved.id))
    }

    @Transactional
    fun updateUserStatus(
        userId: Long,
        accountStatus: UserAccountStatus,
    ): AdminUserSummaryResult {
        val user = findUser(userId)
        val previous = user.accountStatus
        if (previous == accountStatus) {
            return AdminUserResultMapper.toSummary(user, userOAuthRepository.findAllByUserId(user.id))
        }
        if (accountStatus == UserAccountStatus.WITHDRAWN && previous.canMoveTo(accountStatus)) {
            userWithdrawalGuard.assertCanWithdraw(user)
        }
        user.moveAccountStatus(accountStatus)
        val saved = userRepository.save(user)
        if (UserAccountStatus.WITHDRAWN in setOf(previous, accountStatus)) {
            productAggregateCounter.recountReviewsOfAuthor(saved.id)
        }
        adminAuditService.log(
            "USER_STATUS_UPDATE",
            "USER",
            saved.id,
            "from=${previous.name} to=${saved.accountStatus.name}",
        )
        return AdminUserResultMapper.toSummary(saved, userOAuthRepository.findAllByUserId(saved.id))
    }

    @Transactional
    fun unlockUser(userId: Long): AdminUserSummaryResult {
        val user = findUser(userId)
        user.unlockAccount()
        val saved = userRepository.save(user)
        adminAuditService.log("USER_UNLOCK", "USER", saved.id, "loginFailCount=${saved.loginFailCount}")
        return AdminUserResultMapper.toSummary(saved, userOAuthRepository.findAllByUserId(saved.id))
    }

    private fun findUser(userId: Long) =
        userRepository.findById(userId)
            ?: throw EntityNotFoundException("사용자를 찾을 수 없습니다. userId=$userId")
}
