package com.sleekydz86.idolglow.mypage.adapter.web

import com.sleekydz86.idolglow.global.adapter.resolver.LoginUser
import com.sleekydz86.idolglow.payment.adapter.web.request.CancelPaymentRequest
import com.sleekydz86.idolglow.payment.application.MyPagePaymentService
import com.sleekydz86.idolglow.payment.application.PaymentStatementFileName
import com.sleekydz86.idolglow.payment.application.dto.MyPagePaymentSummaryResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.core.io.ByteArrayResource
import org.springframework.core.io.Resource
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "마이페이지 결제", description = "내 결제 조회·취소·영수증 API (/mypage/payments)")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/mypage/payments")
class MyPagePaymentController(
    private val myPagePaymentService: MyPagePaymentService,
) {
    @Operation(summary = "내 결제 목록 조회")
    @GetMapping
    fun list(
        @LoginUser userId: Long,
    ): ResponseEntity<List<MyPagePaymentSummaryResponse>> = ResponseEntity.ok(myPagePaymentService.findPayments(userId))

    @Operation(summary = "내 결제 상세 조회")
    @GetMapping("/{paymentId}")
    fun detail(
        @LoginUser userId: Long,
        @PathVariable paymentId: Long,
    ): ResponseEntity<MyPagePaymentSummaryResponse> =
        ResponseEntity.ok(myPagePaymentService.findPayment(userId, paymentId))

    @Operation(summary = "내 결제 취소")
    @PostMapping("/{paymentId}/cancel")
    fun cancel(
        @LoginUser userId: Long,
        @PathVariable paymentId: Long,
        @RequestBody(required = false) request: CancelPaymentRequest?,
    ): ResponseEntity<MyPagePaymentSummaryResponse> =
        ResponseEntity.ok(myPagePaymentService.cancelPayment(userId, paymentId, request?.reason))

    @Operation(summary = "내 결제 거래명세서 엑셀 다운로드", description = "화면 페이지에 보이는 결제 ID 를 1~20건 받아 거래명세서를 만든다.")
    @GetMapping("/statement.xlsx")
    fun statement(
        @LoginUser userId: Long,
        @RequestParam paymentIds: List<Long>,
        @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) acceptLanguage: String?,
    ): ResponseEntity<Resource> {
        val bytes = myPagePaymentService.exportStatementXlsx(userId, paymentIds, acceptLanguage)
        return ResponseEntity
            .ok()
            .contentType(MediaType.parseMediaType(PaymentStatementFileName.XLSX_CONTENT_TYPE))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=${PaymentStatementFileName.today()}")
            .body(ByteArrayResource(bytes))
    }

    @Operation(summary = "내 영수증 PDF 다운로드")
    @GetMapping("/{paymentId}/receipt.pdf")
    fun receipt(
        @LoginUser userId: Long,
        @PathVariable paymentId: Long,
    ): ResponseEntity<Resource> {
        val bytes = myPagePaymentService.renderReceiptPdf(userId, paymentId)
        return ResponseEntity
            .ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=my-payment-$paymentId-receipt.pdf")
            .body(ByteArrayResource(bytes))
    }
}
