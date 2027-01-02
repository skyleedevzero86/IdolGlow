-- =============================================================================
-- create: 테이블 생성
-- -----
-- 목적
-- - 테이블과 시퀀스 생성을 한 파일에 모은다.
-- 대상
-- - ms
-- 주의
-- - 새 데이터베이스는 setting, create, column, comment, insert, select 순서로 실행한다
-- - 이미 반영된 데이터베이스에는 이 묶음을 다시 실행하지 않는다
-- =============================================================================

-- MySQL 전체 스키마 Flyway 단계를 단일 본에 반영, 예: products.base_price
-- 새 데이터베이스를 처음 만들 때만 사용한다. 이미 같은 스키마가 반영된 환경에는 실행하지 않는다.

-- 초기 스키마
-- ---
-- users: 애플리케이션 회원
-- ---
CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '회원 PK',
    email VARCHAR(255) NOT NULL COMMENT '로그인과 식별에 쓰는 이메일. 유니크 인덱스',
    nickname VARCHAR(10) NOT NULL COMMENT '표시 닉네임',
    role VARCHAR(255) NOT NULL COMMENT '권한 역할. USER는 일반, ADMIN은 운영자',
    last_login_at DATETIME(6) NULL COMMENT '마지막 로그인 시각',
    CONSTRAINT chk_users_role CHECK (role IN ('USER'))
) COMMENT='서비스 회원. OAuth 연동은 user_oauths 참조';

-- ---
-- user_oauths: OAuth 제공자별 계정 연결
-- ---
CREATE TABLE user_oauths (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '연동 행 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id FK',
    provider VARCHAR(255) NOT NULL COMMENT 'OAuth 제공자 GOOGLE, TEST',
    provider_id VARCHAR(255) NOT NULL COMMENT '제공자 측 사용자 식별자',
    email VARCHAR(255) NOT NULL COMMENT '제공자가 넘긴 이메일',
    CONSTRAINT chk_user_oauths_provider CHECK (provider IN ('GOOGLE', 'TEST'))
) COMMENT='외부 OAuth 계정과 users 매핑';

-- ---
-- options: 상품에 붙는 옵션
-- ---
CREATE TABLE options (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '옵션 PK',
    name VARCHAR(120) NOT NULL COMMENT '옵션명',
    description TEXT NOT NULL COMMENT '옵션 상세 설명',
    price DECIMAL(38, 2) NOT NULL COMMENT '옵션 가격',
    location VARCHAR(200) NOT NULL COMMENT '옵션 관련 위치 표시 문자열',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각'
) COMMENT='상품 옵션 마스터 가격·설명·위치 문구';

-- ---
-- products: 상품 마스터
-- ---
CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '상품 PK',
    name VARCHAR(120) NOT NULL COMMENT '상품명',
    description TEXT NOT NULL COMMENT '상품 설명',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    tour_attraction_picks_json TEXT NULL COMMENT 'Tour API 관광지 다중 선택 JSON',
    base_price DECIMAL(19, 2) NOT NULL DEFAULT 0.00 COMMENT '상품 기본가 옵션 합산과 별도'
) COMMENT='상품 기본 정보';

-- ---
-- product_option: 상품-옵션 N:M
-- ---
CREATE TABLE product_option (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '연결 행 PK',
    product_id BIGINT NOT NULL COMMENT 'products.id FK',
    option_id BIGINT NOT NULL COMMENT 'options.id FK',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_product_option UNIQUE (product_id, option_id),
    CONSTRAINT fk_product_option_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_product_option_option FOREIGN KEY (option_id) REFERENCES options (id)
) COMMENT='상품에 포함된 옵션 연결';

-- ---
-- product_tag: 상품 태그
-- ---
CREATE TABLE product_tag (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '태그 행 PK',
    product_id BIGINT NOT NULL COMMENT 'products.id FK',
    tag_name VARCHAR(50) NOT NULL COMMENT '태그 문자열',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_product_tag UNIQUE (product_id, tag_name),
    CONSTRAINT fk_product_tag_product FOREIGN KEY (product_id) REFERENCES products (id)
) COMMENT='상품별 검색·분류용 태그';

-- ---
-- product_locations: 상품 대표 위치
-- ---
CREATE TABLE product_locations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '위치 행 PK',
    product_id BIGINT NOT NULL COMMENT 'products.id FK',
    name VARCHAR(120) NOT NULL COMMENT '장소 표시명',
    latitude DECIMAL(10, 7) NOT NULL COMMENT '위도',
    longitude DECIMAL(10, 7) NOT NULL COMMENT '경도',
    road_address_name VARCHAR(255) NULL COMMENT '도로명 주소',
    address_name VARCHAR(255) NULL COMMENT '지번/일반 주소',
    kakao_place_id VARCHAR(40) NOT NULL COMMENT '카카오 장소 ID',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_product_locations_product UNIQUE (product_id),
    CONSTRAINT fk_product_locations_product FOREIGN KEY (product_id) REFERENCES products (id)
) COMMENT='상품당 하나의 지도/주소 정보';

-- ---
-- reservation_slots: 상품별 예약 가능 슬롯
-- ---
CREATE TABLE reservation_slots (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '슬롯 PK',
    product_id BIGINT NOT NULL COMMENT 'products.id FK',
    reservation_date DATE NOT NULL COMMENT '슬롯 날짜',
    start_time TIME NOT NULL COMMENT '시작 시각',
    end_time TIME NOT NULL COMMENT '종료 시각 시작보다 커야 함',
    admin_note TEXT NULL COMMENT '운영자 메모',
    is_booked BOOLEAN NOT NULL DEFAULT FALSE COMMENT '예약 확정 등으로 점유 여부',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_reservation_slot_product_date_start UNIQUE (product_id, reservation_date, start_time),
    CONSTRAINT fk_reservation_slots_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT chk_reservation_slots_time CHECK (end_time > start_time)
) COMMENT='예약 가능 시간 슬롯';

-- ---
-- reservations: 사용자 예약
-- ---
CREATE TABLE reservations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '예약 PK',
    reservation_slot_id BIGINT NOT NULL COMMENT 'reservation_slots.id FK',
    user_id BIGINT NOT NULL COMMENT '예약자 users.id 앱 레벨 정합성',
    visit_date DATE NOT NULL COMMENT '방문일',
    visit_start_time TIME NOT NULL COMMENT '방문 시작 시각',
    visit_end_time TIME NOT NULL COMMENT '방문 종료 시각',
    total_price DECIMAL(15, 2) NOT NULL COMMENT '예약 총액',
    status VARCHAR(20) NOT NULL COMMENT 'PREBOOK/PENDING/BOOKED/COMPLETED/CANCELED',
    admin_memo TEXT NULL COMMENT '관리자 메모',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT fk_reservations_reservation_slot FOREIGN KEY (reservation_slot_id) REFERENCES reservation_slots (id),
    CONSTRAINT chk_reservations_status CHECK (status IN ('PREBOOK', 'PENDING', 'BOOKED', 'COMPLETED', 'CANCELED'))
) COMMENT='회원의 예약 건';

-- ---
-- product_reviews: 상품 리뷰
-- ---
CREATE TABLE product_reviews (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '리뷰 PK',
    product_id BIGINT NOT NULL COMMENT 'products.id FK',
    user_id BIGINT NOT NULL COMMENT '작성자 users.id',
    rating INT NOT NULL COMMENT '별점 1~5',
    content VARCHAR(2000) NOT NULL COMMENT '리뷰 본문',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_product_review_user UNIQUE (product_id, user_id),
    CONSTRAINT fk_product_reviews_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT chk_product_reviews_rating CHECK (rating BETWEEN 1 AND 5)
) COMMENT='상품별 사용자 리뷰 상품·사용자 유니크';

-- ---
-- images: 집계 타입별 첨부 이미지 메타
-- ---
CREATE TABLE images (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '이미지 PK',
    aggregate_type VARCHAR(30) NOT NULL COMMENT '소속 엔티티 종류 PRODUCT/OPTION/USER/PRODUCT_REVIEW',
    aggregate_id BIGINT NOT NULL COMMENT '소속 엔티티 PK',
    original_filename VARCHAR(255) NOT NULL COMMENT '업로드 원본 파일명',
    unique_filename VARCHAR(255) NOT NULL COMMENT '저장용 유니크 파일명',
    extension VARCHAR(20) NOT NULL COMMENT '확장자',
    file_size BIGINT NOT NULL COMMENT '파일 크기 바이트, 양수',
    url VARCHAR(500) NOT NULL COMMENT '접근 URL',
    sort_order INT NOT NULL COMMENT '같은 aggregate 내 정렬 순서 0 이상',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT chk_images_aggregate_type CHECK (aggregate_type IN ('PRODUCT', 'OPTION', 'USER', 'PRODUCT_REVIEW')),
    CONSTRAINT chk_images_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_images_file_size CHECK (file_size > 0)
) COMMENT='도메인 엔티티별 저장 이미지 메타';

-- ---
-- user_survey: 온보딩/취향 설문
-- ---
CREATE TABLE user_survey (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '설문 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id FK',
    concept VARCHAR(30) NOT NULL COMMENT '선호 콘셉트 코드',
    idol_name VARCHAR(255) NOT NULL COMMENT '관심 아이돌/그룹명',
    visit_start_date DATE NOT NULL COMMENT '방문 희망 시작일',
    visit_end_date DATE NOT NULL COMMENT '방문 희망 종료일',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_user_survey_user_id UNIQUE (user_id),
    CONSTRAINT fk_user_survey_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_user_survey_concept CHECK (concept IN ('GIRL_CRUSH', 'LOVELY_FRESH', 'ELEGANT_GLAM', 'DREAMY', 'HIGHTEEN', 'ETC')),
    CONSTRAINT chk_user_survey_visit_dates CHECK (visit_end_date >= visit_start_date)
) COMMENT='사용자 설문 콘셉트·아이돌명·방문 기간';

-- ---
-- user_survey_places: 설문에 선택한 장소 목록
-- ---
CREATE TABLE user_survey_places (
    user_survey_id BIGINT NOT NULL COMMENT 'user_survey.id FK',
    place VARCHAR(100) NOT NULL COMMENT '장소명',
    CONSTRAINT fk_user_survey_places_survey FOREIGN KEY (user_survey_id) REFERENCES user_survey (id)
) COMMENT='설문에 기입한 방문 희망 장소 복수 행';

-- ---
-- wishes: 상품 찜
-- ---
CREATE TABLE wishes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '찜 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id FK',
    product_id BIGINT NOT NULL COMMENT 'products.id FK',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_user_product_wish UNIQUE (user_id, product_id),
    CONSTRAINT fk_wishes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_wishes_product FOREIGN KEY (product_id) REFERENCES products (id)
) COMMENT='사용자의 상품 찜';

-- ---
-- schedules: 마이페이지 일정
-- ---
CREATE TABLE schedules (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '일정 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id',
    product_id BIGINT NOT NULL COMMENT 'products.id',
    title VARCHAR(100) NOT NULL COMMENT '일정 제목',
    start_at DATETIME(6) NOT NULL COMMENT '시작 시각',
    end_at DATETIME(6) NOT NULL COMMENT '종료 시각 시작 이상',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT chk_schedules_time CHECK (end_at >= start_at)
) COMMENT='사용자 일정 상품 참조';

-- ---
-- payments: 예약 1건당 1건 결제
-- ---
CREATE TABLE payments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '결제 PK',
    reservation_id BIGINT NOT NULL COMMENT 'reservations.id FK 유니크',
    provider VARCHAR(20) NOT NULL COMMENT '결제 제공자 현재 MOCK',
    payment_reference VARCHAR(80) NOT NULL COMMENT '외부 시스템이나 알림에서 쓰는 참조 번호',
    amount DECIMAL(15, 2) NOT NULL COMMENT '결제 금액',
    status VARCHAR(20) NOT NULL COMMENT 'PENDING/SUCCEEDED/FAILED/CANCELED/EXPIRED',
    approved_at DATETIME(6) NULL COMMENT '승인 시각',
    failed_at DATETIME(6) NULL COMMENT '실패 시각',
    expired_at DATETIME(6) NULL COMMENT '만료 시각',
    failure_reason VARCHAR(255) NULL COMMENT '실패 사유 메시지',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_payments_reservation_id UNIQUE (reservation_id),
    CONSTRAINT uk_payments_reference UNIQUE (payment_reference),
    CONSTRAINT fk_payments_reservation FOREIGN KEY (reservation_id) REFERENCES reservations (id),
    CONSTRAINT chk_payments_provider CHECK (provider IN ('MOCK')),
    CONSTRAINT chk_payments_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELED', 'EXPIRED'))
) COMMENT='예약 연동 결제 모의 결제';

-- ---
-- notifications: 사용자 알림
-- ---
CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '알림 PK',
    user_id BIGINT NOT NULL COMMENT '수신자 users.id',
    type VARCHAR(40) NOT NULL COMMENT 'RESERVATION_CONFIRMED/RESERVATION_CANCELED/PAYMENT_FAILED/PAYMENT_EXPIRED',
    title VARCHAR(120) NOT NULL COMMENT '알림 제목',
    message VARCHAR(500) NOT NULL COMMENT '알림 본문',
    link VARCHAR(255) NULL COMMENT '이동 URL 옵션',
    read_at DATETIME(6) NULL COMMENT '읽은 시각 NULL이면 미읽음',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_notifications_type CHECK (type IN ('RESERVATION_CONFIRMED', 'RESERVATION_CANCELED', 'PAYMENT_FAILED', 'PAYMENT_EXPIRED'))
) COMMENT='회원별 인앱 알림';

-- images 테이블을 보장하고 개발용 샘플 한 건을 넣는다
CREATE TABLE IF NOT EXISTS images (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '이미지 PK',
    aggregate_type VARCHAR(30) NOT NULL COMMENT 'PRODUCT/OPTION/USER/PRODUCT_REVIEW',
    aggregate_id BIGINT NOT NULL COMMENT '소속 엔티티 PK',
    original_filename VARCHAR(255) NOT NULL COMMENT '업로드 원본 파일명',
    unique_filename VARCHAR(255) NOT NULL COMMENT '스토리지 저장용 유니크 파일명',
    extension VARCHAR(20) NOT NULL COMMENT '확장자',
    file_size BIGINT NOT NULL COMMENT '파일 크기 byte',
    url VARCHAR(500) NOT NULL COMMENT '접근 URL',
    sort_order INT NOT NULL COMMENT '동일 aggregate 내 정렬 0 이상',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT chk_images_aggregate_type CHECK (aggregate_type IN ('PRODUCT', 'OPTION', 'USER', 'PRODUCT_REVIEW')),
    CONSTRAINT chk_images_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_images_file_size CHECK (file_size > 0),
    INDEX idx_images_aggregate (aggregate_type, aggregate_id, sort_order)
) COMMENT='엔티티별 첨부 이미지 메타데이터';

-- images 테이블 존재 보장
CREATE TABLE IF NOT EXISTS images (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '이미지 PK',
    aggregate_type VARCHAR(30) NOT NULL COMMENT 'PRODUCT/OPTION/USER/PRODUCT_REVIEW',
    aggregate_id BIGINT NOT NULL COMMENT '소속 엔티티 PK',
    original_filename VARCHAR(255) NOT NULL COMMENT '업로드 원본 파일명',
    unique_filename VARCHAR(255) NOT NULL COMMENT '스토리지 저장용 유니크 파일명',
    extension VARCHAR(20) NOT NULL COMMENT '확장자',
    file_size BIGINT NOT NULL COMMENT '파일 크기 byte',
    url VARCHAR(500) NOT NULL COMMENT '접근 URL',
    sort_order INT NOT NULL COMMENT '동일 aggregate 내 정렬 0 이상',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT chk_images_aggregate_type CHECK (aggregate_type IN ('PRODUCT', 'OPTION', 'USER', 'PRODUCT_REVIEW')),
    CONSTRAINT chk_images_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_images_file_size CHECK (file_size > 0),
    INDEX idx_images_aggregate (aggregate_type, aggregate_id, sort_order)
) COMMENT='엔티티별 첨부 이미지 메타데이터';

CREATE TABLE product_review_helpful_votes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    review_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_review_helpful_user UNIQUE (review_id, user_id),
    CONSTRAINT fk_helpful_review FOREIGN KEY (review_id) REFERENCES product_reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_helpful_user FOREIGN KEY (user_id) REFERENCES users (id)
) COMMENT='리뷰 도움돼요';

CREATE TABLE product_review_reports (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    review_id BIGINT NOT NULL,
    reporter_user_id BIGINT NOT NULL,
    reason VARCHAR(200) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_review_report_user UNIQUE (review_id, reporter_user_id),
    CONSTRAINT fk_report_review FOREIGN KEY (review_id) REFERENCES product_reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_report_reporter FOREIGN KEY (reporter_user_id) REFERENCES users (id)
) COMMENT='리뷰 신고';

-- 매진 슬롯 웨이팅: 취소·만료·결제 실패 등으로 빈자리가 나면 대기자에게 알림

CREATE TABLE reservation_slot_waitlist (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT 'users.id',
    reservation_slot_id BIGINT NOT NULL COMMENT 'reservation_slots.id',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_rsw_user_slot UNIQUE (user_id, reservation_slot_id),
    CONSTRAINT fk_rsw_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_rsw_slot FOREIGN KEY (reservation_slot_id) REFERENCES reservation_slots (id) ON DELETE CASCADE
);

CREATE TABLE payment_logs (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '로그 PK',
    PRIMARY KEY (id),
    payment_id BIGINT NULL COMMENT 'payments.id FK 삭제 시 NULL',
    order_id VARCHAR(200) NULL COMMENT '주문 식별자 검색용',
    payment_key VARCHAR(200) NULL COMMENT '결제대행사가 내려준 결제 건 고유 키',
    log_type VARCHAR(50) NOT NULL COMMENT 'CONFIRM_*/CANCEL_*/WEBHOOK_*/MOCK_WEBHOOK/SYSTEM',
    step VARCHAR(50) NULL COMMENT 'CLIENT / SERVER / TOSS_API',
    request_url VARCHAR(500) NULL COMMENT '호출 URL 경로',
    http_method VARCHAR(20) NULL COMMENT 'HTTP 메서드',
    http_status INT NULL COMMENT 'HTTP 응답 상태 코드',
    request_body JSON NULL COMMENT '요청 본문 JSON 등',
    response_body JSON NULL COMMENT '응답 본문 JSON 등',
    error_code VARCHAR(100) NULL COMMENT '에러 코드',
    error_message VARCHAR(1000) NULL COMMENT '에러 메시지',
    stack_trace TEXT NULL COMMENT '예외 스택 내부 오류 시',
    client_ip VARCHAR(100) NULL COMMENT '클라이언트 IP',
    user_agent VARCHAR(500) NULL COMMENT 'User-Agent',
    trace_id VARCHAR(100) NULL COMMENT '요청 추적 ID X-Trace-Id 등',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT fk_payment_logs_payment FOREIGN KEY (payment_id) REFERENCES payments (id) ON DELETE SET NULL,
    CONSTRAINT chk_payment_logs_type CHECK (
        log_type IN (
            'CONFIRM_REQUEST', 'CONFIRM_RESPONSE', 'CONFIRM_ERROR',
            'CANCEL_REQUEST', 'CANCEL_RESPONSE', 'CANCEL_ERROR',
            'WEBHOOK_RECEIVED', 'WEBHOOK_REJECTED', 'MOCK_WEBHOOK', 'SYSTEM'
        )
    ),
    CONSTRAINT chk_payment_logs_step CHECK (step IS NULL OR step IN ('CLIENT', 'SERVER', 'TOSS_API'))
) COMMENT = '결제 승인·취소·서버 알림 요청과 응답, 오류를 남긴다.';

CREATE TABLE payment_refunds (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '환불 이력 PK',
    PRIMARY KEY (id),
    payment_id BIGINT NOT NULL COMMENT 'payments.id FK',
    reservation_id BIGINT NOT NULL COMMENT 'reservations.id FK 조회 편의',
    cancel_amount DECIMAL(15, 2) NOT NULL COMMENT '해당 요청 취소 환불 금액',
    cancel_reason VARCHAR(500) NOT NULL COMMENT '취소 사유 사용자/운영/시스템 문구',
    status VARCHAR(30) NOT NULL COMMENT 'PENDING / SUCCEEDED / FAILED',
    requested_by VARCHAR(20) NOT NULL COMMENT 'USER / ADMIN / SYSTEM / WEBHOOK',
    external_transaction_key VARCHAR(200) NULL COMMENT '대행사 거래 식별 키',
    fail_code VARCHAR(100) NULL COMMENT '실패 코드',
    fail_message VARCHAR(500) NULL COMMENT '실패 메시지',
    idempotency_key VARCHAR(100) NULL COMMENT '취소 요청 중복 방지 키. 유일해야 한다',
    raw_response_json JSON NULL COMMENT '취소 응답 본문 JSON',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT fk_payment_refunds_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
    CONSTRAINT fk_payment_refunds_reservation FOREIGN KEY (reservation_id) REFERENCES reservations (id),
    CONSTRAINT uk_payment_refunds_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_payment_refunds_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT chk_payment_refunds_requested_by CHECK (requested_by IN ('USER', 'ADMIN', 'SYSTEM', 'WEBHOOK'))
) COMMENT = '결제대행사 환불·취소 요청 이력. 고객 지원과 재시도 추적에 쓴다.';

-- 사용자별 알림 타입 수신 설정
CREATE TABLE notification_preferences (
    id           BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '설정 PK',
    user_id      BIGINT        NOT NULL COMMENT '사용자 FK → users.id',
    type         VARCHAR(40)   NOT NULL COMMENT '알림 타입 notifications.type 과 동일 집합',
    enabled      TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '수신 여부: 1=ON, 0=OFF',
    created_at   DATETIME(6)   NOT NULL COMMENT '생성 시각',
    updated_at   DATETIME(6)   NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_np_user_type UNIQUE (user_id, type),
    CONSTRAINT fk_np_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_np_type CHECK (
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
    )
) COMMENT='사용자별 알림 타입 수신 ON/OFF';

-- MySQL 관리자 감사 로그
-- 관리자 예약 취소, 슬롯 일괄 생성, 상품 옵션 삭제 등 운영 액션을 남긴다
-- 조회는 관리자 API 로 최근 행 위주로 사용한다
CREATE TABLE IF NOT EXISTS admin_audit_logs (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '로그 PK',
    admin_user_id  BIGINT        NOT NULL COMMENT '관리자 users.id',
    action_code    VARCHAR(64)   NOT NULL COMMENT '액션 코드 예약 취소 슬롯 생성',
    target_type    VARCHAR(64)   NOT NULL COMMENT '대상 유형 예약 슬롯 상품',
    target_id      BIGINT        NULL COMMENT '대상 엔티티 PK 없으면 null',
    detail         VARCHAR(2000) NULL COMMENT '추가 설명 JSON 또는 짧은 문장',
    created_at     DATETIME(6)   NOT NULL COMMENT '기록 시각',
    CONSTRAINT fk_admin_audit_logs_user FOREIGN KEY (admin_user_id) REFERENCES users (id)
) COMMENT='관리자 운영 액션 감사 로그';

-- 기사·본문 섹션·갤러리·태그
-- PK: BIGINT AUTO_INCREMENT. FK는 별도 CONSTRAINT로 선언 순서: 자식 테이블 정의 후.
-- updated_at: ON UPDATE CURRENT_TIMESTAMP — DB에서 갱신 시각 자동 반영 앱과 이중 갱신 시 정책 통일 권장.
-- 웹진 호
create table if not exists idolglow_issues (
    id bigint not null auto_increment primary key comment '이슈 PK',
    slug varchar(80) not null comment '공개 URL용 슬러그',
    volume int not null comment '권호 정수, 전역 유일',
    issue_date date not null comment '발행일',
    cover_image_url varchar(500) not null comment '표지 이미지 URL',
    teaser varchar(1000) not null comment '목록/공유용 티저',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_idolglow_issue_slug unique (slug),
    constraint uk_idolglow_issue_volume unique (volume)
) comment='웹진 이슈 호 메타';

-- 기사
create table if not exists idolglow_articles (
    id bigint not null auto_increment primary key comment '기사 PK',
    issue_id bigint not null comment 'FK → idolglow_issues.id',
    slug varchar(150) not null comment '이슈 내 기사 URL 슬러그',
    title varchar(200) not null comment '제목',
    kicker varchar(200) not null comment '상단 키커/톤',
    summary text not null comment '요약/리드',
    hero_image_url varchar(500) not null comment '상세 상단 히어로',
    card_image_url varchar(500) not null comment '목록 카드 이미지',
    category varchar(30) not null comment '분류 키',
    format_label varchar(60) not null comment '포맷 라벨 인터뷰 등',
    author_name varchar(120) not null comment '표시용 저자명',
    author_email varchar(255) not null comment '연락/메타용 이메일',
    credit_line varchar(255) not null comment '사진·출처 크레딧',
    highlight_quote varchar(500) comment '강조 인용 옵션',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_idolglow_article_issue_slug unique (issue_id, slug),
    constraint fk_idolglow_articles_issue foreign key (issue_id) references idolglow_issues(id) on delete cascade
) comment='웹진 기사 본문 메타';

-- 본문 섹션
create table if not exists idolglow_article_sections (
    id bigint not null auto_increment primary key comment '섹션 PK',
    article_id bigint not null comment 'FK → idolglow_articles.id',
    display_order int not null comment '렌더 순서',
    heading varchar(200) comment '소제목 옵션',
    body text not null comment '본문 표현 형식은 앱 규약',
    note varchar(1000) comment '각주·편집자 주 옵션',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_idolglow_article_section_order unique (article_id, display_order),
    constraint fk_idolglow_article_sections_article foreign key (article_id) references idolglow_articles(id) on delete cascade
) comment='기사 본문 블록 섹션';

-- 갤러리 이미지
create table if not exists idolglow_article_gallery_images (
    id bigint not null auto_increment primary key comment '갤러리 행 PK',
    article_id bigint not null comment 'FK → idolglow_articles.id',
    display_order int not null comment '갤러리 내 순서',
    image_url varchar(500) not null comment '이미지 URL',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_idolglow_article_gallery_order unique (article_id, display_order),
    constraint fk_idolglow_article_gallery_article foreign key (article_id) references idolglow_articles(id) on delete cascade
) comment='기사 갤러리 이미지 순서';

-- 태그
create table if not exists idolglow_article_tags (
    id bigint not null auto_increment primary key comment '태그 행 PK',
    article_id bigint not null comment 'FK → idolglow_articles.id',
    display_order int not null comment '표시 순서',
    tag_name varchar(80) not null comment '태그 문자열',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_idolglow_article_tag_name unique (article_id, tag_name),
    constraint fk_idolglow_article_tags_article foreign key (article_id) references idolglow_articles(id) on delete cascade
) comment='기사 태그';

-- Newsletter admin domain tables for MySQL
-- 목록/상세/수정 화면에서 같은 데이터를 재사용할 수 있도록 태그와 문단을 별도 테이블로 분리한다.

create table if not exists newsletters (
    id bigint not null auto_increment primary key comment '뉴스레터 PK',
    slug varchar(160) not null comment '공개 URL용 슬러그',
    title varchar(200) not null comment '뉴스레터 제목',
    category_label varchar(80) not null comment '관리 화면 카테고리 라벨',
    published_at date not null comment '게시일',
    image_url varchar(500) not null comment '대표 이미지 URL',
    summary text not null comment '목록/공유용 요약',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_newsletter_slug unique (slug)
) comment='뉴스레터 마스터';

create table if not exists newsletter_tags (
    id bigint not null auto_increment primary key comment '태그 PK',
    newsletter_id bigint not null comment 'FK → newsletters.id',
    display_order integer not null comment '표시 순서',
    tag_name varchar(80) not null comment '태그 문자열',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_newsletter_tag_name unique (newsletter_id, tag_name),
    constraint fk_newsletter_tags_newsletter foreign key (newsletter_id) references newsletters(id) on delete cascade
) comment='뉴스레터 태그';

create table if not exists newsletter_paragraphs (
    id bigint not null auto_increment primary key comment '문단 PK',
    newsletter_id bigint not null comment 'FK → newsletters.id',
    display_order integer not null comment '문단 순서',
    body text not null comment '본문 문단',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_newsletter_paragraph_order unique (newsletter_id, display_order),
    constraint fk_newsletter_paragraphs_newsletter foreign key (newsletter_id) references newsletters(id) on delete cascade
) comment='뉴스레터 본문 문단';

-- 구독자 및 콘텐츠 발송 이력 테이블
-- 이메일 구독 상태 동의/활성 여부 와 뉴스레터·웹진 발송 결과를 추적한다.
-- updated_at은 ON UPDATE CURRENT_TIMESTAMP로 DB에서 자동 갱신한다.
create table if not exists email_subscriptions (
    id bigint auto_increment primary key,
    email varchar(255) not null comment '구독자 이메일 전역 유일',
    subscribed_newsletters boolean not null default true comment '뉴스레터 수신 여부',
    subscribed_issues boolean not null default true comment '웹진/이슈 수신 여부',
    consented_at timestamp not null comment '수신 동의 시각',
    subscribed_at timestamp not null comment '구독 등록 시각',
    subscription_source varchar(50) not null comment '구독 유입 채널',
    active boolean not null default true comment '활성 구독 상태',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_email_subscriptions_email unique (email)
) comment='구독자 마스터 테이블 수신 동의/활성 상태 포함';

create table if not exists subscription_dispatch_histories (
    id bigint auto_increment primary key,
    content_type varchar(40) not null comment '콘텐츠 유형 코드. NEWSLETTER, IDOLGLOW 등 서비스에서 정의한 값.',
    content_slug varchar(160) not null comment '콘텐츠 고유 slug/키',
    content_title varchar(255) not null comment '발송 당시 제목 스냅샷',
    content_summary varchar(1000) comment '발송 당시 요약 스냅샷',
    dispatch_channel varchar(20) not null comment '발송 채널 코드. EMAIL 등',
    dispatch_status varchar(20) not null comment '발송 상태 코드. SENT, FAILED 등',
    recipient_count bigint not null comment '발송 대상자 수',
    content_created_at timestamp null comment '콘텐츠 원본 생성 시각',
    dispatched_at timestamp not null comment '실제 발송 시각',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_subscription_dispatch_content unique (content_type, content_slug, dispatch_channel)
) comment='콘텐츠 발송 이력 테이블';

-- 사이트 도메인, 배너, 팝업, 메인이미지
-- ---
-- tb_domain_list: 멀티 사이트구분용 도메인 마스터
-- ---
create table if not exists tb_domain_list (
    domain_id varchar(20) primary key comment '사이트 도메인 식별자. kr, en처럼 짧은 코드',
    domain_nm varchar(100) comment '표시명',
    domain_path varchar(200) comment 'URL 경로 프리픽스 등',
    domain_dc varchar(500) comment '설명',
    use_at char(1) default 'Y' comment '사용 여부 Y/N',
    actvty_at char(1) default 'Y' comment '활성 여부 Y/N',
    sort_seq int default 0 comment '정렬 순서'
) engine=InnoDB default charset=utf8mb4 comment='사이트·언어 도메인 목록 배너/팝업/메인이미지 공통 참조';

-- ---
-- tb_banner: 상단·슬롯 등 배너 콘텐츠
-- ---
create table if not exists tb_banner (
    banner_id varchar(20) primary key comment '배너 PK',
    domain_id varchar(20) default 'kr' comment 'tb_domain_list FK',
    banner_nm varchar(200) comment '배너명',
    link_url varchar(500) comment '클릭 시 이동 URL',
    banner_image varchar(500) comment '이미지 경로/URL',
    banner_image_file varchar(500) comment '원본 파일명 등',
    banner_dc varchar(1000) comment '설명',
    sort_ordr int default 0 comment '노출 정렬 순서',
    reflct_at char(1) default 'Y' comment '게시 반영 여부 Y/N',
    frst_register_id varchar(50) comment '최초 등록자',
    frst_regist_pnttm timestamp default current_timestamp comment '최초 등록 일시',
    last_updusr_id varchar(50) comment '최종 수정자',
    last_updt_pnttm timestamp null comment '최종 수정 일시',
    constraint fk_tb_banner_domain foreign key (domain_id) references tb_domain_list (domain_id)
) engine=InnoDB default charset=utf8mb4 comment='배너 관리';

-- ---
-- tb_popup_manage: 기간·위치·크기 속성을 가진 팝업
-- ---
create table if not exists tb_popup_manage (
    popup_id varchar(20) primary key comment '팝업 PK',
    domain_id varchar(20) default 'kr' comment 'tb_domain_list FK',
    popup_sj_nm varchar(200) comment '팝업 제목',
    file_url varchar(500) comment '링크 URL',
    link_target varchar(20) default '_blank' comment 'a 태그 target',
    popup_img_path varchar(500) comment '팝업 이미지 경로',
    popup_file_nm varchar(200) comment '이미지 파일명',
    popup_vrticl_lc int default 0 comment '세로 위치',
    popup_width_lc int default 0 comment '가로 위치',
    popup_vrticl_size int default 400 comment '세로 크기 px',
    popup_width_size int default 500 comment '가로 크기 px',
    ntce_bgnde varchar(20) comment '게시 시작 시각. 문자열로 저장한다',
    ntce_endde varchar(20) comment '게시 종료',
    stopvew_setup_at char(1) default 'Y' comment '다시보지 않기 설정 Y/N',
    ntce_at char(1) default 'Y' comment '게시 알림 여부 Y/N',
    frst_register_id varchar(50) comment '최초 등록자',
    frst_regist_pnttm timestamp default current_timestamp comment '최초 등록 일시',
    last_updusr_id varchar(50) comment '최종 수정자',
    last_updt_pnttm timestamp null comment '최종 수정 일시',
    constraint fk_tb_popup_domain foreign key (domain_id) references tb_domain_list (domain_id)
) engine=InnoDB default charset=utf8mb4 comment='팝업 관리';

-- ---
-- tb_main_image: 메인 영역 슬라이드/히어로 이미지
-- ---
create table if not exists tb_main_image (
    image_id varchar(20) primary key comment '이미지 PK',
    domain_id varchar(20) default 'kr' comment 'tb_domain_list FK',
    image_nm varchar(200) comment '이미지 제목',
    image varchar(500) comment '이미지 경로나 URL. 기존 운영 스키마와 맞추기 위해 컬럼 이름을 image 로 둔다',
    image_file varchar(500) comment '파일명',
    image_dc varchar(1000) comment '설명',
    link_url varchar(500) comment '슬라이드 클릭 시 이동 경로',
    category_label varchar(20) default '메인' comment '슬라이드 분류. 메인, 이벤트, 할인, 공지',
    reflct_at char(1) default 'Y' comment '게시 반영 여부 Y/N',
    frst_register_id varchar(50) comment '최초 등록자',
    frst_regist_pnttm timestamp default current_timestamp comment '최초 등록 일시',
    last_updusr_id varchar(50) comment '최종 수정자',
    last_updt_pnttm timestamp null comment '최종 수정 일시',
    constraint fk_tb_main_image_domain foreign key (domain_id) references tb_domain_list (domain_id)
) engine=InnoDB default charset=utf8mb4 comment='메인 이미지 관리';

-- MySQL
-- ---
-- editor_documents
-- ---
create table if not exists editor_documents (
    id char(36) not null primary key,
    title varchar(120) not null,
    author varchar(60) not null,
    markdown longtext not null,
    tags_json longtext not null default ('[]'),
    updated_at timestamp(6) not null,
    embedding text not null,
    publication_status varchar(20) not null default 'PUBLISHED',
    url_slug varchar(180),
    introduction text null,
    thumbnail_image_url text,
    view_count bigint not null default 0
) engine=InnoDB default charset=utf8mb4;

-- ---
-- editor_assets
-- ---
create table if not exists editor_assets (
    id char(36) not null primary key,
    object_key varchar(255) not null,
    bucket_name varchar(80) not null,
    original_file_name varchar(255) not null,
    content_type varchar(160) not null,
    file_size bigint not null,
    uploaded_at timestamp(6) not null,
    constraint uk_editor_assets_object_key unique (object_key)
) engine=InnoDB default charset=utf8mb4;

CREATE TABLE user_password_history (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '이력 행 PK' PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT 'users.id FK',
    password_hash VARCHAR(255) NOT NULL COMMENT 'BCrypt 등으로 인코딩된 비밀번호',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '이력 저장 시각',
    CONSTRAINT fk_user_password_history_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) COMMENT = '과거 비밀번호 해시 재사용 방지 조회용';

-- 구독 콘텐츠 자동 발송 스케줄
-- 콘텐츠 유형 뉴스레터·웹진 등 별로 발송 주기·요일·시각을 정의한다.
-- content_type 당 스케줄은 한 행만 허용 UK. 스케줄 비활성 시 active=false.
-- 애플리케이션의 배치/스케줄러가 이 테이블을 읽어 발송 시점을 결정한다.
-- updated_at은 행 변경 시 DB가 자동 갱신한다 구독·발송 관련 테이블과 동일 패턴.
create table if not exists subscription_dispatch_schedules (
    id bigint not null auto_increment comment '스케줄 행 PK',
    content_type varchar(40) not null comment '콘텐츠 유형 코드. 유형당 스케줄은 한 행만 둔다',
    frequency_type varchar(20) not null comment '반복 주기 유형. DAILY, WEEKLY, MONTHLY 등',
    day_of_week varchar(20) null comment '주간 등 주기에 따른 요일 애플리케이션 규약 문자열. 해당 없으면 NULL',
    dispatch_hour int not null comment '발송 시각 시, 0–23',
    dispatch_minute int not null comment '발송 시각 분, 0–59',
    active boolean not null default true comment '스케줄 사용 여부 배치에서 false 행은 건너뜀',
    created_at timestamp not null default current_timestamp comment '행 생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    primary key (id),
    constraint uk_subscription_dispatch_schedule_content_type unique (content_type)
) comment='구독 콘텐츠 자동 발송 스케줄 유형별 주기·시각';

-- 인증 검증 감사 로그
CREATE TABLE IF NOT EXISTS auth_verification_audit_logs (
    id                 BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '로그 PK',
    verification_type  VARCHAR(64)   NOT NULL COMMENT '검증 유형 코드. 서비스에서 정한 문자열',
    email              VARCHAR(190)  NULL COMMENT '시도에 사용된 이메일 주소',
    username           VARCHAR(120)  NULL COMMENT '시도에 사용된 사용자명 또는 닉네임',
    ip_address         VARCHAR(64)   NOT NULL COMMENT '요청 클라이언트 IP 주소',
    success            BOOLEAN       NOT NULL COMMENT '검증 성공 여부 1 성공, 0 실패',
    detail             VARCHAR(500)  NULL COMMENT '실패 사유·메모 등 부가 설명',
    created_at         DATETIME(6)   NOT NULL COMMENT '로그가 기록된 시각'
) COMMENT='인증·검증 이메일 코드 등 시도 감사 로그';

-- 계정 검증 토큰
CREATE TABLE IF NOT EXISTS signup_verification_tokens (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '행 PK',
    token          VARCHAR(120)  NOT NULL COMMENT '일회성 검증 토큰 전역 유일',
    type           VARCHAR(40)   NOT NULL COMMENT '검증 유형 코드',
    email          VARCHAR(190)  NOT NULL COMMENT '검증 대상 이메일',
    username       VARCHAR(120)  NULL COMMENT '닉네임 등 선택',
    user_id        BIGINT        NULL COMMENT '확인 후 연결된 users.id 선택',
    status         VARCHAR(30)   NOT NULL COMMENT '토큰 상태 코드',
    requested_ip   VARCHAR(64)   NOT NULL COMMENT '발급 요청 IP',
    confirmed_ip   VARCHAR(64)   NULL COMMENT '검증 완료 시 IP 선택',
    expires_at     DATETIME(6)   NOT NULL COMMENT '만료 시각',
    created_at     DATETIME(6)   NOT NULL COMMENT '행 생성 시각',
    confirmed_at   DATETIME(6)   NULL COMMENT '검증·사용 완료 시각 선택',
    detail         VARCHAR(500)  NULL COMMENT '거절 사유 등 선택',
    CONSTRAINT uk_signup_verification_tokens_token UNIQUE (token)
) COMMENT='가입·계정 확인용 검증 토큰 저장소';

CREATE TABLE IF NOT EXISTS product_latest_korea_recommendation (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT 'PK',
    display_order INT NOT NULL COMMENT '화면 노출 순서 1부터 증가',
    product_id BIGINT NOT NULL COMMENT '추천 대상 상품 ID',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_latest_korea_product
        FOREIGN KEY (product_id)
        REFERENCES products(id)
        ON DELETE CASCADE,
    CONSTRAINT uk_latest_korea_display_order UNIQUE (display_order),
    CONSTRAINT uk_latest_korea_product_id UNIQUE (product_id)
) COMMENT='latest-in-korea 추천 상품 수동 큐레이션 순서';

-- ----------------------------------------------------------------------------
-- [B] structured survey — 테이블 DDL 의존 순서
-- ----------------------------------------------------------------------------

-- survey_form: 설문 템플릿 제목·설명·활성. active 로 버전 전환 운영 가능.
CREATE TABLE IF NOT EXISTS survey_form (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
);

-- survey_question: 문항 정의 순서·타입·필수. form 삭제 시 CASCADE.
CREATE TABLE IF NOT EXISTS survey_question (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_form_id BIGINT NOT NULL,
    display_order INT NOT NULL,
    title VARCHAR(300) NOT NULL,
    description TEXT NULL,
    question_type VARCHAR(30) NOT NULL,
    required BOOLEAN NOT NULL DEFAULT FALSE,
    recommendation_signal VARCHAR(20) NULL COMMENT '추천 신호 종류 CONCEPT/IDOL/PLACE/TAG. NULL이면 추천에 쓰지 않음',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_question_form
        FOREIGN KEY (survey_form_id)
        REFERENCES survey_form (id)
        ON DELETE CASCADE
);

-- survey_question_option: 객관식 선택지. display_order 로 UI 순서 고정.
CREATE TABLE IF NOT EXISTS survey_question_option (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_question_id BIGINT NOT NULL,
    display_order INT NOT NULL,
    option_text VARCHAR(300) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_question_option_question
        FOREIGN KEY (survey_question_id)
        REFERENCES survey_question (id)
        ON DELETE CASCADE
);

-- survey_submission: 사용자 1회 제출 헤더 form + user FK.
CREATE TABLE IF NOT EXISTS survey_submission (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_form_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_submission_form
        FOREIGN KEY (survey_form_id)
        REFERENCES survey_form (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_survey_submission_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE CASCADE
);

-- survey_answer: 문항별 응답 본문 TEXT는 answer_text, 객관식은 answer_option 확장.
CREATE TABLE IF NOT EXISTS survey_answer (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_submission_id BIGINT NOT NULL,
    survey_question_id BIGINT NOT NULL,
    answer_text TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_answer_submission
        FOREIGN KEY (survey_submission_id)
        REFERENCES survey_submission (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_survey_answer_question
        FOREIGN KEY (survey_question_id)
        REFERENCES survey_question (id)
        ON DELETE CASCADE
);

-- survey_answer_option: 객관식·복수선택 스냅샷 option_text.
CREATE TABLE IF NOT EXISTS survey_answer_option (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_answer_id BIGINT NOT NULL,
    display_order INT NOT NULL,
    option_text VARCHAR(300) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_answer_option_answer
        FOREIGN KEY (survey_answer_id)
        REFERENCES survey_answer (id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS exchange_branch (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    rate DECIMAL(20, 8) NOT NULL,
    currency VARCHAR(8) NOT NULL,
    lat DOUBLE NOT NULL,
    lng DOUBLE NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    airport_hub BOOLEAN NOT NULL DEFAULT FALSE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS exchange_alert (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    from_currency VARCHAR(8) NOT NULL,
    to_currency VARCHAR(8) NOT NULL,
    target_rate DECIMAL(20, 8) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_exchange_alert_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS survey_form_description (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_form_id BIGINT NOT NULL COMMENT '소속 설문지 ID FK',
    markdown TEXT NOT NULL COMMENT '설문 설명 마크다운',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_form_description_form
        FOREIGN KEY (survey_form_id)
        REFERENCES survey_form (id)
        ON DELETE CASCADE,
    CONSTRAINT uk_survey_form_description_form UNIQUE (survey_form_id)
) COMMENT='설문 설명 마크다운 본문';

CREATE TABLE IF NOT EXISTS survey_form_description_tag (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    survey_form_description_id BIGINT NOT NULL COMMENT '소속 설문 설명 ID FK',
    display_order INT NOT NULL COMMENT '태그 노출 순서',
    tag_name VARCHAR(100) NOT NULL COMMENT '태그명',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_survey_form_description_tag_description
        FOREIGN KEY (survey_form_description_id)
        REFERENCES survey_form_description (id)
        ON DELETE CASCADE
) COMMENT='설문 설명 태그 목록';

CREATE TABLE IF NOT EXISTS search_keyword_stats (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    keyword VARCHAR(100) NOT NULL,
    search_count BIGINT NOT NULL DEFAULT 1,
    last_searched_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_search_keyword_stats_keyword UNIQUE (keyword)
);

-- =============================================================================
-- 토스 빌링 글로우패스 핵심 테이블
-- -----
-- 목적
-- - 카드 자동결제용 결제수단·구독·회차 결제 이력 저장
-- - 일반결제와 분리된 정기결제 원장
-- 대상
-- - 마이에스큐엘 / toss_billing_methods, toss_billing_subscriptions, toss_billing_charges
-- 연관
-- - TossBillingService, BillingChargeExecutor, /payments/toss/billing
-- =============================================================================

-- 등록된 카드 빌링키. 카드번호 원문과 씨브이씨는 저장하지 않음
CREATE TABLE IF NOT EXISTS toss_billing_methods (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '결제수단 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디. 한 사용자에 활성 수단 1개 권장',
    customer_key VARCHAR(100) NOT NULL COMMENT '토스 구매자 식별키. idolglow-user-회원아이디 형식',
    billing_key VARCHAR(300) NOT NULL COMMENT '토스 빌링키. 카드 대신 자동결제에 쓰는 값. 이후 암호화하여 저장',
    card_company VARCHAR(50) NULL COMMENT '카드사명 표시용. 예: 현대, 국민',
    card_number VARCHAR(40) NULL COMMENT '마스킹된 카드번호. 예: 43301234****123*',
    card_type VARCHAR(30) NULL COMMENT '카드 종류. 예: 신용, 체크',
    owner_type VARCHAR(30) NULL COMMENT '소유 구분. 예: 개인, 법인',
    authenticated_at DATETIME(6) NULL COMMENT '토스 카드 인증 등록 완료 시각',
    active BOOLEAN NOT NULL DEFAULT TRUE COMMENT '현재 사용 중 여부. 재등록 시 기존 행은 비활성',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_toss_billing_methods_billing_key UNIQUE (billing_key)
) COMMENT='글로우패스 카드 자동결제 수단';

-- 월간 구독 상태. 회원과 요금제 조합당 월간 1건
CREATE TABLE IF NOT EXISTS toss_billing_subscriptions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '구독 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디',
    billing_method_id BIGINT NOT NULL COMMENT '결제에 쓸 결제수단 아이디 외래키',
    plan_code VARCHAR(50) NOT NULL DEFAULT 'MONTHLY' COMMENT '요금제 코드. 현재 월간 고정',
    order_name VARCHAR(200) NOT NULL COMMENT '토스와 영수증에 노출되는 주문명. 예: 아이돌글로우 월간 구독',
    amount BIGINT NOT NULL COMMENT '매월 청구 금액 원 단위. 기본 4900',
    status VARCHAR(30) NOT NULL COMMENT '상태. 활성, 일시중지, 해지예약, 해지완료',
    next_billing_at DATETIME(6) NULL COMMENT '다음 자동결제 예정 시각. 스케줄러 도래 판단 기준',
    last_charged_at DATETIME(6) NULL COMMENT '최근 결제 성공 시각',
    fail_count INT NOT NULL DEFAULT 0 COMMENT '연속 결제 실패 횟수. 1회는 하루 뒤, 2회는 이틀 뒤 재시도, 3회는 일시중지',
    retry_at DATETIME(6) NULL COMMENT '다음 재시도 시각. 비어 있으면 다음결제일 기준으로 도래 판단',
    ends_at DATETIME(6) NULL COMMENT '해지 예약 시 혜택 유지 종료 시각. 보통 다음 결제일. 이후 해지완료',
    cycle_months INT NOT NULL DEFAULT 1 COMMENT '결제 주기 개월 수. 1, 3, 6, 12. 결제 성공 시 다음 결제일을 이 개월 수만큼 미룸',
    auto_renew BOOLEAN NOT NULL DEFAULT TRUE COMMENT '기간이 끝나면 자동 연장할지 여부. false면 결제 성공 시 그 기간 끝에 종료되도록 해지 예약',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT fk_toss_billing_subscriptions_method
        FOREIGN KEY (billing_method_id) REFERENCES toss_billing_methods (id),
    CONSTRAINT uk_toss_billing_subscriptions_user_plan UNIQUE (user_id, plan_code)
) COMMENT='글로우패스 월간 구독';

-- 결제 회차. 주문번호 유니크로 같은 달 이중 청구 방지
CREATE TABLE IF NOT EXISTS toss_billing_charges (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '회차 결제 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디',
    subscription_id BIGINT NULL COMMENT '소속 구독 아이디. 단건 테스트 결제는 비울 수 있음',
    billing_method_id BIGINT NOT NULL COMMENT '실제 청구에 사용한 결제수단 아이디 외래키',
    order_id VARCHAR(200) NOT NULL COMMENT '주문번호. 구독회차는 구독아이디와 연월, 단건은 임의값',
    order_name VARCHAR(200) NOT NULL COMMENT '해당 회차 주문명',
    amount BIGINT NOT NULL COMMENT '이 회차 청구 금액 원 단위',
    payment_key VARCHAR(200) NULL COMMENT '토스 결제키. 승인 성공 시 저장',
    status VARCHAR(30) NOT NULL COMMENT '상태. 대기, 성공, 실패',
    raw_response TEXT NULL COMMENT '토스 에이피아이 원문 응답. 디버깅과 대사에 사용',
    fail_message VARCHAR(500) NULL COMMENT '실패 시 사용자와 운영 안내 메시지',
    approved_at DATETIME(6) NULL COMMENT '토스 승인 완료 시각',
    canceled_at DATETIME(6) NULL COMMENT '고객 취소 시각. 결제일로부터 14일 안에만 가능',
    created_at DATETIME(6) NOT NULL COMMENT '회차 행 생성 시각. 대기 상태로 먼저 저장하는 시점',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_toss_billing_charges_order_id UNIQUE (order_id),
    CONSTRAINT fk_toss_billing_charges_method
        FOREIGN KEY (billing_method_id) REFERENCES toss_billing_methods (id)
) COMMENT='빌링 자동결제 회차별 승인 이력';

-- =============================================================================
-- 스케줄 잠금 테이블과 빌링키 해시·암호문 컬럼 마이에스큐엘
-- -----
-- 목적
-- - 스케줄러 다중 인스턴스 잠금
-- - 빌링키 암호문 길이 확장과 평문 유니크용 해시 컬럼
-- =============================================================================

-- 스케줄 잡 분산 락. 같은 이름 잡은은 한 인스턴스만 실행
CREATE TABLE IF NOT EXISTS shedlock (
    name VARCHAR(64) NOT NULL COMMENT '잠금 이름. 예: 토스빌링자동결제',
    lock_until TIMESTAMP(6) NOT NULL COMMENT '이 시각까지 락 유효. 만료 후 다른 노드가 획득 가능',
    locked_at TIMESTAMP(6) NOT NULL COMMENT '락을 잡은 시각',
    locked_by VARCHAR(255) NOT NULL COMMENT '락을 잡은 호스트 또는 인스턴스 식별자',
    PRIMARY KEY (name)
) COMMENT='스케줄러 분산 락';

CREATE TABLE IF NOT EXISTS toss_billing_charge_attempts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '회차 결제 시도 기본키',
    charge_id BIGINT NOT NULL COMMENT '소속 청구 회차 아이디 외래키',
    billing_method_id BIGINT NOT NULL COMMENT '이번 시도에 사용한 결제수단 아이디 외래키',
    attempt_no INT NOT NULL COMMENT '회차 내 시도 순번. 1부터 증가',
    toss_order_id VARCHAR(220) NOT NULL COMMENT '토스에 보낸 주문번호. 회차 orderId에 시도 번호를 붙인 값',
    payment_key VARCHAR(200) NULL COMMENT '토스 결제키. 승인 성공 시 저장',
    status VARCHAR(30) NOT NULL COMMENT '상태. 대기, 성공, 실패',
    fail_message VARCHAR(500) NULL COMMENT '실패 시 안내 메시지',
    raw_response TEXT NULL COMMENT '토스 에이피아이 원문 응답',
    approved_at DATETIME(6) NULL COMMENT '토스 승인 완료 시각',
    created_at DATETIME(6) NOT NULL COMMENT '시도 행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_toss_billing_charge_attempts_charge_no UNIQUE (charge_id, attempt_no),
    CONSTRAINT uk_toss_billing_charge_attempts_toss_order UNIQUE (toss_order_id),
    CONSTRAINT fk_toss_billing_charge_attempts_charge
        FOREIGN KEY (charge_id) REFERENCES toss_billing_charges (id),
    CONSTRAINT fk_toss_billing_charge_attempts_method
        FOREIGN KEY (billing_method_id) REFERENCES toss_billing_methods (id)
) COMMENT='빌링 회차 내 카드별 결제 시도 이력';

-- =============================================================================
-- 토스 빌링 구매자 키
-- -----
-- 목적
-- - 사용자별 토스 customerKey를 무작위 UUID로 저장
-- - 새 카드 등록은 추측 가능한 idolglow-user-회원아이디 형식을 쓰지 않음
-- 대상
-- - 마이에스큐엘 / toss_billing_customers
-- 주의
-- - users 테이블은 변경하지 않음
-- - 기존 toss_billing_methods.customer_key는 옮기거나 바꾸지 않음
-- 연관
-- - TossBillingService.customerKeyOf, /payments/toss/billing
-- =============================================================================

-- 사용자별 토스 구매자 키. 기존 카드에 저장된 키는 이 테이블로 복사하지 않음
CREATE TABLE IF NOT EXISTS toss_billing_customers (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '구매자 키 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디. 사용자당 1건',
    customer_key VARCHAR(36) NOT NULL COMMENT '토스 구매자 식별키. UUID 형식. 기존 카드 키와 별도',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    CONSTRAINT uk_toss_billing_customers_user_id UNIQUE (user_id),
    CONSTRAINT uk_toss_billing_customers_customer_key UNIQUE (customer_key)
) COMMENT='글로우패스 토스 구매자 키. 사용자당 UUID 1개';

-- 정기결제 갱신 안내 메일. 구독과 이용 기간 끝 조합당 1건이라 같은 안내를 두 번 보내지 않음
CREATE TABLE IF NOT EXISTS toss_billing_renewal_notices (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '갱신 안내 기본키',
    subscription_id BIGINT NOT NULL COMMENT '구독 아이디 외래키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디',
    period_end DATETIME(6) NOT NULL COMMENT '안내 대상 이용 기간이 끝나는 시각. 다음 결제일과 같음',
    token_hash VARCHAR(64) NOT NULL COMMENT '메일 링크 토큰의 SHA-256. 원문 토큰은 저장하지 않음',
    sent_at DATETIME(6) NULL COMMENT '메일 발송 시각. 비어 있으면 발송 실패',
    decision VARCHAR(20) NULL COMMENT '고객 선택. CONTINUE 연장, STOP 이번 기간만. 비어 있으면 기존 설정대로 진행',
    decided_at DATETIME(6) NULL COMMENT '고객이 선택한 시각',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT fk_toss_billing_renewal_notices_subscription
        FOREIGN KEY (subscription_id) REFERENCES toss_billing_subscriptions (id),
    CONSTRAINT uk_toss_billing_renewal_notices_period UNIQUE (subscription_id, period_end),
    CONSTRAINT uk_toss_billing_renewal_notices_token UNIQUE (token_hash)
) COMMENT='정기결제 갱신 안내 메일. 구독과 이용 기간 끝 조합당 1건';

-- 수신자 한 명당 한 행. 성공한 주소는 재개 때 다시 보내지 않는다.
CREATE TABLE IF NOT EXISTS subscription_dispatch_recipients (
    id bigint auto_increment primary key,
    dispatch_id bigint not null comment '구독 발송 이력 ID',
    email varchar(255) not null comment '수신 이메일',
    status varchar(20) not null comment '수신자 상태. SENT, FAILED',
    sent_at datetime(6) null comment '발송에 성공한 시각',
    error varchar(1000) null comment '실패 원인. 1000자 이내',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_subscription_dispatch_recipient unique (dispatch_id, email),
    constraint fk_subscription_dispatch_recipient_history
        foreign key (dispatch_id) references subscription_dispatch_histories (id)
) comment='구독 발송 수신자별 결과';

-- 회원 한 명당 한 행. 광고성 상품 추천 메일 수신 동의와 수신 거부 상태를 남긴다.
CREATE TABLE IF NOT EXISTS product_recommendation_mail_subscriptions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '추천 메일 구독 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디 외래키. 회원당 1행',
    active BOOLEAN NOT NULL COMMENT '수신 중 여부. 수신 거부하면 false',
    preferred_basis VARCHAR(20) NOT NULL DEFAULT 'AUTO' COMMENT '추천 기준. AUTO 설문 있으면 취향, 없으면 인기순. POPULAR 인기순만',
    consented_at DATETIME(6) NOT NULL COMMENT '광고성 정보 수신 동의 시각',
    consent_source VARCHAR(20) NOT NULL COMMENT '동의한 화면. MY_SURVEY 회원 설문, MYPAGE 마이페이지',
    token_version INT NOT NULL DEFAULT 1 COMMENT '수신 거부 링크 토큰 버전. 다시 구독하면 1 올려 예전 링크를 무효로 함',
    unsubscribed_at DATETIME(6) NULL COMMENT '수신 거부 시각',
    last_sent_at DATETIME(6) NULL COMMENT '마지막 추천 메일 발송 시각',
    last_sent_product_ids VARCHAR(200) NULL COMMENT '바로 전 메일에 넣은 상품 아이디. 쉼표 구분',
    consent_reminded_at DATETIME(6) NULL COMMENT '마지막 수신 동의 상태 안내 시각. 2년마다 안내',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_product_reco_mail_subscriptions_user UNIQUE (user_id),
    CONSTRAINT fk_product_reco_mail_subscriptions_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_product_reco_mail_subscriptions_basis CHECK (preferred_basis IN ('AUTO', 'POPULAR')),
    CONSTRAINT chk_product_reco_mail_subscriptions_source CHECK (consent_source IN ('MY_SURVEY', 'MYPAGE'))
) COMMENT='상품 추천 메일 수신 동의. 회원당 1건';

-- 보내는 모든 메일 한 통당 한 행. 본문 속 링크 토큰은 token=*** 로 가려 저장하고 90일이 지나면 지운다.
CREATE TABLE IF NOT EXISTS mail_send_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '메일 발송 기록 기본키',
    mail_kind VARCHAR(40) NOT NULL COMMENT '메일 종류. PRODUCT_RECOMMENDATION, NEWSLETTER, IDOLGLOW, UNSUBSCRIBE_CONFIRM, CONSENT_REMINDER, AUTH, PAYMENT, OTHER',
    recipient_email VARCHAR(255) NOT NULL COMMENT '수신 이메일 원문. 관리자 검색용이며 API 응답에서는 가림',
    subject VARCHAR(500) NOT NULL COMMENT '메일 제목. 500자 이내',
    html_body TEXT NULL COMMENT 'HTML 본문. 링크 토큰은 token=*** 로 가림. 인증 메일은 저장하지 않음',
    text_body TEXT NULL COMMENT '텍스트 본문. 링크 토큰은 token=*** 로 가림. 인증 메일은 저장하지 않음',
    status VARCHAR(20) NOT NULL COMMENT '발송 결과. SENT, FAILED, SKIPPED',
    error VARCHAR(500) NULL COMMENT '실패 원인. 500자 이내',
    dispatch_id BIGINT NULL COMMENT '구독 발송 이력 ID. 예약 발송에 속한 메일만 채움',
    sent_at DATETIME(6) NULL COMMENT '발송에 성공한 시각',
    created_at DATETIME(6) NOT NULL COMMENT '기록 시각. 보관 기간 기준',
    CONSTRAINT fk_mail_send_logs_dispatch
        FOREIGN KEY (dispatch_id) REFERENCES subscription_dispatch_histories (id) ON DELETE SET NULL,
    CONSTRAINT chk_mail_send_logs_kind CHECK (mail_kind IN (
        'PRODUCT_RECOMMENDATION', 'NEWSLETTER', 'IDOLGLOW', 'UNSUBSCRIBE_CONFIRM',
        'CONSENT_REMINDER', 'AUTH', 'PAYMENT', 'OTHER'
    )),
    CONSTRAINT chk_mail_send_logs_status CHECK (status IN ('SENT', 'FAILED', 'SKIPPED'))
) COMMENT='메일 발송 기록. 보내는 모든 메일 한 통당 1건. 90일 보관';

-- =============================================================================
-- 공연 메타 글로벌 식별자
-- -----
-- 목적
-- - 공급처 공연을 배치로 모아 같은 공연은 global_id 하나로 묶는다
-- 대상
-- - 마이에스큐엘 / event_master, event_source_ref, event_collect_log
-- 주의
-- - 제목만 같으면 확정하지 않는다. 기간이 겹치고 장소까지 같을 때만 CONFIRMED
-- - source, source_id 는 공급처 원본 한 건이다
-- 연관
-- - EventMetaCollectService, EventMetaCollectScheduler
-- =============================================================================

-- 대표 공연. 공급처 표기가 달라도 같은 공연이면 이 행을 같이 가리킨다.
CREATE TABLE IF NOT EXISTS event_master (
    id bigint auto_increment primary key,
    global_id varchar(36) not null comment '글로벌 공연 ID. UUID',
    title varchar(255) not null comment '대표 제목',
    normalized_title varchar(255) not null comment '매칭용 제목. 괄호·공백·기호를 뺀 값',
    start_date date null comment '대표 시작일',
    end_date date null comment '대표 종료일',
    venue varchar(255) null comment '대표 장소',
    normalized_venue varchar(255) null comment '매칭용 장소',
    status varchar(20) not null comment '대표 상태. ACTIVE(사용 중), MERGED(다른 대표 공연에 병합됨)',
    merged_into varchar(36) null comment '병합됐을 때 이어받은 글로벌 공연 ID. ACTIVE면 비움',
    meta_version bigint not null default 0 comment '메타 버전. 생성·수정·병합·번역 변경마다 1 증가, 소비자가 순서 역전을 버리는 기준',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_event_master_global_id unique (global_id)
) comment='공연 대표 식별자. 공급처가 달라도 같은 공연은 한 행';

-- 공급처 원본 한 건. 확정이 아니면 global_id를 비워 자동 병합하지 않는다.
CREATE TABLE IF NOT EXISTS event_source_ref (
    id bigint auto_increment primary key,
    source varchar(80) not null comment '공급처 코드. KOPIS_PBLPRFR, SEOUL_SJW_PERFORM 등',
    source_id varchar(80) not null comment '공급처 공연 ID',
    global_id varchar(36) null comment '확정(CONFIRMED)된 글로벌 공연 ID. CANDIDATE·CONFLICT는 사람이 승인하기 전까지 비움',
    match_status varchar(20) not null comment '매칭 상태. CONFIRMED, CANDIDATE, CONFLICT',
    match_score int not null comment '매칭 점수. 100이면 제목·기간·장소 일치',
    matched_at datetime(6) null comment '마지막으로 매칭한 시각',
    raw_hash varchar(64) not null comment '공급처 원본 해시. 바뀌면 다시 매칭',
    raw_payload text null comment '공급처에서 받은 원본 스냅샷',
    title varchar(255) not null comment '공급처 제목',
    start_date date null comment '공급처 시작일',
    end_date date null comment '공급처 종료일',
    venue varchar(255) null comment '공급처 장소',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_event_source_ref_source unique (source, source_id),
    constraint fk_event_source_ref_master
        foreign key (global_id) references event_master (global_id)
) comment='공급처 공연 원본과 글로벌 식별자 매칭';

-- 공급처별 수집 결과. 한 곳이 실패해도 다른 곳 저장은 남긴다.
CREATE TABLE IF NOT EXISTS event_collect_log (
    id bigint auto_increment primary key,
    source varchar(80) not null comment '공급처 코드',
    status varchar(20) not null comment '수집 상태. SUCCESS(정상), PARTIAL(일부 호출 실패로 일부만 수집), FAILED(실패)',
    item_count int not null comment '이번 수집에서 저장을 시도한 건수',
    error_message varchar(1000) null comment '실패 원인. 1000자 이내',
    collected_at datetime(6) not null comment '수집 시각',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각'
) comment='공연 공급처 수집 결과';

-- =============================================================================
-- 공연 언어별 제목·소개
-- -----
-- 목적
-- - 글로벌 공연에 공급처·운영자 번역을 언어별로 붙인다
-- 대상
-- - 마이에스큐엘 / event_translation
-- 주의
-- - MACHINE 행은 저장할 수 있으나 조회에서는 노출하지 않는다
-- - global_id, locale 은 언어당 한 행
-- 연관
-- - EventLocalizedTextService, TourEventTranslationCollector
-- =============================================================================

-- 공연 번역. 요청 언어가 없으면 영어, 그다음 한국어로 대체한다.
CREATE TABLE IF NOT EXISTS event_translation (
    id bigint auto_increment primary key,
    global_id varchar(36) not null comment '글로벌 공연 ID',
    locale varchar(8) not null comment '언어 코드. ko, en, ja, zh',
    title varchar(255) not null comment '해당 언어 제목',
    synopsis text null comment '해당 언어 소개. 없으면 비움',
    origin varchar(20) not null comment '출처. PROVIDER, MANUAL, MACHINE. MACHINE은 노출하지 않음',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막으로 번역을 바꾼 시각',
    constraint uk_event_translation_global_locale unique (global_id, locale),
    constraint fk_event_translation_master
        foreign key (global_id) references event_master (global_id)
) comment='공연 언어별 제목·소개';

-- =============================================================================
-- 공연 AI 제목 번역 실패 기록
-- -----
-- 목적
-- - AI 제목 번역이 검사에 걸리거나 응답이 없던 공연을 언어별로 남긴다
-- - 다음 실행에서 실패한 공연을 처음 시도하는 공연 뒤로 보낸다
-- 대상
-- - 마이에스큐엘 / event_translation_attempt
-- 주의
-- - global_id, locale 은 언어당 한 행
-- - 같은 공연·언어에 번역 행이 저장되면 출처와 상관없이 이 행을 지운다
-- 연관
-- - EventMachineTitleService, EventTranslationTxService
-- =============================================================================

-- 공연 AI 제목 번역 실패 기록. 실패할 때마다 횟수를 늘리고 마지막 실패를 덮어쓴다.
CREATE TABLE IF NOT EXISTS event_translation_attempt (
    id bigint auto_increment primary key,
    global_id varchar(36) not null comment '글로벌 공연 ID',
    locale varchar(8) not null comment '언어 코드. en, ja, zh',
    fail_count int not null comment '연속 실패 횟수. 번역 행이 저장되면 기록째 지운다',
    last_reason varchar(200) not null comment '마지막 실패 이유. 검사 코드를 쉼표로 이은 값, 응답이 없으면 NO_RESPONSE. 200자까지',
    last_failed_at timestamp(6) not null comment '마지막 실패 시각. 실패한 공연끼리 오래된 순서로 다시 시도한다',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막으로 바꾼 시각',
    constraint uk_event_translation_attempt_global_locale unique (global_id, locale),
    constraint fk_event_translation_attempt_master
        foreign key (global_id) references event_master (global_id)
) comment='공연 AI 제목 번역 실패 기록';

-- 운영 변경 한 건. 적용 시점에 이전 상태를 남기고 되돌리기에서 복구한다.
CREATE TABLE IF NOT EXISTS ops_change_request (
    id bigint auto_increment primary key,
    type varchar(80) not null comment '변경 종류. EVENT_MATCH_MERGE(원본을 글로벌 공연에 연결), EVENT_MASTER_MERGE(글로벌 공연끼리 병합) 등',
    target varchar(255) not null comment '변경 대상. 공연 병합은 공급처|공급처ID',
    payload text not null comment '요청 내용. JSON',
    requested_by varchar(80) not null comment '요청자. 사용자 ID 또는 에이전트 이름',
    requested_by_kind varchar(20) not null comment '요청자 종류. USER, AGENT',
    status varchar(20) not null comment '상태. REQUESTED, APPROVED, REJECTED, APPLIED, REVERTED',
    before_snapshot text null comment '적용 직전 상태. 되돌리기에서 복구',
    approved_by varchar(80) null comment '승인자 사용자 ID',
    applied_at datetime(6) null comment '적용 시각',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각'
) comment='운영 변경 요청. 승인 뒤에만 적용하고 되돌릴 수 있다';

-- =============================================================================
-- GLOW 지역사회 게시판, 콘텐츠 댓글, 최근 본 콘텐츠
-- -----
-- 목적
-- - 회원 게시글인 토크, 질문, 나의 여행 계획과 좋아요, 신고, 블라인드
-- - 모든 콘텐츠 화면이 함께 쓰는 댓글과 5단계까지의 답글
-- - 회원별 최근 본 콘텐츠
-- 대상
-- - 마이에스큐엘 / glow_community_posts, glow_community_likes, glow_community_reports, content_comments, user_content_views
-- 주의
-- - 게시글과 댓글은 deleted_at 으로만 지운다
-- - 공지사항 NOTICE 와 이벤트 EVENT 는 댓글과 최근 본 콘텐츠 대상이 아니다
-- 연관
-- - GlowCommunityPostCommandService, ContentCommentService, ContentViewService
-- =============================================================================

-- 지역사회 게시글. 좋아요, 댓글, 신고 수는 같은 트랜잭션에서 함께 바꾼다.
CREATE TABLE IF NOT EXISTS glow_community_posts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '작성 회원 users.id',
    tag VARCHAR(20) NOT NULL COMMENT '말머리. TALK 토크, QUESTION 질문, TRAVEL 나의 여행 계획',
    title VARCHAR(150) NOT NULL COMMENT '제목. 150자 이내',
    content_markdown TEXT NOT NULL COMMENT '마크다운 원문 본문',
    like_count BIGINT NOT NULL DEFAULT 0 COMMENT '좋아요 수',
    comment_count BIGINT NOT NULL DEFAULT 0 COMMENT '삭제되지 않은 댓글과 답글 수',
    report_count BIGINT NOT NULL DEFAULT 0 COMMENT '신고한 회원 수',
    last_reported_at DATETIME(6) NULL COMMENT '마지막 신고 시각',
    blinded TINYINT(1) NOT NULL DEFAULT 0 COMMENT '블라인드 여부. 작성자와 관리자만 볼 수 있음',
    blinded_at DATETIME(6) NULL COMMENT '블라인드 시각',
    blind_reason VARCHAR(100) NULL COMMENT '블라인드 사유. 자동 또는 관리자 입력',
    deleted_at DATETIME(6) NULL COMMENT '작성자가 삭제한 시각. 비어 있으면 게시 중',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT fk_glow_community_posts_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_glow_community_posts_tag CHECK (tag IN ('TALK', 'QUESTION', 'TRAVEL')),
    CONSTRAINT chk_glow_community_posts_counts CHECK (like_count >= 0 AND comment_count >= 0 AND report_count >= 0)
) COMMENT='GLOW 지역사회 게시글';

-- 게시글 좋아요. 회원은 글마다 한 번만 누른다.
CREATE TABLE IF NOT EXISTS glow_community_likes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    post_id BIGINT NOT NULL COMMENT 'glow_community_posts.id',
    user_id BIGINT NOT NULL COMMENT '누른 회원 users.id',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_glow_community_likes_post_user UNIQUE (post_id, user_id),
    CONSTRAINT fk_glow_community_likes_post FOREIGN KEY (post_id) REFERENCES glow_community_posts (id) ON DELETE CASCADE,
    CONSTRAINT fk_glow_community_likes_user FOREIGN KEY (user_id) REFERENCES users (id)
) COMMENT='GLOW 지역사회 게시글 좋아요. 회원당 글마다 1건';

-- 게시글 신고. 회원은 글마다 한 번만 신고하고 서로 다른 3명이면 자동 블라인드한다.
CREATE TABLE IF NOT EXISTS glow_community_reports (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    post_id BIGINT NOT NULL COMMENT 'glow_community_posts.id',
    user_id BIGINT NOT NULL COMMENT '신고 회원 users.id',
    reason VARCHAR(200) NULL COMMENT '신고 사유. 비워도 됨',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_glow_community_reports_post_user UNIQUE (post_id, user_id),
    CONSTRAINT fk_glow_community_reports_post FOREIGN KEY (post_id) REFERENCES glow_community_posts (id) ON DELETE CASCADE,
    CONSTRAINT fk_glow_community_reports_user FOREIGN KEY (user_id) REFERENCES users (id)
) COMMENT='GLOW 지역사회 게시글 신고. 회원당 글마다 1건';

-- 콘텐츠 댓글과 답글. 최상위 댓글은 parent_id, root_id 가 비어 있고 depth 1 이다.
CREATE TABLE IF NOT EXISTS content_comments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '작성 회원 users.id',
    target_type VARCHAR(40) NOT NULL COMMENT '대상 유형. NOTICE, EVENT 는 받지 않음',
    target_key VARCHAR(200) NOT NULL COMMENT '대상 키. 게시글이면 게시글 ID',
    target_title VARCHAR(300) NOT NULL COMMENT '작성 시점의 대상 제목',
    target_path VARCHAR(500) NULL COMMENT '대상 화면 경로. / 로 시작하고 /admin 은 받지 않음',
    content_markdown TEXT NOT NULL COMMENT '마크다운 본문. 5000자 이내, 이미지는 URL 로 참조',
    parent_id BIGINT NULL COMMENT '부모 댓글 ID. 최상위면 비움',
    root_id BIGINT NULL COMMENT '최상위 댓글 ID. 최상위면 비움',
    depth INT NOT NULL DEFAULT 1 COMMENT '깊이. 최상위 1, 최대 5',
    deleted_at DATETIME(6) NULL COMMENT '삭제 시각. 답글이 있으면 자리만 남김',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT fk_content_comments_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_content_comments_parent FOREIGN KEY (parent_id) REFERENCES content_comments (id),
    CONSTRAINT fk_content_comments_root FOREIGN KEY (root_id) REFERENCES content_comments (id),
    CONSTRAINT chk_content_comments_depth CHECK (depth BETWEEN 1 AND 5),
    CONSTRAINT chk_content_comments_target_type CHECK (target_type IN (
        'ARTICLE', 'PRODUCT', 'GLOW', 'GLOW_COMMUNITY_POST', 'EVENT_INFO', 'ARCHIVE',
        'SUBWAY', 'AIRPORT_CROWD', 'EXCHANGE_RATE', 'GLOW_WEATHER', 'GLOW_MAP', 'OTHER'
    ))
) COMMENT='콘텐츠 공용 댓글과 답글. 회원의 나의 리뷰로 모아 보여 줌';

-- 최근 본 콘텐츠. 회원과 콘텐츠 조합당 한 행이고 회원당 최근 200개만 남긴다.
CREATE TABLE IF NOT EXISTS user_content_views (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '회원 users.id',
    content_type VARCHAR(40) NOT NULL COMMENT '콘텐츠 유형. NOTICE, EVENT 는 받지 않음',
    content_key VARCHAR(200) NOT NULL COMMENT '콘텐츠 키',
    title VARCHAR(300) NOT NULL COMMENT '콘텐츠 제목. 비어 오면 경로',
    path VARCHAR(500) NOT NULL COMMENT '화면 경로. / 로 시작하고 /admin 은 받지 않음',
    image_url VARCHAR(500) NULL COMMENT '대표 이미지 주소. http(s) 주소나 / 로 시작하는 경로',
    viewed_at DATETIME(6) NOT NULL COMMENT '마지막으로 본 시각',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_user_content_views_user_content UNIQUE (user_id, content_type, content_key),
    CONSTRAINT fk_user_content_views_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_user_content_views_content_type CHECK (content_type IN (
        'ARTICLE', 'PRODUCT', 'GLOW', 'GLOW_COMMUNITY_POST', 'EVENT_INFO', 'ARCHIVE',
        'SUBWAY', 'AIRPORT_CROWD', 'EXCHANGE_RATE', 'GLOW_WEATHER', 'GLOW_MAP', 'OTHER'
    ))
) COMMENT='회원별 최근 본 콘텐츠. 회원당 최근 200건';

-- =============================================================================
-- 콘텐츠 공용 좋아요
-- -----
-- 목적
-- - 트렌드 기사, 행사, 상품 리뷰, 댓글에 회원별 좋아요 한 번
-- 대상
-- - 마이에스큐엘 / content_likes
-- 주의
-- - 지역사회 게시글 좋아요는 glow_community_likes 를 그대로 쓴다
-- - target_key 는 최근 본 콘텐츠와 같은 키다. 트렌드 기사는 호슬러그/기사슬러그, 행사는 공급처:콘텐츠ID
-- 연관
-- - ContentLikeService, GlowFeedQueryService, IdolGlowArticleRankingService
-- =============================================================================

-- 콘텐츠 좋아요. 회원과 콘텐츠 조합당 한 행.
CREATE TABLE IF NOT EXISTS content_likes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '누른 회원 users.id',
    target_type VARCHAR(40) NOT NULL COMMENT '대상 유형. ARTICLE, EVENT_INFO, PRODUCT_REVIEW, CONTENT_COMMENT',
    target_key VARCHAR(200) NOT NULL COMMENT '대상 키. 트렌드 기사는 호슬러그/기사슬러그, 행사는 공급처:콘텐츠ID, 그 밖은 ID',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_content_likes_user_target UNIQUE (user_id, target_type, target_key),
    CONSTRAINT fk_content_likes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_content_likes_target_type CHECK (target_type IN (
        'ARTICLE', 'EVENT_INFO', 'PRODUCT_REVIEW', 'CONTENT_COMMENT', 'GLOW_COMMUNITY_POST'
    )),
    INDEX idx_content_likes_target (target_type, target_key)
) COMMENT='콘텐츠 공용 좋아요. 회원당 콘텐츠마다 1건';

-- =============================================================================
-- 콘텐츠 번역
-- -----
-- 목적
-- - 공지·이벤트·상품·기사·지역사회 게시글·댓글을 화면 언어 en, ja, zh 로 번역해 보관한다
-- - AI 번역은 기계 검사와 검수를 거친 것만 화면에 보인다
-- 대상
-- - 마이에스큐엘 / content_translation, translation_glossary_term, translation_report
-- 주의
-- - AI가 꺼져 있으면 번역은 PENDING 으로 쌓이고, 켜면 밀린 것부터 처리한다
-- - 원문이 바뀌면 source_hash 가 달라져 다시 PENDING 이 된다
-- 연관
-- - TranslationWorkerService, TranslationQueryService, TranslationAdminService
-- =============================================================================

-- 콘텐츠 한 건의 언어별 번역. 콘텐츠·언어 조합당 한 행.
CREATE TABLE IF NOT EXISTS content_translation (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    content_type VARCHAR(40) NOT NULL COMMENT '콘텐츠 유형. NOTICE, EVENT, PRODUCT, ARTICLE, GUIDE_PLACE, ARCHIVE_COURSE, GLOW_COMMUNITY_POST, CONTENT_COMMENT, PRODUCT_REVIEW, COUPON',
    content_key VARCHAR(120) NOT NULL COMMENT '콘텐츠 키. 공지·이벤트는 문서 UUID, 트렌드 기사는 호슬러그/기사슬러그, 그 밖은 ID',
    locale VARCHAR(8) NOT NULL COMMENT '번역 언어. en, ja, zh',
    source_hash VARCHAR(64) NOT NULL COMMENT '번역할 때 쓴 원문 해시. 원문이 바뀌면 다시 번역',
    status VARCHAR(20) NOT NULL COMMENT '번역 상태. PENDING, VISIBLE, REVIEW, FAILED, SKIPPED',
    priority INT NOT NULL DEFAULT 0 COMMENT '처리 우선순위. 사용자가 보는 중이면 높다',
    fields_json TEXT NULL COMMENT '번역된 항목 JSON',
    origin VARCHAR(20) NULL COMMENT '번역 출처. MACHINE, MANUAL',
    model VARCHAR(80) NULL COMMENT '번역에 쓴 AI 공급자',
    prompt_version VARCHAR(20) NULL COMMENT '번역 지시문 버전',
    check_notes VARCHAR(1000) NULL COMMENT '검사에서 걸린 규칙 목록',
    attempts INT NOT NULL DEFAULT 0 COMMENT '실패한 번역 시도 수',
    next_attempt_at DATETIME(6) NULL COMMENT '다음 재시도 시각',
    report_count INT NOT NULL DEFAULT 0 COMMENT '번역 오류 신고 수',
    translated_at DATETIME(6) NULL COMMENT '번역한 시각',
    reviewed_by BIGINT NULL COMMENT '승인하거나 고친 관리자 users.id',
    reviewed_at DATETIME(6) NULL COMMENT '승인하거나 고친 시각',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_content_translation_target UNIQUE (content_type, content_key, locale),
    CONSTRAINT chk_content_translation_status CHECK (status IN ('PENDING', 'VISIBLE', 'REVIEW', 'FAILED', 'SKIPPED')),
    CONSTRAINT chk_content_translation_locale CHECK (locale IN ('en', 'ja', 'zh')),
    INDEX idx_content_translation_due (status, next_attempt_at)
) COMMENT='콘텐츠 언어별 번역. 검사와 검수를 거친 것만 화면에 보인다';

-- 번역 용어집. 고정 번역어 FIXED 와 번역 금지어 KEEP.
CREATE TABLE IF NOT EXISTS translation_glossary_term (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source_term VARCHAR(100) NOT NULL COMMENT '원문 용어',
    locale VARCHAR(8) NOT NULL COMMENT '적용 언어. KEEP 은 *',
    target_term VARCHAR(200) NULL COMMENT '고정 번역어. KEEP 이면 비움',
    mode VARCHAR(10) NOT NULL COMMENT '용어 방식. FIXED, KEEP',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_translation_glossary_term UNIQUE (source_term, locale),
    CONSTRAINT chk_translation_glossary_term_mode CHECK (mode IN ('FIXED', 'KEEP'))
) COMMENT='번역 용어집. 고유명사를 정해진 대로 번역한다';

-- 번역 오류 신고. 회원당 번역마다 한 번.
CREATE TABLE IF NOT EXISTS translation_report (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    translation_id BIGINT NOT NULL COMMENT '신고한 번역 content_translation.id',
    user_id BIGINT NOT NULL COMMENT '신고한 회원 users.id',
    created_at DATETIME(6) NOT NULL COMMENT '생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '수정 시각',
    CONSTRAINT uk_translation_report_user UNIQUE (translation_id, user_id),
    CONSTRAINT fk_translation_report_translation FOREIGN KEY (translation_id) REFERENCES content_translation (id),
    CONSTRAINT fk_translation_report_user FOREIGN KEY (user_id) REFERENCES users (id)
) COMMENT='번역 오류 신고. 쌓이면 번역을 숨기고 검수 대기로 돌린다';

-- =============================================================================
-- 대외 파트너 메타 API
-- -----
-- 목적
-- - 여행사·숙소 같은 파트너가 키로 공연 메타 변경분을 가져간다
-- 대상
-- - 마이에스큐엘 / partner_client, partner_call_log
-- 주의
-- - 키 원문은 저장하지 않는다. SHA-256 해시만 남기고 원문은 발급 응답에서 한 번만 보여 준다
-- - 호출 제한은 서버 메모리에서 센다. 서버가 여러 대면 대수만큼 느슨해진다
-- 연관
-- - PartnerAccessService, PartnerEventFeedService, PartnerAdminService
-- =============================================================================

-- 파트너 한 곳. 키, 계약 언어, 분당 호출 한도를 가진다.
CREATE TABLE IF NOT EXISTS partner_client (
    id bigint auto_increment primary key,
    name varchar(100) not null comment '파트너 이름',
    key_hash varchar(64) not null comment '파트너 키 SHA-256 해시. 원문은 저장하지 않음',
    locales varchar(100) not null comment '계약 언어. 쉼표로 구분, 예: en,ja',
    rate_limit_per_minute int not null comment '분당 호출 한도',
    enabled boolean not null comment '사용 여부. false면 403',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_partner_client_key_hash unique (key_hash)
) comment='대외 파트너. 키로 공연 메타 API를 호출한다';

-- 파트너 호출 한 건. 누가 언제 무엇을 몇 건 받았는지 남긴다.
CREATE TABLE IF NOT EXISTS partner_call_log (
    id bigint auto_increment primary key,
    partner_id bigint not null comment '호출한 파트너 ID',
    path varchar(200) not null comment '호출 경로',
    status int not null comment '응답 상태 코드. 200, 400, 403, 429 등',
    item_count int not null comment '응답에 담은 공연 수',
    called_at datetime(6) not null comment '호출 시각',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint fk_partner_call_log_partner
        foreign key (partner_id) references partner_client (id)
) comment='파트너 호출 기록';

-- =============================================================================
-- 공연 메타 변경 이벤트 공급 - Outbox → Kafka → 소비자
-- -----
-- 목적
-- - 공연 메타가 바뀌면 같은 트랜잭션에서 outbox 행을 남기고, 중계가 Kafka 토픽 event-meta.changed 로 보낸다
-- - 소비자: 검색·파트너용 읽기 모델 event_meta_projection, 관심 공연 알림 event_interest
-- 대상
-- - 마이에스큐엘 / event_outbox, consumed_event, event_meta_projection, event_interest, event_meta_dead_letter
-- 주의
-- - 키는 global_id 라서 같은 공연 이벤트는 순서대로 간다
-- - 소비자는 consumed_event 로 같은 이벤트를 한 번만 반영하고, meta_version 이 낮은 이벤트는 버린다
-- 연관
-- - EventMetaOutboxRecorder, EventOutboxRelay, EventMetaProjectionService, EventInterestAlertService
-- =============================================================================

-- 보낼 공연 메타 변경. 공연을 바꾼 트랜잭션 안에서 같이 저장한다.
CREATE TABLE IF NOT EXISTS event_outbox (
    id bigint auto_increment primary key,
    event_id varchar(36) not null comment '이벤트 ID. UUID, 소비자 중복 판정 기준',
    aggregate_id varchar(36) not null comment '글로벌 공연 ID. Kafka 메시지 키',
    event_type varchar(40) not null comment '변경 종류. CREATED, UPDATED, MERGED, RESTORED, TRANSLATION_CHANGED',
    meta_version bigint not null comment '이 변경 뒤의 공연 메타 버전',
    payload text not null comment '보낼 메시지 JSON. 바뀐 필드와 공연 스냅샷 포함',
    schema_version int not null comment '메시지 형식 버전',
    sent_at datetime(6) null comment 'Kafka로 보낸 시각. 비어 있으면 아직 안 보냄',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_event_outbox_event_id unique (event_id)
) comment='보낼 공연 메타 변경 이벤트. 공연을 바꾼 트랜잭션에서 같이 저장';

-- 소비자가 처리한 이벤트. 같은 이벤트를 두 번 받아도 한 번만 반영한다.
CREATE TABLE IF NOT EXISTS consumed_event (
    id bigint auto_increment primary key,
    consumer_name varchar(80) not null comment '소비자 이름. event-meta-projection, event-meta-interest-alert',
    event_id varchar(36) not null comment '처리한 이벤트 ID',
    processed_at datetime(6) not null comment '처리 시각',
    result varchar(20) null comment '처리 결과. APPLIED, STALE, IGNORED',
    constraint uk_consumed_event_consumer_event unique (consumer_name, event_id)
) comment='소비자별로 처리한 이벤트. 같은 이벤트를 한 번만 반영';

-- 검색·파트너용 공연 메타 읽기 모델. Kafka 소비자가 최신 meta_version 으로만 갱신한다.
CREATE TABLE IF NOT EXISTS event_meta_projection (
    global_id varchar(36) primary key comment '글로벌 공연 ID',
    meta_version bigint not null comment '반영한 메타 버전. 이보다 낮은 이벤트는 버림',
    status varchar(20) not null comment '공연 상태. ACTIVE, MERGED',
    merged_into varchar(36) null comment '병합됐을 때 이어받은 글로벌 공연 ID',
    title varchar(255) not null comment '대표 제목',
    start_date date null comment '시작일',
    end_date date null comment '종료일',
    venue varchar(255) null comment '장소',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각'
) comment='검색·파트너용 공연 메타 읽기 모델. Kafka 소비자가 갱신';

-- 파트너 공연 조회를 어느 표에서 읽는지 적는다. 행이 없으면 원본 표에서 읽는다
CREATE TABLE IF NOT EXISTS event_read_route (
    scope VARCHAR(20) NOT NULL PRIMARY KEY COMMENT '읽기 경로를 바꾸는 범위. PARTNER_FEED 파트너 공연 조회',
    source VARCHAR(20) NOT NULL COMMENT '읽는 곳. ORIGINAL 원본 표, PROJECTION 조회용 표',
    version BIGINT NOT NULL COMMENT '바뀐 횟수. 감사 기록의 전환과 복귀 건수와 같음',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '마지막으로 바뀐 시각',
    CONSTRAINT chk_event_read_route_scope CHECK (scope IN ('PARTNER_FEED')),
    CONSTRAINT chk_event_read_route_source CHECK (source IN ('ORIGINAL', 'PROJECTION'))
) COMMENT='파트너 공연 조회를 읽는 곳. 관리자가 전환하고 복귀함';

-- 사용자가 관심 등록한 공연. 일정·장소·상태가 바뀌면 알림을 보낸다.
CREATE TABLE IF NOT EXISTS event_interest (
    id bigint auto_increment primary key,
    user_id bigint not null comment '사용자 ID',
    global_id varchar(36) not null comment '관심 등록한 글로벌 공연 ID',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_event_interest_user_global unique (user_id, global_id),
    constraint fk_event_interest_user foreign key (user_id) references users (id),
    constraint fk_event_interest_master foreign key (global_id) references event_master (global_id)
) comment='사용자가 관심 등록한 공연';

-- 소비자가 3번 연속 실패해 실패 토픽으로 간 이벤트. 관리 API로 다시 처리한다.
CREATE TABLE IF NOT EXISTS event_meta_dead_letter (
    id bigint auto_increment primary key,
    consumer_name varchar(80) not null comment '실패한 소비자 이름. event-meta-projection, event-meta-interest-alert',
    event_id varchar(80) not null comment '이벤트 ID. 메시지를 읽지 못하면 unreadable-파티션-오프셋',
    payload text not null comment '실패한 메시지 JSON 원문',
    error_type varchar(255) null comment '마지막 실패 예외 종류',
    failed_at datetime(6) not null comment '실패 목록에 남긴 시각',
    reprocessed_at datetime(6) null comment '관리 API로 다시 처리한 시각. 비어 있으면 아직 안 함',
    created_at timestamp not null default current_timestamp comment '생성 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막 수정 시각',
    constraint uk_event_meta_dead_letter_consumer_event unique (consumer_name, event_id)
) comment='Kafka 소비자가 3번 연속 실패한 공연 메타 이벤트';

-- =============================================================================
-- 공연 외부 ID: 국제 표준 ID 붙이기
-- -----
-- 목적
-- - 영화에 TMDB, IMDB 번호가 있듯이 공연에도 세계에서 함께 쓰는 번호가 있다. 위키데이터 번호가 그 예다
-- - 대표 공연에 이런 국제 표준 번호를 붙여 두면, 파트너가 자기가 아는 번호로 우리 공연을 찾을 수 있다
-- - KOPIS 같은 공급처 번호는 이미 공급처 원본 표에 있으므로 여기에 다시 적지 않는다. 이 표에는 관리자가 직접 붙이는 번호만 적는다
-- 대상
-- - 마이에스큐엘 / event_external_id 표
-- 주의
-- - 같은 체계의 같은 번호는 공연 하나에만 붙을 수 있다
-- - 공연을 합치면 이 번호도 남는 공연으로 옮기고, 합친 것을 되돌리면 원래 공연으로 돌려놓는다
-- 연관
-- - EventExternalId, EventExternalIdService, EventMasterMergeHandler, AdminEventExternalIdController
-- =============================================================================
CREATE TABLE IF NOT EXISTS event_external_id (
    id bigint auto_increment primary key,
    global_id varchar(36) not null comment '번호를 붙인 대표 공연',
    scheme varchar(20) not null comment '번호 체계. 지금은 WIKIDATA만 직접 붙인다',
    external_id varchar(80) not null comment '그 체계에서 쓰는 번호. 위키데이터는 Q로 시작한다',
    created_at timestamp not null default current_timestamp comment '붙인 시각',
    updated_at timestamp not null default current_timestamp on update current_timestamp comment '마지막으로 바뀐 시각',
    constraint uk_event_external_id_scheme_value unique (scheme, external_id),
    constraint fk_event_external_id_master foreign key (global_id) references event_master (global_id)
) comment='대표 공연에 관리자가 붙인 국제 표준 번호';

-- =============================================================================
-- 공연 회차: 대표 공연 아래에 날짜와 시각 단위 회차를 둔다
-- -----
-- 목적
-- - 지금까지 공연은 시작일과 종료일만 있었다. 같은 공연이라도 12월 2일 저녁 8시 공연과 12월 3일 오후 3시 공연은 다른 회차다
-- - KOPIS 상세 정보의 공연 시간 안내 문장을 읽어, 오늘부터 90일 안의 회차를 한 줄씩 적는다
-- - 대표 공연, 공급처 원본, 회차 순서로 묶인다. 회차는 공급처 원본에 매달리므로 공연을 합치거나 되돌려도 회차를 따로 옮길 필요가 없다
-- 대상
-- - 마이에스큐엘 / event_session 표, event_source_ref 표의 칸 3개
-- 주의
-- - 회차가 없어지면 지우지 않고 취소로 바꾼다. 파트너가 취소된 것을 알 수 있게 하려는 것이다
-- - 같은 원본의 같은 시각 회차는 한 줄만 있을 수 있다
-- - 지난 회차는 건드리지 않는다
-- 연관
-- - EventSession, EventSchedule, EventSessionTxService, EventSessionSyncService, EventSessionQueryService
-- =============================================================================
CREATE TABLE IF NOT EXISTS event_session (
    id bigint auto_increment primary key,
    source_ref_id bigint not null comment '회차가 매달린 공급처 원본',
    starts_at timestamp(6) not null comment '회차 시작 시각. 세계 표준시로 저장한다',
    status varchar(20) not null default 'SCHEDULED' comment '회차 상태. SCHEDULED는 예정, CANCELLED는 취소',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    constraint uk_event_session_ref_starts unique (source_ref_id, starts_at),
    constraint fk_event_session_source_ref foreign key (source_ref_id) references event_source_ref (id),
    constraint ck_event_session_status check (status in ('SCHEDULED', 'CANCELLED'))
) comment='대표 공연 아래 날짜와 시각 단위 회차';

-- =============================================================================
-- 사이트 방문 기록: 방문자와 하루 방문
-- -----
-- 목적
-- - 마이페이지 대시보드에서 오늘 방문자, 신규 방문자, 최근 7일 추이, 회원의 방문한 날 수를 센다
-- - 로그인하지 않은 방문자도 서버가 준 무작위 식별값 쿠키 ig_vid 로 하루 한 번만 센다
-- 대상
-- - 마이에스큐엘 / site_visitors, site_daily_visits
-- 주의
-- - 같은 방문자의 같은 서울 날짜는 한 줄만 있다
-- - IP 는 그날 첫 요청 값만 남기고 90일 뒤 줄과 함께 지운다
-- - 365일 동안 오지 않은 방문자는 지운다
-- 연관
-- - SiteVisitor, SiteDailyVisit, SiteVisitService, SiteVisitTxService, SiteVisitQueryService
-- =============================================================================
CREATE TABLE IF NOT EXISTS site_visitors (
    visitor_id varchar(36) primary key comment '방문자 식별값. 쿠키 ig_vid 에 담은 소문자 UUID 36자. 사람을 알아보는 정보와 이어지지 않는다',
    first_visit_date date not null comment '처음 방문한 서울 날짜. 바꾸지 않는다. 신규 방문자 판단에 쓴다',
    last_visit_date date not null comment '마지막으로 방문한 서울 날짜. 365일 지나면 이 줄을 지운다',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    index idx_site_visitors_first_visit (first_visit_date),
    index idx_site_visitors_last_visit (last_visit_date)
) comment='사이트 방문자. 서버가 준 무작위 식별값 하나가 한 줄이다';

CREATE TABLE IF NOT EXISTS site_daily_visits (
    id bigint auto_increment primary key,
    visitor_id varchar(36) not null comment '방문자 식별값',
    visit_date date not null comment '방문한 서울 날짜',
    user_id bigint null comment '그날 로그인 상태로 들어온 회원 번호. 처음 채운 값은 바꾸지 않는다. 비로그인 방문이면 비어 있다',
    ip_address varchar(45) null comment '그날 처음 들어온 요청의 IP. 믿는 프록시가 넘긴 값만 따른다. IPv6 까지 45자',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    constraint uk_site_daily_visits_visitor_date unique (visitor_id, visit_date),
    index idx_site_daily_visits_date (visit_date),
    index idx_site_daily_visits_user_date (user_id, visit_date)
) comment='하루 방문. 방문자 하나의 서울 날짜 하루가 한 줄이다. 90일 지나면 지운다';

-- =============================================================================
-- 서버 점검 기록: 5분마다 남기는 서버 상태
-- -----
-- 목적
-- - 마이페이지 대시보드의 응답시간 추이, 가용성, 성공률을 보여 준다
-- 대상
-- - 마이에스큐엘 / server_metric_snapshots
-- 주의
-- - 여러 서버 가운데 한 대만 5분마다 한 줄을 남긴다
-- - 7일이 지난 줄은 지운다
-- - HTTP 응답 수는 그 서버가 직전 점검 뒤 받은 응답 수다
-- 연관
-- - ServerMetricSnapshot, DashboardScheduler, ServerMetricRecorder, ServerMetricQueryService
-- =============================================================================
CREATE TABLE IF NOT EXISTS server_metric_snapshots (
    id bigint auto_increment primary key,
    measured_at datetime(6) not null comment '점검한 시각',
    overall_status varchar(20) not null comment '전체 상태. UP, DEGRADED, DOWN',
    db_status varchar(20) not null comment '데이터베이스 상태. UP, DOWN',
    db_response_ms bigint null comment '데이터베이스 연결 확인에 걸린 밀리초',
    minio_status varchar(20) not null comment 'MinIO 상태. UP, DOWN, NOT_CONFIGURED',
    minio_response_ms bigint null comment 'MinIO 버킷 확인에 걸린 밀리초. 설정이 없으면 비어 있다',
    http_request_count bigint not null default 0 comment '직전 점검 뒤 이 서버가 보낸 HTTP 응답 수',
    http_error_count bigint not null default 0 comment '그 가운데 상태 코드 500 이상 응답 수',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    index idx_server_metric_snapshots_measured (measured_at)
) comment='5분마다 남기는 서버 점검 기록. 7일 지나면 지운다';

-- =============================================================================
-- 목적
-- - 예약 판매 화면의 응모 행사를 저장한다
-- 대상
-- - 마이에스큐엘 / lucky_draws, lucky_draw_entries, lucky_draw_tickets, lucky_draw_winners, lucky_draw_admin_locks
-- 주의
-- - 시각은 Asia/Seoul 값으로 저장한다
-- - 응모는 같은 추첨, 같은 회원, 같은 날에 한 줄만 남는다
-- - 응모권과 당첨자는 추첨할 때 한 번만 만든다
-- 연관
-- - LuckyDraw, LuckyDrawEntry, LuckyDrawTicket, LuckyDrawWinner, LuckyDrawRunTxService
-- =============================================================================
CREATE TABLE IF NOT EXISTS lucky_draws (
    id bigint auto_increment primary key,
    title varchar(100) not null comment '행사 제목. 1~100자',
    prize_name varchar(100) not null comment '경품 이름. 1~100자',
    prize_description varchar(1000) not null comment '경품 설명. 1~1000자',
    winner_count int not null comment '당첨자 수. 1~10',
    entry_starts_at datetime(6) not null comment '응모 시작 시각 Asia/Seoul, 이 시각을 포함한다',
    entry_ends_at datetime(6) not null comment '응모 종료 시각 Asia/Seoul, 이 시각은 포함하지 않는다',
    draw_at datetime(6) not null comment '추첨 시각 Asia/Seoul. 응모 종료와 같거나 뒤',
    draw_seed bigint null comment '추첨에 쓴 난수 씨앗. 같은 씨앗과 응모권으로 결과를 다시 계산할 수 있다',
    drawn_at datetime(6) null comment '추첨을 마친 시각. 비어 있으면 아직 추첨 전',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    constraint chk_lucky_draws_shape check (winner_count between 1 and 10
        and entry_starts_at < entry_ends_at
        and entry_ends_at <= draw_at
        and ((draw_seed is null and drawn_at is null) or (draw_seed is not null and drawn_at is not null))),
    index idx_lucky_draws_pending (drawn_at, draw_at),
    index idx_lucky_draws_period (entry_starts_at, entry_ends_at)
) comment='예약 판매 화면의 응모 행사. 정한 시각에 서버가 자동으로 추첨한다';

CREATE TABLE IF NOT EXISTS lucky_draw_entries (
    id bigint auto_increment primary key,
    lucky_draw_id bigint not null comment 'lucky_draws.id',
    user_id bigint not null comment '응모한 회원 users.id',
    entry_date date not null comment '응모한 날짜 Asia/Seoul',
    entered_at datetime(6) not null comment '응모한 시각 Asia/Seoul',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    constraint uk_lucky_draw_entry_daily unique (lucky_draw_id, user_id, entry_date),
    constraint fk_lucky_draw_entries_draw foreign key (lucky_draw_id) references lucky_draws (id)
) comment='회원의 하루 한 번 응모 기록';

CREATE TABLE IF NOT EXISTS lucky_draw_tickets (
    id bigint auto_increment primary key,
    lucky_draw_id bigint not null comment 'lucky_draws.id',
    user_id bigint not null comment '회원 users.id',
    entry_count int not null comment '응모 수',
    purchase_count int not null comment '응모 기간에 결제를 마친 이벤트 상품 예약 수',
    tickets bigint not null comment '응모권. 응모 수 + 가산 결제 수 × 10',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    constraint uk_lucky_draw_ticket unique (lucky_draw_id, user_id),
    constraint chk_lucky_draw_tickets_non_negative check (entry_count >= 0 and purchase_count >= 0 and tickets >= 0),
    constraint fk_lucky_draw_tickets_draw foreign key (lucky_draw_id) references lucky_draws (id)
) comment='추첨 순간의 회원별 응모권. 결과를 다시 계산할 때 쓴다';

CREATE TABLE IF NOT EXISTS lucky_draw_winners (
    id bigint auto_increment primary key,
    lucky_draw_id bigint not null comment 'lucky_draws.id',
    user_id bigint not null comment '당첨 회원 users.id',
    winner_order int not null comment '뽑힌 순서. 1부터',
    created_at timestamp(6) not null default current_timestamp(6) comment '처음 적은 시각',
    updated_at timestamp(6) not null default current_timestamp(6) on update current_timestamp(6) comment '마지막으로 바뀐 시각',
    constraint uk_lucky_draw_winner unique (lucky_draw_id, user_id),
    constraint uk_lucky_draw_winner_order unique (lucky_draw_id, winner_order),
    constraint fk_lucky_draw_winners_draw foreign key (lucky_draw_id) references lucky_draws (id)
) comment='추첨 당첨자';

-- 관리자가 추첨을 등록하거나 고칠 때 잠그는 한 줄짜리 표다
-- 응모 기간 겹침 검사를 한 번에 하나씩만 하게 한다
CREATE TABLE IF NOT EXISTS lucky_draw_admin_locks (
    id bigint not null primary key comment '잠금 행 번호. 항상 1'
) comment='응모 추첨 관리자 등록·수정 잠금';

-- =============================================================================
-- 글로우패스 이용권 변경 기록
-- -----
-- 목적
-- - 구독 중 이용권 기간을 바로 바꿀 때 계산한 차액과 결과를 남긴다
-- - 같은 회차에서 같은 기간으로의 변경이 두 번 결제되지 않게 한다
-- 대상
-- - 마이에스큐엘 / toss_billing_plan_changes
-- 연관
-- - BillingPlanChangeService, BillingPlanChangeTxService
-- =============================================================================

CREATE TABLE IF NOT EXISTS toss_billing_plan_changes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '이용권 변경 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디',
    subscription_id BIGINT NOT NULL COMMENT '바꾼 구독 아이디 외래키',
    from_cycle_months INT NOT NULL COMMENT '바꾸기 전 이용 기간 개월 수',
    to_cycle_months INT NOT NULL COMMENT '바꾼 뒤 이용 기간 개월 수. 3, 6, 12',
    period_end_at DATETIME(6) NOT NULL COMMENT '바꾸기 전 다음 결제일. 같은 회차의 중복 변경을 막는 기준',
    period_days INT NOT NULL COMMENT '바꾸기 전 회차의 전체 일수. 한국 시각 날짜 기준',
    remaining_days INT NOT NULL COMMENT '바꾸는 날을 뺀 남은 일수',
    remaining_value BIGINT NOT NULL COMMENT '현재 회차 이용권 금액 중 남은 값. 원 단위, 원 아래 버림',
    new_amount BIGINT NOT NULL COMMENT '새 이용권 금액. 원 단위',
    credit_used BIGINT NOT NULL DEFAULT 0 COMMENT '상향 변경에서 먼저 쓴 적립금',
    credit_added BIGINT NOT NULL DEFAULT 0 COMMENT '하향 변경에서 새로 쌓은 적립금',
    card_amount BIGINT NOT NULL DEFAULT 0 COMMENT '카드로 결제한 정산 금액. 100원 미만이면 0',
    charge_id BIGINT NULL COMMENT '카드 결제 회차 아이디. 카드 결제가 없으면 비움',
    status VARCHAR(30) NOT NULL COMMENT '변경 상태. PENDING 결제 결과 대기, DONE 완료, FAILED 결제 실패로 변경 안 함',
    created_at DATETIME(6) NOT NULL COMMENT '변경 요청 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT fk_toss_billing_plan_changes_subscription
        FOREIGN KEY (subscription_id) REFERENCES toss_billing_subscriptions (id),
    CONSTRAINT fk_toss_billing_plan_changes_charge
        FOREIGN KEY (charge_id) REFERENCES toss_billing_charges (id)
) COMMENT='글로우패스 이용권 즉시 변경 기록. 차액 계산 값과 카드 결제·적립 결과를 남김';

-- =============================================================================
-- 설문 추천 자동 담기
-- 목적
-- - 회원이 고른 추천 상품 슬롯이 회원 오픈되면 결제 10분 전에 알리고 기본 카드로 자동 예약한다
-- 대상
-- - 마이에스큐엘 / survey_auto_pick_settings, survey_auto_pick_products, survey_auto_pick_candidates
-- 연관
-- - SurveyAutoPickService, SurveyAutoPickScheduler
-- =============================================================================

CREATE TABLE IF NOT EXISTS survey_auto_pick_settings (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '자동 담기 설정 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디. 회원당 한 줄',
    enabled BOOLEAN NOT NULL DEFAULT FALSE COMMENT '자동 담기 켜짐 여부',
    max_price DECIMAL(15, 2) NOT NULL COMMENT '자동 예약 예산 상한 원 단위. 회원 가격이 이 값 이하일 때만 결제',
    created_at DATETIME(6) NOT NULL COMMENT '설정 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '설정 수정 시각'
) COMMENT='설문 추천 자동 담기 회원 설정';

CREATE TABLE IF NOT EXISTS survey_auto_pick_products (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '자동 담기 대상 상품 기본키',
    setting_id BIGINT NOT NULL COMMENT '자동 담기 설정 아이디 외래키',
    product_id BIGINT NOT NULL COMMENT '대상 상품 아이디 외래키. 설정당 1개 이상 10개 이하',
    CONSTRAINT fk_survey_auto_pick_products_setting
        FOREIGN KEY (setting_id) REFERENCES survey_auto_pick_settings (id) ON DELETE CASCADE,
    CONSTRAINT fk_survey_auto_pick_products_product
        FOREIGN KEY (product_id) REFERENCES products (id)
) COMMENT='자동 담기 대상 추천 상품';

CREATE TABLE IF NOT EXISTS survey_auto_pick_candidates (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '자동 담기 후보 기본키',
    user_id BIGINT NOT NULL COMMENT '회원 아이디',
    product_id BIGINT NOT NULL COMMENT '상품 아이디',
    reservation_slot_id BIGINT NOT NULL COMMENT '예약 슬롯 아이디 외래키',
    status VARCHAR(20) NOT NULL COMMENT '후보 상태. SCHEDULED 결제 예정, PROCESSING 결제 중, SKIPPED 건너뜀, BOOKED 예약 완료, FAILED 결제 안 함',
    member_open_at DATETIME(6) NOT NULL COMMENT '슬롯 회원 오픈 시각',
    scheduled_charge_at DATETIME(6) NOT NULL COMMENT '결제 예정 시각. 회원 오픈 시각 + 10분',
    fail_reason VARCHAR(30) NULL COMMENT '결제하지 않은 이유. DISABLED, NOT_MEMBER, NO_BILLING_METHOD, OVER_BUDGET, MONTHLY_LIMIT, SLOT_UNAVAILABLE, PAYMENT_FAILED',
    reservation_id BIGINT NULL COMMENT '자동 예약 아이디. 예약이 생기면 채움',
    created_at DATETIME(6) NOT NULL COMMENT '후보 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '후보 수정 시각',
    CONSTRAINT fk_survey_auto_pick_candidates_slot
        FOREIGN KEY (reservation_slot_id) REFERENCES reservation_slots (id),
    CONSTRAINT fk_survey_auto_pick_candidates_reservation
        FOREIGN KEY (reservation_id) REFERENCES reservations (id)
) COMMENT='자동 담기 결제 예정 후보. 회원과 슬롯마다 한 줄';

-- ---
-- slot_wishes: 시간 칸 찜
-- 같은 회원과 같은 시간 칸은 한 줄만 있고, 시간 칸이 지워지면 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS slot_wishes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '시간 칸 찜 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id',
    reservation_slot_id BIGINT NOT NULL COMMENT 'reservation_slots.id. 시간 칸을 지우면 함께 지움',
    created_at DATETIME(6) NOT NULL COMMENT '찜한 시각. 갤러리 최신순 기준',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_slot_wishes_user_slot UNIQUE (user_id, reservation_slot_id),
    CONSTRAINT fk_slot_wishes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_slot_wishes_slot FOREIGN KEY (reservation_slot_id) REFERENCES reservation_slots (id) ON DELETE CASCADE
) COMMENT='회원의 예약 시간 칸 찜. 상품 찜과 섞어 나의 Glow 갤러리에 보임';

-- ---
-- comment_dislikes: 댓글 싫어요
-- 같은 회원과 같은 댓글은 한 줄만 있고, 댓글이 지워지면 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS comment_dislikes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '댓글 싫어요 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id',
    comment_id BIGINT NOT NULL COMMENT 'content_comments.id. 댓글을 지우면 함께 지움',
    created_at DATETIME(6) NOT NULL COMMENT '싫어요를 누른 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_comment_dislikes_user_comment UNIQUE (user_id, comment_id),
    CONSTRAINT fk_comment_dislikes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_comment_dislikes_comment FOREIGN KEY (comment_id) REFERENCES content_comments (id) ON DELETE CASCADE
) COMMENT='회원의 댓글 싫어요. 좋아요는 content_likes 에 두고 한 회원은 한 댓글에 둘 중 하나만 둠';

-- ---
-- comment_reports: 댓글 신고
-- 같은 회원과 같은 댓글은 한 줄만 있고, 댓글이 지워지면 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS comment_reports (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '댓글 신고 PK',
    comment_id BIGINT NOT NULL COMMENT 'content_comments.id. 댓글을 지우면 함께 지움',
    user_id BIGINT NOT NULL COMMENT '신고한 회원 users.id',
    reason VARCHAR(200) NULL COMMENT '신고 사유. 앞뒤 공백을 뺀 뒤 200자 이하, 비면 NULL',
    created_at DATETIME(6) NOT NULL COMMENT '신고 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_comment_reports_comment_user UNIQUE (comment_id, user_id),
    CONSTRAINT fk_comment_reports_comment FOREIGN KEY (comment_id) REFERENCES content_comments (id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_reports_user FOREIGN KEY (user_id) REFERENCES users (id)
) COMMENT='회원의 댓글 신고. 같은 회원은 같은 댓글을 한 번만 신고함';

-- ---
-- event_info_wishes, lucky_draw_wishes: 공연 찜과 응모 행사 찜
-- 같은 회원과 같은 대상은 한 줄만 있다. 응모 행사가 지워지면 찜도 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS event_info_wishes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '공연 찜 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id',
    event_key VARCHAR(200) NOT NULL COMMENT '공연 키. 출처:콘텐츠ID 모양, 200자 이하',
    title VARCHAR(200) NOT NULL COMMENT '찜할 때 받은 공연 제목. 앞뒤 공백을 뺀 1~200자',
    image_url VARCHAR(500) NULL COMMENT '대표 이미지 주소. http 또는 https 500자 이하, 없으면 비움',
    starts_on DATE NULL COMMENT '공연 시작일. 모르면 비움',
    ends_on DATE NULL COMMENT '공연 종료일. 이 날짜까지 진행 중, 비면 끝나지 않은 공연으로 봄',
    created_at DATETIME(6) NOT NULL COMMENT '찜한 시각. 갤러리 최신순 기준',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_event_info_wishes_user_event UNIQUE (user_id, event_key),
    CONSTRAINT fk_event_info_wishes_user FOREIGN KEY (user_id) REFERENCES users (id)
) COMMENT='회원의 공연 정보 찜. 찜할 때 받은 제목, 이미지, 기간을 그대로 남김';

CREATE TABLE IF NOT EXISTS lucky_draw_wishes (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '응모 행사 찜 PK',
    user_id BIGINT NOT NULL COMMENT 'users.id',
    lucky_draw_id BIGINT NOT NULL COMMENT 'lucky_draws.id',
    created_at DATETIME(6) NOT NULL COMMENT '찜한 시각. 갤러리 최신순 기준',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_lucky_draw_wishes_user_draw UNIQUE (user_id, lucky_draw_id),
    CONSTRAINT fk_lucky_draw_wishes_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_lucky_draw_wishes_draw FOREIGN KEY (lucky_draw_id) REFERENCES lucky_draws (id) ON DELETE CASCADE
) COMMENT='회원의 응모 행사 찜. 행사를 지우면 함께 지움';

-- ---
-- wish_categories, wish_category_tags: WISH 분류와 분류에 이은 상품 태그
-- 같은 묶음 안에서 비교용 이름은 겹칠 수 없다. 분류를 지우면 이은 태그도 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS wish_categories (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT 'WISH 분류 PK',
    group_code VARCHAR(20) NOT NULL COMMENT '묶음. TRAVEL 여행, BEAUTY K 뷰티 탐험',
    filter_type VARCHAR(20) NOT NULL COMMENT '거르는 방식. TAG 이은 태그 중 하나, EVENT_SALE 할인 중, HOT 최근 30일 찜 많은 순',
    name_ko VARCHAR(30) NOT NULL COMMENT '한국어 이름. 앞뒤 공백을 뺀 1~30자',
    name_en VARCHAR(30) NULL COMMENT '영어 이름. 비면 한국어 이름을 보임',
    name_ja VARCHAR(30) NULL COMMENT '일본어 이름. 비면 한국어 이름을 보임',
    name_zh VARCHAR(30) NULL COMMENT '중국어 이름. 비면 한국어 이름을 보임',
    name_key VARCHAR(60) NOT NULL COMMENT '겹침 비교용 이름. 공백 정리 뒤 영문 소문자',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '묶음 안 순서. 0 이상, 작을수록 앞',
    visible BOOLEAN NOT NULL DEFAULT TRUE COMMENT '공개 여부. 숨기면 공개 조회와 상품 거르기에서 빠짐',
    icon_url VARCHAR(500) NULL COMMENT '아이콘 주소. / 로 시작하는 사이트 경로 또는 https 주소',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_wish_categories_group_name UNIQUE (group_code, name_key),
    CONSTRAINT chk_wish_categories_group CHECK (group_code IN ('TRAVEL', 'BEAUTY')),
    CONSTRAINT chk_wish_categories_filter CHECK (filter_type IN ('TAG', 'EVENT_SALE', 'HOT')),
    CONSTRAINT chk_wish_categories_sort CHECK (sort_order >= 0),
    INDEX idx_wish_categories_group_order (group_code, sort_order, id)
) COMMENT='WISH 분류. 관리자가 추가, 수정, 숨김';

CREATE TABLE IF NOT EXISTS wish_category_tags (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT 'WISH 분류 태그 PK',
    category_id BIGINT NOT NULL COMMENT 'wish_categories.id',
    tag_name VARCHAR(50) NOT NULL COMMENT '이은 상품 태그 이름. product_tag.tag_name 과 같은 값으로 거름',
    CONSTRAINT uk_wish_category_tags_category_tag UNIQUE (category_id, tag_name),
    CONSTRAINT fk_wish_category_tags_category FOREIGN KEY (category_id) REFERENCES wish_categories (id) ON DELETE CASCADE
) COMMENT='WISH 분류에 이은 상품 태그. 분류를 지우면 함께 지움';

-- ---
-- product_qnas: 상품 Q&A 질문과 답변
-- 질문 하나에 답변 하나. 비공개 질문은 작성자와 직원만 본다. 상품을 지우면 질문도 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS product_qnas (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '상품 Q&A PK',
    product_id BIGINT NOT NULL COMMENT 'products.id. 상품을 지우면 질문도 함께 지움',
    author_user_id BIGINT NOT NULL COMMENT '질문한 회원 users.id',
    question VARCHAR(2000) NOT NULL COMMENT '질문 본문. 앞뒤 공백을 뺀 1~500자, 코드 포인트 기준',
    secret BOOLEAN NOT NULL DEFAULT FALSE COMMENT '비공개 여부. 참이면 작성자와 OPERATOR, ADMIN 에게만 본문과 답변을 보냄',
    answer VARCHAR(4000) NULL COMMENT '답변 본문. 앞뒤 공백을 뺀 1~1000자, 비어 있으면 답변 대기',
    answered_by BIGINT NULL COMMENT '처음 답변한 직원 users.id',
    answered_at DATETIME(6) NULL COMMENT '처음 답변한 시각',
    answer_updated_by BIGINT NULL COMMENT '답변을 마지막으로 고친 직원 users.id',
    answer_updated_at DATETIME(6) NULL COMMENT '답변을 마지막으로 고친 시각',
    deleted_at DATETIME(6) NULL COMMENT '지운 시각. 차 있으면 목록과 대기 목록에서 빠짐',
    deleted_by BIGINT NULL COMMENT '지운 사람 users.id. 작성자 또는 직원',
    created_at DATETIME(6) NOT NULL COMMENT '질문한 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT fk_product_qnas_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
    CONSTRAINT fk_product_qnas_author FOREIGN KEY (author_user_id) REFERENCES users (id),
    CONSTRAINT ck_product_qnas_answer_pair CHECK (
        (answer IS NULL AND answered_by IS NULL AND answered_at IS NULL)
        OR (answer IS NOT NULL AND answered_by IS NOT NULL AND answered_at IS NOT NULL)
    ),
    INDEX idx_product_qnas_product_list (product_id, deleted_at, created_at DESC, id DESC),
    INDEX idx_product_qnas_pending (answered_at, deleted_at, created_at)
) COMMENT='상품 Q&A. 질문과 답변을 한 행에 둠, 질문 하나에 답변 하나';

-- ---
-- archive_schools, archive_school_terms: 아카이브 학교와 학기
-- 관리자만 등록하고 고친다. 신청 상태는 저장하지 않고 조회할 때 서울 날짜로 계산한다. 학교를 지우면 학기도 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS archive_schools (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 학교 PK',
    name VARCHAR(120) NOT NULL COMMENT '학교 이름. 앞뒤 공백을 뺀 1~120자, 코드 포인트 기준',
    region VARCHAR(20) NOT NULL COMMENT '지역. SEOUL, BUSAN, INCHEON, DAEGU, JEONJU',
    course VARCHAR(20) NOT NULL COMMENT '과정 종류. REGULAR, SHORT',
    class_time VARCHAR(20) NOT NULL COMMENT '수업 시간대. MORNING, BOTH, AFTERNOON',
    tuition BIGINT NOT NULL COMMENT '등록금. 0 이상 20억 이하, 원',
    application_fee BIGINT NOT NULL COMMENT '신청 수수료. 0 이상 20억 이하, 원',
    apply_starts_at DATE NOT NULL COMMENT '신청 시작일',
    apply_ends_at DATE NOT NULL COMMENT '신청 마감일. 시작일과 같거나 뒤',
    perks TEXT NOT NULL COMMENT '혜택 목록. JSON 배열, housing, earlyApply, consult, payment',
    features TEXT NOT NULL COMMENT '특징 목록. JSON 배열, dormitory, certified, excellent, online',
    benefits TEXT NOT NULL COMMENT '수수료 혜택 목록. JSON 배열, noFee, feeDiscount, tuitionDiscount',
    image_urls TEXT NOT NULL COMMENT '이미지 주소 목록. JSON 배열, 1~10개',
    partner BOOLEAN NOT NULL DEFAULT FALSE COMMENT '제휴 여부',
    intro MEDIUMTEXT NOT NULL COMMENT '소개. 마크다운 원문, 20000자 이하',
    curriculum MEDIUMTEXT NOT NULL COMMENT '교육 과정. 마크다운 원문, 20000자 이하',
    strengths MEDIUMTEXT NOT NULL COMMENT '장점. 마크다운 원문, 20000자 이하',
    cautions MEDIUMTEXT NOT NULL COMMENT '주의사항. 마크다운 원문, 20000자 이하',
    version BIGINT NOT NULL DEFAULT 1 COMMENT '내용이 바뀔 때마다 1씩 커지는 수. 등록이 1',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT chk_archive_schools_tuition CHECK (tuition BETWEEN 0 AND 2000000000),
    CONSTRAINT chk_archive_schools_fee CHECK (application_fee BETWEEN 0 AND 2000000000),
    CONSTRAINT chk_archive_schools_apply_period CHECK (apply_ends_at >= apply_starts_at)
) COMMENT='아카이브 학교. 관리자만 등록하고 고침';

CREATE TABLE IF NOT EXISTS archive_school_terms (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 학교 학기 PK',
    school_id BIGINT NOT NULL COMMENT 'archive_schools.id',
    term_year INT NOT NULL COMMENT '연도. 2000 이상 2100 이하',
    season VARCHAR(20) NOT NULL COMMENT '계절. SPRING, SUMMER, FALL, WINTER',
    starts_at DATE NOT NULL COMMENT '학기 시작일',
    ends_at DATE NOT NULL COMMENT '학기 종료일. 시작일과 같거나 뒤',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_archive_school_terms_school_year_season UNIQUE (school_id, term_year, season),
    CONSTRAINT fk_archive_school_terms_school FOREIGN KEY (school_id) REFERENCES archive_schools (id) ON DELETE CASCADE,
    CONSTRAINT chk_archive_school_terms_period CHECK (ends_at >= starts_at)
) COMMENT='아카이브 학교의 학기. 학교를 지우면 함께 지움';

-- =============================================================================
-- archive_outbox: 아카이브 변경 기록
-- -----
-- 목적
-- - 아카이브 글과 학교의 등록, 수정, 삭제를 저장과 같은 트랜잭션에서 적어 둔다
-- - 중계기가 이 기록을 순서대로 Kafka 로 보낸다
-- 대상
-- - 마이에스큐엘 / archive_outbox
-- 주의
-- - 글의 본문은 담지 않는다
-- - 공연 정보의 event_outbox 와 따로 둔다
-- 연관
-- - ArchiveOutbox, ArchiveOutboxRecorder
-- =============================================================================
CREATE TABLE IF NOT EXISTS archive_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 변경 기록 PK',
    event_id VARCHAR(36) NOT NULL COMMENT '변경 ID. UUID, 듣는 쪽의 중복 판정 기준',
    target_type VARCHAR(20) NOT NULL COMMENT '대상 종류. ARTICLE, SCHOOL',
    target_id BIGINT NOT NULL COMMENT '대상 번호. 기사 id 또는 학교 id',
    change_type VARCHAR(20) NOT NULL COMMENT '변경 종류. CREATED, UPDATED, DELETED',
    version BIGINT NOT NULL COMMENT '이 변경 뒤의 대상 버전',
    payload MEDIUMTEXT NOT NULL COMMENT '보낼 메시지 JSON. 제목, 요약, 태그, 분류. 본문은 없음',
    schema_version INT NOT NULL COMMENT '메시지 형식 버전',
    sent_at DATETIME(6) NULL COMMENT 'Kafka 로 보낸 시각. 비어 있으면 아직 안 보냄',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_archive_outbox_event_id UNIQUE (event_id)
) COMMENT='아카이브 변경 기록. 글과 학교를 바꾼 트랜잭션에서 같이 저장';

-- =============================================================================
-- archive_meta_projection, archive_dead_letter: 아카이브 조회용 메타와 실패 목록
-- -----
-- 목적
-- - Kafka 로 받은 아카이브 변경을 조회용 메타로 반영한다
-- - 처리하지 못한 변경을 실패 목록에 남겨 관리자가 다시 처리한다
-- 대상
-- - 마이에스큐엘 / archive_meta_projection, archive_dead_letter
-- 주의
-- - 받은 버전이 가진 버전보다 클 때만 반영한다
-- - 삭제된 대상은 줄을 지우지 않고 삭제 표시를 한다. 늦게 온 낮은 버전의 수정이 되살리지 못하게 하기 위해서다
-- - 처리한 변경의 기록은 consumed_event 를 함께 쓴다
-- 연관
-- - ArchiveMetaProjection, ArchiveMetaProjectionService, ArchiveDeadLetter, ArchiveDeadLetterService
-- =============================================================================
CREATE TABLE IF NOT EXISTS archive_meta_projection (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 조회용 메타 PK',
    target_type VARCHAR(20) NOT NULL COMMENT '대상 종류. ARTICLE, SCHOOL',
    target_id BIGINT NOT NULL COMMENT '대상 번호. 기사 id 또는 학교 id',
    version BIGINT NOT NULL COMMENT '반영한 버전. 이보다 같거나 낮은 변경은 넘김',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '삭제 여부. 참이면 조회에서 뺌',
    title VARCHAR(200) NOT NULL COMMENT '제목. 학교는 이름',
    summary MEDIUMTEXT NULL COMMENT '요약. 학교는 비어 있음',
    tags TEXT NOT NULL COMMENT '태그 목록. JSON 배열',
    archive_group VARCHAR(20) NOT NULL COMMENT '묶음. news, travel, glow, guide',
    archive_sub_menu VARCHAR(40) NULL COMMENT '하위 메뉴. 학교는 schoolList',
    members_only BOOLEAN NOT NULL DEFAULT FALSE COMMENT '회원 전용 여부',
    content MEDIUMTEXT NULL COMMENT '안내 장소의 공개 응답 값. JSON. 글과 학교는 비어 있음',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_archive_meta_projection_target UNIQUE (target_type, target_id)
) COMMENT='아카이브 조회용 메타. Kafka 처리기가 최신 버전으로만 고침';

-- 안내 장소 종류마다 공개 목록을 어느 표에서 읽는지 적는다. 행이 없으면 원본 표에서 읽는다
CREATE TABLE IF NOT EXISTS archive_read_route (
    kind VARCHAR(20) NOT NULL PRIMARY KEY COMMENT '종류. FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY',
    source VARCHAR(20) NOT NULL COMMENT '읽는 곳. ORIGINAL 원본 표, PROJECTION 조회용 표',
    version BIGINT NOT NULL COMMENT '바뀐 횟수. 감사 기록의 전환과 복귀 건수와 같음',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '마지막으로 바뀐 시각',
    CONSTRAINT chk_archive_read_route_kind CHECK (kind IN ('FOOD', 'METRO', 'AREA_REGION', 'AREA_SPOT', 'ACADEMY')),
    CONSTRAINT chk_archive_read_route_source CHECK (source IN ('ORIGINAL', 'PROJECTION'))
) COMMENT='안내 장소 종류별 공개 목록 읽기 경로. 관리자가 전환하고 복귀함';

CREATE TABLE IF NOT EXISTS archive_dead_letter (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 실패 목록 PK',
    consumer_name VARCHAR(80) NOT NULL COMMENT '실패한 처리기 이름. archive-meta-projection, archive-search-index',
    event_id VARCHAR(80) NOT NULL COMMENT '변경 ID. 읽지 못한 메시지는 unreadable 로 시작',
    payload MEDIUMTEXT NOT NULL COMMENT '받은 메시지 원문',
    error_type VARCHAR(255) NULL COMMENT '오류 종류. 예외 클래스 이름',
    failed_at DATETIME(6) NOT NULL COMMENT '실패 목록에 남긴 시각',
    reprocessed_at DATETIME(6) NULL COMMENT '다시 처리한 시각. 비어 있으면 아직 안 함',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_archive_dead_letter_consumer_event UNIQUE (consumer_name, event_id)
) COMMENT='아카이브 변경 실패 목록. 처리기가 반영하지 못한 변경';

-- ---
-- archive_course_details: 아카이브 추천 강좌 상세
-- 추천 강좌 글 하나에 하나만 둔다. 이미 있으면 고친다. 글을 지우거나 하위 메뉴가 바뀌거나 아카이브에서 빠지면 함께 지운다
-- ---
CREATE TABLE IF NOT EXISTS archive_course_details (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 추천 강좌 상세 PK',
    article_id BIGINT NOT NULL COMMENT 'idolglow_articles.id. 글 하나에 하나',
    fee BIGINT NOT NULL COMMENT '수강료(원). 0 이상 2,000,000,000 이하',
    capacity VARCHAR(200) NOT NULL COMMENT '정원. 앞뒤 공백을 뺀 1~200자',
    class_time VARCHAR(200) NOT NULL COMMENT '시간. 앞뒤 공백을 뺀 1~200자',
    place VARCHAR(200) NOT NULL COMMENT '장소. 앞뒤 공백을 뺀 1~200자',
    supplies VARCHAR(200) NOT NULL COMMENT '준비물. 앞뒤 공백을 뺀 1~200자',
    intro MEDIUMTEXT NOT NULL COMMENT '소개. 마크다운, 20,000자 이하',
    weeks MEDIUMTEXT NOT NULL COMMENT '주차별 구성. JSON 배열, 1~24개',
    cautions MEDIUMTEXT NOT NULL COMMENT '주의사항. JSON 배열, 0~20개',
    tips MEDIUMTEXT NOT NULL COMMENT '팁. JSON 배열, 0~20개',
    faqs MEDIUMTEXT NOT NULL COMMENT '자주 묻는 질문. 질문과 답의 JSON 배열, 0~20개',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_archive_course_details_article UNIQUE (article_id),
    CONSTRAINT fk_archive_course_details_article FOREIGN KEY (article_id) REFERENCES idolglow_articles (id) ON DELETE CASCADE,
    CONSTRAINT chk_archive_course_details_fee CHECK (fee BETWEEN 0 AND 2000000000)
) COMMENT='아카이브 추천 강좌 상세. 글 하나에 하나이고 글을 지우면 함께 지움';

-- archive_guide_places: 아카이브 K-Guide 안내 장소
-- 관리자만 등록하고 고친다. 고유 이름은 종류 안에서 하나뿐이다. 동네만 속한 지역의 고유 이름을 가진다
-- ---
CREATE TABLE IF NOT EXISTS archive_guide_places (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '아카이브 안내 장소 PK',
    kind VARCHAR(20) NOT NULL COMMENT '종류. FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY',
    code VARCHAR(60) COLLATE utf8mb4_bin NOT NULL COMMENT '화면이 쓰는 고유 이름. 종류 안에서 하나뿐, 대소문자를 가림, 영문자로 시작하는 영문자와 숫자 1~60자',
    parent_code VARCHAR(60) COLLATE utf8mb4_bin NULL COMMENT '속한 지역의 고유 이름. AREA_SPOT 에만 있음, 대소문자를 가림',
    category VARCHAR(40) NULL COMMENT '분류. 40자 이하',
    name VARCHAR(120) NOT NULL COMMENT '이름. 앞뒤 공백을 뺀 1~120자, 코드 포인트 기준',
    price BIGINT NOT NULL DEFAULT 0 COMMENT '값. 0 이상 20억 이하, 원',
    rating DECIMAL(2, 1) NOT NULL DEFAULT 0 COMMENT '옛 관리자 입력 평점. 12-20 부터 입력받지 않고 화면에 쓰지 않음, 기존 값 보존',
    review_count INT NOT NULL DEFAULT 0 COMMENT '옛 관리자 입력 후기 수. 12-20 부터 입력받지 않고 화면에 쓰지 않음, 기존 값 보존',
    latitude DECIMAL(9, 6) NULL COMMENT '위도. 경도와 함께 있거나 함께 없음',
    longitude DECIMAL(9, 6) NULL COMMENT '경도',
    image_urls TEXT NOT NULL COMMENT '이미지 주소 목록. JSON 배열, 10개 이하',
    tags TEXT NOT NULL COMMENT '꼬리표 목록. JSON 배열, 20개 이하',
    display_order INT NOT NULL DEFAULT 0 COMMENT '보이는 순서. 작은 수가 먼저',
    version BIGINT NOT NULL DEFAULT 1 COMMENT '내용이 바뀔 때마다 1씩 커지는 수. 등록이 1',
    created_at DATETIME(6) NOT NULL COMMENT '행 생성 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '행 수정 시각',
    CONSTRAINT uk_archive_guide_places_kind_code UNIQUE (kind, code),
    CONSTRAINT chk_archive_guide_places_kind CHECK (kind IN ('FOOD', 'METRO', 'AREA_REGION', 'AREA_SPOT', 'ACADEMY')),
    CONSTRAINT chk_archive_guide_places_price CHECK (price BETWEEN 0 AND 2000000000),
    CONSTRAINT chk_archive_guide_places_rating CHECK (rating BETWEEN 0 AND 5),
    CONSTRAINT chk_archive_guide_places_review_count CHECK (review_count >= 0),
    CONSTRAINT chk_archive_guide_places_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_archive_guide_places_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_archive_guide_places_position CHECK ((latitude IS NULL) = (longitude IS NULL)),
    INDEX idx_archive_guide_places_kind_order (kind, display_order, id)
) COMMENT='아카이브 K-Guide 안내 장소. 가게, 지하철 주변 장소, 지역, 동네. 관리자만 등록하고 고침';

-- =============================================================================
-- archive_import_ref: 아카이브 이관 원본 키와 DB 행의 매핑
-- 규칙은 postgres ps2 와 같다
-- =============================================================================
CREATE TABLE IF NOT EXISTS archive_import_ref (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source_system VARCHAR(40) NOT NULL COMMENT '원본 시스템 이름. 예 LEGACY_SCREEN_V1 화면 파일',
    source_key VARCHAR(120) NOT NULL COMMENT '원본 시스템 안의 키. 원본 시스템과 함께 하나뿐',
    target_type VARCHAR(20) NOT NULL COMMENT '대상 종류. SCHOOL, GUIDE_PLACE',
    target_id BIGINT NOT NULL COMMENT '대상 표의 행 아이디',
    source_hash VARCHAR(64) NOT NULL COMMENT '이관할 때 원본 행의 SHA-256 16진수 64자',
    created_by_import BOOLEAN NOT NULL COMMENT '이관이 새로 만든 행이면 참. 되돌리기는 이 행만 지움',
    imported_version BIGINT NOT NULL COMMENT '이관 때 대상 행의 version. 되돌리기 때 다르면 관리자가 고친 것으로 보고 멈춤',
    imported_at DATETIME(6) NOT NULL COMMENT '매핑을 적은 시각',
    CONSTRAINT uk_archive_import_ref_source_key UNIQUE (source_system, source_key),
    CONSTRAINT uk_archive_import_ref_target UNIQUE (source_system, target_type, target_id),
    CONSTRAINT chk_archive_import_ref_target_type CHECK (target_type IN ('SCHOOL', 'GUIDE_PLACE'))
) COMMENT='아카이브 이관 원본 키와 DB 행의 매핑. 대상 행과 같은 트랜잭션에서만 적음';

-- =============================================================================
-- archive_place_products: 안내 장소와 상품 연결
-- 규칙은 postgres ps2 와 같다
-- =============================================================================
CREATE TABLE IF NOT EXISTS archive_place_products (
    place_id BIGINT NOT NULL COMMENT '안내 장소 아이디',
    product_id BIGINT NOT NULL COMMENT '연결한 상품 아이디',
    display_order INT NOT NULL DEFAULT 0 COMMENT '장소 안 연결 순서. 0~4',
    created_at DATETIME(6) NOT NULL COMMENT '연결한 시각',
    CONSTRAINT pk_archive_place_products PRIMARY KEY (place_id, product_id),
    CONSTRAINT fk_archive_place_products_place FOREIGN KEY (place_id) REFERENCES archive_guide_places (id) ON DELETE CASCADE,
    CONSTRAINT fk_archive_place_products_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
    CONSTRAINT chk_archive_place_products_order CHECK (display_order BETWEEN 0 AND 4),
    INDEX idx_archive_place_products_product (product_id)
) COMMENT='안내 장소와 상품 연결. 장소 화면 평점·후기·할인·예약 수의 출처. 장소 하나에 5개까지, 지금은 FOOD 만';

-- =============================================================================
-- archive_place_daily_views: 안내 장소 날짜·화면 언어별 열람 수
-- 규칙은 postgres ps2 와 같다
-- =============================================================================
CREATE TABLE IF NOT EXISTS archive_place_daily_views (
    view_date DATE NOT NULL COMMENT '열람 날짜. 서버 날짜 기준',
    place_id BIGINT NOT NULL COMMENT '안내 장소 아이디',
    locale VARCHAR(5) NOT NULL COMMENT '화면 언어. ko, en, ja, zh',
    view_count INT NOT NULL DEFAULT 0 COMMENT '그날 그 언어 열람 수. 같은 방문자는 하루 한 번',
    CONSTRAINT pk_archive_place_daily_views PRIMARY KEY (view_date, place_id, locale),
    CONSTRAINT fk_archive_place_daily_views_place FOREIGN KEY (place_id) REFERENCES archive_guide_places (id) ON DELETE CASCADE,
    CONSTRAINT chk_archive_place_daily_views_locale CHECK (locale IN ('ko', 'en', 'ja', 'zh')),
    CONSTRAINT chk_archive_place_daily_views_count CHECK (view_count >= 0),
    INDEX idx_archive_place_daily_views_locale_date (locale, view_date)
) COMMENT='안내 장소 날짜·화면 언어별 열람 수. 개인 식별 값 없음, 기록 시작 전 기간은 행이 없음';

-- =============================================================================
-- archive_place_view_marks: 안내 장소 열람 하루 한 번 판정 표시
-- 규칙은 postgres ps2 와 같다
-- =============================================================================
CREATE TABLE IF NOT EXISTS archive_place_view_marks (
    view_date DATE NOT NULL COMMENT '열람 날짜. Asia/Seoul 기준',
    visitor_hash CHAR(64) NOT NULL COMMENT '날짜별 HMAC-SHA256 방문자 값. 쿠키·주소 원문 아님',
    place_id BIGINT NOT NULL COMMENT '안내 장소 아이디',
    locale VARCHAR(5) NOT NULL COMMENT '화면 언어. ko, en, ja, zh',
    CONSTRAINT pk_archive_place_view_marks PRIMARY KEY (view_date, visitor_hash, place_id, locale),
    CONSTRAINT fk_archive_place_view_marks_place FOREIGN KEY (place_id) REFERENCES archive_guide_places (id) ON DELETE CASCADE,
    CONSTRAINT chk_archive_place_view_marks_locale CHECK (locale IN ('ko', 'en', 'ja', 'zh')),
    INDEX idx_archive_place_view_marks_place (place_id)
) COMMENT='안내 장소 열람 하루 한 번 판정 표시. 오늘과 어제 행만 남기고 매일 정리';

-- =============================================================================
-- coupons: 쿠폰 정의
-- 규칙은 postgres ps2 와 같다
-- =============================================================================
CREATE TABLE IF NOT EXISTS coupons (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(60) NOT NULL COMMENT '쿠폰 이름. 1~60 코드 포인트',
    guide_text VARCHAR(500) NOT NULL DEFAULT '' COMMENT '안내 문구. 0~500 코드 포인트',
    discount_type VARCHAR(20) NOT NULL COMMENT '할인 방식. FIXED_AMOUNT 정액, PERCENT 정률',
    discount_value BIGINT NOT NULL COMMENT '정액은 원, 정률은 퍼센트',
    max_discount_amount BIGINT NULL COMMENT '정률 최대 할인액. 원',
    min_order_amount BIGINT NULL COMMENT '최소 주문 금액. 원',
    product_scope VARCHAR(20) NOT NULL COMMENT '적용 상품 범위. ALL 전체, SELECTED 지정',
    issue_mode VARCHAR(20) NOT NULL COMMENT '발급 방식. CLAIM 회원 받기, ADMIN 관리자 지정',
    issue_starts_at DATETIME(6) NOT NULL COMMENT '발급 시작 시각',
    issue_ends_at DATETIME(6) NOT NULL COMMENT '발급 끝 시각. 이 시각은 포함하지 않음',
    valid_until DATETIME(6) NULL COMMENT '고정 사용 기한',
    valid_days INT NULL COMMENT '발급 뒤 사용 가능 일수. 1~365',
    per_user_limit INT NOT NULL COMMENT '회원당 발급 수. 1~10',
    total_limit INT NULL COMMENT '총 발급 수. 1~1000000',
    issued_count INT NOT NULL DEFAULT 0 COMMENT '지금까지 발급 수. 정의 행을 잠근 채로만 늘림',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '상태. DRAFT, ACTIVE, PAUSED, ENDED',
    created_at DATETIME(6) NOT NULL COMMENT '만든 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '고친 시각',
    CONSTRAINT chk_coupons_discount_type CHECK (discount_type IN ('FIXED_AMOUNT', 'PERCENT')),
    CONSTRAINT chk_coupons_discount_value CHECK (
        (discount_type = 'FIXED_AMOUNT' AND discount_value BETWEEN 1 AND 1000000)
        OR (discount_type = 'PERCENT' AND discount_value BETWEEN 1 AND 90)
    ),
    CONSTRAINT chk_coupons_max_discount CHECK (max_discount_amount IS NULL OR max_discount_amount BETWEEN 1 AND 10000000),
    CONSTRAINT chk_coupons_min_order CHECK (min_order_amount IS NULL OR min_order_amount BETWEEN 1 AND 10000000),
    CONSTRAINT chk_coupons_product_scope CHECK (product_scope IN ('ALL', 'SELECTED')),
    CONSTRAINT chk_coupons_issue_mode CHECK (issue_mode IN ('CLAIM', 'ADMIN')),
    CONSTRAINT chk_coupons_issue_period CHECK (issue_ends_at > issue_starts_at),
    CONSTRAINT chk_coupons_validity CHECK (
        (valid_until IS NOT NULL AND valid_days IS NULL)
        OR (valid_until IS NULL AND valid_days BETWEEN 1 AND 365)
    ),
    CONSTRAINT chk_coupons_per_user_limit CHECK (per_user_limit BETWEEN 1 AND 10),
    CONSTRAINT chk_coupons_total_limit CHECK (total_limit IS NULL OR total_limit BETWEEN 1 AND 1000000),
    CONSTRAINT chk_coupons_issued_count CHECK (issued_count >= 0 AND (total_limit IS NULL OR issued_count <= total_limit)),
    CONSTRAINT chk_coupons_status CHECK (status IN ('DRAFT', 'ACTIVE', 'PAUSED', 'ENDED')),
    INDEX idx_coupons_status_issue_period (status, issue_starts_at, issue_ends_at)
) COMMENT='쿠폰 정의. 한 장이라도 발급되면 할인 조건은 바꾸지 않음';

CREATE TABLE IF NOT EXISTS coupon_products (
    coupon_id BIGINT NOT NULL COMMENT '쿠폰 정의 아이디',
    product_id BIGINT NOT NULL COMMENT '적용 상품 아이디',
    CONSTRAINT pk_coupon_products PRIMARY KEY (coupon_id, product_id),
    CONSTRAINT fk_coupon_products_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id) ON DELETE CASCADE,
    CONSTRAINT fk_coupon_products_product FOREIGN KEY (product_id) REFERENCES products (id),
    INDEX idx_coupon_products_product (product_id)
) COMMENT='쿠폰 지정 상품. 상품을 지우려면 먼저 쿠폰에서 빼야 함';

CREATE TABLE IF NOT EXISTS user_coupons (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    coupon_id BIGINT NOT NULL COMMENT '쿠폰 정의 아이디',
    user_id BIGINT NOT NULL COMMENT '받은 회원 아이디',
    issue_seq INT NOT NULL COMMENT '같은 쿠폰의 회원별 회차. 1~10',
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' COMMENT '상태. AVAILABLE, RESERVED, USED, EXPIRED, REVOKED',
    expires_at DATETIME(6) NOT NULL COMMENT '발급 때 계산한 사용 기한',
    reservation_id BIGINT NULL COMMENT '사용 예약 또는 사용한 예약 아이디',
    payment_id BIGINT NULL COMMENT '묶인 결제 아이디',
    used_at DATETIME(6) NULL COMMENT '결제 승인으로 사용 완료된 시각',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '낙관적 잠금 판',
    created_at DATETIME(6) NOT NULL COMMENT '발급 시각',
    updated_at DATETIME(6) NOT NULL COMMENT '고친 시각',
    CONSTRAINT uk_user_coupons_issue_seq UNIQUE (coupon_id, user_id, issue_seq),
    CONSTRAINT uk_user_coupons_reservation UNIQUE (reservation_id),
    CONSTRAINT fk_user_coupons_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT fk_user_coupons_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_coupons_reservation FOREIGN KEY (reservation_id) REFERENCES reservations (id),
    CONSTRAINT chk_user_coupons_issue_seq CHECK (issue_seq BETWEEN 1 AND 10),
    CONSTRAINT chk_user_coupons_status CHECK (status IN ('AVAILABLE', 'RESERVED', 'USED', 'EXPIRED', 'REVOKED')),
    CONSTRAINT chk_user_coupons_binding CHECK (
        (status IN ('RESERVED', 'USED') AND reservation_id IS NOT NULL AND payment_id IS NOT NULL)
        OR (status NOT IN ('RESERVED', 'USED') AND reservation_id IS NULL AND payment_id IS NULL)
    ),
    INDEX idx_user_coupons_user (user_id, id),
    INDEX idx_user_coupons_status_expires (status, expires_at)
) COMMENT='회원이 받은 쿠폰. 예약 한 건에 쿠폰은 하나';

CREATE TABLE IF NOT EXISTS coupon_histories (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_coupon_id BIGINT NOT NULL COMMENT '발급 쿠폰 아이디',
    event_type VARCHAR(20) NOT NULL COMMENT '사건. ISSUED, RESERVED, USED, RELEASED, RESTORED, EXPIRED, REVOKED, RECONCILED',
    from_status VARCHAR(20) NULL COMMENT '바뀌기 전 상태. 발급은 없음',
    to_status VARCHAR(20) NOT NULL COMMENT '바뀐 뒤 상태',
    reservation_id BIGINT NOT NULL DEFAULT 0 COMMENT '관련 예약 아이디. 없으면 0',
    payment_id BIGINT NOT NULL DEFAULT 0 COMMENT '관련 결제 아이디. 없으면 0',
    refund_id BIGINT NOT NULL DEFAULT 0 COMMENT '관련 환불 아이디. 없으면 0',
    actor VARCHAR(40) NOT NULL COMMENT '처리 주체. ADMIN:번호, USER:번호, SYSTEM',
    reason VARCHAR(200) NULL COMMENT '사유',
    created_at DATETIME(6) NOT NULL COMMENT '기록 시각',
    CONSTRAINT uk_coupon_histories_event UNIQUE (user_coupon_id, event_type, payment_id, refund_id),
    CONSTRAINT fk_coupon_histories_user_coupon FOREIGN KEY (user_coupon_id) REFERENCES user_coupons (id),
    CONSTRAINT chk_coupon_histories_event CHECK (
        event_type IN ('ISSUED', 'RESERVED', 'USED', 'RELEASED', 'RESTORED', 'EXPIRED', 'REVOKED', 'RECONCILED')
    )
) COMMENT='발급 쿠폰 상태 이력. 같은 사건은 한 번만 기록';
-- =============================================================================
-- 운영 장애 기록과 복구 실행
-- -----
-- 목적
-- - Grafana 경보 하나를 장애 기록 하나로 남기고 근거, AI 분석, 복구 제안을 둔다
-- - 승인된 복구는 실행 작업 행으로 보존하고 서버가 다시 켜져도 이어서 처리한다
-- =============================================================================

CREATE TABLE IF NOT EXISTS ops_incident (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    rule_uid VARCHAR(80) NOT NULL COMMENT 'Grafana 경보 규칙 UID',
    fingerprint VARCHAR(64) NOT NULL COMMENT 'Grafana 경보 지문',
    starts_at DATETIME(6) NOT NULL COMMENT '경보 시작 시각. 규칙 UID, 지문과 함께 같은 경보를 가른다',
    alert_name VARCHAR(200) NOT NULL COMMENT '경보 이름',
    status VARCHAR(20) NOT NULL COMMENT '상태. OPEN 사람 확인 필요, PROPOSED 복구 제안 승인 대기, EXECUTING 실행 중, RESOLVED 복구 확인 끝',
    receive_count INT NOT NULL DEFAULT 1 COMMENT '같은 경보를 받은 횟수',
    last_received_at DATETIME(6) NOT NULL COMMENT '마지막으로 받은 시각',
    alert_resolved_at DATETIME(6) NULL COMMENT 'Grafana 가 경보 해제를 알린 시각. 장애 기록 종료와는 따로',
    evidence_json TEXT NULL COMMENT '서버가 DB, 지표, 실제 확인으로 모은 수집 근거. 원본 내용과 회원 정보는 넣지 않는다',
    evidence_collected_at DATETIME(6) NULL COMMENT '수집 근거를 모은 시각',
    analysis_cause VARCHAR(1000) NULL COMMENT 'AI 분석. 수집 근거만 보고 쓴 원인 추정이며 사실이 아니다',
    analysis_provider VARCHAR(40) NULL COMMENT 'AI 분석을 낸 LLM 공급자 이름',
    analyzed_at DATETIME(6) NULL COMMENT '마지막 분석 시각',
    no_proposal_reason VARCHAR(40) NULL COMMENT '복구 제안을 만들지 않은 사유 코드',
    proposed_dead_letter_ids VARCHAR(200) NULL COMMENT '복구 제안 대상 실패 건 번호. 쉼표로 구분',
    change_request_id BIGINT NULL COMMENT '마지막 복구 제안 운영 변경 요청 번호',
    recovery_job_id BIGINT NULL COMMENT '마지막 복구 실행 작업 번호',
    verify_result VARCHAR(20) NULL COMMENT '복구 확인 결과. VERIFIED, VERIFY_FAILED',
    verified_at DATETIME(6) NULL COMMENT '복구 확인 시각',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '생성 시각',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '마지막 수정 시각',
    CONSTRAINT uk_ops_incident_alert UNIQUE (rule_uid, fingerprint, starts_at),
    CONSTRAINT chk_ops_incident_status CHECK (status IN ('OPEN', 'PROPOSED', 'EXECUTING', 'RESOLVED')),
    INDEX idx_ops_incident_status (status, id)
) COMMENT='운영 장애 기록. Grafana 경보 하나에 한 행';

CREATE TABLE IF NOT EXISTS ops_incident_event (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    incident_id BIGINT NOT NULL COMMENT '장애 기록 번호',
    event_type VARCHAR(40) NOT NULL COMMENT '단계 종류. RECEIVED, EVIDENCE, PROPOSED, NO_PROPOSAL, REOPENED, EXECUTION_QUEUED, ITEM_RESULT, VERIFIED 등',
    actor VARCHAR(40) NOT NULL COMMENT '행위자. 서버는 system:ops-ai',
    detail VARCHAR(1000) NULL COMMENT '상세',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '기록 시각',
    CONSTRAINT fk_ops_incident_event_incident FOREIGN KEY (incident_id) REFERENCES ops_incident (id),
    INDEX idx_ops_incident_event_incident (incident_id, id)
) COMMENT='운영 장애 기록에서 서버가 스스로 한 단계';

CREATE TABLE IF NOT EXISTS ops_recovery_job (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    change_request_id BIGINT NOT NULL COMMENT '운영 변경 요청 번호',
    incident_id BIGINT NOT NULL COMMENT '장애 기록 번호',
    applied_by_user_id BIGINT NOT NULL COMMENT '적용한 관리자 회원 번호. 실행은 이 관리자 이름으로 한다',
    status VARCHAR(30) NOT NULL COMMENT '상태. PENDING, WAITING_DEPENDENCY 검색 엔진 대기, RUNNING, FINISHED',
    owner VARCHAR(36) NULL COMMENT '지금 실행 중인 실행기 토큰. 모든 쓰기는 이 값과 임대 시각을 조건으로 한다',
    lease_until DATETIME(6) NULL COMMENT '실행 임대 만료 시각. 지나면 다른 실행기가 이어서 한다',
    attempts INT NOT NULL DEFAULT 0 COMMENT '건 처리를 한 바퀴 돈 횟수. 최대 3',
    next_attempt_at DATETIME(6) NOT NULL COMMENT '다음 시도 시각',
    dependency_wait_started_at DATETIME(6) NULL COMMENT '검색 엔진 대기를 시작한 시각',
    outcome VARCHAR(20) NULL COMMENT '결과. SUCCEEDED, PARTIAL, FAILED',
    failure_reason VARCHAR(60) NULL COMMENT '작업 전체 실패 사유 코드',
    finished_at DATETIME(6) NULL COMMENT '끝난 시각',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '생성 시각',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '마지막 수정 시각',
    CONSTRAINT uk_ops_recovery_job_request UNIQUE (change_request_id),
    CONSTRAINT fk_ops_recovery_job_incident FOREIGN KEY (incident_id) REFERENCES ops_incident (id),
    CONSTRAINT chk_ops_recovery_job_status CHECK (status IN ('PENDING', 'WAITING_DEPENDENCY', 'RUNNING', 'FINISHED')),
    INDEX idx_ops_recovery_job_status (status, next_attempt_at)
) COMMENT='승인된 복구 실행 작업. 서버가 다시 켜져도 이어서 처리한다';

CREATE TABLE IF NOT EXISTS ops_recovery_job_item (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    job_id BIGINT NOT NULL COMMENT '실행 작업 번호',
    dead_letter_id BIGINT NOT NULL COMMENT '대상 실패 건 번호',
    status VARCHAR(20) NOT NULL COMMENT '건 결과. PENDING, PROCESSED, SKIPPED 이미 처리됨, FAILED',
    error_type VARCHAR(80) NULL COMMENT '실패 오류 종류',
    retryable BOOLEAN NOT NULL DEFAULT TRUE COMMENT '실패했을 때 다음 시도에서 다시 할지',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '생성 시각',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '마지막 수정 시각',
    CONSTRAINT uk_ops_recovery_job_item UNIQUE (job_id, dead_letter_id),
    CONSTRAINT fk_ops_recovery_job_item_job FOREIGN KEY (job_id) REFERENCES ops_recovery_job (id),
    CONSTRAINT chk_ops_recovery_job_item_status CHECK (status IN ('PENDING', 'PROCESSED', 'SKIPPED', 'FAILED'))
) COMMENT='복구 실행 작업의 대상 실패 건';
