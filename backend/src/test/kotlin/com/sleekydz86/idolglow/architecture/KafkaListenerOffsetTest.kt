package com.sleekydz86.idolglow.architecture

import com.sleekydz86.idolglow.global.config.KafkaOffsets
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.core.type.classreading.CachingMetadataReaderFactory
import org.springframework.kafka.annotation.KafkaListener
import java.lang.reflect.Method

@DisplayName("Kafka 소비 시작 위치")
class KafkaListenerOffsetTest {
    @DisplayName("저장된 위치가 없는 소비 묶음은 모든 Kafka 리스너에서 토픽 처음부터 읽는다")
    @Test
    fun everyListenerStartsFromEarliest() {
        // given
        val listeners = kafkaListenerMethods()

        // when
        val missing =
            listeners
                .filterNot { KafkaOffsets.FROM_EARLIEST in it.getAnnotation(KafkaListener::class.java).properties }
                .map { "${it.declaringClass.simpleName}.${it.name}" }

        // then
        assertTrue(listeners.size >= EXPECTED_MIN_LISTENERS, "찾은 리스너 수=${listeners.size}")
        assertEquals(emptyList<String>(), missing)
    }

    private fun kafkaListenerMethods(): List<Method> {
        val readers = CachingMetadataReaderFactory()
        return PathMatchingResourcePatternResolver()
            .getResources(CLASS_PATTERN)
            .map { readers.getMetadataReader(it).classMetadata.className }
            .map { Class.forName(it, false, javaClass.classLoader) }
            .flatMap { type -> type.declaredMethods.filter { it.isAnnotationPresent(KafkaListener::class.java) } }
    }

    private companion object {
        const val CLASS_PATTERN = "classpath*:com/sleekydz86/idolglow/**/*.class"
        const val EXPECTED_MIN_LISTENERS = 7
    }
}
