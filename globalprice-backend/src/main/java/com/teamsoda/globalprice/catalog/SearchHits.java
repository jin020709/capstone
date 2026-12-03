package com.teamsoda.globalprice.catalog;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * 검색 결과 노출 수 (product_search_hits, 11_migration_008).
 * <ul>
 *   <li>{@link #record} 는 메모리에만 더한다 (DB 호출 없음 → 검색 응답 속도에 영향 없음)</li>
 *   <li>{@link #flush} 가 몇 초마다 · 서버 종료 때 모아 둔 수를 한 번에 저장
 *       (있으면 hits 증가, 없으면 새 행). 날짜는 기록한 시점의 오늘 (globalprice.zone 기준)</li>
 *   <li>저장에 실패하면 그 묶음은 버리고 경고만 남긴다 (검색 · 다음 저장에 영향 없음)</li>
 * </ul>
 */
@Component
public class SearchHits {

    private static final Logger log = LoggerFactory.getLogger(SearchHits.class);

    record Key(long productId, LocalDate date) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Map<Key, Integer> pending = new ConcurrentHashMap<>();

    public SearchHits(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** 상품마다 오늘 +1 (같은 호출 안의 중복 ID 는 한 번만). 예외를 던지지 않는다 */
    public void record(Collection<Long> productIds) {
        try {
            LocalDate today = LocalDate.now(clock);
            productIds.stream().distinct().forEach(id ->
                    pending.merge(new Key(id, today), 1, Integer::sum));
        } catch (RuntimeException e) {
            log.warn("검색 노출 수 기록 실패 (검색은 정상 응답): {}", e.getMessage());
        }
    }

    /** 모아 둔 수를 저장한다 (5초마다 · 종료 때) */
    @Scheduled(fixedDelayString = "PT5S")
    @PreDestroy
    public synchronized void flush() {
        if (pending.isEmpty()) return;
        List<Object[]> rows = new ArrayList<>();
        for (Key k : List.copyOf(pending.keySet())) {
            // merge · remove 는 키 단위로 원자적: remove 뒤에 들어온 증가분은 새 값으로 쌓여 다음 저장에 들어감
            Integer n = pending.remove(k);
            if (n != null && n > 0) rows.add(new Object[] { k.productId(), k.date(), n });
        }
        if (rows.isEmpty()) return;
        try {
            jdbc.batchUpdate("""
                    INSERT INTO product_search_hits (product_id, hit_date, hits) VALUES (?, ?, ?)
                    ON DUPLICATE KEY UPDATE hits = hits + VALUES(hits)""", rows);
        } catch (RuntimeException e) {
            log.warn("검색 노출 수 {}건 저장 실패, 버림: {}", rows.size(), e.getMessage());
        }
    }

    /** 아직 저장 안 된 수 (테스트용) */
    int pendingHits(long productId, LocalDate date) {
        return pending.getOrDefault(new Key(productId, date), 0);
    }
}
