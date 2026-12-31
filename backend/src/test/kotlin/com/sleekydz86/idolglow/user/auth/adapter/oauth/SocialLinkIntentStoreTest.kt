package com.sleekydz86.idolglow.user.auth.adapter.oauth

import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpSession
import java.time.Instant

@DisplayName("SNS 연결 요청 보관")
class SocialLinkIntentStoreTest {
    private val store = SocialLinkIntentStore()
    private val session = MockHttpSession()
    private val startedAt = Instant.parse("2026-12-30T00:00:00Z")

    @DisplayName("10분이 되기 전까지만 쓸 수 있고 다른 제공자로는 쓸 수 없다")
    @Test
    fun usableOnlyWithinTenMinutesAndSameProvider() {
        // given
        val ticket = store.prepare(request(), USER_ID, AuthProvider.GOOGLE, startedAt)
        store.bind(request(), ticket, AuthProvider.GOOGLE, STATE)

        // when
        val intent = store.take(request(STATE))!!

        // then
        assertEquals(USER_ID, intent.userId)
        assertTrue(intent.isUsable(AuthProvider.GOOGLE, startedAt.plusSeconds(599)))
        assertFalse(intent.isUsable(AuthProvider.GOOGLE, startedAt.plusSeconds(600)))
        assertFalse(intent.isUsable(AuthProvider.KAKAO, startedAt))
    }

    @DisplayName("한 번 꺼낸 요청은 다시 꺼낼 수 없다")
    @Test
    fun takenOnlyOnce() {
        // given
        val ticket = store.prepare(request(), USER_ID, AuthProvider.GOOGLE, startedAt)
        store.bind(request(), ticket, AuthProvider.GOOGLE, STATE)
        store.take(request(STATE))

        // when
        val again = store.take(request(STATE))

        // then
        assertNull(again)
    }

    @DisplayName("SNS 인증을 시작하지 않았거나 다른 인증의 응답이면 꺼내지 않는다")
    @Test
    fun otherStateIsIgnored() {
        // given
        val ticket = store.prepare(request(), USER_ID, AuthProvider.GOOGLE, startedAt)

        // when
        val beforeBinding = store.take(request(STATE))
        store.bind(request(), ticket, AuthProvider.GOOGLE, STATE)
        val otherState = store.take(request("other-state"))

        // then
        assertNull(beforeBinding)
        assertNull(otherState)
    }

    @DisplayName("이미 인증에 쓴 번호로 다시 시작하면 연결할 수 없는 요청이 된다")
    @Test
    fun usedTicketCannotStartAgain() {
        // given
        val ticket = store.prepare(request(), USER_ID, AuthProvider.GOOGLE, startedAt)
        store.bind(request(), ticket, AuthProvider.GOOGLE, STATE)

        // when
        store.bind(request(), ticket, AuthProvider.GOOGLE, "second-state")
        val intent = store.take(request("second-state"))!!

        // then
        assertFalse(intent.isUsable(AuthProvider.GOOGLE, startedAt))
    }

    private fun request(state: String? = null): MockHttpServletRequest =
        MockHttpServletRequest().also { request ->
            request.setSession(session)
            state?.let { request.setParameter("state", it) }
        }

    companion object {
        private const val USER_ID = 7L
        private const val STATE = "state-1"
    }
}
