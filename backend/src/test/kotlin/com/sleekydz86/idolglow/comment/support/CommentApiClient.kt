package com.sleekydz86.idolglow.comment.support

import com.sleekydz86.idolglow.comment.application.ContentCommentNotificationListener
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import com.zaxxer.hikari.HikariDataSource
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

class CommentApiClient(
    context: ApplicationContext,
) {
    private val comments = context.getBean(ContentCommentUseCase::class.java)
    private val users = context.getBean(UserJpaRepository::class.java)
    private val jdbc = context.getBean(JdbcTemplate::class.java)
    private val meters = context.getBean(MeterRegistry::class.java)
    private val pool = context.getBean(DataSource::class.java).unwrap(HikariDataSource::class.java)
    private val mockMvc: MockMvc =
        MockMvcBuilders
            .webAppContextSetup(context as WebApplicationContext)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()

    fun poolSize(): Int = pool.maximumPoolSize

    fun token(): String = UUID.randomUUID().toString().replace("-", "")

    fun member(): User {
        val name = token().take(NAME_LENGTH)
        return users.save(User(email = "cb$name@idolglow.test", nickname = Nickname.of("b$name")))
    }

    fun writeParent(
        author: User,
        target: String,
    ): Long = comments.create(command(author, ContentTargetType.PRODUCT, target, null)).id

    fun command(
        writer: User,
        type: ContentTargetType,
        target: String,
        parentId: Long?,
    ) = CreateContentCommentCommand(
        userId = writer.id,
        targetType = type,
        targetKey = target,
        targetTitle = "동시 댓글",
        targetPath = "/products/$target",
        contentMarkdown = "동시 댓글",
        parentId = parentId,
    )

    fun reply(
        writer: User,
        target: String,
        parentId: Long,
    ): Int {
        val body =
            """{"targetType":"PRODUCT","targetKey":"$target","targetTitle":"동시 댓글",""" +
                """"targetPath":"/products/$target","contentMarkdown":"동시 댓글","parentId":$parentId}"""
        return mockMvc
            .perform(
                post("/api/comments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .with(user(writer.id.toString()).roles("USER")),
            ).andReturn()
            .response.status
    }

    fun listMillis(): Long? {
        val asked = System.nanoTime()
        val status =
            runCatching {
                mockMvc
                    .perform(get("/api/comments").param("targetType", "PRODUCT").param("targetKey", "other-api"))
                    .andReturn()
                    .response.status
            }.getOrNull()
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - asked).takeIf { status == OK }
    }

    fun query(
        sql: String,
        id: Long,
    ): Int = jdbc.queryForObject(sql, Int::class.java, id)!!

    fun notifications(userId: Long): Int = query("select count(*) from notifications where user_id = ?", userId)

    fun notified(result: String): Int =
        meters
            .counter(ContentCommentNotificationListener.METRIC, "result", result)
            .count()
            .toInt()

    fun <T> withCheck(
        table: String,
        condition: String,
        action: () -> T,
    ): T {
        jdbc.execute("alter table $table add constraint $CHECK_NAME check ($condition)")
        return try {
            action()
        } finally {
            jdbc.execute("alter table $table drop constraint $CHECK_NAME")
        }
    }

    fun rejectedByCheck(failure: Throwable): Boolean =
        generateSequence(failure) { it.cause }.any { it.message.orEmpty().contains(CHECK_NAME) }

    private companion object {
        const val NAME_LENGTH = 8
        const val OK = 200
        const val CHECK_NAME = "chk_comment_notification_test"
    }
}
