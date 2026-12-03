package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.catalog.PartSpecExtractor.CpuModel;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.GpuChip;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Kind;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Result;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Spec;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Tables;

/**
 * 상품명 → 상세검색 항목. 표는 11_migration_008.sql 의 실제 데이터(cpu_models · gpu_chips · brands)를 읽어 만든다
 * → DB 에 들어가는 글자 그대로 나오는지, 표의 모든 모델이 판정되는지 확인.
 */
class PartSpecExtractorTest {

    static final Path FILE = Path.of("..", "GlobalPrice_DB", "GlobalPrice_DB", "11_migration_008.sql");
    /** 11_migration_008.sql 의 category_spec_keys 데이터와 같은 키 */
    static final Set<String> CPU_KEYS = Set.of("maker", "code", "series", "kind", "socket", "cores", "threads", "igpu");
    static final Set<String> GPU_KEYS = Set.of("maker", "chipMaker", "series", "chip", "memory");

    static Tables tables;
    static final Map<String, String> CPU_NAMES = new LinkedHashMap<>();   // maker|code → model_name

    @BeforeAll
    static void load() throws IOException {
        String sql = Files.readString(FILE, StandardCharsets.UTF_8);
        Map<String, CpuModel> cpus = new HashMap<>();
        Matcher c = Pattern.compile("\\('(인텔|AMD)', '([^']+)',\\s*'([^']+)',\\s*'([^']+)',\\s*(\\d+), '([^']+)', "
                + "'([^']+)', '([^']+)',\\s*(\\d+),\\s*(\\d+), '([^']+)'\\)").matcher(sql);
        while (c.find()) {
            CpuModel m = new CpuModel(c.group(1), c.group(2), c.group(4), Integer.parseInt(c.group(5)), c.group(6),
                    c.group(7), c.group(8), Integer.parseInt(c.group(9)), Integer.parseInt(c.group(10)), c.group(11));
            cpus.put(Tables.cpuKey(m.maker(), m.modelCode()), m);
            CPU_NAMES.put(Tables.cpuKey(m.maker(), m.modelCode()), c.group(3));
        }
        Map<String, GpuChip> gpus = new HashMap<>();
        Matcher g = Pattern.compile("\\('((?:RTX|GTX|RX|Arc) [^']+)',\\s*'([^']+)', '([^']+)',\\s*(\\d+), ([\\d.]+),")
                .matcher(sql);
        while (g.find()) {
            gpus.put(g.group(1).toLowerCase(Locale.ROOT), new GpuChip(g.group(1), g.group(2), g.group(3),
                    new BigDecimal(g.group(4)), new BigDecimal(g.group(5))));
        }
        Map<String, String> brands = new HashMap<>();
        Matcher stmt = Pattern.compile("INSERT IGNORE INTO brands \\(brand_name\\) VALUES([^;]+);").matcher(sql);
        assertThat(stmt.find()).isTrue();
        Matcher b = Pattern.compile("'([^']+)'").matcher(stmt.group(1));
        while (b.find()) brands.put(b.group(1).toLowerCase(Locale.ROOT), b.group(1));
        tables = new Tables(cpus, gpus, brands, CPU_KEYS, GPU_KEYS);
        assertThat(cpus).hasSize(137);
        assertThat(gpus).hasSize(57);
        assertThat(brands).hasSize(18);
    }

    static Map<String, String> values(Optional<Result> r) {
        Map<String, String> out = new LinkedHashMap<>();
        r.orElseThrow().specs().forEach(s -> out.put(s.key(), s.value()));
        return out;
    }

    static Map<String, BigDecimal> ranks(Optional<Result> r) {
        Map<String, BigDecimal> out = new HashMap<>();
        r.orElseThrow().specs().forEach(s -> out.put(s.key(), s.rank()));
        return out;
    }

    static Optional<Result> x(String title) {
        return PartSpecExtractor.extract(title, tables);
    }

    // ---------- 표 전체 ----------

    /** cpu_models 137행 모두: 상품명 → 그 행의 글자 그대로 (구형 1~11세대 · EPYC 포함) */
    @Test
    void everyCpuModel_extractsItsOwnRow() {
        List<String> wrong = new ArrayList<>();
        tables.cpus().forEach((key, m) -> {
            String title = ("인텔".equals(m.maker()) ? "Intel " : "AMD ") + CPU_NAMES.get(key) + " Desktop Processor";
            Optional<Result> r = x(title);
            Map<String, String> expected = new LinkedHashMap<>();
            expected.put("maker", m.maker());
            expected.put("code", m.codeName());
            expected.put("series", m.series());
            expected.put("kind", m.kind());
            expected.put("socket", m.socket());
            expected.put("cores", m.cores() + "코어");
            expected.put("threads", m.threads() + "스레드");
            expected.put("igpu", m.igpu());
            if (r.isEmpty() || r.get().kind() != Kind.CPU || !values(r).equals(expected)) {
                wrong.add(title + " → " + r.map(res -> values(Optional.of(res))).orElse(null));
            }
        });
        assertThat(wrong).isEmpty();
    }

    /** gpu_chips 57행 모두: 칩셋 이름 · 제조사 · 시리즈 · 정렬 값이 그 행 그대로 */
    @Test
    void everyGpuChip_extractsItsOwnRow() {
        List<String> wrong = new ArrayList<>();
        tables.gpus().values().forEach(chip -> {
            String title = "MSI " + chip.chipName() + " 8GB Graphics Card";
            Optional<Result> r = x(title);
            Map<String, String> expected = Map.of("maker", "MSI", "chipMaker", chip.chipMaker(),
                    "series", chip.seriesName(), "chip", chip.chipName(), "memory", "8GB");
            if (r.isEmpty() || r.get().kind() != Kind.GPU || !values(r).equals(expected)
                    || ranks(r).get("chip").compareTo(chip.chipRank()) != 0
                    || ranks(r).get("series").compareTo(chip.seriesRank()) != 0) {
                wrong.add(title + " → " + r.map(res -> values(Optional.of(res))).orElse(null));
            }
        });
        assertThat(wrong).isEmpty();
    }

    // ---------- CPU ----------

    @Test
    void cpu_valuesAndRanks() {
        Optional<Result> r = x("AMD Ryzen 7 9800X3D 8-Core 16-Thread Desktop Processor");
        assertThat(r.orElseThrow().kind()).isEqualTo(Kind.CPU);
        assertThat(values(r)).containsExactly(
                Map.entry("maker", "AMD"), Map.entry("code", "그래니트 릿지 (2024)"),
                Map.entry("series", "라이젠 9000시리즈"), Map.entry("kind", "라이젠7-6세대"),
                Map.entry("socket", "AMD(소켓AM5)"), Map.entry("cores", "8코어"), Map.entry("threads", "16스레드"),
                Map.entry("igpu", "탑재"));
        Map<String, BigDecimal> rank = ranks(r);
        assertThat(rank.get("code")).isEqualByComparingTo("2024");
        assertThat(rank.get("kind")).isEqualByComparingTo("72024");                 // 7 × 10000 + 2024
        assertThat(rank.get("cores")).isEqualByComparingTo("8");
        assertThat(rank.get("threads")).isEqualByComparingTo("16");
        assertThat(rank.get("maker")).isNull();
        assertThat(rank.get("socket")).isNull();
        assertThat(rank.get("series")).isNull();
        assertThat(rank.get("igpu")).isNull();

        Map<String, BigDecimal> ultra = ranks(x("Intel Core Ultra 9 285K"));
        assertThat(ultra.get("kind")).isEqualByComparingTo("1092024");             // 인텔 1000000 + 9 × 10000 + 2024
    }

    @Test
    void cpu_titleVariants() {
        assertThat(values(x("Intel Core i5-14600KF 14 Cores up to 5.3 GHz"))).containsEntry("kind", "코어 i5 14세대")
                .containsEntry("igpu", "미탑재").containsEntry("socket", "인텔(소켓1700)");
        assertThat(values(x("Intel® Core™ Ultra 7 Processor 265K"))).containsEntry("kind", "코어 울트라7 시리즈2");
        assertThat(values(x("Intel Core Ultra 7 270K Plus"))).containsEntry("code", "애로우레이크-R (2026)");
        assertThat(values(x("AMD 라이젠7-6세대 9800X3D (그래니트 릿지) (정품)"))).containsEntry("kind", "라이젠7-6세대");
        assertThat(values(x("인텔 코어 울트라7 시리즈2 265K (애로우레이크)"))).containsEntry("cores", "20코어");
        assertThat(values(x("AMD EPYC™ 4585PX 16-Core"))).containsEntry("code", "그라도 (2025)")
                .containsEntry("kind", "EPYC 4005");
        assertThat(values(x("Intel Core i7 870 LGA1156"))).containsEntry("code", "네할렘 (2010)")
                .containsEntry("igpu", "미탑재");
        // 노트북용 CPU 단품은 분류 (완제품만 뺌)
        assertThat(x("Intel Core i5-12400 CPU for notebook")).isPresent();
    }

    /** 인텔 i7-7700 과 라이젠 7 7700 은 번호가 같아도 제조사로 구분 (pcparts.js 는 코어 표가 번호만 봐서 8코어로 나옴) */
    @Test
    void cpu_sameNumberDifferentMaker() {
        assertThat(values(x("Intel Core i7-7700 3.6GHz"))).containsEntry("cores", "4코어")
                .containsEntry("threads", "8스레드").containsEntry("code", "카비레이크 (2017)");
        assertThat(values(x("AMD Ryzen 7 7700"))).containsEntry("cores", "8코어")
                .containsEntry("code", "라파엘 (2022)");
    }

    // ---------- 그래픽카드 ----------

    @Test
    void gpu_valuesAndRanks() {
        Optional<Result> r = x("ASUS TUF Gaming GeForce RTX 5070 Ti 16GB GDDR7 OC Edition");
        assertThat(r.orElseThrow().kind()).isEqualTo(Kind.GPU);
        assertThat(values(r)).containsExactly(Map.entry("maker", "ASUS"), Map.entry("chipMaker", "NVIDIA"),
                Map.entry("series", "지포스 RTX 50"), Map.entry("chip", "RTX 5070 Ti"), Map.entry("memory", "16GB"));
        Map<String, BigDecimal> rank = ranks(r);
        assertThat(rank.get("series")).isEqualByComparingTo("50");
        assertThat(rank.get("chip")).isEqualByComparingTo("5070.5");
        assertThat(rank.get("memory")).isEqualByComparingTo("16");
        assertThat(rank.get("maker")).isNull();
        assertThat(rank.get("chipMaker")).isNull();
    }

    @Test
    void gpu_titleVariants() {
        assertThat(values(x("SAPPHIRE PULSE AMD Radeon RX 9070 XT 16GB"))).containsEntry("maker", "SAPPHIRE")
                .containsEntry("chipMaker", "AMD(ATi)").containsEntry("series", "라데온 RX 9000")
                .containsEntry("chip", "RX 9070 XT");
        assertThat(values(x("PowerColor Hellhound RX 7900 XTX 24GB"))).containsEntry("maker", "PowerColor")
                .containsEntry("chip", "RX 7900 XTX");
        assertThat(values(x("GIGABYTE AORUS GeForce RTX 4070 Ti SUPER Master 16G"))).containsEntry("chip",
                "RTX 4070 Ti SUPER").containsEntry("maker", "GIGABYTE");
        assertThat(values(x("GALAX GeForce RTX 4060 1-Click OC 8GB"))).containsEntry("maker", "갤럭시");
        assertThat(values(x("EMTEK 지포스 RTX 5060 Ti MIRACLE WHITE D7 16GB"))).containsEntry("maker", "이엠텍");
        assertThat(values(x("ROG Astral RTX 5090 32GB"))).containsEntry("maker", "ASUS")
                .containsEntry("memory", "32GB");
        // 보드 제조사가 없으면 maker 없이 (Intel 은 칩셋 제조사지 보드 제조사가 아님)
        assertThat(values(x("Intel Arc B580 Limited Edition 12GB"))).doesNotContainKey("maker")
                .containsEntry("chip", "Arc B580").containsEntry("chipMaker", "Intel");
        // 메모리 2 ~ 48GB 만
        assertThat(values(x("MSI RTX 5080 16GB"))).containsEntry("memory", "16GB");
        assertThat(values(x("MSI RTX 5080 with 1GB bonus"))).doesNotContainKey("memory");
    }

    /** pcparts.js 와 같은 순서: 그래픽카드 이름이 있으면 CPU 보다 먼저 */
    @Test
    void gpuNameWins_overCpuName() {
        assertThat(x("Ryzen 7 9800X3D + RTX 5080 Processor Bundle").orElseThrow().kind()).isEqualTo(Kind.GPU);
    }

    // ---------- 판정하지 않음 ----------

    @Test
    void notParts_orUnknownModels_giveNothing() {
        assertThat(x("CPU Cooler for Ryzen 7 9800X3D")).isEmpty();                 // 쿨러
        assertThat(x("ASUS RTX 5070 Ti Fan Replacement")).isEmpty();               // \bfan\b
        assertThat(x("ROG Gaming PC Ryzen 7 9800X3D RTX 5080")).isEmpty();          // 완제품
        assertThat(x("ASUS ROG Strix Laptop RTX 4060 i7-13700H")).isEmpty();        // 노트북
        assertThat(x("Used Intel Core i7-14700K")).isEmpty();                      // 중고
        assertThat(x("AMD Ryzen 7 1700")).isEmpty();                               // 표에 없는 모델
        assertThat(x("Intel Xeon Gold 6338")).isEmpty();                           // 제온은 표가 없음
        assertThat(x("NVIDIA RTX 2080 Ti")).isEmpty();                             // 표에 없는 칩셋
        assertThat(x("Apple iPhone 17 Pro 256GB")).isEmpty();
        assertThat(x("")).isEmpty();
        assertThat(x(null)).isEmpty();
        assertThat(PartSpecExtractor.extract("AMD Ryzen 7 9800X3D", Tables.EMPTY)).isEmpty();
    }

    /** 키는 category_spec_keys 에 있는 것만, 제조사는 brands 에 있는 것만 (DB 글자 그대로) */
    @Test
    void onlyKeysAndBrandsInDatabase() {
        Map<String, String> brands = new HashMap<>(tables.brands());
        brands.remove("zotac");
        brands.put("msi", "MSI(엠에스아이)");
        Tables limited = new Tables(tables.cpus(), tables.gpus(), brands, Set.of("maker", "code"),
                Set.of("maker", "chip"));
        assertThat(values(PartSpecExtractor.extract("ZOTAC RTX 5070 12GB", limited)))
                .containsExactly(Map.entry("chip", "RTX 5070"));
        assertThat(values(PartSpecExtractor.extract("MSI RTX 5070 12GB", limited)))
                .containsExactly(Map.entry("maker", "MSI(엠에스아이)"), Map.entry("chip", "RTX 5070"));
        assertThat(values(PartSpecExtractor.extract("AMD Ryzen 5 9600X", limited)))
                .containsOnlyKeys("maker", "code");
        // 키가 하나도 없으면 판정하지 않음
        Tables noKeys = new Tables(tables.cpus(), tables.gpus(), tables.brands(), Set.of(), Set.of());
        assertThat(PartSpecExtractor.extract("AMD Ryzen 5 9600X", noKeys)).isEmpty();
    }

    @Test
    void specValuesAreTrimmed() {
        assertThat(x("AMD Ryzen 5 9600X").orElseThrow().specs()).extracting(Spec::value)
                .allMatch(v -> v.equals(v.strip()) && !v.isEmpty());
    }
}
