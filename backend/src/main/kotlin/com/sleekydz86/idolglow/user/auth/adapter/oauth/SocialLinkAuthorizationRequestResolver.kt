package com.sleekydz86.idolglow.user.auth.adapter.oauth

import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames
import org.springframework.stereotype.Component

@Component
class SocialLinkAuthorizationRequestResolver(
    clientRegistrationRepository: ClientRegistrationRepository,
    private val intentStore: SocialLinkIntentStore,
) : OAuth2AuthorizationRequestResolver {
    private val delegate = DefaultOAuth2AuthorizationRequestResolver(clientRegistrationRepository)

    override fun resolve(request: HttpServletRequest): OAuth2AuthorizationRequest? =
        delegate.resolve(request)?.also { bindLink(request, it) }

    override fun resolve(
        request: HttpServletRequest,
        clientRegistrationId: String,
    ): OAuth2AuthorizationRequest? = delegate.resolve(request, clientRegistrationId)?.also { bindLink(request, it) }

    private fun bindLink(
        request: HttpServletRequest,
        authorizationRequest: OAuth2AuthorizationRequest,
    ) {
        val ticket = request.getParameter(LINK_PARAMETER) ?: return
        val state = authorizationRequest.state ?: return
        val registrationId = authorizationRequest.attributes[OAuth2ParameterNames.REGISTRATION_ID].toString()
        intentStore.bind(request, ticket, AuthProvider.fromRegistrationId(registrationId), state)
    }

    companion object {
        const val LINK_PARAMETER = "link"
    }
}
