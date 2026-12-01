package com.teamsoda.globalprice.catalog;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 판매처 상품이 국내판 · 미국판 · 해외판 중 무엇인지 상품명(+옵션명)으로 판정한다. DB 에 저장하지 않고 응답 만들 때마다 판정.
 * 같은 상품 묶기({@link ProductMatcher} match_key)는 지역을 무시한다 (국내판 · 해외판이 한 상품 안에서 가격 비교됨).
 * <ol>
 *   <li>삼성 SM- 모델번호 끝 글자: N=KR, U · U1=US, W=CA, 0=CN, B 와 그 밖의 글자=GLOBAL</li>
 *   <li>애플 부품번호 /A 앞 지역 코드: KH=KR, LL=US, J=JP, CH=CN, ZP=HK (예: MG6A4KH/A)</li>
 *   <li>번호가 없으면 상품명 문구: Korean · KR Version=KR, US Version=US, International · Global Version=GLOBAL</li>
 *   <li>아무 단서도 없으면 UNKNOWN. Unlocked 는 지역과 무관 (어느 지역판이든 붙음)</li>
 * </ol>
 */
public final class RegionDetector {

    public enum Region {
        KR, US, CA, CN, JP, HK, GLOBAL, UNKNOWN;

        /** 상세 화면 배지 문구. UNKNOWN 이면 null (배지 없음) */
        public String badge() {
            return switch (this) {
                case KR -> "국내판";
                case US -> "미국판";
                case UNKNOWN -> null;
                default -> "해외판";
            };
        }
    }

    /** SM-S938N · SM-S938U1 · SM-S9380 · SM-S938BZKDEUB → 시리즈 글자 + 숫자 3자리 뒤 첫 글자가 지역 */
    private static final Pattern SAMSUNG = Pattern.compile(
            "(?<![A-Z0-9])SM-?[A-Z]\\d{3}([A-Z0-9])[A-Z0-9]*(?![A-Z0-9])", Pattern.CASE_INSENSITIVE);
    /** MG6A4KH/A · MG6A4LL/A · MG6A4J/A → /A 바로 앞이 지역 코드 */
    private static final Pattern APPLE = Pattern.compile(
            "(?<![A-Z0-9])[A-Z0-9]{4,5}?(KH|LL|CH|ZP|J)/A(?![A-Z0-9])", Pattern.CASE_INSENSITIVE);
    private static final Pattern KR_TEXT = Pattern.compile(
            "\\b(korean?|kr)[\\s-]*(version|ver\\.?|model)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern US_TEXT = Pattern.compile(
            "\\b(us|usa|u\\.s\\.?)[\\s-]*(version|ver\\.?|model)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern GLOBAL_TEXT = Pattern.compile(
            "\\b(international|global)[\\s-]*(version|ver\\.?|model)\\b", Pattern.CASE_INSENSITIVE);

    private RegionDetector() {
    }

    public static Region detect(String title, String variantName) {
        String t = ((title == null ? "" : title) + " " + (variantName == null ? "" : variantName)).strip();
        if (t.isEmpty()) return Region.UNKNOWN;

        Matcher s = SAMSUNG.matcher(t);
        if (s.find()) {
            return switch (s.group(1).toUpperCase(Locale.ROOT)) {
                case "N" -> Region.KR;
                case "U" -> Region.US;
                case "W" -> Region.CA;
                case "0" -> Region.CN;
                default -> Region.GLOBAL;
            };
        }
        Matcher a = APPLE.matcher(t);
        if (a.find()) {
            return switch (a.group(1).toUpperCase(Locale.ROOT)) {
                case "KH" -> Region.KR;
                case "LL" -> Region.US;
                case "J" -> Region.JP;
                case "CH" -> Region.CN;
                default -> Region.HK;   // ZP
            };
        }
        if (KR_TEXT.matcher(t).find()) return Region.KR;
        if (US_TEXT.matcher(t).find()) return Region.US;
        if (GLOBAL_TEXT.matcher(t).find()) return Region.GLOBAL;
        return Region.UNKNOWN;
    }
}
