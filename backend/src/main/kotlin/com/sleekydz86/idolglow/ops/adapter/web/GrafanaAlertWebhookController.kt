package com.sleekydz86.idolglow.ops.adapter.web

import com.sleekydz86.idolglow.ops.application.incident.GrafanaAlertReceipt
import com.sleekydz86.idolglow.ops.application.incident.OpsAlertWebhookAuthenticator
import com.sleekydz86.idolglow.ops.application.incident.OpsIncidentReceiveService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@Tag(name = "운영 경보 수신", description = "Grafana 운영 경보 웹훅")
@RestController
@RequestMapping("/api/ops/alerts")
class GrafanaAlertWebhookController(
    private val authenticator: OpsAlertWebhookAuthenticator,
    private val receiveService: OpsIncidentReceiveService,
) {
    @Operation(summary = "Grafana 경보 받기", description = "공유 비밀값 Bearer 로 확인한다. IdolGlow 허용 경보만 장애 기록으로 남긴다.")
    @PostMapping("/grafana")
    fun receive(request: HttpServletRequest): ResponseEntity<GrafanaAlertReceipt> {
        authenticator.verify(request.getHeader(HttpHeaders.AUTHORIZATION))
        return ResponseEntity.ok(receiveService.receive(bodyOf(request)))
    }

    private fun bodyOf(request: HttpServletRequest): ByteArray {
        if (request.contentLengthLong > MAX_BODY_BYTES) throw tooLarge()
        val body = request.inputStream.readNBytes(MAX_BODY_BYTES + 1)
        if (body.size > MAX_BODY_BYTES) throw tooLarge()
        return body
    }

    private fun tooLarge(): ResponseStatusException =
        ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "경보 본문은 64KiB 까지 받습니다.")

    companion object {
        const val MAX_BODY_BYTES: Int = 64 * 1024
    }
}
