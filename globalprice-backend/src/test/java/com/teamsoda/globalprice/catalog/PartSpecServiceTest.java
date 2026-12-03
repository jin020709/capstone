package com.teamsoda.globalprice.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.teamsoda.globalprice.catalog.PartSpecExtractor.CpuModel;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.GpuChip;
import com.teamsoda.globalprice.catalog.PartSpecExtractor.Tables;

/** product_specs 저장: AUTO 행만 지우고 다시 넣고, MANUAL 행 · MANUAL 키는 남긴다 */
class PartSpecServiceTest {

    static final String DELETE_AUTO = "DELETE FROM product_specs WHERE product_id = ? AND source = 'AUTO'";

    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    PartSpecService service = new PartSpecService(jdbc, null);

    @BeforeEach
    void setUp() {
        service.use(new Tables(
                Map.of(Tables.cpuKey("AMD", "9800X3D"), new CpuModel("AMD", "9800X3D", "그래니트 릿지 (2024)", 2024,
                        "라이젠 9000시리즈", "라이젠7-6세대", "AMD(소켓AM5)", 8, 16, "탑재")),
                Map.of("rtx 5070 ti", new GpuChip("RTX 5070 Ti", "NVIDIA", "지포스 RTX 50", new BigDecimal("50"),
                        new BigDecimal("5070.5"))),
                Map.of("asus", "ASUS"),
                Set.of("maker", "code", "series", "kind", "socket", "cores", "threads", "igpu"),
                Set.of("maker", "chipMaker", "series", "chip", "memory")));
        when(jdbc.queryForList(anyString(), eq(String.class), eq(7L))).thenReturn(List.of());
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> insertedRows() {
        ArgumentCaptor<List<Object[]>> rows = ArgumentCaptor.forClass(List.class);
        verify(jdbc).batchUpdate(anyString(), rows.capture());
        return rows.getValue();
    }

    @Test
    void replacesOnlyAutoRows() {
        assertThat(service.saveFor(7L, "ASUS TUF RTX 5070 Ti 16GB")).isPresent();

        InOrder order = inOrder(jdbc);
        order.verify(jdbc).update(DELETE_AUTO, 7L);                     // MANUAL 은 지우지 않음
        order.verify(jdbc).batchUpdate(anyString(), anyList());
        assertThat(insertedRows()).extracting(r -> r[1] + "=" + r[2] + "@" + r[3]).containsExactly(
                "maker=ASUS@null", "chipMaker=NVIDIA@null", "series=지포스 RTX 50@50", "chip=RTX 5070 Ti@5070.5",
                "memory=16GB@16");
        assertThat(insertedRows()).allMatch(r -> r[0].equals(7L));
    }

    @Test
    void insertSql_marksRowsAuto_andSkipsManualDuplicates() {
        service.saveFor(7L, "AMD Ryzen 7 9800X3D");
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).batchUpdate(sql.capture(), anyList());
        assertThat(sql.getValue()).contains("INSERT IGNORE INTO product_specs").contains("'AUTO'");
        assertThat(insertedRows()).hasSize(8);
    }

    /** 사람이 고친 키(MANUAL)는 AUTO 로 다시 넣지 않음 → 제조사를 MSI 로 고쳐 두면 ASUS 가 같이 생기지 않음 */
    @Test
    void manualKeys_areNotOverwritten() {
        when(jdbc.queryForList(anyString(), eq(String.class), eq(7L))).thenReturn(List.of("maker", "memory"));
        service.saveFor(7L, "ASUS TUF RTX 5070 Ti 16GB");
        assertThat(insertedRows()).extracting(r -> (String) r[1])
                .containsExactly("chipMaker", "series", "chip");
    }

    /** CPU · 그래픽카드가 아니거나 표에 없는 모델이면 DB 를 건드리지 않음 (다른 리스팅에서 뽑은 값 유지) */
    @Test
    void notAPart_touchesNothing() {
        assertThat(service.saveFor(7L, "Apple iPhone 17 Pro 256GB")).isEmpty();
        assertThat(service.saveFor(7L, "AMD Ryzen 7 1700")).isEmpty();
        assertThat(service.saveFor(7L, "CPU Cooler for Ryzen 7 9800X3D")).isEmpty();
        verifyNoInteractions(jdbc);
    }

    /** 표를 아직 못 읽었으면(마이그레이션 전) 아무것도 안 함 */
    @Test
    void emptyTables_touchNothing() {
        PartSpecService empty = new PartSpecService(jdbc, null);
        assertThat(empty.saveFor(7L, "AMD Ryzen 7 9800X3D")).isEmpty();
        verifyNoInteractions(jdbc);
    }

    /** 저장에 실패해도 예외를 밖으로 던지지 않음 (상품 저장은 그대로) */
    @Test
    void writeFailure_isSwallowed() {
        when(jdbc.update(DELETE_AUTO, 7L)).thenThrow(new DataAccessResourceFailureException("product_specs 없음"));
        assertThat(service.saveFor(7L, "AMD Ryzen 7 9800X3D")).isPresent();
        verify(jdbc, never()).batchUpdate(anyString(), anyList());
    }

    @Test
    void reloadFailure_keepsPreviousTables() {
        when(jdbc.queryForList(anyString(), eq(String.class), anyString(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("down"));
        service.reload();
        assertThat(service.tables().cpus()).hasSize(1);
    }
}
