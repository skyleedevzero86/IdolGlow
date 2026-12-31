package com.sleekydz86.idolglow.archive.readswitch

import com.sleekydz86.idolglow.archive.support.ArchivePlaceSyncContract
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture
import com.sleekydz86.idolglow.archive.support.ArchiveStreamEnabledConfig
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.web.context.WebApplicationContext

@DisplayName("아카이브 장소 변경 반영과 동시 처리 (Postgres)")
@Import(ArchiveStreamEnabledConfig::class)
class ArchivePlaceSyncPostgresTest :
    PostgresIntegrationTest(),
    ArchivePlaceSyncContract {
    @Autowired private lateinit var context: WebApplicationContext

    override val fixture: ArchivePlaceSwitchFixture by lazy { ArchivePlaceSwitchFixture(context) }
}
