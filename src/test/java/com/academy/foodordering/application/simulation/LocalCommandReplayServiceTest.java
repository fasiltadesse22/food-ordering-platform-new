package com.academy.foodordering.application.simulation;

import com.academy.foodordering.application.PlaceOrderCommand;
import com.academy.foodordering.application.PlaceOrderService;
import com.academy.foodordering.domain.OrderId;
import com.academy.foodordering.domain.PaymentAttemptLifecycle;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static com.academy.foodordering.application.simulation.LocalCompositionSimulation.*;
import static com.academy.foodordering.application.simulation.LocalCommandReplayService.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Executes actual Spring in-process teaching services; NO real payments,
 * authenticated commands, HTTP idempotency, durable receipts or remote faults.
 */
@SpringBootTest
class LocalCommandReplayServiceTest {
    @Autowired PlaceOrderService intake;
    @Autowired LocalCompositionSimulation scenarios;
    @Autowired LocalCommandReplayService ledger;
    private static final TeachingPolicy TEACHING = new TeachingPolicy(
            PaymentSequence.EITHER_FOR_EXPERIMENT, CancellationWindow.BEFORE_PREPARATION,
            true, false);

    private OrderId session() {
        var id = intake.place(new PlaceOrderCommand(UUID.randomUUID(), "cedar-kitchen",
                List.of(new PlaceOrderCommand.LineRequest("lentil-bowl", 1)))).orderIdentity();
        scenarios.begin(id, TEACHING);
        return id;
    }
    private static Key key(OrderId order, String suffix) {
        return new Key(order, "CLASSROOM_CUSTOMER_NOT_AUTHENTICATED", suffix);
    }
    private static Command cancel() { return Command.of(Action.REQUEST_CANCELLATION, Actor.CUSTOMER); }
    private static Command accept() { return Command.assumed(Action.MERCHANT_ACCEPT, Actor.MERCHANT_OPERATOR); }
    private static Command payment() { return Command.of(Action.SUBMIT_PAYMENT, Actor.CUSTOMER); }
    private static Command rejectMerchant() { return Command.assumed(Action.MERCHANT_REJECT, Actor.MERCHANT_OPERATOR); }
    private static Command refund() { return Command.assumed(Action.REQUEST_REFUND, Actor.PLATFORM); }
    private static Applied firstApplied(Reception r) {
        return assertInstanceOf(Applied.class, assertInstanceOf(First.class,r).outcome());
    }

    @Test void firstCommandIsAppliedAndSameScopedKeyReplaysExactOriginalWithoutNewFact() {
        var id=session();var k=key(id,"cancel-one");
        var applied=firstApplied(ledger.submit(k,cancel(),ReplyDelivery.DELIVER));
        assertEquals(1,applied.next().history().size());
        assertTrue(ledger.hasLocalReceipt(k));
        var replay=assertInstanceOf(Replayed.class,ledger.submit(k,cancel(),ReplyDelivery.DELIVER));
        assertSame(applied,replay.original());
        assertSame(applied.next(),scenarios.inspect(id));
        assertEquals(1,scenarios.inspect(id).history().size());
    }
    @Test void sameKeyDifferentActionConflictsAndNeverInvokesNewTransition() {
        var id=session();var k=key(id,"first");
        var first=firstApplied(ledger.submit(k,cancel(),ReplyDelivery.DELIVER));
        var conflict=assertInstanceOf(Conflicted.class,
                ledger.submit(k,payment(),ReplyDelivery.DELIVER));
        assertEquals("REPLAY_KEY_PAYLOAD_CONFLICT",conflict.code());
        assertSame(first.next(),scenarios.inspect(id));
        assertEquals(1,scenarios.inspect(id).history().size());
        assertSame(first,assertInstanceOf(Replayed.class,
                ledger.submit(k,cancel(),ReplyDelivery.DELIVER)).original());
    }
    @Test void sameKeyDifferentEvidenceOrProviderPresetIsAPayloadConflict() {
        var id=session();var start=key(id,"submit");
        firstApplied(ledger.submit(start,payment(),ReplyDelivery.DELIVER));
        var observe=key(id,"observe-capture");
        var observed=firstApplied(ledger.submit(observe,
                Command.provider(Action.OBSERVE_CAPTURE, SimulatedPaymentPort.Preset.RESPONSE_LOST),
                ReplyDelivery.DELIVER));
        assertEquals(PaymentAttemptLifecycle.State.SUBMITTED_UNKNOWN,observed.next().payment());
        var conflicting=assertInstanceOf(Conflicted.class,ledger.submit(observe,
                Command.provider(Action.OBSERVE_CAPTURE, SimulatedPaymentPort.Preset.CONFIRMED),
                ReplyDelivery.DELIVER));
        assertEquals("REPLAY_KEY_PAYLOAD_CONFLICT",conflicting.code());
        assertSame(observed.next(),scenarios.inspect(id));
        assertEquals(2,scenarios.inspect(id).history().size());
        // Later source observation is a DIFFERENT teaching command, not a retry of the same one.
        var later=firstApplied(ledger.submit(key(id,"new-observation"),
                Command.provider(Action.OBSERVE_CAPTURE,SimulatedPaymentPort.Preset.CONFIRMED),
                ReplyDelivery.DELIVER));
        assertEquals(PaymentAttemptLifecycle.State.CAPTURED,later.next().payment());
        assertEquals(observed.next().attemptId(),later.next().attemptId());
    }
    @Test void simulatedLostReplyAfterLocalDecisionIsUnknownToCallerButRetryReplays() {
        var id=session();var k=key(id,"lost-reply");
        var lost=assertInstanceOf(ResponseLost.class,
                ledger.submit(k,cancel(),ReplyDelivery.LOSE_AFTER_LOCAL_DECISION));
        assertEquals("LOCAL_RESPONSE_LOST_OUTCOME_UNKNOWN_TO_CALLER",lost.code());
        assertEquals(1,scenarios.inspect(id).history().size());
        var before=scenarios.inspect(id);
        var replay=assertInstanceOf(Replayed.class,ledger.submit(k,cancel(),ReplyDelivery.DELIVER));
        var applied=assertInstanceOf(Applied.class,replay.original());
        assertSame(before,applied.next());
        assertEquals(1,scenarios.inspect(id).history().size());
    }
    @Test void lostReplyToRejectedCommandReplaysOriginalRejectionRatherThanInventingSuccess() {
        var id=session();var k=key(id,"rejected-first");
        var before=scenarios.inspect(id);
        assertInstanceOf(ResponseLost.class,
                ledger.submit(k,Command.assumed(Action.REQUEST_REFUND,Actor.PLATFORM),
                        ReplyDelivery.LOSE_AFTER_LOCAL_DECISION));
        var replay=assertInstanceOf(Replayed.class,
                ledger.submit(k,Command.assumed(Action.REQUEST_REFUND,Actor.PLATFORM),ReplyDelivery.DELIVER));
        var rejection=assertInstanceOf(Rejected.class,replay.original());
        assertEquals("NO_REMEDIATION_CAUSE",rejection.code());
        assertSame(before,rejection.unchanged());
        assertSame(before,scenarios.inspect(id));
    }
    @Test void twoDifferentCommandIdsDoNotBecomeOneLogicalIntentAutomatically() {
        var id=session();
        firstApplied(ledger.submit(key(id,"cancel-A"),cancel(),ReplyDelivery.DELIVER));
        var second=assertInstanceOf(First.class,
                ledger.submit(key(id,"cancel-B"),cancel(),ReplyDelivery.DELIVER));
        assertEquals("CANCELLATION_STATE",assertInstanceOf(Rejected.class,second.outcome()).code());
        assertEquals(1,scenarios.inspect(id).history().size());
        assertTrue(ledger.hasLocalReceipt(key(id,"cancel-B")));
    }
    @Test void identicalCommandIdUnderDifferentCallerScopeIsNotTreatedAsAReplay() {
        var id=session();
        firstApplied(ledger.submit(new Key(id,"teacher-A","cmd-1"),cancel(),ReplyDelivery.DELIVER));
        var second=assertInstanceOf(First.class,
                ledger.submit(new Key(id,"teacher-B","cmd-1"),cancel(),ReplyDelivery.DELIVER));
        assertEquals("CANCELLATION_STATE",assertInstanceOf(Rejected.class,second.outcome()).code());
        assertEquals(1,scenarios.inspect(id).history().size());
        // Caller scope is supplied by the test, NOT authenticated by a real actor.
    }
    @Test void identicalScopedCommandIdForDistinctOrderIdsIsIndependent() {
        var left=session();var right=session();
        firstApplied(ledger.submit(key(left,"shared"),cancel(),ReplyDelivery.DELIVER));
        firstApplied(ledger.submit(key(right,"shared"),cancel(),ReplyDelivery.DELIVER));
        assertEquals(1,scenarios.inspect(left).history().size());
        assertEquals(1,scenarios.inspect(right).history().size());
    }
    @Test void merchantAcceptReplayDoesNotEmitSecondSimulatedMerchantFact() {
        var id=session();var k=key(id,"merchant-accept");
        var command=accept();
        var first=firstApplied(ledger.submit(k,command,ReplyDelivery.DELIVER));
        assertEquals(1,first.next().history().size());
        var again=assertInstanceOf(Replayed.class,ledger.submit(k,command,ReplyDelivery.DELIVER));
        assertSame(first,again.original());
        assertEquals(1,scenarios.inspect(id).history().size());
    }
    @Test void refundRequestAndProviderObservationReplaysDoNotRepeatTeachingEffect() {
        var id=session();
        firstApplied(ledger.submit(key(id,"payment-submit"),payment(),ReplyDelivery.DELIVER));
        firstApplied(ledger.submit(key(id,"capture-observed"),
                Command.provider(Action.OBSERVE_CAPTURE, SimulatedPaymentPort.Preset.CONFIRMED),
                ReplyDelivery.DELIVER));
        firstApplied(ledger.submit(key(id,"reject-merchant"),rejectMerchant(),ReplyDelivery.DELIVER));
        var k=key(id,"refund-request");
        var first=firstApplied(ledger.submit(k,refund(),ReplyDelivery.DELIVER));
        assertEquals(PaymentAttemptLifecycle.State.REFUND_PENDING,first.next().payment());
        assertSame(first,assertInstanceOf(Replayed.class,
                ledger.submit(k,refund(),ReplyDelivery.DELIVER)).original());
        var obs=key(id,"refund-observation");
        firstApplied(ledger.submit(obs,Command.provider(Action.OBSERVE_REFUND,SimulatedPaymentPort.Preset.CONFIRMED),
                ReplyDelivery.DELIVER));
        assertInstanceOf(Replayed.class,ledger.submit(obs,
                Command.provider(Action.OBSERVE_REFUND,SimulatedPaymentPort.Preset.CONFIRMED),ReplyDelivery.DELIVER));
        assertEquals(5,scenarios.inspect(id).history().size());
        assertEquals(PaymentAttemptLifecycle.State.REFUNDED,scenarios.inspect(id).payment());
        var independent=assertInstanceOf(First.class,
                ledger.submit(key(id,"different-refund-request"),refund(),ReplyDelivery.DELIVER));
        assertEquals("PAYMENT_STATE",assertInstanceOf(Rejected.class,independent.outcome()).code());
        assertEquals(5,scenarios.inspect(id).history().size());
    }
    @Test void malformedOrMissingKeyAndUninitializedSessionFailClosed() {
        var id=OrderId.newId();
        assertThrows(NullPointerException.class,()->new Key(null,"teacher","cmd"));
        assertThrows(IllegalArgumentException.class,()->new Key(id," ","cmd"));
        assertThrows(IllegalArgumentException.class,()->new Key(id,"teacher","  "));
        assertThrows(IllegalArgumentException.class,()->new Key(id,"teacher","x".repeat(129)));
        assertThrows(NullPointerException.class,()->ledger.submit(null,cancel(),ReplyDelivery.DELIVER));
        assertThrows(NullPointerException.class,()->ledger.submit(key(id,"no-session"),null,ReplyDelivery.DELIVER));
        assertThrows(IllegalArgumentException.class,()->
                ledger.submit(key(id,"no-session"),cancel(),ReplyDelivery.DELIVER));
        assertFalse(ledger.hasLocalReceipt(key(id,"no-session")));
    }
    @Test void receiptResetViaFreshClassroomWrapperLosesReplayMemoryEvenIfOldSessionSurvives() {
        var id=session();var k=key(id,"before-reset");
        firstApplied(ledger.submit(k,cancel(),ReplyDelivery.DELIVER));
        var newLocalLedger=new LocalCommandReplayService(scenarios);
        assertFalse(newLocalLedger.hasLocalReceipt(k));
        var result=assertInstanceOf(First.class,
                newLocalLedger.submit(k,cancel(),ReplyDelivery.DELIVER));
        assertEquals("CANCELLATION_STATE",assertInstanceOf(Rejected.class,result.outcome()).code());
        assertEquals(1,scenarios.inspect(id).history().size());
        // The same test session survived; actual process restart would also lose volatile Order.
    }
    @Test void concurrentSameScopedKeyExecutesOneFirstDecisionAndReplaysRemainingThreads() throws Exception {
        var id=session();var k=key(id,"racing-command");
        int callers=10;
        var gate=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(callers)) {
            var futures=new java.util.ArrayList<java.util.concurrent.Future<Reception>>();
            for(int i=0;i<callers;i++)futures.add(pool.submit(()->{
                gate.await(5,TimeUnit.SECONDS);
                return ledger.submit(k,cancel(),ReplyDelivery.DELIVER);
            }));
            gate.countDown();
            int first=0,replayed=0;
            for(var f:futures){
                var r=f.get(10,TimeUnit.SECONDS);
                if(r instanceof First)first++;
                else if(r instanceof Replayed)replayed++;
                else fail("Unexpected "+r);
            }
            assertEquals(1,first);
            assertEquals(callers-1,replayed);
            assertEquals(1,scenarios.inspect(id).history().size());
        }
    }
}
