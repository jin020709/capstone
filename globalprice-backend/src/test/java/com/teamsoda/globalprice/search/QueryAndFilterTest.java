package com.teamsoda.globalprice.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.source.MallSource.MallOffer;
import com.teamsoda.globalprice.source.MallSource.StockStatus;

class QueryAndFilterTest {

    QueryNormalizer normalizer = new QueryNormalizer(SeedAliases.load());   // 실제 별칭 데이터 (05 · 08 마이그레이션)
    ResultFilter filter = new ResultFilter(com.teamsoda.globalprice.support.RealConfig.filter(List.of("used", "refurbished", "for parts", "salvage", "as-is", "중고", "리퍼"),
            List.of("case", "cover", "protector", "screen protector", "charger", "케이스", "필름")));

    @Test
    void normalize_trimsAndTranslates() {
        var q = normalizer.normalize("  아이폰   17  ");
        assertThat(q.normalized()).isEqualTo("아이폰 17");
        assertThat(q.sourceQuery()).isEqualTo("iphone 17");
        assertThat(normalizer.normalize("갤럭시s25 울트라").sourceQuery()).isEqualTo("galaxy s25 ultra");
        assertThat(normalizer.normalize("아이폰17").sourceQuery()).isEqualTo("iphone 17");
        assertThat(normalizer.normalize("프로틴").sourceQuery()).isEqualTo("프로틴");   // 사전에 없는 한글은 그대로
        assertThat(normalizer.normalize("MacBook Air").sourceQuery()).isEqualTo("MacBook Air");
    }

    /** 액세서리를 찾는 검색어면 쇼핑몰 검색을 휴대폰 범주로 좁히면 안 됨 (케이스가 안 나오게 됨) */
    @Test
    void wantsAccessory_detectsAccessorySearches() {
        assertThat(filter.wantsAccessory("iphone 15 case")).isTrue();
        assertThat(filter.wantsAccessory("poco x8 pro screen protector")).isTrue();
        assertThat(filter.wantsAccessory("케이스 아이폰")).isTrue();
        assertThat(filter.wantsAccessory("for iphone 15")).isTrue();
        assertThat(filter.wantsAccessory("poco x8 pro")).isFalse();
        assertThat(filter.wantsAccessory("iphone 15")).isFalse();
        assertThat(filter.wantsAccessory(null)).isFalse();
    }

    @Test
    void filter_rejectsUsedAndAccessories() {
        assertThat(filter.accept(o("Apple iPhone 17 256GB", "NEW"), "iphone 17")).isTrue();
        assertThat(filter.accept(o("Apple iPhone 17", "USED"), "iphone 17")).isFalse();
        assertThat(filter.accept(o("iPhone 17 - Refurbished", null), "iphone 17")).isFalse();
        assertThat(filter.accept(o("Clear Case for iPhone 17", "NEW"), "iphone 17")).isFalse();
        assertThat(filter.accept(o("Magnetic Wallet for iPhone 17", "NEW"), "iphone 17")).isFalse();
        assertThat(filter.accept(o("아이폰 17 강화 필름", null), "아이폰 17")).isFalse();
        assertThat(filter.accept(o("Display Showcase Stand", "NEW"), "stand")).isTrue();   // 단어 경계
        // 박스 · 구성품만 파는 리스팅 (본품 없음)
        assertThat(filter.accept(o("Apple A3520 iPhone 17, Sage, 256GB - (Box & Accessories) ONLY", "NEW"), "iphone 17")).isFalse();
        assertThat(filter.accept(o("iPhone 17 Pro EMPTY BOX", "NEW"), "iphone 17")).isFalse();
        assertThat(filter.accept(o("iPhone 17 256GB new in box, only 2 left", "NEW"), "iphone 17")).isTrue();
        assertThat(filter.accept(o("Apple iPhone 17 256GB Sealed in Box", "NEW"), "iphone 17")).isTrue();
        // 실제 eBay 제목 (conditionId 1000 인데 부품용)
        assertThat(filter.accept(o("Apple iPhone 17e - 256GB - Black - as-is for salvage/parts/disassembly", "NEW"),
                "iphone 17")).isFalse();
        assertThat(filter.accept(o("iPhone 17 16 Pro Max Privacy Screen (4 PACK) Protector Anti Spy", "NEW"),
                "iphone 17")).isFalse();
    }

    @Test
    void filter_keepsAccessoryWhenUserSearchesForIt() {
        assertThat(filter.accept(o("Clear Case for iPhone 17", "NEW"), "iphone 17 case")).isTrue();
    }

    /**
     * AliExpress 케이스 상품명은 비슷한 말을 몰아 씀 ("Case … Protective Cover"). 검색어에 있는 case 만 빼 주면
     * cover 에 걸려 20개 중 1개만 남았음 → 액세서리를 찾는 검색이면 액세서리 키워드로는 거르지 않는다
     */
    @Test
    void accessorySearch_keepsTitlesWithOtherAccessoryWords() {
        assertThat(filter.accept(o("TPU Case For Xiaomi Poco X8 Pro Max 5G Protective Cover Shockproof", "NEW"),
                "poco x8 pro case")).isTrue();
        assertThat(filter.accept(o("Cute Plush Phone Case For iPhone 17 16 15 Soft Back Cover", "NEW"),
                "iphone 15 case")).isTrue();
        // 중고 · 리퍼는 액세서리 검색이어도 그대로 거름
        assertThat(filter.accept(o("Refurbished Case For iPhone 15 Cover", "NEW"), "iphone 15 case")).isFalse();
        // 본품 검색에서는 그대로 거름
        assertThat(filter.accept(o("TPU Case For Xiaomi Poco X8 Pro Protective Cover", "NEW"), "poco x8 pro")).isFalse();
    }

    /** 11/26: 한글로 "핸드폰 케이스" · "아이폰 17 케이스" 를 검색하면 케이스가 안 나옴 (번역 안 된 한글이 쇼핑몰로 가고, 영어 case 는 걸러짐) */
    @Test
    void koreanAccessoryQuery_isTranslatedSoCasesPassTheFilter() {
        assertThat(normalizer.normalize("핸드폰 케이스").sourceQuery()).isEqualTo("phone case");
        assertThat(normalizer.normalize("휴대폰 케이스").sourceQuery()).isEqualTo("phone case");
        String q = normalizer.normalize("아이폰 17 케이스").sourceQuery();
        assertThat(q).isEqualTo("iphone 17 case");
        // 걸러내기는 번역된 검색어로 판단하므로 영어 상품명의 case 가 통과
        assertThat(filter.accept(o("Clear Case for iPhone 17", "NEW"), q)).isTrue();
        // 번역 전 한글 검색어도 '케이스'로 액세서리 검색인 걸 알 수 있어 통과 (11/30 전에는 '케이스' 한 단어만 빼 줘서 영어 case 가 걸렸음)
        assertThat(filter.accept(o("Clear Case for iPhone 17", "NEW"), "아이폰 17 케이스")).isTrue();
        // 본품 검색은 그대로 케이스를 거름
        assertThat(filter.accept(o("Clear Case for iPhone 17", "NEW"), normalizer.normalize("아이폰 17").sourceQuery()))
                .isFalse();
    }

    @Test
    void normalize_newSeedWords() {
        assertThat(normalizer.normalize("갤럭시폴드7").sourceQuery()).isEqualTo("galaxy z fold 7");
        assertThat(normalizer.normalize("아이폰 필름").sourceQuery()).isEqualTo("iphone screen protector");
        assertThat(normalizer.normalize("자급제 갤럭시 s25").sourceQuery()).isEqualTo("unlocked galaxy s25");
        assertThat(normalizer.normalize("플스5").sourceQuery()).isEqualTo("playstation 5");
        assertThat(normalizer.normalize("맥북 에어").sourceQuery()).isEqualTo("macbook air");   // 11/18 csv 추가분도 그대로
    }

    @Test
    void normalizer_reloadsEveryTenMinutes_andKeepsLastDictionaryOnFailure() {
        java.util.concurrent.atomic.AtomicReference<java.util.Map<String, String>> db =
                new java.util.concurrent.atomic.AtomicReference<>(java.util.Map.of("케이스", "case"));
        java.util.concurrent.atomic.AtomicBoolean fail = new java.util.concurrent.atomic.AtomicBoolean();
        java.time.Instant t0 = java.time.Instant.parse("2026-11-26T00:00:00Z");
        java.util.concurrent.atomic.AtomicReference<java.time.Instant> now = new java.util.concurrent.atomic.AtomicReference<>(t0);
        java.time.Clock clock = new java.time.Clock() {
            public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            public java.time.Clock withZone(java.time.ZoneId z) { return this; }
            public java.time.Instant instant() { return now.get(); }
        };
        QueryNormalizer n = new QueryNormalizer(() -> {
            if (fail.get()) throw new IllegalStateException("table missing");
            return db.get();
        }, clock);

        assertThat(n.normalize("케이스").sourceQuery()).isEqualTo("case");
        db.set(java.util.Map.of("케이스", "phone case"));
        assertThat(n.normalize("케이스").sourceQuery()).isEqualTo("case");          // 10분 전에는 다시 안 읽음
        now.set(t0.plus(QueryNormalizer.RELOAD_EVERY));
        assertThat(n.normalize("케이스").sourceQuery()).isEqualTo("phone case");    // 10분 지나면 다시 읽음
        fail.set(true);
        now.set(t0.plus(QueryNormalizer.RELOAD_EVERY.multipliedBy(2)));
        assertThat(n.normalize("케이스").sourceQuery()).isEqualTo("phone case");    // 실패하면 마지막 사전 유지
    }

    @Test
    void filter_dropsCarrierLockedPhones() {   // 11/18 실제: eBay $950 "(AT&T) with Apple Airpods pro" 가 512GB 최저가로 뜸
        ResultFilter f = new ResultFilter(com.teamsoda.globalprice.support.RealConfig.filter(List.of("used"), List.of("case")));
        assertThat(f.accept(o("Apple iPhone 17 Pro Max - 512 GB - Deep Blue (AT&T) with Apple Airpods pro", "NEW"), "iphone 17 pro max")).isFalse();
        assertThat(f.accept(o("iPhone 17 Pro 256GB Verizon", "NEW"), "iphone 17 pro")).isFalse();
        assertThat(f.accept(o("iPhone 17 Pro 256GB Unlocked (works with AT&T, T-Mobile)", "NEW"), "iphone 17 pro")).isTrue();
        assertThat(f.accept(o("Apple iPhone 17 Pro Max 512GB Dual SIM", "NEW"), "iphone 17 pro max")).isTrue();
        assertThat(f.accept(o("iPhone 17 Pro 256GB Verizon", "NEW"), "iphone 17 verizon")).isTrue();   // 통신사를 직접 검색
    }

    @Test
    void filter_dropsAliExpressEtsyAccessories() {   // 11/18 실제 AliExpress · Etsy 결과
        ResultFilter f = new ResultFilter(com.teamsoda.globalprice.support.RealConfig.filter(List.of("used"), List.of("case", "cover", "stand", "bag", "shell", "repair kit",
                "hinge", "cleaner", "brush", "keycap", "puller", "keychain", "attachment", "slimcase", "handytasche")));
        assertThat(f.accept(o("Airpod Pro 3 Cases, Poke Characters Earphone Cases", "NEW"), "airpods pro 3")).isFalse();
        assertThat(f.accept(o("5 in 1 Earphone Cleaner Brush Kit", "NEW"), "airpods pro 3")).isFalse();
        assertThat(f.accept(o("Brand For Anker Charging Base, 100W Fast Charging", "NEW"), "anker power bank")).isFalse();
        assertThat(f.accept(o("Sony WH-1000XM4 / WH-1000XM5 Headphone Stand", "NEW"), "sony wh-1000xm5")).isFalse();
        assertThat(f.accept(o("1-2PCS Keycap Puller Switch Pullers for Mechanical Keyboards", "NEW"), "mechanical keyboard")).isFalse();
        assertThat(f.accept(o("Handytasche für Xiaomi 15T", "NEW"), "xiaomi 15")).isFalse();
        // 본품은 남김
        assertThat(f.accept(o("Anker 737 Power Bank (PowerCore 24K) 140W", "NEW"), "anker power bank")).isTrue();
        assertThat(f.accept(o("Sony WH-1000XM5 Wireless Noise Canceling Headphones", "NEW"), "sony wh-1000xm5")).isTrue();
        assertThat(f.accept(o("Keychron K2 Wireless Mechanical Keyboard", "NEW"), "mechanical keyboard")).isTrue();
        assertThat(f.accept(o("Laptop Keyboard Stand", "NEW"), "keyboard stand")).isTrue();   // 거치대를 찾는 중
    }

    /** 글자 · 숫자가 하나도 없는 검색어는 쇼핑몰을 부르기 전에 400 INVALID_INPUT */
    @Test
    void normalize_rejectsSymbolOnlyQuery() {
        for (String q : List.of("$@#$#", "!!!", " + - / ", "★☆", "&&")) {
            assertThatThrownBy(() -> normalizer.normalize(q))
                    .isInstanceOf(com.teamsoda.globalprice.exception.BusinessException.class)
                    .hasMessage("검색어에 글자나 숫자를 넣어 주세요.")
                    .extracting(e -> ((com.teamsoda.globalprice.exception.BusinessException) e).getErrorCode())
                    .isEqualTo(com.teamsoda.globalprice.exception.ErrorCode.INVALID_INPUT);
        }
    }

    @Test
    void normalize_keepsModelCodesAndSymbolsInsideWords() {
        assertThat(normalizer.normalize("SM-S938B").sourceQuery()).isEqualTo("SM-S938B");
        assertThat(normalizer.normalize("MG6A4J/A").sourceQuery()).isEqualTo("MG6A4J/A");
        assertThat(normalizer.normalize("S25+").sourceQuery()).isEqualTo("S25+");
        assertThat(normalizer.normalize("AT&T").sourceQuery()).isEqualTo("AT&T");
    }

    /** 검색어 단어가 0개면 만점(1.0)이 아니라 0점 */
    @Test
    void textScore_isZeroWhenQueryHasNoWords() {
        assertThat(SearchRanker.textScore(List.of(), "Apple iPhone 17 256GB")).isZero();
        assertThat(SearchRanker.mentionsQuery(List.of(), "Apple iPhone 17 256GB")).isFalse();
    }

    /** 검색어 단어가 상품명에 하나도 없는 상품은 결과에서 뺌 */
    @Test
    void mentionsQuery_dropsProductsWithoutAnyQueryWord() {
        var q = SearchRanker.tokens("iphone 17");
        assertThat(SearchRanker.mentionsQuery(q, "Apple iPhone 17 256GB")).isTrue();
        assertThat(SearchRanker.mentionsQuery(q, "Apple iPhone 16 Pro")).isTrue();       // 일부만 맞아도 남김 (순위는 아래)
        assertThat(SearchRanker.mentionsQuery(q, "Samsung Galaxy S25 Ultra")).isFalse();
        assertThat(SearchRanker.mentionsQuery(SearchRanker.tokens("SM-S938B"),
                "Samsung Galaxy S25 Ultra SM-S938B 512GB")).isTrue();
        assertThat(SearchRanker.mentionsQuery(SearchRanker.tokens("MG6A4J/A"), "Apple iPhone 17 MG6A4J/A")).isTrue();
        assertThat(SearchRanker.mentionsQuery(SearchRanker.tokens("S25+"), "Galaxy S25+ 256GB")).isTrue();
        assertThat(SearchRanker.mentionsQuery(SearchRanker.tokens("AT&T"), "iPhone 17 Pro (AT&T)")).isTrue();
        assertThat(SearchRanker.mentionsQuery(SearchRanker.tokens("AT&T"), "iPhone 17 Pro Verizon")).isFalse();
    }

    /** 한글 검색어는 영어로 바꾼 검색어 기준으로 비교 */
    @Test
    void mentionsQuery_usesTranslatedQueryForKoreanSearch() {
        var en = SearchRanker.tokens(normalizer.normalize("아이폰 17").sourceQuery());
        assertThat(SearchRanker.mentionsQuery(en, "Apple iPhone 17 256GB")).isTrue();
        assertThat(SearchRanker.mentionsQuery(en, "Samsung Galaxy S25 Ultra")).isFalse();
        var galaxy = SearchRanker.tokens(normalizer.normalize("갤럭시 s25 울트라").sourceQuery());
        assertThat(SearchRanker.mentionsQuery(galaxy, "Samsung Galaxy S25 Ultra 512GB")).isTrue();
        assertThat(SearchRanker.mentionsQuery(galaxy, "Apple iPhone 17")).isFalse();
        // 한글 상품명(국내 직구관)은 한글 단어로도 비교
        var raw = SearchRanker.tokens("프로틴");
        assertThat(SearchRanker.mentionsQuery(raw, "옵티멈 프로틴 2kg")).isTrue();
        assertThat(SearchRanker.mentionsQuery(raw, "단백질 쉐이크 2kg")).isFalse();
        // 번역이 안 돼 한글로 남은 단어는 영어 상품명을 판단할 수 없으니 남김 (번역이 늦어도 0건이 되지 않게)
        assertThat(SearchRanker.mentionsQuery(raw, "Optimum Nutrition Whey Protein")).isTrue();
    }

    static MallOffer o(String title, String condition) {
        return new MallOffer("x", "DEFAULT", title, null, BigDecimal.TEN, "USD", null, condition, null, null, null,
                StockStatus.IN_STOCK, null, null);
    }

    /** 그래픽카드 본체가 아닌 매물 (application.yml accessory-keywords): 검색 결과 · 홈 인기 상품에서 빠짐 */
    @Test
    void gpuNonMainProducts_filtered_realConfig() {
        ResultFilter real = new ResultFilter(com.teamsoda.globalprice.support.RealConfig.filter());
        List<String> rejected = List.of(
                "Gigabyte RTX 5070 Ti Modification WITH BOX NO PCB (without Core & VRAM)",
                "MSI Shadow 3X RTX 5070 Ti GPU Shroud Fan Mod",
                "RTX 4090 Fan Cover 3D printed", "RTX 5080 팬 커버", "Lüfter für RTX 4070",
                "RTX 3080 PCB only", "ASUS RTX 4090 Backplate", "PCIe 4.0 Riser Cable",
                "TTLCGS - RTX 5080 Price diff", "RTX 5090 price difference", "Difference Payment for RTX 5070",
                "Travel Kit Adapter FormD T1 RTX 5070FE - Regular Airflow",
                "RTX 5090 empty box", "RTX 5090 box only", "RTX 4080 shell only", "RTX 4070 without VRAM");
        for (String t : rejected) {
            assertThat(real.accept(gpu(t), "rtx 5070 ti")).as(t).isFalse();
            assertThat(real.notMainProduct(t)).as(t).isTrue();
        }
        String ok = "MSI RTX 5070 Ti Gaming Trio OC 16GB";
        assertThat(real.accept(gpu(ok), "rtx 5070 ti")).isTrue();
        assertThat(real.notMainProduct(ok)).isFalse();
        assertThat(real.notMainProduct("MSI GeForce RTX 5070 Ti 16G Ventus 3X OC")).isFalse();
        // 지지대(브래킷) 포함 정상 매물은 남음
        String withBracket = "ASUS TUF Gaming GeForce RTX 5070 Ti 16GB OC with GPU Support Bracket";
        assertThat(real.accept(gpu(withBracket), "rtx 5070 ti")).isTrue();
        assertThat(real.notMainProduct(withBracket)).isFalse();
    }

    private static MallOffer gpu(String title) {
        return new MallOffer("x", "DEFAULT", title, null, new BigDecimal("800"), "USD", BigDecimal.ZERO, "NEW", null,
                null, null, StockStatus.IN_STOCK, null, null);
    }
}
