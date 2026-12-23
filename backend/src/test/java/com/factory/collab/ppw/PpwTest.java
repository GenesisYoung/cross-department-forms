package com.factory.collab.ppw;

import com.factory.collab.config.ApiException;
import com.factory.collab.config.AuthUser;
import com.factory.collab.domain.Role;
import com.factory.collab.ppw.PpwDtos.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PpwTest {
    private final PpwOrderRepository orders = mock(PpwOrderRepository.class);
    private final PpwSyncStateRepository states = mock(PpwSyncStateRepository.class);
    private final LegacyErpReader reader = mock(LegacyErpReader.class);
    private final LegacyErpProperties on = new LegacyErpProperties(true, "url", "user", "secret", 365);
    private final PpwStore store = new PpwStore(orders, states);
    private final PpwSyncService sync = new PpwSyncService(on, reader, store);
    private final PpwService service = new PpwService(orders, states, on);
    private final PpwSyncState state = new PpwSyncState();
    private final List<PpwOrder> table = new ArrayList<>();

    @BeforeEach void setup() {
        when(states.lock()).thenReturn(state);
        when(states.findById(1)).thenReturn(Optional.of(state));
        when(orders.findAll()).thenAnswer(i -> List.copyOf(table));
        when(orders.findByActiveTrue()).thenAnswer(i -> table.stream().filter(PpwOrder::isActive).toList());
        when(orders.findByCycleTimeNotNullOrderByCycleUpdatedAtAsc()).thenAnswer(i -> table.stream()
                .filter(o -> o.getCycleTime() != null).sorted(Comparator.comparing(PpwOrder::getCycleUpdatedAt)).toList());
        when(orders.findById(any())).thenAnswer(i -> table.stream().filter(o -> o.getId().equals(i.getArgument(0))).findFirst());
        when(orders.save(any())).thenAnswer(i -> {
            PpwOrder o = i.getArgument(0);
            if (o.getId() == null) { o.setId(table.size() + 1L); table.add(o); }
            return o;
        });
    }

    private static ErpLine line(String key, String product, String qty, String produced) {
        return new ErpLine(key, "A-1001", LocalDate.of(2026, 11, 6), "Customer A", null, product, "Lamp", "Sales A",
                new BigDecimal(qty), LocalDate.of(2026, 12, 21), new BigDecimal(produced), true, 1,
                LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 9));
    }
    private static AuthUser user(String department, Role role) {
        return new AuthUser(1L, "u", "Paula", 1L, department, department, role);
    }
    private static void same(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> expected + " but was " + actual);
    }

    @Test void formulasMatchTheWorkbook() {
        // Row 1357 of the 2026 ledger, and row 4 of the daily schedule (which has the hours).
        var v = PpwCalculator.calculate(new BigDecimal("1700"), new BigDecimal("12"), null, null, null);
        same("0.9231", v.conversionFactor());
        same("1569.2308", v.standardOutput());
        same("5.775", PpwCalculator.calculate(new BigDecimal("1050"), new BigDecimal("18"), null, null, null).estimatedHours());
    }

    @Test void manualValuesReplaceCalculatedOnes() {
        var v = PpwCalculator.calculate(new BigDecimal("100"), new BigDecimal("13"), new BigDecimal("2"), null, new BigDecimal("9"));
        same("2", v.conversionFactor());
        same("200", v.standardOutput());
        same("9", v.estimatedHours());
        var empty = PpwCalculator.calculate(BigDecimal.TEN, null, null, null, null);
        assertNull(empty.conversionFactor());
        assertNull(empty.standardOutput());
        assertNull(empty.estimatedHours());
    }

    @Test void showsOnlyUnfinishedOrdersAndKeepsManualValues() {
        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "40"), line("b", "P2", "100", "100")));
        sync.sync();
        assertEquals(1, service.ledger(user("PMC", Role.MEMBER)).rows().size());
        service.edit(user("PMC", Role.MEMBER), 1L, new EditRequest(ManualField.cycleTime, new BigDecimal("18")));

        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "100")));
        sync.sync();
        assertTrue(service.ledger(user("PMC", Role.MEMBER)).rows().isEmpty());

        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "200", "100")));
        sync.sync();
        Row row = service.ledger(user("PMC", Role.MEMBER)).rows().get(0);
        same("200", row.quantity());
        same("18", row.cycleTime());

        when(reader.openOrderLines()).thenReturn(List.of(line("c", "P1", "50", "0")));
        sync.sync();
        Row other = service.ledger(user("PMC", Role.MEMBER)).rows().get(0);
        assertTrue(other.cycleInherited(), "a new order starts with the product's latest cycle time");
        same("18", other.cycleTime());
        assertTrue(other.manual().isEmpty());
    }

    @Test void productionOrdersDecideWhatIsFinished() {
        assertFalse(line("1300", "600", true, 1), "still running");
        assertTrue(line("1300", "1230", true, 0), "the production order was smaller than the order line");
        assertTrue(line("100", "100", true, 1), "the ordered quantity is there");
        assertFalse(line("100", "0", true, 0), "closed with nothing produced");
        assertFalse(line("100", "0", false, 0), "no production order yet");
    }
    private static boolean line(String qty, String produced, boolean hasWorkOrder, int open) {
        return new ErpLine("k", "A-1001", null, null, null, "P1", null, null, new BigDecimal(qty), null,
                new BigDecimal(produced), hasWorkOrder, open, null, null).productionFinished();
    }

    @Test void aFailedOrEmptyReadKeepsTheLedger() {
        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "0")));
        sync.sync();
        Instant success = state.getLastSuccessAt();
        when(reader.openOrderLines()).thenThrow(new DataAccessResourceFailureException("down"));
        sync.sync();
        assertEquals("failed", state.getLastError());
        reset(reader);
        when(reader.openOrderLines()).thenReturn(List.of());
        sync.sync();
        assertEquals("empty", state.getLastError());
        assertEquals(success, state.getLastSuccessAt());
        assertEquals(1, service.ledger(user("WAREHOUSE", Role.MEMBER)).rows().size());
    }

    @Test void onlyPmcAndAdminsMayEdit() {
        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "0")));
        sync.sync();
        var edit = new EditRequest(ManualField.standardOutput, BigDecimal.ONE);
        assertFalse(service.ledger(user("PURCHASE", Role.MANAGER)).canEdit());
        assertEquals("error.ppwEdit", assertThrows(ApiException.class, () -> service.edit(user("PURCHASE", Role.MANAGER), 1L, edit)).getCode());
        service.edit(user("IT", Role.ADMIN), 1L, edit);
        assertEquals("error.ppwValue", assertThrows(ApiException.class, () -> service.edit(user("PMC", Role.MEMBER), 1L,
                new EditRequest(ManualField.cycleTime, new BigDecimal("-1")))).getCode());
        service.edit(user("PMC", Role.MEMBER), 1L, new EditRequest(ManualField.standardOutput, null));
        assertNull(service.ledger(user("PMC", Role.MEMBER)).rows().get(0).standardOutput());
    }

    @Test void planningColumnsAreEditableAndSurviveASync() {
        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "0")));
        sync.sync();
        AuthUser pmc = user("PMC", Role.MEMBER);
        for (TextField field : TextField.values()) service.editText(pmc, 1L, new TextEditRequest(field, " " + field + " "));
        sync.sync();
        Row row = service.ledger(pmc).rows().get(0);
        for (TextField field : TextField.values()) assertEquals(field.name(), row.texts().get(field));
        service.editText(pmc, 1L, new TextEditRequest(TextField.notes, "  "));
        assertFalse(service.ledger(pmc).rows().get(0).texts().containsKey(TextField.notes));
        assertEquals("error.ppwText", assertThrows(ApiException.class, () -> service.editText(pmc, 1L,
                new TextEditRequest(TextField.notes, "x".repeat(256)))).getCode());
        assertEquals("error.ppwEdit", assertThrows(ApiException.class, () -> service.editText(user("PURCHASE", Role.MANAGER), 1L,
                new TextEditRequest(TextField.notes, "x"))).getCode());
    }

    @Test void salesPlanComesFromTheOrderNumberUnlessTyped() {
        assertEquals("W52", PpwService.salesPlan("26345-W52"));
        assertEquals("W46", PpwService.salesPlan("26262-1-W46"));
        assertNull(PpwService.salesPlan("26345"));
        assertNull(PpwService.salesPlan("26345-"));

        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "0")));
        sync.sync();
        AuthUser pmc = user("PMC", Role.MEMBER);
        assertEquals("1001", service.ledger(pmc).rows().get(0).texts().get(TextField.salesPlan));
        assertFalse(service.ledger(pmc).rows().get(0).texts().containsKey(TextField.prePlan));
        service.editText(pmc, 1L, new TextEditRequest(TextField.salesPlan, "W50"));
        assertEquals("W50", service.ledger(pmc).rows().get(0).texts().get(TextField.salesPlan));
        service.editText(pmc, 1L, new TextEditRequest(TextField.salesPlan, ""));
        assertEquals("1001", service.ledger(pmc).rows().get(0).texts().get(TextField.salesPlan));
    }

    @Test void erpOrderEntryDatesShowUnlessTyped() {
        when(reader.openOrderLines()).thenReturn(List.of(line("a", "P1", "100", "0")));
        sync.sync();
        AuthUser pmc = user("PMC", Role.MEMBER);
        var texts = service.ledger(pmc).rows().get(0).texts();
        assertEquals("2026-11-20", texts.get(TextField.packagingDocs));
        assertEquals("2026-11-09", texts.get(TextField.bareLampBom));
        assertFalse(texts.containsKey(TextField.packagingPurchase));
        assertFalse(texts.containsKey(TextField.bareLampPurchase));
        service.editText(pmc, 1L, new TextEditRequest(TextField.packagingDocs, "2026-12-01"));
        sync.sync();
        assertEquals("2026-12-01", service.ledger(pmc).rows().get(0).texts().get(TextField.packagingDocs));
        service.editText(pmc, 1L, new TextEditRequest(TextField.packagingDocs, ""));
        assertEquals("2026-11-20", service.ledger(pmc).rows().get(0).texts().get(TextField.packagingDocs));
    }

    @Test void theErpQueryOnlyReads() throws Exception {
        String sql = new org.springframework.core.io.ClassPathResource("legacy/ppw_open_orders.sql")
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String code = sql.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("--.*", "").trim().toUpperCase(Locale.ROOT);
        assertTrue(code.startsWith("SELECT"));
        assertFalse(code.matches("(?s).*\\b(INSERT|UPDATE|DELETE|MERGE|EXEC|INTO|DROP|ALTER|CREATE|TRUNCATE)\\b.*"));
        assertEquals(1, code.chars().filter(c -> c == '?').count());
        assertFalse(new LegacyErpProperties(true, "u", "n", "secret", 1).toString().contains("secret"));
    }
}
