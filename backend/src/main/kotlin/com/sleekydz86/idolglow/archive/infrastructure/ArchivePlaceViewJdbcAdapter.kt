package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewCount
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRepository
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.time.LocalDate

@Repository
class ArchivePlaceViewJdbcAdapter(
    private val jdbc: NamedParameterJdbcTemplate,
) : ArchivePlaceViewRepository {
    override fun increment(
        date: LocalDate,
        placeId: Long,
        locale: String,
    ) {
        val params =
            MapSqlParameterSource()
                .addValue("date", date)
                .addValue("placeId", placeId)
                .addValue("locale", locale)
        if (jdbc.update(UPDATE_SQL, params) > 0) return
        try {
            jdbc.update(INSERT_SQL, params)
        } catch (e: DuplicateKeyException) {
            if (jdbc.update(UPDATE_SQL, params) == 0) throw e
        }
    }

    override fun topPlaces(
        kind: ArchiveGuidePlaceKind,
        locale: String,
        from: LocalDate,
        limit: Int,
    ): List<ArchivePlaceViewCount> =
        jdbc.query(TOP_SQL, params(kind, locale).addValue("from", from).addValue("limit", limit)) { rs, _ ->
            ArchivePlaceViewCount(rs.getLong("place_id"), rs.getLong("views"))
        }

    override fun totalViews(
        kind: ArchiveGuidePlaceKind,
        locale: String,
        from: LocalDate,
    ): Long = jdbc.queryForObject(TOTAL_SQL, params(kind, locale).addValue("from", from), Long::class.java) ?: 0L

    override fun firstViewDate(
        kind: ArchiveGuidePlaceKind,
        locale: String,
    ): LocalDate? =
        jdbc.queryForObject(FIRST_SQL, params(kind, locale), java.sql.Date::class.java)?.toLocalDate()

    private fun params(
        kind: ArchiveGuidePlaceKind,
        locale: String,
    ): MapSqlParameterSource =
        MapSqlParameterSource()
            .addValue("kind", kind.name)
            .addValue("locale", locale)

    private companion object {
        const val UPDATE_SQL =
            "UPDATE archive_place_daily_views SET view_count = view_count + 1 " +
                "WHERE view_date = :date AND place_id = :placeId AND locale = :locale"
        const val INSERT_SQL =
            "INSERT INTO archive_place_daily_views (view_date, place_id, locale, view_count) " +
                "VALUES (:date, :placeId, :locale, 1)"
        const val PUBLISHED_OF_KIND =
            "JOIN archive_guide_places g ON g.id = v.place_id AND g.kind = :kind AND g.status = 'PUBLISHED' "
        const val TOP_SQL =
            "SELECT v.place_id, SUM(v.view_count) AS views FROM archive_place_daily_views v " + PUBLISHED_OF_KIND +
                "WHERE v.locale = :locale AND v.view_date >= :from " +
                "GROUP BY v.place_id ORDER BY views DESC, v.place_id ASC LIMIT :limit"
        const val TOTAL_SQL =
            "SELECT COALESCE(SUM(v.view_count), 0) FROM archive_place_daily_views v " + PUBLISHED_OF_KIND +
                "WHERE v.locale = :locale AND v.view_date >= :from"
        const val FIRST_SQL =
            "SELECT MIN(v.view_date) FROM archive_place_daily_views v " +
                "JOIN archive_guide_places g ON g.id = v.place_id AND g.kind = :kind WHERE v.locale = :locale"
    }
}
