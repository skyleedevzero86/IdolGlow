package com.sleekydz86.idolglow.global.adapter.security

import com.sleekydz86.idolglow.user.auth.application.loginBlockReason
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatusReader
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpMethod
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

class JwtFilter(
    private val jwtProvider: JwtProvider,
    private val accountStatusReader: UserAccountStatusReader,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val jwt = jwtProvider.resolveToken(request)

        if (!jwt.isNullOrBlank() && jwtProvider.validateAccessToken(jwt)) {
            val context = SecurityContextHolder.createEmptyContext()
            context.authentication = authenticate(request, jwt)
            SecurityContextHolder.setContext(context)
        }

        filterChain.doFilter(request, response)
    }

    private fun authenticate(
        request: HttpServletRequest,
        jwt: String,
    ): Authentication {
        val authentication = jwtProvider.findAuthentication(jwt)
        if (isOpenToBlockedAccount(request)) return authentication
        val reason = accountStatusReader.findByUserId(jwtProvider.getSubjectAsUserId(jwt))?.loginBlockReason()
        return reason?.let(::BlockedAccountAuthentication) ?: authentication
    }

    private fun isOpenToBlockedAccount(request: HttpServletRequest): Boolean =
        request.method == HttpMethod.POST.name() &&
            (request.requestURI == WITHDRAW_PATH || CARD_REMOVAL_PATH.matches(request.requestURI))

    companion object {
        private const val WITHDRAW_PATH = "/users/withdraw"
        private val CARD_REMOVAL_PATH = Regex("/payments/toss/billing/methods/[0-9]+/deactivate")
    }
}
