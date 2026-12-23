package com.factory.collab.ppw;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One ledger row = one customer order line. ERP fields are only written by the sync. */
@Entity
@Table(name = "ppw_order")
@DynamicUpdate // so a sync and an edit of the same row do not overwrite each other's columns
@Getter
@Setter
@NoArgsConstructor
public class PpwOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String sourceKey;
    private String orderNo;
    private LocalDate orderDate;
    private String customer;
    private String customerItem;
    private String productCode;
    private String description;
    private String salesperson;
    private BigDecimal quantity;
    private LocalDate dueDate;
    private BigDecimal producedQty = BigDecimal.ZERO;
    private boolean hasWorkOrder;
    private boolean active = true;
    private LocalDate erpPackagingDocs;
    private LocalDate erpBareLampBom;

    // Manual columns. Null means "use the calculated value".
    private BigDecimal cycleTime;
    private BigDecimal conversionFactor;
    private BigDecimal standardOutput;
    private BigDecimal estimatedHours;
    private Instant cycleUpdatedAt;
    private Instant manualUpdatedAt;
    private String manualUpdatedBy;

    // Planning columns of the workbook, free text. See PpwDtos.TextField.
    private String lineGroup;
    private String processingCycle;
    private String salesPlan;
    private String prePlan;
    private String kittingRequired;
    private String kittingPromised;
    private String notes;
    private String followUp1;
    private String followUp2;
    private String followUp3;
    private String testHistory;
    private String drawings;
    private String packagingDocs;
    private String packagingPurchase;
    private String bareLampBom;
    private String bareLampPurchase;
    private String specialReminder;
}
