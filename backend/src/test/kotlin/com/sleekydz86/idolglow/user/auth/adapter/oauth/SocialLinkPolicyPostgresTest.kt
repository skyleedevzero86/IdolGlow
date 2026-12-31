package com.sleekydz86.idolglow.user.auth.adapter.oauth

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.support.PostgresFlywayIntegrationTest
import com.sleekydz86.idolglow.user.auth.application.SocialLinkService
import com.sleekydz86.idolglow.user.auth.application.userInfo.KakaoUserInfo
import com.sleekydz86.idolglow.user.auth.domain.UserOAuth
import com.sleekydz86.idolglow.user.auth.domain.UserOAuthRepository
import com.sleekydz86.idolglow.user.auth.domain.vo.AuthProvider
import com.sleekydz86.idolglow.user.user.application.UserService
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.UserRepository
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.net.URLDecoder
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

@DisplayName("SNS 계정 직접 연결 PostgreSQL")
class SocialLinkPolicyPostgresTest : PostgresFlywayIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var successHandler: OAuth2SuccessHandler

    @Autowired private lateinit var socialLinkService: SocialLinkService

    @Autowired private lateinit var userRepository: UserRepository

    @Autowired private lateinit var userOAuthRepository: UserOAuthRepository

    @Autowired private lateinit var userService: UserService

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("기존 회원과 이메일이 같으면 대문자로 와도 연결하지 않고 직접 연결하라고 돌려보낸다")
    @Test
    fun sameEmailIsNotLinkedAutomatically() {
        // given
        val member = member()
        val sub = sub()

        // when
        val response = finish(MockHttpSession(), "s", sub, member.email.uppercase())

        // then
        assertEquals("$CALLBACK?oauth_error=link_required", response.redirectedUrl)
        assertNull(response.getHeader("Set-Cookie"))
        assertNull(ownerOf(sub))
        assertEquals(member.passwordHash, userRepository.findById(member.id)!!.passwordHash)
    }

    @DisplayName("이미 연결된 SNS 계정은 제공자와 회원번호로 찾아 이메일이 달라져도 같은 회원으로 로그인된다")
    @Test
    fun linkedAccountKeepsWorking() {
        // given
        val member = member()
        val sub = sub()
        linkDirectly(member, sub)

        // when
        val response = finish(MockHttpSession(), "s", sub, "changed-${suffix()}@test.com")

        // then
        assertEquals("/auth/callback", response.redirectedUrl)
        assertTrue(response.getHeaders("Set-Cookie").any { it.startsWith("refreshToken=") })
        assertEquals(member.id, ownerOf(sub))
    }

    @DisplayName("같은 이메일의 회원이 없으면 소문자 이메일로 새 회원을 만들고 연결한다")
    @Test
    fun newEmailCreatesMember() {
        // given
        val email = "New${suffix()}@Test.com"
        val sub = sub()

        // when
        val response = finish(MockHttpSession(), "s", sub, email)

        // then
        assertEquals("/auth/callback", response.redirectedUrl)
        assertEquals(email.lowercase(), userRepository.findById(ownerOf(sub)!!)!!.email)
    }

    @DisplayName("같은 새 이메일로 동시에 처음 로그인하면 회원은 한 명만 생긴다")
    @Test
    fun concurrentFirstLoginCreatesOneMember() {
        // given
        val email = "co${suffix()}@test.com"

        // when
        val urls = together { finish(MockHttpSession(), "s", sub(), email).redirectedUrl }

        // then
        val expected = listOf("/auth/callback") + List(THREADS - 1) { "$CALLBACK?oauth_error=link_required" }
        assertEquals(expected.sorted(), urls.map { it.orEmpty() }.sorted())
        val count = jdbcTemplate.queryForObject("select count(*) from users where email = ?", Int::class.java, email)
        assertEquals(1, count)
    }

    @DisplayName("로그인한 회원이 SNS 인증을 마치면 연결되고 회원 정보는 그대로이며 그 SNS 로 로그인된다")
    @Test
    fun memberLinksOwnSocialAccount() {
        // given
        val member = member()
        val before = memberRow(member.id)
        val session = MockHttpSession()
        val sub = sub()
        val state = authorize(session, startLink(member, session))

        // when
        val linked = finish(session, state, sub, "other-${suffix()}@test.com", member)
        val after = memberRow(member.id)
        val login = finish(MockHttpSession(), "s", sub, member.email)

        // then
        assertEquals("$CALLBACK?social_link=linked", linked.redirectedUrl)
        assertNull(linked.getHeader("Set-Cookie"))
        assertEquals(member.id, ownerOf(sub))
        assertEquals(before, after)
        assertEquals(listOf("GOOGLE"), userService.getUser(member.id).oauthProviders)
        assertEquals("/auth/callback", login.redirectedUrl)
    }

    @DisplayName("로그인하지 않으면 연결을 시작할 수 없다")
    @Test
    fun anonymousCannotStart() {
        // given
        val request = post("/auth/social-links/google")

        // when
        val response = mockMvc.perform(request).andReturn().response

        // then
        assertEquals(401, response.status)
    }

    @DisplayName("연결을 시작하고 그만둔 뒤 다른 SNS 로그인이 오면 앞 회원에 연결하지 않는다")
    @Test
    fun abandonedLinkDoesNotCaptureNextLogin() {
        // given
        val member = member()
        val session = MockHttpSession()
        val sub = sub()
        authorize(session, startLink(member, session))
        val loginState = authorize(session, "/oauth2/authorization/google")

        // when
        val response = finish(session, loginState, sub, "next-${suffix()}@test.com")

        // then
        assertEquals("/auth/callback", response.redirectedUrl)
        assertNotEquals(member.id, ownerOf(sub))
    }

    @DisplayName("다른 브라우저에서 받은 연결 주소를 열면 연결도 로그인도 되지 않는다")
    @Test
    fun linkAddressFromOtherBrowserIsRejected() {
        // given
        val address = startLink(member(), MockHttpSession())
        val victim = member()
        val victimSession = MockHttpSession()
        val sub = sub()
        val state = authorize(victimSession, address)

        // when
        val response = finish(victimSession, state, sub, victim.email, victim)

        // then
        assertEquals("$CALLBACK?social_link=expired", response.redirectedUrl)
        assertNull(response.getHeader("Set-Cookie"))
        assertNull(ownerOf(sub))
    }

    @DisplayName("연결을 시작하고 10분이 지난 뒤 인증을 마치면 연결도 로그인도 되지 않는다")
    @Test
    fun expiredLinkIsRejected() {
        // given
        val member = member()
        val session = MockHttpSession()
        val sub = sub()
        val state = authorize(session, startLink(member, session))
        expireLink(session)

        // when
        val response = finish(session, state, sub, "late-${suffix()}@test.com", member)

        // then
        assertEquals("$CALLBACK?social_link=expired", response.redirectedUrl)
        assertNull(response.getHeader("Set-Cookie"))
        assertNull(ownerOf(sub))
    }

    @DisplayName("다른 회원에 연결된 SNS 계정은 옮기지 않고 거절한다")
    @Test
    fun accountOfOtherMemberIsNotMoved() {
        // given
        val owner = member()
        val sub = sub()
        linkDirectly(owner, sub)
        val session = MockHttpSession()
        val other = member()
        val state = authorize(session, startLink(other, session))

        // when
        val response = finish(session, state, sub, owner.email, other)

        // then
        assertEquals("$CALLBACK?social_link=account_taken", response.redirectedUrl)
        assertEquals(owner.id, ownerOf(sub))
    }

    @DisplayName("같은 SNS 의 다른 계정이 이미 있으면 409 SOCIAL_PROVIDER_ALREADY_LINKED 다")
    @Test
    fun secondAccountOfSameProviderIsRejected() {
        // given
        val member = member()
        linkDirectly(member, sub())

        // when
        val response = requestLink(member, MockHttpSession())

        // then
        assertEquals(409, response.status)
        assertEquals("SOCIAL_PROVIDER_ALREADY_LINKED", errorCode(response))
    }

    @DisplayName("두 회원이 같은 SNS 계정을 동시에 연결하면 한 회원에만 연결된다")
    @Test
    fun concurrentLinkKeepsOneOwner() {
        // given
        val sub = sub()
        val sessions = List(THREADS) { MockHttpSession() }
        val members = List(THREADS) { member() }
        val states = sessions.mapIndexed { index, session -> authorize(session, startLink(members[index], session)) }

        // when
        val urls =
            together { finish(sessions[it], states[it], sub, "same-$sub@test.com", members[it]).redirectedUrl }

        // then
        val expected =
            List(THREADS - 1) { "$CALLBACK?social_link=account_taken" } + "$CALLBACK?social_link=linked"
        assertEquals(expected, urls.map { it.orEmpty() }.sorted())
    }

    @DisplayName("연결하는 사이 정지된 회원에는 연결하지 않는다")
    @Test
    fun suspendedMemberCannotLink() {
        // given
        val member = member()
        val session = MockHttpSession()
        val sub = sub()
        val state = authorize(session, startLink(member, session))
        block(member, UserAccountStatus.SUSPENDED)

        // when
        val response = finish(session, state, sub, member.email, member)

        // then
        assertEquals("$CALLBACK?social_link=failed", response.redirectedUrl)
        assertNull(ownerOf(sub))
    }

    @DisplayName("연결된 회원이 정지·탈퇴 상태면 전과 같은 계정 오류로 로그인을 막는다")
    @Test
    fun blockedMemberCannotLogIn() {
        // given
        val suspended = member()
        val withdrawn = member()
        val subs = listOf(sub(), sub())
        linkDirectly(suspended, subs[0])
        linkDirectly(withdrawn, subs[1])
        block(suspended, UserAccountStatus.SUSPENDED)
        block(withdrawn, UserAccountStatus.WITHDRAWN)

        // when
        val suspendedResponse = finish(MockHttpSession(), "s", subs[0], suspended.email)
        val withdrawnResponse = finish(MockHttpSession(), "s", subs[1], withdrawn.email)

        // then
        assertEquals("$CALLBACK?oauth_error=account_suspended", suspendedResponse.redirectedUrl)
        assertEquals("$CALLBACK?oauth_error=account_withdrawn", withdrawnResponse.redirectedUrl)
    }

    @DisplayName("연결을 시작한 뒤 로그아웃하거나 다른 회원으로 로그인하면 앞 회원에 연결하지 않는다")
    @Test
    fun loginChangeDuringLinkIsRejected() {
        // given
        val starter = member()
        val next = member()
        val sessions = List(2) { MockHttpSession() }
        val states = sessions.map { authorize(it, startLink(starter, it)) }
        val subs = List(2) { sub() }

        // when
        val loggedOut = finish(sessions[0], states[0], subs[0], next.email)
        val switched = finish(sessions[1], states[1], subs[1], next.email, next)

        // then
        assertEquals("$CALLBACK?social_link=expired", loggedOut.redirectedUrl)
        assertEquals("$CALLBACK?social_link=expired", switched.redirectedUrl)
        assertEquals(listOf(null, null), subs.map { ownerOf(it) })
    }

    @DisplayName("한 회원이 같은 SNS 의 서로 다른 계정을 동시에 연결하면 하나만 연결된다")
    @Test
    fun concurrentAccountsOfOneMemberKeepOne() {
        // given
        val member = member()
        val sessions = List(THREADS) { MockHttpSession() }
        val states = sessions.map { authorize(it, startLink(member, it)) }

        // when
        val urls = together { finish(sessions[it], states[it], sub(), member.email, member).redirectedUrl }

        // then
        val expected =
            listOf("$CALLBACK?social_link=linked") + List(THREADS - 1) { "$CALLBACK?social_link=provider_taken" }
        assertEquals(expected, urls.map { it.orEmpty() }.sorted())
        assertEquals(1, userOAuthRepository.findAllByUserId(member.id).size)
    }

    @DisplayName("SNS 인증 화면에서 거절하면 필터를 거쳐 연결 실패로 돌려보낸다")
    @Test
    fun deniedAuthorizationReturnsFailed() {
        // given
        val member = member()
        val session = MockHttpSession()
        val state = authorize(session, startLink(member, session))
        val callback =
            get("/login/oauth2/code/google").param("error", "access_denied").param("state", state).session(session)

        // when
        val response = mockMvc.perform(callback).andReturn().response

        // then
        assertEquals("$CALLBACK?social_link=failed", response.redirectedUrl)
        assertTrue(userOAuthRepository.findAllByUserId(member.id).isEmpty())
    }

    @DisplayName("쓸 수 있는 이메일을 주지 않은 카카오 계정은 연결하지 않는다")
    @Test
    fun kakaoWithoutEmailIsRejected() {
        // given
        val member = member()
        val kakao = KakaoUserInfo(mapOf("id" to 77L))

        // when
        val error =
            assertThrows(CustomException::class.java) { socialLinkService.link(member.id, AuthProvider.KAKAO, kakao) }

        // then
        assertEquals(AuthExceptionType.KAKAO_EMAIL_REQUIRED, error.getExceptionType())
        assertTrue(userOAuthRepository.findAllByUserId(member.id).isEmpty())
    }

    private fun startLink(
        member: User,
        session: MockHttpSession,
    ): String {
        val response = requestLink(member, session)
        assertEquals(200, response.status)
        return ObjectMapper().readTree(response.contentAsString).path("authorizationPath").asString()
    }

    private fun requestLink(
        member: User,
        session: MockHttpSession,
    ): MockHttpServletResponse {
        val token = jwtProvider.generateToken(member.id, member.role).accessToken
        val request = post("/auth/social-links/google").session(session).header("Authorization", "Bearer $token")
        return mockMvc.perform(request).andReturn().response
    }

    private fun authorize(
        session: MockHttpSession,
        path: String,
    ): String {
        val response = mockMvc.perform(get(URI(path)).session(session)).andReturn().response
        assertEquals(302, response.status)
        val state = UriComponentsBuilder.fromUriString(response.redirectedUrl!!).build().queryParams["state"]
        return URLDecoder.decode(state!!.single(), Charsets.UTF_8)
    }

    private fun expireLink(session: MockHttpSession) {
        val key = session.attributeNames.toList().single { session.getAttribute(it) is SocialLinkIntent }
        val intent = session.getAttribute(key) as SocialLinkIntent
        session.setAttribute(key, intent.copy(expiresAt = Instant.now()))
    }

    private fun finish(
        session: MockHttpSession,
        state: String,
        sub: String,
        email: String,
        loggedIn: User? = null,
    ): MockHttpServletResponse {
        val request = MockHttpServletRequest()
        loggedIn?.let {
            request.setCookies(Cookie("refreshToken", jwtProvider.generateToken(it.id, it.role).refreshToken))
        }
        request.setSession(session)
        request.setParameter("state", state)
        val principal = DefaultOAuth2User(emptyList(), mapOf("sub" to sub, "email" to email, "name" to "Name"), "sub")
        val response = MockHttpServletResponse()
        successHandler.onAuthenticationSuccess(
            request,
            response,
            OAuth2AuthenticationToken(principal, emptyList(), "google"),
        )
        return response
    }

    private fun together(call: (Int) -> String?): List<String?> {
        val ready = CountDownLatch(THREADS)
        val start = CountDownLatch(1)
        return Executors.newFixedThreadPool(THREADS).use { pool ->
            val futures =
                (0 until THREADS).map { index ->
                    pool.submit<String?> {
                        ready.countDown()
                        start.await()
                        call(index)
                    }
                }
            ready.await()
            start.countDown()
            futures.map { it.get() }
        }
    }

    private fun member(): User {
        val suffix = suffix()
        val user = User.of(email = "sl$suffix@test.com", nickname = "sl$suffix")
        user.passwordHash = "hash-$suffix"
        return userRepository.saveAndFlush(user)
    }

    private fun block(
        member: User,
        status: UserAccountStatus,
    ) {
        jdbcTemplate.update("update users set account_status = ? where id = ?", status.name, member.id)
    }

    private fun linkDirectly(
        member: User,
        sub: String,
    ) {
        userOAuthRepository.save(UserOAuth.of(member.id, AuthProvider.GOOGLE, sub, member.email))
    }

    private fun ownerOf(sub: String): Long? =
        userOAuthRepository.findByProviderAndProviderId(AuthProvider.GOOGLE, sub)?.userId

    private fun memberRow(id: Long): Map<String, Any?> =
        jdbcTemplate.queryForMap("select * from users where id = ?", id)

    private fun errorCode(response: MockHttpServletResponse): String =
        ObjectMapper().readTree(response.contentAsString).path("errorCode").asString()

    private fun sub(): String = "sub-${UUID.randomUUID()}"

    private fun suffix(): String =
        UUID
            .randomUUID()
            .toString()
            .take(SUFFIX_LENGTH)

    companion object {
        private const val CALLBACK = "http://localhost:3000/auth/callback"
        private const val THREADS = 4
        private const val SUFFIX_LENGTH = 7
    }
}
