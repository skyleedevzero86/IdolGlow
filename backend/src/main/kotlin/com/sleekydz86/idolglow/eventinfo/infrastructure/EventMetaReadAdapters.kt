package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaReadPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventReadRoutePort
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaProjection
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaReadRow
import com.sleekydz86.idolglow.eventinfo.domain.EventReadRoute
import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
class EventMetaReadAdapter(
    private val entityManager: EntityManager,
) : EventMetaReadPort {
    override fun findChangedAfter(
        updatedAt: LocalDateTime,
        globalId: String,
        until: LocalDateTime,
        limit: Int,
    ): List<EventMetaReadRow> =
        entityManager
            .createQuery(CHANGED_ROWS, Array<Any?>::class.java)
            .setParameter("updatedAt", updatedAt)
            .setParameter("globalId", globalId)
            .setParameter("until", until)
            .setMaxResults(limit)
            .resultList
            .map(::row)

    override fun find(globalId: String): EventMetaReadRow? =
        entityManager
            .createQuery(ONE_ROW, Array<Any?>::class.java)
            .setParameter("globalId", globalId)
            .resultList
            .firstOrNull()
            ?.let(::row)

    override fun countBehind(): Long = entityManager.createQuery(BEHIND, Long::class.javaObjectType).singleResult

    override fun countOrphans(): Long = entityManager.createQuery(ORPHANS, Long::class.javaObjectType).singleResult

    private fun row(columns: Array<Any?>): EventMetaReadRow =
        EventMetaReadRow(
            globalId = columns[0] as String,
            metaVersion = columns[1] as Long,
            updatedAt = columns[2] as LocalDateTime?,
            projection = columns[3] as EventMetaProjection?,
        )

    companion object {
        private const val JOINED =
            "from EventMaster m left join EventMetaProjection p on p.globalId = m.globalId "
        private const val ROWS = "select m.globalId, m.metaVersion, m.updatedAt, p " + JOINED
        private const val ONE_ROW = ROWS + "where m.globalId = :globalId"
        private const val CHANGED_ROWS =
            ROWS +
                "where (m.updatedAt > :updatedAt or (m.updatedAt = :updatedAt and m.globalId > :globalId)) " +
                "and m.updatedAt <= :until order by m.updatedAt asc, m.globalId asc"
        private const val BEHIND =
            "select count(m) " + JOINED + "where p.globalId is null or p.metaVersion <> m.metaVersion"
        private const val ORPHANS =
            "select count(p) from EventMetaProjection p " +
                "where not exists (select m.id from EventMaster m where m.globalId = p.globalId)"
    }
}

@Repository
class EventReadRouteAdapter(
    private val jdbcTemplate: JdbcTemplate,
    private val entityManager: EntityManager,
) : EventReadRoutePort {
    override fun currentSource(): EventReadSource =
        jdbcTemplate
            .queryForList(CURRENT, String::class.java, EventReadRoute.PARTNER_FEED)
            .firstOrNull()
            ?.let(EventReadSource::ofCode)
            ?: EventReadSource.ORIGINAL

    override fun find(): EventReadRoute? =
        entityManager.find(EventReadRoute::class.java, EventReadRoute.PARTNER_FEED)

    override fun findForUpdate(): EventReadRoute? =
        entityManager.find(EventReadRoute::class.java, EventReadRoute.PARTNER_FEED, LockModeType.PESSIMISTIC_WRITE)

    override fun insert(route: EventReadRoute): EventReadRoute {
        entityManager.persist(route)
        entityManager.flush()
        return route
    }

    override fun storeChange() {
        entityManager.flush()
    }

    companion object {
        private const val CURRENT = "SELECT source FROM event_read_route WHERE scope = ?"
    }
}
