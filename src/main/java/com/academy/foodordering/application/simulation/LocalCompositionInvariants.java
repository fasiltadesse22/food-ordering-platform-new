package com.academy.foodordering.application.simulation;

import com.academy.foodordering.domain.PaymentAttemptLifecycle;
import com.academy.foodordering.domain.PreparationGuardProbe;
import com.academy.foodordering.domain.RestaurantDecisionLifecycle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Cross-state invariants for ONE JVM-local classroom session only.
 *
 * This is neither the canonical Order aggregate nor a transaction spanning a
 * restaurant, provider or kitchen. All POL decisions remain unapproved.
 */
public final class LocalCompositionInvariants {
    private LocalCompositionInvariants() {}

    public enum Violation {
        PREPARATION_REQUIRES_SIMULATED_ACCEPTANCE,
        COMPLETION_REQUIRES_ACCEPTED_CAPTURED_READY,
        REFUND_REQUIRES_SIMULATED_REJECTION_OR_CANCELLATION,
        HISTORY_ORDINAL_NOT_CONTIGUOUS
    }

    public static List<Violation> inspect(LocalCompositionSimulation.Snapshot s) {
        Objects.requireNonNull(s, "snapshot");
        var failures = new ArrayList<Violation>();
        if (s.preparation() != PreparationGuardProbe.Stage.NOT_STARTED
                && s.merchant() != RestaurantDecisionLifecycle.State.ACCEPTED)
            failures.add(Violation.PREPARATION_REQUIRES_SIMULATED_ACCEPTANCE);
        if (s.journey() == LocalCompositionSimulation.Journey.COMPLETED_SIMULATED
                && (s.merchant() != RestaurantDecisionLifecycle.State.ACCEPTED
                    || s.payment() != PaymentAttemptLifecycle.State.CAPTURED
                    || s.preparation() != PreparationGuardProbe.Stage.READY))
            failures.add(Violation.COMPLETION_REQUIRES_ACCEPTED_CAPTURED_READY);
        if ((s.payment() == PaymentAttemptLifecycle.State.REFUND_PENDING
                    || s.payment() == PaymentAttemptLifecycle.State.REFUNDED)
                && s.merchant() != RestaurantDecisionLifecycle.State.REJECTED
                && s.journey() != LocalCompositionSimulation.Journey.CANCELLED_SIMULATED)
            failures.add(Violation.REFUND_REQUIRES_SIMULATED_REJECTION_OR_CANCELLATION);
        for (int i = 0; i < s.history().size(); i++) {
            if (s.history().get(i).ordinal() != i + 1) {
                failures.add(Violation.HISTORY_ORDINAL_NOT_CONTIGUOUS);
                break;
            }
        }
        return List.copyOf(failures);
    }

    /** Called before committing a new session snapshot under one map key. */
    public static void requireConsistent(LocalCompositionSimulation.Snapshot s) {
        var failures = inspect(s);
        if (!failures.isEmpty())
            throw new IllegalStateException("Invalid classroom composition: " + failures);
    }
}
