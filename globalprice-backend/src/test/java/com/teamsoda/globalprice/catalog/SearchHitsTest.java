package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

/** 검색 노출 수: 메모리에 모았다가 한 번에 저장, 실패해도 예외 없음 */
class SearchHitsTest {

    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    static Clock at(LocalDate d, int hour) {
        return Clock.fixed(d.atTime(hour, 0).atZone(SEOUL).toInstant(), SEOUL);
    }

    @SuppressWarnings("unchecked")
    List<Object[]> flushedRows() {
        ArgumentCaptor<List<Object[]>> rows = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).batchUpdate(sql.capture(), rows.capture());
        assertThat(sql.getValue()).contains("INSERT INTO product_search_hits")
                .contains("ON DUPLICATE KEY UPDATE hits = hits + VALUES(hits)");
        return rows.getValue();
    }

    @Test
    void record_onlyInMemory_thenFlushSavesAllAtOnce() {
        SearchHits hits = new SearchHits(jdbc, at(TODAY, 14));
        hits.record(List.of(1L, 2L, 1L));   // 같은 호출 안의 중복은 한 번
        hits.record(List.of(1L));
        verify(jdbc, never()).batchUpdate(anyString(), anyList());
        assertThat(hits.pendingHits(1, TODAY)).isEqualTo(2);
        assertThat(hits.pendingHits(2, TODAY)).isEqualTo(1);

        hits.flush();

        assertThat(flushedRows()).extracting(r -> r[0] + "/" + r[1] + "/" + r[2])
                .containsExactlyInAnyOrder("1/2026-12-03/2", "2/2026-12-03/1");
        assertThat(hits.pendingHits(1, TODAY)).isZero();
    }

    @Test
    void flush_nothingPending_noDbCall() {
        new SearchHits(jdbc, at(TODAY, 14)).flush();
        verify(jdbc, never()).batchUpdate(anyString(), anyList());
    }

    /** 날짜는 서울 기준 오늘 (UTC 로는 전날 밤이어도) */
    @Test
    void usesTodayInZone() {
        Instant utcLate = TODAY.minusDays(1).atTime(16, 30).toInstant(ZoneOffset.UTC);   // 서울 12/3 01:30
        SearchHits hits = new SearchHits(jdbc, Clock.fixed(utcLate, SEOUL));
        hits.record(List.of(5L));
        assertThat(hits.pendingHits(5, TODAY)).isEqualTo(1);
    }

    @Test
    void failures_neverThrow_andDropBatch() {
        when(jdbc.batchUpdate(anyString(), anyList())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));
        SearchHits hits = new SearchHits(jdbc, at(TODAY, 14));
        hits.record(List.of(1L));
        assertThatCode(hits::flush).doesNotThrowAnyException();
        assertThat(hits.pendingHits(1, TODAY)).isZero();

        SearchHits broken = new SearchHits(jdbc, null);   // 시계 없음 → 기록 실패도 예외 없음
        assertThatCode(() -> broken.record(List.of(1L))).doesNotThrowAnyException();
    }
}
