# Lesson 1.1.12 — Historical Java Local Command Replay Checkpoint

**Status:** Type A Java implementation **merged and verified**; independent documentation-finalization CI required. **Scope:** Enterprise Distributed Systems Architecture / Master Roadmap V1 / Cluster 1.1 / Chapter 3 / Part 1.1.12. Blueprint question: *Why can a command be received twice and what should remain unchanged?*

## Source-of-truth baselines and immutable merge

| Event | Exact source | Evidence |
|---|---|---|
| Starting Academy main | \`8b9e55dbc79e2eea3e083d7c463d7610fa5da910\` | [108 Vitest CI](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/actions/runs/46890886510) and [71 desktop Chromium](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/actions/runs/46890886688), both success |
| Starting Java main | \`c24e9ac3599ef73d6039c7b3f4fc8b2b27d2d036\` | [89 JUnit + live HTTP baseline](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46888931233) success |
| [Java implementation PR #13](https://github.com/fasiltadesse22/food-ordering-platform-new/pull/13) | Feature SHA \`979565ae6b3eb4ba52313d90b9e6c1af64661022\`; squash merge **\`7079ee86dbf1498ad8ea1125d70f2e91b4acb9ba\`** | Feature [run 47176168016](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/47176168016) and exact [main post-merge run 47176510368](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/47176510368) both SUCCESS |

**Execution classification:** A, local Java evolution plus separate React/TypeScript textbook. No production policy approval, new HTTP endpoint, database or external integration. ADR 0001 (bounded intake) and ADR 0002 (no premature service split) remain accepted.

## Concrete implementation and constraints

The new \`src/main/java/com/academy/foodordering/application/simulation/LocalCommandReplayService.java\` is an **opt-in one-JVM classroom reception wrapper** around the pre-existing separate \`LocalCompositionSimulation\`. It does not modify the canonical \`Order\` aggregate, the real \`PlaceOrderService\` or \`OrderController\`.

Within one running JVM, the receipt key (\`OrderId\`, caller-supplied classroom scope, command ID) and exact immutable \`Command\` structural equality produce:
- **First(Applied/Rejected):** first known local teaching decision is stored with its complete original outcome.
- **Replayed(original):** same scoped key + equal Command receives the original local result, without rerunning the session decision or emitting another simulated fact.
- **Conflicted(REPLAY_KEY_PAYLOAD_CONFLICT):** same scoped key + different Command is rejected without new local decision.
- **ResponseLost(LOCAL_RESPONSE_LOST_OUTCOME_UNKNOWN_TO_CALLER):** deliberate simulation drops the caller reply after storing its local decision. A matching retry later obtains the original outcome; the initial caller is not told whether success or rejection occurred.

The ledger uses \`ConcurrentHashMap.compute\` for same-key atomic reception within one JVM. The underlying session uses \`compute\` for same-OrderId local state transitions and still enforces previously frozen lifecycle guards and invariants. No distributed transaction, durable receipt, real provider command or trusted authentication is added. \`callerScope\` is deliberately **untrusted text**, not a tenant/security identity.

The real HTTP path remains unchanged: repeated valid \`POST /api/orders\` can produce **distinct OrderIds** and both return 201 for volatile intake. X-Request-ID remains correlation, not an idempotency key. A bank capture, merchant acceptance, kitchen action or real refund remains entirely unimplemented. **POL-01–POL-10**, especially real operation identity/retention POL-08, remain unresolved.

[Full engineering contract](../docs/engineering/LESSON_1_1_12_LOCAL_COMMAND_REPLAY_CONTRACT.md) specifies the mechanism, five command-family distinctions, approved/unapproved owner boundaries, fault model and deferred production design.

## Executed normal, negative, reset and concurrency evidence

Exact implementation post-merge [Java CI 47176510368](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/47176510368) reports **102 JUnit tests, 0 failures, 0 errors, 0 skipped** (13 new Spring integration tests), Maven BUILD SUCCESS, existing governance and packaged HTTP smoke: real intake 201, unavailable item 422 and menu GET. Earlier 89 JUnit tests remain passing.

**New tests** in \`application/simulation/LocalCommandReplayServiceTest.java\` exercise all 13:
1. First applied command then exact-key replay of the identical original object and no second fact.
2. Same key/different action conflict, no extra decision/fact.
3. Same key/different deterministic provider preset conflict; a *new* observation key can resolve simulated UNKNOWN for the *same* PaymentAttemptId.
4. Response lost **after local decision** and replay of its original result.
5. Initial **rejection** with lost caller reply, later replay as Rejected.
6. Distinct command IDs are new commands evaluated by guard, not one intent by assumption.
7. Same command ID under different untrusted callerScope is independent.
8. Same key text under distinct OrderIds is independent.
9. Simulated merchant accept replay does not emit another fact.
10. Simulated refund request/observation replays without another assumed fact; different refund key gets lifecycle rejection.
11. Null/malformed scoped keys, missing session and no false stored receipt.
12. A **fresh wrapper instance** lacks old local receipt memory even while original teaching session survives; subsequent same-key command is newly evaluated and state-rejected. This is **not a JVM restart**.
13. Ten concurrent same-key callers in one JVM: exactly one First, nine Replayed, one simulated fact.

**Existing negative evidence preserved:** \`PlaceOrderDecisionTest.retryAfterLostResponseStillCreatesTwoDistinctIntakes\` verifies the real POST path remains non-idempotent. \`PlaceOrderDecisionTest.unknownStorageEffectDoesNotBecomeBusinessRejectionOrSuccessFact\` models local write-then-throw uncertainty. One-JVM key-level atomicity does not imply shared idempotency across processes or storage after restart.

## Non-guarantees and next dependencies

Not proven or implemented: production idempotent HTTP order intake; authenticated caller key ownership; canonical payload fingerprint; operation key expiry or cleanup; durable command/outcome table; SQL uniqueness/transactions; multi-JVM dedup; crash/restart recovery; real merchant, payment, provider callback, refund or delivery; provider capture/refund exactly-once; cross-system consistency. The deliberate local lost-reply model is **not a real provider/network fault**, and constructing a new wrapper is **not a full application restart**. No refund/cancellation policy was approved.

For a future production contract, first approve POL-08 intent identity and retention semantics with actual business authority; then identify every source-owned effect, commit boundary and failure model. Experiment with real durable DB transactions and provider operation IDs before claiming end-to-end retry safety. **Do not begin Part 1.1.13 in this checkpoint.**

**Immutable Java implementation freeze:** \`7079ee86dbf1498ad8ea1125d70f2e91b4acb9ba\`, [exact successful 102-test/HTTP run](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/47176510368). Documentary finalization SHA and its final CI must be verified separately.
