package com.teamsoda.globalprice.catalog;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 상품명 → CPU · 그래픽카드 상세검색 항목 (product_specs, 11_migration_008).
 * 판정 규칙은 프론트 GlobalPrice_frontend/static/js/pcparts.js 를 옮긴 것이고 (그래픽카드 먼저, 다음 CPU),
 * 항목 값은 DB 표(cpu_models · gpu_chips · brands)에 들어 있는 글자를 그대로 쓴다.
 * <ul>
 *   <li>모델이 DB 표에 없으면 항목을 만들지 않는다 (제온 · FX 처럼 pcparts.js 가 상품명으로만 판정하는 것도 제외)</li>
 *   <li>키는 category_spec_keys 에 있는 것만 (DB 에서 키를 빼면 그 항목은 저장하지 않음)</li>
 *   <li>value_rank 는 pcparts.js 의 sort 값 (클수록 앞). 정렬 키가 없는 항목(maker · socket · series(CPU) · igpu · chipMaker)은 null</li>
 * </ul>
 * DB 를 모르는 순수 클래스. 표는 {@link PartSpecService} 가 읽어 {@link Tables} 로 넘긴다.
 */
public final class PartSpecExtractor {

    private PartSpecExtractor() {
    }

    public enum Kind { CPU, GPU }

    /** product_specs 1행 (spec_key, spec_value, value_rank) */
    public record Spec(String key, String value, BigDecimal rank) {
    }

    public record Result(Kind kind, List<Spec> specs) {
    }

    /** cpu_models 1행 */
    public record CpuModel(String maker, String modelCode, String codeName, int codeYear, String series, String kind,
                           String socket, int cores, int threads, String igpu) {
    }

    /** gpu_chips 1행 */
    public record GpuChip(String chipName, String chipMaker, String seriesName, BigDecimal seriesRank,
                          BigDecimal chipRank) {
    }

    /**
     * DB 표 묶음.
     * @param cpus     키: maker + "|" + model_code 대문자 (인텔|14600K)
     * @param gpus     키: chip_name 소문자 (rtx 5070 ti)
     * @param brands   키: brand_name 소문자 → DB 의 brand_name 그대로
     * @param cpuKeys  category_spec_keys 의 CPU 키
     * @param gpuKeys  category_spec_keys 의 그래픽카드 키
     */
    public record Tables(Map<String, CpuModel> cpus, Map<String, GpuChip> gpus, Map<String, String> brands,
                         Set<String> cpuKeys, Set<String> gpuKeys) {
        public static final Tables EMPTY = new Tables(Map.of(), Map.of(), Map.of(), Set.of(), Set.of());

        public boolean isEmpty() {
            return (cpus.isEmpty() || cpuKeys.isEmpty()) && (gpus.isEmpty() || gpuKeys.isEmpty());
        }

        static String cpuKey(String maker, String modelCode) {
            return maker + "|" + modelCode.toUpperCase(Locale.ROOT);
        }
    }

    private static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    // ---------- pcparts.js 와 같은 정규식 ----------
    // 액세서리 · 완제품 · 중고는 분류하지 않음 (쿨러 · 노트북 · 본체 등)
    private static final Pattern NOT_PART = Pattern.compile("t-?shirt|티셔츠|magnet|keychain|key\\s*chain|porte-cl|sticker"
            + "|poster|\\bmug\\b|ornament|jewel|earring|necklace|cufflink|gift|mainboard|motherboard|메인보드|cooler|쿨러"
            + "|\\bfan\\b|thermal|paste|bracket|holder|backplate|riser|cable|\\bused\\b|중고|refurb", CI);
    // 노트북 · 본체 완제품은 빼되, '노트북용 CPU(프로세서)' 단품은 분류함
    private static final Pattern SYSTEM = Pattern.compile(
            "laptop|notebook|노트북|desktop\\s*pc|gaming\\s*pc|완제품|본체|mini\\s*pc", CI);
    private static final Pattern CHIP_ONLY = Pattern.compile("processor|\\bcpu\\b|프로세서", CI);

    private static final Pattern ULTRA_EN = Pattern.compile(
            "(?:core\\s*)?ultra\\s*([579])\\s*(?:processor\\s*)?-?\\s*(2\\d{2}[a-z]{0,2})(\\s*plus)?", CI);
    private static final Pattern ULTRA_KO = Pattern.compile(
            "울트라\\s*([579])\\s*(?:시리즈\\s*2\\s*)?(2\\d{2}[a-z]{0,2})(\\s*plus)?", CI);
    private static final Pattern CORE_NEW = Pattern.compile("\\bi([3579])\\s*-?\\s*(1[0-4])(\\d{3}[a-z]{0,2})", CI);
    private static final Pattern RYZEN_EN = Pattern.compile("ryzen\\s*([3579])\\s*(?:pro\\s*)?(\\d{4}[a-z0-9]{0,3})", CI);
    private static final Pattern RYZEN_KO = Pattern.compile(
            "라이젠\\s*([3579])(?:\\s*-\\s*\\d세대)?\\s*(\\d{4}[a-z0-9]{0,3})", CI);
    private static final Pattern EPYC_1 = Pattern.compile("epyc\\s*(?:™\\s*)?(4\\d{2}[45]p?x?)", CI);
    private static final Pattern EPYC_2 = Pattern.compile("epyc\\s*(?:™\\s*)?(4\\d{3}p?x?)", CI);
    private static final Pattern CORE_OLD_1 = Pattern.compile("\\bi([3579])\\s*-?\\s*([2-9])(\\d{2,3})([a-z]{0,2})\\b", CI);
    private static final Pattern CORE_OLD_2 = Pattern.compile("\\bi([3579])\\s*-?\\s*(\\d)(\\d{2})([a-z]{0,2})\\b", CI);

    private static final Pattern GPU_NV = Pattern.compile("\\b(rtx|gtx)\\s*-?\\s*(\\d{4})\\s*(ti\\s*super|ti|super)?", CI);
    private static final Pattern GPU_RX = Pattern.compile("\\brx\\s*-?\\s*(\\d{4})\\s*(xtx|xt|gre)?", CI);
    private static final Pattern GPU_ARC = Pattern.compile("\\barc\\s*(?:pro\\s*)?([ab])(\\d{3})", CI);
    private static final Pattern MEMORY = Pattern.compile("(\\d{1,2})\\s*GB", CI);

    /** 그래픽카드 제조사 (보드 제조사): pcparts.js BOARD 표. 이름은 brands 의 brand_name 과 같아야 저장됨 */
    private static final List<Map.Entry<String, Pattern>> BOARD = List.of(
            Map.entry("ASUS", Pattern.compile("\\basus\\b|\\brog\\b|\\btuf\\b", CI)),
            Map.entry("MSI", Pattern.compile("\\bmsi\\b", CI)),
            Map.entry("GIGABYTE", Pattern.compile("gigabyte|\\baorus\\b", CI)),
            Map.entry("ZOTAC", Pattern.compile("zotac", CI)),
            Map.entry("PALIT", Pattern.compile("palit", CI)),
            Map.entry("GAINWARD", Pattern.compile("gainward", CI)),
            Map.entry("INNO3D", Pattern.compile("inno3d", CI)),
            Map.entry("이엠텍", Pattern.compile("emtek|이엠텍", CI)),
            Map.entry("갤럭시", Pattern.compile("galax|갤럭시", CI)),
            Map.entry("MANLI", Pattern.compile("manli", CI)),
            Map.entry("COLORFUL", Pattern.compile("colorful", CI)),
            Map.entry("PNY", Pattern.compile("\\bpny\\b", CI)),
            Map.entry("SAPPHIRE", Pattern.compile("sapphire", CI)),
            Map.entry("PowerColor", Pattern.compile("powercolor", CI)),
            Map.entry("XFX", Pattern.compile("\\bxfx\\b", CI)),
            Map.entry("ASRock", Pattern.compile("asrock", CI)),
            Map.entry("ACER", Pattern.compile("\\bacer\\b|predator", CI)),
            Map.entry("SPARKLE", Pattern.compile("sparkle", CI)));

    /** 상품명이 표에 있는 CPU · 그래픽카드면 항목, 아니면 빈 값 */
    public static Optional<Result> extract(String title, Tables t) {
        String n = title == null ? "" : title;
        if (n.isBlank() || t == null || t.isEmpty()) return Optional.empty();
        if (NOT_PART.matcher(n).find()) return Optional.empty();
        if (SYSTEM.matcher(n).find() && !CHIP_ONLY.matcher(n).find()) return Optional.empty();
        // pcparts.js 와 같은 순서: 그래픽카드 이름(rtx · rx · arc)이 있으면 그래픽카드로 판정하고 CPU 는 보지 않음
        String chipName = gpuChipName(n);
        if (chipName != null) return gpu(n, chipName, t);
        return cpu(n, t);
    }

    // ---------- 그래픽카드 ----------

    /** pcparts.js gpu() 와 같은 칩셋 이름 (RTX 5070 Ti, RTX 4070 Ti SUPER, RX 7900 XTX, Arc B580) */
    static String gpuChipName(String n) {
        Matcher m = GPU_NV.matcher(n);
        if (m.find()) {
            String suf = "";
            if (m.group(3) != null) {
                suf = " " + m.group(3).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")
                        .replace("ti", "Ti").replace("super", "SUPER");
            }
            return m.group(1).toUpperCase(Locale.ROOT) + " " + m.group(2) + suf;
        }
        m = GPU_RX.matcher(n);
        if (m.find()) {
            return "RX " + m.group(1) + (m.group(2) != null ? " " + m.group(2).toUpperCase(Locale.ROOT) : "");
        }
        m = GPU_ARC.matcher(n);
        if (m.find()) return "Arc " + m.group(1).toUpperCase(Locale.ROOT) + m.group(2);
        return null;
    }

    private static Optional<Result> gpu(String n, String chipName, Tables t) {
        GpuChip chip = t.gpus().get(chipName.toLowerCase(Locale.ROOT));
        if (chip == null || t.gpuKeys().isEmpty()) return Optional.empty();
        List<Spec> out = new ArrayList<>();
        String board = board(n, t);
        if (board != null) add(out, t.gpuKeys(), "maker", board, null);
        add(out, t.gpuKeys(), "chipMaker", chip.chipMaker(), null);
        add(out, t.gpuKeys(), "series", chip.seriesName(), chip.seriesRank());
        add(out, t.gpuKeys(), "chip", chip.chipName(), chip.chipRank());
        Matcher mem = MEMORY.matcher(n);
        if (mem.find()) {
            int gb = Integer.parseInt(mem.group(1));
            if (gb >= 2 && gb <= 48) add(out, t.gpuKeys(), "memory", gb + "GB", BigDecimal.valueOf(gb));
        }
        return out.isEmpty() ? Optional.empty() : Optional.of(new Result(Kind.GPU, List.copyOf(out)));
    }

    /** BOARD 표 순서로 처음 맞는 제조사. brands 에 없으면 null (DB 글자 그대로 씀) */
    private static String board(String n, Tables t) {
        for (Map.Entry<String, Pattern> b : BOARD) {
            if (b.getValue().matcher(n).find()) return t.brands().get(b.getKey().toLowerCase(Locale.ROOT));
        }
        return null;
    }

    // ---------- CPU ----------

    /** 상품명 → (제조사, 모델 번호). pcparts.js cpu() 와 같은 순서 · 정규식. 제온 · FX · A 시리즈는 표가 없어 null */
    static String[] cpuModel(String n) {
        Matcher m;
        if ((m = ULTRA_EN.matcher(n)).find() || (m = ULTRA_KO.matcher(n)).find()) {
            return new String[] { "인텔", m.group(2) };
        }
        if ((m = CORE_NEW.matcher(n)).find()) return new String[] { "인텔", m.group(2) + m.group(3) };
        if ((m = RYZEN_EN.matcher(n)).find() || (m = RYZEN_KO.matcher(n)).find()) {
            return new String[] { "AMD", m.group(2) };
        }
        if ((m = EPYC_1.matcher(n)).find() || (m = EPYC_2.matcher(n)).find()) return new String[] { "AMD", m.group(1) };
        if ((m = CORE_OLD_1.matcher(n)).find() || (m = CORE_OLD_2.matcher(n)).find()) {
            return new String[] { "인텔", m.group(2) + m.group(3) + m.group(4) };
        }
        return null;
    }

    private static Optional<Result> cpu(String n, Tables t) {
        String[] mm = cpuModel(n);
        if (mm == null || t.cpuKeys().isEmpty()) return Optional.empty();
        CpuModel c = t.cpus().get(Tables.cpuKey(mm[0], mm[1]));
        if (c == null) return Optional.empty();
        Set<String> keys = t.cpuKeys();
        List<Spec> out = new ArrayList<>();
        add(out, keys, "maker", c.maker(), null);
        add(out, keys, "code", c.codeName(), BigDecimal.valueOf(c.codeYear()));
        add(out, keys, "series", c.series(), null);
        add(out, keys, "kind", c.kind(), BigDecimal.valueOf(kindRank(c)));
        add(out, keys, "socket", c.socket(), null);
        add(out, keys, "cores", c.cores() + "코어", BigDecimal.valueOf(c.cores()));
        add(out, keys, "threads", c.threads() + "스레드", BigDecimal.valueOf(c.threads()));
        add(out, keys, "igpu", c.igpu(), null);
        return out.isEmpty() ? Optional.empty() : Optional.of(new Result(Kind.CPU, List.copyOf(out)));
    }

    /** pcparts.js sort.kind: (인텔이면 1000000) + 종류 첫 숫자 × 10000 + 연도 */
    static long kindRank(CpuModel c) {
        Matcher d = Pattern.compile("\\d").matcher(c.kind());
        int digit = d.find() ? d.group().charAt(0) - '0' : 0;
        return ("인텔".equals(c.maker()) ? 1_000_000L : 0L) + digit * 10_000L + c.codeYear();
    }

    private static void add(List<Spec> out, Set<String> keys, String key, String value, BigDecimal rank) {
        if (!keys.contains(key) || value == null || value.isBlank()) return;
        out.add(new Spec(key, value.strip(), rank));
    }
}
