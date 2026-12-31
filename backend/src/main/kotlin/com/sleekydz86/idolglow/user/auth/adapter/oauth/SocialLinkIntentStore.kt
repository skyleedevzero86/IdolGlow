package com.sleekydz86.idolglow.user.auth.adapter.oauth

import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames
import org.springframework.stereotype.Component
import java.io.Serializable
import java.time.Duration
import java.time.Instant
import java.util.UUID

data class SocialLinkIntent(
    val ticket: String,
    val userId: Long,
    val provider: AuthProvider,
    val expiresAt: Instant,
    val state: String? = null,
    val valid: Boolean = true,
) : Serializable {
    fun isUsable(
        provider: AuthProvider,
        now: Instant,
    ): Boolean = valid && this.provider == provider && now.isBefore(expiresAt)

    companion object {
        private const val serialVersionUID = 1L
    }
}

@Component
class SocialLinkIntentStore {
    fun prepare(
        request: HttpServletRequest,
        userId: Long,
        provider: AuthProvider,
        now: Instant = Instant.now(),
    ): String {
        val ticket = UUID.randomUUID().toString()
        val intent = SocialLinkIntent(ticket, userId, provider, now.plus(LIFETIME))
        request.getSession(true).setAttribute(SESSION_KEY, intent)
        return ticket
    }

    fun bind(
        request: HttpServletRequest,
        ticket: String,
        provider: AuthProvider,
        state: String,
    ) {
        val prepared = request.getSession(false)?.getAttribute(SESSION_KEY) as? SocialLinkIntent
        val matched = prepared?.takeIf { it.ticket == ticket && it.provider == provider && it.state == null }
        val bound =
            matched?.copy(state = state)
                ?: SocialLinkIntent(ticket, UNKNOWN_USER_ID, provider, Instant.EPOCH, state, valid = false)
        request.getSession(true).setAttribute(SESSION_KEY, bound)
    }

    fun take(request: HttpServletRequest): SocialLinkIntent? {
        val session = request.getSession(false) ?: return null
        val state = request.getParameter(OAuth2ParameterNames.STATE)
        val stored = session.getAttribute(SESSION_KEY) as? SocialLinkIntent
        val intent = stored?.takeIf { state != null && it.state == state }
        if (intent != null) session.removeAttribute(SESSION_KEY)
        return intent
    }

    companion object {
        private const val SESSION_KEY = "SOCIAL_LINK_INTENT"
        private const val UNKNOWN_USER_ID = 0L
        private val LIFETIME = Duration.ofMinutes(10)
    }
}
