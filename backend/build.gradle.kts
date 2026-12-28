plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("plugin.spring") version "2.2.20"
    id("org.springframework.boot") version "4.0.4"
    id("io.spring.dependency-management") version "1.1.7"
    kotlin("kapt") version "2.2.20"
    kotlin("plugin.jpa") version "2.2.20"
    id("dev.detekt") version "2.0.0-alpha.1"
    id("org.jlleitschuh.gradle.ktlint") version "13.0.0"
}

group = "com.sleekydz86"
version = "0.0.1-SNAPSHOT"
description = "backend"

springBoot {
    mainClass.set("com.sleekydz86.idolglow.BackendApplicationKt")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

extra["snippetsDir"] = file("build/generated-snippets")

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation(platform("org.springframework.ai:spring-ai-bom:2.0.0"))
    implementation("org.springframework.ai:spring-ai-starter-mcp-server-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-aop:4.0.0-M2")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")
    implementation("io.github.resilience4j:resilience4j-circuitbreaker:2.4.0")
    implementation("org.springframework.boot:spring-boot-starter-graphql")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.springframework.boot:spring-boot-jackson2")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-client")
    implementation("org.springframework.boot:spring-boot-starter-security")

    // DB
    runtimeOnly("com.h2database:h2")
    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("com.mysql:mysql-connector-j")

    // mockk
    testImplementation("com.ninja-squad:springmockk:4.0.2")
    testImplementation("io.mockk:mockk:1.13.8")

    // kotest
    val kotestVersion = "5.5.4"
    testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
    testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testImplementation("org.testcontainers:testcontainers-kafka")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testImplementation("org.springframework.restdocs:spring-restdocs-mockmvc")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("io.rest-assured:rest-assured:5.4.0")

    // jsypt
    implementation("com.github.ulisesbocchio:jasypt-spring-boot-starter:3.0.5")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.flywaydb:flyway-mysql:11.14.1")

    // spring data jpa
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("org.apache.poi:poi-ooxml:5.4.1")
    implementation("com.github.librepdf:openpdf:2.0.3")

    // webclient
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("io.netty:netty-resolver-dns-native-macos:4.1.123.Final:osx-aarch_64")

    // QueryDsl
    implementation("com.querydsl:querydsl-jpa:5.1.0:jakarta")
    kapt("com.querydsl:querydsl-apt:5.1.0:jakarta")
    kapt("jakarta.annotation:jakarta.annotation-api")
    kapt("jakarta.persistence:jakarta.persistence-api")

    // 로컬에서 사용하는 스토리지 서버
    implementation("io.minio:minio:8.5.17")

    // JWT
    val jjwtVersion = "0.11.2"
    compileOnly("io.jsonwebtoken:jjwt-api:$jjwtVersion")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:$jjwtVersion")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:$jjwtVersion")

    // swagger
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.0.2")

    // ShedLock (빌링 스케줄러 다중 인스턴스 잠금)
    implementation("net.javacrumbs.shedlock:shedlock-core:5.16.0")
    implementation("net.javacrumbs.shedlock:shedlock-spring:5.16.0")
    implementation("net.javacrumbs.shedlock:shedlock-provider-jdbc-template:5.16.0")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_24)
        javaParameters.set(true)
    }
}

tasks.withType<org.gradle.api.tasks.compile.JavaCompile>().configureEach {
    options.release.set(24)
    dependsOn(tasks.named("compileKotlin"))
}

kapt {
    correctErrorTypes = true
    useBuildCache = true
}

tasks.withType<Test>().configureEach {
    maxHeapSize = providers.gradleProperty("testMaxHeap").getOrElse("2g")
    maxParallelForks = 1
    jvmArgs("-XX:MaxMetaspaceSize=512m", "--enable-native-access=ALL-UNNAMED", "-Duser.timezone=Asia/Seoul")
    systemProperty("spring.test.context.cache.maxSize", "4")
    useJUnitPlatform {
        when (name) {
            "test" -> excludeTags("eval", "llm-eval")
            "groundedSearchEval" -> includeTags("eval")
            "surveyLlmEval" -> includeTags("llm-eval")
        }
    }
}

tasks.register<Test>("groundedSearchEval") {
    group = "verification"
    description = "근거 검색 골든셋 평가. API 키가 없으면 검색 점수는 측정하지 않는다."
    val testSet = sourceSets.getByName("test")
    testClassesDirs = testSet.output.classesDirs
    classpath = testSet.runtimeClasspath
}

tasks.register<Test>("surveyLlmEval") {
    group = "verification"
    description = "설문 추천 LLM 공급자별 품질 평가"
    val testSet = sourceSets.getByName("test")
    testClassesDirs = testSet.output.classesDirs
    classpath = testSet.runtimeClasspath
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Duser.timezone=Asia/Seoul")
    val infraEnv = rootProject.file("../infra/.env")
    if (infraEnv.isFile) {
        infraEnv
            .readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
            .map { it.substringBefore("=").trim() to it.substringAfter("=").trim().removeSurrounding("\"") }
            .filter { (key, value) -> key.isNotEmpty() && value.isNotEmpty() && System.getenv(key) == null }
            .forEach { (key, value) -> environment(key, value) }
    }
}

tasks.register<JavaExec>("kopisPastCollect") {
    group = "application"
    description = "KOPIS 지난 공연 나눠 받기. -PkopisPast=prepare, start, resume, status. 기본은 status"
    classpath = sourceSets.getByName("main").runtimeClasspath
    mainClass.set("com.sleekydz86.idolglow.eventinfo.past.adapter.cli.KopisPastCollectMainKt")
    maxHeapSize = "256m"
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Duser.timezone=Asia/Seoul", "-Dstdout.encoding=UTF-8")
    args(providers.gradleProperty("kopisPast").getOrElse("status"))
}

detekt {
    toolVersion = "2.0.0-alpha.1"
    buildUponDefaultConfig = true
    parallel = true
    baseline = file("$projectDir/config/detekt/baseline.xml")
}

tasks.matching { it.name == "detekt" || it.name == "detektMain" }.configureEach {
    dependsOn(tasks.matching { task -> task.name == "kaptKotlin" })
}

ktlint {
    version.set("1.5.0")
    android.set(false)
    filter {
        exclude("**/build/**")
    }
}

tasks.matching { it.name.startsWith("runKtlintCheckOver") }.configureEach {
    dependsOn(tasks.matching { task -> task.name == "kaptKotlin" })
}

tasks.named("check") {
    dependsOn("detekt", "ktlintCheck")
}
