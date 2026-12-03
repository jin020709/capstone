package com.teamsoda.globalprice.catalog;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.teamsoda.globalprice.catalog.PartSpecExtractor.CpuModel;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.GpuChip;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Result;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Spec;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Tables;

/**
 * CPU · 그래픽카드 상품의 상세검색 항목을 product_specs 에 저장 (11_migration_008).
 * <ul>
 *   <li>표(cpu_models · gpu_chips · brands · category_spec_keys)는 서버 시작 직후와 10분마다 다시 읽는다
 *       ({@link ModelCodes} 와 같은 방식, 읽기에 실패하면 이전 표를 계속 씀)</li>
 *   <li>상품을 저장할 때마다 상품명으로 다시 뽑아, 그 상품의 AUTO 행만 지우고 다시 넣는다. MANUAL 행은 남기고,
 *       MANUAL 이 있는 키(사람이 고친 항목)는 AUTO 로 다시 넣지 않는다</li>
 *   <li>상품명이 CPU · 그래픽카드가 아니면(또는 모델이 표에 없으면) 아무 행도 건드리지 않는다
 *       (같은 상품에 묶인 다른 리스팅에서 뽑은 값을 지우지 않게)</li>
 *   <li>여기서 실패해도 상품 저장은 그대로 둔다 (항목은 다음 저장 때 다시 채워짐)</li>
 * </ul>
 */
@Component
public class PartSpecService {

    private static final Logger log = LoggerFactory.getLogger(PartSpecService.class);

    static final String CPU_CATEGORY = "CPU";
    static final String GPU_CATEGORY = "그래픽카드";
    static final String PARENT_CATEGORY = "PC부품";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private volatile Tables tables = Tables.EMPTY;
    private String lastSummary = "";

    public PartSpecService(JdbcTemplate jdbc, PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.tx = txManager == null ? null : new TransactionTemplate(txManager);
    }

    @Scheduled(fixedDelayString = "PT10M")
    public void reload() {
        try {
            Map<String, CpuModel> cpus = new HashMap<>();
            jdbc.query("""
                    SELECT maker, model_code, code_name, code_year, cpu_series, cpu_kind, socket, cores, threads, igpu
                    FROM cpu_models WHERE is_active = TRUE ORDER BY cpu_model_id""", rs -> {
                CpuModel c = new CpuModel(rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                        rs.getString(5), rs.getString(6), rs.getString(7), rs.getInt(8), rs.getInt(9), rs.getString(10));
                cpus.putIfAbsent(Tables.cpuKey(c.maker(), c.modelCode()), c);
            });
            Map<String, GpuChip> gpus = new HashMap<>();
            jdbc.query("""
                    SELECT chip_name, chip_maker, series_name, series_rank, chip_rank
                    FROM gpu_chips WHERE is_active = TRUE ORDER BY gpu_chip_id""", rs -> {
                GpuChip g = new GpuChip(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5));
                gpus.putIfAbsent(g.chipName().toLowerCase(Locale.ROOT), g);
            });
            Map<String, String> brands = new HashMap<>();
            jdbc.query("SELECT brand_name FROM brands ORDER BY brand_id",
                    rs -> { brands.putIfAbsent(rs.getString(1).toLowerCase(Locale.ROOT), rs.getString(1)); });
            Set<String> cpuKeys = new HashSet<>(specKeys(CPU_CATEGORY));
            Set<String> gpuKeys = new HashSet<>(specKeys(GPU_CATEGORY));
            use(new Tables(Map.copyOf(cpus), Map.copyOf(gpus), Map.copyOf(brands), Set.copyOf(cpuKeys),
                    Set.copyOf(gpuKeys)));
            String summary = cpus.size() + "/" + gpus.size() + "/" + cpuKeys.size() + "/" + gpuKeys.size();
            if (!summary.equals(lastSummary)) {
                log.info("상세검색 표를 읽었어요: CPU 모델 {}개 · 그래픽카드 칩셋 {}개 · 항목 키 CPU {}개 · 그래픽카드 {}개",
                        cpus.size(), gpus.size(), cpuKeys.size(), gpuKeys.size());
            }
            lastSummary = summary;
        } catch (RuntimeException e) {
            log.warn("상세검색 표를 읽지 못해 이전 표를 씀. 11 마이그레이션(008) 적용 여부 확인: {}", e.getMessage());
        }
    }

    private List<String> specKeys(String category) {
        return jdbc.queryForList("""
                SELECT k.spec_key FROM category_spec_keys k
                JOIN categories c ON c.category_id = k.category_id
                JOIN categories p ON p.category_id = c.parent_category_id
                WHERE c.category_name = ? AND p.category_name = ? AND p.parent_category_id IS NULL
                ORDER BY k.sort_order""", String.class, category, PARENT_CATEGORY);
    }

    /** 표를 바꾼다 (테스트에서도 씀) */
    void use(Tables t) {
        tables = t == null ? Tables.EMPTY : t;
    }

    public Tables tables() {
        return tables;
    }

    /**
     * 상품명에서 항목을 뽑아 그 상품의 AUTO 행을 바꾼다. 뽑을 게 없으면 아무것도 안 함.
     * @return 뽑은 결과 (저장에 실패했어도 돌려줌), CPU · 그래픽카드가 아니면 빈 값
     */
    public Optional<Result> saveFor(long productId, String title) {
        Optional<Result> r = PartSpecExtractor.extract(title, tables);
        if (r.isEmpty()) return r;
        try {
            Runnable write = () -> replaceAuto(productId, r.get().specs());
            if (tx == null) write.run();
            else tx.executeWithoutResult(s -> write.run());
        } catch (RuntimeException e) {
            log.warn("상세검색 항목 저장 실패 (상품은 저장됨): product={} - {}", productId, e.getMessage());
        }
        return r;
    }

    /** AUTO 행만 지우고 다시 넣는다. MANUAL 이 있는 키는 건너뜀 */
    void replaceAuto(long productId, List<Spec> specs) {
        Set<String> manualKeys = new HashSet<>(jdbc.queryForList(
                "SELECT DISTINCT spec_key FROM product_specs WHERE product_id = ? AND source = 'MANUAL'",
                String.class, productId));
        jdbc.update("DELETE FROM product_specs WHERE product_id = ? AND source = 'AUTO'", productId);
        List<Object[]> rows = specs.stream().filter(s -> !manualKeys.contains(s.key()))
                .map(s -> new Object[] { productId, s.key(), s.value(), s.rank() }).toList();
        if (rows.isEmpty()) return;
        // 같은 (상품, 키, 값) 의 MANUAL 행이 있으면 건너뜀 (UNIQUE)
        jdbc.batchUpdate("""
                INSERT IGNORE INTO product_specs (product_id, spec_key, spec_value, value_rank, source)
                VALUES (?, ?, ?, ?, 'AUTO')""", rows);
    }
}
