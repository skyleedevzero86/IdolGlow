package com.sleekydz86.idolglow.subscription.application

import com.sleekydz86.idolglow.global.config.AppMailProperties
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import com.sleekydz86.idolglow.newsletter.domain.Newsletter
import com.sleekydz86.idolglow.newsletter.domain.NewsletterDraft
import com.sleekydz86.idolglow.newsletter.domain.NewsletterRepository
import com.sleekydz86.idolglow.subscription.application.event.NewsletterDispatchRequestedEvent
import com.sleekydz86.idolglow.subscription.application.port.`in`.SubscriptionDispatchRecorder
import com.sleekydz86.idolglow.subscription.application.port.out.EmailSubscriptionPort
import com.sleekydz86.idolglow.subscription.application.port.out.SubscriptionDispatchHistoryPort
import com.sleekydz86.idolglow.subscription.application.port.out.SubscriptionDispatchSchedulePort
import com.sleekydz86.idolglow.subscription.domain.SubscriptionContentType
import com.sleekydz86.idolglow.subscription.domain.SubscriptionDispatchHistory
import com.sleekydz86.idolglow.subscription.domain.SubscriptionDispatchSchedule
import com.sleekydz86.idolglow.subscription.domain.SubscriptionDispatchStatus
import com.sleekydz86.idolglow.subscription.infrastructure.SubscriptionDispatchHistoryJpaRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@RecordApplicationEvents
@DisplayName("트랜잭션 밖에서 읽은 소식지의 발송 요청 (Postgres)")
class SubscriptionNewsletterDispatchPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var newsletterRepository: NewsletterRepository

    @Autowired
    private lateinit var dispatchRecorder: SubscriptionDispatchRecorder

    @Autowired
    private lateinit var dispatchHistoryPort: SubscriptionDispatchHistoryPort

    @Autowired
    private lateinit var dispatchHistoryJpaRepository: SubscriptionDispatchHistoryJpaRepository

    @Autowired
    private lateinit var events: ApplicationEvents

    private val issueRepository = mockk<IdolGlowIssueRepository> { every { findAllByLatest() } returns emptyList() }
    private val historyPort = mockk<SubscriptionDispatchHistoryPort>()
    private val schedulePort = mockk<SubscriptionDispatchSchedulePort>()
    private val savedSlugs = mutableListOf<String>()

    @AfterEach
    fun removeNewsletters() {
        savedSlugs.forEach { slug ->
            findHistory(slug)?.let { dispatchHistoryJpaRepository.delete(it) }
            newsletterRepository.findBySlug(slug)?.let { newsletterRepository.delete(it) }
        }
    }

    @DisplayName("발송 이력이 없는 서버가 시작할 때 최근 소식지 두 건의 발송 이력을 남긴다")
    @Test
    fun startsWithEmptyDispatchHistory() {
        // given
        val older = saveNewsletter(LocalDate.of(2999, 1, 1))
        val latest = saveNewsletter(LocalDate.of(2999, 1, 2))
        every { historyPort.count() } returns 0L
        every { schedulePort.findByContentType(SubscriptionContentType.PRODUCT_RECOMMENDATION) } returns mockk()
        val initializer =
            SubscriptionAdminDataInitializer(
                subscriptionPublicUseCase = mockk(),
                subscriptionDispatchRecorder = dispatchRecorder,
                emailSubscriptionPort = mockk<EmailSubscriptionPort> { every { count() } returns 1L },
                subscriptionDispatchHistoryPort = historyPort,
                newsletterRepository = newsletterRepository,
                idolglowIssueRepository = issueRepository,
                subscriptionDispatchSchedulePort = schedulePort,
            )

        // when
        initializer.run(DefaultApplicationArguments())

        // then
        assertEquals(listOf(latest, older), requestedEvents().map { it.slug })
        assertEquals(SubscriptionDispatchStatus.RECORDED, awaitHistory(latest).dispatchStatus)
        assertEquals(SubscriptionDispatchStatus.RECORDED, awaitHistory(older).dispatchStatus)
    }

    @DisplayName("예약된 소식지 발송은 태그와 본문을 순서대로 담아 요청한다")
    @Test
    fun scheduledDispatchCarriesTagsAndParagraphs() {
        // given
        val latest = saveNewsletter(LocalDate.of(2999, 2, 1))
        val schedule =
            mockk<SubscriptionDispatchSchedule> {
                every { id } returns 1L
                every { contentType } returns SubscriptionContentType.NEWSLETTER
                every { shouldTriggerAt(any()) } returns true
            }
        every { schedulePort.findAllActive() } returns listOf(schedule)

        // when
        scheduler().dispatchScheduledContents()

        // then
        val event = requestedEvents().single()
        assertEquals(latest, event.slug)
        assertEquals(listOf("공연", "전시"), event.tags)
        assertEquals(listOf("첫 문단", "둘째 문단"), event.paragraphs)
        assertEquals(latest, awaitHistory(latest).contentSlug)
    }

    @DisplayName("멈춘 소식지 발송을 이어서 요청한다")
    @Test
    fun resumesStaleNewsletterDispatch() {
        // given
        val slug = saveNewsletter(LocalDate.of(2999, 3, 1))
        every { historyPort.findStaleSending(any()) } returns listOf(staleHistory(slug))

        // when
        scheduler().resumeStaleDispatches()

        // then
        val event = requestedEvents().single()
        assertEquals(slug, event.slug)
        assertEquals(listOf("공연", "전시"), event.tags)
        assertEquals(slug, awaitHistory(slug).contentSlug)
    }

    private fun scheduler(): SubscriptionDispatchScheduler =
        SubscriptionDispatchScheduler(
            subscriptionDispatchSchedulePort = schedulePort,
            subscriptionDispatchRecorder = dispatchRecorder,
            newsletterRepository = newsletterRepository,
            idolglowIssueRepository = issueRepository,
            subscriptionDispatchHistoryPort = historyPort,
            appMailProperties = AppMailProperties(enabled = true),
            productRecommendationMailDispatcher = mockk(),
        )

    private fun requestedEvents(): List<NewsletterDispatchRequestedEvent> =
        events.stream(NewsletterDispatchRequestedEvent::class.java).toList()

    private fun saveNewsletter(publishedAt: LocalDate): String {
        val slug = "newsletter-dispatch-${UUID.randomUUID()}"
        savedSlugs += slug
        newsletterRepository.save(
            Newsletter.create(
                slug = slug,
                draft =
                    NewsletterDraft(
                        title = "소식지 발송 확인",
                        categoryLabel = "소식",
                        publishedAt = publishedAt,
                        imageUrl = "https://idolglow.test/newsletter.png",
                        summary = "요약",
                        tags = listOf("공연", "전시"),
                        paragraphs = listOf("첫 문단", "둘째 문단"),
                    ),
            ),
        )
        return slug
    }

    private fun staleHistory(slug: String): SubscriptionDispatchHistory =
        SubscriptionDispatchHistory.record(
            contentType = SubscriptionContentType.NEWSLETTER,
            contentSlug = slug,
            contentTitle = "멈춘 소식지",
            contentSummary = null,
            recipientCount = 0,
            contentCreatedAt = null,
            dispatchedAt = LocalDateTime.of(2026, 12, 1, 9, 0),
            dispatchStatus = SubscriptionDispatchStatus.SENDING,
        )

    private fun findHistory(slug: String): SubscriptionDispatchHistory? =
        dispatchHistoryPort.findByContent(SubscriptionContentType.NEWSLETTER, slug)

    private fun awaitHistory(slug: String): SubscriptionDispatchHistory {
        repeat(AWAIT_ATTEMPTS) {
            findHistory(slug)?.let { return it }
            Thread.sleep(AWAIT_INTERVAL_MS)
        }
        return checkNotNull(findHistory(slug)) { "소식지 발송 이력이 남지 않았습니다. slug=$slug" }
    }

    companion object {
        private const val AWAIT_ATTEMPTS = 50
        private const val AWAIT_INTERVAL_MS = 100L
    }
}
