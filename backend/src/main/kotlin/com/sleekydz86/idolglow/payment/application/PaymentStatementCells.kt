package com.sleekydz86.idolglow.payment.application

import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import java.time.LocalDate

internal fun Sheet.rowAt(index: Int): Row = getRow(index) ?: createRow(index)

internal fun Row.styled(
    index: Int,
    style: CellStyle,
) {
    (getCell(index) ?: createCell(index)).cellStyle = style
}

internal fun Row.text(
    index: Int,
    value: String,
    style: CellStyle,
) {
    (getCell(index) ?: createCell(index)).apply {
        setCellValue(value)
        cellStyle = style
    }
}

internal fun Row.number(
    index: Int,
    value: Double,
    style: CellStyle,
) {
    (getCell(index) ?: createCell(index)).apply {
        setCellValue(value)
        cellStyle = style
    }
}

internal fun statementOrderNumber(
    lines: List<PaymentStatementLine>,
    texts: PaymentStatementTexts,
): String {
    val first = lines.first().paymentId.toString()
    return if (lines.size == 1) first else texts.moreFormat.format(first, lines.size - 1)
}

internal fun statementTransactionDate(request: PaymentStatementRequest): LocalDate =
    request.lines.mapNotNull { it.approvedOn }.maxOrNull() ?: request.issuedOn
