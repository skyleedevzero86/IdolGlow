package com.sleekydz86.idolglow.productpackage.qna.application

import com.sleekydz86.idolglow.global.adapter.resolver.AuthenticatedPrincipalResolver
import com.sleekydz86.idolglow.productpackage.qna.application.dto.ProductQnaViewer
import org.springframework.stereotype.Component

@Component
class ProductQnaViewerResolver(
    private val authenticatedPrincipalResolver: AuthenticatedPrincipalResolver,
) {
    fun current(): ProductQnaViewer {
        val principal = authenticatedPrincipalResolver.resolveOrNull() ?: return ProductQnaViewer.ANONYMOUS
        return ProductQnaViewer(userId = principal.userId, staff = STAFF_ROLES.any(principal::hasRole))
    }

    fun requireLoggedIn(): ProductQnaViewer {
        val userId = authenticatedPrincipalResolver.requireUserId()
        return current().copy(userId = userId)
    }

    companion object {
        private val STAFF_ROLES = listOf("OPERATOR", "ADMIN")
    }
}
