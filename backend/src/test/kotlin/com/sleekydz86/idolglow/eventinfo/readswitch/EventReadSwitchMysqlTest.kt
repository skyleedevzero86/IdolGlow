package com.sleekydz86.idolglow.eventinfo.readswitch

import com.sleekydz86.idolglow.eventinfo.support.EventMetaStreamEnabledConfig
import com.sleekydz86.idolglow.eventinfo.support.EventReadSwitchContract
import com.sleekydz86.idolglow.eventinfo.support.EventReadSwitchFixture
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.web.context.WebApplicationContext

@DisplayName("파트너 공연 읽기 경로 전환과 복귀 (MySQL)")
@Import(EventMetaStreamEnabledConfig::class)
class EventReadSwitchMysqlTest :
    MysqlIntegrationTest(),
    EventReadSwitchContract {
    @Autowired private lateinit var context: WebApplicationContext

    override val fixture: EventReadSwitchFixture by lazy { EventReadSwitchFixture(context) }
}
