package com.teamsoda.globalprice.search;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.teamsoda.globalprice.catalog.Offers.ProductGroup;

/**
 * CPU · 그래픽카드 상세검색 (product_specs, 11_migration_008): 고른 값으로 거르고 항목별 개수를 센다.
 * <ul>
 *   <li>같은 항목 안에서 여러 값을 고르면 OR, 다른 항목끼리는 AND. 값은 글자 그대로 비교</li>
 *   <li>개수는 상품 묶음 단위. 한 항목의 개수는 "그 항목의 선택만 빼고 나머지 항목 선택을 적용한" 결과에서 센다 (다나와 방식)</li>
 *   <li>보여 주는 값은 거르기 전 결과에 있는 값 전부 (개수가 0 이 돼도 남겨서 선택을 풀 수 있게)</li>
 *   <li>값 순서: value_rank 큰 순, value_rank 가 없으면 개수 많은 순 (rank 있는 값이 먼저, 같으면 개수 · 글자 순)</li>
 *   <li>항목 키 · 이름 · 순서는 category_spec_keys. 거기 없는 키의 선택은 무시. 값이 하나도 없는 항목은 뺌</li>
 * </ul>
 */
public final class SpecFilter {

    private SpecFilter() {
    }

    /** category_spec_keys 한 행 (sort_order 순으로 받음) */
    public record SpecKey(String key, String label) {
    }

    /** product_specs 한 값 (rank 는 없을 수 있음) */
    public record SpecValue(String value, BigDecimal rank) {
    }

    /** 응답 facetGroups 의 값 하나 */
    public record FacetValue(String value, int count) {
    }

    /** 응답 facetGroups 의 항목 하나 */
    public record FacetGroup(String key, String label, List<FacetValue> options) {
    }

    /** 칸 + 거른 결과 */
    public record Result(List<FacetGroup> facetGroups, List<ProductGroup> groups) {
    }

    /**
     * @param groups   거르기 전 검색 결과 (정렬된 순서 유지)
     * @param keys     카테고리의 항목 (sort_order 순). 비어 있으면 거르지 않고 칸도 없음
     * @param specs    상품 ID → 항목 키 → 값들
     * @param selected 항목 키 → 고른 값들 (f.&lt;key&gt;)
     */
    public static Result apply(List<ProductGroup> groups, List<SpecKey> keys,
                               Map<Long, Map<String, List<SpecValue>>> specs, Map<String, Set<String>> selected) {
        if (keys.isEmpty()) return new Result(List.of(), groups);
        // 카테고리 항목에 있는 키 · 값이 있는 선택만
        Map<String, Set<String>> sel = new LinkedHashMap<>();
        for (SpecKey k : keys) {
            Set<String> v = selected.get(k.key());
            if (v != null && !v.isEmpty()) sel.put(k.key(), v);
        }

        List<FacetGroup> facetGroups = new ArrayList<>();
        for (SpecKey k : keys) {
            Map<String, int[]> counts = new LinkedHashMap<>();
            Map<String, BigDecimal> ranks = new LinkedHashMap<>();
            for (ProductGroup g : groups) {
                List<SpecValue> values = valuesOf(specs, g.productId(), k.key());
                if (values.isEmpty()) continue;
                boolean passesOthers = matches(specs, g.productId(), sel, k.key());
                for (SpecValue v : values) {
                    int[] c = counts.computeIfAbsent(v.value(), x -> new int[1]);
                    if (passesOthers) c[0]++;
                    if (v.rank() != null) ranks.merge(v.value(), v.rank(), BigDecimal::max);
                }
            }
            if (counts.isEmpty()) continue;
            List<FacetValue> options = counts.entrySet().stream()
                    .map(e -> new FacetValue(e.getKey(), e.getValue()[0]))
                    .sorted(order(ranks))
                    .toList();
            facetGroups.add(new FacetGroup(k.key(), k.label(), options));
        }

        List<ProductGroup> kept = sel.isEmpty() ? groups
                : groups.stream().filter(g -> matches(specs, g.productId(), sel, null)).toList();
        return new Result(List.copyOf(facetGroups), kept);
    }

    /** rank 있는 값 먼저(큰 순), 그다음 개수 많은 순, 같으면 글자 순 */
    static Comparator<FacetValue> order(Map<String, BigDecimal> ranks) {
        Comparator<FacetValue> byRank = Comparator.comparing((FacetValue v) -> ranks.get(v.value()),
                Comparator.nullsLast(Comparator.reverseOrder()));
        return byRank.thenComparing(Comparator.comparingInt(FacetValue::count).reversed())
                .thenComparing(FacetValue::value);
    }

    /** 고른 항목을 모두 만족하는지 (skipKey 항목은 보지 않음). 항목 안은 OR */
    private static boolean matches(Map<Long, Map<String, List<SpecValue>>> specs, long productId,
                                   Map<String, Set<String>> sel, String skipKey) {
        for (Map.Entry<String, Set<String>> e : sel.entrySet()) {
            if (e.getKey().equals(skipKey)) continue;
            boolean any = valuesOf(specs, productId, e.getKey()).stream()
                    .anyMatch(v -> e.getValue().contains(v.value()));
            if (!any) return false;
        }
        return true;
    }

    private static List<SpecValue> valuesOf(Map<Long, Map<String, List<SpecValue>>> specs, long productId,
                                            String key) {
        Map<String, List<SpecValue>> byKey = specs.get(productId);
        if (byKey == null) return List.of();
        return byKey.getOrDefault(key, List.of());
    }
}
