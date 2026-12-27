package com.sleekydz86.idolglow.mbrd.adapter.web

import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.minio.MinioClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.core.env.Environment
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor
import org.springframework.scheduling.config.TaskManagementConfigUtils
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.net.http.WebSocketHandshakeException
import java.time.Duration
import java.util.concurrent.CompletionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["server.address=127.0.0.1", "app.storage.minio.enabled=false"],
)
@Import(MbrdEditorRealtimeNetworkPostgresTest.IsolatedServer::class)
@DisplayName("실행 중인 서버의 문서 실시간 편집 연결 차단")
class MbrdEditorRealtimeNetworkPostgresTest : PostgresIntegrationTest() {
    @LocalServerPort private var port: Int = 0

    private val log = LoggerFactory.getLogger(javaClass)
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    @Test
    @DisplayName("로그인하지 않은 연결 정보 요청은 네트워크에서도 401 로 거절된다")
    fun rejectsInfoRequest() {
        // given
        val uri = URI("http://127.0.0.1:$port/ws-mbrd/info")
        val request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).build()

        // when
        val response = client.send(request, HttpResponse.BodyHandlers.discarding())

        // then
        log.info("연결 정보 요청 port={} status={}", port, response.statusCode())
        assertEquals(401, response.statusCode())
    }

    @Test
    @DisplayName("로그인하지 않은 WebSocket 연결 시도는 401 로 거절되고 연결이 성립하지 않는다")
    fun rejectsWebSocketHandshake() {
        listOf("/ws-mbrd/websocket", "/ws-mbrd/000/session1/websocket").forEach { path ->
            // given
            val opened = AtomicBoolean(false)
            val listener =
                object : WebSocket.Listener {
                    override fun onOpen(webSocket: WebSocket) {
                        opened.set(true)
                        webSocket.abort()
                    }
                }
            val connecting = client.newWebSocketBuilder().buildAsync(URI("ws://127.0.0.1:$port$path"), listener)

            // when
            val bounded = connecting.orTimeout(10, TimeUnit.SECONDS)
            val failure = assertThrows(CompletionException::class.java) { bounded.join() }

            // then
            val handshake = assertInstanceOf(WebSocketHandshakeException::class.java, failure.cause)
            log.info("WebSocket 연결 시도 path={} status={} opened={}", path, handshake.response.statusCode(), opened.get())
            assertEquals(401, handshake.response.statusCode())
            assertFalse(opened.get())
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    class IsolatedServer {
        @Bean
        fun verifyIsolation(
            beans: ListableBeanFactory,
            environment: Environment,
        ): SmartInitializingSingleton =
            SmartInitializingSingleton {
                val url = environment.getRequiredProperty("spring.datasource.url")
                val database = url.substringBefore('?').substringAfterLast('/')
                val scheduled = beans.getBeanNamesForType(ScheduledAnnotationBeanPostProcessor::class.java).size
                val minio = beans.getBeanNamesForType(MinioClient::class.java).size
                val mail = environment.getProperty("app.mail.enabled", Boolean::class.java, false)
                val llm = environment.getProperty("app.llm.gateway.external-enabled", Boolean::class.java, false)
                LoggerFactory
                    .getLogger(IsolatedServer::class.java)
                    .info(
                        "격리 확인 database={} scheduled={} minio={} mail={} llm={}",
                        database,
                        scheduled,
                        minio,
                        mail,
                        llm,
                    )
                check(database != "idolglow") { "개발 DB 로는 시험 서버를 띄우지 않습니다." }
                check(scheduled == 0 && minio == 0 && !mail && !llm) { "격리되지 않아 시험 서버를 띄우지 않습니다." }
            }

        companion object {
            @Bean
            @JvmStatic
            fun removeScheduledProcessor(): BeanDefinitionRegistryPostProcessor =
                BeanDefinitionRegistryPostProcessor { registry ->
                    val name = TaskManagementConfigUtils.SCHEDULED_ANNOTATION_PROCESSOR_BEAN_NAME
                    if (registry.containsBeanDefinition(name)) registry.removeBeanDefinition(name)
                }
        }
    }
}
