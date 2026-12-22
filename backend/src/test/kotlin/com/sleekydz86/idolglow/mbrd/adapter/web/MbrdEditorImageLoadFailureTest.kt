package com.sleekydz86.idolglow.mbrd.adapter.web

import com.sleekydz86.idolglow.global.config.MinioStorageProperties
import com.sleekydz86.idolglow.global.infrastructure.exception.GlobalExceptionAdvice
import com.sleekydz86.idolglow.global.infrastructure.storage.StorageMetrics
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowImageUploadUseCase
import com.sleekydz86.idolglow.mbrd.domain.MbrdEditorAsset
import com.sleekydz86.idolglow.mbrd.domain.MbrdEditorAssetRepository
import com.sleekydz86.idolglow.mbrd.infrastructure.config.MbrdEditorProperties
import com.sleekydz86.idolglow.mbrd.infrastructure.storage.MbrdMinioEditorImageStorageService
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.minio.GetObjectResponse
import io.minio.MinioClient
import io.minio.errors.ErrorResponseException
import io.minio.errors.InternalException
import io.minio.messages.ErrorResponse
import io.mockk.every
import io.mockk.mockk
import okhttp3.Headers
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import java.io.ByteArrayInputStream
import java.net.ConnectException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@DisplayName("에디터 이미지 조회 실패 응답 구분")
class MbrdEditorImageLoadFailureTest {
    private val assetId: UUID = UUID.fromString("44bdcfe7-f7cf-4de1-8468-25e23e2cb00b")
    private val minioClient: MinioClient = mockk()
    private val assetRepository: MbrdEditorAssetRepository =
        mockk {
            every { findById(any()) } returns null
            every { findById(assetId) } returns
                MbrdEditorAsset(
                    id = assetId,
                    objectKey = "mbrd-editor-images/2026/12/22/사진.png",
                    bucketName = "idolglow",
                    originalFileName = "사진.png",
                    contentType = "image/png",
                    fileSize = 3,
                    uploadedAt = Instant.parse("2026-12-22T00:00:00Z"),
                )
        }
    private val service =
        MbrdMinioEditorImageStorageService(
            provider(minioClient),
            MinioStorageProperties(enabled = true, bucket = "idolglow"),
            MbrdEditorProperties(),
            assetRepository,
            Clock.fixed(Instant.parse("2026-12-22T00:00:00Z"), ZoneOffset.UTC),
            StorageMetrics(SimpleMeterRegistry()),
        )
    private val mockMvc: MockMvc =
        MockMvcBuilders
            .standaloneSetup(MbrdEditorImageController(provider(service), provider<IdolGlowImageUploadUseCase>(null)))
            .setControllerAdvice(GlobalExceptionAdvice())
            .build()

    @DisplayName("MinIO 에 연결하지 못하면 기존 저장소 사용 불가 응답 503")
    @Test
    fun connectionFailureIsServiceUnavailable() {
        // given
        every { minioClient.getObject(any()) } throws ConnectException("Failed to connect to /127.0.0.1:9000")

        // when
        val result = mockMvc.perform(get("/api/mbrd/editor/images/$assetId"))

        // then
        result
            .andExpect(status().isServiceUnavailable)
            .andExpect(jsonPath("$.errorCode").value("SERVICE_UNAVAILABLE"))
    }

    @DisplayName("DB 기록은 있는데 MinIO 에 파일이 없으면 기록이 없을 때와 같은 400")
    @Test
    fun missingObjectIsSameAsMissingAsset() {
        // given
        every { minioClient.getObject(any()) } throws minioError("NoSuchKey")

        // when
        val missingObject = mockMvc.perform(get("/api/mbrd/editor/images/$assetId"))
        val missingAsset = mockMvc.perform(get("/api/mbrd/editor/images/${UUID.randomUUID()}"))

        // then
        missingObject
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
            .andExpect(jsonPath("$.message").value("업로드한 이미지를 찾을 수 없습니다."))
        missingAsset
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
            .andExpect(jsonPath("$.message").value("업로드한 이미지를 찾을 수 없습니다."))
    }

    @DisplayName("MinIO 클라이언트 내부 오류는 연결 장애로 바꾸지 않고 500")
    @Test
    fun clientInternalErrorIsInternalError() {
        // given
        every { minioClient.getObject(any()) } throws InternalException("응답 형식 오류", "")

        // when
        val result = mockMvc.perform(get("/api/mbrd/editor/images/$assetId"))

        // then
        result
            .andExpect(status().isInternalServerError)
            .andExpect(jsonPath("$.errorCode").value("INTERNAL_SERVER_ERROR"))
    }

    @DisplayName("파일 없음이 아닌 MinIO 오류 응답은 기존 전역 처리대로 503")
    @Test
    fun otherMinioErrorResponseKeepsExistingContract() {
        // given
        every { minioClient.getObject(any()) } throws minioError("AccessDenied")

        // when
        val result = mockMvc.perform(get("/api/mbrd/editor/images/$assetId"))

        // then
        result
            .andExpect(status().isServiceUnavailable)
            .andExpect(jsonPath("$.errorCode").value("PROFILE_IMAGE_STORAGE_UNAVAILABLE"))
    }

    @DisplayName("정상 조회는 200 과 파일 내용")
    @Test
    fun loadSucceeds() {
        // given
        every { minioClient.getObject(any()) } returns
            GetObjectResponse(Headers.headersOf(), "idolglow", "", "사진.png", ByteArrayInputStream(byteArrayOf(1, 2, 3)))

        // when
        val result = mockMvc.perform(get("/api/mbrd/editor/images/$assetId"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(content().bytes(byteArrayOf(1, 2, 3)))
    }

    private fun minioError(code: String): ErrorResponseException =
        ErrorResponseException(
            ErrorResponse(code, code, "idolglow", "mbrd-editor-images/2026/12/22/사진.png", "", "", ""),
            Response
                .Builder()
                .request(Request.Builder().url("http://127.0.0.1:9000/idolglow/object").build())
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message(code)
                .build(),
            "",
        )

    private fun <T : Any> provider(target: T?): ObjectProvider<T> =
        mockk {
            every { getIfAvailable() } returns target
            if (target != null) every { getObject() } returns target
        }
}
