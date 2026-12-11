package com.sleekydz86.idolglow.idolglowissue.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtSigningKeyFactory
import com.sleekydz86.idolglow.platform.auth.config.PlatformAuthProperties
import org.springframework.context.ApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object ExpiredAccessTokens {
    private const val EXPIRED_SECONDS_AGO = 60L
    private const val HMAC = "HmacSHA512"

    fun from(
        context: ApplicationContext,
        validToken: String,
    ): String {
        val (header, payload) = validToken.split(".")
        val objectMapper = context.getBean(ObjectMapper::class.java)
        val claims = objectMapper.readValue(decode(payload), Map::class.java).toMutableMap()
        val now = System.currentTimeMillis() / MILLIS
        claims["iat"] = now - EXPIRED_SECONDS_AGO * 2
        claims["exp"] = now - EXPIRED_SECONDS_AGO
        val unsigned = "$header.${encode(objectMapper.writeValueAsBytes(claims))}"
        return "$unsigned.${encode(sign(context, unsigned))}"
    }

    private fun sign(
        context: ApplicationContext,
        unsigned: String,
    ): ByteArray {
        val secret = context.getBean(PlatformAuthProperties::class.java).jwt.secret
        val mac = Mac.getInstance(HMAC)
        mac.init(SecretKeySpec(JwtSigningKeyFactory.create(secret).encoded, HMAC))
        return mac.doFinal(unsigned.toByteArray())
    }

    private fun decode(part: String): ByteArray = Base64.getUrlDecoder().decode(part)

    private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private const val MILLIS = 1000L
}
