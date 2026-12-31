package com.sleekydz86.idolglow.archive.readswitch

import com.sleekydz86.idolglow.archive.support.ArchiveReadRouteContract
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture
import com.sleekydz86.idolglow.archive.support.ArchiveStreamEnabledConfig
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.web.context.WebApplicationContext

@DisplayName("아카이브 장소 읽기 경로 전환과 복귀 (Postgres)")
@Import(ArchiveStreamEnabledConfig::class)
class ArchiveReadRoutePostgresTest :
    PostgresIntegrationTest(),
    ArchiveReadRouteContract {
    @Autowired private lateinit var context: WebApplicationContext

    override val fixture: ArchivePlaceSwitchFixture by lazy { ArchivePlaceSwitchFixture(context) }
}
