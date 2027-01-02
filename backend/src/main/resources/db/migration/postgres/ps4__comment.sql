-- =============================================================================
-- comment: 테이블·컬럼 설명
-- -----
-- 목적
-- - 테이블과 컬럼 설명을 한 파일에 모은다.
-- 대상
-- - ps
-- 주의
-- - 새 데이터베이스는 setting, create, column, comment, insert, select 순서로 실행한다
-- - 이미 반영된 데이터베이스에는 이 묶음을 다시 실행하지 않는다
-- =============================================================================

COMMENT ON TABLE users IS '서비스 회원. OAuth 연동은 user_oauths 참조';

COMMENT ON COLUMN users.id IS '회원 PK';

COMMENT ON COLUMN users.email IS '로그인·식별용 이메일 유니크 인덱스';

COMMENT ON COLUMN users.nickname IS '표시 닉네임';

COMMENT ON COLUMN users.role IS '권한 역할 현재 USER만 허용';

COMMENT ON COLUMN users.last_login_at IS '마지막 로그인 시각';

COMMENT ON TABLE user_oauths IS '외부 OAuth 계정과 users 매핑';

COMMENT ON COLUMN user_oauths.id IS '연동 행 PK';

COMMENT ON COLUMN user_oauths.user_id IS 'users.id FK';

COMMENT ON COLUMN user_oauths.provider IS 'OAuth 제공자 GOOGLE, TEST';

COMMENT ON COLUMN user_oauths.provider_id IS '제공자 측 사용자 식별자';

COMMENT ON COLUMN user_oauths.email IS '제공자가 넘긴 이메일';

COMMENT ON TABLE options IS '상품 옵션 마스터 가격·설명·위치 문구';

COMMENT ON COLUMN options.id IS '옵션 PK';

COMMENT ON COLUMN options.name IS '옵션명';

COMMENT ON COLUMN options.description IS '옵션 상세 설명';

COMMENT ON COLUMN options.price IS '옵션 가격';

COMMENT ON COLUMN options.location IS '옵션 관련 위치 표시 문자열';

COMMENT ON COLUMN options.created_at IS '생성 시각';

COMMENT ON COLUMN options.updated_at IS '수정 시각';

COMMENT ON TABLE products IS '상품 기본 정보';

COMMENT ON COLUMN products.id IS '상품 PK';

COMMENT ON COLUMN products.name IS '상품명';

COMMENT ON COLUMN products.description IS '상품 설명';

COMMENT ON COLUMN products.created_at IS '생성 시각';

COMMENT ON COLUMN products.updated_at IS '수정 시각';

COMMENT ON COLUMN products.tour_attraction_picks_json IS 'Tour API 관광지 다중 선택 JSON 배열 문자열';

COMMENT ON COLUMN products.base_price IS '상품 기본가 옵션 합산과 별도';

COMMENT ON TABLE product_option IS '상품에 포함된 옵션 연결';

COMMENT ON COLUMN product_option.id IS '연결 행 PK';

COMMENT ON COLUMN product_option.product_id IS 'products.id FK';

COMMENT ON COLUMN product_option.option_id IS 'options.id FK';

COMMENT ON COLUMN product_option.created_at IS '생성 시각';

COMMENT ON COLUMN product_option.updated_at IS '수정 시각';

COMMENT ON TABLE product_tag IS '상품별 검색·분류용 태그';

COMMENT ON COLUMN product_tag.id IS '태그 행 PK';

COMMENT ON COLUMN product_tag.product_id IS 'products.id FK';

COMMENT ON COLUMN product_tag.tag_name IS '태그 문자열';

COMMENT ON COLUMN product_tag.created_at IS '생성 시각';

COMMENT ON COLUMN product_tag.updated_at IS '수정 시각';

COMMENT ON TABLE product_locations IS '상품당 하나의 지도/주소 정보';

COMMENT ON COLUMN product_locations.id IS '위치 행 PK';

COMMENT ON COLUMN product_locations.product_id IS 'products.id FK';

COMMENT ON COLUMN product_locations.name IS '장소 표시명';

COMMENT ON COLUMN product_locations.latitude IS '위도';

COMMENT ON COLUMN product_locations.longitude IS '경도';

COMMENT ON COLUMN product_locations.road_address_name IS '도로명 주소';

COMMENT ON COLUMN product_locations.address_name IS '지번/일반 주소';

COMMENT ON COLUMN product_locations.kakao_place_id IS '카카오 장소 ID';

COMMENT ON COLUMN product_locations.created_at IS '생성 시각';

COMMENT ON COLUMN product_locations.updated_at IS '수정 시각';

COMMENT ON TABLE reservation_slots IS '예약 가능 시간 슬롯';

COMMENT ON COLUMN reservation_slots.id IS '슬롯 PK';

COMMENT ON COLUMN reservation_slots.product_id IS 'products.id FK';

COMMENT ON COLUMN reservation_slots.reservation_date IS '슬롯 날짜';

COMMENT ON COLUMN reservation_slots.start_time IS '시작 시각';

COMMENT ON COLUMN reservation_slots.end_time IS '종료 시각 시작보다 커야 함';

COMMENT ON COLUMN reservation_slots.admin_note IS '운영자 메모';

COMMENT ON COLUMN reservation_slots.is_booked IS '예약 확정 등으로 점유 여부';

COMMENT ON COLUMN reservation_slots.created_at IS '생성 시각';

COMMENT ON COLUMN reservation_slots.updated_at IS '수정 시각';

COMMENT ON TABLE reservations IS '회원의 예약 건';

COMMENT ON COLUMN reservations.id IS '예약 PK';

COMMENT ON COLUMN reservations.reservation_slot_id IS 'reservation_slots.id FK';

COMMENT ON COLUMN reservations.user_id IS '예약자 users.id';

COMMENT ON COLUMN reservations.visit_date IS '방문일';

COMMENT ON COLUMN reservations.visit_start_time IS '방문 시작 시각';

COMMENT ON COLUMN reservations.visit_end_time IS '방문 종료 시각';

COMMENT ON COLUMN reservations.total_price IS '예약 총액';

COMMENT ON COLUMN reservations.status IS '예약 상태 PREBOOK/PENDING/BOOKED/COMPLETED/CANCELED';

COMMENT ON COLUMN reservations.admin_memo IS '관리자 메모';

COMMENT ON COLUMN reservations.created_at IS '생성 시각';

COMMENT ON COLUMN reservations.updated_at IS '수정 시각';

COMMENT ON TABLE product_reviews IS '상품별 사용자 리뷰 상품·사용자 유니크';

COMMENT ON COLUMN product_reviews.id IS '리뷰 PK';

COMMENT ON COLUMN product_reviews.product_id IS 'products.id FK';

COMMENT ON COLUMN product_reviews.user_id IS '작성자 users.id';

COMMENT ON COLUMN product_reviews.rating IS '별점 1~5';

COMMENT ON COLUMN product_reviews.content IS '리뷰 본문';

COMMENT ON COLUMN product_reviews.created_at IS '생성 시각';

COMMENT ON COLUMN product_reviews.updated_at IS '수정 시각';

COMMENT ON TABLE images IS '도메인 엔티티별 저장 이미지 메타';

COMMENT ON COLUMN images.id IS '이미지 PK';

COMMENT ON COLUMN images.aggregate_type IS '소속 엔티티 종류';

COMMENT ON COLUMN images.aggregate_id IS '소속 엔티티 PK';

COMMENT ON COLUMN images.original_filename IS '업로드 원본 파일명';

COMMENT ON COLUMN images.unique_filename IS '저장용 유니크 파일명';

COMMENT ON COLUMN images.extension IS '확장자';

COMMENT ON COLUMN images.file_size IS '파일 크기 바이트, 양수';

COMMENT ON COLUMN images.url IS '접근 URL';

COMMENT ON COLUMN images.sort_order IS '같은 aggregate 내 정렬 순서 0 이상';

COMMENT ON COLUMN images.created_at IS '생성 시각';

COMMENT ON COLUMN images.updated_at IS '수정 시각';

COMMENT ON TABLE user_survey IS '사용자 설문 콘셉트·아이돌명·방문 기간';

COMMENT ON COLUMN user_survey.id IS '설문 PK';

COMMENT ON COLUMN user_survey.user_id IS 'users.id FK';

COMMENT ON COLUMN user_survey.concept IS '선호 콘셉트 코드';

COMMENT ON COLUMN user_survey.idol_name IS '관심 아이돌/그룹명';

COMMENT ON COLUMN user_survey.visit_start_date IS '방문 희망 시작일';

COMMENT ON COLUMN user_survey.visit_end_date IS '방문 희망 종료일';

COMMENT ON COLUMN user_survey.created_at IS '생성 시각';

COMMENT ON COLUMN user_survey.updated_at IS '수정 시각';

COMMENT ON TABLE user_survey_places IS '설문에 기입한 방문 희망 장소 복수 행';

COMMENT ON COLUMN user_survey_places.user_survey_id IS 'user_survey.id FK';

COMMENT ON COLUMN user_survey_places.place IS '장소명';

COMMENT ON TABLE wishes IS '사용자의 상품 찜';

COMMENT ON COLUMN wishes.id IS '찜 PK';

COMMENT ON COLUMN wishes.user_id IS 'users.id FK';

COMMENT ON COLUMN wishes.product_id IS 'products.id FK';

COMMENT ON COLUMN wishes.created_at IS '생성 시각';

COMMENT ON COLUMN wishes.updated_at IS '수정 시각';

COMMENT ON TABLE schedules IS '사용자 일정 상품 참조';

COMMENT ON COLUMN schedules.id IS '일정 PK';

COMMENT ON COLUMN schedules.user_id IS 'users.id';

COMMENT ON COLUMN schedules.product_id IS 'products.id';

COMMENT ON COLUMN schedules.title IS '일정 제목';

COMMENT ON COLUMN schedules.start_at IS '시작 시각';

COMMENT ON COLUMN schedules.end_at IS '종료 시각 시작 이상';

COMMENT ON COLUMN schedules.created_at IS '생성 시각';

COMMENT ON COLUMN schedules.updated_at IS '수정 시각';

COMMENT ON COLUMN users.role IS '권한 역할 USER, ADMIN';

COMMENT ON COLUMN reservation_slots.hold_reservation_id IS '현재 슬롯을 홀드 중인 reservations.id';

COMMENT ON COLUMN reservation_slots.hold_expires_at IS '홀드 만료 시각 만료 시 재사용 가능';

COMMENT ON COLUMN reservations.expires_at IS '예약 만료 시각 PENDING 타임아웃 등';

COMMENT ON COLUMN reservations.confirmed_at IS '예약 확정 시각';

COMMENT ON COLUMN reservations.canceled_at IS '예약 취소 시각';

COMMENT ON COLUMN reservations.cancel_reason IS '취소 사유 USER_REQUESTED, PAYMENT_FAILED, PAYMENT_EXPIRED, ADMIN_CANCELED';

COMMENT ON TABLE payments IS '예약별 결제 정보 및 상태 이력 타임스탬프';

COMMENT ON COLUMN payments.id IS '결제 PK';

COMMENT ON COLUMN payments.reservation_id IS 'reservations.id FK 예약당 1건';

COMMENT ON COLUMN payments.provider IS '결제 제공자 현재 MOCK';

COMMENT ON COLUMN payments.payment_reference IS '결제 건을 가리키는 외부 참조 번호. 유일해야 한다.';

COMMENT ON COLUMN payments.amount IS '결제 금액';

COMMENT ON COLUMN payments.status IS '결제 상태 PENDING/SUCCEEDED/FAILED/CANCELED/EXPIRED';

COMMENT ON COLUMN payments.approved_at IS '승인 시각';

COMMENT ON COLUMN payments.failed_at IS '실패 시각';

COMMENT ON COLUMN payments.expired_at IS '만료 시각';

COMMENT ON COLUMN payments.failure_reason IS '실패 사유 메시지';

COMMENT ON COLUMN payments.created_at IS '생성 시각';

COMMENT ON COLUMN payments.updated_at IS '수정 시각';

COMMENT ON TABLE notifications IS '사용자 대상 시스템 알림';

COMMENT ON COLUMN notifications.id IS '알림 PK';

COMMENT ON COLUMN notifications.user_id IS '수신자 users.id';

COMMENT ON COLUMN notifications.type IS '알림 타입 예약/결제 이벤트';

COMMENT ON COLUMN notifications.title IS '알림 제목';

COMMENT ON COLUMN notifications.message IS '알림 본문';

COMMENT ON COLUMN notifications.link IS '클릭 이동 링크 옵션';

COMMENT ON COLUMN notifications.read_at IS '읽음 처리 시각 NULL이면 미읽음';

COMMENT ON COLUMN notifications.created_at IS '생성 시각';

COMMENT ON COLUMN notifications.updated_at IS '수정 시각';

-- -
-- 컬럼 설명 주석
-- -
COMMENT ON TABLE images IS '도메인 엔티티별 저장 이미지 메타';

COMMENT ON COLUMN images.id IS '이미지 PK 자동 증가';

COMMENT ON COLUMN images.aggregate_type IS '이미지가 속한 도메인 타입 PRODUCT/OPTION/USER/PRODUCT_REVIEW';

COMMENT ON COLUMN images.aggregate_id IS 'aggregate_type에 해당하는 실제 엔티티 PK';

COMMENT ON COLUMN images.original_filename IS '사용자가 업로드한 원본 파일명';

COMMENT ON COLUMN images.unique_filename IS '스토리지 저장용 유니크 파일명';

COMMENT ON COLUMN images.extension IS '파일 확장자. jpg, png 등 소문자로 둔다.';

COMMENT ON COLUMN images.file_size IS '파일 크기 byte';

COMMENT ON COLUMN images.url IS '클라이언트가 접근 가능한 이미지 URL';

COMMENT ON COLUMN images.sort_order IS '동일 엔티티 내 이미지 정렬 순서 0부터';

COMMENT ON COLUMN images.created_at IS '생성 시각';

COMMENT ON COLUMN images.updated_at IS '수정 시각';

COMMENT ON TABLE images IS '도메인 엔티티별 저장 이미지 메타';

COMMENT ON COLUMN images.id IS '이미지 PK 자동 증가';

COMMENT ON COLUMN images.aggregate_type IS '이미지가 속한 도메인 타입 PRODUCT/OPTION/USER/PRODUCT_REVIEW';

COMMENT ON COLUMN images.aggregate_id IS 'aggregate_type에 해당하는 실제 엔티티 PK';

COMMENT ON COLUMN images.original_filename IS '사용자가 업로드한 원본 파일명';

COMMENT ON COLUMN images.unique_filename IS '스토리지 저장용 유니크 파일명';

COMMENT ON COLUMN images.extension IS '파일 확장자. jpg, png 등 소문자로 둔다.';

COMMENT ON COLUMN images.file_size IS '파일 크기 byte';

COMMENT ON COLUMN images.url IS '클라이언트가 접근 가능한 이미지 URL';

COMMENT ON COLUMN images.sort_order IS '동일 엔티티 내 이미지 정렬 순서 0부터';

COMMENT ON COLUMN images.created_at IS '생성 시각';

COMMENT ON COLUMN images.updated_at IS '수정 시각';

COMMENT ON COLUMN users.password_hash IS '로컬 가입 비밀번호 BCrypt. OAuth 전용 계정은 NULL';

COMMENT ON COLUMN product_reviews.reservation_id IS '방문 완료 예약 FK 인증 리뷰';

COMMENT ON COLUMN product_reviews.helpful_count IS '도움돼요 수 비정규화';

COMMENT ON COLUMN product_reviews.hidden_at IS '신고 등으로 비공개 처리 시각';

COMMENT ON COLUMN product_reviews.hidden_reason IS '숨김 사유';

COMMENT ON TABLE product_review_helpful_votes IS '리뷰 도움돼요 사용자당 1회 토글';

COMMENT ON TABLE product_review_reports IS '리뷰 신고';

COMMENT ON TABLE reservation_slot_waitlist IS '매진/선점 중인 슬롯 빈자리 알림 대기';

COMMENT ON COLUMN reservation_slot_waitlist.user_id IS 'users.id';

COMMENT ON COLUMN reservation_slot_waitlist.reservation_slot_id IS 'reservation_slots.id';

COMMENT ON TABLE payments IS '예약 단위 결제 정보와 상태 이력. 결제대행사 승인·환불·응답 본문·중복 방지 키를 담는다.';

COMMENT ON COLUMN payments.payment_no IS '내부 결제 번호 유니크';

COMMENT ON COLUMN payments.order_id IS '가맹점 주문 식별자. 대행사 orderId와 맞추며 유일해야 한다.';

COMMENT ON COLUMN payments.payment_key IS '결제대행사가 내려준 결제 건 고유 키. 승인이 끝난 뒤 채운다.';

COMMENT ON COLUMN payments.order_name IS '주문명. 대행사 orderName에 대응한다.';

COMMENT ON COLUMN payments.supplied_amount IS '공급가액.';

COMMENT ON COLUMN payments.vat IS '부가세.';

COMMENT ON COLUMN payments.tax_free_amount IS '비과세 금액.';

COMMENT ON COLUMN payments.currency IS '통화 코드. ISO 4217 규칙을 따른다.';

COMMENT ON COLUMN payments.gateway_method IS '결제 수단 요약. 대행사 method에 대응한다.';

COMMENT ON COLUMN payments.gateway_type IS '결제 유형 코드. NORMAL 같은 값을 쓴다.';

COMMENT ON COLUMN payments.external_status IS '대행사가 내려준 결제 상태 문자열.';

COMMENT ON COLUMN payments.requested_at IS '결제 요청 시각.';

COMMENT ON COLUMN payments.last_transaction_key IS '마지막 거래 식별 키.';

COMMENT ON COLUMN payments.fail_code IS '실패 코드.';

COMMENT ON COLUMN payments.canceled_at IS '전액 취소 완료 시각 내부 마킹';

COMMENT ON COLUMN payments.cancel_amount IS '누적 취소 환불 금액';

COMMENT ON COLUMN payments.card_company IS '카드사 이름.';

COMMENT ON COLUMN payments.card_number IS '마스킹된 카드번호.';

COMMENT ON COLUMN payments.installment_plan_months IS '할부 개월 수';

COMMENT ON COLUMN payments.is_interest_free IS '무이자 여부';

COMMENT ON COLUMN payments.virtual_account_bank IS '가상계좌 은행';

COMMENT ON COLUMN payments.virtual_account_number IS '가상계좌 번호';

COMMENT ON COLUMN payments.virtual_account_due_date IS '가상계좌 입금 만료 시각';

COMMENT ON COLUMN payments.easy_pay_provider IS '간편결제 제공자.';

COMMENT ON COLUMN payments.raw_response_json IS '승인 또는 오류 응답 본문 JSON.';

COMMENT ON COLUMN payments.idempotency_key IS '승인 요청마다 다른 중복 방지 키. 유일해야 한다.';

COMMENT ON TABLE payment_logs IS '결제 승인·취소·서버 알림 요청과 응답, 오류를 남긴다.';

COMMENT ON COLUMN payment_logs.id IS '로그 PK';

COMMENT ON COLUMN payment_logs.payment_id IS 'payments.id FK 삭제 시 NULL';

COMMENT ON COLUMN payment_logs.order_id IS '주문 식별자 검색용.';

COMMENT ON COLUMN payment_logs.payment_key IS '결제대행사가 내려준 결제 건 고유 키';

COMMENT ON COLUMN payment_logs.log_type IS 'CONFIRM_*/CANCEL_*/WEBHOOK_*/MOCK_WEBHOOK/SYSTEM';

COMMENT ON COLUMN payment_logs.step IS 'CLIENT / SERVER / TOSS_API';

COMMENT ON COLUMN payment_logs.request_url IS '호출 URL 경로';

COMMENT ON COLUMN payment_logs.http_method IS 'HTTP 메서드';

COMMENT ON COLUMN payment_logs.http_status IS 'HTTP 응답 상태 코드';

COMMENT ON COLUMN payment_logs.request_body IS '요청 본문 JSON 등';

COMMENT ON COLUMN payment_logs.response_body IS '응답 본문 JSON 등';

COMMENT ON COLUMN payment_logs.error_code IS '에러 코드';

COMMENT ON COLUMN payment_logs.error_message IS '에러 메시지';

COMMENT ON COLUMN payment_logs.stack_trace IS '예외 스택 내부 오류 시';

COMMENT ON COLUMN payment_logs.client_ip IS '클라이언트 IP';

COMMENT ON COLUMN payment_logs.user_agent IS 'User-Agent';

COMMENT ON COLUMN payment_logs.trace_id IS '요청 추적 ID X-Trace-Id 등';

COMMENT ON COLUMN payment_logs.created_at IS '생성 시각';

COMMENT ON COLUMN payment_logs.updated_at IS '수정 시각';

COMMENT ON TABLE payment_refunds IS '결제대행사 환불·취소 요청 이력. 고객 지원과 재시도 추적에 쓴다.';

COMMENT ON COLUMN payment_refunds.id IS '환불 이력 PK';

COMMENT ON COLUMN payment_refunds.payment_id IS 'payments.id FK';

COMMENT ON COLUMN payment_refunds.reservation_id IS 'reservations.id FK 조회 편의';

COMMENT ON COLUMN payment_refunds.cancel_amount IS '해당 요청 취소 환불 금액';

COMMENT ON COLUMN payment_refunds.cancel_reason IS '취소 사유. 사용자·운영·시스템이 남긴 문구.';

COMMENT ON COLUMN payment_refunds.status IS 'PENDING / SUCCEEDED / FAILED';

COMMENT ON COLUMN payment_refunds.requested_by IS 'USER / ADMIN / SYSTEM / WEBHOOK';

COMMENT ON COLUMN payment_refunds.external_transaction_key IS '대행사 거래 식별 키.';

COMMENT ON COLUMN payment_refunds.fail_code IS '실패 코드.';

COMMENT ON COLUMN payment_refunds.fail_message IS '실패 메시지.';

COMMENT ON COLUMN payment_refunds.idempotency_key IS '취소 요청 중복 방지 키. 유일해야 한다.';

COMMENT ON COLUMN payment_refunds.raw_response_json IS '취소 응답 본문 JSON.';

COMMENT ON COLUMN payment_refunds.created_at IS '생성 시각';

COMMENT ON COLUMN payment_refunds.updated_at IS '수정 시각';

COMMENT ON TABLE admin_audit_logs IS '관리자 운영 액션 감사 로그';

COMMENT ON COLUMN admin_audit_logs.id IS '로그 PK 자동 증가';

COMMENT ON COLUMN admin_audit_logs.admin_user_id IS '행동한 관리자 users.id FK';

COMMENT ON COLUMN admin_audit_logs.action_code IS '비즈니스 액션 코드 예 RESERVATION_CANCEL SLOTS_BULK_CREATE';

COMMENT ON COLUMN admin_audit_logs.target_type IS '대상 도메인 유형 예 RESERVATION PRODUCT RESERVATION_SLOT OPTION';

COMMENT ON COLUMN admin_audit_logs.target_id IS '대상 엔티티 PK 없으면 null';

COMMENT ON COLUMN admin_audit_logs.detail IS '추가 맥락 짧은 JSON 또는 문장 최대 2000자';

COMMENT ON COLUMN admin_audit_logs.created_at IS '기록 시각';

COMMENT ON INDEX idx_admin_audit_logs_created_at IS '최근 로그 목록 조회용';

COMMENT ON INDEX idx_admin_audit_logs_admin_user IS '관리자별 로그 조회용';

comment on table newsletters is '뉴스레터 마스터';

comment on column newsletters.slug is '공개 URL용 슬러그';

comment on column newsletters.title is '뉴스레터 제목';

comment on column newsletters.category_label is '관리 화면 카테고리 라벨';

comment on column newsletters.published_at is '게시일';

comment on column newsletters.image_url is '대표 이미지 URL';

comment on column newsletters.summary is '목록/공유용 요약';

comment on column newsletters.created_at is '생성 시각';

comment on column newsletters.updated_at is '마지막 수정 시각';

comment on table newsletter_tags is '뉴스레터 태그';

comment on column newsletter_tags.newsletter_id is 'FK → newsletters.id';

comment on column newsletter_tags.display_order is '표시 순서';

comment on column newsletter_tags.tag_name is '태그 문자열';

comment on column newsletter_tags.created_at is '생성 시각';

comment on column newsletter_tags.updated_at is '마지막 수정 시각';

comment on table newsletter_paragraphs is '뉴스레터 본문 문단';

comment on column newsletter_paragraphs.newsletter_id is 'FK → newsletters.id';

comment on column newsletter_paragraphs.display_order is '문단 순서';

comment on column newsletter_paragraphs.body is '본문 문단';

comment on column newsletter_paragraphs.created_at is '생성 시각';

comment on column newsletter_paragraphs.updated_at is '마지막 수정 시각';

comment on table email_subscriptions is '구독자 마스터 테이블 수신 동의/활성 상태 포함';

comment on column email_subscriptions.email is '구독자 이메일 전역 유일';

comment on column email_subscriptions.subscribed_newsletters is '뉴스레터 수신 여부';

comment on column email_subscriptions.subscribed_issues is '웹진/이슈 수신 여부';

comment on column email_subscriptions.consented_at is '수신 동의 시각';

comment on column email_subscriptions.subscribed_at is '구독 등록 시각';

comment on column email_subscriptions.subscription_source is '구독 유입 채널';

comment on column email_subscriptions.active is '활성 구독 상태';

comment on column email_subscriptions.created_at is '생성 시각';

comment on column email_subscriptions.updated_at is '마지막 수정 시각';

comment on table subscription_dispatch_histories is '콘텐츠 발송 이력 테이블';

comment on column subscription_dispatch_histories.content_type is '콘텐츠 유형 코드. NEWSLETTER, IDOLGLOW 등 서비스에서 정의한 값.';

comment on column subscription_dispatch_histories.content_slug is '콘텐츠 고유 slug/키';

comment on column subscription_dispatch_histories.content_title is '발송 당시 제목 스냅샷';

comment on column subscription_dispatch_histories.content_summary is '발송 당시 요약 스냅샷';

comment on column subscription_dispatch_histories.dispatch_channel is '발송 채널 코드. EMAIL 등.';

comment on column subscription_dispatch_histories.dispatch_status is '발송 상태 코드. SENT, FAILED 등.';

comment on column subscription_dispatch_histories.recipient_count is '발송 대상자 수';

comment on column subscription_dispatch_histories.content_created_at is '콘텐츠 원본 생성 시각';

comment on column subscription_dispatch_histories.dispatched_at is '실제 발송 시각';

comment on column subscription_dispatch_histories.created_at is '생성 시각';

comment on column subscription_dispatch_histories.updated_at is '마지막 수정 시각';

comment on table admin_audit_logs is '관리자 주요 행위에 대한 감사 로그';

comment on column admin_audit_logs.id is '감사 로그 PK';

comment on column admin_audit_logs.admin_user_id is '행위를 수행한 관리자 식별자. 운영 복구 단계에서는 FK를 지연 적용한다';

comment on column admin_audit_logs.action_code is '행위 코드. 예: RESERVATION_CANCEL, ISSUE_CREATE';

comment on column admin_audit_logs.target_type is '대상 도메인 유형. 예: RESERVATION, IDOLGLOW_ISSUE';

comment on column admin_audit_logs.target_id is '대상 엔티티 식별자';

comment on column admin_audit_logs.detail is '추가 설명 또는 JSON 스냅샷';

comment on column admin_audit_logs.created_at is '감사 로그 생성 시각';

comment on index idx_admin_audit_logs_created_at is '최신 감사 로그 목록 조회 최적화';

comment on index idx_admin_audit_logs_admin_user is '관리자별 감사 로그 조회 최적화';

comment on table idolglow_issues is '웹진 호 메타데이터';

comment on column idolglow_issues.slug is '호 공개 slug';

comment on column idolglow_issues.volume is '발행 호수';

comment on column idolglow_issues.issue_date is '발행일';

comment on column idolglow_issues.cover_image_url is '호 표지 이미지 URL';

comment on column idolglow_issues.teaser is '호 소개 문구';

comment on table idolglow_articles is '웹진 기사 메타데이터';

comment on column idolglow_articles.issue_id is '소속 웹진 호 FK';

comment on column idolglow_articles.slug is '기사 공개 slug';

comment on column idolglow_articles.title is '기사 제목';

comment on column idolglow_articles.kicker is '카테고리성 보조 제목';

comment on column idolglow_articles.summary is '목록/공유용 요약';

comment on column idolglow_articles.hero_image_url is '상세 상단 대표 이미지 URL';

comment on column idolglow_articles.card_image_url is '카드 목록용 이미지 URL';

comment on column idolglow_articles.category is '기사 분류';

comment on column idolglow_articles.format_label is '아티클 형식 라벨';

comment on column idolglow_articles.author_name is '작성자명';

comment on column idolglow_articles.author_email is '작성자 연락 이메일';

comment on column idolglow_articles.credit_line is '크레딧 라인';

comment on column idolglow_articles.highlight_quote is '강조 인용문';

comment on index idx_idolglow_articles_issue_id is '호별 기사 목록 조회 최적화';

comment on table idolglow_article_sections is '웹진 기사 본문 섹션';

comment on column idolglow_article_sections.article_id is '소속 기사 FK';

comment on column idolglow_article_sections.display_order is '본문 표시 순서';

comment on column idolglow_article_sections.heading is '섹션 제목';

comment on column idolglow_article_sections.body is '본문 내용';

comment on column idolglow_article_sections.note is '보충 메모 또는 각주';

comment on table idolglow_article_gallery_images is '웹진 기사 상세 갤러리 이미지';

comment on column idolglow_article_gallery_images.article_id is '소속 기사 FK';

comment on column idolglow_article_gallery_images.display_order is '갤러리 이미지 표시 순서';

comment on column idolglow_article_gallery_images.image_url is '갤러리 이미지 URL';

comment on table idolglow_article_tags is '웹진 기사 태그';

comment on column idolglow_article_tags.article_id is '소속 기사 FK';

comment on column idolglow_article_tags.display_order is '태그 표시 순서';

comment on column idolglow_article_tags.tag_name is '태그 문자열';

comment on table newsletters is '소식지 마스터';

comment on column newsletters.slug is '소식지 공개 slug';

comment on column newsletters.title is '소식지 제목';

comment on column newsletters.category_label is '관리 화면 분류 라벨';

comment on column newsletters.published_at is '게시일';

comment on column newsletters.image_url is '대표 이미지 URL';

comment on column newsletters.summary is '목록/공유용 요약';

comment on table newsletter_tags is '소식지 태그';

comment on column newsletter_tags.newsletter_id is '소속 소식지 FK';

comment on column newsletter_tags.display_order is '태그 표시 순서';

comment on column newsletter_tags.tag_name is '태그 문자열';

comment on table newsletter_paragraphs is '소식지 본문 문단';

comment on column newsletter_paragraphs.newsletter_id is '소속 소식지 FK';

comment on column newsletter_paragraphs.display_order is '문단 표시 순서';

comment on column newsletter_paragraphs.body is '본문 문단 내용';

comment on index idx_newsletters_published_at is '게시일 기준 소식지 정렬 최적화';

comment on table email_subscriptions is '이메일 구독 마스터';

comment on column email_subscriptions.email is '구독 이메일';

comment on column email_subscriptions.subscribed_newsletters is '소식지 수신 여부';

comment on column email_subscriptions.subscribed_issues is '호별보기 수신 여부';

comment on column email_subscriptions.consented_at is '개인정보 수집 및 활용 동의 시각';

comment on column email_subscriptions.subscribed_at is '구독 등록 시각';

comment on column email_subscriptions.subscription_source is '구독 유입 채널';

comment on column email_subscriptions.active is '활성 구독 여부';

comment on table subscription_dispatch_histories is '구독 콘텐츠 발송 이력';

comment on column subscription_dispatch_histories.content_type is '콘텐츠 유형. 예: NEWSLETTER, IDOLGLOW_ISSUE';

comment on column subscription_dispatch_histories.content_slug is '발송된 콘텐츠 slug';

comment on column subscription_dispatch_histories.content_title is '발송 시점의 콘텐츠 제목 스냅샷';

comment on column subscription_dispatch_histories.content_summary is '발송 시점의 요약 스냅샷';

comment on column subscription_dispatch_histories.dispatch_channel is '발송 채널. 현재 EMAIL';

comment on column subscription_dispatch_histories.dispatch_status is '발송 상태 또는 기록 상태';

comment on column subscription_dispatch_histories.recipient_count is '수신자 수';

comment on column subscription_dispatch_histories.content_created_at is '원본 콘텐츠 생성 시각';

comment on column subscription_dispatch_histories.dispatched_at is '발송 또는 기록 시각';

comment on index idx_email_subscriptions_active is '활성 구독자 조회 최적화';

comment on index idx_subscription_dispatch_histories_dispatched_at is '최신 발송 이력 조회 최적화';

comment on table tb_domain_list is '사이트·언어 도메인 목록. 배너·팝업·메인 이미지가 함께 참조한다.';

comment on column tb_domain_list.domain_id is '사이트 도메인 식별자. kr, en처럼 짧은 코드로 구분한다.';

comment on column tb_domain_list.domain_nm is '표시명';

comment on column tb_domain_list.domain_path is 'URL 경로 프리픽스 등';

comment on column tb_domain_list.domain_dc is '설명';

comment on column tb_domain_list.use_at is '사용 여부 Y/N';

comment on column tb_domain_list.actvty_at is '활성 여부 Y/N';

comment on column tb_domain_list.sort_seq is '정렬 순서';

comment on table tb_banner is '배너 관리';

comment on column tb_banner.banner_id is '배너 PK 애플리케이션에서 BNR_ 접두 + 타임스탬프 등';

comment on column tb_banner.domain_id is 'tb_domain_list 참조';

comment on column tb_banner.banner_nm is '배너명';

comment on column tb_banner.link_url is '클릭 시 이동 URL';

comment on column tb_banner.banner_image is '이미지 경로/URL';

comment on column tb_banner.banner_image_file is '원본 파일명 등';

comment on column tb_banner.banner_dc is '설명';

comment on column tb_banner.sort_ordr is '노출 정렬 순서';

comment on column tb_banner.reflct_at is '게시 반영 여부 Y/N';

comment on column tb_banner.frst_register_id is '최초 등록자';

comment on column tb_banner.frst_regist_pnttm is '최초 등록 일시';

comment on column tb_banner.last_updusr_id is '최종 수정자';

comment on column tb_banner.last_updt_pnttm is '최종 수정 일시';

comment on table tb_popup_manage is '팝업 관리';

comment on column tb_popup_manage.popup_id is '팝업 PK';

comment on column tb_popup_manage.domain_id is 'tb_domain_list 참조';

comment on column tb_popup_manage.popup_sj_nm is '팝업 제목';

comment on column tb_popup_manage.file_url is '링크 URL';

comment on column tb_popup_manage.link_target is 'a 태그 target _blank, _self 등';

comment on column tb_popup_manage.popup_img_path is '팝업 이미지 경로';

comment on column tb_popup_manage.popup_file_nm is '이미지 파일명';

comment on column tb_popup_manage.popup_vrticl_lc is '세로 위치';

comment on column tb_popup_manage.popup_width_lc is '가로 위치';

comment on column tb_popup_manage.popup_vrticl_size is '세로 크기 px';

comment on column tb_popup_manage.popup_width_size is '가로 크기 px';

comment on column tb_popup_manage.ntce_bgnde is '게시 시작 일시. 문자열로 저장하는 기존 운영 규격과 맞춘다';

comment on column tb_popup_manage.ntce_endde is '게시 종료일시';

comment on column tb_popup_manage.stopvew_setup_at is '다시보지 않기 설정 사용 여부 Y/N';

comment on column tb_popup_manage.ntce_at is '게시 알림 여부 Y/N';

comment on column tb_popup_manage.frst_register_id is '최초 등록자';

comment on column tb_popup_manage.frst_regist_pnttm is '최초 등록 일시';

comment on column tb_popup_manage.last_updusr_id is '최종 수정자';

comment on column tb_popup_manage.last_updt_pnttm is '최종 수정 일시';

comment on table tb_main_image is '메인 이미지 관리';

comment on column tb_main_image.image_id is '이미지 PK 애플리케이션에서 IMG_ 접두 등';

comment on column tb_main_image.domain_id is 'tb_domain_list 참조';

comment on column tb_main_image.image_nm is '이미지 제목';

comment on column tb_main_image.image is '이미지 경로나 URL. 기존 운영 스키마와 맞추기 위해 컬럼 이름을 image 로 둔다';

comment on column tb_main_image.image_file is '파일명';

comment on column tb_main_image.image_dc is '설명';

comment on column tb_main_image.link_url is '슬라이드 클릭 시 이동 경로';

comment on column tb_main_image.category_label is '슬라이드 분류. 메인, 이벤트, 할인, 공지';

comment on column tb_main_image.reflct_at is '게시 반영 여부 Y/N';

comment on column tb_main_image.frst_register_id is '최초 등록자';

comment on column tb_main_image.frst_regist_pnttm is '최초 등록 일시';

comment on column tb_main_image.last_updusr_id is '최종 수정자';

comment on column tb_main_image.last_updt_pnttm is '최종 수정 일시';

comment on table editor_documents is '마크다운 게시글 마스터';

comment on column editor_documents.id is '문서 UUID 기본키';

comment on column editor_documents.title is '제목 최대 120자';

comment on column editor_documents.author is '작성자 표시명';

comment on column editor_documents.markdown is '마크다운 본문';

comment on column editor_documents.tags_json is '태그 문자열 배열 JSON';

comment on column editor_documents.updated_at is '최종 수정 시각';

comment on column editor_documents.embedding is '8차원 근사 벡터 문자열';

comment on column editor_documents.publication_status is 'DRAFT 또는 PUBLISHED';

comment on column editor_documents.url_slug is '공개용 슬러그';

comment on column editor_documents.introduction is '목록 카드용 요약 또는 공지 첨부 메타데이터';

comment on column editor_documents.thumbnail_image_url is '썸네일 이미지 URL';

comment on column editor_documents.view_count is '게시 공개 문서 조회수 누적';

comment on table editor_assets is '에디터 이미지 업로드 메타';

comment on column editor_assets.id is '자산 UUID';

comment on column editor_assets.object_key is '스토리지 객체 키';

comment on column editor_assets.bucket_name is '버킷 이름';

comment on column editor_assets.original_file_name is '원본 파일명';

comment on column editor_assets.content_type is 'MIME 타입';

comment on column editor_assets.file_size is '바이트 크기';

comment on column editor_assets.uploaded_at is '업로드 시각';

COMMENT ON COLUMN users.role IS '권한 역할 USER: 일반, ADMIN: 관리자';

COMMENT ON COLUMN users.account_status IS '계정 승인·정지 상태 PENDING, APPROVED, REJECTED, SUSPENDED, WITHDRAWN';

COMMENT ON COLUMN users.platform_username IS '플랫폼 가입 시 로그인명 계정 복구 시 이메일과 함께 사용';

COMMENT ON COLUMN users.login_fail_count IS '연속 로그인 실패 횟수';

COMMENT ON COLUMN users.account_locked_at IS '계정 잠금 처리 시각';

COMMENT ON COLUMN users.password_changed_at IS '마지막 비밀번호 변경 시각';

COMMENT ON COLUMN users.last_password_change_date IS '당일 비밀번호 변경 횟수 집계 기준일';

COMMENT ON COLUMN users.password_change_daily_count IS '기준일 당일 비밀번호 변경 횟수';

COMMENT ON TABLE user_password_history IS '과거 비밀번호 해시 재사용 방지 조회용';

COMMENT ON COLUMN user_password_history.id IS '이력 행 PK';

COMMENT ON COLUMN user_password_history.user_id IS 'users.id FK';

COMMENT ON COLUMN user_password_history.password_hash IS 'BCrypt 등으로 인코딩된 비밀번호';

COMMENT ON COLUMN user_password_history.created_at IS '이력 저장 시각';

COMMENT ON COLUMN users.role IS '권한 역할 USER: 일반, ADMIN: 관리자';

COMMENT ON TABLE subscription_dispatch_schedules IS '구독 콘텐츠 자동 발송 스케줄 유형별 주기·시각';

COMMENT ON COLUMN subscription_dispatch_schedules.id IS '스케줄 행 PK';

COMMENT ON COLUMN subscription_dispatch_schedules.content_type IS '콘텐츠 유형 코드. 유형당 스케줄 행은 하나만 둔다.';

COMMENT ON COLUMN subscription_dispatch_schedules.frequency_type IS '반복 주기 유형. DAILY, WEEKLY, MONTHLY 등.';

COMMENT ON COLUMN subscription_dispatch_schedules.day_of_week IS '주간 등 주기에 따른 요일 애플리케이션 규약 문자열. 해당 없으면 NULL';

COMMENT ON COLUMN subscription_dispatch_schedules.dispatch_hour IS '발송 시각 시, 0–23';

COMMENT ON COLUMN subscription_dispatch_schedules.dispatch_minute IS '발송 시각 분, 0–59';

COMMENT ON COLUMN subscription_dispatch_schedules.active IS '스케줄 사용 여부 배치에서 false 행은 건너뜀';

COMMENT ON COLUMN subscription_dispatch_schedules.created_at IS '행 생성 시각';

COMMENT ON COLUMN subscription_dispatch_schedules.updated_at IS '마지막 수정 시각';

COMMENT ON INDEX idx_subscription_dispatch_schedules_active IS '활성 스케줄만 조회할 때 사용';

COMMENT ON TABLE auth_verification_audit_logs IS '인증·검증 이메일 코드 등 시도 감사 로그';

COMMENT ON COLUMN auth_verification_audit_logs.id IS '로그 PK 자동 증가';

COMMENT ON COLUMN auth_verification_audit_logs.verification_type IS '검증 유형 코드 서비스에서 정의한 문자열, 예: SIGNUP_EMAIL';

COMMENT ON COLUMN auth_verification_audit_logs.email IS '시도에 사용된 이메일 주소';

COMMENT ON COLUMN auth_verification_audit_logs.username IS '시도에 사용된 사용자명 또는 닉네임';

COMMENT ON COLUMN auth_verification_audit_logs.ip_address IS '요청 클라이언트 IP 주소';

COMMENT ON COLUMN auth_verification_audit_logs.success IS '검증 성공 여부 true 성공, false 실패';

COMMENT ON COLUMN auth_verification_audit_logs.detail IS '실패 사유·메모 등 부가 설명 최대 500자';

COMMENT ON COLUMN auth_verification_audit_logs.created_at IS '로그가 기록된 시각';

COMMENT ON INDEX idx_auth_verification_audit_logs_created_at IS '최근 검증 시도 목록 조회용';

COMMENT ON INDEX idx_auth_verification_audit_logs_type_created IS '유형별 최근 시도 조회용';

COMMENT ON TABLE signup_verification_tokens IS '가입·계정 확인용 검증 토큰 저장소';

COMMENT ON COLUMN signup_verification_tokens.id IS '행 PK';

COMMENT ON COLUMN signup_verification_tokens.token IS '클라이언트에 전달하는 불투명 토큰 유일';

COMMENT ON COLUMN signup_verification_tokens.type IS '검증 유형 코드. EMAIL_SIGNUP_VERIFY, ACCOUNT_CONFIRM 등 서비스에서 정의';

COMMENT ON COLUMN signup_verification_tokens.email IS '검증 대상 이메일';

COMMENT ON COLUMN signup_verification_tokens.username IS '표시용 사용자명·닉네임 있을 때만';

COMMENT ON COLUMN signup_verification_tokens.user_id IS '검증 완료 후 매핑된 사용자 PK';

COMMENT ON COLUMN signup_verification_tokens.status IS 'PENDING, VERIFIED, USED, REJECTED, EXPIRED';

COMMENT ON COLUMN signup_verification_tokens.requested_ip IS '토큰 발급 요청 IP';

COMMENT ON COLUMN signup_verification_tokens.confirmed_ip IS '토큰 검증 요청 IP';

COMMENT ON COLUMN signup_verification_tokens.expires_at IS '토큰 만료 시각';

COMMENT ON COLUMN signup_verification_tokens.created_at IS '레코드 생성 시각';

COMMENT ON COLUMN signup_verification_tokens.confirmed_at IS '검증 또는 사용 처리 시각';

COMMENT ON COLUMN signup_verification_tokens.detail IS '실패·거절 시 부가 설명';

COMMENT ON INDEX idx_signup_verification_tokens_email_type_status_created IS '이메일·유형·상태별 최신 토큰 조회용';

COMMENT ON COLUMN users.temporary_password_issued_at IS '플랫폼 임시 비밀번호를 마지막으로 발급한 시각. 미발급이면 NULL';

COMMENT ON COLUMN users.temporary_password_required IS '임시 비밀번호 발급 등으로 비밀번호 변경이 필요하면 true';

COMMENT ON COLUMN reservation_slots.admin_note IS '운영자 메모';

COMMENT ON COLUMN reservations.admin_memo IS '관리자 메모';

COMMENT ON COLUMN products.base_price IS '상품 기본가 옵션 합산과 별도';

COMMENT ON COLUMN products.is_recommended IS '관리자 추천 노출 여부';

COMMENT ON COLUMN products.recommendation_score IS '관리자 수동 추천 점수 높을수록 우선';

COMMENT ON TABLE product_latest_korea_recommendation IS 'latest-in-korea 추천 상품 수동 큐레이션 순서';

COMMENT ON COLUMN product_latest_korea_recommendation.display_order IS '화면 노출 순서 1부터 증가';

COMMENT ON COLUMN product_latest_korea_recommendation.product_id IS '추천 대상 상품 ID';

-- ----------------------------------------------------------------------------
-- [C] structured survey — 테이블·컬럼 코멘트
-- ----------------------------------------------------------------------------

COMMENT ON TABLE survey_form IS '설문지 메타 정보 제목/설명/활성 상태';

COMMENT ON COLUMN survey_form.id IS '설문지 PK';

COMMENT ON COLUMN survey_form.title IS '설문지 제목';

COMMENT ON COLUMN survey_form.description IS '설문지 설명';

COMMENT ON COLUMN survey_form.active IS '활성화 여부 true=현재 운영 설문';

COMMENT ON COLUMN survey_form.created_at IS '생성 시각';

COMMENT ON COLUMN survey_form.updated_at IS '수정 시각';

COMMENT ON TABLE survey_question IS '설문지에 속한 문항 정의';

COMMENT ON COLUMN survey_question.id IS '문항 PK';

COMMENT ON COLUMN survey_question.survey_form_id IS '소속 설문지 ID FK';

COMMENT ON COLUMN survey_question.display_order IS '설문 화면 노출 순서';

COMMENT ON COLUMN survey_question.title IS '문항 제목';

COMMENT ON COLUMN survey_question.description IS '문항 부가 설명';

COMMENT ON COLUMN survey_question.question_type IS '문항 타입 TEXT/SINGLE_CHOICE/MULTIPLE_CHOICE';

COMMENT ON COLUMN survey_question.required IS '필수 응답 여부';
COMMENT ON COLUMN survey_question.recommendation_signal IS '추천 신호 종류 CONCEPT/IDOL/PLACE/TAG. NULL이면 추천에 쓰지 않음';

COMMENT ON COLUMN survey_question.created_at IS '생성 시각';

COMMENT ON COLUMN survey_question.updated_at IS '수정 시각';

COMMENT ON TABLE survey_question_option IS '객관식 문항의 선택지 집합';

COMMENT ON COLUMN survey_question_option.id IS '선택지 PK';

COMMENT ON COLUMN survey_question_option.survey_question_id IS '소속 문항 ID FK';

COMMENT ON COLUMN survey_question_option.display_order IS '선택지 노출 순서';

COMMENT ON COLUMN survey_question_option.option_text IS '선택지 문구';

COMMENT ON COLUMN survey_question_option.created_at IS '생성 시각';

COMMENT ON COLUMN survey_question_option.updated_at IS '수정 시각';

COMMENT ON TABLE survey_submission IS '사용자 설문 제출 헤더';

COMMENT ON COLUMN survey_submission.id IS '제출 PK';

COMMENT ON COLUMN survey_submission.survey_form_id IS '응답한 설문지 ID FK';

COMMENT ON COLUMN survey_submission.user_id IS '응답 사용자 ID FK';

COMMENT ON COLUMN survey_submission.created_at IS '제출 생성 시각';

COMMENT ON COLUMN survey_submission.updated_at IS '제출 수정 시각';

COMMENT ON TABLE survey_answer IS '제출 내 문항별 응답 본문';

COMMENT ON COLUMN survey_answer.id IS '응답 PK';

COMMENT ON COLUMN survey_answer.survey_submission_id IS '소속 제출 ID FK';

COMMENT ON COLUMN survey_answer.survey_question_id IS '응답 대상 문항 ID FK';

COMMENT ON COLUMN survey_answer.answer_text IS '주관식 응답 텍스트';

COMMENT ON COLUMN survey_answer.created_at IS '생성 시각';

COMMENT ON COLUMN survey_answer.updated_at IS '수정 시각';

COMMENT ON TABLE survey_answer_option IS '객관식/복수선택 응답의 선택값';

COMMENT ON COLUMN survey_answer_option.id IS '선택 응답 PK';

COMMENT ON COLUMN survey_answer_option.survey_answer_id IS '소속 응답 ID FK';

COMMENT ON COLUMN survey_answer_option.display_order IS '선택 순서 복수선택 지원';

COMMENT ON COLUMN survey_answer_option.option_text IS '선택된 문구 스냅샷';

COMMENT ON COLUMN survey_answer_option.created_at IS '생성 시각';

COMMENT ON COLUMN survey_answer_option.updated_at IS '수정 시각';

COMMENT ON COLUMN products.is_recommended IS '관리자 추천 노출 여부';

COMMENT ON COLUMN products.recommendation_score IS '관리자 수동 추천 점수 높을수록 우선';

COMMENT ON COLUMN user_survey.visit_start_time IS '방문 희망 시작 시각 HH:mm, 예: 09:00';

COMMENT ON COLUMN user_survey.visit_end_time IS '방문 희망 종료 시각 HH:mm, 예: 24:00';

COMMENT ON COLUMN survey_form.status IS '설문 진행 상태 PLANNED=계획, SCHEDULED=예정, IN_PROGRESS=진행';

COMMENT ON COLUMN survey_form.primary_category IS '설문 1뎁스 카테고리';

COMMENT ON COLUMN survey_form.secondary_category IS '설문 2뎁스 카테고리';

COMMENT ON TABLE survey_form_description IS '설문 설명 마크다운 본문';

COMMENT ON COLUMN survey_form_description.survey_form_id IS '소속 설문지 ID FK';

COMMENT ON COLUMN survey_form_description.markdown IS '설문 설명 마크다운';

COMMENT ON TABLE survey_form_description_tag IS '설문 설명 태그 목록';

COMMENT ON COLUMN survey_form_description_tag.survey_form_description_id IS '소속 설문 설명 ID FK';

COMMENT ON COLUMN survey_form_description_tag.display_order IS '태그 노출 순서';

COMMENT ON COLUMN survey_form_description_tag.tag_name IS '태그명';

COMMENT ON COLUMN survey_form.status IS '설문 진행 상태 SCHEDULED=예정, IN_PROGRESS=진행, COMPLETED=완료';

COMMENT ON TABLE toss_billing_methods IS '글로우패스 카드 자동결제 수단. 카드번호 원문과 씨브이씨는 미저장';

COMMENT ON COLUMN toss_billing_methods.id IS '결제수단 기본키';

COMMENT ON COLUMN toss_billing_methods.user_id IS '회원 아이디. 한 사용자에 활성 수단 1개 권장';

COMMENT ON COLUMN toss_billing_methods.customer_key IS '토스 구매자 식별키. idolglow-user-회원아이디 형식';

COMMENT ON COLUMN toss_billing_methods.billing_key IS '토스 빌링키. 카드 대신 자동결제에 쓰는 값. 이후 암호화하여 저장';

COMMENT ON COLUMN toss_billing_methods.card_company IS '카드사명 표시용. 예: 현대, 국민';

COMMENT ON COLUMN toss_billing_methods.card_number IS '마스킹된 카드번호. 예: 43301234****123*';

COMMENT ON COLUMN toss_billing_methods.card_type IS '카드 종류. 예: 신용, 체크';

COMMENT ON COLUMN toss_billing_methods.owner_type IS '소유 구분. 예: 개인, 법인';

COMMENT ON COLUMN toss_billing_methods.authenticated_at IS '토스 카드 인증 등록 완료 시각';

COMMENT ON COLUMN toss_billing_methods.active IS '현재 사용 중 여부. 재등록 시 기존 행은 비활성';

COMMENT ON COLUMN toss_billing_methods.created_at IS '행 생성 시각';

COMMENT ON COLUMN toss_billing_methods.updated_at IS '행 수정 시각';

COMMENT ON TABLE toss_billing_subscriptions IS '글로우패스 월간 구독. 회원과 요금제 조합당 1건';

COMMENT ON COLUMN toss_billing_subscriptions.id IS '구독 기본키';

COMMENT ON COLUMN toss_billing_subscriptions.user_id IS '회원 아이디';

COMMENT ON COLUMN toss_billing_subscriptions.billing_method_id IS '결제에 쓸 결제수단 아이디 외래키';

COMMENT ON COLUMN toss_billing_subscriptions.plan_code IS '요금제 코드. 현재 월간 고정';

COMMENT ON COLUMN toss_billing_subscriptions.order_name IS '토스와 영수증 주문명. 예: 아이돌글로우 월간 구독';

COMMENT ON COLUMN toss_billing_subscriptions.amount IS '매월 청구 금액 원 단위. 기본 4900';

COMMENT ON COLUMN toss_billing_subscriptions.status IS '상태. 활성, 일시중지, 해지예약, 해지완료';

COMMENT ON COLUMN toss_billing_subscriptions.next_billing_at IS '다음 자동결제 예정 시각. 스케줄러 도래 판단 기준';

COMMENT ON COLUMN toss_billing_subscriptions.last_charged_at IS '최근 결제 성공 시각';

COMMENT ON COLUMN toss_billing_subscriptions.created_at IS '행 생성 시각';

COMMENT ON COLUMN toss_billing_subscriptions.updated_at IS '행 수정 시각';

COMMENT ON TABLE toss_billing_charges IS '빌링 자동결제 회차별 승인 이력. 주문번호로 이중청구 방지';

COMMENT ON COLUMN toss_billing_charges.id IS '회차 결제 기본키';

COMMENT ON COLUMN toss_billing_charges.user_id IS '회원 아이디';

COMMENT ON COLUMN toss_billing_charges.subscription_id IS '소속 구독 아이디. 단건 테스트 결제는 비울 수 있음';

COMMENT ON COLUMN toss_billing_charges.billing_method_id IS '실제 청구에 사용한 결제수단 아이디 외래키';

COMMENT ON COLUMN toss_billing_charges.order_id IS '주문번호. 구독회차는 구독아이디와 연월, 단건은 임의값';

COMMENT ON COLUMN toss_billing_charges.order_name IS '해당 회차 주문명';

COMMENT ON COLUMN toss_billing_charges.amount IS '이 회차 청구 금액 원 단위';

COMMENT ON COLUMN toss_billing_charges.payment_key IS '토스 결제키. 승인 성공 시 저장';

COMMENT ON COLUMN toss_billing_charges.status IS '상태. 대기, 성공, 실패';

COMMENT ON COLUMN toss_billing_charges.raw_response IS '토스 에이피아이 원문 응답. 디버깅과 대사에 사용';

COMMENT ON COLUMN toss_billing_charges.fail_message IS '실패 시 사용자와 운영 안내 메시지';

COMMENT ON COLUMN toss_billing_charges.approved_at IS '토스 승인 완료 시각';

COMMENT ON COLUMN toss_billing_charges.created_at IS '회차 행 생성 시각. 대기 상태로 먼저 저장하는 시점';

COMMENT ON COLUMN toss_billing_charges.updated_at IS '행 수정 시각';

COMMENT ON COLUMN toss_billing_subscriptions.fail_count IS '연속 결제 실패 횟수. 1회는 하루 뒤, 2회는 이틀 뒤 재시도, 3회는 일시중지';

COMMENT ON COLUMN toss_billing_subscriptions.retry_at IS '다음 재시도 시각. 비어 있으면 다음결제일 기준으로 도래 판단';

COMMENT ON COLUMN toss_billing_subscriptions.ends_at IS '해지 예약 시 혜택 유지 종료 시각. 보통 다음 결제일. 이후 해지완료';

COMMENT ON COLUMN reservations.membership_discount IS '글로우패스 멤버 할인액 원 단위. 비멤버는 0, 멤버는 정상가에서 실결제액을 뺀 값';

COMMENT ON TABLE shedlock IS '스케줄러 분산 락';

COMMENT ON COLUMN shedlock.name IS '잠금 이름. 예: 토스빌링자동결제';

COMMENT ON COLUMN shedlock.lock_until IS '이 시각까지 락 유효. 만료 후 다른 노드가 획득 가능';

COMMENT ON COLUMN shedlock.locked_at IS '락을 잡은 시각';

COMMENT ON COLUMN shedlock.locked_by IS '락을 잡은 호스트 또는 인스턴스 식별자';

COMMENT ON COLUMN toss_billing_methods.billing_key IS '토스 빌링키 암호화 저장값. 평문 카드정보 대체값';

COMMENT ON COLUMN toss_billing_methods.billing_key_hash IS '빌링키 평문 해시. 암호문이 매번 달라도 동일 키 중복 등록 방지';

-- =============================================================================
-- 토스 빌링 테이블·컬럼 주석 보강 포스트그레스
-- -----
-- 목적
-- - 이미 적용된 스키마에 컬럼 역할 주석을 재부여
-- =============================================================================

COMMENT ON TABLE toss_billing_methods IS '글로우패스 카드 자동결제 수단. 카드번호 원문과 씨브이씨는 미저장';

COMMENT ON COLUMN toss_billing_methods.id IS '결제수단 기본키';

COMMENT ON COLUMN toss_billing_methods.user_id IS '회원 아이디. 한 사용자에 활성 수단 1개 권장';

COMMENT ON COLUMN toss_billing_methods.customer_key IS '토스 구매자 식별키. idolglow-user-회원아이디 형식';

COMMENT ON COLUMN toss_billing_methods.billing_key IS '토스 빌링키 암호화 저장값. 평문 카드정보 대체값';

COMMENT ON COLUMN toss_billing_methods.billing_key_hash IS '빌링키 평문 해시. 동일 키 중복 등록 방지';

COMMENT ON COLUMN toss_billing_methods.card_company IS '카드사명 표시용. 예: 현대, 국민';

COMMENT ON COLUMN toss_billing_methods.card_number IS '마스킹된 카드번호. 예: 43301234****123*';

COMMENT ON COLUMN toss_billing_methods.card_type IS '카드 종류. 예: 신용, 체크';

COMMENT ON COLUMN toss_billing_methods.owner_type IS '소유 구분. 예: 개인, 법인';

COMMENT ON COLUMN toss_billing_methods.authenticated_at IS '토스 카드 인증 등록 완료 시각';

COMMENT ON COLUMN toss_billing_methods.active IS '현재 사용 중 여부. 재등록 시 기존 행은 비활성';

COMMENT ON COLUMN toss_billing_methods.created_at IS '행 생성 시각';

COMMENT ON COLUMN toss_billing_methods.updated_at IS '행 수정 시각';

COMMENT ON TABLE toss_billing_subscriptions IS '글로우패스 월간 구독. 회원과 요금제 조합당 1건';

COMMENT ON COLUMN toss_billing_subscriptions.id IS '구독 기본키';

COMMENT ON COLUMN toss_billing_subscriptions.user_id IS '회원 아이디';

COMMENT ON COLUMN toss_billing_subscriptions.billing_method_id IS '결제에 쓸 결제수단 아이디 외래키';

COMMENT ON COLUMN toss_billing_subscriptions.plan_code IS '요금제 코드. 현재 월간 고정';

COMMENT ON COLUMN toss_billing_subscriptions.order_name IS '토스와 영수증 주문명. 예: 아이돌글로우 월간 구독';

COMMENT ON COLUMN toss_billing_subscriptions.amount IS '매월 청구 금액 원 단위. 기본 4900';

COMMENT ON COLUMN toss_billing_subscriptions.status IS '상태. 활성, 일시중지, 해지예약, 해지완료';

COMMENT ON COLUMN toss_billing_subscriptions.next_billing_at IS '다음 자동결제 예정 시각. 스케줄러 도래 판단 기준';

COMMENT ON COLUMN toss_billing_subscriptions.last_charged_at IS '최근 결제 성공 시각';

COMMENT ON COLUMN toss_billing_subscriptions.fail_count IS '연속 결제 실패 횟수. 1회는 하루 뒤, 2회는 이틀 뒤 재시도, 3회는 일시중지';

COMMENT ON COLUMN toss_billing_subscriptions.retry_at IS '다음 재시도 시각. 비어 있으면 다음결제일 기준 도래';

COMMENT ON COLUMN toss_billing_subscriptions.ends_at IS '해지 예약 시 혜택 유지 종료 시각. 이후 해지완료';

COMMENT ON COLUMN toss_billing_subscriptions.created_at IS '행 생성 시각';

COMMENT ON COLUMN toss_billing_subscriptions.updated_at IS '행 수정 시각';

COMMENT ON TABLE toss_billing_charges IS '빌링 자동결제 회차별 승인 이력. 주문번호로 이중청구 방지';

COMMENT ON COLUMN toss_billing_charges.id IS '회차 결제 기본키';

COMMENT ON COLUMN toss_billing_charges.user_id IS '회원 아이디';

COMMENT ON COLUMN toss_billing_charges.subscription_id IS '소속 구독 아이디. 단건 테스트 결제는 비울 수 있음';

COMMENT ON COLUMN toss_billing_charges.billing_method_id IS '실제 청구에 사용한 결제수단 아이디 외래키';

COMMENT ON COLUMN toss_billing_charges.order_id IS '주문번호. 구독회차는 구독아이디와 연월, 단건은 임의값';

COMMENT ON COLUMN toss_billing_charges.order_name IS '해당 회차 주문명';

COMMENT ON COLUMN toss_billing_charges.amount IS '이 회차 청구 금액 원 단위';

COMMENT ON COLUMN toss_billing_charges.payment_key IS '토스 결제키. 승인 성공 시 저장';

COMMENT ON COLUMN toss_billing_charges.status IS '상태. 대기, 성공, 실패';

COMMENT ON COLUMN toss_billing_charges.raw_response IS '토스 에이피아이 원문 응답. 디버깅과 대사에 사용';

COMMENT ON COLUMN toss_billing_charges.fail_message IS '실패 시 사용자와 운영 안내 메시지';

COMMENT ON COLUMN toss_billing_charges.approved_at IS '토스 승인 완료 시각';

COMMENT ON COLUMN toss_billing_charges.created_at IS '회차 행 생성 시각. 대기 상태로 먼저 저장하는 시점';

COMMENT ON COLUMN toss_billing_charges.updated_at IS '행 수정 시각';

COMMENT ON TABLE shedlock IS '스케줄러 분산 락';

COMMENT ON COLUMN shedlock.name IS '잠금 이름. 예: 토스빌링자동결제';

COMMENT ON COLUMN shedlock.lock_until IS '이 시각까지 락 유효. 만료 후 다른 노드가 획득 가능';

COMMENT ON COLUMN shedlock.locked_at IS '락을 잡은 시각';

COMMENT ON COLUMN shedlock.locked_by IS '락을 잡은 호스트 또는 인스턴스 식별자';

COMMENT ON COLUMN reservations.membership_discount IS '글로우패스 멤버 할인액 원 단위. 비멤버는 0, 멤버는 정상가에서 실결제액을 뺀 값';

COMMENT ON COLUMN toss_billing_methods.user_id IS '회원 아이디. 활성 카드는 사용자당 여러 장 가능';

COMMENT ON COLUMN toss_billing_methods.active IS '삭제하지 않은 사용 가능 카드 여부. 여러 장 동시 활성 가능';

COMMENT ON COLUMN toss_billing_methods.is_default IS '구독 자동결제에 쓸 기본 수단 여부';

COMMENT ON TABLE toss_billing_charge_attempts IS '빌링 회차 내 카드별 결제 시도 이력';

COMMENT ON COLUMN toss_billing_charge_attempts.id IS '회차 결제 시도 기본키';

COMMENT ON COLUMN toss_billing_charge_attempts.charge_id IS '소속 청구 회차 아이디 외래키';

COMMENT ON COLUMN toss_billing_charge_attempts.billing_method_id IS '이번 시도에 사용한 결제수단 아이디 외래키';

COMMENT ON COLUMN toss_billing_charge_attempts.attempt_no IS '회차 내 시도 순번. 1부터 증가';

COMMENT ON COLUMN toss_billing_charge_attempts.toss_order_id IS '토스에 보낸 주문번호. 회차 orderId에 시도 번호를 붙인 값';

COMMENT ON COLUMN toss_billing_charge_attempts.payment_key IS '토스 결제키. 승인 성공 시 저장';

COMMENT ON COLUMN toss_billing_charge_attempts.status IS '상태. 대기, 성공, 실패';

COMMENT ON COLUMN toss_billing_charge_attempts.fail_message IS '실패 시 안내 메시지';

COMMENT ON COLUMN toss_billing_charge_attempts.raw_response IS '토스 에이피아이 원문 응답';

COMMENT ON COLUMN toss_billing_charge_attempts.approved_at IS '토스 승인 완료 시각';

COMMENT ON COLUMN toss_billing_charge_attempts.created_at IS '시도 행 생성 시각';

COMMENT ON COLUMN toss_billing_charge_attempts.updated_at IS '행 수정 시각';

COMMENT ON COLUMN payments.status IS '결제 상태. CONFIRMING은 토스 승인 호출 중·결과 미확인';

COMMENT ON TABLE toss_billing_customers IS '글로우패스 토스 구매자 키. 사용자당 UUID 1개';

COMMENT ON COLUMN toss_billing_customers.id IS '구매자 키 기본키';

COMMENT ON COLUMN toss_billing_customers.user_id IS '회원 아이디. 사용자당 1건';

COMMENT ON COLUMN toss_billing_customers.customer_key IS '토스 구매자 식별키. UUID 형식. 기존 카드 키와 별도';

COMMENT ON COLUMN toss_billing_customers.created_at IS '행 생성 시각';

COMMENT ON COLUMN payments.status IS 'PENDING 대기, CONFIRMING 승인 처리 중, SUCCEEDED 성공, FAILED 실패, CANCELED 취소, EXPIRED 만료, REFUNDED 전액환불, PARTIAL_CANCELED 부분취소, REFUNDING 환불 처리 중';

COMMENT ON COLUMN payment_refunds.first_requested_at IS '환불 첫 요청 시각. 기존 행은 created_at으로 채운다. NULL 허용.';

COMMENT ON COLUMN toss_billing_methods.deletion_status IS '빌링키 삭제 상태. ACTIVE, DELETE_PENDING, DELETED, DELETE_FAILED';

COMMENT ON COLUMN toss_billing_methods.deletion_requested_at IS '사용자가 카드 삭제를 요청한 시각';

COMMENT ON COLUMN toss_billing_methods.deletion_completed_at IS '토스 삭제 성공 또는 이미 없음으로 확정한 시각';

COMMENT ON COLUMN toss_billing_methods.deletion_last_attempt_at IS '토스 삭제 API를 마지막으로 호출한 시각';

COMMENT ON COLUMN toss_billing_methods.deletion_attempt_count IS '토스 삭제 API 호출 횟수';

COMMENT ON COLUMN toss_billing_methods.deletion_failure_message IS '확정 거절 시 안내 메시지. 500자 이내';

COMMENT ON COLUMN subscription_dispatch_histories.dispatch_status IS '발송 상태. RECORDED, SENDING, SENT, PARTIAL_FAILED, FAILED';

COMMENT ON COLUMN subscription_dispatch_histories.success_count IS '수신자별 발송 성공 수';

COMMENT ON COLUMN subscription_dispatch_histories.failure_count IS '수신자별 발송 실패 수';

COMMENT ON COLUMN subscription_dispatch_histories.last_attempt_at IS '마지막으로 발송을 시도한 시각. 오래되면 안 보낸 수신자만 이어서 보낸다';

COMMENT ON TABLE subscription_dispatch_recipients IS '구독 발송 수신자별 결과';

COMMENT ON COLUMN subscription_dispatch_recipients.dispatch_id IS '구독 발송 이력 ID';

COMMENT ON COLUMN subscription_dispatch_recipients.email IS '수신 이메일';

COMMENT ON COLUMN subscription_dispatch_recipients.status IS '수신자 상태. SENT, FAILED, SKIPPED';

COMMENT ON COLUMN subscription_dispatch_recipients.sent_at IS '발송에 성공한 시각';

COMMENT ON COLUMN subscription_dispatch_recipients.error IS '실패 원인. 1000자 이내';

COMMENT ON COLUMN subscription_dispatch_recipients.skip_reason IS '건너뛴 이유. NO_PRODUCTS 보낼 상품 없음';

COMMENT ON TABLE product_recommendation_mail_subscriptions IS '상품 추천 메일 수신 동의. 회원당 1건';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.user_id IS '회원 아이디 외래키. 회원당 1행';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.active IS '수신 중 여부. 수신 거부하면 false';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.preferred_basis IS '추천 기준. AUTO 설문 있으면 취향, 없으면 인기순. POPULAR 인기순만';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.consented_at IS '광고성 정보 수신 동의 시각';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.consent_source IS '동의한 화면. MY_SURVEY 회원 설문, MYPAGE 마이페이지';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.token_version IS '수신 거부 링크 토큰 버전. 다시 구독하면 1 올려 예전 링크를 무효로 함';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.unsubscribed_at IS '수신 거부 시각';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.last_sent_at IS '마지막 추천 메일 발송 시각';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.last_sent_product_ids IS '바로 전 메일에 넣은 상품 아이디. 쉼표 구분';

COMMENT ON COLUMN product_recommendation_mail_subscriptions.consent_reminded_at IS '마지막 수신 동의 상태 안내 시각. 2년마다 안내';

COMMENT ON INDEX idx_product_reco_mail_subscriptions_active IS '수신 중인 추천 메일 구독 조회용';

COMMENT ON TABLE mail_send_logs IS '메일 발송 기록. 보내는 모든 메일 한 통당 1건. 90일 보관';

COMMENT ON COLUMN mail_send_logs.mail_kind IS '메일 종류. PRODUCT_RECOMMENDATION, NEWSLETTER, IDOLGLOW, UNSUBSCRIBE_CONFIRM, CONSENT_REMINDER, AUTH, PAYMENT, OTHER';

COMMENT ON COLUMN mail_send_logs.recipient_email IS '수신 이메일 원문. 관리자 검색용이며 API 응답에서는 가림';

COMMENT ON COLUMN mail_send_logs.subject IS '메일 제목. 500자 이내';

COMMENT ON COLUMN mail_send_logs.html_body IS 'HTML 본문. 링크 토큰은 token=*** 로 가림. 인증 메일은 저장하지 않음';

COMMENT ON COLUMN mail_send_logs.text_body IS '텍스트 본문. 링크 토큰은 token=*** 로 가림. 인증 메일은 저장하지 않음';

COMMENT ON COLUMN mail_send_logs.status IS '발송 결과. SENT, FAILED, SKIPPED';

COMMENT ON COLUMN mail_send_logs.error IS '실패 원인. 500자 이내';

COMMENT ON COLUMN mail_send_logs.dispatch_id IS '구독 발송 이력 ID. 예약 발송에 속한 메일만 채움';

COMMENT ON COLUMN mail_send_logs.sent_at IS '발송에 성공한 시각';

COMMENT ON COLUMN mail_send_logs.created_at IS '기록 시각. 보관 기간 기준';

COMMENT ON INDEX idx_mail_send_logs_created IS '기간 조회와 보관 기간 정리용';

COMMENT ON INDEX idx_mail_send_logs_kind_created IS '종류별 최근 기록 조회용';

COMMENT ON INDEX idx_mail_send_logs_dispatch IS '발송 이력별 대표 메일 조회용';

COMMENT ON TABLE event_master IS '공연 대표 식별자. 공급처가 달라도 같은 공연은 한 행';

COMMENT ON COLUMN event_master.global_id IS '글로벌 공연 ID. UUID';

COMMENT ON COLUMN event_master.title IS '대표 제목';

COMMENT ON COLUMN event_master.normalized_title IS '매칭용 제목. 괄호·공백·기호를 뺀 값';

COMMENT ON COLUMN event_master.start_date IS '대표 시작일';

COMMENT ON COLUMN event_master.end_date IS '대표 종료일';

COMMENT ON COLUMN event_master.venue IS '대표 장소';

COMMENT ON COLUMN event_master.normalized_venue IS '매칭용 장소';

COMMENT ON COLUMN event_master.status IS '대표 상태. ACTIVE(사용 중), MERGED(다른 대표 공연에 병합됨)';

COMMENT ON COLUMN event_master.merged_into IS '병합됐을 때 이어받은 글로벌 공연 ID. ACTIVE면 비움';

COMMENT ON COLUMN event_master.meta_version IS '메타 버전. 생성·수정·병합·번역 변경마다 1 증가, 소비자가 순서 역전을 버리는 기준';

COMMENT ON TABLE event_source_ref IS '공급처 공연 원본과 글로벌 식별자 매칭';

COMMENT ON COLUMN event_source_ref.source IS '공급처 코드. KOPIS_PBLPRFR, SEOUL_SJW_PERFORM 등';

COMMENT ON COLUMN event_source_ref.source_id IS '공급처 공연 ID';

COMMENT ON COLUMN event_source_ref.global_id IS '확정(CONFIRMED)된 글로벌 공연 ID. CANDIDATE·CONFLICT는 사람이 승인하기 전까지 비움';

COMMENT ON COLUMN event_source_ref.match_status IS '매칭 상태. CONFIRMED, CANDIDATE, CONFLICT';

COMMENT ON COLUMN event_source_ref.match_score IS '매칭 점수. 100이면 제목·기간·장소 일치';

COMMENT ON COLUMN event_source_ref.matched_at IS '마지막으로 매칭한 시각';

COMMENT ON COLUMN event_source_ref.raw_hash IS '공급처 원본 해시. 바뀌면 다시 매칭';

COMMENT ON COLUMN event_source_ref.raw_payload IS '공급처에서 받은 원본 스냅샷';

COMMENT ON TABLE event_collect_log IS '공연 공급처 수집 결과';

COMMENT ON COLUMN event_collect_log.status IS '수집 상태. SUCCESS(정상), PARTIAL(일부 호출 실패로 일부만 수집), FAILED(실패)';

COMMENT ON COLUMN event_collect_log.item_count IS '이번 수집에서 저장을 시도한 건수';

COMMENT ON COLUMN event_collect_log.error_message IS '실패 원인. 1000자 이내';

COMMENT ON TABLE event_translation IS '공연 언어별 제목·소개';

COMMENT ON COLUMN event_translation.global_id IS '글로벌 공연 ID';

COMMENT ON COLUMN event_translation.locale IS '언어 코드. ko, en, ja, zh';

COMMENT ON COLUMN event_translation.title IS '해당 언어 제목';

COMMENT ON COLUMN event_translation.synopsis IS '해당 언어 소개. 없으면 비움';

COMMENT ON COLUMN event_translation.origin IS '출처. PROVIDER, MANUAL, MACHINE. MACHINE은 노출하지 않음';

COMMENT ON COLUMN event_translation.updated_at IS '마지막으로 번역을 바꾼 시각';

COMMENT ON TABLE event_translation_attempt IS '공연 AI 제목 번역 실패 기록';

COMMENT ON COLUMN event_translation_attempt.global_id IS '글로벌 공연 ID';

COMMENT ON COLUMN event_translation_attempt.locale IS '언어 코드. en, ja, zh';

COMMENT ON COLUMN event_translation_attempt.fail_count IS '연속 실패 횟수. 번역 행이 저장되면 기록째 지운다';

COMMENT ON COLUMN event_translation_attempt.last_reason IS '마지막 실패 이유. 검사 코드를 쉼표로 이은 값, 응답이 없으면 NO_RESPONSE. 200자까지';

COMMENT ON COLUMN event_translation_attempt.last_failed_at IS '마지막 실패 시각. 실패한 공연끼리 오래된 순서로 다시 시도한다';

COMMENT ON COLUMN event_translation_attempt.updated_at IS '마지막으로 바꾼 시각';

COMMENT ON COLUMN users.role IS '권한 역할. USER 일반, ADMIN 관리자, OPERATOR 운영 변경 요청, APPROVER 승인';

COMMENT ON TABLE ops_change_request IS '운영 변경 요청. 승인 뒤에만 적용하고 되돌릴 수 있다';

COMMENT ON COLUMN ops_change_request.type IS '변경 종류. EVENT_MATCH_MERGE(원본을 글로벌 공연에 연결), EVENT_MASTER_MERGE(글로벌 공연끼리 병합) 등';

COMMENT ON COLUMN ops_change_request.target IS '변경 대상. 공연 병합은 공급처|공급처ID';

COMMENT ON COLUMN ops_change_request.payload IS '요청 내용. JSON';

COMMENT ON COLUMN ops_change_request.requested_by IS '요청자. 사용자 ID 또는 에이전트 이름';

COMMENT ON COLUMN ops_change_request.requested_by_kind IS '요청자 종류. USER, AGENT';

COMMENT ON COLUMN ops_change_request.status IS '상태. REQUESTED, APPROVED, REJECTED, APPLIED, REVERTED';

COMMENT ON COLUMN ops_change_request.before_snapshot IS '적용 직전 상태. 되돌리기에서 복구';

COMMENT ON COLUMN ops_change_request.approved_by IS '승인자 사용자 ID';

COMMENT ON COLUMN ops_change_request.applied_at IS '적용 시각';

COMMENT ON TABLE glow_community_posts IS 'GLOW 지역사회 게시글';

COMMENT ON COLUMN glow_community_posts.user_id IS '작성 회원 users.id';

COMMENT ON COLUMN glow_community_posts.tag IS '말머리. TALK 토크, QUESTION 질문, TRAVEL 나의 여행 계획';

COMMENT ON COLUMN glow_community_posts.title IS '제목. 150자 이내';

COMMENT ON COLUMN glow_community_posts.content_markdown IS '마크다운 원문 본문';

COMMENT ON COLUMN glow_community_posts.like_count IS '좋아요 수';

COMMENT ON COLUMN glow_community_posts.comment_count IS '삭제되지 않은 댓글과 답글 수';

COMMENT ON COLUMN glow_community_posts.report_count IS '신고한 회원 수';

COMMENT ON COLUMN glow_community_posts.last_reported_at IS '마지막 신고 시각';

COMMENT ON COLUMN glow_community_posts.blinded IS '블라인드 여부. 작성자와 관리자만 볼 수 있음';

COMMENT ON COLUMN glow_community_posts.blinded_at IS '블라인드 시각';

COMMENT ON COLUMN glow_community_posts.blind_reason IS '블라인드 사유. 자동 또는 관리자 입력';

COMMENT ON COLUMN glow_community_posts.deleted_at IS '작성자가 삭제한 시각. 비어 있으면 게시 중';

COMMENT ON TABLE glow_community_likes IS 'GLOW 지역사회 게시글 좋아요. 회원당 글마다 1건';

COMMENT ON TABLE glow_community_reports IS 'GLOW 지역사회 게시글 신고. 회원당 글마다 1건';

COMMENT ON COLUMN glow_community_reports.reason IS '신고 사유. 비워도 됨';

COMMENT ON TABLE content_comments IS '콘텐츠 공용 댓글과 답글. 회원의 나의 리뷰로 모아 보여 줌';

COMMENT ON COLUMN content_comments.target_type IS '대상 유형. NOTICE, EVENT 는 받지 않음';

COMMENT ON COLUMN content_comments.target_key IS '대상 키. 게시글이면 게시글 ID';

COMMENT ON COLUMN content_comments.target_title IS '작성 시점의 대상 제목';

COMMENT ON COLUMN content_comments.target_path IS '대상 화면 경로. / 로 시작하고 /admin 은 받지 않음';

COMMENT ON COLUMN content_comments.content_markdown IS '마크다운 본문. 5000자 이내, 이미지는 URL 로 참조';

COMMENT ON COLUMN content_comments.parent_id IS '부모 댓글 ID. 최상위면 비움';

COMMENT ON COLUMN content_comments.root_id IS '최상위 댓글 ID. 최상위면 비움';

COMMENT ON COLUMN content_comments.depth IS '깊이. 최상위 1, 최대 5';

COMMENT ON COLUMN content_comments.deleted_at IS '삭제 시각. 답글이 있으면 자리만 남김';

COMMENT ON TABLE user_content_views IS '회원별 최근 본 콘텐츠. 회원당 최근 200건';

COMMENT ON COLUMN user_content_views.content_type IS '콘텐츠 유형. NOTICE, EVENT 는 받지 않음';

COMMENT ON COLUMN user_content_views.content_key IS '콘텐츠 키';

COMMENT ON COLUMN user_content_views.title IS '콘텐츠 제목. 비어 오면 경로';

COMMENT ON COLUMN user_content_views.path IS '화면 경로. / 로 시작하고 /admin 은 받지 않음';

COMMENT ON COLUMN user_content_views.image_url IS '대표 이미지 주소. http(s) 주소나 / 로 시작하는 경로';

COMMENT ON COLUMN user_content_views.viewed_at IS '마지막으로 본 시각';

COMMENT ON TABLE content_likes IS '콘텐츠 공용 좋아요. 회원당 콘텐츠마다 1건';

COMMENT ON COLUMN content_likes.user_id IS '누른 회원 users.id';

COMMENT ON COLUMN content_likes.target_type IS '대상 유형. ARTICLE, EVENT_INFO, PRODUCT_REVIEW, CONTENT_COMMENT';

COMMENT ON COLUMN content_likes.target_key IS '대상 키. 트렌드 기사는 호슬러그/기사슬러그, 행사는 공급처:콘텐츠ID, 그 밖은 ID';

COMMENT ON COLUMN content_likes.created_at IS '생성 시각';

COMMENT ON COLUMN content_likes.updated_at IS '수정 시각';

COMMENT ON TABLE content_translation IS '콘텐츠 언어별 번역. 검사와 검수를 거친 것만 화면에 보인다';

COMMENT ON COLUMN content_translation.content_type IS '콘텐츠 유형. NOTICE, EVENT, PRODUCT, ARTICLE, GUIDE_PLACE, ARCHIVE_COURSE, GLOW_COMMUNITY_POST, CONTENT_COMMENT, PRODUCT_REVIEW, COUPON';

COMMENT ON COLUMN content_translation.content_key IS '콘텐츠 키. 공지·이벤트는 문서 UUID, 트렌드 기사는 호슬러그/기사슬러그, 그 밖은 ID';

COMMENT ON COLUMN content_translation.locale IS '번역 언어. en, ja, zh';

COMMENT ON COLUMN content_translation.source_hash IS '번역할 때 쓴 원문 해시. 원문이 바뀌면 다시 번역';

COMMENT ON COLUMN content_translation.status IS '번역 상태. PENDING, VISIBLE, REVIEW, FAILED, SKIPPED';

COMMENT ON COLUMN content_translation.priority IS '처리 우선순위. 사용자가 보는 중이면 높다';

COMMENT ON COLUMN content_translation.fields_json IS '번역된 항목 JSON';

COMMENT ON COLUMN content_translation.origin IS '번역 출처. MACHINE, MANUAL';

COMMENT ON COLUMN content_translation.model IS '번역에 쓴 AI 공급자';

COMMENT ON COLUMN content_translation.prompt_version IS '번역 지시문 버전';

COMMENT ON COLUMN content_translation.check_notes IS '검사에서 걸린 규칙 목록';

COMMENT ON COLUMN content_translation.attempts IS '실패한 번역 시도 수';

COMMENT ON COLUMN content_translation.next_attempt_at IS '다음 재시도 시각';

COMMENT ON COLUMN content_translation.report_count IS '번역 오류 신고 수';

COMMENT ON COLUMN content_translation.translated_at IS '번역한 시각';

COMMENT ON COLUMN content_translation.reviewed_by IS '승인하거나 고친 관리자 users.id';

COMMENT ON COLUMN content_translation.reviewed_at IS '승인하거나 고친 시각';

COMMENT ON TABLE translation_glossary_term IS '번역 용어집. 고유명사를 정해진 대로 번역한다';

COMMENT ON COLUMN translation_glossary_term.source_term IS '원문 용어';

COMMENT ON COLUMN translation_glossary_term.locale IS '적용 언어. KEEP 은 *';

COMMENT ON COLUMN translation_glossary_term.target_term IS '고정 번역어. KEEP 이면 비움';

COMMENT ON COLUMN translation_glossary_term.mode IS '용어 방식. FIXED, KEEP';

COMMENT ON TABLE translation_report IS '번역 오류 신고. 쌓이면 번역을 숨기고 검수 대기로 돌린다';

COMMENT ON COLUMN translation_report.translation_id IS '신고한 번역 content_translation.id';

COMMENT ON COLUMN translation_report.user_id IS '신고한 회원 users.id';

COMMENT ON TABLE partner_client IS '대외 파트너. 키로 공연 메타 API를 호출한다';

COMMENT ON COLUMN partner_client.name IS '파트너 이름';

COMMENT ON COLUMN partner_client.key_hash IS '파트너 키 SHA-256 해시. 원문은 저장하지 않음';

COMMENT ON COLUMN partner_client.locales IS '계약 언어. 쉼표로 구분, 예: en,ja';

COMMENT ON COLUMN partner_client.rate_limit_per_minute IS '분당 호출 한도';

COMMENT ON COLUMN partner_client.enabled IS '사용 여부. false면 403';

COMMENT ON TABLE partner_call_log IS '파트너 호출 기록';

COMMENT ON COLUMN partner_call_log.partner_id IS '호출한 파트너 ID';

COMMENT ON COLUMN partner_call_log.path IS '호출 경로';

COMMENT ON COLUMN partner_call_log.status IS '응답 상태 코드. 200, 400, 403, 429 등';

COMMENT ON COLUMN partner_call_log.item_count IS '응답에 담은 공연 수';

COMMENT ON COLUMN partner_call_log.called_at IS '호출 시각';

COMMENT ON INDEX idx_event_master_updated_global IS '파트너 변경분 피드 커서 조회용';

COMMENT ON INDEX idx_partner_call_log_partner_called IS '파트너별 최근 호출 조회용';

COMMENT ON TABLE event_outbox IS '보낼 공연 메타 변경 이벤트. 공연을 바꾼 트랜잭션에서 같이 저장';

COMMENT ON COLUMN event_outbox.event_id IS '이벤트 ID. UUID, 소비자 중복 판정 기준';

COMMENT ON COLUMN event_outbox.aggregate_id IS '글로벌 공연 ID. Kafka 메시지 키';

COMMENT ON COLUMN event_outbox.event_type IS '변경 종류. CREATED, UPDATED, MERGED, RESTORED, TRANSLATION_CHANGED';

COMMENT ON COLUMN event_outbox.meta_version IS '이 변경 뒤의 공연 메타 버전';

COMMENT ON COLUMN event_outbox.payload IS '보낼 메시지 JSON. 바뀐 필드와 공연 스냅샷 포함';

COMMENT ON COLUMN event_outbox.schema_version IS '메시지 형식 버전';

COMMENT ON COLUMN event_outbox.sent_at IS 'Kafka로 보낸 시각. 비어 있으면 아직 안 보냄';

COMMENT ON TABLE consumed_event IS '소비자별로 처리한 이벤트. 같은 이벤트를 한 번만 반영';

COMMENT ON COLUMN consumed_event.consumer_name IS '소비자 이름. event-meta-projection, event-meta-interest-alert';

COMMENT ON COLUMN consumed_event.event_id IS '처리한 이벤트 ID';

COMMENT ON COLUMN consumed_event.processed_at IS '처리 시각';

COMMENT ON COLUMN consumed_event.result IS '처리 결과. APPLIED 반영, STALE 옛 버전이라 버림, IGNORED 알림 대상 아님';

COMMENT ON TABLE event_meta_projection IS '검색·파트너용 공연 메타 읽기 모델. Kafka 소비자가 갱신';

COMMENT ON COLUMN event_meta_projection.meta_version IS '반영한 메타 버전. 이보다 낮은 이벤트는 버림';

COMMENT ON COLUMN event_meta_projection.status IS '공연 상태. ACTIVE, MERGED';

COMMENT ON COLUMN event_meta_projection.merged_into IS '병합됐을 때 이어받은 글로벌 공연 ID';

COMMENT ON TABLE event_read_route IS '파트너 공연 조회를 읽는 곳. 관리자가 전환하고 복귀함';
COMMENT ON COLUMN event_read_route.scope IS '읽기 경로를 바꾸는 범위. PARTNER_FEED 파트너 공연 조회';
COMMENT ON COLUMN event_read_route.source IS '읽는 곳. ORIGINAL 원본 표, PROJECTION 조회용 표';
COMMENT ON COLUMN event_read_route.version IS '바뀐 횟수. 감사 기록의 전환과 복귀 건수와 같음';
COMMENT ON COLUMN event_read_route.created_at IS '행 생성 시각';
COMMENT ON COLUMN event_read_route.updated_at IS '마지막으로 바뀐 시각';

COMMENT ON TABLE event_interest IS '사용자가 관심 등록한 공연';

COMMENT ON COLUMN event_interest.user_id IS '사용자 ID';

COMMENT ON COLUMN event_interest.global_id IS '관심 등록한 글로벌 공연 ID';

COMMENT ON INDEX idx_event_outbox_unsent IS '안 보낸 행 순서 조회와 보낸 행 정리용';

COMMENT ON INDEX idx_event_interest_global IS '공연별 관심 사용자 조회용';

COMMENT ON TABLE event_meta_dead_letter IS 'Kafka 소비자가 3번 연속 실패한 공연 메타 이벤트';

COMMENT ON COLUMN event_meta_dead_letter.consumer_name IS '실패한 소비자 이름. event-meta-projection, event-meta-interest-alert';

COMMENT ON COLUMN event_meta_dead_letter.event_id IS '이벤트 ID. 메시지를 읽지 못하면 unreadable-파티션-오프셋';

COMMENT ON COLUMN event_meta_dead_letter.payload IS '실패한 메시지 JSON 원문';

COMMENT ON COLUMN event_meta_dead_letter.error_type IS '마지막 실패 예외 종류';

COMMENT ON COLUMN event_meta_dead_letter.failed_at IS '실패 목록에 남긴 시각';

COMMENT ON COLUMN event_meta_dead_letter.reprocessed_at IS '관리 API로 다시 처리한 시각. 비어 있으면 아직 안 함';

COMMENT ON INDEX idx_event_meta_dead_letter_pending IS '다시 처리하지 않은 실패 메시지 조회용';

COMMENT ON COLUMN event_collect_log.collected_at_tz IS '수집 시각을 어느 나라 시간인지까지 함께 저장하는 칸. 2단계부터 서버가 옛 칸과 함께 적고, 4단계에서 이 칸을 읽도록 바꾼 뒤, 5단계에서 옛 칸 collected_at을 지운다';

COMMENT ON TABLE event_external_id IS '대표 공연에 관리자가 붙인 국제 표준 번호';

COMMENT ON COLUMN event_external_id.global_id IS '번호를 붙인 대표 공연';

COMMENT ON COLUMN event_external_id.scheme IS '번호 체계. 지금은 WIKIDATA만 직접 붙인다';

COMMENT ON COLUMN event_external_id.external_id IS '그 체계에서 쓰는 번호. 위키데이터는 Q로 시작한다';

COMMENT ON INDEX idx_event_external_id_global IS '공연 하나에 붙은 외부 번호를 찾을 때 쓴다';

COMMENT ON TABLE event_session IS '대표 공연 아래 날짜와 시각 단위 회차';

COMMENT ON COLUMN event_session.source_ref_id IS '회차가 매달린 공급처 원본';

COMMENT ON COLUMN event_session.starts_at IS '회차 시작 시각. 어느 나라 시간인지까지 함께 저장한다';

COMMENT ON COLUMN event_session.status IS '회차 상태. SCHEDULED는 예정, CANCELLED는 취소';

COMMENT ON COLUMN event_source_ref.schedule_guidance IS 'KOPIS 상세의 공연 시간 안내 문장';

COMMENT ON COLUMN event_source_ref.schedule_hash IS '공연 시간 안내를 읽을 때의 원본 내용 지문. 원본이 바뀌면 다시 읽는다';

COMMENT ON COLUMN event_source_ref.session_horizon IS '회차를 어느 날짜까지 만들어 두었는지';

COMMENT ON INDEX idx_event_session_starts IS '회차를 날짜 순서로 찾을 때 쓴다';

COMMENT ON COLUMN products.wish_count IS '이 상품을 찜한 수. 찜 추가·취소·회원 탈퇴 때 서버가 함께 바꾼다. 0 이상';

COMMENT ON COLUMN products.review_count IS '숨기지 않은 리뷰 수. 리뷰 작성·삭제·숨김·숨김 해제 때 서버가 함께 바꾼다. 0 이상';

COMMENT ON COLUMN products.rating_sum IS '숨기지 않은 리뷰 별점(1~5)의 합. 평균 별점은 rating_sum / review_count 로 계산한다. 0 이상';

COMMENT ON INDEX idx_products_popularity IS '상품 인기순 정렬(찜 수, 평균 별점, 리뷰 수, ID)에 쓴다';

COMMENT ON COLUMN users.joined_at IS '회원 가입 시각. 처음 저장할 때 정하고 바꾸지 않는다. 이 칸이 생기기 전 가입한 회원은 비어 있고 신규 가입 집계에서 빠진다';

COMMENT ON TABLE site_visitors IS '사이트 방문자. 서버가 준 무작위 식별값 하나가 한 줄이다';

COMMENT ON COLUMN site_visitors.visitor_id IS '방문자 식별값. 쿠키 ig_vid 에 담은 소문자 UUID 36자. 사람을 알아보는 정보와 이어지지 않는다';

COMMENT ON COLUMN site_visitors.first_visit_date IS '처음 방문한 서울 날짜. 바꾸지 않는다. 신규 방문자 판단에 쓴다';

COMMENT ON COLUMN site_visitors.last_visit_date IS '마지막으로 방문한 서울 날짜. 365일 지나면 이 줄을 지운다';

COMMENT ON TABLE site_daily_visits IS '하루 방문. 방문자 하나의 서울 날짜 하루가 한 줄이다. 90일 지나면 지운다';

COMMENT ON COLUMN site_daily_visits.visitor_id IS '방문자 식별값';

COMMENT ON COLUMN site_daily_visits.visit_date IS '방문한 서울 날짜';

COMMENT ON COLUMN site_daily_visits.user_id IS '그날 로그인 상태로 들어온 회원 번호. 처음 채운 값은 바꾸지 않는다. 비로그인 방문이면 비어 있다';

COMMENT ON COLUMN site_daily_visits.ip_address IS '그날 처음 들어온 요청의 IP. 믿는 프록시가 넘긴 값만 따른다. IPv6 까지 45자';

COMMENT ON TABLE server_metric_snapshots IS '5분마다 남기는 서버 점검 기록. 7일 지나면 지운다';

COMMENT ON COLUMN server_metric_snapshots.measured_at IS '점검한 시각';

COMMENT ON COLUMN server_metric_snapshots.overall_status IS '전체 상태. UP, DEGRADED, DOWN';

COMMENT ON COLUMN server_metric_snapshots.db_status IS '데이터베이스 상태. UP, DOWN';

COMMENT ON COLUMN server_metric_snapshots.db_response_ms IS '데이터베이스 연결 확인에 걸린 밀리초';

COMMENT ON COLUMN server_metric_snapshots.minio_status IS 'MinIO 상태. UP, DOWN, NOT_CONFIGURED';

COMMENT ON COLUMN server_metric_snapshots.minio_response_ms IS 'MinIO 버킷 확인에 걸린 밀리초. 설정이 없으면 비어 있다';

COMMENT ON COLUMN server_metric_snapshots.http_request_count IS '직전 점검 뒤 이 서버가 보낸 HTTP 응답 수';

COMMENT ON COLUMN server_metric_snapshots.http_error_count IS '그 가운데 상태 코드 500 이상 응답 수';

COMMENT ON COLUMN products.event_starts_on IS '이벤트 시작일 Asia/Seoul 기준, 이 날짜를 포함한다. 이벤트를 끄면 비어 있다';

COMMENT ON COLUMN products.event_ends_on IS '이벤트 종료일 Asia/Seoul 기준, 이 날짜를 포함한다. 시작일과 같거나 뒤';

COMMENT ON COLUMN products.event_price_type IS '이벤트 가격 방식 DISCOUNT_RATE 할인율 또는 FIXED_BASE_PRICE 이벤트 기본가';

COMMENT ON COLUMN products.event_discount_rate IS '이벤트 할인율 1~99 정수. DISCOUNT_RATE 일 때만 있다. 원 미만은 버린다';

COMMENT ON COLUMN products.event_base_price IS '이벤트 기본가 원. FIXED_BASE_PRICE 일 때만 있다. 0 이상, 상품 기본가보다 작다';

COMMENT ON TABLE lucky_draws IS '예약 판매 화면의 응모 행사. 정한 시각에 서버가 자동으로 추첨한다';

COMMENT ON COLUMN lucky_draws.title IS '행사 제목. 1~100자';

COMMENT ON COLUMN lucky_draws.prize_name IS '경품 이름. 1~100자';

COMMENT ON COLUMN lucky_draws.prize_description IS '경품 설명. 1~1000자';

COMMENT ON COLUMN lucky_draws.winner_count IS '당첨자 수. 1~10';

COMMENT ON COLUMN lucky_draws.entry_starts_at IS '응모 시작 시각 Asia/Seoul, 이 시각을 포함한다';

COMMENT ON COLUMN lucky_draws.entry_ends_at IS '응모 종료 시각 Asia/Seoul, 이 시각은 포함하지 않는다';

COMMENT ON COLUMN lucky_draws.draw_at IS '추첨 시각 Asia/Seoul. 응모 종료와 같거나 뒤';

COMMENT ON COLUMN lucky_draws.draw_seed IS '추첨에 쓴 난수 씨앗. 같은 씨앗과 응모권으로 결과를 다시 계산할 수 있다';

COMMENT ON COLUMN lucky_draws.drawn_at IS '추첨을 마친 시각. 비어 있으면 아직 추첨 전';

COMMENT ON TABLE lucky_draw_entries IS '회원의 하루 한 번 응모 기록';

COMMENT ON COLUMN lucky_draw_entries.entry_date IS '응모한 날짜 Asia/Seoul';

COMMENT ON COLUMN lucky_draw_entries.entered_at IS '응모한 시각 Asia/Seoul';

COMMENT ON TABLE lucky_draw_tickets IS '추첨 순간의 회원별 응모권. 결과를 다시 계산할 때 쓴다';

COMMENT ON COLUMN lucky_draw_tickets.entry_count IS '응모 수';

COMMENT ON COLUMN lucky_draw_tickets.purchase_count IS '응모 기간에 결제를 마친 이벤트 상품 예약 수';

COMMENT ON COLUMN lucky_draw_tickets.tickets IS '응모권. 응모 수 + 가산 결제 수 × 10';

COMMENT ON TABLE lucky_draw_winners IS '추첨 당첨자';

COMMENT ON COLUMN lucky_draw_winners.winner_order IS '뽑힌 순서. 1부터';

COMMENT ON TABLE lucky_draw_admin_locks IS '응모 추첨 관리자 등록·수정 잠금';

COMMENT ON COLUMN lucky_draw_admin_locks.id IS '잠금 행 번호. 항상 1';

COMMENT ON COLUMN user_oauths.account_name IS '네이버 회원이름. 네이버 로그인 때마다 최신 값으로 덮어씀';

COMMENT ON COLUMN user_oauths.gender IS '네이버 성별 코드. M 남, F 여, U 알 수 없음';

COMMENT ON COLUMN user_oauths.age_range IS '네이버 연령대. 예: 20-29';

COMMENT ON CONSTRAINT uk_user_oauths_provider_provider_id ON user_oauths IS '같은 제공자의 같은 회원번호는 SNS 연결 한 줄만 허용';

-- 글로우패스 이용권 변경과 적립금 설명
COMMENT ON TABLE toss_billing_plan_changes IS '글로우패스 이용권 즉시 변경 기록. 차액 계산 값과 카드 결제·적립 결과를 남김';

COMMENT ON COLUMN toss_billing_plan_changes.from_cycle_months IS '바꾸기 전 이용 기간 개월 수';

COMMENT ON COLUMN toss_billing_plan_changes.to_cycle_months IS '바꾼 뒤 이용 기간 개월 수. 3, 6, 12';

COMMENT ON COLUMN toss_billing_plan_changes.period_end_at IS '바꾸기 전 다음 결제일. 같은 회차의 중복 변경을 막는 기준';

COMMENT ON COLUMN toss_billing_plan_changes.period_days IS '바꾸기 전 회차의 전체 일수. 한국 시각 날짜 기준';

COMMENT ON COLUMN toss_billing_plan_changes.remaining_days IS '바꾸는 날을 뺀 남은 일수';

COMMENT ON COLUMN toss_billing_plan_changes.remaining_value IS '현재 회차 이용권 금액 중 남은 값. 원 단위, 원 아래 버림';

COMMENT ON COLUMN toss_billing_plan_changes.new_amount IS '새 이용권 금액. 원 단위';

COMMENT ON COLUMN toss_billing_plan_changes.credit_used IS '상향 변경에서 먼저 쓴 적립금';

COMMENT ON COLUMN toss_billing_plan_changes.credit_added IS '하향 변경에서 새로 쌓은 적립금';

COMMENT ON COLUMN toss_billing_plan_changes.card_amount IS '카드로 결제한 정산 금액. 100원 미만이면 0';

COMMENT ON COLUMN toss_billing_plan_changes.charge_id IS '카드 결제 회차 아이디. 카드 결제가 없으면 비움';

COMMENT ON COLUMN toss_billing_plan_changes.status IS '변경 상태. PENDING 결제 결과 대기, DONE 완료, FAILED 결제 실패로 변경 안 함';

COMMENT ON COLUMN toss_billing_subscriptions.credit_amount IS '남은 적립금 원 단위. 다음 정기결제에서 먼저 뺌';

COMMENT ON COLUMN toss_billing_charges.credit_used IS '이 회차가 쓴 적립금 원 단위. 결제 성공 뒤 구독 적립금에서 뺌';

COMMENT ON COLUMN reservations.booking_channel IS '예약 경로. NORMAL 일반 결제창, QUICK_BOOK 기본 카드 바로 예약(결제 뒤 30분 바로 취소), AUTO_PICK 자동 담기(결제 뒤 2시간 바로 취소)';

COMMENT ON TABLE survey_auto_pick_settings IS '설문 추천 자동 담기 회원 설정';
COMMENT ON COLUMN survey_auto_pick_settings.user_id IS '회원 아이디. 회원당 한 줄';
COMMENT ON COLUMN survey_auto_pick_settings.enabled IS '자동 담기 켜짐 여부';
COMMENT ON COLUMN survey_auto_pick_settings.max_price IS '자동 예약 예산 상한 원 단위. 회원 가격이 이 값 이하일 때만 결제';
COMMENT ON TABLE survey_auto_pick_products IS '자동 담기 대상 추천 상품';
COMMENT ON COLUMN survey_auto_pick_products.setting_id IS '자동 담기 설정 아이디 외래키';
COMMENT ON COLUMN survey_auto_pick_products.product_id IS '대상 상품 아이디 외래키. 설정당 1개 이상 10개 이하';
COMMENT ON TABLE survey_auto_pick_candidates IS '자동 담기 결제 예정 후보. 회원과 슬롯마다 한 줄';
COMMENT ON COLUMN survey_auto_pick_candidates.user_id IS '회원 아이디';
COMMENT ON COLUMN survey_auto_pick_candidates.product_id IS '상품 아이디';
COMMENT ON COLUMN survey_auto_pick_candidates.reservation_slot_id IS '예약 슬롯 아이디 외래키';
COMMENT ON COLUMN survey_auto_pick_candidates.status IS '후보 상태. SCHEDULED 결제 예정, PROCESSING 결제 중, SKIPPED 건너뜀, BOOKED 예약 완료, FAILED 결제 안 함';
COMMENT ON COLUMN survey_auto_pick_candidates.member_open_at IS '슬롯 회원 오픈 시각';
COMMENT ON COLUMN survey_auto_pick_candidates.scheduled_charge_at IS '결제 예정 시각. 회원 오픈 시각 + 10분';
COMMENT ON COLUMN survey_auto_pick_candidates.fail_reason IS '결제하지 않은 이유. DISABLED, NOT_MEMBER, NO_BILLING_METHOD, OVER_BUDGET, MONTHLY_LIMIT, SLOT_UNAVAILABLE, PAYMENT_FAILED';
COMMENT ON COLUMN survey_auto_pick_candidates.reservation_id IS '자동 예약 아이디. 예약이 생기면 채움';

-- 빌링 회차 취소 중 상태 설명
COMMENT ON COLUMN toss_billing_charges.status IS '상태. PENDING 대기, DONE 성공, FAILED 실패, CANCELING 취소 중이라 토스 결과 확인 전, CANCELED 취소 완료';

-- 빌링 회차 취소 거래 키 설명
COMMENT ON COLUMN toss_billing_charges.cancel_transaction_key IS '토스 취소 거래 키. 취소를 마칠 때 토스 응답에서 채우고 이미 취소된 응답처럼 키가 없으면 비워 둠';

-- 구독 해지 요청 시각 설명
COMMENT ON COLUMN toss_billing_subscriptions.cancel_requested_at IS '해지 요청 시각. 해지 예약이나 회차 환불로 바로 해지할 때 남기고 철회해도 지우지 않음. 해지 예약 뒤 바로 해지되면 처음 시각 유지';

-- 시간 칸 찜 설명
COMMENT ON TABLE slot_wishes IS '회원의 예약 시간 칸 찜. 상품 찜과 섞어 나의 Glow 갤러리에 보임';
COMMENT ON COLUMN slot_wishes.user_id IS 'users.id';
COMMENT ON COLUMN slot_wishes.reservation_slot_id IS 'reservation_slots.id. 시간 칸을 지우면 함께 지움';
COMMENT ON COLUMN slot_wishes.created_at IS '찜한 시각. 갤러리 최신순 기준';
COMMENT ON COLUMN slot_wishes.updated_at IS '행 수정 시각';

COMMENT ON TABLE comment_dislikes IS '회원의 댓글 싫어요. 좋아요는 content_likes 에 두고 한 회원은 한 댓글에 둘 중 하나만 둠';
COMMENT ON COLUMN comment_dislikes.user_id IS 'users.id';
COMMENT ON COLUMN comment_dislikes.comment_id IS 'content_comments.id. 댓글을 지우면 함께 지움';
COMMENT ON COLUMN comment_dislikes.created_at IS '싫어요를 누른 시각';
COMMENT ON COLUMN comment_dislikes.updated_at IS '행 수정 시각';
COMMENT ON TABLE comment_reports IS '회원의 댓글 신고. 같은 회원은 같은 댓글을 한 번만 신고함';
COMMENT ON COLUMN comment_reports.comment_id IS 'content_comments.id. 댓글을 지우면 함께 지움';
COMMENT ON COLUMN comment_reports.user_id IS '신고한 회원 users.id';
COMMENT ON COLUMN comment_reports.reason IS '신고 사유. 앞뒤 공백을 뺀 뒤 200자 이하, 비면 NULL';
COMMENT ON COLUMN comment_reports.created_at IS '신고 시각';
COMMENT ON COLUMN comment_reports.updated_at IS '행 수정 시각';
COMMENT ON COLUMN content_comments.report_count IS '신고한 회원 수. 3건이 되면 자동으로 가림';
COMMENT ON COLUMN content_comments.blinded IS '신고로 가린 댓글 여부. 글쓴이와 관리자만 본문을 봄';
COMMENT ON COLUMN content_comments.blinded_at IS '가린 시각. 가림을 풀면 비움';

COMMENT ON TABLE event_info_wishes IS '회원의 공연 정보 찜. 찜할 때 받은 제목, 이미지, 기간을 그대로 남김';
COMMENT ON COLUMN event_info_wishes.user_id IS 'users.id';
COMMENT ON COLUMN event_info_wishes.event_key IS '공연 키. 출처:콘텐츠ID 모양, 200자 이하';
COMMENT ON COLUMN event_info_wishes.title IS '찜할 때 받은 공연 제목. 앞뒤 공백을 뺀 1~200자';
COMMENT ON COLUMN event_info_wishes.image_url IS '대표 이미지 주소. http 또는 https 500자 이하, 없으면 비움';
COMMENT ON COLUMN event_info_wishes.starts_on IS '공연 시작일. 모르면 비움';
COMMENT ON COLUMN event_info_wishes.ends_on IS '공연 종료일. 이 날짜까지 진행 중, 비면 끝나지 않은 공연으로 봄';
COMMENT ON COLUMN event_info_wishes.created_at IS '찜한 시각. 갤러리 최신순 기준';
COMMENT ON COLUMN event_info_wishes.updated_at IS '행 수정 시각';
COMMENT ON TABLE lucky_draw_wishes IS '회원의 응모 행사 찜. 행사를 지우면 함께 지움';
COMMENT ON COLUMN lucky_draw_wishes.user_id IS 'users.id';
COMMENT ON COLUMN lucky_draw_wishes.lucky_draw_id IS 'lucky_draws.id';
COMMENT ON COLUMN lucky_draw_wishes.created_at IS '찜한 시각. 갤러리 최신순 기준';
COMMENT ON COLUMN lucky_draw_wishes.updated_at IS '행 수정 시각';

-- 상품 판매 기간
COMMENT ON COLUMN products.sale_starts_at IS '판매 시작 일시 Asia/Seoul 기준 분 단위. 비어 있으면 늘 판매 중';
COMMENT ON COLUMN products.sale_ends_at IS '판매 종료 일시 Asia/Seoul 기준 분 단위. 이 시각 뒤 1분까지 구매를 받는다';

-- 상품 허용 인원·허용 개수
COMMENT ON COLUMN products.product_kind IS '상품 종류. PLACE 장소는 칸마다 허용 인원, GOODS 물건은 상품 전체 허용 개수로 판다';
COMMENT ON COLUMN products.slot_capacity IS '새로 만드는 시간 칸의 허용 인원. 수정하면 기존 칸에도 같이 맞춘다. 1~10000';
COMMENT ON COLUMN products.per_member_limit IS '한 회원이 같은 칸 또는 같은 물건 상품에 가질 수 있는 잡아 둔 수와 확정 수 합의 최대. 1~10000';
COMMENT ON COLUMN products.precautions IS '상품 주의사항 글. 앞뒤 공백을 뺀 1~2000자, 코드 포인트 기준. 없으면 NULL';
COMMENT ON COLUMN reservation_slots.capacity IS '이 칸의 허용 수. 장소는 인원, 물건 수량 칸은 개수. 1~10000';
COMMENT ON COLUMN reservation_slots.slot_kind IS '칸 종류. TIME 체험 시간 칸, STOCK 물건 상품의 숨은 수량 칸';
COMMENT ON COLUMN reservations.quantity IS '예약 한 건의 인원 또는 개수. 1~10000';

COMMENT ON COLUMN ops_change_request.requested_via_user_id IS '요청을 실제로 보낸 로그인 관리자 ID. 에이전트 요청은 MCP 를 부른 관리자. 설정이 켜져 있으면 이 사람은 승인하지 못한다. 기존 요청은 비어 있음';

COMMENT ON COLUMN ops_change_request.type IS '변경 종류. EVENT_MATCH_MERGE(원본을 글로벌 공연에 연결), EVENT_MASTER_MERGE(글로벌 공연끼리 병합), CONTENT_COMMENT_MODERATION(댓글 가리기·풀기), GLOW_POST_MODERATION(GLOW 게시글 가리기·풀기)';

COMMENT ON COLUMN ops_change_request.target IS '변경 대상. 공연 병합은 공급처|공급처ID, 댓글·게시글 처리는 댓글 ID 또는 게시글 ID';

-- WISH 분류
COMMENT ON TABLE wish_categories IS 'WISH 분류. 관리자가 추가, 수정, 숨김';
COMMENT ON COLUMN wish_categories.group_code IS '묶음. TRAVEL 여행, BEAUTY K 뷰티 탐험';
COMMENT ON COLUMN wish_categories.filter_type IS '거르는 방식. TAG 이은 태그 중 하나, EVENT_SALE 할인 중, HOT 최근 30일 찜 많은 순';
COMMENT ON COLUMN wish_categories.name_ko IS '한국어 이름. 앞뒤 공백을 뺀 1~30자';
COMMENT ON COLUMN wish_categories.name_en IS '영어 이름. 비면 한국어 이름을 보임';
COMMENT ON COLUMN wish_categories.name_ja IS '일본어 이름. 비면 한국어 이름을 보임';
COMMENT ON COLUMN wish_categories.name_zh IS '중국어 이름. 비면 한국어 이름을 보임';
COMMENT ON COLUMN wish_categories.name_key IS '겹침 비교용 이름. 공백 정리 뒤 영문 소문자';
COMMENT ON COLUMN wish_categories.sort_order IS '묶음 안 순서. 0 이상, 작을수록 앞';
COMMENT ON COLUMN wish_categories.visible IS '공개 여부. 숨기면 공개 조회와 상품 거르기에서 빠짐';
COMMENT ON COLUMN wish_categories.icon_url IS '아이콘 주소. / 로 시작하는 사이트 경로 또는 https 주소';
COMMENT ON COLUMN wish_categories.created_at IS '행 생성 시각';
COMMENT ON COLUMN wish_categories.updated_at IS '행 수정 시각';
COMMENT ON TABLE wish_category_tags IS 'WISH 분류에 이은 상품 태그. 분류를 지우면 함께 지움';
COMMENT ON COLUMN wish_category_tags.category_id IS 'wish_categories.id';
COMMENT ON COLUMN wish_category_tags.tag_name IS '이은 상품 태그 이름. product_tag.tag_name 과 같은 값으로 거름';

-- 상품 Q&A
COMMENT ON TABLE product_qnas IS '상품 Q&A. 질문과 답변을 한 행에 둠, 질문 하나에 답변 하나';
COMMENT ON COLUMN product_qnas.product_id IS 'products.id. 상품을 지우면 질문도 함께 지움';
COMMENT ON COLUMN product_qnas.author_user_id IS '질문한 회원 users.id';
COMMENT ON COLUMN product_qnas.question IS '질문 본문. 앞뒤 공백을 뺀 1~500자, 코드 포인트 기준';
COMMENT ON COLUMN product_qnas.secret IS '비공개 여부. 참이면 작성자와 OPERATOR, ADMIN 에게만 본문과 답변을 보냄';
COMMENT ON COLUMN product_qnas.answer IS '답변 본문. 앞뒤 공백을 뺀 1~1000자, 비어 있으면 답변 대기';
COMMENT ON COLUMN product_qnas.answered_by IS '처음 답변한 직원 users.id';
COMMENT ON COLUMN product_qnas.answered_at IS '처음 답변한 시각';
COMMENT ON COLUMN product_qnas.answer_updated_by IS '답변을 마지막으로 고친 직원 users.id';
COMMENT ON COLUMN product_qnas.answer_updated_at IS '답변을 마지막으로 고친 시각';
COMMENT ON COLUMN product_qnas.deleted_at IS '지운 시각. 차 있으면 목록과 대기 목록에서 빠짐';
COMMENT ON COLUMN product_qnas.deleted_by IS '지운 사람 users.id. 작성자 또는 직원';
COMMENT ON COLUMN product_qnas.created_at IS '질문한 시각';
COMMENT ON COLUMN product_qnas.updated_at IS '행 수정 시각';

-- 웹진 기사의 아카이브 분류
COMMENT ON COLUMN idolglow_articles.archive_group IS '아카이브 묶음. NEWS, TRAVEL, GLOW, GUIDE. 비어 있으면 아카이브에 나오지 않음';
COMMENT ON COLUMN idolglow_articles.archive_sub_menu IS '아카이브 하위 메뉴. 묶음이 TRAVEL, GLOW, GUIDE 일 때만 있음';
COMMENT ON COLUMN idolglow_articles.archive_members_only IS '회원 전용 여부. 참이면 이용권 회원만 본문을 봄';
COMMENT ON COLUMN idolglow_articles.archive_version IS '아카이브 분류가 바뀔 때마다 1씩 커지는 수. 분류한 적이 없으면 0';

-- 아카이브 학교
COMMENT ON TABLE archive_schools IS '아카이브 학교. 관리자만 등록하고 고침';
COMMENT ON COLUMN archive_schools.name IS '학교 이름. 앞뒤 공백을 뺀 1~120자, 코드 포인트 기준';
COMMENT ON COLUMN archive_schools.region IS '지역. SEOUL, BUSAN, INCHEON, DAEGU, JEONJU';
COMMENT ON COLUMN archive_schools.course IS '과정 종류. REGULAR, SHORT';
COMMENT ON COLUMN archive_schools.class_time IS '수업 시간대. MORNING, BOTH, AFTERNOON';
COMMENT ON COLUMN archive_schools.tuition IS '등록금. 0 이상 20억 이하, 원';
COMMENT ON COLUMN archive_schools.application_fee IS '신청 수수료. 0 이상 20억 이하, 원';
COMMENT ON COLUMN archive_schools.apply_starts_at IS '신청 시작일';
COMMENT ON COLUMN archive_schools.apply_ends_at IS '신청 마감일. 시작일과 같거나 뒤';
COMMENT ON COLUMN archive_schools.perks IS '혜택 목록. JSON 배열, housing, earlyApply, consult, payment';
COMMENT ON COLUMN archive_schools.features IS '특징 목록. JSON 배열, dormitory, certified, excellent, online';
COMMENT ON COLUMN archive_schools.benefits IS '수수료 혜택 목록. JSON 배열, noFee, feeDiscount, tuitionDiscount';
COMMENT ON COLUMN archive_schools.image_urls IS '이미지 주소 목록. JSON 배열, 1~10개';
COMMENT ON COLUMN archive_schools.partner IS '제휴 여부';
COMMENT ON COLUMN archive_schools.intro IS '소개. 마크다운 원문, 20000자 이하';
COMMENT ON COLUMN archive_schools.curriculum IS '교육 과정. 마크다운 원문, 20000자 이하';
COMMENT ON COLUMN archive_schools.strengths IS '장점. 마크다운 원문, 20000자 이하';
COMMENT ON COLUMN archive_schools.cautions IS '주의사항. 마크다운 원문, 20000자 이하';
COMMENT ON COLUMN archive_schools.version IS '내용이 바뀔 때마다 1씩 커지는 수. 등록이 1';
COMMENT ON COLUMN archive_schools.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_schools.updated_at IS '행 수정 시각';
COMMENT ON TABLE archive_school_terms IS '아카이브 학교의 학기. 학교를 지우면 함께 지움';
COMMENT ON COLUMN archive_school_terms.school_id IS 'archive_schools.id';
COMMENT ON COLUMN archive_school_terms.term_year IS '연도. 2000 이상 2100 이하';
COMMENT ON COLUMN archive_school_terms.season IS '계절. SPRING, SUMMER, FALL, WINTER';
COMMENT ON COLUMN archive_school_terms.starts_at IS '학기 시작일';
COMMENT ON COLUMN archive_school_terms.ends_at IS '학기 종료일. 시작일과 같거나 뒤';
COMMENT ON COLUMN archive_school_terms.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_school_terms.updated_at IS '행 수정 시각';

-- 아카이브 변경 기록
COMMENT ON TABLE archive_outbox IS '아카이브 변경 기록. 글과 학교를 바꾼 트랜잭션에서 같이 저장';
COMMENT ON COLUMN archive_outbox.event_id IS '변경 ID. UUID, 듣는 쪽의 중복 판정 기준';
COMMENT ON COLUMN archive_outbox.target_type IS '대상 종류. ARTICLE, SCHOOL';
COMMENT ON COLUMN archive_outbox.target_id IS '대상 번호. 기사 id 또는 학교 id';
COMMENT ON COLUMN archive_outbox.change_type IS '변경 종류. CREATED, UPDATED, DELETED';
COMMENT ON COLUMN archive_outbox.version IS '이 변경 뒤의 대상 버전';
COMMENT ON COLUMN archive_outbox.payload IS '보낼 메시지 JSON. 제목, 요약, 태그, 분류. 본문은 없음';
COMMENT ON COLUMN archive_outbox.schema_version IS '메시지 형식 버전';
COMMENT ON COLUMN archive_outbox.sent_at IS 'Kafka 로 보낸 시각. 비어 있으면 아직 안 보냄';
COMMENT ON COLUMN archive_outbox.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_outbox.updated_at IS '행 수정 시각';
COMMENT ON INDEX idx_archive_outbox_unsent IS '안 보낸 행을 순서대로 읽는 조회용';

-- 아카이브 조회용 메타와 실패 목록
COMMENT ON TABLE archive_meta_projection IS '아카이브 조회용 메타. Kafka 처리기가 최신 버전으로만 고침';
COMMENT ON COLUMN archive_meta_projection.target_type IS '대상 종류. ARTICLE, SCHOOL';
COMMENT ON COLUMN archive_meta_projection.target_id IS '대상 번호. 기사 id 또는 학교 id';
COMMENT ON COLUMN archive_meta_projection.version IS '반영한 버전. 이보다 같거나 낮은 변경은 넘김';
COMMENT ON COLUMN archive_meta_projection.deleted IS '삭제 여부. 참이면 조회에서 뺌';
COMMENT ON COLUMN archive_meta_projection.title IS '제목. 학교는 이름';
COMMENT ON COLUMN archive_meta_projection.summary IS '요약. 학교는 비어 있음';
COMMENT ON COLUMN archive_meta_projection.tags IS '태그 목록. JSON 배열';
COMMENT ON COLUMN archive_meta_projection.archive_group IS '묶음. news, travel, glow, guide';
COMMENT ON COLUMN archive_meta_projection.archive_sub_menu IS '하위 메뉴. 학교는 schoolList';
COMMENT ON COLUMN archive_meta_projection.members_only IS '회원 전용 여부';
COMMENT ON COLUMN archive_meta_projection.content IS '안내 장소의 공개 응답 값. JSON. 글과 학교는 비어 있음';
COMMENT ON TABLE archive_read_route IS '안내 장소 종류별 공개 목록 읽기 경로. 관리자가 전환하고 복귀함';
COMMENT ON COLUMN archive_read_route.kind IS '종류. FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY';
COMMENT ON COLUMN archive_read_route.source IS '읽는 곳. ORIGINAL 원본 표, PROJECTION 조회용 표';
COMMENT ON COLUMN archive_read_route.version IS '바뀐 횟수. 감사 기록의 전환과 복귀 건수와 같음';
COMMENT ON COLUMN archive_read_route.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_read_route.updated_at IS '마지막으로 바뀐 시각';
COMMENT ON COLUMN archive_meta_projection.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_meta_projection.updated_at IS '행 수정 시각';
COMMENT ON INDEX idx_archive_meta_projection_group IS '묶음과 하위 메뉴로 거르는 조회용';
COMMENT ON TABLE archive_dead_letter IS '아카이브 변경 실패 목록. 처리기가 반영하지 못한 변경';
COMMENT ON COLUMN archive_dead_letter.consumer_name IS '실패한 처리기 이름. archive-meta-projection, archive-search-index';
COMMENT ON COLUMN archive_dead_letter.event_id IS '변경 ID. 읽지 못한 메시지는 unreadable 로 시작';
COMMENT ON COLUMN archive_dead_letter.payload IS '받은 메시지 원문';
COMMENT ON COLUMN archive_dead_letter.error_type IS '오류 종류. 예외 클래스 이름';
COMMENT ON COLUMN archive_dead_letter.failed_at IS '실패 목록에 남긴 시각';
COMMENT ON COLUMN archive_dead_letter.reprocessed_at IS '다시 처리한 시각. 비어 있으면 아직 안 함';
COMMENT ON COLUMN archive_dead_letter.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_dead_letter.updated_at IS '행 수정 시각';
COMMENT ON INDEX idx_archive_dead_letter_pending IS '다시 처리하지 않은 실패 건 조회용';

COMMENT ON TABLE archive_course_details IS '아카이브 추천 강좌 상세. 글 하나에 하나이고 글을 지우면 함께 지움';
COMMENT ON COLUMN archive_course_details.id IS '아카이브 추천 강좌 상세 PK';
COMMENT ON COLUMN archive_course_details.article_id IS 'idolglow_articles.id. 글 하나에 하나';
COMMENT ON COLUMN archive_course_details.fee IS '수강료(원). 0 이상 2,000,000,000 이하';
COMMENT ON COLUMN archive_course_details.capacity IS '정원. 앞뒤 공백을 뺀 1~200자';
COMMENT ON COLUMN archive_course_details.class_time IS '시간. 앞뒤 공백을 뺀 1~200자';
COMMENT ON COLUMN archive_course_details.place IS '장소. 앞뒤 공백을 뺀 1~200자';
COMMENT ON COLUMN archive_course_details.supplies IS '준비물. 앞뒤 공백을 뺀 1~200자';
COMMENT ON COLUMN archive_course_details.intro IS '소개. 마크다운, 20,000자 이하';
COMMENT ON COLUMN archive_course_details.weeks IS '주차별 구성. JSON 배열, 1~24개';
COMMENT ON COLUMN archive_course_details.cautions IS '주의사항. JSON 배열, 0~20개';
COMMENT ON COLUMN archive_course_details.tips IS '팁. JSON 배열, 0~20개';
COMMENT ON COLUMN archive_course_details.faqs IS '자주 묻는 질문. 질문과 답의 JSON 배열, 0~20개';
COMMENT ON COLUMN archive_course_details.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_course_details.updated_at IS '행 수정 시각';

-- 아카이브 안내 장소
COMMENT ON TABLE archive_guide_places IS '아카이브 K-Guide 안내 장소. 가게, 지하철 주변 장소, 지역, 동네. 관리자만 등록하고 고침';
COMMENT ON COLUMN archive_guide_places.id IS '아카이브 안내 장소 PK';
COMMENT ON COLUMN archive_guide_places.created_at IS '행 생성 시각';
COMMENT ON COLUMN archive_guide_places.updated_at IS '행 수정 시각';
COMMENT ON COLUMN archive_guide_places.kind IS '종류. FOOD, METRO, AREA_REGION, AREA_SPOT, ACADEMY';
COMMENT ON COLUMN archive_guide_places.code IS '화면이 쓰는 고유 이름. 종류 안에서 하나뿐, 영문자로 시작하는 영문자와 숫자 1~60자';
COMMENT ON COLUMN archive_guide_places.parent_code IS '속한 지역의 고유 이름. AREA_SPOT 에만 있음';
COMMENT ON COLUMN archive_guide_places.category IS '분류. 40자 이하';
COMMENT ON COLUMN archive_guide_places.name IS '이름. 앞뒤 공백을 뺀 1~120자, 코드 포인트 기준';
COMMENT ON COLUMN archive_guide_places.price IS '값. 0 이상 20억 이하, 원';
COMMENT ON COLUMN archive_guide_places.rating IS '옛 관리자 입력 평점. 12-20 부터 입력받지 않고 화면에 쓰지 않음, 기존 값 보존. 새 장소는 0.0';
COMMENT ON COLUMN archive_guide_places.review_count IS '옛 관리자 입력 후기 수. 12-20 부터 입력받지 않고 화면에 쓰지 않음, 기존 값 보존. 새 장소는 0';
COMMENT ON COLUMN archive_guide_places.latitude IS '위도. 경도와 함께 있거나 함께 없음';
COMMENT ON COLUMN archive_guide_places.longitude IS '경도';
COMMENT ON COLUMN archive_guide_places.image_urls IS '이미지 주소 목록. JSON 배열, 10개 이하';
COMMENT ON COLUMN archive_guide_places.tags IS '꼬리표 목록. JSON 배열, 20개 이하';
COMMENT ON COLUMN archive_guide_places.display_order IS '보이는 순서. 작은 수가 먼저';
COMMENT ON COLUMN archive_guide_places.version IS '내용이 바뀔 때마다 1씩 커지는 수. 등록이 1';

COMMENT ON COLUMN toss_billing_plan_changes.source_charge_id IS '적립금을 만든 기간을 낸 회차 아이디. 그 뒤 카드 차액 변경이 있었거나 예전 기록이면 비움';
COMMENT ON COLUMN toss_billing_charges.credit_forfeit IS '이 회차를 환불할 때 구독 적립금에서 회수할 금액 원 단위. 환불 준비 때 적고 취소 완료 때 뺌';
COMMENT ON COLUMN toss_billing_charges.refund_review_reason IS '자동 환불을 멈추고 정산 검토로 넘긴 사유. CREDIT_USED 적립금 사용, CREDIT_SOURCE_UNKNOWN 출처 모름, CHARGE_USED_CREDIT 적립금을 쓴 회차, PLAN_CHANGE_CHARGE 변경 차액 회차, FORFEIT_SHORTFALL 회수 잔액 부족';
COMMENT ON COLUMN toss_billing_charges.refund_review_at IS '정산 검토로 넘긴 첫 시각';

COMMENT ON COLUMN toss_billing_subscriptions.awaiting_first_charge IS '구독 시작·정지 해제 뒤 첫 결제를 기다리는 중이면 참. 참이면 혜택 없음. 결제 완료 때 거짓으로 바꿈';

COMMENT ON COLUMN archive_schools.status IS '공개 상태. DRAFT 초안, PUBLISHED 공개, HIDDEN 숨김. 회원 화면과 검색은 PUBLISHED 만';
COMMENT ON COLUMN archive_guide_places.status IS '공개 상태. DRAFT 초안, PUBLISHED 공개, HIDDEN 숨김. 회원 화면은 PUBLISHED 만';

COMMENT ON TABLE archive_import_ref IS '아카이브 이관 원본 키와 DB 행의 매핑. 대상 행과 같은 트랜잭션에서만 적음';
COMMENT ON COLUMN archive_import_ref.source_system IS '원본 시스템 이름. 예 LEGACY_SCREEN_V1 화면 파일';
COMMENT ON COLUMN archive_import_ref.source_key IS '원본 시스템 안의 키. 원본 시스템과 함께 하나뿐';
COMMENT ON COLUMN archive_import_ref.target_type IS '대상 종류. SCHOOL, GUIDE_PLACE';
COMMENT ON COLUMN archive_import_ref.target_id IS '대상 표의 행 아이디';
COMMENT ON COLUMN archive_import_ref.source_hash IS '이관할 때 원본 행의 SHA-256 16진수 64자';
COMMENT ON COLUMN archive_import_ref.created_by_import IS '이관이 새로 만든 행이면 참. 되돌리기는 이 행만 지움';
COMMENT ON COLUMN archive_import_ref.imported_version IS '이관 때 대상 행의 version. 되돌리기 때 다르면 관리자가 고친 것으로 보고 멈춤';
COMMENT ON COLUMN archive_import_ref.imported_at IS '매핑을 적은 시각';

-- 안내 장소와 상품 연결
COMMENT ON TABLE archive_place_products IS '안내 장소와 상품 연결. 장소 화면 평점·후기·할인·예약 수의 출처. 장소 하나에 5개까지, 지금은 FOOD 만';
COMMENT ON COLUMN archive_place_products.place_id IS '안내 장소 아이디. 장소를 지우면 함께 지움';
COMMENT ON COLUMN archive_place_products.product_id IS '연결한 상품 아이디. 상품을 지우면 함께 지움';
COMMENT ON COLUMN archive_place_products.display_order IS '장소 안 연결 순서. 0~4';
COMMENT ON COLUMN archive_place_products.created_at IS '연결한 시각';

-- 안내 장소 날짜·화면 언어별 열람 수
COMMENT ON TABLE archive_place_daily_views IS '안내 장소 날짜·화면 언어별 열람 수. 개인 식별 값 없음, 기록 시작 전 기간은 행이 없음';
COMMENT ON COLUMN archive_place_daily_views.view_date IS '열람 날짜. 서버 날짜 기준';
COMMENT ON COLUMN archive_place_daily_views.place_id IS '안내 장소 아이디';
COMMENT ON COLUMN archive_place_daily_views.locale IS '화면 언어. ko, en, ja, zh';
COMMENT ON COLUMN archive_place_daily_views.view_count IS '그날 그 언어 열람 수. 같은 방문자는 하루 한 번';
COMMENT ON TABLE archive_place_view_marks IS '안내 장소 열람 하루 한 번 판정 표시. 오늘과 어제 행만 남기고 매일 정리';
COMMENT ON COLUMN archive_place_view_marks.view_date IS '열람 날짜. Asia/Seoul 기준';
COMMENT ON COLUMN archive_place_view_marks.visitor_hash IS '날짜별 HMAC-SHA256 방문자 값. 쿠키·주소 원문 아님';
COMMENT ON COLUMN archive_place_view_marks.place_id IS '안내 장소 아이디';
COMMENT ON COLUMN archive_place_view_marks.locale IS '화면 언어. ko, en, ja, zh';

-- 쿠폰
COMMENT ON TABLE coupons IS '쿠폰 정의. 한 장이라도 발급되면 할인 조건은 바꾸지 않음';
COMMENT ON COLUMN coupons.name IS '쿠폰 이름. 1~60 코드 포인트';
COMMENT ON COLUMN coupons.guide_text IS '안내 문구. 0~500 코드 포인트';
COMMENT ON COLUMN coupons.discount_type IS '할인 방식. FIXED_AMOUNT 정액, PERCENT 정률';
COMMENT ON COLUMN coupons.discount_value IS '정액은 원, 정률은 퍼센트';
COMMENT ON COLUMN coupons.max_discount_amount IS '정률 최대 할인액. 원';
COMMENT ON COLUMN coupons.min_order_amount IS '최소 주문 금액. 원';
COMMENT ON COLUMN coupons.product_scope IS '적용 상품 범위. ALL 전체, SELECTED 지정';
COMMENT ON COLUMN coupons.issue_mode IS '발급 방식. CLAIM 회원 받기, ADMIN 관리자 지정';
COMMENT ON COLUMN coupons.issue_starts_at IS '발급 시작 시각';
COMMENT ON COLUMN coupons.issue_ends_at IS '발급 끝 시각. 이 시각은 포함하지 않음';
COMMENT ON COLUMN coupons.valid_until IS '고정 사용 기한';
COMMENT ON COLUMN coupons.valid_days IS '발급 뒤 사용 가능 일수. 1~365';
COMMENT ON COLUMN coupons.per_user_limit IS '회원당 발급 수. 1~10';
COMMENT ON COLUMN coupons.total_limit IS '총 발급 수. 1~1000000';
COMMENT ON COLUMN coupons.issued_count IS '지금까지 발급 수. 정의 행을 잠근 채로만 늘림';
COMMENT ON COLUMN coupons.status IS '상태. DRAFT, ACTIVE, PAUSED, ENDED';
COMMENT ON TABLE coupon_products IS '쿠폰 지정 상품. 상품을 지우려면 먼저 쿠폰에서 빼야 함';
COMMENT ON TABLE user_coupons IS '회원이 받은 쿠폰. 예약 한 건에 쿠폰은 하나';
COMMENT ON COLUMN user_coupons.issue_seq IS '같은 쿠폰의 회원별 회차. 1~10';
COMMENT ON COLUMN user_coupons.status IS '상태. AVAILABLE, RESERVED, USED, EXPIRED, REVOKED';
COMMENT ON COLUMN user_coupons.expires_at IS '발급 때 계산한 사용 기한';
COMMENT ON COLUMN user_coupons.reservation_id IS '사용 예약 또는 사용한 예약 아이디';
COMMENT ON COLUMN user_coupons.payment_id IS '묶인 결제 아이디';
COMMENT ON COLUMN user_coupons.used_at IS '결제 승인으로 사용 완료된 시각';
COMMENT ON COLUMN user_coupons.version IS '낙관적 잠금 판';
COMMENT ON TABLE coupon_histories IS '발급 쿠폰 상태 이력. 같은 사건은 한 번만 기록';
COMMENT ON COLUMN coupon_histories.event_type IS '사건. ISSUED, RESERVED, USED, RELEASED, RESTORED, EXPIRED, REVOKED, RECONCILED';
COMMENT ON COLUMN coupon_histories.reservation_id IS '관련 예약 아이디. 없으면 0';
COMMENT ON COLUMN coupon_histories.payment_id IS '관련 결제 아이디. 없으면 0';
COMMENT ON COLUMN coupon_histories.refund_id IS '관련 환불 아이디. 없으면 0';
COMMENT ON COLUMN coupon_histories.actor IS '처리 주체. ADMIN:번호, USER:번호, SYSTEM';
COMMENT ON COLUMN reservations.list_price IS '할인 전 금액. 상품 정가 곱하기 수량. 쿠폰 도입 전 예약은 비움';
COMMENT ON COLUMN reservations.event_discount IS '이벤트 할인액. 쿠폰 도입 전 예약은 비움';
COMMENT ON COLUMN reservations.order_amount IS '쿠폰 적용 전 주문 금액. 이벤트·회원 할인과 수량 반영';
COMMENT ON COLUMN reservations.coupon_discount IS '쿠폰 할인액. 원 단위';
COMMENT ON COLUMN reservations.user_coupon_id IS '사용 예약한 발급 쿠폰 아이디';
COMMENT ON COLUMN reservations.coupon_snapshot_json IS '예약 때 적용한 쿠폰 조건 사본. 정의가 바뀌어도 그대로';
COMMENT ON TABLE ops_incident IS '운영 장애 기록. Grafana 경보 하나에 한 행';
COMMENT ON COLUMN ops_incident.rule_uid IS 'Grafana 경보 규칙 UID';
COMMENT ON COLUMN ops_incident.fingerprint IS 'Grafana 경보 지문';
COMMENT ON COLUMN ops_incident.starts_at IS '경보 시작 시각. 규칙 UID, 지문과 함께 같은 경보를 가른다';
COMMENT ON COLUMN ops_incident.status IS '상태. OPEN 사람 확인 필요, PROPOSED 복구 제안 승인 대기, EXECUTING 실행 중, RESOLVED 복구 확인 끝';
COMMENT ON COLUMN ops_incident.receive_count IS '같은 경보를 받은 횟수';
COMMENT ON COLUMN ops_incident.alert_resolved_at IS 'Grafana 가 경보 해제를 알린 시각. 장애 기록 종료와는 따로';
COMMENT ON COLUMN ops_incident.evidence_json IS '서버가 DB, 지표, 실제 확인으로 모은 수집 근거. 원본 내용과 회원 정보는 넣지 않는다';
COMMENT ON COLUMN ops_incident.analysis_cause IS 'AI 분석. 수집 근거만 보고 쓴 원인 추정이며 사실이 아니다';
COMMENT ON COLUMN ops_incident.analysis_provider IS 'AI 분석을 낸 LLM 공급자 이름';
COMMENT ON COLUMN ops_incident.no_proposal_reason IS '복구 제안을 만들지 않은 사유 코드';
COMMENT ON COLUMN ops_incident.proposed_dead_letter_ids IS '복구 제안 대상 실패 건 번호. 쉼표로 구분';
COMMENT ON COLUMN ops_incident.change_request_id IS '마지막 복구 제안 운영 변경 요청 번호';
COMMENT ON COLUMN ops_incident.recovery_job_id IS '마지막 복구 실행 작업 번호';
COMMENT ON COLUMN ops_incident.verify_result IS '복구 확인 결과. VERIFIED, VERIFY_FAILED';
COMMENT ON TABLE ops_incident_event IS '운영 장애 기록에서 서버가 스스로 한 단계';
COMMENT ON COLUMN ops_incident_event.event_type IS '단계 종류. RECEIVED, EVIDENCE, PROPOSED, NO_PROPOSAL, REOPENED, EXECUTION_QUEUED, ITEM_RESULT, VERIFIED 등';
COMMENT ON COLUMN ops_incident_event.actor IS '행위자. 서버는 system:ops-ai';
COMMENT ON TABLE ops_recovery_job IS '승인된 복구 실행 작업. 서버가 다시 켜져도 이어서 처리한다';
COMMENT ON COLUMN ops_recovery_job.applied_by_user_id IS '적용한 관리자 회원 번호. 실행은 이 관리자 이름으로 한다';
COMMENT ON COLUMN ops_recovery_job.status IS '상태. PENDING, WAITING_DEPENDENCY 검색 엔진 대기, RUNNING, FINISHED';
COMMENT ON COLUMN ops_recovery_job.owner IS '지금 실행 중인 실행기 토큰. 모든 쓰기는 이 값과 임대 시각을 조건으로 한다';
COMMENT ON COLUMN ops_recovery_job.lease_until IS '실행 임대 만료 시각. 지나면 다른 실행기가 이어서 한다';
COMMENT ON COLUMN ops_recovery_job.attempts IS '건 처리를 한 바퀴 돈 횟수. 최대 3';
COMMENT ON COLUMN ops_recovery_job.outcome IS '결과. SUCCEEDED, PARTIAL, FAILED';
COMMENT ON TABLE ops_recovery_job_item IS '복구 실행 작업의 대상 실패 건';
COMMENT ON COLUMN ops_recovery_job_item.status IS '건 결과. PENDING, PROCESSED, SKIPPED 이미 처리됨, FAILED';
COMMENT ON COLUMN ops_recovery_job_item.retryable IS '실패했을 때 다음 시도에서 다시 할지';
