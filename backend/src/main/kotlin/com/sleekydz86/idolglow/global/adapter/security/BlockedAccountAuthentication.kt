package com.sleekydz86.idolglow.global.adapter.security

import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority

class BlockedAccountAuthentication(
    val reason: AuthExceptionType,
) : AnonymousAuthenticationToken(
        "blocked-account",
        "anonymousUser",
        listOf(SimpleGrantedAuthority("ROLE_ANONYMOUS")),
    )
