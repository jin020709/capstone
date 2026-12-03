-- =====================================================
-- GlobalPrice
-- MIGRATION 008 : PC부품(CPU · 그래픽카드) 상세검색 — 항목 값 · 카테고리 사전 · 모델 표 · 조회수
--  - 10_migration_007.sql 실행 후 적용
--  - 테이블 · 컬럼이 이미 있으면 건너뜀, 데이터는 INSERT IGNORE / NOT EXISTS (여러 번 실행해도 안전)
--  - 기존 행은 지우거나 고치지 않음. 값을 고칠 때는 UPDATE 하거나 새 마이그레이션으로
--
-- 왜 필요한가
--  - CPU · 그래픽카드 검색 결과를 소켓 · 코드 네임 · 칩셋 등으로 거르고(f.socket=AMD(소켓AM5)|인텔(소켓1851)),
--    항목별 개수(facetGroups)를 검색 결과 전체 기준으로 내려면 상품마다 항목 값이 DB 에 있어야 한다
--  - 지금은 프론트(js/pcparts.js)가 화면에 받은 상품명만 보고 분류해서, 현재 페이지 기준 개수밖에 못 낸다
--  - 모델별 정보(코어 수 · 소켓 등)와 카테고리 판정용 단어를 코드가 아닌 DB 표로 옮겨, 백엔드가 읽어 쓰게 한다
--
-- 만드는 것
--   1. product_specs        상품 1 : 항목 N (키-값) + value_rank(옵션 정렬 순서)
--   2. category_keywords    이 검색어면 이 카테고리 (cpu → CPU, 글카 → 그래픽카드)
--   3. category_source_ids  쇼핑몰별 카테고리 번호 (eBay CPU 164, 그래픽카드 27386 …)
--   4. category_spec_keys   카테고리별 상세검색 항목 키 · 화면 이름 · 순서 (product_specs.spec_key 의 목록)
--   5. related_keywords     카테고리별 연관 검색어와 순서
--   6. cpu_models           CPU 모델별 제조사 · 코드 네임 · 연도 · 시리즈 · 종류 · 소켓 · 코어 · 스레드 · 내장그래픽
--   7. gpu_chips            그래픽카드 칩셋별 칩셋 제조사 · 시리즈 · 정렬 순위 · 최저가 하한선
--   8. product_search_hits  상품별 하루 조회수 (인기순 정렬 · 인기 상품)
-- 기존 테이블 데이터
--   9.  categories    PC부품 > CPU · 그래픽카드
--   10. brands        그래픽카드 제조사 18곳 (pcparts.js BOARD 표)
--   11. store_events  12월 직구 행사 (테스트)
--
-- 항목 값 표기 : 프론트 GlobalPrice_frontend/static/js/pcparts.js 와 글자까지 같게 씀
--   (API 의 f.<key> 필터 값 · facetGroups 값과 같아야 해서. 예: AMD(소켓AM5), 그래니트 릿지 (2024))
--   pcparts.js 의 판정 규칙을 바꾸면 이 파일의 표도 같이 고칠 것
--
-- 기존 상품 채우기 : 상품명 판정 규칙이 백엔드 코드에 있어서 product_specs 는 SQL 로 채우지 않는다.
--                   백엔드가 다음 검색 · 갱신 때 상품을 저장하면서 채운다
--
-- ★ 표시 값은 확인이 필요한 임시값
-- =====================================================

USE globalprice;
SET NAMES utf8mb4;


-- =====================================================
-- 1. product_specs : 상품 상세검색 항목 (다나와식 facet)
--  - product_id : products 의 상품. 상품이 지워지면 항목도 함께 지움 (CASCADE)
--  - spec_key   : 항목 키. 허용 목록은 category_spec_keys 테이블에서 관리 (CHECK 로 고정하지 않음)
--                 프론트 pcparts.js 의 키와 같게 씀 (API 의 f.<key> · facetGroups[].key 와 같음)
--  - spec_value : 화면에 보이는 값 그대로 (필터 요청 값과 글자까지 같아야 함)
--  - value_rank : 옵션 정렬 순서. 클수록 앞 (내림차순). NULL 이면 개수 많은 순 → 값 이름순
--                 pcparts.js 의 sort 값을 그대로 씀
--                   CPU  code(코드 네임) = 연도 (2026 > 2024 …)
--                        kind(CPU 종류)  = (인텔이면 1000000) + 종류 숫자×10000 + 연도
--                                          (코어 울트라9 시리즈2 → 1092024, 라이젠7-6세대 → 72024)
--                        cores · threads = 코어 · 스레드 수
--                   그래픽카드 series = gpu_chips.series_rank, chip = gpu_chips.chip_rank, memory = GB 수
--                 maker · socket · chipMaker 등 정렬 키가 없는 항목은 NULL
--  - source     : AUTO (백엔드가 상품명에서 뽑음) · MANUAL (사람이 고침)
--                 상품을 다시 분류할 때 백엔드는 그 상품의 AUTO 행만 지우고 다시 넣는다 (MANUAL 은 남김)
--
-- spec_key 와 값 예시 (다나와 순서, 화면 이름 · 순서는 category_spec_keys)
--   CPU
--     maker     제조사      인텔 · AMD
--     code      코드 네임    애로우레이크-R (2026) · 그라도 (2025) · 애로우레이크 (2024) · 그래니트 릿지 (2024) · 랩터레이크-R (2023)
--     series    CPU 시리즈   코어 울트라 시리즈2 · 코어 14세대 · 라이젠 9000시리즈 · EPYC 4005
--     kind      CPU 종류     코어 울트라9 시리즈2 · 코어 i7 14세대 · 라이젠7-6세대 · EPYC 4005
--     socket    소켓 구분    인텔(소켓1851) · 인텔(소켓1700) · AMD(소켓AM5) · AMD(소켓AM4)
--     cores     코어 수      8코어
--     threads   스레드 수    16스레드
--     igpu      내장그래픽    탑재 · 미탑재
--   그래픽카드
--     maker     제조사       ASUS · MSI · GIGABYTE
--     chipMaker 칩셋 제조사   NVIDIA · AMD(ATi) · Intel
--     series    제품 시리즈   지포스 RTX 50 · 라데온 RX 9000 · Arc B
--     chip      칩셋         RTX 5070 Ti
--     memory    메모리 용량   16GB
--
-- 조회 예 (같은 항목 안은 OR, 다른 항목끼리는 AND)
--   SELECT p.product_id FROM products p
--   WHERE EXISTS (SELECT 1 FROM product_specs s WHERE s.product_id = p.product_id
--                 AND s.spec_key = 'socket' AND s.spec_value IN ('AMD(소켓AM5)', '인텔(소켓1851)'))
--     AND EXISTS (SELECT 1 FROM product_specs s WHERE s.product_id = p.product_id
--                 AND s.spec_key = 'maker' AND s.spec_value IN ('AMD'));
-- =====================================================
CREATE TABLE IF NOT EXISTS product_specs (
    product_spec_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    spec_key VARCHAR(30) NOT NULL,
    spec_value VARCHAR(100) NOT NULL,
    value_rank DECIMAL(12,2) NULL,
    source VARCHAR(10) NOT NULL DEFAULT 'AUTO',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_product_specs_product
        FOREIGN KEY (product_id)
        REFERENCES products(product_id)
        ON DELETE CASCADE,

    -- 같은 상품에 같은 값 중복 금지. product_id 로 시작하므로 FK 인덱스 역할도 함
    CONSTRAINT uq_product_specs_value
        UNIQUE (product_id, spec_key, spec_value),

    CONSTRAINT chk_product_specs_value
        CHECK (spec_value = TRIM(spec_value) AND spec_value <> ''),
    CONSTRAINT chk_product_specs_source
        CHECK (source IN ('AUTO', 'MANUAL')),

    -- 필터 (spec_key = ? AND spec_value IN (...)) 와 항목별 개수 집계용
    INDEX idx_product_specs_key_value (spec_key, spec_value, product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 이 파일의 이전 판(value_rank 없음, spec_key CHECK 있음)으로 이미 만든 DB 맞추기
SET @has_col := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'product_specs' AND COLUMN_NAME = 'value_rank');
SET @ddl := IF(@has_col = 0,
    'ALTER TABLE product_specs ADD COLUMN value_rank DECIMAL(12,2) NULL AFTER spec_value',
    'SELECT ''product_specs.value_rank already exists'' AS migration_008');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_chk := (
    SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'product_specs'
      AND CONSTRAINT_TYPE = 'CHECK' AND CONSTRAINT_NAME = 'chk_product_specs_key');
SET @ddl := IF(@has_chk = 1,
    'ALTER TABLE product_specs DROP CHECK chk_product_specs_key',
    'SELECT ''chk_product_specs_key already dropped'' AS migration_008');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- =====================================================
-- 2. category_keywords : 카테고리로 인식할 검색어
--  - 검색어(소문자 · 앞뒤 공백 뺌)가 keyword 와 같으면 그 카테고리로 보고,
--    category_source_ids 의 쇼핑몰 카테고리 번호로 검색 · category_spec_keys 로 상세검색을 보여 준다
--  - 검색어 하나는 카테고리 하나에만 (UNIQUE). utf8mb4_unicode_ci 라 대소문자는 같은 값
-- =====================================================
CREATE TABLE IF NOT EXISTS category_keywords (
    category_keyword_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    keyword VARCHAR(100) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_category_keywords_category
        FOREIGN KEY (category_id)
        REFERENCES categories(category_id)
        ON DELETE CASCADE,

    CONSTRAINT uq_category_keywords_keyword UNIQUE (keyword),
    CONSTRAINT chk_category_keywords_keyword
        CHECK (keyword = TRIM(keyword) AND keyword <> '')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 3. category_source_ids : 쇼핑몰별 카테고리 번호
--  - 카테고리로 인식된 검색이면 그 쇼핑몰 API 에 이 번호를 같이 보내 액세서리 · 완제품을 덜 받는다
--    (eBay Browse API category_ids, AliExpress category_ids)
--  - 한 카테고리에 번호 여러 개 가능. is_active = FALSE 인 번호는 쓰지 않음
-- =====================================================
CREATE TABLE IF NOT EXISTS category_source_ids (
    category_source_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    mall_id BIGINT NOT NULL,
    source_category_id VARCHAR(50) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_category_source_ids_category
        FOREIGN KEY (category_id)
        REFERENCES categories(category_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_category_source_ids_mall
        FOREIGN KEY (mall_id)
        REFERENCES shopping_malls(mall_id)
        ON DELETE CASCADE,

    CONSTRAINT uq_category_source_ids
        UNIQUE (category_id, mall_id, source_category_id),
    CONSTRAINT chk_category_source_ids_value
        CHECK (source_category_id = TRIM(source_category_id) AND source_category_id <> ''),

    INDEX idx_category_source_ids_mall (mall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 4. category_spec_keys : 카테고리별 상세검색 항목 (product_specs.spec_key 의 허용 목록)
--  - spec_key     : product_specs.spec_key · API f.<key> 와 같은 키
--  - display_name : 화면 이름 (pcparts.js ROWS 와 같음)
--  - sort_order   : 화면 순서. 작을수록 위 (10 단위로 둬서 사이에 끼워 넣기 쉽게)
--  - 키를 더할 때는 여기에 행만 넣으면 됨 (product_specs 는 CHECK 로 키를 막지 않음)
-- =====================================================
CREATE TABLE IF NOT EXISTS category_spec_keys (
    category_spec_key_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    spec_key VARCHAR(30) NOT NULL,
    display_name VARCHAR(50) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,

    CONSTRAINT fk_category_spec_keys_category
        FOREIGN KEY (category_id)
        REFERENCES categories(category_id)
        ON DELETE CASCADE,

    CONSTRAINT uq_category_spec_keys UNIQUE (category_id, spec_key),
    CONSTRAINT chk_category_spec_keys_key
        CHECK (REGEXP_LIKE(spec_key, '^[a-zA-Z][a-zA-Z0-9]*$', 'c')),
    CONSTRAINT chk_category_spec_keys_name
        CHECK (display_name = TRIM(display_name) AND display_name <> '')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 5. related_keywords : 카테고리별 연관 검색어 (검색 결과 위 칩)
--  - sort_order 작을수록 앞. is_active = FALSE 면 보여 주지 않음
-- =====================================================
CREATE TABLE IF NOT EXISTS related_keywords (
    related_keyword_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    keyword VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT fk_related_keywords_category
        FOREIGN KEY (category_id)
        REFERENCES categories(category_id)
        ON DELETE CASCADE,

    CONSTRAINT uq_related_keywords UNIQUE (category_id, keyword),
    CONSTRAINT chk_related_keywords_keyword
        CHECK (keyword = TRIM(keyword) AND keyword <> '')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 6. cpu_models : CPU 모델 표 (pcparts.js 의 cpu() 규칙 · CORES 표와 같은 값)
--  - model_code : 상품명에서 뽑는 모델 부분, 대문자 (285K, 14900K, 9800X3D, 4585PX, 870)
--                 인텔 i7-7700 과 라이젠 7 7700 처럼 번호가 겹칠 수 있어 (maker, model_code) 로 구분
--  - model_name : 보여 줄 전체 이름 (Core Ultra 7 265K, Ryzen 7 9800X3D)
--  - code_name  : 코드 네임 항목 값 그대로, 연도 포함 (그래니트 릿지 (2024))
--  - code_year  : 코드 네임 연도. product_specs code 의 value_rank 로 씀
--  - cpu_series : CPU 시리즈 항목 값 (pcparts.js 에 없는 항목 → 다나와 표기를 따름)
--  - cpu_kind   : CPU 종류 항목 값 (코어 울트라9 시리즈2, 코어 i7 14세대, 라이젠7-6세대, EPYC 4005)
--  - socket     : 소켓 구분 항목 값 (인텔(소켓1851), AMD(소켓AM5))
--  - cores · threads : 숫자로 저장. 화면 값은 CONCAT(cores, '코어') · CONCAT(threads, '스레드')
--  - igpu       : 탑재 · 미탑재 (인텔은 모델명 끝 F = 미탑재)
--  - 270K · 250K 는 코어 울트라 시리즈2 리프레시(… Plus)라 애로우레이크-R (2026)
--    (pcparts.js 는 상품명에 Plus · 리프레시가 있을 때 애로우레이크-R 로 봄)
--  - 제온 · FX · A 시리즈는 pcparts.js 에서도 모델별 표 없이 상품명으로만 판정 → 여기 넣지 않음
-- =====================================================
CREATE TABLE IF NOT EXISTS cpu_models (
    cpu_model_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    maker VARCHAR(20) NOT NULL,
    model_code VARCHAR(30) NOT NULL,
    model_name VARCHAR(100) NOT NULL,
    code_name VARCHAR(50) NOT NULL,
    code_year SMALLINT NOT NULL,
    cpu_series VARCHAR(50) NOT NULL,
    cpu_kind VARCHAR(50) NOT NULL,
    socket VARCHAR(50) NOT NULL,
    cores SMALLINT NOT NULL,
    threads SMALLINT NOT NULL,
    igpu VARCHAR(10) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_cpu_models_model UNIQUE (maker, model_code),
    CONSTRAINT chk_cpu_models_maker CHECK (maker IN ('인텔', 'AMD')),
    CONSTRAINT chk_cpu_models_code CHECK (model_code = UPPER(model_code) AND model_code <> ''),
    CONSTRAINT chk_cpu_models_year CHECK (code_year BETWEEN 2000 AND 2100),
    CONSTRAINT chk_cpu_models_cores CHECK (cores > 0 AND threads >= cores),
    CONSTRAINT chk_cpu_models_igpu CHECK (igpu IN ('탑재', '미탑재')),

    INDEX idx_cpu_models_code (model_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 7. gpu_chips : 그래픽카드 칩셋 표 (pcparts.js 의 gpu() 규칙과 같은 값)
--  - chip_name     : 칩셋 항목 값 (RTX 5070 Ti, RTX 4070 Ti SUPER, RX 7900 XTX, Arc B580)
--  - chip_maker    : 칩셋 제조사 항목 값 (NVIDIA · AMD(ATi) · Intel)
--  - series_name   : 제품 시리즈 항목 값 (지포스 RTX 50, 지포스 16, 라데온 RX 9000, Arc B)
--  - series_rank   : 제품 시리즈 정렬 (클수록 앞) = pcparts.js sortSeries
--                    지포스 RTX 50 → 50, GTX 16 → 16, 라데온 RX n000 → n×10−5 (RX 9000 → 85), Arc B → 2, Arc A → 1
--  - chip_rank     : 칩셋 정렬 (클수록 앞) = 번호 + 0.5(Ti · XT) + 0.3(SUPER · XTX)
--                    (RX 7900 XTX 는 XT 와 XTX 둘 다 해당 → 7900.8)
--  - msrp_usd      : 출시 정가 (미국 달러). 메모리 용량이 둘인 칩은 싼 쪽 (RTX 5060 Ti 8GB $379)
--  - min_price_usd : 최저가 하한선. 이보다 싼 판매가는 박스 · 액세서리 · 사기 매물로 보고 최저가에서 뺌
--                    기준 = 출시 정가의 35% (30~40% 의 가운데), 10달러 단위 반올림 → ROUND(msrp_usd × 0.35, -1)
--                    단종 칩(지포스 RTX 30 · 지포스 16 · 라데온 RX 6000)은 시세가 정가보다 많이 떨어져
--                    정가의 20% → ROUND(msrp_usd × 0.20, -1)
-- =====================================================
CREATE TABLE IF NOT EXISTS gpu_chips (
    gpu_chip_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    chip_name VARCHAR(50) NOT NULL,
    chip_maker VARCHAR(20) NOT NULL,
    series_name VARCHAR(50) NOT NULL,
    series_rank DECIMAL(6,1) NOT NULL,
    chip_rank DECIMAL(8,1) NOT NULL,
    msrp_usd DECIMAL(10,2) NOT NULL,
    min_price_usd DECIMAL(10,2) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_gpu_chips_name UNIQUE (chip_name),
    CONSTRAINT chk_gpu_chips_maker CHECK (chip_maker IN ('NVIDIA', 'AMD(ATi)', 'Intel')),
    CONSTRAINT chk_gpu_chips_price CHECK (msrp_usd > 0 AND min_price_usd > 0 AND min_price_usd < msrp_usd)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 8. product_search_hits : 상품별 하루 조회수
--  - 상품 상세를 열 때마다 백엔드가 그날 행을 +1
--      INSERT INTO product_search_hits (product_id, hit_date, hits) VALUES (?, CURRENT_DATE, 1)
--      ON DUPLICATE KEY UPDATE hits = hits + 1;
--  - 인기 상품 : 최근 N일 SUM(hits) 순. 상품이 지워지면 함께 지움 (CASCADE)
-- =====================================================
CREATE TABLE IF NOT EXISTS product_search_hits (
    product_id BIGINT NOT NULL,
    hit_date DATE NOT NULL,
    hits INT NOT NULL DEFAULT 0,

    PRIMARY KEY (product_id, hit_date),

    CONSTRAINT fk_product_search_hits_product
        FOREIGN KEY (product_id)
        REFERENCES products(product_id)
        ON DELETE CASCADE,

    CONSTRAINT chk_product_search_hits_hits CHECK (hits >= 0),

    -- 기간별 인기 상품 집계용
    INDEX idx_product_search_hits_date (hit_date, product_id, hits)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- =====================================================
-- 9. categories : PC부품 > CPU · 그래픽카드
--  - (상위, 이름) 함수형 UNIQUE 가 있어 INSERT IGNORE 로 중복 없이 넣음
--  - 최상위 카테고리는 홈 카테고리 메뉴에도 나옴 (RuleRepository: parent_category_id IS NULL)
-- =====================================================
INSERT IGNORE INTO categories (category_name, parent_category_id) VALUES ('PC부품', NULL);

INSERT IGNORE INTO categories (category_name, parent_category_id)
SELECT v.name, p.category_id
FROM (SELECT 'CPU' AS name UNION ALL SELECT '그래픽카드') v
JOIN categories p ON p.category_name = 'PC부품' AND p.parent_category_id IS NULL;

-- 아래 데이터에서 쓸 카테고리 번호
SET @cat_cpu := (
    SELECT c.category_id FROM categories c
    JOIN categories p ON p.category_id = c.parent_category_id
    WHERE p.category_name = 'PC부품' AND p.parent_category_id IS NULL AND c.category_name = 'CPU');
SET @cat_gpu := (
    SELECT c.category_id FROM categories c
    JOIN categories p ON p.category_id = c.parent_category_id
    WHERE p.category_name = 'PC부품' AND p.parent_category_id IS NULL AND c.category_name = '그래픽카드');


-- =====================================================
-- 10. brands : 그래픽카드 제조사 (pcparts.js BOARD 표와 같은 이름 18곳)
--  - utf8mb4_unicode_ci 라 대소문자만 다른 같은 이름이 이미 있으면 건너뜀
--  - 갤럭시 = 그래픽카드 제조사 GALAX 의 국내 이름 (삼성 갤럭시와 다름)
-- =====================================================
INSERT IGNORE INTO brands (brand_name) VALUES
    ('ASUS'), ('MSI'), ('GIGABYTE'), ('ZOTAC'), ('PALIT'), ('GAINWARD'), ('INNO3D'), ('이엠텍'), ('갤럭시'),
    ('MANLI'), ('COLORFUL'), ('PNY'), ('SAPPHIRE'), ('PowerColor'), ('XFX'), ('ASRock'), ('ACER'), ('SPARKLE');


-- =====================================================
-- 11. store_events : 12월 직구 행사 (테스트)
--  - 04_seed_dev.sql 과 같은 방식: 쇼핑몰이 있을 때만, 같은 쇼핑몰 · 같은 이름 행사가 없을 때만 넣음
--  - 할인 값은 테스트용 가상값 (실제 행사 조건 아님)
-- =====================================================
INSERT INTO store_events (mall_id, event_name, event_type, description, discount_type, discount_value,
                          min_purchase_amount, max_discount_amount, start_at, end_at, is_active)
SELECT m.mall_id, v.name, v.type, v.descr, v.dtype, v.dval, v.minp, v.maxd, v.s, v.e, TRUE
FROM (SELECT 'eBay US' AS mall, '연말 PC부품 쿠폰 (테스트)' AS name, 'COUPON' AS type, '$300 이상 8% 할인 (최대 $40)' AS descr,
             'RATE' AS dtype, 0.0800 AS dval, 300.00 AS minp, 40.00 AS maxd,
             TIMESTAMP('2026-12-01 00:00:00') AS s, TIMESTAMP('2026-12-31 23:59:59') AS e
      UNION ALL SELECT 'AliExpress', '12.12 세일 (테스트)', 'SALE', '행사 진행 중 (가격에 이미 반영)',
             NULL, NULL, NULL, NULL, TIMESTAMP('2026-12-12 00:00:00'), TIMESTAMP('2026-12-14 23:59:59')
      UNION ALL SELECT 'AliExpress', '12월 직구 쿠폰 (테스트)', 'COUPON', '$150 이상 $20 할인',
             'AMOUNT', 20.0000, 150.00, NULL, TIMESTAMP('2026-12-01 00:00:00'), TIMESTAMP('2026-12-31 23:59:59')
      UNION ALL SELECT 'Amazon US', '연말 세일 (테스트)', 'SALE', '5% 할인 (최대 $50)',
             'RATE', 0.0500, NULL, 50.00, TIMESTAMP('2026-12-01 00:00:00'), TIMESTAMP('2026-12-31 23:59:59')) v
JOIN shopping_malls m ON m.mall_name = v.mall
WHERE NOT EXISTS (SELECT 1 FROM store_events x WHERE x.mall_id = m.mall_id AND x.event_name = v.name);


-- =====================================================
-- 데이터 2. category_keywords
-- =====================================================
INSERT IGNORE INTO category_keywords (category_id, keyword)
SELECT @cat_cpu, v.kw
FROM (SELECT 'cpu' AS kw UNION ALL SELECT '씨피유' UNION ALL SELECT 'processor' UNION ALL SELECT '프로세서'
      UNION ALL SELECT '중앙처리장치' UNION ALL SELECT 'ryzen' UNION ALL SELECT '라이젠' UNION ALL SELECT 'epyc'
      UNION ALL SELECT 'core ultra' UNION ALL SELECT '코어 울트라') v
WHERE @cat_cpu IS NOT NULL;

INSERT IGNORE INTO category_keywords (category_id, keyword)
SELECT @cat_gpu, v.kw
FROM (SELECT 'gpu' AS kw UNION ALL SELECT '그래픽카드' UNION ALL SELECT '그래픽 카드' UNION ALL SELECT '글카'
      UNION ALL SELECT 'vga' UNION ALL SELECT 'graphics card' UNION ALL SELECT 'video card' UNION ALL SELECT '비디오카드'
      UNION ALL SELECT 'geforce' UNION ALL SELECT '지포스' UNION ALL SELECT 'radeon' UNION ALL SELECT '라데온'
      UNION ALL SELECT 'rtx' UNION ALL SELECT 'gtx') v
WHERE @cat_gpu IS NOT NULL;


-- =====================================================
-- 데이터 3. category_source_ids
--  - eBay US : CPUs/Processors 164, Graphics/Video Cards 27386
--  - AliExpress : ★ 번호 미확인 → is_active = FALSE 로 넣음. 카테고리 페이지 URL 로 번호를 확인한 뒤
--                 UPDATE category_source_ids SET is_active = TRUE ... 로 켤 것
--                 그래픽카드 번호는 확인 후 행을 추가 (백엔드에 지금 있는 번호는 휴대폰 5090301 뿐)
--  - shopping_malls 에 쇼핑몰이 없으면 (04_seed_dev.sql 미실행) 그 행은 건너뜀
-- =====================================================
INSERT IGNORE INTO category_source_ids (category_id, mall_id, source_category_id, is_active)
SELECT v.cat, m.mall_id, v.src, v.active
FROM (SELECT @cat_cpu AS cat, 'eBay US' AS mall, '164' AS src, TRUE AS active
      UNION ALL SELECT @cat_gpu, 'eBay US',    '27386',    TRUE
      UNION ALL SELECT @cat_cpu, 'AliExpress', '70803003', FALSE) v
JOIN shopping_malls m ON m.mall_name = v.mall
WHERE v.cat IS NOT NULL;


-- =====================================================
-- 데이터 4. category_spec_keys (pcparts.js ROWS 순서, CPU 시리즈 · 내장그래픽은 다나와 위치에 끼움)
-- =====================================================
INSERT IGNORE INTO category_spec_keys (category_id, spec_key, display_name, sort_order)
SELECT @cat_cpu, v.k, v.n, v.o
FROM (SELECT 'maker' AS k, '제조사' AS n, 10 AS o
      UNION ALL SELECT 'code',    '코드 네임',  20
      UNION ALL SELECT 'series',  'CPU 시리즈', 30
      UNION ALL SELECT 'kind',    'CPU 종류',   40
      UNION ALL SELECT 'socket',  '소켓 구분',  50
      UNION ALL SELECT 'cores',   '코어 수',    60
      UNION ALL SELECT 'threads', '스레드 수',  70
      UNION ALL SELECT 'igpu',    '내장그래픽', 80) v
WHERE @cat_cpu IS NOT NULL;

INSERT IGNORE INTO category_spec_keys (category_id, spec_key, display_name, sort_order)
SELECT @cat_gpu, v.k, v.n, v.o
FROM (SELECT 'maker' AS k, '제조사' AS n, 10 AS o
      UNION ALL SELECT 'chipMaker', '칩셋 제조사', 20
      UNION ALL SELECT 'series',    '제품 시리즈', 30
      UNION ALL SELECT 'chip',      '칩셋',        40
      UNION ALL SELECT 'memory',    '메모리 용량', 50) v
WHERE @cat_gpu IS NOT NULL;


-- =====================================================
-- 데이터 5. related_keywords
-- =====================================================
INSERT IGNORE INTO related_keywords (category_id, keyword, sort_order)
SELECT @cat_cpu, v.kw, v.o
FROM (SELECT '라이젠 9800X3D' AS kw, 10 AS o
      UNION ALL SELECT '라이젠 7500F',      20
      UNION ALL SELECT '라이젠 9600X',      30
      UNION ALL SELECT '코어 울트라 265K',  40
      UNION ALL SELECT '인텔 14600K',       50
      UNION ALL SELECT 'EPYC 4585PX',       60
      UNION ALL SELECT 'CPU 쿨러',          70
      UNION ALL SELECT '메인보드',          80) v
WHERE @cat_cpu IS NOT NULL;

INSERT IGNORE INTO related_keywords (category_id, keyword, sort_order)
SELECT @cat_gpu, v.kw, v.o
FROM (SELECT 'RTX 5070' AS kw, 10 AS o
      UNION ALL SELECT 'RTX 5070 Ti', 20
      UNION ALL SELECT 'RTX 5060 Ti', 30
      UNION ALL SELECT 'RTX 5080',    40
      UNION ALL SELECT 'RTX 5090',    50
      UNION ALL SELECT 'RX 9070 XT',  60
      UNION ALL SELECT 'RX 9060 XT',  70
      UNION ALL SELECT 'Arc B580',    80) v
WHERE @cat_gpu IS NOT NULL;


-- =====================================================
-- 데이터 6. cpu_models
--  (maker, model_code, model_name, code_name, code_year, cpu_series, cpu_kind, socket, cores, threads, igpu)
-- =====================================================
INSERT IGNORE INTO cpu_models
    (maker, model_code, model_name, code_name, code_year, cpu_series, cpu_kind, socket, cores, threads, igpu)
VALUES
    -- 인텔 코어 울트라 시리즈2 (LGA1851) — pcparts.js CORES 표
    ('인텔', '285K',  'Core Ultra 9 285K',      '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라9 시리즈2', '인텔(소켓1851)', 24, 24, '탑재'),
    ('인텔', '285',   'Core Ultra 9 285',       '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라9 시리즈2', '인텔(소켓1851)', 24, 24, '탑재'),
    ('인텔', '270K',  'Core Ultra 7 270K Plus', '애로우레이크-R (2026)', 2026, '코어 울트라 시리즈2', '코어 울트라7 시리즈2', '인텔(소켓1851)', 24, 24, '탑재'),
    ('인텔', '265K',  'Core Ultra 7 265K',      '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라7 시리즈2', '인텔(소켓1851)', 20, 20, '탑재'),
    ('인텔', '265KF', 'Core Ultra 7 265KF',     '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라7 시리즈2', '인텔(소켓1851)', 20, 20, '미탑재'),
    ('인텔', '265F',  'Core Ultra 7 265F',      '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라7 시리즈2', '인텔(소켓1851)', 20, 20, '미탑재'),
    ('인텔', '265',   'Core Ultra 7 265',       '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라7 시리즈2', '인텔(소켓1851)', 20, 20, '탑재'),
    ('인텔', '250K',  'Core Ultra 5 250K Plus', '애로우레이크-R (2026)', 2026, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 18, 18, '탑재'),
    ('인텔', '245K',  'Core Ultra 5 245K',      '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 14, 14, '탑재'),
    ('인텔', '245KF', 'Core Ultra 5 245KF',     '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 14, 14, '미탑재'),
    ('인텔', '245',   'Core Ultra 5 245',       '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 14, 14, '탑재'),
    ('인텔', '235',   'Core Ultra 5 235',       '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 14, 14, '탑재'),
    ('인텔', '225F',  'Core Ultra 5 225F',      '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 10, 10, '미탑재'),
    ('인텔', '225',   'Core Ultra 5 225',       '애로우레이크 (2024)',   2024, '코어 울트라 시리즈2', '코어 울트라5 시리즈2', '인텔(소켓1851)', 10, 10, '탑재'),

    -- 인텔 코어 14세대 (LGA1700) — CORES 표
    ('인텔', '14900K',  'Core i9-14900K',  '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i9 14세대', '인텔(소켓1700)', 24, 32, '탑재'),
    ('인텔', '14900KF', 'Core i9-14900KF', '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i9 14세대', '인텔(소켓1700)', 24, 32, '미탑재'),
    ('인텔', '14700K',  'Core i7-14700K',  '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i7 14세대', '인텔(소켓1700)', 20, 28, '탑재'),
    ('인텔', '14700KF', 'Core i7-14700KF', '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i7 14세대', '인텔(소켓1700)', 20, 28, '미탑재'),
    ('인텔', '14700F',  'Core i7-14700F',  '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i7 14세대', '인텔(소켓1700)', 20, 28, '미탑재'),
    ('인텔', '14600K',  'Core i5-14600K',  '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i5 14세대', '인텔(소켓1700)', 14, 20, '탑재'),
    ('인텔', '14600KF', 'Core i5-14600KF', '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i5 14세대', '인텔(소켓1700)', 14, 20, '미탑재'),
    ('인텔', '14400F',  'Core i5-14400F',  '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i5 14세대', '인텔(소켓1700)', 10, 16, '미탑재'),
    ('인텔', '14400',   'Core i5-14400',   '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i5 14세대', '인텔(소켓1700)', 10, 16, '탑재'),
    ('인텔', '14100F',  'Core i3-14100F',  '랩터레이크-R (2023)', 2023, '코어 14세대', '코어 i3 14세대', '인텔(소켓1700)',  4,  8, '미탑재'),

    -- 인텔 코어 13세대 (LGA1700) — CORES 표
    ('인텔', '13900K', 'Core i9-13900K', '랩터레이크 (2022)', 2022, '코어 13세대', '코어 i9 13세대', '인텔(소켓1700)', 24, 32, '탑재'),
    ('인텔', '13700K', 'Core i7-13700K', '랩터레이크 (2022)', 2022, '코어 13세대', '코어 i7 13세대', '인텔(소켓1700)', 16, 24, '탑재'),
    ('인텔', '13600K', 'Core i5-13600K', '랩터레이크 (2022)', 2022, '코어 13세대', '코어 i5 13세대', '인텔(소켓1700)', 14, 20, '탑재'),
    ('인텔', '13400F', 'Core i5-13400F', '랩터레이크 (2022)', 2022, '코어 13세대', '코어 i5 13세대', '인텔(소켓1700)', 10, 16, '미탑재'),
    ('인텔', '13400',  'Core i5-13400',  '랩터레이크 (2022)', 2022, '코어 13세대', '코어 i5 13세대', '인텔(소켓1700)', 10, 16, '탑재'),

    -- 인텔 코어 12세대 (LGA1700) — CORES 표
    ('인텔', '12900K', 'Core i9-12900K', '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i9 12세대', '인텔(소켓1700)', 16, 24, '탑재'),
    ('인텔', '12700K', 'Core i7-12700K', '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i7 12세대', '인텔(소켓1700)', 12, 20, '탑재'),
    ('인텔', '12600K', 'Core i5-12600K', '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i5 12세대', '인텔(소켓1700)', 10, 16, '탑재'),
    ('인텔', '12400F', 'Core i5-12400F', '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i5 12세대', '인텔(소켓1700)',  6, 12, '미탑재'),
    ('인텔', '12400',  'Core i5-12400',  '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i5 12세대', '인텔(소켓1700)',  6, 12, '탑재'),
    ('인텔', '12100F', 'Core i3-12100F', '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i3 12세대', '인텔(소켓1700)',  4,  8, '미탑재'),
    ('인텔', '12100',  'Core i3-12100',  '엘더레이크 (2021)', 2021, '코어 12세대', '코어 i3 12세대', '인텔(소켓1700)',  4,  8, '탑재'),

    -- 인텔 구형 (11~1세대). 코드 네임 · 소켓 · 종류 표기는 pcparts.js 규칙, 코어 · 스레드는 인텔 공개 사양
    ('인텔', '11900K', 'Core i9-11900K', '로켓레이크 (2021)', 2021, '코어 11세대', '코어 i9 11세대', '인텔(소켓1200)', 8, 16, '탑재'),
    ('인텔', '11700K', 'Core i7-11700K', '로켓레이크 (2021)', 2021, '코어 11세대', '코어 i7 11세대', '인텔(소켓1200)', 8, 16, '탑재'),
    ('인텔', '11600K', 'Core i5-11600K', '로켓레이크 (2021)', 2021, '코어 11세대', '코어 i5 11세대', '인텔(소켓1200)', 6, 12, '탑재'),
    ('인텔', '11400F', 'Core i5-11400F', '로켓레이크 (2021)', 2021, '코어 11세대', '코어 i5 11세대', '인텔(소켓1200)', 6, 12, '미탑재'),
    ('인텔', '11400',  'Core i5-11400',  '로켓레이크 (2021)', 2021, '코어 11세대', '코어 i5 11세대', '인텔(소켓1200)', 6, 12, '탑재'),

    ('인텔', '10900K', 'Core i9-10900K', '코멧레이크 (2020)', 2020, '코어 10세대', '코어 i9 10세대', '인텔(소켓1200)', 10, 20, '탑재'),
    ('인텔', '10700K', 'Core i7-10700K', '코멧레이크 (2020)', 2020, '코어 10세대', '코어 i7 10세대', '인텔(소켓1200)',  8, 16, '탑재'),
    ('인텔', '10600K', 'Core i5-10600K', '코멧레이크 (2020)', 2020, '코어 10세대', '코어 i5 10세대', '인텔(소켓1200)',  6, 12, '탑재'),
    ('인텔', '10400F', 'Core i5-10400F', '코멧레이크 (2020)', 2020, '코어 10세대', '코어 i5 10세대', '인텔(소켓1200)',  6, 12, '미탑재'),
    ('인텔', '10400',  'Core i5-10400',  '코멧레이크 (2020)', 2020, '코어 10세대', '코어 i5 10세대', '인텔(소켓1200)',  6, 12, '탑재'),
    ('인텔', '10100F', 'Core i3-10100F', '코멧레이크 (2020)', 2020, '코어 10세대', '코어 i3 10세대', '인텔(소켓1200)',  4,  8, '미탑재'),

    ('인텔', '9900K', 'Core i9-9900K', '커피레이크-R (2018)', 2018, '코어 9세대', '코어 i9 9세대', '인텔(소켓1151v2)', 8, 16, '탑재'),
    ('인텔', '9700K', 'Core i7-9700K', '커피레이크-R (2018)', 2018, '코어 9세대', '코어 i7 9세대', '인텔(소켓1151v2)', 8,  8, '탑재'),
    ('인텔', '9600K', 'Core i5-9600K', '커피레이크-R (2018)', 2018, '코어 9세대', '코어 i5 9세대', '인텔(소켓1151v2)', 6,  6, '탑재'),
    ('인텔', '9400F', 'Core i5-9400F', '커피레이크-R (2018)', 2018, '코어 9세대', '코어 i5 9세대', '인텔(소켓1151v2)', 6,  6, '미탑재'),
    ('인텔', '9100F', 'Core i3-9100F', '커피레이크-R (2018)', 2018, '코어 9세대', '코어 i3 9세대', '인텔(소켓1151v2)', 4,  4, '미탑재'),

    ('인텔', '8700K', 'Core i7-8700K', '커피레이크 (2017)', 2017, '코어 8세대', '코어 i7 8세대', '인텔(소켓1151v2)', 6, 12, '탑재'),
    ('인텔', '8700',  'Core i7-8700',  '커피레이크 (2017)', 2017, '코어 8세대', '코어 i7 8세대', '인텔(소켓1151v2)', 6, 12, '탑재'),
    ('인텔', '8600K', 'Core i5-8600K', '커피레이크 (2017)', 2017, '코어 8세대', '코어 i5 8세대', '인텔(소켓1151v2)', 6,  6, '탑재'),
    ('인텔', '8400',  'Core i5-8400',  '커피레이크 (2017)', 2017, '코어 8세대', '코어 i5 8세대', '인텔(소켓1151v2)', 6,  6, '탑재'),
    ('인텔', '8100',  'Core i3-8100',  '커피레이크 (2017)', 2017, '코어 8세대', '코어 i3 8세대', '인텔(소켓1151v2)', 4,  4, '탑재'),

    ('인텔', '7700K', 'Core i7-7700K', '카비레이크 (2017)', 2017, '코어 7세대', '코어 i7 7세대', '인텔(소켓1151)', 4, 8, '탑재'),
    ('인텔', '7700',  'Core i7-7700',  '카비레이크 (2017)', 2017, '코어 7세대', '코어 i7 7세대', '인텔(소켓1151)', 4, 8, '탑재'),
    ('인텔', '7600K', 'Core i5-7600K', '카비레이크 (2017)', 2017, '코어 7세대', '코어 i5 7세대', '인텔(소켓1151)', 4, 4, '탑재'),
    ('인텔', '7500',  'Core i5-7500',  '카비레이크 (2017)', 2017, '코어 7세대', '코어 i5 7세대', '인텔(소켓1151)', 4, 4, '탑재'),
    ('인텔', '7100',  'Core i3-7100',  '카비레이크 (2017)', 2017, '코어 7세대', '코어 i3 7세대', '인텔(소켓1151)', 2, 4, '탑재'),

    ('인텔', '6700K', 'Core i7-6700K', '스카이레이크 (2015)', 2015, '코어 6세대', '코어 i7 6세대', '인텔(소켓1151)', 4, 8, '탑재'),
    ('인텔', '6700',  'Core i7-6700',  '스카이레이크 (2015)', 2015, '코어 6세대', '코어 i7 6세대', '인텔(소켓1151)', 4, 8, '탑재'),
    ('인텔', '6600K', 'Core i5-6600K', '스카이레이크 (2015)', 2015, '코어 6세대', '코어 i5 6세대', '인텔(소켓1151)', 4, 4, '탑재'),
    ('인텔', '6500',  'Core i5-6500',  '스카이레이크 (2015)', 2015, '코어 6세대', '코어 i5 6세대', '인텔(소켓1151)', 4, 4, '탑재'),
    ('인텔', '6100',  'Core i3-6100',  '스카이레이크 (2015)', 2015, '코어 6세대', '코어 i3 6세대', '인텔(소켓1151)', 2, 4, '탑재'),

    ('인텔', '5775C', 'Core i7-5775C', '브로드웰 (2015)', 2015, '코어 5세대', '코어 i7 5세대', '인텔(소켓1150)', 4, 8, '탑재'),
    ('인텔', '5675C', 'Core i5-5675C', '브로드웰 (2015)', 2015, '코어 5세대', '코어 i5 5세대', '인텔(소켓1150)', 4, 4, '탑재'),

    ('인텔', '4790K', 'Core i7-4790K', '하스웰 (2013)', 2013, '코어 4세대', '코어 i7 4세대', '인텔(소켓1150)', 4, 8, '탑재'),
    ('인텔', '4770K', 'Core i7-4770K', '하스웰 (2013)', 2013, '코어 4세대', '코어 i7 4세대', '인텔(소켓1150)', 4, 8, '탑재'),
    ('인텔', '4690K', 'Core i5-4690K', '하스웰 (2013)', 2013, '코어 4세대', '코어 i5 4세대', '인텔(소켓1150)', 4, 4, '탑재'),
    ('인텔', '4590',  'Core i5-4590',  '하스웰 (2013)', 2013, '코어 4세대', '코어 i5 4세대', '인텔(소켓1150)', 4, 4, '탑재'),
    ('인텔', '4460',  'Core i5-4460',  '하스웰 (2013)', 2013, '코어 4세대', '코어 i5 4세대', '인텔(소켓1150)', 4, 4, '탑재'),
    ('인텔', '4170',  'Core i3-4170',  '하스웰 (2013)', 2013, '코어 4세대', '코어 i3 4세대', '인텔(소켓1150)', 2, 4, '탑재'),
    ('인텔', '4160',  'Core i3-4160',  '하스웰 (2013)', 2013, '코어 4세대', '코어 i3 4세대', '인텔(소켓1150)', 2, 4, '탑재'),

    ('인텔', '3770K', 'Core i7-3770K', '아이비브릿지 (2012)', 2012, '코어 3세대', '코어 i7 3세대', '인텔(소켓1155)', 4, 8, '탑재'),
    ('인텔', '3770',  'Core i7-3770',  '아이비브릿지 (2012)', 2012, '코어 3세대', '코어 i7 3세대', '인텔(소켓1155)', 4, 8, '탑재'),
    ('인텔', '3570K', 'Core i5-3570K', '아이비브릿지 (2012)', 2012, '코어 3세대', '코어 i5 3세대', '인텔(소켓1155)', 4, 4, '탑재'),
    ('인텔', '3470',  'Core i5-3470',  '아이비브릿지 (2012)', 2012, '코어 3세대', '코어 i5 3세대', '인텔(소켓1155)', 4, 4, '탑재'),
    ('인텔', '3220',  'Core i3-3220',  '아이비브릿지 (2012)', 2012, '코어 3세대', '코어 i3 3세대', '인텔(소켓1155)', 2, 4, '탑재'),

    ('인텔', '2600K', 'Core i7-2600K', '샌디브릿지 (2011)', 2011, '코어 2세대', '코어 i7 2세대', '인텔(소켓1155)', 4, 8, '탑재'),
    ('인텔', '2600',  'Core i7-2600',  '샌디브릿지 (2011)', 2011, '코어 2세대', '코어 i7 2세대', '인텔(소켓1155)', 4, 8, '탑재'),
    ('인텔', '2500K', 'Core i5-2500K', '샌디브릿지 (2011)', 2011, '코어 2세대', '코어 i5 2세대', '인텔(소켓1155)', 4, 4, '탑재'),
    ('인텔', '2400',  'Core i5-2400',  '샌디브릿지 (2011)', 2011, '코어 2세대', '코어 i5 2세대', '인텔(소켓1155)', 4, 4, '탑재'),
    ('인텔', '2120',  'Core i3-2120',  '샌디브릿지 (2011)', 2011, '코어 2세대', '코어 i3 2세대', '인텔(소켓1155)', 2, 4, '탑재'),

    -- 1세대 : 세 자리 번호. i7 · i5 (린필드)는 내장그래픽 없음, i3 (클락데일)는 있음
    ('인텔', '870', 'Core i7-870', '네할렘 (2010)', 2010, '코어 1세대', '코어 i7 1세대', '인텔(소켓1156)', 4, 8, '미탑재'),
    ('인텔', '860', 'Core i7-860', '네할렘 (2010)', 2010, '코어 1세대', '코어 i7 1세대', '인텔(소켓1156)', 4, 8, '미탑재'),
    ('인텔', '760', 'Core i5-760', '네할렘 (2010)', 2010, '코어 1세대', '코어 i5 1세대', '인텔(소켓1156)', 4, 4, '미탑재'),
    ('인텔', '750', 'Core i5-750', '네할렘 (2010)', 2010, '코어 1세대', '코어 i5 1세대', '인텔(소켓1156)', 4, 4, '미탑재'),
    ('인텔', '540', 'Core i3-540', '네할렘 (2010)', 2010, '코어 1세대', '코어 i3 1세대', '인텔(소켓1156)', 2, 4, '탑재'),
    ('인텔', '530', 'Core i3-530', '네할렘 (2010)', 2010, '코어 1세대', '코어 i3 1세대', '인텔(소켓1156)', 2, 4, '탑재'),

    -- AMD 라이젠 9000 (AM5) — CORES 표. 라이젠 7000 · 9000 은 내장그래픽 있음 (F 모델 제외)
    ('AMD', '9950X3D', 'Ryzen 9 9950X3D', '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠9-6세대', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '9950X',   'Ryzen 9 9950X',   '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠9-6세대', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '9900X3D', 'Ryzen 9 9900X3D', '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠9-6세대', 'AMD(소켓AM5)', 12, 24, '탑재'),
    ('AMD', '9900X',   'Ryzen 9 9900X',   '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠9-6세대', 'AMD(소켓AM5)', 12, 24, '탑재'),
    ('AMD', '9800X3D', 'Ryzen 7 9800X3D', '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠7-6세대', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '9700X',   'Ryzen 7 9700X',   '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠7-6세대', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '9600X',   'Ryzen 5 9600X',   '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠5-6세대', 'AMD(소켓AM5)',  6, 12, '탑재'),
    ('AMD', '9600',    'Ryzen 5 9600',    '그래니트 릿지 (2024)', 2024, '라이젠 9000시리즈', '라이젠5-6세대', 'AMD(소켓AM5)',  6, 12, '탑재'),

    -- AMD 라이젠 8000G (AM5) — CORES 표
    ('AMD', '8700G', 'Ryzen 7 8700G', '피닉스 (2024)', 2024, '라이젠 8000시리즈', '라이젠7-5세대', 'AMD(소켓AM5)', 8, 16, '탑재'),
    ('AMD', '8600G', 'Ryzen 5 8600G', '피닉스 (2024)', 2024, '라이젠 8000시리즈', '라이젠5-5세대', 'AMD(소켓AM5)', 6, 12, '탑재'),
    ('AMD', '8500G', 'Ryzen 5 8500G', '피닉스 (2024)', 2024, '라이젠 8000시리즈', '라이젠5-5세대', 'AMD(소켓AM5)', 6, 12, '탑재'),

    -- AMD 라이젠 7000 (AM5) — CORES 표
    ('AMD', '7950X3D', 'Ryzen 9 7950X3D', '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠9-5세대', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '7950X',   'Ryzen 9 7950X',   '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠9-5세대', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '7900X',   'Ryzen 9 7900X',   '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠9-5세대', 'AMD(소켓AM5)', 12, 24, '탑재'),
    ('AMD', '7800X3D', 'Ryzen 7 7800X3D', '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠7-5세대', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '7700X',   'Ryzen 7 7700X',   '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠7-5세대', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '7700',    'Ryzen 7 7700',    '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠7-5세대', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '7600X',   'Ryzen 5 7600X',   '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠5-5세대', 'AMD(소켓AM5)',  6, 12, '탑재'),
    ('AMD', '7600',    'Ryzen 5 7600',    '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠5-5세대', 'AMD(소켓AM5)',  6, 12, '탑재'),
    ('AMD', '7500F',   'Ryzen 5 7500F',   '라파엘 (2022)', 2022, '라이젠 7000시리즈', '라이젠5-5세대', 'AMD(소켓AM5)',  6, 12, '미탑재'),

    -- AMD 라이젠 5000 (AM4) — CORES 표. G 모델(세잔)만 내장그래픽 있음
    ('AMD', '5950X',   'Ryzen 9 5950X',   '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠9-4세대', 'AMD(소켓AM4)', 16, 32, '미탑재'),
    ('AMD', '5900X',   'Ryzen 9 5900X',   '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠9-4세대', 'AMD(소켓AM4)', 12, 24, '미탑재'),
    ('AMD', '5800X3D', 'Ryzen 7 5800X3D', '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠7-4세대', 'AMD(소켓AM4)',  8, 16, '미탑재'),
    ('AMD', '5800X',   'Ryzen 7 5800X',   '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠7-4세대', 'AMD(소켓AM4)',  8, 16, '미탑재'),
    ('AMD', '5700X3D', 'Ryzen 7 5700X3D', '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠7-4세대', 'AMD(소켓AM4)',  8, 16, '미탑재'),
    ('AMD', '5700X',   'Ryzen 7 5700X',   '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠7-4세대', 'AMD(소켓AM4)',  8, 16, '미탑재'),
    ('AMD', '5700G',   'Ryzen 7 5700G',   '세잔 (2020)',   2020, '라이젠 5000시리즈', '라이젠7-4세대', 'AMD(소켓AM4)',  8, 16, '탑재'),
    ('AMD', '5600X',   'Ryzen 5 5600X',   '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠5-4세대', 'AMD(소켓AM4)',  6, 12, '미탑재'),
    ('AMD', '5600',    'Ryzen 5 5600',    '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠5-4세대', 'AMD(소켓AM4)',  6, 12, '미탑재'),
    ('AMD', '5600G',   'Ryzen 5 5600G',   '세잔 (2020)',   2020, '라이젠 5000시리즈', '라이젠5-4세대', 'AMD(소켓AM4)',  6, 12, '탑재'),
    ('AMD', '5500',    'Ryzen 5 5500',    '버미어 (2020)', 2020, '라이젠 5000시리즈', '라이젠5-4세대', 'AMD(소켓AM4)',  6, 12, '미탑재'),

    -- AMD EPYC 4005 (AM5, 그라도) · 4004 (AM5, 라파엘) — CORES 표. 내장그래픽 ★ 확인 필요 (라이젠과 같은 다이라 탑재로 둠)
    ('AMD', '4585PX', 'EPYC 4585PX', '그라도 (2025)', 2025, 'EPYC 4005', 'EPYC 4005', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '4565P',  'EPYC 4565P',  '그라도 (2025)', 2025, 'EPYC 4005', 'EPYC 4005', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '4545P',  'EPYC 4545P',  '그라도 (2025)', 2025, 'EPYC 4005', 'EPYC 4005', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '4465P',  'EPYC 4465P',  '그라도 (2025)', 2025, 'EPYC 4005', 'EPYC 4005', 'AMD(소켓AM5)', 12, 24, '탑재'),
    ('AMD', '4345P',  'EPYC 4345P',  '그라도 (2025)', 2025, 'EPYC 4005', 'EPYC 4005', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '4245P',  'EPYC 4245P',  '그라도 (2025)', 2025, 'EPYC 4005', 'EPYC 4005', 'AMD(소켓AM5)',  6, 12, '탑재'),
    ('AMD', '4584PX', 'EPYC 4584PX', '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '4564P',  'EPYC 4564P',  '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)', 16, 32, '탑재'),
    ('AMD', '4484PX', 'EPYC 4484PX', '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)', 12, 24, '탑재'),
    ('AMD', '4464P',  'EPYC 4464P',  '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)', 12, 24, '탑재'),
    ('AMD', '4364P',  'EPYC 4364P',  '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '4344P',  'EPYC 4344P',  '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)',  8, 16, '탑재'),
    ('AMD', '4244P',  'EPYC 4244P',  '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)',  6, 12, '탑재'),
    ('AMD', '4124P',  'EPYC 4124P',  '라파엘 (2024)', 2024, 'EPYC 4004', 'EPYC 4004', 'AMD(소켓AM5)',  4,  8, '탑재');


-- =====================================================
-- 데이터 7. gpu_chips
--  - 임시 테이블에 정가를 넣고, 하한선은 ROUND(정가 × 0.35, -1) 로 계산해 넣음
--    단종 시리즈(지포스 RTX 30 · 지포스 16 · 라데온 RX 6000)는 ROUND(정가 × 0.20, -1)
--  (chip_name, chip_maker, series_name, series_rank, chip_rank, msrp_usd)
-- =====================================================
DROP TEMPORARY TABLE IF EXISTS tmp_gpu_seed;
CREATE TEMPORARY TABLE tmp_gpu_seed (
    chip_name VARCHAR(50) NOT NULL,
    chip_maker VARCHAR(20) NOT NULL,
    series_name VARCHAR(50) NOT NULL,
    series_rank DECIMAL(6,1) NOT NULL,
    chip_rank DECIMAL(8,1) NOT NULL,
    msrp_usd DECIMAL(10,2) NOT NULL
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO tmp_gpu_seed VALUES
    -- NVIDIA 지포스 RTX 50
    ('RTX 5090',          'NVIDIA', '지포스 RTX 50', 50, 5090.0, 1999.00),
    ('RTX 5080',          'NVIDIA', '지포스 RTX 50', 50, 5080.0,  999.00),
    ('RTX 5070 Ti',       'NVIDIA', '지포스 RTX 50', 50, 5070.5,  749.00),
    ('RTX 5070',          'NVIDIA', '지포스 RTX 50', 50, 5070.0,  549.00),
    ('RTX 5060 Ti',       'NVIDIA', '지포스 RTX 50', 50, 5060.5,  379.00),
    ('RTX 5060',          'NVIDIA', '지포스 RTX 50', 50, 5060.0,  299.00),
    ('RTX 5050',          'NVIDIA', '지포스 RTX 50', 50, 5050.0,  249.00),
    -- NVIDIA 지포스 RTX 40
    ('RTX 4090',          'NVIDIA', '지포스 RTX 40', 40, 4090.0, 1599.00),
    ('RTX 4080 SUPER',    'NVIDIA', '지포스 RTX 40', 40, 4080.3,  999.00),
    ('RTX 4080',          'NVIDIA', '지포스 RTX 40', 40, 4080.0, 1199.00),
    ('RTX 4070 Ti SUPER', 'NVIDIA', '지포스 RTX 40', 40, 4070.8,  799.00),
    ('RTX 4070 Ti',       'NVIDIA', '지포스 RTX 40', 40, 4070.5,  799.00),
    ('RTX 4070 SUPER',    'NVIDIA', '지포스 RTX 40', 40, 4070.3,  599.00),
    ('RTX 4070',          'NVIDIA', '지포스 RTX 40', 40, 4070.0,  549.00),
    ('RTX 4060 Ti',       'NVIDIA', '지포스 RTX 40', 40, 4060.5,  399.00),
    ('RTX 4060',          'NVIDIA', '지포스 RTX 40', 40, 4060.0,  299.00),
    -- NVIDIA 지포스 RTX 30 (단종)
    ('RTX 3090 Ti',       'NVIDIA', '지포스 RTX 30', 30, 3090.5, 1999.00),
    ('RTX 3090',          'NVIDIA', '지포스 RTX 30', 30, 3090.0, 1499.00),
    ('RTX 3080 Ti',       'NVIDIA', '지포스 RTX 30', 30, 3080.5, 1199.00),
    ('RTX 3080',          'NVIDIA', '지포스 RTX 30', 30, 3080.0,  699.00),
    ('RTX 3070 Ti',       'NVIDIA', '지포스 RTX 30', 30, 3070.5,  599.00),
    ('RTX 3070',          'NVIDIA', '지포스 RTX 30', 30, 3070.0,  499.00),
    ('RTX 3060 Ti',       'NVIDIA', '지포스 RTX 30', 30, 3060.5,  399.00),
    ('RTX 3060',          'NVIDIA', '지포스 RTX 30', 30, 3060.0,  329.00),
    ('RTX 3050',          'NVIDIA', '지포스 RTX 30', 30, 3050.0,  249.00),
    -- NVIDIA 지포스 16 (GTX, 단종)
    ('GTX 1660 SUPER',    'NVIDIA', '지포스 16',     16, 1660.3,  229.00),
    ('GTX 1660 Ti',       'NVIDIA', '지포스 16',     16, 1660.5,  279.00),
    ('GTX 1660',          'NVIDIA', '지포스 16',     16, 1660.0,  219.00),
    ('GTX 1650 SUPER',    'NVIDIA', '지포스 16',     16, 1650.3,  159.00),
    ('GTX 1650',          'NVIDIA', '지포스 16',     16, 1650.0,  149.00),
    -- AMD 라데온 RX 9000
    ('RX 9070 XT',        'AMD(ATi)', '라데온 RX 9000', 85, 9070.5,  599.00),
    ('RX 9070',           'AMD(ATi)', '라데온 RX 9000', 85, 9070.0,  549.00),
    ('RX 9060 XT',        'AMD(ATi)', '라데온 RX 9000', 85, 9060.5,  299.00),
    -- AMD 라데온 RX 7000
    ('RX 7900 XTX',       'AMD(ATi)', '라데온 RX 7000', 65, 7900.8,  999.00),
    ('RX 7900 XT',        'AMD(ATi)', '라데온 RX 7000', 65, 7900.5,  899.00),
    ('RX 7900 GRE',       'AMD(ATi)', '라데온 RX 7000', 65, 7900.0,  549.00),
    ('RX 7800 XT',        'AMD(ATi)', '라데온 RX 7000', 65, 7800.5,  499.00),
    ('RX 7700 XT',        'AMD(ATi)', '라데온 RX 7000', 65, 7700.5,  449.00),
    ('RX 7600 XT',        'AMD(ATi)', '라데온 RX 7000', 65, 7600.5,  329.00),
    ('RX 7600',           'AMD(ATi)', '라데온 RX 7000', 65, 7600.0,  269.00),
    -- AMD 라데온 RX 6000 (단종)
    ('RX 6950 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6950.5, 1099.00),
    ('RX 6900 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6900.5,  999.00),
    ('RX 6800 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6800.5,  649.00),
    ('RX 6800',           'AMD(ATi)', '라데온 RX 6000', 55, 6800.0,  579.00),
    ('RX 6750 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6750.5,  549.00),
    ('RX 6700 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6700.5,  479.00),
    ('RX 6650 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6650.5,  399.00),
    ('RX 6600 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6600.5,  379.00),
    ('RX 6600',           'AMD(ATi)', '라데온 RX 6000', 55, 6600.0,  329.00),
    ('RX 6500 XT',        'AMD(ATi)', '라데온 RX 6000', 55, 6500.5,  199.00),
    ('RX 6400',           'AMD(ATi)', '라데온 RX 6000', 55, 6400.0,  159.00),
    -- Intel Arc
    ('Arc B580',          'Intel', 'Arc B', 2, 580.0, 249.00),
    ('Arc B570',          'Intel', 'Arc B', 2, 570.0, 219.00),
    ('Arc A770',          'Intel', 'Arc A', 1, 770.0, 329.00),
    ('Arc A750',          'Intel', 'Arc A', 1, 750.0, 289.00),
    ('Arc A580',          'Intel', 'Arc A', 1, 580.0, 179.00),
    ('Arc A380',          'Intel', 'Arc A', 1, 380.0, 139.00);

INSERT IGNORE INTO gpu_chips (chip_name, chip_maker, series_name, series_rank, chip_rank, msrp_usd, min_price_usd)
SELECT chip_name, chip_maker, series_name, series_rank, chip_rank, msrp_usd,
       ROUND(msrp_usd * CASE WHEN series_name IN ('지포스 RTX 30', '지포스 16', '라데온 RX 6000')
                             THEN 0.20 ELSE 0.35 END, -1)
FROM tmp_gpu_seed;

DROP TEMPORARY TABLE IF EXISTS tmp_gpu_seed;


-- ---------- 확인 ----------
SELECT (SELECT COUNT(*) FROM product_specs)        AS product_spec_count,
       (SELECT COUNT(*) FROM category_keywords)    AS category_keyword_count,
       (SELECT COUNT(*) FROM category_source_ids)  AS category_source_id_count,
       (SELECT COUNT(*) FROM category_spec_keys)   AS category_spec_key_count,
       (SELECT COUNT(*) FROM related_keywords)     AS related_keyword_count,
       (SELECT COUNT(*) FROM cpu_models)           AS cpu_model_count,
       (SELECT COUNT(*) FROM gpu_chips)            AS gpu_chip_count,
       (SELECT COUNT(*) FROM product_search_hits)  AS product_search_hit_count;

SELECT c.category_id, p.category_name AS parent_name, c.category_name
FROM categories c
JOIN categories p ON p.category_id = c.parent_category_id
WHERE p.category_name = 'PC부품' AND p.parent_category_id IS NULL;
