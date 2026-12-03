package com.teamsoda.globalprice.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 연관 검색어 목록: 받은 순서 유지, 빈 단어 · 같은 단어 건너뜀, 없는 카테고리는 빈 목록 */
class RelatedKeywordsTest {

    @Test
    void keepsOrder_skipsBlankAndDuplicates() {
        RelatedKeywords r = new RelatedKeywords(null);
        r.use(List.of(new RelatedKeywords.Row(11, "라이젠 9800X3D"), new RelatedKeywords.Row(11, " "),
                new RelatedKeywords.Row(11, "라이젠 7500F "), new RelatedKeywords.Row(11, "라이젠 9800X3D"),
                new RelatedKeywords.Row(12, "RTX 5070")));
        assertThat(r.forCategory(11)).containsExactly("라이젠 9800X3D", "라이젠 7500F");
        assertThat(r.forCategory(12)).containsExactly("RTX 5070");
        assertThat(r.forCategory(99)).isEmpty();
    }

    @Test
    void reloadFailure_keepsPreviousList() {
        RelatedKeywords r = new RelatedKeywords(null);   // jdbc 없음 → 읽기 실패
        r.use(List.of(new RelatedKeywords.Row(11, "CPU 쿨러")));
        r.reload();
        assertThat(r.forCategory(11)).containsExactly("CPU 쿨러");
    }
}
