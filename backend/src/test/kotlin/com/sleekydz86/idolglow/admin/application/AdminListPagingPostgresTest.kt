package com.sleekydz86.idolglow.admin.application

import com.sleekydz86.idolglow.admin.support.AdminListPagingContract
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.DisplayName
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext

@DisplayName("관리자 목록의 쪽 넘김 (Postgres)")
class AdminListPagingPostgresTest :
    PostgresIntegrationTest(),
    AdminListPagingContract {
    @Autowired override lateinit var context: ApplicationContext
}
