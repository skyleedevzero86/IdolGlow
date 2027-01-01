package com.sleekydz86.idolglow.translation.infrastructure

import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.translation.support.GlossaryMultilingualSortContract
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext

@DisplayName("용어집의 여러 언어 이름순 (MySQL)")
class GlossaryMultilingualSortMysqlTest :
    MysqlIntegrationTest(),
    GlossaryMultilingualSortContract {
    @Autowired override lateinit var context: ApplicationContext
}
