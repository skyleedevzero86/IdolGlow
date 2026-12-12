package com.sleekydz86.idolglow.global.llm

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.MutablePropertySources
import org.springframework.core.io.FileSystemResource

@DisplayName("외부 AI 호출 기본값")
class LlmExternalDefaultTest {
    @Test
    @DisplayName("AC4 설정이 없으면 코드 기본값은 외부 호출 꺼짐이다")
    fun codeDefaultIsOff() {
        // given
        val props = LlmGatewayProperties()

        // when
        val enabled = props.externalEnabled

        // then
        assertFalse(enabled)
    }

    @Test
    @DisplayName("AC4 환경 변수가 없으면 기본 application.yml 은 외부 호출 꺼짐으로 읽힌다")
    fun baseYamlDefaultIsOff() {
        // given
        val sources = MutablePropertySources()
        YamlPropertySourceLoader()
            .load("application", FileSystemResource("src/main/resources/application.yml"))
            .forEach(sources::addLast)
        val binder =
            Binder(
                ConfigurationPropertySources.from(sources),
                PropertySourcesPlaceholdersResolver(sources),
            )

        // when
        val enabled = binder.bind("app.llm.gateway.external-enabled", Boolean::class.java).get()

        // then
        assertFalse(enabled)
    }
}
