package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlacePair
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePlaceProjectionReadPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchivePublishedPlaceRow
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveReadRoutePort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveMetaProjection
import com.sleekydz86.idolglow.archive.domain.ArchiveReadRoute
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet

@Repository
class ArchivePlaceProjectionReadAdapter(
    private val jdbcTemplate: JdbcTemplate,
    private val entityManager: EntityManager,
) : ArchivePlaceProjectionReadPort {
    override fun findPublishedRows(kind: ArchiveGuidePlaceKind): List<ArchivePublishedPlaceRow> =
        jdbcTemplate.query(PUBLISHED_ROWS, { rs, _ -> publishedRow(rs) }, kind.name)

    override fun findPairs(kind: ArchiveGuidePlaceKind): List<ArchivePlacePair> =
        entityManager
            .createQuery(PAIRS, Array<Any?>::class.java)
            .setParameter("kind", kind)
            .setParameter("type", ArchiveTargetType.GUIDE_PLACE)
            .resultList
            .map { ArchivePlacePair(it[0] as ArchiveGuidePlace, it[1] as ArchiveMetaProjection?) }
            .onEach(::release)

    override fun findOrphans(kind: ArchiveGuidePlaceKind): List<ArchiveMetaProjection> =
        entityManager
            .createQuery(ORPHANS, ArchiveMetaProjection::class.java)
            .setParameter("kind", kind.name)
            .setParameter("type", ArchiveTargetType.GUIDE_PLACE)
            .resultList
            .onEach(entityManager::detach)

    private fun release(pair: ArchivePlacePair) {
        entityManager.detach(pair.place)
        pair.projection?.let(entityManager::detach)
    }

    private fun publishedRow(rs: ResultSet): ArchivePublishedPlaceRow =
        ArchivePublishedPlaceRow(
            placeId = rs.getLong("place_id"),
            originalVersion = rs.getLong("original_version"),
            projectedVersion = rs.getLong("projected_version").takeUnless { rs.wasNull() },
            deleted = rs.getBoolean("deleted"),
            content = rs.getString("content"),
        )

    companion object {
        private const val PUBLISHED_ROWS =
            "SELECT place.id AS place_id, place.version AS original_version, " +
                "projection.version AS projected_version, projection.deleted AS deleted, " +
                "projection.content AS content " +
                "FROM archive_guide_places place " +
                "LEFT JOIN archive_meta_projection projection " +
                "ON projection.target_type = 'GUIDE_PLACE' AND projection.target_id = place.id " +
                "WHERE place.kind = ? AND place.status = 'PUBLISHED' " +
                "ORDER BY place.display_order, place.id"

        private const val PAIRS =
            "select place, projection from ArchiveGuidePlace place " +
                "left join ArchiveMetaProjection projection " +
                "on projection.targetType = :type and projection.targetId = place.id " +
                "where place.kind = :kind order by place.displayOrder, place.id"

        private const val ORPHANS =
            "select projection from ArchiveMetaProjection projection " +
                "where projection.targetType = :type and projection.archiveSubMenu = :kind " +
                "and projection.deleted = false " +
                "and not exists (select place.id from ArchiveGuidePlace place where place.id = projection.targetId) " +
                "order by projection.targetId"
    }
}

@Repository
class ArchiveReadRouteAdapter(
    private val jdbcTemplate: JdbcTemplate,
    private val entityManager: EntityManager,
) : ArchiveReadRoutePort {
    override fun currentSource(kind: ArchiveGuidePlaceKind): ArchiveReadSource =
        jdbcTemplate
            .queryForList("SELECT source FROM archive_read_route WHERE kind = ?", String::class.java, kind.name)
            .firstOrNull()
            ?.let(ArchiveReadSource::ofCode)
            ?: ArchiveReadSource.ORIGINAL

    override fun findAll(): List<ArchiveReadRoute> =
        entityManager.createQuery("select route from ArchiveReadRoute route", ArchiveReadRoute::class.java).resultList

    override fun findForUpdate(kind: ArchiveGuidePlaceKind): ArchiveReadRoute? =
        entityManager.find(ArchiveReadRoute::class.java, kind, LockModeType.PESSIMISTIC_WRITE)

    override fun insert(route: ArchiveReadRoute): ArchiveReadRoute {
        entityManager.persist(route)
        entityManager.flush()
        return route
    }

    override fun storeChange() {
        entityManager.flush()
    }
}
