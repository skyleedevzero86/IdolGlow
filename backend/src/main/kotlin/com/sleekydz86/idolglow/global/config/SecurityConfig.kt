package com.sleekydz86.idolglow.global.config

import com.sleekydz86.idolglow.global.adapter.security.JsonAccessDeniedHandler
import com.sleekydz86.idolglow.global.adapter.security.JsonAuthenticationEntryPoint
import com.sleekydz86.idolglow.global.adapter.security.JwtFilter
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.user.auth.adapter.oauth.CustomOAuth2UserService
import com.sleekydz86.idolglow.user.auth.adapter.oauth.OAuth2LoginFailureHandler
import com.sleekydz86.idolglow.user.auth.adapter.oauth.OAuth2SuccessHandler
import com.sleekydz86.idolglow.user.auth.adapter.oauth.SocialLinkAuthorizationRequestResolver
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatusReader
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig(
    private val jwtProvider: JwtProvider,
    private val accountStatusReader: UserAccountStatusReader,
    private val customOAuth2UserService: CustomOAuth2UserService,
    private val socialLinkAuthorizationRequestResolver: SocialLinkAuthorizationRequestResolver,
    private val oAuth2SuccessHandler: OAuth2SuccessHandler,
    private val oAuth2LoginFailureHandler: OAuth2LoginFailureHandler,
    private val authenticationEntryPoint: JsonAuthenticationEntryPoint,
    private val accessDeniedHandler: JsonAccessDeniedHandler,
    @Value("#{'\${app.security.allowed-origins:http://localhost:3000}'.split(',')}")
    private val allowedOrigins: List<String>,
) {
    @Bean
    @Order(0)
    fun h2ConsoleSecurityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .securityMatcher("/h2-console/**")
            .csrf { it.disable() }
            .authorizeHttpRequests { it.anyRequest().permitAll() }
            .headers {
                it.frameOptions { option -> option.sameOrigin() }
            }

        return http.build()
    }

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .cors { }
            .httpBasic { it.disable() }
            .exceptionHandling {
                it.authenticationEntryPoint(authenticationEntryPoint)
                it.accessDeniedHandler(accessDeniedHandler)
            }.sessionManagement {
                it.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
            }.securityContext {
                it.securityContextRepository(RequestAttributeSecurityContextRepository())
            }.authorizeHttpRequests { auth ->
                auth.requestMatchers("/", "/favicon.ico").permitAll()
                auth.requestMatchers("/health", "/health/**").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/site-content/home").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/site-content/assets").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/search-keywords/popular").permitAll()
                auth.requestMatchers(HttpMethod.POST, *PUBLIC_POST).permitAll()
                auth.requestMatchers(HttpMethod.GET, "/products/**").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/api/grounded-search", "/api/grounded-search/answer").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/products/*/tour-attractions").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/products/*/tourist-attractions").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/uploads/profile-avatars/**").permitAll()
                auth.requestMatchers(HttpMethod.GET, "/uploads/idolglow/**").permitAll()
                auth.requestMatchers(HttpMethod.GET, *PUBLIC_GET).permitAll()
                auth.requestMatchers(HttpMethod.GET, "/api/mbrd/editor/bootstrap").hasRole("ADMIN")
                auth.requestMatchers(HttpMethod.GET, "/api/mbrd/**").permitAll()
                auth.requestMatchers(HttpMethod.POST, "/api/mbrd/editor/documents/*/view").permitAll()
                auth.requestMatchers("/api/mbrd/**").hasRole("ADMIN")
                auth.requestMatchers("/ws-mbrd/**").denyAll()
                auth.requestMatchers(*SWAGGER_WHITE_LIST).permitAll()
                auth.requestMatchers(HttpMethod.GET, UNSUBSCRIBE_PATH).permitAll()
                auth.requestMatchers(HttpMethod.POST, UNSUBSCRIBE_PATH, ONE_CLICK_UNSUBSCRIBE_PATH).permitAll()
                auth
                    .requestMatchers(*PERMIT_LIST)
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/subscriptions")
                    .permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.POST, "/payments/toss/webhook")
                    .permitAll()
                    .requestMatchers("/payments/toss/billing/renewal-notices/**")
                    .permitAll()
                    .requestMatchers(*ADMIN_ONLY)
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated()
            }.oauth2Login { oauth ->
                oauth.authorizationEndpoint { it.authorizationRequestResolver(socialLinkAuthorizationRequestResolver) }
                oauth.userInfoEndpoint { endpoint ->
                    endpoint.userService(customOAuth2UserService)
                }
                oauth.successHandler(oAuth2SuccessHandler)
                oauth.failureHandler(oAuth2LoginFailureHandler)
            }.addFilterBefore(
                JwtFilter(jwtProvider, accountStatusReader),
                UsernamePasswordAuthenticationFilter::class.java,
            )

        return http.build()
    }

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val configuration = CorsConfiguration()
        configuration.allowedOrigins = allowedOrigins.map { it.trim() }.filter { it.isNotEmpty() }
        configuration.allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        configuration.allowedHeaders = listOf("*")
        configuration.allowCredentials = true
        configuration.maxAge = 3600

        return UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/**", configuration)
        }
    }

    companion object {
        private const val UNSUBSCRIBE_PATH = "/recommendation-mail/unsubscribe"
        private const val ONE_CLICK_UNSUBSCRIBE_PATH = "/recommendation-mail/unsubscribe/one-click"

        private val EVENT_INFO_PUBLIC_GET =
            arrayOf(
                "/mypage/event-info/festivals",
                "/api/event-info/festivals",
                "/api/event-info/sessions",
                "/api/event-info/search",
                "/mypage/event-info/kopis/performances",
                "/api/event-info/kopis/performances",
                "/mypage/event-info/kopis/festivals",
                "/api/event-info/kopis/festivals",
                "/mypage/event-info/kopis/area-stats",
                "/api/event-info/kopis/area-stats",
                "/mypage/event-info/special-days/holidays",
                "/api/event-info/special-days/holidays",
                "/mypage/event-info/special-days/rest-days",
                "/api/event-info/special-days/rest-days",
                "/mypage/event-info/special-days/anniversaries",
                "/api/event-info/special-days/anniversaries",
                "/mypage/event-info/sjw-perform",
                "/api/event-info/sjw-perform",
                "/mypage/event-info/search-keyword",
                "/api/event-info/search-keyword",
                "/mypage/event-info/ldong-codes",
                "/api/event-info/ldong-codes",
                "/mypage/event-info/lcls-codes",
                "/api/event-info/lcls-codes",
                "/mypage/event-info/culture-calendar/areas",
                "/api/event-info/culture-calendar/areas",
                "/mypage/event-info/culture-calendar/realm2",
                "/api/event-info/culture-calendar/realm2",
                "/mypage/event-info/culture-calendar/area2",
                "/api/event-info/culture-calendar/area2",
                "/mypage/event-info/culture-calendar/realm-code-reference",
                "/api/event-info/culture-calendar/realm-code-reference",
            )

        private val IDOLGLOW_PUBLIC_GET =
            arrayOf(
                "/api/idolglow/issues",
                "/api/idolglow/issues/**",
                "/api/idolglow/articles",
                "/api/idolglow/archive/schools",
                "/api/idolglow/archive/schools/*",
                "/api/idolglow/archive/guide-places",
                "/api/idolglow/archive/guide-places/stats",
                "/api/idolglow/archive/guide-places/reviews",
                "/api/idolglow/archive/guide-places/ranking",
                "/api/idolglow/archive/search",
            )

        private val GLOW_FEED_PUBLIC_GET =
            arrayOf(
                "/api/glow/feed",
                "/api/glow/feed/highlights",
            )

        private val COMMUNITY_PUBLIC_GET =
            arrayOf(
                "/api/glow-community/posts",
                "/api/glow-community/posts/*",
                "/api/glow-community/highlights",
                "/api/glow-community/keywords",
                "/api/comments",
            )

        private val MONITORING_PUBLIC_GET =
            arrayOf(
                "/actuator/prometheus",
            )

        private val LUCKY_DRAW_PUBLIC_GET = arrayOf("/lucky-draws/current")

        private val WISH_CATEGORY_PUBLIC_GET = arrayOf("/wish-categories")

        private val DISPLAY_EXCHANGE_RATE_PUBLIC_GET = arrayOf("/api/exchange-rates/display")

        private val PUBLIC_GET =
            COMMUNITY_PUBLIC_GET + EVENT_INFO_PUBLIC_GET + IDOLGLOW_PUBLIC_GET + GLOW_FEED_PUBLIC_GET +
                MONITORING_PUBLIC_GET + LUCKY_DRAW_PUBLIC_GET + WISH_CATEGORY_PUBLIC_GET +
                DISPLAY_EXCHANGE_RATE_PUBLIC_GET

        private val ADMIN_ONLY =
            arrayOf(
                "/mcp",
                "/mcp/**",
                "/sse",
                "/sse/**",
                "/api/admin/glow-community/**",
                "/api/admin/comments/**",
                "/admin/glow-community/**",
                "/admin/subscriptions",
                "/admin/subscriptions/**",
            )

        private val SWAGGER_WHITE_LIST =
            arrayOf(
                "/swagger-ui/**",
                "/v3/api-docs/**",
                "/v3/api-docs.yaml",
                "/swagger-ui.html",
            )

        private val PUBLIC_POST =
            arrayOf(
                "/search-keywords",
                "/api/translations/lookup",
                "/visits",
                "/api/idolglow/archive/guide-places/*/views",
                "/auth/account/find-id",
                "/api/ops/alerts/grafana",
            )

        private val PERMIT_LIST =
            arrayOf(
                "/platform/auth/**",
                "/auth/login/**",
                "/auth/password/login",
                "/auth/signup",
                "/auth/signup/check-email",
                "/auth/signup/check-nickname",
                "/auth/reissue",
                "/auth/logout",
                "/oauth2/**",
                "/login/oauth2/**",
                "/login",
                "/login/**",
                "/auth/callback",
                "/payments/mock/webhook",
                "/partner/v1/**",
                "/graphql",
                "/graphiql",
                "/graphiql/**",
            )
    }
}
