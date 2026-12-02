package com.academy.foodordering.application.simulation;

import com.academy.foodordering.domain.OrderId;
import com.academy.foodordering.domain.PaymentAttemptId;
import com.academy.foodordering.domain.PaymentAttemptLifecycle;
import com.academy.foodordering.domain.PreparationGuardProbe;
import com.academy.foodordering.domain.RestaurantDecisionLifecycle;
import com.academy.foodordering.domain.RestaurantId;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.academy.foodordering.application.simulation.LocalCompositionInvariants.Violation.*;
import static com.academy.foodordering.application.simulation.LocalCompositionSimulation.*;

/** Pure counterexamples: these are classroom assumptions, never bank/merchant facts. */
class LocalCompositionInvariantsTest {
    private static final OrderId ORDER=OrderId.newId();
    private static final RestaurantId MERCHANT=new RestaurantId("cedar-kitchen");
    private static final PaymentAttemptId ATTEMPT=PaymentAttemptId.newId();
    private static final TeachingPolicy POLICY=new TeachingPolicy(
        PaymentSequence.EITHER_FOR_EXPERIMENT,CancellationWindow.BEFORE_PREPARATION,true,false);

    private Snapshot state(RestaurantDecisionLifecycle.State merchant,
                           PaymentAttemptLifecycle.State payment,
                           PreparationGuardProbe.Stage preparation,Journey journey) {
        return new Snapshot(ORDER,MERCHANT,ATTEMPT,merchant,payment,preparation,journey,POLICY,List.of());
    }
    @Test void coherentActiveAndCompletedClassroomStatesPass() {
        var pending=state(RestaurantDecisionLifecycle.State.PENDING,PaymentAttemptLifecycle.State.NOT_STARTED,
            PreparationGuardProbe.Stage.NOT_STARTED,Journey.ACTIVE);
        var complete=state(RestaurantDecisionLifecycle.State.ACCEPTED,PaymentAttemptLifecycle.State.CAPTURED,
            PreparationGuardProbe.Stage.READY,Journey.COMPLETED_SIMULATED);
        assertEquals(List.of(),LocalCompositionInvariants.inspect(pending));
        assertDoesNotThrow(()->LocalCompositionInvariants.requireConsistent(complete));
    }
    @Test void preparationCannotBeRepresentedAsStartedWithoutSimulatedMerchantAcceptance() {
        var invalid=state(RestaurantDecisionLifecycle.State.PENDING,PaymentAttemptLifecycle.State.NOT_STARTED,
            PreparationGuardProbe.Stage.PREPARING,Journey.ACTIVE);
        assertTrue(LocalCompositionInvariants.inspect(invalid).contains(PREPARATION_REQUIRES_SIMULATED_ACCEPTANCE));
        assertThrows(IllegalStateException.class,()->LocalCompositionInvariants.requireConsistent(invalid));
    }
    @Test void completionRequiresThreeSeparateTeachingMilestones() {
        var missingPayment=state(RestaurantDecisionLifecycle.State.ACCEPTED,PaymentAttemptLifecycle.State.SUBMITTED_UNKNOWN,
            PreparationGuardProbe.Stage.READY,Journey.COMPLETED_SIMULATED);
        assertTrue(LocalCompositionInvariants.inspect(missingPayment).contains(COMPLETION_REQUIRES_ACCEPTED_CAPTURED_READY));
        var missingPrep=state(RestaurantDecisionLifecycle.State.ACCEPTED,PaymentAttemptLifecycle.State.CAPTURED,
            PreparationGuardProbe.Stage.NOT_STARTED,Journey.COMPLETED_SIMULATED);
        assertTrue(LocalCompositionInvariants.inspect(missingPrep).contains(COMPLETION_REQUIRES_ACCEPTED_CAPTURED_READY));
    }
    @Test void refundCannotBeAttributedToAnActiveAcceptedUncancelledScenario() {
        var invalid=state(RestaurantDecisionLifecycle.State.ACCEPTED,PaymentAttemptLifecycle.State.REFUND_PENDING,
            PreparationGuardProbe.Stage.NOT_STARTED,Journey.ACTIVE);
        assertTrue(LocalCompositionInvariants.inspect(invalid).contains(REFUND_REQUIRES_SIMULATED_REJECTION_OR_CANCELLATION));
        var acceptedAndCancelled=state(RestaurantDecisionLifecycle.State.ACCEPTED,PaymentAttemptLifecycle.State.REFUNDED,
            PreparationGuardProbe.Stage.NOT_STARTED,Journey.CANCELLED_SIMULATED);
        assertEquals(List.of(),LocalCompositionInvariants.inspect(acceptedAndCancelled));
    }
    @Test void localSimulatedObservationOrdinalsMustBeContiguous() {
        var valid=state(RestaurantDecisionLifecycle.State.PENDING,PaymentAttemptLifecycle.State.NOT_STARTED,
            PreparationGuardProbe.Stage.NOT_STARTED,Journey.ACTIVE);
        var malformed=new Snapshot(valid.orderId(),valid.restaurantId(),valid.attemptId(),valid.merchant(),valid.payment(),
            valid.preparation(),valid.journey(),valid.policy(),List.of(
                new AssumedFact(2,"SimulatedOutOfSequence","CLASSROOM_ASSUMPTION_NOT_EXTERNAL_FACT")));
        assertEquals(List.of(HISTORY_ORDINAL_NOT_CONTIGUOUS),LocalCompositionInvariants.inspect(malformed));
    }
}
