package com.teamsoda.globalprice.search;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.teamsoda.globalprice.search.SpecFilter.SpecKey;
import com.teamsoda.globalprice.search.SpecFilter.SpecValue;

/**
 * 상세검색 DB 읽기 (11_migration_008).
 * <ul>
 *   <li>category_spec_keys: 서버 시작 직후와 10분마다 다시 읽음. 실패하면 이전 목록 유지</li>
 *   <li>product_specs: 검색마다 결과 상품 ID 로 읽음. 실패하면 빈 값 (상세검색 없이 검색은 그대로)</li>
 * </ul>
 */
@Component
public class SpecFacets {

    private static final Logger log = LoggerFactory.getLogger(SpecFacets.class);
    private static final int CHUNK = 500;

    record KeyRow(long categoryId, String key, String label) {
    }

    private final JdbcTemplate jdbc;
    private volatile Map<Long, List<SpecKey>> keys = Map.of();
    private int lastCount = -1;

    public SpecFacets(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "PT10M")
    public void reload() {
        try {
            List<KeyRow> rows = jdbc.query("""
                    SELECT category_id, spec_key, display_name FROM category_spec_keys
                    ORDER BY category_id, sort_order, category_spec_key_id""",
                    (rs, i) -> new KeyRow(rs.getLong(1), rs.getString(2), rs.getString(3)));
            use(rows);
            if (rows.size() != lastCount) log.info("상세검색 항목 키 {}개를 읽었어요", rows.size());
            lastCount = rows.size();
        } catch (RuntimeException e) {
            log.warn("상세검색 항목 키를 읽지 못해 이전 목록을 씀. 11 마이그레이션(008) 적용 여부 확인: {}", e.getMessage());
        }
    }

    /** 읽은 행으로 목록을 바꾼다 (테스트에서도 씀). 행은 카테고리 · sort_order 순 */
    void use(List<KeyRow> rows) {
        Map<Long, List<SpecKey>> m = new LinkedHashMap<>();
        for (KeyRow r : rows) m.computeIfAbsent(r.categoryId(), c -> new ArrayList<>()).add(new SpecKey(r.key(), r.label()));
        Map<Long, List<SpecKey>> frozen = new LinkedHashMap<>();
        m.forEach((c, l) -> frozen.put(c, List.copyOf(l)));
        keys = Map.copyOf(frozen);
    }

    /** 카테고리의 항목 (sort_order 순). 없으면 빈 목록 */
    public List<SpecKey> keysFor(long categoryId) {
        return keys.getOrDefault(categoryId, List.of());
    }

    /** 상품 ID → 항목 키 → 값들 (MANUAL · AUTO 모두) */
    public Map<Long, Map<String, List<SpecValue>>> specsOf(Collection<Long> productIds) {
        Map<Long, Map<String, List<SpecValue>>> out = new LinkedHashMap<>();
        if (productIds.isEmpty()) return out;
        List<Long> ids = productIds.stream().distinct().toList();
        try {
            for (int from = 0; from < ids.size(); from += CHUNK) {
                List<Long> part = ids.subList(from, Math.min(ids.size(), from + CHUNK));
                String in = String.join(",", java.util.Collections.nCopies(part.size(), "?"));
                jdbc.query("SELECT product_id, spec_key, spec_value, value_rank FROM product_specs WHERE product_id IN ("
                        + in + ") ORDER BY product_spec_id", rs -> {
                    out.computeIfAbsent(rs.getLong(1), p -> new LinkedHashMap<>())
                            .computeIfAbsent(rs.getString(2), k -> new ArrayList<>())
                            .add(new SpecValue(rs.getString(3), rs.getBigDecimal(4)));
                }, part.toArray());
            }
        } catch (RuntimeException e) {
            log.warn("상세검색 항목을 읽지 못해 상세검색 없이 응답: {}", e.getMessage());
            return Map.of();
        }
        return out;
    }
}
