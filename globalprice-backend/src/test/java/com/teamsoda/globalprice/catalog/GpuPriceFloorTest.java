package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.catalog.Offers.OfferData;
import com.teamsoda.globalprice.catalog.Offers.PriceStatus;
import com.teamsoda.globalprice.catalog.Offers.PricedOffer;
import com.teamsoda.globalprice.catalog.Offers.ProductGroup;
import com.teamsoda.globalprice.pricing.PricingModels.Breakdown;
import com.teamsoda.globalprice.pricing.PricingModels.FxRate;
import com.teamsoda.globalprice.pricing.PricingModels.FxTable;
import com.teamsoda.globalprice.source.MallSource.StockStatus;
import com.teamsoda.globalprice.support.TestProps;

/** 그래픽카드 하한선 (gpu_chips.min_price_usd): 판매처 1곳이어도, 기존 1/3 규칙과 함께 */
class GpuPriceFloorTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 12, 0);
    /** USD 1,400원 · JPY 9.5원 */
    static final FxTable FX = new FxTable(Map.of(
            "USD", new FxRate(1L, "USD", new BigDecimal("1400"), null, LocalDate.of(2026, 12, 2), NOW),
            "JPY", new FxRate(2L, "JPY", new BigDecimal("9.5"), null, LocalDate.of(2026, 12, 2), NOW)));
    static final OfferPricer.Context CTX = new OfferPricer.Context(FX, null, Map.of(), NOW);
    /** 11_migration_008: RTX 5070 정가 $549 × 0.35 → $190 */
    static final BigDecimal RTX5070_FLOOR = new BigDecimal("190.00");

    static PricedOffer offer(long productId, long id, String price, String currency) {
        OfferData d = new OfferData(productId, "NVIDIA GeForce RTX 5070 12GB", null, id, id, 1, null,
                new BigDecimal(price), currency, null, "US", "https://shop/" + id, StockStatus.IN_STOCK, null, NOW,
                null, "NVIDIA GeForce RTX 5070 12GB", null, null);
        long krw = new BigDecimal(price).multiply("USD".equals(currency) ? new BigDecimal("1400") : new BigDecimal("9.5"))
                .longValue();
        Breakdown b = new Breakdown(krw, 0, 0, 0, 0, 0, krw, null, true, true, null, null, null, null, false);
        return new PricedOffer(d, b, b, PriceStatus.ok);
    }

    static ProductGroup group(long productId, PricedOffer... offers) {
        return new ProductGroup(productId, "NVIDIA GeForce RTX 5070 12GB", null, null, List.of(offers));
    }

    /** 칩셋 하한선을 상품 ID 로 돌려주는 가짜 (DB 없음) */
    static GpuPriceFloors floors(Map<Long, String> chipOf) {
        GpuPriceFloors f = new GpuPriceFloors(null) {
            @Override
            public Map<Long, BigDecimal> floorsFor(Collection<Long> ids) {
                Map<Long, BigDecimal> out = new HashMap<>();
                for (Long id : ids) {
                    BigDecimal v = floorOf(chipOf.get(id));
                    if (v != null) out.put(id, v);
                }
                return out;
            }
        };
        f.use(Map.of("RTX 5070", RTX5070_FLOOR, "RTX 5090", new BigDecimal("700.00")));
        return f;
    }

    static OutlierService service(Map<Long, String> chipOf) {
        CatalogRepository repo = org.mockito.Mockito.mock(CatalogRepository.class);
        return new OutlierService(repo, null, TestProps.props("http://unused", java.time.Duration.ofSeconds(1)),
                floors(chipOf));
    }

    @Test
    void rtx5070_at60usd_isSuspicious_evenAsOnlySeller() {
        List<ProductGroup> out = service(Map.of(1L, "RTX 5070")).judge(List.of(group(1, offer(1, 11, "60", "USD"))), CTX);
        PricedOffer o = out.getFirst().offers().getFirst();
        assertThat(o.status()).isEqualTo(PriceStatus.suspicious);
        assertThat(o.comparable()).isFalse();
        // 목록에서 지우지 않음
        assertThat(out.getFirst().offers()).hasSize(1);
    }

    @Test
    void atOrAboveFloor_untouched_andOtherCurrenciesConvertedToUsd() {
        List<ProductGroup> out = service(Map.of(1L, "RTX 5070")).judge(List.of(group(1,
                offer(1, 11, "190", "USD"),          // 하한선과 같으면 정상
                offer(1, 12, "29000", "JPY"),        // 29,000엔 = 275,500원 = $196.79 → 정상
                offer(1, 13, "26000", "JPY"))), CTX); // 26,000엔 = 247,000원 = $176.43 → 이상 가격
        assertThat(out.getFirst().offers()).extracting(PricedOffer::status)
                .containsExactly(PriceStatus.ok, PriceStatus.ok, PriceStatus.suspicious);
    }

    /** 하한선 미만은 1/3 규칙의 중간값에도 안 들어가고, 1/3 규칙은 그대로 동작 */
    @Test
    void worksTogetherWithOneThirdRule() {
        List<ProductGroup> out = service(Map.of(1L, "RTX 5090")).judge(List.of(group(1,
                offer(1, 11, "100", "USD"),      // 하한선($700) 미만
                offer(1, 12, "750", "USD"),      // 하한선 이상이지만 중간값($2,450)의 1/3($816) 미만
                offer(1, 13, "2400", "USD"),
                offer(1, 14, "2500", "USD"),
                offer(1, 15, "2600", "USD"))), CTX);
        assertThat(out.getFirst().offers()).extracting(PricedOffer::status).containsExactly(
                PriceStatus.suspicious, PriceStatus.suspicious, PriceStatus.ok, PriceStatus.ok, PriceStatus.ok);
    }

    @Test
    void chipWithoutFloor_orNoChip_skipped() {
        OutlierService s = service(Map.of(1L, "RTX 9999", 2L, "RTX 5070"));
        List<ProductGroup> out = s.judge(List.of(group(1, offer(1, 11, "10", "USD")),
                group(3, offer(3, 31, "10", "USD"))), CTX);   // 1: 하한선 없는 칩셋, 3: 칩셋 값 없음
        assertThat(out).flatExtracting(ProductGroup::offers).extracting(PricedOffer::status)
                .containsOnly(PriceStatus.ok);
    }

    @Test
    void usdPrice_conversion() {
        assertThat(PriceOutliers.usdPrice(new BigDecimal("60"), "usd", FX)).isEqualByComparingTo("60");
        assertThat(PriceOutliers.usdPrice(new BigDecimal("140000"), "KRW", FX)).isEqualByComparingTo("100");
        assertThat(PriceOutliers.usdPrice(new BigDecimal("10"), "EUR", FX)).isNull();   // 환율 없음 → 판정 안 함
        assertThat(PriceOutliers.markBelowUsd(List.of(offer(1, 1, "10", "USD")), null, FX).getFirst().status())
                .isEqualTo(PriceStatus.ok);
    }
}
