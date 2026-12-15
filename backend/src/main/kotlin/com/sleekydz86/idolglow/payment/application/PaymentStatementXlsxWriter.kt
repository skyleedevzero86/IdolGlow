package com.sleekydz86.idolglow.payment.application

import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.usermodel.XSSFRichTextString
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.springframework.stereotype.Component
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.time.LocalDate

data class PaymentStatementLine(
    val paymentId: Long,
    val productName: String,
    val amount: BigDecimal,
    val cancelAmount: BigDecimal,
    val approvedOn: LocalDate?,
) {
    val canceled: Boolean get() = cancelAmount.signum() > 0
    val vat: BigDecimal get() = amount.divide(VAT_DIVISOR, 0, RoundingMode.DOWN)
    val supplyAmount: BigDecimal get() = amount - vat

    private companion object {
        val VAT_DIVISOR: BigDecimal = BigDecimal.valueOf(11)
    }
}

data class PaymentStatementRequest(
    val recipientName: String,
    val issuedOn: LocalDate,
    val lines: List<PaymentStatementLine>,
    val texts: PaymentStatementTexts,
)

@Component
class PaymentStatementXlsxWriter {
    fun write(request: PaymentStatementRequest): ByteArray =
        XSSFWorkbook().use { workbook ->
            val sheet: Sheet = workbook.createSheet(SHEET_NAME)
            sheet.isDisplayGridlines = false
            val styles = PaymentStatementStyles(workbook)
            writeTitle(sheet, styles, request.texts)
            writeCustomer(sheet, styles, request)
            writeSupplier(sheet, styles, request.texts)
            writeTotalBand(sheet, styles, request)
            val totalRow = writeItems(sheet, styles, request)
            writeFooter(sheet, styles, request.texts, totalRow + FOOTER_GAP)
            COLUMN_WIDTHS.forEachIndexed { index, width -> sheet.setColumnWidth(index, width) }
            ByteArrayOutputStream().use { out ->
                workbook.write(out)
                out.toByteArray()
            }
        }

    private fun writeTitle(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        texts: PaymentStatementTexts,
    ) {
        val row = sheet.createRow(TITLE_ROW)
        row.heightInPoints = TITLE_HEIGHT
        for (column in 0 until COLUMN_COUNT) row.styled(column, styles.titleRule)
        row.text(COL_ITEM, texts.title, styles.title)
        val logo = XSSFRichTextString("$LOGO_IDOL $LOGO_GLOW")
        logo.applyFont(0, LOGO_IDOL.length, styles.logoIdolFont)
        logo.applyFont(LOGO_IDOL.length + 1, LOGO_IDOL.length + 1 + LOGO_GLOW.length, styles.logoGlowFont)
        row.getCell(COL_VAT).apply {
            setCellValue(logo)
            cellStyle = styles.logo
        }
        sheet.addMergedRegion(CellRangeAddress(TITLE_ROW, TITLE_ROW, COL_VAT, COL_REMARK))
    }

    private fun writeCustomer(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        request: PaymentStatementRequest,
    ) {
        val texts = request.texts
        sheet.rowAt(CUSTOMER_ROW).apply {
            heightInPoints = CUSTOMER_HEIGHT
            text(COL_ITEM, texts.recipientFormat.format(request.recipientName), styles.recipient)
            styled(COL_QUANTITY, styles.recipient)
        }
        sheet.rowAt(CUSTOMER_ROW + 1).apply {
            text(COL_ITEM, texts.orderNumber, styles.leftLabel)
            text(COL_QUANTITY, statementOrderNumber(request.lines, texts), styles.leftValue)
        }
        sheet.rowAt(CUSTOMER_ROW + 2).apply {
            text(COL_ITEM, texts.transactionDate, styles.leftLabel)
            text(COL_QUANTITY, statementTransactionDate(request).toString(), styles.leftValue)
        }
        sheet.rowAt(CUSTOMER_ROW + SUPPLY_STATEMENT_OFFSET).text(COL_ITEM, texts.supplyStatement, styles.plain)
    }

    private fun writeSupplier(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        texts: PaymentStatementTexts,
    ) {
        val head = sheet.rowAt(CUSTOMER_ROW)
        for (column in SUPPLIER_FIRST_COL..COL_REMARK) head.styled(column, styles.supplierHead)
        head.getCell(SUPPLIER_FIRST_COL).setCellValue(texts.supplier)
        sheet.addMergedRegion(CellRangeAddress(CUSTOMER_ROW, CUSTOMER_ROW, SUPPLIER_FIRST_COL, COL_REMARK))
        val labelRows =
            listOf(
                listOf(texts.registrationNumber),
                listOf(texts.storeName, texts.ceo),
                listOf(texts.businessType, texts.businessItem),
                listOf(texts.address),
                listOf(texts.contact),
            )
        labelRows.forEachIndexed { offset, labels ->
            writeSupplierRow(sheet, styles, CUSTOMER_ROW + 1 + offset, labels)
        }
    }

    private fun writeSupplierRow(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        rowIndex: Int,
        labels: List<String>,
    ) {
        val row = sheet.rowAt(rowIndex)
        row.heightInPoints = ROW_HEIGHT
        for (column in SUPPLIER_FIRST_COL..COL_REMARK) row.styled(column, styles.supplierValue)
        row.text(SUPPLIER_FIRST_COL, labels[0], styles.supplierLabel)
        if (labels.size == 1) {
            sheet.addMergedRegion(CellRangeAddress(rowIndex, rowIndex, SUPPLIER_FIRST_COL + 1, COL_REMARK))
            return
        }
        row.text(SUPPLIER_FIRST_COL + 2, labels[1], styles.supplierLabel)
    }

    private fun writeTotalBand(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        request: PaymentStatementRequest,
    ) {
        val row = sheet.createRow(TOTAL_BAND_ROW)
        row.heightInPoints = BAND_HEIGHT
        for (column in 0 until COLUMN_COUNT) row.styled(column, styles.band)
        row.getCell(COL_ITEM).setCellValue("${request.texts.totalBand} ${request.texts.totalBandNote}")
        row.getCell(COL_REMARK).apply {
            setCellValue(netTotal(request.lines).toDouble())
            cellStyle = styles.bandAmount
        }
    }

    private fun writeItems(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        request: PaymentStatementRequest,
    ): Int {
        val texts = request.texts
        val header = sheet.createRow(ITEMS_HEADER_ROW)
        header.heightInPoints = ROW_HEIGHT
        listOf(texts.itemName, texts.quantity, texts.unitPrice, texts.supplyAmount, texts.vat, texts.remark)
            .forEachIndexed { index, label -> header.text(index, label, styles.header) }
        request.lines.forEachIndexed { offset, line ->
            writeLine(sheet.createRow(ITEMS_HEADER_ROW + 1 + offset), styles, line, texts)
        }
        val totalRowIndex = ITEMS_HEADER_ROW + 1 + request.lines.size
        writeGrandTotal(sheet.createRow(totalRowIndex), styles, request)
        return totalRowIndex
    }

    private fun writeLine(
        row: Row,
        styles: PaymentStatementStyles,
        line: PaymentStatementLine,
        texts: PaymentStatementTexts,
    ) {
        row.heightInPoints = ITEM_HEIGHT
        val moneyStyle = if (line.canceled) styles.struckMoney else styles.money
        row.text(COL_ITEM, line.productName, styles.item)
        row.number(COL_QUANTITY, 1.0, styles.number)
        row.number(COL_UNIT_PRICE, line.amount.toDouble(), moneyStyle)
        row.number(COL_SUPPLY, line.supplyAmount.toDouble(), moneyStyle)
        row.number(COL_VAT, line.vat.toDouble(), moneyStyle)
        val remark = if (line.canceled) "${texts.canceledPrefix} ${won(line.cancelAmount)}" else ""
        row.text(COL_REMARK, remark, if (line.canceled) styles.canceledRemark else styles.remark)
    }

    private fun writeGrandTotal(
        row: Row,
        styles: PaymentStatementStyles,
        request: PaymentStatementRequest,
    ) {
        val lines = request.lines
        val canceledTotal = sum(lines) { it.cancelAmount }
        row.heightInPoints = ROW_HEIGHT
        row.text(COL_ITEM, request.texts.grandTotal, styles.totalLabel)
        row.number(COL_QUANTITY, lines.size.toDouble(), styles.totalNumber)
        row.number(COL_UNIT_PRICE, grossTotal(lines).toDouble(), styles.totalMoney)
        row.number(COL_SUPPLY, sum(lines) { it.supplyAmount }.toDouble(), styles.totalMoney)
        row.number(COL_VAT, sum(lines) { it.vat }.toDouble(), styles.totalMoney)
        val remark = if (canceledTotal.signum() > 0) "${request.texts.canceledPrefix} ${won(canceledTotal)}" else ""
        row.text(COL_REMARK, remark, styles.totalCanceled)
    }

    private fun writeFooter(
        sheet: Sheet,
        styles: PaymentStatementStyles,
        texts: PaymentStatementTexts,
        rowIndex: Int,
    ) {
        val row = sheet.createRow(rowIndex)
        row.heightInPoints = ROW_HEIGHT
        for (column in 0 until COLUMN_COUNT) row.styled(column, styles.footer)
        row.getCell(COL_ITEM).setCellValue(texts.footer)
        sheet.addMergedRegion(CellRangeAddress(rowIndex, rowIndex, COL_ITEM, COL_REMARK))
    }

    companion object {
        const val SHEET_NAME = "statement"
        const val TITLE_ROW = 0
        const val CUSTOMER_ROW = 2
        const val TOTAL_BAND_ROW = 9
        const val ITEMS_HEADER_ROW = 11
        const val COLUMN_COUNT = 6
        const val COL_ITEM = 0
        const val COL_QUANTITY = 1
        const val COL_UNIT_PRICE = 2
        const val COL_SUPPLY = 3
        const val COL_VAT = 4
        const val COL_REMARK = 5
        const val LOGO_IDOL = "IDOL"
        const val LOGO_GLOW = "GLOW"
        private const val SUPPLIER_FIRST_COL = 2
        private const val SUPPLY_STATEMENT_OFFSET = 4
        private const val FOOTER_GAP = 2
        private const val TITLE_HEIGHT = 36f
        private const val CUSTOMER_HEIGHT = 24f
        private const val BAND_HEIGHT = 30f
        private const val ROW_HEIGHT = 22f
        private const val ITEM_HEIGHT = 32f
        private val COLUMN_WIDTHS = listOf(11_500, 5_200, 3_800, 3_800, 3_400, 4_600)

        fun grossTotal(lines: List<PaymentStatementLine>): BigDecimal = sum(lines) { it.amount }

        fun netTotal(lines: List<PaymentStatementLine>): BigDecimal = grossTotal(lines) - sum(lines) { it.cancelAmount }

        private fun sum(
            lines: List<PaymentStatementLine>,
            selector: (PaymentStatementLine) -> BigDecimal,
        ): BigDecimal = lines.fold(BigDecimal.ZERO) { acc, line -> acc + selector(line) }

        private fun won(value: BigDecimal): String = "₩" + DecimalFormat("#,##0").format(value)
    }
}
