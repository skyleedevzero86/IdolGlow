package com.sleekydz86.idolglow.global.llm

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.io.FileSystemResource

@DisplayName("외부 AI 호출 기본값")
class LlmExternalDefaultTest {
    @Test
    @DisplayName("설정이 없으면 코드 기본값은 외부 호출 꺼짐이다")
    fun codeDefaultIsOff() {
        // given
        val props = LlmGatewayProperties()

        // when
        val enabled = props.externalEnabled

        // then
        assertFalse(enabled)
    }

    @Test
    @DisplayName("환경 변수 없이 앱 설정을 묶으면 외부 호출이 꺼짐으로 적용된다")
    fun boundSettingIsOffWithoutEnvironment() {
        // given
        val environment = environmentWithoutVariables()
        val baseYaml = FileSystemResource("src/main/resources/application.yml")
        if (baseYaml.exists()) {
            YamlPropertySourceLoader()
                .load("application", baseYaml)
                .forEach(environment.propertySources::addLast)
        }

        // when
        val bound = Binder.get(environment).bindOrCreate("app.llm.gateway", LlmGatewayProperties::class.java)

        // then
        assertFalse(bound.externalEnabled)
    }

    private fun environmentWithoutVariables(): StandardEnvironment =
        StandardEnvironment().apply {
            propertySources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)
            propertySources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME)
        }
}
