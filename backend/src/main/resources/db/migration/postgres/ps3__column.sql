-- =============================================================================
-- column: 컬럼·제약·인덱스
-- -----
-- 목적
-- - 컬럼 추가·변경, 제약, 인덱스를 한 파일에 모은다.
-- 대상
-- - ps
-- 주의
-- - 새 데이터베이스는 setting, create, column, comment, insert, select 순서로 실행한다
-- - 이미 반영된 데이터베이스에는 이 묶음을 다시 실행하지 않는다
-- =============================================================================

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

-- 예약 보류, 결제, 알림, 회원 권한 관련 변경
-- -
-- users: 허용되는 role 값 범위를 넓힌다
-- -
ALTER TABLE users DROP CONSTRAINT chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

-- -
-- reservation_slots: 홀드 상태 컬럼 추가
-- -
ALTER TABLE reservation_slots ADD COLUMN hold_reservation_id BIGINT;

ALTER TABLE reservation_slots ADD COLUMN hold_expires_at TIMESTAMP;

ALTER TABLE reservation_slots
    ADD CONSTRAINT fk_reservation_slots_hold_reservation FOREIGN KEY (hold_reservation_id) REFERENCES reservations (id);

CREATE INDEX idx_reservation_slots_hold ON reservation_slots (hold_reservation_id, hold_expires_at);

-- -
-- reservations: 만료/확정/취소 메타 추가
-- -
ALTER TABLE reservations ADD COLUMN expires_at TIMESTAMP;

ALTER TABLE reservations ADD COLUMN confirmed_at TIMESTAMP;

ALTER TABLE reservations ADD COLUMN canceled_at TIMESTAMP;

ALTER TABLE reservations ADD COLUMN cancel_reason VARCHAR(40);

ALTER TABLE reservations
    ADD CONSTRAINT chk_reservations_cancel_reason CHECK (
        cancel_reason IS NULL OR cancel_reason IN ('USER_REQUESTED', 'PAYMENT_FAILED', 'PAYMENT_EXPIRED', 'ADMIN_CANCELED')
    );

CREATE INDEX idx_reservations_status_expires_at ON reservations (status, expires_at);

CREATE INDEX idx_payments_status_updated_at ON payments (status, updated_at);

CREATE INDEX idx_notifications_user_read_created ON notifications (user_id, read_at, created_at);

CREATE INDEX IF NOT EXISTS idx_images_aggregate ON images (aggregate_type, aggregate_id, sort_order);

ALTER TABLE user_oauths
    ADD COLUMN profile_name VARCHAR(255);

ALTER TABLE user_oauths
    ADD COLUMN profile_image_url VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_images_aggregate ON images (aggregate_type, aggregate_id, sort_order);

ALTER TABLE users
    ADD COLUMN profile_image_url VARCHAR(500) NULL;

ALTER TABLE users
    ADD COLUMN password_hash VARCHAR(255) NULL;

DROP INDEX IF EXISTS idx_users_email;

CREATE UNIQUE INDEX uq_users_email ON users (email);

CREATE UNIQUE INDEX uq_users_nickname ON users (nickname);

-- 리뷰 신뢰도: 예약 연동, 도움돼요, 신고/숨김

ALTER TABLE product_reviews ADD COLUMN reservation_id BIGINT NULL;

ALTER TABLE product_reviews ADD COLUMN helpful_count BIGINT NOT NULL DEFAULT 0;

ALTER TABLE product_reviews ADD COLUMN hidden_at TIMESTAMP NULL;

ALTER TABLE product_reviews ADD COLUMN hidden_reason VARCHAR(80) NULL;

ALTER TABLE product_reviews ADD CONSTRAINT fk_product_reviews_reservation
    FOREIGN KEY (reservation_id) REFERENCES reservations (id);

CREATE UNIQUE INDEX uk_product_reviews_reservation_id ON product_reviews (reservation_id);

CREATE INDEX idx_helpful_review_id ON product_review_helpful_votes (review_id);

CREATE INDEX idx_report_review_id ON product_review_reports (review_id);

CREATE INDEX idx_rsw_slot ON reservation_slot_waitlist (reservation_slot_id);

CREATE INDEX idx_rsw_user ON reservation_slot_waitlist (user_id);

-- 결제대행사 연동에 맞춘 결제 스키마 확장
-- -
-- 결제 제공자와 상태 코드 목록을 애플리케이션 규칙에 맞게 다시 정한다
-- -
ALTER TABLE payments DROP CONSTRAINT chk_payments_provider;

ALTER TABLE payments DROP CONSTRAINT chk_payments_status;

-- -
-- payments: 대행사 연동용 컬럼을 추가한다
-- -
ALTER TABLE payments ADD COLUMN payment_no VARCHAR(64) NULL;

ALTER TABLE payments ADD COLUMN order_id VARCHAR(200) NULL;

ALTER TABLE payments ADD COLUMN payment_key VARCHAR(200) NULL;

ALTER TABLE payments ADD COLUMN order_name VARCHAR(255) NULL;

ALTER TABLE payments ADD COLUMN supplied_amount NUMERIC(15, 2) NULL;

ALTER TABLE payments ADD COLUMN vat NUMERIC(15, 2) NULL;

ALTER TABLE payments ADD COLUMN tax_free_amount NUMERIC(15, 2) NULL;

ALTER TABLE payments ADD COLUMN currency VARCHAR(10) NULL;

ALTER TABLE payments ADD COLUMN gateway_method VARCHAR(50) NULL;

ALTER TABLE payments ADD COLUMN gateway_type VARCHAR(50) NULL;

ALTER TABLE payments ADD COLUMN external_status VARCHAR(50) NULL;

ALTER TABLE payments ADD COLUMN requested_at TIMESTAMP NULL;

ALTER TABLE payments ADD COLUMN last_transaction_key VARCHAR(200) NULL;

ALTER TABLE payments ADD COLUMN fail_code VARCHAR(100) NULL;

ALTER TABLE payments ADD COLUMN canceled_at TIMESTAMP NULL;

ALTER TABLE payments ADD COLUMN cancel_amount NUMERIC(15, 2) NOT NULL DEFAULT 0;

ALTER TABLE payments ADD COLUMN card_company VARCHAR(100) NULL;

ALTER TABLE payments ADD COLUMN card_number VARCHAR(50) NULL;

ALTER TABLE payments ADD COLUMN installment_plan_months INT NULL;

ALTER TABLE payments ADD COLUMN is_interest_free BOOLEAN NULL;

ALTER TABLE payments ADD COLUMN virtual_account_bank VARCHAR(100) NULL;

ALTER TABLE payments ADD COLUMN virtual_account_number VARCHAR(100) NULL;

ALTER TABLE payments ADD COLUMN virtual_account_due_date TIMESTAMP NULL;

ALTER TABLE payments ADD COLUMN easy_pay_provider VARCHAR(100) NULL;

ALTER TABLE payments ADD COLUMN raw_response_json TEXT NULL;

ALTER TABLE payments ADD COLUMN idempotency_key VARCHAR(100) NULL;

ALTER TABLE payments ALTER COLUMN payment_no SET NOT NULL;

ALTER TABLE payments ALTER COLUMN order_id SET NOT NULL;

-- 내부 결제 번호, 가맹점 주문 번호, 대행사 결제 키, 승인 시 중복 방지 키는 각각 유일해야 한다
ALTER TABLE payments ADD CONSTRAINT uk_payments_payment_no UNIQUE (payment_no);

ALTER TABLE payments ADD CONSTRAINT uk_payments_order_id UNIQUE (order_id);

ALTER TABLE payments ADD CONSTRAINT uk_payments_payment_key UNIQUE (payment_key);

ALTER TABLE payments ADD CONSTRAINT uk_payments_idempotency_key UNIQUE (idempotency_key);

ALTER TABLE payments ADD CONSTRAINT chk_payments_provider CHECK (provider IN ('MOCK', 'TOSS'));

ALTER TABLE payments ADD CONSTRAINT chk_payments_status CHECK (
    status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELED', 'EXPIRED', 'REFUNDED', 'PARTIAL_CANCELED')
);

-- 결제 상태와 키로 빠르게 찾기 위한 인덱스
CREATE INDEX idx_payments_external_status ON payments (external_status);

CREATE INDEX idx_payments_payment_key ON payments (payment_key);

CREATE INDEX idx_payment_logs_payment_id ON payment_logs (payment_id);

CREATE INDEX idx_payment_logs_order_id ON payment_logs (order_id);

CREATE INDEX idx_payment_logs_created_at ON payment_logs (created_at);

CREATE INDEX idx_payment_refunds_payment_id ON payment_refunds (payment_id);

CREATE INDEX idx_payment_refunds_reservation_id ON payment_refunds (reservation_id);

CREATE INDEX idx_payment_refunds_status ON payment_refunds (status);

-- 알림 설정 테이블 + 만료 예정 알림 타입
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS chk_notifications_type;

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

-- 사용자 기준 설정 조회·배치 스캔용
CREATE INDEX IF NOT EXISTS idx_np_user_id ON notification_preferences (user_id);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created_at ON admin_audit_logs (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_admin_user ON admin_audit_logs (admin_user_id);

-- 리뷰 반응·신고 테이블에 수정 시각 컬럼이 없으면 추가한다. 애플리케이션과 스키마를 맞추기 위함이다.
-- 기존 데이터는 마이그레이션 시점 시각으로 채우고, 이후 값은 애플리케이션 감사 로직이 갱신한다.

ALTER TABLE product_review_helpful_votes
    ADD COLUMN updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

ALTER TABLE product_review_reports
    ADD COLUMN updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

-- 이슈별 기사 목록 조회용
create index if not exists idx_idolglow_articles_issue_id on idolglow_articles(issue_id);

create index if not exists idx_newsletters_published_at on newsletters(published_at);

create index if not exists idx_email_subscriptions_active on email_subscriptions(active);

create index if not exists idx_subscription_dispatch_histories_dispatched_at on subscription_dispatch_histories(dispatched_at);

create index if not exists idx_admin_audit_logs_created_at on admin_audit_logs (created_at desc);

create index if not exists idx_admin_audit_logs_admin_user on admin_audit_logs (admin_user_id);

create index if not exists idx_idolglow_articles_issue_id on idolglow_articles(issue_id);

create index if not exists idx_newsletters_published_at on newsletters (published_at);

create index if not exists idx_email_subscriptions_active on email_subscriptions(active);

create index if not exists idx_subscription_dispatch_histories_dispatched_at
    on subscription_dispatch_histories(dispatched_at);

create index if not exists editor_documents_updated_at_idx
    on editor_documents (updated_at desc);

create index if not exists editor_documents_publication_status_idx
    on editor_documents (publication_status, updated_at desc);

create index if not exists editor_documents_url_slug_idx
    on editor_documents (url_slug);

create index if not exists editor_assets_uploaded_at_idx
    on editor_assets (uploaded_at desc);

-- -
-- pg_search 가 설치된 경우에만 BM25 검색 인덱스를 시도한다
-- 확장이 없으면 애플리케이션은 ILIKE 기반 검색으로 동작한다
-- -
do $pgsearch$
begin
    if exists (select 1 from pg_extension where extname = 'pg_search') then
        execute '
            create index if not exists editor_documents_search_idx
            on editor_documents
            using bm25 (id, title, author, markdown)
            with (key_field = ''id'')
        ';
    end if;
end
$pgsearch$;

-- 플랫폼 인증용 users 확장·비밀번호 이력·역할
ALTER TABLE users DROP CONSTRAINT chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

ALTER TABLE users ADD COLUMN IF NOT EXISTS account_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED';

ALTER TABLE users ADD COLUMN IF NOT EXISTS platform_username VARCHAR(50) NULL;

ALTER TABLE users ADD COLUMN IF NOT EXISTS login_fail_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE users ADD COLUMN IF NOT EXISTS account_locked_at TIMESTAMP NULL;

ALTER TABLE users ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMP NULL;

ALTER TABLE users ADD COLUMN IF NOT EXISTS last_password_change_date DATE NULL;

ALTER TABLE users ADD COLUMN IF NOT EXISTS password_change_daily_count INTEGER NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_platform_username ON users (platform_username);

CREATE INDEX IF NOT EXISTS idx_user_password_history_user_created
    ON user_password_history (user_id, created_at DESC);

ALTER TABLE users DROP CONSTRAINT chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

create index if not exists idx_subscription_dispatch_schedules_active
    on subscription_dispatch_schedules(active);

create index if not exists idx_auth_verification_audit_logs_created_at
    on auth_verification_audit_logs (created_at desc);

create index if not exists idx_auth_verification_audit_logs_type_created
    on auth_verification_audit_logs (verification_type, created_at desc);

create index if not exists idx_signup_verification_tokens_email_type_status_created
    on signup_verification_tokens (email, type, status, created_at desc);

-- users: 임시 비밀번호를 마지막으로 발급한 시각
-- 강제 변경 플래그와 함께 쓰이며, 재발급 정책에 참고한다.
alter table users
    add column if not exists temporary_password_issued_at timestamp(6);

-- users: 다음 로그인에서 비밀번호를 바꾸게 할지 여부
-- 기본값은 false 이다.
alter table users
    add column if not exists temporary_password_required boolean not null default false;

ALTER TABLE reservation_slots
    ADD COLUMN IF NOT EXISTS admin_note TEXT;

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS admin_memo TEXT;

-- ============================================================================
-- 통합 마이그레이션 PostgreSQL
-- ----------------------------------------------------------------------------
-- 목적
-- 1 products.base_price 컬럼 누락 시 idempotent 보정
-- 2 문항형 설문 Form → Question → Option / Submission → Answer 스키마 도입
-- 3 상품 추천 운영 플래그/점수 + latest-in-korea 수동 큐레이션 테이블
--
-- 설계 메모
-- - CREATE IF NOT EXISTS 로 신규/기존 배포 모두 안전
-- - 설문 정규화: 관리자 문항 편집·응답 이력·통계/추천 확장에 대응
-- - 추천 컬럼·latest-korea 테이블: idempotent ADD + 백필 후 NOT NULL
-- ============================================================================

-- ----------------------------------------------------------------------------
-- [A] products — 가격 컬럼
-- ----------------------------------------------------------------------------

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS base_price NUMERIC(19, 2) NOT NULL DEFAULT 0;

-- ----------------------------------------------------------------------------
-- [A2] products — 추천 운영 컬럼 + latest-in-korea 큐레이션
-- ----------------------------------------------------------------------------

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS is_recommended BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS recommendation_score INT NOT NULL DEFAULT 0;

ALTER TABLE products ALTER COLUMN is_recommended SET DEFAULT FALSE;

ALTER TABLE products ALTER COLUMN recommendation_score SET DEFAULT 0;

ALTER TABLE products ALTER COLUMN is_recommended SET NOT NULL;

ALTER TABLE products ALTER COLUMN recommendation_score SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_latest_korea_product_id
    ON product_latest_korea_recommendation(product_id);

-- ----------------------------------------------------------------------------
-- [D] structured survey — 인덱스 FK 조인·목록 조회
-- ----------------------------------------------------------------------------

CREATE INDEX IF NOT EXISTS idx_survey_question_form_id
    ON survey_question (survey_form_id);

CREATE INDEX IF NOT EXISTS idx_survey_question_option_question_id
    ON survey_question_option (survey_question_id);

CREATE INDEX IF NOT EXISTS idx_survey_submission_form_id
    ON survey_submission (survey_form_id);

CREATE INDEX IF NOT EXISTS idx_survey_submission_user_id
    ON survey_submission (user_id);

CREATE INDEX IF NOT EXISTS idx_survey_answer_submission_id
    ON survey_answer (survey_submission_id);

CREATE INDEX IF NOT EXISTS idx_survey_answer_question_id
    ON survey_answer (survey_question_id);

CREATE INDEX IF NOT EXISTS idx_survey_answer_option_answer_id
    ON survey_answer_option (survey_answer_id);

-- - 과거 Flyway 이력이 28 이상인 로컬/공유 DB에서도
-- - 현재 리포의 추천 기능 엔티티와 스키마 validate 불일치를 해소한다.
-- ============================================================================

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS is_recommended BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS recommendation_score INT NOT NULL DEFAULT 0;

ALTER TABLE products
    ALTER COLUMN is_recommended SET DEFAULT FALSE;

ALTER TABLE products
    ALTER COLUMN recommendation_score SET DEFAULT 0;

ALTER TABLE products
    ALTER COLUMN is_recommended SET NOT NULL;

ALTER TABLE products
    ALTER COLUMN recommendation_score SET NOT NULL;

ALTER TABLE user_survey
    ADD COLUMN IF NOT EXISTS visit_start_time VARCHAR(5),
    ADD COLUMN IF NOT EXISTS visit_end_time VARCHAR(5);

CREATE INDEX IF NOT EXISTS idx_exchange_branch_currency ON exchange_branch (currency);

CREATE INDEX IF NOT EXISTS idx_exchange_alert_user ON exchange_alert (user_id);

ALTER TABLE survey_form
    ADD COLUMN IF NOT EXISTS status VARCHAR(30) NOT NULL DEFAULT 'PLANNED',
    ADD COLUMN IF NOT EXISTS primary_category VARCHAR(40) NOT NULL DEFAULT 'ALL',
    ADD COLUMN IF NOT EXISTS secondary_category VARCHAR(40);

CREATE INDEX IF NOT EXISTS idx_survey_form_description_tag_description_id
    ON survey_form_description_tag (survey_form_description_id);

ALTER TABLE survey_form
    ALTER COLUMN status SET DEFAULT 'SCHEDULED';

CREATE INDEX IF NOT EXISTS idx_search_keyword_stats_count
    ON search_keyword_stats (search_count DESC, last_searched_at DESC);

CREATE INDEX IF NOT EXISTS idx_toss_billing_methods_user_id
    ON toss_billing_methods (user_id);

CREATE INDEX IF NOT EXISTS idx_toss_billing_subscriptions_next
    ON toss_billing_subscriptions (status, next_billing_at);

CREATE INDEX IF NOT EXISTS idx_toss_billing_charges_user_id
    ON toss_billing_charges (user_id);

CREATE INDEX IF NOT EXISTS idx_toss_billing_subscriptions_retry
    ON toss_billing_subscriptions (status, retry_at);

-- =============================================================================
-- 예약 글로우패스 멤버십 할인 금액
-- -----
-- 목적
-- - 정기결제 글로우패스 활성 회원 예약 10퍼센트 할인액 기록
-- =============================================================================

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS membership_discount NUMERIC(15, 2) NOT NULL DEFAULT 0;

ALTER TABLE toss_billing_methods
    DROP CONSTRAINT IF EXISTS uk_toss_billing_methods_billing_key;

ALTER TABLE toss_billing_methods
    ALTER COLUMN billing_key TYPE VARCHAR(1000);

ALTER TABLE toss_billing_methods
    ADD COLUMN IF NOT EXISTS billing_key_hash VARCHAR(64);

ALTER TABLE toss_billing_methods
    ALTER COLUMN billing_key_hash SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uk_toss_billing_methods_billing_key_hash'
    ) THEN
        ALTER TABLE toss_billing_methods
            ADD CONSTRAINT uk_toss_billing_methods_billing_key_hash UNIQUE (billing_key_hash);
    END IF;
END $$;

-- =============================================================================
-- 다중 카드 결제수단과 회차 시도 이력 포스트그레스
-- -----
-- 목적
-- - 사용자당 카드 여러 장 등록. 기본 결제수단 플래그
-- - 같은 청구 회차에 카드별 결제 시도 이력을 분리 저장
-- 대상
-- - toss_billing_methods.is_default, toss_billing_charge_attempts
-- 연관
-- - TossBillingService 다중 카드, BillingChargeExecutor 시도별 orderId
-- =============================================================================

ALTER TABLE toss_billing_methods
    ADD COLUMN IF NOT EXISTS is_default BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_toss_billing_methods_user_active_default
    ON toss_billing_methods (user_id, active, is_default);

CREATE INDEX IF NOT EXISTS idx_toss_billing_charge_attempts_charge_id
    ON toss_billing_charge_attempts (charge_id);

-- =============================================================================
-- 결제 상태에 승인 처리 중 CONFIRMING 추가
-- -----
-- 목적
-- - 토스 승인 HTTP를 트랜잭션 밖에서 부르는 동안 결제 상태를 CONFIRMING으로 둔다
-- - 타임아웃 뒤 조회 스케줄러가 같은 상태로 남은 건을 맞춘다
-- 대상
-- - PostgreSQL payments.chk_payments_status
-- 연관
-- - TossPaymentConfirmTxService, TossConfirmReconcileScheduler
-- =============================================================================

ALTER TABLE payments DROP CONSTRAINT IF EXISTS chk_payments_status;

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
-- - 포스트그레스 / payments.chk_payments_status
-- - 포스트그레스 / payment_refunds.first_requested_at
-- 주의
-- - 기존 환불 행의 first_requested_at은 created_at으로 채운다
-- - 환불 API·스케줄러는 이 마이그레이션에서 바꾸지 않는다
-- 연관
-- - PaymentStatus.REFUNDING, Payment.markRefunding, PaymentRefund.firstRequestedAt
-- =============================================================================

ALTER TABLE payments DROP CONSTRAINT IF EXISTS chk_payments_status;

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
    ADD COLUMN first_requested_at TIMESTAMP(6) NULL;

-- =============================================================================
-- 빌링키 삭제 상태
-- -----
-- 목적
-- - 카드 비활성화와 토스 빌링키 삭제 성공·대기·확정 실패를 구분한다
-- 대상
-- - 포스트그레스 / toss_billing_methods 삭제 상태 컬럼
-- 주의
-- - 기존 행은 기본값 ACTIVE로 채운다
-- - 빌링키 해시 유니크는 유지한다. 암호문만 삭제 확정 후 표시 값으로 바꾼다
-- 연관
-- - BillingKeyDeletionService, TossBillingKeyDeletionScheduler, BILLING_DELETED 웹훅
-- =============================================================================

-- 삭제 대기·완료·확정 실패를 카드 행에 남긴다. 기존 카드는 사용 중 ACTIVE 이다.
ALTER TABLE toss_billing_methods
    ADD COLUMN IF NOT EXISTS deletion_status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS deletion_requested_at TIMESTAMP(6),
    ADD COLUMN IF NOT EXISTS deletion_completed_at TIMESTAMP(6),
    ADD COLUMN IF NOT EXISTS deletion_last_attempt_at TIMESTAMP(6),
    ADD COLUMN IF NOT EXISTS deletion_attempt_count INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS deletion_failure_message VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_toss_billing_methods_deletion_pending
    ON toss_billing_methods (deletion_status, deletion_last_attempt_at);

-- =============================================================================
-- 구독 발송 선점과 수신자별 결과
-- -----
-- 목적
-- - 발송 전에 SENDING으로 이력을 선점하고, 수신자별 성공·실패를 남긴다
-- 대상
-- - 포스트그레스 / subscription_dispatch_histories, subscription_dispatch_recipients
-- 주의
-- - 기존 이력의 성공·실패 수는 0이다. 발송 상태 값 길이는 그대로다
-- - PARTIAL_FAILED 14, SENDING 7 은 dispatch_status varchar 20 에 들어간다
-- 연관
-- - SubscriptionDispatchMailService, SubscriptionDispatchTxService
-- =============================================================================

-- 발송 중 선점 시각과 성공·실패 수를 이력에 남긴다. 기존 행은 0이다.
ALTER TABLE subscription_dispatch_histories
    ADD COLUMN IF NOT EXISTS success_count BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS failure_count BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_attempt_at TIMESTAMP(6);

CREATE INDEX IF NOT EXISTS idx_subscription_dispatch_histories_sending
    ON subscription_dispatch_histories (dispatch_status, last_attempt_at);

CREATE INDEX IF NOT EXISTS idx_subscription_dispatch_recipients_dispatch
    ON subscription_dispatch_recipients (dispatch_id);

-- 상품 추천 메일에서 보낼 상품이 없어 건너뛴 수신자의 이유를 남긴다. 기존 행은 비어 있다.
ALTER TABLE subscription_dispatch_recipients
    ADD COLUMN IF NOT EXISTS skip_reason VARCHAR(40);

CREATE INDEX IF NOT EXISTS idx_product_reco_mail_subscriptions_active
    ON product_recommendation_mail_subscriptions (active);

CREATE INDEX IF NOT EXISTS idx_mail_send_logs_created
    ON mail_send_logs (created_at);

CREATE INDEX IF NOT EXISTS idx_mail_send_logs_kind_created
    ON mail_send_logs (mail_kind, created_at);

CREATE INDEX IF NOT EXISTS idx_mail_send_logs_dispatch
    ON mail_send_logs (dispatch_id);

CREATE INDEX IF NOT EXISTS idx_event_master_normalized_title
    ON event_master (normalized_title);

CREATE INDEX IF NOT EXISTS idx_event_source_ref_global_id
    ON event_source_ref (global_id);

-- =============================================================================
-- 운영 변경 요청·승인·되돌리기
-- -----
-- 목적
-- - 운영 변경을 요청, 승인, 적용, 되돌리기 상태로 남긴다
-- 대상
-- - 포스트그레스 / ops_change_request, users.role
-- 주의
-- - 요청자와 승인자는 같을 수 없다. 적용 전 상태는 before_snapshot에 남긴다
-- - OPERATOR는 요청·적용, APPROVER는 승인. ADMIN은 기존 관리 권한을 유지한다
-- 연관
-- - OpsChangeCommandService, EventMatchMergeHandler, AdminAuditService
-- =============================================================================

-- 제안자와 승인자를 역할로 나눈다. 기존 USER, ADMIN은 그대로 둔다.
ALTER TABLE users DROP CONSTRAINT chk_users_role;

ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN', 'OPERATOR', 'APPROVER'));

CREATE INDEX IF NOT EXISTS idx_ops_change_request_status
    ON ops_change_request (status);

-- =============================================================================
-- GLOW 지역사회, 콘텐츠 댓글, 최근 본 콘텐츠 조회 인덱스
-- -----
-- 목적
-- - 최신순, 내 글, 신고순 목록과 대상별 댓글, 나의 리뷰, 최근 본 콘텐츠 조회
-- 대상
-- - 포스트그레스 / glow_community_posts, glow_community_likes, content_comments, user_content_views
-- 연관
-- - GlowCommunityPostJpaRepository, ContentCommentJpaRepository, UserContentViewJpaRepository
-- =============================================================================

CREATE INDEX IF NOT EXISTS idx_glow_community_posts_created
    ON glow_community_posts (created_at, id);

CREATE INDEX IF NOT EXISTS idx_glow_community_posts_user_created
    ON glow_community_posts (user_id, created_at);

CREATE INDEX IF NOT EXISTS idx_glow_community_posts_tag_created
    ON glow_community_posts (tag, created_at);

CREATE INDEX IF NOT EXISTS idx_glow_community_posts_last_reported
    ON glow_community_posts (last_reported_at);

CREATE INDEX IF NOT EXISTS idx_glow_community_likes_user
    ON glow_community_likes (user_id);

CREATE INDEX IF NOT EXISTS idx_content_comments_target_created
    ON content_comments (target_type, target_key, created_at);

CREATE INDEX IF NOT EXISTS idx_content_comments_root
    ON content_comments (root_id);

CREATE INDEX IF NOT EXISTS idx_content_comments_user_created
    ON content_comments (user_id, created_at);

CREATE INDEX IF NOT EXISTS idx_user_content_views_user_viewed
    ON user_content_views (user_id, viewed_at);

-- =============================================================================
-- webzine 이름을 idolglow 로 바꾼다
-- -----
-- 목적
-- - 기존 디비의 webzine 테이블, 시퀀스, 인덱스, 제약 이름을 idolglow 로 바꾼다
-- - 저장된 WEBZINE 코드값과 webzine/ 업로드 경로를 idolglow 로 바꾼다
-- 대상
-- - ps
-- 주의
-- - 새 데이터베이스는 ps2 가 idolglow 이름으로 만들기 때문에 이름 변경은 건너뛴다
-- - 이미 반영된 데이터베이스에는 이 묶음만 따로 한 번 실행한다
-- - MinIO 의 webzine/ 객체도 idolglow/ 로 옮겨야 한다
-- 연관
-- - IdolGlowIssue, IdolGlowArticle, MailSendKind, SubscriptionContentType, RagSourceType
-- =============================================================================

ALTER TABLE IF EXISTS webzine_issues RENAME TO idolglow_issues;

ALTER TABLE IF EXISTS webzine_articles RENAME TO idolglow_articles;

ALTER TABLE IF EXISTS webzine_article_sections RENAME TO idolglow_article_sections;

ALTER TABLE IF EXISTS webzine_article_gallery_images RENAME TO idolglow_article_gallery_images;

ALTER TABLE IF EXISTS webzine_article_tags RENAME TO idolglow_article_tags;

ALTER SEQUENCE IF EXISTS webzine_issues_id_seq RENAME TO idolglow_issues_id_seq;

ALTER SEQUENCE IF EXISTS webzine_articles_id_seq RENAME TO idolglow_articles_id_seq;

ALTER SEQUENCE IF EXISTS webzine_article_sections_id_seq RENAME TO idolglow_article_sections_id_seq;

ALTER SEQUENCE IF EXISTS webzine_article_gallery_images_id_seq RENAME TO idolglow_article_gallery_images_id_seq;

ALTER SEQUENCE IF EXISTS webzine_article_tags_id_seq RENAME TO idolglow_article_tags_id_seq;

ALTER INDEX IF EXISTS webzine_issues_pkey RENAME TO idolglow_issues_pkey;

ALTER INDEX IF EXISTS webzine_articles_pkey RENAME TO idolglow_articles_pkey;

ALTER INDEX IF EXISTS webzine_article_sections_pkey RENAME TO idolglow_article_sections_pkey;

ALTER INDEX IF EXISTS webzine_article_gallery_images_pkey RENAME TO idolglow_article_gallery_images_pkey;

ALTER INDEX IF EXISTS webzine_article_tags_pkey RENAME TO idolglow_article_tags_pkey;

ALTER INDEX IF EXISTS uk_webzine_issue_slug RENAME TO uk_idolglow_issue_slug;

ALTER INDEX IF EXISTS uk_webzine_issue_volume RENAME TO uk_idolglow_issue_volume;

ALTER INDEX IF EXISTS uk_webzine_article_issue_slug RENAME TO uk_idolglow_article_issue_slug;

ALTER INDEX IF EXISTS uk_webzine_article_section_order RENAME TO uk_idolglow_article_section_order;

ALTER INDEX IF EXISTS uk_webzine_article_gallery_order RENAME TO uk_idolglow_article_gallery_order;

ALTER INDEX IF EXISTS uk_webzine_article_tag_name RENAME TO uk_idolglow_article_tag_name;

ALTER INDEX IF EXISTS idx_webzine_articles_issue_id RENAME TO idx_idolglow_articles_issue_id;

-- 외래 키처럼 인덱스가 없는 제약은 이름에 webzine 이 남은 것만 골라 바꾼다
DO $$
DECLARE
    item record;
BEGIN
    FOR item IN
        SELECT c.conrelid::regclass AS table_name, c.conname
        FROM pg_constraint c
        JOIN pg_namespace n ON n.oid = c.connamespace
        WHERE n.nspname = current_schema()
          AND c.conname LIKE 'webzine\_%'
    LOOP
        EXECUTE format(
            'ALTER TABLE %s RENAME CONSTRAINT %I TO %I',
            item.table_name,
            item.conname,
            'idolglow_' || substr(item.conname, 9)
        );
    END LOOP;
END $$;

ALTER TABLE mail_send_logs DROP CONSTRAINT IF EXISTS chk_mail_send_logs_kind;

UPDATE mail_send_logs SET mail_kind = 'IDOLGLOW' WHERE mail_kind = 'WEBZINE';

ALTER TABLE mail_send_logs
    ADD CONSTRAINT chk_mail_send_logs_kind CHECK (mail_kind IN (
        'PRODUCT_RECOMMENDATION', 'NEWSLETTER', 'IDOLGLOW', 'UNSUBSCRIBE_CONFIRM',
        'CONSENT_REMINDER', 'AUTH', 'PAYMENT', 'OTHER'
    ));

UPDATE subscription_dispatch_histories SET content_type = 'IDOLGLOW_ISSUE' WHERE content_type = 'WEBZINE_ISSUE';

UPDATE subscription_dispatch_schedules SET content_type = 'IDOLGLOW_ISSUE' WHERE content_type = 'WEBZINE_ISSUE';

UPDATE admin_audit_logs
SET action_code = 'IDOLGLOW_' || substr(action_code, 9)
WHERE action_code LIKE 'WEBZINE\_%';

UPDATE admin_audit_logs
SET target_type = 'IDOLGLOW_' || substr(target_type, 9)
WHERE target_type LIKE 'WEBZINE\_%';

UPDATE admin_audit_logs
SET detail = replace(detail, 'objectKey=webzine/', 'objectKey=idolglow/')
WHERE detail LIKE '%objectKey=webzine/%';

UPDATE idolglow_articles
SET author_email = 'idolglow@idolglow.local'
WHERE author_email = 'webzine@idolglow.local';

-- 업로드 URL 은 MinIO 공개 주소 뒤나 /uploads/ 뒤에 webzine/ 객체 키가 붙어 있다
UPDATE idolglow_issues
SET cover_image_url = replace(cover_image_url, '/webzine/', '/idolglow/')
WHERE cover_image_url LIKE '%/webzine/%';

UPDATE idolglow_articles
SET hero_image_url = replace(hero_image_url, '/webzine/', '/idolglow/')
WHERE hero_image_url LIKE '%/webzine/%';

UPDATE idolglow_articles
SET card_image_url = replace(card_image_url, '/webzine/', '/idolglow/')
WHERE card_image_url LIKE '%/webzine/%';

UPDATE idolglow_article_gallery_images
SET image_url = replace(image_url, '/webzine/', '/idolglow/')
WHERE image_url LIKE '%/webzine/%';

UPDATE newsletters
SET image_url = replace(image_url, '/webzine/', '/idolglow/')
WHERE image_url LIKE '%/webzine/%';

UPDATE editor_documents
SET thumbnail_image_url = replace(thumbnail_image_url, '/webzine/', '/idolglow/')
WHERE thumbnail_image_url LIKE '%/webzine/%';

UPDATE user_content_views
SET image_url = replace(image_url, '/webzine/', '/idolglow/')
WHERE image_url LIKE '%/webzine/%';

UPDATE tb_banner
SET banner_image = replace(banner_image, '/webzine/', '/idolglow/')
WHERE banner_image LIKE '%/webzine/%';

UPDATE tb_main_image
SET image = replace(image, '/webzine/', '/idolglow/')
WHERE image LIKE '%/webzine/%';

UPDATE tb_popup_manage
SET popup_img_path = replace(popup_img_path, '/webzine/', '/idolglow/')
WHERE popup_img_path LIKE '%/webzine/%';

UPDATE editor_assets
SET object_key = 'idolglow/' || substr(object_key, 9)
WHERE object_key LIKE 'webzine/%';

-- 본문은 업로드 파일 이름 규칙 폴더/UUID.확장자 에 맞는 경로만 바꾼다
UPDATE idolglow_article_sections
SET body = regexp_replace(
    body,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/\1',
    'g'
)
WHERE body LIKE '%/webzine/%';

UPDATE newsletter_paragraphs
SET body = regexp_replace(
    body,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/\1',
    'g'
)
WHERE body LIKE '%/webzine/%';

UPDATE editor_documents
SET markdown = regexp_replace(
    markdown,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/\1',
    'g'
)
WHERE markdown LIKE '%/webzine/%';

UPDATE glow_community_posts
SET content_markdown = regexp_replace(
    content_markdown,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/\1',
    'g'
)
WHERE content_markdown LIKE '%/webzine/%';

UPDATE content_comments
SET content_markdown = regexp_replace(
    content_markdown,
    '/webzine/(([a-z0-9_-]+/)*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.](jpg|png|webp|gif))',
    '/idolglow/\1',
    'g'
)
WHERE content_markdown LIKE '%/webzine/%';

-- rag_chunks 는 ps7 에서 만들기 때문에 새 데이터베이스에서는 건너뛴다
DO $$
BEGIN
    IF to_regclass('rag_chunks') IS NOT NULL THEN
        UPDATE rag_chunks
        SET source_type = 'IDOLGLOW_' || substr(source_type, 9)
        WHERE source_type LIKE 'WEBZINE\_%';

        UPDATE rag_chunks
        SET link_key = 'idolglow/' || substr(link_key, 9)
        WHERE link_key LIKE 'webzine/%';

        COMMENT ON COLUMN rag_chunks.source_type IS '출처 종류. IDOLGLOW_ARTICLE, IDOLGLOW_SECTION, PRODUCT, OPTION';
    END IF;
END $$;

COMMENT ON COLUMN mail_send_logs.mail_kind IS '메일 종류. PRODUCT_RECOMMENDATION, NEWSLETTER, IDOLGLOW, UNSUBSCRIBE_CONFIRM, CONSENT_REMINDER, AUTH, PAYMENT, OTHER';

COMMENT ON COLUMN subscription_dispatch_histories.content_type IS '콘텐츠 유형. 예: NEWSLETTER, IDOLGLOW_ISSUE';

COMMENT ON COLUMN admin_audit_logs.target_type IS '대상 도메인 유형. 예: RESERVATION, IDOLGLOW_ISSUE';

-- 공연 매칭 후보 CANDIDATE 는 사람이 승인하기 전까지 대표 공연에 붙이지 않는다
UPDATE event_source_ref
SET global_id = NULL
WHERE match_status = 'CANDIDATE'
  AND global_id IS NOT NULL;

-- 콘텐츠 번역 처리 대기열 조회
CREATE INDEX IF NOT EXISTS idx_content_translation_due ON content_translation (status, next_attempt_at);

-- 파트너 변경분 피드. 수정 시각, 글로벌 ID 순서로 커서를 넘긴다
CREATE INDEX IF NOT EXISTS idx_event_master_updated_global ON event_master (updated_at, global_id);

-- 파트너별 최근 호출 조회
CREATE INDEX IF NOT EXISTS idx_partner_call_log_partner_called ON partner_call_log (partner_id, called_at);

-- 공급처가 &lt; 같은 HTML 기호로 보낸 제목·장소를 원래 글자로 바꾼다. 매칭용 제목은 다음 수집 때 다시 계산된다
-- 대표 공연은 수정 시각도 올려 파트너 변경분 피드에 다시 나오게 한다
UPDATE event_master
SET title = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(title, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&'),
    venue = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(venue, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&'),
    updated_at = current_timestamp
WHERE title ~ '&([a-zA-Z]+|#[0-9]+);'
   OR venue ~ '&([a-zA-Z]+|#[0-9]+);';

UPDATE event_source_ref
SET title = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(title, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&'),
    venue = replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(venue, '&lt;', '<'), '&gt;', '>'), '&quot;', '"'), '&#39;', ''''), '&apos;', ''''), '&middot;', '·'), '&nbsp;', ' '), '&ldquo;', '“'), '&rdquo;', '”'), '&lsquo;', '‘'), '&rsquo;', '’'), '&mdash;', '—'), '&ndash;', '–'), '&bull;', '•'), '&times;', '×'), '&sum;', '∑'), '&amp;', '&')
WHERE title ~ '&([a-zA-Z]+|#[0-9]+);'
   OR venue ~ '&([a-zA-Z]+|#[0-9]+);';

-- 중계가 아직 안 보낸 outbox 행을 순서대로 읽고, 보낸 지 오래된 행을 정리한다
CREATE INDEX IF NOT EXISTS idx_event_outbox_unsent ON event_outbox (sent_at, id);

-- 공연이 바뀌면 관심 등록한 사용자를 찾는다
CREATE INDEX IF NOT EXISTS idx_event_interest_global ON event_interest (global_id);

-- 아직 다시 처리하지 않은 실패 메시지를 최근 순으로 본다
CREATE INDEX IF NOT EXISTS idx_event_meta_dead_letter_pending ON event_meta_dead_letter (reprocessed_at, id);

-- 관심 공연 변경 알림 타입 추가
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS chk_notifications_type;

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

ALTER TABLE notification_preferences DROP CONSTRAINT IF EXISTS chk_np_type;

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
ALTER TABLE consumed_event ADD COLUMN IF NOT EXISTS result varchar(20);

-- =============================================================================
-- 서비스를 멈추지 않고 수집 시각 칸 바꾸기 1단계: 새 칸 추가
-- -----
-- 목적
-- - 지금 수집 시각 칸 collected_at에는 몇 시인지만 있고 어느 나라 시간인지는 없다
-- - 그래서 2026-11-19에 서버를 띄운 방법에 따라 시각이 9시간씩 다르게 저장됐다
-- - 어느 나라 시간인지까지 함께 저장하는 새 칸 collected_at_tz를 옆에 만들고, 옛 칸은 그대로 둔다
-- 대상
-- - 포스트그레스 / event_collect_log 표
-- 주의
-- - 빈 칸으로 추가하면 표에 있는 기존 기록을 하나도 다시 쓰지 않아서, 기록이 많아도 바로 끝난다
-- - 칸을 추가하는 아주 짧은 순간에는 다른 작업이 이 표를 쓰지 못하게 막아야 한다
-- - 다른 작업이 이 표를 오래 붙잡고 있으면 그 뒤의 조회까지 줄줄이 기다리게 되므로, 5초를 기다려도 차례가 안 오면 포기하고 나중에 다시 실행한다
-- - 지금 돌고 있는 서버는 이 새 칸을 몰라도 아무 문제 없이 그대로 동작한다
-- - 서버가 새 칸에도 시각을 적기 시작하는 것은 2단계다
-- 연관
-- - EventCollectLog, ZeroDowntimeExpandMigrationTest
-- =============================================================================
-- 무중단 전환 1단계 시작
SET lock_timeout = '5s';

ALTER TABLE event_collect_log ADD COLUMN IF NOT EXISTS collected_at_tz timestamptz(6);

RESET lock_timeout;
-- 무중단 전환 1단계 끝

-- 공연 하나에 붙은 외부 번호를 빨리 찾는다
CREATE INDEX IF NOT EXISTS idx_event_external_id_global ON event_external_id (global_id);

-- 공연 회차를 만들려고 공급처 원본에 공연 시간 안내 문장과 마지막으로 읽은 상태를 적는다
ALTER TABLE event_source_ref ADD COLUMN IF NOT EXISTS schedule_guidance varchar(500);

ALTER TABLE event_source_ref ADD COLUMN IF NOT EXISTS schedule_hash varchar(64);

ALTER TABLE event_source_ref ADD COLUMN IF NOT EXISTS session_horizon date;

-- 대표 공연 아래 회차를 날짜 순서로 빨리 찾는다
CREATE INDEX IF NOT EXISTS idx_event_session_starts ON event_session (starts_at);

-- =============================================================================
-- 상품 집계 칸 - 찜 수·공개 리뷰 수·공개 별점 합계
-- -----
-- 목적
-- - 인기순·별점순·리뷰 많은 순 정렬이 상품마다 찜·리뷰를 다시 세지 않고 상품 표의 숫자만 읽게 한다
-- 대상
-- - 포스트그레스 / products 표
-- 주의
-- - 숫자는 찜·리뷰를 바꾸는 트랜잭션 안에서 서버가 칸 = 칸 + 변화량 으로만 바꾼다
-- - 공개 리뷰는 hidden_at 이 비어 있는 리뷰다. 숨긴 리뷰는 수와 합계에 넣지 않는다
-- - 기본값이 있는 칸 추가는 기존 행을 다시 쓰지 않지만, 아래 채우기 UPDATE 는 상품 행을 모두 다시 쓴다
-- - 이미 만들어진 DB 에는 이 파일이 다시 돌지 않으므로 같은 문장을 따로 실행해야 한다
-- 연관
-- - Product, ProductAggregateCounter, ProductSearchQueryRepository, docs/spec/product-aggregate-sort.md
-- =============================================================================
ALTER TABLE products ADD COLUMN IF NOT EXISTS wish_count BIGINT NOT NULL DEFAULT 0;

ALTER TABLE products ADD COLUMN IF NOT EXISTS review_count BIGINT NOT NULL DEFAULT 0;

ALTER TABLE products ADD COLUMN IF NOT EXISTS rating_sum BIGINT NOT NULL DEFAULT 0;

-- 집계 숫자가 0 밑으로 내려가면 그 트랜잭션을 실패시켜 어긋남을 드러낸다
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_aggregate_non_negative') THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_aggregate_non_negative
                CHECK (wish_count >= 0 AND review_count >= 0 AND rating_sum >= 0);
    END IF;
END $$;

-- 기존 찜·공개 리뷰로 집계 숫자를 채운다
-- 상품 집계 채우기 시작
UPDATE products p
SET wish_count   = (SELECT COUNT(*) FROM wishes w WHERE w.product_id = p.id),
    review_count = (SELECT COUNT(*) FROM product_reviews r WHERE r.product_id = p.id AND r.hidden_at IS NULL),
    rating_sum   = COALESCE((SELECT SUM(r.rating) FROM product_reviews r WHERE r.product_id = p.id AND r.hidden_at IS NULL), 0);
-- 상품 집계 채우기 끝

-- 인기순 정렬을 찜 수, 평균 별점, 공개 리뷰 수, ID 순서로 정렬 없이 앞에서부터 읽는다. 평균 별점 식은 정렬 SQL 과 글자까지 같아야 쓰인다
CREATE INDEX IF NOT EXISTS idx_products_popularity
    ON products (
        wish_count DESC,
        (CASE WHEN review_count = 0 THEN 0 ELSE CAST(rating_sum AS DOUBLE PRECISION) / review_count END) DESC,
        review_count DESC,
        id DESC
    );

-- 회원 가입 시각. 이 칸을 더하기 전에 가입한 회원은 비워 둔다
ALTER TABLE users ADD COLUMN IF NOT EXISTS joined_at TIMESTAMP(6) NULL;

-- 최근 가입 회원과 기간별 신규 가입 수를 찾을 때 쓴다
CREATE INDEX IF NOT EXISTS idx_users_joined_at ON users (joined_at);

-- 사용 상태 관리자 수를 셀 때 관리자 행만 잠그려고 쓴다
CREATE INDEX IF NOT EXISTS idx_users_role_account_status ON users (role, account_status);

-- 신규 방문자 수를 날짜로 셀 때 쓴다
CREATE INDEX IF NOT EXISTS idx_site_visitors_first_visit ON site_visitors (first_visit_date);

-- 오래 오지 않은 방문자를 지울 때 쓴다
CREATE INDEX IF NOT EXISTS idx_site_visitors_last_visit ON site_visitors (last_visit_date);

-- 날짜별 방문자 수를 세고 오래된 줄을 지울 때 쓴다
CREATE INDEX IF NOT EXISTS idx_site_daily_visits_date ON site_daily_visits (visit_date);

-- 회원의 방문한 날 수를 셀 때 쓴다
CREATE INDEX IF NOT EXISTS idx_site_daily_visits_user_date ON site_daily_visits (user_id, visit_date);

-- 기간별 서버 점검 기록을 찾고 오래된 줄을 지울 때 쓴다
CREATE INDEX IF NOT EXISTS idx_server_metric_snapshots_measured ON server_metric_snapshots (measured_at);

-- ----------------------------------------------------------------------------
-- [A3] products — 이벤트 예약 판매
-- ----------------------------------------------------------------------------

-- 이벤트를 끈 상품은 다섯 칸이 모두 비어 있다
ALTER TABLE products ADD COLUMN IF NOT EXISTS event_starts_on DATE;

ALTER TABLE products ADD COLUMN IF NOT EXISTS event_ends_on DATE;

ALTER TABLE products ADD COLUMN IF NOT EXISTS event_price_type VARCHAR(20);

ALTER TABLE products ADD COLUMN IF NOT EXISTS event_discount_rate INT;

ALTER TABLE products ADD COLUMN IF NOT EXISTS event_base_price NUMERIC(19, 2);

-- 다섯 칸이 모두 비었거나, 기간과 방식이 있고 방식에 맞는 값 하나만 있어야 한다
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_event_sale_shape') THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_event_sale_shape
                CHECK (
                    (event_starts_on IS NULL AND event_ends_on IS NULL AND event_price_type IS NULL
                        AND event_discount_rate IS NULL AND event_base_price IS NULL)
                    OR (event_starts_on IS NOT NULL AND event_ends_on IS NOT NULL AND event_ends_on >= event_starts_on
                        AND ((event_price_type = 'DISCOUNT_RATE' AND event_discount_rate BETWEEN 1 AND 99
                                AND event_base_price IS NULL)
                            OR (event_price_type = 'FIXED_BASE_PRICE' AND event_base_price >= 0
                                AND event_discount_rate IS NULL)))
                );
    END IF;
END $$;

-- 진행 중 이벤트를 종료일 순으로 찾을 때 쓴다
CREATE INDEX IF NOT EXISTS idx_products_event_period ON products (event_ends_on, event_starts_on);

-- ----------------------------------------------------------------------------
-- [L1] 응모 행사 제약과 인덱스
-- ----------------------------------------------------------------------------

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_lucky_draws_shape') THEN
        ALTER TABLE lucky_draws
            ADD CONSTRAINT chk_lucky_draws_shape
                CHECK (winner_count BETWEEN 1 AND 10
                    AND entry_starts_at < entry_ends_at
                    AND entry_ends_at <= draw_at
                    AND ((draw_seed IS NULL AND drawn_at IS NULL) OR (draw_seed IS NOT NULL AND drawn_at IS NOT NULL)));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_lucky_draw_entry_daily') THEN
        ALTER TABLE lucky_draw_entries
            ADD CONSTRAINT uk_lucky_draw_entry_daily UNIQUE (lucky_draw_id, user_id, entry_date);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_lucky_draw_entries_draw') THEN
        ALTER TABLE lucky_draw_entries
            ADD CONSTRAINT fk_lucky_draw_entries_draw FOREIGN KEY (lucky_draw_id) REFERENCES lucky_draws (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_lucky_draw_ticket') THEN
        ALTER TABLE lucky_draw_tickets
            ADD CONSTRAINT uk_lucky_draw_ticket UNIQUE (lucky_draw_id, user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_lucky_draw_tickets_non_negative') THEN
        ALTER TABLE lucky_draw_tickets
            ADD CONSTRAINT chk_lucky_draw_tickets_non_negative
                CHECK (entry_count >= 0 AND purchase_count >= 0 AND tickets >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_lucky_draw_tickets_draw') THEN
        ALTER TABLE lucky_draw_tickets
            ADD CONSTRAINT fk_lucky_draw_tickets_draw FOREIGN KEY (lucky_draw_id) REFERENCES lucky_draws (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_lucky_draw_winner') THEN
        ALTER TABLE lucky_draw_winners
            ADD CONSTRAINT uk_lucky_draw_winner UNIQUE (lucky_draw_id, user_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_lucky_draw_winner_order') THEN
        ALTER TABLE lucky_draw_winners
            ADD CONSTRAINT uk_lucky_draw_winner_order UNIQUE (lucky_draw_id, winner_order);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_lucky_draw_winners_draw') THEN
        ALTER TABLE lucky_draw_winners
            ADD CONSTRAINT fk_lucky_draw_winners_draw FOREIGN KEY (lucky_draw_id) REFERENCES lucky_draws (id);
    END IF;
END $$;

-- 추첨할 행사를 찾을 때 쓴다
CREATE INDEX IF NOT EXISTS idx_lucky_draws_pending ON lucky_draws (drawn_at, draw_at);

-- 응모 기간으로 현재 행사를 찾을 때 쓴다
CREATE INDEX IF NOT EXISTS idx_lucky_draws_period ON lucky_draws (entry_starts_at, entry_ends_at);

-- 응모 당첨 알림 타입 추가
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS chk_notifications_type;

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

ALTER TABLE notification_preferences DROP CONSTRAINT IF EXISTS chk_np_type;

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
ALTER TABLE user_oauths DROP CONSTRAINT IF EXISTS chk_user_oauths_provider;

ALTER TABLE user_oauths ADD CONSTRAINT chk_user_oauths_provider CHECK (
    provider IN ('GOOGLE', 'TEST', 'KAKAO')
);

-- 네이버 로그인 제공자 허용
-- 네이버 로그인 연결을 user_oauths 에 저장할 수 있게 검사를 다시 만든다
ALTER TABLE user_oauths DROP CONSTRAINT IF EXISTS chk_user_oauths_provider;

ALTER TABLE user_oauths ADD CONSTRAINT chk_user_oauths_provider CHECK (
    provider IN ('GOOGLE', 'TEST', 'KAKAO', 'NAVER')
);

-- 네이버 계정 추가 정보
-- 네이버 로그인에서 받은 회원이름, 성별, 연령대를 SNS 계정 정보로 둔다
ALTER TABLE user_oauths ADD COLUMN IF NOT EXISTS account_name VARCHAR(100);

ALTER TABLE user_oauths ADD COLUMN IF NOT EXISTS gender VARCHAR(10);

ALTER TABLE user_oauths ADD COLUMN IF NOT EXISTS age_range VARCHAR(20);

-- 같은 SNS 계정이 두 줄로 연결되지 않게 제공자와 제공자 회원번호를 고유로 묶는다
-- 고유 제약이 같은 열의 색인을 만들므로 기존 찾기용 색인은 지운다
DROP INDEX IF EXISTS idx_user_oauths_provider_provider_id;

ALTER TABLE user_oauths ADD CONSTRAINT uk_user_oauths_provider_provider_id UNIQUE (provider, provider_id);

-- 글로우패스 적립금
-- 이용권을 짧은 기간으로 바꿀 때 남은 돈을 구독에 쌓고 다음 결제에서 먼저 쓴다
ALTER TABLE toss_billing_subscriptions ADD COLUMN IF NOT EXISTS credit_amount BIGINT NOT NULL DEFAULT 0;

ALTER TABLE toss_billing_subscriptions DROP CONSTRAINT IF EXISTS chk_toss_billing_subscriptions_credit;

ALTER TABLE toss_billing_subscriptions ADD CONSTRAINT chk_toss_billing_subscriptions_credit CHECK (credit_amount >= 0);

-- 회차 결제가 쓴 적립금
-- 결제가 성공한 뒤 구독 적립금에서 이 값만큼 뺀다
ALTER TABLE toss_billing_charges ADD COLUMN IF NOT EXISTS credit_used BIGINT NOT NULL DEFAULT 0;

ALTER TABLE toss_billing_charges DROP CONSTRAINT IF EXISTS chk_toss_billing_charges_credit_used;

ALTER TABLE toss_billing_charges ADD CONSTRAINT chk_toss_billing_charges_credit_used CHECK (credit_used >= 0);

-- 이용권 변경 중복 방지
-- 같은 구독의 같은 회차에서 같은 기간으로의 변경은 한 줄만 둔다
ALTER TABLE toss_billing_plan_changes DROP CONSTRAINT IF EXISTS uk_toss_billing_plan_changes_period_cycle;

ALTER TABLE toss_billing_plan_changes ADD CONSTRAINT uk_toss_billing_plan_changes_period_cycle UNIQUE (subscription_id, period_end_at, to_cycle_months);

-- 결제 회차로 이용권 변경 기록 찾기
CREATE INDEX IF NOT EXISTS idx_toss_billing_plan_changes_charge ON toss_billing_plan_changes (charge_id);

-- 이용권 변경 금액은 0 이상만 둔다
ALTER TABLE toss_billing_plan_changes DROP CONSTRAINT IF EXISTS chk_toss_billing_plan_changes_amounts;

ALTER TABLE toss_billing_plan_changes ADD CONSTRAINT chk_toss_billing_plan_changes_amounts CHECK (
    remaining_value >= 0 AND new_amount >= 0 AND credit_used >= 0 AND credit_added >= 0 AND card_amount >= 0
);

-- 이용권 변경 상태는 세 가지만 둔다
ALTER TABLE toss_billing_plan_changes DROP CONSTRAINT IF EXISTS chk_toss_billing_plan_changes_status;

ALTER TABLE toss_billing_plan_changes ADD CONSTRAINT chk_toss_billing_plan_changes_status CHECK (
    status IN ('PENDING', 'DONE', 'FAILED')
);

-- 예약이 만들어진 경로 일반 결제창 바로 예약 자동 담기
ALTER TABLE reservations ADD COLUMN IF NOT EXISTS booking_channel VARCHAR(20) NOT NULL DEFAULT 'NORMAL';

ALTER TABLE reservations DROP CONSTRAINT IF EXISTS chk_reservations_booking_channel;

ALTER TABLE reservations ADD CONSTRAINT chk_reservations_booking_channel CHECK (
    booking_channel IN ('NORMAL', 'QUICK_BOOK', 'AUTO_PICK')
);


-- 자동 담기 설정은 회원당 하나만 둔다
ALTER TABLE survey_auto_pick_settings DROP CONSTRAINT IF EXISTS uk_survey_auto_pick_settings_user;

ALTER TABLE survey_auto_pick_settings ADD CONSTRAINT uk_survey_auto_pick_settings_user UNIQUE (user_id);

-- 예산 상한은 0 이상만 둔다
ALTER TABLE survey_auto_pick_settings DROP CONSTRAINT IF EXISTS chk_survey_auto_pick_settings_max_price;

ALTER TABLE survey_auto_pick_settings ADD CONSTRAINT chk_survey_auto_pick_settings_max_price CHECK (max_price >= 0);

-- 한 설정에 같은 상품은 한 번만 둔다
ALTER TABLE survey_auto_pick_products DROP CONSTRAINT IF EXISTS uk_survey_auto_pick_products_setting_product;

ALTER TABLE survey_auto_pick_products ADD CONSTRAINT uk_survey_auto_pick_products_setting_product UNIQUE (setting_id, product_id);

-- 같은 회원과 같은 슬롯의 후보는 한 줄만 둔다
ALTER TABLE survey_auto_pick_candidates DROP CONSTRAINT IF EXISTS uk_survey_auto_pick_candidates_user_slot;

ALTER TABLE survey_auto_pick_candidates ADD CONSTRAINT uk_survey_auto_pick_candidates_user_slot UNIQUE (user_id, reservation_slot_id);

-- 후보 상태와 실패 이유 값 검사
ALTER TABLE survey_auto_pick_candidates DROP CONSTRAINT IF EXISTS chk_survey_auto_pick_candidates_status;

ALTER TABLE survey_auto_pick_candidates ADD CONSTRAINT chk_survey_auto_pick_candidates_status CHECK (
    status IN ('SCHEDULED', 'PROCESSING', 'SKIPPED', 'BOOKED', 'FAILED')
);

ALTER TABLE survey_auto_pick_candidates DROP CONSTRAINT IF EXISTS chk_survey_auto_pick_candidates_fail_reason;

ALTER TABLE survey_auto_pick_candidates ADD CONSTRAINT chk_survey_auto_pick_candidates_fail_reason CHECK (
    fail_reason IS NULL OR fail_reason IN (
        'DISABLED', 'NOT_MEMBER', 'NO_BILLING_METHOD', 'OVER_BUDGET', 'MONTHLY_LIMIT', 'SLOT_UNAVAILABLE', 'PAYMENT_FAILED'
    )
);

-- 결제 작업이 결제 예정 시각이 지난 후보를 찾을 때 쓴다
CREATE INDEX IF NOT EXISTS idx_survey_auto_pick_candidates_due ON survey_auto_pick_candidates (status, scheduled_charge_at);

-- 자동 담기 결제 예정 알림 타입 추가
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS chk_notifications_type;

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

ALTER TABLE notification_preferences DROP CONSTRAINT IF EXISTS chk_np_type;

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

-- 빌링 회차 취소 거래 키
-- 토스 취소 응답의 거래 키를 남겨 토스 내역과 맞춰 볼 근거로 쓴다
ALTER TABLE toss_billing_charges
    ADD COLUMN IF NOT EXISTS cancel_transaction_key VARCHAR(200) NULL;

-- 구독 해지 요청 시각
-- 관리자 통계의 이번 달 해지 수를 센다. 해지 예약과 바로 해지 때 남기고 철회해도 지우지 않는다
ALTER TABLE toss_billing_subscriptions
    ADD COLUMN IF NOT EXISTS cancel_requested_at TIMESTAMP(6) NULL;

-- 이 칸이 생기기 전에 해지 예약 또는 해지된 구독은 행 수정 시각으로 채운다
UPDATE toss_billing_subscriptions
SET cancel_requested_at = updated_at
WHERE cancel_requested_at IS NULL
  AND status IN ('CANCEL_SCHEDULED', 'CANCELED');

CREATE INDEX IF NOT EXISTS idx_toss_billing_subscriptions_cancel_requested
    ON toss_billing_subscriptions (cancel_requested_at);

-- 시간 칸 찜 색인
-- 갤러리는 회원별 최신순으로 읽고 시간 칸을 지울 때 칸 번호로 찾는다
CREATE INDEX IF NOT EXISTS idx_slot_wishes_user_created ON slot_wishes (user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_slot_wishes_slot ON slot_wishes (reservation_slot_id);

-- 댓글 신고 수와 가림
-- 신고가 3건이 되면 가리고 관리자가 풀거나 다시 가릴 수 있다. 가림을 풀어도 신고 수는 그대로 둔다
ALTER TABLE content_comments
    ADD COLUMN IF NOT EXISTS report_count BIGINT NOT NULL DEFAULT 0
        CONSTRAINT chk_content_comments_report_count CHECK (report_count >= 0);

ALTER TABLE content_comments
    ADD COLUMN IF NOT EXISTS blinded BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE content_comments
    ADD COLUMN IF NOT EXISTS blinded_at TIMESTAMP(6) NULL;

-- 댓글 싫어요와 신고 색인
-- 댓글 목록은 댓글 번호 묶음으로 싫어요 수를 세고 관리자 목록은 댓글별 신고를 최근 순으로 모은다
CREATE INDEX IF NOT EXISTS idx_comment_dislikes_comment ON comment_dislikes (comment_id);
CREATE INDEX IF NOT EXISTS idx_comment_reports_comment_created ON comment_reports (comment_id, created_at);

-- 공연 찜과 응모 행사 찜 색인
-- 갤러리는 회원별 최신순으로 읽는다
CREATE INDEX IF NOT EXISTS idx_event_info_wishes_user_created ON event_info_wishes (user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_lucky_draw_wishes_user_created ON lucky_draw_wishes (user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_lucky_draw_wishes_draw ON lucky_draw_wishes (lucky_draw_id);

-- =============================================================================
-- 서비스를 멈추지 않고 수집 시각 칸 바꾸기 5단계 앞부분: 옛 칸 쓰기 멈춤
-- -----
-- 목적
-- - 4단계까지 서버와 대시보드가 새 칸 collected_at_tz만 읽게 됐다
-- - 새 서버는 옛 칸 collected_at에 더는 쓰지 않으므로 옛 칸이 비어 있어도 되게 바꾼다
-- 대상
-- - 포스트그레스 / event_collect_log 표
-- 주의
-- - 이 SQL을 먼저 실행하고 그다음 새 서버를 띄운다. 순서가 바뀌면 새 서버의 수집 기록 저장이 실패한다
-- - 아직 옛 칸에 쓰는 옛 서버도 그대로 동작한다
-- - 비어 있어도 되게 바꾸는 것은 표 정보만 바꾸고 기록을 다시 쓰지 않아 바로 끝난다
-- - 다른 작업이 이 표를 오래 붙잡고 있으면 5초만 기다리고 포기한다. 나중에 다시 실행하면 된다
-- - 옛 칸을 실제로 지우는 것은 5단계 뒷부분이고 따로 실행한다
-- 연관
-- - EventCollectLog, ZeroDowntimeContractMigrationTest
-- =============================================================================
-- 무중단 전환 5단계 쓰기 멈춤 시작
SET lock_timeout = '5s';

ALTER TABLE event_collect_log ALTER COLUMN collected_at DROP NOT NULL;

RESET lock_timeout;
-- 무중단 전환 5단계 쓰기 멈춤 끝

-- =============================================================================
-- 상품 판매 기간
-- -----
-- 목적
-- - 손님이 상품을 살 수 있는 기간을 상품마다 정한다. 기간이 끝나면 서버가 요청 순간에 구매를 거절한다
-- 대상
-- - 포스트그레스 / products 표
-- 주의
-- - 두 칸이 모두 비어 있으면 늘 판매 중이다. 기존 상품은 모두 비어 있다
-- - 서울 시각 분 단위로 담는다. 종료 시각 뒤 1분까지 받고 그다음부터 거절한다
-- - 빈 칸으로 추가해 기존 행을 다시 쓰지 않는다
-- 연관
-- - ProductSalePeriod, docs/spec/product-sale-period.md
-- =============================================================================
ALTER TABLE products ADD COLUMN IF NOT EXISTS sale_starts_at TIMESTAMP(6);

ALTER TABLE products ADD COLUMN IF NOT EXISTS sale_ends_at TIMESTAMP(6);

-- 두 칸이 모두 비었거나, 둘 다 있고 종료가 시작보다 늦어야 한다
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_sale_period') THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_sale_period
                CHECK (
                    (sale_starts_at IS NULL AND sale_ends_at IS NULL)
                    OR (sale_starts_at IS NOT NULL AND sale_ends_at IS NOT NULL AND sale_ends_at > sale_starts_at)
                );
    END IF;
END $$;

-- =============================================================================
-- 무중단 전환 5단계 뒷부분: 옛 수집 시각 칸 지우기
-- -----
-- 목적
-- - 서버와 대시보드가 더는 읽지도 쓰지도 않는 옛 칸 collected_at 을 지운다
-- 대상
-- - 포스트그레스 / event_collect_log 표
-- 주의
-- - 운영 DB 는 docs 의 기존 DB 적용 SQL 로 먼저 백업한 뒤 지운다
-- - 표 정보만 바꾸고 기록을 다시 쓰지 않아 바로 끝난다
-- - 다른 작업이 이 표를 오래 붙잡고 있으면 5초만 기다리고 포기한다. 나중에 다시 실행하면 된다
-- 연관
-- - EventCollectLog, ZeroDowntimeContractMigrationTest
-- =============================================================================
-- 무중단 전환 5단계 옛 칸 지우기 시작
SET lock_timeout = '5s';

ALTER TABLE event_collect_log DROP COLUMN IF EXISTS collected_at;

RESET lock_timeout;
-- 무중단 전환 5단계 옛 칸 지우기 끝

-- =============================================================================
-- 상품 허용 인원·허용 개수
-- -----
-- 목적
-- - 장소 상품은 칸마다 허용 인원, 물건 상품은 상품 전체 허용 개수까지만 판다
-- - 잡아 둔 수와 확정 수는 저장하지 않고 예약을 만들 때 칸을 잠근 채 예약 수량 합으로 센다
-- 대상
-- - 포스트그레스 / products, reservation_slots, reservations 표
-- 주의
-- - 기존 상품은 장소, 칸마다 허용 1, 1인 최대 1 이 되어 지금 동작이 그대로 남는다
-- - 물건 상품은 숨은 수량 칸 하나를 slot_kind STOCK 으로 둔다
-- - 옛 칸 is_booked, hold_reservation_id, hold_expires_at 은 이번에 지우지 않는다
-- - 이미 칸이나 제약이 있으면 건너뛴다
-- 연관
-- - ProductKind, ReservationSlot, docs/adr/2026-12-02-product-capacity.md
-- =============================================================================
ALTER TABLE products ADD COLUMN IF NOT EXISTS product_kind VARCHAR(20) NOT NULL DEFAULT 'PLACE';

ALTER TABLE products ADD COLUMN IF NOT EXISTS per_member_limit INTEGER NOT NULL DEFAULT 1;

ALTER TABLE products ADD COLUMN IF NOT EXISTS slot_capacity INTEGER NOT NULL DEFAULT 1;

ALTER TABLE reservation_slots ADD COLUMN IF NOT EXISTS capacity INTEGER NOT NULL DEFAULT 1;

ALTER TABLE reservation_slots ADD COLUMN IF NOT EXISTS slot_kind VARCHAR(20) NOT NULL DEFAULT 'TIME';

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS quantity INTEGER NOT NULL DEFAULT 1;

-- 종류와 수의 허용 범위를 지킨다
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_kind') THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_kind CHECK (product_kind IN ('PLACE', 'GOODS'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_per_member_limit') THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_per_member_limit CHECK (per_member_limit BETWEEN 1 AND 10000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_slot_capacity') THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_slot_capacity
                CHECK (slot_capacity BETWEEN 1 AND 10000 AND per_member_limit <= slot_capacity);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_reservation_slots_capacity') THEN
        ALTER TABLE reservation_slots
            ADD CONSTRAINT chk_reservation_slots_capacity
                CHECK (capacity BETWEEN 1 AND 10000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_reservation_slots_kind') THEN
        ALTER TABLE reservation_slots
            ADD CONSTRAINT chk_reservation_slots_kind CHECK (slot_kind IN ('TIME', 'STOCK'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_reservations_quantity') THEN
        ALTER TABLE reservations
            ADD CONSTRAINT chk_reservations_quantity CHECK (quantity BETWEEN 1 AND 10000);
    END IF;
END $$;

-- =============================================================================
-- 운영 변경 요청을 보낸 관리자
-- -----
-- 목적
-- - 에이전트 요청도 실제로 부른 로그인 관리자를 남겨 본인 승인을 막는다
-- 대상
-- - 포스트그레스 / ops_change_request.requested_via_user_id
-- 주의
-- - 기존 요청은 비어 있고 승인 제한을 받지 않는다
-- - 본인 승인 금지는 설정 app.ops.require-second-approver 로 켜고 끈다
-- 연관
-- - OpsChangeCommandService, OpsChangeRequest, ContentModerationReviewService
-- =============================================================================

ALTER TABLE ops_change_request ADD COLUMN IF NOT EXISTS requested_via_user_id BIGINT;

-- 같은 대상의 처리 중 요청 조회
CREATE INDEX IF NOT EXISTS idx_ops_change_request_type_target
    ON ops_change_request (type, target);

-- ----------------------------------------------------------------------------
-- [A4] products — 상품 주의사항
-- ----------------------------------------------------------------------------

-- 주의사항이 없는 상품은 비어 있다
ALTER TABLE products ADD COLUMN IF NOT EXISTS precautions TEXT;

-- =============================================================================
-- 웹진 기사의 아카이브 분류
-- -----
-- 목적
-- - 관리자가 기사를 아카이브의 묶음과 하위 메뉴에 넣고 회원 전용 여부를 정한다
-- 대상
-- - 포스트그레스 / idolglow_articles.archive_group, archive_sub_menu, archive_members_only, archive_version
-- 주의
-- - 기존 기사는 묶음이 비어 있어 아카이브에 나오지 않는다
-- - 묶음과 하위 메뉴의 짝은 앱에서 검사한다
-- 연관
-- - IdolGlowArticle, ArchiveClassification, IdolGlowArchiveClassificationService
-- =============================================================================

ALTER TABLE idolglow_articles ADD COLUMN IF NOT EXISTS archive_group VARCHAR(20);
ALTER TABLE idolglow_articles ADD COLUMN IF NOT EXISTS archive_sub_menu VARCHAR(40);
ALTER TABLE idolglow_articles ADD COLUMN IF NOT EXISTS archive_members_only BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE idolglow_articles ADD COLUMN IF NOT EXISTS archive_version BIGINT NOT NULL DEFAULT 0;

-- 아카이브 글 목록을 묶음과 하위 메뉴로 거르는 조회
CREATE INDEX IF NOT EXISTS idx_idolglow_articles_archive
    ON idolglow_articles (archive_group, archive_sub_menu);

-- 중계기가 아직 안 보낸 아카이브 변경 기록을 순서대로 읽는 조회
CREATE INDEX IF NOT EXISTS idx_archive_outbox_unsent
    ON archive_outbox (sent_at, id);

-- 조회용 메타를 묶음과 하위 메뉴로 거르는 조회
CREATE INDEX IF NOT EXISTS idx_archive_meta_projection_group
    ON archive_meta_projection (archive_group, archive_sub_menu, deleted);

-- 아직 다시 처리하지 않은 실패 건을 최근 순으로 읽는 조회
CREATE INDEX IF NOT EXISTS idx_archive_dead_letter_pending
    ON archive_dead_letter (reprocessed_at, id);

-- 안내 장소 종류에 아카데미 추가
-- - 이미 만들어진 표의 종류 제약을 다섯 종류로 바꾼다
ALTER TABLE archive_guide_places DROP CONSTRAINT IF EXISTS chk_archive_guide_places_kind;

ALTER TABLE archive_guide_places ADD CONSTRAINT chk_archive_guide_places_kind
    CHECK (kind IN ('FOOD', 'METRO', 'AREA_REGION', 'AREA_SPOT', 'ACADEMY'));

-- 이용권 변경 적립금의 원본 회차
-- 적립금을 만든 기간을 낸 회차를 남겨 그 회차를 환불할 때 회수할 적립금을 찾는다
ALTER TABLE toss_billing_plan_changes ADD COLUMN IF NOT EXISTS source_charge_id BIGINT NULL;

-- 빌링 회차 환불 때 회수할 적립금과 정산 검토
-- 회수 금액은 환불 준비 때 적고 토스 취소가 확인된 뒤 한 번만 뺀다
ALTER TABLE toss_billing_charges ADD COLUMN IF NOT EXISTS credit_forfeit BIGINT NOT NULL DEFAULT 0;

ALTER TABLE toss_billing_charges DROP CONSTRAINT IF EXISTS chk_toss_billing_charges_credit_forfeit;

ALTER TABLE toss_billing_charges ADD CONSTRAINT chk_toss_billing_charges_credit_forfeit CHECK (credit_forfeit >= 0);

ALTER TABLE toss_billing_charges ADD COLUMN IF NOT EXISTS refund_review_reason VARCHAR(40) NULL;

ALTER TABLE toss_billing_charges ADD COLUMN IF NOT EXISTS refund_review_at TIMESTAMP(6) NULL;

-- 구독 첫 결제 대기
-- 구독 시작과 정지 해제 뒤 첫 결제가 끝날 때까지 상태가 ACTIVE 여도 혜택을 주지 않는다
ALTER TABLE toss_billing_subscriptions ADD COLUMN IF NOT EXISTS awaiting_first_charge BOOLEAN NOT NULL DEFAULT FALSE;

-- 아카이브 학교와 안내 장소의 공개 상태
-- 회원 화면과 검색은 PUBLISHED 만 보이고 이미 있는 행은 PUBLISHED 로 시작한다
ALTER TABLE archive_schools ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED';

ALTER TABLE archive_schools DROP CONSTRAINT IF EXISTS chk_archive_schools_status;

ALTER TABLE archive_schools ADD CONSTRAINT chk_archive_schools_status
    CHECK (status IN ('DRAFT', 'PUBLISHED', 'HIDDEN'));

ALTER TABLE archive_guide_places ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED';

ALTER TABLE archive_guide_places DROP CONSTRAINT IF EXISTS chk_archive_guide_places_status;

ALTER TABLE archive_guide_places ADD CONSTRAINT chk_archive_guide_places_status
    CHECK (status IN ('DRAFT', 'PUBLISHED', 'HIDDEN'));

-- 예약 금액 스냅샷과 쿠폰
-- 결제 금액 total_price 는 주문 금액 order_amount 에서 쿠폰 할인액을 뺀 값이다
-- 이미 있는 예약은 주문 금액을 결제 금액으로 채우고 할인 전 금액과 이벤트 할인은 알 수 없어 비워 둔다
ALTER TABLE reservations ADD COLUMN IF NOT EXISTS list_price NUMERIC(15, 2) NULL;

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS event_discount NUMERIC(15, 2) NULL;

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS order_amount NUMERIC(15, 2) NULL;

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS coupon_discount NUMERIC(15, 2) NOT NULL DEFAULT 0;

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS user_coupon_id BIGINT NULL;

ALTER TABLE reservations ADD COLUMN IF NOT EXISTS coupon_snapshot_json TEXT NULL;

UPDATE reservations SET order_amount = total_price + coupon_discount WHERE order_amount IS NULL;

ALTER TABLE reservations DROP CONSTRAINT IF EXISTS chk_reservations_coupon_amount;

ALTER TABLE reservations ADD CONSTRAINT chk_reservations_coupon_amount
    CHECK (coupon_discount >= 0 AND (order_amount IS NULL OR order_amount = total_price + coupon_discount));

ALTER TABLE reservations DROP CONSTRAINT IF EXISTS fk_reservations_user_coupon;

ALTER TABLE reservations ADD CONSTRAINT fk_reservations_user_coupon
    FOREIGN KEY (user_coupon_id) REFERENCES user_coupons (id);

-- =============================================================================
-- 장애 기록 수동 복구 요청 중복 막기
-- -----
-- 목적
-- - 같은 장애 기록에 승인 대기 또는 실행 대기인 실패 건 다시 처리 요청이 두 건 생기지 않게 한다
-- 대상
-- - 포스트그레스 / ops_change_request
-- 주의
-- - 종류가 ARCHIVE_DEAD_LETTER_REPROCESS 이고 상태가 REQUESTED, APPROVED 인 행만 묶는다
-- - 거절, 적용, 되돌림 요청과 다른 변경 종류는 막지 않는다
-- 연관
-- - ArchiveDeadLetterReprocessChangeHandler, OpsChangeCommandService
-- =============================================================================

-- 장애 기록 하나에 진행 중인 다시 처리 요청은 하나
CREATE UNIQUE INDEX IF NOT EXISTS uk_ops_change_request_active_reprocess
    ON ops_change_request (target)
    WHERE type = 'ARCHIVE_DEAD_LETTER_REPROCESS' AND status IN ('REQUESTED', 'APPROVED');
