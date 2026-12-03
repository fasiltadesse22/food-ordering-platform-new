package com.academy.foodordering.application.simulation;

import com.academy.foodordering.domain.OrderId;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;

/**
 * An opt-in, single-JVM classroom command reception ledger. This is NOT
 * idempotent POST /api/orders or a real merchant/payment/refund command API.
 *
 * A key's scope is a caller-supplied TEACHING label, not authenticated identity.
 * The stored result is volatile: a restart loses receipts and all sessions.
 * No TTL, payload canonicalization, tenant identity or commercial POL-08
 * decision is implied by this learning mechanism.
 */
@Service
public final class LocalCommandReplayService {
    public record Key(OrderId orderId, String callerScope, String commandId) {
        public Key {
            Objects.requireNonNull(orderId, "orderId");
            if (callerScope == null || callerScope.isBlank() || callerScope.length() > 128)
                throw new IllegalArgumentException("A nonblank classroom caller scope (<=128) is required");
            if (commandId == null || commandId.isBlank() || commandId.length() > 128)
                throw new IllegalArgumentException("A nonblank classroom command ID (<=128) is required");
        }
    }

    /** Models the transport result AFTER the local decision, never a provider response. */
    public enum ReplyDelivery { DELIVER, LOSE_AFTER_LOCAL_DECISION }

    public sealed interface Reception permits First, Replayed, Conflicted, ResponseLost {}

    /** New key; the actual local teaching decision was returned to the caller. */
    public record First(LocalCompositionSimulation.Outcome outcome) implements Reception {
        public First { Objects.requireNonNull(outcome); }
    }
    /** Identical scoped command key AND identical full command: return the cached decision. */
    public record Replayed(LocalCompositionSimulation.Outcome original) implements Reception {
        public Replayed { Objects.requireNonNull(original); }
    }
    /** Same scoped key but different command payload; do not execute either new effect. */
    public record Conflicted(String code) implements Reception {
        public Conflicted {
            if (!"REPLAY_KEY_PAYLOAD_CONFLICT".equals(code))
                throw new IllegalArgumentException("Invalid conflict classification");
        }
    }
    /**
     * The caller did not observe an outcome. The local ledger DID record it.
     * Deliberately contains no success/failure result; a later retry can replay.
     */
    public record ResponseLost(String code) implements Reception {
        public ResponseLost {
            if (!"LOCAL_RESPONSE_LOST_OUTCOME_UNKNOWN_TO_CALLER".equals(code))
                throw new IllegalArgumentException("Invalid lost-response classification");
        }
    }

    private record Stored(LocalCompositionSimulation.Command command,
                          LocalCompositionSimulation.Outcome original) {
        private Stored {
            Objects.requireNonNull(command);
            Objects.requireNonNull(original);
        }
    }

    private final LocalCompositionSimulation scenarios;
    private final ConcurrentHashMap<Key, Stored> receipts = new ConcurrentHashMap<>();

    public LocalCommandReplayService(LocalCompositionSimulation scenarios) {
        this.scenarios = Objects.requireNonNull(scenarios, "scenarios");
    }

    /**
     * Same-key compute makes lookup, payload comparison and first local
     * decision atomic within ONE JVM. The nested scenario.advance also
     * serializes the same OrderId teaching session in THIS JVM. There is no
     * atomic commit spanning two JVMs, a process crash, a real provider, or
     * any durable store. If advance throws, this map does not claim success.
     */
    public Reception submit(Key key, LocalCompositionSimulation.Command command, ReplyDelivery delivery) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(delivery, "delivery");
        var answer = new AtomicReference<Reception>();
        receipts.compute(key, (k, previous) -> {
            if (previous != null) {
                answer.set(previous.command().equals(command)
                        ? new Replayed(previous.original())
                        : new Conflicted("REPLAY_KEY_PAYLOAD_CONFLICT"));
                return previous;
            }
            var outcome = scenarios.advance(k.orderId(), command);
            answer.set(delivery == ReplyDelivery.LOSE_AFTER_LOCAL_DECISION
                    ? new ResponseLost("LOCAL_RESPONSE_LOST_OUTCOME_UNKNOWN_TO_CALLER")
                    : new First(outcome));
            return new Stored(command, outcome);
        });
        return answer.get();
    }

    /** Read-only *local* teaching inspection; never an externally trusted receipt. */
    public boolean hasLocalReceipt(Key key) {
        return receipts.containsKey(Objects.requireNonNull(key, "key"));
    }
}
