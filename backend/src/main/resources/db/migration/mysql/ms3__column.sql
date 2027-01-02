-- =============================================================================
-- column: 컬럼·제약·인덱스
-- -----
-- 목적
-- - 컬럼 추가·변경, 제약, 인덱스를 한 파일에 모은다.
-- 대상
-- - ms
-- 주의
-- - 새 데이터베이스는 setting, create, column, comment, insert, select 순서로 실행한다
-- - 이미 반영된 데이터베이스에는 이 묶음을 다시 실행하지 않는다
-- =============================================================================

-- 이메일 로그인·조회용
CREATE INDEX idx_users_email ON users (email);

CREATE INDEX idx_user_oauths_user_id ON user_oauths (user_id);

CREATE INDEX idx_user_oauths_provider_provider_id ON user_oauths (provider, provider_id);

CREATE INDEX idx_user_oauths_email ON user_oauths (email);

CREATE INDEX idx_product_option_product_id ON product_option (product_id);

CREATE INDEX idx_product_option_option_id ON product_option (option_id);

CREATE INDEX idx_product_tag_tag_name ON product_tag (tag_name);

CREATE INDEX idx_product_tag_product_id ON product_tag (product_id);

CREATE INDEX idx_reservation_slots_product_id ON reservation_slots (product_id);

CREATE INDEX idx_reservations_user_visit_time ON reservations (user_id, visit_date, visit_start_time);

CREATE INDEX idx_reservations_reservation_slot_id ON reservations (reservation_slot_id);

CREATE INDEX idx_product_reviews_product_id ON product_reviews (product_id);

CREATE INDEX idx_product_reviews_user_id ON product_reviews (user_id);

CREATE INDEX idx_images_aggregate ON images (aggregate_type, aggregate_id, sort_order);

CREATE INDEX idx_user_survey_user_id ON user_survey (user_id);

CREATE INDEX idx_user_survey_places_survey_id ON user_survey_places (user_survey_id);

CREATE INDEX idx_wishes_user_id ON wishes (user_id);

CREATE INDEX idx_wishes_product_id ON wishes (product_id);

CREATE INDEX idx_schedule_user_start ON schedules (user_id, start_at);

-- 예약·결제·알림·보안 확장
-- ---
-- users: ADMIN 역할 추가
-- ---
ALTER TABLE users DROP CHECK chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

-- ---
-- reservation_slots: PENDING 예약이 슬롯을 점유할 때 hold 정보
-- hold_reservation_id: 잠금을 건 예약 PK
-- hold_expires_at: hold 만료 시각
-- ---
ALTER TABLE reservation_slots ADD COLUMN hold_reservation_id BIGINT NULL COMMENT 'hold를 건 reservations.id';

ALTER TABLE reservation_slots ADD COLUMN hold_expires_at DATETIME(6) NULL COMMENT 'hold 만료 시각';

ALTER TABLE reservation_slots
    ADD CONSTRAINT fk_reservation_slots_hold_reservation FOREIGN KEY (hold_reservation_id) REFERENCES reservations (id);

-- hold 만료 스캔·조회용
CREATE INDEX idx_reservation_slots_hold ON reservation_slots (hold_reservation_id, hold_expires_at);

-- ---
-- reservations: 결제·만료·취소 도메인 필드
-- ---
ALTER TABLE reservations ADD COLUMN expires_at DATETIME(6) NULL COMMENT 'PENDING 예약 자동 만료 시각';

ALTER TABLE reservations ADD COLUMN confirmed_at DATETIME(6) NULL COMMENT '결제 성공 후 확정 시각';

ALTER TABLE reservations ADD COLUMN canceled_at DATETIME(6) NULL COMMENT '취소 시각';

ALTER TABLE reservations ADD COLUMN cancel_reason VARCHAR(40) NULL COMMENT 'USER_REQUESTED/PAYMENT_FAILED/PAYMENT_EXPIRED/ADMIN_CANCELED';

ALTER TABLE reservations
    ADD CONSTRAINT chk_reservations_cancel_reason CHECK (
        cancel_reason IS NULL OR cancel_reason IN ('USER_REQUESTED', 'PAYMENT_FAILED', 'PAYMENT_EXPIRED', 'ADMIN_CANCELED')
    );

-- 만료 배치·상태 조회용
CREATE INDEX idx_reservations_status_expires_at ON reservations (status, expires_at);

-- 상태별 후처리·모니터링용
CREATE INDEX idx_payments_status_updated_at ON payments (status, updated_at);

-- 목록 조회 미읽음 우선 등 용
CREATE INDEX idx_notifications_user_read_created ON notifications (user_id, read_at, created_at);

-- user_oauths 프로필 필드
-- OAuth 제공자가 넘긴 표시 이름
ALTER TABLE user_oauths
    ADD COLUMN profile_name VARCHAR(255) NULL COMMENT 'OAuth 프로필 표시 이름';

-- 프로필 썸네일·아바타 URL
ALTER TABLE user_oauths
    ADD COLUMN profile_image_url VARCHAR(500) NULL COMMENT 'OAuth 프로필 이미지 URL';

ALTER TABLE users
    ADD COLUMN profile_image_url VARCHAR(500) NULL COMMENT '사용자 지정 프로필 이미지 URL' AFTER nickname;

ALTER TABLE users
    ADD COLUMN password_hash VARCHAR(255) NULL COMMENT '로컬 가입 비밀번호 BCrypt, OAuth만 연동 시 NULL';

DROP INDEX idx_users_email ON users;

CREATE UNIQUE INDEX uq_users_email ON users (email);

CREATE UNIQUE INDEX uq_users_nickname ON users (nickname);

-- 리뷰 신뢰도: 예약 연동, 도움돼요, 신고/숨김

ALTER TABLE product_reviews
    ADD COLUMN reservation_id BIGINT NULL COMMENT '방문 완료 예약 FK 인증 리뷰',
    ADD COLUMN helpful_count BIGINT NOT NULL DEFAULT 0 COMMENT '도움돼요 수',
    ADD COLUMN hidden_at DATETIME(6) NULL COMMENT '비공개 처리 시각',
    ADD COLUMN hidden_reason VARCHAR(80) NULL COMMENT '숨김 사유';

ALTER TABLE product_reviews
    ADD CONSTRAINT fk_product_reviews_reservation FOREIGN KEY (reservation_id) REFERENCES reservations (id);

CREATE UNIQUE INDEX uk_product_reviews_reservation_id ON product_reviews (reservation_id);

CREATE INDEX idx_helpful_review_id ON product_review_helpful_votes (review_id);

CREATE INDEX idx_report_review_id ON product_review_reports (review_id);

CREATE INDEX idx_rsw_slot ON reservation_slot_waitlist (reservation_slot_id);

CREATE INDEX idx_rsw_user ON reservation_slot_waitlist (user_id);

-- 결제대행사 연동: payments 확장과 payment_logs, payment_refunds

ALTER TABLE payments DROP CONSTRAINT chk_payments_provider;

ALTER TABLE payments DROP CONSTRAINT chk_payments_status;

ALTER TABLE payments ADD COLUMN payment_no VARCHAR(64) NULL COMMENT '내부 결제 번호 유니크';

ALTER TABLE payments ADD COLUMN order_id VARCHAR(200) NULL COMMENT '가맹점 주문 식별자. 대행사 orderId와 맞추며 유일해야 한다';

ALTER TABLE payments ADD COLUMN payment_key VARCHAR(200) NULL COMMENT '결제대행사가 내려준 결제 건 고유 키. 승인이 끝난 뒤 채운다.';

ALTER TABLE payments ADD COLUMN order_name VARCHAR(255) NULL COMMENT '주문명. 대행사 orderName에 대응';

ALTER TABLE payments ADD COLUMN supplied_amount DECIMAL(15, 2) NULL COMMENT '공급가액';

ALTER TABLE payments ADD COLUMN vat DECIMAL(15, 2) NULL COMMENT '부가세';

ALTER TABLE payments ADD COLUMN tax_free_amount DECIMAL(15, 2) NULL COMMENT '비과세 금액';

ALTER TABLE payments ADD COLUMN currency VARCHAR(10) NULL COMMENT '통화 코드. ISO 4217 규칙을 따른다.';

ALTER TABLE payments ADD COLUMN gateway_method VARCHAR(50) NULL COMMENT '결제 수단 요약. 대행사 method에 대응';

ALTER TABLE payments ADD COLUMN gateway_type VARCHAR(50) NULL COMMENT '결제 유형 코드. NORMAL 등';

ALTER TABLE payments ADD COLUMN external_status VARCHAR(50) NULL COMMENT '대행사가 내려준 결제 상태 문자열';

ALTER TABLE payments ADD COLUMN requested_at DATETIME(6) NULL COMMENT '결제 요청 시각';

ALTER TABLE payments ADD COLUMN last_transaction_key VARCHAR(200) NULL COMMENT '마지막 거래 식별 키';

ALTER TABLE payments ADD COLUMN fail_code VARCHAR(100) NULL COMMENT '실패 코드';

ALTER TABLE payments ADD COLUMN canceled_at DATETIME(6) NULL COMMENT '전액 취소 완료 시각 내부 마킹';

ALTER TABLE payments ADD COLUMN cancel_amount DECIMAL(15, 2) NOT NULL DEFAULT 0 COMMENT '누적 취소 환불 금액';

ALTER TABLE payments ADD COLUMN card_company VARCHAR(100) NULL COMMENT '카드사 이름';

ALTER TABLE payments ADD COLUMN card_number VARCHAR(50) NULL COMMENT '마스킹된 카드번호';

ALTER TABLE payments ADD COLUMN installment_plan_months INT NULL COMMENT '할부 개월 수';

ALTER TABLE payments ADD COLUMN is_interest_free TINYINT(1) NULL COMMENT '무이자 여부';

ALTER TABLE payments ADD COLUMN virtual_account_bank VARCHAR(100) NULL COMMENT '가상계좌 은행';

ALTER TABLE payments ADD COLUMN virtual_account_number VARCHAR(100) NULL COMMENT '가상계좌 번호';

ALTER TABLE payments ADD COLUMN virtual_account_due_date DATETIME(6) NULL COMMENT '가상계좌 입금 만료 시각';

ALTER TABLE payments ADD COLUMN easy_pay_provider VARCHAR(100) NULL COMMENT '간편결제 제공자';

ALTER TABLE payments ADD COLUMN raw_response_json JSON NULL COMMENT '승인 또는 오류 응답 본문 JSON';

ALTER TABLE payments ADD COLUMN idempotency_key VARCHAR(100) NULL COMMENT '승인 요청마다 다른 중복 방지 키. 유일해야 한다';

ALTER TABLE payments MODIFY COLUMN payment_no VARCHAR(64) NOT NULL COMMENT '내부 결제 번호 유니크';

ALTER TABLE payments MODIFY COLUMN order_id VARCHAR(200) NOT NULL COMMENT '가맹점 주문 식별자. 대행사 orderId와 맞추며 유일해야 한다';

ALTER TABLE payments ADD CONSTRAINT uk_payments_payment_no UNIQUE (payment_no);

ALTER TABLE payments ADD CONSTRAINT uk_payments_order_id UNIQUE (order_id);

ALTER TABLE payments ADD CONSTRAINT uk_payments_payment_key UNIQUE (payment_key);

ALTER TABLE payments ADD CONSTRAINT uk_payments_idempotency_key UNIQUE (idempotency_key);

ALTER TABLE payments ADD CONSTRAINT chk_payments_provider CHECK (provider IN ('MOCK', 'TOSS'));

ALTER TABLE payments ADD CONSTRAINT chk_payments_status CHECK (
    status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELED', 'EXPIRED', 'REFUNDED', 'PARTIAL_CANCELED')
);

CREATE INDEX idx_payments_external_status ON payments (external_status);

ALTER TABLE payments COMMENT = '예약 단위 결제 정보와 상태 이력. 결제대행사 승인·환불·응답 본문·중복 방지 키를 담는다.';

CREATE INDEX idx_payment_logs_payment_id ON payment_logs (payment_id);

CREATE INDEX idx_payment_logs_order_id ON payment_logs (order_id);

CREATE INDEX idx_payment_logs_created_at ON payment_logs (created_at);

CREATE INDEX idx_payment_refunds_payment_id ON payment_refunds (payment_id);

CREATE INDEX idx_payment_refunds_reservation_id ON payment_refunds (reservation_id);

CREATE INDEX idx_payment_refunds_status ON payment_refunds (status);

-- 알림 설정 테이블 + 만료 예정 알림 타입
ALTER TABLE notifications DROP CHECK chk_notifications_type;

ALTER TABLE notifications ADD CONSTRAINT chk_notifications_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE'
    )
);

CREATE INDEX idx_np_user_id ON notification_preferences (user_id);

CREATE INDEX idx_admin_audit_logs_created_at ON admin_audit_logs (created_at DESC);

CREATE INDEX idx_admin_audit_logs_admin_user ON admin_audit_logs (admin_user_id);

-- 리뷰 반응·신고 테이블에 수정 시각 컬럼이 없으면 추가한다. ORM 검증과 데이터 정합성을 위해 필요하다.
-- 기존 행은 마이그레이션 시점의 CURRENT_TIMESTAMP 6 로 채우고, 이후 변경 시 애플리케이션에서 갱신한다.

ALTER TABLE product_review_helpful_votes
    ADD COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        COMMENT '레코드 마지막 수정 시각 감사·낙관적 락 등 공통 엔티티 필드';

ALTER TABLE product_review_reports
    ADD COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        COMMENT '레코드 마지막 수정 시각 감사·낙관적 락 등 공통 엔티티 필드';

-- 이슈별 기사 목록 조회
create index idx_idolglow_articles_issue_id on idolglow_articles(issue_id);

create index idx_newsletters_published_at on newsletters(published_at);

create index idx_email_subscriptions_active on email_subscriptions(active);

create index idx_subscription_dispatch_histories_dispatched_at on subscription_dispatch_histories(dispatched_at);

create index editor_documents_updated_at_idx
    on editor_documents (updated_at desc);

create index editor_documents_publication_status_idx
    on editor_documents (publication_status, updated_at desc);

create index editor_documents_url_slug_idx
    on editor_documents (url_slug);

create index editor_assets_uploaded_at_idx
    on editor_assets (uploaded_at desc);

-- 플랫폼 인증용 users 확장·비밀번호 이력·역할
ALTER TABLE users DROP CHECK chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

ALTER TABLE users ADD COLUMN account_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED'
    COMMENT '계정 승인·정지 상태 PENDING, APPROVED, REJECTED, SUSPENDED, WITHDRAWN';

ALTER TABLE users ADD COLUMN platform_username VARCHAR(50) NULL
    COMMENT '플랫폼 가입 시 로그인명 계정 복구 시 이메일과 함께 사용';

ALTER TABLE users ADD COLUMN login_fail_count INT NOT NULL DEFAULT 0
    COMMENT '연속 로그인 실패 횟수';

ALTER TABLE users ADD COLUMN account_locked_at TIMESTAMP NULL
    COMMENT '계정 잠금 처리 시각';

ALTER TABLE users ADD COLUMN password_changed_at TIMESTAMP NULL
    COMMENT '마지막 비밀번호 변경 시각';

ALTER TABLE users ADD COLUMN last_password_change_date DATE NULL
    COMMENT '당일 비밀번호 변경 횟수 집계 기준일';

ALTER TABLE users ADD COLUMN password_change_daily_count INT NOT NULL DEFAULT 0
    COMMENT '기준일 당일 비밀번호 변경 횟수';

CREATE UNIQUE INDEX uq_users_platform_username ON users (platform_username);

CREATE INDEX idx_user_password_history_user_created ON user_password_history (user_id, created_at DESC);

ALTER TABLE users DROP CHECK chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

ALTER TABLE users MODIFY COLUMN role VARCHAR(255) NOT NULL COMMENT '권한 역할 USER: 일반, ADMIN: 관리자';

create index idx_subscription_dispatch_schedules_active on subscription_dispatch_schedules (active);

CREATE INDEX idx_auth_verification_audit_logs_created_at
    ON auth_verification_audit_logs (created_at DESC, id DESC);

CREATE INDEX idx_auth_verification_audit_logs_type_created
    ON auth_verification_audit_logs (verification_type, created_at DESC, id DESC);

CREATE INDEX idx_signup_verification_tokens_email_type_status_created
    ON signup_verification_tokens (email, type, status, created_at DESC);

-- users 임시 비밀번호 발급 시각
-- User 엔티티 temporary_password_issued_at 과 동일.
-- MySQL 은 ADD COLUMN IF NOT EXISTS 가 버전에 따라 없을 수 있어 단순 ADD 만 사용한다.
ALTER TABLE users
    ADD COLUMN temporary_password_issued_at DATETIME(6) NULL
        COMMENT '플랫폼 임시 비밀번호를 마지막으로 발급한 시각. 미발급이면 NULL';

-- users: 다음 로그인에서 비밀번호를 바꾸게 할지 여부
-- 기본값은 false 이다.
ALTER TABLE users
    ADD COLUMN temporary_password_required BOOLEAN NOT NULL DEFAULT FALSE
        COMMENT '임시 비밀번호 발급 등으로 비밀번호 변경이 필요하면 1';

-- ============================================================================
-- 통합 마이그레이션 MySQL
-- ----------------------------------------------------------------------------
-- 목적
-- 1 products.base_price 컬럼 누락 시 idempotent 보정
-- 2 문항형 설문 Form → Question → Option / Submission → Answer 스키마 도입
-- 3 상품 추천 운영 플래그/점수 + latest-in-korea 수동 큐레이션 테이블
--
-- 설계 메모
-- - 테이블 책임 단위 분리 + FK·인덱스로 정합성·조회 성능 확보
-- - CREATE IF NOT EXISTS 로 배포 리스크 최소화
-- - 추천 컬럼·latest-korea: ADD + UPDATE 백필 + MODIFY 로 NOT NULL 정합
-- ============================================================================

-- ----------------------------------------------------------------------------
-- [A] products — 가격 컬럼
-- ----------------------------------------------------------------------------

-- base_price 는 통합 스키마의 products 에 이미 있다. MySQL 은 ADD COLUMN 를 지원하지 않아 다시 추가하지 않는다.

-- ----------------------------------------------------------------------------
-- [A2] products — 추천 운영 컬럼 + latest-in-korea 큐레이션
-- ----------------------------------------------------------------------------

ALTER TABLE products
    ADD COLUMN is_recommended BOOLEAN NOT NULL DEFAULT FALSE COMMENT '관리자 추천 노출 여부';

ALTER TABLE products
    ADD COLUMN recommendation_score INT NOT NULL DEFAULT 0 COMMENT '관리자 수동 추천 점수 높을수록 우선';

ALTER TABLE products
    MODIFY COLUMN is_recommended BOOLEAN NOT NULL DEFAULT FALSE COMMENT '관리자 추천 노출 여부';

ALTER TABLE products
    MODIFY COLUMN recommendation_score INT NOT NULL DEFAULT 0 COMMENT '관리자 수동 추천 점수 높을수록 우선';

CREATE INDEX idx_latest_korea_product_id
    ON product_latest_korea_recommendation(product_id);

-- ----------------------------------------------------------------------------
-- [C] structured survey — 테이블·컬럼 코멘트 MySQL: MODIFY + TABLE COMMENT
-- ----------------------------------------------------------------------------

ALTER TABLE survey_form
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '설문지 PK',
    MODIFY COLUMN title VARCHAR(200) NOT NULL COMMENT '설문지 제목',
    MODIFY COLUMN description TEXT NULL COMMENT '설문지 설명',
    MODIFY COLUMN active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '활성화 여부 true=현재 운영 설문',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '수정 시각';

ALTER TABLE survey_form COMMENT = '설문지 메타 정보 제목/설명/활성 상태';

ALTER TABLE survey_question
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '문항 PK',
    MODIFY COLUMN survey_form_id BIGINT NOT NULL COMMENT '소속 설문지 ID FK',
    MODIFY COLUMN display_order INT NOT NULL COMMENT '설문 화면 노출 순서',
    MODIFY COLUMN title VARCHAR(300) NOT NULL COMMENT '문항 제목',
    MODIFY COLUMN description TEXT NULL COMMENT '문항 부가 설명',
    MODIFY COLUMN question_type VARCHAR(30) NOT NULL COMMENT '문항 타입 TEXT/SINGLE_CHOICE/MULTIPLE_CHOICE',
    MODIFY COLUMN required BOOLEAN NOT NULL DEFAULT FALSE COMMENT '필수 응답 여부',
    MODIFY COLUMN recommendation_signal VARCHAR(20) NULL COMMENT '추천 신호 종류 CONCEPT/IDOL/PLACE/TAG. NULL이면 추천에 쓰지 않음',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '수정 시각';

ALTER TABLE survey_question COMMENT = '설문지에 속한 문항 정의';

ALTER TABLE survey_question_option
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '선택지 PK',
    MODIFY COLUMN survey_question_id BIGINT NOT NULL COMMENT '소속 문항 ID FK',
    MODIFY COLUMN display_order INT NOT NULL COMMENT '선택지 노출 순서',
    MODIFY COLUMN option_text VARCHAR(300) NOT NULL COMMENT '선택지 문구',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '수정 시각';

ALTER TABLE survey_question_option COMMENT = '객관식 문항의 선택지 집합';

ALTER TABLE survey_submission
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '제출 PK',
    MODIFY COLUMN survey_form_id BIGINT NOT NULL COMMENT '응답한 설문지 ID FK',
    MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '응답 사용자 ID FK',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '제출 생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '제출 수정 시각';

ALTER TABLE survey_submission COMMENT = '사용자 설문 제출 헤더';

ALTER TABLE survey_answer
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '응답 PK',
    MODIFY COLUMN survey_submission_id BIGINT NOT NULL COMMENT '소속 제출 ID FK',
    MODIFY COLUMN survey_question_id BIGINT NOT NULL COMMENT '응답 대상 문항 ID FK',
    MODIFY COLUMN answer_text TEXT NULL COMMENT '주관식 응답 텍스트',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '수정 시각';

ALTER TABLE survey_answer COMMENT = '제출 내 문항별 응답 본문';

ALTER TABLE survey_answer_option
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '선택 응답 PK',
    MODIFY COLUMN survey_answer_id BIGINT NOT NULL COMMENT '소속 응답 ID FK',
    MODIFY COLUMN display_order INT NOT NULL COMMENT '선택 순서 복수선택 지원',
    MODIFY COLUMN option_text VARCHAR(300) NOT NULL COMMENT '선택된 문구 스냅샷',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '수정 시각';

ALTER TABLE survey_answer_option COMMENT = '객관식/복수선택 응답의 선택값';

-- ----------------------------------------------------------------------------
-- [D] structured survey — 인덱스 FK 조인·목록 조회
-- ----------------------------------------------------------------------------

CREATE INDEX idx_survey_question_form_id
    ON survey_question (survey_form_id);

CREATE INDEX idx_survey_question_option_question_id
    ON survey_question_option (survey_question_id);

CREATE INDEX idx_survey_submission_form_id
    ON survey_submission (survey_form_id);

CREATE INDEX idx_survey_submission_user_id
    ON survey_submission (user_id);

CREATE INDEX idx_survey_answer_submission_id
    ON survey_answer (survey_submission_id);

CREATE INDEX idx_survey_answer_question_id
    ON survey_answer (survey_question_id);

CREATE INDEX idx_survey_answer_option_answer_id
    ON survey_answer_option (survey_answer_id);

CREATE INDEX idx_exchange_branch_currency ON exchange_branch (currency);

CREATE INDEX idx_exchange_alert_user ON exchange_alert (user_id);

ALTER TABLE survey_form
    ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'PLANNED' COMMENT '설문 진행 상태 PLANNED=계획, SCHEDULED=예정, IN_PROGRESS=진행',
    ADD COLUMN primary_category VARCHAR(40) NOT NULL DEFAULT 'ALL' COMMENT '설문 1뎁스 카테고리',
    ADD COLUMN secondary_category VARCHAR(40) NULL COMMENT '설문 2뎁스 카테고리';

CREATE INDEX idx_survey_form_description_tag_description_id
    ON survey_form_description_tag (survey_form_description_id);

ALTER TABLE survey_form
    MODIFY COLUMN status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED' COMMENT '설문 진행 상태 SCHEDULED=예정, IN_PROGRESS=진행, COMPLETED=완료';

CREATE INDEX idx_search_keyword_stats_count
    ON search_keyword_stats (search_count DESC, last_searched_at DESC);

CREATE INDEX idx_toss_billing_methods_user_id
    ON toss_billing_methods (user_id);

CREATE INDEX idx_toss_billing_subscriptions_next
    ON toss_billing_subscriptions (status, next_billing_at);

CREATE INDEX idx_toss_billing_charges_user_id
    ON toss_billing_charges (user_id);

CREATE INDEX idx_toss_billing_subscriptions_retry
    ON toss_billing_subscriptions (status, retry_at);

-- =============================================================================
-- 예약 글로우패스 멤버십 할인 금액
-- -----
-- 목적
-- - 정기결제 글로우패스 활성 회원 예약 10퍼센트 할인액 기록
-- - 환불 시 실제 결제액과 할인액 추적에 사용
-- 대상
-- - reservations.membership_discount
-- =============================================================================

ALTER TABLE reservations
    ADD COLUMN membership_discount DECIMAL(15, 2) NOT NULL DEFAULT 0
        COMMENT '글로우패스 멤버 할인액 원 단위. 비멤버는 0, 멤버는 정상가에서 실결제액을 뺀 값';

SET @drop_uk := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE toss_billing_methods DROP INDEX uk_toss_billing_methods_billing_key',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'toss_billing_methods'
      AND index_name = 'uk_toss_billing_methods_billing_key'
);

PREPARE stmt FROM @drop_uk;

EXECUTE stmt;

DEALLOCATE PREPARE stmt;

-- 암호문은 평문보다 길어서 길이를 1000으로 확장
ALTER TABLE toss_billing_methods
    MODIFY COLUMN billing_key VARCHAR(1000) NOT NULL
        COMMENT '토스 빌링키 암호화 저장값. 평문 카드정보 대체값';

SET @add_hash := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE toss_billing_methods ADD COLUMN billing_key_hash VARCHAR(64) NULL COMMENT ''빌링키 평문 해시. 암호문이 매번 달라도 동일 키 중복 등록 방지''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'toss_billing_methods'
      AND column_name = 'billing_key_hash'
);

PREPARE stmt2 FROM @add_hash;

EXECUTE stmt2;

DEALLOCATE PREPARE stmt2;

ALTER TABLE toss_billing_methods
    MODIFY COLUMN billing_key_hash VARCHAR(64) NOT NULL
        COMMENT '빌링키 평문 해시. 암호문이 매번 달라도 동일 키 중복 등록 방지';

SET @add_uk := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE toss_billing_methods ADD CONSTRAINT uk_toss_billing_methods_billing_key_hash UNIQUE (billing_key_hash)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'toss_billing_methods'
      AND constraint_name = 'uk_toss_billing_methods_billing_key_hash'
);

PREPARE stmt3 FROM @add_uk;

EXECUTE stmt3;

DEALLOCATE PREPARE stmt3;

-- =============================================================================
-- 토스 빌링 테이블·컬럼 주석 보강 마이에스큐엘
-- -----
-- 목적
-- - 이미 적용된 스키마에 컬럼 역할 주석을 부여
-- - 신규 설치는 이전 버전에 주석이 포함되어 있으나, 기존 디비 호환을 위해 재적용
-- 대상
-- - toss_billing_methods, subscriptions, charges, shedlock, reservations.membership_discount
-- =============================================================================

ALTER TABLE toss_billing_methods
    COMMENT = '글로우패스 카드 자동결제 수단. 카드번호 원문과 씨브이씨는 미저장';

ALTER TABLE toss_billing_methods
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '결제수단 기본키',
    MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '회원 아이디. 한 사용자에 활성 수단 1개 권장',
    MODIFY COLUMN customer_key VARCHAR(100) NOT NULL COMMENT '토스 구매자 식별키. idolglow-user-회원아이디 형식',
    MODIFY COLUMN billing_key VARCHAR(1000) NOT NULL COMMENT '토스 빌링키 암호화 저장값. 평문 카드정보 대체값',
    MODIFY COLUMN billing_key_hash VARCHAR(64) NOT NULL COMMENT '빌링키 평문 해시. 동일 키 중복 등록 방지',
    MODIFY COLUMN card_company VARCHAR(50) NULL COMMENT '카드사명 표시용. 예: 현대, 국민',
    MODIFY COLUMN card_number VARCHAR(40) NULL COMMENT '마스킹된 카드번호. 예: 43301234****123*',
    MODIFY COLUMN card_type VARCHAR(30) NULL COMMENT '카드 종류. 예: 신용, 체크',
    MODIFY COLUMN owner_type VARCHAR(30) NULL COMMENT '소유 구분. 예: 개인, 법인',
    MODIFY COLUMN authenticated_at DATETIME(6) NULL COMMENT '토스 카드 인증 등록 완료 시각',
    MODIFY COLUMN active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '현재 사용 중 여부. 재등록 시 기존 행은 비활성',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각';

ALTER TABLE toss_billing_subscriptions
    COMMENT = '글로우패스 월간 구독. 회원과 요금제 조합당 1건';

ALTER TABLE toss_billing_subscriptions
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '구독 기본키',
    MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '회원 아이디',
    MODIFY COLUMN billing_method_id BIGINT NOT NULL COMMENT '결제에 쓸 결제수단 아이디 외래키',
    MODIFY COLUMN plan_code VARCHAR(50) NOT NULL DEFAULT 'MONTHLY' COMMENT '요금제 코드. 현재 월간 고정',
    MODIFY COLUMN order_name VARCHAR(200) NOT NULL COMMENT '토스와 영수증 주문명. 예: 아이돌글로우 월간 구독',
    MODIFY COLUMN amount BIGINT NOT NULL COMMENT '매월 청구 금액 원 단위. 기본 4900',
    MODIFY COLUMN status VARCHAR(30) NOT NULL COMMENT '상태. 활성, 일시중지, 해지예약, 해지완료',
    MODIFY COLUMN next_billing_at DATETIME(6) NULL COMMENT '다음 자동결제 예정 시각. 스케줄러 도래 판단 기준',
    MODIFY COLUMN last_charged_at DATETIME(6) NULL COMMENT '최근 결제 성공 시각',
    MODIFY COLUMN fail_count INT NOT NULL DEFAULT 0 COMMENT '연속 결제 실패 횟수. 1회는 하루 뒤, 2회는 이틀 뒤 재시도, 3회는 일시중지',
    MODIFY COLUMN retry_at DATETIME(6) NULL COMMENT '다음 재시도 시각. 비어 있으면 다음결제일 기준 도래',
    MODIFY COLUMN ends_at DATETIME(6) NULL COMMENT '해지 예약 시 혜택 유지 종료 시각. 이후 해지완료',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각';

ALTER TABLE toss_billing_charges
    COMMENT = '빌링 자동결제 회차별 승인 이력. 주문번호로 이중청구 방지';

ALTER TABLE toss_billing_charges
    MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT COMMENT '회차 결제 기본키',
    MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '회원 아이디',
    MODIFY COLUMN subscription_id BIGINT NULL COMMENT '소속 구독 아이디. 단건 테스트 결제는 비울 수 있음',
    MODIFY COLUMN billing_method_id BIGINT NOT NULL COMMENT '실제 청구에 사용한 결제수단 아이디 외래키',
    MODIFY COLUMN order_id VARCHAR(200) NOT NULL COMMENT '주문번호. 구독회차는 구독아이디와 연월, 단건은 임의값',
    MODIFY COLUMN order_name VARCHAR(200) NOT NULL COMMENT '해당 회차 주문명',
    MODIFY COLUMN amount BIGINT NOT NULL COMMENT '이 회차 청구 금액 원 단위',
    MODIFY COLUMN payment_key VARCHAR(200) NULL COMMENT '토스 결제키. 승인 성공 시 저장',
    MODIFY COLUMN status VARCHAR(30) NOT NULL COMMENT '상태. 대기, 성공, 실패',
    MODIFY COLUMN raw_response TEXT NULL COMMENT '토스 에이피아이 원문 응답. 디버깅과 대사에 사용',
    MODIFY COLUMN fail_message VARCHAR(500) NULL COMMENT '실패 시 사용자와 운영 안내 메시지',
    MODIFY COLUMN approved_at DATETIME(6) NULL COMMENT '토스 승인 완료 시각',
    MODIFY COLUMN created_at DATETIME(6) NOT NULL COMMENT '회차 행 생성 시각. 대기 상태로 먼저 저장하는 시점',
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각';

ALTER TABLE shedlock
    COMMENT = '스케줄러 분산 락';

ALTER TABLE shedlock
    MODIFY COLUMN name VARCHAR(64) NOT NULL COMMENT '잠금 이름. 예: 토스빌링자동결제',
    MODIFY COLUMN lock_until TIMESTAMP(6) NOT NULL COMMENT '이 시각까지 락 유효. 만료 후 다른 노드가 획득 가능',
    MODIFY COLUMN locked_at TIMESTAMP(6) NOT NULL COMMENT '락을 잡은 시각',
    MODIFY COLUMN locked_by VARCHAR(255) NOT NULL COMMENT '락을 잡은 호스트 또는 인스턴스 식별자';

ALTER TABLE reservations
    MODIFY COLUMN membership_discount DECIMAL(15, 2) NOT NULL DEFAULT 0
        COMMENT '글로우패스 멤버 할인액 원 단위. 비멤버는 0, 멤버는 정상가에서 실결제액을 뺀 값';

-- =============================================================================
-- 다중 카드 결제수단과 회차 시도 이력 마이에스큐엘
-- -----
-- 목적
-- - 사용자당 카드 여러 장 등록. 기본 결제수단 플래그
-- - 같은 청구 회차에 카드별 결제 시도 이력을 분리 저장
-- 대상
-- - toss_billing_methods.is_default, toss_billing_charge_attempts
-- 연관
-- - TossBillingService 다중 카드, BillingChargeExecutor 시도별 orderId
-- =============================================================================

SET @add_default := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE toss_billing_methods ADD COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE COMMENT ''구독 자동결제에 쓸 기본 수단 여부''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'toss_billing_methods'
      AND column_name = 'is_default'
);

PREPARE stmt_default FROM @add_default;

EXECUTE stmt_default;

DEALLOCATE PREPARE stmt_default;

ALTER TABLE toss_billing_methods
    MODIFY COLUMN active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '삭제하지 않은 사용 가능 카드 여부. 여러 장 동시 활성 가능',
    MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '회원 아이디. 활성 카드는 사용자당 여러 장 가능',
    MODIFY COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE COMMENT '구독 자동결제에 쓸 기본 수단 여부';

CREATE INDEX idx_toss_billing_methods_user_active_default
    ON toss_billing_methods (user_id, active, is_default);

CREATE INDEX idx_toss_billing_charge_attempts_charge_id
    ON toss_billing_charge_attempts (charge_id);

-- =============================================================================
-- 결제 상태에 승인 처리 중 CONFIRMING 추가
-- -----
-- 목적
-- - 토스 승인 HTTP를 트랜잭션 밖에서 부르는 동안 결제 상태를 CONFIRMING으로 둔다
-- - 타임아웃 뒤 조회 스케줄러가 같은 상태로 남은 건을 맞춘다
-- 대상
-- - MySQL payments.chk_payments_status
-- 연관
-- - TossPaymentConfirmTxService, TossConfirmReconcileScheduler
-- =============================================================================

ALTER TABLE payments DROP CHECK chk_payments_status;

ALTER TABLE payments ADD CONSTRAINT chk_payments_status CHECK (
    status IN (
        'PENDING',
        'CONFIRMING',
        'SUCCEEDED',
        'FAILED',
        'CANCELED',
        'EXPIRED',
        'REFUNDED',
        'PARTIAL_CANCELED'
    )
);

-- =============================================================================
-- 결제 환불 처리 중 상태와 환불 첫 요청 시각
-- -----
-- 목적
-- - payments.status에 REFUNDING을 허용한다
-- - payment_refunds.first_requested_at을 두어 첫 환불 요청 시각을 남긴다
-- 대상
-- - MySQL / payments.chk_payments_status
-- - MySQL / payment_refunds.first_requested_at
-- 주의
-- - 기존 환불 행의 first_requested_at은 created_at으로 채운다
-- - 환불 API·스케줄러는 이 마이그레이션에서 바꾸지 않는다
-- 연관
-- - PaymentStatus.REFUNDING, Payment.markRefunding, PaymentRefund.firstRequestedAt
-- =============================================================================

ALTER TABLE payments DROP CHECK chk_payments_status;

ALTER TABLE payments
    ADD CONSTRAINT chk_payments_status CHECK (
        status IN (
            'PENDING',
            'CONFIRMING',
            'SUCCEEDED',
            'FAILED',
            'CANCELED',
            'EXPIRED',
            'REFUNDED',
            'PARTIAL_CANCELED',
            'REFUNDING'
        )
    );

-- 환불 이력에 첫 요청 시각을 남긴다. 기존 행은 생성 시각 created_at 으로 채운다.
ALTER TABLE payment_refunds
    ADD COLUMN first_requested_at DATETIME(6) NULL COMMENT '환불 첫 요청 시각. 기존 행은 created_at으로 채운다. NULL 허용.';

-- =============================================================================
-- 빌링키 삭제 상태
-- -----
-- 목적
-- - 카드 비활성화와 토스 빌링키 삭제 성공·대기·확정 실패를 구분한다
-- 대상
-- - 마이에스큐엘 / toss_billing_methods 삭제 상태 컬럼
-- 주의
-- - 기존 행은 기본값 ACTIVE로 채운다
-- - 빌링키 해시 유니크는 유지한다. 암호문만 삭제 확정 후 표시 값으로 바꾼다
-- 연관
-- - BillingKeyDeletionService, TossBillingKeyDeletionScheduler, BILLING_DELETED 웹훅
-- =============================================================================

-- 삭제 대기·완료·확정 실패를 카드 행에 남긴다. 기존 카드는 사용 중 ACTIVE 이다.
ALTER TABLE toss_billing_methods
    ADD COLUMN deletion_status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' COMMENT '빌링키 삭제 상태. ACTIVE, DELETE_PENDING, DELETED, DELETE_FAILED',
    ADD COLUMN deletion_requested_at DATETIME(6) NULL COMMENT '사용자가 카드 삭제를 요청한 시각',
    ADD COLUMN deletion_completed_at DATETIME(6) NULL COMMENT '토스 삭제 성공 또는 이미 없음으로 확정한 시각',
    ADD COLUMN deletion_last_attempt_at DATETIME(6) NULL COMMENT '토스 삭제 API를 마지막으로 호출한 시각',
    ADD COLUMN deletion_attempt_count INT NOT NULL DEFAULT 0 COMMENT '토스 삭제 API 호출 횟수',
    ADD COLUMN deletion_failure_message VARCHAR(500) NULL COMMENT '확정 거절 시 안내 메시지. 500자 이내';

CREATE INDEX idx_toss_billing_methods_deletion_pending
    ON toss_billing_methods (deletion_status, deletion_last_attempt_at);

-- =============================================================================
-- 구독 발송 선점과 수신자별 결과
-- -----
-- 목적
-- - 발송 전에 SENDING으로 이력을 선점하고, 수신자별 성공·실패를 남긴다
-- 대상
-- - 마이에스큐엘 / subscription_dispatch_histories, subscription_dispatch_recipients
-- 주의
-- - 기존 이력의 성공·실패 수는 0이다. 발송 상태 값 길이는 그대로다
-- - PARTIAL_FAILED 14, SENDING 7 은 dispatch_status varchar 20 에 들어간다
-- 연관
-- - SubscriptionDispatchMailService, SubscriptionDispatchTxService
-- =============================================================================

-- 발송 중 선점 시각과 성공·실패 수를 이력에 남긴다. 기존 행은 0이다.
ALTER TABLE subscription_dispatch_histories
    ADD COLUMN success_count BIGINT NOT NULL DEFAULT 0 COMMENT '수신자별 발송 성공 수',
    ADD COLUMN failure_count BIGINT NOT NULL DEFAULT 0 COMMENT '수신자별 발송 실패 수',
    ADD COLUMN last_attempt_at DATETIME(6) NULL COMMENT '마지막으로 발송을 시도한 시각. 오래되면 안 보낸 수신자만 이어서 보낸다';

ALTER TABLE subscription_dispatch_histories
    MODIFY COLUMN dispatch_status VARCHAR(20) NOT NULL COMMENT '발송 상태. RECORDED, SENDING, SENT, PARTIAL_FAILED, FAILED';

CREATE INDEX idx_subscription_dispatch_histories_sending
    ON subscription_dispatch_histories (dispatch_status, last_attempt_at);

CREATE INDEX idx_subscription_dispatch_recipients_dispatch
    ON subscription_dispatch_recipients (dispatch_id);

-- 상품 추천 메일에서 보낼 상품이 없어 건너뛴 수신자의 이유를 남긴다. 기존 행은 비어 있다.
ALTER TABLE subscription_dispatch_recipients
    ADD COLUMN skip_reason VARCHAR(40) NULL COMMENT '건너뛴 이유. NO_PRODUCTS 보낼 상품 없음';

ALTER TABLE subscription_dispatch_recipients
    MODIFY COLUMN status VARCHAR(20) NOT NULL COMMENT '수신자 상태. SENT, FAILED, SKIPPED';

CREATE INDEX idx_product_reco_mail_subscriptions_active
    ON product_recommendation_mail_subscriptions (active);

CREATE INDEX idx_mail_send_logs_created
    ON mail_send_logs (created_at);

CREATE INDEX idx_mail_send_logs_kind_created
    ON mail_send_logs (mail_kind, created_at);

CREATE INDEX idx_mail_send_logs_dispatch
    ON mail_send_logs (dispatch_id);

CREATE INDEX idx_event_master_normalized_title
    ON event_master (normalized_title);

CREATE INDEX idx_event_source_ref_global_id
    ON event_source_ref (global_id);

-- =============================================================================
-- 운영 변경 요청·승인·되돌리기
-- -----
-- 목적
-- - 운영 변경을 요청, 승인, 적용, 되돌리기 상태로 남긴다
-- 대상
-- - 마이에스큐엘 / ops_change_request, users.role
-- 주의
-- - 요청자와 승인자는 같을 수 없다. 적용 전 상태는 before_snapshot에 남긴다
-- - OPERATOR는 요청·적용, APPROVER는 승인. ADMIN은 기존 관리 권한을 유지한다
-- 연관
-- - OpsChangeCommandService, EventMatchMergeHandler, AdminAuditService
-- =============================================================================

-- 제안자와 승인자를 역할로 나눈다. 기존 USER, ADMIN은 그대로 둔다.
ALTER TABLE users DROP CHECK chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN', 'OPERATOR', 'APPROVER'));

ALTER TABLE users MODIFY COLUMN role VARCHAR(255) NOT NULL COMMENT '권한 역할. USER 일반, ADMIN 관리자, OPERATOR 운영 변경 요청, APPROVER 승인';

CREATE INDEX idx_ops_change_request_status
    ON ops_change_request (status);

-- =============================================================================
-- GLOW 지역사회, 콘텐츠 댓글, 최근 본 콘텐츠 조회 인덱스
-- -----
-- 목적
-- - 최신순, 내 글, 신고순 목록과 대상별 댓글, 나의 리뷰, 최근 본 콘텐츠 조회
-- 대상
-- - 마이에스큐엘 / glow_community_posts, glow_community_likes, content_comments, user_content_views
-- 연관
-- - GlowCommunityPostJpaRepository, ContentCommentJpaRepository, UserContentViewJpaRepository
-- =============================================================================

CREATE INDEX idx_glow_community_posts_created
    ON glow_community_posts (created_at, id);

CREATE INDEX idx_glow_community_posts_user_created
    ON glow_community_posts (user_id, created_at);

CREATE INDEX idx_glow_community_posts_tag_created
    ON glow_community_posts (tag, created_at);

CREATE INDEX idx_glow_community_posts_last_reported
    ON glow_community_posts (last_reported_at);

CREATE INDEX idx_glow_community_likes_user
    ON glow_community_likes (user_id);

CREATE INDEX idx_content_comments_target_created
    ON content_comments (target_type, target_key, created_at);

CREATE INDEX idx_content_comments_root
    ON content_comments (root_id);

CREATE INDEX idx_content_comments_user_created
    ON content_comments (user_id, created_at);

CREATE INDEX idx_user_content_views_user_viewed
    ON user_content_views (user_id, viewed_at);

-- =============================================================================
-- webzine 이름을 idolglow 로 바꾼다
-- -----
-- 목적
-- - 기존 디비의 webzine 테이블, 인덱스, 외래 키 이름을 idolglow 로 바꾼다
-- - 저장된 WEBZINE 코드값과 webzine/ 업로드 경로를 idolglow 로 바꾼다
-- 대상
-- - ms
-- 주의
-- - 새 데이터베이스는 ms2 가 idolglow 이름으로 만들기 때문에 이름 변경은 건너뛴다
-- - 이미 반영된 데이터베이스에는 이 묶음만 따로 한 번 실행한다
-- - 마이에스큐엘은 RENAME TABLE IF EXISTS 가 없어서 information_schema 로 확인한 뒤 실행한다
-- - MinIO 의 webzine/ 객체도 idolglow/ 로 옮겨야 한다
-- 연관
-- - IdolGlowIssue, IdolGlowArticle, MailSendKind, SubscriptionContentType, RagSourceType
-- =============================================================================

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'RENAME TABLE webzine_issues TO idolglow_issues',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'webzine_issues'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'RENAME TABLE webzine_articles TO idolglow_articles',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'webzine_articles'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'RENAME TABLE webzine_article_sections TO idolglow_article_sections',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'webzine_article_sections'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'RENAME TABLE webzine_article_gallery_images TO idolglow_article_gallery_images',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'webzine_article_gallery_images'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'RENAME TABLE webzine_article_tags TO idolglow_article_tags',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'webzine_article_tags'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE idolglow_issues RENAME INDEX uk_webzine_issue_slug TO uk_idolglow_issue_slug, RENAME INDEX uk_webzine_issue_volume TO uk_idolglow_issue_volume',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_issues'
      AND index_name = 'uk_webzine_issue_slug'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

-- 외래 키는 이름만 바꿀 수 없어서 지우고 같은 정의로 다시 만든다
SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE idolglow_articles RENAME INDEX uk_webzine_article_issue_slug TO uk_idolglow_article_issue_slug, RENAME INDEX idx_webzine_articles_issue_id TO idx_idolglow_articles_issue_id, DROP FOREIGN KEY fk_webzine_articles_issue, ADD CONSTRAINT fk_idolglow_articles_issue FOREIGN KEY (issue_id) REFERENCES idolglow_issues (id) ON DELETE CASCADE',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_articles'
      AND constraint_name = 'fk_webzine_articles_issue'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE idolglow_article_sections RENAME INDEX uk_webzine_article_section_order TO uk_idolglow_article_section_order, DROP FOREIGN KEY fk_webzine_article_sections_article, ADD CONSTRAINT fk_idolglow_article_sections_article FOREIGN KEY (article_id) REFERENCES idolglow_articles (id) ON DELETE CASCADE',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_article_sections'
      AND constraint_name = 'fk_webzine_article_sections_article'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE idolglow_article_gallery_images RENAME INDEX uk_webzine_article_gallery_order TO uk_idolglow_article_gallery_order, DROP FOREIGN KEY fk_webzine_article_gallery_article, ADD CONSTRAINT fk_idolglow_article_gallery_article FOREIGN KEY (article_id) REFERENCES idolglow_articles (id) ON DELETE CASCADE',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_article_gallery_images'
      AND constraint_name = 'fk_webzine_article_gallery_article'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE idolglow_article_tags RENAME INDEX uk_webzine_article_tag_name TO uk_idolglow_article_tag_name, DROP FOREIGN KEY fk_webzine_article_tags_article, ADD CONSTRAINT fk_idolglow_article_tags_article FOREIGN KEY (article_id) REFERENCES idolglow_articles (id) ON DELETE CASCADE',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_article_tags'
      AND constraint_name = 'fk_webzine_article_tags_article'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

ALTER TABLE idolglow_articles
    MODIFY COLUMN issue_id BIGINT NOT NULL COMMENT 'FK → idolglow_issues.id';

ALTER TABLE idolglow_article_sections
    MODIFY COLUMN article_id BIGINT NOT NULL COMMENT 'FK → idolglow_articles.id';

ALTER TABLE idolglow_article_gallery_images
    MODIFY COLUMN article_id BIGINT NOT NULL COMMENT 'FK → idolglow_articles.id';

ALTER TABLE idolglow_article_tags
    MODIFY COLUMN article_id BIGINT NOT NULL COMMENT 'FK → idolglow_articles.id';

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE mail_send_logs DROP CHECK chk_mail_send_logs_kind',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'mail_send_logs'
      AND constraint_name = 'chk_mail_send_logs_kind'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

UPDATE mail_send_logs SET mail_kind = 'IDOLGLOW' WHERE mail_kind = 'WEBZINE';

ALTER TABLE mail_send_logs
    MODIFY COLUMN mail_kind VARCHAR(40) NOT NULL
        COMMENT '메일 종류. PRODUCT_RECOMMENDATION, NEWSLETTER, IDOLGLOW, UNSUBSCRIBE_CONFIRM, CONSENT_REMINDER, AUTH, PAYMENT, OTHER';

ALTER TABLE mail_send_logs
    ADD CONSTRAINT chk_mail_send_logs_kind CHECK (mail_kind IN (
        'PRODUCT_RECOMMENDATION', 'NEWSLETTER', 'IDOLGLOW', 'UNSUBSCRIBE_CONFIRM',
        'CONSENT_REMINDER', 'AUTH', 'PAYMENT', 'OTHER'
    ));

UPDATE subscription_dispatch_histories SET content_type = 'IDOLGLOW_ISSUE' WHERE content_type = 'WEBZINE_ISSUE';

ALTER TABLE subscription_dispatch_histories
    MODIFY COLUMN content_type VARCHAR(40) NOT NULL
        COMMENT '콘텐츠 유형 코드. NEWSLETTER, IDOLGLOW 등 서비스에서 정의한 값.';

UPDATE subscription_dispatch_schedules SET content_type = 'IDOLGLOW_ISSUE' WHERE content_type = 'WEBZINE_ISSUE';

UPDATE admin_audit_logs
SET action_code = CONCAT('IDOLGLOW_', SUBSTRING(action_code, 9))
WHERE LEFT(action_code, 8) = 'WEBZINE_';

UPDATE admin_audit_logs
SET target_type = CONCAT('IDOLGLOW_', SUBSTRING(target_type, 9))
WHERE LEFT(target_type, 8) = 'WEBZINE_';

UPDATE admin_audit_logs
SET detail = REPLACE(detail, 'objectKey=webzine/', 'objectKey=idolglow/')
WHERE detail LIKE '%objectKey=webzine/%';

UPDATE idolglow_articles
SET author_email = 'idolglow@idolglow.local'
WHERE author_email = 'webzine@idolglow.local';

-- 업로드 URL 은 MinIO 공개 주소 뒤나 /uploads/ 뒤에 webzine/ 객체 키가 붙어 있다
UPDATE idolglow_issues
SET cover_image_url = REPLACE(cover_image_url, '/webzine/', '/idolglow/')
WHERE cover_image_url LIKE '%/webzine/%';

UPDATE idolglow_articles
SET hero_image_url = REPLACE(hero_image_url, '/webzine/', '/idolglow/')
WHERE hero_image_url LIKE '%/webzine/%';

UPDATE idolglow_articles
SET card_image_url = REPLACE(card_image_url, '/webzine/', '/idolglow/')
WHERE card_image_url LIKE '%/webzine/%';

UPDATE idolglow_article_gallery_images
SET image_url = REPLACE(image_url, '/webzine/', '/idolglow/')
WHERE image_url LIKE '%/webzine/%';

UPDATE newsletters
SET image_url = REPLACE(image_url, '/webzine/', '/idolglow/')
WHERE image_url LIKE '%/webzine/%';

UPDATE editor_documents
SET thumbnail_image_url = REPLACE(thumbnail_image_url, '/webzine/', '/idolglow/')
WHERE thumbnail_image_url LIKE '%/webzine/%';

UPDATE user_content_views
SET image_url = REPLACE(image_url, '/webzine/', '/idolglow/')
WHERE image_url LIKE '%/webzine/%';

UPDATE tb_banner
SET banner_image = REPLACE(banner_image, '/webzine/', '/idolglow/')
WHERE banner_image LIKE '%/webzine/%';

UPDATE tb_main_image
SET image = REPLACE(image, '/webzine/', '/idolglow/')
WHERE image LIKE '%/webzine/%';

UPDATE tb_popup_manage
SET popup_img_path = REPLACE(popup_img_path, '/webzine/', '/idolglow/')
WHERE popup_img_path LIKE '%/webzine/%';

UPDATE editor_assets
SET object_key = CONCAT('idolglow/', SUBSTRING(object_key, 9))
WHERE LEFT(object_key, 8) = 'webzine/';

-- 본문은 업로드 파일 이름 규칙 폴더/UUID.확장자 에 맞는 경로만 바꾼다
UPDATE idolglow_article_sections
SET body = REGEXP_REPLACE(
    body,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/$1'
)
WHERE body LIKE '%/webzine/%';

UPDATE newsletter_paragraphs
SET body = REGEXP_REPLACE(
    body,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/$1'
)
WHERE body LIKE '%/webzine/%';

UPDATE editor_documents
SET markdown = REGEXP_REPLACE(
    markdown,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/$1'
)
WHERE markdown LIKE '%/webzine/%';

UPDATE glow_community_posts
SET content_markdown = REGEXP_REPLACE(
    content_markdown,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/$1'
)
WHERE content_markdown LIKE '%/webzine/%';

UPDATE content_comments
SET content_markdown = REGEXP_REPLACE(
    content_markdown,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/$1'
)
WHERE content_markdown LIKE '%/webzine/%';

-- rag_chunks 는 ms7 에서 만들기 때문에 새 데이터베이스에서는 건너뛴다
SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'UPDATE rag_chunks SET source_type = CONCAT(''IDOLGLOW_'', SUBSTRING(source_type, 9)), link_key = IF(LEFT(link_key, 8) = ''webzine/'', CONCAT(''idolglow/'', SUBSTRING(link_key, 9)), link_key) WHERE LEFT(source_type, 8) = ''WEBZINE_''',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'rag_chunks'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

SET @idolglow_sql := (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE rag_chunks MODIFY COLUMN source_type VARCHAR(32) NOT NULL COMMENT ''출처 종류. IDOLGLOW_ARTICLE, IDOLGLOW_SECTION, PRODUCT, OPTION''',
        'SELECT 1'
    )
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = 'rag_chunks'
);

PREPARE idolglow_stmt FROM @idolglow_sql;

EXECUTE idolglow_stmt;

DEALLOCATE PREPARE idolglow_stmt;

-- 공연 매칭 후보 CANDIDATE 는 사람이 승인하기 전까지 대표 공연에 붙이지 않는다
UPDATE event_source_ref
SET global_id = NULL
WHERE match_status = 'CANDIDATE'
  AND global_id IS NOT NULL;

-- 파트너 변경분 피드. 수정 시각, 글로벌 ID 순서로 커서를 넘긴다
CREATE INDEX idx_event_master_updated_global
    ON event_master (updated_at, global_id);

-- 파트너별 최근 호출 조회
CREATE INDEX idx_partner_call_log_partner_called
    ON partner_call_log (partner_id, called_at);

-- 공급처가 &lt; 같은 HTML 기호로 보낸 제목·장소를 원래 글자로 바꾼다. 매칭용 제목은 다음 수집 때 다시 계산된다
-- 대표 공연은 수정 시각도 올려 파트너 변경분 피드에 다시 나오게 한다
UPDATE event_master
SET title = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(title, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&'),
    venue = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(venue, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&'),
    updated_at = current_timestamp
WHERE title REGEXP '&([a-zA-Z]+|#[0-9]+);'
   OR venue REGEXP '&([a-zA-Z]+|#[0-9]+);';

UPDATE event_source_ref
SET title = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(title, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&'),
    venue = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(venue, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&')
WHERE title REGEXP '&([a-zA-Z]+|#[0-9]+);'
   OR venue REGEXP '&([a-zA-Z]+|#[0-9]+);';

-- 중계가 아직 안 보낸 outbox 행을 순서대로 읽고, 보낸 지 오래된 행을 정리한다
CREATE INDEX idx_event_outbox_unsent
    ON event_outbox (sent_at, id);

-- 공연이 바뀌면 관심 등록한 사용자를 찾는다
CREATE INDEX idx_event_interest_global
    ON event_interest (global_id);

-- 아직 다시 처리하지 않은 실패 메시지를 최근 순으로 본다
CREATE INDEX idx_event_meta_dead_letter_pending
    ON event_meta_dead_letter (reprocessed_at, id);

-- 관심 공연 변경 알림 타입 추가
ALTER TABLE notifications DROP CHECK chk_notifications_type;

ALTER TABLE notifications ADD CONSTRAINT chk_notifications_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE',
        'EVENT_INTEREST_CHANGED'
    )
);

ALTER TABLE notification_preferences DROP CHECK chk_np_type;

ALTER TABLE notification_preferences ADD CONSTRAINT chk_np_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE',
        'EVENT_INTEREST_CHANGED'
    )
);

-- 소비자 처리 결과를 남겨 버린 이벤트 건수를 SQL로 집계한다
SET @add_consumed_result := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE consumed_event ADD COLUMN result VARCHAR(20) NULL COMMENT ''처리 결과. APPLIED, STALE, IGNORED''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'consumed_event'
      AND column_name = 'result'
);

PREPARE consumed_result_stmt FROM @add_consumed_result;

EXECUTE consumed_result_stmt;

DEALLOCATE PREPARE consumed_result_stmt;

-- =============================================================================
-- 서비스를 멈추지 않고 수집 시각 칸 바꾸기 1단계: 새 칸 추가
-- -----
-- 목적
-- - 지금 수집 시각 칸 collected_at에는 몇 시인지만 있고 어느 나라 시간인지는 없다
-- - 그래서 2026-11-19에 서버를 띄운 방법에 따라 시각이 9시간씩 다르게 저장됐다
-- - 세계 표준시로 바꿔 저장하는 새 칸 collected_at_tz를 옆에 만들고, 옛 칸은 그대로 둔다
-- 대상
-- - 마이에스큐엘 / event_collect_log 표
-- 주의
-- - 표 전체를 복사하지 않고 칸 정보만 바꾸는 방식으로 추가한다
-- - 그 방식이 안 되는 상황이면 표 복사로 넘어가지 않고 그냥 실패한다
-- - 다른 작업이 이 표를 붙잡고 있으면 5초까지만 기다린다
-- - 이 칸 종류는 2038년 1월 19일까지의 시각만 담을 수 있다. 수집 기록에는 충분하다
-- - 지금 돌고 있는 서버는 이 새 칸을 몰라도 아무 문제 없이 그대로 동작한다
-- - 서버가 새 칸에도 시각을 적기 시작하는 것은 2단계다
-- 연관
-- - EventCollectLog, ZeroDowntimeExpandMigrationTest
-- =============================================================================
-- 무중단 전환 1단계 시작
SET SESSION lock_wait_timeout = 5;

SET @add_collected_at_tz := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE event_collect_log ADD COLUMN collected_at_tz TIMESTAMP(6) NULL COMMENT ''수집 시각을 세계 표준시로 바꿔 저장하는 칸. 2단계부터 서버가 옛 칸과 함께 적고, 5단계에서 옛 칸 collected_at을 지운다'', ALGORITHM=INSTANT',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'event_collect_log'
      AND column_name = 'collected_at_tz'
);

PREPARE collected_at_tz_stmt FROM @add_collected_at_tz;

EXECUTE collected_at_tz_stmt;

DEALLOCATE PREPARE collected_at_tz_stmt;

SET SESSION lock_wait_timeout = DEFAULT;
-- 무중단 전환 1단계 끝

-- 공연 하나에 붙은 외부 번호를 빨리 찾는다
CREATE INDEX idx_event_external_id_global
    ON event_external_id (global_id);

-- 공연 회차를 만들려고 공급처 원본에 공연 시간 안내 문장과 마지막으로 읽은 상태를 적는다
SET @add_schedule_guidance := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE event_source_ref ADD COLUMN schedule_guidance VARCHAR(500) NULL COMMENT ''KOPIS 상세의 공연 시간 안내 문장''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'event_source_ref'
      AND column_name = 'schedule_guidance'
);

PREPARE schedule_guidance_stmt FROM @add_schedule_guidance;

EXECUTE schedule_guidance_stmt;

DEALLOCATE PREPARE schedule_guidance_stmt;

SET @add_schedule_hash := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE event_source_ref ADD COLUMN schedule_hash VARCHAR(64) NULL COMMENT ''공연 시간 안내를 읽을 때의 원본 내용 지문. 원본이 바뀌면 다시 읽는다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'event_source_ref'
      AND column_name = 'schedule_hash'
);

PREPARE schedule_hash_stmt FROM @add_schedule_hash;

EXECUTE schedule_hash_stmt;

DEALLOCATE PREPARE schedule_hash_stmt;

SET @add_session_horizon := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE event_source_ref ADD COLUMN session_horizon DATE NULL COMMENT ''회차를 어느 날짜까지 만들어 두었는지''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'event_source_ref'
      AND column_name = 'session_horizon'
);

PREPARE session_horizon_stmt FROM @add_session_horizon;

EXECUTE session_horizon_stmt;

DEALLOCATE PREPARE session_horizon_stmt;

-- 대표 공연 아래 회차를 날짜 순서로 빨리 찾는다
CREATE INDEX idx_event_session_starts
    ON event_session (starts_at);

-- =============================================================================
-- 상품 집계 칸 - 찜 수·공개 리뷰 수·공개 별점 합계
-- -----
-- 목적
-- - 인기순·별점순·리뷰 많은 순 정렬이 상품마다 찜·리뷰를 다시 세지 않고 상품 표의 숫자만 읽게 한다
-- 대상
-- - MySQL / products 표
-- 주의
-- - 숫자는 찜·리뷰를 바꾸는 트랜잭션 안에서 서버가 칸 = 칸 + 변화량 으로만 바꾼다
-- - 공개 리뷰는 hidden_at 이 비어 있는 리뷰다. 숨긴 리뷰는 수와 합계에 넣지 않는다
-- - 아래 채우기 UPDATE 는 상품 행을 모두 다시 쓴다
-- - 이미 만들어진 DB 에는 이 파일이 다시 돌지 않으므로 같은 문장을 따로 실행해야 한다
-- 연관
-- - Product, ProductAggregateCounter, ProductSearchQueryRepository, docs/spec/product-aggregate-sort.md
-- =============================================================================
SET @add_wish_count := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN wish_count BIGINT NOT NULL DEFAULT 0 COMMENT ''이 상품을 찜한 수. 찜 추가·취소·회원 탈퇴 때 서버가 함께 바꾼다. 0 이상''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'wish_count'
);

PREPARE wish_count_stmt FROM @add_wish_count;

EXECUTE wish_count_stmt;

DEALLOCATE PREPARE wish_count_stmt;

SET @add_review_count := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN review_count BIGINT NOT NULL DEFAULT 0 COMMENT ''숨기지 않은 리뷰 수. 리뷰 작성·삭제·숨김·숨김 해제 때 서버가 함께 바꾼다. 0 이상''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'review_count'
);

PREPARE review_count_stmt FROM @add_review_count;

EXECUTE review_count_stmt;

DEALLOCATE PREPARE review_count_stmt;

SET @add_rating_sum := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN rating_sum BIGINT NOT NULL DEFAULT 0 COMMENT ''숨기지 않은 리뷰 별점(1~5)의 합. 평균 별점은 rating_sum / review_count 로 계산한다. 0 이상''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'rating_sum'
);

PREPARE rating_sum_stmt FROM @add_rating_sum;

EXECUTE rating_sum_stmt;

DEALLOCATE PREPARE rating_sum_stmt;

-- 집계 숫자가 0 밑으로 내려가면 그 트랜잭션을 실패시켜 어긋남을 드러낸다
SET @add_aggregate_check := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD CONSTRAINT chk_products_aggregate_non_negative CHECK (wish_count >= 0 AND review_count >= 0 AND rating_sum >= 0)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND constraint_name = 'chk_products_aggregate_non_negative'
);

PREPARE aggregate_check_stmt FROM @add_aggregate_check;

EXECUTE aggregate_check_stmt;

DEALLOCATE PREPARE aggregate_check_stmt;

-- 기존 찜·공개 리뷰로 집계 숫자를 채운다
-- 상품 집계 채우기 시작
UPDATE products p
SET p.wish_count   = (SELECT COUNT(*) FROM wishes w WHERE w.product_id = p.id),
    p.review_count = (SELECT COUNT(*) FROM product_reviews r WHERE r.product_id = p.id AND r.hidden_at IS NULL),
    p.rating_sum   = COALESCE((SELECT SUM(r.rating) FROM product_reviews r WHERE r.product_id = p.id AND r.hidden_at IS NULL), 0);
-- 상품 집계 채우기 끝

-- 인기순 정렬을 찜 수, 평균 별점, 공개 리뷰 수, ID 순서로 정렬 없이 앞에서부터 읽는다. 평균 별점 식은 정렬 SQL 과 글자까지 같아야 쓰인다
CREATE INDEX idx_products_popularity
    ON products (
        wish_count DESC,
        ((CASE WHEN review_count = 0 THEN 0 ELSE CAST(rating_sum AS DOUBLE) / review_count END)) DESC,
        review_count DESC,
        id DESC
    );

-- 설문의 방문 희망 시각. 포스트그레스 ps3 에는 있었으나 MySQL 에 빠져 있어 엔티티 검증 validate 단계에서 서버가 뜨지 않던 칸을 맞춘다
SET @add_survey_visit_start := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE user_survey ADD COLUMN visit_start_time VARCHAR(5) NULL COMMENT ''방문 희망 시작 시각 HH:mm, 예: 09:00''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'user_survey'
      AND column_name = 'visit_start_time'
);

PREPARE survey_visit_start_stmt FROM @add_survey_visit_start;

EXECUTE survey_visit_start_stmt;

DEALLOCATE PREPARE survey_visit_start_stmt;

SET @add_survey_visit_end := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE user_survey ADD COLUMN visit_end_time VARCHAR(5) NULL COMMENT ''방문 희망 종료 시각 HH:mm, 예: 24:00''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'user_survey'
      AND column_name = 'visit_end_time'
);

PREPARE survey_visit_end_stmt FROM @add_survey_visit_end;

EXECUTE survey_visit_end_stmt;

DEALLOCATE PREPARE survey_visit_end_stmt;

-- 회원 가입 시각. 이 칸을 더하기 전에 가입한 회원은 비워 둔다
SET @add_users_joined_at := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE users ADD COLUMN joined_at DATETIME(6) NULL COMMENT ''회원 가입 시각. 처음 저장할 때 정하고 바꾸지 않는다. 이 칸이 생기기 전 가입한 회원은 비어 있고 신규 가입 집계에서 빠진다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'users'
      AND column_name = 'joined_at'
);

PREPARE users_joined_at_stmt FROM @add_users_joined_at;

EXECUTE users_joined_at_stmt;

DEALLOCATE PREPARE users_joined_at_stmt;

-- 최근 가입 회원과 기간별 신규 가입 수를 찾을 때 쓴다
SET @add_users_joined_at_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_users_joined_at ON users (joined_at)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'users'
      AND index_name = 'idx_users_joined_at'
);

PREPARE users_joined_at_index_stmt FROM @add_users_joined_at_index;

EXECUTE users_joined_at_index_stmt;

DEALLOCATE PREPARE users_joined_at_index_stmt;

-- 사용 상태 관리자 수를 셀 때 관리자 행만 잠그려고 쓴다
SET @add_users_role_status_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_users_role_account_status ON users (role, account_status)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'users'
      AND index_name = 'idx_users_role_account_status'
);

PREPARE users_role_status_index_stmt FROM @add_users_role_status_index;

EXECUTE users_role_status_index_stmt;

DEALLOCATE PREPARE users_role_status_index_stmt;

-- ----------------------------------------------------------------------------
-- [A3] products — 이벤트 예약 판매
-- ----------------------------------------------------------------------------

-- 이벤트를 끈 상품은 다섯 칸이 모두 비어 있다

SET @add_event_starts_on := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN event_starts_on DATE NULL COMMENT ''이벤트 시작일 Asia/Seoul 기준, 이 날짜를 포함한다. 이벤트를 끄면 비어 있다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'event_starts_on'
);

PREPARE event_starts_on_stmt FROM @add_event_starts_on;

EXECUTE event_starts_on_stmt;

DEALLOCATE PREPARE event_starts_on_stmt;

SET @add_event_ends_on := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN event_ends_on DATE NULL COMMENT ''이벤트 종료일 Asia/Seoul 기준, 이 날짜를 포함한다. 시작일과 같거나 뒤''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'event_ends_on'
);

PREPARE event_ends_on_stmt FROM @add_event_ends_on;

EXECUTE event_ends_on_stmt;

DEALLOCATE PREPARE event_ends_on_stmt;

SET @add_event_price_type := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN event_price_type VARCHAR(20) NULL COMMENT ''이벤트 가격 방식 DISCOUNT_RATE 할인율 또는 FIXED_BASE_PRICE 이벤트 기본가''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'event_price_type'
);

PREPARE event_price_type_stmt FROM @add_event_price_type;

EXECUTE event_price_type_stmt;

DEALLOCATE PREPARE event_price_type_stmt;

SET @add_event_discount_rate := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN event_discount_rate INT NULL COMMENT ''이벤트 할인율 1~99 정수. DISCOUNT_RATE 일 때만 있다. 원 미만은 버린다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'event_discount_rate'
);

PREPARE event_discount_rate_stmt FROM @add_event_discount_rate;

EXECUTE event_discount_rate_stmt;

DEALLOCATE PREPARE event_discount_rate_stmt;

SET @add_event_base_price := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN event_base_price DECIMAL(19, 2) NULL COMMENT ''이벤트 기본가 원. FIXED_BASE_PRICE 일 때만 있다. 0 이상, 상품 기본가보다 작다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'event_base_price'
);

PREPARE event_base_price_stmt FROM @add_event_base_price;

EXECUTE event_base_price_stmt;

DEALLOCATE PREPARE event_base_price_stmt;

-- 다섯 칸이 모두 비었거나, 기간과 방식이 있고 방식에 맞는 값 하나만 있어야 한다
SET @add_event_sale_check := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD CONSTRAINT chk_products_event_sale_shape CHECK ((event_starts_on IS NULL AND event_ends_on IS NULL AND event_price_type IS NULL AND event_discount_rate IS NULL AND event_base_price IS NULL) OR (event_starts_on IS NOT NULL AND event_ends_on IS NOT NULL AND event_ends_on >= event_starts_on AND ((event_price_type = ''DISCOUNT_RATE'' AND event_discount_rate BETWEEN 1 AND 99 AND event_base_price IS NULL) OR (event_price_type = ''FIXED_BASE_PRICE'' AND event_base_price >= 0 AND event_discount_rate IS NULL))))',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND constraint_name = 'chk_products_event_sale_shape'
);

PREPARE event_sale_check_stmt FROM @add_event_sale_check;

EXECUTE event_sale_check_stmt;

DEALLOCATE PREPARE event_sale_check_stmt;

-- 진행 중 이벤트를 종료일 순으로 찾을 때 쓴다
SET @add_event_period_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_products_event_period ON products (event_ends_on, event_starts_on)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND index_name = 'idx_products_event_period'
);

PREPARE event_period_index_stmt FROM @add_event_period_index;

EXECUTE event_period_index_stmt;

DEALLOCATE PREPARE event_period_index_stmt;

-- 응모 당첨 알림 타입 추가
ALTER TABLE notifications DROP CHECK chk_notifications_type;

ALTER TABLE notifications ADD CONSTRAINT chk_notifications_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE',
        'EVENT_INTEREST_CHANGED',
        'LUCKY_DRAW_WON'
    )
);

ALTER TABLE notification_preferences DROP CHECK chk_np_type;

ALTER TABLE notification_preferences ADD CONSTRAINT chk_np_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE',
        'EVENT_INTEREST_CHANGED',
        'LUCKY_DRAW_WON'
    )
);

-- 카카오 로그인 제공자 허용
-- 카카오 로그인 연결을 user_oauths 에 저장할 수 있게 검사를 다시 만든다
ALTER TABLE user_oauths DROP CHECK chk_user_oauths_provider;

ALTER TABLE user_oauths ADD CONSTRAINT chk_user_oauths_provider CHECK (
    provider IN ('GOOGLE', 'TEST', 'KAKAO')
);

-- 네이버 로그인 제공자 허용
-- 네이버 로그인 연결을 user_oauths 에 저장할 수 있게 검사를 다시 만든다
ALTER TABLE user_oauths DROP CHECK chk_user_oauths_provider;

ALTER TABLE user_oauths ADD CONSTRAINT chk_user_oauths_provider CHECK (
    provider IN ('GOOGLE', 'TEST', 'KAKAO', 'NAVER')
);

-- 네이버 계정 추가 정보
-- 네이버 로그인에서 받은 회원이름, 성별, 연령대를 SNS 계정 정보로 둔다
ALTER TABLE user_oauths
    ADD COLUMN account_name VARCHAR(100) NULL COMMENT '네이버 회원이름. 네이버 로그인 때마다 최신 값으로 덮어씀',
    ADD COLUMN gender VARCHAR(10) NULL COMMENT '네이버 성별 코드. M 남, F 여, U 알 수 없음',
    ADD COLUMN age_range VARCHAR(20) NULL COMMENT '네이버 연령대. 예: 20-29';

-- 같은 SNS 계정이 두 줄로 연결되지 않게 제공자와 제공자 회원번호를 고유로 묶는다
-- 고유 제약이 같은 열의 색인을 만들므로 기존 찾기용 색인은 지운다
ALTER TABLE user_oauths
    DROP INDEX idx_user_oauths_provider_provider_id,
    ADD CONSTRAINT uk_user_oauths_provider_provider_id UNIQUE (provider, provider_id);

-- 글로우패스 적립금
-- 이용권을 짧은 기간으로 바꿀 때 남은 돈을 구독에 쌓고 다음 결제에서 먼저 쓴다
ALTER TABLE toss_billing_subscriptions
    ADD COLUMN credit_amount BIGINT NOT NULL DEFAULT 0 COMMENT '남은 적립금 원 단위. 다음 정기결제에서 먼저 뺌',
    ADD CONSTRAINT chk_toss_billing_subscriptions_credit CHECK (credit_amount >= 0);

-- 회차 결제가 쓴 적립금
-- 결제가 성공한 뒤 구독 적립금에서 이 값만큼 뺀다
ALTER TABLE toss_billing_charges
    ADD COLUMN credit_used BIGINT NOT NULL DEFAULT 0 COMMENT '이 회차가 쓴 적립금 원 단위. 결제 성공 뒤 구독 적립금에서 뺌',
    ADD CONSTRAINT chk_toss_billing_charges_credit_used CHECK (credit_used >= 0);

-- 이용권 변경 중복 방지와 금액·상태 검사
-- 같은 구독의 같은 회차에서 같은 기간으로의 변경은 한 줄만 둔다
ALTER TABLE toss_billing_plan_changes
    ADD CONSTRAINT uk_toss_billing_plan_changes_period_cycle UNIQUE (subscription_id, period_end_at, to_cycle_months),
    ADD INDEX idx_toss_billing_plan_changes_charge (charge_id),
    ADD CONSTRAINT chk_toss_billing_plan_changes_amounts CHECK (
        remaining_value >= 0 AND new_amount >= 0 AND credit_used >= 0 AND credit_added >= 0 AND card_amount >= 0
    ),
    ADD CONSTRAINT chk_toss_billing_plan_changes_status CHECK (status IN ('PENDING', 'DONE', 'FAILED'));

-- 예약이 만들어진 경로 일반 결제창 바로 예약 자동 담기
ALTER TABLE reservations
    ADD COLUMN booking_channel VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT '예약 경로. NORMAL 일반 결제창, QUICK_BOOK 기본 카드 바로 예약(결제 뒤 30분 바로 취소), AUTO_PICK 자동 담기(결제 뒤 2시간 바로 취소)',
    ADD CONSTRAINT chk_reservations_booking_channel CHECK (booking_channel IN ('NORMAL', 'QUICK_BOOK', 'AUTO_PICK'));


-- 자동 담기 설정 회원당 하나, 예산 0 이상
ALTER TABLE survey_auto_pick_settings
    ADD CONSTRAINT uk_survey_auto_pick_settings_user UNIQUE (user_id),
    ADD CONSTRAINT chk_survey_auto_pick_settings_max_price CHECK (max_price >= 0);

-- 한 설정에 같은 상품은 한 번만 둔다
ALTER TABLE survey_auto_pick_products
    ADD CONSTRAINT uk_survey_auto_pick_products_setting_product UNIQUE (setting_id, product_id);

-- 같은 회원과 같은 슬롯의 후보는 한 줄, 상태와 실패 이유 값 검사, 결제 대상 찾기 색인
ALTER TABLE survey_auto_pick_candidates
    ADD CONSTRAINT uk_survey_auto_pick_candidates_user_slot UNIQUE (user_id, reservation_slot_id),
    ADD CONSTRAINT chk_survey_auto_pick_candidates_status CHECK (
        status IN ('SCHEDULED', 'PROCESSING', 'SKIPPED', 'BOOKED', 'FAILED')
    ),
    ADD CONSTRAINT chk_survey_auto_pick_candidates_fail_reason CHECK (
        fail_reason IS NULL OR fail_reason IN (
            'DISABLED', 'NOT_MEMBER', 'NO_BILLING_METHOD', 'OVER_BUDGET', 'MONTHLY_LIMIT', 'SLOT_UNAVAILABLE', 'PAYMENT_FAILED'
        )
    ),
    ADD INDEX idx_survey_auto_pick_candidates_due (status, scheduled_charge_at);

-- 자동 담기 결제 예정 알림 타입 추가
ALTER TABLE notifications DROP CHECK chk_notifications_type;

ALTER TABLE notifications ADD CONSTRAINT chk_notifications_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE',
        'EVENT_INTEREST_CHANGED',
        'LUCKY_DRAW_WON',
        'AUTO_PICK_SCHEDULED'
    )
);

ALTER TABLE notification_preferences DROP CHECK chk_np_type;

ALTER TABLE notification_preferences ADD CONSTRAINT chk_np_type CHECK (
    type IN (
        'RESERVATION_CONFIRMED',
        'RESERVATION_CANCELED',
        'PAYMENT_FAILED',
        'PAYMENT_EXPIRED',
        'RESERVATION_SLOT_AVAILABLE',
        'RESERVATION_EXPIRING_SOON',
        'COMMENT_ON_MY_POST',
        'REPLY_TO_MY_COMMENT',
        'ADMIN_POST_REPORTED',
        'ADMIN_POST_AUTO_BLINDED',
        'ADMIN_PAYMENT_COMPLETED',
        'ADMIN_PAYMENT_ISSUE',
        'EVENT_INTEREST_CHANGED',
        'LUCKY_DRAW_WON',
        'AUTO_PICK_SCHEDULED'
    )
);

-- 빌링 회차 취소 중 상태 설명
-- 토스 취소를 부르기 전에 취소 중으로 표시하고 결과에 따라 완료하거나 되돌린다
ALTER TABLE toss_billing_charges
    MODIFY COLUMN status VARCHAR(30) NOT NULL COMMENT '상태. PENDING 대기, DONE 성공, FAILED 실패, CANCELING 취소 중이라 토스 결과 확인 전, CANCELED 취소 완료';

-- 빌링 회차 취소 거래 키
-- 토스 취소 응답의 거래 키를 남겨 토스 내역과 맞춰 볼 근거로 쓴다
ALTER TABLE toss_billing_charges
    ADD COLUMN cancel_transaction_key VARCHAR(200) NULL COMMENT '토스 취소 거래 키. 취소를 마칠 때 토스 응답에서 채우고 이미 취소된 응답처럼 키가 없으면 비워 둠';

-- 구독 해지 요청 시각
-- 관리자 통계의 이번 달 해지 수를 센다. 해지 예약과 바로 해지 때 남기고 철회해도 지우지 않는다
ALTER TABLE toss_billing_subscriptions
    ADD COLUMN cancel_requested_at DATETIME(6) NULL COMMENT '해지 요청 시각. 해지 예약이나 회차 환불로 바로 해지할 때 남기고 철회해도 지우지 않음. 해지 예약 뒤 바로 해지되면 처음 시각 유지';

-- 이 칸이 생기기 전에 해지 예약 또는 해지된 구독은 행 수정 시각으로 채운다
UPDATE toss_billing_subscriptions
SET cancel_requested_at = updated_at
WHERE cancel_requested_at IS NULL
  AND status IN ('CANCEL_SCHEDULED', 'CANCELED');

CREATE INDEX idx_toss_billing_subscriptions_cancel_requested
    ON toss_billing_subscriptions (cancel_requested_at);

-- 시간 칸 찜 색인
-- 갤러리는 회원별 최신순으로 읽는다. 칸 번호 색인은 외래키가 만든다
SET @add_slot_wishes_user_created_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_slot_wishes_user_created ON slot_wishes (user_id, created_at)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'slot_wishes'
      AND index_name = 'idx_slot_wishes_user_created'
);

PREPARE slot_wishes_user_created_index_stmt FROM @add_slot_wishes_user_created_index;

EXECUTE slot_wishes_user_created_index_stmt;

DEALLOCATE PREPARE slot_wishes_user_created_index_stmt;

-- 댓글 신고 수와 가림
-- 신고가 3건이 되면 가리고 관리자가 풀거나 다시 가릴 수 있다. 가림을 풀어도 신고 수는 그대로 둔다
-- 이미 적용한 DB 에 다시 돌려도 멈추지 않도록 칸, 제약, 색인이 없을 때만 만든다
SET @add_content_comments_report_count := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE content_comments ADD COLUMN report_count BIGINT NOT NULL DEFAULT 0 COMMENT ''신고한 회원 수. 3건이 되면 자동으로 가림''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'content_comments'
      AND column_name = 'report_count'
);

PREPARE add_content_comments_report_count_stmt FROM @add_content_comments_report_count;

EXECUTE add_content_comments_report_count_stmt;

DEALLOCATE PREPARE add_content_comments_report_count_stmt;

SET @add_content_comments_blinded := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE content_comments ADD COLUMN blinded TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''신고로 가린 댓글 여부. 글쓴이와 관리자만 본문을 봄''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'content_comments'
      AND column_name = 'blinded'
);

PREPARE add_content_comments_blinded_stmt FROM @add_content_comments_blinded;

EXECUTE add_content_comments_blinded_stmt;

DEALLOCATE PREPARE add_content_comments_blinded_stmt;

SET @add_content_comments_blinded_at := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE content_comments ADD COLUMN blinded_at DATETIME(6) NULL COMMENT ''가린 시각. 가림을 풀면 비움''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'content_comments'
      AND column_name = 'blinded_at'
);

PREPARE add_content_comments_blinded_at_stmt FROM @add_content_comments_blinded_at;

EXECUTE add_content_comments_blinded_at_stmt;

DEALLOCATE PREPARE add_content_comments_blinded_at_stmt;

SET @add_content_comments_report_count_check := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE content_comments ADD CONSTRAINT chk_content_comments_report_count CHECK (report_count >= 0)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'content_comments'
      AND constraint_name = 'chk_content_comments_report_count'
);

PREPARE add_content_comments_report_count_check_stmt FROM @add_content_comments_report_count_check;

EXECUTE add_content_comments_report_count_check_stmt;

DEALLOCATE PREPARE add_content_comments_report_count_check_stmt;

-- 댓글 신고 목록 색인
-- 관리자 목록은 댓글별 신고를 최근 순으로 모은다. 싫어요의 댓글 번호 색인은 외래키가 만든다
SET @add_comment_reports_comment_created_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_comment_reports_comment_created ON comment_reports (comment_id, created_at)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'comment_reports'
      AND index_name = 'idx_comment_reports_comment_created'
);

PREPARE add_comment_reports_comment_created_index_stmt FROM @add_comment_reports_comment_created_index;

EXECUTE add_comment_reports_comment_created_index_stmt;

DEALLOCATE PREPARE add_comment_reports_comment_created_index_stmt;

-- 공연 찜과 응모 행사 찜 색인
-- 갤러리는 회원별 최신순으로 읽는다. 응모 행사 번호 색인은 외래키가 만든다
SET @add_event_info_wishes_user_created_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_event_info_wishes_user_created ON event_info_wishes (user_id, created_at)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'event_info_wishes'
      AND index_name = 'idx_event_info_wishes_user_created'
);

PREPARE add_event_info_wishes_user_created_index_stmt FROM @add_event_info_wishes_user_created_index;

EXECUTE add_event_info_wishes_user_created_index_stmt;

DEALLOCATE PREPARE add_event_info_wishes_user_created_index_stmt;

SET @add_lucky_draw_wishes_user_created_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_lucky_draw_wishes_user_created ON lucky_draw_wishes (user_id, created_at)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'lucky_draw_wishes'
      AND index_name = 'idx_lucky_draw_wishes_user_created'
);

PREPARE add_lucky_draw_wishes_user_created_index_stmt FROM @add_lucky_draw_wishes_user_created_index;

EXECUTE add_lucky_draw_wishes_user_created_index_stmt;

DEALLOCATE PREPARE add_lucky_draw_wishes_user_created_index_stmt;

-- =============================================================================
-- 서비스를 멈추지 않고 수집 시각 칸 바꾸기 5단계 앞부분: 옛 칸 쓰기 멈춤
-- -----
-- 목적
-- - 4단계까지 서버와 대시보드가 새 칸 collected_at_tz만 읽게 됐다
-- - 새 서버는 옛 칸 collected_at에 더는 쓰지 않으므로 옛 칸이 비어 있어도 되게 바꾼다
-- 대상
-- - 마이에스큐엘 / event_collect_log 표
-- 주의
-- - 이 SQL을 먼저 실행하고 그다음 새 서버를 띄운다. 순서가 바뀌면 새 서버의 수집 기록 저장이 실패한다
-- - 아직 옛 칸에 쓰는 옛 서버도 그대로 동작한다
-- - 마이에스큐엘은 비어 있어도 되게 바꿀 때 표를 새로 만들어 옮긴다. 그동안에도 읽기와 쓰기는 막지 않는 방식으로만 실행하고, 그 방식이 안 되면 그냥 실패한다
-- - 이미 비어 있어도 되는 칸이면 아무것도 하지 않는다
-- - 다른 작업이 이 표를 붙잡고 있으면 5초까지만 기다린다
-- - 옛 칸을 실제로 지우는 것은 5단계 뒷부분이고 따로 실행한다
-- 연관
-- - EventCollectLog, ZeroDowntimeContractMigrationTest
-- =============================================================================
-- 무중단 전환 5단계 쓰기 멈춤 시작
SET SESSION lock_wait_timeout = 5;

SET @collected_at_nullable := (
    SELECT IF(
        COUNT(*) = 1,
        'ALTER TABLE event_collect_log MODIFY COLUMN collected_at DATETIME(6) NULL COMMENT ''옛 수집 시각 칸. 무중단 전환 5단계 앞부분부터 서버가 쓰지 않아 비어 있을 수 있고, 5단계 뒷부분에서 지운다. 수집 시각은 collected_at_tz를 읽는다'', ALGORITHM=INPLACE, LOCK=NONE',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'event_collect_log'
      AND column_name = 'collected_at'
      AND is_nullable = 'NO'
);

PREPARE collected_at_nullable_stmt FROM @collected_at_nullable;

EXECUTE collected_at_nullable_stmt;

DEALLOCATE PREPARE collected_at_nullable_stmt;

SET SESSION lock_wait_timeout = DEFAULT;
-- 무중단 전환 5단계 쓰기 멈춤 끝

-- =============================================================================
-- 상품 판매 기간
-- -----
-- 목적
-- - 손님이 상품을 살 수 있는 기간을 상품마다 정한다. 기간이 끝나면 서버가 요청 순간에 구매를 거절한다
-- 대상
-- - 마이에스큐엘 / products 표
-- 주의
-- - 두 칸이 모두 비어 있으면 늘 판매 중이다. 기존 상품은 모두 비어 있다
-- - 서울 시각 분 단위로 담는다. 종료 시각 뒤 1분까지 받고 그다음부터 거절한다
-- - 이미 칸이나 제약이 있으면 건너뛴다
-- 연관
-- - ProductSalePeriod, docs/spec/product-sale-period.md
-- =============================================================================
SET @add_sale_starts_at := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN sale_starts_at DATETIME(6) NULL COMMENT ''판매 시작 일시 Asia/Seoul 기준 분 단위. 비어 있으면 늘 판매 중''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'sale_starts_at'
);

PREPARE sale_starts_at_stmt FROM @add_sale_starts_at;

EXECUTE sale_starts_at_stmt;

DEALLOCATE PREPARE sale_starts_at_stmt;

SET @add_sale_ends_at := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN sale_ends_at DATETIME(6) NULL COMMENT ''판매 종료 일시 Asia/Seoul 기준 분 단위. 이 시각 뒤 1분까지 구매를 받는다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'sale_ends_at'
);

PREPARE sale_ends_at_stmt FROM @add_sale_ends_at;

EXECUTE sale_ends_at_stmt;

DEALLOCATE PREPARE sale_ends_at_stmt;

-- 두 칸이 모두 비었거나, 둘 다 있고 종료가 시작보다 늦어야 한다
SET @add_sale_period_check := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD CONSTRAINT chk_products_sale_period CHECK ((sale_starts_at IS NULL AND sale_ends_at IS NULL) OR (sale_starts_at IS NOT NULL AND sale_ends_at IS NOT NULL AND sale_ends_at > sale_starts_at))',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND constraint_name = 'chk_products_sale_period'
);

PREPARE sale_period_check_stmt FROM @add_sale_period_check;

EXECUTE sale_period_check_stmt;

DEALLOCATE PREPARE sale_period_check_stmt;

-- =============================================================================
-- 무중단 전환 5단계 뒷부분: 옛 수집 시각 칸 지우기
-- -----
-- 목적
-- - 서버와 대시보드가 더는 읽지도 쓰지도 않는 옛 칸 collected_at 을 지운다
-- 대상
-- - 마이에스큐엘 / event_collect_log 표
-- 주의
-- - 운영 DB 는 docs 의 기존 DB 적용 SQL 로 먼저 백업한 뒤 지운다
-- - 표 정보만 바꾸는 방식으로 지워 기록을 다시 쓰지 않는다
-- - 다른 작업이 이 표를 오래 붙잡고 있으면 5초만 기다리고 포기한다. 나중에 다시 실행하면 된다
-- 연관
-- - EventCollectLog, ZeroDowntimeContractMigrationTest
-- =============================================================================
-- 무중단 전환 5단계 옛 칸 지우기 시작
SET SESSION lock_wait_timeout = 5;

SET @drop_collected_at := (
    SELECT IF(
        COUNT(*) = 1,
        'ALTER TABLE event_collect_log DROP COLUMN collected_at, ALGORITHM=INSTANT',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'event_collect_log'
      AND column_name = 'collected_at'
);

PREPARE drop_collected_at_stmt FROM @drop_collected_at;

EXECUTE drop_collected_at_stmt;

DEALLOCATE PREPARE drop_collected_at_stmt;

SET SESSION lock_wait_timeout = DEFAULT;
-- 무중단 전환 5단계 옛 칸 지우기 끝

-- =============================================================================
-- 상품 허용 인원·허용 개수
-- -----
-- 목적
-- - 장소 상품은 칸마다 허용 인원, 물건 상품은 상품 전체 허용 개수까지만 판다
-- - 잡아 둔 수와 확정 수는 저장하지 않고 예약을 만들 때 칸을 잠근 채 예약 수량 합으로 센다
-- 대상
-- - 마이에스큐엘 / products, reservation_slots, reservations 표
-- 주의
-- - 기존 상품은 장소, 칸마다 허용 1, 1인 최대 1 이 되어 지금 동작이 그대로 남는다
-- - 물건 상품은 숨은 수량 칸 하나를 slot_kind STOCK 으로 둔다
-- - 옛 칸 is_booked, hold_reservation_id, hold_expires_at 은 이번에 지우지 않는다
-- - 이미 칸이나 제약이 있으면 건너뛴다
-- 연관
-- - ProductKind, ReservationSlot, docs/adr/2026-12-02-product-capacity.md
-- =============================================================================
SET @add_product_kind := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN product_kind VARCHAR(20) NOT NULL DEFAULT ''PLACE'' COMMENT ''상품 종류. PLACE 장소는 칸마다 허용 인원, GOODS 물건은 상품 전체 허용 개수로 판다''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'product_kind'
);

PREPARE product_kind_stmt FROM @add_product_kind;

EXECUTE product_kind_stmt;

DEALLOCATE PREPARE product_kind_stmt;

SET @add_per_member_limit := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN per_member_limit INT NOT NULL DEFAULT 1 COMMENT ''한 회원이 같은 칸 또는 같은 물건 상품에 가질 수 있는 잡아 둔 수와 확정 수 합의 최대. 1~10000''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'per_member_limit'
);

PREPARE per_member_limit_stmt FROM @add_per_member_limit;

EXECUTE per_member_limit_stmt;

DEALLOCATE PREPARE per_member_limit_stmt;

SET @add_slot_capacity := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN slot_capacity INT NOT NULL DEFAULT 1 COMMENT ''새로 만드는 시간 칸의 허용 인원. 수정하면 기존 칸에도 같이 맞춘다. 1~10000''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'slot_capacity'
);

PREPARE slot_capacity_stmt FROM @add_slot_capacity;

EXECUTE slot_capacity_stmt;

DEALLOCATE PREPARE slot_capacity_stmt;

SET @add_capacity := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE reservation_slots ADD COLUMN capacity INT NOT NULL DEFAULT 1 COMMENT ''이 칸의 허용 수. 장소는 인원, 물건 수량 칸은 개수. 1~10000''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'reservation_slots'
      AND column_name = 'capacity'
);

PREPARE capacity_stmt FROM @add_capacity;

EXECUTE capacity_stmt;

DEALLOCATE PREPARE capacity_stmt;

SET @add_slot_kind := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE reservation_slots ADD COLUMN slot_kind VARCHAR(20) NOT NULL DEFAULT ''TIME'' COMMENT ''칸 종류. TIME 체험 시간 칸, STOCK 물건 상품의 숨은 수량 칸''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'reservation_slots'
      AND column_name = 'slot_kind'
);

PREPARE slot_kind_stmt FROM @add_slot_kind;

EXECUTE slot_kind_stmt;

DEALLOCATE PREPARE slot_kind_stmt;

SET @add_quantity := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE reservations ADD COLUMN quantity INT NOT NULL DEFAULT 1 COMMENT ''예약 한 건의 인원 또는 개수. 1~10000''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'reservations'
      AND column_name = 'quantity'
);

PREPARE quantity_stmt FROM @add_quantity;

EXECUTE quantity_stmt;

DEALLOCATE PREPARE quantity_stmt;

-- 종류와 수의 허용 범위를 지킨다
SET @add_chk_products_kind := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD CONSTRAINT chk_products_kind CHECK (product_kind IN (''PLACE'', ''GOODS''))',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND constraint_name = 'chk_products_kind'
);

PREPARE chk_products_kind_stmt FROM @add_chk_products_kind;

EXECUTE chk_products_kind_stmt;

DEALLOCATE PREPARE chk_products_kind_stmt;

SET @add_chk_products_per_member_limit := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD CONSTRAINT chk_products_per_member_limit CHECK (per_member_limit BETWEEN 1 AND 10000)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND constraint_name = 'chk_products_per_member_limit'
);

PREPARE chk_products_per_member_limit_stmt FROM @add_chk_products_per_member_limit;

EXECUTE chk_products_per_member_limit_stmt;

DEALLOCATE PREPARE chk_products_per_member_limit_stmt;

SET @add_chk_products_slot_capacity := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD CONSTRAINT chk_products_slot_capacity CHECK (slot_capacity BETWEEN 1 AND 10000 AND per_member_limit <= slot_capacity)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND constraint_name = 'chk_products_slot_capacity'
);

PREPARE chk_products_slot_capacity_stmt FROM @add_chk_products_slot_capacity;

EXECUTE chk_products_slot_capacity_stmt;

DEALLOCATE PREPARE chk_products_slot_capacity_stmt;

SET @add_chk_reservation_slots_capacity := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE reservation_slots ADD CONSTRAINT chk_reservation_slots_capacity CHECK (capacity BETWEEN 1 AND 10000)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'reservation_slots'
      AND constraint_name = 'chk_reservation_slots_capacity'
);

PREPARE chk_reservation_slots_capacity_stmt FROM @add_chk_reservation_slots_capacity;

EXECUTE chk_reservation_slots_capacity_stmt;

DEALLOCATE PREPARE chk_reservation_slots_capacity_stmt;

SET @add_chk_reservation_slots_kind := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE reservation_slots ADD CONSTRAINT chk_reservation_slots_kind CHECK (slot_kind IN (''TIME'', ''STOCK''))',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'reservation_slots'
      AND constraint_name = 'chk_reservation_slots_kind'
);

PREPARE chk_reservation_slots_kind_stmt FROM @add_chk_reservation_slots_kind;

EXECUTE chk_reservation_slots_kind_stmt;

DEALLOCATE PREPARE chk_reservation_slots_kind_stmt;

SET @add_chk_reservations_quantity := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE reservations ADD CONSTRAINT chk_reservations_quantity CHECK (quantity BETWEEN 1 AND 10000)',
        'SELECT 1'
    )
    FROM information_schema.table_constraints
    WHERE table_schema = DATABASE()
      AND table_name = 'reservations'
      AND constraint_name = 'chk_reservations_quantity'
);

PREPARE chk_reservations_quantity_stmt FROM @add_chk_reservations_quantity;

EXECUTE chk_reservations_quantity_stmt;

DEALLOCATE PREPARE chk_reservations_quantity_stmt;


-- =============================================================================
-- 운영 변경 요청을 보낸 관리자
-- -----
-- 목적
-- - 에이전트 요청도 실제로 부른 로그인 관리자를 남겨 본인 승인을 막는다
-- 대상
-- - 마이에스큐엘 / ops_change_request.requested_via_user_id
-- 주의
-- - 기존 요청은 비어 있고 승인 제한을 받지 않는다
-- - 본인 승인 금지는 설정 app.ops.require-second-approver 로 켜고 끈다
-- 연관
-- - OpsChangeCommandService, OpsChangeRequest, ContentModerationReviewService
-- =============================================================================

SET @add_ops_requested_via := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE ops_change_request ADD COLUMN requested_via_user_id BIGINT NULL COMMENT ''요청을 실제로 보낸 로그인 관리자 ID. 에이전트 요청은 MCP 를 부른 관리자. 설정이 켜져 있으면 이 사람은 승인하지 못한다. 기존 요청은 비어 있음''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'ops_change_request'
      AND column_name = 'requested_via_user_id'
);

PREPARE ops_requested_via_stmt FROM @add_ops_requested_via;

EXECUTE ops_requested_via_stmt;

DEALLOCATE PREPARE ops_requested_via_stmt;

-- 같은 대상의 처리 중 요청 조회
SET @add_ops_type_target_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_ops_change_request_type_target ON ops_change_request (type, target)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'ops_change_request'
      AND index_name = 'idx_ops_change_request_type_target'
);

PREPARE ops_type_target_index_stmt FROM @add_ops_type_target_index;

EXECUTE ops_type_target_index_stmt;

DEALLOCATE PREPARE ops_type_target_index_stmt;

-- 운영 변경 종류와 대상 설명에 댓글·게시글 처리를 더한다
ALTER TABLE ops_change_request
    MODIFY COLUMN type VARCHAR(80) NOT NULL COMMENT '변경 종류. EVENT_MATCH_MERGE(원본을 글로벌 공연에 연결), EVENT_MASTER_MERGE(글로벌 공연끼리 병합), CONTENT_COMMENT_MODERATION(댓글 가리기·풀기), GLOW_POST_MODERATION(GLOW 게시글 가리기·풀기)',
    MODIFY COLUMN target VARCHAR(255) NOT NULL COMMENT '변경 대상. 공연 병합은 공급처|공급처ID, 댓글·게시글 처리는 댓글 ID 또는 게시글 ID';

-- ----------------------------------------------------------------------------
-- [A4] products — 상품 주의사항
-- ----------------------------------------------------------------------------

-- 주의사항이 없는 상품은 비어 있다

SET @add_precautions := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE products ADD COLUMN precautions TEXT NULL COMMENT ''상품 주의사항 글. 앞뒤 공백을 뺀 1~2000자, 코드 포인트 기준. 없으면 NULL''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'products'
      AND column_name = 'precautions'
);

PREPARE precautions_stmt FROM @add_precautions;

EXECUTE precautions_stmt;

DEALLOCATE PREPARE precautions_stmt;

-- ----------------------------------------------------------------------------
-- idolglow_articles — 웹진 기사의 아카이브 분류
-- ----------------------------------------------------------------------------

-- 기존 기사는 묶음이 비어 있어 아카이브에 나오지 않는다

SET @add_archive_group := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE idolglow_articles ADD COLUMN archive_group VARCHAR(20) NULL COMMENT ''아카이브 묶음. NEWS, TRAVEL, GLOW, GUIDE. 비어 있으면 아카이브에 나오지 않음''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_articles'
      AND column_name = 'archive_group'
);

PREPARE archive_group_stmt FROM @add_archive_group;

EXECUTE archive_group_stmt;

DEALLOCATE PREPARE archive_group_stmt;

SET @add_archive_sub_menu := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE idolglow_articles ADD COLUMN archive_sub_menu VARCHAR(40) NULL COMMENT ''아카이브 하위 메뉴. 묶음이 TRAVEL, GLOW, GUIDE 일 때만 있음''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_articles'
      AND column_name = 'archive_sub_menu'
);

PREPARE archive_sub_menu_stmt FROM @add_archive_sub_menu;

EXECUTE archive_sub_menu_stmt;

DEALLOCATE PREPARE archive_sub_menu_stmt;

SET @add_archive_members_only := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE idolglow_articles ADD COLUMN archive_members_only BOOLEAN NOT NULL DEFAULT FALSE COMMENT ''회원 전용 여부. 참이면 이용권 회원만 본문을 봄''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_articles'
      AND column_name = 'archive_members_only'
);

PREPARE archive_members_only_stmt FROM @add_archive_members_only;

EXECUTE archive_members_only_stmt;

DEALLOCATE PREPARE archive_members_only_stmt;

SET @add_archive_version := (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE idolglow_articles ADD COLUMN archive_version BIGINT NOT NULL DEFAULT 0 COMMENT ''아카이브 분류가 바뀔 때마다 1씩 커지는 수. 분류한 적이 없으면 0''',
        'SELECT 1'
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_articles'
      AND column_name = 'archive_version'
);

PREPARE archive_version_stmt FROM @add_archive_version;

EXECUTE archive_version_stmt;

DEALLOCATE PREPARE archive_version_stmt;

-- 아카이브 글 목록을 묶음과 하위 메뉴로 거르는 조회

SET @add_idolglow_articles_archive_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_idolglow_articles_archive ON idolglow_articles (archive_group, archive_sub_menu)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'idolglow_articles'
      AND index_name = 'idx_idolglow_articles_archive'
);

PREPARE idolglow_articles_archive_index_stmt FROM @add_idolglow_articles_archive_index;

EXECUTE idolglow_articles_archive_index_stmt;

DEALLOCATE PREPARE idolglow_articles_archive_index_stmt;

-- 중계기가 아직 안 보낸 아카이브 변경 기록을 순서대로 읽는 조회

SET @add_archive_outbox_unsent_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_archive_outbox_unsent ON archive_outbox (sent_at, id)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'archive_outbox'
      AND index_name = 'idx_archive_outbox_unsent'
);

PREPARE archive_outbox_unsent_index_stmt FROM @add_archive_outbox_unsent_index;

EXECUTE archive_outbox_unsent_index_stmt;

DEALLOCATE PREPARE archive_outbox_unsent_index_stmt;

-- 조회용 메타를 묶음과 하위 메뉴로 거르는 조회

SET @add_archive_meta_projection_group_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_archive_meta_projection_group ON archive_meta_projection (archive_group, archive_sub_menu, deleted)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'archive_meta_projection'
      AND index_name = 'idx_archive_meta_projection_group'
);

PREPARE archive_meta_projection_group_index_stmt FROM @add_archive_meta_projection_group_index;

EXECUTE archive_meta_projection_group_index_stmt;

DEALLOCATE PREPARE archive_meta_projection_group_index_stmt;

-- 아직 다시 처리하지 않은 실패 건을 최근 순으로 읽는 조회

SET @add_archive_dead_letter_pending_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE INDEX idx_archive_dead_letter_pending ON archive_dead_letter (reprocessed_at, id)',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'archive_dead_letter'
      AND index_name = 'idx_archive_dead_letter_pending'
);

PREPARE archive_dead_letter_pending_index_stmt FROM @add_archive_dead_letter_pending_index;

EXECUTE archive_dead_letter_pending_index_stmt;

DEALLOCATE PREPARE archive_dead_letter_pending_index_stmt;

-- 안내 장소 종류에 아카데미 추가
-- - 이미 만들어진 표의 종류 제약을 다섯 종류로 바꾼다
ALTER TABLE archive_guide_places DROP CHECK chk_archive_guide_places_kind;

ALTER TABLE archive_guide_places ADD CONSTRAINT chk_archive_guide_places_kind
    CHECK (kind IN ('FOOD', 'METRO', 'AREA_REGION', 'AREA_SPOT', 'ACADEMY'));

-- 이용권 변경 적립금의 원본 회차
-- 적립금을 만든 기간을 낸 회차를 남겨 그 회차를 환불할 때 회수할 적립금을 찾는다
ALTER TABLE toss_billing_plan_changes
    ADD COLUMN source_charge_id BIGINT NULL COMMENT '적립금을 만든 기간을 낸 회차 아이디. 그 뒤 카드 차액 변경이 있었거나 예전 기록이면 비움';

-- 빌링 회차 환불 때 회수할 적립금과 정산 검토
-- 회수 금액은 환불 준비 때 적고 토스 취소가 확인된 뒤 한 번만 뺀다
ALTER TABLE toss_billing_charges
    ADD COLUMN credit_forfeit BIGINT NOT NULL DEFAULT 0 COMMENT '이 회차를 환불할 때 구독 적립금에서 회수할 금액 원 단위. 환불 준비 때 적고 취소 완료 때 뺌',
    ADD COLUMN refund_review_reason VARCHAR(40) NULL COMMENT '자동 환불을 멈추고 정산 검토로 넘긴 사유. CREDIT_USED 적립금 사용, CREDIT_SOURCE_UNKNOWN 출처 모름, CHARGE_USED_CREDIT 적립금을 쓴 회차, PLAN_CHANGE_CHARGE 변경 차액 회차, FORFEIT_SHORTFALL 회수 잔액 부족',
    ADD COLUMN refund_review_at DATETIME(6) NULL COMMENT '정산 검토로 넘긴 첫 시각',
    ADD CONSTRAINT chk_toss_billing_charges_credit_forfeit CHECK (credit_forfeit >= 0);

-- 구독 첫 결제 대기
-- 구독 시작과 정지 해제 뒤 첫 결제가 끝날 때까지 상태가 ACTIVE 여도 혜택을 주지 않는다
ALTER TABLE toss_billing_subscriptions
    ADD COLUMN awaiting_first_charge BOOLEAN NOT NULL DEFAULT FALSE COMMENT '구독 시작·정지 해제 뒤 첫 결제를 기다리는 중이면 참. 참이면 혜택 없음. 결제 완료 때 거짓으로 바꿈';

-- 아카이브 학교와 안내 장소의 공개 상태
-- 회원 화면과 검색은 PUBLISHED 만 보이고 이미 있는 행은 PUBLISHED 로 시작한다
ALTER TABLE archive_schools
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED' COMMENT '공개 상태. DRAFT 초안, PUBLISHED 공개, HIDDEN 숨김. 회원 화면과 검색은 PUBLISHED 만',
    ADD CONSTRAINT chk_archive_schools_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'HIDDEN'));

ALTER TABLE archive_guide_places
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED' COMMENT '공개 상태. DRAFT 초안, PUBLISHED 공개, HIDDEN 숨김. 회원 화면은 PUBLISHED 만',
    ADD CONSTRAINT chk_archive_guide_places_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'HIDDEN'));

-- 예약 금액 스냅샷과 쿠폰
-- 결제 금액 total_price 는 주문 금액 order_amount 에서 쿠폰 할인액을 뺀 값이다
-- 이미 있는 예약은 주문 금액을 결제 금액으로 채우고 할인 전 금액과 이벤트 할인은 알 수 없어 비워 둔다
ALTER TABLE reservations
    ADD COLUMN list_price DECIMAL(15, 2) NULL COMMENT '할인 전 금액. 상품 정가 곱하기 수량. 쿠폰 도입 전 예약은 비움',
    ADD COLUMN event_discount DECIMAL(15, 2) NULL COMMENT '이벤트 할인액. 쿠폰 도입 전 예약은 비움',
    ADD COLUMN order_amount DECIMAL(15, 2) NULL COMMENT '쿠폰 적용 전 주문 금액. 이벤트·회원 할인과 수량 반영',
    ADD COLUMN coupon_discount DECIMAL(15, 2) NOT NULL DEFAULT 0 COMMENT '쿠폰 할인액. 원 단위',
    ADD COLUMN user_coupon_id BIGINT NULL COMMENT '사용 예약한 발급 쿠폰 아이디',
    ADD COLUMN coupon_snapshot_json TEXT NULL COMMENT '예약 때 적용한 쿠폰 조건 사본. 정의가 바뀌어도 그대로';

UPDATE reservations SET order_amount = total_price + coupon_discount WHERE order_amount IS NULL;

ALTER TABLE reservations
    ADD CONSTRAINT chk_reservations_coupon_amount
        CHECK (coupon_discount >= 0 AND (order_amount IS NULL OR order_amount = total_price + coupon_discount)),
    ADD CONSTRAINT fk_reservations_user_coupon FOREIGN KEY (user_coupon_id) REFERENCES user_coupons (id);

-- =============================================================================
-- 장애 기록 수동 복구 요청 중복 막기
-- -----
-- 목적
-- - 같은 장애 기록에 승인 대기 또는 실행 대기인 실패 건 다시 처리 요청이 두 건 생기지 않게 한다
-- 대상
-- - 마이에스큐엘 / ops_change_request
-- 주의
-- - 마이에스큐엘은 조건부 색인이 없어 식 색인을 쓴다. 조건에 맞지 않는 행은 NULL 이라 겹쳐도 된다
-- - 거절, 적용, 되돌림 요청과 다른 변경 종류는 막지 않는다
-- 연관
-- - ArchiveDeadLetterReprocessChangeHandler, OpsChangeCommandService
-- =============================================================================

-- 장애 기록 하나에 진행 중인 다시 처리 요청은 하나
SET @add_ops_active_reprocess_index := (
    SELECT IF(
        COUNT(*) = 0,
        'CREATE UNIQUE INDEX uk_ops_change_request_active_reprocess ON ops_change_request ((CASE WHEN type = ''ARCHIVE_DEAD_LETTER_REPROCESS'' AND status IN (''REQUESTED'', ''APPROVED'') THEN target END))',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'ops_change_request'
      AND index_name = 'uk_ops_change_request_active_reprocess'
);

PREPARE ops_active_reprocess_index_stmt FROM @add_ops_active_reprocess_index;

EXECUTE ops_active_reprocess_index_stmt;

DEALLOCATE PREPARE ops_active_reprocess_index_stmt;
