package com.teamsoda.globalprice.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 검색어 → 카테고리 판정 (DB category_keywords · category_source_ids, 11_migration_008).
 * 서버 시작 직후와 10분마다 다시 읽는다 ({@link com.teamsoda.globalprice.catalog.ModelCodes} 와 같은 방식).
 * 읽기에 실패하면 마지막으로 읽은 목록을 계속 쓴다.
 * <ul>
 *   <li>검색어가 category_keywords 의 단어를 포함하면 그 카테고리 (cpu → CPU, 글카 → 그래픽카드)</li>
 *   <li>영문 단어는 앞뒤가 다른 영문자와 붙어 있지 않을 때만 ("rtx5070" 은 rtx, "cpus" · "artx" 는 아님).
 *       뒤에 숫자가 붙는 것은 허용. 한글 단어는 어디에 있어도 됨 ("그래픽카드추천")</li>
 *   <li>단어 속 띄어쓰기는 있어도 없어도 같게 봄 ("그래픽 카드" = "그래픽카드")</li>
 *   <li>여러 단어가 맞으면 긴 단어가 이김 ("core ultra" 가 "core" 보다 먼저)</li>
 *   <li>검색어에 application.yml globalprice.category.exclude-keywords 단어(cooler, 쿨러, 메인보드 …)가 있으면
 *       카테고리로 판정하지 않음 (영문 복수형 s · es 포함)</li>
 * </ul>
 * 판정 결과의 쇼핑몰 카테고리 번호는 활성(is_active) 행만 담는다.
 */
@Component
public class CategoryCatalog {

    private static final Logger log = LoggerFactory.getLogger(CategoryCatalog.class);

    public record Category(long id, String name) {
    }

    /**
     * 판정 결과.
     * @param keyword           맞은 category_keywords 단어
     * @param sourceCategoryIds 쇼핑몰(mall_id)별 카테고리 번호 (활성만)
     */
    public record Match(Category category, String keyword, Map<Long, List<String>> sourceCategoryIds) {
        public Match {
            sourceCategoryIds = Map.copyOf(sourceCategoryIds);
        }

        /** 이 쇼핑몰에 붙일 카테고리 번호 (없으면 빈 목록) */
        public List<String> idsFor(long mallId) {
            return sourceCategoryIds.getOrDefault(mallId, List.of());
        }
    }

    record KeywordRow(String keyword, long categoryId, String categoryName) {
    }

    record SourceIdRow(long categoryId, long mallId, String sourceCategoryId) {
    }

    private record Rule(String keyword, Pattern pattern, Category category) {
    }

    private record Snapshot(List<Rule> rules, Map<Long, Map<Long, List<String>>> ids) {
        static final Snapshot EMPTY = new Snapshot(List.of(), Map.of());
    }

    /** application.yml: 검색어에 있으면 카테고리로 판정하지 않는 단어 (cooler, 쿨러, 메인보드 …) */
    public static final String EXCLUDE_PROPERTY = "globalprice.category.exclude-keywords";

    private final JdbcTemplate jdbc;
    private final List<Pattern> excludes;
    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private int lastCount = -1;

    @Autowired
    public CategoryCatalog(JdbcTemplate jdbc, Environment env) {
        this(jdbc, Binder.get(env).bind(EXCLUDE_PROPERTY, Bindable.listOf(String.class)).orElse(List.of()));
    }

    public CategoryCatalog(JdbcTemplate jdbc, List<String> excludeKeywords) {
        this.jdbc = jdbc;
        this.excludes = excludeKeywords.stream().map(CategoryCatalog::normalize).filter(s -> !s.isEmpty())
                .map(k -> pattern(k, true)).toList();
    }

    @Scheduled(fixedDelayString = "PT10M")
    public void reload() {
        try {
            List<KeywordRow> keywords = jdbc.query("""
                    SELECT k.keyword, c.category_id, c.category_name
                    FROM category_keywords k JOIN categories c ON c.category_id = k.category_id
                    ORDER BY k.category_keyword_id""",
                    (rs, i) -> new KeywordRow(rs.getString(1), rs.getLong(2), rs.getString(3)));
            List<SourceIdRow> ids = jdbc.query("""
                    SELECT category_id, mall_id, source_category_id FROM category_source_ids
                    WHERE is_active = TRUE ORDER BY category_source_id""",
                    (rs, i) -> new SourceIdRow(rs.getLong(1), rs.getLong(2), rs.getString(3)));
            use(keywords, ids);
            if (keywords.size() != lastCount) {
                log.info("카테고리 검색어 {}개 · 쇼핑몰 카테고리 번호 {}개를 읽었어요", keywords.size(), ids.size());
            }
            lastCount = keywords.size();
        } catch (RuntimeException e) {
            log.warn("카테고리 검색어를 읽지 못해 이전 목록을 씀. 11 마이그레이션(008) 적용 여부 확인: {}", e.getMessage());
        }
    }

    /** 읽은 행으로 목록을 바꾼다 (테스트에서도 씀). 빈 단어 · 빈 번호는 건너뛴다 */
    void use(List<KeywordRow> keywords, List<SourceIdRow> sourceIds) {
        List<Rule> rules = new ArrayList<>();
        for (KeywordRow k : keywords) {
            String kw = normalize(k.keyword());
            if (kw.isEmpty()) continue;
            rules.add(new Rule(kw, pattern(kw, false), new Category(k.categoryId(), k.categoryName())));
        }
        // 긴 단어 먼저 (같은 길이면 DB 순서 유지)
        rules.sort(Comparator.comparingInt((Rule r) -> r.keyword().replace(" ", "").length()).reversed());

        Map<Long, Map<Long, List<String>>> ids = new LinkedHashMap<>();
        for (SourceIdRow r : sourceIds) {
            String id = r.sourceCategoryId() == null ? "" : r.sourceCategoryId().strip();
            if (id.isEmpty()) continue;
            List<String> list = ids.computeIfAbsent(r.categoryId(), c -> new LinkedHashMap<>())
                    .computeIfAbsent(r.mallId(), m -> new ArrayList<>());
            if (!list.contains(id)) list.add(id);
        }
        Map<Long, Map<Long, List<String>>> frozen = new LinkedHashMap<>();
        ids.forEach((cat, byMall) -> {
            Map<Long, List<String>> m = new LinkedHashMap<>();
            byMall.forEach((mall, list) -> m.put(mall, List.copyOf(list)));
            frozen.put(cat, Map.copyOf(m));
        });
        snapshot = new Snapshot(List.copyOf(rules), Map.copyOf(frozen));
    }

    /** 검색어(원문 · 영어로 바꾼 검색어 등) 중 하나라도 카테고리 단어를 포함하면 그 카테고리 */
    public Optional<Match> detect(String... texts) {
        Snapshot s = snapshot;
        if (s.rules().isEmpty()) return Optional.empty();
        List<String> normalized = new ArrayList<>();
        for (String t : texts) {
            String n = normalize(t);
            if (!n.isEmpty()) normalized.add(n);
        }
        // 부품 · 주변기기 검색어 ("cpu 쿨러", "그래픽카드 파워", "메인보드 cpu 세트") → 카테고리로 좁히지 않음
        for (Pattern x : excludes) {
            for (String t : normalized) {
                if (x.matcher(t).find()) return Optional.empty();
            }
        }
        for (Rule r : s.rules()) {
            for (String t : normalized) {
                if (r.pattern().matcher(t).find()) {
                    return Optional.of(new Match(r.category(), r.keyword(),
                            s.ids().getOrDefault(r.category().id(), Map.of())));
                }
            }
        }
        return Optional.empty();
    }

    public int keywordCount() {
        return snapshot.rules().size();
    }

    static String normalize(String s) {
        return s == null ? "" : s.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /**
     * 영문으로 시작하면 앞에 영문자가 없어야, 영문으로 끝나면 뒤에 영문자가 없어야 함. 띄어쓰기는 선택.
     * plural = true 면 영문 끝에 s · es 가 붙어도 같은 단어 (coolers, fans)
     */
    private static Pattern pattern(String keyword, boolean plural) {
        StringBuilder body = new StringBuilder();
        String[] words = keyword.split(" ");
        for (int i = 0; i < words.length; i++) {
            if (i > 0) body.append("\\s*");
            body.append(Pattern.quote(words[i]));
        }
        String before = isLatin(keyword.charAt(0)) ? "(?<![a-z])" : "";
        boolean latinEnd = isLatin(keyword.charAt(keyword.length() - 1));
        String after = !latinEnd ? "" : plural ? "(?:e?s)?(?![a-z])" : "(?![a-z])";
        return Pattern.compile(before + body + after);
    }

    private static boolean isLatin(char c) {
        return c >= 'a' && c <= 'z';
    }
}
