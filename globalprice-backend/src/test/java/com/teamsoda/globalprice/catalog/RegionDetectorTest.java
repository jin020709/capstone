package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.catalog.RegionDetector.Region;

class RegionDetectorTest {

    private static Region r(String title) {
        return RegionDetector.detect(title, null);
    }

    @Test
    void samsung_koreanModel_SM_S938N() {
        assertThat(r("Samsung Galaxy S25 Ultra 256GB SM-S938N")).isEqualTo(Region.KR);
        assertThat(r("Galaxy S25 Ultra SM-S938NZKAKOO Titanium Black")).isEqualTo(Region.KR);   // 긴 제품코드
    }

    @Test
    void samsung_usModel_SM_S938U1() {
        assertThat(r("Samsung Galaxy S25 Ultra 512GB SM-S938U1 Unlocked")).isEqualTo(Region.US);
        assertThat(r("Samsung Galaxy S25 Ultra SM-S938U (Verizon)")).isEqualTo(Region.US);
    }

    @Test
    void samsung_globalModel_SM_S938B() {
        assertThat(r("SAMSUNG GALAXY S25 ULTRA 5G 12GB RAM 256GB SM-S938B/DS")).isEqualTo(Region.GLOBAL);
        assertThat(r("Samsung Galaxy S25 SM-S931E Dual SIM")).isEqualTo(Region.GLOBAL);   // 그 밖의 글자
    }

    @Test
    void samsung_canadaAndChina() {
        assertThat(r("Samsung Galaxy S25 Ultra SM-S938W 256GB")).isEqualTo(Region.CA);
        assertThat(r("Samsung Galaxy S25 Ultra SM-S9380 256GB")).isEqualTo(Region.CN);
    }

    @Test
    void apple_koreanPartNumber_KH() {
        assertThat(r("Apple iPhone 17 256GB Black MG6A4KH/A")).isEqualTo(Region.KR);
    }

    @Test
    void apple_usPartNumber_LL() {
        assertThat(r("Apple iPhone 17 256GB Black MG6A4LL/A")).isEqualTo(Region.US);
    }

    @Test
    void apple_otherRegions() {
        assertThat(r("iPhone 17 MG6A4J/A")).isEqualTo(Region.JP);
        assertThat(r("iPhone 17 MG6A4CH/A")).isEqualTo(Region.CN);
        assertThat(r("iPhone 17 MG6A4ZP/A")).isEqualTo(Region.HK);
    }

    @Test
    void text_koreanVersion() {
        assertThat(r("Apple iPhone 17 256GB Korean Version")).isEqualTo(Region.KR);
        assertThat(r("Galaxy Z Fold7 512GB (KR Version)")).isEqualTo(Region.KR);
        assertThat(r("Galaxy Z Fold7 512GB US Version")).isEqualTo(Region.US);
        assertThat(r("Galaxy Z Fold7 512GB International Version")).isEqualTo(Region.GLOBAL);
        assertThat(r("Pixel 10 Pro 256GB Global Version")).isEqualTo(Region.GLOBAL);
    }

    @Test
    void noClue_isUnknown() {
        assertThat(r("Apple iPhone 17 256GB Black")).isEqualTo(Region.UNKNOWN);
        assertThat(r("Samsung Galaxy S25 Ultra 256GB Unlocked")).isEqualTo(Region.UNKNOWN);   // Unlocked 는 지역 아님
        assertThat(r("Samsung Galaxy S25 Ultra SM-S938")).isEqualTo(Region.UNKNOWN);          // 지역 글자 없는 번호
        assertThat(RegionDetector.detect(null, null)).isEqualTo(Region.UNKNOWN);
    }

    @Test
    void modelNumberWinsOverText_andVariantNameIsChecked() {
        assertThat(r("Galaxy S25 Ultra SM-S938B Korean Version")).isEqualTo(Region.GLOBAL);
        assertThat(RegionDetector.detect("Apple iPhone 17 256GB", "Black / MG6A4KH/A")).isEqualTo(Region.KR);
    }

    @Test
    void badgeLabels() {
        assertThat(Region.KR.badge()).isEqualTo("국내판");
        assertThat(Region.US.badge()).isEqualTo("미국판");
        assertThat(Region.GLOBAL.badge()).isEqualTo("해외판");
        assertThat(Region.CN.badge()).isEqualTo("해외판");
        assertThat(Region.UNKNOWN.badge()).isNull();
    }

    /** 묶기(match_key)는 지역을 무시: 국내판 · 미국판 · 해외판이 같은 상품으로 묶여 가격 비교됨 */
    @Test
    void grouping_ignoresRegion() {
        String kr = ProductMatcher.match("Samsung Galaxy S25 Ultra 256GB SM-S938N").key();
        assertThat(ProductMatcher.match("Samsung Galaxy S25 Ultra 256GB SM-S938U1").key()).isEqualTo(kr);
        assertThat(ProductMatcher.match("Samsung Galaxy S25 Ultra 256GB SM-S938B/DS").key()).isEqualTo(kr);
        String iphone = ProductMatcher.match("Apple iPhone 17 256GB Black MG6A4KH/A").key();
        assertThat(ProductMatcher.match("Apple iPhone 17 256GB Black MG6A4LL/A").key()).isEqualTo(iphone);
        assertThat(ProductMatcher.match("Apple iPhone 17 256GB Korean Version").key()).isEqualTo(iphone);
    }
}
