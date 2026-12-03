package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import com.teamsoda.globalprice.catalog.Views.ProductSummary;

/** 홈 인기 상품: 후보 순서 유지, 10개, 실패 시 빈 목록 */
class PopularProductsTest {

    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final ProductService products = mock(ProductService.class);
    final PopularProducts popular = new PopularProducts(jdbc, products,
            Clock.fixed(LocalDate.of(2026, 12, 3).atTime(9, 0).atZone(SEOUL).toInstant(), SEOUL));

    static ProductSummary summary(long id) {
        return new ProductSummary(id, "상품 " + id, null, null, null, null, null, null, null, null, List.of(), 2,
                100_000L, 110_000L, "eBay US", List.of(), List.of());
    }

    @Test
    void top10_inCandidateOrder_fromLast7Days() {
        List<Long> candidates = LongStream.rangeClosed(1, 30).boxed().toList();
        when(jdbc.queryForList(anyString(), eq(Long.class), any(), any())).thenReturn(candidates);
        // 가격을 낼 수 없는 상품(3 · 4)은 요약에서 빠짐 → 뒤 후보로 채움
        when(products.summaries(candidates)).thenReturn(candidates.stream().filter(id -> id != 3 && id != 4)
                .map(PopularProductsTest::summary).toList());

        List<ProductSummary> top = popular.top(10);

        assertThat(top).extracting(ProductSummary::id).containsExactly(1L, 2L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(Long.class), eq(LocalDate.of(2026, 11, 27)), eq(30));
        // 노출 합계 → 판매처 수 순, 기록 없는 상품은 0 으로 같이 정렬 (판매처 수로 채움)
        assertThat(sql.getValue()).contains("COALESCE(h.hits, 0) DESC, s.stores DESC")
                .contains("COUNT(DISTINCT mp.mall_id)").contains("hit_date >= ?");
    }

    @Test
    void failure_returnsEmpty() {
        when(jdbc.queryForList(anyString(), eq(Long.class), any(), anyInt()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));
        assertThat(popular.top(10)).isEmpty();
    }
}
