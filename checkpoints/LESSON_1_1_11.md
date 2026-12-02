# Lesson 1.1.11 — Historical Java Invariant Enforcement Checkpoint

**Record status:** Java Type A implementation merged and exact post-merge CI verified; documentation freeze follows through an independent finalization PR.  
**Scope authority:** Master Roadmap V1 / Cluster 1.1 / Chapter 3 / Lesson 1.1.11: invariant vs validation vs database constraint.  
**Engineering authority:** [Invariant enforcement contract](../docs/engineering/LESSON_1_1_11_INVARIANT_ENFORCEMENT_CONTRACT.md), [ADR 0001](../docs/adr/0001-single-deployable-intake.md), [ADR 0002](../docs/adr/0002-in-process-collaboration-no-premature-split.md) and [failure evidence matrix](../docs/verification/FAILURE_EVIDENCE_MATRIX.md).

## Immutable baseline, implementation and source changes

- Starting academy main: 2f748e99596303e0f8bc0a08ccd311aa72813aa1, baseline academy 99/99 Vitest and 65/65 desktop Chromium.
- Starting Java main: 7179bc45432c1134db5072dc0058a597c1e66d05, baseline 72/72 JUnit and HTTP smoke.
- [Java implementation PR #11](https://github.com/fasiltadesse22/food-ordering-platform-new/pull/11), feature tip 3fb0a983cf5d9ca3eb8eec595d0c1f35d0f5356a, squash merged to **ccd59f7806e7d4c14dedd05c652d6dadad57c173**.
- Feature [CI 46887258352](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46887258352) and exact implementation-merge [post-merge CI 46887542352](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46887542352) **both SUCCESS**, testing this exact implementation at its corresponding revision.
- One existing Java deployable, unchanged UC-001 HTTP contract, synthetic catalog, volatile create-only intake, source identity model and separate opt-in classroom composition.

Changed source:
- domain/OrderIntakeInvariants.java: pure field-relation and whole-quote invariant, valid quantity/item identity/distinct items, nonnegative unit cents, checked line multiplication and aggregate addition, explicit failure codes.
- application/PlaceOrderService.java: invokes the invariant on the final constructed Order immediately **before** its local repository save; an internal broken quote fails closed rather than being mislabeled a customer business 422.
- application/simulation/LocalCompositionInvariants.java: pure classroom combined-state checks for simulated merchant acceptance before preparation, completed journey requirements, refund cause and contiguous local history ordinals.
- application/simulation/LocalCompositionSimulation.java: rechecks the initial teaching snapshot and each Applied proposed snapshot **before** one-key JVM compute commit, preserving rejected-snapshot no-op guarantees.
- Test classes domain/OrderIntakeInvariantsTest, application/simulation/LocalCompositionInvariantsTest and application/simulation/InvariantCounterexampleIntegrationTest; engineering contract, current-state, README and failure-evidence matrix updated.

## Actual positive, negative and concurrency evidence

[Post-merge CI 46887542352](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46887542352) ran on Ubuntu / Temurin Java 21:
- Python governance fixture suite: passed; canonical repository/link/import validation: passed.
- Maven verify: **89 tests run, 0 failed, 0 errors, 0 skipped**, BUILD SUCCESS. Previously 72; **17 new tests** consist of nine intake-invariant tests, five pure composition-invariant tests and three Spring composition counterexample tests. No pre-existing tests were weakened.
- Runnable jar packaging: success. Live HTTP smoke: real local POST intake **201** with PENDING merchant/NOT_STARTED payment and quotedTotalCents 2500; unavailable item POST **422**; menu GET: success.
- Pure negative cases: 2×1250 ≠ 2400 line amount, incorrect whole quote total, duplicate item code, zero/oversized quantity, negative unit price, blank identity, empty/oversized basket, multiplication/addition overflow. All correctly identified under pure recordable-intake invariant.
- **Critical bypass negative:** direct repository save of a malformed Order still succeeds, proving the new guard is **application-path enforcement**, NOT a store-wide/database constraint.
- Cross-state pure negative cases: preparation before simulated acceptance, completion missing simulated capture or preparation, refund without rejection/cancellation, misnumbered local history.
- Actual Spring teaching counterexamples: well-formed payment command after cancellation returns CANCEL_RACE, repeated cancellation returns CANCELLATION_STATE, refund with capture SUBMITTED_UNKNOWN returns PAYMENT_STATE. Each rejected action returns the identical prior Snapshot, no new success label/history.
- Existing concurrent same-key repository create-only and same-key local composition winner tests remain green. They establish one-JVM key-level behavior only, not a global command idempotency or distributed guarantee.

## Important limitations and deferred work

The Java source now enforces whole-quote consistency for the **real** PlaceOrderService use-case path, but direct saves through the bare local map bypass it. The separate LocalCompositionSimulation still does not update canonical Order or contact a real merchant, payment provider or kitchen; its checks apply to one process-local classroom session. No SQL database, CHECK/UNIQUE/FK constraint, row-version transactional update, crash recovery, durable storage, source-authenticated merchant state, actual capture/refund, multi-JVM coordination or distributed transaction was implemented or verified. No real provider transport fault was injected. A hypothetical SQL constraint in the academy must remain marked NOT IMPLEMENTED.

POL-01–POL-10 remain **UNRESOLVED** in the [authoritative business-policy register](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/blob/main/docs/domain/CLUSTER_1_1_LESSON_1_1_5_DECISION_BACKLOG.md). Lesson 1.1.12's command identity/dedup semantics and Cluster 1.2 PostgreSQL constraints are **not started**.

**Implementation freeze:** Java **ccd59f7806e7d4c14dedd05c652d6dadad57c173** and its [exact green post-merge CI](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46887542352). The separate documentary finalization merge must be verified independently.
