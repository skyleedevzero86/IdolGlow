package com.sleekydz86.idolglow.user.user.domain

interface UserAccountStatusReader {
    fun findByUserId(userId: Long): UserAccountStatus?
}
