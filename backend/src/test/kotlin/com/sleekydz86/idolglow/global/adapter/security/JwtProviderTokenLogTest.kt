package com.sleekydz86.idolglow.global.adapter.security

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.sleekydz86.idolglow.platform.auth.config.PlatformAuthProperties
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory

@DisplayName("로그인 토큰 로그")
class JwtProviderTokenLogTest {
    private val logger = LoggerFactory.getLogger(JwtProvider::class.java) as Logger
    private val appender = ListAppender<ILoggingEvent>()
    private var originalLevel: Level? = null

    @BeforeEach
    fun captureLog() {
        originalLevel = logger.level
        logger.level = Level.TRACE
        appender.start()
        logger.addAppender(appender)
    }

    @AfterEach
    fun releaseLog() {
        logger.detachAppender(appender)
        logger.level = originalLevel
    }

    @Test
    @DisplayName("상세 로그를 켜도 토큰 원문을 남기지 않는다")
    fun neverLogsRawTokens() {
        // given
        val properties = PlatformAuthProperties()
        properties.jwt.secret = "tokenLogTestKeyOnly".repeat(5)
        val provider = JwtProvider(properties)

        // when
        val token = provider.generateToken(7L, UserRole.USER)

        // then
        val leakedLines =
            appender.list.count { event ->
                event.formattedMessage.contains(token.accessToken) ||
                    event.formattedMessage.contains(token.refreshToken)
            }
        assertEquals(0, leakedLines)
    }
}
