package com.sleekydz86.idolglow.payment.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "관리자 빌링 제어 사유. 앞뒤 공백을 뺀 1~200자")
data class AdminBillingReasonRequest(
    @field:Schema(description = "관리자 사유", example = "고객 문의로 환불")
    val reason: String? = null,
)

@Schema(description = "관리자 이용권 변경 요청. 금액은 미리보기 응답 값을 그대로 보낸다")
data class AdminBillingPlanChangeRequest(
    @field:Schema(description = "바꿀 이용 기간 개월 수. 3, 6, 12", example = "6")
    val cycleMonths: Int,
    @field:Schema(description = "미리보기의 카드 결제 금액", example = "12000")
    val expectedCardAmount: Long,
    @field:Schema(description = "미리보기의 적립 예정 금액", example = "0")
    val expectedCreditAdded: Long,
    @field:Schema(description = "관리자 사유", example = "고객 요청으로 6개월로 변경")
    val reason: String? = null,
)

@Schema(description = "관리자 실패 회차 재결제 요청")
data class AdminBillingRetryRequest(
    @field:Schema(description = "대상 회원의 사용 가능한 카드 번호", example = "3")
    val methodId: Long,
    @field:Schema(description = "관리자 사유", example = "카드 교체 후 재결제")
    val reason: String? = null,
)
