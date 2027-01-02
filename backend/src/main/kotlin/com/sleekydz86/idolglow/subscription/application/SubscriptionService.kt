package com.sleekydz86.idolglow.subscription.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssue
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import com.sleekydz86.idolglow.newsletter.domain.Newsletter
import com.sleekydz86.idolglow.newsletter.domain.NewsletterRepository
import com.sleekydz86.idolglow.subscription.application.dto.RegisterSubscriptionCommand
import com.sleekydz86.idolglow.subscription.application.dto.SubscriptionLatestContentResult
import com.sleekydz86.idolglow.subscription.application.dto.SubscriptionOverviewResult
import com.sleekydz86.idolglow.subscription.application.dto.SubscriptionRegistrationResponse
import com.sleekydz86.idolglow.subscription.application.dto.SubscriptionScheduleResult
import com.sleekydz86.idolglow.subscription.application.dto.UpsertSubscriptionDispatchScheduleCommand
import com.sleekydz86.idolglow.subscription.application.dto.toRegistrationResponse
import com.sleekydz86.idolglow.subscription.application.event.IdolGlowIssueDispatchRequestedEvent
import com.sleekydz86.idolglow.subscription.application.event.NewsletterDispatchRequestedEvent
import com.sleekydz86.idolglow.subscription.application.port.`in`.SubscriptionAdminUseCase
import com.sleekydz86.idolglow.subscription.application.port.`in`.SubscriptionDispatchRecorder
import com.sleekydz86.idolglow.subscription.application.port.`in`.SubscriptionPublicUseCase
import com.sleekydz86.idolglow.subscription.application.port.out.EmailSubscriptionPort
import com.sleekydz86.idolglow.subscription.application.port.out.SubscriptionDispatchHistoryPort
import com.sleekydz86.idolglow.subscription.application.port.out.SubscriptionDispatchRecipientPort
import com.sleekydz86.idolglow.subscription.application.port.out.SubscriptionDispatchSchedulePort
import com.sleekydz86.idolglow.subscription.domain.EmailSubscription
import com.sleekydz86.idolglow.subscription.domain.SubscriptionAudience
import com.sleekydz86.idolglow.subscription.domain.SubscriptionDispatchSchedule
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Transactional(readOnly = true)
@Service
class SubscriptionService(
    private val emailSubscriptionPort: EmailSubscriptionPort,
    private val subscriptionDispatchHistoryPort: SubscriptionDispatchHistoryPort,
    private val subscriptionDispatchRecipientPort: SubscriptionDispatchRecipientPort,
    private val subscriptionDispatchSchedulePort: SubscriptionDispatchSchedulePort,
    private val newsletterRepository: NewsletterRepository,
    private val idolglowIssueRepository: IdolGlowIssueRepository,
    private val applicationEventPublisher: ApplicationEventPublisher,
) : SubscriptionPublicUseCase,
    SubscriptionAdminUseCase,
    SubscriptionDispatchRecorder {
    @Transactional
    override fun subscribe(command: RegisterSubscriptionCommand): SubscriptionRegistrationResponse {
        val normalizedEmail = command.email.trim().lowercase()
        require(normalizedEmail.isNotBlank()) { "구독 이메일은 비워둘 수 없습니다." }
        require(command.subscribeNewsletters || command.subscribeIssues) {
            "뉴스레터 또는 호별보기 중 하나 이상은 선택해야 합니다."
        }

        val now = LocalDateTime.now()
        val existing = emailSubscriptionPort.findByEmail(normalizedEmail)
        val saved =
            if (existing == null) {
                emailSubscriptionPort.save(
                    EmailSubscription.create(
                        email = normalizedEmail,
                        subscribedNewsletters = command.subscribeNewsletters,
                        subscribedIssues = command.subscribeIssues,
                        consentedAt = now,
                        subscribedAt = now,
                        subscriptionSource = command.source,
                    ),
                )
            } else {
                existing.resubscribe(
                    subscribedNewsletters = command.subscribeNewsletters,
                    subscribedIssues = command.subscribeIssues,
                    consentedAt = now,
                    subscribedAt = now,
                    subscriptionSource = command.source,
                )
                emailSubscriptionPort.save(existing)
            }

        return saved.toRegistrationResponse()
    }

    override fun findOverview(
        subscriberPage: Int,
        subscriberSize: Int,
        dispatchPage: Int,
        dispatchSize: Int,
    ): SubscriptionOverviewResult {
        val resolvedSubscriberPage = subscriberPage.coerceAtLeast(1)
        val resolvedSubscriberSize = subscriberSize.coerceIn(1, 20)
        val resolvedDispatchPage = dispatchPage.coerceAtLeast(1)
        val resolvedDispatchSize = dispatchSize.coerceIn(1, 20)

        val allSubscribers = emailSubscriptionPort.findAllByLatest()
        val allDispatches = subscriptionDispatchHistoryPort.findAllByLatest()
        val allSchedules = subscriptionDispatchSchedulePort.findAllByLatest()

        val subscriberSlice = allSubscribers.slicePage(resolvedSubscriberPage, resolvedSubscriberSize)
        val dispatchSlice = allDispatches.slicePage(resolvedDispatchPage, resolvedDispatchSize)

        return SubscriptionOverviewResult.create(
            totalActive = emailSubscriptionPort.countActive(),
            newsletterSubscriberCount = emailSubscriptionPort.countActiveByAudience(SubscriptionAudience.NEWSLETTER),
            issueSubscriberCount = emailSubscriptionPort.countActiveByAudience(SubscriptionAudience.IDOLGLOW_ISSUE),
            totalDispatches = subscriptionDispatchHistoryPort.count(),
            subscribers = subscriberSlice.items,
            subscriberPage = resolvedSubscriberPage,
            subscriberSize = resolvedSubscriberSize,
            subscriberTotalElements = allSubscribers.size.toLong(),
            subscriberTotalPages = subscriberSlice.totalPages,
            subscriberHasNext = subscriberSlice.hasNext,
            dispatches = dispatchSlice.items,
            dispatchRecipientCounts =
                subscriptionDispatchRecipientPort.countByDispatchIds(dispatchSlice.items.map { it.id }),
            dispatchPage = resolvedDispatchPage,
            dispatchSize = resolvedDispatchSize,
            dispatchTotalElements = allDispatches.size.toLong(),
            dispatchTotalPages = dispatchSlice.totalPages,
            dispatchHasNext = dispatchSlice.hasNext,
            schedules = allSchedules,
            latestContents = latestContents(),
        )
    }

    @Transactional
    override fun upsertDispatchSchedule(
        command: UpsertSubscriptionDispatchScheduleCommand,
    ): SubscriptionScheduleResult {
        val dispatchTime = LocalTime.parse(command.dispatchTime.trim())
        val existing = subscriptionDispatchSchedulePort.findByContentType(command.contentType)

        val saved =
            if (existing == null) {
                subscriptionDispatchSchedulePort.save(
                    SubscriptionDispatchSchedule.create(
                        contentType = command.contentType,
                        frequencyType = command.frequencyType,
                        dayOfWeek = command.dayOfWeek,
                        dispatchHour = dispatchTime.hour,
                        dispatchMinute = dispatchTime.minute,
                        active = command.active,
                    ),
                )
            } else {
                existing.update(
                    frequencyType = command.frequencyType,
                    dayOfWeek = command.dayOfWeek,
                    dispatchHour = dispatchTime.hour,
                    dispatchMinute = dispatchTime.minute,
                    active = command.active,
                )
                subscriptionDispatchSchedulePort.save(existing)
            }

        return SubscriptionScheduleResult.from(saved)
    }

    @Transactional
    override fun recordNewsletterDispatch(newsletter: Newsletter) {
        val loadedNewsletter = newsletterRepository.findBySlug(newsletter.slug) ?: return
        applicationEventPublisher.publishEvent(
            NewsletterDispatchRequestedEvent(
                slug = loadedNewsletter.slug,
                title = loadedNewsletter.title,
                summary = loadedNewsletter.summary,
                imageUrl = loadedNewsletter.imageUrl,
                publishedAt = loadedNewsletter.publishedAt,
                tags = loadedNewsletter.tags.map { it.tagName },
                paragraphs = loadedNewsletter.paragraphs.map { it.body },
                contentCreatedAt = loadedNewsletter.createdAt,
            ),
        )
    }

    @Transactional
    override fun recordIdolGlowIssueDispatch(issue: IdolGlowIssue) {
        val loadedIssue = idolglowIssueRepository.findBySlugWithArticles(issue.slug) ?: return
        applicationEventPublisher.publishEvent(
            IdolGlowIssueDispatchRequestedEvent(
                slug = loadedIssue.slug,
                volume = loadedIssue.volume,
                issueDate = loadedIssue.issueDate,
                teaser = loadedIssue.teaser,
                coverImageUrl = loadedIssue.coverImageUrl,
                articleTitles =
                    loadedIssue.articles
                        .sortedByDescending { it.createdAt ?: LocalDateTime.MIN }
                        .map { it.title },
                contentCreatedAt = loadedIssue.createdAt,
            ),
        )
    }

    private fun latestContents(): List<SubscriptionLatestContentResult> =
        buildList {
            newsletterRepository.findAllByLatest().firstOrNull()?.let { newsletter ->
                add(
                    SubscriptionLatestContentResult(
                        contentType = "NEWSLETTER",
                        contentTypeLabel = "뉴스레터",
                        title = newsletter.title,
                        slug = newsletter.slug,
                        summary = newsletter.summary,
                        publishedAt = newsletter.publishedAt.asDisplayDate(),
                    ),
                )
            }

            idolglowIssueRepository.findAllByLatest().firstOrNull()?.let { issue ->
                add(
                    SubscriptionLatestContentResult(
                        contentType = "IDOLGLOW_ISSUE",
                        contentTypeLabel = "호별보기",
                        title = "Vol.${issue.volume} 호별보기",
                        slug = issue.slug,
                        summary = issue.teaser,
                        publishedAt = issue.issueDate.asDisplayDate(),
                    ),
                )
            }
        }

    private fun <T> List<T>.slicePage(
        page: Int,
        size: Int,
    ): PageSlice<T> {
        val fromIndex = ((page - 1) * size).coerceAtMost(this.size)
        val toIndex = (fromIndex + size).coerceAtMost(this.size)
        val totalElements = this.size.toLong()
        val totalPages = if (totalElements == 0L) 0 else ((totalElements + size - 1) / size).toInt()

        return PageSlice(
            items = subList(fromIndex, toIndex),
            totalPages = totalPages,
            hasNext = toIndex < this.size,
        )
    }

    private data class PageSlice<T>(
        val items: List<T>,
        val totalPages: Int,
        val hasNext: Boolean,
    )
}

private fun LocalDate.asDisplayDate(): String = requireNotNull(IdolGlowDateTimes.toDisplay(this))
