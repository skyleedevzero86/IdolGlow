package com.sleekydz86.idolglow.payment.application

import java.time.LocalDate
import java.time.format.DateTimeFormatter

object PaymentStatementFileName {
    const val XLSX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun today(): String = "idolglow-statement-${LocalDate.now().format(DATE)}.xlsx"
}
