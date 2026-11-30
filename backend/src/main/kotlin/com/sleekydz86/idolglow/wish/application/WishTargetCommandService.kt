package com.sleekydz86.idolglow.wish.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.wish.WishExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.luckydraw.domain.LuckyDraw
import com.sleekydz86.idolglow.luckydraw.infrastructure.LuckyDrawJpaRepository
import com.sleekydz86.idolglow.wish.application.dto.EventInfoWishCommand
import com.sleekydz86.idolglow.wish.application.dto.WishToggleResponse
import com.sleekydz86.idolglow.wish.domain.EventInfoWish
import com.sleekydz86.idolglow.wish.domain.LuckyDrawWish
import com.sleekydz86.idolglow.wish.infrastructure.EventInfoWishJpaRepository
import com.sleekydz86.idolglow.wish.infrastructure.LuckyDrawWishJpaRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.LocalDateTime

@Transactional
@Service
class WishTargetCommandService(
    private val eventInfoWishRepository: EventInfoWishJpaRepository,
    private val luckyDrawWishRepository: LuckyDrawWishJpaRepository,
    private val luckyDrawRepository: LuckyDrawJpaRepository,
) {
    fun toggleEventInfo(
        userId: Long,
        command: EventInfoWishCommand,
        today: LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE),
    ): WishToggleResponse {
        val eventKey = EventInfoWish.eventKeyOf(command.source, command.contentId)
        val existing = eventInfoWishRepository.findByUserIdAndEventKey(userId, eventKey)
        if (existing != null) {
            eventInfoWishRepository.delete(existing)
            return WishToggleResponse(existing.id, false)
        }
        val wish = newEventInfoWish(userId, eventKey, command)
        if (wish.isEnded(today)) throw CustomException(WishExceptionType.TARGET_ENDED)
        val saved = eventInfoWishRepository.saveAndFlush(wish)
        return WishToggleResponse(saved.id, true)
    }

    fun toggleLuckyDraw(
        userId: Long,
        luckyDrawId: Long,
        now: LocalDateTime = LocalDateTime.now(IdolGlowDateTimes.ZONE),
    ): WishToggleResponse {
        val draw = loadLuckyDraw(luckyDrawId)
        val existing = luckyDrawWishRepository.findByUserIdAndLuckyDrawId(userId, luckyDrawId)
        if (existing != null) {
            luckyDrawWishRepository.delete(existing)
            return WishToggleResponse(existing.id, false)
        }
        if (draw.isEntryEnded(now)) throw CustomException(WishExceptionType.TARGET_ENDED)
        val saved = luckyDrawWishRepository.saveAndFlush(LuckyDrawWish(userId = userId, luckyDraw = draw))
        return WishToggleResponse(saved.id, true)
    }

    private fun newEventInfoWish(
        userId: Long,
        eventKey: String,
        command: EventInfoWishCommand,
    ): EventInfoWish =
        EventInfoWish(
            userId = userId,
            eventKey = eventKey,
            title = EventInfoWish.normalizeTitle(command.title),
            imageUrl = EventInfoWish.normalizeImageUrl(command.imageUrl),
            startsOn = EventInfoWish.parseDate(command.startDate),
            endsOn = EventInfoWish.parseDate(command.endDate),
        )

    private fun loadLuckyDraw(luckyDrawId: Long): LuckyDraw =
        luckyDrawRepository.findById(luckyDrawId).orElseThrow {
            EntityNotFoundException("ID가 $luckyDrawId 인 응모 행사를 찾을 수 없습니다.")
        }
}
