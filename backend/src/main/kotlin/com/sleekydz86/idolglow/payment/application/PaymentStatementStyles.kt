package com.sleekydz86.idolglow.payment.application

import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.xssf.usermodel.XSSFColor
import org.apache.poi.xssf.usermodel.XSSFFont
import org.apache.poi.xssf.usermodel.XSSFWorkbook

class PaymentStatementStyles(
    private val workbook: XSSFWorkbook,
) {
    private val moneyFormat = workbook.createDataFormat().getFormat(MONEY_FORMAT)
    private val boldFont = font { bold = true }
    private val mutedFont = font { setColor(rgb(MUTED_RGB)) }
    private val struckFont = font { strikeout = true }
    private val redBoldFont = font { bold = true; color = IndexedColors.RED.index }
    private val whiteBoldFont = font { bold = true; color = IndexedColors.WHITE.index; fontHeightInPoints = BAND_SIZE }

    val logoIdolFont: XSSFFont = font { bold = true; fontHeightInPoints = LOGO_SIZE; setColor(rgb(INK_RGB)) }
    val logoGlowFont: XSSFFont = font { bold = true; fontHeightInPoints = LOGO_SIZE; setColor(rgb(ACCENT_RGB)) }

    val title: CellStyle = style { setFont(font { bold = true; fontHeightInPoints = TITLE_SIZE }); bottomRule() }
    val titleRule: CellStyle = style { bottomRule() }
    val logo: CellStyle = style { alignment = HorizontalAlignment.RIGHT; bottomRule() }
    val recipient: CellStyle = style { setFont(font { fontHeightInPoints = RECIPIENT_SIZE }); bottomLine() }
    val leftLabel: CellStyle = style { setFont(mutedFont); bottomLine() }
    val leftValue: CellStyle = style { alignment = HorizontalAlignment.RIGHT; bottomLine() }
    val plain: CellStyle = style { }
    val supplierHead: CellStyle = style { boxed(); filled(); setFont(boldFont) }
    val supplierLabel: CellStyle = style { boxed(); filled(); setFont(boldFont) }
    val supplierValue: CellStyle = style { boxed() }
    val band: CellStyle = style { dark(); setFont(whiteBoldFont); verticalAlignment = VerticalAlignment.CENTER }
    val bandAmount: CellStyle =
        style {
            dark()
            setFont(whiteBoldFont)
            dataFormat = moneyFormat
            alignment = HorizontalAlignment.RIGHT
            verticalAlignment = VerticalAlignment.CENTER
        }
    val header: CellStyle = style { boxed(); filled(); setFont(boldFont); alignment = HorizontalAlignment.CENTER }
    val item: CellStyle = style { boxed(); wrapText = true; verticalAlignment = VerticalAlignment.CENTER }
    val number: CellStyle = style { boxed(); alignment = HorizontalAlignment.RIGHT }
    val money: CellStyle = style { boxed(); dataFormat = moneyFormat }
    val struckMoney: CellStyle = style { boxed(); dataFormat = moneyFormat; setFont(struckFont) }
    val remark: CellStyle = style { boxed(); alignment = HorizontalAlignment.CENTER }
    val canceledRemark: CellStyle = style { boxed(); alignment = HorizontalAlignment.CENTER; setFont(redBoldFont) }
    val totalLabel: CellStyle = style { boxed(); filled(); setFont(boldFont) }
    val totalNumber: CellStyle = style { boxed(); filled(); setFont(boldFont); alignment = HorizontalAlignment.RIGHT }
    val totalMoney: CellStyle = style { boxed(); filled(); setFont(boldFont); dataFormat = moneyFormat }
    val totalCanceled: CellStyle =
        style { boxed(); filled(); setFont(redBoldFont); alignment = HorizontalAlignment.CENTER }
    val footer: CellStyle = style { setFont(mutedFont); alignment = HorizontalAlignment.CENTER; topLine() }

    private fun font(block: XSSFFont.() -> Unit): XSSFFont = workbook.createFont().apply(block)

    private fun style(block: CellStyle.() -> Unit): CellStyle = workbook.createCellStyle().apply(block)

    private fun CellStyle.boxed() {
        borderTop = BorderStyle.THIN
        borderBottom = BorderStyle.THIN
        borderLeft = BorderStyle.THIN
        borderRight = BorderStyle.THIN
        setTopBorderColor(IndexedColors.GREY_25_PERCENT.index)
        setBottomBorderColor(IndexedColors.GREY_25_PERCENT.index)
        setLeftBorderColor(IndexedColors.GREY_25_PERCENT.index)
        setRightBorderColor(IndexedColors.GREY_25_PERCENT.index)
    }

    private fun CellStyle.bottomRule() {
        borderBottom = BorderStyle.MEDIUM
    }

    private fun CellStyle.bottomLine() {
        borderBottom = BorderStyle.THIN
        setBottomBorderColor(IndexedColors.GREY_25_PERCENT.index)
    }

    private fun CellStyle.topLine() {
        borderTop = BorderStyle.THIN
        setTopBorderColor(IndexedColors.GREY_25_PERCENT.index)
    }

    private fun CellStyle.filled() {
        fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
        fillPattern = FillPatternType.SOLID_FOREGROUND
    }

    private fun CellStyle.dark() {
        fillForegroundColor = IndexedColors.GREY_80_PERCENT.index
        fillPattern = FillPatternType.SOLID_FOREGROUND
    }

    private fun rgb(hex: Int): XSSFColor =
        XSSFColor(byteArrayOf((hex shr RED_SHIFT).toByte(), (hex shr GREEN_SHIFT).toByte(), hex.toByte()), null)

    companion object {
        private const val MONEY_FORMAT = "\"₩\"#,##0"
        private const val TITLE_SIZE: Short = 20
        private const val LOGO_SIZE: Short = 18
        private const val RECIPIENT_SIZE: Short = 12
        private const val BAND_SIZE: Short = 12
        private const val INK_RGB = 0x111111
        private const val ACCENT_RGB = 0xE31C2A
        private const val MUTED_RGB = 0x8A8A8A
        private const val RED_SHIFT = 16
        private const val GREEN_SHIFT = 8
    }
}
