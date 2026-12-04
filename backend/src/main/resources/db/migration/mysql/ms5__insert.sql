-- =============================================================================
-- insert: 기본 데이터
-- -----
-- 목적
-- - 초기 데이터 입력과 기존 행 값 보정을 한 파일에 모은다.
-- 대상
-- - ms
-- 주의
-- - 새 데이터베이스는 setting, create, column, comment, insert, select 순서로 실행한다
-- - 이미 반영된 데이터베이스에는 이 묶음을 다시 실행하지 않는다
-- =============================================================================

-- ---
-- 샘플 1건: products.id=1이 존재할 때만 의미 있음
-- ---
INSERT INTO images (
    aggregate_type,
    aggregate_id,
    original_filename,
    unique_filename,
    extension,
    file_size,
    url,
    sort_order,
    created_at,
    updated_at
)
SELECT
    'PRODUCT',
    1,
    'sample-product-image.jpg',
    'sample-product-image-0001.jpg',
    'jpg',
    1024,
    'https://mock-cloud.example/images/sample-product-image-0001.jpg',
    0,
    CURRENT_TIMESTAMP(6),
    CURRENT_TIMESTAMP(6)
WHERE NOT EXISTS (SELECT 1 FROM images);

UPDATE payments SET payment_no = CONCAT('LEGACY-', id) WHERE payment_no IS NULL;

UPDATE payments SET order_id = payment_reference WHERE order_id IS NULL;

-- ---
-- 시드: 도메인 + 샘플 데이터
-- ---
insert ignore into tb_domain_list (domain_id, domain_nm, domain_path, domain_dc, use_at, sort_seq) values
('kr', '한국어', '/kr', '한국어 메인사이트', 'Y', 1),
('en', 'English', '/en', 'English site', 'Y', 2),
('tour', '관광', '/tour', '관광 사이트', 'Y', 3);

insert ignore into tb_banner (banner_id, domain_id, banner_nm, link_url, banner_dc, sort_ordr, reflct_at, frst_register_id) values
('BNR_001', 'kr', '샘플 배너 1', 'https://example.com', '샘플 배너입니다', 1, 'Y', 'admin'),
('BNR_002', 'kr', '샘플 배너 2', 'https://example.com/2', '두번째 배너', 2, 'Y', 'admin'),
('BNR_003', 'en', 'English Banner', 'https://example.com/en', 'English site banner', 1, 'Y', 'admin');

insert ignore into tb_popup_manage (popup_id, domain_id, popup_sj_nm, file_url, link_target, ntce_bgnde, ntce_endde, ntce_at, stopvew_setup_at, frst_register_id) values
('POP_001', 'kr', '안내 팝업', 'https://example.com/popup', '_blank', '202603010000', '202612312359', 'Y', 'Y', 'admin'),
('POP_002', 'kr', '이벤트 팝업', 'https://example.com/event-popup', '_self', '202606010000', '202608312359', 'Y', 'N', 'admin');

insert ignore into tb_main_image (image_id, domain_id, image_nm, image_dc, reflct_at, frst_register_id) values
('IMG_001', 'kr', '메인 이미지 1', '메인 슬라이드 이미지', 'Y', 'admin'),
('IMG_002', 'kr', '메인 이미지 2', '서브 슬라이드 이미지', 'Y', 'admin');

-- MANAGER 역할 제거. 기존 MANAGER 행은 ADMIN으로 승격.
UPDATE users SET role = 'ADMIN' WHERE role = 'MANAGER';

UPDATE products SET is_recommended = COALESCE(is_recommended, FALSE) WHERE is_recommended IS NULL;

UPDATE products SET recommendation_score = COALESCE(recommendation_score, 0) WHERE recommendation_score IS NULL;

INSERT INTO exchange_branch (name, rate, currency, lat, lng, sort_order, airport_hub)
SELECT x.name, x.rate, x.currency, x.lat, x.lng, x.sort_order, x.airport_hub
FROM (
    SELECT 'IdolGlow 공항 환전' AS name, 9.33 AS rate, 'JPY' AS currency, 37.4602 AS lat, 126.4407 AS lng, 0 AS sort_order, TRUE AS airport_hub
    UNION ALL
    SELECT '명동 대사관', 9.23, 'JPY', 37.5635, 126.9826, 1, FALSE
    UNION ALL
    SELECT '명동 제1교류센터', 9.23, 'JPY', 37.5640, 126.9815, 2, FALSE
    UNION ALL
    SELECT '환전 카페 (구 입핀상)', 9.23, 'JPY', 37.5632, 126.9850, 3, FALSE
    UNION ALL
    SELECT '명동 돈 상자', 9.2283, 'JPY', 37.5628, 126.9838, 4, FALSE
) x
WHERE NOT EXISTS (SELECT 1 FROM exchange_branch);

-- JPY 외 통화도 표에서 조회되도록 동일 지점 데모 행 추가 실제 영업 환율과 무관한 예시 값.
INSERT INTO exchange_branch (name, rate, currency, lat, lng, sort_order, airport_hub)
SELECT x.name, x.rate, x.currency, x.lat, x.lng, x.sort_order, x.airport_hub
FROM (
    SELECT 'IdolGlow 공항 환전' AS name, 1480.0 AS rate, 'EUR' AS currency, 37.4602 AS lat, 126.4407 AS lng, 0 AS sort_order, TRUE AS airport_hub
    UNION ALL
    SELECT '명동 대사관', 1465.0, 'EUR', 37.5635, 126.9826, 1, FALSE
    UNION ALL
    SELECT '명동 제1교류센터', 1465.0, 'EUR', 37.5640, 126.9815, 2, FALSE
    UNION ALL
    SELECT '환전 카페 (구 입핀상)', 1465.0, 'EUR', 37.5632, 126.9850, 3, FALSE
    UNION ALL
    SELECT '명동 돈 상자', 1462.5, 'EUR', 37.5628, 126.9838, 4, FALSE
) x
WHERE NOT EXISTS (SELECT 1 FROM exchange_branch WHERE currency = 'EUR');

INSERT INTO exchange_branch (name, rate, currency, lat, lng, sort_order, airport_hub)
SELECT x.name, x.rate, x.currency, x.lat, x.lng, x.sort_order, x.airport_hub
FROM (
    SELECT 'IdolGlow 공항 환전' AS name, 1370.0 AS rate, 'USD' AS currency, 37.4602 AS lat, 126.4407 AS lng, 0 AS sort_order, TRUE AS airport_hub
    UNION ALL
    SELECT '명동 대사관', 1355.0, 'USD', 37.5635, 126.9826, 1, FALSE
    UNION ALL
    SELECT '명동 제1교류센터', 1355.0, 'USD', 37.5640, 126.9815, 2, FALSE
    UNION ALL
    SELECT '환전 카페 (구 입핀상)', 1355.0, 'USD', 37.5632, 126.9850, 3, FALSE
    UNION ALL
    SELECT '명동 돈 상자', 1352.8, 'USD', 37.5628, 126.9838, 4, FALSE
) x
WHERE NOT EXISTS (SELECT 1 FROM exchange_branch WHERE currency = 'USD');

INSERT INTO exchange_branch (name, rate, currency, lat, lng, sort_order, airport_hub)
SELECT x.name, x.rate, x.currency, x.lat, x.lng, x.sort_order, x.airport_hub
FROM (
    SELECT 'IdolGlow 공항 환전' AS name, 192.0 AS rate, 'CNY' AS currency, 37.4602 AS lat, 126.4407 AS lng, 0 AS sort_order, TRUE AS airport_hub
    UNION ALL
    SELECT '명동 대사관', 189.0, 'CNY', 37.5635, 126.9826, 1, FALSE
    UNION ALL
    SELECT '명동 제1교류센터', 189.0, 'CNY', 37.5640, 126.9815, 2, FALSE
    UNION ALL
    SELECT '환전 카페 (구 입핀상)', 189.0, 'CNY', 37.5632, 126.9850, 3, FALSE
    UNION ALL
    SELECT '명동 돈 상자', 188.5, 'CNY', 37.5628, 126.9838, 4, FALSE
) x
WHERE NOT EXISTS (SELECT 1 FROM exchange_branch WHERE currency = 'CNY');

INSERT INTO survey_form_description (survey_form_id, markdown, created_at, updated_at)
SELECT f.id, f.description, COALESCE(f.created_at, CURRENT_TIMESTAMP(6)), COALESCE(f.updated_at, CURRENT_TIMESTAMP(6))
FROM survey_form f
WHERE f.description IS NOT NULL
  AND TRIM(f.description) <> ''
  AND NOT EXISTS (
      SELECT 1
      FROM survey_form_description d
      WHERE d.survey_form_id = f.id
  );

UPDATE survey_form
SET status = 'SCHEDULED'
WHERE status = 'PLANNED';

UPDATE images
SET url = '/exchange-article-reviews-thumb.png'
WHERE url LIKE 'https://mock-cloud.example/%';

UPDATE toss_billing_methods
SET billing_key_hash = CONCAT('legacy-', id)
WHERE billing_key_hash IS NULL;

UPDATE toss_billing_methods m
    INNER JOIN (
        SELECT user_id, MAX(id) AS id
        FROM toss_billing_methods
        WHERE active = TRUE
        GROUP BY user_id
    ) t ON m.id = t.id
SET m.is_default = TRUE
WHERE m.is_default = FALSE;

UPDATE payment_refunds
SET first_requested_at = created_at
WHERE first_requested_at IS NULL;

UPDATE toss_billing_methods
SET deletion_status = 'ACTIVE'
WHERE deletion_status IS NULL;

-- -
-- WISH 분류 처음 데이터
-- 홈 화면 여행 17개, K 뷰티 탐험 7개 분류와 관련 태그. 이미 있는 분류와 태그는 건너뛴다.
-- -
INSERT INTO wish_categories (group_code, filter_type, name_ko, name_en, name_ja, name_zh, name_key, sort_order, visible, icon_url, created_at, updated_at)
SELECT seed.group_code, seed.filter_type, seed.name_ko, seed.name_en, seed.name_ja, seed.name_zh, seed.name_key, seed.sort_order, TRUE, seed.icon_url, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
FROM (
    SELECT 'TRAVEL' AS group_code, 'EVENT_SALE' AS filter_type, '예약 판매' AS name_ko, 'Reservations' AS name_en, '予約販売' AS name_ja, '预约销售' AS name_zh, '예약 판매' AS name_key, 10 AS sort_order, '/home-menu/travel-reserve.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '경험' AS name_ko, 'Experiences' AS name_en, '体験' AS name_ja, '体验' AS name_zh, '경험' AS name_key, 20 AS sort_order, '/home-menu/travel-experience.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '음식 및 음료' AS name_ko, 'Food & drinks' AS name_en, 'フード＆ドリンク' AS name_ja, '餐饮' AS name_zh, '음식 및 음료' AS name_key, 30 AS sort_order, '/home-menu/travel-food.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '케이팝' AS name_ko, 'K-pop' AS name_en, 'K-POP' AS name_ja, 'K-pop' AS name_zh, '케이팝' AS name_key, 40 AS sort_order, '/home-menu/travel-kpop.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '미용실' AS name_ko, 'Hair salons' AS name_en, '美容室' AS name_ja, '美发店' AS name_zh, '미용실' AS name_key, 50 AS sort_order, '/home-menu/travel-salon.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, 'K-뷰티' AS name_ko, 'K-beauty' AS name_en, 'Kビューティー' AS name_ja, '韩式美妆' AS name_zh, 'k-뷰티' AS name_key, 60 AS sort_order, '/home-menu/travel-kbeauty.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '피부과' AS name_ko, 'Dermatology' AS name_en, '皮膚科' AS name_ja, '皮肤科' AS name_zh, '피부과' AS name_key, 70 AS sort_order, '/home-menu/travel-derma.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'HOT' AS filter_type, '뜨거워' AS name_ko, 'Hot' AS name_en, '話題' AS name_ja, '热门' AS name_zh, '뜨거워' AS name_key, 80 AS sort_order, '/home-menu/flame.png' AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '색상 분석' AS name_ko, 'Color analysis' AS name_en, 'パーソナルカラー診断' AS name_ja, '色彩分析' AS name_zh, '색상 분석' AS name_key, 90 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '스파 및 미학' AS name_ko, 'Spa & aesthetics' AS name_en, 'スパ＆エステ' AS name_ja, '水疗与美容' AS name_zh, '스파 및 미학' AS name_key, 100 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '뷰티 메이크업' AS name_ko, 'Beauty makeup' AS name_en, 'ビューティーメイク' AS name_ja, '美妆化妆' AS name_zh, '뷰티 메이크업' AS name_key, 110 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '미적 요소' AS name_ko, 'Aesthetics' AS name_en, '美容要素' AS name_ja, '美学元素' AS name_zh, '미적 요소' AS name_key, 120 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '헤드 스파 및 치료' AS name_ko, 'Head spa & treatments' AS name_en, 'ヘッドスパ＆トリートメント' AS name_ja, '头部水疗与护理' AS name_zh, '헤드 스파 및 치료' AS name_key, 130 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '컬러 및 펌' AS name_ko, 'Color & perm' AS name_en, 'カラー＆パーマ' AS name_ja, '染发与烫发' AS name_zh, '컬러 및 펌' AS name_key, 140 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '아웃핏 렌탈' AS name_ko, 'Outfit rental' AS name_en, '衣装レンタル' AS name_ja, '服装租赁' AS name_zh, '아웃핏 렌탈' AS name_key, 150 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '신분증 및 초상화' AS name_ko, 'ID photos & portraits' AS name_en, '証明写真＆ポートレート' AS name_ja, '证件照与肖像照' AS name_zh, '신분증 및 초상화' AS name_key, 160 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'TAG' AS filter_type, '프라이빗 스크럽' AS name_ko, 'Private scrub' AS name_en, 'プライベートあかすり' AS name_ja, '私人搓澡' AS name_zh, '프라이빗 스크럽' AS name_key, 170 AS sort_order, NULL AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '스킨케어' AS name_ko, 'Skincare' AS name_en, 'スキンケア' AS name_ja, '护肤' AS name_zh, '스킨케어' AS name_key, 10 AS sort_order, '/home-menu/beauty-skincare.png' AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '의학' AS name_ko, 'Medical' AS name_en, '医療' AS name_ja, '医疗' AS name_zh, '의학' AS name_key, 20 AS sort_order, '/home-menu/beauty-medical.png' AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '네일 및 메이크업' AS name_ko, 'Nails & makeup' AS name_en, 'ネイル＆メイク' AS name_ja, '美甲与化妆' AS name_zh, '네일 및 메이크업' AS name_key, 30 AS sort_order, '/home-menu/beauty-nail.png' AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '미용실' AS name_ko, 'Hair salons' AS name_en, '美容室' AS name_ja, '美发店' AS name_zh, '미용실' AS name_key, 40 AS sort_order, '/home-menu/beauty-salon.png' AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '색상 분석' AS name_ko, 'Color analysis' AS name_en, 'パーソナルカラー診断' AS name_ja, '色彩分析' AS name_zh, '색상 분석' AS name_key, 50 AS sort_order, '/home-menu/beauty-color.png' AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '배우고 빛나기' AS name_ko, 'Learn & glow' AS name_en, '学んで輝く' AS name_ja, '学习与闪耀' AS name_zh, '배우고 빛나기' AS name_key, 60 AS sort_order, '/home-menu/beauty-learn.png' AS icon_url
    UNION ALL
    SELECT 'BEAUTY' AS group_code, 'TAG' AS filter_type, '반영구적' AS name_ko, 'Semi-permanent makeup' AS name_en, 'アートメイク' AS name_ja, '半永久化妆' AS name_zh, '반영구적' AS name_key, 70 AS sort_order, '/home-menu/beauty-semi.png' AS icon_url
) seed
WHERE NOT EXISTS (SELECT 1 FROM wish_categories existing WHERE existing.group_code = seed.group_code AND existing.name_key = seed.name_key);

INSERT INTO wish_category_tags (category_id, tag_name)
SELECT category.id, seed.tag_name
FROM (
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '원데이' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, 'DIY' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '쿠킹' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '요리' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '댄스' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '촬영' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '굿즈' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '투어' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '경험' AS name_key, '공연' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '음식 및 음료' AS name_key, '음식' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '음식 및 음료' AS name_key, '쿠킹' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '음식 및 음료' AS name_key, '요리' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, '케이팝' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, 'K-POP' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, '아이돌' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, '뉴진스' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, '걸크러시' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, '댄스' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '케이팝' AS name_key, '공연' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '미용실' AS name_key, '미용실' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '미용실' AS name_key, '헤어' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'k-뷰티' AS name_key, 'K-뷰티' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'k-뷰티' AS name_key, '스킨케어' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'k-뷰티' AS name_key, '메이크업' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'k-뷰티' AS name_key, '뷰티 메이크업' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, 'k-뷰티' AS name_key, '색상 분석' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '피부과' AS name_key, '피부과' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '색상 분석' AS name_key, '색상 분석' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '색상 분석' AS name_key, '퍼스널컬러' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '스파 및 미학' AS name_key, '스파' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '스파 및 미학' AS name_key, '프라이빗 스크럽' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '스파 및 미학' AS name_key, '스킨케어' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '뷰티 메이크업' AS name_key, '뷰티 메이크업' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '뷰티 메이크업' AS name_key, '메이크업' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '미적 요소' AS name_key, '피부과' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '미적 요소' AS name_key, '스킨케어' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '미적 요소' AS name_key, '반영구' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '헤드 스파 및 치료' AS name_key, '헤드스파' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '헤드 스파 및 치료' AS name_key, '스파' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '컬러 및 펌' AS name_key, '미용실' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '컬러 및 펌' AS name_key, '헤어' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '컬러 및 펌' AS name_key, '펌' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '아웃핏 렌탈' AS name_key, '한복' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '아웃핏 렌탈' AS name_key, '의상' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '신분증 및 초상화' AS name_key, '촬영' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '신분증 및 초상화' AS name_key, '사진' AS tag_name
    UNION ALL
    SELECT 'TRAVEL' AS group_code, '프라이빗 스크럽' AS name_key, '프라이빗 스크럽' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '스킨케어' AS name_key, '스킨케어' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '스킨케어' AS name_key, '피부과' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '의학' AS name_key, '피부과' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '의학' AS name_key, '의료' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '네일 및 메이크업' AS name_key, '네일' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '네일 및 메이크업' AS name_key, '메이크업' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '네일 및 메이크업' AS name_key, '뷰티 메이크업' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '미용실' AS name_key, '미용실' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '미용실' AS name_key, '헤어' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '색상 분석' AS name_key, '색상 분석' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '색상 분석' AS name_key, '퍼스널컬러' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '배우고 빛나기' AS name_key, '원데이' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '배우고 빛나기' AS name_key, '클래스' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '배우고 빛나기' AS name_key, '댄스' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '배우고 빛나기' AS name_key, '쿠킹' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '반영구적' AS name_key, '반영구' AS tag_name
    UNION ALL
    SELECT 'BEAUTY' AS group_code, '반영구적' AS name_key, '눈썹' AS tag_name
) seed
JOIN wish_categories category ON category.group_code = seed.group_code AND category.name_key = seed.name_key
WHERE NOT EXISTS (SELECT 1 FROM wish_category_tags existing WHERE existing.category_id = category.id AND existing.tag_name = seed.tag_name);
