package com.sleekydz86.idolglow.admin.support

import com.sleekydz86.idolglow.admin.application.AdminProductReviewService
import com.sleekydz86.idolglow.admin.application.AdminReviewVisibilityFilter
import com.sleekydz86.idolglow.admin.authverification.application.AuthVerificationAuditService
import com.sleekydz86.idolglow.bnr.domain.BnrListCriteria
import com.sleekydz86.idolglow.bnr.domain.BnrRepository
import com.sleekydz86.idolglow.mim.domain.MimListCriteria
import com.sleekydz86.idolglow.mim.domain.MimRepository
import com.sleekydz86.idolglow.pup.domain.PupListCriteria
import com.sleekydz86.idolglow.pup.domain.PupRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDateTime

interface AdminListPagingContract {
    val context: ApplicationContext

    private val jdbc: JdbcTemplate get() = context.getBean(JdbcTemplate::class.java)

    @BeforeEach
    fun seedRows() {
        removeRows()
        jdbc.update(INSERT_DOMAIN, MARK)
        jdbc.update(INSERT_PRODUCT, PRODUCT)
        val productId = jdbc.queryForObject("select id from products where name = ?", Long::class.java, PRODUCT)
        val reviews = (1L..ROWS).map { arrayOf<Any?>(productId, USER_BASE + it, content(it), timeOf(it), hiddenAt(it)) }
        insertAll(INSERT_REVIEW, reviews)
        insertAll(INSERT_AUDIT, (1L..ROWS).map { arrayOf<Any?>(typeOf(it), "$it$MARK", timeOf(it)) })
        CONTENT_TABLES.forEach { (table, columns) ->
            val (key, name) = columns
            insertAll(
                "insert into $table ($key, domain_id, $name, frst_regist_pnttm) values (?, 'kr', ?, ?)",
                (1L..ROWS).map { arrayOf<Any?>(keyOf(it), content(it), timeOf(it)) },
            )
        }
    }

    private fun insertAll(
        sql: String,
        rows: List<Array<Any?>>,
    ) = rows.forEach { jdbc.update(sql, *it) }

    @AfterEach
    fun removeRows() {
        jdbc.update("delete from product_reviews where content like ?", "%$MARK%")
        jdbc.update("delete from products where name = ?", PRODUCT)
        jdbc.update("delete from auth_verification_audit_logs where email like ?", "%$MARK%")
        CONTENT_TABLES.forEach { (table, columns) ->
            jdbc.update("delete from $table where ${columns.second} like ?", "%$MARK%")
        }
        jdbc.update("delete from tb_domain_list where domain_nm = ?", MARK)
    }

    @DisplayName("상품 후기 목록은 같은 시각이 많아도 쪽을 넘길 때 겹치거나 빠지지 않고 최신순을 지킨다")
    @Test
    fun reviewsArePagedOnce() {
        // given
        val expected = ids("product_reviews", "id", "created_at", "content like '%$MARK%'")
        val visible = ids("product_reviews", "id", "created_at", "content like '%$MARK%' and hidden_at is null")
        val searched = ids("product_reviews", "id", "created_at", "content like '%$ODD $MARK%'")

        // when
        val all = walk { reviews(it, MARK, AdminReviewVisibilityFilter.ALL) }
        val shown = walk { reviews(it, MARK, AdminReviewVisibilityFilter.VISIBLE) }
        val found = walk { reviews(it, "$ODD $MARK", AdminReviewVisibilityFilter.ALL) }

        // then
        assertEquals(listOf(expected, visible, searched), listOf(all, shown, found))
        assertEquals(listOf(ROWS.toInt(), 200, 150), listOf(all.size, shown.size, found.size))
    }

    @DisplayName("본인 인증 기록은 같은 시각이 많아도 쪽을 넘길 때 겹치거나 빠지지 않고 최신순을 지킨다")
    @Test
    fun auditLogsArePagedOnce() {
        // given
        val service = context.getBean(AuthVerificationAuditService::class.java)
        val expected = ids(AUDIT, "id", "created_at", "email like '%$MARK%'")
        val typed = ids(AUDIT, "id", "created_at", "email like '%$MARK%' and verification_type = '$ODD_TYPE'")

        // when
        val all = walk { page -> service.findPage(page, SIZE, null, MARK).logs.map { it.id } }
        val filtered = walk { page -> service.findPage(page, SIZE, ODD_TYPE, MARK).logs.map { it.id } }

        // then
        assertEquals(listOf(expected, typed), listOf(all, filtered))
        assertEquals(listOf(ROWS.toInt(), 150), listOf(all.size, filtered.size))
    }

    @DisplayName("배너와 팝업과 메인 이미지 목록은 같은 시각이 많아도 쪽을 넘길 때 겹치거나 빠지지 않고 최신순을 지킨다")
    @Test
    fun contentsArePagedOnce() {
        // given
        val expected = CONTENT_TABLES.map { (table, columns) -> expectedKeys(table, columns, MARK) }

        // when
        val walked = listOf(walk { banners(it, MARK) }, walk { popups(it, MARK) }, walk { images(it, MARK) })

        // then
        assertEquals(expected, walked)
        assertEquals(List(3) { ROWS.toInt() }, walked.map { it.size })
    }

    @DisplayName("배너와 팝업과 메인 이미지를 검색해도 찾은 것만 한 번씩 최신순으로 나온다")
    @Test
    fun searchedContentsArePagedOnce() {
        // given
        val keyword = "$ODD $MARK"
        val expected = CONTENT_TABLES.map { (table, columns) -> expectedKeys(table, columns, keyword) }

        // when
        val walked =
            listOf(walk { banners(it, keyword) }, walk { popups(it, keyword) }, walk { images(it, keyword) })

        // then
        assertEquals(expected, walked)
        assertEquals(List(3) { 150 }, walked.map { it.size })
    }

    private fun reviews(
        page: Int,
        keyword: String,
        visibility: AdminReviewVisibilityFilter,
    ): List<Long> =
        context
            .getBean(AdminProductReviewService::class.java)
            .findReviews(keyword, visibility, page, SIZE)
            .reviews
            .map { it.reviewId }

    private fun banners(
        page: Int,
        keyword: String,
    ): List<String> =
        context
            .getBean(BnrRepository::class.java)
            .findList(BnrListCriteria(page, SIZE, "kr", "name", keyword))
            .map { it.bannerId }

    private fun popups(
        page: Int,
        keyword: String,
    ): List<String> =
        context
            .getBean(PupRepository::class.java)
            .findList(PupListCriteria(page, SIZE, "kr", "title", keyword))
            .map { it.popupId }

    private fun images(
        page: Int,
        keyword: String,
    ): List<String> =
        context
            .getBean(MimRepository::class.java)
            .findList(MimListCriteria(page, SIZE, "kr", "name", keyword))
            .map { it.imageId }

    private fun <T> walk(page: (Int) -> List<T>): List<T> =
        generateSequence(1) { it + 1 }.map(page).takeWhile { it.isNotEmpty() }.flatten().toList()

    private fun ids(
        table: String,
        key: String,
        time: String,
        condition: String,
    ): List<Long> =
        jdbc.queryForList("select $key from $table where $condition order by $time desc, $key desc", Long::class.java)

    private fun expectedKeys(
        table: String,
        columns: Pair<String, String>,
        keyword: String,
    ): List<String> =
        jdbc.queryForList(
            "select ${columns.first} from $table where ${columns.second} like ? " +
                "order by frst_regist_pnttm desc, ${columns.first} desc",
            String::class.java,
            "%$keyword%",
        )

    private fun content(row: Long): String = if (row % 2 == 1L) "$ODD $MARK $row" else "짝수 $MARK $row"

    private fun typeOf(row: Long): String = if (row % 2 == 1L) ODD_TYPE else "PAGING_EVEN"

    private fun timeOf(row: Long): LocalDateTime = if (row <= OLDER_ROWS) BASE.minusDays(1) else BASE

    private fun hiddenAt(row: Long): LocalDateTime? = if (row % 3 == 0L) BASE else null

    private fun keyOf(row: Long): String = "PG${(row * 7919 % 100_003).toString().padStart(6, '0')}"

    companion object {
        private const val MARK = "쪽넘김시험"
        private const val ODD = "홀수"
        private const val ODD_TYPE = "PAGING_ODD"
        private const val PRODUCT = "쪽넘김시험 상품"
        private const val AUDIT = "auth_verification_audit_logs"
        private const val ROWS = 300L
        private const val OLDER_ROWS = 20L
        private const val USER_BASE = 9_000_000L
        private const val SIZE = 7
        private val BASE: LocalDateTime = LocalDateTime.of(2027, 1, 1, 9, 0)
        private val CONTENT_TABLES =
            listOf(
                "tb_banner" to ("banner_id" to "banner_nm"),
                "tb_popup_manage" to ("popup_id" to "popup_sj_nm"),
                "tb_main_image" to ("image_id" to "image_nm"),
            )
        private const val INSERT_DOMAIN =
            "insert into tb_domain_list (domain_id, domain_nm, use_at, actvty_at, sort_seq) " +
                "select 'kr', ?, 'Y', 'Y', 0 where not exists (select 1 from tb_domain_list where domain_id = 'kr')"
        private const val INSERT_PRODUCT =
            "insert into products (name, description, base_price, review_count, rating_sum, wish_count, " +
                "is_recommended, recommendation_score, product_kind, slot_capacity, per_member_limit, created_at, " +
                "updated_at) values (?, '시험', 10000, 0, 0, 0, false, 0, 'PLACE', 1, 1, now(), now())"
        private const val INSERT_REVIEW =
            "insert into product_reviews (product_id, user_id, rating, content, created_at, updated_at, hidden_at, " +
                "helpful_count) values (?, ?, 5, ?, ?, now(), ?, 0)"
        private const val INSERT_AUDIT =
            "insert into auth_verification_audit_logs (verification_type, email, ip_address, success, created_at) " +
                "values (?, ?, '127.0.0.1', true, ?)"
    }
}
