package com.teamsoda.globalprice.search;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 카테고리별 연관 검색어 (related_keywords, 11_migration_008).
 * 서버 시작 직후와 10분마다 활성(is_active) 행을 sort_order 순으로 다시 읽는다. 읽기에 실패하면 이전 목록을 계속 쓴다
 * ({@link CategoryCatalog} 와 같은 방식).
 */
@Component
public class RelatedKeywords {

    private static final Logger log = LoggerFactory.getLogger(RelatedKeywords.class);

    record Row(long categoryId, String keyword) {
    }

    private final JdbcTemplate jdbc;
    private volatile Map<Long, List<String>> byCategory = Map.of();
    private int lastCount = -1;

    public RelatedKeywords(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "PT10M")
    public void reload() {
        try {
            List<Row> rows = jdbc.query("""
                    SELECT category_id, keyword FROM related_keywords
                    WHERE is_active = TRUE ORDER BY category_id, sort_order, related_keyword_id""",
                    (rs, i) -> new Row(rs.getLong(1), rs.getString(2)));
            use(rows);
            if (rows.size() != lastCount) log.info("연관 검색어 {}개를 읽었어요", rows.size());
            lastCount = rows.size();
        } catch (RuntimeException e) {
            log.warn("연관 검색어를 읽지 못해 이전 목록을 씀. 11 마이그레이션(008) 적용 여부 확인: {}", e.getMessage());
        }
    }

    /** 읽은 행(카테고리 · sort_order 순)으로 목록을 바꾼다 (테스트에서도 씀). 빈 단어 · 같은 단어는 건너뛴다 */
    void use(List<Row> rows) {
        Map<Long, List<String>> m = new LinkedHashMap<>();
        for (Row r : rows) {
            String kw = r.keyword() == null ? "" : r.keyword().strip();
            if (kw.isEmpty()) continue;
            List<String> list = m.computeIfAbsent(r.categoryId(), c -> new ArrayList<>());
            if (!list.contains(kw)) list.add(kw);
        }
        Map<Long, List<String>> frozen = new LinkedHashMap<>();
        m.forEach((c, l) -> frozen.put(c, List.copyOf(l)));
        byCategory = Map.copyOf(frozen);
    }

    /** 카테고리의 연관 검색어 (순서대로). 없으면 빈 목록 */
    public List<String> forCategory(long categoryId) {
        return byCategory.getOrDefault(categoryId, List.of());
    }
}
