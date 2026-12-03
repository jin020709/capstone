package com.teamsoda.globalprice.catalog;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 그래픽카드 최저가 하한선 (11_migration_008 gpu_chips.min_price_usd).
 * <ul>
 *   <li>칩셋 → 하한선(USD) 표는 서버 시작 직후와 10분마다 다시 읽는다. 실패하면 이전 표 유지</li>
 *   <li>상품의 칩셋은 product_specs 의 chip 값 (상품 저장 때 {@link PartSpecService} 가 채움).
 *       값이 여러 개면 하한선이 가장 낮은 것 (잘못 거르지 않게). 표에 없는(하한선 없는) 칩셋은 건너뜀</li>
 *   <li>읽기에 실패하면 하한선 없음 (이상 가격 판정은 기존 규칙만)</li>
 * </ul>
 */
@Component
public class GpuPriceFloors {

    private static final Logger log = LoggerFactory.getLogger(GpuPriceFloors.class);
    static final String CHIP_KEY = "chip";
    private static final int CHUNK = 500;

    private final JdbcTemplate jdbc;
    private volatile Map<String, BigDecimal> floors = Map.of();
    private int lastCount = -1;

    public GpuPriceFloors(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "PT10M")
    public void reload() {
        try {
            Map<String, BigDecimal> m = new HashMap<>();
            jdbc.query("SELECT chip_name, min_price_usd FROM gpu_chips WHERE is_active = TRUE ORDER BY gpu_chip_id",
                    rs -> { m.putIfAbsent(key(rs.getString(1)), rs.getBigDecimal(2)); });
            use(m);
            if (m.size() != lastCount) log.info("그래픽카드 최저가 하한선 {}개를 읽었어요", m.size());
            lastCount = m.size();
        } catch (RuntimeException e) {
            log.warn("그래픽카드 하한선을 읽지 못해 이전 표를 씀. 11 마이그레이션(008) 적용 여부 확인: {}", e.getMessage());
        }
    }

    /** 칩셋 이름 → 하한선 (테스트에서도 씀). null · 0 이하는 건너뜀 */
    void use(Map<String, BigDecimal> chipFloors) {
        Map<String, BigDecimal> m = new HashMap<>();
        chipFloors.forEach((chip, floor) -> {
            if (chip != null && floor != null && floor.signum() > 0) m.put(key(chip), floor);
        });
        floors = Map.copyOf(m);
    }

    /** 칩셋 하한선 (없으면 null) */
    public BigDecimal floorOf(String chip) {
        return chip == null ? null : floors.get(key(chip));
    }

    /** 상품 ID → 하한선(USD). 칩셋 값이 없거나 하한선이 없는 상품은 빠짐 */
    public Map<Long, BigDecimal> floorsFor(Collection<Long> productIds) {
        Map<Long, BigDecimal> out = new LinkedHashMap<>();
        if (productIds.isEmpty() || floors.isEmpty()) return out;
        List<Long> ids = productIds.stream().distinct().toList();
        try {
            for (int from = 0; from < ids.size(); from += CHUNK) {
                List<Long> part = ids.subList(from, Math.min(ids.size(), from + CHUNK));
                Object[] args = new Object[part.size() + 1];
                args[0] = CHIP_KEY;
                for (int i = 0; i < part.size(); i++) args[i + 1] = part.get(i);
                jdbc.query("SELECT product_id, spec_value FROM product_specs WHERE spec_key = ? AND product_id IN ("
                        + String.join(",", Collections.nCopies(part.size(), "?")) + ")", rs -> {
                    BigDecimal f = floorOf(rs.getString(2));
                    if (f != null) out.merge(rs.getLong(1), f, BigDecimal::min);
                }, args);
            }
        } catch (RuntimeException e) {
            log.warn("상품 칩셋을 읽지 못해 하한선 판정 없이 진행: {}", e.getMessage());
            return Map.of();
        }
        return out;
    }

    private static String key(String chip) {
        return chip.strip().toLowerCase(Locale.ROOT);
    }
}
