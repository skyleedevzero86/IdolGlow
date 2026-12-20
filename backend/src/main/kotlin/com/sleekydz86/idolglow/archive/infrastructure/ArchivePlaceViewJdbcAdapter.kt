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
    override fun ensureDailyRow(
        date: LocalDate,
        placeId: Long,
        locale: String,
    ) {
        val params = dayParams(date, placeId, locale)
        if (jdbc.queryForObject(EXISTS_SQL, params, Int::class.java) != 0) return
        try {
            jdbc.update(INSERT_SQL, params)
        } catch (_: DuplicateKeyException) {
            return
        }
    }

    override fun addOneView(
        date: LocalDate,
        placeId: Long,
        locale: String,
    ): Boolean = jdbc.update(UPDATE_SQL, dayParams(date, placeId, locale)) == 1

    override fun markFirstView(
        date: LocalDate,
        visitorHash: String,
        placeId: Long,
        locale: String,
    ): Boolean {
        val params = dayParams(date, placeId, locale).addValue("visitorHash", visitorHash)
        return try {
            jdbc.update(MARK_SQL, params) == 1
        } catch (_: DuplicateKeyException) {
            false
        }
    }

    override fun deleteMarksBefore(date: LocalDate): Int =
        jdbc.update(DELETE_MARKS_SQL, MapSqlParameterSource().addValue("date", date))

    private fun dayParams(
        date: LocalDate,
        placeId: Long,
        locale: String,
    ): MapSqlParameterSource =
        MapSqlParameterSource()
            .addValue("date", date)
            .addValue("placeId", placeId)
            .addValue("locale", locale)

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
                "VALUES (:date, :placeId, :locale, 0)"
        const val EXISTS_SQL =
            "SELECT COUNT(*) FROM archive_place_daily_views " +
                "WHERE view_date = :date AND place_id = :placeId AND locale = :locale"
        const val MARK_SQL =
            "INSERT INTO archive_place_view_marks (view_date, visitor_hash, place_id, locale) " +
                "VALUES (:date, :visitorHash, :placeId, :locale)"
        const val DELETE_MARKS_SQL = "DELETE FROM archive_place_view_marks WHERE view_date < :date"
        const val PUBLISHED_OF_KIND =
            "JOIN archive_guide_places g ON g.id = v.place_id AND g.kind = :kind AND g.status = 'PUBLISHED' "
        const val TOP_SQL =
            "SELECT v.place_id, SUM(v.view_count) AS views FROM archive_place_daily_views v " + PUBLISHED_OF_KIND +
                "WHERE v.locale = :locale AND v.view_date >= :from AND v.view_count > 0 " +
                "GROUP BY v.place_id ORDER BY views DESC, v.place_id ASC LIMIT :limit"
        const val TOTAL_SQL =
            "SELECT COALESCE(SUM(v.view_count), 0) FROM archive_place_daily_views v " + PUBLISHED_OF_KIND +
                "WHERE v.locale = :locale AND v.view_date >= :from"
        const val FIRST_SQL =
            "SELECT MIN(v.view_date) FROM archive_place_daily_views v " +
                "JOIN archive_guide_places g ON g.id = v.place_id AND g.kind = :kind " +
                "WHERE v.locale = :locale AND v.view_count > 0"
    }
}
