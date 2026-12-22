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

/** Everyone signed in may read the ledger; PMC and admins may fill in the four manual columns. */
@Service
@RequiredArgsConstructor
public class PpwService {
    private static final String EDIT_DEPARTMENT = "PMC";
    private static final BigDecimal MAX = new BigDecimal("1000000000");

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
        PpwOrder o = orders.findById(id).filter(PpwOrder::isActive).orElseThrow(() -> ApiException.notFound("PpwOrder"));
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
        return new Row(o.getId(), o.getOrderNo(), o.getOrderDate(), o.getCustomer(), o.getCustomerItem(),
                o.getProductCode(), o.getDescription(), o.getSalesperson(), o.getQuantity(), o.getDueDate(),
                o.getProducedQty(), o.isHasWorkOrder(), cycle, v.conversionFactor(), v.standardOutput(),
                v.estimatedHours(), manual, inherited, o.getManualUpdatedBy(), o.getManualUpdatedAt());
    }
}
