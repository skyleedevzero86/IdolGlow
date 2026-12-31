package com.sleekydz86.idolglow.user.user.domain

interface UserLockRepository {
    fun findByIdForUpdate(userId: Long): User?
}
