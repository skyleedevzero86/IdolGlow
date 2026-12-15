package com.sleekydz86.idolglow.payment.adapter.graphql

import com.sleekydz86.idolglow.payment.application.PaymentStatementFileName
import java.util.Base64

data class FileDownloadGraphQlResponse(
    val fileName: String,
    val contentType: String,
    val base64: String,
) {
    companion object {
        fun xlsx(
            fileName: String,
            bytes: ByteArray,
        ): FileDownloadGraphQlResponse =
            FileDownloadGraphQlResponse(
                fileName = fileName,
                contentType = PaymentStatementFileName.XLSX_CONTENT_TYPE,
                base64 = Base64.getEncoder().encodeToString(bytes),
            )
    }
}
