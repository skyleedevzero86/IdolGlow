package com.sleekydz86.idolglow.productpackage.product.infrastructure

import com.sleekydz86.idolglow.productpackage.product.domain.ProductSort
import com.sleekydz86.idolglow.productpackage.product.domain.dto.ProductSearchCriteria
import jakarta.persistence.EntityManager
import org.hibernate.query.UnknownParameterException
import org.springframework.stereotype.Repository
import javax.sql.DataSource

@Repository
@Suppress("TooManyFunctions")
class ProductSearchQueryRepository(
    private val entityManager: EntityManager,
    private val dataSource: DataSource,
) {
    private val doubleType: String by lazy {
        val productName = dataSource.connection.use { it.metaData.databaseProductName.lowercase() }
        if (productName.contains("mysql") || productName.contains("mariadb")) "DOUBLE" else "DOUBLE PRECISION"
    }

    fun findOrderedProductIds(criteria: ProductSearchCriteria): List<Long> {
        val sql =
            when {
                criteria.hotSince != null -> buildHotSortSql(criteria)
                else -> sortedSql(criteria)
            }

        @Suppress("UNCHECKED_CAST")
        val rows = createBoundQuery(sql).resultList as List<Number>
        return rows.map { it.toLong() }
    }

    private fun sortedSql(criteria: ProductSearchCriteria): BuiltSql =
        when (criteria.sort) {
            ProductSort.NEWEST -> buildNewestSql(criteria)
            ProductSort.POPULARITY -> buildAggregateSortSql(criteria, AggregateSortMode.POPULARITY)
            ProductSort.RATING -> buildAggregateSortSql(criteria, AggregateSortMode.RATING)
            ProductSort.REVIEW_COUNT -> buildAggregateSortSql(criteria, AggregateSortMode.REVIEW_COUNT)
            ProductSort.DISTANCE -> buildDistanceSortSql(criteria)
        }

    private fun buildHotSortSql(c: ProductSearchCriteria): BuiltSql {
        val params =
            linkedMapOf<String, Any>(
                "size" to c.size,
                "offset" to c.offset,
            )
        val join = locationJoinClause(c)
        val filter = filterWhereClause(c, params)
        val geo = geoWhereClause(c, params)
        val sql =
            """
            SELECT t.pid FROM (
                SELECT p.id AS pid,
                    (SELECT COUNT(*) FROM wishes hw WHERE hw.product_id = p.id AND hw.created_at >= :hotSince) AS hc,
                    p.wish_count AS wc
                FROM products p
                $join
                WHERE 1 = 1
                $filter
                $geo
            ) t
            ORDER BY t.hc DESC, t.wc DESC, t.pid DESC
            LIMIT :size OFFSET :offset
            """.trimIndent()
        return BuiltSql(sql, params)
    }

    fun countProducts(criteria: ProductSearchCriteria): Long {
        val params = linkedMapOf<String, Any>()
        val join = locationJoinClause(criteria)
        val filter = filterWhereClause(criteria, params)
        val geo = geoWhereClause(criteria, params)
        val sql =
            """
            SELECT COUNT(*)
            FROM products p
            $join
            WHERE 1 = 1
            $filter
            $geo
            """.trimIndent()
        return (createBoundQuery(BuiltSql(sql, params)).singleResult as Number).toLong()
    }

    private fun createBoundQuery(sql: BuiltSql): jakarta.persistence.Query =
        entityManager.createNativeQuery(sql.sql).also { q ->
            val declaredParams = q.parameters.mapNotNull { it.name }.toSet()
            sql.params.forEach { (k, v) ->
                if (k in declaredParams) {
                    bindIfPresent(q, k, v)
                }
            }
        }

    private fun bindIfPresent(
        query: jakarta.persistence.Query,
        name: String,
        value: Any,
    ) {
        try {
            query.setParameter(name, value)
        } catch (ex: IllegalArgumentException) {
            val msg = ex.message.orEmpty()
            if (msg.contains("No parameter named")) return
            throw ex
        } catch (_: UnknownParameterException) {
            return
        }
    }

    private data class BuiltSql(
        val sql: String,
        val params: Map<String, Any>,
    )

    private fun buildNewestSql(c: ProductSearchCriteria): BuiltSql {
        val params =
            linkedMapOf<String, Any>(
                "size" to c.size,
                "lastIdBound" to (c.lastId ?: Long.MAX_VALUE),
            )
        val join = locationJoinClause(c)
        val filter = filterWhereClause(c, params)
        val geo = geoWhereClause(c, params)
        val sql =
            """
            SELECT p.id
            FROM products p
            $join
            WHERE 1 = 1
            $filter
            $geo
            AND p.id < :lastIdBound
            ORDER BY p.id DESC
            LIMIT :size
            """.trimIndent()
        return BuiltSql(sql, params)
    }

    private fun buildDistanceSortSql(c: ProductSearchCriteria): BuiltSql {
        val params =
            linkedMapOf<String, Any>(
                "size" to c.size,
                "offset" to c.offset,
                "nearLat" to c.nearLatitude!!.toDouble(),
                "nearLng" to c.nearLongitude!!.toDouble(),
            )
        val filter = filterWhereClause(c, params)
        val radiusSql = radiusWhereClause(c, params)
        val sql =
            """
            SELECT t.pid FROM (
                SELECT p.id AS pid,
                    ${distanceExpr()} AS dm
                FROM products p
                INNER JOIN product_locations pl ON pl.product_id = p.id
                WHERE 1 = 1
                $filter
                $radiusSql
            ) t
            WHERE t.dm IS NOT NULL
            ORDER BY t.dm ASC, t.pid DESC
            LIMIT :size OFFSET :offset
            """.trimIndent()
        return BuiltSql(sql, params)
    }

    private enum class AggregateSortMode {
        POPULARITY,
        RATING,
        REVIEW_COUNT,
    }

    private fun buildAggregateSortSql(
        c: ProductSearchCriteria,
        mode: AggregateSortMode,
    ): BuiltSql {
        val params =
            linkedMapOf<String, Any>(
                "size" to c.size,
                "offset" to c.offset,
            )
        val join = locationJoinClause(c)
        val filter = filterWhereClause(c, params)
        val geo = geoWhereClause(c, params)
        val orderBy =
            when (mode) {
                AggregateSortMode.POPULARITY ->
                    "t.wc DESC, t.ar DESC, t.rc DESC, t.pid DESC"
                AggregateSortMode.RATING ->
                    "t.ar DESC, t.rc DESC, t.wc DESC, t.pid DESC"
                AggregateSortMode.REVIEW_COUNT ->
                    "t.rc DESC, t.ar DESC, t.wc DESC, t.pid DESC"
            }
        val sql =
            """
            SELECT t.pid FROM (
                SELECT p.id AS pid,
                    p.wish_count AS wc,
                    (CASE WHEN p.review_count = 0 THEN 0 ELSE CAST(p.rating_sum AS $doubleType) / p.review_count END) AS ar,
                    p.review_count AS rc
                FROM products p
                $join
                WHERE 1 = 1
                $filter
                $geo
            ) t
            ORDER BY $orderBy
            LIMIT :size OFFSET :offset
            """.trimIndent()
        return BuiltSql(sql, params)
    }

    private fun locationJoinClause(c: ProductSearchCriteria): String {
        if (!c.needsLocationJoin) return ""
        val inner = c.sort == ProductSort.DISTANCE || c.applyRadiusFilter
        return if (inner) {
            " INNER JOIN product_locations pl ON pl.product_id = p.id "
        } else {
            " LEFT JOIN product_locations pl ON pl.product_id = p.id "
        }
    }

    private fun geoWhereClause(
        c: ProductSearchCriteria,
        params: MutableMap<String, Any>,
    ): String {
        if (!c.needsLocationJoin) return ""
        if (!c.applyRadiusFilter) return ""
        params["nearLat"] = c.nearLatitude!!.toDouble()
        params["nearLng"] = c.nearLongitude!!.toDouble()
        params["radiusMeters"] = c.radiusMeters!!.toDouble()
        return " AND (${distanceExpr()}) <= :radiusMeters "
    }

    private fun radiusWhereClause(
        c: ProductSearchCriteria,
        params: MutableMap<String, Any>,
    ): String {
        if (!c.applyRadiusFilter) return ""
        params["radiusMeters"] = c.radiusMeters!!.toDouble()
        return " AND (${distanceExpr()}) <= :radiusMeters "
    }

    private fun filterWhereClause(
        c: ProductSearchCriteria,
        params: MutableMap<String, Any>,
    ): String {
        val sb = StringBuilder()
        val kw = c.keyword?.trim()?.takeIf { it.isNotEmpty() }
        if (kw != null) {
            val pattern = "%${escapeLike(kw.lowercase())}%"
            params["keywordLike"] = pattern
            sb.append(
                """
                AND (
                  LOWER(p.name) LIKE :keywordLike ESCAPE '${LIKE_ESCAPE_CHAR}'
                  OR LOWER(p.description) LIKE :keywordLike ESCAPE '${LIKE_ESCAPE_CHAR}'
                  OR EXISTS (
                    SELECT 1 FROM product_tag ptk
                    WHERE ptk.product_id = p.id
                    AND LOWER(ptk.tag_name) LIKE :keywordLike ESCAPE '${LIKE_ESCAPE_CHAR}'
                  )
                )
                """.trimIndent(),
            )
        }
        c.minPrice?.let { mp ->
            params["minPrice"] = mp
            sb.append(
                """
                AND COALESCE((
                  SELECT MIN(o.price) FROM product_option po INNER JOIN options o ON o.id = po.option_id
                  WHERE po.product_id = p.id
                ), 0) >= :minPrice
                """.trimIndent(),
            )
        }
        c.maxPrice?.let { xp ->
            params["maxPrice"] = xp
            sb.append(
                """
                AND COALESCE((
                  SELECT MIN(o.price) FROM product_option po INNER JOIN options o ON o.id = po.option_id
                  WHERE po.product_id = p.id
                ), 0) <= :maxPrice
                """.trimIndent(),
            )
        }
        val tags = c.effectiveTagNames
        if (tags.isNotEmpty()) {
            params["tagNames"] = tags
            params["expectedTagCount"] = tags.size
            sb.append(
                """
                AND (
                  SELECT COUNT(DISTINCT ptx.tag_name)
                  FROM product_tag ptx
                  WHERE ptx.product_id = p.id AND ptx.tag_name IN (:tagNames)
                ) = :expectedTagCount
                """.trimIndent(),
            )
        }
        c.visitDate?.let { d ->
            params["visitDate"] = d
            params["now"] = c.now
            sb.append(
                """
                AND EXISTS (
                  SELECT 1 FROM reservation_slots rs
                  WHERE rs.product_id = p.id
                  AND rs.reservation_date = :visitDate
                  AND rs.is_booked = FALSE
                  AND (rs.hold_expires_at IS NULL OR rs.hold_expires_at < :now)
                )
                """.trimIndent(),
            )
        }
        if (c.reservableOnly && c.visitDate == null) {
            params["today"] = c.today
            params["now"] = c.now
            sb.append(
                """
                AND EXISTS (
                  SELECT 1 FROM reservation_slots rs2
                  WHERE rs2.product_id = p.id
                  AND rs2.reservation_date >= :today
                  AND rs2.is_booked = FALSE
                  AND (rs2.hold_expires_at IS NULL OR rs2.hold_expires_at < :now)
                )
                """.trimIndent(),
            )
        }
        sb.append(eventWhereClause(c, params))
        sb.append(wishCategoryWhereClause(c, params))
        return sb.toString()
    }

    private fun wishCategoryWhereClause(
        c: ProductSearchCriteria,
        params: MutableMap<String, Any>,
    ): String {
        val sb = StringBuilder()
        c.anyTags?.let { tags ->
            if (tags.isEmpty()) {
                sb.append(" AND 1 = 0 ")
            } else {
                params["anyTags"] = tags
                sb.append(" AND EXISTS (SELECT 1 FROM product_tag pta ")
                sb.append("WHERE pta.product_id = p.id AND pta.tag_name IN (:anyTags)) ")
            }
        }
        c.hotSince?.let { since ->
            params["hotSince"] = since
            sb.append(" AND EXISTS (SELECT 1 FROM wishes hwx ")
            sb.append("WHERE hwx.product_id = p.id AND hwx.created_at >= :hotSince) ")
        }
        return sb.toString()
    }

    private fun eventWhereClause(
        c: ProductSearchCriteria,
        params: MutableMap<String, Any>,
    ): String {
        if (!c.eventOnly) return ""
        params["eventToday"] = c.today
        return " AND p.event_starts_on <= :eventToday AND p.event_ends_on >= :eventToday "
    }

    private fun distanceExpr(): String =
        """
        (6371000 * ACOS(GREATEST(-1.0, LEAST(1.0,
          COS(RADIANS(:nearLat)) * COS(RADIANS(pl.latitude)) * COS(RADIANS(pl.longitude) - RADIANS(:nearLng))
          + SIN(RADIANS(:nearLat)) * SIN(RADIANS(pl.latitude))
        ))))
        """.trimIndent()

    private fun escapeLike(raw: String): String =
        raw
            .replace("$LIKE_ESCAPE_CHAR", "$LIKE_ESCAPE_CHAR$LIKE_ESCAPE_CHAR")
            .replace("%", "$LIKE_ESCAPE_CHAR%")
            .replace("_", "${LIKE_ESCAPE_CHAR}_")

    companion object {
        private const val LIKE_ESCAPE_CHAR = '!'
    }
}
