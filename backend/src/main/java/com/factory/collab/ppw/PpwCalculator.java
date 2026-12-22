package com.factory.collab.ppw;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The formulas of the PMC workbook. Each result can be replaced by a manual value. */
public final class PpwCalculator {
    /** The standard product (FL17) takes 13 seconds, so its conversion factor is 1. */
    private static final BigDecimal STANDARD_CYCLE = BigDecimal.valueOf(13);
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);
    /** 10% allowance used by the daily schedule: cycle × quantity / 3600 × 1.1. */
    private static final BigDecimal ALLOWANCE = new BigDecimal("1.1");
    private static final int SCALE = 4;

    private PpwCalculator() {}

    public record Values(BigDecimal conversionFactor, BigDecimal standardOutput, BigDecimal estimatedHours) {}

    public static Values calculate(BigDecimal quantity, BigDecimal cycle, BigDecimal manualFactor,
                                   BigDecimal manualOutput, BigDecimal manualHours) {
        BigDecimal output = manualOutput;
        if (output == null && manualFactor != null) {
            output = quantity.multiply(manualFactor).setScale(SCALE, RoundingMode.HALF_UP);
        } else if (output == null && cycle != null) {
            // From the cycle time, not the rounded factor, so large orders match the workbook.
            output = quantity.multiply(cycle).divide(STANDARD_CYCLE, SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal factor = manualFactor != null || cycle == null ? manualFactor
                : cycle.divide(STANDARD_CYCLE, SCALE, RoundingMode.HALF_UP);
        BigDecimal hours = manualHours != null || cycle == null ? manualHours
                : cycle.multiply(quantity).multiply(ALLOWANCE).divide(SECONDS_PER_HOUR, SCALE, RoundingMode.HALF_UP);
        return new Values(factor, output, hours);
    }
}
