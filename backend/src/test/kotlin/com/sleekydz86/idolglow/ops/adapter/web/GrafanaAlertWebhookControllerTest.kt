package com.sleekydz86.idolglow.ops.adapter.web

import com.sleekydz86.idolglow.global.infrastructure.exception.GlobalExceptionAdvice
import com.sleekydz86.idolglow.ops.application.incident.GrafanaAlertParser
import com.sleekydz86.idolglow.ops.application.incident.OpsAlertWebhookAuthenticator
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentAnalysisLauncher
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentReceiveService
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentReceiveTxService
import com.sleekydz86.idolglow.ops.application.port.OpsRecoveryJobPort
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import tools.jackson.databind.ObjectMapper

@DisplayName("Grafana 경보 웹훅 인증·크기·허용 경보")
class GrafanaAlertWebhookControllerTest {
    private val txService = mockk<OpsIncidentReceiveTxService>(relaxed = true)
    private val launcher = mockk<OpsIncidentAnalysisLauncher>(relaxed = true)
    private val jobPort = mockk<OpsRecoveryJobPort>()

    @DisplayName("Authorization 이 없으면 401, 저장하지 않는다")
    @Test
    fun missingHeaderIsUnauthorized() {
        // given
        val mockMvc = mockMvc(SECRET)

        // when
        val result = mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("idolglow", RULE)))

        // then
        result.andExpect(status().isUnauthorized).andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
        verify(exactly = 0) { txService.create(any(), any()) }
    }

    @DisplayName("비밀값이 틀리면 401")
    @Test
    fun wrongSecretIsUnauthorized() {
        // given
        val mockMvc = mockMvc(SECRET)

        // when
        val result = mockMvc.perform(request("Bearer ${SECRET}x", body("idolglow", RULE)))

        // then
        result.andExpect(status().isUnauthorized)
        verify(exactly = 0) { txService.create(any(), any()) }
    }

    @DisplayName("서버 비밀값이 비었거나 31바이트면 맞는 값을 보내도 401")
    @Test
    fun weakServerSecretRejectsAll() {
        // given
        val short = "a".repeat(31)

        // when
        val empty = mockMvc("").perform(request("Bearer ", body("idolglow", RULE)))
        val tooShort = mockMvc(short).perform(request("Bearer $short", body("idolglow", RULE)))

        // then
        empty.andExpect(status().isUnauthorized)
        tooShort.andExpect(status().isUnauthorized)
        verify(exactly = 0) { txService.create(any(), any()) }
    }

    @DisplayName("다른 프로젝트·다른 규칙 경보는 200 으로 무시하고 저장하지 않는다")
    @Test
    fun otherAlertsAreIgnored() {
        // given
        val mockMvc = mockMvc(SECRET)

        // when
        val otherProject = mockMvc.perform(request("Bearer $SECRET", body("j_backend", RULE)))
        val otherRule = mockMvc.perform(request("Bearer $SECRET", body("idolglow", "idolglow-minio-down")))

        // then
        otherProject
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.ignored").value(1))
            .andExpect(jsonPath("$.accepted").value(0))
        otherRule.andExpect(status().isOk).andExpect(jsonPath("$.ignored").value(1))
        verify(exactly = 0) { txService.touch(any(), any()) }
        verify(exactly = 0) { txService.create(any(), any()) }
    }

    @DisplayName("본문은 64KiB 까지 받고 한 바이트라도 넘으면 413")
    @Test
    fun bodyLimit() {
        // given
        val mockMvc = mockMvc(SECRET)
        val base = """{"alerts":[],"pad":""}"""
        val exactly = base.replace("\"pad\":\"\"", "\"pad\":\"" + "a".repeat(LIMIT - base.length) + "\"")
        val over = exactly.replace("\"pad\":\"", "\"pad\":\"a")

        // when
        val accepted = mockMvc.perform(request("Bearer $SECRET", exactly))
        val rejected = mockMvc.perform(request("Bearer $SECRET", over))

        // then
        accepted.andExpect(status().isOk)
        rejected.andExpect(status().isContentTooLarge).andExpect(jsonPath("$.errorCode").value("CONTENT_TOO_LARGE"))
    }

    @DisplayName("JSON 이 아니면 400")
    @Test
    fun invalidJsonIsBadRequest() {
        // given
        val mockMvc = mockMvc(SECRET)

        // when
        val result = mockMvc.perform(request("Bearer $SECRET", "not json"))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
    }

    private fun mockMvc(secret: String): MockMvc {
        val receive = OpsIncidentReceiveService(GrafanaAlertParser(ObjectMapper()), txService, launcher, jobPort)
        return MockMvcBuilders
            .standaloneSetup(GrafanaAlertWebhookController(OpsAlertWebhookAuthenticator(secret), receive))
            .setControllerAdvice(GlobalExceptionAdvice())
            .build()
    }

    private fun request(
        authorization: String,
        content: String,
    ) = post(PATH).header("Authorization", authorization).contentType(MediaType.APPLICATION_JSON).content(content)

    private fun body(
        project: String,
        ruleUid: String,
    ): String =
        """{"status":"firing","alerts":[{"status":"firing","fingerprint":"abc123",""" +
            """"startsAt":"2026-12-22T04:17:20Z",""" +
            """"endsAt":"0001-01-01T00:00:00Z","labels":{"alertname":"경보",""" +
                """"project":"$project","rule_uid":"$ruleUid"}}]}"""

    companion object {
        private const val PATH = "/api/ops/alerts/grafana"
        private const val RULE = "idolglow-dead-letter-pending"
        private const val LIMIT = 64 * 1024
        private val SECRET = "s".repeat(32)
    }
}
