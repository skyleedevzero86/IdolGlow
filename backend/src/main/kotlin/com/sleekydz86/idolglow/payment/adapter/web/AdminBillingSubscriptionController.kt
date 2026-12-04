package com.sleekydz86.idolglow.payment.adapter.web

import com.sleekydz86.idolglow.global.support.OffsetPageResult
import com.sleekydz86.idolglow.payment.adapter.web.request.AdminBillingPlanChangeRequest
import com.sleekydz86.idolglow.payment.adapter.web.request.AdminBillingReasonRequest
import com.sleekydz86.idolglow.payment.adapter.web.request.AdminBillingRetryRequest
import com.sleekydz86.idolglow.payment.application.AdminBillingControlService
import com.sleekydz86.idolglow.payment.application.AdminBillingQueryService
import com.sleekydz86.idolglow.payment.application.AdminPlanChangeCommand
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingActionResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingReceiptResponse
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionDetail
import com.sleekydz86.idolglow.payment.application.dto.AdminBillingSubscriptionRow
import com.sleekydz86.idolglow.payment.application.dto.PlanChangePreviewResponse
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 Glow Pass 구독", description = "관리자 Glow Pass 구독 조회·제어 API")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/admin/billing/subscriptions")
@PreAuthorize("hasRole('ADMIN')")
class AdminBillingSubscriptionController(
    private val adminBillingQueryService: AdminBillingQueryService,
    private val adminBillingControlService: AdminBillingControlService,
) {
    @Operation(
        summary = "Glow Pass 구독 목록",
        description = "상태와 회원 별명·이메일 검색어로 거른다. 최신 구독이 먼저 온다.",
    )
    @GetMapping
    fun list(
        @RequestParam(required = false) status: TossBillingSubscriptionStatus?,
        @RequestParam(required = false) keyword: String?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): ResponseEntity<OffsetPageResult<AdminBillingSubscriptionRow>> =
        ResponseEntity.ok(adminBillingQueryService.list(status, keyword, page, size))

    @Operation(summary = "Glow Pass 구독 상세", description = "회차 결제, 이용권 변경, 등록 카드 끝 4자리를 함께 준다.")
    @GetMapping("/{subscriptionId}")
    fun detail(
        @PathVariable subscriptionId: Long,
    ): ResponseEntity<AdminBillingSubscriptionDetail> =
        ResponseEntity.ok(adminBillingQueryService.detail(subscriptionId))

    @Operation(summary = "Glow Pass 회차 영수증 주소", description = "토스 매출전표 주소를 준다. 화면이 새 창으로 연다.")
    @GetMapping("/{subscriptionId}/charges/{chargeId}/receipt")
    fun receipt(
        @PathVariable subscriptionId: Long,
        @PathVariable chargeId: Long,
    ): ResponseEntity<AdminBillingReceiptResponse> =
        ResponseEntity.ok(adminBillingQueryService.receipt(subscriptionId, chargeId))

    @Operation(summary = "회차 결제 취소·환불", description = "결제일로부터 14일 안의 완료 회차만. 성공하면 구독이 바로 끝난다.")
    @PostMapping("/{subscriptionId}/charges/{chargeId}/cancel")
    fun cancelCharge(
        @PathVariable subscriptionId: Long,
        @PathVariable chargeId: Long,
        @RequestBody request: AdminBillingReasonRequest,
    ): ResponseEntity<AdminBillingActionResponse> =
        ResponseEntity.ok(adminBillingControlService.cancelCharge(subscriptionId, chargeId, request.reason))

    @Operation(summary = "구독 해지 예약", description = "이용 중·일시정지 구독만. 이미 낸 기간은 끝까지 쓴다.")
    @PostMapping("/{subscriptionId}/cancel")
    fun scheduleCancel(
        @PathVariable subscriptionId: Long,
        @RequestBody request: AdminBillingReasonRequest,
    ): ResponseEntity<AdminBillingActionResponse> =
        ResponseEntity.ok(adminBillingControlService.scheduleCancel(subscriptionId, request.reason))

    @Operation(summary = "구독 해지 철회", description = "종료 전의 해지 예약 구독만.")
    @PostMapping("/{subscriptionId}/withdraw-cancel")
    fun withdrawCancel(
        @PathVariable subscriptionId: Long,
        @RequestBody request: AdminBillingReasonRequest,
    ): ResponseEntity<AdminBillingActionResponse> =
        ResponseEntity.ok(adminBillingControlService.withdrawCancel(subscriptionId, request.reason))

    @Operation(summary = "이용권 변경 미리보기", description = "회원 이용권 변경과 같은 계산이다.")
    @GetMapping("/{subscriptionId}/plan-change/preview")
    fun previewPlanChange(
        @PathVariable subscriptionId: Long,
        @RequestParam cycleMonths: Int,
    ): ResponseEntity<PlanChangePreviewResponse> =
        ResponseEntity.ok(adminBillingControlService.previewPlanChange(subscriptionId, cycleMonths))

    @Operation(summary = "이용권 변경", description = "올리면 회원 카드로 차액 결제, 내리면 적립금. 미리보기 금액과 다르면 거절한다.")
    @PostMapping("/{subscriptionId}/plan-change")
    fun changePlan(
        @PathVariable subscriptionId: Long,
        @RequestBody request: AdminBillingPlanChangeRequest,
    ): ResponseEntity<AdminBillingActionResponse> =
        ResponseEntity.ok(
            adminBillingControlService.changePlan(
                subscriptionId,
                AdminPlanChangeCommand(
                    request.cycleMonths,
                    request.expectedCardAmount,
                    request.expectedCreditAdded,
                    request.reason,
                ),
            ),
        )

    @Operation(summary = "실패 회차 다시 결제", description = "실패 회차를 회원의 사용 가능한 카드로 다시 결제한다.")
    @PostMapping("/{subscriptionId}/charges/{chargeId}/retry")
    fun retryCharge(
        @PathVariable subscriptionId: Long,
        @PathVariable chargeId: Long,
        @RequestBody request: AdminBillingRetryRequest,
    ): ResponseEntity<AdminBillingActionResponse> =
        ResponseEntity.ok(
            adminBillingControlService.retryCharge(subscriptionId, chargeId, request.methodId, request.reason),
        )
}
