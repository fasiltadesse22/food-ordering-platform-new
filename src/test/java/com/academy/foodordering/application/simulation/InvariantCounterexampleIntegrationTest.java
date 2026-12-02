package com.academy.foodordering.application.simulation;

import com.academy.foodordering.application.PlaceOrderCommand;
import com.academy.foodordering.application.PlaceOrderService;
import com.academy.foodordering.domain.OrderId;
import com.academy.foodordering.domain.PaymentAttemptLifecycle;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static com.academy.foodordering.application.simulation.LocalCompositionSimulation.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Executable Spring counterexamples across request shape, transition legality,
 * immutable rejected snapshots, and local one-JVM state. NOT external facts.
 */
@SpringBootTest
class InvariantCounterexampleIntegrationTest {
    @Autowired PlaceOrderService intake;
    @Autowired LocalCompositionSimulation sessions;
    private static final TeachingPolicy TEACHING=new TeachingPolicy(
        PaymentSequence.EITHER_FOR_EXPERIMENT,CancellationWindow.BEFORE_PREPARATION,true,false);

    private OrderId order() {
        var real=intake.place(new PlaceOrderCommand(UUID.randomUUID(),"cedar-kitchen",
            List.of(new PlaceOrderCommand.LineRequest("lentil-bowl",1))));
        assertEquals("PENDING",real.restaurantDecision());
        assertEquals("NOT_STARTED",real.paymentStatus());
        return real.orderIdentity();
    }
    private static Applied applied(Outcome x) {return assertInstanceOf(Applied.class,x);}
    private static Rejected rejected(Outcome x) {return assertInstanceOf(Rejected.class,x);}

    @Test void wellFormedPaymentCommandAfterCancellationFailsBusinessInvariantNotInputShape() {
        var id=order();
        sessions.begin(id,TEACHING);
        var request=applied(sessions.advance(id,Command.of(Action.REQUEST_CANCELLATION,Actor.CUSTOMER)));
        var before=request.next();
        var result=rejected(sessions.advance(id,Command.of(Action.SUBMIT_PAYMENT,Actor.CUSTOMER)));
        assertEquals("CANCEL_RACE",result.code());
        assertSame(before,result.unchanged());
        assertSame(before,sessions.inspect(id));
        assertEquals(PaymentAttemptLifecycle.State.NOT_STARTED,before.payment());
        assertEquals(1,before.history().size());
        assertEquals(0,LocalCompositionInvariants.inspect(before).size());
    }
    @Test void repeatedValidCancellationRequestCannotCreateSecondLocalTransitionOrFact() {
        var id=order();
        sessions.begin(id,TEACHING);
        var original=applied(sessions.advance(id,Command.of(Action.REQUEST_CANCELLATION,Actor.CUSTOMER))).next();
        var repeated=rejected(sessions.advance(id,Command.of(Action.REQUEST_CANCELLATION,Actor.CUSTOMER)));
        assertEquals("CANCELLATION_STATE",repeated.code());
        assertSame(original,repeated.unchanged());
        assertSame(original,sessions.inspect(id));
        assertEquals(1,original.history().size());
    }
    @Test void refundCannotFollowUnknownCaptureWithoutSimulatedCaptureEvidence() {
        var id=order();
        sessions.begin(id,TEACHING);
        applied(sessions.advance(id,Command.of(Action.SUBMIT_PAYMENT,Actor.CUSTOMER)));
        applied(sessions.advance(id,Command.provider(Action.OBSERVE_CAPTURE,SimulatedPaymentPort.Preset.RESPONSE_LOST)));
        applied(sessions.advance(id,Command.assumed(Action.MERCHANT_REJECT,Actor.MERCHANT_OPERATOR)));
        var before=sessions.inspect(id);
        var result=rejected(sessions.advance(id,Command.assumed(Action.REQUEST_REFUND,Actor.PLATFORM)));
        assertEquals("PAYMENT_STATE",result.code());
        assertSame(before,result.unchanged());
        assertEquals(PaymentAttemptLifecycle.State.SUBMITTED_UNKNOWN,before.payment());
        assertEquals(3,before.history().size());
        assertEquals(List.of(),LocalCompositionInvariants.inspect(before));
    }
}
