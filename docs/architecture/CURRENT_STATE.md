# Current architecture and capabilities — through Lesson 1.1.12 local command replay evolution

**Purpose:** Concise current capability index, not an ADR or historical checkpoint. **Latest verified Type A Java implementation:** `7079ee86dbf1498ad8ea1125d70f2e91b4acb9ba` ([exact 102-JUnit post-merge CI](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/47176510368), executable HTTP 201/422). The [Lesson 1.1.12 Java checkpoint](../../checkpoints/LESSON_1_1_12.md) records its source/limits; previous checkpoints remain historical. Always read actual latest main SHA and CI rather than treating this reference as a moving branch pointer.

## Executable architecture

One Java 21 / Spring Boot 4.1.2 / Maven deployable. Currently one real business use case: **UC-001 record an order request** using a static server-owned synthetic restaurant menu, safe integer quotation calculations, immutable `Order` snapshot and `ConcurrentHashMap` process-local create-only repository.

Current HTTP API in `api/OrderController.java`:
- `GET /api/restaurants/{id}/menu` — synthetic fixture menu.
- `POST /api/orders` — validate, quote, record intake; 201 + Location for a new request, not merchant acceptance.
- `GET /api/orders/{id}` — same-process lookup or 404.
- Example error: 400 for bad request shape, 422 for item not available.

On success: `REQUESTED_AWAITING_RESTAURANT`, merchant decision `PENDING`, payment `NOT_STARTED`. `X-Request-ID` is a correlation ID, **not** a deduplication key. Each repeated valid POST may allocate a new OrderId. Storage disappears on process restart.

## Lesson 1.1.12 — opt-in classroom replay, not real HTTP idempotency

The new [local command replay contract](../engineering/LESSON_1_1_12_LOCAL_COMMAND_REPLAY_CONTRACT.md) and `application/simulation/LocalCommandReplayService` provide a **separate opt-in one-JVM teaching wrapper** around existing local composition. An exact (`OrderId`, caller-provided scope, command ID) key with the same complete immutable teaching-command payload returns the first locally stored result without rerunning the session action. A conflicting payload using the same key is rejected with `REPLAY_KEY_PAYLOAD_CONFLICT` and no new simulated fact. A deliberate lost-reply preset hides the first result from the caller but stores it locally, allowing exact-key replay. Receipt storage and scope are volatile, unauthenticated and not globally coordinated; new wrapper instance loses receipt history.

**Real UC-001 remains unchanged:** each successful HTTP POST creates a new intake identity, the request correlation header is not an idempotency token, and no public payment/cancellation/refund command exists. No commercial command-key semantics, durable receipt, provider operation dedup or exactly-once claim was added. Java tests exercise local duplicate/concurrent same-key cases, but no real bank, merchant, SQL or cross-process operation is included. This Type A local teaching implementation is merged at `7079ee86dbf1498ad8ea1125d70f2e91b4acb9ba` with [102 passing JUnit and HTTP smoke](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/47176510368). It has no effect on real POST retry behavior.

## Ownership and current dependencies

| Java package | Actual responsibility |
|---|---|
| `api/` | Spring MVC request/response mapping, validation and exception translation |
| `application/` | `PlaceOrderService`, command/outcome, `OrderRepository` and `MenuCatalog` ports; pure `PreviewRestaurantDecisionService` |
| `domain/` | Immutable IDs, `Order`, `OrderRequestRecorded`, business rejection and isolated pure lifecycle/guard models |
| `infrastructure/` | In-memory menu/repository adapters, both process-local |
| bootstrap `FoodOrderingApplication` | One executable Spring Boot composition |

Future target: progressively establish owner-aligned business boundaries *within the single deployable* when a lesson justifies them. No independent order/merchant/payment/fulfillment microservices or independent databases exist today. No service-discovery or Saga coordination exists.

## Evidence classes — do not conflate

| Category | Source | What it can establish |
|---|---|---|
| **Real local effect** | `PlaceOrderService.handle` calls `OrderRepository.save` and only then constructs `OrderRequestRecorded` | Local process recorded request if save returned normally; **not durable** |
| **Atomic process-local create** | `InMemoryOrderRepository.save` uses `putIfAbsent` by typed OrderId | One JVM's no-replacement check, **not multi-instance consistency** |
| **Pure Order lifecycle view** | `OrderLifecycle`, `Order.intakeLifecycle()` | A modeled NEW→REQUESTED transition and truthful view of existing intake |
| **Illustrative merchant/payment** | `RestaurantDecisionLifecycle`, `PaymentAttemptLifecycle`, `LifecycleSnapshot` | Hypothetical independent state results; no external participants contacted |
| **Candidate guards** | `GuardedRestaurantDecision`, `PreparationGuardProbe`, `PreviewRestaurantDecisionService` | Pure predicates and candidate outcomes under **assumed** actor/merchant/policy evidence; no commit |
| **Learning simulations** | Separate React academy | Conceptual explanations, not proof of Java runtime behavior |

No production code may promote `CandidateIllustrative...` or a pure provider state to an authenticated external fact. All business policy decisions POL-01–POL-10 remain **UNRESOLVED**; source authority: [academy decision register](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/blob/main/docs/domain/CLUSTER_1_1_LESSON_1_1_5_DECISION_BACKLOG.md).

## Lesson 1.1.9 opt-in application composition (no public API change)

The Spring `LocalCompositionSimulation` application service uses actual recorded intake `OrderId` as a prerequisite and records separate, ephemeral classroom `Snapshot`s; it **never updates** the canonical `Order` or the existing HTTP intake projection. It composes merchant, payment-attempt, preparation and journey phases. The `SimulatedPaymentPort` implemented by a deterministic local adapter is not a provider connection. Teaching policies must be expressly selected, unresolved choices fail closed, rejection retains the identical snapshot and no simulated success fact, and a captured-but-rejected session retains an unresolved financial position until a separately simulated refund observation. A lost simulator response leaves the attempt unknown. `ConcurrentHashMap.compute` serializes one-key learning transitions **within one JVM** only.

**Evidence class:** runnable local Spring application simulation + JUnit integration tests. No authenticated merchant decision, provider debit/settlement, preparation action, refund obligation execution, persistent history, operational endpoint or versioned order update was added. See [canonical 1.1.9 mechanism contract](../engineering/LESSON_1_1_9_LOCAL_COMPOSITION_CONTRACT.md).

## Lesson 1.1.10 architectural policy (no runtime evolution)

[ADR 0002](../adr/0002-in-process-collaboration-no-premature-split.md) (Java PR #9, merged at 8ad83fca330e517563bead38e39cb59da42306da; [post-merge CI](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46882519321)) accepts the existing one-deployable layout while documenting explicit semantic responsibility seams and measurement/fault evidence required before a hypothetical network extraction. Current layered packages remain **not** physically autonomous owner-aligned build modules. The ADR introduced no source code changes, remote call, business policy approval, data-store or new guarantee. Source and reliability claims in the sections above remain based on the existing 1.1.9 runtime implementation.

## Lesson 1.1.11 — Local invariant enforcement (Type A)

The real UC-001 application now invokes pure [OrderIntakeInvariants](../engineering/LESSON_1_1_11_INVARIANT_ENFORCEMENT_CONTRACT.md) immediately before OrderRepository.save, checking whole-basket price consistency, item identity/quantity uniqueness and overflow-safe quote totals. This is a **guard at the application write path**; a direct in-memory repository save bypasses it, as the new negative test demonstrates. The immutable Order and public API remain compatible with previous fixtures, while the application refuses to record an inconsistent constructed quote.

The **separate classroom-only** LocalCompositionSimulation additionally checks LocalCompositionInvariants before local session state changes: preparation after assumed acceptance, simulated completion prerequisites, refund cause and consecutive simulated observation ordinals. Existing guards still block valid-shape commands in illegal states, e.g. payment after cancellation. This is local JVM teaching behavior, not an authenticated merchant/provider/kitchen side effect or a durable transaction. The Java source implementation merged at `ccd59f7806e7d4c14dedd05c652d6dadad57c173` and [exact post-merge CI 46887542352](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/46887542352) PASSED: **89/89 JUnit**, governance, Maven executable jar and live HTTP 201/422. No SQL database or constraint is present. The [historical Lesson 1.1.11 checkpoint](../../checkpoints/LESSON_1_1_11.md) records exact limits.

## Explicitly NOT implemented / NOT proved

No restart durability, durable simulated sessions, durable database, idempotency, retry-safe exactly-once customer intent, verified customer identity, merchant authentication/acceptance, provider authorization/capture/refund/settlement, kitchen work, delivery, versioned order update, transactional outbox, message delivery, concurrent merchant state commit, distributed failure isolation, cross-instance state, distributed transaction, linearizable agreement or consensus. Local tests do not change these facts.

## Verify and navigate

- [API contract](../usecases/UC-001-place-order.md), [ADR 0001](../adr/0001-single-deployable-intake.md), [ADR 0002](../adr/0002-in-process-collaboration-no-premature-split.md).
- [Latest implemented guard contract](../engineering/LESSON_1_1_7_GUARDED_TRANSITION_CONTRACT.md), [historical Lesson 1.1.7 checkpoint](../../checkpoints/LESSON_1_1_7.md).
- [Failure evidence matrix](../verification/FAILURE_EVIDENCE_MATRIX.md), [session preflight](../governance/SESSION_STARTUP.md), [document ownership](../governance/DOCUMENT_OWNERSHIP.md).
- [Java implementation verification](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/44745491071): 72/72 JUnit, Maven package, live HTTP 201/422; [Lesson 1.1.9 post-merge CI](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/44915338911). Always inspect latest `main` CI independently.
- [Academy contract](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/blob/main/docs/contracts/DUAL_REPOSITORY_EXECUTION_CONTRACT_V1.md); no synchronized Git histories.
