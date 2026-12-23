package com.factory.collab.ppw;

import com.factory.collab.config.ApiException;
import com.factory.collab.config.AuthUser;
import com.factory.collab.domain.Role;
import com.factory.collab.i18n.Messages;
import com.factory.collab.ppw.PpwDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

/** Everyone signed in may read the ledger; PMC and admins may fill in the columns the ERP does not have. */
@Service
@RequiredArgsConstructor
public class PpwService {
    private static final String EDIT_DEPARTMENT = "PMC";
    private static final BigDecimal MAX = new BigDecimal("1000000000");
    private static final int MAX_TEXT = 255;

    private final PpwOrderRepository orders;
    private final PpwSyncStateRepository states;
    private final LegacyErpProperties properties;

    @Transactional(readOnly = true)
    public Ledger ledger(AuthUser user) {
        Map<String, BigDecimal> cycleByProduct = new HashMap<>();
        for (PpwOrder o : orders.findByCycleTimeNotNullOrderByCycleUpdatedAtAsc()) {
            if (o.getProductCode() != null) cycleByProduct.put(o.getProductCode(), o.getCycleTime()); // latest wins
        }
        List<Row> rows = orders.findByActiveTrue().stream()
                .sorted(Comparator.comparing(PpwOrder::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PpwOrder::getOrderNo).thenComparing(PpwOrder::getId))
                .map(o -> row(o, cycleByProduct.get(o.getProductCode())))
                .toList();
        PpwSyncState state = states.findById(PpwSyncState.ID).orElseGet(PpwSyncState::new);
        String error = state.getLastError() == null ? null : Messages.text("ppw.sync." + state.getLastError());
        return new Ledger(properties.enabled(), canEdit(user), state.getLastSuccessAt(), state.getLastAttemptAt(), error, rows);
    }

    @Transactional
    public void edit(AuthUser user, Long id, EditRequest request) {
        requireEdit(user);
        BigDecimal value = request.value();
        if (value != null && (value.signum() < 0 || value.compareTo(MAX) > 0)) throw ApiException.badRequest("error.ppwValue");
        if (value != null) value = value.setScale(4, RoundingMode.HALF_UP);
        PpwOrder o = activeOrder(id);
        Instant now = Instant.now();
        switch (request.field()) {
            case cycleTime -> { o.setCycleTime(value); o.setCycleUpdatedAt(value == null ? null : now); }
            case conversionFactor -> o.setConversionFactor(value);
            case standardOutput -> o.setStandardOutput(value);
            case estimatedHours -> o.setEstimatedHours(value);
        }
        o.setManualUpdatedAt(now);
        o.setManualUpdatedBy(user.displayName());
    }

    @Transactional
    public void editText(AuthUser user, Long id, TextEditRequest request) {
        requireEdit(user);
        String value = request.value() == null || request.value().isBlank() ? null : request.value().trim();
        if (value != null && value.length() > MAX_TEXT) throw ApiException.badRequest("error.ppwText", MAX_TEXT);
        PpwOrder o = activeOrder(id);
        request.field().set.accept(o, value);
        o.setManualUpdatedAt(Instant.now());
        o.setManualUpdatedBy(user.displayName());
    }

    private PpwOrder activeOrder(Long id) {
        return orders.findById(id).filter(PpwOrder::isActive).orElseThrow(() -> ApiException.notFound("PpwOrder"));
    }

    public void requireSync(AuthUser user) {
        requireEdit(user);
        if (!properties.enabled()) throw ApiException.badRequest("error.ppwSyncDisabled");
    }

    private static void requireEdit(AuthUser user) {
        if (!canEdit(user)) throw ApiException.forbidden("error.ppwEdit");
    }

    static boolean canEdit(AuthUser user) {
        return user.role() == Role.ADMIN || EDIT_DEPARTMENT.equals(user.departmentCode());
    }

    /** The business plan week is the end of the order number: 26262-1-W46 gives W46. Typing a value replaces it. */
    static String salesPlan(String orderNo) {
        int hyphen = orderNo.lastIndexOf('-');
        return hyphen < 0 || hyphen == orderNo.length() - 1 ? null : orderNo.substring(hyphen + 1).trim();
    }

    private static Row row(PpwOrder o, BigDecimal productCycle) {
        boolean inherited = o.getCycleTime() == null && productCycle != null;
        BigDecimal cycle = inherited ? productCycle : o.getCycleTime();
        PpwCalculator.Values v = PpwCalculator.calculate(o.getQuantity(), cycle, o.getConversionFactor(),
                o.getStandardOutput(), o.getEstimatedHours());
        List<ManualField> manual = new ArrayList<>();
        if (o.getCycleTime() != null) manual.add(ManualField.cycleTime);
        if (o.getConversionFactor() != null) manual.add(ManualField.conversionFactor);
        if (o.getStandardOutput() != null) manual.add(ManualField.standardOutput);
        if (o.getEstimatedHours() != null) manual.add(ManualField.estimatedHours);
        Map<TextField, String> texts = new EnumMap<>(TextField.class);
        for (TextField field : TextField.values()) {
            String text = field.get.apply(o);
            if (text != null) texts.put(field, text);
        }
        texts.computeIfAbsent(TextField.salesPlan, f -> salesPlan(o.getOrderNo()));
        if (o.getErpPackagingDocs() != null) texts.putIfAbsent(TextField.packagingDocs, o.getErpPackagingDocs().toString());
        if (o.getErpBareLampBom() != null) texts.putIfAbsent(TextField.bareLampBom, o.getErpBareLampBom().toString());
        return new Row(o.getId(), o.getOrderNo(), o.getOrderDate(), o.getCustomer(), o.getCustomerItem(),
                o.getProductCode(), o.getDescription(), o.getSalesperson(), o.getQuantity(), o.getDueDate(),
                o.getProducedQty(), o.isHasWorkOrder(), cycle, v.conversionFactor(), v.standardOutput(),
                v.estimatedHours(), manual, inherited, texts, o.getManualUpdatedBy(), o.getManualUpdatedAt());
    }
}
