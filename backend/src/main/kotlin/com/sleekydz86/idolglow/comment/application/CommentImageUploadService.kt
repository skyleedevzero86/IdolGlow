package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.CommentImageFile
import com.sleekydz86.idolglow.comment.application.dto.CommentImageUploadResult
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentImageUploadUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentImageStoragePort
import com.sleekydz86.idolglow.image.domain.ImageFormat
import com.sleekydz86.idolglow.image.domain.ImageUploadFile
import org.springframework.stereotype.Service
import java.util.Locale

@Service
class CommentImageUploadService(
    private val commentImageStoragePort: CommentImageStoragePort,
) : CommentImageUploadUseCase {
    override fun upload(
        bytes: ByteArray,
        originalFilename: String?,
        contentType: String?,
    ): CommentImageUploadResult {
        require(bytes.isNotEmpty()) { "업로드할 이미지 파일을 선택해 주세요." }
        require(bytes.size <= MAX_BYTES) { "댓글 이미지는 최대 10MB까지 올릴 수 있습니다." }
        val format =
            ImageFormat.detect(bytes)
                ?: throw IllegalArgumentException("PNG, JPG, GIF, WEBP 이미지만 올릴 수 있습니다.")
        val declared = contentType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        require(declared.isEmpty() || declared in format.contentTypes) { "이미지 형식과 파일 형식이 일치하지 않습니다." }
        val url =
            commentImageStoragePort.store(
                CommentImageFile(
                    bytes = bytes,
                    originalFilename = originalFilename,
                    contentType = format.contentType,
                    extension = format.extension,
                ),
            )
        return CommentImageUploadResult(url = url)
    }

    companion object {
        private const val MAX_BYTES = ImageUploadFile.MAX_BYTES
    }
}
