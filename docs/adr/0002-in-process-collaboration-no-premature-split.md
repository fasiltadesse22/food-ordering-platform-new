# ADR 0002 — In-process collaboration and no premature service split

**Status:** Accepted architecture decision for Lesson 1.1.10 (Type C; documentation-only).  
**Date:** 2026-12-02. **Predecessor:** [ADR 0001](0001-single-deployable-intake.md) remains accepted.  
**Evidence baselines:** Java main 71a5172d04f11b26d01f5ba23e1067f0d80e524c ([72-test CI](https://github.com/fasiltadesse22/food-ordering-platform-new/actions/runs/44915868366)); academy main 9b6b5ab3eb4cbd1f4800275f404c53930b35901d. The [academy decision register](https://github.com/fasiltadesse22/distributed-systems-engineering-academy/blob/main/docs/domain/CLUSTER_1_1_LESSON_1_1_5_DECISION_BACKLOG.md) owns unresolved POL-01–POL-10.

## Verified implementation and decision forces

One Java 21 / Spring Boot 4.1.2 deployable currently implements exactly one **real business use case**: platform order-request intake. In the existing source, api/OrderController maps HTTP commands and responses; application/PlaceOrderService validates against the synchronous local synthetic MenuCatalog, computes the server-owned quote, then calls application/OrderRepository.save. infrastructure/InMemoryOrderRepository implements a create-only, volatile ConcurrentHashMap; domain/Order and typed identities are immutable. Only after save returns normally does the service construct the local OrderRequestRecorded fact; HTTP 201 means recorded **intake**, not restaurant acceptance or payment capture. Repeated POSTs may create distinct OrderIds; X-Request-ID is correlation, not deduplication.

Lesson 1.1.9 added a **separate opt-in teaching application service**, application/simulation/LocalCompositionSimulation. It uses an already recorded OrderId and the OrderRepository port, independent pure RestaurantDecisionLifecycle, PaymentAttemptLifecycle and PreparationGuardProbe models, and application/simulation/SimulatedPaymentPort implemented by infrastructure/DeterministicLocalPaymentSimulator. This composition writes only a volatile simulated session. It neither updates the canonical Order nor contacts an external restaurant, bank or kitchen. ConcurrentHashMap.compute serializes a single local session key **within one JVM**, not across application instances or authorities. Unknown simulated payment responses remain unknown.

Current source package structure is layered: api, application, domain, infrastructure. It is **not** a set of independently deployed services, distinct databases, or verified self-contained bounded contexts. The existing governance checker blocks import directions from domain into application/API/infrastructure/Spring and from application into infrastructure/API. That is a limited syntactic rule, not a general coupling, isolation or ownership proof. The code contains ports where actual adapters/tests justify them; no demonstrated cyclic dependency or source-ownership violation demands a wholesale reorganization.

## Decision and boundaries

**Keep Order, Restaurant and Payment collaboration within the existing single deployable, with explicit semantic responsibility seams. Do not extract a remote service or restructure Maven modules merely because of business nouns.** This is an active, evidence-backed architecture choice refining ADR 0001. Preserve the existing import-direction rules, source-owned typed identities and separate application ports. A later package or Maven-module boundary requires a discovered coupling/enforcement need, not a guessed future microservice.

| Semantic responsibility | Existing code and actual owner | Local execution boundary | Explicit absence |
|---|---|---|---|
| Platform order request | PlaceOrderService, OrderRepository and Order | validated quotation and process-local save then local fact | no durable state, merchant commitment, financial effect |
| Synthetic restaurant catalog | MenuCatalog / InMemoryMenuCatalog | synchronous static fixture lookup | no real merchant or inventory owner |
| Merchant decision candidate | GuardedRestaurantDecision and RestaurantDecisionLifecycle | pure guarded eligibility, then optional *simulated* session change | no authenticated/binding merchant acceptance |
| Payment attempt teaching model | PaymentAttemptLifecycle, SimulatedPaymentPort and deterministic local adapter | pure transitions and preset observations | no provider capture, refund, settlement or network |
| Classroom coordination | LocalCompositionSimulation | local immutable session snapshot update via one-JVM compute | no authoritative Order update or distributed transaction |
| HTTP boundary | OrderController | request/response translation, 201/422 and GET | no operational merchant/payment API |

A local **function call** is not a global ACID transaction. The intake repository's putIfAbsent is atomic for one process-local map identity; the 1.1.9 simulator's compute is atomic for one simulated session key. Neither makes a multi-step workflow atomic, prevents distinct repeated customer-intent orders, supplies restart durability, or makes bank operations transactional with Java state. Do not use @Transactional annotations as magic cross-system atomicity.

**Observed intake call sequence:** HTTP POST → OrderController → PlaceOrderService → local MenuCatalog → quote and typed Order → OrderRepository.save (volatile create-only map) → local OrderRequestRecorded → HTTP 201. A storage adapter that writes and then throws leaves the caller uncertain; existing PlaceOrderDecisionTest tests this negative case. There is no merchant or provider call in this sequence. **Separate classroom sequence:** genuine intake Id → begin local simulation session with expressly frozen hypothetical TeachingPolicy → pure merchant/payment/preparation decisions plus deterministic local port → one-JVM session-state update. The canonical Order still returns restaurant PENDING/payment NOT_STARTED. Do not conflate the sequences.

## Alternatives and consequences

**Extract OrderService, RestaurantService and PaymentService immediately? Rejected.** There are no live merchant/payment integrations, approved commercial rules, separate deployment teams/data stores, measured scaling asymmetry, latency pressure or isolation goals that demand a network. Service extraction would add transport errors, schema compatibility, timeouts, retries, duplicate commands, authentication, rollout coordination, tracing and failure recovery without making the existing business semantics more correct. Calling a simulator PaymentService would falsely imply bank authority.

**Introduce three Maven modules or rename all packages today? Rejected for now.** There is no observed import-cycle or ownership leak that the current narrow source checks cannot reasonably contain. Physical modularization may become justified as code and teams grow; the lesson records responsibilities first, not a speculative refactor.

**Keep everything in one giant service? Rejected as an engineering principle.** The current domain types, application ports and narrow import-boundary checks already preserve useful separation; additions should keep responsibilities deliberate and testable.

**Add Kafka, Saga, outbox/inbox, generic workflow engine, external payment client or new persistence now? Rejected.** No real remote effects, approved policy, durable records or observed partial-failure problem warrants these mechanisms in Part 1.1.10.

## Single-process versus hypothetical remote calls

Take a conceptual restaurant-decision command twice. Within the local teaching session a pending merchant decision may be applied once; the repeated terminal decision is rejected and preserves the identical prior snapshot. The Java integration test proves this only within that JVM map/session. If the call becomes remote, request A could be applied and its response lost, then a retry B could arrive. Without a durable merchant-owned operation ID, authorized actor, decided policy and atomic one-shot check, B may duplicate work or be interpreted as a distinct business instruction. **One process-local winner does not prove cross-instance idempotency.**

Even replacing the read-only MenuCatalog with remote lookup adds potential DNS/TLS/connection failures, queueing, timeout, incompatible data/version contracts and stale prices. The remote call might return success while a later local save fails, or produce unknown outcome after timeout. A payment capture adds externally irreversible money movement and requires provider-defined operation identity, source evidence and reconciliation. A distributed deployment cannot make these outcomes atomic simply by adding a transaction annotation.

All remote failure and latency consequences above are **counterfactual predictions**, not measured benchmark results. There is currently no real remote hop or bank/merchant side effect to inject a transport fault into. Real failures must be tested after the corresponding mechanisms exist.

## Evidence-driven reconsideration triggers

Require a decision record identifying the owner, observed constraint, quantitative baseline, alternatives, predicted improvement, experiment, operational cost and rollback before physical extraction. Candidate triggers include:

1. **Independent ownership and releases:** named accountable teams, separate source-owned data/contracts, measured rate of independently changing functionality and deployment coupling.
2. **Performance:** actual peak and p50/p95/p99 latency, request rate, throughput, saturation, fan-out, resource usage and SLO budget showing one-process scaling is inadequate, with comparative benchmark of extracted boundary.
3. **Availability:** observed incidents showing blast radius and recovery problems not solvable by local limits, bulkheads, isolation or modularity, plus an explicit availability/fault-containment target.
4. **Data and correctness:** approved POL decisions, real authoritative merchant/payment sources, durable transaction boundaries, idempotent operation identities and a failure/retry experiment showing the costs of present coupling.
5. **Security and regulatory:** concrete threat model and legally required access/credential/data isolation, not stereotypes about a payment class.
6. **Coupling and architecture:** measurable package cycles, unrelated changes repeatedly breaking one another, code churn across owner boundaries, tests and release dependencies that a local package/module change cannot contain.

For any proposed network hop, test timeout before execution, effect then lost response, duplicate command, out-of-order callback, crash/restart, unavailable downstream owner, recovery, trace correlation and consistency of customer-facing projections. Without those experiments do not assert remote exactly-once semantics or failure isolation.

## Enforcement, cost and revisit

The **existing** scripts/check_repository_governance.py source checks already reject some prohibited domain/application import edges. Keep them unchanged in this Type C decision: there is no new source violation for a targeted enforcement change. Existing JUnit, Maven packaging and HTTP 201/422 smoke remain the applicable regression evidence. This ADR intentionally adds **no Java production code**, endpoints, modules, tests, commerce rules or operational guarantees.

Benefits: one deployable, explicit application seams, low operational/network uncertainty, reproducible local tests and source-correct business claims. Costs: shared deployment/runtime failure domain, no independent scaling, potential eventual coupling as the project grows. These costs are acknowledged, not denied. Revisit when measured forces show that bounded in-process modules cannot adequately address them.

**Authority:** Architecture review approves an in-process organization, not commercial policy; POL-01–POL-10 remain UNRESOLVED. No independent merchant, kitchen or payment authority is thereby implemented. **Next lesson 1.1.11 is not started.**
