package com.teamsoda.globalprice.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.catalog.Offers.ProductGroup;
import com.teamsoda.globalprice.search.SpecFilter.FacetGroup;
import com.teamsoda.globalprice.search.SpecFilter.FacetValue;
import com.teamsoda.globalprice.search.SpecFilter.SpecKey;
import com.teamsoda.globalprice.search.SpecFilter.SpecValue;

/** 상세검색: 항목 안 OR · 항목끼리 AND, 자기 항목 선택을 뺀 개수, 값 순서 */
class SpecFilterTest {

    static final List<SpecKey> CPU_KEYS = List.of(new SpecKey("maker", "제조사"), new SpecKey("code", "코드 네임"),
            new SpecKey("socket", "소켓 구분"), new SpecKey("cores", "코어 수"));

    static final String AM5 = "AMD(소켓AM5)";
    static final String LGA1851 = "인텔(소켓1851)";
    static final String LGA1700 = "인텔(소켓1700)";

    /** 1~3: AMD AM5, 4~5: 인텔 1851, 6: 인텔 1700, 7: 항목 없음 */
    final List<ProductGroup> groups = List.of(g(1), g(2), g(3), g(4), g(5), g(6), g(7));
    final Map<Long, Map<String, List<SpecValue>>> specs = new LinkedHashMap<>();

    {
        cpu(1, "AMD", "그래니트 릿지 (2024)", 2024, AM5, "8코어");
        cpu(2, "AMD", "그래니트 릿지 (2024)", 2024, AM5, "16코어");
        cpu(3, "AMD", "라파엘 (2022)", 2022, AM5, "8코어");
        cpu(4, "인텔", "애로우레이크 (2024)", 2024, LGA1851, "20코어");
        cpu(5, "인텔", "애로우레이크 (2024)", 2024, LGA1851, "8코어");
        cpu(6, "인텔", "랩터레이크 리프레시 (2023)", 2023, LGA1700, "24코어");
    }

    static ProductGroup g(long id) {
        return new ProductGroup(id, "cpu " + id, null, null, List.of());
    }

    void cpu(long id, String maker, String code, int year, String socket, String cores) {
        Map<String, List<SpecValue>> m = new LinkedHashMap<>();
        m.put("maker", List.of(new SpecValue(maker, null)));
        m.put("code", List.of(new SpecValue(code, BigDecimal.valueOf(year))));
        m.put("socket", List.of(new SpecValue(socket, null)));
        m.put("cores", List.of(new SpecValue(cores, new BigDecimal(cores.replace("코어", "")))));
        specs.put(id, m);
    }

    static Map<String, Set<String>> sel(String... keyValues) {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            out.computeIfAbsent(keyValues[i], k -> new LinkedHashSet<>()).add(keyValues[i + 1]);
        }
        return out;
    }

    static List<String> counts(SpecFilter.Result r, String key) {
        return r.facetGroups().stream().filter(f -> f.key().equals(key)).findFirst().orElseThrow().options()
                .stream().map(v -> v.value() + "=" + v.count()).toList();
    }

    static List<Long> ids(SpecFilter.Result r) {
        return r.groups().stream().map(ProductGroup::productId).toList();
    }

    @Test
    void noSelection_keepsAll_andCountsWholeResult() {
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, Map.of());
        assertThat(ids(r)).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L);
        // 항목 순서 = category_spec_keys 순서
        assertThat(r.facetGroups()).extracting(FacetGroup::key).containsExactly("maker", "code", "socket", "cores");
        assertThat(r.facetGroups()).extracting(FacetGroup::label)
                .containsExactly("제조사", "코드 네임", "소켓 구분", "코어 수");
        assertThat(counts(r, "socket")).containsExactly(AM5 + "=3", LGA1851 + "=2", LGA1700 + "=1");
    }

    @Test
    void sameKey_isOr() {
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, sel("socket", AM5, "socket", LGA1700));
        assertThat(ids(r)).containsExactly(1L, 2L, 3L, 6L);
    }

    @Test
    void differentKeys_areAnd() {
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs,
                sel("socket", AM5, "socket", LGA1851, "cores", "8코어"));
        assertThat(ids(r)).containsExactly(1L, 3L, 5L);
        // 상품 7(항목 없음)은 아무 선택이 있으면 빠짐
        assertThat(ids(SpecFilter.apply(groups, CPU_KEYS, specs, sel("maker", "AMD")))).containsExactly(1L, 2L, 3L);
    }

    @Test
    void valuesComparedLiterally() {
        assertThat(ids(SpecFilter.apply(groups, CPU_KEYS, specs, sel("socket", "amd(소켓am5)")))).isEmpty();
        assertThat(ids(SpecFilter.apply(groups, CPU_KEYS, specs, sel("socket", "AMD(소켓 AM5)")))).isEmpty();
    }

    /** 다나와 방식: 소켓 개수는 소켓 선택을 빼고(코어 선택만 적용), 코어 개수는 코어 선택을 빼고(소켓 선택만 적용) 셈 */
    @Test
    void count_excludesOwnSelection_appliesOthers() {
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, sel("socket", AM5, "cores", "8코어"));
        assertThat(ids(r)).containsExactly(1L, 3L);
        // 소켓: 8코어(1 · 3 · 5) 중 AM5 2, 1851 1, 1700 0 (선택을 풀 수 있게 0 도 남김)
        assertThat(counts(r, "socket")).containsExactly(AM5 + "=2", LGA1851 + "=1", LGA1700 + "=0");
        // 코어: AM5(1 · 2 · 3) 중 8코어 2, 16코어 1, 나머지 0. rank(코어 수) 큰 순
        assertThat(counts(r, "cores")).containsExactly("24코어=0", "20코어=0", "16코어=1", "8코어=2");
        // 선택이 없는 항목: 두 선택 모두 적용 (1 · 3)
        assertThat(counts(r, "maker")).containsExactly("AMD=2", "인텔=0");
    }

    @Test
    void options_sortedByRankDesc_thenCountDesc() {
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, Map.of());
        // value_rank = 코드 네임 연도. 같은 연도는 개수 많은 순, 같으면 글자 순
        assertThat(counts(r, "code")).containsExactly("그래니트 릿지 (2024)=2", "애로우레이크 (2024)=2",
                "랩터레이크 리프레시 (2023)=1", "라파엘 (2022)=1");
        // rank 없음 → 개수 많은 순
        assertThat(counts(r, "maker")).containsExactly("AMD=3", "인텔=3");
        assertThat(counts(r, "socket")).containsExactly(AM5 + "=3", LGA1851 + "=2", LGA1700 + "=1");
    }

    @Test
    void mixedRank_rankedFirst_unrankedByCount() {
        // 7 번(항목 없던 상품)에 rank 없는 코드 네임 → rank 있는 값들 뒤
        specs.put(7L, new LinkedHashMap<>(Map.of("code", List.of(new SpecValue("알 수 없음", null)))));
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, Map.of());
        assertThat(counts(r, "code")).last().isEqualTo("알 수 없음=1");
    }

    @Test
    void unknownKey_ignored_andEmptyKeys_noFacets() {
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, sel("chip", "RTX 5070"));
        assertThat(ids(r)).hasSize(7);

        SpecFilter.Result none = SpecFilter.apply(groups, List.of(), specs, sel("socket", AM5));
        assertThat(none.facetGroups()).isEmpty();
        assertThat(ids(none)).hasSize(7);
    }

    @Test
    void keyWithNoValues_omitted() {
        List<SpecKey> keys = List.of(new SpecKey("socket", "소켓 구분"), new SpecKey("igpu", "내장그래픽"));
        assertThat(SpecFilter.apply(groups, keys, specs, Map.of()).facetGroups()).extracting(FacetGroup::key)
                .containsExactly("socket");
    }

    @Test
    void productWithSeveralValues_countedOncePerValue() {
        specs.get(1L).put("socket", List.of(new SpecValue(AM5, null), new SpecValue("AMD(소켓AM4)", null)));
        SpecFilter.Result r = SpecFilter.apply(groups, CPU_KEYS, specs, sel("socket", AM5, "socket", "AMD(소켓AM4)"));
        assertThat(ids(r)).containsExactly(1L, 2L, 3L);
        assertThat(r.facetGroups().get(2).options()).extracting(FacetValue::count).containsExactly(3, 2, 1, 1);
    }
}
