package com.sleekydz86.idolglow.payment.adapter.web

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.PaymentStatementXlsxWriter
import com.sleekydz86.idolglow.payment.application.ReservationPaymentService
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Base64

@DisplayName("나의 결제 거래명세서 엑셀 PostgreSQL")
class MyPaymentStatementApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var reservationPaymentService: ReservationPaymentService

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val objectMapper = ObjectMapper()

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    @DisplayName("보낸 순서대로 결제·부분 취소 줄을 쓰고 미완료는 빼며 합계는 결제 합에서 취소 합을 뺀다")
    fun writesRequestedPaymentsInOrder() {
        // given
        val owner = fixture.persistUser()
        val pending = pendingPayment(owner)
        val partial = paidPayment(owner)
        markPartialCancel(partial.id, BigDecimal("3000"))
        val paid = paidPayment(owner)

        // when
        val result = statement(owner, listOf(pending.id, partial.id, paid.id))

        // then
        val bytes = result.andExpect(status().isOk).andReturn().response.contentAsByteArray
        val sheet = sheetOf(bytes)
        val firstLine = sheet.getRow(PaymentStatementXlsxWriter.ITEMS_HEADER_ROW + 1)
        val secondLine = sheet.getRow(PaymentStatementXlsxWriter.ITEMS_HEADER_ROW + 2)
        val totalRow = sheet.getRow(PaymentStatementXlsxWriter.ITEMS_HEADER_ROW + 3)
        val vat = partial.amount.divide(BigDecimal.valueOf(11), 0, RoundingMode.DOWN)
        assertEquals(partial.amount.toDouble(), firstLine.getCell(UNIT_PRICE).numericCellValue)
        assertEquals((partial.amount - vat).toDouble(), firstLine.getCell(SUPPLY).numericCellValue)
        assertEquals(vat.toDouble(), firstLine.getCell(VAT).numericCellValue)
        assertTrue(fontOf(sheet, firstLine.getCell(UNIT_PRICE)).strikeout)
        assertTrue(fontOf(sheet, firstLine.getCell(SUPPLY)).strikeout)
        assertTrue(fontOf(sheet, firstLine.getCell(VAT)).strikeout)
        assertEquals("취소 ₩3,000", firstLine.getCell(REMARK).stringCellValue)
        assertTrue(fontOf(sheet, firstLine.getCell(REMARK)).bold)
        assertEquals(IndexedColors.RED.index, fontOf(sheet, firstLine.getCell(REMARK)).color)
        assertFalse(fontOf(sheet, secondLine.getCell(UNIT_PRICE)).strikeout)
        assertEquals("", secondLine.getCell(REMARK).stringCellValue)
        assertEquals("총계", totalRow.getCell(0).stringCellValue)
        assertEquals(2.0, totalRow.getCell(1).numericCellValue)
        val gross = partial.amount + paid.amount
        assertEquals(gross.toDouble(), totalRow.getCell(UNIT_PRICE).numericCellValue)
        val band = sheet.getRow(PaymentStatementXlsxWriter.TOTAL_BAND_ROW)
        assertEquals((gross - BigDecimal("3000")).toDouble(), band.getCell(REMARK).numericCellValue)
        assertEquals("거래명세서", sheet.getRow(0).getCell(0).stringCellValue)
        assertEquals("IDOL GLOW", sheet.getRow(0).getCell(VAT).stringCellValue)
        val orderNumber = sheet.getRow(PaymentStatementXlsxWriter.CUSTOMER_ROW + 1).getCell(1)
        assertEquals("${partial.id} 외 1건", orderNumber.stringCellValue)
    }

    @Test
    @DisplayName("공급자 칸은 칸 이름만 있고 값은 비어 있다")
    fun supplierValuesAreBlank() {
        // given
        val owner = fixture.persistUser()
        val payment = paidPayment(owner)

        // when
        val result = statement(owner, listOf(payment.id))

        // then
        val sheet = sheetOf(result.andExpect(status().isOk).andReturn().response.contentAsByteArray)
        val registration = sheet.getRow(PaymentStatementXlsxWriter.CUSTOMER_ROW + 1)
        val storeRow = sheet.getRow(PaymentStatementXlsxWriter.CUSTOMER_ROW + 2)
        assertEquals("등록번호", registration.getCell(2).stringCellValue)
        assertEquals("", registration.getCell(3).stringCellValue)
        assertEquals("상호", storeRow.getCell(2).stringCellValue)
        assertEquals("", storeRow.getCell(3).stringCellValue)
        assertEquals("대표자", storeRow.getCell(4).stringCellValue)
        assertEquals("", storeRow.getCell(5).stringCellValue)
    }

    @Test
    @DisplayName("다른 회원의 결제가 하나라도 섞이면 404 STATEMENT_PAYMENT_NOT_FOUND 다")
    fun otherMembersPaymentIsRejected() {
        // given
        val owner = fixture.persistUser()
        val mine = paidPayment(owner)
        val others = paidPayment(fixture.persistUser())

        // when
        val result = statement(owner, listOf(mine.id, others.id))

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("STATEMENT_PAYMENT_NOT_FOUND"))
    }

    @Test
    @DisplayName("미완료 결제만 있으면 404 STATEMENT_EMPTY 다")
    fun onlyPendingIsEmpty() {
        // given
        val owner = fixture.persistUser()
        val pending = pendingPayment(owner)

        // when
        val result = statement(owner, listOf(pending.id))

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("STATEMENT_EMPTY"))
    }

    @Test
    @DisplayName("결제 ID 는 20개까지 받고 21개면 400 STATEMENT_INVALID_SELECTION 이다")
    fun acceptsUpToTwentyIds() {
        // given
        val owner = fixture.persistUser()
        val twenty = (1L..20L).map { Long.MAX_VALUE - it }
        val twentyOne = (1L..21L).map { Long.MAX_VALUE - it }

        // when
        val atLimit = statement(owner, twenty)
        val overLimit = statement(owner, twentyOne)

        // then
        atLimit.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("STATEMENT_PAYMENT_NOT_FOUND"))
        overLimit
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("STATEMENT_INVALID_SELECTION"))
    }

    @Test
    @DisplayName("결제 ID 가 비어 있으면 400 STATEMENT_INVALID_SELECTION 이다")
    fun emptyIdsAreRejected() {
        // given
        val owner = fixture.persistUser()

        // when
        val result =
            mockMvc.perform(
                get("/mypage/payments/statement.xlsx")
                    .param("paymentIds", "")
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner)),
            )

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("STATEMENT_INVALID_SELECTION"))
    }

    @Test
    @DisplayName("비로그인은 401 이다")
    fun anonymousIsRejected() {
        // given
        val payment = paidPayment(fixture.persistUser())

        // when
        val result = mockMvc.perform(get("/mypage/payments/statement.xlsx").param("paymentIds", payment.id.toString()))

        // then
        result.andExpect(status().isUnauthorized)
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "ko-KR, 거래명세서",
        "'en-US,en;q=0.9', Transaction Statement",
        "ja, 取引明細書",
        "zh-CN, 交易明细单",
        "fr-FR, 거래명세서",
    )
    @DisplayName("제목은 Accept-Language 첫 언어를 따르고 지원하지 않는 언어는 한국어다")
    fun titleFollowsAcceptLanguage(
        acceptLanguage: String,
        expectedTitle: String,
    ) {
        // given
        val owner = fixture.persistUser()
        val payment = paidPayment(owner)

        // when
        val result =
            mockMvc.perform(
                get("/mypage/payments/statement.xlsx")
                    .param("paymentIds", payment.id.toString())
                    .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                    .header(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage),
            )

        // then
        val bytes = result.andExpect(status().isOk).andReturn().response.contentAsByteArray
        assertEquals(expectedTitle, sheetOf(bytes).getRow(0).getCell(0).stringCellValue)
    }

    @Test
    @DisplayName("GraphQL 은 본인 결제의 엑셀을 Base64 로 주고 남의 결제·비로그인은 거절한다")
    fun graphQlFollowsSameRules() {
        // given
        val owner = fixture.persistUser()
        val payment = paidPayment(owner)
        val query =
            "{ myPaymentStatementXlsx(paymentIds: [\"${payment.id}\"], lang: \"en\") { fileName contentType base64 } }"

        // when
        val mine = graphql(query, owner)
        val others = graphql(query, fixture.persistUser())
        val anonymous = graphql(query, null)

        // then
        val body = objectMapper.readTree(mine.andReturn().response.contentAsString)
        val base64 = body.path("data").path("myPaymentStatementXlsx").path("base64").asString()
        val decoded = sheetOf(Base64.getDecoder().decode(base64))
        assertEquals("Transaction Statement", decoded.getRow(0).getCell(0).stringCellValue)
        others.andExpect(jsonPath("$.data").doesNotExist()).andExpect(jsonPath("$.errors").isNotEmpty)
        anonymous.andExpect(jsonPath("$.data").doesNotExist()).andExpect(jsonPath("$.errors").isNotEmpty)
    }

    private fun statement(
        user: User,
        paymentIds: List<Long>,
    ): ResultActions =
        mockMvc.perform(
            get("/mypage/payments/statement.xlsx")
                .param("paymentIds", *paymentIds.map(Long::toString).toTypedArray())
                .header(HttpHeaders.AUTHORIZATION, bearer(user)),
        )

    private fun pendingPayment(owner: User): CreatedPayment {
        val created = fixture.createReservation(owner.id, fixture.persistOpenSlot())
        return CreatedPayment(created.payment.paymentId, amountOf(created.payment.paymentId))
    }

    private fun paidPayment(owner: User): CreatedPayment {
        val created = fixture.createReservation(owner.id, fixture.persistOpenSlot())
        reservationPaymentService.handlePaymentSucceeded(created.payment.paymentReference)
        return CreatedPayment(created.payment.paymentId, amountOf(created.payment.paymentId))
    }

    private fun markPartialCancel(
        paymentId: Long,
        cancelAmount: BigDecimal,
    ) {
        jdbcTemplate.update(
            "update payments set status = 'PARTIAL_CANCELED', cancel_amount = ? where id = ?",
            cancelAmount,
            paymentId,
        )
    }

    private fun amountOf(paymentId: Long): BigDecimal =
        requireNotNull(
            jdbcTemplate.queryForObject("select amount from payments where id = ?", BigDecimal::class.java, paymentId),
        )

    private fun sheetOf(bytes: ByteArray): XSSFSheet =
        XSSFWorkbook(ByteArrayInputStream(bytes)).getSheet(PaymentStatementXlsxWriter.SHEET_NAME)

    private fun fontOf(
        sheet: XSSFSheet,
        cell: Cell,
    ) = sheet.workbook.getFontAt(cell.cellStyle.fontIndex)

    private fun graphql(
        query: String,
        user: User?,
    ): ResultActions {
        val request =
            post("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("query" to query)))
        user?.let { request.header(HttpHeaders.AUTHORIZATION, bearer(it)) }
        val result = mockMvc.perform(request)
        val mvcResult = result.andReturn()
        return if (mvcResult.request.isAsyncStarted) mockMvc.perform(asyncDispatch(mvcResult)) else result
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private companion object {
        const val UNIT_PRICE = PaymentStatementXlsxWriter.COL_UNIT_PRICE
        const val SUPPLY = PaymentStatementXlsxWriter.COL_SUPPLY
        const val VAT = PaymentStatementXlsxWriter.COL_VAT
        const val REMARK = PaymentStatementXlsxWriter.COL_REMARK
    }

    private data class CreatedPayment(
        val id: Long,
        val amount: BigDecimal,
    )
}
