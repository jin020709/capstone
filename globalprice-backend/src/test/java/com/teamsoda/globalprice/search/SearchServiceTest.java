package com.teamsoda.globalprice.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.catalog.CatalogService;
import com.teamsoda.globalprice.catalog.MallDirectory;
import com.teamsoda.globalprice.catalog.MallDirectory.Mall;
import com.teamsoda.globalprice.catalog.OfferPricer;
import com.teamsoda.globalprice.catalog.Offers.OfferData;
import com.teamsoda.globalprice.catalog.ViewFactory;
import com.teamsoda.globalprice.catalog.Views.ProductSummary;
import com.teamsoda.globalprice.common.SyncLogRepository;
import com.teamsoda.globalprice.config.AppConfig;
import com.teamsoda.globalprice.config.GlobalPriceProperties;
import com.teamsoda.globalprice.exception.BusinessException;
import com.teamsoda.globalprice.exception.ErrorCode;
import com.teamsoda.globalprice.pricing.PricingModels.FeeRule;
import com.teamsoda.globalprice.pricing.PricingModels.FxRate;
import com.teamsoda.globalprice.pricing.PricingModels.FxTable;
import com.teamsoda.globalprice.pricing.PricingModels.PricingRules;
import com.teamsoda.globalprice.pricing.PricingModels.TaxRule;
import com.teamsoda.globalprice.pricing.RuleRepository;
import com.teamsoda.globalprice.rate.ExchangeRateService;
import com.teamsoda.globalprice.search.SearchService.SearchRequest;
import com.teamsoda.globalprice.search.SearchService.SearchResponse;
import com.teamsoda.globalprice.search.SearchService.Sort;
import com.teamsoda.globalprice.source.MallSource;
import com.teamsoda.globalprice.source.MallSource.SearchOptions;
import com.teamsoda.globalprice.source.SourceException;
import com.teamsoda.globalprice.source.SourceGuard;
import com.teamsoda.globalprice.support.RealConfig;
import com.teamsoda.globalprice.support.TestProps;

/** 가짜 소스 3개로 검색 서비스 검증 (DB 없음: 저장은 가짜 CatalogService) */
class SearchServiceTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 14, 12, 0);

    /** 동작을 바꿀 수 있는 가짜 소스 */
    static class FakeSource implements MallSource {
        final String name;
        final AtomicInteger calls = new AtomicInteger();
        volatile SearchOptions lastOptions;
        Supplier<List<MallOffer>> behavior = List::of;
        int budget = 1000;

        FakeSource(String name) {
            this.name = name;
        }

        @Override public String sourceName() { return name; }
        @Override public String storeKey() { return name.toLowerCase(); }
        @Override public boolean enabled() { return true; }
        @Override public int dailyBudget() { return budget; }

        @Override
        public List<MallOffer> search(String query, SearchOptions options) {
            calls.incrementAndGet();
            lastOptions = options;
            return behavior.get();
        }

        @Override
        public List<MallOffer> refresh(List<String> ids) {
            return List.of();
        }
    }

    FakeSource a = new FakeSource("A");
    FakeSource b = new FakeSource("B");
    FakeSource c = new FakeSource("C");
    SearchService service;
    CategoryCatalog categories = new CategoryCatalog(null, RealConfig.categoryExcludeKeywords());
    /** 저장된 상품 ID → 상품명 (가짜 저장이 채움) */
    final Map<Long, String> savedTitles = new java.util.concurrent.ConcurrentHashMap<>();
    /** 상품명 → 상세검색 항목 (가짜 product_specs) */
    final Map<String, Map<String, List<SpecFilter.SpecValue>>> specsByTitle = new java.util.concurrent.ConcurrentHashMap<>();
    RelatedKeywords related = new RelatedKeywords(null);
    final JdbcTemplateStub hitsDb = new JdbcTemplateStub();
    com.teamsoda.globalprice.catalog.SearchHits hits;
    SpecFacets specFacets = new SpecFacets(null) {
        @Override
        public Map<Long, Map<String, List<SpecFilter.SpecValue>>> specsOf(java.util.Collection<Long> ids) {
            Map<Long, Map<String, List<SpecFilter.SpecValue>>> out = new java.util.HashMap<>();
            for (Long id : ids) {
                var s = specsByTitle.get(savedTitles.get(id));
                if (s != null) out.put(id, s);
            }
            return out;
        }
    };

    @BeforeEach
    void setUp() {
        GlobalPriceProperties props = TestProps.props("http://unused", Duration.ofMillis(200));   // 소스 제한 3.2초
        Clock clock = Clock.fixed(NOW.atZone(ZoneId.of("Asia/Seoul")).toInstant(), ZoneId.of("Asia/Seoul"));

        Map<Long, Mall> malls = Map.of(
                1L, new Mall(1, "A Mall", "US", true, "A"),
                2L, new Mall(2, "B Mall", "CN", true, "B"),
                3L, new Mall(3, "C Mall", "US", true, "C"));
        MallDirectory directory = mock(MallDirectory.class);
        when(directory.sources()).thenReturn(List.of(a, b, c));
        when(directory.all()).thenReturn(malls);
        when(directory.storeKey(any())).thenAnswer(inv -> ((Mall) inv.getArgument(0)).sourceName().toLowerCase());

        ExchangeRateService rates = mock(ExchangeRateService.class);
        when(rates.currentTable()).thenReturn(new FxTable(Map.of(
                "USD", new FxRate(1L, "USD", new BigDecimal("1400"), null, LocalDate.of(2026, 11, 13), NOW))));
        RuleRepository rules = mock(RuleRepository.class);
        when(rules.activeRules()).thenReturn(new PricingRules(List.of(),
                List.of(new TaxRule(1, null, null, BigDecimal.ZERO, new BigDecimal("0.1"), new BigDecimal("150"))),
                List.of(new FeeRule(1, "해외 결제 수수료", new BigDecimal("0.01"), BigDecimal.ZERO)), List.of(), null));
        OfferPricer pricer = new OfferPricer(rates, rules, directory, clock, props);

        // 저장: 받은 순서대로 ID 를 붙여 돌려준다
        CatalogService catalog = mock(CatalogService.class);
        AtomicLong ids = new AtomicLong();
        when(catalog.save(anyLong(), anyList(), any())).thenAnswer(inv -> {
            long mallId = inv.getArgument(0);
            List<MallSource.MallOffer> offers = inv.getArgument(1);
            List<OfferData> out = new ArrayList<>();
            for (MallSource.MallOffer o : offers) {
                long id = ids.incrementAndGet();
                savedTitles.put(id, o.title());
                // 실제 저장과 같은 팩토리 (출발국 · 색상 계산 포함)
                out.add(OfferData.of(o, new com.teamsoda.globalprice.catalog.CatalogRepository.SavedIds(
                        id, id, id, o.title(), null), mallId, malls.get(mallId).countryCode(), NOW));
            }
            return out;
        });

        SourceCaller caller = new SourceCaller(new SourceGuard(clock, props), catalog, new ResultFilter(RealConfig.filter()),
                mock(SyncLogRepository.class), new AppConfig().cacheManager(props), clock, props);
        // 이상 가격 비교용 DB 상품은 없음 (가짜 Repository 는 빈 결과)
        com.teamsoda.globalprice.catalog.OutlierService outliers = new com.teamsoda.globalprice.catalog.OutlierService(
                mock(com.teamsoda.globalprice.catalog.CatalogRepository.class), pricer, props,
                new com.teamsoda.globalprice.catalog.GpuPriceFloors(null) {
                    // 가짜 product_specs: 상품명에 RTX 5070 이 있으면 칩셋 RTX 5070 (하한선 $190)
                    @Override
                    public Map<Long, BigDecimal> floorsFor(java.util.Collection<Long> productIds) {
                        Map<Long, BigDecimal> out = new java.util.HashMap<>();
                        for (Long id : productIds) {
                            String t = savedTitles.get(id);
                            if (t != null && t.contains("RTX 5070")) out.put(id, new BigDecimal("190.00"));
                        }
                        return out;
                    }
                });
        // 카테고리: cpu · 글카. A 쇼핑몰(1) CPU 164 · 그래픽카드 27386, B 쇼핑몰(2) CPU 70803003, C 는 번호 없음
        categories.use(List.of(new CategoryCatalog.KeywordRow("cpu", 11, "CPU"),
                        new CategoryCatalog.KeywordRow("글카", 12, "그래픽카드")),
                List.of(new CategoryCatalog.SourceIdRow(11, 1, "164"), new CategoryCatalog.SourceIdRow(12, 1, "27386"),
                        new CategoryCatalog.SourceIdRow(11, 2, "70803003")));
        service = new SearchService(new QueryNormalizer(Map.of("아이폰", "iphone")), directory, caller, pricer,
                new SameProductGrouper(), outliers, new ViewFactory(directory, props), categories,
                new ResultFilter(props), specFacets, related,
                hits = new com.teamsoda.globalprice.catalog.SearchHits(hitsDb, clock), props);
        // 연관 검색어: CPU(11) 2개, 그래픽카드(12) 1개
        related.use(List.of(new RelatedKeywords.Row(11, "라이젠 9800X3D"), new RelatedKeywords.Row(11, "CPU 쿨러"),
                new RelatedKeywords.Row(12, "RTX 5070")));
        // CPU(11) 항목: 제조사 · 소켓
        specFacets.use(List.of(new SpecFacets.KeyRow(11, "maker", "제조사"),
                new SpecFacets.KeyRow(11, "socket", "소켓 구분")));
    }

    static MallSource.MallOffer offer(String id, String title, String usd, String shipping,
                                      MallSource.StockStatus stock) {
        return new MallSource.MallOffer(id, "DEFAULT", title, null, new BigDecimal(usd), "USD",
                shipping == null ? null : new BigDecimal(shipping), "NEW", null, null, null, stock, null, null);
    }

    static SearchRequest req(String q) {
        return new SearchRequest(q, Set.of(), Set.of(), null, null, false, false, false, false, false, Sort.price_asc,
                0, 20);
    }

    @Test
    void partialFailure_returns200WithSourceStatuses() {
        a.behavior = () -> List.of(offer("a1", "iPhone 17", "120", "0", MallSource.StockStatus.IN_STOCK),
                offer("a2", "iPhone 17 Pro", "100", "0", MallSource.StockStatus.IN_STOCK));
        b.behavior = () -> {
            throw new SourceException.BadResponse("B HTTP 503", 503);
        };
        c.behavior = () -> {
            try {
                Thread.sleep(5_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return List.of();
        };

        SearchResponse r = service.search(req("아이폰 17"));

        assertThat(r.sourceQuery()).isEqualTo("iphone 17");
        // 검색어와 같은 모델(iPhone 17)이 더 싼 다른 모델(Pro)보다 위 (SearchRanker.relevance)
        assertThat(r.items()).extracting(ProductSummary::name).containsExactly("iPhone 17", "iPhone 17 Pro");
        assertThat(r.sources()).extracting(s -> s.storeId() + ":" + s.status())
                .containsExactlyInAnyOrder("a:ok", "b:error", "c:timeout");
        // $100 → 140,000 + 수수료 1,400 = 141,400 (면세)
        assertThat(r.items().get(1).bestTotal()).isEqualTo(141_400);
        assertThat(r.limitedToTopN()).isEqualTo(20);
    }

    @Test
    void allSourcesFail_returns503() {
        SourceException.BadResponse e503 = new SourceException.BadResponse("HTTP 503", 503);
        a.behavior = () -> { throw e503; };
        b.behavior = () -> { throw new SourceException.RateLimited("429"); };
        c.behavior = () -> { throw new SourceException.AuthFailed("401", 401); };
        assertThatThrownBy(() -> service.search(req("iphone")))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_API_UNAVAILABLE));
    }

    @Test
    void allSourcesBadFormat_returns502() {
        a.behavior = () -> { throw new SourceException.BadResponse("format", null); };
        b.behavior = () -> { throw new SourceException.BadResponse("format", null); };
        c.behavior = () -> { throw new SourceException.BadResponse("format", null); };
        assertThatThrownBy(() -> service.search(req("iphone")))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_INVALID_RESPONSE));
    }

    @Test
    void cacheHit_makesNoExternalCalls() {
        a.behavior = () -> List.of(offer("a1", "iPhone 17", "120", "0", MallSource.StockStatus.IN_STOCK));
        SearchResponse first = service.search(req("iphone"));
        SearchResponse second = service.search(req("  iphone  "));   // 정규화 후 같은 검색어
        assertThat(a.calls.get() + b.calls.get() + c.calls.get()).isEqualTo(3);
        assertThat(first.fromCache()).isFalse();
        assertThat(second.fromCache()).isTrue();
        assertThat(second.items()).hasSize(1);
    }

    @Test
    void filtersAccessoriesAndUsed_andSortsSoldOutLast() {
        a.behavior = () -> List.of(
                offer("a1", "iPhone 17 Case", "10", "0", MallSource.StockStatus.IN_STOCK),
                offer("a2", "Used iPhone 17", "300", "0", MallSource.StockStatus.IN_STOCK),
                offer("a3", "iPhone 17 (sold out)", "50", "0", MallSource.StockStatus.OUT_OF_STOCK),
                offer("a4", "iPhone 17", "150", "0", MallSource.StockStatus.IN_STOCK));
        SearchResponse r = service.search(req("iphone"));
        assertThat(r.items()).extracting(ProductSummary::name).containsExactly("iPhone 17", "iPhone 17 (sold out)");

        SearchRequest inStock = new SearchRequest("iphone", Set.of(), Set.of(), null, null, false, false, true, false,
                false, Sort.price_asc, 0, 20);
        assertThat(service.search(inStock).items()).extracting(ProductSummary::name).containsExactly("iPhone 17");
    }

    @Test
    void countryAndPriceAndStoreFilters() {
        a.behavior = () -> List.of(offer("a1", "Phone US", "100", "0", MallSource.StockStatus.IN_STOCK));
        b.behavior = () -> List.of(offer("b1", "Phone CN", "50", "0", MallSource.StockStatus.IN_STOCK));
        SearchRequest cn = new SearchRequest("phone", Set.of(), Set.of("CN"), null, null, false, false, false, false,
                false, Sort.price_asc, 0, 20);
        assertThat(service.search(cn).items()).extracting(ProductSummary::name).containsExactly("Phone CN");

        SearchRequest range = new SearchRequest("phone", Set.of(), Set.of(), 100_000L, null, false, false, false,
                false, false, Sort.price_asc, 0, 20);
        assertThat(service.search(range).items()).extracting(ProductSummary::name).containsExactly("Phone US");

        SearchRequest onlyA = new SearchRequest("phone", Set.of("a"), Set.of(), null, null, false, false, false,
                false, false, Sort.price_asc, 0, 20);
        SearchResponse r = service.search(onlyA);
        assertThat(r.sources()).extracting(s -> s.storeId()).containsExactly("a");
    }

    /** 프론트 필터의 amazon-us 처럼 API 가 없는 판매처만 고르면 503 이 아니라 빈 결과 */
    @Test
    void storeWithoutSource_isEmpty200() {
        SearchRequest r = new SearchRequest("phone", Set.of("amazon-us"), Set.of(), null, null, false, false, false,
                false, false, Sort.price_asc, 0, 20);
        SearchResponse res = service.search(r);
        assertThat(res.items()).isEmpty();
        assertThat(a.calls.get() + b.calls.get() + c.calls.get()).isZero();
    }

    @Test
    void paging() {
        List<MallSource.MallOffer> many = new ArrayList<>();
        for (int i = 1; i <= 5; i++) many.add(offer("a" + i, "Item " + i, String.valueOf(10 * i), "0",
                MallSource.StockStatus.IN_STOCK));
        a.behavior = () -> many;
        SearchResponse p1 = service.search(new SearchRequest("item", Set.of(), Set.of(), null, null, false, false,
                false, false, false, Sort.price_asc, 1, 2));
        assertThat(p1.totalElements()).isEqualTo(5);
        assertThat(p1.totalPages()).isEqualTo(3);
        assertThat(p1.items()).extracting(ProductSummary::name).containsExactly("Item 3", "Item 4");
    }

    @Test
    void budgetExceeded_isSkipped_and429CoolsDown() {
        a.budget = 0;
        b.behavior = () -> { throw new SourceException.RateLimited("429"); };
        c.behavior = () -> List.of(offer("c1", "Thing", "20", "0", MallSource.StockStatus.IN_STOCK));
        SearchResponse r = service.search(req("thing"));
        assertThat(r.sources()).extracting(s -> s.storeId() + ":" + s.status())
                .containsExactlyInAnyOrder("a:skipped", "b:error", "c:ok");
        assertThat(a.calls.get()).isZero();

        service.search(req("other thing"));   // B 는 쿨다운 중이라 호출하지 않음
        assertThat(b.calls.get()).isEqualTo(1);
    }

    @Test
    void noResults_givesSuggestions() {
        SearchResponse r = service.search(req("아이폰 17 울트라"));
        assertThat(r.items()).isEmpty();
        assertThat(r.suggestions()).contains("아이폰 17");
    }

    @Test
    void invalidQuery_is400() {
        assertThatThrownBy(() -> service.search(req("   "))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.search(req("x".repeat(51)))).isInstanceOf(BusinessException.class);
    }

    /** 카테고리 검색어면 쇼핑몰마다 그 쇼핑몰의 카테고리 번호를 붙여 부른다 (번호가 없는 쇼핑몰은 빈 목록) */
    @Test
    void categoryQuery_sendsEachMallItsCategoryIds() {
        service.search(req("AMD CPU 9800X3D"));
        assertThat(a.lastOptions.categoryIds()).containsExactly("164");
        assertThat(b.lastOptions.categoryIds()).containsExactly("70803003");
        assertThat(c.lastOptions.categoryIds()).isEmpty();

        service.search(req("글카 추천"));
        assertThat(a.lastOptions.categoryIds()).containsExactly("27386");
        assertThat(b.lastOptions.categoryIds()).isEmpty();
    }

    @Test
    void plainQuery_sendsNoCategoryIds() {
        service.search(req("wireless headphones"));
        assertThat(a.lastOptions.categoryIds()).isEmpty();
        assertThat(b.lastOptions.categoryIds()).isEmpty();
    }

    /** 판정 결과는 검색 처리 안에서 넘겨 쓴다. 액세서리를 찾는 검색어는 카테고리로 보지 않는다 */
    @Test
    void detectCategory_skipsAccessoryQueries() {
        QueryNormalizer n = new QueryNormalizer(Map.of());
        assertThat(service.detectCategory("cpu", n.normalize("cpu")).category().name()).isEqualTo("CPU");
        assertThat(service.detectCategory("글카", n.normalize("글카")).category().name()).isEqualTo("그래픽카드");
        assertThat(service.detectCategory("cpu case", n.normalize("cpu case"))).isNull();
        assertThat(service.detectCategory("아이폰 17", n.normalize("아이폰 17"))).isNull();

        service.search(req("cpu case"));
        assertThat(a.lastOptions.categoryIds()).isEmpty();
    }

    /** application.yml category.exclude-keywords (쿨러 · 메인보드 등): 카테고리 번호를 붙이지 않고 그냥 검색 */
    @Test
    void excludeKeyword_query_sendsNoCategoryIds() {
        service.search(req("cpu 쿨러"));
        assertThat(a.lastOptions.categoryIds()).isEmpty();
        assertThat(b.lastOptions.categoryIds()).isEmpty();
        service.search(req("cpu cooler"));
        assertThat(a.lastOptions.categoryIds()).isEmpty();
        service.search(req("글카 파워"));
        assertThat(a.lastOptions.categoryIds()).isEmpty();
        service.search(req("cpu"));
        assertThat(a.lastOptions.categoryIds()).containsExactly("164");
    }

    /** 같은 검색어라도 카테고리 번호가 다르면 캐시를 나눈다 (번호 없이 받은 결과를 다시 쓰지 않음) */
    @Test
    void categoryIds_partOfCacheKey() {
        service.search(req("cpu"));
        int before = a.calls.get();
        categories.use(List.of(new CategoryCatalog.KeywordRow("cpu", 11, "CPU")),
                List.of(new CategoryCatalog.SourceIdRow(11, 1, "999")));
        service.search(req("cpu"));
        assertThat(a.calls.get()).isEqualTo(before + 1);
        assertThat(a.lastOptions.categoryIds()).containsExactly("999");
    }

    // ---------- 상세검색 (f.<key>, facetGroups) ----------

    void cpuOffers() {
        a.behavior = () -> List.of(
                offer("c1", "AMD Ryzen 7 9700X cpu", "300", "0", MallSource.StockStatus.IN_STOCK),
                offer("c2", "AMD Ryzen 9 9950X cpu", "500", "0", MallSource.StockStatus.IN_STOCK),
                offer("c3", "AMD Ryzen 5 9600X cpu", "200", "0", MallSource.StockStatus.IN_STOCK),
                offer("c4", "Intel Core Ultra 9 285K cpu", "550", "0", MallSource.StockStatus.IN_STOCK),
                offer("c5", "Intel Core i9 14900K cpu", "450", "0", MallSource.StockStatus.IN_STOCK));
        cpuSpec("AMD Ryzen 7 9700X cpu", "AMD", "AMD(소켓AM5)");
        cpuSpec("AMD Ryzen 9 9950X cpu", "AMD", "AMD(소켓AM5)");
        cpuSpec("AMD Ryzen 5 9600X cpu", "AMD", "AMD(소켓AM5)");
        cpuSpec("Intel Core Ultra 9 285K cpu", "인텔", "인텔(소켓1851)");
        cpuSpec("Intel Core i9 14900K cpu", "인텔", "인텔(소켓1700)");
    }

    void cpuSpec(String title, String maker, String socket) {
        specsByTitle.put(title, Map.of("maker", List.of(new SpecFilter.SpecValue(maker, null)),
                "socket", List.of(new SpecFilter.SpecValue(socket, null))));
    }

    static SearchRequest req(String q, int size) {
        return new SearchRequest(q, Set.of(), Set.of(), null, null, false, false, false, false, false, Sort.price_asc,
                0, size);
    }

    @Test
    void categoryQuery_returnsFacetGroups_countsWholeResultNotPage() {
        cpuOffers();
        SearchResponse r = service.search(req("cpu", 2), FacetBuilder.FacetFilter.NONE, Map.of());
        assertThat(r.items()).hasSize(2);
        assertThat(r.totalElements()).isEqualTo(5);
        assertThat(r.facetGroups()).extracting(SpecFilter.FacetGroup::key).containsExactly("maker", "socket");
        assertThat(r.facetGroups().get(0).label()).isEqualTo("제조사");
        assertThat(r.facetGroups().get(1).options()).extracting(v -> v.value() + "=" + v.count())
                .containsExactly("AMD(소켓AM5)=3", "인텔(소켓1700)=1", "인텔(소켓1851)=1");
    }

    @Test
    void specFilter_appliedBeforePaging_totalsFollowFilter() {
        cpuOffers();
        SearchResponse r = service.search(req("cpu", 2), FacetBuilder.FacetFilter.NONE,
                Map.of("socket", Set.of("AMD(소켓AM5)", "인텔(소켓1851)")));
        assertThat(r.total()).isEqualTo(4);
        assertThat(r.totalElements()).isEqualTo(4);
        assertThat(r.totalPages()).isEqualTo(2);
        assertThat(r.items()).hasSize(2);

        // 다른 항목끼리는 AND: 소켓(AM5 | 1851) + 제조사 인텔 → 285K 하나
        SearchResponse and = service.search(req("cpu", 20), FacetBuilder.FacetFilter.NONE,
                Map.of("socket", Set.of("AMD(소켓AM5)", "인텔(소켓1851)"), "maker", Set.of("인텔")));
        assertThat(and.items()).extracting(ProductSummary::name).containsExactly("Intel Core Ultra 9 285K cpu");
        assertThat(and.totalPages()).isEqualTo(1);
        // 소켓 개수는 소켓 선택을 빼고 제조사(인텔)만 적용, 제조사 개수는 소켓 선택만 적용
        assertThat(and.facetGroups().get(1).options()).extracting(v -> v.value() + "=" + v.count())
                .containsExactly("인텔(소켓1700)=1", "인텔(소켓1851)=1", "AMD(소켓AM5)=0");
        assertThat(and.facetGroups().get(0).options()).extracting(v -> v.value() + "=" + v.count())
                .containsExactly("AMD=3", "인텔=1");
    }

    @Test
    void nonCategoryQuery_emptyFacetGroups_andSpecFilterIgnored() {
        a.behavior = () -> List.of(offer("a1", "iPhone 17", "120", "0", MallSource.StockStatus.IN_STOCK),
                offer("a2", "iPhone 17 Pro", "100", "0", MallSource.StockStatus.IN_STOCK));
        specsByTitle.put("iPhone 17", Map.of("socket", List.of(new SpecFilter.SpecValue("AMD(소켓AM5)", null))));
        SearchResponse r = service.search(req("아이폰 17"), FacetBuilder.FacetFilter.NONE,
                Map.of("socket", Set.of("AMD(소켓AM5)")));
        assertThat(r.facetGroups()).isEmpty();
        assertThat(r.totalElements()).isEqualTo(2);
        // 기존 두 인자 호출도 그대로 (빈 배열)
        assertThat(service.search(req("아이폰 17")).facetGroups()).isEmpty();
    }

    // ---------- 연관 검색어 (relatedKeywords) ----------

    @Test
    void categoryQuery_returnsRelatedKeywordsOfThatCategory() {
        cpuOffers();
        assertThat(service.search(req("cpu")).relatedKeywords()).containsExactly("라이젠 9800X3D", "CPU 쿨러");
        assertThat(service.search(req("글카")).relatedKeywords()).containsExactly("RTX 5070");
    }

    @Test
    void nonCategoryQuery_emptyRelatedKeywords() {
        a.behavior = () -> List.of(offer("a1", "iPhone 17", "120", "0", MallSource.StockStatus.IN_STOCK));
        assertThat(service.search(req("아이폰 17")).relatedKeywords()).isEmpty();
        // 제외 단어(쿨러)가 있으면 카테고리가 아님 → 빈 배열
        assertThat(service.search(req("cpu 쿨러")).relatedKeywords()).isEmpty();
    }

    // ---------- 인기 상품용 노출 수 ----------

    /** batchUpdate 로 저장된 행만 모으는 가짜 JdbcTemplate */
    static class JdbcTemplateStub extends org.springframework.jdbc.core.JdbcTemplate {
        final List<Object[]> saved = new java.util.concurrent.CopyOnWriteArrayList<>();
        volatile boolean fail;

        @Override
        public int[] batchUpdate(String sql, List<? extends Object[]> batchArgs) {
            if (fail) throw new org.springframework.dao.DataAccessResourceFailureException("db down");
            saved.addAll(batchArgs);
            return new int[batchArgs.size()];
        }
    }

    @Test
    void search_recordsHitsForProductsOnPage_savedLaterInOneBatch() {
        cpuOffers();
        SearchResponse r = service.search(req("cpu", 2));
        assertThat(hitsDb.saved).isEmpty();   // 검색 중에는 DB 에 쓰지 않음
        hits.flush();
        assertThat(hitsDb.saved).extracting(row -> (Long) row[0])
                .containsExactlyInAnyOrderElementsOf(r.items().stream().map(ProductSummary::id).toList());
        assertThat(hitsDb.saved).allSatisfy(row -> {
            assertThat(row[1]).isEqualTo(NOW.toLocalDate());
            assertThat(row[2]).isEqualTo(1);
        });
    }

    @Test
    void hitSaveFailure_doesNotAffectSearch() {
        cpuOffers();
        hitsDb.fail = true;
        SearchResponse r = service.search(req("cpu"));
        hits.flush();
        assertThat(r.totalElements()).isEqualTo(5);
        assertThat(service.search(req("cpu")).items()).hasSize(5);
    }

    // ---------- 그래픽카드 하한선 · 본체 아닌 매물 ----------

    @Test
    void gpuBelowFloor_markedSuspicious_andNonMainListingsFiltered() {
        a.behavior = () -> List.of(
                offer("g1", "NVIDIA GeForce RTX 5070 12GB", "60", "0", MallSource.StockStatus.IN_STOCK),
                offer("g2", "MSI RTX 5070 Ti Gaming Trio OC 16GB", "800", "0", MallSource.StockStatus.IN_STOCK),
                offer("g3", "Gigabyte RTX 5070 Ti Modification WITH BOX NO PCB (without Core & VRAM)", "40", "0",
                        MallSource.StockStatus.IN_STOCK),
                offer("g4", "MSI Shadow 3X RTX 5070 Ti GPU Shroud Fan Mod", "30", "0", MallSource.StockStatus.IN_STOCK));

        SearchResponse r = service.search(req("rtx 5070"));

        assertThat(r.items()).extracting(ProductSummary::name)
                .containsExactlyInAnyOrder("NVIDIA GeForce RTX 5070 12GB", "MSI RTX 5070 Ti Gaming Trio OC 16GB");
        ProductSummary cheap = r.items().stream().filter(i -> i.name().equals("NVIDIA GeForce RTX 5070 12GB"))
                .findFirst().orElseThrow();
        // 판매처 1곳뿐이어도 이상 가격 → 최저가 없음, 목록에는 남음
        assertThat(cheap.offers()).extracting(o -> o.status()).containsExactly("suspicious");
        assertThat(cheap.bestTotal()).isNull();
        ProductSummary trio = r.items().stream().filter(i -> i.name().startsWith("MSI")).findFirst().orElseThrow();
        assertThat(trio.bestTotal()).isNotNull();
    }
}
