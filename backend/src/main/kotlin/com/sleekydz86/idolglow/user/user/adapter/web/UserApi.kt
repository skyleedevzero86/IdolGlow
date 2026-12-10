package com.sleekydz86.idolglow.user.user.adapter.web

import com.sleekydz86.idolglow.user.user.adapter.web.request.ChangePasswordRequest
import com.sleekydz86.idolglow.user.user.adapter.web.request.UpdateProfileRequest
import com.sleekydz86.idolglow.user.user.application.dto.GetUserLoginInfoResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.multipart.MultipartFile

@Tag(name = "회원", description = "회원 관련 API")
interface UserApi {
    @Operation(
        summary = "닉네임 수정",
        description = "로그인한 사용자의 닉네임을 수정합니다.",
    )
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "수정 성공"),
            ApiResponse(
                responseCode = "400",
                description = "잘못된 요청",
                content = [Content(schema = Schema(hidden = true))],
            ),
        ],
    )
    fun updateProfile(
        @Parameter(hidden = true)
        userId: Long,
        @Valid request: UpdateProfileRequest,
    ): ResponseEntity<GetUserLoginInfoResponse>

    @Operation(summary = "프로필 이미지 업로드", description = "JPEG/PNG/WebP, 최대 5MB. MinIO 또는 로컬 디스크에 저장 후 URL을 users에 반영합니다.")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "업로드 및 반영 성공"),
            ApiResponse(responseCode = "400", description = "형식/용량 오류"),
        ],
    )
    fun uploadProfileImage(
        @Parameter(hidden = true)
        userId: Long,
        @Parameter(description = "이미지 파일", required = true)
        file: MultipartFile,
    ): ResponseEntity<GetUserLoginInfoResponse>

    @Operation(summary = "비밀번호 변경", description = "이메일·비밀번호로 가입한 계정만 가능합니다.")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "204", description = "변경 성공"),
            ApiResponse(responseCode = "400", description = "현재 비밀번호 불일치·정책 위반·비밀번호 미사용 계정"),
        ],
    )
    fun changePassword(
        @Parameter(hidden = true)
        userId: Long,
        @Valid request: ChangePasswordRequest,
    ): ResponseEntity<Unit>

    @Operation(
        summary = "회원 탈퇴",
        description = "로그인한 회원이 자기 계정을 탈퇴합니다. 글과 기록은 지워지지 않습니다. 이용 전인 예약이나 이용 중인 이용권이 있으면 409 로 거절합니다.",
    )
    fun withdraw(
        @Parameter(hidden = true) userId: Long,
        @Parameter(hidden = true) response: HttpServletResponse,
    ): ResponseEntity<Unit>
}
