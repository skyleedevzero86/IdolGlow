package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.global.config.AsyncConfig
import com.sleekydz86.idolglow.global.config.WebClientConfig
import com.sleekydz86.idolglow.global.llm.DisabledLlmCallTracer
import com.sleekydz86.idolglow.global.llm.LlmGateway
import com.sleekydz86.idolglow.global.llm.LlmGatewayProperties
import com.sleekydz86.idolglow.global.llm.LlmInputMasker
import com.sleekydz86.idolglow.global.llm.LocalLlmProperties
import com.sleekydz86.idolglow.global.llm.LocalLlmProvider
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.support.AbstractApplicationContext
import org.springframework.context.support.DefaultLifecycleProcessor
import org.springframework.web.reactive.function.client.WebClient
import tools.jackson.databind.ObjectMapper
import java.net.ServerSocket
import java.time.LocalDateTime
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.TimeUnit
import java.util.function.Supplier

@DisplayName("서버 종료와 겹친 장애 분석 호출")
class OpsIncidentAnalyzerShutdownTest {
    @DisplayName("답 없는 AI 를 기다리다 서버가 꺼지면 AI 실패가 아니라 중단으로 끝난다")
    @ParameterizedTest(name = "분석 스레드도 함께 끊김 {0}")
    @ValueSource(booleans = [true, false])
    fun shutdownIsNotAiFailure(analysisThreadStops: Boolean) {
        // given
        ServerSocket(0).use { silentAi ->
            silentAi.soTimeout = CONNECT_LIMIT_MILLIS
            val context = serverContext()
            val analyzer = analyzer(context, silentAi.localPort)
            val analysisExecutor =
                if (analysisThreadStops) {
                    context.getBean("opsIncidentExecutor", Executor::class.java)
                } else {
                    ForkJoinPool.commonPool()
                }
            val answer = CompletableFuture.supplyAsync({ analyzer.ask(evidence()) }, analysisExecutor)

            // when
            silentAi.accept().use { context.close() }

            // then
            assertEquals(LlmAnswer.Interrupted, answer.get(ANSWER_LIMIT_SECONDS, TimeUnit.SECONDS))
        }
    }

    private fun serverContext(): AnnotationConfigApplicationContext =
        AnnotationConfigApplicationContext().apply {
            registerBean(
                AbstractApplicationContext.LIFECYCLE_PROCESSOR_BEAN_NAME,
                DefaultLifecycleProcessor::class.java,
                Supplier { DefaultLifecycleProcessor().apply { setTimeoutPerShutdownPhase(SHUTDOWN_WAIT_MILLIS) } },
            )
            register(AsyncConfig::class.java, WebClientConfig::class.java)
            refresh()
        }

    private fun analyzer(
        context: AnnotationConfigApplicationContext,
        aiPort: Int,
    ): OpsIncidentAnalyzer {
        val properties = LocalLlmProperties(enabled = true, baseUrl = "http://127.0.0.1:$aiPort", model = "fake")
        val provider = LocalLlmProvider(context.getBean(WebClient::class.java), ObjectMapper(), properties)
        val gateway =
            LlmGateway(
                listOf(provider),
                LlmGatewayProperties(),
                CircuitBreakerRegistry.ofDefaults(),
                SimpleMeterRegistry(),
                LlmInputMasker(),
                DisabledLlmCallTracer,
            )
        val callExecutor = context.getBean("opsLlmCallExecutor", Executor::class.java)
        return OpsIncidentAnalyzer(gateway, ObjectMapper(), callExecutor, ANALYSIS_LIMIT_MILLIS)
    }

    private fun evidence(): IncidentEvidence =
        IncidentEvidence(
            collectedAt = STARTED_AT,
            items = emptyList(),
            pendingDeadLetters = listOf(IncidentDeadLetterEvidence(3L, "archive-search-index", null, STARTED_AT)),
        )

    companion object {
        private const val SHUTDOWN_WAIT_MILLIS = 500L
        private const val CONNECT_LIMIT_MILLIS = 10_000
        private const val ANALYSIS_LIMIT_MILLIS = 15_000L
        private const val ANSWER_LIMIT_SECONDS = 10L
        private val STARTED_AT: LocalDateTime = LocalDateTime.of(2026, 12, 26, 15, 0)
    }
}
