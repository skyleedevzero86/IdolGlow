package com.sleekydz86.idolglow.user.user.domain

enum class UserAccountStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED,
    WITHDRAWN,
    ;

    fun canMoveTo(next: UserAccountStatus): Boolean =
        when (this) {
            PENDING -> next == APPROVED || next == REJECTED
            APPROVED -> next == REJECTED || next == SUSPENDED || next == WITHDRAWN
            REJECTED -> next == APPROVED
            SUSPENDED -> next == APPROVED
            WITHDRAWN -> next == APPROVED || next == SUSPENDED
        }

    fun blocksLogin(): Boolean = this == REJECTED || this == SUSPENDED || this == WITHDRAWN
}
