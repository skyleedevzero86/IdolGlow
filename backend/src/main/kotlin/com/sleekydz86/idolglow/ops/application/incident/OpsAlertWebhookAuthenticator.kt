package com.sleekydz86.idolglow.ops.application.incident

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

@Component
class OpsAlertWebhookAuthenticator(
    @Value("\${OPS_ALERT_WEBHOOK_SECRET:}") secret: String,
) {
    private val expected: ByteArray? =
        secret
            .toByteArray(StandardCharsets.UTF_8)
            .takeIf { it.size >= MIN_SECRET_BYTES }
            ?.let(::digest)

    fun verify(authorization: String?) {
        val expectedDigest = expected
        val token = authorization?.takeIf { it.startsWith(BEARER) }?.removePrefix(BEARER)
        val matches =
            expectedDigest != null &&
                token != null &&
                MessageDigest.isEqual(expectedDigest, digest(token.toByteArray(StandardCharsets.UTF_8)))
        if (!matches) throw unauthorized()
    }

    private fun digest(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun unauthorized(): ResponseStatusException =
        ResponseStatusException(HttpStatus.UNAUTHORIZED, "경보 수신 인증에 실패했습니다.")

    companion object {
        const val MIN_SECRET_BYTES: Int = 32
        private const val BEARER = "Bearer "
    }
}
