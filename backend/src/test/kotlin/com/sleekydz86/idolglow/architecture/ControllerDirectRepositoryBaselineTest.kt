package com.sleekydz86.idolglow.architecture

import com.sleekydz86.idolglow.architecture.support.ArchitectureSourceScanner
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.nio.file.Paths

@DisplayName("컨트롤러의 리포지토리 직접 참조 기준")
class ControllerDirectRepositoryBaselineTest {
    @DisplayName("controller가 repository를 직접 참조하는 건수가 기준값을 초과하지 않는다")
    @Test
    fun controllerDirectRepositoryCountStaysWithinBaseline() {
        // given
        val sourceRoot = mainKotlinSourceRoot()

        // when
        val violations = ArchitectureSourceScanner.findControllerDirectRepositoryReferences(sourceRoot)

        // then
        assertTrue(
            violations.size <= BASELINE_COUNT,
            buildString {
                appendLine(
                    "controller → repository 직접 참조는 기준값을 초과할 수 없습니다 (기준=$BASELINE_COUNT, 실제=${violations.size})",
                )
                appendLine("docs/architecture/dependency-rule.md 참고")
                violations.forEach { appendLine(" - $it") }
            },
        )
    }

    companion object {
        private const val BASELINE_COUNT = 0

        private fun mainKotlinSourceRoot(): Path {
            val cwd = Paths.get("").toAbsolutePath()
            val fromModule = cwd.resolve("src/main/kotlin")
            if (fromModule.toFile().exists()) {
                return fromModule
            }
            return cwd.resolve("backend/src/main/kotlin")
        }
    }
}
