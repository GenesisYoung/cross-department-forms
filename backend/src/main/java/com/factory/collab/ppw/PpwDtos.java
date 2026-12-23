package com.factory.collab.ppw;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class PpwDtos {
    private PpwDtos() {}

    /** Numbers the ERP does not have; calculated where nothing is typed in. */
    public enum ManualField { cycleTime, conversionFactor, standardOutput, estimatedHours }

    /** A null value clears the manual entry, so the calculated value applies again. */
    public record EditRequest(@NotNull ManualField field, BigDecimal value) {}

    /** Planning columns the ERP does not have: free text, because the workbook mixes dates and remarks in them. */
    public enum TextField {
        lineGroup(PpwOrder::getLineGroup, PpwOrder::setLineGroup),
        processingCycle(PpwOrder::getProcessingCycle, PpwOrder::setProcessingCycle),
        salesPlan(PpwOrder::getSalesPlan, PpwOrder::setSalesPlan),
        prePlan(PpwOrder::getPrePlan, PpwOrder::setPrePlan),
        kittingRequired(PpwOrder::getKittingRequired, PpwOrder::setKittingRequired),
        kittingPromised(PpwOrder::getKittingPromised, PpwOrder::setKittingPromised),
        notes(PpwOrder::getNotes, PpwOrder::setNotes),
        followUp1(PpwOrder::getFollowUp1, PpwOrder::setFollowUp1),
        followUp2(PpwOrder::getFollowUp2, PpwOrder::setFollowUp2),
        followUp3(PpwOrder::getFollowUp3, PpwOrder::setFollowUp3),
        testHistory(PpwOrder::getTestHistory, PpwOrder::setTestHistory),
        drawings(PpwOrder::getDrawings, PpwOrder::setDrawings),
        packagingDocs(PpwOrder::getPackagingDocs, PpwOrder::setPackagingDocs),
        packagingPurchase(PpwOrder::getPackagingPurchase, PpwOrder::setPackagingPurchase),
        bareLampBom(PpwOrder::getBareLampBom, PpwOrder::setBareLampBom),
        bareLampPurchase(PpwOrder::getBareLampPurchase, PpwOrder::setBareLampPurchase),
        specialReminder(PpwOrder::getSpecialReminder, PpwOrder::setSpecialReminder);

        final Function<PpwOrder, String> get;
        final BiConsumer<PpwOrder, String> set;

        TextField(Function<PpwOrder, String> get, BiConsumer<PpwOrder, String> set) {
            this.get = get;
            this.set = set;
        }
    }

    /** A null or blank value empties the cell. */
    public record TextEditRequest(@NotNull TextField field, String value) {}

    /**
     * @param manual         columns holding a value typed for this row; the others are calculated
     * @param texts          the planning columns that are filled in; the sales plan falls back to the order number, and
     *                       the packaging docs and bare lamp BOM to their ERP order-entry dates
     * @param cycleInherited cycle time comes from the latest entry for the same product on another order
     */
    public record Row(Long id, String orderNo, LocalDate orderDate, String customer, String customerItem,
                      String productCode, String description, String salesperson, BigDecimal quantity,
                      LocalDate dueDate, BigDecimal producedQty, boolean hasWorkOrder,
                      BigDecimal cycleTime, BigDecimal conversionFactor, BigDecimal standardOutput,
                      BigDecimal estimatedHours, List<ManualField> manual, boolean cycleInherited,
                      Map<TextField, String> texts,
                      String updatedBy, Instant updatedAt) {}

    public record Ledger(boolean syncEnabled, boolean canEdit, Instant lastSuccessAt, Instant lastAttemptAt,
                         String syncError, List<Row> rows) {}

    /** One line as read from the old ERP. */
    public record ErpLine(String sourceKey, String orderNo, LocalDate orderDate, String customer, String customerItem,
                          String productCode, String description, String salesperson, BigDecimal quantity,
                          LocalDate dueDate, BigDecimal producedQty, boolean hasWorkOrder,
                          int openWorkOrders, LocalDate packagingEntered, LocalDate bareLampEntered) {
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
