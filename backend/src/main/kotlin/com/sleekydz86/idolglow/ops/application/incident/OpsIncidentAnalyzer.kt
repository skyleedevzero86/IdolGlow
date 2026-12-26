package com.sleekydz86.idolglow.ops.application.incident

import com.sleekydz86.idolglow.global.llm.LlmGateway
import com.sleekydz86.idolglow.global.llm.LlmRequest
import com.sleekydz86.idolglow.ops.domain.OpsNoProposalReason
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

sealed interface LlmAnswer {
    data class Text(
        val text: String,
        val provider: String,
    ) : LlmAnswer

    data class Failed(
        val reason: OpsNoProposalReason,
    ) : LlmAnswer

    data object Interrupted : LlmAnswer
}

@Component
class OpsIncidentAnalyzer(
    private val llmGateway: LlmGateway,
    private val objectMapper: ObjectMapper,
    @Qualifier("opsLlmCallExecutor") private val executor: Executor,
    @Value("\${app.ops.incident.llm-timeout-millis:30000}") private val timeoutMillis: Long,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Suppress("SwallowedException")
    fun ask(evidence: IncidentEvidence): LlmAnswer {
        val request = requestOf(evidence)
        val future = CompletableFuture.supplyAsync({ answerOf(request) }, executor)
        return try {
            future.get(timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            log.warn("장애 분석 LLM 시간 초과 timeoutMillis={}", timeoutMillis)
            LlmAnswer.Failed(OpsNoProposalReason.LLM_TIMEOUT)
        } catch (e: ExecutionException) {
            log.warn("장애 분석 LLM 호출 실패 error={}", e.cause?.javaClass?.simpleName)
            LlmAnswer.Failed(OpsNoProposalReason.LLM_UNAVAILABLE)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            log.warn("장애 분석 LLM 호출이 중단됐습니다.", e)
            LlmAnswer.Interrupted
        }
    }

    private fun answerOf(request: LlmRequest): LlmAnswer {
        val result = llmGateway.complete(request)
        return when {
            result != null -> LlmAnswer.Text(result.text, result.provider)
            Thread.currentThread().isInterrupted -> LlmAnswer.Interrupted
            else -> LlmAnswer.Failed(OpsNoProposalReason.LLM_UNAVAILABLE)
        }
    }

    fun requestOf(evidence: IncidentEvidence): LlmRequest =
        LlmRequest(
            feature = FEATURE,
            systemPrompt = SYSTEM_PROMPT,
            userPrompt = objectMapper.writeValueAsString(promptOf(evidence)),
            jsonOutput = true,
            maxOutputTokens = MAX_OUTPUT_TOKENS,
            promptVersion = PROMPT_VERSION,
            privateInput = true,
        )

    private fun promptOf(evidence: IncidentEvidence): Map<String, Any> =
        mapOf(
            "alert" to OpsAlertPolicy.DEAD_LETTER_RULE_UID,
            "evidence" to
                evidence.items.map { mapOf("source" to it.source.name, "name" to it.name, "value" to it.value) },
            "pendingDeadLetters" to
                evidence.pendingDeadLetters.map {
                    mapOf("id" to it.id, "consumer" to it.consumerName, "errorType" to (it.errorType ?: ""))
                },
        )

    companion object {
        const val FEATURE: String = "ops-incident-analysis"
        private const val PROMPT_VERSION = "ops-incident-v1"
        private const val MAX_OUTPUT_TOKENS = 512
        private const val SYSTEM_PROMPT =
            "너는 IdolGlow 운영 장애 분석 보조다. 주어진 evidence 와 pendingDeadLetters 만 근거로 쓴다. " +
                "근거에 없는 내용은 추측하지 말고 모르면 모른다고 쓴다. " +
                "다시 처리할 실패 건 번호는 pendingDeadLetters 의 id 중에서만 1개 이상 10개 이하로 고른다. " +
                "재시작, 삭제, 설정 변경은 제안하지 않는다. " +
                "응답은 JSON 객체 하나만 쓴다: {\"cause\": \"한국어 원인 요약\", \"deadLetterIds\": [번호]}"
    }
}
