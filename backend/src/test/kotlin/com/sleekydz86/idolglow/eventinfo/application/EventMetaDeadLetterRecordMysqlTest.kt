package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.support.EventMetaDeadLetterRecordContract
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@DisplayName("읽을 수 없는 공연 실패 메시지의 저장 (MySQL)")
class EventMetaDeadLetterRecordMysqlTest :
    MysqlIntegrationTest(),
    EventMetaDeadLetterRecordContract {
    @Autowired override lateinit var service: EventMetaDeadLetterService

    @Autowired override lateinit var jdbc: JdbcTemplate
}
