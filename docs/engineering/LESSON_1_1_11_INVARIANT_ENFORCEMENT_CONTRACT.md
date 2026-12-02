# Lesson 1.1.11 — Local invariant enforcement, counterexamples and unsupported guarantees

**Class:** Type A, Java 21 / Spring Boot, one deployable. **Starting Java main:** 7179bc45432c1134db5072dc0058a597c1e66d05. **Starting academy main:** 2f748e99596303e0f8bc0a08ccd311aa72813aa1. **Previous Java CI:** [72-test/HTTP baseline](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46883634518). This engineering contract is scoped to UC-001 real order-request intake and opt-in **classroom-only** composition.

## Three different enforcement boundaries

- **Request shape:** Jakarta Bean Validation on OrderController.PlaceOrderRequest checks required customer/restaurant/basket fields and quantities. A syntactically and field-valid request can still be illegal at the **current business state**, or an internal quote snapshot can be inconsistent. Bean Validation does not commit facts or protect a database.
- **Domain/application invariant:** a predicate that must hold for an owned model before a local decision/state update. New pure evaluators assert an entire quoted intake snapshot and a separate educational composition snapshot. The application invokes these checkers immediately before its narrowly scoped local write.
- **Database constraint:** a database-enforced CHECK/UNIQUE/FK or transactional conditional update. **There is no relational database in this project. No such constraint was implemented or tested.** One JVM ConcurrentHashMap putIfAbsent/compute does not establish a database transaction, restart recovery or cross-JVM consistency.

## Real UC-001 invariant — OrderIntakeInvariants

New pure domain class domain/OrderIntakeInvariants inspects a constructed Order **after** existing server-owned menu calculations and **before** the PlaceOrderService calls OrderRepository.save. Conditions:

1. Between one and 20 distinct non-null item lines (existing UC-001 scope), nonblank item code and display name.
2. Quantity in the existing [1,20] range and unit price nonnegative integer cents. This does not invent a ban on possible zero-price fixtures or commercial price approval.
3. Each line amount exactly equals quantity multiplied by unit price, using checked arithmetic; detect overflow explicitly.
4. Whole quoted total equals checked sum of line amounts and is nonnegative; never silently overflow.
5. No repeated menu-item code in one intake.

Formally for a recordable Order O: lines between 1 and 20; unique item identities; for each line l, 1<=qty(l)<=20, unitCents(l)>=0, lineCents(l)=multiplyExact(qty(l),unitCents(l)); quoteCents(O)=addExact(all lineCents). This guarantees consistency of the **local prepared quote**, not merchant inventory, binding prices, tax, customer authority, real payment or delivery.

The pure inspect method returns violation codes; requireRecordable fails closed with IllegalStateException. An internally inconsistent quote is a programming defect, **not** an authorized business 422 rejection. Existing successful 201, HTTP request validation, business rejection codes and post-save local fact ordering remain unchanged. The Order record continues to permit partial historical fixtures; the enforcement is **at the application write path**, not every possible constructor or repository API.

**Critical negative counterexample:** direct save of a malformed Order through InMemoryOrderRepository succeeds, because the repository only enforces create-only identity. New tests demonstrate that bypass truthfully. A stronger global data integrity claim requires different enforcement at the actual data owner, not marketing language about a local validator.

## Classroom composition invariant — LocalCompositionInvariants

New application/simulation/LocalCompositionInvariants is deliberately **not** a real Restaurant, Payment or Kitchen aggregate. It checks the immutable LocalCompositionSimulation.Snapshot before first putIfAbsent and inside the same-key compute callback before an Applied transition replaces the prior session snapshot.

- Preparation PREPARING or READY requires **simulated** merchant ACCEPTED.
- COMPLETED_SIMULATED requires simulated merchant ACCEPTED, payment CAPTURED and preparation READY. This is NOT delivery.
- REFUND_PENDING or REFUNDED requires simulated merchant REJECTED or simulated cancellation. Financial entitlement remains unapproved.
- History ordinals are contiguous from 1; this is not a durable audit or source-authenticated fact.

The checker adds a second cross-state safety boundary to pre-existing command-time guards; it does not grant new actions. Rejected commands remain identical no-op snapshots with no simulated success fact. A well-formed local payment command after a cancellation request still returns CANCEL_RACE, a repeated cancellation returns CANCELLATION_STATE and a refund request after an unknown capture returns PAYMENT_STATE. The new Spring integration tests exercise these normal-shape but illegal-state counterexamples against the actual in-process Spring teaching service, not an external provider.

The lesson does not select or approve POL-01–POL-10. Explicit TeachingPolicy options remain *classroom assumptions* only. No externally authenticated merchant, provider capture, real refund, kitchen work, order update, new HTTP endpoint or durability is introduced.

## Tests and limits — positive evidence and counterexamples

| Test/experiment | Expected classification |
|---|---|
| Consistent multi-line quote | Pure UC-001 invariant accepts; existing Spring request intake still saves successfully |
| Valid line shapes, incorrect quote or line amount | QUOTED_TOTAL_MISMATCH / LINE_TOTAL_MISMATCH before application write |
| Duplicate line, zero quantity, negative unit price, oversized basket, overflow | Pure domain invariant rejects with cause-specific violation |
| Invalid Order written directly to repository | **Verified negative:** app guard can be bypassed, no database constraint |
| PREPARING while merchant PENDING, complete without captured/ready, refund without simulated cause | Pure classroom cross-state invariant rejects |
| Spring cancellation request then attempted payment | Rejected CANCEL_RACE, unchanged same snapshot, no new success fact |
| Spring repeated cancellation | Rejected CANCELLATION_STATE; no duplicate simulated fact |
| Spring unknown capture followed by refund request | Rejected PAYMENT_STATE; no invented capture/refund confirmation |
| Existing concurrency test | One winner on same local key; no multi-JVM, merchant or database guarantee |
| Existing repeated customer POST test | Distinct OrderIds remain possible, no POL-08 logical-idempotency guarantee |

New JUnit files: domain/OrderIntakeInvariantsTest; application/simulation/LocalCompositionInvariantsTest; application/simulation/InvariantCounterexampleIntegrationTest. Existing GuardedTransitionsTest, LocalCompositionIntegrationTest, OrderIdentityContinuityTest, PlaceOrderDecisionTest, HTTP controller tests and packaged smoke continue without weakening.

## Why concurrency/SQL remain future work

A check-then-act race remains possible whenever two actors read one state and commit separate effects without an atomic conditional update at their actual owner. The current map's putIfAbsent only protects reusing the SAME OrderId inside one JVM; the teaching session compute only serializes one session key in one JVM. Neither is a globally durable operation identity, a SQL UNIQUE constraint, a versioned merchant state, idempotent payment capture or a transaction spanning business owners. A unique index on OrderId would not equate two distinct OrderIds created by repeated POST.

PostgreSQL constraints and transaction-based experiments are explicitly deferred to **Cluster 1.2**. When introduced, distinguish CHECK(amount>=0), appropriate FOREIGN KEY and owner/operation-key UNIQUE policies, row version/conditional update and the isolation level actually used. Run real concurrent DB writes, duplicate-key failures, crash/restart and fault experiments before claiming those guarantees. No fictional SQL constraint is executed in this lesson.

**Architecture and authority preserved:** ADR 0001 and ADR 0002; real platform intake remains process-local and create-only, honest PENDING/NOT_STARTED statuses, post-save local fact, no remote split. The [policy register](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/blob/main/docs/domain/CLUSTER_1_1_LESSON_1_1_5_DECISION_BACKLOG.md) retains all POL-01–POL-10 as unresolved. Lesson 1.1.12 command-idempotency semantics are not implemented early.
