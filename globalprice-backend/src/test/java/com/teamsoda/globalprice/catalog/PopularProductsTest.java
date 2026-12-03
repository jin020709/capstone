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
            Clock.fixed(LocalDate.of(2026, 12, 3).atTime(9, 0).atZone(SEOUL).toInstant(), SEOUL),
            new com.teamsoda.globalprice.search.ResultFilter(com.teamsoda.globalprice.support.RealConfig.filter()));

    static ProductSummary summary(long id) {
        return summary(id, "상품 " + id);
    }

    static ProductSummary summary(long id, String name) {
        return new ProductSummary(id, name, null, null, null, null, null, null, null, null, List.of(), 2,
                100_000L, 110_000L, "eBay US", List.of(), List.of());
    }

    @Test
    void top10_inCandidateOrder_fromLast7Days() {
        List<Long> candidates = LongStream.rangeClosed(1, 50).boxed().toList();
        when(jdbc.queryForList(anyString(), eq(Long.class), any(), any())).thenReturn(candidates);
        // 가격을 낼 수 없는 상품(3 · 4)은 요약에서 빠짐 → 뒤 후보로 채움
        when(products.summaries(candidates)).thenReturn(candidates.stream().filter(id -> id != 3 && id != 4)
                .map(PopularProductsTest::summary).toList());

        List<ProductSummary> top = popular.top(10);

        assertThat(top).extracting(ProductSummary::id).containsExactly(1L, 2L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(Long.class), eq(LocalDate.of(2026, 11, 27)), eq(50));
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

    /** 그래픽카드 본체가 아닌 상품(쉘 · 팬 개조 · PCB 없음)은 인기 상품에서 빠짐 */
    @Test
    void nonMainProducts_excluded() {
        List<Long> candidates = List.of(1L, 2L, 3L);
        when(jdbc.queryForList(anyString(), eq(Long.class), any(), any())).thenReturn(candidates);
        when(products.summaries(candidates)).thenReturn(List.of(
                summary(1, "Gigabyte RTX 5070 Ti Modification WITH BOX NO PCB (without Core & VRAM)"),
                summary(2, "MSI Shadow 3X RTX 5070 Ti GPU Shroud Fan Mod"),
                summary(3, "MSI RTX 5070 Ti Gaming Trio OC 16GB")));
        assertThat(popular.top(10)).extracting(ProductSummary::id).containsExactly(3L);
    }
}
