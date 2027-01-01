package com.sleekydz86.idolglow.archive.readswitch

import com.sleekydz86.idolglow.archive.support.ArchivePlaceLockOrderContract
import com.sleekydz86.idolglow.archive.support.ArchivePlaceSwitchFixture
import com.sleekydz86.idolglow.archive.support.ArchiveStreamEnabledConfig
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.web.context.WebApplicationContext

@DisplayName("아카이브 장소 반영의 잠금 순서 (Postgres)")
@Import(ArchiveStreamEnabledConfig::class)
class ArchivePlaceLockOrderPostgresTest :
    PostgresIntegrationTest(),
    ArchivePlaceLockOrderContract {
    @Autowired private lateinit var context: WebApplicationContext

    override val fixture: ArchivePlaceSwitchFixture by lazy { ArchivePlaceSwitchFixture(context) }
}
