package com.teamsoda.globalprice.catalog;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.teamsoda.globalprice.catalog.Views.ProductSummary;

/**
 * 홈 인기 상품: 최근 7일(오늘 포함) 검색 노출 수(product_search_hits) 합계가 많은 순, 같으면 판매처(쇼핑몰) 수가 많은 순.
 * 노출 기록이 없는 상품은 합계 0 으로 같은 순서에 들어가므로, 기록이 부족하면 판매처 수가 많은 상품으로 채워진다.
 * 형식은 검색 결과와 같은 {@link ProductSummary} (저장된 최신값 기준, 외부 호출 없음).
 * 가격을 낼 수 없는 상품 · 본품이 아닌 상품(검색 걸러내기와 같은 액세서리 키워드, {@link
 * com.teamsoda.globalprice.search.ResultFilter#notMainProduct})은 빠지므로 후보를 넉넉히 뽑아 앞에서부터 채운다. 실패하면 빈 목록.
 */
@Component
public class PopularProducts {

    private static final Logger log = LoggerFactory.getLogger(PopularProducts.class);

    static final int DAYS = 7;
    static final int CANDIDATE_FACTOR = 5;

    private final JdbcTemplate jdbc;
    private final ProductService products;
    private final Clock clock;
    private final com.teamsoda.globalprice.search.ResultFilter filter;

    public PopularProducts(JdbcTemplate jdbc, ProductService products, Clock clock,
                           com.teamsoda.globalprice.search.ResultFilter filter) {
        this.filter = filter;
        this.jdbc = jdbc;
        this.products = products;
        this.clock = clock;
    }

    public List<ProductSummary> top(int limit) {
        try {
            List<Long> ids = candidateIds(limit * CANDIDATE_FACTOR);
            return products.summaries(ids).stream().filter(s -> !filter.notMainProduct(s.name()))
                    .limit(limit).toList();
        } catch (RuntimeException e) {
            log.warn("인기 상품을 만들지 못해 빈 목록: {}", e.getMessage());
            return List.of();
        }
    }

    /** 판매 중인(옵션이 있는) 상품 중 최근 7일 노출 합계 → 판매처 수 → 최근 상품 순 */
    public List<Long> candidateIds(int limit) {
        LocalDate from = LocalDate.now(clock).minusDays(DAYS - 1L);
        return jdbc.queryForList("""
                SELECT s.product_id
                FROM (SELECT mp.product_id, COUNT(DISTINCT mp.mall_id) AS stores
                      FROM mall_products mp
                      WHERE EXISTS (SELECT 1 FROM mall_product_variants v WHERE v.mall_product_id = mp.mall_product_id)
                      GROUP BY mp.product_id) s
                LEFT JOIN (SELECT product_id, SUM(hits) AS hits FROM product_search_hits
                           WHERE hit_date >= ? GROUP BY product_id) h ON h.product_id = s.product_id
                ORDER BY COALESCE(h.hits, 0) DESC, s.stores DESC, s.product_id DESC
                LIMIT ?""", Long.class, from, limit);
    }
}
