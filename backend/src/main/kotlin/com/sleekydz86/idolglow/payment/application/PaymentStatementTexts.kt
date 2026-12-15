package com.sleekydz86.idolglow.payment.application

data class PaymentStatementTexts(
    val title: String,
    val recipientFormat: String,
    val orderNumber: String,
    val moreFormat: String,
    val transactionDate: String,
    val supplyStatement: String,
    val supplier: String,
    val registrationNumber: String,
    val storeName: String,
    val ceo: String,
    val businessType: String,
    val businessItem: String,
    val address: String,
    val contact: String,
    val totalBand: String,
    val totalBandNote: String,
    val itemName: String,
    val quantity: String,
    val unitPrice: String,
    val supplyAmount: String,
    val vat: String,
    val remark: String,
    val grandTotal: String,
    val canceledPrefix: String,
    val footer: String,
) {
    companion object {
        private val KO =
            PaymentStatementTexts(
                title = "거래명세서",
                recipientFormat = "%s 귀하",
                orderNumber = "주문번호",
                moreFormat = "%s 외 %d건",
                transactionDate = "거래일자",
                supplyStatement = "아래와 같이 공급합니다.",
                supplier = "공급자",
                registrationNumber = "등록번호",
                storeName = "상호",
                ceo = "대표자",
                businessType = "업태",
                businessItem = "종목",
                address = "주소",
                contact = "연락처",
                totalBand = "합계",
                totalBandNote = "(공급가액+세액)",
                itemName = "품명",
                quantity = "수량",
                unitPrice = "단가",
                supplyAmount = "공급가액",
                vat = "세액",
                remark = "비고",
                grandTotal = "총계",
                canceledPrefix = "취소",
                footer = "본 거래명세서는 IdolGlow에서 발행되었습니다.",
            )

        private val EN =
            PaymentStatementTexts(
                title = "Transaction Statement",
                recipientFormat = "To %s",
                orderNumber = "Order No.",
                moreFormat = "%s and %d more",
                transactionDate = "Transaction date",
                supplyStatement = "We supply the items below.",
                supplier = "Supplier",
                registrationNumber = "Registration No.",
                storeName = "Company",
                ceo = "CEO",
                businessType = "Business type",
                businessItem = "Business item",
                address = "Address",
                contact = "Contact",
                totalBand = "Total",
                totalBandNote = "(supply amount + tax)",
                itemName = "Item",
                quantity = "Qty",
                unitPrice = "Unit price",
                supplyAmount = "Supply amount",
                vat = "Tax",
                remark = "Note",
                grandTotal = "Grand total",
                canceledPrefix = "Canceled",
                footer = "This statement was issued by IdolGlow.",
            )

        private val JA =
            PaymentStatementTexts(
                title = "取引明細書",
                recipientFormat = "%s 様",
                orderNumber = "注文番号",
                moreFormat = "%s 他%d件",
                transactionDate = "取引日",
                supplyStatement = "下記のとおり供給いたします。",
                supplier = "供給者",
                registrationNumber = "登録番号",
                storeName = "商号",
                ceo = "代表者",
                businessType = "業態",
                businessItem = "種目",
                address = "住所",
                contact = "連絡先",
                totalBand = "合計",
                totalBandNote = "(供給価額+税額)",
                itemName = "品名",
                quantity = "数量",
                unitPrice = "単価",
                supplyAmount = "供給価額",
                vat = "税額",
                remark = "備考",
                grandTotal = "総計",
                canceledPrefix = "取消",
                footer = "本取引明細書はIdolGlowが発行しました。",
            )

        private val ZH =
            PaymentStatementTexts(
                title = "交易明细单",
                recipientFormat = "%s 收",
                orderNumber = "订单号",
                moreFormat = "%s 等%d笔",
                transactionDate = "交易日期",
                supplyStatement = "按以下明细供货。",
                supplier = "供应方",
                registrationNumber = "登记号",
                storeName = "商号",
                ceo = "代表人",
                businessType = "业态",
                businessItem = "经营项目",
                address = "地址",
                contact = "联系方式",
                totalBand = "合计",
                totalBandNote = "(供货金额+税额)",
                itemName = "品名",
                quantity = "数量",
                unitPrice = "单价",
                supplyAmount = "供货金额",
                vat = "税额",
                remark = "备注",
                grandTotal = "总计",
                canceledPrefix = "取消",
                footer = "本交易明细单由 IdolGlow 开具。",
            )

        private val BY_LANGUAGE = mapOf("ko" to KO, "en" to EN, "ja" to JA, "zh" to ZH)

        fun forAcceptLanguage(acceptLanguage: String?): PaymentStatementTexts {
            val language =
                acceptLanguage
                    ?.split(',')
                    ?.firstOrNull()
                    ?.trim()
                    ?.take(2)
                    ?.lowercase()
            return BY_LANGUAGE[language] ?: KO
        }
    }
}
