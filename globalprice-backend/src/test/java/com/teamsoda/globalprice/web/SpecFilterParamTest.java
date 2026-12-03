package com.teamsoda.globalprice.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;

/** 검색 요청의 f.&lt;key&gt;=값1|값2 파라미터 읽기 */
class SpecFilterParamTest {

    @Test
    void parsesPipeSeparatedValues_literally() {
        var params = new LinkedMultiValueMap<String, String>();
        params.add("q", "라이젠 9000");
        params.add("f.socket", "AMD(소켓AM5)|인텔(소켓1851)");
        params.add("f.socket", "인텔(소켓1700)");   // 같은 키를 여러 번 보내도 합침
        params.add("f.maker", " AMD | |amd ");      // 앞뒤 공백 · 빈 값만 정리, 대소문자는 그대로
        params.add("f.", "x");
        params.add("brands", "apple");

        Map<String, Set<String>> f = ProductController.specFilter(params);

        assertThat(f).containsOnlyKeys("socket", "maker");
        assertThat(List.copyOf(f.get("socket"))).containsExactly("AMD(소켓AM5)", "인텔(소켓1851)", "인텔(소켓1700)");
        assertThat(List.copyOf(f.get("maker"))).containsExactly("AMD", "amd");
    }
}
