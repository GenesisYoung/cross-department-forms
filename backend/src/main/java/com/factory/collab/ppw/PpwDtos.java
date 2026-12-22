package com.factory.collab.ppw;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PpwDtos {
    private PpwDtos() {}

    /** The four columns the ERP does not have. */
    public enum ManualField { cycleTime, conversionFactor, standardOutput, estimatedHours }

    /** A null value clears the manual entry, so the calculated value applies again. */
    public record EditRequest(@NotNull ManualField field, BigDecimal value) {}

    /**
     * @param manual         columns holding a value typed for this row; the others are calculated
     * @param cycleInherited cycle time comes from the latest entry for the same product on another order
     */
    public record Row(Long id, String orderNo, LocalDate orderDate, String customer, String customerItem,
                      String productCode, String description, String salesperson, BigDecimal quantity,
                      LocalDate dueDate, BigDecimal producedQty, boolean hasWorkOrder,
                      BigDecimal cycleTime, BigDecimal conversionFactor, BigDecimal standardOutput,
                      BigDecimal estimatedHours, List<ManualField> manual, boolean cycleInherited,
                      String updatedBy, Instant updatedAt) {}

    public record Ledger(boolean syncEnabled, boolean canEdit, Instant lastSuccessAt, Instant lastAttemptAt,
                         String syncError, List<Row> rows) {}

    /** One line as read from the old ERP. */
    public record ErpLine(String sourceKey, String orderNo, LocalDate orderDate, String customer, String customerItem,
                          String productCode, String description, String salesperson, BigDecimal quantity,
                          LocalDate dueDate, BigDecimal producedQty, boolean hasWorkOrder,
                          int openWorkOrders) {
        /**
         * Only production counts; packaging is not tracked. Finished means the ordered quantity was produced, or
         * something was produced and no production order is still running: a production order may be smaller than the
         * order line, or be closed early. If all were closed with nothing produced, the line stays unfinished.
         */
        public boolean productionFinished() {
            return producedQty.compareTo(quantity) >= 0
                    || (hasWorkOrder && openWorkOrders == 0 && producedQty.signum() > 0);
        }
    }
}
