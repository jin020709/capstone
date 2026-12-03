package com.teamsoda.globalprice.source;

import java.math.BigDecimal;
import java.util.List;

/**
 * 해외 쇼핑몰 소스. 새 쇼핑몰 = 구현체 1개 + api_sources 1행 + shopping_malls 1행.
 * 실패는 {@link SourceException} 으로 올린다.
 */
public interface MallSource {

    /** api_sources.source_name (예: EBAY_BROWSE) */
    String sourceName();

    /** 화면 · 필터용 키 (예: ebay). 프론트 stores 파라미터 값 */
    String storeKey();

    boolean enabled();

    /** 이 소스의 하루 호출 상한 (메모리 카운터) */
    int dailyBudget();

    List<MallOffer> search(String query, SearchOptions options);

    /** 저장된 상품 가격 갱신. 응답에 없는 ID 는 결과에서 빠진다 */
    List<MallOffer> refresh(List<String> externalProductIds);

    /** refresh 한 번에 넘길 수 있는 최대 ID 수 */
    default int refreshBatchSize() {
        return 1;
    }

    enum StockStatus { IN_STOCK, OUT_OF_STOCK, UNKNOWN }

    /**
     * @param limit      쇼핑몰별 최대 개수
     * @param phoneQuery 검색어가 휴대폰 모델인지 ({@link com.teamsoda.globalprice.catalog.ProductMatcher#isPhoneQuery}).
     *                   범주 검색을 지원하는 쇼핑몰은 휴대폰 범주로 좁힌다 (지금은 AliExpress)
     * @param categoryIds 이 쇼핑몰의 카테고리 번호 (DB category_source_ids, 검색어가 CPU · 그래픽카드 등으로 판정됐을 때).
     *                    비어 있지 않으면 범주 검색을 지원하는 쇼핑몰(eBay · AliExpress)은 이 번호로 좁히고, phoneQuery 보다 우선
     */
    record SearchOptions(int limit, boolean phoneQuery, List<String> categoryIds) {
        public SearchOptions {
            categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
        }

        public SearchOptions(int limit, boolean phoneQuery) {
            this(limit, phoneQuery, List.of());
        }

        public SearchOptions(int limit) {
            this(limit, false);
        }
    }

    /**
     * 쇼핑몰 판매 상품 1건 (옵션 1개).
     * @param externalVariantId 옵션 구분이 없으면 "DEFAULT"
     * @param shippingFee       한국 배송비를 응답으로 받으면 값, 모르면 null
     * @param originCountry     모르면 null → shopping_malls.country_code
     */
    record MallOffer(String externalProductId, String externalVariantId, String title, String variantName,
                     BigDecimal price, String currencyCode, BigDecimal shippingFee, String condition,
                     String originCountry, String productUrl, String imageUrl, StockStatus stock, Integer shipDays,
                     String gtin) {
    }
}
