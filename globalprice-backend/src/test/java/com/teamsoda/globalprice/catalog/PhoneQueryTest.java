package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 휴대폰 검색어 판단 ({@link ProductMatcher#isPhoneQuery}). 쇼핑몰 검색을 휴대폰 범주로 좁힐 때 쓴다.
 * 태블릿 · 노트북을 휴대폰으로 보면 그 검색에서 상품이 사라지므로 애매하면 false 쪽.
 */
class PhoneQueryTest {

    private static DeviceCatalog.Model model(String brand, String name) {
        return new DeviceCatalog.Model("dev|" + DeviceCatalog.brandSlug(brand) + "|" + DeviceCatalog.keyName(name), brand, name);
    }

    @BeforeEach
    void load() {
        ProductMatcher.useDeviceCatalog(DeviceCatalog.of(List.of(
                model("POCO", "POCO X8 Pro"),
                model("Redmi", "Redmi Note 15 Pro"),
                model("Redmi", "Redmi Note 15 Pro 5G"),   // 같은 이름의 5G 판이 따로 있음 → 묶기에서는 고르지 않음
                model("Redmi", "Redmi 15"),
                model("Redmi", "Redmi 15 5G"),
                model("Xiaomi", "Xiaomi Pad 7"),
                model("Samsung", "Galaxy Tab S10 FE")), Map.of()));
    }

    @AfterEach
    void reset() {
        ProductMatcher.useDeviceCatalog(null);
    }

    @Test
    void phones_fromDedicatedRules() {
        assertThat(ProductMatcher.isPhoneQuery("iphone 15")).isTrue();
        assertThat(ProductMatcher.isPhoneQuery("iphone 17 pro 256")).isTrue();
        assertThat(ProductMatcher.isPhoneQuery("galaxy s25 ultra")).isTrue();
        assertThat(ProductMatcher.isPhoneQuery("galaxy z fold8")).isTrue();
        assertThat(ProductMatcher.isPhoneQuery("pixel 10 pro")).isTrue();
    }

    @Test
    void phones_fromDeviceCatalog() {
        assertThat(ProductMatcher.isPhoneQuery("poco x8 pro")).isTrue();
        assertThat(ProductMatcher.isPhoneQuery("redmi note 15 pro")).isTrue();
    }

    /** 5G · 4G 판이 둘 다 목록에 있어 묶기 키는 못 정해도, 둘 다 휴대폰이면 휴대폰 검색어 */
    @Test
    void phones_whenBoth5gAnd4gVariantsExist() {
        assertThat(ProductMatcher.queryConfig("redmi 15")).isNull();
        assertThat(ProductMatcher.isPhoneQuery("redmi 15")).isTrue();
        assertThat(ProductMatcher.isPhoneQuery("redmi note 15 pro")).isTrue();
    }

    @Test
    void tabletsAndLaptops_areNotPhones() {
        assertThat(ProductMatcher.isPhoneQuery("ipad air")).isFalse();
        assertThat(ProductMatcher.isPhoneQuery("macbook air m4")).isFalse();
        assertThat(ProductMatcher.isPhoneQuery("galaxy tab s10")).isFalse();
        assertThat(ProductMatcher.isPhoneQuery("xiaomi pad 7")).isFalse();
    }

    @Test
    void unknownQueries_areNotPhones() {
        assertThat(ProductMatcher.isPhoneQuery("samsung monitor")).isFalse();
        assertThat(ProductMatcher.isPhoneQuery("usb cable")).isFalse();
        assertThat(ProductMatcher.isPhoneQuery("")).isFalse();
        assertThat(ProductMatcher.isPhoneQuery(null)).isFalse();
    }
}
