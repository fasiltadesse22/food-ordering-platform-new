package com.academy.foodordering.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A second, pure consistency boundary for an already-constructed UC-001 intake.
 *
 * This is NOT HTTP Bean Validation and not a DB CHECK/UNIQUE constraint.
 * It checks the quoted snapshot before the application attempts the local save.
 * It cannot verify a real merchant's prices, stock, customer authorization or
 * financial policies. No commercial rule beyond existing UC-001 limits is added.
 */
public final class OrderIntakeInvariants {
    private OrderIntakeInvariants() {}

    public enum Violation {
        EMPTY_OR_OVERSIZED_BASKET,
        NULL_LINE,
        BLANK_ITEM_IDENTITY,
        INVALID_QUANTITY,
        NEGATIVE_UNIT_PRICE,
        ARITHMETIC_OVERFLOW,
        LINE_TOTAL_MISMATCH,
        DUPLICATE_ITEM_CODE,
        QUOTED_TOTAL_MISMATCH
    }

    /** A pure result that identifies every discovered violation without modifying the Order. */
    public record Assessment(List<Violation> violations) {
        public Assessment {
            Objects.requireNonNull(violations, "violations");
            violations = List.copyOf(violations);
        }
        public boolean valid() { return violations.isEmpty(); }
    }

    public static Assessment inspect(Order order) {
        Objects.requireNonNull(order, "order");
        var problems = new ArrayList<Violation>();
        var lines = order.lines();
        if (lines.isEmpty() || lines.size() > 20)
            problems.add(Violation.EMPTY_OR_OVERSIZED_BASKET);

        Set<String> seen = new HashSet<>();
        long computed = 0L;
        boolean arithmeticValid = true;
        for (var line : lines) {
            if (line == null) {
                problems.add(Violation.NULL_LINE);
                continue;
            }
            if (line.menuItemCode() == null || line.menuItemCode().isBlank()
                    || line.name() == null || line.name().isBlank())
                problems.add(Violation.BLANK_ITEM_IDENTITY);
            if (line.quantity() < 1 || line.quantity() > 20)
                problems.add(Violation.INVALID_QUANTITY);
            if (line.unitPriceCents() < 0)
                problems.add(Violation.NEGATIVE_UNIT_PRICE);
            if (line.menuItemCode() != null && !seen.add(line.menuItemCode()))
                problems.add(Violation.DUPLICATE_ITEM_CODE);

            // Keep all math in integer cents and make overflow a visible violation.
            try {
                long expectedLine = Math.multiplyExact(line.unitPriceCents(), line.quantity());
                if (expectedLine != line.lineTotalCents())
                    problems.add(Violation.LINE_TOTAL_MISMATCH);
                computed = Math.addExact(computed, expectedLine);
            } catch (ArithmeticException ex) {
                arithmeticValid = false;
                problems.add(Violation.ARITHMETIC_OVERFLOW);
            }
        }
        if (arithmeticValid && (computed != order.quotedTotalCents() || computed < 0))
            problems.add(Violation.QUOTED_TOTAL_MISMATCH);
        return new Assessment(problems);
    }

    /**
     * Fail closed before the application write, rather than fabricating a
     * business rejection for an internal impossible quotation. This does NOT
     * protect direct repository writes or concurrent updates in another process.
     */
    public static void requireRecordable(Order order) {
        var assessment = inspect(order);
        if (!assessment.valid())
            throw new IllegalStateException("UC-001 intake invariant violated: " + assessment.violations());
    }
}
