package com.teamsoda.globalprice;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

import com.teamsoda.globalprice.support.IntegrationTestBase;

/**
 * API 통합 테스트: 서버가 실제 MySQL 스키마로 켜지고, 시드 데이터로 계산 · 회원 · 찜 · 알림이 동작하는지.
 * 시드 기준 금액은 03_seed_data.sql (iPhone 17 · Amazon US 1,187,256원 / Rakuten 1,254,855원).
 */
@org.junit.jupiter.api.condition.EnabledIf("com.teamsoda.globalprice.support.IntegrationTestBase#databaseAvailable")
class GlobalPriceApplicationTests extends IntegrationTestBase {

    @Test
    void exchangeRates_fromSeed() throws Exception {
        mvc.perform(get("/api/exchange-rates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base").value("KRW"))
                .andExpect(jsonPath("$.rates.USD").exists())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void productDetail_seedTotals() throws Exception {
        mvc.perform(get("/api/products/1").param("coupon", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("iPhone 17"))
                .andExpect(jsonPath("$.offers[?(@.storeName=='Amazon US')].total").value(1187256))
                .andExpect(jsonPath("$.offers[?(@.storeName=='Amazon US')].totalNormal").value(1264956))
                .andExpect(jsonPath("$.offers[?(@.storeName=='Rakuten Japan')].total").value(1254855))
                .andExpect(jsonPath("$.bestTotal").value(1187256))
                .andExpect(jsonPath("$.colors").isArray());   // 색상별 최저가 (색상이 2개 미만이면 빈 배열)
        mvc.perform(get("/api/products/999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mvc.perform(get("/api/products/1/price-history").param("period", "1y")).andExpect(status().isOk())
                .andExpect(jsonPath("$.points").isArray());
        mvc.perform(get("/api/products/1/price-history").param("period", "5d")).andExpect(status().isBadRequest());
    }

    @org.springframework.beans.factory.annotation.Autowired
    com.teamsoda.globalprice.search.QueryNormalizer normalizer;

    /** 검색어 별칭은 DB search_aliases 에서 읽는다 (05 · 08 마이그레이션). 모델번호 행 · 띄어쓰기 별칭은 단어 변환에 안 씀 */
    @Test
    void searchAliases_fromDatabase() {
        org.assertj.core.api.Assertions.assertThat(normalizer.normalize("아이폰 17 케이스").sourceQuery())
                .isEqualTo("iphone 17 case");
        org.assertj.core.api.Assertions.assertThat(normalizer.normalize("핸드폰 필름").sourceQuery())
                .isEqualTo("phone screen protector");
        Integer modelRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM search_aliases WHERE model_number IS NOT NULL", Integer.class);
        org.assertj.core.api.Assertions.assertThat(modelRows).isPositive();   // 03 시드 상품의 모델번호 별칭이 있어도 영향 없음
    }

    /** 자동 번역 결과는 AUTO 행으로 저장되고, 같은 말의 MANUAL 행을 덮지 않는다 */
    @Test
    void autoTranslatedAlias_savedWithoutOverridingManual(
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.search.AliasRepository aliases) {
        String word = "자동번역" + unique("t").replaceAll("[^0-9]", "");
        aliases.insertAuto(word, "auto test");
        aliases.insertAuto(word, "second try");   // 같은 말은 한 번만
        aliases.insertAuto("케이스", "bogus");     // 08 의 MANUAL 행
        var map = aliases.translations();
        org.assertj.core.api.Assertions.assertThat(map).containsEntry(word, "auto test").containsEntry("케이스", "case");
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT alias_source FROM search_aliases WHERE alias_text = ?", String.class, word)).isEqualTo("AUTO");
    }

    /** 갤럭시 모델번호는 DB model_codes 에서 읽는다 (09 마이그레이션). 내장 목록에 없는 Fold5 도 묶인다 */
    @Test
    void galaxyModelCodes_fromDatabase(@org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.catalog.ModelCodes modelCodes) {
        modelCodes.reload();
        try {
            org.assertj.core.api.Assertions.assertThat(com.teamsoda.globalprice.catalog.ProductMatcher
                    .match("Samsung SM-F946B/DS 512GB").key()).isEqualTo("galaxy|z fold|5||512");
        } finally {
            com.teamsoda.globalprice.catalog.ProductMatcher.useGalaxyCodes(null);
        }
    }

    /** 카테고리 검색어 · 쇼핑몰 카테고리 번호는 DB 에서 읽는다 (11_migration_008). 꺼 둔 AliExpress 번호는 쓰지 않음 */
    @Test
    void categoryKeywords_fromDatabase(
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.search.CategoryCatalog categories) {
        categories.reload();
        Long ebay = jdbc.queryForObject("SELECT mall_id FROM shopping_malls WHERE mall_name = 'eBay US'", Long.class);
        Long ali = jdbc.queryForObject("SELECT mall_id FROM shopping_malls WHERE mall_name = 'AliExpress'", Long.class);
        var cpu = categories.detect("amd cpu").orElseThrow();
        org.assertj.core.api.Assertions.assertThat(cpu.category().name()).isEqualTo("CPU");
        org.assertj.core.api.Assertions.assertThat(cpu.idsFor(ebay)).containsExactly("164");
        org.assertj.core.api.Assertions.assertThat(cpu.idsFor(ali)).isEmpty();   // is_active = FALSE
        var gpu = categories.detect("글카").orElseThrow();
        org.assertj.core.api.Assertions.assertThat(gpu.category().name()).isEqualTo("그래픽카드");
        org.assertj.core.api.Assertions.assertThat(gpu.idsFor(ebay)).containsExactly("27386");
    }

    /** 상세검색 항목: 표는 DB(11_migration_008)에서 읽고, 다시 저장하면 AUTO 만 바뀌고 MANUAL 은 남는다 */
    @Test
    void partSpecs_replaceAutoKeepManual(
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.catalog.PartSpecService specs) {
        specs.reload();
        jdbc.update("INSERT INTO products (product_name) VALUES (?)", unique("spec-it "));
        Long id = jdbc.queryForObject("SELECT MAX(product_id) FROM products", Long.class);
        jdbc.update("INSERT INTO product_specs (product_id, spec_key, spec_value, source) VALUES (?, 'maker', 'MSI', 'MANUAL')", id);
        try {
            specs.saveFor(id, "ASUS TUF GeForce RTX 5070 Ti 16GB");
            specs.saveFor(id, "ASUS TUF GeForce RTX 5070 Ti 16GB");   // 두 번 저장해도 중복 없음
            var rows = jdbc.queryForList(
                    "SELECT spec_key, spec_value, source FROM product_specs WHERE product_id = ? ORDER BY spec_key", id);
            org.assertj.core.api.Assertions.assertThat(rows).extracting(r -> r.get("spec_key") + "=" + r.get("spec_value")
                    + "/" + r.get("source")).containsExactlyInAnyOrder("maker=MSI/MANUAL", "chipMaker=NVIDIA/AUTO",
                    "series=지포스 RTX 50/AUTO", "chip=RTX 5070 Ti/AUTO", "memory=16GB/AUTO");
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                    "SELECT value_rank FROM product_specs WHERE product_id = ? AND spec_key = 'chip'",
                    java.math.BigDecimal.class, id)).isEqualByComparingTo("5070.5");
        } finally {
            jdbc.update("DELETE FROM products WHERE product_id = ?", id);   // product_specs 는 CASCADE
        }
    }

    /** 상세검색: 항목 키는 category_spec_keys(sort_order 순), 값은 product_specs 에서 읽는다 */
    @Test
    void specFacets_fromDatabase(
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.search.SpecFacets facets,
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.search.CategoryCatalog categories) {
        facets.reload();
        categories.reload();
        long cpu = categories.detect("cpu").orElseThrow().category().id();
        org.assertj.core.api.Assertions.assertThat(facets.keysFor(cpu))
                .extracting(k -> k.key() + ":" + k.label())
                .containsExactly("maker:제조사", "code:코드 네임", "series:CPU 시리즈", "kind:CPU 종류",
                        "socket:소켓 구분", "cores:코어 수", "threads:스레드 수", "igpu:내장그래픽");

        jdbc.update("INSERT INTO products (product_name) VALUES (?)", unique("facet-it "));
        Long id = jdbc.queryForObject("SELECT MAX(product_id) FROM products", Long.class);
        try {
            jdbc.update("INSERT INTO product_specs (product_id, spec_key, spec_value, value_rank) VALUES (?, 'code', '그래니트 릿지 (2024)', 2024)", id);
            jdbc.update("INSERT INTO product_specs (product_id, spec_key, spec_value) VALUES (?, 'socket', 'AMD(소켓AM5)')", id);
            var specs = facets.specsOf(java.util.List.of(id, -1L)).get(id);
            org.assertj.core.api.Assertions.assertThat(specs).containsOnlyKeys("code", "socket");
            org.assertj.core.api.Assertions.assertThat(specs.get("code").getFirst().rank()).isEqualByComparingTo("2024");
            org.assertj.core.api.Assertions.assertThat(specs.get("socket").getFirst().rank()).isNull();
        } finally {
            jdbc.update("DELETE FROM products WHERE product_id = ?", id);
        }
    }

    /** 연관 검색어: related_keywords 활성 행을 sort_order 순으로 */
    @Test
    void relatedKeywords_fromDatabase(
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.search.RelatedKeywords related,
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.search.CategoryCatalog categories) {
        related.reload();
        categories.reload();
        long cpu = categories.detect("cpu").orElseThrow().category().id();
        org.assertj.core.api.Assertions.assertThat(related.forCategory(cpu)).containsExactly(
                "라이젠 9800X3D", "라이젠 7500F", "라이젠 9600X", "코어 울트라 265K", "인텔 14600K", "EPYC 4585PX",
                "CPU 쿨러", "메인보드");
    }

    /** 인기 상품: 노출 수는 모아서 저장(있으면 증가), 최근 7일(오늘 포함) 노출 합계가 판매처 수보다 먼저 */
    @Test
    void searchHits_upsert_andPopularOrder(
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.catalog.SearchHits hits,
            @org.springframework.beans.factory.annotation.Autowired com.teamsoda.globalprice.catalog.PopularProducts popular,
            @org.springframework.beans.factory.annotation.Autowired java.time.Clock clock) {
        // 판매처가 가장 적은 상품
        Long id = jdbc.queryForObject("SELECT mp.product_id FROM mall_products mp"
                + " JOIN mall_product_variants v ON v.mall_product_id = mp.mall_product_id"
                + " GROUP BY mp.product_id ORDER BY COUNT(DISTINCT mp.mall_id), mp.product_id LIMIT 1", Long.class);
        java.time.LocalDate today = java.time.LocalDate.now(clock);
        try {
            hits.record(java.util.List.of(id));
            hits.flush();
            hits.record(java.util.List.of(id, id));   // 같은 호출 안 중복은 1
            hits.flush();
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                    "SELECT hits FROM product_search_hits WHERE product_id = ? AND hit_date = ?", Integer.class,
                    id, today)).isEqualTo(2);

            // 8일 전 기록은 합계에 안 들어감
            jdbc.update("INSERT INTO product_search_hits (product_id, hit_date, hits) VALUES (?, ?, 1000000)",
                    id, today.minusDays(7));
            org.assertj.core.api.Assertions.assertThat(popular.candidateIds(1)).doesNotContain(id);

            // 6일 전(7일 범위의 첫날)은 들어감 → 판매처가 가장 적어도 맨 앞
            jdbc.update("INSERT INTO product_search_hits (product_id, hit_date, hits) VALUES (?, ?, 1000000)",
                    id, today.minusDays(6));
            org.assertj.core.api.Assertions.assertThat(popular.candidateIds(10)).first().isEqualTo(id);
        } finally {
            jdbc.update("DELETE FROM product_search_hits WHERE product_id = ?", id);
        }
    }

    @Test
    void home_listsEvents() throws Exception {
        mvc.perform(get("/api/home")).andExpect(status().isOk())
                .andExpect(jsonPath("$.events").isArray())
                .andExpect(jsonPath("$.popular").isEmpty());
    }

    @Test
    void signupLoginWishlistAlerts() throws Exception {
        String email = unique("it") + "@example.com";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"nickname\":\"it\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"nickname\":\"it\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));

        mvc.perform(get("/api/wishlist")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOGIN_FAILED"));

        MvcResult login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        // 찜: 201 → 같은 상품 다시 200 (멱등) → 목록 1건 → 삭제 204
        mvc.perform(post("/api/wishlist").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":1}")).andExpect(status().isCreated());
        mvc.perform(post("/api/wishlist").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":1}")).andExpect(status().isOk());
        mvc.perform(get("/api/wishlist").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].bestTotal").isNumber());
        mvc.perform(get("/api/products/1").session(session)).andExpect(jsonPath("$.wished").value(true));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/wishlist/1").session(session)).andExpect(status().isNoContent());

        // 알림: 201 → 같은 조건 200(UPDATE) → 조합 오류 400 → 남의 알림 삭제 404
        mvc.perform(post("/api/alerts").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alertBasis\":\"TARGET_PRICE\",\"productId\":1,\"targetPriceKrw\":1000000}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/alerts").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alertBasis\":\"TARGET_PRICE\",\"productId\":1,\"targetPriceKrw\":900000}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.targetPriceKrw").value(900000));
        mvc.perform(post("/api/alerts").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alertBasis\":\"EVENT_START\",\"productId\":1,\"storeEventId\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/alerts").session(session)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/alerts/1").session(session)).andExpect(status().isNotFound());   // 시드 회원 1의 알림
        mvc.perform(get("/api/notifications").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/notifications/1/read").session(session)).andExpect(status().isNotFound());

        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isNoContent());
    }

    @Test
    void loginRenewsSessionId() throws Exception {
        String email = unique("sid") + "@example.com";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"nickname\":\"s\",\"password\":\"password123\"}"));
        MockHttpSession before = new MockHttpSession();
        String oldId = before.getId();
        MvcResult r = mvc.perform(post("/api/auth/login").session(before).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andExpect(cookie().doesNotExist("password")).andReturn();
        org.assertj.core.api.Assertions.assertThat(r.getRequest().getSession(false).getId()).isNotEqualTo(oldId);
    }
}
