package com.teamsoda.globalprice.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.teamsoda.globalprice.search.CategoryCatalog.KeywordRow;
import com.teamsoda.globalprice.search.CategoryCatalog.Match;
import com.teamsoda.globalprice.search.CategoryCatalog.SourceIdRow;

/** 검색어 → 카테고리 판정 (11_migration_008 의 category_keywords · category_source_ids 와 같은 값) */
class CategoryCatalogTest {

    static final long CPU = 11;
    static final long GPU = 12;
    static final long EBAY = 1;
    static final long ALI = 3;

    CategoryCatalog catalog = new CategoryCatalog(null);

    @BeforeEach
    void setUp() {
        catalog.use(List.of(
                        new KeywordRow("cpu", CPU, "CPU"), new KeywordRow("프로세서", CPU, "CPU"),
                        new KeywordRow("ryzen", CPU, "CPU"), new KeywordRow("core ultra", CPU, "CPU"),
                        new KeywordRow("그래픽카드", GPU, "그래픽카드"), new KeywordRow("그래픽 카드", GPU, "그래픽카드"),
                        new KeywordRow("글카", GPU, "그래픽카드"), new KeywordRow("graphics card", GPU, "그래픽카드"),
                        new KeywordRow("rtx", GPU, "그래픽카드"), new KeywordRow("  ", GPU, "그래픽카드")),
                List.of(new SourceIdRow(CPU, EBAY, "164"), new SourceIdRow(GPU, EBAY, "27386"),
                        new SourceIdRow(CPU, ALI, " 70803003 "), new SourceIdRow(CPU, EBAY, "164")));
    }

    private String name(String... q) {
        return catalog.detect(q).map(m -> m.category().name()).orElse(null);
    }

    @Test
    void containsKeyword_detectsCategory() {
        assertThat(name("cpu")).isEqualTo("CPU");
        assertThat(name("AMD CPU 추천")).isEqualTo("CPU");
        assertThat(name("라이젠 프로세서")).isEqualTo("CPU");
        assertThat(name("Intel Core Ultra 7 265K")).isEqualTo("CPU");
        assertThat(name("글카")).isEqualTo("그래픽카드");
        assertThat(name("그래픽카드추천")).isEqualTo("그래픽카드");    // 한글은 붙어 있어도 됨
        assertThat(name("그래픽  카드")).isEqualTo("그래픽카드");
        assertThat(name("Graphics Card 16GB")).isEqualTo("그래픽카드");
        assertThat(name("rtx5070")).isEqualTo("그래픽카드");           // 영문 뒤 숫자는 허용
    }

    @Test
    void latinKeyword_needsWordBoundary() {
        assertThat(name("cpus")).isNull();
        assertThat(name("smartx")).isNull();
        assertThat(name("artx 300")).isNull();
        assertThat(name("아이폰 17")).isNull();
        assertThat(name("")).isNull();
        assertThat(catalog.detect((String) null)).isEmpty();
    }

    /** 원문에 없어도 영어로 바꾼 검색어에 있으면 판정 */
    @Test
    void checksEveryGivenText() {
        assertThat(name("비디오 처리장치", "graphics card")).isEqualTo("그래픽카드");
    }

    /** 긴 단어가 이김: "rtx 그래픽카드" 는 둘 다 그래픽카드지만, "ryzen" + "rtx" 처럼 다를 땐 긴 쪽 */
    @Test
    void longerKeywordWins() {
        assertThat(catalog.detect("ryzen rtx").orElseThrow().keyword()).isEqualTo("ryzen");
        assertThat(catalog.detect("core ultra rtx").orElseThrow().keyword()).isEqualTo("core ultra");
    }

    @Test
    void match_carriesActiveSourceIdsPerMall() {
        Match cpu = catalog.detect("cpu").orElseThrow();
        assertThat(cpu.category().id()).isEqualTo(CPU);
        assertThat(cpu.idsFor(EBAY)).containsExactly("164");          // 중복 행은 한 번만
        assertThat(cpu.idsFor(ALI)).containsExactly("70803003");      // 앞뒤 공백 제거
        assertThat(cpu.idsFor(99)).isEmpty();
        assertThat(catalog.detect("글카").orElseThrow().idsFor(EBAY)).containsExactly("27386");
        assertThat(catalog.keywordCount()).isEqualTo(9);               // 빈 단어는 건너뜀
    }

    @Test
    @SuppressWarnings("unchecked")
    void reload_readsDatabase_andKeepsPreviousOnFailure() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            return sql.contains("category_keywords")
                    ? List.of(new KeywordRow("gpu", GPU, "그래픽카드"))
                    : List.of(new SourceIdRow(GPU, EBAY, "27386"));
        });
        CategoryCatalog db = new CategoryCatalog(jdbc);
        db.reload();
        assertThat(db.detect("gpu").orElseThrow().idsFor(EBAY)).containsExactly("27386");

        // 테이블이 없거나 DB 가 끊기면 이전 목록 유지
        when(jdbc.query(anyString(), any(RowMapper.class)))
                .thenThrow(new DataAccessResourceFailureException("down"));
        db.reload();
        assertThat(db.detect("gpu")).isPresent();
    }
}
